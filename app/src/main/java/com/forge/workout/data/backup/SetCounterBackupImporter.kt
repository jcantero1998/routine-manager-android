package com.forge.workout.data.backup

import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.BodyMeasurementEntry
import com.forge.workout.domain.model.BodyweightEntry
import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.MesoProgression
import com.forge.workout.domain.model.MesoProgressionMode
import com.forge.workout.domain.model.MesoWeekOverride
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.SetTarget
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.Side
import com.forge.workout.domain.model.ThemeColor
import com.forge.workout.domain.model.ThemeMode
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.model.normalizeFolderGroup
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.UUID

data class SetCounterImportPreview(
    val payload: ForgeBackupPayload,
    val exerciseCount: Int,
    val routineCount: Int,
    val sessionCount: Int,
    val bodyweightCount: Int,
    val measurementCount: Int,
    val mesocycleCount: Int = 0,
)

/**
 * Imports snapshots exported by the SetCounter / Routine Manager Angular PWA
 * (`routine-manager-YYYY-MM-DD.json`).
 *
 * SetCounter exports a flat JSON object (`Map<String, String>`) where each `setCounter:*`
 * entry's value is a double-encoded JSON string `{ "schemaVersion": N, "data": ... }`
 * and arrays may include soft-deleted tombstones (`deletedAt != null`).
 */
object SetCounterBackupImporter {

    private data class ParsedExercises(
        val live: List<Exercise>,
        val liveById: Map<String, Exercise>,
        val allById: Map<String, Exercise>,
        val extractedImages: Map<String, String> = emptyMap(),
    )

    private data class ParsedRoutines(
        val routines: List<Routine>,
        val routineExercises: List<RoutineExercise>,
        val allNamesById: Map<String, String>,
    )

    private val json = Json { ignoreUnknownKeys = true }

    fun parseSetCounterSnapshot(rawJson: String): Result<SetCounterImportPreview> = runCatching {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val hasAppKey = root.keys.any { it.startsWith("setCounter") }
        require(hasAppKey) { "File does not contain SetCounter snapshot keys." }

        val imageStore = parseImageStore(root)
        val parsedExercises = parseExercises(
            dataElement = unwrapStoreData(root["setCounter:exercises"]),
            imageStore = imageStore,
        )
        val parsedRoutines = parseRoutines(
            dataElement = unwrapStoreData(root["setCounter:routines"]),
            liveExercisesById = parsedExercises.liveById,
        )
        val liveRoutineIds = parsedRoutines.routines.map { it.id }.toSet()

        val sessions = parseSessions(
            dataElement = unwrapStoreData(root["setCounter:sessions"]),
            allRoutineNamesById = parsedRoutines.allNamesById,
            allExercisesById = parsedExercises.allById,
        )
        val bodyweight = parseBodyweight(unwrapStoreData(root["setCounter:bodyweight"]))
        val measurements = parseMeasurements(unwrapStoreData(root["setCounter:measurements"]))
        val mesocycles = parseMesocycles(
            dataElement = unwrapStoreData(root["setCounter:mesocycles"]),
            liveRoutineIds = liveRoutineIds,
        )
        val settings = parseSettings(unwrapStoreData(root["setCounter:settings"]))

        val payload = ForgeBackupPayload(
            exportedAt = System.currentTimeMillis(),
            settings = settings,
            exercises = parsedExercises.live,
            routines = parsedRoutines.routines,
            routineExercises = parsedRoutines.routineExercises,
            sessions = sessions,
            bodyweight = bodyweight,
            measurements = measurements,
            mesocycles = mesocycles,
            exerciseImages = parsedExercises.extractedImages,
        )

        SetCounterImportPreview(
            payload = payload,
            exerciseCount = parsedExercises.live.size,
            routineCount = parsedRoutines.routines.size,
            sessionCount = sessions.size,
            bodyweightCount = bodyweight.size,
            measurementCount = measurements.size,
            mesocycleCount = mesocycles.size,
        )
    }

    private fun unwrapStoreData(element: JsonElement?): JsonElement? {
        if (element == null) return null
        val inner = if (element is JsonPrimitive && element.isString) {
            runCatching { json.parseToJsonElement(element.content) }.getOrNull() ?: return null
        } else {
            element
        }
        return if (inner is JsonObject && inner.containsKey("data")) {
            inner["data"]
        } else {
            inner
        }
    }

