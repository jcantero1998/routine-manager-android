package com.forge.workout.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.forge.workout.ForgeApplication
import com.forge.workout.domain.model.ActiveRestTimerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.abs

class RestTimerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REST_ALARM_EXPIRED) return

        val app = context.applicationContext as? ForgeApplication ?: return
        val targetMs = intent.getLongExtra(RestTimerForegroundService.EXTRA_TARGET_ENDS_AT, 0L)
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repo = app.container.settingsRepository
                val state = repo.getRestTimerState()
                val settings = repo.getSettings()
                val now = System.currentTimeMillis()
                val targetMatches = targetMs == 0L || abs(state.targetEndsAtEpochMs - targetMs) <= 1000L
                val alreadyAlerted = state.lastAlertedTargetEpochMs == state.targetEndsAtEpochMs

                if (state.isActive && !state.isPaused && targetMatches &&
                    now >= state.targetEndsAtEpochMs - 1500L && !alreadyAlerted
                ) {
                    if (settings.autoCloseRest) {
                        repo.saveRestTimerState(ActiveRestTimerState())
                    } else {
                        repo.saveRestTimerState(
                            state.copy(lastAlertedTargetEpochMs = state.targetEndsAtEpochMs),
                        )
                    }
                    app.container.alertPlayer.playRestCompleteAndWait(
                        soundEnabled = settings.soundEnabled,
                        vibrationEnabled = settings.vibrationEnabled,
                    )
                    if (settings.notificationsEnabled) {
                        RestTimerForegroundService.showCompletionNotification(
                            context = context,
                            state = state,
                            language = settings.language,
                        )
                    }
                }
                val keepWorkoutNotif = app.container.workoutRepository.getActiveSession() != null &&
                    settings.showActiveWorkoutNotification &&
                    RestTimerForegroundService.hasNotificationPermission(context)
                if (keepWorkoutNotif) {
                    if (RestTimerForegroundService.isRunning) {
                        runCatching {
                            context.startService(
                                Intent(context, RestTimerForegroundService::class.java).apply {
                                    action = RestTimerForegroundService.ACTION_SYNC_WORKOUT
                                },
                            )
                        }
                    }
                } else {
                    RestTimerForegroundService.cancelOngoingNotification(context)
                    runCatching {
                        context.stopService(Intent(context, RestTimerForegroundService::class.java))
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_REST_ALARM_EXPIRED = "com.forge.workout.action.REST_ALARM_EXPIRED"
    }
}
