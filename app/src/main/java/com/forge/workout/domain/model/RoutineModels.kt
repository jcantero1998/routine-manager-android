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
    val notes: String = "",
)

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
