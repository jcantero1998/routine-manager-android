package com.forge.workout

import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.timer.CountdownPhase
import com.forge.workout.domain.timer.StandaloneTimersController
import com.forge.workout.domain.timer.StopwatchPhase
import com.forge.workout.domain.timer.TabataPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StandaloneTimersControllerTest {

    @Test
    fun `stopwatch prep pause resume laps and tick transitions work deterministically`() = runTest {
        var now = 10_000L
        val repo = FakeSettingsRepository(AppSettings(prepCountdownSeconds = 3))
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        val controller = StandaloneTimersController(
            settingsRepo = repo,
            scope = scope,
            nowMs = { now },
        )
        testScheduler.runCurrent()

        controller.startStopwatch()
        assertEquals(StopwatchPhase.PREP, controller.uiState.value.stopwatch.phase)
        assertEquals(3000L, controller.uiState.value.stopwatch.prepRemainingMs)

        // Advance 1s into prep, then pause during prep -> shows PAUSED with prepRemainingMs retained
        now = 11_000L
        controller.pauseStopwatch()
        assertEquals(StopwatchPhase.PAUSED, controller.uiState.value.stopwatch.phase)
        assertEquals(2000L, controller.uiState.value.stopwatch.prepRemainingMs)

        // Resume after 5s paused -> still finishes remaining 2s prep before starting
        now = 16_000L
        controller.resumeStopwatch()
        assertEquals(StopwatchPhase.PREP, controller.uiState.value.stopwatch.phase)
        now = 18_500L
        controller.tick(now)
        assertEquals(StopwatchPhase.RUNNING, controller.uiState.value.stopwatch.phase)

        // Advance 5s and record lap
        now = 23_500L
        controller.tick(now)
        controller.lapStopwatch()
        assertEquals(1, controller.uiState.value.stopwatch.laps.size)
        assertEquals(5000L, controller.uiState.value.stopwatch.laps.single().totalMs)

        controller.stopAll()
        testScheduler.runCurrent()
        scope.cancel()
    }

    @Test
    fun `countdown tabata persist across cold restart and stopAll clears storage`() = runTest {
        var now = 100_000L
        val repo = FakeSettingsRepository(AppSettings(prepCountdownSeconds = 0))
        val dispatcher = StandardTestDispatcher(testScheduler)

        val scope1 = CoroutineScope(SupervisorJob() + dispatcher)
        val c1 = StandaloneTimersController(settingsRepo = repo, scope = scope1, nowMs = { now })
        testScheduler.runCurrent()

        c1.startStopwatch()
        c1.startCountdown()
        c1.startTabata()
        testScheduler.runCurrent()
        assertNotNull(repo.getStandaloneTimersJson())

        // Simulate app process kill after 10 seconds elapsed
        scope1.cancel()
        now += 10_000L

        val scope2 = CoroutineScope(SupervisorJob() + dispatcher)
        val c2 = StandaloneTimersController(settingsRepo = repo, scope = scope2, nowMs = { now })
        testScheduler.runCurrent()

        val restored = c2.uiState.value
        assertEquals(StopwatchPhase.RUNNING, restored.stopwatch.phase)
        assertEquals(10_000L, restored.stopwatch.elapsedMs)
        assertEquals(CountdownPhase.RUNNING, restored.countdown.phase)
        assertTrue(restored.countdown.remainingMs < restored.countdown.totalMs)
        assertTrue(restored.isAnyActiveOrPaused)

        // Verify Tabata finishes phase transition
        c2.skipTabataPhase()
        assertEquals(TabataPhase.REST, c2.uiState.value.tabata.phase)

        // Tick Countdown to completion
        now += 90_000L
        c2.tick(now)
        assertEquals(com.forge.workout.domain.timer.CountdownPhase.FINISHED, c2.uiState.value.countdown.phase)

        // stopAll clears persisted state and resets phases
        c2.stopAll()
        testScheduler.runCurrent()
        assertNull(repo.getStandaloneTimersJson())
        assertFalse(c2.uiState.value.isAnyActiveOrPaused)
        scope2.cancel()
    }
}
