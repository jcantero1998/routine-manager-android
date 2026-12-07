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
    ),
    ASSISTED_REPS(
        displayName = "Assisted Reps",
        shortLabel = "Assisted",
        description = "Machine or band-assisted reps where higher weight means less effective load; progress moves toward 0 kg.",
    ),
    TABATA(
        displayName = "Tabata / HIIT",
        shortLabel = "Tabata",
        description = "Timed work/rest interval rounds (e.g. 20s work / 10s rest × 8).",
    ),
    EMOM(
        displayName = "EMOM",
        shortLabel = "EMOM",
        description = "Target reps inside each fixed interval (e.g. every 60s); remaining time is rest.",
    ),
    AMRAP(
        displayName = "AMRAP",
        shortLabel = "AMRAP",
        description = "Single countdown timer counting maximum rounds or sets completed.",
    ),
    ISOMETRIC_HOLD(
        displayName = "Isometric Hold",
        shortLabel = "Hold",
        description = "Timed static hold with prep tolerance and start/finish audio cues.",
    ),
    REST_PAUSE(
        displayName = "Rest-Pause / Myo-Reps",
        shortLabel = "Rest-Pause",
        description = "Activation set followed by short fixed mini-rests and mini-sets until rep threshold.",
    ),
    TEMPO(
        displayName = "Guided Tempo",
        shortLabel = "Tempo",
        description = "Audio/voice cadence metronome per rep (e.g. 3-1-1-0 eccentric-pause-concentric-top).",
    );

    val isCorePrimary: Boolean
        get() = this == WEIGHT_REPS || this == BODYWEIGHT_REPS || this == TIME || this == DISTANCE

    val hasModalityConfig: Boolean
        get() = this == TABATA || this == EMOM || this == AMRAP ||
            this == ISOMETRIC_HOLD || this == REST_PAUSE || this == TEMPO

    val isAssisted: Boolean
        get() = this == ASSISTED_REPS

    val usesGuidedRunner: Boolean
        get() = hasModalityConfig

    val isTimedBlock: Boolean
        get() = this == TABATA || this == EMOM || this == AMRAP

    val usesCollapsibleWeight: Boolean
        get() = this == TABATA || this == EMOM || this == AMRAP || this == ISOMETRIC_HOLD

    val requiresWeight: Boolean
        get() = this == WEIGHT_REPS || this == WEIGHT_TIME || this == WEIGHT_REPS_TIME_DISTANCE

    val allowsOptionalWeight: Boolean
        get() = requiresWeight || this == BODYWEIGHT_REPS || this == BODYWEIGHT_TIME ||
            this == ASSISTED_REPS || this == TABATA || this == EMOM ||
            this == AMRAP || this == ISOMETRIC_HOLD || this == REST_PAUSE || this == TEMPO

    val requiresReps: Boolean
        get() = this == WEIGHT_REPS || this == BODYWEIGHT_REPS || this == WEIGHT_REPS_TIME_DISTANCE ||
            this == ASSISTED_REPS || this == REST_PAUSE || this == TEMPO

    val requiresTime: Boolean
        get() = this == WEIGHT_TIME || this == TIME || this == BODYWEIGHT_TIME ||
            this == WEIGHT_REPS_TIME_DISTANCE || this == ISOMETRIC_HOLD

    val tracksRepsOrRounds: Boolean
        get() = requiresReps || this == EMOM || this == AMRAP

    val tracksDuration: Boolean
        get() = requiresTime || this == TABATA || this == EMOM || this == AMRAP

    val requiresDistance: Boolean
        get() = this == DISTANCE || this == WEIGHT_REPS_TIME_DISTANCE

    val usesBodyweight: Boolean
        get() = this == BODYWEIGHT_REPS || this == BODYWEIGHT_TIME

    companion object {
        val pwaClassicKinds: List<ExerciseKind> = listOf(
            WEIGHT_REPS,
            WEIGHT_TIME,
            WEIGHT_REPS_TIME_DISTANCE,
            TIME,
            DISTANCE,
            BODYWEIGHT_REPS,
            BODYWEIGHT_TIME,
        )

        val corePrimaryKinds: List<ExerciseKind> = listOf(
            WEIGHT_REPS,
            BODYWEIGHT_REPS,
            TIME,
            DISTANCE,
        )

        val classicGroup: List<ExerciseKind> = listOf(
            WEIGHT_REPS,
            BODYWEIGHT_REPS,
            ASSISTED_REPS,
            TIME,
            BODYWEIGHT_TIME,
            WEIGHT_TIME,
            DISTANCE,
            WEIGHT_REPS_TIME_DISTANCE,
        )

        val conditioningGroup: List<ExerciseKind> = listOf(
            TABATA,
            EMOM,
            AMRAP,
        )

        val techniqueGroup: List<ExerciseKind> = listOf(
            ISOMETRIC_HOLD,
            REST_PAUSE,
            TEMPO,
        )
    }
}

