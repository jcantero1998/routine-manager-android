package com.forge.workout.domain.workout

import com.forge.workout.data.preferences.SettingsRepository
import com.forge.workout.domain.model.ActiveRestTimerState
import kotlinx.coroutines.flow.Flow

interface RestServiceBridge {
    fun onRestStartedOrUpdated(state: ActiveRestTimerState)
    fun onRestPaused(state: ActiveRestTimerState)
    fun onRestStopped()
}

class RestTimerController(
    private val settingsRepo: SettingsRepository,
    private val bridge: RestServiceBridge? = null,
) {
    val stateFlow: Flow<ActiveRestTimerState> = settingsRepo.restTimerStateFlow

    suspend fun start(
        durationSeconds: Int,
        exerciseName: String,
        setLabel: String,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): ActiveRestTimerState? {
        if (durationSeconds <= 0) return null
        val state = ActiveRestTimerState(
            isActive = true,
            startedAtEpochMs = nowEpochMs,
            targetEndsAtEpochMs = nowEpochMs + durationSeconds * 1000L,
            pausedAtEpochMs = null,
            totalDurationSeconds = durationSeconds,
            exerciseName = exerciseName,
            setLabel = setLabel,
            lastAlertedTargetEpochMs = null,
        )
        settingsRepo.saveRestTimerState(state)
        bridge?.onRestStartedOrUpdated(state)
        return state
    }

    suspend fun pause(nowEpochMs: Long = System.currentTimeMillis()): ActiveRestTimerState? {
        val current = settingsRepo.getRestTimerState()
        if (!current.isActive || current.isPaused) return current.takeIf { it.isActive }
        val paused = current.copy(pausedAtEpochMs = nowEpochMs)
        settingsRepo.saveRestTimerState(paused)
        bridge?.onRestPaused(paused)
        return paused
    }

    suspend fun resume(nowEpochMs: Long = System.currentTimeMillis()): ActiveRestTimerState? {
        val current = settingsRepo.getRestTimerState()
        val pausedAt = current.pausedAtEpochMs ?: return current.takeIf { it.isActive }
        val pausedDelta = (nowEpochMs - pausedAt).coerceAtLeast(0L)
        val resumed = current.copy(
            targetEndsAtEpochMs = current.targetEndsAtEpochMs + pausedDelta,
            pausedAtEpochMs = null,
            lastAlertedTargetEpochMs = null,
        )
        settingsRepo.saveRestTimerState(resumed)
        bridge?.onRestStartedOrUpdated(resumed)
        return resumed
    }

    suspend fun adjustBy(
        deltaSeconds: Int,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): ActiveRestTimerState? {
        val current = settingsRepo.getRestTimerState()
        if (!current.isActive || deltaSeconds == 0) return current.takeIf { it.isActive }
        val isOvertime = !current.isPaused && nowEpochMs >= current.targetEndsAtEpochMs
        val updated = if (isOvertime) {
            if (deltaSeconds < 0) return current
            val nextTarget = nowEpochMs + deltaSeconds * 1000L
            current.copy(
                startedAtEpochMs = nowEpochMs,
                targetEndsAtEpochMs = nextTarget,
                totalDurationSeconds = deltaSeconds.coerceAtLeast(1),
                lastAlertedTargetEpochMs = null,
            )
        } else {
            val deltaMs = deltaSeconds * 1000L
            val ref = current.pausedAtEpochMs ?: nowEpochMs
            val nextTarget = maxOf(ref, current.targetEndsAtEpochMs + deltaMs)
            val nextTotal = (current.totalDurationSeconds + deltaSeconds).coerceAtLeast(1)
            current.copy(
                targetEndsAtEpochMs = nextTarget,
                totalDurationSeconds = nextTotal,
                lastAlertedTargetEpochMs = null,
            )
        }
        settingsRepo.saveRestTimerState(updated)
        if (updated.isPaused) {
            bridge?.onRestPaused(updated)
        } else {
            bridge?.onRestStartedOrUpdated(updated)
        }
        return updated
    }

    suspend fun setRemainingSeconds(
        remainingSeconds: Int,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): ActiveRestTimerState? {
        val current = settingsRepo.getRestTimerState()
        if (!current.isActive) return null
        val clamped = remainingSeconds.coerceAtLeast(1)
        val updated = if (current.isPaused) {
            current.copy(
                startedAtEpochMs = nowEpochMs,
                targetEndsAtEpochMs = nowEpochMs + clamped * 1000L,
                pausedAtEpochMs = nowEpochMs,
                totalDurationSeconds = clamped,
                lastAlertedTargetEpochMs = null,
            )
        } else {
            current.copy(
                startedAtEpochMs = nowEpochMs,
                targetEndsAtEpochMs = nowEpochMs + clamped * 1000L,
                pausedAtEpochMs = null,
                totalDurationSeconds = clamped,
                lastAlertedTargetEpochMs = null,
            )
        }
        settingsRepo.saveRestTimerState(updated)
        if (updated.isPaused) {
            bridge?.onRestPaused(updated)
        } else {
            bridge?.onRestStartedOrUpdated(updated)
        }
        return updated
    }

    suspend fun refreshServiceState(nowEpochMs: Long = System.currentTimeMillis()) {
        val current = settingsRepo.getRestTimerState()
        if (!current.isActive) {
            bridge?.onRestStopped()
            return
        }
        if (!current.isPaused && nowEpochMs >= current.targetEndsAtEpochMs) {
            bridge?.onRestStopped()
            return
        }
        if (current.isPaused) {
            bridge?.onRestPaused(current)
        } else {
            bridge?.onRestStartedOrUpdated(current)
        }
    }

    suspend fun skip() {
        settingsRepo.clearRestTimerState()
        bridge?.onRestStopped()
    }

    suspend fun reattachOnBoot(
        hasActiveSession: Boolean,
        nowEpochMs: Long = System.currentTimeMillis(),
    ) {
        val current = settingsRepo.getRestTimerState()
        if (!current.isActive) return
        if (!hasActiveSession) {
            skip()
            return
        }
        val settings = settingsRepo.getSettings()
        if (!current.isPaused && nowEpochMs >= current.targetEndsAtEpochMs) {
            if (settings.autoCloseRest) {
                skip()
            } else if (current.lastAlertedTargetEpochMs == null) {
                // Mark expired timers whose process died before alerting so we don't fire stale alarm later,
                // while keeping the overtime panel visible in ActiveWorkoutScreen.
                settingsRepo.saveRestTimerState(
                    current.copy(lastAlertedTargetEpochMs = current.targetEndsAtEpochMs),
                )
            }
            return
        }
        if (current.isPaused) {
            bridge?.onRestPaused(current)
        } else {
            bridge?.onRestStartedOrUpdated(current)
        }
    }
}