    private fun parseImageStore(root: JsonObject): Map<String, String> {
        val out = linkedMapOf<String, String>()
        listOf("setCounter:exerciseImages", "setCounter:images", "exerciseImages", "images").forEach { key ->
            val data = unwrapStoreData(root[key]) ?: return@forEach
            when (data) {
                is JsonObject -> {
                    data.forEach { (id, value) ->
                        extractImageString(value)?.let { out[id] = it }
                    }
                }
                is JsonArray -> {
                    data.forEach { item ->
                        val obj = item as? JsonObject ?: return@forEach
                        val id = obj.str("id") ?: return@forEach
                        val img = listOf("dataUrl", "data", "base64", "blob", "url", "image")
                            .firstNotNullOfOrNull { field -> extractImageString(obj[field]) }
                        if (img != null) out[id] = img
                    }
                }
                else -> Unit
            }
        }
        return out
    }

    private fun extractImageString(el: JsonElement?): String? {
        if (el == null) return null
        if (el is JsonPrimitive && el.isString) {
            val s = el.content.trim()
            return s.takeIf { it.isNotEmpty() }
        }
        if (el is JsonObject) {
            return listOf("dataUrl", "data", "base64", "blob", "url")
                .firstNotNullOfOrNull { field -> el.str(field)?.trim()?.takeIf { it.isNotEmpty() } }
        }
        return null
    }

    private fun parseExercises(
        dataElement: JsonElement?,
        imageStore: Map<String, String> = emptyMap(),
    ): ParsedExercises {
        val arr = dataElement as? JsonArray ?: return ParsedExercises(emptyList(), emptyMap(), emptyMap())
        val rawLive = mutableListOf<Exercise>()
        val allById = linkedMapOf<String, Exercise>()
        val extractedImages = linkedMapOf<String, String>()
        for (item in arr) {
            val obj = item as? JsonObject ?: continue
            val id = obj.str("id") ?: continue
            val name = obj.str("name")?.trim().orEmpty()
            if (name.isEmpty()) continue

            val kind = mapKind(obj.str("forgeExerciseKind") ?: obj.str("kind"))
            val broadMuscles = (obj["muscleGroups"] as? JsonArray)?.mapNotNull {
                mapMuscle(it.strSafe())
            }?.distinct().orEmpty()
            val granularMuscles = (obj["forgeGranularMuscles"] as? JsonArray)?.mapNotNull {
                mapMuscle(it.strSafe())
            }?.distinct().orEmpty()
            val muscles = if (
                granularMuscles.isNotEmpty() &&
                (broadMuscles.isEmpty() || granularMuscles.map { it.broadGroup }.toSet() == broadMuscles.toSet())
            ) {
                granularMuscles
            } else {
                broadMuscles
            }
            val equipment = (obj["equipment"] as? JsonArray)?.mapNotNull {
                mapEquipment(it.strSafe())
            }?.distinct().orEmpty()
            val altIds = (obj["alternativeIds"] as? JsonArray)?.mapNotNull { it.strSafe() }.orEmpty()
            val setTargets = (obj["setTargets"] as? JsonArray)?.mapNotNull { st ->
                val stObj = st as? JsonObject ?: return@mapNotNull null
                SetTarget(
                    weightKg = stObj.dbl("weightKg"),
                    reps = stObj.int("reps"),
                    repsMax = stObj.int("repsMax"),
                    timeSeconds = stObj.int("timeSeconds"),
                    distanceMeters = stObj.dbl("distanceMeters"),
                    rir = stObj.int("rir"),
                    rirMax = stObj.int("rirMax"),
                )
            }.orEmpty()

            val isLive = obj["deletedAt"]?.longOrNullSafe() == null
            val imagePaths = mutableListOf<String>()
            val imageIds = (obj["imageIds"] as? JsonArray)?.mapNotNull { it.strSafe() }.orEmpty()
            imageIds.forEach { imgId ->
                val resolved = imageStore[imgId]
                if (resolved != null) {
                    val key = "pwa_$imgId"
                    imagePaths += key
                    if (isLive) extractedImages[key] = resolved
                }
            }
            listOf("forgeImages", "imageUrls", "images").forEach { field ->
                (obj[field] as? JsonArray)?.forEachIndexed { idx, imgEl ->
                    val rawImg = extractImageString(imgEl) ?: return@forEachIndexed
                    if (rawImg.startsWith("http://", ignoreCase = true) ||
                        rawImg.startsWith("https://", ignoreCase = true)
                    ) {
                        imagePaths += rawImg
                    } else {
                        val key = "pwa_inline_${id}_$idx"
                        imagePaths += key
                        if (isLive) extractedImages[key] = rawImg
                    }
                }
            }
            obj.str("imageData")?.trim()?.takeIf { it.isNotEmpty() }?.let { rawImg ->
                val key = "pwa_inline_$id"
                imagePaths += key
                if (isLive) extractedImages[key] = rawImg
            }

            val ex = Exercise(
                id = id,
                name = name,
                kind = kind,
                muscleGroups = muscles,
                equipment = equipment,
                unilateral = obj.bool("unilateral") ?: false,
                alternativeIds = altIds,
                notes = obj.str("notes") ?: "",
                imagePaths = imagePaths.distinct(),
                defaultSets = obj.int("targetSets"),
                defaultWeightKg = obj.dbl("targetWeightKg"),
                defaultReps = obj.int("targetReps"),
                defaultRepsMax = obj.int("targetRepsMax"),
                defaultTimeSeconds = obj.int("targetTimeSeconds"),
                defaultDistanceMeters = obj.dbl("targetDistanceMeters"),
                defaultRir = obj.int("targetRir"),
                defaultRirMax = obj.int("targetRirMax"),
                defaultRestSeconds = obj.int("restSeconds"),
                defaultSetTargets = setTargets,
                weightCountMode = if (obj.str("weightCountMode") == "per_side") {
                    WeightCountMode.PER_SIDE
                } else {
                    WeightCountMode.TOTAL
                },
                weightIncludesBar = obj.bool("weightIncludesBar") ?: true,
                customBarWeightKg = obj.dbl("barWeightKg"),
                isArchived = obj.bool("archived") ?: false,
                createdAt = obj.lng("createdAt") ?: System.currentTimeMillis(),
                updatedAt = obj.lng("updatedAt") ?: System.currentTimeMillis(),
            )
            allById[id] = ex
            if (obj["deletedAt"]?.longOrNullSafe() == null) {
                rawLive += ex
            }
        }
        val liveIds = rawLive.map { it.id }.toSet()
        val prunedLive = rawLive.map { ex ->
            ex.copy(alternativeIds = ex.alternativeIds.filter { it in liveIds })
        }
        return ParsedExercises(
            live = prunedLive,
            liveById = prunedLive.associateBy { it.id },
            allById = allById,
            extractedImages = extractedImages,
        )
    }

