package com.forge.workout

import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.ModalityConfig
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.SetTarget
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.workout.WorkoutEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutEngineTest {

    private fun setupEngine(
        settings: AppSettings = AppSettings(),
    ): Triple<WorkoutEngine, Triple<FakeExerciseRepository, FakeRoutineRepository, FakeWorkoutRepository>, FakeSettingsRepository> {
        val exRepo = FakeExerciseRepository()
        val rtRepo = FakeRoutineRepository(exRepo)
        val wkRepo = FakeWorkoutRepository()
        val setRepo = FakeSettingsRepository(settings)
        val engine = WorkoutEngine(wkRepo, rtRepo, exRepo, setRepo)
        return Triple(engine, Triple(exRepo, rtRepo, wkRepo), setRepo)
    }

    @Test
    fun `startFromRoutine prioritizes routine history over global history and ignores warmups`() = runTest {
        val (engine, repos, _) = setupEngine()
        val (exRepo, rtRepo, wkRepo) = repos

        val bench = Exercise(id = "ex-bench", name = "Bench Press", kind = ExerciseKind.WEIGHT_REPS, defaultRestSeconds = 120)
        exRepo.upsert(bench)

        val heavyRt = Routine(id = "rt-heavy", name = "Heavy")
        val lightRt = Routine(id = "rt-light", name = "Light")
        rtRepo.saveRoutineWithExercises(
            heavyRt,
            listOf(
                RoutineExercise(
                    id = "rx-h",
                    routineId = heavyRt.id,
                    exerciseId = bench.id,
                    position = 0,
                    targetSets = 2,
                    targetWeightKg = 100.0,
                    targetReps = 5,
                    setTargets = listOf(
                        SetTarget(weightKg = 100.0, reps = 5),
                        SetTarget(weightKg = 105.0, reps = 5),
                    ),
                )
            ),
        )
        rtRepo.saveRoutineWithExercises(lightRt, emptyList())

        // Earlier Heavy session (102.5kg x 5 in slot 0 after a warmup)
        val pastHeavy = WorkoutSessionWithDetails(
            session = WorkoutSession(id = "ses-heavy", routineId = heavyRt.id, status = SessionStatus.COMPLETED, startedAt = 1000L, endedAt = 2000L),
            entries = listOf(
                SessionEntryWithSets(
                    entry = SessionEntry("e1", "ses-heavy", bench.id, 0, "Bench Press", ExerciseKind.WEIGHT_REPS),
                    sets = listOf(
                        LoggedSet("s-w", "e1", 0, setType = SetType.WARMUP, weightKg = 40.0, reps = 10, completedAt = 1100L),
                        LoggedSet("s-1", "e1", 1, setType = SetType.WORKING, weightKg = 102.5, reps = 5, completedAt = 1500L),
                    ),
                )
            ),
        )
        // More recent Light session (70kg x 12 in slot 0 and 1)
        val pastLight = WorkoutSessionWithDetails(
            session = WorkoutSession(id = "ses-light", routineId = lightRt.id, status = SessionStatus.COMPLETED, startedAt = 5000L, endedAt = 6000L),
            entries = listOf(
                SessionEntryWithSets(
                    entry = SessionEntry("e2", "ses-light", bench.id, 0, "Bench Press", ExerciseKind.WEIGHT_REPS),
                    sets = listOf(
                        LoggedSet("s-l0", "e2", 0, setType = SetType.WORKING, weightKg = 70.0, reps = 12, completedAt = 5200L),
                        LoggedSet("s-l1", "e2", 1, setType = SetType.WORKING, weightKg = 70.0, reps = 11, completedAt = 5400L),
                    ),
                )
            ),
        )
        wkRepo.saveFullSession(pastHeavy)
        wkRepo.saveFullSession(pastLight)

        val started = engine.startFromRoutine(heavyRt.id, nowEpochMs = 10_000L)!!
        val sets = started.entries[0].sets
        assertEquals(2, sets.size)
        // Slot 0 in pastHeavy was WARMUP, so it falls back to pastLight's slot 0 (70kg x 12)
        assertEquals(70.0, sets[0].weightKg!!, 0.001)
        assertEquals(12, sets[0].reps)
        // Slot 1 in pastHeavy was WORKING (102.5kg x 5), preferred over pastLight even though pastLight is newer!
        assertEquals(102.5, sets[1].weightKg!!, 0.001)
        assertEquals(5, sets[1].reps)
        // Target snapshots preserved
        assertEquals(105.0, sets[1].targetWeightKg!!, 0.001)
    }

    @Test
    fun `rest cascade resolves set override then entry default then global default`() = runTest {
        val (engine, repos, _) = setupEngine(AppSettings(defaultRestSeconds = 90, autoRestTimer = true))
        val (exRepo, rtRepo, _) = repos

        val ex = Exercise(id = "ex1", name = "Row", kind = ExerciseKind.WEIGHT_REPS, defaultRestSeconds = 75)
        exRepo.upsert(ex)
        val rt = Routine(id = "rt1", name = "Pull")
        rtRepo.saveRoutineWithExercises(
            rt,
            listOf(RoutineExercise("rx1", rt.id, ex.id, 0, targetSets = 2, restSeconds = 150)),
        )

        val active = engine.startFromRoutine(rt.id)!!
        val entry = active.entries[0].entry
        val set0 = active.entries[0].sets[0]

        // 1. Entry prescription (150s) overrides exercise default (75s) and global (90s)
        val out0 = engine.toggleSetCompletion(active.session.id, entry.id, set0.id)!!
        assertEquals(150, out0.startRestSeconds)

        // 2. Per-set override (45s) overrides entry (150s)
        val set1 = active.entries[0].sets[1].copy(restOverrideSeconds = 45)
        engine.updateSet(set1)
        val out1 = engine.toggleSetCompletion(active.session.id, entry.id, set1.id)!!
        assertEquals(45, out1.startRestSeconds)
    }

    @Test
    fun `unilateral two-tap completes in half then full then resets`() = runTest {
        val (engine, repos, _) = setupEngine(
            AppSettings(unilateralHalfSets = true, unilateralHalfRestSeconds = 20, defaultRestSeconds = 90)
        )
        val (exRepo, rtRepo, _) = repos
        val splitSquat = Exercise(id = "ex-bss", name = "Bulgarian Split Squat", kind = ExerciseKind.WEIGHT_REPS, unilateral = true)
        exRepo.upsert(splitSquat)
        val rt = Routine(id = "rt-leg", name = "Legs")
        rtRepo.saveRoutineWithExercises(rt, listOf(RoutineExercise("rx", rt.id, splitSquat.id, 0, targetSets = 1)))

        val active = engine.startFromRoutine(rt.id)!!
        val entryId = active.entries[0].entry.id
        val setId = active.entries[0].sets[0].id

        // Tap 1: empty -> half
        val half = engine.toggleSetCompletion(active.session.id, entryId, setId, 1000L)!!
        assertTrue(half.updatedSet.isHalfCompleted)
        assertFalse(half.updatedSet.isCompleted)
        assertEquals(20, half.startRestSeconds)

        // Tap 2: half -> full
        val full = engine.toggleSetCompletion(active.session.id, entryId, setId, 2000L)!!
        assertTrue(full.updatedSet.isCompleted)
        assertEquals(90, full.startRestSeconds)

        // Tap 3: full -> empty
        val reset = engine.toggleSetCompletion(active.session.id, entryId, setId, 3000L)!!
        assertFalse(reset.updatedSet.isCompleted)
        assertFalse(reset.updatedSet.isHalfCompleted)
        assertNull(reset.startRestSeconds)
    }

    @Test
    fun `truthful swap keeps completed sets on original exercise and inserts replacement after`() = runTest {
        val (engine, repos, _) = setupEngine()
        val (exRepo, rtRepo, wkRepo) = repos
        val bench = Exercise(id = "ex-b", name = "Barbell Bench", kind = ExerciseKind.WEIGHT_REPS)
        val dbBench = Exercise(id = "ex-db", name = "DB Bench", kind = ExerciseKind.WEIGHT_REPS, defaultSets = 2, defaultWeightKg = 30.0)
        val fly = Exercise(id = "ex-fly", name = "Cable Fly", kind = ExerciseKind.WEIGHT_REPS)
        exRepo.upsertAll(listOf(bench, dbBench, fly))

        val rt = Routine(id = "rt-push", name = "Push")
        rtRepo.saveRoutineWithExercises(
            rt,
            listOf(
                RoutineExercise("rx1", rt.id, bench.id, 0, targetSets = 3, targetWeightKg = 80.0),
                RoutineExercise("rx2", rt.id, fly.id, 1, targetSets = 3),
            ),
        )

        val active = engine.startFromRoutine(rt.id)!!
        val benchEntry = active.entries[0]
        // Complete set 0 of Barbell Bench
        engine.toggleSetCompletion(active.session.id, benchEntry.entry.id, benchEntry.sets[0].id, 1000L)

        // Swap Barbell Bench -> DB Bench
        val newFocusIdx = engine.swapExerciseInSession(active.session.id, benchEntry.entry.id, dbBench.id)!!
        assertEquals(1, newFocusIdx)

        val updated = wkRepo.getSessionById(active.session.id)!!
        assertEquals(3, updated.entries.size)
        // Entry 0 keeps ONLY the 1 completed set on Barbell Bench
        assertEquals(bench.id, updated.entries[0].entry.exerciseId)
        assertEquals(1, updated.entries[0].sets.size)
        assertTrue(updated.entries[0].sets[0].isCompleted)
        // Entry 1 is DB Bench with 2 pending sets
        assertEquals(dbBench.id, updated.entries[1].entry.exerciseId)
        assertEquals(2, updated.entries[1].sets.size)
        assertFalse(updated.entries[1].sets[0].isCompleted)
        // Entry 2 is Cable Fly shifted cleanly to position 2
        assertEquals(fly.id, updated.entries[2].entry.exerciseId)
        assertEquals(2, updated.entries[2].entry.position)
    }

    @Test
    fun `pause and finish exclude paused intervals from net workout duration`() = runTest {
        val (engine, repos, _) = setupEngine()
        val (_, _, wkRepo) = repos
        val session = engine.startFreeWorkout(nowEpochMs = 10_000L)
        engine.pauseWorkout(session.session.id, nowEpochMs = 40_000L) // active 30s

        val pausedRead = wkRepo.getSessionById(session.session.id)!!.session
        assertEquals(SessionStatus.PAUSED, pausedRead.status)
        assertEquals(30_000L, pausedRead.netDurationMs(nowEpochMs = 100_000L))

        engine.resumeWorkout(session.session.id, nowEpochMs = 100_000L) // paused 60s
        val finalized = engine.finishWorkout(session.session.id, nowEpochMs = 120_000L)!! // +20s active

        assertEquals(SessionStatus.COMPLETED, finalized.session.status)
        assertEquals(50_000L, finalized.session.netDurationMs())
    }

    @Test
    fun `repeatSession copies edited values and clears completion timestamps`() = runTest {
        val (engine, repos, _) = setupEngine()
        val (exRepo, rtRepo, wkRepo) = repos
        val squat = Exercise(id = "ex-sq", name = "Squat", kind = ExerciseKind.WEIGHT_REPS)
        exRepo.upsert(squat)
        val rt = Routine(id = "rt-1", name = "Legs")
        rtRepo.saveRoutineWithExercises(rt, listOf(RoutineExercise("rx", rt.id, squat.id, 0, targetSets = 2)))

        val s1 = engine.startFromRoutine(rt.id, 1000L)!!
        val e1 = s1.entries[0]
        engine.updateSet(e1.sets[0].copy(weightKg = 140.0, reps = 5, completedAt = 1500L, notes = "PR!"))
        engine.updateSet(e1.sets[1].copy(weightKg = 140.0, reps = 4, completedAt = 2000L))
        val completed = engine.finishWorkout(s1.session.id, notes = "Great day", nowEpochMs = 3000L)!!

        // Edit historical set after completion (Scenario D)
        val editedSet = completed.entries[0].sets[0].copy(weightKg = 142.5, reps = 6)
        wkRepo.upsertSet(editedSet)

        // Repeat session
        val repeated = engine.repeatSession(completed.session.id, nowEpochMs = 10_000L)
        assertNotNull(repeated)
        assertEquals(SessionStatus.IN_PROGRESS, repeated!!.session.status)
        assertEquals("", repeated.session.notes)
        assertEquals(2, repeated.entries[0].sets.size)
        assertEquals(142.5, repeated.entries[0].sets[0].weightKg!!, 0.001)
        assertEquals(6, repeated.entries[0].sets[0].reps)
        assertFalse(repeated.entries[0].sets[0].isCompleted)
        assertFalse(repeated.entries[0].sets[1].isCompleted)
        assertEquals("", repeated.entries[0].sets[0].notes)
    }

    @Test
    fun `recordWarmup mid-session preserves original startedAt and accumulates warmup duration`() = runTest {
        val (engine, repos, _) = setupEngine()
        val (exRepo, _, wkRepo) = repos
        val bench = Exercise(id = "ex-b", name = "Bench", kind = ExerciseKind.WEIGHT_REPS)
        exRepo.upsert(bench)

        val session = engine.startFreeWorkout(nowEpochMs = 10_000L)
        engine.addExerciseToSession(session.session.id, bench.id)
        val populated = wkRepo.getSessionById(session.session.id)!!
        engine.toggleSetCompletion(session.session.id, populated.entries[0].entry.id, populated.entries[0].sets[0].id, 20_000L)

        engine.recordWarmup(session.session.id, durationMs = 120_000L, notes = "Bike + band", nowEpochMs = 25_000L)
        val afterFirst = wkRepo.getSessionById(session.session.id)!!.session
        assertEquals(10_000L, afterFirst.startedAt)
        assertEquals(120_000L, afterFirst.warmupDurationMs)
        assertEquals("Bike + band", afterFirst.warmupNotes)

        engine.recordWarmup(session.session.id, durationMs = 30_000L, notes = "", nowEpochMs = 30_000L)
        val afterSecond = wkRepo.getSessionById(session.session.id)!!.session
        assertEquals(10_000L, afterSecond.startedAt)
        assertEquals(150_000L, afterSecond.warmupDurationMs)
        assertEquals("Bike + band", afterSecond.warmupNotes)
    }

    @Test
    fun `repeatSession with replaceActive replaces ongoing session and preserves targets`() = runTest {
        val (engine, repos, _) = setupEngine()
        val (exRepo, rtRepo, wkRepo) = repos
        val row = Exercise(id = "ex-row", name = "Barbell Row", kind = ExerciseKind.WEIGHT_REPS)
        exRepo.upsert(row)
        val rt = Routine(id = "rt-row", name = "Back")
        rtRepo.saveRoutineWithExercises(rt, listOf(RoutineExercise("rx-r", rt.id, row.id, 0, targetSets = 1)))

        val s1 = engine.startFromRoutine(rt.id, 1000L)!!
        engine.updateSet(s1.entries[0].sets[0].copy(weightKg = 75.0, reps = 8, completedAt = 1500L))
        val completed = engine.finishWorkout(s1.session.id, nowEpochMs = 2000L)!!

        val activeBlocking = engine.startFreeWorkout(nowEpochMs = 5000L)
        assertNull(engine.repeatSession(completed.session.id, replaceActive = false, nowEpochMs = 6000L))

        val repeated = engine.repeatSession(completed.session.id, replaceActive = true, nowEpochMs = 6000L)
        assertNotNull(repeated)
        assertNull(wkRepo.getSessionById(activeBlocking.session.id))
        assertEquals(75.0, repeated!!.entries[0].sets[0].weightKg!!, 0.001)
    }

    @Test
    fun `startFromRoutine stamps mesocycle metadata and applies weightTransform`() = runTest {
        val (engine, repos, _) = setupEngine()
        val (exRepo, rtRepo, _) = repos
        val deadlift = Exercise(id = "ex-dl", name = "Deadlift", kind = ExerciseKind.WEIGHT_REPS)
        exRepo.upsert(deadlift)
        val rt = Routine(id = "rt-dl", name = "Deadlift Day", automatic = true)
        rtRepo.saveRoutineWithExercises(
            rt,
            listOf(RoutineExercise("rx-dl", rt.id, deadlift.id, 0, targetSets = 3, targetWeightKg = 100.0, targetReps = 5)),
        )

        val started = engine.startFromRoutine(
            routineId = rt.id,
            nowEpochMs = 10_000L,
            mesocycleId = "meso-1",
            mesoWeekIndex = 2,
            mesoDay = 4,
            weightTransform = { base -> base * 1.1 },
        )!!

        assertEquals("meso-1", started.session.mesocycleId)
        assertEquals(2, started.session.mesoWeekIndex)
        assertEquals(4, started.session.mesoDay)
        assertEquals(110.0, started.entries[0].sets[0].weightKg!!, 0.001)
    }

    @Test
    fun `forceCompleteOnly clearSetCompletion autoResume addSetReset and swapPreserveHalf`() = runTest {
        val (engine, repos, _) = setupEngine(
            AppSettings(unilateralHalfSets = true, unilateralHalfRestSeconds = 15, autoRestTimer = true, defaultRestSeconds = 90),
        )
        val (exRepo, _, wkRepo) = repos
        val splitSquat = Exercise(id = "ex-ss", name = "Split Squat", kind = ExerciseKind.WEIGHT_REPS, unilateral = true)
        val legPress = Exercise(id = "ex-lp", name = "Leg Press", kind = ExerciseKind.WEIGHT_REPS, defaultSets = 2)
        exRepo.upsertAll(listOf(splitSquat, legPress))

        val ses = engine.startFreeWorkout(nowEpochMs = 1000L)
        engine.addExerciseToSession(ses.session.id, splitSquat.id)!!
        val entry = wkRepo.getSessionById(ses.session.id)!!.entries.single()
        val s0 = entry.sets[0]

        // Make s0 dropset with rpe/rir then addSet -> must reset to WORKING with null rpe/rir
        engine.updateSet(s0.copy(setType = SetType.DROPSET, rpe = 9.0, rir = 1, notes = "Heavy"))
        val addedSet = engine.addSet(entry.entry.id)!!
        assertEquals(SetType.WORKING, addedSet.setType)
        assertNull(addedSet.rpe)
        assertNull(addedSet.rir)
        assertEquals("", addedSet.notes)

        // Complete s0 in 2 taps
        engine.toggleSetCompletion(ses.session.id, entry.entry.id, s0.id, 2000L)
        val completedOutcome = engine.toggleSetCompletion(ses.session.id, entry.entry.id, s0.id, 3000L)!!
        assertTrue(completedOutcome.updatedSet.isCompleted)

        // Pause workout; forceCompleteOnly does not uncomplete; toggling addedSet auto-resumes paused session
        engine.pauseWorkout(ses.session.id, nowEpochMs = 5000L)
        val noopOutcome = engine.toggleSetCompletion(ses.session.id, entry.entry.id, s0.id, 6000L, forceCompleteOnly = true)!!
        assertTrue(noopOutcome.updatedSet.isCompleted)
        assertNull(noopOutcome.startRestSeconds)
        assertFalse(noopOutcome.cancelActiveRest)

        // Uncomplete s0 sets cancelActiveRest = true and resumes paused session
        val undoOutcome = engine.toggleSetCompletion(ses.session.id, entry.entry.id, s0.id, 8000L)!!
        assertFalse(undoOutcome.updatedSet.isCompleted)
        assertTrue(undoOutcome.cancelActiveRest)
        val resumedSession = wkRepo.getSessionById(ses.session.id)!!.session
        assertEquals(SessionStatus.IN_PROGRESS, resumedSession.status)
        assertNull(resumedSession.pausedAt)
        assertEquals(3000L, resumedSession.totalPausedMs)

        // Half-complete addedSet, then swapExerciseInSession must preserve addedSet (isHalfCompleted) on original entry
        engine.toggleSetCompletion(ses.session.id, entry.entry.id, addedSet.id, 9000L)
        engine.swapExerciseInSession(ses.session.id, entry.entry.id, legPress.id)
        val afterSwap = wkRepo.getSessionById(ses.session.id)!!
        assertEquals(1, afterSwap.entries[0].sets.size)
        assertTrue(afterSwap.entries[0].sets[0].isHalfCompleted)

        // clearSetCompletion clears firstHalfCompletedAt too
        engine.clearSetCompletion(afterSwap.entries[0].sets[0].id)
        val cleared = wkRepo.getSetById(afterSwap.entries[0].sets[0].id)!!
        assertFalse(cleared.isHalfCompleted)
        assertFalse(cleared.isCompleted)
    }

    @Test
    fun `warmup while paused accumulates pauseDelta and weightTransform handles perSide and bodyweight`() = runTest {
        val (engine, repos, _) = setupEngine()
        val (exRepo, rtRepo, wkRepo) = repos
        val dbPress = Exercise(
            id = "ex-dbp",
            name = "DB Press",
            kind = ExerciseKind.WEIGHT_REPS,
            weightCountMode = com.forge.workout.domain.model.WeightCountMode.PER_SIDE,
        )
        val chinUp = Exercise(id = "ex-cu", name = "Chin Up", kind = ExerciseKind.BODYWEIGHT_REPS)
        exRepo.upsertAll(listOf(dbPress, chinUp))

        val rt = Routine(id = "rt-adapt", name = "Adapt")
        rtRepo.saveRoutineWithExercises(
            rt,
            listOf(
                RoutineExercise("rx-1", rt.id, dbPress.id, 0, targetSets = 1, targetWeightKg = 20.0, targetReps = 10),
                RoutineExercise("rx-2", rt.id, chinUp.id, 1, targetSets = 1, targetWeightKg = 0.0, targetReps = 8),
            ),
        )

        // Pure additive +10kg total -> +5kg per side for PER_SIDE, and keeps 0.0kg unloaded bodyweight exercise at 0.0kg
        val started = engine.startFromRoutine(
            routineId = rt.id,
            nowEpochMs = 1000L,
            weightTransform = { base -> base + 10.0 },
        )!!
        assertEquals(25.0, started.entries[0].sets[0].weightKg!!, 0.001)
        assertEquals(0.0, started.entries[1].sets[0].weightKg!!, 0.001)

        // Mark progress then pause and skipWarmup -> startedAt preserved and pauseDelta added
        engine.toggleSetCompletion(started.session.id, started.entries[0].entry.id, started.entries[0].sets[0].id, 2000L)
        engine.pauseWorkout(started.session.id, nowEpochMs = 4000L)
        engine.skipWarmup(started.session.id, nowEpochMs = 9000L)
        val afterWarmupSkip = wkRepo.getSessionById(started.session.id)!!.session
        assertEquals(1000L, afterWarmupSkip.startedAt)
        assertEquals(5000L, afterWarmupSkip.totalPausedMs)
        assertEquals(SessionStatus.IN_PROGRESS, afterWarmupSkip.status)
    }

    @Test
    fun `warmup sets respect warmupRestSeconds none custom same and per-set override`() = runTest {
        val ex = Exercise(id = "ex-sq", name = "Squat", kind = ExerciseKind.WEIGHT_REPS, defaultRestSeconds = 120)
        val rt = Routine(id = "rt-1", name = "Legs")

        // 1. Default (warmupRestSeconds = 0 -> None / null startRestSeconds)
        run {
            val (engine, repos, _) = setupEngine(AppSettings(warmupRestSeconds = 0, defaultRestSeconds = 90, autoRestTimer = true))
            repos.first.upsert(ex)
            repos.second.saveRoutineWithExercises(rt, listOf(RoutineExercise("rx", rt.id, ex.id, 0, targetSets = 2)))
            val ses = engine.startFromRoutine(rt.id)!!
            val entryId = ses.entries[0].entry.id
            val set0 = ses.entries[0].sets[0].copy(setType = SetType.WARMUP)
            engine.updateSet(set0)
            val out = engine.toggleSetCompletion(ses.session.id, entryId, set0.id, 1000L)!!
            assertNull(out.startRestSeconds)
        }

        // 2. Custom warmup rest (30s)
        run {
            val (engine, repos, _) = setupEngine(AppSettings(warmupRestSeconds = 30, defaultRestSeconds = 90, autoRestTimer = true))
            repos.first.upsert(ex)
            repos.second.saveRoutineWithExercises(rt, listOf(RoutineExercise("rx", rt.id, ex.id, 0, targetSets = 2)))
            val ses = engine.startFromRoutine(rt.id)!!
            val entryId = ses.entries[0].entry.id
            val set0 = ses.entries[0].sets[0].copy(setType = SetType.WARMUP)
            engine.updateSet(set0)
            val out = engine.toggleSetCompletion(ses.session.id, entryId, set0.id, 1000L)!!
            assertEquals(30, out.startRestSeconds)
        }

        // 3. Same as working (-1) falls back to exercise/entry/global default (120s)
        run {
            val (engine, repos, _) = setupEngine(AppSettings(warmupRestSeconds = -1, defaultRestSeconds = 90, autoRestTimer = true))
            repos.first.upsert(ex)
            repos.second.saveRoutineWithExercises(rt, listOf(RoutineExercise("rx", rt.id, ex.id, 0, targetSets = 2)))
            val ses = engine.startFromRoutine(rt.id)!!
            val entryId = ses.entries[0].entry.id
            val set0 = ses.entries[0].sets[0].copy(setType = SetType.WARMUP)
            engine.updateSet(set0)
            val out = engine.toggleSetCompletion(ses.session.id, entryId, set0.id, 1000L)!!
            assertEquals(120, out.startRestSeconds)
        }

        // 4. Per-set override wins over warmupRestSeconds = 0
        run {
            val (engine, repos, _) = setupEngine(AppSettings(warmupRestSeconds = 0, defaultRestSeconds = 90, autoRestTimer = true))
            repos.first.upsert(ex)
            repos.second.saveRoutineWithExercises(rt, listOf(RoutineExercise("rx", rt.id, ex.id, 0, targetSets = 2)))
            val ses = engine.startFromRoutine(rt.id)!!
            val entryId = ses.entries[0].entry.id
            val set0 = ses.entries[0].sets[0].copy(setType = SetType.WARMUP, restOverrideSeconds = 45)
            engine.updateSet(set0)
            val out = engine.toggleSetCompletion(ses.session.id, entryId, set0.id, 1000L)!!
            assertEquals(45, out.startRestSeconds)
        }
    }

    @Test
    fun `startFromRoutine with varying setTargets produces range targetSummarySnapshot and stamps per-set targets`() = runTest {
        val (engine, repos, _) = setupEngine(AppSettings(weightUnit = com.forge.workout.domain.model.WeightUnit.KG))
        val (exRepo, rtRepo, _) = repos

        val incline = Exercise(id = "ex-inc", name = "Incline Bench", kind = ExerciseKind.WEIGHT_REPS)
        exRepo.upsert(incline)
        val rt = Routine(id = "rt-push", name = "Push")
        rtRepo.saveRoutineWithExercises(
            rt,
            listOf(
                RoutineExercise(
                    id = "rx-inc",
                    routineId = rt.id,
                    exerciseId = incline.id,
                    position = 0,
                    targetSets = 4,
                    targetWeightKg = 60.0,
                    targetReps = 10,
                    targetRir = 2,
                    setTargets = listOf(
                        SetTarget(weightKg = 60.0, reps = 10, rir = 2),
                        SetTarget(weightKg = 82.5, reps = 6, repsMax = 8, rir = 1, rirMax = 2),
                        SetTarget(weightKg = 82.5, reps = 6, repsMax = 8, rir = 1, rirMax = 2),
                        SetTarget(weightKg = 82.5, reps = 6, repsMax = 8, rir = 1),
                    ),
                )
            ),
        )

        val started = engine.startFromRoutine(rt.id, nowEpochMs = 5_000L)!!
        val entry = started.entries.single()
        assertTrue(entry.entry.targetSummarySnapshot.contains("60–82.5 kg"))
        assertTrue(entry.entry.targetSummarySnapshot.contains("6–10 reps"))
        assertTrue(entry.entry.targetSummarySnapshot.contains("RIR 1–2"))
        assertEquals(60.0, entry.sets[0].targetWeightKg!!, 0.001)
        assertEquals(10, entry.sets[0].targetReps)
        assertEquals(82.5, entry.sets[1].targetWeightKg!!, 0.001)
        assertEquals(6, entry.sets[1].targetReps)
        assertEquals(8, entry.sets[1].targetRepsMax)
    }

    @Test
    fun `superset alternates A1 to A2 without rest then fires rest and wraps to A1 after round`() = runTest {
        val (engine, repos, _) = setupEngine(AppSettings(defaultRestSeconds = 90, autoRestTimer = true))
        val (exRepo, rtRepo, wkRepo) = repos

        val curl = Exercise(id = "ex-curl", name = "Barbell Curl", kind = ExerciseKind.WEIGHT_REPS, defaultRestSeconds = 60)
        val pushdown = Exercise(id = "ex-push", name = "Tricep Pushdown", kind = ExerciseKind.WEIGHT_REPS, defaultRestSeconds = 90)
        exRepo.upsertAll(listOf(curl, pushdown))

        val rt = Routine(id = "rt-arms", name = "Arms")
        rtRepo.saveRoutineWithExercises(
            rt,
            listOf(
                RoutineExercise("rx-1", rt.id, curl.id, 0, targetSets = 2, supersetGroup = "ss-arms", restSeconds = 60),
                RoutineExercise("rx-2", rt.id, pushdown.id, 1, targetSets = 2, supersetGroup = "ss-arms", restSeconds = 90),
            ),
        )

        val ses = engine.startFromRoutine(rt.id, nowEpochMs = 1_000L)!!
        val e0 = ses.entries[0]
        val e1 = ses.entries[1]

        // Round 1 A1 -> advances to index 1 (A2), suppresses rest!
        val out1 = engine.toggleSetCompletion(ses.session.id, e0.entry.id, e0.sets[0].id, 2_000L)!!
        assertEquals(1, out1.nextEntryIndex)
        assertNull(out1.startRestSeconds)

        // Round 1 A2 -> wraps back to index 0 (A1), triggers A2's rest (90s)!
        val out2 = engine.toggleSetCompletion(ses.session.id, e1.entry.id, e1.sets[0].id, 3_000L)!!
        assertEquals(0, out2.nextEntryIndex)
        assertEquals(90, out2.startRestSeconds)

        // Unlink via toggleSupersetWithPrevious strips singleton groups from both
        engine.toggleSupersetWithPrevious(ses.session.id, e1.entry.id)
        val unlinked = wkRepo.getSessionById(ses.session.id)!!
        assertNull(unlinked.entries[0].entry.supersetGroup)
        assertNull(unlinked.entries[1].entry.supersetGroup)
    }

    @Test
    fun `seedSetForSlot carries split L R weights and reps from previous completed session`() = runTest {
        val (engine, repos, _) = setupEngine()
        val (exRepo, rtRepo, _) = repos

        val curl = Exercise(
            id = "ex-db-curl",
            name = "Single-Arm Curl",
            kind = ExerciseKind.WEIGHT_REPS,
            unilateral = true,
            weightCountMode = WeightCountMode.PER_SIDE,
        )
        exRepo.upsert(curl)

        val rt = Routine(id = "rt-curls", name = "Curls")
        rtRepo.saveRoutineWithExercises(
            rt,
            listOf(RoutineExercise("rx-c", rt.id, curl.id, 0, targetSets = 2)),
        )

        val s1 = engine.startFromRoutine(rt.id, nowEpochMs = 1_000L)!!
        val e1 = s1.entries.single()
        engine.updateSet(
            e1.sets[0].copy(
                weightKg = 14.0,
                reps = 10,
                rightWeightKg = 12.5,
                rightReps = 12,
                completedAt = 2_000L,
            ),
        )
        engine.finishWorkout(s1.session.id, nowEpochMs = 3_000L)

        val s2 = engine.startFromRoutine(rt.id, nowEpochMs = 10_000L)!!
        val seeded0 = s2.entries.single().sets[0]
        assertTrue(seeded0.hasSplitSides)
        assertEquals(14.0, seeded0.weightKg!!, 0.001)
        assertEquals(10, seeded0.reps)
        assertEquals(12.5, seeded0.rightWeightKg!!, 0.001)
        assertEquals(12, seeded0.rightReps)

        // Slot 1 had no split history -> stays non-split
        val seeded1 = s2.entries.single().sets[1]
        assertFalse(seeded1.hasSplitSides)
    }

    @Test
    fun `single-block TABATA EMOM AMRAP suppress auto rest while multi-block rests only between blocks`() = runTest {
        val (engine, repos, _) = setupEngine(
            AppSettings(autoRestTimer = true, defaultRestSeconds = 90, unilateralHalfSets = true),
        )
        val (exRepo, rtRepo, _) = repos

        val tabata = Exercise(id = "ex-tab", name = "Tabata Sprints", kind = ExerciseKind.TABATA, unilateral = true, defaultSets = 1)
        val emom = Exercise(id = "ex-emom", name = "EMOM Swings", kind = ExerciseKind.EMOM, defaultSets = 1)
        val amrap = Exercise(id = "ex-amrap", name = "AMRAP Cindy", kind = ExerciseKind.AMRAP, defaultSets = 1)
        exRepo.upsertAll(listOf(tabata, emom, amrap))

        val rt = Routine(id = "rt-cond", name = "Conditioning")
        rtRepo.saveRoutineWithExercises(
            rt,
            listOf(
                RoutineExercise("rx-tab", rt.id, tabata.id, 0, targetSets = 2, restSeconds = 120),
                RoutineExercise("rx-emom", rt.id, emom.id, 1, targetSets = 1, restSeconds = 90),
                RoutineExercise("rx-amrap", rt.id, amrap.id, 2, targetSets = 1, restSeconds = 90),
            ),
        )

        val ses = engine.startFromRoutine(rt.id, nowEpochMs = 1_000L)!!
        val tabEntry = ses.entries[0]
        val emomEntry = ses.entries[1]
        val amrapEntry = ses.entries[2]

        // Multi-block TABATA: Block 1 rests 120s before Block 2 (no unilateral half-set)
        val tabOut1 = engine.toggleSetCompletion(ses.session.id, tabEntry.entry.id, tabEntry.sets[0].id, 2_000L)!!
        assertTrue(tabOut1.updatedSet.isCompleted)
        assertEquals(120, tabOut1.startRestSeconds)

        // Final block of TABATA -> NO automatic rest
        val tabOut2 = engine.toggleSetCompletion(ses.session.id, tabEntry.entry.id, tabEntry.sets[1].id, 3_000L)!!
        assertTrue(tabOut2.updatedSet.isCompleted)
        assertNull(tabOut2.startRestSeconds)

        // Single-block EMOM -> NO automatic rest
        val emomOut = engine.toggleSetCompletion(ses.session.id, emomEntry.entry.id, emomEntry.sets[0].id, 4_000L)!!
        assertTrue(emomOut.updatedSet.isCompleted)
        assertNull(emomOut.startRestSeconds)

        // Single-block AMRAP -> NO automatic rest
        val amrapOut = engine.toggleSetCompletion(ses.session.id, amrapEntry.entry.id, amrapEntry.sets[0].id, 5_000L)!!
        assertTrue(amrapOut.updatedSet.isCompleted)
        assertNull(amrapOut.startRestSeconds)
    }

    @Test
    fun `set-based modalities HOLD REST_PAUSE TEMPO ASSISTED still trigger auto rest`() = runTest {
        val (engine, repos, _) = setupEngine(AppSettings(autoRestTimer = true, defaultRestSeconds = 60))
        val (exRepo, rtRepo, _) = repos

        val hold = Exercise(id = "ex-hold", name = "Plank", kind = ExerciseKind.ISOMETRIC_HOLD, defaultRestSeconds = null)
        val rp = Exercise(id = "ex-rp", name = "Leg Press RP", kind = ExerciseKind.REST_PAUSE, defaultRestSeconds = null)
        val tempo = Exercise(id = "ex-tempo", name = "Tempo Squat", kind = ExerciseKind.TEMPO, defaultRestSeconds = null)
        val assisted = Exercise(id = "ex-ass", name = "Assisted Pullup", kind = ExerciseKind.ASSISTED_REPS, defaultRestSeconds = null)
        exRepo.upsertAll(listOf(hold, rp, tempo, assisted))

        val rt = Routine(id = "rt-sets", name = "Modalities")
        rtRepo.saveRoutineWithExercises(
            rt,
            listOf(
                RoutineExercise("rx-h", rt.id, hold.id, 0, targetSets = 2),
                RoutineExercise("rx-rp", rt.id, rp.id, 1, targetSets = 2),
                RoutineExercise("rx-t", rt.id, tempo.id, 2, targetSets = 2),
                RoutineExercise("rx-a", rt.id, assisted.id, 3, targetSets = 2),
            ),
        )

        val ses = engine.startFromRoutine(rt.id, nowEpochMs = 1_000L)!!
        ses.entries.forEach { entryWithSets ->
            val out = engine.toggleSetCompletion(ses.session.id, entryWithSets.entry.id, entryWithSets.sets[0].id, 2_000L)!!
            assertTrue(out.updatedSet.isCompleted)
            assertEquals(60, out.startRestSeconds)
        }
    }

    @Test
    fun `saveSessionAsRoutine converts finished free workout into reusable routine and links session`() = runTest {
        val (engine, repos, _) = setupEngine()
        val (exRepo, rtRepo, wkRepo) = repos

        val bench = Exercise(id = "ex-bench", name = "Bench Press", kind = ExerciseKind.WEIGHT_REPS, defaultRestSeconds = 120)
        val row = Exercise(id = "ex-row", name = "Cable Row", kind = ExerciseKind.WEIGHT_REPS, defaultRestSeconds = 90)
        val sprints = Exercise(id = "ex-sprint", name = "Air Bike", kind = ExerciseKind.TIME, defaultRestSeconds = 60)
        exRepo.upsertAll(listOf(bench, row, sprints))

        rtRepo.saveRoutineWithExercises(
            Routine(id = "rt-existing", name = "Existing", sortOrder = 3),
            emptyList(),
        )

        val ses = WorkoutSessionWithDetails(
            session = WorkoutSession(
                id = "ses-free",
                routineId = null,
                routineNameSnapshot = "",
                status = SessionStatus.COMPLETED,
                startedAt = 1_000L,
                endedAt = 4_000L,
            ),
            entries = listOf(
                SessionEntryWithSets(
                    entry = SessionEntry(
                        id = "e-bench",
                        sessionId = "ses-free",
                        exerciseId = bench.id,
                        position = 0,
                        exerciseNameSnapshot = bench.name,
                        exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
                        defaultRestSecondsSnapshot = 150,
                        supersetGroup = "ss-1",
                        notes = " Pause on chest ",
                    ),
                    sets = listOf(
                        LoggedSet("b-w", "e-bench", 0, setType = SetType.WARMUP, weightKg = 40.0, reps = 10, completedAt = 1_100L),
                        LoggedSet("b-1", "e-bench", 1, setType = SetType.WORKING, weightKg = 80.0, reps = 8, rir = 2, completedAt = 1_200L),
                        LoggedSet("b-2", "e-bench", 2, setType = SetType.WORKING, weightKg = 80.0, reps = 8, rir = 2, completedAt = 1_300L),
                        LoggedSet("b-3", "e-bench", 3, setType = SetType.WORKING, weightKg = 80.0, reps = 8, rir = 2, completedAt = null),
                    ),
                ),
                SessionEntryWithSets(
                    entry = SessionEntry(
                        id = "e-row",
                        sessionId = "ses-free",
                        exerciseId = row.id,
                        position = 1,
                        exerciseNameSnapshot = row.name,
                        exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
                        defaultRestSecondsSnapshot = 90,
                        supersetGroup = "ss-1",
                    ),
                    sets = listOf(
                        LoggedSet("r-1", "e-row", 0, setType = SetType.WORKING, weightKg = 60.0, reps = 12, completedAt = 2_000L),
                        LoggedSet("r-2", "e-row", 1, setType = SetType.WORKING, weightKg = 65.0, reps = 10, completedAt = 2_100L),
                    ),
                ),
                SessionEntryWithSets(
                    entry = SessionEntry(
                        id = "e-sprint",
                        sessionId = "ses-free",
                        exerciseId = sprints.id,
                        position = 2,
                        exerciseNameSnapshot = sprints.name,
                        exerciseKindSnapshot = ExerciseKind.TABATA,
                        tabataWorkSeconds = 20,
                        tabataRestSeconds = 10,
                        tabataRounds = 8,
                        modalityConfig = ModalityConfig(tabataWorkSeconds = 20, tabataRestSeconds = 10, tabataRounds = 8),
                    ),
                    sets = listOf(
                        LoggedSet("s-1", "e-sprint", 0, setType = SetType.WORKING, timeSeconds = 240, completedAt = 3_000L),
                    ),
                ),
            ),
        )
        wkRepo.saveFullSession(ses)

        val saved = engine.saveSessionAsRoutine("ses-free", "  Upper Power  ", nowEpochMs = 5_000L)
        assertNotNull(saved)
        saved!!
        assertEquals("Upper Power", saved.routine.name)
        assertEquals(4, saved.routine.sortOrder)
        assertEquals(5_000L, saved.routine.createdAt)
        assertEquals(3, saved.items.size)

        // Bench: warmup and uncompleted set excluded -> 2 uniform working sets collapsed
        val benchRx = saved.items[0].prescription
        assertEquals(bench.id, benchRx.exerciseId)
        assertEquals(2, benchRx.targetSets)
        assertEquals(80.0, benchRx.targetWeightKg!!, 0.001)
        assertEquals(8, benchRx.targetReps)
        assertNull(benchRx.targetRepsMax)
        assertEquals(2, benchRx.targetRir)
        assertTrue(benchRx.setTargets.isEmpty())
        assertEquals(150, benchRx.restSeconds)
        assertEquals("ss-1", benchRx.supersetGroup)
        assertEquals("Pause on chest", benchRx.notes)

        // Row: varied working sets preserved in setTargets with min/max reps
        val rowRx = saved.items[1].prescription
        assertEquals(2, rowRx.targetSets)
        assertEquals(2, rowRx.setTargets.size)
        assertEquals(60.0, rowRx.setTargets[0].weightKg!!, 0.001)
        assertEquals(12, rowRx.setTargets[0].reps)
        assertEquals(65.0, rowRx.setTargets[1].weightKg!!, 0.001)
        assertEquals(10, rowRx.setTargets[1].reps)
        assertEquals(10, rowRx.targetReps)
        assertEquals(12, rowRx.targetRepsMax)
        assertEquals("ss-1", rowRx.supersetGroup)

        // Air Bike: overridden TABATA modality preserved
        val sprintRx = saved.items[2].prescription
        assertEquals(ExerciseKind.TABATA, sprintRx.kindOverride)
        assertEquals(20, sprintRx.tabataWorkSeconds)
        assertEquals(10, sprintRx.tabataRestSeconds)
        assertEquals(8, sprintRx.tabataRounds)
        assertEquals(1, sprintRx.targetSets)

        // Completed session linked to the new routine
        val updatedSession = wkRepo.getSessionById("ses-free")!!.session
        assertEquals(saved.routine.id, updatedSession.routineId)
        assertEquals("Upper Power", updatedSession.routineNameSnapshot)

        // Starting a new workout from the saved routine succeeds
        val restarted = engine.startFromRoutine(saved.routine.id, nowEpochMs = 10_000L)
        assertNotNull(restarted)
        assertEquals(saved.routine.id, restarted!!.session.routineId)
        assertEquals("Upper Power", restarted.session.routineNameSnapshot)
        assertEquals(3, restarted.entries.size)
        assertEquals(2, restarted.entries[0].sets.size)
        assertEquals(2, restarted.entries[1].sets.size)
    }

    @Test
    fun `saveSessionAsRoutine handles edge cases safely`() = runTest {
        val (engine, repos, _) = setupEngine()
        val (exRepo, _, wkRepo) = repos

        val squat = Exercise(id = "ex-squat", name = "Squat", kind = ExerciseKind.WEIGHT_REPS)
        exRepo.upsert(squat)

        // Empty session
        val emptySes = WorkoutSessionWithDetails(
            session = WorkoutSession(id = "ses-empty", status = SessionStatus.COMPLETED, startedAt = 1_000L, endedAt = 2_000L),
            entries = emptyList(),
        )
        wkRepo.saveFullSession(emptySes)
        assertNull(engine.saveSessionAsRoutine("ses-empty", "Empty"))
        assertNull(engine.saveSessionAsRoutine("ses-missing", "Missing"))

        // Session with deleted catalog exercise + uncompleted working sets + singleton superset cleanup
        val ses = WorkoutSessionWithDetails(
            session = WorkoutSession(id = "ses-edge", status = SessionStatus.COMPLETED, startedAt = 1_000L, endedAt = 3_000L),
            entries = listOf(
                SessionEntryWithSets(
                    entry = SessionEntry("e-del", "ses-edge", "ex-deleted", 0, "Deleted", ExerciseKind.WEIGHT_REPS, supersetGroup = "ss-x"),
                    sets = listOf(LoggedSet("d-1", "e-del", 0, weightKg = 20.0, reps = 10, completedAt = 1_500L)),
                ),
                SessionEntryWithSets(
                    entry = SessionEntry("e-sq", "ses-edge", squat.id, 1, squat.name, ExerciseKind.WEIGHT_REPS, supersetGroup = "ss-x"),
                    sets = listOf(
                        LoggedSet("sq-w", "e-sq", 0, setType = SetType.WARMUP, weightKg = 40.0, reps = 5, completedAt = null),
                        LoggedSet("sq-1", "e-sq", 1, setType = SetType.WORKING, targetWeightKg = 100.0, targetReps = 5, completedAt = null),
                        LoggedSet("sq-2", "e-sq", 2, setType = SetType.WORKING, targetWeightKg = 100.0, targetReps = 5, completedAt = null),
                    ),
                ),
            ),
        )
        wkRepo.saveFullSession(ses)

        // Blank name rejected
        assertNull(engine.saveSessionAsRoutine("ses-edge", "   "))

        val saved = engine.saveSessionAsRoutine("ses-edge", "Leg Day")!!
        assertEquals(1, saved.items.size)
        val sqRx = saved.items[0].prescription
        assertEquals(squat.id, sqRx.exerciseId)
        assertNull(sqRx.supersetGroup)
        assertEquals(2, sqRx.targetSets)
        assertEquals(100.0, sqRx.targetWeightKg!!, 0.001)
        assertEquals(5, sqRx.targetReps)
    }

    @Test
    fun `repeatSession marks active repeated session and start or end clears it`() = runTest {
        val (engine, repos, setRepo) = setupEngine()
        val (exRepo, rtRepo, wkRepo) = repos

        val bench = Exercise(id = "ex-bench", name = "Bench Press", kind = ExerciseKind.WEIGHT_REPS)
        exRepo.upsert(bench)
        val rt = Routine(id = "rt-1", name = "Push")
        rtRepo.saveRoutineWithExercises(
            rt,
            listOf(RoutineExercise("rx-1", rt.id, bench.id, 0, targetSets = 2)),
        )

        val free = engine.startFreeWorkout(nowEpochMs = 1_000L)
        assertNull(setRepo.repeatedActiveSessionIdFlow.first())
        engine.finishWorkout(free.session.id, nowEpochMs = 2_000L)
        assertNull(setRepo.repeatedActiveSessionIdFlow.first())

        val pastFree = WorkoutSessionWithDetails(
            session = WorkoutSession(id = "ses-past-free", routineId = null, status = SessionStatus.COMPLETED, startedAt = 500L, endedAt = 900L),
            entries = listOf(
                SessionEntryWithSets(
                    entry = SessionEntry("e1", "ses-past-free", bench.id, 0, bench.name, ExerciseKind.WEIGHT_REPS),
                    sets = listOf(LoggedSet("s1", "e1", 0, weightKg = 60.0, reps = 8, completedAt = 800L)),
                ),
            ),
        )
        wkRepo.saveFullSession(pastFree)

        val repeated = engine.repeatSession(pastFree.session.id, nowEpochMs = 3_000L)!!
        assertEquals(repeated.session.id, setRepo.repeatedActiveSessionIdFlow.first())

        engine.finishWorkout(repeated.session.id, nowEpochMs = 4_000L)
        assertNull(setRepo.repeatedActiveSessionIdFlow.first())

        val repeatedAgain = engine.repeatSession(pastFree.session.id, nowEpochMs = 5_000L)!!
        assertEquals(repeatedAgain.session.id, setRepo.repeatedActiveSessionIdFlow.first())

        engine.discardWorkout(repeatedAgain.session.id)
        assertNull(setRepo.repeatedActiveSessionIdFlow.first())

        val repeatedThird = engine.repeatSession(pastFree.session.id, nowEpochMs = 6_000L)!!
        assertEquals(repeatedThird.session.id, setRepo.repeatedActiveSessionIdFlow.first())
        engine.discardWorkout(repeatedThird.session.id)
        engine.startFromRoutine(rt.id, nowEpochMs = 7_000L)
        assertNull(setRepo.repeatedActiveSessionIdFlow.first())
    }

    @Test
    fun repeatSession_missingSourcePreservesActiveSession() = runTest {
        val exRepo = FakeExerciseRepository()
        val rtRepo = FakeRoutineRepository(exRepo)
        val wkRepo = FakeWorkoutRepository()
        val setRepo = FakeSettingsRepository()
        val engine = WorkoutEngine(wkRepo, rtRepo, exRepo, setRepo)

        val active = engine.startFreeWorkout(nowEpochMs = 1_000L)
        val result = engine.repeatSession(
            sourceSessionId = "does-not-exist",
            replaceActive = true,
            nowEpochMs = 2_000L,
        )
        assertNull(result)
        assertEquals(active.session.id, wkRepo.getActiveSession()?.session?.id)
    }
}
