package com.forge.workout.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class Routine(
    val id: String,
    val name: String,
    val description: String = "",
    val folderGroup: String = "",
    /** ISO day of week: 1 = Monday .. 7 = Sunday */
    val scheduledDays: List<Int> = emptyList(),
    val isArchived: Boolean = false,
    val automatic: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class RoutineExercise(
    val id: String,
    val routineId: String,
    val exerciseId: String,
    val position: Int,
    val targetSets: Int = 3,
    val targetWeightKg: Double? = null,
    val targetReps: Int? = null,
    val targetRepsMax: Int? = null,
    val targetTimeSeconds: Int? = null,
    val targetDistanceMeters: Double? = null,
    val targetRir: Int? = null,
    val targetRirMax: Int? = null,
    val restSeconds: Int? = null,
    val setTargets: List<SetTarget> = emptyList(),
    val supersetGroup: String? = null,
    val tabataWorkSeconds: Int? = null,
    val tabataRestSeconds: Int? = null,
    val tabataRounds: Int? = null,
    val notes: String = "",
    val kindOverride: ExerciseKind? = null,
    val modalityConfig: ModalityConfig? = null,
) {
    val isTabata: Boolean
        get() = kindOverride == ExerciseKind.TABATA ||
            (kindOverride == null && (tabataWorkSeconds ?: 0) > 0 && (tabataRounds ?: 0) > 0)

    val isCircuitStation: Boolean
        get() = SupersetLayout.isCircuitGroup(supersetGroup)

    fun effectiveKind(exercise: Exercise): ExerciseKind = when {
        kindOverride != null -> kindOverride
        (tabataWorkSeconds ?: 0) > 0 && (tabataRounds ?: 0) > 0 -> ExerciseKind.TABATA
        else -> exercise.kind
    }

    fun resolvedModalityConfig(exercise: Exercise): ModalityConfig? {
        val kind = effectiveKind(exercise)
        val merged = modalityConfig ?: exercise.modalityConfig
        return when (kind) {
            ExerciseKind.TABATA -> {
                val base = merged ?: ModalityConfig()
                val w = tabataWorkSeconds ?: base.tabataWorkSeconds ?: 20
                val r = tabataRestSeconds ?: base.tabataRestSeconds ?: 10
                val rounds = tabataRounds ?: base.tabataRounds ?: 8
                base.copy(tabataWorkSeconds = w, tabataRestSeconds = r, tabataRounds = rounds)
            }
            else -> merged ?: ModalityConfig.defaultFor(kind)
        }?.let { cfg ->
            if (isCircuitStation && cfg.circuitTransitionSeconds == null && modalityConfig?.circuitTransitionSeconds != null) {
                cfg.copy(
                    circuitTransitionSeconds = modalityConfig.circuitTransitionSeconds,
                    circuitRoundRestSeconds = modalityConfig.circuitRoundRestSeconds,
                    circuitStationWorkSeconds = modalityConfig.circuitStationWorkSeconds,
                )
            } else cfg
        }
    }
}

data class RoutineExerciseDetail(
    val prescription: RoutineExercise,
    val exercise: Exercise,
)

data class RoutineWithExercises(
    val routine: Routine,
    val items: List<RoutineExerciseDetail>,
)

fun normalizeFolderGroup(raw: String): String {
    return raw.trim().replace(Regex("\\s+"), " ").take(40)
}

fun weekdayShortLabel(isoDay: Int): String = when (isoDay) {
    1 -> "Mon"
    2 -> "Tue"
    3 -> "Wed"
    4 -> "Thu"
    5 -> "Fri"
    6 -> "Sat"
    7 -> "Sun"
    else -> "?"
}

fun weekdaySingleLetter(isoDay: Int): String = when (isoDay) {
    1 -> "M"
    2 -> "T"
    3 -> "W"
    4 -> "T"
    5 -> "F"
    6 -> "S"
    7 -> "S"
    else -> "?"
}