    private fun parseRoutines(
        dataElement: JsonElement?,
        liveExercisesById: Map<String, Exercise>,
    ): ParsedRoutines {
        val arr = dataElement as? JsonArray ?: return ParsedRoutines(emptyList(), emptyList(), emptyMap())
        val routines = mutableListOf<Routine>()
        val routineExercises = mutableListOf<RoutineExercise>()
        val allNamesById = linkedMapOf<String, String>()

        for ((idx, item) in arr.withIndex()) {
            val obj = item as? JsonObject ?: continue
            val id = obj.str("id") ?: continue
            val name = obj.str("name")?.trim().orEmpty()
            if (name.isEmpty()) continue
            allNamesById[id] = name
            if (obj["deletedAt"]?.longOrNullSafe() != null) continue

            // SetCounter WeekDay uses 0 = Sunday .. 6 = Saturday. Forge uses ISO 1 = Mon .. 7 = Sun.
            val scheduledDays = (obj["scheduledDays"] as? JsonArray)?.mapNotNull { el ->
                val scDay = el.intOrNullSafe() ?: return@mapNotNull null
                when (scDay) {
                    0 -> 7
                    in 1..6 -> scDay
                    else -> null
                }
            }?.distinct().orEmpty()

            routines += Routine(
                id = id,
                name = name,
                description = "",
                folderGroup = normalizeFolderGroup(obj.str("group") ?: ""),
                scheduledDays = scheduledDays,
                isArchived = obj.bool("archived") ?: false,
                automatic = obj.bool("automatic") ?: false,
                sortOrder = obj.int("order") ?: idx,
                createdAt = obj.lng("createdAt") ?: System.currentTimeMillis(),
                updatedAt = obj.lng("updatedAt") ?: System.currentTimeMillis(),
            )

            val exIds = (obj["exerciseIds"] as? JsonArray)?.mapNotNull { it.strSafe() }.orEmpty()
            var pos = 0
            for (exId in exIds) {
                val ex = liveExercisesById[exId] ?: continue
                val computedSets = maxOf(ex.defaultSets ?: 0, ex.defaultSetTargets.size).coerceAtLeast(1)
                routineExercises += RoutineExercise(
                    id = UUID.randomUUID().toString(),
                    routineId = id,
                    exerciseId = ex.id,
                    position = pos++,
                    targetSets = computedSets,
                    targetWeightKg = ex.defaultWeightKg,
                    targetReps = ex.defaultReps,
                    targetRepsMax = ex.defaultRepsMax,
                    targetTimeSeconds = ex.defaultTimeSeconds,
                    targetDistanceMeters = ex.defaultDistanceMeters,
                    targetRir = ex.defaultRir,
                    targetRirMax = ex.defaultRirMax,
                    restSeconds = ex.defaultRestSeconds,
                    setTargets = ex.defaultSetTargets,
                    notes = "",
                )
            }
        }
        return ParsedRoutines(routines, routineExercises, allNamesById)
    }

