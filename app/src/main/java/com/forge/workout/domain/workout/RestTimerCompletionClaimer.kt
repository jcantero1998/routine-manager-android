package com.forge.workout.domain.workout

import com.forge.workout.data.preferences.SettingsRepository
import com.forge.workout.domain.model.ActiveRestTimerState
import com.forge.workout.domain.model.AppSettings
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.abs

data class ClaimedRestExpiration(
    val state: ActiveRestTimerState,
    val settings: AppSettings,
)

/**
 * Process-wide atomic guard that ensures a given rest timer expiration triggers its completion
 * audio/haptic alert and notification at most once, even when `RestTimerForegroundService`,
 * `AndroidRestServiceBridge`, and `RestTimerAlarmReceiver` race at
 * [ActiveRestTimerState.targetEndsAtEpochMs].
 */
class RestTimerCompletionClaimer(
    private val settingsRepo: SettingsRepository,
) {
    private val mutex = Mutex()
    private var lastClaimedTargetEpochMs: Long? = null

    suspend fun claimIfUnalerted(
        expectedTargetEpochMs: Long? = null,
        toleranceMs: Long = 1000L,
        nowEpochMs: Long = System.currentTimeMillis(),
        earlyAllowanceMs: Long = 0L,
    ): ClaimedRestExpiration? = mutex.withLock {
        val state = settingsRepo.getRestTimerState()
        if (!state.isActive || state.isPaused || state.targetEndsAtEpochMs <= 0L) {
            return@withLock null
        }
        if (expectedTargetEpochMs != null && expectedTargetEpochMs > 0L) {
            if (abs(state.targetEndsAtEpochMs - expectedTargetEpochMs) > toleranceMs) {
                return@withLock null
            }
        }
        if (nowEpochMs < state.targetEndsAtEpochMs - earlyAllowanceMs) {
            return@withLock null
        }
        if (state.lastAlertedTargetEpochMs == state.targetEndsAtEpochMs ||
            lastClaimedTargetEpochMs == state.targetEndsAtEpochMs
        ) {
            return@withLock null
        }

        val settings = settingsRepo.getSettings()
        lastClaimedTargetEpochMs = state.targetEndsAtEpochMs
        if (settings.autoCloseRest) {
            settingsRepo.clearRestTimerState()
        } else {
            settingsRepo.saveRestTimerState(
                state.copy(lastAlertedTargetEpochMs = state.targetEndsAtEpochMs),
            )
        }
        ClaimedRestExpiration(state = state, settings = settings)
    }
}
