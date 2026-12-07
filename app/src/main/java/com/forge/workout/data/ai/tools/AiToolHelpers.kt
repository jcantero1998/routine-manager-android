package com.forge.workout.data.ai.tools

import com.forge.workout.data.ai.LocalBackupSnapshotStore
import com.forge.workout.data.ai.ToolResult
import com.forge.workout.data.backup.ForgeBackupGateway
import com.forge.workout.data.preferences.SettingsRepository
import com.forge.workout.data.repository.ExerciseRepository
import com.forge.workout.data.repository.MetricsRepository
import com.forge.workout.data.repository.RoutineRepository
import com.forge.workout.data.repository.WorkoutRepository
import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.Side
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.timer.StandaloneTimersController
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.domain.workout.RestTimerController
import com.forge.workout.domain.workout.WorkoutEngine
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

class AiToolDeps(
    val exerciseRepo: ExerciseRepository,
    val routineRepo: RoutineRepository,
    val workoutRepo: WorkoutRepository,
    val workoutEngine: WorkoutEngine,
    val restTimerController: RestTimerController,
    val metricsRepo: MetricsRepository,
    val timersController: StandaloneTimersController,
    val settingsRepo: SettingsRepository,
    val backupManager: ForgeBackupGateway,
    val backupSnapshots: LocalBackupSnapshotStore,
    val onNavigate: (String) -> Unit = {},
    val onClearConversations: suspend () -> Unit = {},
    val getLanguage: () -> AppLanguage = { AppLanguage.SYSTEM },
    val isSpanishLanguage: () -> Boolean = { true },
    val resetAllLocalData: suspend () -> Unit = { backupManager.resetAllLocalData() },
)

internal const val MAX_LIST_ITEMS = 50

internal fun okResult(data: JsonElement): ToolResult = ToolResult(ok = true, dataJson = data.toString())

internal fun errResult(message: String): ToolResult = ToolResult(ok = false, error = message)

internal fun requireConfirm(args: JsonObject, what: String): ToolResult? {
    if (args.bool("confirm") != true) {
        return errResult("$what is destructive. Ask the user to confirm verbally, then retry with confirm: true.")
    }
    return null
}

internal fun JsonObject.str(key: String): String? {
    val p = this[key] as? JsonPrimitive ?: return null
    return if (p.isString) p.content else null
}

internal fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull
internal fun JsonObject.int(key: String): Int? {
    val p = this[key] as? JsonPrimitive ?: return null
    return p.intOrNull ?: p.doubleOrNull?.roundToInt()
}

