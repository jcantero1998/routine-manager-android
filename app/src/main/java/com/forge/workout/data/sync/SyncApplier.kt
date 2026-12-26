package com.forge.workout.data.sync

import com.forge.workout.data.auth.TrainerProfile
import com.forge.workout.data.auth.UserProfile
import com.forge.workout.data.backup.SerializedSessionBundle
import com.forge.workout.domain.model.BodyMeasurementEntry
import com.forge.workout.domain.model.BodyweightEntry
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.RoutineWithExercises

enum class SyncApplyOutcome {
    APPLIED,
    SKIPPED_STALE,
}

data class SyncTombstoneRecord(
    val table: SyncTable,
    val entityId: String,
    val deletedAt: Long,
    val updatedAt: Long,
)

data class LocalProfileRecord(
    val id: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val locale: String? = null,
    val isTrainer: Boolean = false,
    val profileCreatedAt: Long = 0L,
    val profileUpdatedAt: Long = 0L,
    val trainerBusinessName: String? = null,
    val trainerBio: String? = null,
    val trainerBrandColor: String? = null,
    val trainerCertificationsJson: String? = null,
    val trainerCreatedAt: Long? = null,
    val trainerUpdatedAt: Long? = null,
)

interface SyncApplierBackend {
    suspend fun <T> inTransaction(block: suspend () -> T): T

    suspend fun getTombstone(table: SyncTable, entityId: String): SyncTombstoneRecord?
    suspend fun upsertTombstone(record: SyncTombstoneRecord)
    suspend fun deleteTombstone(table: SyncTable, entityId: String)

    suspend fun getOutboxItem(key: String): SyncOutboxItem?
    suspend fun deleteOutboxKey(key: String)
    suspend fun markOutboxConflict(key: String, error: String)

    suspend fun getExercise(id: String): Exercise?
    suspend fun getAllExercisesMap(): Map<String, Exercise>
    suspend fun upsertExercise(exercise: Exercise)
    suspend fun deleteExercise(id: String)

    suspend fun getRoutineWithExercises(id: String): RoutineWithExercises?
    suspend fun getAllRoutineNamesMap(): Map<String, String>
    suspend fun upsertRoutineWithPrescriptions(routine: Routine, prescriptions: List<RoutineExercise>)
    suspend fun deleteRoutine(id: String)

    suspend fun getSessionUpdatedAt(id: String): Long?
    suspend fun replaceCompletedSession(bundle: SerializedSessionBundle)
    suspend fun deleteSession(id: String)

    suspend fun getMesocycle(id: String): Mesocycle?
    suspend fun upsertMesocycle(mesocycle: Mesocycle)
    suspend fun deleteMesocycle(id: String)

    suspend fun getBodyweightUpdatedAt(id: String): Long?
    suspend fun upsertBodyweight(entry: BodyweightEntry)
    suspend fun deleteBodyweight(id: String)

    suspend fun getMeasurementUpdatedAt(id: String): Long?
    suspend fun upsertMeasurement(entry: BodyMeasurementEntry)
    suspend fun deleteMeasurement(id: String)

    suspend fun getProfileRecord(id: String): LocalProfileRecord?
    suspend fun upsertProfile(profile: UserProfile)
    suspend fun clearProfileFields(id: String)
    suspend fun upsertTrainerProfile(trainerProfile: TrainerProfile)
    suspend fun clearTrainerProfileFields(id: String)
}

