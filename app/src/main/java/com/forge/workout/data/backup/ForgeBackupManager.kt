package com.forge.workout.data.backup

import androidx.room.withTransaction
import com.forge.workout.data.local.ForgeDatabase
import com.forge.workout.data.local.toDomain
import com.forge.workout.data.local.toEntity
import com.forge.workout.data.preferences.SettingsRepository
import com.forge.workout.data.repository.ImageStorageManager
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.BodyMeasurementEntry
import com.forge.workout.domain.model.BodyweightEntry
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.WorkoutSession
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class SerializedSessionBundle(
    val session: WorkoutSession,
    val entries: List<SerializedEntryBundle>,
)

@Serializable
data class SerializedEntryBundle(
    val entry: SessionEntry,
    val sets: List<LoggedSet>,
)

@Serializable
data class ForgeBackupPayload(
    val format: String = FORMAT_ID,
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAt: Long = System.currentTimeMillis(),
    val settings: AppSettings = AppSettings(),
    val exercises: List<Exercise> = emptyList(),
    val routines: List<Routine> = emptyList(),
    val routineExercises: List<RoutineExercise> = emptyList(),
    val sessions: List<SerializedSessionBundle> = emptyList(),
    val bodyweight: List<BodyweightEntry> = emptyList(),
    val measurements: List<BodyMeasurementEntry> = emptyList(),
    val mesocycles: List<Mesocycle> = emptyList(),
    val exerciseImages: Map<String, String> = emptyMap(),
) {
    companion object {
        const val FORMAT_ID = "forge_backup"
        const val CURRENT_SCHEMA_VERSION = 2
    }
}

enum class ImportMode {
    REPLACE_ALL,
    MERGE_ADD_MISSING,
}

data class RestoreResult(
    val exercisesAdded: Int,
    val routinesAdded: Int,
    val sessionsAdded: Int,
    val mesocyclesAdded: Int,
    val bodyweightAdded: Int,
    val measurementsAdded: Int,
)

interface ForgeBackupGateway {
    suspend fun exportJson(): String
    fun parseBackup(rawJson: String): Result<ForgeBackupPayload>
    suspend fun restoreBackup(payload: ForgeBackupPayload, mode: ImportMode = ImportMode.REPLACE_ALL): RestoreResult
    suspend fun resetAllLocalData()
}

