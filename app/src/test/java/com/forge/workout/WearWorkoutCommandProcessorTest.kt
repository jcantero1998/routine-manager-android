package com.forge.workout

import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.workout.ActiveWorkoutFocusStore
import com.forge.workout.domain.workout.RestTimerController
import com.forge.workout.domain.workout.WorkoutEngine
import com.forge.workout.service.WearWorkoutCommandProcessor
import com.forge.workout.wear.protocol.WearCommand
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WearWorkoutCommandProcessorTest {

    private fun buildFixture(
        scope: kotlinx.coroutines.CoroutineScope,
        nowMs: () -> Long = { 100_000L },
    ): Fixture {
        val exRepo = FakeExerciseRepository()
        val rtRepo = FakeRoutineRepository(exRepo)
        val wkRepo = FakeWorkoutRepository()
        val setRepo = FakeSettingsRepository()
        val bridge = FakeRestServiceBridge()
        val restController = RestTimerController(setRepo, bridge)
        val focusStore = ActiveWorkoutFocusStore()
        val engine = WorkoutEngine(wkRepo, rtRepo, exRepo, setRepo)
        var mutatedCount = 0
        var alertCancelledCount = 0
        var syncRequestedCount = 0
        val processor = WearWorkoutCommandProcessor(
            workoutRepository = wkRepo,
            workoutEngine = engine,
            settingsRepository = setRepo,
            activeWorkoutFocusStore = focusStore,
            restTimerController = restController,
            scope = scope,
            onRequestSync = { syncRequestedCount++ },
            onMutated = { mutatedCount++ },
            cancelAlertNotification = { alertCancelledCount++ },
            localizedRestLabel = { _, _, pos -> "Set ${pos + 1}" },
            localizedManualRestLabels = { "Rest" to "Manual" },
            nowMs = nowMs,
        )
        return Fixture(
            exRepo = exRepo,
            wkRepo = wkRepo,
            setRepo = setRepo,
            focusStore = focusStore,
            processor = processor,
            getMutated = { mutatedCount },
            getAlertCancelled = { alertCancelledCount },
            getSyncRequested = { syncRequestedCount },
        )
    }

    private data class Fixture(
        val exRepo: FakeExerciseRepository,
        val wkRepo: FakeWorkoutRepository,
        val setRepo: FakeSettingsRepository,
        val focusStore: ActiveWorkoutFocusStore,
        val processor: WearWorkoutCommandProcessor,
        val getMutated: () -> Int,
        val getAlertCancelled: () -> Int,
        val getSyncRequested: () -> Int,
    )

    @Test
    fun `COMPLETE_SET with stale or unknown setId is an idempotent no-op and never completes another set`() = runTest {
        val f = buildFixture(backgroundScope)
        val session = WorkoutSessionWithDetails(
            session = WorkoutSession("s1", routineNameSnapshot = "Push", status = SessionStatus.IN_PROGRESS, startedAt = 1_000L),
            entries = listOf(
                SessionEntryWithSets(
                    entry = SessionEntry("e1", "s1", "ex1", 0, "Bench", ExerciseKind.WEIGHT_REPS, defaultRestSecondsSnapshot = 60),
                    sets = listOf(
                        LoggedSet("set1", "e1", 0, weightKg = 60.0, reps = 8),
                        LoggedSet("set2", "e1", 1, weightKg = 60.0, reps = 8),
                    ),
                ),
            ),
        )
        f.wkRepo.saveFullSession(session)

        // Complete set1 explicitly.
        f.processor.process(WearCommand(type = WearCommand.Type.COMPLETE_SET, setId = "set1"))
        val afterFirst = f.wkRepo.getActiveSession()!!.entries[0].sets
        assertTrue(afterFirst[0].isCompleted)
        assertFalse(afterFirst[1].isCompleted)
        assertEquals(1, f.getAlertCancelled())
        assertEquals(1, f.getMutated())

        // Re-sending stale set1 must NOT silently complete set2.
        f.processor.process(WearCommand(type = WearCommand.Type.COMPLETE_SET, setId = "set1"))
        val afterStale = f.wkRepo.getActiveSession()!!.entries[0].sets
        assertTrue(afterStale[0].isCompleted)
        assertFalse(afterStale[1].isCompleted)
        assertEquals(1, f.getMutated())

        // Unknown setId must also be a no-op.
        f.processor.process(WearCommand(type = WearCommand.Type.COMPLETE_SET, setId = "missing"))
        assertFalse(f.wkRepo.getActiveSession()!!.entries[0].sets[1].isCompleted)
        assertEquals(1, f.getMutated())
    }

    @Test
    fun `ADJUST_WEIGHT clamps non-bodyweight to zero while allowing negative assisted bodyweight`() = runTest {
        val f = buildFixture(backgroundScope)
        val bench = Exercise("ex-bench", "Bench", kind = ExerciseKind.WEIGHT_REPS)
        val pullup = Exercise("ex-pull", "Pull-up", kind = ExerciseKind.BODYWEIGHT_REPS)
        f.exRepo.upsert(bench)
        f.exRepo.upsert(pullup)
        val session = WorkoutSessionWithDetails(
            session = WorkoutSession("s1", routineNameSnapshot = "Mix", status = SessionStatus.IN_PROGRESS, startedAt = 1_000L),
            entries = listOf(
                SessionEntryWithSets(
                    entry = SessionEntry("e1", "s1", bench.id, 0, bench.name, ExerciseKind.WEIGHT_REPS),
                    sets = listOf(LoggedSet("set-bench", "e1", 0, weightKg = 2.0, reps = 8)),
                ),
                SessionEntryWithSets(
                    entry = SessionEntry("e2", "s1", pullup.id, 1, pullup.name, ExerciseKind.BODYWEIGHT_REPS),
                    sets = listOf(LoggedSet("set-pull", "e2", 0, weightKg = 0.0, reps = 6)),
                ),
            ),
        )
        f.wkRepo.saveFullSession(session)

        f.processor.process(WearCommand(type = WearCommand.Type.ADJUST_WEIGHT, setId = "set-bench", deltaDouble = -5.0))
        assertEquals(0.0, f.wkRepo.getSetById("set-bench")!!.weightKg!!, 0.01)

        f.processor.process(WearCommand(type = WearCommand.Type.ADJUST_WEIGHT, setId = "set-pull", deltaDouble = -5.0))
        assertEquals(-5.0, f.wkRepo.getSetById("set-pull")!!.weightKg!!, 0.01)

        f.processor.process(WearCommand(type = WearCommand.Type.ADJUST_REPS, setId = "set-pull", deltaInt = -10))
        assertEquals(0, f.wkRepo.getSetById("set-pull")!!.reps)

        f.processor.process(WearCommand(type = WearCommand.Type.NEXT_EXERCISE))
        assertEquals(1, f.focusStore.focusedEntryIndex.value)
        f.processor.process(WearCommand(type = WearCommand.Type.PREV_EXERCISE))
        assertEquals(0, f.focusStore.focusedEntryIndex.value)
        f.processor.process(WearCommand(type = WearCommand.Type.SELECT_EXERCISE, entryIndex = 1))
        assertEquals(1, f.focusStore.focusedEntryIndex.value)
        f.processor.process(WearCommand(type = WearCommand.Type.REQUEST_SYNC))
        assertEquals(1, f.getSyncRequested())
    }

    @Test
    fun `stale timestamps, mismatched sessionId, and duplicate commandId are rejected`() = runTest {
        val now = 200_000L
        val f = buildFixture(backgroundScope, nowMs = { now })
        val session = WorkoutSessionWithDetails(
            session = WorkoutSession("s1", routineNameSnapshot = "Push", status = SessionStatus.IN_PROGRESS, startedAt = 1_000L),
            entries = listOf(
                SessionEntryWithSets(
                    entry = SessionEntry("e1", "s1", "ex1", 0, "Bench", ExerciseKind.WEIGHT_REPS, defaultRestSecondsSnapshot = 60),
                    sets = listOf(LoggedSet("set1", "e1", 0, weightKg = 60.0, reps = 8)),
                ),
            ),
        )
        f.wkRepo.saveFullSession(session)

        // Stale command (> 60s old).
        f.processor.process(
            WearCommand(
                type = WearCommand.Type.ADJUST_REPS,
                setId = "set1",
                deltaInt = 1,
                sentAtEpochMs = now - WearWorkoutCommandProcessor.MAX_COMMAND_AGE_MS - 1L,
                sessionId = "s1",
                commandId = "cmd-stale",
            ),
        )
        assertEquals(8, f.wkRepo.getSetById("set1")!!.reps)
        assertEquals(0, f.getMutated())

        // Mismatched sessionId triggers sync and drops mutation.
        f.processor.process(
            WearCommand(
                type = WearCommand.Type.ADJUST_REPS,
                setId = "set1",
                deltaInt = 1,
                sentAtEpochMs = now,
                sessionId = "other-session",
                commandId = "cmd-wrong-session",
            ),
        )
        assertEquals(8, f.wkRepo.getSetById("set1")!!.reps)
        assertEquals(1, f.getSyncRequested())

        // Valid command executes once; duplicate commandId is dropped.
        val valid = WearCommand(
            type = WearCommand.Type.ADJUST_REPS,
            setId = "set1",
            deltaInt = 2,
            sentAtEpochMs = now,
            sessionId = "s1",
            commandId = "cmd-unique",
        )
        f.processor.process(valid)
        f.processor.process(valid)
        assertEquals(10, f.wkRepo.getSetById("set1")!!.reps)
        assertEquals(1, f.getMutated())
    }
}