class SyncApplier(
    private val backend: SyncApplierBackend,
    private val imageImporter: ((String) -> String?)? = null,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {
    suspend fun applyRow(table: SyncTable, row: RemoteRow): SyncApplyOutcome =
        applyBatch(table, listOf(row)).firstOrNull() ?: SyncApplyOutcome.SKIPPED_STALE

    suspend fun applyBatch(table: SyncTable, rows: List<RemoteRow>): List<SyncApplyOutcome> {
        if (rows.isEmpty()) return emptyList()
        return backend.inTransaction {
            val exercisesMap: MutableMap<String, Exercise>? =
                if (table == SyncTable.ROUTINES || table == SyncTable.SESSIONS) {
                    backend.getAllExercisesMap().toMutableMap()
                } else {
                    null
                }
            val routineNamesMap: Map<String, String>? =
                if (table == SyncTable.SESSIONS) {
                    backend.getAllRoutineNamesMap()
                } else {
                    null
                }

            rows.map { row ->
                applySingleInTransaction(
                    table = table,
                    row = row,
                    exercisesMap = exercisesMap,
                    routineNamesMap = routineNamesMap ?: emptyMap(),
                )
            }
        }
    }

    private suspend fun applySingleInTransaction(
        table: SyncTable,
        row: RemoteRow,
        exercisesMap: MutableMap<String, Exercise>?,
        routineNamesMap: Map<String, String>,
    ): SyncApplyOutcome {
        val envelope = PwaSyncCodec.extractEnvelope(row.dataJson)
        val remoteUpdatedAt = if (row.updatedAt > 0L) row.updatedAt else (envelope?.updatedAt ?: 0L)
        val remoteDeletedAt = row.deletedAt ?: envelope?.deletedAt

        // Reject far-future remote timestamps so a skewed/malicious client cannot poison LWW.
        if (remoteUpdatedAt > nowMs() + MAX_FUTURE_SKEW_MS) {
            return SyncApplyOutcome.SKIPPED_STALE
        }

        val key = outboxKey(table, row.id)
        val outbox = backend.getOutboxItem(key)
        val tombstone = backend.getTombstone(table, row.id)
        val localUpdatedAt = readLocalEntityUpdatedAt(table, row.id)

        val localMax = maxOf(
            localUpdatedAt ?: 0L,
            tombstone?.updatedAt ?: 0L,
            outbox?.updatedAt ?: 0L,
        )

        if (localMax >= remoteUpdatedAt) {
            return SyncApplyOutcome.SKIPPED_STALE
        }

        if (remoteDeletedAt != null) {
            deleteLocalEntity(table, row.id)
            backend.upsertTombstone(
                SyncTombstoneRecord(
                    table = table,
                    entityId = row.id,
                    deletedAt = remoteDeletedAt,
                    updatedAt = remoteUpdatedAt,
                ),
            )
            if (outbox != null) {
                if (outbox.op == SyncOutboxStore.OP_DELETE) {
                    backend.deleteOutboxKey(key)
                } else {
                    backend.markOutboxConflict(key, CONFLICT_REMOTE_NEWER)
                }
            }
            return SyncApplyOutcome.APPLIED
        }

        // Remote upsert / restore
        val applied = applyUpsertPayload(
            table = table,
            row = row,
            remoteUpdatedAt = remoteUpdatedAt,
            exercisesMap = exercisesMap,
            routineNamesMap = routineNamesMap,
        )
        if (!applied) {
            return SyncApplyOutcome.SKIPPED_STALE
        }

        if (tombstone != null) {
            backend.deleteTombstone(table, row.id)
        }
        if (outbox != null) {
            backend.markOutboxConflict(key, CONFLICT_REMOTE_NEWER)
        }
        return SyncApplyOutcome.APPLIED
    }

    private suspend fun applyUpsertPayload(
        table: SyncTable,
        row: RemoteRow,
        remoteUpdatedAt: Long,
        exercisesMap: MutableMap<String, Exercise>?,
        routineNamesMap: Map<String, String>,
    ): Boolean {
        return when (table) {
            SyncTable.EXERCISES -> {
                val decoded = PwaSyncCodec.decodeExercise(row.dataJson, fallbackUpdatedAt = remoteUpdatedAt)
                    ?: return false
                val remoteImages = PwaSyncCodec.extractRemoteImages(row.dataJson)
                val materializedImages = remoteImages.mapNotNull { item ->
                    if (item.startsWith("https://", ignoreCase = true)) {
                        item
                    } else {
                        imageImporter?.invoke(item)
                    }
                }.distinct()
                val existing = backend.getExercise(decoded.id)
                val mergedImagePaths = when {
                    materializedImages.isNotEmpty() -> materializedImages
                    existing != null && existing.imagePaths.isNotEmpty() -> existing.imagePaths
                    else -> decoded.imagePaths
                }
                val normalized = decoded.copy(
                    imagePaths = mergedImagePaths,
                    updatedAt = maxOf(decoded.updatedAt, remoteUpdatedAt),
                )
                backend.upsertExercise(normalized)
                true
            }

            SyncTable.ROUTINES -> {
                val exMap = exercisesMap ?: backend.getAllExercisesMap()
                val existingRwe = backend.getRoutineWithExercises(row.id)
                val existingPrescriptions = existingRwe?.items?.map { it.prescription }.orEmpty()
                val decoded = PwaSyncCodec.decodeRoutine(
                    obj = row.dataJson,
                    exercisesById = exMap,
                    existingPrescriptions = existingPrescriptions,
                    fallbackUpdatedAt = remoteUpdatedAt,
                ) ?: return false

                // Strictly guard foreign-key reference to exercises.id.
                val fkSafePrescriptions = decoded.prescriptions
                    .filter { it.exerciseId in exMap }
                    .mapIndexed { idx, rx -> rx.copy(position = idx) }
                val normalizedRoutine = decoded.routine.copy(
                    updatedAt = maxOf(decoded.routine.updatedAt, remoteUpdatedAt),
                )
                backend.upsertRoutineWithPrescriptions(normalizedRoutine, fkSafePrescriptions)
                true
            }

            SyncTable.MESOCYCLES -> {
                val decoded = PwaSyncCodec.decodeMesocycle(row.dataJson, fallbackUpdatedAt = remoteUpdatedAt)
                    ?: return false
                val normalized = decoded.copy(
                    updatedAt = maxOf(decoded.updatedAt, remoteUpdatedAt),
                )
                backend.upsertMesocycle(normalized)
                true
            }

            SyncTable.SESSIONS -> {
                val exMap = exercisesMap ?: backend.getAllExercisesMap()
                val decoded = PwaSyncCodec.decodeSession(
                    obj = row.dataJson,
                    routineNamesById = routineNamesMap,
                    exercisesById = exMap,
                    fallbackUpdatedAt = remoteUpdatedAt,
                ) ?: return false
                val normalized = decoded.copy(
                    session = decoded.session.copy(
                        updatedAt = maxOf(decoded.session.updatedAt, remoteUpdatedAt),
                    ),
                )
                backend.replaceCompletedSession(normalized)
                true
            }

            SyncTable.BODYWEIGHT -> {
                val decoded = PwaSyncCodec.decodeBodyweight(row.dataJson, fallbackUpdatedAt = remoteUpdatedAt)
                    ?: return false
                val normalized = decoded.copy(
                    updatedAt = maxOf(decoded.updatedAt, remoteUpdatedAt),
                )
                backend.upsertBodyweight(normalized)
                true
            }

            SyncTable.MEASUREMENTS -> {
                val decoded = PwaSyncCodec.decodeMeasurement(row.dataJson, fallbackUpdatedAt = remoteUpdatedAt)
                    ?: return false
                val normalized = decoded.copy(
                    updatedAt = maxOf(decoded.updatedAt, remoteUpdatedAt),
                )
                backend.upsertMeasurement(normalized)
                true
            }

            SyncTable.PROFILES -> {
                val decoded = PwaSyncCodec.decodeProfile(row.dataJson, fallbackUpdatedAt = remoteUpdatedAt)
                    ?: return false
                val normalized = decoded.copy(
                    updatedAt = maxOf(decoded.updatedAt, remoteUpdatedAt),
                )
                backend.upsertProfile(normalized)
                true
            }

            SyncTable.TRAINER_PROFILES -> {
                val decoded = PwaSyncCodec.decodeTrainerProfile(row.dataJson, fallbackUpdatedAt = remoteUpdatedAt)
                    ?: return false
                val normalized = decoded.copy(
                    updatedAt = maxOf(decoded.updatedAt, remoteUpdatedAt),
                )
                backend.upsertTrainerProfile(normalized)
                true
            }
        }
    }

    private suspend fun readLocalEntityUpdatedAt(table: SyncTable, entityId: String): Long? =
        when (table) {
            SyncTable.EXERCISES -> backend.getExercise(entityId)?.updatedAt
            SyncTable.ROUTINES -> backend.getRoutineWithExercises(entityId)?.routine?.updatedAt
            SyncTable.MESOCYCLES -> backend.getMesocycle(entityId)?.updatedAt
            SyncTable.SESSIONS -> backend.getSessionUpdatedAt(entityId)
            SyncTable.BODYWEIGHT -> backend.getBodyweightUpdatedAt(entityId)
            SyncTable.MEASUREMENTS -> backend.getMeasurementUpdatedAt(entityId)
            SyncTable.PROFILES -> backend.getProfileRecord(entityId)?.profileUpdatedAt?.takeIf { it > 0L }
            SyncTable.TRAINER_PROFILES -> backend.getProfileRecord(entityId)?.trainerUpdatedAt
        }

    private suspend fun deleteLocalEntity(table: SyncTable, entityId: String) {
        when (table) {
            SyncTable.EXERCISES -> backend.deleteExercise(entityId)
            SyncTable.ROUTINES -> backend.deleteRoutine(entityId)
            SyncTable.MESOCYCLES -> backend.deleteMesocycle(entityId)
            SyncTable.SESSIONS -> backend.deleteSession(entityId)
            SyncTable.BODYWEIGHT -> backend.deleteBodyweight(entityId)
            SyncTable.MEASUREMENTS -> backend.deleteMeasurement(entityId)
            SyncTable.PROFILES -> backend.clearProfileFields(entityId)
            SyncTable.TRAINER_PROFILES -> backend.clearTrainerProfileFields(entityId)
        }
    }

    companion object {
        const val MAX_FUTURE_SKEW_MS = 24L * 60L * 60L * 1000L
    }
}
