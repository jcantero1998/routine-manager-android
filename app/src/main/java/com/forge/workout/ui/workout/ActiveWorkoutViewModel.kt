package com.forge.workout.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.ActiveRestTimerState
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.ModalityConfig
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.Side
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.stats.StatsEngine
import com.forge.workout.domain.util.SpeechScripts
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.domain.workout.LockScreenWorkoutNotificationFormatter
import com.forge.workout.domain.workout.WorkoutModalityRunnerState
import com.forge.workout.domain.workout.WorkoutTabataState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class SetRowUiMeta(
    val previousSet: LoggedSet?,
    val isLivePr: Boolean,
)

data class ActiveWorkoutUiState(
    val isLoading: Boolean = true,
    val sessionDetails: WorkoutSessionWithDetails? = null,
    val currentEntryIndex: Int = 0,
    val restState: ActiveRestTimerState = ActiveRestTimerState(),
    val isRestCollapsed: Boolean = true,
    val settings: AppSettings = AppSettings(),
    val catalogExercises: List<Exercise> = emptyList(),
    val completedSessions: List<WorkoutSessionWithDetails> = emptyList(),
    val isAutomaticRoutine: Boolean = false,
    val isRepeatedSession: Boolean = false,
    val latestBodyweightKg: Double? = null,
    val workoutTabata: WorkoutTabataState = WorkoutTabataState(),
    val modalityRunner: WorkoutModalityRunnerState = WorkoutModalityRunnerState(),
    val nowEpochMs: Long = System.currentTimeMillis(),
) {
    val currentEntry: SessionEntryWithSets?
        get() = sessionDetails?.entries?.getOrNull(currentEntryIndex)
}

class ActiveWorkoutViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val restCollapsedState = MutableStateFlow(true)
    private val tickerMsState = MutableStateFlow(System.currentTimeMillis())

    private val _autoOpenSetIds = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val autoOpenSetIds: SharedFlow<String> = _autoOpenSetIds.asSharedFlow()

    private val _isFinishing = MutableStateFlow(false)
    val isFinishing: StateFlow<Boolean> = _isFinishing.asStateFlow()
    private val mutationMutex = Mutex()
    private var lastRestStartedAt: Long = 0L

    init {
        viewModelScope.launch {
            while (true) {
                tickerMsState.value = System.currentTimeMillis()
                delay(250L)
            }
        }
        viewModelScope.launch {
            combine(
                container.restTimerController.stateFlow,
                container.settingsRepository.settingsFlow,
            ) { rest, settings ->
                rest to settings.autoCloseRest
            }
                .distinctUntilChanged()
                .collectLatest { (rest, autoClose) ->
                    if (rest.isActive && !rest.isPaused && autoClose) {
                        val waitMs = (rest.targetEndsAtEpochMs + 2500L - System.currentTimeMillis())
                            .coerceAtLeast(0L)
                        delay(waitMs)
                        container.restTimerController.skip()
                    }
                }
        }
        viewModelScope.launch {
            container.modalityRunnerController.autoCompletedEvents.collect { event ->
                val active = container.workoutRepository.getActiveSession() ?: return@collect
                if (event.nextEntryIndex != null) {
                    container.activeWorkoutFocusStore.setIndex(event.nextEntryIndex, active.entries.size)
                } else if (event.entryAllDone) {
                    val curIdx = container.activeWorkoutFocusStore.focusedEntryIndex.value
                    val curEntryId = active.entries.getOrNull(curIdx)?.entry?.id
                    if (curEntryId == event.entryId) {
                        val nextPendingIdx = active.entries.indices.firstOrNull { idx ->
                            idx > curIdx && active.entries[idx].sets.any { s -> !s.isCompleted }
                        }
                        if (nextPendingIdx != null) {
                            container.activeWorkoutFocusStore.setIndex(nextPendingIdx, active.entries.size)
                        }
                    }
                }
            }
        }
    }

    private data class LocalUiFlags(
        val entryIndex: Int,
        val restCollapsed: Boolean,
        val tabata: WorkoutTabataState,
        val modalityRunner: WorkoutModalityRunnerState,
        val nowMs: Long,
    )

    private val localFlagsFlow = combine(
        container.activeWorkoutFocusStore.focusedEntryIndex,
        restCollapsedState,
        container.modalityRunnerController.tabataState,
        container.modalityRunnerController.modalityRunnerState,
        tickerMsState,
    ) { idx, collapsed, tabata, modRunner, now ->
        LocalUiFlags(idx, collapsed, tabata, modRunner, now)
    }

    val uiState: StateFlow<ActiveWorkoutUiState> = combine(
        container.workoutRepository.observeActiveSession(),
        container.restTimerController.stateFlow,
        container.settingsRepository.settingsFlow,
        container.exerciseRepository.observeAll(),
        container.workoutRepository.observeCompletedSessions(),
        container.metricsRepository.observeBodyweight(),
        container.routineRepository.observeAllWithExercises(),
        container.settingsRepository.repeatedActiveSessionIdFlow,
        localFlagsFlow,
    ) { arr ->
        val active = arr[0] as WorkoutSessionWithDetails?
        val rest = arr[1] as ActiveRestTimerState
        val settings = arr[2] as AppSettings
        @Suppress("UNCHECKED_CAST")
        val allExercises = arr[3] as List<Exercise>
        @Suppress("UNCHECKED_CAST")
        val history = arr[4] as List<WorkoutSessionWithDetails>
        @Suppress("UNCHECKED_CAST")
        val bwList = arr[5] as List<com.forge.workout.domain.model.BodyweightEntry>
        @Suppress("UNCHECKED_CAST")
        val routines = arr[6] as List<com.forge.workout.domain.model.RoutineWithExercises>
        val repeatedSessionId = arr[7] as String?
        val flags = arr[8] as LocalUiFlags

        val syncedIndex = container.activeWorkoutFocusStore.syncForSession(active)

        if (rest.isActive && rest.startedAtEpochMs != lastRestStartedAt) {
            lastRestStartedAt = rest.startedAtEpochMs
            restCollapsedState.value = true
        }

        val clampedIndex = if (active == null || active.entries.isEmpty()) {
            0
        } else {
            syncedIndex.coerceIn(0, active.entries.lastIndex)
        }
        val isAutomatic = active?.session?.routineId?.let { rId ->
            routines.firstOrNull { it.routine.id == rId }?.routine?.automatic == true
        } ?: false

        ActiveWorkoutUiState(
            isLoading = false,
            sessionDetails = active,
            currentEntryIndex = clampedIndex,
            restState = rest,
            isRestCollapsed = flags.restCollapsed,
            settings = settings,
            catalogExercises = allExercises,
            completedSessions = history,
            isAutomaticRoutine = isAutomatic,
            isRepeatedSession = active != null && repeatedSessionId == active.session.id,
            latestBodyweightKg = bwList.firstOrNull()?.weightKg,
            workoutTabata = flags.tabata,
            modalityRunner = flags.modalityRunner,
            nowEpochMs = flags.nowMs,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ActiveWorkoutUiState())

    /** `null` while loading so the first-run tip never flashes for returning users. */
    val workoutGuideSeen: StateFlow<Boolean?> = container.settingsRepository.workoutGuideSeenFlow
        .map<Boolean, Boolean?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun markWorkoutGuideSeen() {
        viewModelScope.launch { container.settingsRepository.setWorkoutGuideSeen(true) }
    }

    fun selectEntry(index: Int) {
        val count = uiState.value.sessionDetails?.entries?.size ?: return
        if (index in 0 until count) {
            container.activeWorkoutFocusStore.setIndex(index, count)
        }
    }

    fun nextEntry() = selectEntry(uiState.value.currentEntryIndex + 1)
    fun previousEntry() = selectEntry(uiState.value.currentEntryIndex - 1)

    fun setRestCollapsed(collapsed: Boolean) {
        restCollapsedState.value = collapsed
    }

    fun setMetaFor(
        entryWithSets: SessionEntryWithSets,
        set: LoggedSet,
        slotIndex: Int,
    ): SetRowUiMeta {
        val state = uiState.value
        val prev = StatsEngine.lastSetForSlot(
            completedSessions = state.completedSessions,
            exerciseId = entryWithSets.entry.exerciseId,
            slotIndex = slotIndex,
            preferredRoutineId = state.sessionDetails?.session?.routineId,
        )
        val bwActive = StatsEngine.isBodyweightContributionActive(
            kind = entryWithSets.entry.effectiveKind,
            settings = state.settings,
            latestBodyweightKg = state.latestBodyweightKg,
        )
        val exById = state.catalogExercises.associateBy { it.id }
        val norm = StatsEngine.normalizationForEntry(
            entry = entryWithSets,
            exercisesById = exById,
            settings = state.settings,
            latestBodyweightKg = state.latestBodyweightKg,
        )
        val isPr = set.isCompleted && StatsEngine.isPotentialPR(
            candidateSet = set,
            previousCompletedSessions = state.completedSessions,
            exerciseId = entryWithSets.entry.exerciseId,
            kind = entryWithSets.entry.effectiveKind,
            bodyweightContributionActive = bwActive,
            norm = norm,
        )
        return SetRowUiMeta(previousSet = prev, isLivePr = isPr)
    }

    fun toggleSetCompletion(entryWithSets: SessionEntryWithSets, set: LoggedSet) {
        viewModelScope.launch {
            mutationMutex.withLock {
                val active = container.workoutRepository.getActiveSession() ?: return@withLock
                val wasCompleted = set.isCompleted
                val outcome = container.workoutEngine.toggleSetCompletion(
                    sessionId = active.session.id,
                    entryId = entryWithSets.entry.id,
                    setId = set.id,
                ) ?: return@withLock
                val settings = container.settingsRepository.getSettings()
                container.alertPlayer.playTapHaptic(settings.vibrationEnabled)
                if (settings.autoOpenSetDialog && !wasCompleted && outcome.updatedSet.isCompleted) {
                    _autoOpenSetIds.tryEmit(set.id)
                }

                if (!wasCompleted && outcome.updatedSet.isCompleted) {
                    val prevIdx = active.entries.indexOfFirst { it.entry.id == entryWithSets.entry.id }
                    val curIdx = container.activeWorkoutFocusStore.focusedEntryIndex.value
                    val nextIdx = LockScreenWorkoutNotificationFormatter.resolveNextEntryAfterSetCompletion(
                        entries = active.entries,
                        currentIndex = curIdx,
                        completedEntryId = entryWithSets.entry.id,
                        completedSetId = set.id,
                        supersetNextEntryIndex = outcome.nextEntryIndex,
                    )
                    container.activeWorkoutFocusStore.setIndex(nextIdx, active.entries.size)
                    if (outcome.nextEntryIndex != null) {
                        if (entryWithSets.entry.isCircuitStation && settings.autoVoiceCues) {
                            val nextEntry = active.entries.getOrNull(outcome.nextEntryIndex)
                            val modCfg = entryWithSets.entry.resolvedModalityConfig()
                            val es = SpeechScripts.isSpanish(settings.language)
                            val speechLocale = SpeechScripts.targetLocale(settings.language)
                            if (outcome.nextEntryIndex <= prevIdx) {
                                val roundRest = modCfg.resolvedCircuitRoundRest()
                                if (roundRest > 0) {
                                    container.voiceCuePlayer.speak(
                                        SpeechScripts.circuitRoundRest(es, roundRest),
                                        locale = speechLocale,
                                    )
                                }
                            } else if (nextEntry != null) {
                                val transSec = modCfg.resolvedCircuitTransition()
                                if (transSec > 0) {
                                    container.voiceCuePlayer.speak(
                                        SpeechScripts.circuitTransition(es, transSec, nextEntry.entry.exerciseNameSnapshot),
                                        locale = speechLocale,
                                    )
                                }
                            }
                        }
                    }
                }

                val restSec = outcome.startRestSeconds
                if (outcome.cancelActiveRest) {
                    container.restTimerController.skip()
                } else if (restSec != null && restSec > 0) {
                    val lctx = container.localizedContext(settings.language)
                    val completedLabel = if (entryWithSets.entry.effectiveKind.isTimedBlock) {
                        lctx.getString(R.string.workout_block_pill_desc, set.position + 1)
                    } else {
                        lctx.getString(R.string.workout_set_completed_label, set.position + 1)
                    }
                    container.restTimerController.start(
                        durationSeconds = restSec,
                        exerciseName = entryWithSets.entry.exerciseNameSnapshot,
                        setLabel = completedLabel,
                    )
                }
            }
        }
    }

    fun toggleSupersetWithPrevious(entryId: String) {
        viewModelScope.launch {
            mutationMutex.withLock {
                val sessionId = container.workoutRepository.getActiveSession()?.session?.id ?: return@withLock
                container.workoutEngine.toggleSupersetWithPrevious(sessionId, entryId)
            }
        }
    }

    fun clearSetCompletion(setId: String) {
        viewModelScope.launch {
            mutationMutex.withLock {
                container.workoutEngine.clearSetCompletion(setId)
            }
        }
    }

    fun patchSet(setId: String, transform: (LoggedSet) -> LoggedSet) {
        viewModelScope.launch {
            mutationMutex.withLock {
                val fresh = container.workoutRepository.getSetById(setId) ?: return@withLock
                container.workoutEngine.updateSet(transform(fresh))
            }
        }
    }

    fun stepWeight(
        setId: String,
        allowNegative: Boolean,
        direction: Int,
        stepDisplayOverride: Double? = null,
    ) {
        val unit = uiState.value.settings.weightUnit
        val stepDisplay = stepDisplayOverride ?: UnitConverter.weightStepDisplay(unit)
        patchSet(setId) { fresh ->
            val currentDisplay = fresh.weightKg?.let { UnitConverter.kgToDisplay(it, unit) } ?: 0.0
            val rawNext = currentDisplay + direction * stepDisplay
            val clampedDisplay = if (allowNegative) rawNext else rawNext.coerceAtLeast(0.0)
            val roundedDisplay = kotlin.math.round(clampedDisplay * 10.0) / 10.0
            val nextKg = UnitConverter.displayToKg(roundedDisplay, unit)
            fresh.copy(weightKg = nextKg)
        }
    }

    fun stepReps(setId: String, direction: Int) {
        patchSet(setId) { fresh ->
            val current = fresh.reps ?: 0
            val next = (current + direction).coerceAtLeast(0)
            fresh.copy(reps = next)
        }
    }

    fun toggleSplitSides(setId: String, enabled: Boolean) {
        if (enabled) {
            patchSet(setId) { fresh ->
                val seedRightWeight = fresh.rightWeightKg ?: fresh.weightKg
                val seedRightReps = fresh.rightReps ?: fresh.reps ?: fresh.targetReps ?: 0
                fresh.copy(
                    side = Side.BOTH,
                    rightWeightKg = seedRightWeight,
                    rightReps = seedRightReps,
                )
            }
        } else {
            patchSet(setId) { fresh ->
                fresh.copy(rightWeightKg = null, rightReps = null)
            }
        }
    }

    fun stepRightWeight(
        setId: String,
        allowNegative: Boolean,
        direction: Int,
        stepDisplayOverride: Double? = null,
    ) {
        val unit = uiState.value.settings.weightUnit
        val stepDisplay = stepDisplayOverride ?: UnitConverter.weightStepDisplay(unit)
        patchSet(setId) { fresh ->
            val currentDisplay = fresh.resolvedRightWeightKg()?.let { UnitConverter.kgToDisplay(it, unit) } ?: 0.0
            val rawNext = currentDisplay + direction * stepDisplay
            val clampedDisplay = if (allowNegative) rawNext else rawNext.coerceAtLeast(0.0)
            val roundedDisplay = kotlin.math.round(clampedDisplay * 10.0) / 10.0
            val nextKg = UnitConverter.displayToKg(roundedDisplay, unit)
            fresh.copy(rightWeightKg = nextKg)
        }
    }

    fun stepRightReps(setId: String, direction: Int) {
        patchSet(setId) { fresh ->
            val current = fresh.resolvedRightReps() ?: 0
            val next = (current + direction).coerceAtLeast(0)
            fresh.copy(rightReps = next)
        }
    }

    fun stepTime(setId: String, deltaSeconds: Int) {
        patchSet(setId) { fresh ->
            val current = fresh.timeSeconds ?: 0
            val next = (current + deltaSeconds).coerceAtLeast(0)
            fresh.copy(timeSeconds = next)
        }
    }

    fun addSet(entryId: String) {
        viewModelScope.launch {
            mutationMutex.withLock {
                container.workoutEngine.addSet(entryId)
            }
        }
    }

    fun removeSet(entryId: String, setId: String) {
        viewModelScope.launch {
            mutationMutex.withLock {
                container.workoutEngine.removeSet(entryId, setId)
            }
        }
    }

    fun restoreSet(entryId: String, deletedSet: LoggedSet) {
        viewModelScope.launch {
            mutationMutex.withLock {
                container.workoutEngine.restoreSet(entryId, deletedSet)
            }
        }
    }

    fun reorderSet(entryId: String, fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            mutationMutex.withLock {
                container.workoutEngine.reorderSet(entryId, fromIndex, toIndex)
            }
        }
    }

    fun addExercisesToSession(exerciseIds: List<String>) {
        viewModelScope.launch {
            mutationMutex.withLock {
                val sessionId = container.workoutRepository.getActiveSession()?.session?.id ?: return@withLock
                var lastIdx: Int? = null
                for (exId in exerciseIds) {
                    lastIdx = container.workoutEngine.addExerciseToSession(sessionId, exId)
                }
                if (lastIdx != null) {
                    val newCount = container.workoutRepository.getActiveSession()?.entries?.size ?: (lastIdx + 1)
                    container.activeWorkoutFocusStore.setIndex(lastIdx, newCount)
                }
            }
        }
    }

    fun removeEntry(entryId: String) {
        container.modalityRunnerController.resetForEntry(entryId)
        viewModelScope.launch {
            mutationMutex.withLock {
                val active = container.workoutRepository.getActiveSession() ?: return@withLock
                val removedIdx = active.entries.indexOfFirst { it.entry.id == entryId }
                container.workoutEngine.removeEntry(active.session.id, entryId)
                val newSize = (active.entries.size - 1).coerceAtLeast(0)
                val cur = container.activeWorkoutFocusStore.focusedEntryIndex.value
                val nextIdx = when {
                    newSize == 0 -> 0
                    removedIdx in 0 until cur -> (cur - 1).coerceIn(0, newSize - 1)
                    cur >= newSize -> newSize - 1
                    else -> cur
                }
                container.activeWorkoutFocusStore.setIndex(nextIdx, newSize)
            }
        }
    }

    fun reorderEntry(fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            mutationMutex.withLock {
                val active = container.workoutRepository.getActiveSession() ?: return@withLock
                if (fromIndex !in active.entries.indices || toIndex !in active.entries.indices || fromIndex == toIndex) {
                    return@withLock
                }
                container.workoutEngine.reorderEntries(active.session.id, fromIndex, toIndex)
                val cur = container.activeWorkoutFocusStore.focusedEntryIndex.value
                val nextIdx = when {
                    cur == fromIndex -> toIndex
                    fromIndex < cur && toIndex >= cur -> cur - 1
                    fromIndex > cur && toIndex <= cur -> cur + 1
                    else -> cur
                }
                container.activeWorkoutFocusStore.setIndex(nextIdx, active.entries.size)
            }
        }
    }

    fun swapExercise(entryId: String, replacementId: String) {
        viewModelScope.launch {
            mutationMutex.withLock {
                val sessionId = container.workoutRepository.getActiveSession()?.session?.id ?: return@withLock
                val newFocusIndex = container.workoutEngine.swapExerciseInSession(
                    sessionId = sessionId,
                    entryId = entryId,
                    replacementExerciseId = replacementId,
                )
                if (newFocusIndex != null) {
                    val count = container.workoutRepository.getActiveSession()?.entries?.size ?: (newFocusIndex + 1)
                    container.activeWorkoutFocusStore.setIndex(newFocusIndex, count)
                }
            }
        }
    }

    fun updateEntryNotes(entryId: String, notes: String) {
        viewModelScope.launch {
            mutationMutex.withLock {
                val sessionId = container.workoutRepository.getActiveSession()?.session?.id ?: return@withLock
                container.workoutEngine.updateEntryNotes(sessionId, entryId, notes)
            }
        }
    }

    fun updateEntryTabata(entryId: String, workSeconds: Int?, restSeconds: Int?, rounds: Int?) {
        viewModelScope.launch {
            mutationMutex.withLock {
                val sessionId = container.workoutRepository.getActiveSession()?.session?.id ?: return@withLock
                container.workoutEngine.updateEntryTabata(sessionId, entryId, workSeconds, restSeconds, rounds)
            }
            container.modalityRunnerController.syncTabataConfigIfIdle(entryId, workSeconds, restSeconds, rounds)
        }
    }

    fun startWorkoutTabata(
        entry: SessionEntryWithSets,
        targetSetId: String?,
        workSeconds: Int,
        restSeconds: Int,
        rounds: Int,
    ) = container.modalityRunnerController.startWorkoutTabata(entry, targetSetId, workSeconds, restSeconds, rounds)

    fun pauseWorkoutTabata() = container.modalityRunnerController.pauseWorkoutTabata()

    fun resumeWorkoutTabata() = container.modalityRunnerController.resumeWorkoutTabata()

    fun skipWorkoutTabataPhase() = container.modalityRunnerController.skipWorkoutTabataPhase()

    fun resetWorkoutTabata() = container.modalityRunnerController.resetWorkoutTabata()

    fun changeEntryModality(entryId: String, kind: ExerciseKind, config: ModalityConfig?) {
        viewModelScope.launch {
            mutationMutex.withLock {
                val sessionId = container.workoutRepository.getActiveSession()?.session?.id ?: return@withLock
                container.workoutEngine.updateEntryModality(sessionId, entryId, kind, config)
            }
            container.modalityRunnerController.resetForEntry(entryId)
        }
    }

    fun updateEntryModalityConfig(entryId: String, config: ModalityConfig) {
        viewModelScope.launch {
            mutationMutex.withLock {
                val active = container.workoutRepository.getActiveSession() ?: return@withLock
                val entry = active.entries.firstOrNull { it.entry.id == entryId }?.entry ?: return@withLock
                container.workoutEngine.updateEntryModality(active.session.id, entryId, entry.effectiveKind, config)
            }
        }
    }

    fun configureSessionCircuit(
        stationEntryIds: List<String>,
        transitionSeconds: Int,
        roundRestSeconds: Int,
        stationWorkSeconds: Int?,
        rounds: Int? = null,
    ) {
        viewModelScope.launch {
            mutationMutex.withLock {
                val sessionId = container.workoutRepository.getActiveSession()?.session?.id ?: return@withLock
                container.workoutEngine.configureCircuit(
                    sessionId = sessionId,
                    stationEntryIds = stationEntryIds,
                    transitionSeconds = transitionSeconds,
                    roundRestSeconds = roundRestSeconds,
                    stationWorkSeconds = stationWorkSeconds,
                    rounds = rounds,
                )
            }
        }
    }

    fun startEmom(entry: SessionEntryWithSets, targetSetId: String?, config: ModalityConfig) =
        container.modalityRunnerController.startEmom(entry, targetSetId, config)

    fun markEmomIntervalDone() = container.modalityRunnerController.markEmomIntervalDone()

    fun startAmrap(entry: SessionEntryWithSets, targetSetId: String?, config: ModalityConfig) =
        container.modalityRunnerController.startAmrap(entry, targetSetId, config)

    fun incrementAmrapRound() = container.modalityRunnerController.incrementAmrapRound()

    fun decrementAmrapRound() = container.modalityRunnerController.decrementAmrapRound()

    fun finishAmrapEarly() = container.modalityRunnerController.finishAmrapEarly()

    fun startHold(entry: SessionEntryWithSets, targetSetId: String?, config: ModalityConfig) =
        container.modalityRunnerController.startHold(entry, targetSetId, config)

    fun stopHoldAndLog() = container.modalityRunnerController.stopHoldAndLog()

    fun startRestPauseMiniRest(
        entry: SessionEntryWithSets,
        targetSetId: String?,
        activationReps: Int,
        config: ModalityConfig,
    ) = container.modalityRunnerController.startRestPauseMiniRest(entry, targetSetId, activationReps, config)

    fun submitRestPauseMiniSet(reps: Int) = container.modalityRunnerController.submitRestPauseMiniSet(reps)

    fun finishRestPauseNow() = container.modalityRunnerController.finishRestPauseNow()

    fun startTempo(entry: SessionEntryWithSets, targetSetId: String?, config: ModalityConfig) =
        container.modalityRunnerController.startTempo(entry, targetSetId, config)

    fun stopTempoAndLog() = container.modalityRunnerController.stopTempoAndLog()

    fun startCircuitStationClock(entry: SessionEntryWithSets, targetSetId: String?, workSeconds: Int) =
        container.modalityRunnerController.startCircuitStationClock(entry, targetSetId, workSeconds)

    fun pauseModalityRunner() = container.modalityRunnerController.pauseModalityRunner()

    fun resumeModalityRunner() = container.modalityRunnerController.resumeModalityRunner()

    fun resetModalityRunner() = container.modalityRunnerController.resetModalityRunner()

    fun updateSessionNotes(notes: String) {
        viewModelScope.launch {
            mutationMutex.withLock {
                val sessionId = container.workoutRepository.getActiveSession()?.session?.id ?: return@withLock
                container.workoutEngine.updateSessionNotes(sessionId, notes)
            }
        }
    }

    fun togglePauseWorkout() {
        viewModelScope.launch {
            mutationMutex.withLock {
                val session = container.workoutRepository.getActiveSession()?.session ?: return@withLock
                if (session.status == SessionStatus.PAUSED) {
                    container.workoutEngine.resumeWorkout(session.id)
                } else {
                    container.workoutEngine.pauseWorkout(session.id)
                }
            }
        }
    }

    fun startManualRest(entry: SessionEntryWithSets?) {
        viewModelScope.launch {
            val settings = container.settingsRepository.getSettings()
            val sec = entry?.entry?.defaultRestSecondsSnapshot ?: settings.defaultRestSeconds
            if (sec > 0) {
                restCollapsedState.value = false
                val lctx = container.localizedContext(settings.language)
                container.restTimerController.start(
                    durationSeconds = sec,
                    exerciseName = entry?.entry?.exerciseNameSnapshot ?: lctx.getString(R.string.common_rest),
                    setLabel = lctx.getString(R.string.workout_manual_timer_label),
                )
            }
        }
    }

    fun pauseRest() {
        viewModelScope.launch { container.restTimerController.pause() }
    }

    fun resumeRest() {
        viewModelScope.launch { container.restTimerController.resume() }
    }

    fun adjustRest(deltaSeconds: Int) {
        viewModelScope.launch { container.restTimerController.adjustBy(deltaSeconds) }
    }

    fun setRestRemainingSeconds(seconds: Int) {
        viewModelScope.launch { container.restTimerController.setRemainingSeconds(seconds) }
    }

    fun skipRest() {
        viewModelScope.launch { container.restTimerController.skip() }
    }

    fun finishWorkout(onFinished: (String) -> Unit) {
        if (_isFinishing.value) return
        _isFinishing.value = true
        resetWorkoutTabata()
        resetModalityRunner()
        viewModelScope.launch {
            try {
                val finishedId = mutationMutex.withLock {
                    val active = container.workoutRepository.getActiveSession() ?: return@withLock null
                    container.autoWorkoutRunner.stop(clearRest = false)
                    container.restTimerController.skip()
                    container.workoutEngine.finishWorkout(active.session.id)
                    active.session.id
                } ?: return@launch
                withContext(Dispatchers.Main.immediate) {
                    onFinished(finishedId)
                }
            } finally {
                _isFinishing.value = false
            }
        }
    }

    fun discardWorkout(onDiscarded: () -> Unit) {
        if (_isFinishing.value) return
        _isFinishing.value = true
        resetWorkoutTabata()
        resetModalityRunner()
        viewModelScope.launch {
            try {
                mutationMutex.withLock {
                    val active = container.workoutRepository.getActiveSession() ?: return@withLock
                    container.autoWorkoutRunner.stop(clearRest = false)
                    container.restTimerController.skip()
                    container.workoutEngine.discardWorkout(active.session.id)
                }
                withContext(Dispatchers.Main.immediate) {
                    onDiscarded()
                }
            } finally {
                _isFinishing.value = false
            }
        }
    }

    override fun onCleared() {
        // Modality & Tabata runners live in container.modalityRunnerController so minimizing keeps them running.
        super.onCleared()
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ActiveWorkoutViewModel(container) as T
                }
            }
    }
}
