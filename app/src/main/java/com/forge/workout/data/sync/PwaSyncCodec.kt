package com.forge.workout.data.sync

import com.forge.workout.data.auth.TrainerProfile
import com.forge.workout.data.auth.UserProfile
import com.forge.workout.data.backup.SerializedEntryBundle
import com.forge.workout.data.backup.SerializedSessionBundle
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
import com.forge.workout.domain.model.ModalityConfig
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.SetTarget
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.Side
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.model.normalizeFolderGroup
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

data class SyncEnvelope(
    val id: String,
    val updatedAt: Long,
    val deletedAt: Long?,
)

object PwaSyncCodec {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun extractEnvelope(obj: JsonObject): SyncEnvelope? {
        val id = obj.str("id") ?: return null
        val updatedAt = obj.lng("updatedAt") ?: obj.lng("createdAt") ?: 0L
        val deletedAt = obj.lng("deletedAt")
        return SyncEnvelope(id = id, updatedAt = updatedAt, deletedAt = deletedAt)
    }

    fun stampTombstone(payloadJson: String, deletedAt: Long, updatedAt: Long): String {
        val obj = runCatching { json.parseToJsonElement(payloadJson).jsonObject }.getOrNull()
            ?: buildJsonObject { }
        return buildJsonObject {
            for ((k, v) in obj) {
                put(k, v)
            }
            put("deletedAt", deletedAt)
            put("updatedAt", updatedAt)
        }.toString()
    }

    fun minimalTombstone(id: String, createdAt: Long, updatedAt: Long, deletedAt: Long): String =
        buildJsonObject {
            put("id", id)
            put("archived", false)
            put("order", 0)
            put("createdAt", createdAt)
            put("updatedAt", updatedAt)
            put("deletedAt", deletedAt)
        }.toString()

    // -------------------------------------------------------------------------
    // Exercise
    // -------------------------------------------------------------------------

    fun encodeExercise(
        ex: Exercise,
        deletedAt: Long? = null,
        encodedImages: List<String> = emptyList(),
        preservedImageIds: List<String> = emptyList(),
    ): JsonObject = buildJsonObject {
        put("id", ex.id)
        put("name", ex.name)
        put("kind", ex.kind.toPwaBaseWire())
        if (ex.kind !in ExerciseKind.pwaClassicKinds) {
            put("forgeExerciseKind", ex.kind.toWire())
        }
        ex.modalityConfig?.takeUnless { it.isEmpty() }?.let { cfg ->
            put("forgeModalityConfig", json.parseToJsonElement(json.encodeToString(cfg)))
        }
        put(
            "muscleGroups",
            buildJsonArray {
                ex.muscleGroups.map { it.broadGroup }.distinct().forEach { add(JsonPrimitive(it.toWire())) }
            },
        )
        if (ex.muscleGroups.any { it.isSubMuscle }) {
            put(
                "forgeGranularMuscles",
                buildJsonArray {
                    ex.muscleGroups.distinct().forEach { add(JsonPrimitive(it.toWire())) }
                },
            )
        }
        put("equipment", buildJsonArray { ex.equipment.forEach { add(JsonPrimitive(it.toWire())) } })
        put("unilateral", ex.unilateral)
        put("alternativeIds", buildJsonArray { ex.alternativeIds.forEach { add(JsonPrimitive(it)) } })
        putNullableNumber("targetWeightKg", ex.defaultWeightKg)
        putNullableInt("targetSets", ex.defaultSets)
        putNullableInt("targetReps", ex.defaultReps)
        putNullableInt("targetRepsMax", ex.defaultRepsMax)
        putNullableInt("targetTimeSeconds", ex.defaultTimeSeconds)
        putNullableNumber("targetDistanceMeters", ex.defaultDistanceMeters)
        putNullableInt("restSeconds", ex.defaultRestSeconds)
        putNullableInt("targetRir", ex.defaultRir)
        putNullableInt("targetRirMax", ex.defaultRirMax)
        put("setTargets", encodeSetTargets(ex.defaultSetTargets))
        put("weightCountMode", if (ex.weightCountMode == WeightCountMode.PER_SIDE) "per_side" else "total")
        put("weightIncludesBar", ex.weightIncludesBar)
        putNullableNumber("barWeightKg", ex.customBarWeightKg)
        put("notes", ex.notes)
        put("imageIds", buildJsonArray { preservedImageIds.forEach { add(JsonPrimitive(it)) } })
        if (encodedImages.isNotEmpty()) {
            put("forgeImages", buildJsonArray { encodedImages.forEach { add(JsonPrimitive(it)) } })
        }
        put("archived", ex.isArchived)
        put("order", 0)
        put("createdAt", ex.createdAt)
        put("updatedAt", ex.updatedAt)
        putNullableLong("deletedAt", deletedAt)
    }

