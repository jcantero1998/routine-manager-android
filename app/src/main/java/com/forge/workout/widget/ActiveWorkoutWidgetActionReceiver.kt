package com.forge.workout.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.forge.workout.ForgeApplication
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Non-exported receiver for interactive home-screen widget button presses so third-party apps
 * cannot spoof workout mutations or trigger activity launches via the exported AppWidgetProvider.
 */
class ActiveWorkoutWidgetActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in ActiveWorkoutWidgetProvider.WIDGET_ACTIONS) return

        val app = context.applicationContext as? ForgeApplication ?: return
        val container = app.container
        val pendingResult = goAsync()

        container.appScope.launch {
            try {
                idlePickerMutex.withLock {
                    handleAction(app, action)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleAction(app: ForgeApplication, action: String) {
        val container = app.container
        val actions = container.activeWorkoutActionController
        val handled = when (action) {
            ActiveWorkoutWidgetProvider.ACTION_IDLE_PREV_ROUTINE -> {
                val ordered = ActiveWorkoutWidgetProvider.loadOrderedActiveRoutines(app)
                if (ordered.isNotEmpty()) {
                    val current = ActiveWorkoutWidgetProvider.getSavedRoutineIndex(app, ordered.size)
                    val next = (current - 1 + ordered.size) % ordered.size
                    ActiveWorkoutWidgetProvider.saveRoutineIndex(app, next)
                }
                true
            }

            ActiveWorkoutWidgetProvider.ACTION_IDLE_NEXT_ROUTINE -> {
                val ordered = ActiveWorkoutWidgetProvider.loadOrderedActiveRoutines(app)
                if (ordered.isNotEmpty()) {
                    val current = ActiveWorkoutWidgetProvider.getSavedRoutineIndex(app, ordered.size)
                    val next = (current + 1) % ordered.size
                    ActiveWorkoutWidgetProvider.saveRoutineIndex(app, next)
                }
                true
            }

            ActiveWorkoutWidgetProvider.ACTION_START_SELECTED_ROUTINE -> {
                val ordered = ActiveWorkoutWidgetProvider.loadOrderedActiveRoutines(app)
                val idx = ActiveWorkoutWidgetProvider.getSavedRoutineIndex(app, ordered.size)
                val chosen = ordered.getOrNull(idx)
                if (chosen != null) {
                    container.workoutEngine.startFromRoutine(chosen.routine.id)
                } else {
                    ActiveWorkoutWidgetProvider.launchApp(app, openRoutines = true)
                }
                true
            }

            ActiveWorkoutWidgetProvider.ACTION_START_FREE_WORKOUT -> {
                container.workoutEngine.startFreeWorkout()
                ActiveWorkoutWidgetProvider.launchApp(app, openWorkout = true)
                true
            }

            ActiveWorkoutWidgetProvider.ACTION_COMPLETE_SET -> actions.completeSet()
            ActiveWorkoutWidgetProvider.ACTION_PREV_EXERCISE -> actions.stepExercise(-1)
            ActiveWorkoutWidgetProvider.ACTION_NEXT_EXERCISE -> actions.stepExercise(1)
            ActiveWorkoutWidgetProvider.ACTION_START_MANUAL_REST -> actions.startManualRest()
            ActiveWorkoutWidgetProvider.ACTION_EXTEND_15 -> actions.adjustRest(15)
            ActiveWorkoutWidgetProvider.ACTION_PAUSE_REST -> actions.pauseRest()
            ActiveWorkoutWidgetProvider.ACTION_RESUME_REST -> actions.resumeRest()
            ActiveWorkoutWidgetProvider.ACTION_SKIP_REST -> actions.skipRest()
            else -> false
        }
        if (handled) {
            ActiveWorkoutWidgetProvider.updateAll(app)
            container.activeWorkoutNotificationCoordinator.requestSync()
            container.wearWorkoutSyncBridge.pushCurrentSnapshotNow()
        }
    }

    private companion object {
        val idlePickerMutex = Mutex()
    }
}
