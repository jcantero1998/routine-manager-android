package com.forge.workout.domain.share

import com.forge.workout.data.repository.ExerciseRepository
import com.forge.workout.data.repository.RoutineRepository
import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.ModalityConfig
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.domain.model.SetTarget
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.model.normalizeFolderGroup
import com.forge.workout.domain.util.UnitConverter
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Base64
import java.util.UUID

@Serializable
data class SharedExerciseWire(
    val id: String,
    val name: String,
    val kind: String = "weight_reps",
    val muscleGroups: List<String> = emptyList(),
    val forgeGranularMuscles: List<String> = emptyList(),
    val equipment: List<String> = emptyList(),
    val unilateral: Boolean = false,
    val alternativeIds: List<String> = emptyList(),
    val notes: String = "",
    val imageIds: List<String> = emptyList(),
    val targetSets: Int? = 3,
    val targetWeightKg: Double? = null,
    val targetReps: Int? = null,
    val targetRepsMax: Int? = null,
    val targetTimeSeconds: Int? = null,
    val targetDistanceMeters: Double? = null,
    val targetRir: Int? = null,
    val targetRirMax: Int? = null,
    val restSeconds: Int? = 90,
    val setTargets: List<SetTarget> = emptyList(),
    val weightCountMode: String = "total",
    val weightIncludesBar: Boolean = true,
    val barWeightKg: Double? = null,
    val archived: Boolean = false,
    val order: Int = 0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    val forgeExerciseKind: String? = null,
    val modalityConfig: ModalityConfig? = null,
)

@Serializable
data class SharedRoutineWire(
    val id: String,
    val name: String,
    val exerciseIds: List<String> = emptyList(),
    /** PWA format: 0 = Sunday .. 6 = Saturday */
    val scheduledDays: List<Int> = emptyList(),
    val archived: Boolean = false,
    val group: String = "",
    val automatic: Boolean = false,
    val order: Int = 0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    val forgeExerciseKind: String? = null,
    val modalityConfig: ModalityConfig? = null,
)

@Serializable
data class SharedPrescriptionWire(
    val exerciseId: String,
    val position: Int? = null,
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
)

@Serializable
data class SharePayloadV1(
    val v: Int = 1,
    val kind: String = "routine",
    val routine: SharedRoutineWire,
    val exercises: List<SharedExerciseWire> = emptyList(),
    val forgePrescriptions: List<SharedPrescriptionWire> = emptyList(),
)

enum class MappingResolution { REUSE, CREATE }

data class RoutineShareMapping(
    val kind: MappingResolution,
    val originalId: String,
    val localId: String,
    val name: String,
)

data class RoutineShareImportPlan(
    val suggestedRoutineName: String,
    val routine: Routine,
    val exercisesToCreate: List<Exercise>,
    val prescriptions: List<RoutineExercise>,
    val mapping: List<RoutineShareMapping>,
)

object RoutineShareCodec {

