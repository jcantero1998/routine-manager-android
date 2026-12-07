package com.forge.workout

import com.forge.workout.data.auth.TrainerProfile
import com.forge.workout.data.auth.UserProfile
import com.forge.workout.data.sync.PwaSyncCodec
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
import com.forge.workout.domain.model.RoutineExerciseDetail
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.SetTarget
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.Side
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PwaSyncCodecTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun exerciseRoundTrip_preservesFieldsAndPerSideBarbellSettings() {
        val exercise = Exercise(
            id = "ex-bench",
            name = "Bench Press",
            kind = ExerciseKind.WEIGHT_REPS,
            muscleGroups = listOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS),
            equipment = listOf(Equipment.BARBELL),
            unilateral = false,
            alternativeIds = listOf("ex-db-bench"),
            notes = "Pause 1s on chest",
            defaultSets = 4,
            defaultWeightKg = 80.0,
            defaultReps = 6,
            defaultRepsMax = 8,
            defaultRir = 2,
            defaultRirMax = 3,
            defaultRestSeconds = 150,
            defaultSetTargets = listOf(SetTarget(weightKg = 80.0, reps = 8, rir = 2)),
            weightCountMode = WeightCountMode.PER_SIDE,
            weightIncludesBar = false,
            customBarWeightKg = 20.0,
            isArchived = true,
            createdAt = 1000L,
            updatedAt = 2000L,
        )

        val wire = PwaSyncCodec.encodeExercise(exercise)
        assertEquals("weight_reps", (wire["kind"] as JsonPrimitive).content)
        assertEquals("per_side", (wire["weightCountMode"] as JsonPrimitive).content)
        assertEquals("false", (wire["weightIncludesBar"] as JsonPrimitive).content)
        assertTrue(wire["deletedAt"]?.toString() == "null")

        val decoded = PwaSyncCodec.decodeExercise(wire)
        assertNotNull(decoded)
        assertEquals(exercise.id, decoded!!.id)
        assertEquals(exercise.name, decoded.name)
        assertEquals(ExerciseKind.WEIGHT_REPS, decoded.kind)
        assertEquals(listOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS), decoded.muscleGroups)
        assertEquals(listOf(Equipment.BARBELL), decoded.equipment)
        assertEquals(WeightCountMode.PER_SIDE, decoded.weightCountMode)
        assertFalse(decoded.weightIncludesBar)
        assertEquals(20.0, decoded.customBarWeightKg!!, 0.001)
        assertEquals(1, decoded.defaultSetTargets.size)
        assertTrue(decoded.isArchived)
    }

    @Test
    fun routineRoundTrip_convertsIsoWeekdaysToPwaAndHandlesPwaFallbackPrescriptions() {
        val exercise = Exercise(
            id = "ex-squat",
            name = "Back Squat",
            kind = ExerciseKind.WEIGHT_REPS,
            defaultSets = 4,
            defaultWeightKg = 100.0,
            defaultReps = 5,
            defaultRestSeconds = 180,
            createdAt = 100L,
            updatedAt = 100L,
        )
        val routine = Routine(
            id = "rt-lower",
            name = "Lower A",
            description = "Strength lower",
            folderGroup = "Strength",
            scheduledDays = listOf(1, 4, 7), // Mon=1, Thu=4, Sun=7
            isArchived = false,
            automatic = true,
            sortOrder = 2,
            createdAt = 1000L,
            updatedAt = 2500L,
        )
        val rx = RoutineExercise(
            id = "rx-1",
            routineId = routine.id,
            exerciseId = exercise.id,
            position = 0,
            targetSets = 5,
            targetWeightKg = 105.0,
            targetReps = 5,
            targetRir = 2,
            restSeconds = 210,
            notes = "Belt on top sets",
        )
        val bundle = RoutineWithExercises(
            routine = routine,
            items = listOf(RoutineExerciseDetail(prescription = rx, exercise = exercise)),
        )

        val wire = PwaSyncCodec.encodeRoutine(bundle)
        val pwaDays = wire["scheduledDays"]!!.jsonArray.mapNotNull { it.jsonPrimitiveOrInt() }
        assertEquals(listOf(1, 4, 0), pwaDays) // ISO 7 -> PWA 0

        val decoded = PwaSyncCodec.decodeRoutine(
            obj = wire,
            exercisesById = mapOf(exercise.id to exercise),
        )!!
        assertEquals(listOf(1, 4, 7), decoded.routine.scheduledDays)
        assertEquals(5, decoded.prescriptions.single().targetSets)
        assertEquals(105.0, decoded.prescriptions.single().targetWeightKg!!, 0.001)

        // Simulate PWA-authored routine without forgePrescriptions: reconstruct from exercise defaults
        val pwaOnlyJson = buildJsonObject {
            put("id", "rt-pwa")
            put("name", "PWA Legs")
            put("exerciseIds", buildJsonArray { add(JsonPrimitive(exercise.id)) })
            put("scheduledDays", buildJsonArray { add(JsonPrimitive(0)); add(JsonPrimitive(3)) })
            put("automatic", false)
            put("group", "hypertrophy")
            put("archived", false)
            put("order", 1)
            put("createdAt", 100L)
            put("updatedAt", 200L)
        }
        val fromPwa = PwaSyncCodec.decodeRoutine(
            obj = pwaOnlyJson,
            exercisesById = mapOf(exercise.id to exercise),
        )!!
        assertEquals(listOf(7, 3), fromPwa.routine.scheduledDays)
        assertEquals(4, fromPwa.prescriptions.single().targetSets)
        assertEquals(100.0, fromPwa.prescriptions.single().targetWeightKg!!, 0.001)
    }

    @Test
    fun completedSessionRoundTrip_preservesUnilateralSetsWarmupAndMesoDay() {
        val ex = Exercise(
            id = "ex-row",
            name = "One-Arm Row",
            kind = ExerciseKind.WEIGHT_REPS,
            unilateral = true,
            createdAt = 1L,
            updatedAt = 1L,
        )
        val session = WorkoutSession(
            id = "ses-10",
            routineId = "rt-pull",
            routineNameSnapshot = "Pull Day",
            status = SessionStatus.COMPLETED,
            startedAt = 10_000L,
            endedAt = 3_610_000L,
            totalPausedMs = 60_000L,
            warmupDurationMs = 300_000L,
            warmupNotes = "Row erg + bands",
            cooldownDurationMs = 180_000L,
            cooldownNotes = "Lats stretch",
            notes = "Felt strong",
            mesocycleId = "meso-1",
            mesoWeekIndex = 2,
            mesoDay = 6, // Forge Sunday (Mon=0..Sun=6) -> PWA mesoDay 0
            createdAt = 10_000L,
            updatedAt = 3_620_000L,
        )
        val entry = SessionEntry(
            id = "ses-10-entry-0",
            sessionId = session.id,
            exerciseId = ex.id,
            position = 0,
            exerciseNameSnapshot = ex.name,
            exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
            unilateralSnapshot = true,
            notes = "Straps on last set",
        )
        val set1 = LoggedSet(
            id = "set-1",
            sessionEntryId = entry.id,
            position = 0,
            setType = SetType.FAILURE,
            side = Side.LEFT,
            weightKg = 36.0,
            reps = 12,
            rpe = 9.5,
            rir = 0,
            restOverrideSeconds = 90,
            completedAt = 50_000L,
            firstHalfCompletedAt = 40_000L,
        )
        val details = WorkoutSessionWithDetails(
            session = session,
            entries = listOf(SessionEntryWithSets(entry = entry, sets = listOf(set1))),
        )

        val wire = PwaSyncCodec.encodeSession(details)
        assertEquals(0, wire["mesoDay"]?.jsonPrimitiveOrInt())

        val decoded = PwaSyncCodec.decodeSession(
            obj = wire,
            routineNamesById = mapOf("rt-pull" to "Pull Day"),
            exercisesById = mapOf(ex.id to ex),
        )!!
        assertEquals(SessionStatus.COMPLETED, decoded.session.status)
        assertEquals(6, decoded.session.mesoDay)
        assertEquals(60_000L, decoded.session.totalPausedMs)
        assertEquals("Row erg + bands", decoded.session.warmupNotes)
        assertEquals("Lats stretch", decoded.session.cooldownNotes)
        val decodedSet = decoded.entries.single().sets.single()
        assertEquals(SetType.FAILURE, decodedSet.setType)
        assertEquals(Side.LEFT, decodedSet.side)
        assertEquals(36.0, decodedSet.weightKg!!, 0.001)
        assertEquals(12, decodedSet.reps)
        assertEquals(40_000L, decodedSet.firstHalfCompletedAt)
    }

    @Test
    fun mesocycleMetricsAndProfilesRoundTrip_rotateWeekArraysAndPreserveAllFields() {
        // Forge Mon=0..Sun=6: Mon="rt-mon", Sun="rt-sun"
        val meso = Mesocycle(
            id = "meso-hypertrophy",
            name = "4-Week Upper Lower",
            notes = "Progressive overload",
            startDate = 1_700_000_000_000L,
            weekCount = 4,
            baseWeek = listOf("rt-mon", null, "rt-wed", null, "rt-fri", null, "rt-sun"),
            weekOverrides = listOf(
                MesoWeekOverride(
                    weekIndex = 3,
                    label = "Deload",
                    deload = true,
                    days = listOf("rt-deload", null, null, null, null, null, null),
                    progressionOverridePct = -40,
                ),
            ),
            progression = MesoProgression(
                mode = MesoProgressionMode.PERCENT,
                perWeek = 2.5,
                deloadWeeks = listOf(3),
                deloadFactorPct = 60,
            ),
            isArchived = false,
            sortOrder = 0,
            createdAt = 100L,
            updatedAt = 200L,
        )

        val mesoWire = PwaSyncCodec.encodeMesocycle(meso)
        val pwaBaseWeek = mesoWire["baseWeek"]!!.jsonArray.map { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
        // PWA index 0 is Sunday ("rt-sun"), index 1 is Monday ("rt-mon")
        assertEquals("rt-sun", pwaBaseWeek[0])
        assertEquals("rt-mon", pwaBaseWeek[1])

        val decodedMeso = PwaSyncCodec.decodeMesocycle(mesoWire)!!
        assertEquals(meso.baseWeek, decodedMeso.baseWeek)
        assertEquals(meso.weekOverrides, decodedMeso.weekOverrides)
        assertEquals(MesoProgressionMode.PERCENT, decodedMeso.progression.mode)

        val bw = BodyweightEntry("bw-1", takenAt = 5000L, weightKg = 78.4, notes = "Fasted", createdAt = 5000L, updatedAt = 5500L)
        assertEquals(bw, PwaSyncCodec.decodeBodyweight(PwaSyncCodec.encodeBodyweight(bw)))

        val meas = BodyMeasurementEntry("m-1", takenAt = 6000L, waistCm = 81.5, leftArmCm = 38.2, createdAt = 6000L, updatedAt = 6500L)
        assertEquals(meas, PwaSyncCodec.decodeMeasurement(PwaSyncCodec.encodeMeasurement(meas)))

        val profile = UserProfile("u-1", displayName = "Carlos", avatarUrl = null, locale = "es", isTrainer = true, createdAt = 10L, updatedAt = 20L)
        assertEquals(profile, PwaSyncCodec.decodeProfile(PwaSyncCodec.encodeProfile(profile)))

        val tp = TrainerProfile("u-1", businessName = "Iron Lab", bio = "Strength", brandColor = "#C9592E", certificationsJson = """["CSCS"]""", createdAt = 11L, updatedAt = 22L)
        val decodedTp = PwaSyncCodec.decodeTrainerProfile(PwaSyncCodec.encodeTrainerProfile(tp))!!
        assertEquals(tp.businessName, decodedTp.businessName)
        assertEquals("[\"CSCS\"]", decodedTp.certificationsJson)

        val stamped = PwaSyncCodec.stampTombstone(PwaSyncCodec.encodeBodyweight(bw).toString(), deletedAt = 9000L, updatedAt = 9001L)
        val env = PwaSyncCodec.extractEnvelope(json.parseToJsonElement(stamped).jsonObject)!!
        assertEquals(9000L, env.deletedAt)
        assertEquals(9001L, env.updatedAt)

        val minTomb = PwaSyncCodec.minimalTombstone("bw-2", createdAt = 100L, updatedAt = 200L, deletedAt = 200L)
        val minEnv = PwaSyncCodec.extractEnvelope(json.parseToJsonElement(minTomb).jsonObject)!!
        assertEquals("bw-2", minEnv.id)
        assertEquals(200L, minEnv.deletedAt)
        assertNull(PwaSyncCodec.extractEnvelope(buildJsonObject { put("noId", 1) }))
    }

    @Test
    fun sessionRoundTrip_preservesSplitLeftRightFieldsAndOmitsWhenNull() {
        val ex = Exercise(id = "ex-lat", name = "Cable Lateral Raise", kind = ExerciseKind.WEIGHT_REPS, unilateral = true)
        val session = WorkoutSession(
            id = "ses-split",
            routineNameSnapshot = "Shoulders",
            status = SessionStatus.COMPLETED,
            startedAt = 10_000L,
            endedAt = 20_000L,
        )
        val entry = SessionEntry(
            id = "e-lat",
            sessionId = session.id,
            exerciseId = ex.id,
            position = 0,
            exerciseNameSnapshot = ex.name,
            exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
            unilateralSnapshot = true,
        )
        val setPlain = LoggedSet("st-plain", entry.id, 0, weightKg = 10.0, reps = 12, completedAt = 12_000L)
        val setSplit = LoggedSet(
            id = "st-split",
            sessionEntryId = entry.id,
            position = 1,
            weightKg = 12.5,
            reps = 11,
            rightWeightKg = 10.0,
            rightReps = 12,
            completedAt = 15_000L,
        )
        val wire = PwaSyncCodec.encodeSession(
            WorkoutSessionWithDetails(session, listOf(SessionEntryWithSets(entry, listOf(setPlain, setSplit)))),
        )
        val setsArr = wire["entries"]!!.jsonArray[0].jsonObject["sets"]!!.jsonArray
        assertNull(setsArr[0].jsonObject["forgeRightWeightKg"])
        assertNull(setsArr[0].jsonObject["forgeRightReps"])

        val decoded = PwaSyncCodec.decodeSession(wire, exercisesById = mapOf(ex.id to ex))!!
        val decPlain = decoded.entries[0].sets[0]
        val decSplit = decoded.entries[0].sets[1]
        assertNull(decPlain.rightWeightKg)
        assertNull(decPlain.rightReps)
        assertEquals(12.5, decSplit.weightKg!!, 0.001)
        assertEquals(11, decSplit.reps)
        assertEquals(10.0, decSplit.rightWeightKg!!, 0.001)
        assertEquals(12, decSplit.rightReps)
    }

    @Test
    fun exerciseRoundTrip_mapsGranularMusclesToParentForPwaAndResolvesPwaEdits() {
        val broadOnly = Exercise(
            id = "ex-broad",
            name = "Bench Press",
            muscleGroups = listOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS),
        )
        val broadWire = PwaSyncCodec.encodeExercise(broadOnly)
        assertNull(broadWire["forgeGranularMuscles"])
        assertEquals(listOf("chest", "triceps"), broadWire["muscleGroups"]!!.jsonArray.map { (it as JsonPrimitive).content })

        val granularEx = Exercise(
            id = "ex-gran",
            name = "Incline Press",
            muscleGroups = listOf(MuscleGroup.UPPER_CHEST, MuscleGroup.FRONT_DELTS, MuscleGroup.SIDE_DELTS, MuscleGroup.TRICEPS),
        )
        val granWire = PwaSyncCodec.encodeExercise(granularEx)
        // Parent mapping keeps PWA muscleGroups strictly within legacy broad groups (deduplicated)
        assertEquals(
            listOf("chest", "shoulders", "triceps"),
            granWire["muscleGroups"]!!.jsonArray.map { (it as JsonPrimitive).content },
        )
        assertEquals(
            listOf("upper_chest", "front_delts", "side_delts", "triceps"),
            granWire["forgeGranularMuscles"]!!.jsonArray.map { (it as JsonPrimitive).content },
        )

        // Android -> Android preserves full granular selection
        val decodedGran = PwaSyncCodec.decodeExercise(granWire)!!
        assertEquals(
            listOf(MuscleGroup.UPPER_CHEST, MuscleGroup.FRONT_DELTS, MuscleGroup.SIDE_DELTS, MuscleGroup.TRICEPS),
            decodedGran.muscleGroups,
        )

        // Simulated PWA edit where user changed muscleGroups to ["back"] (leaving stale forgeGranularMuscles)
        val editedOnPwa = buildJsonObject {
            for ((k, v) in granWire) put(k, v)
            put("muscleGroups", buildJsonArray { add(JsonPrimitive("back")) })
        }
        val decodedEdited = PwaSyncCodec.decodeExercise(editedOnPwa)!!
        assertEquals(listOf(MuscleGroup.BACK), decodedEdited.muscleGroups)
    }

    @Test
    fun tabataPrescriptionAndSessionRoundTrip_preservesWorkRestAndRounds() {
        val ex = Exercise(
            id = "ex-burpee",
            name = "Burpees",
            kind = ExerciseKind.TIME,
        )
        val rx = RoutineExercise(
            id = "rx-tabata",
            routineId = "rt-hiit",
            exerciseId = ex.id,
            position = 0,
            targetSets = 1,
            targetTimeSeconds = 20,
            restSeconds = 10,
            tabataWorkSeconds = 20,
            tabataRestSeconds = 10,
            tabataRounds = 8,
        )
        val routine = Routine(
            id = "rt-hiit",
            name = "HIIT Tabata",
            createdAt = 100L,
            updatedAt = 200L,
        )
        val routineWire = PwaSyncCodec.encodeRoutine(
            RoutineWithExercises(routine, listOf(RoutineExerciseDetail(rx, ex))),
        )
        val decodedRoutine = PwaSyncCodec.decodeRoutine(routineWire, mapOf(ex.id to ex))!!
        val decRx = decodedRoutine.prescriptions.single()
        assertTrue(decRx.isTabata)
        assertEquals(20, decRx.tabataWorkSeconds)
        assertEquals(10, decRx.tabataRestSeconds)
        assertEquals(8, decRx.tabataRounds)

        val session = WorkoutSession(
            id = "ses-tabata",
            routineId = routine.id,
            routineNameSnapshot = routine.name,
            status = SessionStatus.COMPLETED,
            startedAt = 1_000L,
            endedAt = 241_000L,
        )
        val entry = SessionEntry(
            id = "entry-tabata",
            sessionId = session.id,
            exerciseId = ex.id,
            position = 0,
            exerciseNameSnapshot = ex.name,
            exerciseKindSnapshot = ExerciseKind.TIME,
            tabataWorkSeconds = 20,
            tabataRestSeconds = 10,
            tabataRounds = 8,
        )
        val set = LoggedSet("set-t1", entry.id, 0, timeSeconds = 240, completedAt = 241_000L)
        val sessionWire = PwaSyncCodec.encodeSession(
            WorkoutSessionWithDetails(session, listOf(SessionEntryWithSets(entry, listOf(set)))),
        )
        val decodedSession = PwaSyncCodec.decodeSession(
            obj = sessionWire,
            exercisesById = mapOf(ex.id to ex),
        )!!
        val decEntry = decodedSession.entries.single().entry
        assertTrue(decEntry.isTabata)
        assertEquals(20, decEntry.tabataWorkSeconds)
        assertEquals(10, decEntry.tabataRestSeconds)
        assertEquals(8, decEntry.tabataRounds)
    }

    @Test
    fun exerciseRoundTrip_encodesAndDecodesForgeImagesUrlsAndDataUrls() {
        val sampleDataUrl = "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD="
        val remoteUrl = "https://cdn.example.com/squat.jpg"
        val ex = Exercise(
            id = "ex-photos",
            name = "Back Squat",
            imagePaths = listOf(remoteUrl),
        )
        val wire = PwaSyncCodec.encodeExercise(
            ex = ex,
            encodedImages = listOf(remoteUrl, sampleDataUrl),
            preservedImageIds = listOf("blob-1"),
        )
        val forgeImages = wire["forgeImages"]!!.jsonArray.map { (it as JsonPrimitive).content }
        assertTrue(remoteUrl in forgeImages)
        assertTrue(sampleDataUrl in forgeImages)
        assertEquals(listOf("blob-1"), wire["imageIds"]!!.jsonArray.map { (it as JsonPrimitive).content })

        val extracted = PwaSyncCodec.extractRemoteImages(wire)
        assertEquals(listOf(remoteUrl, sampleDataUrl), extracted)

        val decoded = PwaSyncCodec.decodeExercise(obj = wire)!!
        assertEquals("Back Squat", decoded.name)
    }

    @Test
    fun extendedModalities_roundTripWithPwaCompatibleWireAndForgeExtensions() {
        val kindsWithConfigs = listOf(
            ExerciseKind.ASSISTED_REPS to null,
            ExerciseKind.EMOM to com.forge.workout.domain.model.ModalityConfig(
                emomIntervalSeconds = 60,
                emomRounds = 12,
                emomTargetReps = 8,
            ),
            ExerciseKind.AMRAP to com.forge.workout.domain.model.ModalityConfig(amrapDurationSeconds = 480),
            ExerciseKind.ISOMETRIC_HOLD to com.forge.workout.domain.model.ModalityConfig(holdTargetSeconds = 45, holdPrepSeconds = 5),
            ExerciseKind.REST_PAUSE to com.forge.workout.domain.model.ModalityConfig(
                restPauseMiniRestSeconds = 20,
                restPauseTargetMiniSets = 3,
                restPauseRepThreshold = 4,
            ),
            ExerciseKind.TEMPO to com.forge.workout.domain.model.ModalityConfig(
                tempoEccentricSec = 4,
                tempoBottomPauseSec = 1,
                tempoConcentricSec = 1,
                tempoTopPauseSec = 0,
            ),
            ExerciseKind.TABATA to com.forge.workout.domain.model.ModalityConfig(
                tabataWorkSeconds = 30,
                tabataRestSeconds = 15,
                tabataRounds = 10,
            ),
        )
        for ((kind, cfg) in kindsWithConfigs) {
            val ex = Exercise(
                id = "ex-${kind.name}",
                name = "Test ${kind.displayName}",
                kind = kind,
                modalityConfig = cfg,
            )
            val wire = PwaSyncCodec.encodeExercise(ex)
            // PWA-safe fallback string sits in "kind", full modality in "forgeExerciseKind"
            val pwaKindWire = (wire["kind"] as JsonPrimitive).content
            assertTrue(
                "PWA kind wire must stay within classic PWA wire set, was $pwaKindWire",
                pwaKindWire in setOf(
                    "weight_reps",
                    "weight_time",
                    "weight_reps_time_distance",
                    "time",
                    "distance",
                    "bodyweight_reps",
                    "bodyweight_time",
                ),
            )
            val decoded = PwaSyncCodec.decodeExercise(wire)!!
            assertEquals(kind, decoded.kind)
            assertEquals(cfg, decoded.modalityConfig)

            val session = WorkoutSession("ses-${kind.name}", null, "Modality", SessionStatus.COMPLETED, 1_000L, 2_000L)
            val entry = SessionEntry(
                id = "ent-${kind.name}",
                sessionId = session.id,
                exerciseId = ex.id,
                position = 0,
                exerciseNameSnapshot = ex.name,
                exerciseKindSnapshot = kind,
                modalityConfig = cfg,
            )
            val sesWire = PwaSyncCodec.encodeSession(
                WorkoutSessionWithDetails(session, listOf(SessionEntryWithSets(entry, emptyList()))),
            )
            val decSes = PwaSyncCodec.decodeSession(sesWire, exercisesById = mapOf(ex.id to ex))!!
            val decEntry = decSes.entries.single().entry
            assertEquals(kind, decEntry.effectiveKind)
            assertEquals(cfg, decEntry.modalityConfig)
        }
    }

    private fun kotlinx.serialization.json.JsonElement.jsonPrimitiveOrInt(): Int? =
        (this as? JsonPrimitive)?.intOrNull
}