    fun extractRemoteImages(obj: JsonObject): List<String> {
        val candidates = mutableListOf<String>()
        listOf("forgeImages", "imageUrls", "images").forEach { key ->
            (obj[key] as? JsonArray)?.forEach { item ->
                val raw = item.strSafe()?.trim().orEmpty()
                if (raw.startsWith("data:image/", ignoreCase = true) ||
                    raw.startsWith("http://", ignoreCase = true) ||
                    raw.startsWith("https://", ignoreCase = true)
                ) {
                    candidates += raw
                }
            }
        }
        return candidates.distinct()
    }

    fun decodeExercise(obj: JsonObject, fallbackUpdatedAt: Long = 0L): Exercise? {
        val id = obj.str("id") ?: return null
        val name = obj.str("name")?.trim().orEmpty()
        if (name.isEmpty()) return null
        val created = obj.lng("createdAt") ?: fallbackUpdatedAt
        val updated = obj.lng("updatedAt") ?: fallbackUpdatedAt
        val broadFromWire = (obj["muscleGroups"] as? JsonArray)
            ?.mapNotNull { parseMuscle(it.strSafe()) }
            ?.distinct()
            .orEmpty()
        val granularFromWire = (obj["forgeGranularMuscles"] as? JsonArray)
            ?.mapNotNull { parseMuscle(it.strSafe()) }
            ?.distinct()
            .orEmpty()
        val resolvedMuscles = if (
            granularFromWire.isNotEmpty() &&
            (broadFromWire.isEmpty() || granularFromWire.map { it.broadGroup }.toSet() == broadFromWire.toSet())
        ) {
            granularFromWire
        } else {
            broadFromWire
        }

        val resolvedKind = obj.str("forgeExerciseKind")?.let { parseKindOrNull(it) }
            ?: parseKind(obj.str("kind"))
        val resolvedModalityConfig = obj["forgeModalityConfig"]?.let { el ->
            runCatching { json.decodeFromString<ModalityConfig>(el.toString()) }.getOrNull()
        }?.takeUnless { it.isEmpty() }

        return Exercise(
            id = id,
            name = name,
            kind = resolvedKind,
            muscleGroups = resolvedMuscles,
            equipment = (obj["equipment"] as? JsonArray)
                ?.mapNotNull { parseEquipment(it.strSafe()) }
                ?.distinct()
                .orEmpty(),
            unilateral = obj.bool("unilateral") ?: false,
            alternativeIds = (obj["alternativeIds"] as? JsonArray)
                ?.mapNotNull { it.strSafe() }
                .orEmpty(),
            notes = obj.str("notes") ?: "",
            imagePaths = extractRemoteImages(obj).filter {
                it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
            },
            defaultSets = obj.int("targetSets"),
            defaultWeightKg = obj.dbl("targetWeightKg"),
            defaultReps = obj.int("targetReps"),
            defaultRepsMax = obj.int("targetRepsMax"),
            defaultTimeSeconds = obj.int("targetTimeSeconds"),
            defaultDistanceMeters = obj.dbl("targetDistanceMeters"),
            defaultRir = obj.int("targetRir"),
            defaultRirMax = obj.int("targetRirMax"),
            defaultRestSeconds = obj.int("restSeconds"),
            defaultSetTargets = decodeSetTargets(obj["setTargets"]),
            weightCountMode = if (obj.str("weightCountMode") == "per_side") {
                WeightCountMode.PER_SIDE
            } else {
                WeightCountMode.TOTAL
            },
            weightIncludesBar = obj.bool("weightIncludesBar") ?: true,
            customBarWeightKg = obj.dbl("barWeightKg"),
            isArchived = obj.bool("archived") ?: false,
            createdAt = created,
            updatedAt = updated,
            modalityConfig = resolvedModalityConfig,
        )
    }

    // -------------------------------------------------------------------------
    // Routine (with optional Forge per-routine prescriptions metadata)
    // -------------------------------------------------------------------------

