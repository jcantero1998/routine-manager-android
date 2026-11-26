package com.forge.workout.data.repository

import com.forge.workout.data.local.MesocycleDao
import com.forge.workout.data.local.toDomain
import com.forge.workout.data.local.toEntity
import com.forge.workout.data.sync.SyncMutationHook
import com.forge.workout.domain.model.Mesocycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface MesocycleRepository {
    fun observeAll(): Flow<List<Mesocycle>>
    suspend fun getAll(): List<Mesocycle>
    fun observeById(id: String): Flow<Mesocycle?>
    suspend fun getById(id: String): Mesocycle?
    suspend fun upsert(mesocycle: Mesocycle)
    suspend fun setArchived(id: String, archived: Boolean)
    suspend fun delete(id: String)
}

class RoomMesocycleRepository(
    private val mesocycleDao: MesocycleDao,
    private val syncHook: SyncMutationHook? = null,
) : MesocycleRepository {

    override fun observeAll(): Flow<List<Mesocycle>> =
        mesocycleDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getAll(): List<Mesocycle> =
        mesocycleDao.getAll().map { it.toDomain() }

    override fun observeById(id: String): Flow<Mesocycle?> =
        mesocycleDao.observeById(id).map { it?.toDomain() }

    override suspend fun getById(id: String): Mesocycle? =
        mesocycleDao.getById(id)?.toDomain()

    override suspend fun upsert(mesocycle: Mesocycle) {
        mesocycleDao.upsert(mesocycle.toEntity())
        syncHook?.onMesocycleUpserted(mesocycle)
    }

    override suspend fun setArchived(id: String, archived: Boolean) {
        mesocycleDao.setArchived(id, archived, System.currentTimeMillis())
        getById(id)?.let { syncHook?.onMesocycleUpserted(it) }
    }

    override suspend fun delete(id: String) {
        val existing = if (syncHook != null) getById(id) else null
        mesocycleDao.deleteById(id)
        syncHook?.onMesocycleDeleted(id, existing)
    }
}
