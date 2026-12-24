package com.forge.workout.service

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.forge.workout.data.preferences.SettingsRepository
import com.forge.workout.data.repository.WorkoutRepository
import com.forge.workout.domain.workout.ActiveWorkoutFocusStore
import com.forge.workout.domain.workout.RestTimerController
import com.forge.workout.widget.ActiveWorkoutWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart

/**
 * Keeps both the persistent lock-screen workout/rest notification and the home-screen widget
 * (`ActiveWorkoutWidgetProvider.updateAll`) synchronized with Room session state, DataStore rest
 * timer state, user settings, and the currently focused exercise index.
 */
class ActiveWorkoutNotificationCoordinator(
    private val context: Context,
    private val workoutRepository: WorkoutRepository,
    private val restTimerController: RestTimerController,
    private val settingsRepository: SettingsRepository,
    private val focusStore: ActiveWorkoutFocusStore,
    private val isAppInForeground: () -> Boolean,
    private val scope: CoroutineScope,
) {
    private val syncTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private var started = false

    fun start() {
        if (started) return
        started = true
        combine(
            workoutRepository.observeActiveSession(),
            restTimerController.stateFlow,
            settingsRepository.settingsFlow,
            focusStore.focusedEntryIndex,
            syncTrigger.onStart { emit(Unit) },
        ) { session, restState, settings, _, _ ->
            focusStore.syncForSession(session)
            val shouldShowWorkout = session != null &&
                settings.showActiveWorkoutNotification &&
                RestTimerForegroundService.hasNotificationPermission(context)
            val hasLiveRest = restState.isActive && (restState.isPaused || !restState.isExpired())
            val shouldShowRestOnly = !shouldShowWorkout && hasLiveRest && settings.showRestCountdownNotification
            shouldShowWorkout to (shouldShowRestOnly to hasLiveRest)
        }.onEach { (shouldShowWorkout, restFlags) ->
            runCatching { ActiveWorkoutWidgetProvider.updateAll(context) }
            val (shouldShowRestOnly, hasLiveRest) = restFlags
            if (shouldShowWorkout || shouldShowRestOnly) {
                val intent = Intent(context, RestTimerForegroundService::class.java).apply {
                    action = RestTimerForegroundService.ACTION_SYNC_WORKOUT
                }
                if (RestTimerForegroundService.isRunning) {
                    runCatching { context.startService(intent) }
                } else if (isAppInForeground() || hasLiveRest) {
                    runCatching {
                        ContextCompat.startForegroundService(context, intent)
                    }.onFailure { err ->
                        Log.w("WorkoutNotifCoord", "startForegroundService failed", err)
                    }
                }
            } else if (RestTimerForegroundService.isRunning) {
                val stopIntent = Intent(context, RestTimerForegroundService::class.java).apply {
                    action = RestTimerForegroundService.ACTION_STOP
                }
                runCatching { context.startService(stopIntent) }.onFailure {
                    RestTimerForegroundService.cancelOngoingNotification(context)
                    runCatching {
                        context.stopService(Intent(context, RestTimerForegroundService::class.java))
                    }
                }
            }
        }.launchIn(scope)
    }

    fun requestSync() {
        syncTrigger.tryEmit(Unit)
    }

    fun onAppEnteredForeground() {
        syncTrigger.tryEmit(Unit)
    }
}
