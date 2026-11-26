package com.forge.workout.data.sync

import androidx.room.withTransaction
import com.forge.workout.data.auth.TrainerProfile
import com.forge.workout.data.auth.UserProfile
import com.forge.workout.data.backup.SerializedSessionBundle
import com.forge.workout.data.local.ForgeDatabase
import com.forge.workout.data.local.SyncCursorEntity
import com.forge.workout.data.local.SyncOutboxEntity
import com.forge.workout.data.local.SyncTombstoneEntity
import com.forge.workout.data.local.UserProfileEntity
import com.forge.workout.data.local.toDomain
import com.forge.workout.data.local.toEntity
import com.forge.workout.domain.model.BodyMeasurementEntry
import com.forge.workout.domain.model.BodyweightEntry
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.RoutineWithExercises
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface SyncCursorStorage {
    suspend fun getCursor(table: SyncTable): Long
    suspend fun setCursor(table: SyncTable, updatedAt: Long)
    suspend fun getAllCursors(): Map<SyncTable, Long>
    fun observeAllCursors(): Flow<Map<SyncTable, Long>>
    suspend fun clearAll()
}

class RoomSyncCursorStorage(
    private val db: ForgeDatabase,
) : SyncCursorStorage {
    private val dao = db.syncCursorDao()

    override suspend fun getCursor(table: SyncTable): Long =
        dao.get(table.wireName)?.lastUpdatedAt ?: 0L

    override suspend fun setCursor(table: SyncTable, updatedAt: Long) {
        dao.upsert(SyncCursorEntity(tableName = table.wireName, lastUpdatedAt = updatedAt))
    }

    override suspend fun getAllCursors(): Map<SyncTable, Long> {
        val rows = dao.getAll()
        val result = LinkedHashMap<SyncTable, Long>(rows.size)
        for (row in rows) {
            val table = SyncTable.fromWireName(row.tableName) ?: continue
            result[table] = row.lastUpdatedAt
        }
        return result
    }

    override fun observeAllCursors(): Flow<Map<SyncTable, Long>> =
        dao.observeAll().map { rows ->
            val result = LinkedHashMap<SyncTable, Long>(rows.size)
            for (row in rows) {
                val table = SyncTable.fromWireName(row.tableName) ?: continue
                result[table] = row.lastUpdatedAt
            }
            result
        }

    override suspend fun clearAll() {
        dao.deleteAll()
    }
}

class RoomSyncOutboxBackend(
    private val db: ForgeDatabase,
) : SyncOutboxBackend {
    private val dao = db.syncOutboxDao()

    override suspend fun <T> inTransaction(block: suspend () -> T): T =
        db.withTransaction { block() }

    override fun observePendingCount(): Flow<Int> = dao.observePendingCount()

    override fun observeFatals(): Flow<List<SyncOutboxItem>> =
        dao.observeFatals().map { entities -> entities.mapNotNull { it.toModel() } }

    override suspend fun getAll(): List<SyncOutboxItem> =
        dao.getAll().mapNotNull { it.toModel() }

    override suspend fun getByKey(key: String): SyncOutboxItem? =
        dao.getByKey(key)?.toModel()

    override suspend fun peekPushable(limit: Int): List<SyncOutboxItem> =
        dao.peekPushable(limit).mapNotNull { it.toModel() }

    override suspend fun upsert(item: SyncOutboxItem) {
        dao.upsert(item.toEntity())
    }

    override suspend fun deleteByKey(key: String) {
        dao.deleteByKey(key)
    }

    override suspend fun retryFatals(): Int {
        // Never blindly retry CONFLICT_REMOTE_NEWER: PostgREST upserts are unconditional LWW
        // and re-pushing a stale payload would clobber the newer remote row.
        val retryableFatals = dao.getAll().filter {
            it.fatal && it.lastError != CONFLICT_REMOTE_NEWER
        }
        if (retryableFatals.isEmpty()) return 0
        dao.upsertAll(
            retryableFatals.map {
                it.copy(
                    attempts = 0,
                    lastError = null,
                    fatal = false,
                )
            },
        )
        return retryableFatals.size
    }

    override suspend fun discardFatals(): Int = dao.deleteFatals()

    override suspend fun discardConflicts(): Int = dao.deleteConflicts(CONFLICT_REMOTE_NEWER)

    override suspend fun deleteAll() {
        dao.deleteAll()
    }

    private fun SyncOutboxEntity.toModel(): SyncOutboxItem? {
        val table = SyncTable.fromWireName(tableName) ?: return null
        return SyncOutboxItem(
            outboxKey = outboxKey,
            table = table,
            entityId = entityId,
            op = op,
            payloadJson = payloadJson,
            updatedAt = updatedAt,
            deletedAt = deletedAt,
            enqueuedAt = enqueuedAt,
            attempts = attempts,
            lastError = lastError,
            fatal = fatal,
        )
    }

    private fun SyncOutboxItem.toEntity(): SyncOutboxEntity = SyncOutboxEntity(
        outboxKey = outboxKey,
        tableName = table.wireName,
        entityId = entityId,
        op = op,
        payloadJson = payloadJson,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        enqueuedAt = enqueuedAt,
        attempts = attempts,
        lastError = lastError,
        fatal = fatal,
    )
}

