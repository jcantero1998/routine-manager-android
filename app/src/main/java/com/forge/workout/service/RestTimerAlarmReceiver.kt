package com.forge.workout.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.forge.workout.ForgeApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class RestTimerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REST_ALARM_EXPIRED) return

        val app = context.applicationContext as? ForgeApplication ?: return
        val targetMs = intent.getLongExtra(RestTimerForegroundService.EXTRA_TARGET_ENDS_AT, 0L)
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val claimed = app.container.restTimerCompletionClaimer.claimIfUnalerted(
                    expectedTargetEpochMs = targetMs.takeIf { it > 0L },
                    toleranceMs = 1000L,
                    earlyAllowanceMs = 1500L,
                ) ?: return@launch

                val state = claimed.state
                val settings = claimed.settings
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