    private fun parseSessions(
        dataElement: JsonElement?,
        allRoutineNamesById: Map<String, String>,
        allExercisesById: Map<String, Exercise>,
    ): List<SerializedSessionBundle> {
        val arr = dataElement as? JsonArray ?: return emptyList()
        return arr.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            if (obj["deletedAt"]?.longOrNullSafe() != null) return@mapNotNull null
            val sessionId = obj.str("id") ?: return@mapNotNull null
            val routineId = obj.str("routineId")
            val startedAt = obj.lng("startedAt") ?: return@mapNotNull null
            val endedAt = obj.lng("endedAt") ?: startedAt
            val status = SessionStatus.COMPLETED

            val warmupObj = obj["warmup"] as? JsonObject
            val cooldownObj = obj["cooldown"] as? JsonObject

            val pwaMesoDay = obj.int("mesoDay")
            val forgeMesoDay = pwaMesoDay?.let { if (it == 0) 6 else (it - 1).coerceIn(0, 6) }

            val session = WorkoutSession(
                id = sessionId,
                routineId = routineId,
                routineNameSnapshot = routineId?.let { allRoutineNamesById[it] } ?: "",
                status = status,
                startedAt = startedAt,
                endedAt = endedAt,
                pausedAt = null,
                totalPausedMs = 0L,
                warmupDurationMs = warmupObj?.lng("durationMs"),
                warmupNotes = warmupObj?.str("notes") ?: "",
                cooldownDurationMs = cooldownObj?.lng("durationMs"),
                cooldownNotes = cooldownObj?.str("notes") ?: "",
                notes = obj.str("notes") ?: "",
                mesocycleId = obj.str("mesocycleId"),
                mesoWeekIndex = obj.int("mesoWeekIndex"),
                mesoDay = forgeMesoDay,
                createdAt = obj.lng("createdAt") ?: startedAt,
                updatedAt = obj.lng("updatedAt") ?: endedAt,
            )

            val entriesArr = obj["entries"] as? JsonArray ?: JsonArray(emptyList())
            val entries = entriesArr.mapIndexedNotNull { entryIdx, entryEl ->
                val eObj = entryEl as? JsonObject ?: return@mapIndexedNotNull null
                val exId = eObj.str("exerciseId") ?: return@mapIndexedNotNull null
                val ex = allExercisesById[exId]
                val entryId = UUID.randomUUID().toString()

                val entry = SessionEntry(
                    id = entryId,
                    sessionId = sessionId,
                    exerciseId = exId,
                    position = entryIdx,
                    exerciseNameSnapshot = ex?.name ?: "Archived Exercise",
                    exerciseKindSnapshot = ex?.kind ?: ExerciseKind.WEIGHT_REPS,
                    unilateralSnapshot = ex?.unilateral ?: false,
                    weightCountModeSnapshot = ex?.weightCountMode ?: WeightCountMode.TOTAL,
                    weightIncludesBarSnapshot = ex?.weightIncludesBar ?: true,
                    barWeightKgSnapshot = ex?.customBarWeightKg,
                    defaultRestSecondsSnapshot = ex?.defaultRestSeconds,
                    targetSummarySnapshot = "",
                    notes = eObj.str("notes") ?: "",
                )

                val setsArr = eObj["sets"] as? JsonArray ?: JsonArray(emptyList())
                val sets = setsArr.mapIndexedNotNull { setIdx, setEl ->
                    val sObj = setEl as? JsonObject ?: return@mapIndexedNotNull null
                    LoggedSet(
                        id = sObj.str("id") ?: UUID.randomUUID().toString(),
                        sessionEntryId = entryId,
                        position = setIdx,
                        setType = mapSetKind(sObj.str("kind")),
                        side = mapSide(sObj.str("side")),
                        weightKg = sObj.dbl("weightKg"),
                        reps = sObj.int("reps"),
                        timeSeconds = sObj.int("timeSeconds"),
                        distanceMeters = sObj.dbl("distanceMeters"),
                        rpe = sObj.dbl("rpe"),
                        rir = sObj.int("rir"),
                        restOverrideSeconds = sObj.int("restOverrideSeconds"),
                        firstHalfCompletedAt = sObj.lng("firstHalfCompletedAt"),
                        completedAt = sObj.lng("completedAt"),
                        notes = sObj.str("notes") ?: "",
                    )
                }

                SerializedEntryBundle(entry = entry, sets = sets)
            }

            SerializedSessionBundle(session = session, entries = entries)
        }
    }

    private fun parseBodyweight(dataElement: JsonElement?): List<BodyweightEntry> {
        val arr = dataElement as? JsonArray ?: return emptyList()
        return arr.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            if (obj["deletedAt"]?.longOrNullSafe() != null) return@mapNotNull null
            val id = obj.str("id") ?: return@mapNotNull null
            val takenAt = obj.lng("takenAt") ?: return@mapNotNull null
            val weightKg = obj.dbl("weightKg") ?: return@mapNotNull null
            BodyweightEntry(
                id = id,
                takenAt = takenAt,
                weightKg = weightKg,
                notes = obj.str("notes") ?: "",
                createdAt = obj.lng("createdAt") ?: takenAt,
                updatedAt = obj.lng("updatedAt") ?: takenAt,
            )
        }
    }

    private fun parseMeasurements(dataElement: JsonElement?): List<BodyMeasurementEntry> {
        val arr = dataElement as? JsonArray ?: return emptyList()
        return arr.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            if (obj["deletedAt"]?.longOrNullSafe() != null) return@mapNotNull null
            val id = obj.str("id") ?: return@mapNotNull null
            val takenAt = obj.lng("takenAt") ?: return@mapNotNull null
            BodyMeasurementEntry(
                id = id,
                takenAt = takenAt,
                neckCm = obj.dbl("neckCm"),
                chestCm = obj.dbl("chestCm"),
                waistCm = obj.dbl("waistCm"),
                hipsCm = obj.dbl("hipsCm"),
                leftArmCm = obj.dbl("leftArmCm"),
                rightArmCm = obj.dbl("rightArmCm"),
                leftThighCm = obj.dbl("leftThighCm"),
                rightThighCm = obj.dbl("rightThighCm"),
                leftCalfCm = obj.dbl("leftCalfCm"),
                rightCalfCm = obj.dbl("rightCalfCm"),
                notes = obj.str("notes") ?: "",
                createdAt = obj.lng("createdAt") ?: takenAt,
                updatedAt = obj.lng("updatedAt") ?: takenAt,
            )
        }
    }

    private fun parseSettings(dataElement: JsonElement?): AppSettings {
        val obj = dataElement as? JsonObject ?: return AppSettings()
        val defaults = AppSettings()
        val timerPresets = (obj["timerPresetsSeconds"] as? JsonArray)
            ?.mapNotNull { it.intOrNullSafe()?.takeIf { s -> s in 5..36000 } }
            ?.distinct()
            ?.takeIf { it.isNotEmpty() }
            ?: defaults.timerPresetsSeconds

        val availablePlates = (obj["availablePlatesKg"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.doubleOrNull?.takeIf { p -> p > 0.0 } }
            ?.takeIf { it.isNotEmpty() }
            ?: defaults.availablePlatesKg

        val backupObj = obj["backup"] as? JsonObject

        return AppSettings(
            themeMode = when (obj.str("theme")) {
                "light" -> ThemeMode.LIGHT
                "dark" -> ThemeMode.DARK
                else -> ThemeMode.SYSTEM
            },
            themeColor = when (obj.str("themeColor")) {
                "vibrant" -> ThemeColor.VIBRANT
                "azure-blue", "cobalt" -> ThemeColor.COBALT
                "cyan-orange" -> ThemeColor.CYAN
                "magenta-violet" -> ThemeColor.VIOLET
                "rose-red" -> ThemeColor.ROSE
                else -> defaults.themeColor
            },
            language = when (obj.str("lang")?.lowercase()) {
                "es" -> AppLanguage.ES
                "en" -> AppLanguage.EN
                else -> AppLanguage.SYSTEM
            },
            weightUnit = if (obj.str("weightUnit") == "lb") WeightUnit.LB else WeightUnit.KG,
            defaultBarbellKg = obj.dbl("defaultBarbellKg") ?: defaults.defaultBarbellKg,
            defaultRestSeconds = obj.int("defaultRestSeconds") ?: defaults.defaultRestSeconds,
            preWarningSeconds = obj.int("preWarningSeconds") ?: defaults.preWarningSeconds,
            autoRestTimer = obj.bool("autoRestTimer") ?: defaults.autoRestTimer,
            autoCloseRest = obj.bool("autoCloseRest") ?: defaults.autoCloseRest,
            soundEnabled = obj.bool("soundEnabled") ?: defaults.soundEnabled,
            vibrationEnabled = obj.bool("hapticsEnabled") ?: defaults.vibrationEnabled,
            notificationsEnabled = obj.bool("notificationsEnabled") ?: defaults.notificationsEnabled,
            warmupScreenEnabled = obj.bool("warmupScreenEnabled") ?: defaults.warmupScreenEnabled,
            cooldownScreenEnabled = obj.bool("cooldownScreenEnabled") ?: defaults.cooldownScreenEnabled,
            unilateralHalfSets = obj.bool("unilateralHalfSets") ?: defaults.unilateralHalfSets,
            unilateralHalfRestSeconds = obj.int("unilateralHalfRestSeconds") ?: defaults.unilateralHalfRestSeconds,
            showEffectiveWeight = obj.bool("showEffectiveWeight") ?: defaults.showEffectiveWeight,
            includeBodyweightInE1rm = obj.bool("includeBodyweightInE1rm") ?: defaults.includeBodyweightInE1rm,
            firstDayOfWeek = if (obj.int("firstDayOfWeek") == 0) 7 else 1,
            availablePlatesKg = availablePlates,
            timerPresetsSeconds = timerPresets,
            prepCountdownSeconds = obj.int("prepCountdownSeconds") ?: defaults.prepCountdownSeconds,
            intervalBeepEnabled = obj.bool("intervalBeepEnabled") ?: defaults.intervalBeepEnabled,
            intervalBeepSeconds = (obj.int("intervalBeepSeconds") ?: defaults.intervalBeepSeconds).coerceAtLeast(1),
            autoSecondsPerRep = obj.int("autoSecondsPerRep") ?: defaults.autoSecondsPerRep,
            autoVoiceCues = obj.bool("autoVoiceCues") ?: defaults.autoVoiceCues,
            autoCountdownCues = obj.bool("autoCountdownCues") ?: defaults.autoCountdownCues,
            oledDimEnabled = obj.bool("oledDimEnabled") ?: defaults.oledDimEnabled,
            oledDimAfterSeconds = (obj.int("oledDimAfterSeconds") ?: defaults.oledDimAfterSeconds).coerceIn(15, 600),
            autoOpenSetDialog = obj.bool("autoOpenSetDialog") ?: defaults.autoOpenSetDialog,
            autoBackupEnabled = backupObj?.bool("enabled") ?: defaults.autoBackupEnabled,
            autoBackupIntervalDays = (backupObj?.int("intervalDays") ?: defaults.autoBackupIntervalDays).coerceIn(1, 90),
            autoBackupKeepCopies = (backupObj?.int("keepCopies") ?: defaults.autoBackupKeepCopies).coerceIn(1, 20),
            gcAutoEnabled = obj.bool("gcAuto") ?: defaults.gcAutoEnabled,
            gcIntervalDays = (obj.int("gcIntervalDays") ?: defaults.gcIntervalDays).coerceIn(1, 180),
        )
    }

    private fun parseMesocycles(
        dataElement: JsonElement?,
        liveRoutineIds: Set<String>,
    ): List<Mesocycle> {
        val arr = dataElement as? JsonArray ?: return emptyList()
        fun rotatePwaWeekToForge(weekArr: JsonArray?): List<String?> {
            val pwa = (0 until 7).map { idx ->
                weekArr?.getOrNull(idx)?.strSafe()?.takeIf { it in liveRoutineIds }
            }
            // PWA 0 = Sunday .. 6 = Saturday -> Forge 0 = Monday .. 6 = Sunday
            return (0 until 7).map { forgeIdx -> pwa[(forgeIdx + 1) % 7] }
        }
        return arr.mapIndexedNotNull { idx, item ->
            val obj = item as? JsonObject ?: return@mapIndexedNotNull null
            if (obj["deletedAt"]?.longOrNullSafe() != null) return@mapIndexedNotNull null
            val id = obj.str("id") ?: return@mapIndexedNotNull null
            val name = obj.str("name")?.trim().orEmpty()
            if (name.isEmpty()) return@mapIndexedNotNull null

            val progObj = obj["progression"] as? JsonObject
            val mode = when (progObj?.str("mode")) {
                "percent" -> MesoProgressionMode.PERCENT
                "absolute" -> MesoProgressionMode.ABSOLUTE
                else -> MesoProgressionMode.NONE
            }
            val progression = MesoProgression(
                mode = mode,
                perWeek = progObj?.dbl("perWeek") ?: 0.0,
                deloadWeeks = (progObj?.get("deloadWeeks") as? JsonArray)
                    ?.mapNotNull { it.intOrNullSafe() }
                    .orEmpty(),
                deloadFactorPct = progObj?.int("deloadFactorPct") ?: 60,
            )

            val overrides = (obj["weekOverrides"] as? JsonArray)?.mapNotNull { el ->
                val ov = el as? JsonObject ?: return@mapNotNull null
                val wkIdx = ov.int("weekIndex") ?: return@mapNotNull null
                val daysArr = ov["days"] as? JsonArray
                MesoWeekOverride(
                    weekIndex = wkIdx,
                    label = ov.str("label") ?: "",
                    deload = ov.bool("deload") ?: false,
                    days = daysArr?.let { rotatePwaWeekToForge(it) },
                    progressionOverridePct = ov.int("progressionOverridePct"),
                )
            }.orEmpty()

            Mesocycle(
                id = id,
                name = name,
                notes = obj.str("notes") ?: "",
                startDate = obj.lng("startDate"),
                weekCount = (obj.int("weekCount") ?: 4).coerceIn(1, 16),
                baseWeek = rotatePwaWeekToForge(obj["baseWeek"] as? JsonArray),
                weekOverrides = overrides,
                progression = progression,
                isArchived = obj.bool("archived") ?: false,
                sortOrder = obj.int("order") ?: idx,
                createdAt = obj.lng("createdAt") ?: System.currentTimeMillis(),
                updatedAt = obj.lng("updatedAt") ?: System.currentTimeMillis(),
            )
        }
    }

    private fun mapKind(raw: String?): ExerciseKind = when (raw) {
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
        else -> ExerciseKind.WEIGHT_REPS
    }

    private fun mapMuscle(raw: String?): MuscleGroup? = when (raw) {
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

    private fun mapEquipment(raw: String?): Equipment? = when (raw) {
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

    private fun mapSetKind(raw: String?): SetType = when (raw) {
        "warmup" -> SetType.WARMUP
        "dropset" -> SetType.DROPSET
        "failure" -> SetType.FAILURE
        else -> SetType.WORKING
    }

    private fun mapSide(raw: String?): Side = when (raw) {
        "left" -> Side.LEFT
        "right" -> Side.RIGHT
        else -> Side.BOTH
    }

    private fun JsonObject.str(key: String): String? = this[key]?.strSafe()
    private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull
    private fun JsonObject.int(key: String): Int? = this[key]?.intOrNullSafe()
    private fun JsonObject.lng(key: String): Long? = this[key]?.longOrNullSafe()
    private fun JsonObject.dbl(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull

    private fun JsonElement.strSafe(): String? {
        val p = this as? JsonPrimitive ?: return null
        return if (p.isString) p.content else null
    }

    private fun JsonElement.intOrNullSafe(): Int? = (this as? JsonPrimitive)?.intOrNull
    private fun JsonElement.longOrNullSafe(): Long? = (this as? JsonPrimitive)?.longOrNull
}
