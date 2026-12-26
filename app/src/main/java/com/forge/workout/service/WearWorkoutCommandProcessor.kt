package com.forge.workout.service

import com.forge.workout.data.preferences.SettingsRepository
import com.forge.workout.data.repository.WorkoutRepository
import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.workout.ActiveWorkoutFocusStore
import com.forge.workout.domain.workout.RestTimerController
import com.forge.workout.domain.workout.WorkoutEngine
import com.forge.workout.wear.protocol.WearCommand
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Container-scoped dispatcher for commands coming from the Wear OS companion app.
 *
 * Hosting execution on the application-scoped [scope] ensures Google Play Services unbinding
 * [WearWorkoutCommandListenerService] cannot cancel in-flight Room writes or snapshot pushes.
 */
class WearWorkoutCommandProcessor(
    private val actionController: ActiveWorkoutActionController,
    private val scope: CoroutineScope,
    private val onRequestSync: suspend () -> Unit,
    private val onMutated: suspend () -> Unit,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {
    private val commandIdLock = Any()
    private val processedCommandIds = LinkedHashSet<String>()

    constructor(
        workoutRepository: WorkoutRepository,
        workoutEngine: WorkoutEngine,
        settingsRepository: SettingsRepository,
        activeWorkoutFocusStore: ActiveWorkoutFocusStore,
        restTimerController: RestTimerController,
        scope: CoroutineScope,
        onRequestSync: suspend () -> Unit,
        onMutated: suspend () -> Unit,
        cancelAlertNotification: () -> Unit,
        localizedRestLabel: (language: AppLanguage, isTimedBlock: Boolean, position: Int) -> String,
        localizedManualRestLabels: (language: AppLanguage) -> Pair<String, String>,
        nowMs: () -> Long = { System.currentTimeMillis() },
    ) : this(
        actionController = ActiveWorkoutActionController(
            workoutRepository = workoutRepository,
            workoutEngine = workoutEngine,
            settingsRepository = settingsRepository,
            activeWorkoutFocusStore = activeWorkoutFocusStore,
            restTimerController = restTimerController,
            playTapHaptic = {},
            cancelAlertNotification = cancelAlertNotification,
            localizedRestLabel = localizedRestLabel,
            localizedManualRestLabels = localizedManualRestLabels,
        ),
        scope = scope,
        onRequestSync = onRequestSync,
        onMutated = onMutated,
        nowMs = nowMs,
    )

    fun enqueue(cmd: WearCommand) {
        scope.launch {
            process(cmd)
        }
    }

    suspend fun process(cmd: WearCommand) {
        if (cmd.type == WearCommand.Type.REQUEST_SYNC) {
            onRequestSync()
            return
        }

        if (cmd.sentAtEpochMs > 0L && abs(nowMs() - cmd.sentAtEpochMs) > MAX_COMMAND_AGE_MS) {
            return
        }

        val cmdSessionId = cmd.sessionId
        if (cmdSessionId != null) {
            val activeSessionId = actionController.activeSessionId()
            if (cmdSessionId != activeSessionId) {
                onRequestSync()
                return
            }
        }

        val cmdId = cmd.commandId
        if (cmdId != null && !recordCommandIdIfNew(cmdId)) {
            return
        }

        val mutated = when (cmd.type) {
            WearCommand.Type.COMPLETE_SET -> actionController.completeSet(setId = cmd.setId)
            WearCommand.Type.PREV_EXERCISE -> actionController.stepExercise(-1)
            WearCommand.Type.NEXT_EXERCISE -> actionController.stepExercise(1)
            WearCommand.Type.SELECT_EXERCISE -> cmd.entryIndex?.let { actionController.selectExercise(it) } ?: false
            WearCommand.Type.EXTEND_REST_15 -> actionController.adjustRest(if (cmd.deltaInt != 0) cmd.deltaInt else 15)
            WearCommand.Type.SKIP_REST -> actionController.skipRest()
            WearCommand.Type.PAUSE_REST -> actionController.pauseRest()
            WearCommand.Type.RESUME_REST -> actionController.resumeRest()
            WearCommand.Type.START_MANUAL_REST -> actionController.startManualRest()
            WearCommand.Type.ADJUST_WEIGHT -> cmd.setId?.let { actionController.adjustSetWeight(it, cmd.deltaDouble) } ?: false
            WearCommand.Type.ADJUST_REPS -> cmd.setId?.let { actionController.adjustSetReps(it, cmd.deltaInt) } ?: false
            WearCommand.Type.REQUEST_SYNC -> false
        }

        if (mutated) {
            onMutated()
        }
    }

    private fun recordCommandIdIfNew(commandId: String): Boolean = synchronized(commandIdLock) {
        if (processedCommandIds.contains(commandId)) {
            return false
        }
        processedCommandIds.add(commandId)
        if (processedCommandIds.size > MAX_DEDUP_IDS) {
            val iterator = processedCommandIds.iterator()
            if (iterator.hasNext()) {
                iterator.next()
                iterator.remove()
            }
        }
        true
    }

    companion object {
        const val MAX_COMMAND_AGE_MS = 60_000L
        private const val MAX_DEDUP_IDS = 64
    }
}