    fun encodeRoutine(rwe: RoutineWithExercises, deletedAt: Long? = null): JsonObject {
        val r = rwe.routine
        val sortedItems = rwe.items.sortedBy { it.prescription.position }
        val pwaDays = r.scheduledDays.mapNotNull { iso -> isoDayToPwa(iso) }.distinct()
        return buildJsonObject {
            put("id", r.id)
            put("name", r.name)
            put("exerciseIds", buildJsonArray { sortedItems.forEach { add(JsonPrimitive(it.prescription.exerciseId)) } })
            put("scheduledDays", buildJsonArray { pwaDays.forEach { add(JsonPrimitive(it)) } })
            put("automatic", r.automatic)
            put("group", normalizeFolderGroup(r.folderGroup))
            put("archived", r.isArchived)
            put("order", r.sortOrder)
            put("createdAt", r.createdAt)
            put("updatedAt", r.updatedAt)
            putNullableLong("deletedAt", deletedAt)
            // Non-breaking Forge metadata fields (ignored cleanly by Angular PWA validator)
            if (r.description.isNotEmpty()) {
                put("forgeDescription", r.description)
            }
            put(
                "forgePrescriptions",
                json.parseToJsonElement(
                    json.encodeToString(sortedItems.map { it.prescription }),
                ),
            )
        }
    }

    data class DecodedRoutine(
        val routine: Routine,
        val prescriptions: List<RoutineExercise>,
    )

    fun decodeRoutine(
        obj: JsonObject,
        exercisesById: Map<String, Exercise>,
        existingPrescriptions: List<RoutineExercise> = emptyList(),
        fallbackUpdatedAt: Long = 0L,
    ): DecodedRoutine? {
        val id = obj.str("id") ?: return null
        val name = obj.str("name")?.trim().orEmpty()
        if (name.isEmpty()) return null
        val created = obj.lng("createdAt") ?: fallbackUpdatedAt
        val updated = obj.lng("updatedAt") ?: fallbackUpdatedAt

        val scheduledDays = (obj["scheduledDays"] as? JsonArray)?.mapNotNull { el ->
            el.intOrNullSafe()?.let { pwaDayToIso(it) }
        }?.distinct().orEmpty()

        val routine = Routine(
            id = id,
            name = name,
            description = obj.str("forgeDescription") ?: "",
            folderGroup = normalizeFolderGroup(obj.str("group") ?: ""),
            scheduledDays = scheduledDays,
            isArchived = obj.bool("archived") ?: false,
            automatic = obj.bool("automatic") ?: false,
            sortOrder = obj.int("order") ?: 0,
            createdAt = created,
            updatedAt = updated,
        )

        val exerciseIds = (obj["exerciseIds"] as? JsonArray)
            ?.mapNotNull { it.strSafe() }
            .orEmpty()

        val forgeRxList = runCatching {
            obj["forgePrescriptions"]?.jsonArray?.let { arr ->
                json.decodeFromString<List<RoutineExercise>>(arr.toString())
            }
        }.getOrNull()

        val prescriptions: List<RoutineExercise> = if (
            forgeRxList != null &&
            forgeRxList.map { it.exerciseId } == exerciseIds
        ) {
            forgeRxList.mapIndexed { idx, rx ->
                rx.copy(routineId = id, position = idx)
            }
        } else {
            val remainingExisting = existingPrescriptions.sortedBy { it.position }.toMutableList()
            exerciseIds.mapIndexed { idx, exId ->
                val reusedIdx = remainingExisting.indexOfFirst { it.exerciseId == exId }
                if (reusedIdx >= 0) {
                    remainingExisting.removeAt(reusedIdx).copy(routineId = id, position = idx)
                } else {
                    val ex = exercisesById[exId]
                    val computedSets = if (ex != null) {
                        maxOf(ex.defaultSets ?: 0, ex.defaultSetTargets.size).coerceAtLeast(1)
                    } else 3
                    RoutineExercise(
                        id = "$id-rx-$idx",
                        routineId = id,
                        exerciseId = exId,
                        position = idx,
                        targetSets = computedSets,
                        targetWeightKg = ex?.defaultWeightKg,
                        targetReps = ex?.defaultReps,
                        targetRepsMax = ex?.defaultRepsMax,
                        targetTimeSeconds = ex?.defaultTimeSeconds,
                        targetDistanceMeters = ex?.defaultDistanceMeters,
                        targetRir = ex?.defaultRir,
                        targetRirMax = ex?.defaultRirMax,
                        restSeconds = ex?.defaultRestSeconds,
                        setTargets = ex?.defaultSetTargets ?: emptyList(),
                        notes = "",
                    )
                }
            }
        }

        return DecodedRoutine(routine = routine, prescriptions = prescriptions)
    }

