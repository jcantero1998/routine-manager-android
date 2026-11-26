package com.forge.workout.data.repository

import androidx.room.withTransaction
import com.forge.workout.data.local.ExerciseDao
import com.forge.workout.data.local.ForgeDatabase
import com.forge.workout.data.local.RoutineDao
import com.forge.workout.data.local.WorkoutDao
import com.forge.workout.data.local.toDomain
import com.forge.workout.data.local.toEntity
import com.forge.workout.data.sync.SyncMutationHook
import com.forge.workout.domain.model.Exercise
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

interface ExerciseRepository {
    fun observeAll(): Flow<List<Exercise>>
    fun observeById(id: String): Flow<Exercise?>
    suspend fun getAll(): List<Exercise>
    suspend fun getById(id: String): Exercise?
    suspend fun upsert(exercise: Exercise)
    suspend fun upsertAll(exercises: List<Exercise>)
    suspend fun duplicate(exerciseId: String): Exercise?
    suspend fun setArchived(id: String, archived: Boolean)
    suspend fun deleteExercise(id: String)
    suspend fun hasWorkoutHistory(exerciseId: String): Boolean
    suspend fun countRoutinesUsing(exerciseId: String): Int
}

class RoomExerciseRepository(
    private val db: ForgeDatabase,
    private val exerciseDao: ExerciseDao,
    private val routineDao: RoutineDao,
    private val workoutDao: WorkoutDao,
    private val imageStorageManager: ImageStorageManager? = null,
    private val syncHook: SyncMutationHook? = null,
) : ExerciseRepository {

    override fun observeAll(): Flow<List<Exercise>> =
        exerciseDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override fun observeById(id: String): Flow<Exercise?> =
        exerciseDao.observeById(id).map { it?.toDomain() }

    override suspend fun getAll(): List<Exercise> =
        exerciseDao.getAll().map { it.toDomain() }

    override suspend fun getById(id: String): Exercise? =
        exerciseDao.getById(id)?.toDomain()

    override suspend fun upsert(exercise: Exercise) {
        exerciseDao.upsert(exercise.toEntity())
        syncHook?.onExerciseUpserted(exercise)
    }

    override suspend fun upsertAll(exercises: List<Exercise>) {
        if (exercises.isEmpty()) return
        exerciseDao.upsertAll(exercises.map { it.toEntity() })
        syncHook?.onExercisesUpserted(exercises)
    }

    override suspend fun duplicate(exerciseId: String): Exercise? {
        val original = exerciseDao.getById(exerciseId)?.toDomain() ?: return null
        val copiedImages = original.imagePaths.mapNotNull { path ->
            imageStorageManager?.copyImage(path)
        }
        val now = System.currentTimeMillis()
        val copy = original.copy(
            id = UUID.randomUUID().toString(),
            name = "${original.name} (Copy)",
            imagePaths = copiedImages,
            isArchived = false,
            createdAt = now,
            updatedAt = now,
        )
        exerciseDao.upsert(copy.toEntity())
        syncHook?.onExerciseUpserted(copy)
        return copy
    }

    override suspend fun setArchived(id: String, archived: Boolean) {
        exerciseDao.setArchived(id, archived, System.currentTimeMillis())
        if (syncHook != null) {
            exerciseDao.getById(id)?.toDomain()?.let { syncHook.onExerciseUpserted(it) }
        }
    }

    override suspend fun deleteExercise(id: String) {
        val existing = exerciseDao.getById(id)
        val now = System.currentTimeMillis()
        var updatedOthers: List<com.forge.workout.data.local.ExerciseEntity> = emptyList()
        db.withTransaction {
            // Scrub deleted exercise ID from other exercises' alternatives list
            val all = exerciseDao.getAll()
            updatedOthers = all.filter { it.id != id && id in it.alternativeIds }
                .map {
                    it.copy(
                        alternativeIds = it.alternativeIds.filterNot { altId -> altId == id },
                        updatedAt = now,
                    )
                }
            if (updatedOthers.isNotEmpty()) {
                exerciseDao.upsertAll(updatedOthers)
            }
            exerciseDao.deleteById(id)
        }
        if (updatedOthers.isNotEmpty()) {
            syncHook?.onExercisesUpserted(updatedOthers.map { it.toDomain() })
        }
        syncHook?.onExerciseDeleted(id, existing?.toDomain(), now)
        if (existing != null && existing.imagePaths.isNotEmpty()) {
            imageStorageManager?.deleteImages(existing.imagePaths)
        }
    }

    override suspend fun hasWorkoutHistory(exerciseId: String): Boolean =
        workoutDao.countHistoryEntriesForExercise(exerciseId) > 0

    override suspend fun countRoutinesUsing(exerciseId: String): Int =
        routineDao.countRoutinesUsingExercise(exerciseId)
}
