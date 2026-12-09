package com.forge.workout.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.Side
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.stats.DayActivity
import com.forge.workout.domain.stats.StatsEngine
import com.forge.workout.domain.util.UnitConverter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID
import com.forge.workout.R

data class HistorySessionCardUi(
    val details: WorkoutSessionWithDetails,
    val volumeKg: Double,
    val prCount: Int,
)

data class RoutineFilterOption(
    val id: String?, // null = All, "__free__" = Free Workouts, else routineId
    val label: String,
)

data class HistoryUiState(
    val isLoading: Boolean = true,
    val searchQuery: String = "",
    val selectedRoutineFilter: String? = null,
    val filterMonth: YearMonth? = null,
    val selectedDay: LocalDate? = null,
    val displayedMonth: YearMonth = YearMonth.now(),
    val dayActivity: Map<LocalDate, DayActivity> = emptyMap(),
    val routineFilterOptions: List<RoutineFilterOption> = emptyList(),
    val items: List<HistorySessionCardUi> = emptyList(),
    val totalHistoryCount: Int = 0,
    val settings: AppSettings = AppSettings(),
)

class HistoryViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val routineFilter = MutableStateFlow<String?>(null)
    private val filterByMonth = MutableStateFlow<YearMonth?>(null)
    private val selectedDay = MutableStateFlow<LocalDate?>(null)
    private val displayedMonth = MutableStateFlow(YearMonth.now())

    private data class HistoryFilters(
        val query: String,
        val routineId: String?,
        val monthFilter: YearMonth?,
        val day: LocalDate?,
        val calMonth: YearMonth,
    )

    private val filterFlow = combine(
        searchQuery,
        routineFilter,
        filterByMonth,
        selectedDay,
        displayedMonth,
    ) { q, r, mf, d, cm ->
        HistoryFilters(q, r, mf, d, cm)
    }

    val uiState: StateFlow<HistoryUiState> = combine(
        container.workoutRepository.observeCompletedSessions(),
        container.exerciseRepository.observeAll(),
        container.settingsRepository.settingsFlow,
        container.metricsRepository.observeBodyweight(),
        filterFlow,
    ) { sessions, exercises, settings, bwList, filters ->
        val exById = exercises.associateBy { it.id }
        val latestBw = bwList.firstOrNull()?.weightKg
        val zone = ZoneId.systemDefault()

        val lctx = container.localizedContext(settings.language)
        val routineOptions = buildList {
            add(RoutineFilterOption(null, ""))
            if (sessions.any { it.session.routineId == null }) {
                add(RoutineFilterOption(FREE_FILTER_ID, ""))
            }
            sessions
                .filter { it.session.routineId != null }
                .distinctBy { it.session.routineId }
                .map { s ->
                    RoutineFilterOption(
                        id = s.session.routineId,
                        label = s.session.routineNameSnapshot,
                    )
                }
                .sortedBy { it.label.lowercase() }
                .forEach { add(it) }
        }

        val activity = StatsEngine.groupSessionsByDay(
            sessions = sessions,
            exercisesById = exById,
            settings = settings,
            latestBodyweightKg = latestBw,
            zoneId = zone,
        )

        val freeSearchAlias = "${lctx.getString(R.string.common_free_workout)} Free Workout"
        val filtered = sessions.filter { s ->
            val routineOk = when (filters.routineId) {
                null -> true
                FREE_FILTER_ID -> s.session.routineId == null
                else -> s.session.routineId == filters.routineId
            }

            val q = filters.query.trim()
            val queryOk = if (q.isEmpty()) {
                true
            } else {
                val rName = s.session.routineNameSnapshot.ifBlank { freeSearchAlias }
                UnitConverter.matchesSearch(rName, q) ||
                    UnitConverter.matchesSearch(s.session.notes, q) ||
                    s.entries.any { UnitConverter.matchesSearch(it.entry.exerciseNameSnapshot, q) }
            }

            val date = Instant.ofEpochMilli(s.session.startedAt).atZone(zone).toLocalDate()
            val timeOk = when {
                q.isNotEmpty() -> true // search looks across all history
                filters.day != null -> date == filters.day
                filters.monthFilter != null -> YearMonth.from(date) == filters.monthFilter
                else -> true
            }

            routineOk && queryOk && timeOk
        }

        val cards = filtered.map { s ->
            val vol = StatsEngine.volumeOfSession(s) { entry ->
                StatsEngine.normalizationForEntry(entry, exById, settings, latestBw)
            }
            val prs = StatsEngine.prCountInSession(
                target = s,
                allCompletedSessions = sessions,
                exercisesById = exById,
                settings = settings,
                latestBodyweightKg = latestBw,
            )
            HistorySessionCardUi(details = s, volumeKg = vol, prCount = prs)
        }

        HistoryUiState(
            isLoading = false,
            searchQuery = filters.query,
            selectedRoutineFilter = filters.routineId,
            filterMonth = filters.monthFilter,
            selectedDay = filters.day,
            displayedMonth = filters.calMonth,
            dayActivity = activity,
            routineFilterOptions = routineOptions,
            items = cards,
            totalHistoryCount = sessions.size,
            settings = settings,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HistoryUiState())

    fun setSearchQuery(q: String) {
        searchQuery.value = q
    }

    fun selectRoutineFilter(id: String?) {
        routineFilter.value = id
    }

    fun selectDay(day: LocalDate?) {
        selectedDay.value = if (selectedDay.value == day) null else day
    }

    fun shiftMonth(deltaMonths: Long) {
        displayedMonth.value = displayedMonth.value.plusMonths(deltaMonths)
    }

    fun toggleMonthFilter(active: Boolean) {
        filterByMonth.value = if (active) displayedMonth.value else null
        if (!active) selectedDay.value = null
    }

    fun clearFilters() {
        searchQuery.value = ""
        routineFilter.value = null
        filterByMonth.value = null
        selectedDay.value = null
    }

    companion object {
        const val FREE_FILTER_ID = "__free__"

        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return HistoryViewModel(container) as T
                }
            }
    }
}