    // -------------------------------------------------------------------------
    // WorkoutSession (COMPLETED sessions only)
    // -------------------------------------------------------------------------

    fun encodeSession(details: WorkoutSessionWithDetails, deletedAt: Long? = null): JsonObject {
        val s = details.session
        val sortedEntries = details.entries.sortedBy { it.entry.position }
        return buildJsonObject {
            put("id", s.id)
            putNullableString("routineId", s.routineId)
            put("startedAt", s.startedAt)
            putNullableLong("endedAt", s.endedAt)
            put(
                "entries",
                buildJsonArray {
                    for (entryBundle in sortedEntries) {
                        val e = entryBundle.entry
                        val sortedSets = entryBundle.sets.sortedBy { it.position }
                        add(
                            buildJsonObject {
                                put("exerciseId", e.exerciseId)
                                put("notes", e.notes)
                                put(
                                    "sets",
                                    buildJsonArray {
                                        for (st in sortedSets) {
                                            add(
                                                buildJsonObject {
                                                    put("id", st.id)
                                                    put("kind", st.setType.toWire())
                                                    put("side", st.side.toWire())
                                                    putNullableNumber("weightKg", st.weightKg)
                                                    putNullableInt("reps", st.reps)
                                                    if (st.rightWeightKg != null) {
                                                        put("forgeRightWeightKg", st.rightWeightKg)
                                                    }
                                                    if (st.rightReps != null) {
                                                        put("forgeRightReps", st.rightReps)
                                                    }
                                                    putNullableInt("timeSeconds", st.timeSeconds)
                                                    putNullableNumber("distanceMeters", st.distanceMeters)
                                                    putNullableNumber("rpe", st.rpe)
                                                    putNullableInt("rir", st.rir)
                                                    putNullableInt("restOverrideSeconds", st.restOverrideSeconds)
                                                    putNullableLong("completedAt", st.completedAt)
                                                    putNullableLong("firstHalfCompletedAt", st.firstHalfCompletedAt)
                                                    put("notes", st.notes)
                                                },
                                            )
                                        }
                                    },
                                )
                                // Non-breaking Forge entry snapshot metadata
                                put("forgeExerciseNameSnapshot", e.exerciseNameSnapshot)
                                put("forgeExerciseKindSnapshot", e.exerciseKindSnapshot.toWire())
                                e.modalityConfig?.takeUnless { it.isEmpty() }?.let { cfg ->
                                    put("forgeModalityConfig", json.parseToJsonElement(json.encodeToString(cfg)))
                                }
                                put("forgeUnilateralSnapshot", e.unilateralSnapshot)
                                put(
                                    "forgeWeightCountModeSnapshot",
                                    if (e.weightCountModeSnapshot == WeightCountMode.PER_SIDE) "per_side" else "total",
                                )
                                put("forgeWeightIncludesBarSnapshot", e.weightIncludesBarSnapshot)
                                putNullableNumber("forgeBarWeightKgSnapshot", e.barWeightKgSnapshot)
                                putNullableInt("forgeDefaultRestSecondsSnapshot", e.defaultRestSecondsSnapshot)
                                if (e.targetSummarySnapshot.isNotEmpty()) {
                                    put("forgeTargetSummarySnapshot", e.targetSummarySnapshot)
                                }
                                if (!e.supersetGroup.isNullOrBlank()) {
                                    put("forgeSupersetGroup", e.supersetGroup)
                                }
                                putNullableInt("forgeTabataWorkSeconds", e.tabataWorkSeconds)
                                putNullableInt("forgeTabataRestSeconds", e.tabataRestSeconds)
                                putNullableInt("forgeTabataRounds", e.tabataRounds)
                            },
                        )
                    }
                },
            )
            put("notes", s.notes)
            put("archived", false)
            put("order", 0)
            put("createdAt", s.createdAt)
            put("updatedAt", s.updatedAt)
            putNullableLong("deletedAt", deletedAt)
            if (s.warmupDurationMs != null || s.warmupNotes.isNotEmpty()) {
                put(
                    "warmup",
                    buildJsonObject {
                        put("durationMs", s.warmupDurationMs ?: 0L)
                        put("notes", s.warmupNotes)
                    },
                )
            } else {
                put("warmup", JsonNull)
            }
            if (s.cooldownDurationMs != null || s.cooldownNotes.isNotEmpty()) {
                put(
                    "cooldown",
                    buildJsonObject {
                        put("durationMs", s.cooldownDurationMs ?: 0L)
                        put("notes", s.cooldownNotes)
                    },
                )
            } else {
                put("cooldown", JsonNull)
            }
            putNullableString("mesocycleId", s.mesocycleId)
            putNullableInt("mesoWeekIndex", s.mesoWeekIndex)
            putNullableInt("mesoDay", s.mesoDay?.let { (it + 1) % 7 })
            // Non-breaking Forge session metadata
            if (s.routineNameSnapshot.isNotEmpty()) {
                put("forgeRoutineNameSnapshot", s.routineNameSnapshot)
            }
            if (s.totalPausedMs > 0L) {
                put("forgeTotalPausedMs", s.totalPausedMs)
            }
        }
    }