@Serializable
data class ModalityConfig(
    val tabataWorkSeconds: Int? = null,
    val tabataRestSeconds: Int? = null,
    val tabataRounds: Int? = null,
    val emomIntervalSeconds: Int? = null,
    val emomRounds: Int? = null,
    val emomTargetReps: Int? = null,
    val amrapDurationSeconds: Int? = null,
    val holdTargetSeconds: Int? = null,
    val holdPrepSeconds: Int? = null,
    val restPauseMiniRestSeconds: Int? = null,
    val restPauseTargetMiniSets: Int? = null,
    val restPauseRepThreshold: Int? = null,
    val tempoEccentricSec: Int? = null,
    val tempoBottomPauseSec: Int? = null,
    val tempoConcentricSec: Int? = null,
    val tempoTopPauseSec: Int? = null,
    val circuitTransitionSeconds: Int? = null,
    val circuitRoundRestSeconds: Int? = null,
    val circuitStationWorkSeconds: Int? = null,
) {
    fun resolvedTabataWork(): Int = (tabataWorkSeconds ?: 20).coerceIn(5, 600)
    fun resolvedTabataRest(): Int = (tabataRestSeconds ?: 10).coerceIn(0, 600)
    fun resolvedTabataRounds(): Int = (tabataRounds ?: 8).coerceIn(1, 50)

    fun resolvedEmomInterval(): Int = (emomIntervalSeconds ?: 60).coerceIn(15, 300)
    fun resolvedEmomRounds(): Int = (emomRounds ?: 10).coerceIn(1, 60)
    fun resolvedEmomTargetReps(): Int = (emomTargetReps ?: 10).coerceIn(1, 200)

    fun resolvedAmrapDuration(): Int = (amrapDurationSeconds ?: 600).coerceIn(60, 3600)

    fun resolvedHoldTarget(): Int = (holdTargetSeconds ?: 30).coerceIn(3, 600)
    fun resolvedHoldPrep(): Int = (holdPrepSeconds ?: 3).coerceIn(0, 15)

    fun resolvedRestPauseMiniRest(): Int = (restPauseMiniRestSeconds ?: 15).coerceIn(5, 60)
    fun resolvedRestPauseTargetMiniSets(): Int = (restPauseTargetMiniSets ?: 4).coerceIn(1, 10)
    fun resolvedRestPauseRepThreshold(): Int = (restPauseRepThreshold ?: 3).coerceIn(1, 30)

    fun resolvedTempoQuad(): List<Int> = listOf(
        (tempoEccentricSec ?: 3).coerceIn(1, 10),
        (tempoBottomPauseSec ?: 1).coerceIn(0, 10),
        (tempoConcentricSec ?: 1).coerceIn(1, 10),
        (tempoTopPauseSec ?: 0).coerceIn(0, 10),
    )

    fun tempoNotation(): String = resolvedTempoQuad().joinToString("-")

    fun resolvedCircuitTransition(): Int = (circuitTransitionSeconds ?: 15).coerceIn(0, 180)
    fun resolvedCircuitRoundRest(): Int = (circuitRoundRestSeconds ?: 60).coerceIn(0, 600)

    fun isEmpty(): Boolean =
        tabataWorkSeconds == null &&
            tabataRestSeconds == null &&
            tabataRounds == null &&
            emomIntervalSeconds == null &&
            emomRounds == null &&
            emomTargetReps == null &&
            amrapDurationSeconds == null &&
            holdTargetSeconds == null &&
            holdPrepSeconds == null &&
            restPauseMiniRestSeconds == null &&
            restPauseTargetMiniSets == null &&
            restPauseRepThreshold == null &&
            tempoEccentricSec == null &&
            tempoBottomPauseSec == null &&
            tempoConcentricSec == null &&
            tempoTopPauseSec == null &&
            circuitTransitionSeconds == null &&
            circuitRoundRestSeconds == null &&
            circuitStationWorkSeconds == null

    companion object {
        fun defaultFor(kind: ExerciseKind): ModalityConfig? = when (kind) {
            ExerciseKind.TABATA -> ModalityConfig(tabataWorkSeconds = 20, tabataRestSeconds = 10, tabataRounds = 8)
            ExerciseKind.EMOM -> ModalityConfig(emomIntervalSeconds = 60, emomRounds = 10, emomTargetReps = 10)
            ExerciseKind.AMRAP -> ModalityConfig(amrapDurationSeconds = 600)
            ExerciseKind.ISOMETRIC_HOLD -> ModalityConfig(holdTargetSeconds = 30, holdPrepSeconds = 3)
            ExerciseKind.REST_PAUSE -> ModalityConfig(restPauseMiniRestSeconds = 15, restPauseTargetMiniSets = 4, restPauseRepThreshold = 3)
            ExerciseKind.TEMPO -> ModalityConfig(tempoEccentricSec = 3, tempoBottomPauseSec = 1, tempoConcentricSec = 1, tempoTopPauseSec = 0)
            else -> null
        }
    }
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
    val modalityConfig: ModalityConfig? = null,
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
