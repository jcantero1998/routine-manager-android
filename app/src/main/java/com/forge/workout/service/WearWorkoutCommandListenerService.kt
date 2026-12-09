package com.forge.workout.service

import com.forge.workout.ForgeApplication
import com.forge.workout.R
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.domain.workout.LockScreenWorkoutNotificationFormatter
import com.forge.workout.ui.i18n.ForgeLocale
import com.forge.workout.wear.protocol.WearCommand
import com.forge.workout.wear.protocol.WearProtocolCodec
import com.forge.workout.wear.protocol.WearProtocolPaths
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.round

/**
 * Receives real-time workout commands from the Wear OS companion app and executes them on [WorkoutEngine].
 */
class WearWorkoutCommandListenerService : WearableListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val commandMutex = Mutex()

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path != WearProtocolPaths.WORKOUT_COMMAND_PATH) return
        val cmd = WearProtocolCodec.decodeCommand(messageEvent.data) ?: return

        serviceScope.launch {
            commandMutex.withLock {
                handleCommand(cmd)
            }
        }
    }

    private suspend fun handleCommand(cmd: WearCommand) {
        val app = application as? ForgeApplication ?: return
        val container = app.container

        if (cmd.type == WearCommand.Type.REQUEST_SYNC) {
            container.wearWorkoutSyncBridge.pushCurrentSnapshotNow()
            return
        }

        var mutated = false
        when (cmd.type) {
            WearCommand.Type.COMPLETE_SET -> {
                val active = container.workoutRepository.getActiveSession() ?: return
                val curIdx = container.activeWorkoutFocusStore.syncForSession(active)
                val entryWithSets = active.entries.getOrNull(curIdx) ?: return
                val targetSet = cmd.setId?.let { id -> entryWithSets.sets.firstOrNull { it.id == id && !it.isCompleted } }
                    ?: entryWithSets.sets.firstOrNull { !it.isCompleted }
                    ?: return
                val hadActiveRest = container.settingsRepository.getRestTimerState().isActive
                val outcome = container.workoutEngine.toggleSetCompletion(
                    sessionId = active.session.id,
                    entryId = entryWithSets.entry.id,
                    setId = targetSet.id,
                    forceCompleteOnly = true,
                ) ?: return

                val settings = container.settingsRepository.getSettings()
                if (outcome.updatedSet.isCompleted) {
                    val nextIdx = LockScreenWorkoutNotificationFormatter.resolveNextEntryAfterSetCompletion(
                        entries = active.entries,
                        currentIndex = curIdx,
                        completedEntryId = entryWithSets.entry.id,
                        completedSetId = targetSet.id,
                        supersetNextEntryIndex = outcome.nextEntryIndex,
                    )
                    container.activeWorkoutFocusStore.setIndex(nextIdx, active.entries.size)
                }

                val restSec = outcome.startRestSeconds
                if (restSec != null && restSec > 0) {
                    val lctx = ForgeLocale.localizedContext(this, settings.language)
                    val completedLabel = if (entryWithSets.entry.effectiveKind.isTimedBlock) {
                        lctx.getString(R.string.workout_block_pill_desc, targetSet.position + 1)
                    } else {
                        lctx.getString(R.string.workout_set_completed_label, targetSet.position + 1)
                    }
                    container.restTimerController.start(
                        durationSeconds = restSec,
                        exerciseName = entryWithSets.entry.exerciseNameSnapshot,
                        setLabel = completedLabel,
                    )
                } else if (hadActiveRest) {
                    container.restTimerController.skip()
                }
                mutated = true
            }

            WearCommand.Type.PREV_EXERCISE -> {
                val active = container.workoutRepository.getActiveSession()
                if (active != null) {
                    container.activeWorkoutFocusStore.syncForSession(active)
                    container.activeWorkoutFocusStore.step(-1, active.entries.size)
                    mutated = true
                }
            }

            WearCommand.Type.NEXT_EXERCISE -> {
                val active = container.workoutRepository.getActiveSession()
                if (active != null) {
                    container.activeWorkoutFocusStore.syncForSession(active)
                    container.activeWorkoutFocusStore.step(1, active.entries.size)
                    mutated = true
                }
            }

            WearCommand.Type.SELECT_EXERCISE -> {
                val active = container.workoutRepository.getActiveSession()
                val idx = cmd.entryIndex
                if (active != null && idx != null) {
                    container.activeWorkoutFocusStore.syncForSession(active)
                    container.activeWorkoutFocusStore.setIndex(idx, active.entries.size)
                    mutated = true
                }
            }

            WearCommand.Type.EXTEND_REST_15 -> {
                val delta = if (cmd.deltaInt != 0) cmd.deltaInt else 15
                container.restTimerController.adjustBy(delta)
                mutated = true
            }

            WearCommand.Type.SKIP_REST -> {
                container.restTimerController.skip()
                mutated = true
            }

            WearCommand.Type.PAUSE_REST -> {
                container.restTimerController.pause()
                mutated = true
            }

            WearCommand.Type.RESUME_REST -> {
                container.restTimerController.resume()
                mutated = true
            }

            WearCommand.Type.START_MANUAL_REST -> {
                val active = container.workoutRepository.getActiveSession()
                val settings = container.settingsRepository.getSettings()
                val curIdx = container.activeWorkoutFocusStore.syncForSession(active)
                val entryWithSets = active?.entries?.getOrNull(curIdx)
                val durationSec = (entryWithSets?.entry?.defaultRestSecondsSnapshot ?: settings.defaultRestSeconds)
                    .takeIf { it > 0 } ?: 60
                val lctx = ForgeLocale.localizedContext(this, settings.language)
                container.restTimerController.start(
                    durationSeconds = durationSec,
                    exerciseName = entryWithSets?.entry?.exerciseNameSnapshot ?: lctx.getString(R.string.common_rest),
                    setLabel = lctx.getString(R.string.workout_manual_timer_label),
                )
                mutated = true
            }

            WearCommand.Type.ADJUST_WEIGHT -> {
                val setId = cmd.setId ?: return
                val active = container.workoutRepository.getActiveSession() ?: return
                val entryWithSets = active.entries.firstOrNull { e -> e.sets.any { it.id == setId } } ?: return
                val fresh = container.workoutRepository.getSetById(setId) ?: return
                val settings = container.settingsRepository.getSettings()
                val unit = settings.weightUnit
                val baseKg = fresh.weightKg ?: fresh.targetWeightKg ?: 0.0
                val currentDisplay = UnitConverter.kgToDisplay(baseKg, unit)
                val rawNext = currentDisplay + cmd.deltaDouble
                val allowNegative = entryWithSets.entry.effectiveKind.usesBodyweight
                val clampedDisplay = if (allowNegative) rawNext else rawNext.coerceAtLeast(0.0)
                val roundedDisplay = round(clampedDisplay * 10.0) / 10.0
                val nextKg = UnitConverter.displayToKg(roundedDisplay, unit)
                container.workoutEngine.updateSet(fresh.copy(weightKg = nextKg))
                mutated = true
            }

            WearCommand.Type.ADJUST_REPS -> {
                val setId = cmd.setId ?: return
                val fresh = container.workoutRepository.getSetById(setId) ?: return
                val current = fresh.reps ?: fresh.targetReps ?: 0
                val next = (current + cmd.deltaInt).coerceAtLeast(0)
                container.workoutEngine.updateSet(fresh.copy(reps = next))
                mutated = true
            }

            WearCommand.Type.REQUEST_SYNC -> Unit
        }

        if (mutated) {
            container.activeWorkoutNotificationCoordinator.requestSync()
            container.wearWorkoutSyncBridge.pushCurrentSnapshotNow()
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