data class SessionDetailUiState(
    val isLoading: Boolean = true,
    val details: WorkoutSessionWithDetails? = null,
    val allCompletedSessions: List<WorkoutSessionWithDetails> = emptyList(),
    val exercisesById: Map<String, Exercise> = emptyMap(),
    val allExercises: List<Exercise> = emptyList(),
    val totalVolumeKg: Double = 0.0,
    val prCount: Int = 0,
    val prSetIds: Set<String> = emptySet(),
    val hasActiveWorkout: Boolean = false,
    val latestBodyweightKg: Double? = null,
    val settings: AppSettings = AppSettings(),
)

class SessionDetailViewModel(
    private val sessionId: String,
    private val container: AppContainer,
) : ViewModel() {

    val uiState: StateFlow<SessionDetailUiState> = combine(
        container.workoutRepository.observeSessionById(sessionId),
        container.workoutRepository.observeCompletedSessions(),
        container.workoutRepository.observeActiveSession(),
        container.exerciseRepository.observeAll(),
        container.settingsRepository.settingsFlow,
        container.metricsRepository.observeBodyweight(),
    ) { arr ->
        val details = arr[0] as WorkoutSessionWithDetails?
        @Suppress("UNCHECKED_CAST")
        val allSessions = arr[1] as List<WorkoutSessionWithDetails>
        val active = arr[2] as WorkoutSessionWithDetails?
        @Suppress("UNCHECKED_CAST")
        val exercises = arr[3] as List<Exercise>
        val settings = arr[4] as AppSettings
        @Suppress("UNCHECKED_CAST")
        val bwList = arr[5] as List<com.forge.workout.domain.model.BodyweightEntry>

        if (details == null) {
            return@combine SessionDetailUiState(isLoading = false, details = null, settings = settings)
        }
        val exById = exercises.associateBy { it.id }
        val latestBw = bwList.firstOrNull()?.weightKg
        val vol = StatsEngine.volumeOfSession(details) { entry ->
            StatsEngine.normalizationForEntry(entry, exById, settings, latestBw)
        }
        val prs = StatsEngine.prCountInSession(
            target = details,
            allCompletedSessions = allSessions,
            exercisesById = exById,
            settings = settings,
            latestBodyweightKg = latestBw,
        )
        val prSetIds = StatsEngine.prSetIdsForSession(
            target = details,
            allCompletedSessions = allSessions,
            exercisesById = exById,
            settings = settings,
            latestBodyweightKg = latestBw,
        )

        SessionDetailUiState(
            isLoading = false,
            details = details,
            allCompletedSessions = allSessions,
            exercisesById = exById,
            allExercises = exercises.filterNot { it.isArchived },
            totalVolumeKg = vol,
            prCount = prs,
            prSetIds = prSetIds,
            hasActiveWorkout = active != null,
            latestBodyweightKg = latestBw,
            settings = settings,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SessionDetailUiState())

    fun updateSet(updated: LoggedSet) {
        viewModelScope.launch {
            container.workoutEngine.updateSet(updated)
        }
    }

    fun addSet(entryId: String) {
        viewModelScope.launch {
            val details = uiState.value.details ?: return@launch
            val entryWithSets = details.entries.firstOrNull { it.entry.id == entryId } ?: return@launch
            val kind = entryWithSets.entry.exerciseKindSnapshot
            val lastSet = entryWithSets.sets.lastOrNull()
            val completedTs = details.session.endedAt ?: details.session.startedAt
            val newSet = LoggedSet(
                id = UUID.randomUUID().toString(),
                sessionEntryId = entryId,
                position = entryWithSets.sets.size,
                setType = lastSet?.setType ?: SetType.WORKING,
                side = lastSet?.side ?: if (entryWithSets.entry.unilateralSnapshot) Side.LEFT else Side.BOTH,
                weightKg = lastSet?.weightKg,
                reps = if (kind.requiresReps) (lastSet?.reps ?: 8) else null,
                timeSeconds = if (kind.requiresTime) (lastSet?.timeSeconds ?: 30) else null,
                distanceMeters = if (kind.requiresDistance) (lastSet?.distanceMeters ?: 100.0) else null,
                rpe = lastSet?.rpe,
                rir = lastSet?.rir,
                completedAt = completedTs,
            )
            container.workoutRepository.upsertSet(newSet)
        }
    }

    fun addExercises(exercises: List<Exercise>) {
        if (exercises.isEmpty()) return
        viewModelScope.launch {
            val details = container.workoutRepository.getSessionById(sessionId) ?: return@launch
            val completedTs = details.session.endedAt ?: details.session.startedAt
            var nextPos = details.entries.size
            val entriesToInsert = mutableListOf<SessionEntry>()
            val setsToInsert = mutableListOf<LoggedSet>()
            for (exercise in exercises) {
                val entryId = UUID.randomUUID().toString()
                entriesToInsert += SessionEntry(
                    id = entryId,
                    sessionId = details.session.id,
                    exerciseId = exercise.id,
                    position = nextPos++,
                    exerciseNameSnapshot = exercise.name,
                    exerciseKindSnapshot = exercise.kind,
                    unilateralSnapshot = exercise.unilateral,
                    weightCountModeSnapshot = exercise.weightCountMode,
                    weightIncludesBarSnapshot = exercise.weightIncludesBar,
                    barWeightKgSnapshot = exercise.customBarWeightKg,
                    defaultRestSecondsSnapshot = exercise.defaultRestSeconds,
                )
                setsToInsert += LoggedSet(
                    id = UUID.randomUUID().toString(),
                    sessionEntryId = entryId,
                    position = 0,
                    setType = SetType.WORKING,
                    side = if (exercise.unilateral) Side.LEFT else Side.BOTH,
                    weightKg = exercise.defaultWeightKg,
                    reps = if (exercise.kind.requiresReps) exercise.defaultReps else null,
                    timeSeconds = if (exercise.kind.requiresTime) exercise.defaultTimeSeconds else null,
                    distanceMeters = if (exercise.kind.requiresDistance) exercise.defaultDistanceMeters else null,
                    completedAt = completedTs,
                )
            }
            container.workoutRepository.runInTransaction {
                container.workoutRepository.upsertEntries(entriesToInsert)
                container.workoutRepository.upsertSets(setsToInsert)
            }
        }
    }

    fun addExercise(exercise: Exercise) {
        addExercises(listOf(exercise))
    }

    fun removeExercise(entryId: String) {
        viewModelScope.launch {
            val details = uiState.value.details ?: return@launch
            container.workoutRepository.deleteEntry(entryId)
            val reindexed = details.entries
                .filterNot { it.entry.id == entryId }
                .mapIndexed { idx, e -> e.entry.copy(position = idx) }
            if (reindexed.isNotEmpty()) {
                container.workoutRepository.upsertEntries(reindexed)
            }
        }
    }

    fun updateSessionInfo(title: String, startedAt: Long, netDurationMinutes: Int) {
        viewModelScope.launch {
            val details = uiState.value.details ?: return@launch
            val clampedMinutes = netDurationMinutes.coerceAtLeast(1)
            val updated = details.session.copy(
                routineNameSnapshot = title.trim(),
                startedAt = startedAt,
                endedAt = startedAt + clampedMinutes * 60_000L,
                totalPausedMs = 0L,
                pausedAt = null,
                updatedAt = System.currentTimeMillis(),
            )
            container.workoutRepository.updateSession(updated)
        }
    }

    fun deleteSet(entryId: String, setId: String) {
        viewModelScope.launch {
            val details = uiState.value.details ?: return@launch
            val entry = details.entries.firstOrNull { it.entry.id == entryId } ?: return@launch
            val remaining = entry.sets.filterNot { it.id == setId }
                .mapIndexed { idx, s -> s.copy(position = idx) }
            container.workoutRepository.replaceEntryWithSets(entry.entry, remaining)
        }
    }

    fun updateSessionNotes(notes: String) {
        viewModelScope.launch {
            container.workoutEngine.updateSessionNotes(sessionId, notes)
        }
    }

    fun updateEntryNotes(entryId: String, notes: String) {
        viewModelScope.launch {
            container.workoutEngine.updateEntryNotes(sessionId, entryId, notes)
        }
    }

    fun repeatWorkout(replaceActive: Boolean = false, onStarted: () -> Unit) {
        viewModelScope.launch {
            if (replaceActive) {
                container.autoWorkoutRunner.stop(clearRest = false)
                container.restTimerController.skip()
            }
            val created = container.workoutEngine.repeatSession(sessionId, replaceActive = replaceActive)
            if (created != null) {
                onStarted()
            }
        }
    }

    fun saveAsRoutine(routineName: String, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            val saved = container.workoutEngine.saveSessionAsRoutine(
                sessionId = sessionId,
                routineName = routineName,
            )
            onResult(saved?.routine?.name)
        }
    }

    fun deleteSession(onDeleted: () -> Unit) {
        viewModelScope.launch {
            container.workoutRepository.deleteSession(sessionId)
            onDeleted()
        }
    }

    companion object {
        fun factory(sessionId: String, container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SessionDetailViewModel(sessionId, container) as T
                }
            }
    }
}