class ForgeBackupManager(
    private val db: ForgeDatabase,
    private val settingsRepo: SettingsRepository,
    private val imageStorageManager: ImageStorageManager? = null,
) : ForgeBackupGateway {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override suspend fun exportJson(): String {
        val exercises = db.exerciseDao().getAll().map { it.toDomain() }
        val routines = db.routineDao().getAllRoutines().map { it.toDomain() }
        val routineExercises = db.routineDao().getAllRoutineExercises().map { it.toDomain() }
        val sessions = db.workoutDao().getAllSessions().map { row ->
            val domain = row.toDomain()
            SerializedSessionBundle(
                session = domain.session,
                entries = domain.entries.map { e ->
                    SerializedEntryBundle(entry = e.entry, sets = e.sets)
                },
            )
        }
        val bodyweight = db.metricsDao().getAllBodyweight().map { it.toDomain() }
        val measurements = db.metricsDao().getAllMeasurements().map { it.toDomain() }
        val mesocycles = db.mesocycleDao().getAll().map { it.toDomain() }
        val settings = settingsRepo.getSettings()
        val exerciseImages = if (imageStorageManager != null) {
            buildMap {
                exercises.flatMap { it.imagePaths }.distinct().forEach { path ->
                    if (!imageStorageManager.isRemoteUrl(path)) {
                        imageStorageManager.readAsBase64DataUrl(path)?.let { dataUrl ->
                            put(path, dataUrl)
                        }
                    }
                }
            }
        } else {
            emptyMap()
        }

        val payload = ForgeBackupPayload(
            exportedAt = System.currentTimeMillis(),
            settings = settings,
            exercises = exercises,
            routines = routines,
            routineExercises = routineExercises,
            sessions = sessions,
            bodyweight = bodyweight,
            measurements = measurements,
            mesocycles = mesocycles,
            exerciseImages = exerciseImages,
        )
        return json.encodeToString(payload)
    }

    override fun parseBackup(rawJson: String): Result<ForgeBackupPayload> = runCatching {
        val parsed = json.decodeFromString<ForgeBackupPayload>(rawJson)
        require(parsed.format == ForgeBackupPayload.FORMAT_ID) {
            "Invalid backup format: ${parsed.format}"
        }
        parsed
    }

    override suspend fun restoreBackup(payload: ForgeBackupPayload, mode: ImportMode): RestoreResult {
        var exercisesAdded = 0
        var routinesAdded = 0
        var sessionsAdded = 0
        var mesocyclesAdded = 0
        var bodyweightAdded = 0
        var measurementsAdded = 0

        val remappedImages = if (imageStorageManager != null && payload.exerciseImages.isNotEmpty()) {
            buildMap {
                payload.exerciseImages.forEach { (key, dataUrl) ->
                    val saved = if (imageStorageManager.isRemoteUrl(dataUrl)) {
                        dataUrl
                    } else {
                        imageStorageManager.importFromBase64DataUrl(dataUrl).getOrNull()
                    }
                    if (saved != null) put(key, saved)
                }
            }
        } else {
            emptyMap()
        }

        db.withTransaction {
            if (mode == ImportMode.REPLACE_ALL) {
                db.workoutDao().deleteAllSessions()
                db.routineDao().deleteAllRoutines()
                db.exerciseDao().deleteAll()
                db.metricsDao().deleteAllBodyweight()
                db.metricsDao().deleteAllMeasurements()
                db.mesocycleDao().deleteAll()
            }

            val existingExIds = if (mode == ImportMode.MERGE_ADD_MISSING) {
                db.exerciseDao().getAll().map { it.id }.toSet()
            } else emptySet()
            val existingRoutineIds = if (mode == ImportMode.MERGE_ADD_MISSING) {
                db.routineDao().getAllRoutines().map { it.id }.toSet()
            } else emptySet()
            val existingSessionIds = if (mode == ImportMode.MERGE_ADD_MISSING) {
                db.workoutDao().getAllSessions().map { it.session.id }.toSet()
            } else emptySet()
            val existingBwIds = if (mode == ImportMode.MERGE_ADD_MISSING) {
                db.metricsDao().getAllBodyweight().map { it.id }.toSet()
            } else emptySet()
            val existingMeasIds = if (mode == ImportMode.MERGE_ADD_MISSING) {
                db.metricsDao().getAllMeasurements().map { it.id }.toSet()
            } else emptySet()
            val existingMesoIds = if (mode == ImportMode.MERGE_ADD_MISSING) {
                db.mesocycleDao().getAll().map { it.id }.toSet()
            } else emptySet()

            val exToInsert = payload.exercises
                .filter { it.id !in existingExIds }
                .map { ex ->
                    if (ex.imagePaths.isEmpty()) {
                        ex
                    } else {
                        ex.copy(
                            imagePaths = ex.imagePaths.mapNotNull { path ->
                                remappedImages[path]
                                    ?: path.takeIf { it.startsWith("https://", ignoreCase = true) }
                            }.distinct(),
                        )
                    }
                }
            if (exToInsert.isNotEmpty()) {
                db.exerciseDao().upsertAll(exToInsert.map { it.toEntity() })
            }
            exercisesAdded = exToInsert.size

            val rtToInsert = payload.routines.filter { it.id !in existingRoutineIds }
            if (rtToInsert.isNotEmpty()) {
                db.routineDao().upsertRoutines(rtToInsert.map { it.toEntity() })
            }
            routinesAdded = rtToInsert.size

            if (payload.routineExercises.isNotEmpty()) {
                val validExIds = db.exerciseDao().getAll().map { it.id }.toSet()
                val validRoutineIds = db.routineDao().getAllRoutines().map { it.id }.toSet()
                val validItems = payload.routineExercises.filter { item ->
                    item.exerciseId in validExIds &&
                        item.routineId in validRoutineIds &&
                        item.routineId !in existingRoutineIds
                }
                if (validItems.isNotEmpty()) {
                    db.routineDao().upsertRoutineExercises(validItems.map { it.toEntity() })
                }
            }

            for (sessionBundle in payload.sessions) {
                if (sessionBundle.session.id in existingSessionIds) continue
                db.workoutDao().saveFullSession(
                    session = sessionBundle.session.toEntity(),
                    entries = sessionBundle.entries.map { it.entry.toEntity() },
                    sets = sessionBundle.entries.flatMap { e -> e.sets.map { s -> s.toEntity() } },
                )
                sessionsAdded++
            }

            val bwToInsert = payload.bodyweight.filter { it.id !in existingBwIds }
            if (bwToInsert.isNotEmpty()) {
                db.metricsDao().upsertAllBodyweight(bwToInsert.map { it.toEntity() })
            }
            bodyweightAdded = bwToInsert.size

            val measToInsert = payload.measurements.filter { it.id !in existingMeasIds }
            if (measToInsert.isNotEmpty()) {
                db.metricsDao().upsertAllMeasurements(measToInsert.map { it.toEntity() })
            }
            measurementsAdded = measToInsert.size

            val mesoToInsert = payload.mesocycles.filter { it.id !in existingMesoIds }
            if (mesoToInsert.isNotEmpty()) {
                db.mesocycleDao().upsertAll(mesoToInsert.map { it.toEntity() })
            }
            mesocyclesAdded = mesoToInsert.size
        }
        if (mode == ImportMode.REPLACE_ALL) {
            settingsRepo.clearRestTimerState()
            settingsRepo.saveStandaloneTimersJson(null)
            settingsRepo.replaceSettings(payload.settings)
        }
        return RestoreResult(
            exercisesAdded = exercisesAdded,
            routinesAdded = routinesAdded,
            sessionsAdded = sessionsAdded,
            mesocyclesAdded = mesocyclesAdded,
            bodyweightAdded = bodyweightAdded,
            measurementsAdded = measurementsAdded,
        )
    }

    override suspend fun resetAllLocalData() {
        db.withTransaction {
            db.workoutDao().deleteAllSessions()
            db.routineDao().deleteAllRoutines()
            db.exerciseDao().deleteAll()
            db.metricsDao().deleteAllBodyweight()
            db.metricsDao().deleteAllMeasurements()
            db.mesocycleDao().deleteAll()
            db.syncOutboxDao().deleteAll()
            db.syncTombstoneDao().deleteAll()
            db.syncCursorDao().deleteAll()
            db.userProfileDao().deleteAll()
        }
        settingsRepo.clearRestTimerState()
        settingsRepo.saveStandaloneTimersJson(null)
        settingsRepo.replaceSettings(AppSettings())
    }
}
