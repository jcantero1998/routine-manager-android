package com.forge.workout

import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.workout.RestTimerCompletionClaimer
import com.forge.workout.domain.workout.RestTimerController
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RestTimerTest {

    @Test
    fun `start pause resume adjust overtime and skip lifecycle`() = runTest {
        val settingsRepo = FakeSettingsRepository()
        val bridge = FakeRestServiceBridge()
        val controller = RestTimerController(settingsRepo, bridge)

        // Start 90s rest at t = 1000ms
        val started = controller.start(90, "Bench Press", "Set 1", nowEpochMs = 1000L)!!
        assertTrue(started.isActive)
        assertEquals(91_000L, started.targetEndsAtEpochMs)
        assertEquals(60_000L, started.remainingMs(nowEpochMs = 31_000L))
        assertEquals(1, bridge.starts)

        // Pause at t = 31_000ms (60s left)
        val paused = controller.pause(nowEpochMs = 31_000L)!!
        assertTrue(paused.isPaused)
        assertEquals(60_000L, paused.remainingMs(nowEpochMs = 99_000L))
        assertEquals(1, bridge.pauses)

        // Resume at t = 51_000ms (20s paused) -> ends at 111_000L
        val resumed = controller.resume(nowEpochMs = 51_000L)!!
        assertFalse(resumed.isPaused)
        assertEquals(111_000L, resumed.targetEndsAtEpochMs)
        assertEquals(60_000L, resumed.remainingMs(nowEpochMs = 51_000L))

        // Adjust +15s and -15s
        val plus = controller.adjustBy(15, nowEpochMs = 51_000L)!!
        assertEquals(75_000L, plus.remainingMs(nowEpochMs = 51_000L))
        val minus = controller.adjustBy(-30, nowEpochMs = 51_000L)!!
        assertEquals(45_000L, minus.remainingMs(nowEpochMs = 51_000L))

        // Overtime check at t = 110_000ms (14s past 96_000L target)
        assertTrue(minus.isExpired(nowEpochMs = 110_000L))
        assertEquals(14_000L, minus.overtimeMs(nowEpochMs = 110_000L))

        // Overtime -15s is a safe no-op; overtime +15s restarts countdown at t + 15s and clears lastAlertedTargetEpochMs
        settingsRepo.saveRestTimerState(minus.copy(lastAlertedTargetEpochMs = minus.targetEndsAtEpochMs))
        val overtimeMinus = controller.adjustBy(-15, nowEpochMs = 110_000L)!!
        assertEquals(minus.targetEndsAtEpochMs, overtimeMinus.targetEndsAtEpochMs)
        val overtimePlus = controller.adjustBy(15, nowEpochMs = 110_000L)!!
        assertEquals(125_000L, overtimePlus.targetEndsAtEpochMs)
        assertNull(overtimePlus.lastAlertedTargetEpochMs)

        // Skip clears state
        controller.skip()
        assertFalse(settingsRepo.getRestTimerState().isActive)
        assertEquals(1, bridge.stops)
    }

    @Test
    fun `reattachOnBoot handles missing session autoCloseRest and expired overtime dedup`() = runTest {
        val settingsRepo = FakeSettingsRepository(AppSettings(autoCloseRest = false))
        val bridge = FakeRestServiceBridge()
        val controller = RestTimerController(settingsRepo, bridge)

        // 1. Active timer + no active workout -> skips and stops service
        controller.start(60, "Squat", "Set 1", nowEpochMs = 1000L)
        controller.reattachOnBoot(hasActiveSession = false, nowEpochMs = 5000L)
        assertFalse(settingsRepo.getRestTimerState().isActive)
        assertEquals(1, bridge.stops)

        // 2. Expired while dead with autoCloseRest=false -> stays active for overtime UI and stamps dedup epoch
        val s2 = controller.start(30, "Row", "Set 1", nowEpochMs = 10_000L)!!
        controller.reattachOnBoot(hasActiveSession = true, nowEpochMs = 50_000L)
        val afterOvertimeBoot = settingsRepo.getRestTimerState()
        assertTrue(afterOvertimeBoot.isActive)
        assertEquals(s2.targetEndsAtEpochMs, afterOvertimeBoot.lastAlertedTargetEpochMs)

        // 3. Expired while dead with autoCloseRest=true -> skips immediately
        settingsRepo.updateSettings { it.copy(autoCloseRest = true) }
        controller.reattachOnBoot(hasActiveSession = true, nowEpochMs = 55_000L)
        assertFalse(settingsRepo.getRestTimerState().isActive)

        // 4. Paused timer + active session -> reattaches paused notification
        controller.start(45, "Curl", "Set 2", nowEpochMs = 60_000L)
        controller.pause(nowEpochMs = 65_000L)
        val pausedCallsBefore = bridge.pauses
        controller.reattachOnBoot(hasActiveSession = true, nowEpochMs = 90_000L)
        assertEquals(pausedCallsBefore + 1, bridge.pauses)
    }

    @Test
    fun `setRemainingSeconds updates active and paused timers and refreshServiceState replays bridge`() = runTest {
        val settingsRepo = FakeSettingsRepository()
        val bridge = FakeRestServiceBridge()
        val controller = RestTimerController(settingsRepo, bridge)

        // Running timer -> sets remaining seconds cleanly
        controller.start(90, "Squat", "Set 1", nowEpochMs = 1_000L)
        val updated = controller.setRemainingSeconds(42, nowEpochMs = 10_000L)!!
        assertEquals(42_000L, updated.remainingMs(nowEpochMs = 10_000L))
        assertEquals(42, updated.totalDurationSeconds)

        // Paused timer -> preserves paused state with updated remainingMs
        controller.pause(nowEpochMs = 12_000L)
        val updatedPaused = controller.setRemainingSeconds(120, nowEpochMs = 15_000L)!!
        assertTrue(updatedPaused.isPaused)
        assertEquals(120_000L, updatedPaused.remainingMs(nowEpochMs = 99_000L))
        val pausesBeforeRefresh = bridge.pauses
        controller.refreshServiceState(nowEpochMs = 16_000L)
        assertEquals(pausesBeforeRefresh + 1, bridge.pauses)

        // Resume and refresh -> triggers start update on bridge
        controller.resume(nowEpochMs = 20_000L)
        val startsBeforeRefresh = bridge.starts
        controller.refreshServiceState(nowEpochMs = 25_000L)
        assertEquals(startsBeforeRefresh + 1, bridge.starts)
    }

    @Test
    fun `background vibration defaults to off and only vibrates in background when opted in`() {
        assertFalse(com.forge.workout.domain.model.AppSettings().vibrateInBackground)

        // Foreground: vibrates whenever vibrationEnabled is true
        assertTrue(com.forge.workout.service.AlertPlayer.shouldVibrate(vibrationEnabled = true, isAppInForeground = true, allowBackgroundVibration = false))
        assertFalse(com.forge.workout.service.AlertPlayer.shouldVibrate(vibrationEnabled = false, isAppInForeground = true, allowBackgroundVibration = true))

        // Background: suppressed by default, allowed when user opts in
        assertFalse(com.forge.workout.service.AlertPlayer.shouldVibrate(vibrationEnabled = true, isAppInForeground = false, allowBackgroundVibration = false))
        assertTrue(com.forge.workout.service.AlertPlayer.shouldVibrate(vibrationEnabled = true, isAppInForeground = false, allowBackgroundVibration = true))
    }

    @Test
    fun `completion claimer deduplicates concurrent expiration races and allows new timers`() = runTest {
        val settingsRepo = FakeSettingsRepository(AppSettings(autoCloseRest = false))
        val controller = RestTimerController(settingsRepo, FakeRestServiceBridge())
        val claimer = RestTimerCompletionClaimer(settingsRepo)

        // Start a 30s timer ending at t = 31_000ms
        val started = controller.start(30, "Squat", "Set 1", nowEpochMs = 1_000L)!!

        // Simulate ForegroundService + AlarmReceiver racing at exact expiration
        val results = listOf(
            async {
                claimer.claimIfUnalerted(
                    expectedTargetEpochMs = started.targetEndsAtEpochMs,
                    nowEpochMs = 31_000L,
                    earlyAllowanceMs = 500L,
                )
            },
            async {
                claimer.claimIfUnalerted(
                    expectedTargetEpochMs = started.targetEndsAtEpochMs,
                    nowEpochMs = 31_000L,
                    earlyAllowanceMs = 1500L,
                )
            },
        ).awaitAll()

        assertEquals(1, results.count { it != null })
        assertEquals(started.targetEndsAtEpochMs, settingsRepo.getRestTimerState().lastAlertedTargetEpochMs)

        // Extending during overtime creates a new targetEndsAtEpochMs that can be claimed once
        val extended = controller.adjustBy(15, nowEpochMs = 32_000L)!!
        val secondRace = listOf(
            async { claimer.claimIfUnalerted(expectedTargetEpochMs = extended.targetEndsAtEpochMs, nowEpochMs = 47_000L) },
            async { claimer.claimIfUnalerted(expectedTargetEpochMs = extended.targetEndsAtEpochMs, nowEpochMs = 47_000L) },
        ).awaitAll()
        assertEquals(1, secondRace.count { it != null })

        // With autoCloseRest = true, winner clears state and loser still gets null
        settingsRepo.updateSettings { it.copy(autoCloseRest = true) }
        val autoTimer = controller.start(20, "Row", "Set 2", nowEpochMs = 50_000L)!!
        val thirdRace = listOf(
            async { claimer.claimIfUnalerted(expectedTargetEpochMs = autoTimer.targetEndsAtEpochMs, nowEpochMs = 70_000L) },
            async { claimer.claimIfUnalerted(expectedTargetEpochMs = autoTimer.targetEndsAtEpochMs, nowEpochMs = 70_000L) },
        ).awaitAll()
        assertEquals(1, thirdRace.count { it != null })
        assertFalse(settingsRepo.getRestTimerState().isActive)
    }

    @Test
    fun `final countdown tick seconds defaults to 3`() {
        assertEquals(3, AppSettings().finalCountdownTickSeconds)
    }
}