    fun decodeSession(
        obj: JsonObject,
        routineNamesById: Map<String, String> = emptyMap(),
        exercisesById: Map<String, Exercise> = emptyMap(),
        fallbackUpdatedAt: Long = 0L,
    ): SerializedSessionBundle? {
        val sessionId = obj.str("id") ?: return null
        val routineId = obj.str("routineId")
        val startedAt = obj.lng("startedAt") ?: return null
        val endedAt = obj.lng("endedAt") ?: startedAt
        val warmupObj = obj["warmup"] as? JsonObject
        val cooldownObj = obj["cooldown"] as? JsonObject
        val pwaMesoDay = obj.int("mesoDay")
        val forgeMesoDay = pwaMesoDay?.let { (it + 6) % 7 }

        val session = WorkoutSession(
            id = sessionId,
            routineId = routineId,
            routineNameSnapshot = obj.str("forgeRoutineNameSnapshot")
                ?: routineId?.let { routineNamesById[it] }
                ?: "",
            status = SessionStatus.COMPLETED,
            startedAt = startedAt,
            endedAt = endedAt,
            pausedAt = null,
            totalPausedMs = obj.lng("forgeTotalPausedMs") ?: 0L,
            warmupDurationMs = warmupObj?.lng("durationMs"),
            warmupNotes = warmupObj?.str("notes") ?: "",
            cooldownDurationMs = cooldownObj?.lng("durationMs"),
            cooldownNotes = cooldownObj?.str("notes") ?: "",
            notes = obj.str("notes") ?: "",
            mesocycleId = obj.str("mesocycleId"),
            mesoWeekIndex = obj.int("mesoWeekIndex"),
            mesoDay = forgeMesoDay,
            createdAt = obj.lng("createdAt") ?: startedAt,
            updatedAt = obj.lng("updatedAt") ?: fallbackUpdatedAt.takeIf { it > 0L } ?: endedAt,
        )

        val entriesArr = obj["entries"] as? JsonArray ?: JsonArray(emptyList())
        val entries = entriesArr.mapIndexedNotNull { entryIdx, entryEl ->
            val eObj = entryEl as? JsonObject ?: return@mapIndexedNotNull null
            val exId = eObj.str("exerciseId") ?: return@mapIndexedNotNull null
            val ex = exercisesById[exId]
            val entryId = "${sessionId}-entry-$entryIdx"

            val entry = SessionEntry(
                id = entryId,
                sessionId = sessionId,
                exerciseId = exId,
                position = entryIdx,
                exerciseNameSnapshot = eObj.str("forgeExerciseNameSnapshot")
                    ?: ex?.name
                    ?: "Archived Exercise",
                exerciseKindSnapshot = eObj.str("forgeExerciseKindSnapshot")?.let { parseKind(it) }
                    ?: ex?.kind
                    ?: ExerciseKind.WEIGHT_REPS,
                unilateralSnapshot = eObj.bool("forgeUnilateralSnapshot")
                    ?: ex?.unilateral
                    ?: false,
                weightCountModeSnapshot = when (eObj.str("forgeWeightCountModeSnapshot")) {
                    "per_side" -> WeightCountMode.PER_SIDE
                    "total" -> WeightCountMode.TOTAL
                    else -> ex?.weightCountMode ?: WeightCountMode.TOTAL
                },
                weightIncludesBarSnapshot = eObj.bool("forgeWeightIncludesBarSnapshot")
                    ?: ex?.weightIncludesBar
                    ?: true,
                barWeightKgSnapshot = eObj.dbl("forgeBarWeightKgSnapshot")
                    ?: ex?.customBarWeightKg,
                defaultRestSecondsSnapshot = eObj.int("forgeDefaultRestSecondsSnapshot")
                    ?: ex?.defaultRestSeconds,
                targetSummarySnapshot = eObj.str("forgeTargetSummarySnapshot") ?: "",
                supersetGroup = eObj.str("forgeSupersetGroup")?.takeIf { it.isNotBlank() },
                tabataWorkSeconds = eObj.int("forgeTabataWorkSeconds"),
                tabataRestSeconds = eObj.int("forgeTabataRestSeconds"),
                tabataRounds = eObj.int("forgeTabataRounds"),
                notes = eObj.str("notes") ?: "",
                modalityConfig = eObj["forgeModalityConfig"]?.let { el ->
                    runCatching { json.decodeFromString<ModalityConfig>(el.toString()) }.getOrNull()
                }?.takeUnless { it.isEmpty() },
            )

            val setsArr = eObj["sets"] as? JsonArray ?: JsonArray(emptyList())
            val sets = setsArr.mapIndexedNotNull { setIdx, setEl ->
                val sObj = setEl as? JsonObject ?: return@mapIndexedNotNull null
                LoggedSet(
                    id = sObj.str("id") ?: "${entryId}-set-$setIdx",
                    sessionEntryId = entryId,
                    position = setIdx,
                    setType = parseSetType(sObj.str("kind")),
                    side = parseSide(sObj.str("side")),
                    weightKg = sObj.dbl("weightKg"),
                    reps = sObj.int("reps"),
                    rightWeightKg = sObj.dbl("forgeRightWeightKg"),
                    rightReps = sObj.int("forgeRightReps"),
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
        return SerializedSessionBundle(session = session, entries = entries)
    }

    // -------------------------------------------------------------------------
    // Mesocycle
    // -------------------------------------------------------------------------

    fun encodeMesocycle(meso: Mesocycle, deletedAt: Long? = null): JsonObject {
        fun encodeForgeWeekToPwa(days: List<String?>): JsonArray = buildJsonArray {
            for (pwaIdx in 0 until 7) {
                val id = days.getOrNull((pwaIdx + 6) % 7)
                add(if (id != null) JsonPrimitive(id) else JsonNull)
            }
        }
        return buildJsonObject {
            put("id", meso.id)
            put("name", meso.name)
            put("notes", meso.notes)
            putNullableLong("startDate", meso.startDate)
            put("weekCount", meso.weekCount)
            put("baseWeek", encodeForgeWeekToPwa(meso.baseWeek))
            put(
                "weekOverrides",
                buildJsonArray {
                    for (ov in meso.weekOverrides) {
                        add(
                            buildJsonObject {
                                put("weekIndex", ov.weekIndex)
                                put("label", ov.label)
                                put("deload", ov.deload)
                                if (ov.days != null) {
                                    put("days", encodeForgeWeekToPwa(ov.days))
                                } else {
                                    put("days", JsonNull)
                                }
                                putNullableInt("progressionOverridePct", ov.progressionOverridePct)
                            },
                        )
                    }
                },
            )
            put(
                "progression",
                buildJsonObject {
                    put(
                        "mode",
                        when (meso.progression.mode) {
                            MesoProgressionMode.PERCENT -> "percent"
                            MesoProgressionMode.ABSOLUTE -> "absolute"
                            MesoProgressionMode.NONE -> "none"
                        },
                    )
                    put("perWeek", meso.progression.perWeek)
                    put(
                        "deloadWeeks",
                        buildJsonArray { meso.progression.deloadWeeks.forEach { add(JsonPrimitive(it)) } },
                    )
                    put("deloadFactorPct", meso.progression.deloadFactorPct)
                },
            )
            put("archived", meso.isArchived)
            put("order", meso.sortOrder)
            put("createdAt", meso.createdAt)
            put("updatedAt", meso.updatedAt)
            putNullableLong("deletedAt", deletedAt)
        }
    }

    fun decodeMesocycle(obj: JsonObject, fallbackUpdatedAt: Long = 0L): Mesocycle? {
        val id = obj.str("id") ?: return null
        val name = obj.str("name")?.trim().orEmpty()
        if (name.isEmpty()) return null

        fun rotatePwaWeekToForge(arr: JsonArray?): List<String?> {
            val pwa = (0 until 7).map { idx -> arr?.getOrNull(idx)?.strSafe() }
            return (0 until 7).map { forgeIdx -> pwa[(forgeIdx + 1) % 7] }
        }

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

        return Mesocycle(
            id = id,
            name = name,
            notes = obj.str("notes") ?: "",
            startDate = obj.lng("startDate"),
            weekCount = (obj.int("weekCount") ?: 4).coerceIn(1, 16),
            baseWeek = rotatePwaWeekToForge(obj["baseWeek"] as? JsonArray),
            weekOverrides = overrides,
            progression = progression,
            isArchived = obj.bool("archived") ?: false,
            sortOrder = obj.int("order") ?: 0,
            createdAt = obj.lng("createdAt") ?: fallbackUpdatedAt,
            updatedAt = obj.lng("updatedAt") ?: fallbackUpdatedAt,
        )
    }

    // -------------------------------------------------------------------------
    // Bodyweight
    // -------------------------------------------------------------------------

    fun encodeBodyweight(bw: BodyweightEntry, deletedAt: Long? = null): JsonObject = buildJsonObject {
        put("id", bw.id)
        put("takenAt", bw.takenAt)
        put("weightKg", bw.weightKg)
        put("notes", bw.notes)
        put("archived", false)
        put("order", 0)
        put("createdAt", bw.createdAt)
        put("updatedAt", bw.updatedAt)
        putNullableLong("deletedAt", deletedAt)
    }

    fun decodeBodyweight(obj: JsonObject, fallbackUpdatedAt: Long = 0L): BodyweightEntry? {
        val id = obj.str("id") ?: return null
        val takenAt = obj.lng("takenAt") ?: return null
        val weightKg = obj.dbl("weightKg") ?: return null
        return BodyweightEntry(
            id = id,
            takenAt = takenAt,
            weightKg = weightKg,
            notes = obj.str("notes") ?: "",
            createdAt = obj.lng("createdAt") ?: takenAt,
            updatedAt = obj.lng("updatedAt") ?: fallbackUpdatedAt.takeIf { it > 0L } ?: takenAt,
        )
    }

    // -------------------------------------------------------------------------
    // Measurements
    // -------------------------------------------------------------------------

    fun encodeMeasurement(m: BodyMeasurementEntry, deletedAt: Long? = null): JsonObject = buildJsonObject {
        put("id", m.id)
        put("takenAt", m.takenAt)
        putNullableNumber("neckCm", m.neckCm)
        putNullableNumber("chestCm", m.chestCm)
        putNullableNumber("waistCm", m.waistCm)
        putNullableNumber("hipsCm", m.hipsCm)
        putNullableNumber("leftArmCm", m.leftArmCm)
        putNullableNumber("rightArmCm", m.rightArmCm)
        putNullableNumber("leftThighCm", m.leftThighCm)
        putNullableNumber("rightThighCm", m.rightThighCm)
        putNullableNumber("leftCalfCm", m.leftCalfCm)
        putNullableNumber("rightCalfCm", m.rightCalfCm)
        put("notes", m.notes)
        put("archived", false)
        put("order", 0)
        put("createdAt", m.createdAt)
        put("updatedAt", m.updatedAt)
        putNullableLong("deletedAt", deletedAt)
    }

    fun decodeMeasurement(obj: JsonObject, fallbackUpdatedAt: Long = 0L): BodyMeasurementEntry? {
        val id = obj.str("id") ?: return null
        val takenAt = obj.lng("takenAt") ?: return null
        return BodyMeasurementEntry(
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
            updatedAt = obj.lng("updatedAt") ?: fallbackUpdatedAt.takeIf { it > 0L } ?: takenAt,
        )
    }

    // -------------------------------------------------------------------------
    // Profiles & Trainer Profiles
    // -------------------------------------------------------------------------

    fun encodeProfile(p: UserProfile, deletedAt: Long? = null): JsonObject = buildJsonObject {
        put("id", p.id)
        put("displayName", p.displayName)
        putNullableString("avatarUrl", p.avatarUrl)
        putNullableString("locale", p.locale)
        put("isTrainer", p.isTrainer)
        put("archived", false)
        put("order", 0)
        put("createdAt", p.createdAt)
        put("updatedAt", p.updatedAt)
        putNullableLong("deletedAt", deletedAt)
    }

    fun decodeProfile(obj: JsonObject, fallbackUpdatedAt: Long = 0L): UserProfile? {
        val id = obj.str("id") ?: return null
        return UserProfile(
            id = id,
            displayName = obj.str("displayName") ?: "",
            avatarUrl = obj.str("avatarUrl"),
            locale = obj.str("locale"),
            isTrainer = obj.bool("isTrainer") ?: false,
            createdAt = obj.lng("createdAt") ?: fallbackUpdatedAt,
            updatedAt = obj.lng("updatedAt") ?: fallbackUpdatedAt,
        )
    }

    fun encodeTrainerProfile(tp: TrainerProfile, deletedAt: Long? = null): JsonObject = buildJsonObject {
        put("id", tp.id)
        put("businessName", tp.businessName)
        put("bio", tp.bio)
        putNullableString("brandColor", tp.brandColor)
        val certsEl = runCatching { json.parseToJsonElement(tp.certificationsJson) }.getOrNull()
        put("certifications", if (certsEl is JsonArray) certsEl else JsonArray(emptyList()))
        put("archived", false)
        put("order", 0)
        put("createdAt", tp.createdAt)
        put("updatedAt", tp.updatedAt)
        putNullableLong("deletedAt", deletedAt)
    }

    fun decodeTrainerProfile(obj: JsonObject, fallbackUpdatedAt: Long = 0L): TrainerProfile? {
        val id = obj.str("id") ?: return null
        val certsArr = obj["certifications"] as? JsonArray ?: JsonArray(emptyList())
        return TrainerProfile(
            id = id,
            businessName = obj.str("businessName") ?: "",
            bio = obj.str("bio") ?: "",
            brandColor = obj.str("brandColor"),
            certificationsJson = certsArr.toString(),
            createdAt = obj.lng("createdAt") ?: fallbackUpdatedAt,
            updatedAt = obj.lng("updatedAt") ?: fallbackUpdatedAt,
        )
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private fun encodeSetTargets(targets: List<SetTarget>): JsonArray = buildJsonArray {
        for (st in targets) {
            add(
                buildJsonObject {
                    putNullableNumber("weightKg", st.weightKg)
                    putNullableInt("reps", st.reps)
                    putNullableInt("repsMax", st.repsMax)
                    putNullableInt("timeSeconds", st.timeSeconds)
                    putNullableNumber("distanceMeters", st.distanceMeters)
                    putNullableInt("rir", st.rir)
                    putNullableInt("rirMax", st.rirMax)
                },
            )
        }
    }

    private fun decodeSetTargets(element: JsonElement?): List<SetTarget> {
        val arr = element as? JsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            SetTarget(
                weightKg = obj.dbl("weightKg"),
                reps = obj.int("reps"),
                repsMax = obj.int("repsMax"),
                timeSeconds = obj.int("timeSeconds"),
                distanceMeters = obj.dbl("distanceMeters"),
                rir = obj.int("rir"),
                rirMax = obj.int("rirMax"),
            )
        }
    }

    private fun isoDayToPwa(iso: Int): Int? = when (iso) {
        7 -> 0
        in 1..6 -> iso
        else -> null
    }

    private fun pwaDayToIso(pwa: Int): Int? = when (pwa) {
        0 -> 7
        in 1..6 -> pwa
        else -> null
    }

    private fun ExerciseKind.toPwaBaseWire(): String = when (this) {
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

    private fun ExerciseKind.toWire(): String = when (this) {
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

    private fun parseKindOrNull(raw: String?): ExerciseKind? = when (raw) {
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

    private fun parseKind(raw: String?): ExerciseKind =
        parseKindOrNull(raw) ?: ExerciseKind.WEIGHT_REPS

    private fun MuscleGroup.toWire(): String = when (this) {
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

    private fun parseMuscle(raw: String?): MuscleGroup? = when (raw) {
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

    private fun Equipment.toWire(): String = when (this) {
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

    private fun parseEquipment(raw: String?): Equipment? = when (raw) {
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

    private fun SetType.toWire(): String = when (this) {
        SetType.WARMUP -> "warmup"
        SetType.WORKING -> "working"
        SetType.DROPSET -> "dropset"
        SetType.FAILURE -> "failure"
    }

    private fun parseSetType(raw: String?): SetType = when (raw) {
        "warmup" -> SetType.WARMUP
        "dropset" -> SetType.DROPSET
        "failure" -> SetType.FAILURE
        else -> SetType.WORKING
    }

    private fun Side.toWire(): String = when (this) {
        Side.BOTH -> "both"
        Side.LEFT -> "left"
        Side.RIGHT -> "right"
    }

    private fun parseSide(raw: String?): Side = when (raw) {
        "left" -> Side.LEFT
        "right" -> Side.RIGHT
        else -> Side.BOTH
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putNullableString(key: String, value: String?) {
        put(key, if (value != null) JsonPrimitive(value) else JsonNull)
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putNullableInt(key: String, value: Int?) {
        put(key, if (value != null) JsonPrimitive(value) else JsonNull)
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putNullableLong(key: String, value: Long?) {
        put(key, if (value != null) JsonPrimitive(value) else JsonNull)
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putNullableNumber(key: String, value: Double?) {
        put(key, if (value != null) JsonPrimitive(value) else JsonNull)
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
