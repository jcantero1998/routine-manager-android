package com.forge.workout.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class ExerciseKind(
    val displayName: String,
    val shortLabel: String,
    val description: String,
) {
    WEIGHT_REPS(
        displayName = "Weight + Reps",
        shortLabel = "Wt + Reps",
        description = "Barbell, dumbbell, or machine lifts tracking load and repetitions.",
    ),
    WEIGHT_TIME(
        displayName = "Weight + Time",
        shortLabel = "Wt + Time",
        description = "Loaded carries, holds, or weighted static work.",
    ),
    WEIGHT_REPS_TIME_DISTANCE(
        displayName = "Weight + Reps + Time + Distance",
        shortLabel = "Hybrid",
        description = "Conditioning or sled/hybrid drills tracking all four metrics.",
    ),
    TIME(
        displayName = "Time",
        shortLabel = "Time",
        description = "Timed intervals, stretching, or isometric durations.",
    ),
    DISTANCE(
        displayName = "Distance",
        shortLabel = "Distance",
        description = "Running, rowing, cycling, or sled work measured by distance.",
    ),
    BODYWEIGHT_REPS(
        displayName = "Bodyweight + Reps",
        shortLabel = "BW + Reps",
        description = "Pull-ups, dips, or push-ups with optional added weight or assistance.",
    ),
    BODYWEIGHT_TIME(
        displayName = "Bodyweight + Time",
        shortLabel = "BW + Time",
        description = "Planks, L-sits, or bodyweight holds measured by duration.",
    );

    val requiresWeight: Boolean
        get() = this == WEIGHT_REPS || this == WEIGHT_TIME || this == WEIGHT_REPS_TIME_DISTANCE

    val allowsOptionalWeight: Boolean
        get() = requiresWeight || this == BODYWEIGHT_REPS || this == BODYWEIGHT_TIME

    val requiresReps: Boolean
        get() = this == WEIGHT_REPS || this == BODYWEIGHT_REPS || this == WEIGHT_REPS_TIME_DISTANCE

    val requiresTime: Boolean
        get() = this == WEIGHT_TIME || this == TIME || this == BODYWEIGHT_TIME || this == WEIGHT_REPS_TIME_DISTANCE

    val requiresDistance: Boolean
        get() = this == DISTANCE || this == WEIGHT_REPS_TIME_DISTANCE

    val usesBodyweight: Boolean
        get() = this == BODYWEIGHT_REPS || this == BODYWEIGHT_TIME
}

@Serializable
enum class MuscleGroup(
    val displayName: String,
    val parent: MuscleGroup? = null,
) {
    CHEST("Chest"),
    BACK("Back"),
    SHOULDERS("Shoulders"),
    BICEPS("Biceps"),
    TRICEPS("Triceps"),
    FOREARMS("Forearms"),
    CORE("Core"),
    QUADS("Quads"),
    HAMSTRINGS("Hamstrings"),
    GLUTES("Glutes"),
    CALVES("Calves"),
    CARDIO("Cardio"),
    FULL_BODY("Full Body"),
    OTHER("Other"),

    // Granular hypertrophy sub-muscles (mapped to parent when syncing to PWA)
    UPPER_CHEST("Upper Chest", CHEST),
    LATS("Lats", BACK),
    UPPER_BACK("Upper Back", BACK),
    TRAPS("Traps", BACK),
    LOWER_BACK("Lower Back", BACK),
    FRONT_DELTS("Front Delts", SHOULDERS),
    SIDE_DELTS("Side Delts", SHOULDERS),
    REAR_DELTS("Rear Delts", SHOULDERS),
    ADDUCTORS("Adductors", QUADS),
    ABDUCTORS("Abductors", GLUTES),
    ABS("Abs", CORE),
    OBLIQUES("Obliques", CORE);

    val isSubMuscle: Boolean get() = parent != null
    val broadGroup: MuscleGroup get() = parent ?: this

    fun matchesFilter(filter: MuscleGroup): Boolean = this == filter || this.parent == filter

    companion object {
        val broadGroups: List<MuscleGroup> by lazy { entries.filterNot { it.isSubMuscle } }
        val subMuscles: List<MuscleGroup> by lazy { entries.filter { it.isSubMuscle } }

        fun subMusclesOf(parent: MuscleGroup): List<MuscleGroup> = entries.filter { it.parent == parent }

        val groupedCatalog: List<Pair<MuscleGroup, List<MuscleGroup>>> by lazy {
            broadGroups.map { parent -> parent to subMusclesOf(parent) }
        }
    }
}

@Serializable
enum class Equipment(val displayName: String) {
    BARBELL("Barbell"),
    DUMBBELL("Dumbbell"),
    MACHINE("Machine"),
    SMITH_MACHINE("Smith Machine"),
    CABLE("Cable"),
    BODYWEIGHT("Bodyweight"),
    KETTLEBELL("Kettlebell"),
    BAND("Resistance Band"),
    OTHER("Other");

    val usesBar: Boolean
        get() = this == BARBELL || this == SMITH_MACHINE
}

@Serializable
enum class WeightCountMode(val displayName: String) {
    TOTAL("Total Weight"),
    PER_SIDE("Weight Per Side"),
}

@Serializable
data class SetTarget(
    val weightKg: Double? = null,
    val reps: Int? = null,
    val repsMax: Int? = null,
    val timeSeconds: Int? = null,
    val distanceMeters: Double? = null,
    val rir: Int? = null,
    val rirMax: Int? = null,
)

@Serializable
data class Exercise(
    val id: String,
    val name: String,
    val kind: ExerciseKind = ExerciseKind.WEIGHT_REPS,
    val muscleGroups: List<MuscleGroup> = emptyList(),
    val equipment: List<Equipment> = emptyList(),
    val unilateral: Boolean = false,
    val alternativeIds: List<String> = emptyList(),
    val notes: String = "",
    val imagePaths: List<String> = emptyList(),
    val defaultSets: Int? = 3,
    val defaultWeightKg: Double? = null,
    val defaultReps: Int? = 10,
    val defaultRepsMax: Int? = null,
    val defaultTimeSeconds: Int? = null,
    val defaultDistanceMeters: Double? = null,
    val defaultRir: Int? = null,
    val defaultRirMax: Int? = null,
    val defaultRestSeconds: Int? = 90,
    val defaultSetTargets: List<SetTarget> = emptyList(),
    val weightCountMode: WeightCountMode = WeightCountMode.TOTAL,
    val weightIncludesBar: Boolean = true,
    val customBarWeightKg: Double? = null,
    val isArchived: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    val usesBar: Boolean
        get() = equipment.any { it.usesBar }
}

fun formatRange(min: Int?, max: Int?): String {
    if (min == null) return ""
    return if (max != null && max > min) "$min–$max" else "$min"
}

fun formatRangeInput(min: Int?, max: Int?): String {
    if (min == null) return ""
    return if (max != null && max > min) "$min-$max" else "$min"
}

private val RANGE_REGEX = Regex("""^\s*(\d+)\s*(?:-\s*(\d+)\s*)?$""")

fun parseIntRange(raw: String): Pair<Int?, Int?>? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null to null
    val match = RANGE_REGEX.matchEntire(trimmed) ?: return null
    val min = match.groupValues[1].toIntOrNull() ?: return null
    val maxGroup = match.groupValues.getOrNull(2).orEmpty()
    if (maxGroup.isEmpty()) return min to null
    val max = maxGroup.toIntOrNull() ?: return null
    return if (max > min) min to max else min to null
}
