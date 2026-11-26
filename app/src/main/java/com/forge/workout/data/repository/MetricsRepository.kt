package com.forge.workout.data.repository

import com.forge.workout.data.local.MetricsDao
import com.forge.workout.data.local.toDomain
import com.forge.workout.data.local.toEntity
import com.forge.workout.data.sync.SyncMutationHook
import com.forge.workout.domain.model.BodyMeasurementEntry
import com.forge.workout.domain.model.BodyweightEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface MetricsRepository {
    fun observeBodyweight(): Flow<List<BodyweightEntry>>
    suspend fun getAllBodyweight(): List<BodyweightEntry>
    suspend fun upsertBodyweight(entry: BodyweightEntry)
    suspend fun deleteBodyweight(id: String)

    fun observeMeasurements(): Flow<List<BodyMeasurementEntry>>
    suspend fun getAllMeasurements(): List<BodyMeasurementEntry>
    suspend fun upsertMeasurement(entry: BodyMeasurementEntry)
    suspend fun deleteMeasurement(id: String)
}

class RoomMetricsRepository(
    private val metricsDao: MetricsDao,
    private val syncHook: SyncMutationHook? = null,
) : MetricsRepository {

    override fun observeBodyweight(): Flow<List<BodyweightEntry>> =
        metricsDao.observeBodyweight().map { list -> list.map { it.toDomain() } }

    override suspend fun getAllBodyweight(): List<BodyweightEntry> =
        metricsDao.getAllBodyweight().map { it.toDomain() }

    override suspend fun upsertBodyweight(entry: BodyweightEntry) {
        metricsDao.upsertBodyweight(entry.toEntity())
        syncHook?.onBodyweightUpserted(entry)
    }

    override suspend fun deleteBodyweight(id: String) {
        val existing = if (syncHook != null) metricsDao.getBodyweightById(id)?.toDomain() else null
        metricsDao.deleteBodyweightById(id)
        syncHook?.onBodyweightDeleted(id, existing)
    }

    override fun observeMeasurements(): Flow<List<BodyMeasurementEntry>> =
        metricsDao.observeMeasurements().map { list -> list.map { it.toDomain() } }

    override suspend fun getAllMeasurements(): List<BodyMeasurementEntry> =
        metricsDao.getAllMeasurements().map { it.toDomain() }

    override suspend fun upsertMeasurement(entry: BodyMeasurementEntry) {
        metricsDao.upsertMeasurement(entry.toEntity())
        syncHook?.onMeasurementUpserted(entry)
    }

    override suspend fun deleteMeasurement(id: String) {
        val existing = if (syncHook != null) metricsDao.getMeasurementById(id)?.toDomain() else null
        metricsDao.deleteMeasurementById(id)
        syncHook?.onMeasurementDeleted(id, existing)
    }
}
