package com.forge.workout.data.sync

import com.forge.workout.data.auth.TrainerProfile
import com.forge.workout.data.auth.UserProfile
import com.forge.workout.data.local.ForgeDatabase
import com.forge.workout.data.local.SyncTombstoneEntity
import com.forge.workout.data.repository.ImageStorageManager
import com.forge.workout.domain.model.BodyMeasurementEntry
import com.forge.workout.domain.model.BodyweightEntry
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.model.WorkoutSessionWithDetails

interface SyncMutationHook {
    suspend fun onExerciseUpserted(exercise: Exercise)
    suspend fun onExercisesUpserted(exercises: List<Exercise>)
    suspend fun onExerciseDeleted(id: String, deletedSnapshot: Exercise? = null, updatedAt: Long = System.currentTimeMillis())

    suspend fun onRoutineUpserted(routine: RoutineWithExercises)
    suspend fun onRoutinesUpserted(routines: List<RoutineWithExercises>)
    suspend fun onRoutineDeleted(id: String, deletedSnapshot: RoutineWithExercises? = null, updatedAt: Long = System.currentTimeMillis())

    suspend fun onCompletedSessionUpserted(session: WorkoutSessionWithDetails)
    suspend fun onCompletedSessionDeleted(id: String, deletedSnapshot: WorkoutSessionWithDetails? = null, updatedAt: Long = System.currentTimeMillis())

    suspend fun onMesocycleUpserted(mesocycle: Mesocycle)
    suspend fun onMesocyclesUpserted(mesocycles: List<Mesocycle>)
    suspend fun onMesocycleDeleted(id: String, deletedSnapshot: Mesocycle? = null, updatedAt: Long = System.currentTimeMillis())

    suspend fun onBodyweightUpserted(entry: BodyweightEntry)
    suspend fun onBodyweightDeleted(id: String, deletedSnapshot: BodyweightEntry? = null, updatedAt: Long = System.currentTimeMillis())

    suspend fun onMeasurementUpserted(entry: BodyMeasurementEntry)
    suspend fun onMeasurementDeleted(id: String, deletedSnapshot: BodyMeasurementEntry? = null, updatedAt: Long = System.currentTimeMillis())

    suspend fun onProfileUpserted(profile: UserProfile)
    suspend fun onTrainerProfileUpserted(trainerProfile: TrainerProfile)
    suspend fun onTrainerProfileDeleted(
        id: String,
        deletedSnapshot: TrainerProfile? = null,
        updatedAt: Long = System.currentTimeMillis(),
    )
}

object NoOpSyncMutationHook : SyncMutationHook {
    override suspend fun onExerciseUpserted(exercise: Exercise) = Unit
    override suspend fun onExercisesUpserted(exercises: List<Exercise>) = Unit
    override suspend fun onExerciseDeleted(id: String, deletedSnapshot: Exercise?, updatedAt: Long) = Unit
    override suspend fun onRoutineUpserted(routine: RoutineWithExercises) = Unit
    override suspend fun onRoutinesUpserted(routines: List<RoutineWithExercises>) = Unit
    override suspend fun onRoutineDeleted(id: String, deletedSnapshot: RoutineWithExercises?, updatedAt: Long) = Unit
    override suspend fun onCompletedSessionUpserted(session: WorkoutSessionWithDetails) = Unit
    override suspend fun onCompletedSessionDeleted(id: String, deletedSnapshot: WorkoutSessionWithDetails?, updatedAt: Long) = Unit
    override suspend fun onMesocycleUpserted(mesocycle: Mesocycle) = Unit
    override suspend fun onMesocyclesUpserted(mesocycles: List<Mesocycle>) = Unit
    override suspend fun onMesocycleDeleted(id: String, deletedSnapshot: Mesocycle?, updatedAt: Long) = Unit
    override suspend fun onBodyweightUpserted(entry: BodyweightEntry) = Unit
    override suspend fun onBodyweightDeleted(id: String, deletedSnapshot: BodyweightEntry?, updatedAt: Long) = Unit
    override suspend fun onMeasurementUpserted(entry: BodyMeasurementEntry) = Unit
    override suspend fun onMeasurementDeleted(id: String, deletedSnapshot: BodyMeasurementEntry?, updatedAt: Long) = Unit
    override suspend fun onProfileUpserted(profile: UserProfile) = Unit
    override suspend fun onTrainerProfileUpserted(trainerProfile: TrainerProfile) = Unit
    override suspend fun onTrainerProfileDeleted(id: String, deletedSnapshot: TrainerProfile?, updatedAt: Long) = Unit
}