class RoomSyncApplierBackend(
    private val db: ForgeDatabase,
) : SyncApplierBackend {
    private val exerciseDao = db.exerciseDao()
    private val routineDao = db.routineDao()
    private val workoutDao = db.workoutDao()
    private val metricsDao = db.metricsDao()
    private val mesocycleDao = db.mesocycleDao()
    private val tombstoneDao = db.syncTombstoneDao()
    private val outboxDao = db.syncOutboxDao()
    private val profileDao = db.userProfileDao()

    override suspend fun <T> inTransaction(block: suspend () -> T): T =
        db.withTransaction { block() }

    override suspend fun getTombstone(table: SyncTable, entityId: String): SyncTombstoneRecord? =
        tombstoneDao.getByKey(outboxKey(table, entityId))?.let {
            SyncTombstoneRecord(
                table = table,
                entityId = it.entityId,
                deletedAt = it.deletedAt,
                updatedAt = it.updatedAt,
            )
        }

    override suspend fun upsertTombstone(record: SyncTombstoneRecord) {
        tombstoneDao.upsert(
            SyncTombstoneEntity(
                tombstoneKey = outboxKey(record.table, record.entityId),
                tableName = record.table.wireName,
                entityId = record.entityId,
                deletedAt = record.deletedAt,
                updatedAt = record.updatedAt,
            ),
        )
    }

    override suspend fun deleteTombstone(table: SyncTable, entityId: String) {
        tombstoneDao.deleteByKey(outboxKey(table, entityId))
    }

    override suspend fun getOutboxItem(key: String): SyncOutboxItem? =
        outboxDao.getByKey(key)?.let {
            val table = SyncTable.fromWireName(it.tableName) ?: return@let null
            SyncOutboxItem(
                outboxKey = it.outboxKey,
                table = table,
                entityId = it.entityId,
                op = it.op,
                payloadJson = it.payloadJson,
                updatedAt = it.updatedAt,
                deletedAt = it.deletedAt,
                enqueuedAt = it.enqueuedAt,
                attempts = it.attempts,
                lastError = it.lastError,
                fatal = it.fatal,
            )
        }

    override suspend fun deleteOutboxKey(key: String) {
        outboxDao.deleteByKey(key)
    }

    override suspend fun markOutboxConflict(key: String, error: String) {
        val existing = outboxDao.getByKey(key) ?: return
        outboxDao.upsert(
            existing.copy(
                fatal = true,
                lastError = error,
            ),
        )
    }

    override suspend fun getExercise(id: String): Exercise? =
        exerciseDao.getById(id)?.toDomain()

    override suspend fun getAllExercisesMap(): Map<String, Exercise> =
        exerciseDao.getAll().associate { it.id to it.toDomain() }

    override suspend fun upsertExercise(exercise: Exercise) {
        exerciseDao.upsert(exercise.toEntity())
    }

    override suspend fun deleteExercise(id: String) {
        exerciseDao.deleteById(id)
    }

    override suspend fun getRoutineWithExercises(id: String): RoutineWithExercises? =
        routineDao.getWithExercises(id)?.toDomain()

    override suspend fun getAllRoutineNamesMap(): Map<String, String> =
        routineDao.getAllRoutines().associate { it.id to it.name }

    override suspend fun upsertRoutineWithPrescriptions(
        routine: Routine,
        prescriptions: List<RoutineExercise>,
    ) {
        routineDao.saveRoutineWithExercises(
            routine = routine.toEntity(),
            items = prescriptions.map { it.toEntity() },
        )
    }

    override suspend fun deleteRoutine(id: String) {
        routineDao.deleteRoutineById(id)
    }

    override suspend fun getSessionUpdatedAt(id: String): Long? =
        workoutDao.getSessionById(id)?.session?.updatedAt

    override suspend fun replaceCompletedSession(bundle: SerializedSessionBundle) {
        workoutDao.deleteSessionById(bundle.session.id)
        workoutDao.saveFullSession(
            session = bundle.session.toEntity(),
            entries = bundle.entries.map { it.entry.toEntity() },
            sets = bundle.entries.flatMap { entryBundle -> entryBundle.sets.map { it.toEntity() } },
        )
    }

    override suspend fun deleteSession(id: String) {
        workoutDao.deleteSessionById(id)
    }

    override suspend fun getMesocycle(id: String): Mesocycle? =
        mesocycleDao.getById(id)?.toDomain()

    override suspend fun upsertMesocycle(mesocycle: Mesocycle) {
        mesocycleDao.upsert(mesocycle.toEntity())
    }

    override suspend fun deleteMesocycle(id: String) {
        mesocycleDao.deleteById(id)
    }

    override suspend fun getBodyweightUpdatedAt(id: String): Long? =
        metricsDao.getBodyweightById(id)?.updatedAt

    override suspend fun upsertBodyweight(entry: BodyweightEntry) {
        metricsDao.upsertBodyweight(entry.toEntity())
    }

    override suspend fun deleteBodyweight(id: String) {
        metricsDao.deleteBodyweightById(id)
    }

    override suspend fun getMeasurementUpdatedAt(id: String): Long? =
        metricsDao.getMeasurementById(id)?.updatedAt

    override suspend fun upsertMeasurement(entry: BodyMeasurementEntry) {
        metricsDao.upsertMeasurement(entry.toEntity())
    }

    override suspend fun deleteMeasurement(id: String) {
        metricsDao.deleteMeasurementById(id)
    }

    override suspend fun getProfileRecord(id: String): LocalProfileRecord? =
        profileDao.getById(id)?.let {
            LocalProfileRecord(
                id = it.id,
                displayName = it.displayName,
                avatarUrl = it.avatarUrl,
                locale = it.locale,
                isTrainer = it.isTrainer,
                profileCreatedAt = it.profileCreatedAt,
                profileUpdatedAt = it.profileUpdatedAt,
                trainerBusinessName = it.trainerBusinessName,
                trainerBio = it.trainerBio,
                trainerBrandColor = it.trainerBrandColor,
                trainerCertificationsJson = it.trainerCertificationsJson,
                trainerCreatedAt = it.trainerCreatedAt,
                trainerUpdatedAt = it.trainerUpdatedAt,
            )
        }

    override suspend fun upsertProfile(profile: UserProfile) {
        val current = profileDao.getById(profile.id)
        val merged = if (current == null) {
            UserProfileEntity(
                id = profile.id,
                displayName = profile.displayName,
                avatarUrl = profile.avatarUrl,
                locale = profile.locale,
                isTrainer = profile.isTrainer,
                profileCreatedAt = profile.createdAt,
                profileUpdatedAt = profile.updatedAt,
            )
        } else {
            current.copy(
                displayName = profile.displayName,
                avatarUrl = profile.avatarUrl,
                locale = profile.locale,
                isTrainer = profile.isTrainer,
                profileCreatedAt = profile.createdAt,
                profileUpdatedAt = profile.updatedAt,
            )
        }
        profileDao.upsert(merged)
    }

    override suspend fun clearProfileFields(id: String) {
        val current = profileDao.getById(id) ?: return
        if (current.trainerUpdatedAt == null) {
            profileDao.deleteById(id)
        } else {
            profileDao.upsert(
                current.copy(
                    displayName = "",
                    avatarUrl = null,
                    locale = null,
                    isTrainer = false,
                    profileCreatedAt = 0L,
                    profileUpdatedAt = 0L,
                ),
            )
        }
    }

    override suspend fun upsertTrainerProfile(trainerProfile: TrainerProfile) {
        val current = profileDao.getById(trainerProfile.id)
        val merged = if (current == null) {
            UserProfileEntity(
                id = trainerProfile.id,
                displayName = "",
                trainerBusinessName = trainerProfile.businessName,
                trainerBio = trainerProfile.bio,
                trainerBrandColor = trainerProfile.brandColor,
                trainerCertificationsJson = trainerProfile.certificationsJson,
                trainerCreatedAt = trainerProfile.createdAt,
                trainerUpdatedAt = trainerProfile.updatedAt,
            )
        } else {
            current.copy(
                trainerBusinessName = trainerProfile.businessName,
                trainerBio = trainerProfile.bio,
                trainerBrandColor = trainerProfile.brandColor,
                trainerCertificationsJson = trainerProfile.certificationsJson,
                trainerCreatedAt = trainerProfile.createdAt,
                trainerUpdatedAt = trainerProfile.updatedAt,
            )
        }
        profileDao.upsert(merged)
    }

    override suspend fun clearTrainerProfileFields(id: String) {
        val current = profileDao.getById(id) ?: return
        if (current.profileUpdatedAt == 0L && current.displayName.isEmpty()) {
            profileDao.deleteById(id)
        } else {
            profileDao.upsert(
                current.copy(
                    trainerBusinessName = null,
                    trainerBio = null,
                    trainerBrandColor = null,
                    trainerCertificationsJson = null,
                    trainerCreatedAt = null,
                    trainerUpdatedAt = null,
                ),
            )
        }
    }
}