internal fun JsonObject.dbl(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull

internal fun JsonObject.hasKey(key: String): Boolean = this.containsKey(key)

internal fun JsonObject.isExplicitNull(key: String): Boolean = this.containsKey(key) && this[key] is JsonNull

internal fun normalizeStringArray(value: JsonElement?): List<String> {
    val arr = value as? JsonArray ?: return emptyList()
    return arr.mapNotNull { el ->
        val p = el as? JsonPrimitive ?: return@mapNotNull null
        if (p.isString) p.content.trim().takeIf { it.isNotEmpty() } else null
    }
}

/** PWA convention: 0=Sunday..6=Saturday -> Forge ISO day: 1=Monday..7=Sunday */
internal fun normalizeWeekDaysToIso(value: JsonElement?): List<Int> {
    val arr = value as? JsonArray ?: return emptyList()
    val pwaSet = linkedSetOf<Int>()
    for (el in arr) {
        val raw = (el as? JsonPrimitive)?.doubleOrNull?.roundToInt() ?: continue
        if (raw in 0..6) pwaSet += raw
    }
    return pwaSet.map { pwaDayToIso(it) }.distinct().sorted()
}

internal fun pwaDayToIso(pwa: Int): Int = if (pwa == 0) 7 else pwa.coerceIn(1, 6)
internal fun isoDayToPwa(iso: Int): Int = if (iso == 7) 0 else iso.coerceIn(1, 6)

internal fun round1(value: Double): Double = kotlin.math.round(value * 10.0) / 10.0

internal suspend fun resolveRoutine(args: JsonObject, routineRepo: RoutineRepository): RoutineWithExercises? {
    val all = routineRepo.getAllWithExercises()
    val id = args.str("routine_id")?.trim().orEmpty()
    if (id.isNotEmpty()) {
        all.firstOrNull { it.routine.id == id }?.let { return it }
    }
    val name = args.str("routine_name")?.trim().orEmpty()
    if (name.isNotEmpty()) {
        val norm = UnitConverter.normalizeSearch(name)
        all.firstOrNull { UnitConverter.normalizeSearch(it.routine.name) == norm }?.let { return it }
    }
    return null
}

internal suspend fun resolveExercise(args: JsonObject, exerciseRepo: ExerciseRepository): Exercise? {
    val all = exerciseRepo.getAll()
    val id = args.str("exercise_id")?.trim().orEmpty()
    if (id.isNotEmpty()) {
        all.firstOrNull { it.id == id }?.let { return it }
    }
    val name = args.str("exercise_name")?.trim().orEmpty()
    if (name.isNotEmpty()) {
        findExerciseByName(name, all)?.let { return it }
    }
    return null
}

internal fun findExerciseByName(rawName: String, all: List<Exercise>): Exercise? {
    val norm = UnitConverter.normalizeSearch(rawName)
    if (norm.isEmpty()) return null
    val active = all.filterNot { it.isArchived }
    active.firstOrNull { UnitConverter.normalizeSearch(it.name) == norm }?.let { return it }
    all.firstOrNull { UnitConverter.normalizeSearch(it.name) == norm }?.let { return it }
    active.firstOrNull { UnitConverter.normalizeSearch(it.name).contains(norm) }?.let { return it }
    return all.firstOrNull { UnitConverter.normalizeSearch(it.name).contains(norm) }
}

internal val WIRE_EXERCISE_KINDS = listOf(
    "weight_reps",
    "weight_time",
    "weight_reps_time_distance",
    "time",
    "distance",
    "bodyweight_reps",
    "bodyweight_time",
)

internal val WIRE_MUSCLE_GROUPS = listOf(
    "chest", "back", "shoulders", "biceps", "triceps", "forearms",
    "core", "quads", "hamstrings", "glutes", "calves", "cardio", "fullbody", "other",
    "upper_chest", "lats", "upper_back", "traps", "lower_back",
    "front_delts", "side_delts", "rear_delts", "adductors", "abductors", "abs", "obliques",
)

internal val WIRE_EQUIPMENT = listOf(
    "barbell", "dumbbell", "machine", "multipower", "cable", "bodyweight", "kettlebell", "band", "other",
)

internal val WIRE_WEIGHT_MODES = listOf("total", "per_side")
internal val WIRE_SET_KINDS = listOf("warmup", "working", "dropset", "failure")
internal val WIRE_SIDES = listOf("both", "left", "right")

internal fun ExerciseKind.toWire(): String = when (this) {
    ExerciseKind.WEIGHT_REPS -> "weight_reps"
    ExerciseKind.WEIGHT_TIME -> "weight_time"
    ExerciseKind.WEIGHT_REPS_TIME_DISTANCE -> "weight_reps_time_distance"
    ExerciseKind.TIME -> "time"
    ExerciseKind.DISTANCE -> "distance"
    ExerciseKind.BODYWEIGHT_REPS -> "bodyweight_reps"
    ExerciseKind.BODYWEIGHT_TIME -> "bodyweight_time"
    ExerciseKind.ASSISTED_REPS -> "assisted_reps"
    ExerciseKind.TABATA -> "tabata"
    ExerciseKind.EMOM -> "emom"
    ExerciseKind.AMRAP -> "amrap"
    ExerciseKind.ISOMETRIC_HOLD -> "isometric_hold"
    ExerciseKind.REST_PAUSE -> "rest_pause"
    ExerciseKind.TEMPO -> "tempo"
}

internal fun parseExerciseKind(raw: String?): ExerciseKind? = when (raw) {
    "weight_reps" -> ExerciseKind.WEIGHT_REPS
    "weight_time" -> ExerciseKind.WEIGHT_TIME
    "weight_reps_time_distance" -> ExerciseKind.WEIGHT_REPS_TIME_DISTANCE
    "time" -> ExerciseKind.TIME
    "distance" -> ExerciseKind.DISTANCE
    "bodyweight_reps" -> ExerciseKind.BODYWEIGHT_REPS
    "bodyweight_time" -> ExerciseKind.BODYWEIGHT_TIME
    "assisted_reps" -> ExerciseKind.ASSISTED_REPS
    "tabata" -> ExerciseKind.TABATA
    "emom" -> ExerciseKind.EMOM
    "amrap" -> ExerciseKind.AMRAP
    "isometric_hold" -> ExerciseKind.ISOMETRIC_HOLD
    "rest_pause" -> ExerciseKind.REST_PAUSE
    "tempo" -> ExerciseKind.TEMPO
    else -> null
}

internal fun MuscleGroup.toWire(): String = when (this) {
    MuscleGroup.CHEST -> "chest"
    MuscleGroup.BACK -> "back"
    MuscleGroup.SHOULDERS -> "shoulders"
    MuscleGroup.BICEPS -> "biceps"
    MuscleGroup.TRICEPS -> "triceps"
    MuscleGroup.FOREARMS -> "forearms"
    MuscleGroup.CORE -> "core"
    MuscleGroup.QUADS -> "quads"
    MuscleGroup.HAMSTRINGS -> "hamstrings"
    MuscleGroup.GLUTES -> "glutes"
    MuscleGroup.CALVES -> "calves"
    MuscleGroup.CARDIO -> "cardio"
    MuscleGroup.FULL_BODY -> "fullbody"
    MuscleGroup.OTHER -> "other"
    MuscleGroup.UPPER_CHEST -> "upper_chest"
    MuscleGroup.LATS -> "lats"
    MuscleGroup.UPPER_BACK -> "upper_back"
    MuscleGroup.TRAPS -> "traps"
    MuscleGroup.LOWER_BACK -> "lower_back"
    MuscleGroup.FRONT_DELTS -> "front_delts"
    MuscleGroup.SIDE_DELTS -> "side_delts"
    MuscleGroup.REAR_DELTS -> "rear_delts"
    MuscleGroup.ADDUCTORS -> "adductors"
    MuscleGroup.ABDUCTORS -> "abductors"
    MuscleGroup.ABS -> "abs"
    MuscleGroup.OBLIQUES -> "obliques"
}

internal fun parseMuscleGroup(raw: String?): MuscleGroup? = when (raw) {
    "chest" -> MuscleGroup.CHEST
    "back" -> MuscleGroup.BACK
    "shoulders" -> MuscleGroup.SHOULDERS
    "biceps" -> MuscleGroup.BICEPS
    "triceps" -> MuscleGroup.TRICEPS
    "forearms" -> MuscleGroup.FOREARMS
    "core" -> MuscleGroup.CORE
    "quads" -> MuscleGroup.QUADS
    "hamstrings" -> MuscleGroup.HAMSTRINGS
    "glutes" -> MuscleGroup.GLUTES
    "calves" -> MuscleGroup.CALVES
    "cardio" -> MuscleGroup.CARDIO
    "fullbody" -> MuscleGroup.FULL_BODY
    "other" -> MuscleGroup.OTHER
    "upper_chest" -> MuscleGroup.UPPER_CHEST
    "lats" -> MuscleGroup.LATS
    "upper_back" -> MuscleGroup.UPPER_BACK
    "traps" -> MuscleGroup.TRAPS
    "lower_back" -> MuscleGroup.LOWER_BACK
    "front_delts" -> MuscleGroup.FRONT_DELTS
    "side_delts" -> MuscleGroup.SIDE_DELTS
    "rear_delts" -> MuscleGroup.REAR_DELTS
    "adductors" -> MuscleGroup.ADDUCTORS
    "abductors" -> MuscleGroup.ABDUCTORS
    "abs" -> MuscleGroup.ABS
    "obliques" -> MuscleGroup.OBLIQUES
    else -> null
}

internal fun Equipment.toWire(): String = when (this) {
    Equipment.BARBELL -> "barbell"
    Equipment.DUMBBELL -> "dumbbell"
    Equipment.MACHINE -> "machine"
    Equipment.SMITH_MACHINE -> "multipower"
    Equipment.CABLE -> "cable"
    Equipment.BODYWEIGHT -> "bodyweight"
    Equipment.KETTLEBELL -> "kettlebell"
    Equipment.BAND -> "band"
    Equipment.OTHER -> "other"
}

internal fun parseEquipment(raw: String?): Equipment? = when (raw) {
    "barbell" -> Equipment.BARBELL
    "dumbbell" -> Equipment.DUMBBELL
    "machine" -> Equipment.MACHINE
    "multipower" -> Equipment.SMITH_MACHINE
    "cable" -> Equipment.CABLE
    "bodyweight" -> Equipment.BODYWEIGHT
    "kettlebell" -> Equipment.KETTLEBELL
    "band" -> Equipment.BAND
    "other" -> Equipment.OTHER
    else -> null
}

internal fun parseWeightCountMode(raw: String?): WeightCountMode? = when (raw) {
    "total" -> WeightCountMode.TOTAL
    "per_side" -> WeightCountMode.PER_SIDE
    else -> null
}

internal fun SetType.toWire(): String = when (this) {
    SetType.WARMUP -> "warmup"
    SetType.WORKING -> "working"
    SetType.DROPSET -> "dropset"
    SetType.FAILURE -> "failure"
}

internal fun parseSetType(raw: String?): SetType? = when (raw) {
    "warmup" -> SetType.WARMUP
    "working" -> SetType.WORKING
    "dropset" -> SetType.DROPSET
    "failure" -> SetType.FAILURE
    else -> null
}

internal fun Side.toWire(): String = when (this) {
    Side.BOTH -> "both"
    Side.LEFT -> "left"
    Side.RIGHT -> "right"
}

internal fun parseSide(raw: String?): Side? = when (raw) {
    "both" -> Side.BOTH
    "left" -> Side.LEFT
    "right" -> Side.RIGHT
    else -> null
}