class DefaultSyncMutationHook(
    private val db: ForgeDatabase,
    private val outboxStore: SyncOutboxStore,
    private val shouldCaptureOutbox: () -> Boolean = { true },
    private val notifyChange: () -> Unit,
    private val imageStorageManager: ImageStorageManager? = null,
) : SyncMutationHook {

    private val tombstoneDao = db.syncTombstoneDao()

    private fun encodeExercisePayload(exercise: Exercise, deletedAt: Long? = null): String {
        val encodedImages = if (deletedAt == null && imageStorageManager != null && exercise.imagePaths.isNotEmpty()) {
            exercise.imagePaths.take(3).mapNotNull { path ->
                imageStorageManager.encodeSyncThumbnailDataUrl(path)
            }
        } else {
            emptyList()
        }
        return PwaSyncCodec.encodeExercise(
            ex = exercise,
            deletedAt = deletedAt,
            encodedImages = encodedImages,
        ).toString()
    }

    private fun triggerNotifyIfCapturing() {
        if (shouldCaptureOutbox()) {
            notifyChange()
        }
    }

    override suspend fun onExerciseUpserted(exercise: Exercise) {
        enqueueUpsert(
            table = SyncTable.EXERCISES,
            entityId = exercise.id,
            updatedAt = exercise.updatedAt,
            payloadJson = encodeExercisePayload(exercise),
        )
        triggerNotifyIfCapturing()
    }

    override suspend fun onExercisesUpserted(exercises: List<Exercise>) {
        if (exercises.isEmpty()) return
        for (exercise in exercises) {
            enqueueUpsert(
                table = SyncTable.EXERCISES,
                entityId = exercise.id,
                updatedAt = exercise.updatedAt,
                payloadJson = encodeExercisePayload(exercise),
            )
        }
        triggerNotifyIfCapturing()
    }

    override suspend fun onExerciseDeleted(
        id: String,
        deletedSnapshot: Exercise?,
        updatedAt: Long,
    ) {
        val payloadJson = if (deletedSnapshot != null) {
            PwaSyncCodec.encodeExercise(deletedSnapshot.copy(updatedAt = updatedAt), deletedAt = updatedAt).toString()
        } else {
            PwaSyncCodec.minimalTombstone(id = id, createdAt = updatedAt, updatedAt = updatedAt, deletedAt = updatedAt)
        }
        enqueueDelete(SyncTable.EXERCISES, id, updatedAt, payloadJson)
        triggerNotifyIfCapturing()
    }

    override suspend fun onRoutineUpserted(routine: RoutineWithExercises) {
        enqueueUpsert(
            table = SyncTable.ROUTINES,
            entityId = routine.routine.id,
            updatedAt = routine.routine.updatedAt,
            payloadJson = PwaSyncCodec.encodeRoutine(routine).toString(),
        )
        triggerNotifyIfCapturing()
    }

    override suspend fun onRoutinesUpserted(routines: List<RoutineWithExercises>) {
        if (routines.isEmpty()) return
        for (routine in routines) {
            enqueueUpsert(
                table = SyncTable.ROUTINES,
                entityId = routine.routine.id,
                updatedAt = routine.routine.updatedAt,
                payloadJson = PwaSyncCodec.encodeRoutine(routine).toString(),
            )
        }
        triggerNotifyIfCapturing()
    }

    override suspend fun onRoutineDeleted(
        id: String,
        deletedSnapshot: RoutineWithExercises?,
        updatedAt: Long,
    ) {
        val payloadJson = if (deletedSnapshot != null) {
            PwaSyncCodec.encodeRoutine(
                deletedSnapshot.copy(routine = deletedSnapshot.routine.copy(updatedAt = updatedAt)),
                deletedAt = updatedAt,
            ).toString()
        } else {
            PwaSyncCodec.minimalTombstone(id = id, createdAt = updatedAt, updatedAt = updatedAt, deletedAt = updatedAt)
        }
        enqueueDelete(SyncTable.ROUTINES, id, updatedAt, payloadJson)
        triggerNotifyIfCapturing()
    }

    override suspend fun onCompletedSessionUpserted(session: WorkoutSessionWithDetails) {
        if (session.session.status != SessionStatus.COMPLETED) return
        enqueueUpsert(
            table = SyncTable.SESSIONS,
            entityId = session.session.id,
            updatedAt = session.session.updatedAt,
            payloadJson = PwaSyncCodec.encodeSession(session).toString(),
        )
        triggerNotifyIfCapturing()
    }

    override suspend fun onCompletedSessionDeleted(
        id: String,
        deletedSnapshot: WorkoutSessionWithDetails?,
        updatedAt: Long,
    ) {
        if (deletedSnapshot != null && deletedSnapshot.session.status != SessionStatus.COMPLETED) return
        val payloadJson = if (deletedSnapshot != null) {
            PwaSyncCodec.encodeSession(
                deletedSnapshot.copy(session = deletedSnapshot.session.copy(updatedAt = updatedAt)),
                deletedAt = updatedAt,
            ).toString()
        } else {
            PwaSyncCodec.minimalTombstone(id = id, createdAt = updatedAt, updatedAt = updatedAt, deletedAt = updatedAt)
        }
        enqueueDelete(SyncTable.SESSIONS, id, updatedAt, payloadJson)
        triggerNotifyIfCapturing()
    }

    override suspend fun onMesocycleUpserted(mesocycle: Mesocycle) {
        enqueueUpsert(
            table = SyncTable.MESOCYCLES,
            entityId = mesocycle.id,
            updatedAt = mesocycle.updatedAt,
            payloadJson = PwaSyncCodec.encodeMesocycle(mesocycle).toString(),
        )
        triggerNotifyIfCapturing()
    }

    override suspend fun onMesocyclesUpserted(mesocycles: List<Mesocycle>) {
        if (mesocycles.isEmpty()) return
        for (meso in mesocycles) {
            enqueueUpsert(
                table = SyncTable.MESOCYCLES,
                entityId = meso.id,
                updatedAt = meso.updatedAt,
                payloadJson = PwaSyncCodec.encodeMesocycle(meso).toString(),
            )
        }
        triggerNotifyIfCapturing()
    }

    override suspend fun onMesocycleDeleted(
        id: String,
        deletedSnapshot: Mesocycle?,
        updatedAt: Long,
    ) {
        val payloadJson = if (deletedSnapshot != null) {
            PwaSyncCodec.encodeMesocycle(deletedSnapshot.copy(updatedAt = updatedAt), deletedAt = updatedAt).toString()
        } else {
            PwaSyncCodec.minimalTombstone(id = id, createdAt = updatedAt, updatedAt = updatedAt, deletedAt = updatedAt)
        }
        enqueueDelete(SyncTable.MESOCYCLES, id, updatedAt, payloadJson)
        triggerNotifyIfCapturing()
    }

    override suspend fun onBodyweightUpserted(entry: BodyweightEntry) {
        enqueueUpsert(
            table = SyncTable.BODYWEIGHT,
            entityId = entry.id,
            updatedAt = entry.updatedAt,
            payloadJson = PwaSyncCodec.encodeBodyweight(entry).toString(),
        )
        triggerNotifyIfCapturing()
    }

    override suspend fun onBodyweightDeleted(
        id: String,
        deletedSnapshot: BodyweightEntry?,
        updatedAt: Long,
    ) {
        val payloadJson = if (deletedSnapshot != null) {
            PwaSyncCodec.encodeBodyweight(deletedSnapshot.copy(updatedAt = updatedAt), deletedAt = updatedAt).toString()
        } else {
            PwaSyncCodec.minimalTombstone(id = id, createdAt = updatedAt, updatedAt = updatedAt, deletedAt = updatedAt)
        }
        enqueueDelete(SyncTable.BODYWEIGHT, id, updatedAt, payloadJson)
        triggerNotifyIfCapturing()
    }

    override suspend fun onMeasurementUpserted(entry: BodyMeasurementEntry) {
        enqueueUpsert(
            table = SyncTable.MEASUREMENTS,
            entityId = entry.id,
            updatedAt = entry.updatedAt,
            payloadJson = PwaSyncCodec.encodeMeasurement(entry).toString(),
        )
        triggerNotifyIfCapturing()
    }

    override suspend fun onMeasurementDeleted(
        id: String,
        deletedSnapshot: BodyMeasurementEntry?,
        updatedAt: Long,
    ) {
        val payloadJson = if (deletedSnapshot != null) {
            PwaSyncCodec.encodeMeasurement(deletedSnapshot.copy(updatedAt = updatedAt), deletedAt = updatedAt).toString()
        } else {
            PwaSyncCodec.minimalTombstone(id = id, createdAt = updatedAt, updatedAt = updatedAt, deletedAt = updatedAt)
        }
        enqueueDelete(SyncTable.MEASUREMENTS, id, updatedAt, payloadJson)
        triggerNotifyIfCapturing()
    }

    override suspend fun onProfileUpserted(profile: UserProfile) {
        enqueueUpsert(
            table = SyncTable.PROFILES,
            entityId = profile.id,
            updatedAt = profile.updatedAt,
            payloadJson = PwaSyncCodec.encodeProfile(profile).toString(),
        )
        triggerNotifyIfCapturing()
    }

    override suspend fun onTrainerProfileUpserted(trainerProfile: TrainerProfile) {
        enqueueUpsert(
            table = SyncTable.TRAINER_PROFILES,
            entityId = trainerProfile.id,
            updatedAt = trainerProfile.updatedAt,
            payloadJson = PwaSyncCodec.encodeTrainerProfile(trainerProfile).toString(),
        )
        triggerNotifyIfCapturing()
    }

    override suspend fun onTrainerProfileDeleted(
        id: String,
        deletedSnapshot: TrainerProfile?,
        updatedAt: Long,
    ) {
        val payloadJson = if (deletedSnapshot != null) {
            PwaSyncCodec.encodeTrainerProfile(
                deletedSnapshot.copy(updatedAt = updatedAt),
                deletedAt = updatedAt,
            ).toString()
        } else {
            PwaSyncCodec.minimalTombstone(id = id, createdAt = updatedAt, updatedAt = updatedAt, deletedAt = updatedAt)
        }
        enqueueDelete(SyncTable.TRAINER_PROFILES, id, updatedAt, payloadJson)
        triggerNotifyIfCapturing()
    }

    private suspend fun enqueueUpsert(
        table: SyncTable,
        entityId: String,
        updatedAt: Long,
        payloadJson: String,
    ) {
        tombstoneDao.deleteByKey(outboxKey(table, entityId))
        if (!shouldCaptureOutbox()) return
        outboxStore.enqueue(
            table = table,
            entityId = entityId,
            op = SyncOutboxStore.OP_UPSERT,
            payloadJson = payloadJson,
            updatedAt = updatedAt,
            deletedAt = null,
        )
    }

    private suspend fun enqueueDelete(
        table: SyncTable,
        entityId: String,
        updatedAt: Long,
        payloadJson: String,
    ) {
        val key = outboxKey(table, entityId)
        tombstoneDao.upsert(
            SyncTombstoneEntity(
                tombstoneKey = key,
                tableName = table.wireName,
                entityId = entityId,
                deletedAt = updatedAt,
                updatedAt = updatedAt,
            ),
        )
        if (!shouldCaptureOutbox()) return
        outboxStore.enqueue(
            table = table,
            entityId = entityId,
            op = SyncOutboxStore.OP_DELETE,
            payloadJson = payloadJson,
            updatedAt = updatedAt,
            deletedAt = updatedAt,
        )
    }
}
