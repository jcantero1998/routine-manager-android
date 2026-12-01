package com.forge.workout.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.ActiveRestTimerState
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.Side
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.stats.StatsEngine
import com.forge.workout.domain.util.UnitConverter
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
    val latestBodyweightKg: Double? = null,
    val nowEpochMs: Long = System.currentTimeMillis(),
) {
    val currentEntry: SessionEntryWithSets?
        get() = sessionDetails?.entries?.getOrNull(currentEntryIndex)
}

class ActiveWorkoutViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val currentEntryIndexState = MutableStateFlow(0)
    private val restCollapsedState = MutableStateFlow(true)
    private val tickerMsState = MutableStateFlow(System.currentTimeMillis())

    private val _autoOpenSetIds = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val autoOpenSetIds: SharedFlow<String> = _autoOpenSetIds.asSharedFlow()

    private val _isFinishing = MutableStateFlow(false)
    val isFinishing: StateFlow<Boolean> = _isFinishing.asStateFlow()
    private val mutationMutex = Mutex()
    private var initializedEntryForSessionId: String? = null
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
    }

    private data class LocalUiFlags(
        val entryIndex: Int,
        val restCollapsed: Boolean,
        val nowMs: Long,
    )

    private val localFlagsFlow = combine(
        currentEntryIndexState,
        restCollapsedState,
        tickerMsState,
    ) { idx, collapsed, now ->
        LocalUiFlags(idx, collapsed, now)
    }

    val uiState: StateFlow<ActiveWorkoutUiState> = combine(
        container.workoutRepository.observeActiveSession(),
        container.restTimerController.stateFlow,
        container.settingsRepository.settingsFlow,
        container.exerciseRepository.observeAll(),
        container.workoutRepository.observeCompletedSessions(),
        container.metricsRepository.observeBodyweight(),
        container.routineRepository.observeAllWithExercises(),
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
        val flags = arr[7] as LocalUiFlags

        if (active != null && initializedEntryForSessionId != active.session.id) {
            initializedEntryForSessionId = active.session.id
            val firstPending = active.entries.indexOfFirst { entry ->
                entry.sets.any { !it.isCompleted }
            }.takeIf { it >= 0 } ?: 0
            currentEntryIndexState.value = firstPending
        }

        if (rest.isActive && rest.startedAtEpochMs != lastRestStartedAt) {
            lastRestStartedAt = rest.startedAtEpochMs
            restCollapsedState.value = true
        }

        val clampedIndex = if (active == null || active.entries.isEmpty()) {
            0
        } else {
            flags.entryIndex.coerceIn(0, active.entries.lastIndex)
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
            latestBodyweightKg = bwList.firstOrNull()?.weightKg,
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
            currentEntryIndexState.value = index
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
        val bwActive = state.settings.showEffectiveWeight &&
            state.settings.includeBodyweightInE1rm &&
            entryWithSets.entry.exerciseKindSnapshot == com.forge.workout.domain.model.ExerciseKind.BODYWEIGHT_REPS &&
            (state.latestBodyweightKg ?: 0.0) > 0.0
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
            kind = entryWithSets.entry.exerciseKindSnapshot,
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
                    if (outcome.nextEntryIndex != null) {
                        currentEntryIndexState.value = outcome.nextEntryIndex
                    } else {
                        val curIdx = currentEntryIndexState.value
                        val entryAllDone = entryWithSets.sets.all { it.id == set.id || it.isCompleted }
                        if (entryAllDone) {
                            val nextPendingIdx = active.entries.indices.firstOrNull { idx ->
                                idx > curIdx && active.entries[idx].sets.any { s -> !s.isCompleted }
                            }
                            if (nextPendingIdx != null) {
                                currentEntryIndexState.value = nextPendingIdx
                            }
                        }
                    }
                }

                val restSec = outcome.startRestSeconds
                if (outcome.cancelActiveRest) {
                    container.restTimerController.skip()
                } else if (restSec != null && restSec > 0) {
                    val lctx = container.localizedContext(settings.language)
                    container.restTimerController.start(
                        durationSeconds = restSec,
                        exerciseName = entryWithSets.entry.exerciseNameSnapshot,
                        setLabel = lctx.getString(R.string.workout_set_completed_label, set.position + 1),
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
                    currentEntryIndexState.value = lastIdx
                }
            }
        }
    }

    fun removeEntry(entryId: String) {
        viewModelScope.launch {
            mutationMutex.withLock {
                val active = container.workoutRepository.getActiveSession() ?: return@withLock
                val removedIdx = active.entries.indexOfFirst { it.entry.id == entryId }
                container.workoutEngine.removeEntry(active.session.id, entryId)
                val newSize = (active.entries.size - 1).coerceAtLeast(0)
                val cur = currentEntryIndexState.value
                currentEntryIndexState.value = when {
                    newSize == 0 -> 0
                    removedIdx in 0 until cur -> (cur - 1).coerceIn(0, newSize - 1)
                    cur >= newSize -> newSize - 1
                    else -> cur
                }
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
                val cur = currentEntryIndexState.value
                currentEntryIndexState.value = when {
                    cur == fromIndex -> toIndex
                    fromIndex < cur && toIndex >= cur -> cur - 1
                    fromIndex > cur && toIndex <= cur -> cur + 1
                    else -> cur
                }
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
                    currentEntryIndexState.value = newFocusIndex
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

    fun skipRest() {
        viewModelScope.launch { container.restTimerController.skip() }
    }

    fun finishWorkout(onFinished: (String) -> Unit) {
        if (_isFinishing.value) return
        _isFinishing.value = true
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
