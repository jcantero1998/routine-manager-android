package com.forge.workout

import com.forge.workout.domain.model.AppSettings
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
import com.forge.workout.service.ActiveWorkoutActionController
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ActiveWorkoutActionControllerTest {

    private data class Fixture(
        val exRepo: FakeExerciseRepository,
        val wkRepo: FakeWorkoutRepository,
        val setRepo: FakeSettingsRepository,
        val focusStore: ActiveWorkoutFocusStore,
        val restController: RestTimerController,
        val controller: ActiveWorkoutActionController,
        val getHaptics: () -> Int,
        val getAlertsCancelled: () -> Int,
    )

    private fun buildFixture(defaultRestSeconds: Int = 60): Fixture {
        val exRepo = FakeExerciseRepository()
        val rtRepo = FakeRoutineRepository(exRepo)
        val wkRepo = FakeWorkoutRepository()
        val setRepo = FakeSettingsRepository(AppSettings(defaultRestSeconds = defaultRestSeconds))
        val bridge = FakeRestServiceBridge()
        val restController = RestTimerController(setRepo, bridge)
        val focusStore = ActiveWorkoutFocusStore()
        val engine = WorkoutEngine(wkRepo, rtRepo, exRepo, setRepo)
        var haptics = 0
        var alertsCancelled = 0
        val controller = ActiveWorkoutActionController(
            workoutRepository = wkRepo,
            workoutEngine = engine,
            settingsRepository = setRepo,
            activeWorkoutFocusStore = focusStore,
            restTimerController = restController,
            playTapHaptic = { if (it) haptics++ },
            cancelAlertNotification = { alertsCancelled++ },
            localizedRestLabel = { _, isTimed, pos -> if (isTimed) "Block ${pos + 1}" else "Set ${pos + 1}" },
            localizedManualRestLabels = { "Rest" to "Manual" },
        )
        return Fixture(
            exRepo = exRepo,
            wkRepo = wkRepo,
            setRepo = setRepo,
            focusStore = focusStore,
            restController = restController,
            controller = controller,
            getHaptics = { haptics },
            getAlertsCancelled = { alertsCancelled },
        )
    }

    @Test
    fun `completeSet honors playPhoneHaptic, starts rest, and skips rest when entry has zero rest`() = runTest {
        val f = buildFixture()
        val session = WorkoutSessionWithDetails(
            session = WorkoutSession("s1", routineNameSnapshot = "Push", status = SessionStatus.IN_PROGRESS, startedAt = 1_000L),
            entries = listOf(
                SessionEntryWithSets(
                    entry = SessionEntry("e1", "s1", "ex1", 0, "Bench", ExerciseKind.WEIGHT_REPS, defaultRestSecondsSnapshot = 90),
                    sets = listOf(
                        LoggedSet("set1", "e1", 0, weightKg = 60.0, reps = 8),
                        LoggedSet("set2", "e1", 1, weightKg = 60.0, reps = 8),
                    ),
                ),
                SessionEntryWithSets(
                    entry = SessionEntry("e2", "s1", "ex2", 1, "Plank", ExerciseKind.TIME, defaultRestSecondsSnapshot = 0),
                    sets = listOf(LoggedSet("set3", "e2", 0, timeSeconds = 30)),
                ),
            ),
        )
        f.wkRepo.saveFullSession(session)

        assertTrue(f.controller.completeSet(playPhoneHaptic = true))
        assertEquals(1, f.getHaptics())
        assertEquals(1, f.getAlertsCancelled())
        assertTrue(f.setRepo.getRestTimerState().isActive)
        assertEquals(90, f.setRepo.getRestTimerState().totalDurationSeconds)

        // Completing explicit setId without haptic must not trigger phone haptic.
        assertTrue(f.controller.completeSet(setId = "set2", playPhoneHaptic = false))
        assertEquals(1, f.getHaptics())

        // Stale setId must be an idempotent no-op.
        assertFalse(f.controller.completeSet(setId = "set2"))
        assertFalse(f.controller.completeSet(setId = "missing"))

        // Entry with 0s rest cancels any previously active rest timer.
        assertTrue(f.controller.completeSet(setId = "set3"))
        assertFalse(f.setRepo.getRestTimerState().isActive)
    }

    @Test
    fun `rest controls, navigation, and weight or rep adjustments serialize cleanly`() = runTest {
        val f = buildFixture(defaultRestSeconds = 45)
        val bench = Exercise("ex1", "Bench", kind = ExerciseKind.WEIGHT_REPS)
        f.exRepo.upsert(bench)
        val session = WorkoutSessionWithDetails(
            session = WorkoutSession("s1", routineNameSnapshot = "Full", status = SessionStatus.IN_PROGRESS, startedAt = 1_000L),
            entries = listOf(
                SessionEntryWithSets(
                    entry = SessionEntry("e1", "s1", bench.id, 0, bench.name, ExerciseKind.WEIGHT_REPS),
                    sets = listOf(LoggedSet("set1", "e1", 0, weightKg = 40.0, reps = 10)),
                ),
                SessionEntryWithSets(
                    entry = SessionEntry("e2", "s1", bench.id, 1, "Incline", ExerciseKind.WEIGHT_REPS),
                    sets = listOf(LoggedSet("set2", "e2", 0, weightKg = 30.0, reps = 10)),
                ),
            ),
        )
        f.wkRepo.saveFullSession(session)

        assertTrue(f.controller.startManualRest())
        assertTrue(f.setRepo.getRestTimerState().isActive)
        assertTrue(f.controller.adjustRest(15))
        assertEquals(1, f.getAlertsCancelled())
        assertTrue(f.controller.pauseRest())
        assertTrue(f.setRepo.getRestTimerState().isPaused)
        assertTrue(f.controller.resumeRest())
        assertFalse(f.setRepo.getRestTimerState().isPaused)
        assertTrue(f.controller.skipRest())
        assertFalse(f.setRepo.getRestTimerState().isActive)
        assertEquals(2, f.getAlertsCancelled())

        assertTrue(f.controller.stepExercise(1))
        assertEquals(1, f.focusStore.focusedEntryIndex.value)
        assertTrue(f.controller.selectExercise(0))
        assertEquals(0, f.focusStore.focusedEntryIndex.value)

        assertTrue(f.controller.adjustSetWeight("set1", 2.5))
        assertEquals(42.5, f.wkRepo.getSetById("set1")!!.weightKg!!, 0.01)
        assertTrue(f.controller.adjustSetReps("set1", -2))
        assertEquals(8, f.wkRepo.getSetById("set1")!!.reps)
    }

    @Test
    fun `adjustments reject non-active session sets, non-finite weights, and clamp extreme deltas`() = runTest {
        val f = buildFixture()
        val bench = Exercise("ex1", "Bench", kind = ExerciseKind.WEIGHT_REPS)
        f.exRepo.upsert(bench)

        val completedSession = WorkoutSessionWithDetails(
            session = WorkoutSession("s-old", routineNameSnapshot = "Old", status = SessionStatus.COMPLETED, startedAt = 100L),
            entries = listOf(
                SessionEntryWithSets(
                    entry = SessionEntry("e-old", "s-old", bench.id, 0, bench.name, ExerciseKind.WEIGHT_REPS),
                    sets = listOf(LoggedSet("set-old", "e-old", 0, weightKg = 50.0, reps = 10)),
                ),
            ),
        )
        val activeSession = WorkoutSessionWithDetails(
            session = WorkoutSession("s-active", routineNameSnapshot = "Now", status = SessionStatus.IN_PROGRESS, startedAt = 1_000L),
            entries = listOf(
                SessionEntryWithSets(
                    entry = SessionEntry("e1", "s-active", bench.id, 0, bench.name, ExerciseKind.WEIGHT_REPS),
                    sets = listOf(LoggedSet("set-active", "e1", 0, weightKg = 40.0, reps = 10)),
                ),
            ),
        )
        f.wkRepo.saveFullSession(completedSession)
        f.wkRepo.saveFullSession(activeSession)

        assertFalse(f.controller.adjustSetReps("set-old", 5))
        assertEquals(10, f.wkRepo.getSetById("set-old")!!.reps)

        assertFalse(f.controller.adjustSetWeight("set-active", Double.NaN))
        assertFalse(f.controller.adjustSetWeight("set-active", Double.POSITIVE_INFINITY))
        assertEquals(40.0, f.wkRepo.getSetById("set-active")!!.weightKg!!, 0.01)

        assertTrue(f.controller.adjustSetWeight("set-active", 99_999.0))
        assertEquals(540.0, f.wkRepo.getSetById("set-active")!!.weightKg!!, 0.01)

        assertTrue(f.controller.adjustSetReps("set-active", 5_000))
        assertEquals(110, f.wkRepo.getSetById("set-active")!!.reps)

        assertTrue(f.controller.startManualRest())
        assertTrue(f.controller.adjustRest(99_999))
        assertEquals(660, f.setRepo.getRestTimerState().totalDurationSeconds)
    }
}
