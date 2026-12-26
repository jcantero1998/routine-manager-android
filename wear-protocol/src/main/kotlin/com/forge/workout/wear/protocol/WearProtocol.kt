package com.forge.workout.wear.protocol

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

object WearProtocolPaths {
    const val WORKOUT_STATE_DATA_PATH = "/forge/active_workout_state"
    const val WORKOUT_COMMAND_PATH = "/forge/workout_command"
    const val OPEN_APP_PATH = "/forge/open_app"
    const val KEY_STATE_JSON = "state_json"
    const val KEY_UPDATED_AT = "updated_at"
    const val CAPABILITY_PHONE_APP = "forge_phone_app"
    const val CAPABILITY_WEAR_APP = "forge_wear_app"
}

@Serializable
data class WearWorkoutSnapshot(
    val schemaVersion: Int = 1,
    val updatedAtEpochMs: Long = 0L,
    val hasActiveSession: Boolean = false,
    val sessionId: String? = null,
    val routineName: String = "",
    val isPaused: Boolean = false,
    val completedSetsTotal: Int = 0,
    val totalSetsTotal: Int = 0,
    val focusedEntryIndex: Int = 0,
    val entryCount: Int = 0,
    val themeColorName: String = "VIBRANT",
    val languageCode: String = "en",
    val weightUnitSymbol: String = "kg",
    val weightStepDisplay: Double = 2.5,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val currentEntry: WearEntrySummary? = null,
    val nextExerciseName: String? = null,
    val rest: WearRestSnapshot = WearRestSnapshot(),
    val entriesOutline: List<WearOutlineEntry> = emptyList(),
) {
    fun withoutTimestamp(): WearWorkoutSnapshot = copy(updatedAtEpochMs = 0L)
}

@Serializable
data class WearEntrySummary(
    val entryId: String,
    val exerciseName: String,
    val position: Int,
    val completedSets: Int,
    val totalSets: Int,
    val isUnilateral: Boolean = false,
    val useHalfSets: Boolean = false,
    val weightCountMode: String = "TOTAL",
    val weightIncludesBar: Boolean = true,
    val barWeightDisplay: String? = null,
    val isAssisted: Boolean = false,
    val usesBodyweight: Boolean = false,
    val tracksWeight: Boolean = false,
    val tracksReps: Boolean = false,
    val tracksDuration: Boolean = false,
    val tracksDistance: Boolean = false,
    val currentSet: WearSetSummary? = null,
)

@Serializable
data class WearSetSummary(
    val setId: String,
    val position: Int,
    val setType: String = "WORKING",
    val isHalfCompleted: Boolean = false,
    val weightDisplayValue: Double? = null,
    val weightFormatted: String? = null,
    val reps: Int? = null,
    val targetRepsMin: Int? = null,
    val targetRepsMax: Int? = null,
    val repsFormatted: String? = null,
    val durationFormatted: String? = null,
    val distanceFormatted: String? = null,
)

@Serializable
data class WearRestSnapshot(
    val isActive: Boolean = false,
    val isPaused: Boolean = false,
    val targetEndsAtEpochMs: Long = 0L,
    val remainingMsWhenPaused: Long = 0L,
    val overtimeMsWhenPaused: Long = 0L,
    val totalDurationSeconds: Int = 0,
    val completedExerciseName: String = "",
) {
    fun remainingMs(nowEpochMs: Long = System.currentTimeMillis()): Long {
        if (!isActive) return 0L
        if (isPaused) return remainingMsWhenPaused.coerceAtLeast(0L)
        return (targetEndsAtEpochMs - nowEpochMs).coerceAtLeast(0L)
    }

    fun overtimeMs(nowEpochMs: Long = System.currentTimeMillis()): Long {
        if (!isActive) return 0L
        if (isPaused) return overtimeMsWhenPaused.coerceAtLeast(0L)
        if (targetEndsAtEpochMs <= 0L) return 0L
        return (nowEpochMs - targetEndsAtEpochMs).coerceAtLeast(0L)
    }

    fun isExpired(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        if (!isActive) return false
        if (isPaused) return remainingMsWhenPaused <= 0L
        if (targetEndsAtEpochMs <= 0L) return false
        return nowEpochMs >= targetEndsAtEpochMs
    }

    fun isRunning(nowEpochMs: Long = System.currentTimeMillis()): Boolean =
        isActive && !isPaused && targetEndsAtEpochMs > nowEpochMs
}

@Serializable
data class WearOutlineEntry(
    val entryId: String,
    val position: Int,
    val exerciseName: String,
    val completedSets: Int,
    val totalSets: Int,
    val weightCountMode: String = "TOTAL",
)

@Serializable
data class WearCommand(
    val type: Type,
    val setId: String? = null,
    val entryIndex: Int? = null,
    val deltaInt: Int = 0,
    val deltaDouble: Double = 0.0,
    val sentAtEpochMs: Long = 0L,
    val sessionId: String? = null,
    val commandId: String? = null,
) {
    @Serializable
    enum class Type {
        COMPLETE_SET,
        PREV_EXERCISE,
        NEXT_EXERCISE,
        SELECT_EXERCISE,
        EXTEND_REST_15,
        SKIP_REST,
        PAUSE_REST,
        RESUME_REST,
        START_MANUAL_REST,
        ADJUST_WEIGHT,
        ADJUST_REPS,
        REQUEST_SYNC,
    }
}

object WearProtocolCodec {
    const val MAX_PAYLOAD_BYTES = 64 * 1024

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeSnapshot(snapshot: WearWorkoutSnapshot): ByteArray =
        json.encodeToString(WearWorkoutSnapshot.serializer(), snapshot).encodeToByteArray()

    fun decodeSnapshot(bytes: ByteArray): WearWorkoutSnapshot? {
        if (bytes.size > MAX_PAYLOAD_BYTES) return null
        return runCatching {
            json.decodeFromString(WearWorkoutSnapshot.serializer(), bytes.decodeToString())
        }.getOrNull()
    }

    fun encodeCommand(command: WearCommand): ByteArray =
        json.encodeToString(WearCommand.serializer(), command).encodeToByteArray()

    fun decodeCommand(bytes: ByteArray): WearCommand? {
        if (bytes.size > MAX_PAYLOAD_BYTES) return null
        return runCatching {
            json.decodeFromString(WearCommand.serializer(), bytes.decodeToString())
        }.getOrNull()
    }
}