    private const val SHARE_BASE_URL = "https://setcounter.app/"
    private const val MAX_SHARE_INPUT_CHARS = 512_000
    private val SHARE_FRAGMENT_REGEX = Regex("""(?:#|&)share=([A-Za-z0-9_-]+)""")
    private val BARE_TOKEN_REGEX = Regex("""^[A-Za-z0-9_-]{12,}$""")

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeShareUrl(detail: RoutineWithExercises): String {
        val r = detail.routine
        val pwaDays = r.scheduledDays.mapNotNull { isoDay ->
            when (isoDay) {
                7 -> 0
                in 1..6 -> isoDay
                else -> null
            }
        }.distinct()

        val routineWire = SharedRoutineWire(
            id = r.id,
            name = r.name,
            exerciseIds = detail.items.map { it.exercise.id },
            scheduledDays = pwaDays,
            archived = false,
            group = r.folderGroup,
            automatic = r.automatic,
            order = r.sortOrder,
            createdAt = r.createdAt,
            updatedAt = r.updatedAt,
            deletedAt = null,
        )

        val firstRxByExId = buildMap {
            detail.items.forEach { putIfAbsent(it.exercise.id, it.prescription) }
        }
        val uniqueExercises = detail.items.map { it.exercise }.distinctBy { it.id }
        val exercisesWire = uniqueExercises.mapIndexed { idx, ex ->
            val rx = firstRxByExId[ex.id]
            SharedExerciseWire(
                id = ex.id,
                name = ex.name,
                kind = toPwaKind(ex.kind),
                muscleGroups = ex.muscleGroups.map(::toPwaMuscle).distinct(),
                forgeGranularMuscles = if (ex.muscleGroups.any { it.isSubMuscle }) {
                    ex.muscleGroups.map(::toGranularMuscle).distinct()
                } else {
                    emptyList()
                },
                equipment = ex.equipment.map(::toPwaEquipment),
                unilateral = ex.unilateral,
                alternativeIds = emptyList(),
                notes = ex.notes,
                imageIds = emptyList(),
                targetSets = rx?.targetSets ?: ex.defaultSets,
                targetWeightKg = rx?.targetWeightKg ?: ex.defaultWeightKg,
                targetReps = rx?.targetReps ?: ex.defaultReps,
                targetRepsMax = rx?.targetRepsMax ?: ex.defaultRepsMax,
                targetTimeSeconds = rx?.targetTimeSeconds ?: ex.defaultTimeSeconds,
                targetDistanceMeters = rx?.targetDistanceMeters ?: ex.defaultDistanceMeters,
                targetRir = rx?.targetRir ?: ex.defaultRir,
                targetRirMax = rx?.targetRirMax ?: ex.defaultRirMax,
                restSeconds = rx?.restSeconds ?: ex.defaultRestSeconds,
                setTargets = rx?.setTargets ?: ex.defaultSetTargets,
                weightCountMode = if (ex.weightCountMode == WeightCountMode.PER_SIDE) "per_side" else "total",
                weightIncludesBar = ex.weightIncludesBar,
                barWeightKg = ex.customBarWeightKg,
                archived = false,
                order = idx,
                createdAt = ex.createdAt,
                updatedAt = ex.updatedAt,
                deletedAt = null,
                forgeExerciseKind = if (ex.kind !in ExerciseKind.pwaClassicKinds) toForgeKind(ex.kind) else null,
                modalityConfig = ex.modalityConfig?.takeUnless { it.isEmpty() },
            )
        }

        val prescriptionsWire = detail.items.mapIndexed { pos, item ->
            val rx = item.prescription
            SharedPrescriptionWire(
                exerciseId = item.exercise.id,
                position = pos,
                targetSets = rx.targetSets,
                targetWeightKg = rx.targetWeightKg,
                targetReps = rx.targetReps,
                targetRepsMax = rx.targetRepsMax,
                targetTimeSeconds = rx.targetTimeSeconds,
                targetDistanceMeters = rx.targetDistanceMeters,
                targetRir = rx.targetRir,
                targetRirMax = rx.targetRirMax,
                restSeconds = rx.restSeconds,
                setTargets = rx.setTargets,
                supersetGroup = rx.supersetGroup,
                tabataWorkSeconds = rx.tabataWorkSeconds,
                tabataRestSeconds = rx.tabataRestSeconds,
                tabataRounds = rx.tabataRounds,
                notes = rx.notes,
                kindOverride = rx.kindOverride,
                modalityConfig = rx.modalityConfig?.takeUnless { it.isEmpty() },
            )
        }

        val payload = SharePayloadV1(
            v = 1,
            kind = "routine",
            routine = routineWire,
            exercises = exercisesWire,
            forgePrescriptions = prescriptionsWire,
        )
        val rawJson = json.encodeToString(payload)
        val encoded = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(rawJson.toByteArray(Charsets.UTF_8))
        return "${SHARE_BASE_URL}#share=$encoded"
    }

