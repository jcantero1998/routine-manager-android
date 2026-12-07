package com.forge.workout.data.sync

import com.forge.workout.data.auth.SyncMetadataStorage
import com.forge.workout.data.auth.TrainerProfile
import com.forge.workout.data.auth.UserProfile
import com.forge.workout.data.local.ForgeDatabase
import com.forge.workout.data.local.toDomain
import com.forge.workout.data.repository.ImageStorageManager

class InitialSyncSeeder(
    private val db: ForgeDatabase,
    private val outboxStore: SyncOutboxStore,
    private val metadataStorage: SyncMetadataStorage,
    private val imageStorageManager: ImageStorageManager? = null,
) {
    suspend fun seedIfNeeded(userId: String) {
        if (userId in metadataStorage.getSeededUsers()) return
        forceSeed(userId)
        metadataStorage.markUserSeeded(userId)
    }

    suspend fun forceSeed(userId: String) {
        val exerciseDao = db.exerciseDao()
        val routineDao = db.routineDao()
        val workoutDao = db.workoutDao()
        val metricsDao = db.metricsDao()
        val mesocycleDao = db.mesocycleDao()
        val profileDao = db.userProfileDao()
        val tombstoneDao = db.syncTombstoneDao()

        val liveKeys = HashSet<String>()

        // 1. Exercises
        val exercises = exerciseDao.getAll().map { it.toDomain() }
        for (ex in exercises) {
            liveKeys += outboxKey(SyncTable.EXERCISES, ex.id)
            val encodedImages = if (imageStorageManager != null && ex.imagePaths.isNotEmpty()) {
                ex.imagePaths.take(3).mapNotNull { path ->
                    imageStorageManager.encodeSyncThumbnailDataUrl(path)
                }
            } else {
                emptyList()
            }
            outboxStore.enqueue(
                table = SyncTable.EXERCISES,
                entityId = ex.id,
                op = SyncOutboxStore.OP_UPSERT,
                payloadJson = PwaSyncCodec.encodeExercise(ex, encodedImages = encodedImages).toString(),
                updatedAt = ex.updatedAt,
            )
        }

        // 2. Routines
        val routinesWithRx = routineDao.getAllWithExercises()
        for (rweEntity in routinesWithRx) {
            val domain = rweEntity.toDomain()
            liveKeys += outboxKey(SyncTable.ROUTINES, domain.routine.id)
            outboxStore.enqueue(
                table = SyncTable.ROUTINES,
                entityId = domain.routine.id,
                op = SyncOutboxStore.OP_UPSERT,
                payloadJson = PwaSyncCodec.encodeRoutine(domain).toString(),
                updatedAt = domain.routine.updatedAt,
            )
        }

        // 3. Mesocycles
        val mesocycles = mesocycleDao.getAll().map { it.toDomain() }
        for (meso in mesocycles) {
            liveKeys += outboxKey(SyncTable.MESOCYCLES, meso.id)
            outboxStore.enqueue(
                table = SyncTable.MESOCYCLES,
                entityId = meso.id,
                op = SyncOutboxStore.OP_UPSERT,
                payloadJson = PwaSyncCodec.encodeMesocycle(meso).toString(),
                updatedAt = meso.updatedAt,
            )
        }

        // 4. Completed sessions only
        val completedSessions = workoutDao.getCompletedSessions().map { it.toDomain() }
        for (details in completedSessions) {
            liveKeys += outboxKey(SyncTable.SESSIONS, details.session.id)
            outboxStore.enqueue(
                table = SyncTable.SESSIONS,
                entityId = details.session.id,
                op = SyncOutboxStore.OP_UPSERT,
                payloadJson = PwaSyncCodec.encodeSession(details).toString(),
                updatedAt = details.session.updatedAt,
            )
        }

        // 5. Bodyweight
        val bodyweights = metricsDao.getAllBodyweight().map { it.toDomain() }
        for (bw in bodyweights) {
            liveKeys += outboxKey(SyncTable.BODYWEIGHT, bw.id)
            outboxStore.enqueue(
                table = SyncTable.BODYWEIGHT,
                entityId = bw.id,
                op = SyncOutboxStore.OP_UPSERT,
                payloadJson = PwaSyncCodec.encodeBodyweight(bw).toString(),
                updatedAt = bw.updatedAt,
            )
        }

        // 6. Body measurements
        val measurements = metricsDao.getAllMeasurements().map { it.toDomain() }
        for (m in measurements) {
            liveKeys += outboxKey(SyncTable.MEASUREMENTS, m.id)
            outboxStore.enqueue(
                table = SyncTable.MEASUREMENTS,
                entityId = m.id,
                op = SyncOutboxStore.OP_UPSERT,
                payloadJson = PwaSyncCodec.encodeMeasurement(m).toString(),
                updatedAt = m.updatedAt,
            )
        }

        // 7 & 8. Profile & TrainerProfile for current user
        val profileEntity = profileDao.getById(userId)
        if (profileEntity != null) {
            if (profileEntity.profileUpdatedAt > 0L || profileEntity.displayName.isNotEmpty()) {
                val profile = UserProfile(
                    id = profileEntity.id,
                    displayName = profileEntity.displayName,
                    avatarUrl = profileEntity.avatarUrl,
                    locale = profileEntity.locale,
                    isTrainer = profileEntity.isTrainer,
                    createdAt = profileEntity.profileCreatedAt,
                    updatedAt = profileEntity.profileUpdatedAt,
                )
                liveKeys += outboxKey(SyncTable.PROFILES, profile.id)
                outboxStore.enqueue(
                    table = SyncTable.PROFILES,
                    entityId = profile.id,
                    op = SyncOutboxStore.OP_UPSERT,
                    payloadJson = PwaSyncCodec.encodeProfile(profile).toString(),
                    updatedAt = profile.updatedAt,
                )
            }
            if (profileEntity.trainerUpdatedAt != null) {
                val tp = TrainerProfile(
                    id = profileEntity.id,
                    businessName = profileEntity.trainerBusinessName.orEmpty(),
                    bio = profileEntity.trainerBio.orEmpty(),
                    brandColor = profileEntity.trainerBrandColor,
                    certificationsJson = profileEntity.trainerCertificationsJson ?: "[]",
                    createdAt = profileEntity.trainerCreatedAt ?: profileEntity.trainerUpdatedAt,
                    updatedAt = profileEntity.trainerUpdatedAt,
                )
                liveKeys += outboxKey(SyncTable.TRAINER_PROFILES, tp.id)
                outboxStore.enqueue(
                    table = SyncTable.TRAINER_PROFILES,
                    entityId = tp.id,
                    op = SyncOutboxStore.OP_UPSERT,
                    payloadJson = PwaSyncCodec.encodeTrainerProfile(tp).toString(),
                    updatedAt = tp.updatedAt,
                )
            }
        }

        // 9. Existing tombstones (not superseded by recreated live entities)
        val tombstones = tombstoneDao.getAll()
        for (tomb in tombstones) {
            val table = SyncTable.fromWireName(tomb.tableName) ?: continue
            val key = outboxKey(table, tomb.entityId)
            if (key in liveKeys) continue
            outboxStore.enqueue(
                table = table,
                entityId = tomb.entityId,
                op = SyncOutboxStore.OP_DELETE,
                payloadJson = PwaSyncCodec.minimalTombstone(
                    id = tomb.entityId,
                    createdAt = tomb.updatedAt,
                    updatedAt = tomb.updatedAt,
                    deletedAt = tomb.deletedAt,
                ),
                updatedAt = tomb.updatedAt,
                deletedAt = tomb.deletedAt,
            )
        }
    }
}
