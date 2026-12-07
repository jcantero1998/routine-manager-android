package com.forge.workout

import com.forge.workout.data.backup.ForgeBackupPayload
import com.forge.workout.data.backup.SetCounterBackupImporter
import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.MesoProgressionMode
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.ThemeMode
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.model.WeightUnit
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SetCounterImporterTest {

    @Test
    fun `parses double-encoded SetCounter PWA backup and filters tombstones`() {
        val setCounterJson = """
        {
          "setCounter:exercises": "{\"schemaVersion\":10,\"data\":[{\"id\":\"ex-1\",\"name\":\"Smith Squat\",\"kind\":\"weight_reps\",\"muscleGroups\":[\"quads\",\"fullbody\"],\"equipment\":[\"multipower\"],\"unilateral\":false,\"alternativeIds\":[],\"targetWeightKg\":60,\"targetSets\":4,\"targetReps\":6,\"targetRepsMax\":8,\"targetTimeSeconds\":null,\"targetDistanceMeters\":null,\"restSeconds\":150,\"targetRir\":2,\"targetRirMax\":3,\"setTargets\":[],\"weightCountMode\":\"per_side\",\"weightIncludesBar\":false,\"barWeightKg\":15,\"notes\":\"Control depth\",\"imageIds\":[\"blob-1\"],\"archived\":false,\"order\":0,\"createdAt\":1000,\"updatedAt\":1000,\"deletedAt\":null},{\"id\":\"ex-deleted\",\"name\":\"Deleted Lift\",\"kind\":\"weight_reps\",\"muscleGroups\":[],\"equipment\":[],\"unilateral\":false,\"alternativeIds\":[],\"targetWeightKg\":null,\"targetSets\":3,\"targetReps\":10,\"targetTimeSeconds\":null,\"targetDistanceMeters\":null,\"restSeconds\":90,\"targetRir\":null,\"weightCountMode\":\"total\",\"weightIncludesBar\":true,\"barWeightKg\":null,\"notes\":\"\",\"imageIds\":[],\"archived\":false,\"order\":1,\"createdAt\":1000,\"updatedAt\":1000,\"deletedAt\":2000}]}",
          "setCounter:routines": "{\"schemaVersion\":4,\"data\":[{\"id\":\"rt-1\",\"name\":\"Leg Day\",\"exerciseIds\":[\"ex-1\",\"ex-deleted\"],\"scheduledDays\":[0,3],\"automatic\":false,\"group\":\"Strength Split\",\"archived\":false,\"order\":0,\"createdAt\":1000,\"updatedAt\":1000,\"deletedAt\":null}]}",
          "setCounter:sessions": "{\"schemaVersion\":8,\"data\":[{\"id\":\"ses-1\",\"routineId\":\"rt-1\",\"startedAt\":5000,\"endedAt\":8600,\"entries\":[{\"exerciseId\":\"ex-1\",\"notes\":\"Felt strong\",\"sets\":[{\"id\":\"s-1\",\"kind\":\"dropset\",\"side\":\"both\",\"weightKg\":40,\"reps\":8,\"timeSeconds\":null,\"distanceMeters\":null,\"rpe\":9,\"rir\":1,\"restOverrideSeconds\":null,\"completedAt\":6000,\"firstHalfCompletedAt\":null,\"notes\":\"Deep\"}]}],\"notes\":\"Great workout\",\"archived\":false,\"order\":0,\"createdAt\":5000,\"updatedAt\":8600,\"deletedAt\":null}]}",
          "setCounter:bodyweight": "{\"schemaVersion\":2,\"data\":[{\"id\":\"bw-1\",\"takenAt\":5000,\"weightKg\":78.4,\"notes\":\"Morning\",\"archived\":false,\"order\":0,\"createdAt\":5000,\"updatedAt\":5000,\"deletedAt\":null}]}",
          "setCounter:measurements": "{\"schemaVersion\":2,\"data\":[{\"id\":\"m-1\",\"takenAt\":5000,\"neckCm\":39,\"chestCm\":104,\"waistCm\":80,\"hipsCm\":null,\"leftArmCm\":37,\"rightArmCm\":37,\"leftThighCm\":null,\"rightThighCm\":null,\"leftCalfCm\":null,\"rightCalfCm\":null,\"notes\":\"\",\"archived\":false,\"order\":0,\"createdAt\":5000,\"updatedAt\":5000,\"deletedAt\":null}]}",
          "setCounter:settings": "{\"schemaVersion\":21,\"data\":{\"theme\":\"dark\",\"weightUnit\":\"lb\",\"defaultBarbellKg\":20,\"defaultRestSeconds\":120,\"preWarningSeconds\":5,\"autoRestTimer\":true,\"autoCloseRest\":true,\"soundEnabled\":false,\"hapticsEnabled\":true,\"notificationsEnabled\":true,\"warmupScreenEnabled\":false,\"cooldownScreenEnabled\":true,\"unilateralHalfSets\":true,\"unilateralHalfRestSeconds\":15,\"showEffectiveWeight\":true,\"includeBodyweightInE1rm\":true,\"firstDayOfWeek\":0}}"
        }
        """.trimIndent()

        val result = SetCounterBackupImporter.parseSetCounterSnapshot(setCounterJson)
        assertTrue(result.isSuccess)
        val preview = result.getOrThrow()

        // Tombstone deleted exercise filtered
        assertEquals(1, preview.exerciseCount)
        val ex = preview.payload.exercises.single()
        assertEquals("Smith Squat", ex.name)
        assertEquals(ExerciseKind.WEIGHT_REPS, ex.kind)
        assertTrue(Equipment.SMITH_MACHINE in ex.equipment)
        assertTrue(MuscleGroup.FULL_BODY in ex.muscleGroups)
        assertEquals(WeightCountMode.PER_SIDE, ex.weightCountMode)
        assertEquals(15.0, ex.customBarWeightKg!!, 0.001)
        assertTrue(ex.imagePaths.isEmpty())

        // Routine expanded to independent RoutineExercise, WeekDay 0 -> ISO 7 (Sunday)
        assertEquals(1, preview.routineCount)
        val rt = preview.payload.routines.single()
        assertEquals(listOf(7, 3), rt.scheduledDays)
        assertEquals("Strength Split", rt.folderGroup)
        val rx = preview.payload.routineExercises.single()
        assertEquals(4, rx.targetSets)
        assertEquals(60.0, rx.targetWeightKg!!, 0.001)
        assertEquals(6, rx.targetReps)
        assertEquals(8, rx.targetRepsMax)
        assertEquals(150, rx.restSeconds)

        // Session snapshots backfilled
        assertEquals(1, preview.sessionCount)
        val sesBundle = preview.payload.sessions.single()
        assertEquals("Leg Day", sesBundle.session.routineNameSnapshot)
        assertEquals(SessionStatus.COMPLETED, sesBundle.session.status)
        assertEquals("Smith Squat", sesBundle.entries[0].entry.exerciseNameSnapshot)
        assertEquals(SetType.DROPSET, sesBundle.entries[0].sets[0].setType)
        assertEquals(9.0, sesBundle.entries[0].sets[0].rpe!!, 0.001)

        // Body metrics & settings
        assertEquals(78.4, preview.payload.bodyweight.single().weightKg, 0.001)
        assertEquals(104.0, preview.payload.measurements.single().chestCm!!, 0.001)
        assertEquals(WeightUnit.LB, preview.payload.settings.weightUnit)
        assertEquals(ThemeMode.DARK, preview.payload.settings.themeMode)
        assertEquals(7, preview.payload.settings.firstDayOfWeek)

        // Native Forge backup JSON roundtrip
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        val encoded = json.encodeToString(preview.payload)
        val decoded = json.decodeFromString<ForgeBackupPayload>(encoded)
        assertEquals(preview.payload.exercises.size, decoded.exercises.size)
        assertEquals(preview.payload.routines.size, decoded.routines.size)
    }

    @Test
    fun `imports mesocycles rotating Sunday-first days to Monday-first and preserves v2 settings`() {
        val snapshotJson = """
        {
          "setCounter:exercises": "{\"schemaVersion\":10,\"data\":[{\"id\":\"ex-1\",\"name\":\"Squat\",\"kind\":\"weight_reps\",\"muscleGroups\":[\"quads\"],\"equipment\":[\"barbell\"],\"unilateral\":false,\"alternativeIds\":[],\"setTargets\":[],\"notes\":\"\",\"imageIds\":[],\"archived\":false,\"order\":0,\"createdAt\":1000,\"updatedAt\":1000,\"deletedAt\":null}]}",
          "setCounter:routines": "{\"schemaVersion\":4,\"data\":[{\"id\":\"rt-sun\",\"name\":\"Sunday Heavy\",\"exerciseIds\":[\"ex-1\"],\"scheduledDays\":[0],\"automatic\":true,\"group\":\"\",\"archived\":false,\"order\":0,\"createdAt\":1000,\"updatedAt\":1000,\"deletedAt\":null},{\"id\":\"rt-mon\",\"name\":\"Monday Speed\",\"exerciseIds\":[\"ex-1\"],\"scheduledDays\":[1],\"automatic\":false,\"group\":\"\",\"archived\":false,\"order\":1,\"createdAt\":1000,\"updatedAt\":1000,\"deletedAt\":null}]}",
          "setCounter:sessions": "{\"schemaVersion\":8,\"data\":[{\"id\":\"ses-m1\",\"routineId\":\"rt-mon\",\"startedAt\":5000,\"endedAt\":8600,\"mesocycleId\":\"meso-1\",\"mesoWeekIndex\":2,\"mesoDay\":1,\"entries\":[],\"notes\":\"\",\"archived\":false,\"order\":0,\"createdAt\":5000,\"updatedAt\":8600,\"deletedAt\":null}]}",
          "setCounter:mesocycles": "{\"schemaVersion\":1,\"data\":[{\"id\":\"meso-1\",\"name\":\"Peak Block\",\"notes\":\"Prep\",\"startDate\":100000,\"weekCount\":4,\"baseWeek\":[\"rt-sun\",\"rt-mon\",null,null,null,null,null],\"weekOverrides\":[{\"weekIndex\":3,\"label\":\"Deload\",\"deload\":true,\"days\":[\"rt-sun\",null,null,null,null,null,null],\"progressionOverridePct\":60}],\"progression\":{\"mode\":\"percent\",\"perWeek\":2.5,\"deloadWeeks\":[3],\"deloadFactorPct\":60},\"archived\":false,\"order\":0,\"createdAt\":1000,\"updatedAt\":1000,\"deletedAt\":null}]}",
          "setCounter:settings": "{\"schemaVersion\":21,\"data\":{\"timerPresetsSeconds\":[45,90,150],\"autoSecondsPerRep\":4,\"availablePlatesKg\":[20,10,5]}}"
        }
        """.trimIndent()

        val result = SetCounterBackupImporter.parseSetCounterSnapshot(snapshotJson)
        assertTrue(result.isSuccess)
        val preview = result.getOrThrow()

        assertEquals(1, preview.mesocycleCount)
        assertTrue(preview.payload.routines.first { it.id == "rt-sun" }.automatic)

        val ses = preview.payload.sessions.single().session
        assertEquals("meso-1", ses.mesocycleId)
        assertEquals(2, ses.mesoWeekIndex)
        assertEquals(0, ses.mesoDay) // PWA 1 (Monday) -> Forge 0 (Monday)

        val meso = preview.payload.mesocycles.single()
        assertEquals("Peak Block", meso.name)
        assertEquals(MesoProgressionMode.PERCENT, meso.progression.mode)
        assertEquals(2.5, meso.progression.perWeek, 0.001)
        // PWA [Sun=rt-sun, Mon=rt-mon, ...] -> Forge [Mon=rt-mon, Tue=null, ..., Sun=rt-sun]
        assertEquals(
            listOf("rt-mon", null, null, null, null, null, "rt-sun"),
            meso.baseWeek,
        )
        assertEquals(
            listOf(null, null, null, null, null, null, "rt-sun"),
            meso.weekOverrides.single().days,
        )
        assertEquals(60, meso.weekOverrides.single().progressionOverridePct)

        assertEquals(listOf(45, 90, 150), preview.payload.settings.timerPresetsSeconds)
        assertEquals(4, preview.payload.settings.autoSecondsPerRep)
        assertEquals(listOf(20.0, 10.0, 5.0), preview.payload.settings.availablePlatesKg)
    }

    @Test
    fun `imports real PWA serializer fixture covering 7 kinds tombstones setTargets null endedAt and extended settings`() {
        val rawJson = requireNotNull(
            javaClass.classLoader?.getResourceAsStream("setcounter_pwa_serializer_fixture.json"),
        ) { "Missing test resource setcounter_pwa_serializer_fixture.json" }
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }

        val preview = SetCounterBackupImporter.parseSetCounterSnapshot(rawJson).getOrThrow()
        assertEquals(8, preview.exerciseCount)
        assertEquals(2, preview.routineCount)
        assertEquals(2, preview.sessionCount)
        assertEquals(2, preview.bodyweightCount)
        assertEquals(1, preview.measurementCount)
        assertEquals(1, preview.mesocycleCount)

        val payload = preview.payload
        // All 7 classic PWA ExerciseKinds present among live exercises
        val kinds = payload.exercises.map { it.kind }.toSet()
        assertEquals(ExerciseKind.pwaClassicKinds.toSet(), kinds)

        // Ex-bench: dangling alternative ex-tombstone pruned, photos excluded
        val bench = payload.exercises.first { it.id == "ex-bench" }
        assertEquals(listOf("ex-db-press"), bench.alternativeIds)
        assertTrue(bench.imagePaths.isEmpty())
        assertEquals(4, bench.defaultSetTargets.size)

        // Tombstoned ex-tombstone filtered from catalog & rt-mon routineExercises,
        // and rt-mon ex-bench RoutineExercise targetSets uses maxOf(defaultSets ?: 0, setTargets.size) == 4
        val rtSun = payload.routines.first { it.id == "rt-sun" }
        assertEquals(listOf(7, 3), rtSun.scheduledDays)
        assertTrue(rtSun.automatic)
        val benchRx = payload.routineExercises.first { it.routineId == "rt-sun" && it.exerciseId == "ex-bench" }
        assertEquals(4, benchRx.targetSets)
        val rtMonItems = payload.routineExercises.filter { it.routineId == "rt-mon" }
        assertTrue(rtMonItems.none { it.exerciseId == "ex-tombstone" })

        // Session referencing completed workout: PWA mesoDay 0 -> Forge 6, warmup & cooldown retained
        val s1 = payload.sessions.first { it.session.id == "ses-complete-1" }
        assertEquals(SessionStatus.COMPLETED, s1.session.status)
        assertEquals(6, s1.session.mesoDay)
        assertEquals(300_000L, s1.session.warmupDurationMs)
        assertEquals(180_000L, s1.session.cooldownDurationMs)

        // Legacy session with endedAt = null and references to tombstoned routine/exercise
        val legacySes = payload.sessions.first { it.session.id == "ses-legacy-null-ended" }
        assertEquals(SessionStatus.COMPLETED, legacySes.session.status)
        assertEquals(legacySes.session.startedAt, legacySes.session.endedAt)
        assertEquals("Retired 2023 Program", legacySes.session.routineNameSnapshot)
        val legacyEntry = legacySes.entries.single().entry
        assertEquals("Deleted Overhead Machine", legacyEntry.exerciseNameSnapshot)
        assertEquals(ExerciseKind.WEIGHT_TIME, legacyEntry.exerciseKindSnapshot)
        assertEquals(WeightCountMode.PER_SIDE, legacyEntry.weightCountModeSnapshot)
        assertEquals(false, legacyEntry.weightIncludesBarSnapshot)
        assertEquals(12.5, legacyEntry.barWeightKgSnapshot!!, 0.001)

        // Mesocycle Sun->Mon rotation + tombstoned rt-tombstone nulled out in baseWeek and weekOverrides
        val meso = payload.mesocycles.single()
        assertEquals(listOf("rt-mon", null, null, null, null, null, "rt-sun"), meso.baseWeek)
        assertEquals(listOf("rt-mon", null, null, null, null, null, null), meso.weekOverrides.single().days)

        // Extended settings imported
        val s = payload.settings
        assertEquals(5, s.prepCountdownSeconds)
        assertEquals(true, s.intervalBeepEnabled)
        assertEquals(15, s.intervalBeepSeconds)
        assertEquals(false, s.autoVoiceCues)
        assertEquals(false, s.autoCountdownCues)
        assertEquals(listOf(30, 60, 180), s.timerPresetsSeconds)
        assertEquals(WeightUnit.LB, s.weightUnit)
        assertEquals(ThemeMode.DARK, s.themeMode)
        assertEquals(7, s.firstDayOfWeek)
    }

    @Test
    fun `extracts PWA exerciseImages store and inline imageUrls into payload exerciseImages`() {
        val pngDataUrl = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
        val snapshotWithImages = """
        {
          "setCounter:exercises": "{\"schemaVersion\":10,\"data\":[{\"id\":\"ex-img\",\"name\":\"Photo Press\",\"kind\":\"weight_reps\",\"muscleGroups\":[\"chest\"],\"equipment\":[\"barbell\"],\"unilateral\":false,\"alternativeIds\":[],\"targetSets\":3,\"restSeconds\":90,\"imageIds\":[\"img-blob-1\",\"img-blob-inline\"],\"forgeImages\":[\"https://example.com/inline.jpg\"],\"archived\":false,\"order\":0,\"createdAt\":1000,\"updatedAt\":1000,\"deletedAt\":null}]}",
          "setCounter:exerciseImages": {
            "img-blob-1": "$pngDataUrl",
            "ex-img:0": "$pngDataUrl"
          }
        }
        """.trimIndent()

        val result = SetCounterBackupImporter.parseSetCounterSnapshot(snapshotWithImages)
        assertTrue(result.isSuccess)
        val preview = result.getOrThrow()
        val ex = preview.payload.exercises.single()
        assertTrue(ex.imagePaths.isNotEmpty())
        assertTrue(preview.payload.exerciseImages.isNotEmpty())
        assertTrue(preview.payload.exerciseImages.values.any { it.startsWith("data:image/png;base64,") })
    }
}