    fun parseSharePlan(
        rawInput: String,
        existingExercises: List<Exercise>,
        existingRoutineNames: Collection<String>,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): RoutineShareImportPlan? {
        val trimmed = rawInput.trim()
        if (trimmed.length > MAX_SHARE_INPUT_CHARS) return null
        val token = SHARE_FRAGMENT_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
            ?: if (BARE_TOKEN_REGEX.matches(trimmed)) trimmed else null
        if (token == null || token.length > MAX_SHARE_INPUT_CHARS) return null

        val decodedJson = runCatching {
            val padded = when (token.length % 4) {
                2 -> "$token=="
                3 -> "$token="
                else -> token
            }
            String(Base64.getUrlDecoder().decode(padded), Charsets.UTF_8)
        }.getOrNull() ?: return null

        val payload = runCatching {
            json.decodeFromString<SharePayloadV1>(decodedJson)
        }.getOrNull() ?: return null

        if (payload.v != 1 || payload.kind != "routine") return null

        val activeByNorm = existingExercises
            .filterNot { it.isArchived }
            .associateBy { UnitConverter.normalizeSearch(it.name) }

        val mappings = mutableListOf<RoutineShareMapping>()
        val idMap = mutableMapOf<String, String>()
        val toCreate = mutableListOf<Exercise>()
        val srcExercisesById = payload.exercises.associateBy { it.id }

        payload.exercises.forEach { src ->
            val match = activeByNorm[UnitConverter.normalizeSearch(src.name)]
            if (match != null) {
                idMap[src.id] = match.id
                mappings += RoutineShareMapping(
                    kind = MappingResolution.REUSE,
                    originalId = src.id,
                    localId = match.id,
                    name = match.name,
                )
            } else {
                val newId = UUID.randomUUID().toString()
                idMap[src.id] = newId
                mappings += RoutineShareMapping(
                    kind = MappingResolution.CREATE,
                    originalId = src.id,
                    localId = newId,
                    name = src.name,
                )
                val broadFromWire = src.muscleGroups.mapNotNull(::fromPwaMuscle).distinct()
                val granularFromWire = src.forgeGranularMuscles.mapNotNull(::fromPwaMuscle).distinct()
                val resolvedMuscles = if (
                    granularFromWire.isNotEmpty() &&
                    (broadFromWire.isEmpty() || granularFromWire.map { it.broadGroup }.toSet() == broadFromWire.toSet())
                ) {
                    granularFromWire
                } else {
                    broadFromWire
                }
                toCreate += Exercise(
                    id = newId,
                    name = src.name.trim().ifEmpty { "Shared Exercise" },
                    kind = src.forgeExerciseKind?.let(::fromPwaKind) ?: fromPwaKind(src.kind),
                    muscleGroups = resolvedMuscles,
                    equipment = src.equipment.mapNotNull(::fromPwaEquipment).distinct(),
                    unilateral = src.unilateral,
                    alternativeIds = emptyList(),
                    notes = src.notes,
                    imagePaths = emptyList(),
                    defaultSets = src.targetSets,
                    defaultWeightKg = src.targetWeightKg,
                    defaultReps = src.targetReps,
                    defaultRepsMax = src.targetRepsMax,
                    defaultTimeSeconds = src.targetTimeSeconds,
                    defaultDistanceMeters = src.targetDistanceMeters,
                    defaultRir = src.targetRir,
                    defaultRirMax = src.targetRirMax,
                    defaultRestSeconds = src.restSeconds,
                    defaultSetTargets = src.setTargets,
                    weightCountMode = if (src.weightCountMode == "per_side") WeightCountMode.PER_SIDE else WeightCountMode.TOTAL,
                    weightIncludesBar = src.weightIncludesBar,
                    customBarWeightKg = src.barWeightKg,
                    isArchived = false,
                    createdAt = nowEpochMs,
                    updatedAt = nowEpochMs,
                    modalityConfig = src.modalityConfig?.takeUnless { it.isEmpty() },
                )
            }
        }

        val uniqueName = deduplicateName(
            baseName = payload.routine.name.trim().ifEmpty { "Shared Routine" },
            existingNames = existingRoutineNames,
        )
        val routineId = UUID.randomUUID().toString()
        val isoDays = payload.routine.scheduledDays.mapNotNull { d ->
            when (d) {
                0 -> 7
                in 1..6 -> d
                else -> null
            }
        }.distinct().sorted()

        val routine = Routine(
            id = routineId,
            name = uniqueName,
            description = "",
            folderGroup = normalizeFolderGroup(payload.routine.group),
            scheduledDays = isoDays,
            isArchived = false,
            automatic = payload.routine.automatic,
            sortOrder = 0,
            createdAt = nowEpochMs,
            updatedAt = nowEpochMs,
        )

        val forgeRxByPos = payload.forgePrescriptions
            .mapNotNull { rx ->
                val posKey = rx.position ?: rx.exerciseId.toIntOrNull()
                posKey?.let { it to rx }
            }
            .toMap()
        val forgeRxByOrigEx = payload.forgePrescriptions.associateBy { it.exerciseId }
        val prescriptions = payload.routine.exerciseIds.mapIndexedNotNull { pos, origExId ->
            val localExId = idMap[origExId] ?: return@mapIndexedNotNull null
            val customRx = forgeRxByPos[pos]?.takeIf {
                it.exerciseId == origExId || it.exerciseId == pos.toString()
            } ?: payload.forgePrescriptions.getOrNull(pos)?.takeIf { it.exerciseId == origExId }
                ?: forgeRxByOrigEx[origExId]
            val srcEx = srcExercisesById[origExId]
            RoutineExercise(
                id = UUID.randomUUID().toString(),
                routineId = routineId,
                exerciseId = localExId,
                position = pos,
                targetSets = (customRx?.targetSets ?: srcEx?.targetSets ?: 3).coerceAtLeast(1),
                targetWeightKg = customRx?.targetWeightKg ?: srcEx?.targetWeightKg,
                targetReps = customRx?.targetReps ?: srcEx?.targetReps,
                targetRepsMax = customRx?.targetRepsMax ?: srcEx?.targetRepsMax,
                targetTimeSeconds = customRx?.targetTimeSeconds ?: srcEx?.targetTimeSeconds,
                targetDistanceMeters = customRx?.targetDistanceMeters ?: srcEx?.targetDistanceMeters,
                targetRir = customRx?.targetRir ?: srcEx?.targetRir,
                targetRirMax = customRx?.targetRirMax ?: srcEx?.targetRirMax,
                restSeconds = customRx?.restSeconds ?: srcEx?.restSeconds,
                setTargets = customRx?.setTargets ?: srcEx?.setTargets.orEmpty(),
                supersetGroup = customRx?.supersetGroup,
                tabataWorkSeconds = customRx?.tabataWorkSeconds,
                tabataRestSeconds = customRx?.tabataRestSeconds,
                tabataRounds = customRx?.tabataRounds,
                notes = customRx?.notes.orEmpty(),
                kindOverride = customRx?.kindOverride,
                modalityConfig = customRx?.modalityConfig?.takeUnless { it.isEmpty() },
            )
        }

        return RoutineShareImportPlan(
            suggestedRoutineName = uniqueName,
            routine = routine,
            exercisesToCreate = toCreate,
            prescriptions = prescriptions,
            mapping = mappings,
        )
    }

