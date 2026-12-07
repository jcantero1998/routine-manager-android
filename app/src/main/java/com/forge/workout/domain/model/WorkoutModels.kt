package com.forge.workout.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class SetType(val shortCode: String, val displayName: String) {
    WARMUP("W", "Warm-up"),
    WORKING("N", "Working"),
    DROPSET("D", "Dropset"),
    FAILURE("F", "Failure");

    val countsForStats: Boolean
        get() = this != WARMUP
}

@Serializable
enum class Side(val shortCode: String, val displayName: String) {
    BOTH("B", "Both"),
    LEFT("L", "Left"),
    RIGHT("R", "Right"),
}

@Serializable
enum class SessionStatus {
    IN_PROGRESS,
    PAUSED,
    COMPLETED,
}

@Serializable
data class WorkoutSession(
    val id: String,
    val routineId: String? = null,
    val routineNameSnapshot: String = "",
    val status: SessionStatus = SessionStatus.IN_PROGRESS,
    val startedAt: Long,
    val endedAt: Long? = null,
    val pausedAt: Long? = null,
    val totalPausedMs: Long = 0L,
    val warmupDurationMs: Long? = null,
    val warmupNotes: String = "",
    val cooldownDurationMs: Long? = null,
    val cooldownNotes: String = "",
    val notes: String = "",
    val mesocycleId: String? = null,
    val mesoWeekIndex: Int? = null,
    val mesoDay: Int? = null,
    val createdAt: Long = startedAt,
    val updatedAt: Long = startedAt,
) {
    fun netDurationMs(nowEpochMs: Long = System.currentTimeMillis()): Long {
        val end = endedAt ?: nowEpochMs
        val currentPauseDelta = if (status == SessionStatus.PAUSED && pausedAt != null) {
            (nowEpochMs - pausedAt).coerceAtLeast(0L)
        } else {
            0L
        }
        return (end - startedAt - totalPausedMs - currentPauseDelta).coerceAtLeast(0L)
    }
}

@Serializable
data class SessionEntry(
    val id: String,
    val sessionId: String,
    val exerciseId: String,
    val position: Int,
    val exerciseNameSnapshot: String,
    val exerciseKindSnapshot: ExerciseKind,
    val unilateralSnapshot: Boolean = false,
    val weightCountModeSnapshot: WeightCountMode = WeightCountMode.TOTAL,
    val weightIncludesBarSnapshot: Boolean = true,
    val barWeightKgSnapshot: Double? = null,
    val defaultRestSecondsSnapshot: Int? = null,
    val targetSummarySnapshot: String = "",
    val supersetGroup: String? = null,
    val tabataWorkSeconds: Int? = null,
    val tabataRestSeconds: Int? = null,
    val tabataRounds: Int? = null,
    val notes: String = "",
    val modalityConfig: ModalityConfig? = null,
) {
    val effectiveKind: ExerciseKind
        get() = if (
            exerciseKindSnapshot != ExerciseKind.TABATA &&
            (tabataWorkSeconds ?: 0) > 0 &&
            (tabataRounds ?: 0) > 0
        ) {
            ExerciseKind.TABATA
        } else {
            exerciseKindSnapshot
        }

    val isTabata: Boolean
        get() = effectiveKind == ExerciseKind.TABATA

    val isCircuitStation: Boolean
        get() = SupersetLayout.isCircuitGroup(supersetGroup)

    fun resolvedModalityConfig(): ModalityConfig {
        val kind = effectiveKind
        val base = modalityConfig ?: ModalityConfig.defaultFor(kind) ?: ModalityConfig()
        return if (kind == ExerciseKind.TABATA) {
            base.copy(
                tabataWorkSeconds = base.tabataWorkSeconds ?: tabataWorkSeconds ?: 20,
                tabataRestSeconds = base.tabataRestSeconds ?: tabataRestSeconds ?: 10,
                tabataRounds = base.tabataRounds ?: tabataRounds ?: 8,
            )
        } else {
            base
        }
    }
}

@Serializable
data class LoggedSet(
    val id: String,
    val sessionEntryId: String,
    val position: Int,
    val setType: SetType = SetType.WORKING,
    val side: Side = Side.BOTH,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val rightWeightKg: Double? = null,
    val rightReps: Int? = null,
    val timeSeconds: Int? = null,
    val distanceMeters: Double? = null,
    val rpe: Double? = null,
    val rir: Int? = null,
    val targetWeightKg: Double? = null,
    val targetReps: Int? = null,
    val targetRepsMax: Int? = null,
    val targetTimeSeconds: Int? = null,
    val targetDistanceMeters: Double? = null,
    val targetRir: Int? = null,
    val targetRirMax: Int? = null,
    val restOverrideSeconds: Int? = null,
    val firstHalfCompletedAt: Long? = null,
    val completedAt: Long? = null,
    val notes: String = "",
) {
    val isCompleted: Boolean get() = completedAt != null
    val isHalfCompleted: Boolean get() = completedAt == null && firstHalfCompletedAt != null
    val hasSplitSides: Boolean get() = rightWeightKg != null || rightReps != null
    fun resolvedRightWeightKg(): Double? = rightWeightKg ?: weightKg
    fun resolvedRightReps(): Int? = rightReps ?: reps
}

@Serializable
data class SessionEntryWithSets(
    val entry: SessionEntry,
    val sets: List<LoggedSet>,
)

@Serializable
data class WorkoutSessionWithDetails(
    val session: WorkoutSession,
    val entries: List<SessionEntryWithSets>,
) {
    val totalCompletedSets: Int
        get() = entries.sumOf { e -> e.sets.count { it.isCompleted } }

    val totalSets: Int
        get() = entries.sumOf { it.sets.size }
}

@Serializable
data class ActiveRestTimerState(
    val isActive: Boolean = false,
    val startedAtEpochMs: Long = 0L,
    val targetEndsAtEpochMs: Long = 0L,
    val pausedAtEpochMs: Long? = null,
    val totalDurationSeconds: Int = 0,
    val exerciseName: String = "",
    val setLabel: String = "",
    val lastAlertedTargetEpochMs: Long? = null,
) {
    val isPaused: Boolean get() = pausedAtEpochMs != null

    fun remainingMs(nowEpochMs: Long = System.currentTimeMillis()): Long {
        if (!isActive) return 0L
        val ref = pausedAtEpochMs ?: nowEpochMs
        return (targetEndsAtEpochMs - ref).coerceAtLeast(0L)
    }

    fun overtimeMs(nowEpochMs: Long = System.currentTimeMillis()): Long {
        if (!isActive) return 0L
        val ref = pausedAtEpochMs ?: nowEpochMs
        return (ref - targetEndsAtEpochMs).coerceAtLeast(0L)
    }

    fun isExpired(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        if (!isActive) return false
        val ref = pausedAtEpochMs ?: nowEpochMs
        return ref >= targetEndsAtEpochMs
    }
}
