package com.forge.workout.service

import android.content.Context
import com.forge.workout.R
import com.forge.workout.data.preferences.SettingsRepository
import com.forge.workout.data.repository.WorkoutRepository
import com.forge.workout.domain.model.AppLanguage
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.domain.workout.ActiveWorkoutFocusStore
import com.forge.workout.domain.workout.LockScreenWorkoutNotificationFormatter
import com.forge.workout.domain.workout.RestTimerController
import com.forge.workout.domain.workout.WorkoutEngine
import com.forge.workout.ui.i18n.ForgeLocale
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.round

/**
 * Single Mutex-serialized entry point for active workout and rest-timer mutations coming from
 * external control surfaces (lock-screen notification, home-screen widget, and Wear OS watch).
 */
class ActiveWorkoutActionController(
    private val workoutRepository: WorkoutRepository,
    private val workoutEngine: WorkoutEngine,
    private val settingsRepository: SettingsRepository,
    private val activeWorkoutFocusStore: ActiveWorkoutFocusStore,
    private val restTimerController: RestTimerController,
    private val playTapHaptic: (vibrationEnabled: Boolean) -> Unit,
    private val cancelAlertNotification: () -> Unit,
    private val localizedRestLabel: (language: AppLanguage, isTimedBlock: Boolean, position: Int) -> String,
    private val localizedManualRestLabels: (language: AppLanguage) -> Pair<String, String>,
) {
    private val actionMutex = Mutex()

    constructor(
        context: Context,
        workoutRepository: WorkoutRepository,
        workoutEngine: WorkoutEngine,
        settingsRepository: SettingsRepository,
        activeWorkoutFocusStore: ActiveWorkoutFocusStore,
        restTimerController: RestTimerController,
        alertPlayer: AlertPlayer,
        cancelAlertNotification: () -> Unit = { RestTimerForegroundService.cancelAlertNotification(context) },
    ) : this(
        workoutRepository = workoutRepository,
        workoutEngine = workoutEngine,
        settingsRepository = settingsRepository,
        activeWorkoutFocusStore = activeWorkoutFocusStore,
        restTimerController = restTimerController,
        playTapHaptic = { enabled -> alertPlayer.playTapHaptic(enabled) },
        cancelAlertNotification = cancelAlertNotification,
        localizedRestLabel = { lang, isTimedBlock, pos ->
            val lctx = ForgeLocale.localizedContext(context, lang)
            if (isTimedBlock) {
                lctx.getString(R.string.workout_block_pill_desc, pos + 1)
            } else {
                lctx.getString(R.string.workout_set_completed_label, pos + 1)
            }
        },
        localizedManualRestLabels = { lang ->
            val lctx = ForgeLocale.localizedContext(context, lang)
            lctx.getString(R.string.common_rest) to lctx.getString(R.string.workout_manual_timer_label)
        },
    )

    suspend fun completeSet(
        setId: String? = null,
        playPhoneHaptic: Boolean = false,
    ): Boolean = actionMutex.withLock {
        val active = workoutRepository.getActiveSession() ?: return@withLock false
        val resolvedEntryIndex: Int
        val targetSet = if (setId != null) {
            val foundEntryIdx = active.entries.indexOfFirst { entry ->
                entry.sets.any { it.id == setId }
            }
            if (foundEntryIdx < 0) return@withLock false
            val matchedSet = active.entries[foundEntryIdx].sets.firstOrNull { it.id == setId }
                ?: return@withLock false
            if (matchedSet.isCompleted) return@withLock false
            resolvedEntryIndex = foundEntryIdx
            matchedSet
        } else {
            val curIdx = activeWorkoutFocusStore.syncForSession(active)
            val entryWithSets = active.entries.getOrNull(curIdx) ?: return@withLock false
            val nextSet = entryWithSets.sets.firstOrNull { !it.isCompleted } ?: return@withLock false
            resolvedEntryIndex = curIdx
            nextSet
        }

        val entryWithSets = active.entries.getOrNull(resolvedEntryIndex) ?: return@withLock false
        val hadActiveRest = settingsRepository.getRestTimerState().isActive
        val outcome = workoutEngine.toggleSetCompletion(
            sessionId = active.session.id,
            entryId = entryWithSets.entry.id,
            setId = targetSet.id,
            forceCompleteOnly = true,
        ) ?: return@withLock false

        val settings = settingsRepository.getSettings()
        if (playPhoneHaptic) {
            playTapHaptic(settings.vibrationEnabled)
        }
        if (outcome.updatedSet.isCompleted) {
            val nextIdx = LockScreenWorkoutNotificationFormatter.resolveNextEntryAfterSetCompletion(
                entries = active.entries,
                currentIndex = resolvedEntryIndex,
                completedEntryId = entryWithSets.entry.id,
                completedSetId = targetSet.id,
                supersetNextEntryIndex = outcome.nextEntryIndex,
            )
            activeWorkoutFocusStore.setIndex(nextIdx, active.entries.size)
        }

        cancelAlertNotification()
        val restSec = outcome.startRestSeconds
        if (restSec != null && restSec > 0) {
            val completedLabel = localizedRestLabel(
                settings.language,
                entryWithSets.entry.effectiveKind.isTimedBlock,
                targetSet.position,
            )
            restTimerController.start(
                durationSeconds = restSec,
                exerciseName = entryWithSets.entry.exerciseNameSnapshot,
                setLabel = completedLabel,
            )
        } else if (hadActiveRest) {
            restTimerController.skip()
        }
        true
    }

    suspend fun stepExercise(delta: Int): Boolean = actionMutex.withLock {
        val active = workoutRepository.getActiveSession() ?: return@withLock false
        activeWorkoutFocusStore.syncForSession(active)
        activeWorkoutFocusStore.step(delta, active.entries.size)
        true
    }

    suspend fun selectExercise(index: Int): Boolean = actionMutex.withLock {
        val active = workoutRepository.getActiveSession() ?: return@withLock false
        activeWorkoutFocusStore.syncForSession(active)
        activeWorkoutFocusStore.setIndex(index, active.entries.size)
        true
    }

    suspend fun startManualRest(): Boolean = actionMutex.withLock {
        val active = workoutRepository.getActiveSession()
        val settings = settingsRepository.getSettings()
        val curIdx = activeWorkoutFocusStore.syncForSession(active)
        val entryWithSets = active?.entries?.getOrNull(curIdx)
        val durationSec = (entryWithSets?.entry?.defaultRestSecondsSnapshot ?: settings.defaultRestSeconds)
            .takeIf { it > 0 } ?: 60
        val (restFallbackTitle, manualLabel) = localizedManualRestLabels(settings.language)
        restTimerController.start(
            durationSeconds = durationSec,
            exerciseName = entryWithSets?.entry?.exerciseNameSnapshot ?: restFallbackTitle,
            setLabel = manualLabel,
        )
        true
    }

    suspend fun activeSessionId(): String? = actionMutex.withLock {
        workoutRepository.getActiveSession()?.session?.id
    }

    suspend fun adjustRest(deltaSeconds: Int = 15): Boolean = actionMutex.withLock {
        val safeDelta = deltaSeconds.coerceIn(-MAX_REST_DELTA_SECONDS, MAX_REST_DELTA_SECONDS)
        restTimerController.adjustBy(safeDelta)
        cancelAlertNotification()
        true
    }

    suspend fun pauseRest(): Boolean = actionMutex.withLock {
        restTimerController.pause()
        true
    }

    suspend fun resumeRest(): Boolean = actionMutex.withLock {
        restTimerController.resume()
        true
    }

    suspend fun skipRest(): Boolean = actionMutex.withLock {
        cancelAlertNotification()
        restTimerController.skip()
        true
    }

    suspend fun adjustSetWeight(setId: String, deltaDisplay: Double): Boolean = actionMutex.withLock {
        if (!deltaDisplay.isFinite()) return@withLock false
        val active = workoutRepository.getActiveSession() ?: return@withLock false
        val entryWithSets = active.entries.firstOrNull { e -> e.sets.any { it.id == setId } } ?: return@withLock false
        val fresh = workoutRepository.getSetById(setId) ?: return@withLock false
        val settings = settingsRepository.getSettings()
        val unit = settings.weightUnit
        val baseKg = fresh.weightKg ?: fresh.targetWeightKg ?: 0.0
        val currentDisplay = UnitConverter.kgToDisplay(baseKg, unit)
        val safeDelta = deltaDisplay.coerceIn(-MAX_WEIGHT_DELTA_DISPLAY, MAX_WEIGHT_DELTA_DISPLAY)
        val rawNext = currentDisplay + safeDelta
        val allowNegative = entryWithSets.entry.effectiveKind.usesBodyweight
        val clampedDisplay = if (allowNegative) {
            rawNext.coerceIn(-MAX_WEIGHT_DELTA_DISPLAY, MAX_WEIGHT_DISPLAY)
        } else {
            rawNext.coerceIn(0.0, MAX_WEIGHT_DISPLAY)
        }
        val roundedDisplay = round(clampedDisplay * 10.0) / 10.0
        val nextKg = UnitConverter.displayToKg(roundedDisplay, unit)
        workoutEngine.updateSet(fresh.copy(weightKg = nextKg))
        true
    }

    suspend fun adjustSetReps(setId: String, deltaInt: Int): Boolean = actionMutex.withLock {
        val active = workoutRepository.getActiveSession() ?: return@withLock false
        if (active.entries.none { e -> e.sets.any { it.id == setId } }) return@withLock false
        val fresh = workoutRepository.getSetById(setId) ?: return@withLock false
        val current = fresh.reps ?: fresh.targetReps ?: 0
        val safeDelta = deltaInt.coerceIn(-MAX_REPS_DELTA, MAX_REPS_DELTA)
        val next = (current + safeDelta).coerceIn(0, MAX_REPS)
        workoutEngine.updateSet(fresh.copy(reps = next))
        true
    }

    companion object {
        private const val MAX_REST_DELTA_SECONDS = 600
        private const val MAX_WEIGHT_DELTA_DISPLAY = 500.0
        private const val MAX_WEIGHT_DISPLAY = 5_000.0
        private const val MAX_REPS_DELTA = 100
        private const val MAX_REPS = 10_000
    }
}