    suspend fun applyImportPlan(
        plan: RoutineShareImportPlan,
        exerciseRepo: ExerciseRepository,
        routineRepo: RoutineRepository,
    ): String {
        if (plan.exercisesToCreate.isNotEmpty()) {
            exerciseRepo.upsertAll(plan.exercisesToCreate)
        }
        val nextSort = (routineRepo.getAllWithExercises().maxOfOrNull { it.routine.sortOrder } ?: -1) + 1
        val savedRoutine = plan.routine.copy(sortOrder = nextSort)
        routineRepo.saveRoutineWithExercises(savedRoutine, plan.prescriptions)
        return savedRoutine.id
    }

    private fun deduplicateName(baseName: String, existingNames: Collection<String>): String {
        val normExisting = existingNames.map { UnitConverter.normalizeSearch(it) }.toSet()
        if (UnitConverter.normalizeSearch(baseName) !in normExisting) return baseName
        var n = 2
        while (UnitConverter.normalizeSearch("$baseName ($n)") in normExisting) {
            n += 1
        }
        return "$baseName ($n)"
    }

    private fun toPwaKind(kind: ExerciseKind): String = when (kind) {
        ExerciseKind.WEIGHT_REPS,
        ExerciseKind.REST_PAUSE,
        ExerciseKind.TEMPO -> "weight_reps"
        ExerciseKind.WEIGHT_TIME -> "weight_time"
        ExerciseKind.WEIGHT_REPS_TIME_DISTANCE -> "weight_reps_time_distance"
        ExerciseKind.TIME,
        ExerciseKind.TABATA,
        ExerciseKind.EMOM,
        ExerciseKind.AMRAP,
        ExerciseKind.ISOMETRIC_HOLD -> "time"
        ExerciseKind.DISTANCE -> "distance"
        ExerciseKind.BODYWEIGHT_REPS,
        ExerciseKind.ASSISTED_REPS -> "bodyweight_reps"
        ExerciseKind.BODYWEIGHT_TIME -> "bodyweight_time"
    }

    private fun toForgeKind(kind: ExerciseKind): String = when (kind) {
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

    private fun fromPwaKind(raw: String): ExerciseKind = when (raw) {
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
        else -> ExerciseKind.WEIGHT_REPS
    }

    private fun toPwaMuscle(m: MuscleGroup): String = toGranularMuscle(m.broadGroup)

    private fun toGranularMuscle(m: MuscleGroup): String = when (m) {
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

    private fun fromPwaMuscle(raw: String): MuscleGroup? = when (raw) {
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

    private fun toPwaEquipment(eq: Equipment): String = when (eq) {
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

    private fun fromPwaEquipment(raw: String): Equipment? = when (raw) {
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
}
