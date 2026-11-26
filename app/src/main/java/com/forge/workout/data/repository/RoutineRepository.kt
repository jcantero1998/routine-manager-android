package com.forge.workout.data.repository

import androidx.room.withTransaction
import com.forge.workout.data.local.ForgeDatabase
import com.forge.workout.data.local.MesocycleDao
import com.forge.workout.data.local.RoutineDao
import com.forge.workout.data.local.toDomain
import com.forge.workout.data.local.toEntity
import com.forge.workout.data.sync.SyncMutationHook
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.domain.model.scrubRoutineFromMesocycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

interface RoutineRepository {
    fun observeAllWithExercises(): Flow<List<RoutineWithExercises>>
    fun observeWithExercises(id: String): Flow<RoutineWithExercises?>
    suspend fun getAllWithExercises(): List<RoutineWithExercises>
    suspend fun getWithExercises(id: String): RoutineWithExercises?
    suspend fun saveRoutineWithExercises(routine: Routine, prescriptions: List<RoutineExercise>)
    suspend fun duplicateRoutine(routineId: String, newName: String): RoutineWithExercises?
    suspend fun reorderRoutines(orderedIds: List<String>)
    suspend fun setArchived(id: String, archived: Boolean)
    suspend fun deleteRoutine(id: String)
}

class RoomRoutineRepository(
    private val db: ForgeDatabase,
    private val routineDao: RoutineDao,
    private val mesocycleDao: MesocycleDao? = null,
    private val syncHook: SyncMutationHook? = null,
) : RoutineRepository {

    override fun observeAllWithExercises(): Flow<List<RoutineWithExercises>> =
        routineDao.observeAllWithExercises().map { rows -> rows.map { it.toDomain() } }

    override fun observeWithExercises(id: String): Flow<RoutineWithExercises?> =
        routineDao.observeWithExercises(id).map { it?.toDomain() }

    override suspend fun getAllWithExercises(): List<RoutineWithExercises> =
        routineDao.getAllWithExercises().map { it.toDomain() }

    override suspend fun getWithExercises(id: String): RoutineWithExercises? =
        routineDao.getWithExercises(id)?.toDomain()

    override suspend fun saveRoutineWithExercises(
        routine: Routine,
        prescriptions: List<RoutineExercise>,
    ) {
        val normalized = prescriptions.mapIndexed { index, item ->
            item.copy(routineId = routine.id, position = index)
        }
        routineDao.saveRoutineWithExercises(
            routine = routine.toEntity(),
            items = normalized.map { it.toEntity() },
        )
        if (syncHook != null) {
            getWithExercises(routine.id)?.let { syncHook.onRoutineUpserted(it) }
        }
    }

    override suspend fun duplicateRoutine(
        routineId: String,
        newName: String,
    ): RoutineWithExercises? {
        val source = getWithExercises(routineId) ?: return null
        val now = System.currentTimeMillis()
        val copyRoutineId = UUID.randomUUID().toString()
        val copyRoutine = source.routine.copy(
            id = copyRoutineId,
            name = newName.trim().ifEmpty { "${source.routine.name} (Copy)" },
            isArchived = false,
            createdAt = now,
            updatedAt = now,
        )
        val copyPrescriptions = source.items.mapIndexed { idx, detail ->
            detail.prescription.copy(
                id = UUID.randomUUID().toString(),
                routineId = copyRoutineId,
                position = idx,
            )
        }
        db.withTransaction {
            saveRoutineWithExercises(copyRoutine, copyPrescriptions)
        }
        return getWithExercises(copyRoutineId)
    }

    override suspend fun reorderRoutines(orderedIds: List<String>) {
        val all = routineDao.getAllRoutines()
        val byId = all.associateBy { it.id }
        val now = System.currentTimeMillis()
        val ordered = orderedIds.mapNotNull { byId[it] } +
            all.filterNot { it.id in orderedIds }
        val updated = ordered.mapIndexed { idx, entity ->
            entity.copy(sortOrder = idx, updatedAt = now)
        }
        routineDao.upsertRoutines(updated)
        if (syncHook != null && updated.isNotEmpty()) {
            syncHook.onRoutinesUpserted(routineDao.getAllWithExercises().map { it.toDomain() })
        }
    }

    override suspend fun setArchived(id: String, archived: Boolean) {
        routineDao.setArchived(id, archived, System.currentTimeMillis())
        if (syncHook != null) {
            getWithExercises(id)?.let { syncHook.onRoutineUpserted(it) }
        }
    }

    override suspend fun deleteRoutine(id: String) {
        val existing = if (syncHook != null) getWithExercises(id) else null
        val now = System.currentTimeMillis()
        var scrubbedMesos: List<Mesocycle> = emptyList()
        db.withTransaction {
            routineDao.deleteRoutineById(id)
            val dao = mesocycleDao ?: return@withTransaction
            scrubbedMesos = dao.getAll()
                .mapNotNull { scrubRoutineFromMesocycle(it.toDomain(), id)?.copy(updatedAt = now) }
            if (scrubbedMesos.isNotEmpty()) {
                dao.upsertAll(scrubbedMesos.map { it.toEntity() })
            }
        }
        syncHook?.onRoutineDeleted(id, existing, now)
        if (scrubbedMesos.isNotEmpty()) {
            syncHook?.onMesocyclesUpserted(scrubbedMesos)
        }
    }
}
