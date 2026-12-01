package com.forge.workout.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.mesocycle.ActiveMesoToday
import com.forge.workout.domain.mesocycle.MesocycleProgressionEngine
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.stats.StatsEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

data class WeekDayStatus(
    val isoDay: Int,
    val letter: String,
    val isToday: Boolean,
    val trained: Boolean,
)

data class TodayUiState(
    val isLoading: Boolean = true,
    val todayDate: LocalDate = LocalDate.now(),
    val activeSession: WorkoutSessionWithDetails? = null,
    val scheduledTodayRoutines: List<RoutineWithExercises> = emptyList(),
    val fallbackRoutines: List<RoutineWithExercises> = emptyList(),
    val allActiveRoutines: List<RoutineWithExercises> = emptyList(),
    val suggestedRoutine: RoutineWithExercises? = null,
    val isSuggestedScheduledToday: Boolean = false,
    val isSuggestedDoneToday: Boolean = false,
    val trainedToday: Boolean = false,
    val lastSession: WorkoutSessionWithDetails? = null,
    val lastSessionVolumeKg: Double = 0.0,
    val lastSessionDaysAgo: Int? = null,
    val lastDoneDaysByRoutineId: Map<String, Int> = emptyMap(),
    val weekStatus: List<WeekDayStatus> = emptyList(),
    val weekWorkoutCount: Int = 0,
    val currentStreak: Int = 0,
    val totalRoutinesCount: Int = 0,
    val totalExercisesCount: Int = 0,
    val activeMesoToday: ActiveMesoToday? = null,
    val settings: AppSettings = AppSettings(),
)

class TodayViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val _isStarting = MutableStateFlow(false)
    val isStarting: StateFlow<Boolean> = _isStarting.asStateFlow()

    val uiState: StateFlow<TodayUiState> = combine(
        container.routineRepository.observeAllWithExercises(),
        container.exerciseRepository.observeAll(),
        container.workoutRepository.observeActiveSession(),
        container.workoutRepository.observeCompletedSessions(),
        container.settingsRepository.settingsFlow,
        container.metricsRepository.observeBodyweight(),
        container.mesocycleRepository.observeAll(),
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val routines = arr[0] as List<RoutineWithExercises>
        @Suppress("UNCHECKED_CAST")
        val exercises = arr[1] as List<com.forge.workout.domain.model.Exercise>
        val active = arr[2] as WorkoutSessionWithDetails?
        @Suppress("UNCHECKED_CAST")
        val completed = arr[3] as List<WorkoutSessionWithDetails>
        val settings = arr[4] as AppSettings
        @Suppress("UNCHECKED_CAST")
        val bwList = arr[5] as List<com.forge.workout.domain.model.BodyweightEntry>
        @Suppress("UNCHECKED_CAST")
        val mesocycles = arr[6] as List<Mesocycle>

        val today = LocalDate.now()
        val todayIso = today.dayOfWeek.value
        val activeRoutines = routines.filterNot { it.routine.isArchived }
        val scheduledToday = activeRoutines.filter { todayIso in it.routine.scheduledDays }
        val fallback = if (scheduledToday.isEmpty()) activeRoutines.take(3) else emptyList()

        val exById = exercises.associateBy { it.id }
        val latestBw = bwList.firstOrNull()?.weightKg
        val zone = ZoneId.systemDefault()
        val activityByDay = StatsEngine.groupSessionsByDay(
            sessions = completed,
            exercisesById = exById,
            settings = settings,
            latestBodyweightKg = latestBw,
            zoneId = zone,
        )

        val firstDay = DayOfWeek.of(settings.firstDayOfWeek.coerceIn(1, 7))
        val weekStart = today.with(TemporalAdjusters.previousOrSame(firstDay))
        val weekList = (0 until 7).map { offset ->
            val date = weekStart.plusDays(offset.toLong())
            val iso = date.dayOfWeek.value
            WeekDayStatus(
                isoDay = iso,
                letter = date.dayOfWeek.name.take(1),
                isToday = date == today,
                trained = activityByDay.containsKey(date),
            )
        }
        val weekCount = completed.count { s ->
            val d = Instant.ofEpochMilli(s.session.startedAt).atZone(zone).toLocalDate()
            !d.isBefore(weekStart) && !d.isAfter(today)
        }

        val last = completed.firstOrNull()
        val lastVol = if (last != null) {
            StatsEngine.volumeOfSession(last) { entry ->
                StatsEngine.normalizationForEntry(entry, exById, settings, latestBw)
            }
        } else {
            0.0
        }

        val trainedToday = activityByDay.containsKey(today)
        val trainedTodayRoutineIds = completed
            .filter { Instant.ofEpochMilli(it.session.startedAt).atZone(zone).toLocalDate() == today }
            .mapNotNull { it.session.routineId }
            .toSet()

        val lastDoneDaysByRoutineId = buildMap {
            completed.forEach { s ->
                val rId = s.session.routineId ?: return@forEach
                if (!containsKey(rId)) {
                    val d = Instant.ofEpochMilli(s.session.startedAt).atZone(zone).toLocalDate()
                    put(rId, ChronoUnit.DAYS.between(d, today).toInt().coerceAtLeast(0))
                }
            }
        }
        val lastSessionDaysAgo = last?.let {
            val d = Instant.ofEpochMilli(it.session.startedAt).atZone(zone).toLocalDate()
            ChronoUnit.DAYS.between(d, today).toInt().coerceAtLeast(0)
        }

        val mesoToday = MesocycleProgressionEngine.activeMesoToday(mesocycles, today, zone)
        val mesoRoutine = mesoToday?.routineId?.let { rId ->
            activeRoutines.firstOrNull { it.routine.id == rId }
        }
        val suggestedRoutine: RoutineWithExercises?
        val isSuggestedScheduledToday: Boolean
        when {
            mesoRoutine != null -> {
                suggestedRoutine = mesoRoutine
                isSuggestedScheduledToday = true
            }
            scheduledToday.isNotEmpty() -> {
                suggestedRoutine = scheduledToday.firstOrNull { it.routine.id !in trainedTodayRoutineIds }
                    ?: scheduledToday.first()
                isSuggestedScheduledToday = true
            }
            else -> {
                if (trainedToday) {
                    val doneTodayRoutine = activeRoutines.firstOrNull { it.routine.id in trainedTodayRoutineIds }
                    if (doneTodayRoutine != null) {
                        suggestedRoutine = doneTodayRoutine
                    } else {
                        val lastRoutineId = last?.session?.routineId
                        val lastIdx = activeRoutines.indexOfFirst { it.routine.id == lastRoutineId }
                        suggestedRoutine = if (lastIdx >= 0 && activeRoutines.size > 1) {
                            activeRoutines[(lastIdx + 1) % activeRoutines.size]
                        } else {
                            activeRoutines.firstOrNull()
                        }
                    }
                } else {
                    val lastRoutineId = last?.session?.routineId
                    val lastIdx = activeRoutines.indexOfFirst { it.routine.id == lastRoutineId }
                    suggestedRoutine = if (lastIdx >= 0 && activeRoutines.size > 1) {
                        activeRoutines[(lastIdx + 1) % activeRoutines.size]
                    } else {
                        activeRoutines.firstOrNull()
                    }
                }
                isSuggestedScheduledToday = false
            }
        }
        val isSuggestedDoneToday = suggestedRoutine != null && suggestedRoutine.routine.id in trainedTodayRoutineIds

        TodayUiState(
            isLoading = false,
            todayDate = today,
            activeSession = active,
            scheduledTodayRoutines = scheduledToday,
            fallbackRoutines = fallback,
            allActiveRoutines = activeRoutines,
            suggestedRoutine = suggestedRoutine,
            isSuggestedScheduledToday = isSuggestedScheduledToday,
            isSuggestedDoneToday = isSuggestedDoneToday,
            trainedToday = trainedToday,
            lastSession = last,
            lastSessionVolumeKg = lastVol,
            lastSessionDaysAgo = lastSessionDaysAgo,
            lastDoneDaysByRoutineId = lastDoneDaysByRoutineId,
            weekStatus = weekList,
            weekWorkoutCount = weekCount,
            currentStreak = StatsEngine.currentStreak(activityByDay, today),
            totalRoutinesCount = routines.size,
            totalExercisesCount = exercises.size,
            activeMesoToday = mesoToday,
            settings = settings,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TodayUiState())

    fun startRoutine(routineId: String, onStarted: (withWarmup: Boolean) -> Unit) {
        if (_isStarting.value) return
        _isStarting.value = true
        viewModelScope.launch {
            try {
                val active = container.workoutRepository.getActiveSession()
                if (active != null) {
                    onStarted(false)
                    return@launch
                }
                container.autoWorkoutRunner.stop()
                val mesoToday = uiState.value.activeMesoToday?.takeIf { it.routineId == routineId }
                val created = if (mesoToday != null) {
                    container.workoutEngine.startFromRoutine(
                        routineId = routineId,
                        mesocycleId = mesoToday.mesocycle.id,
                        mesoWeekIndex = mesoToday.weekIndex,
                        mesoDay = mesoToday.dayIndex,
                        weightTransform = { baseKg ->
                            MesocycleProgressionEngine.suggestedWeightKg(
                                mesoToday.mesocycle,
                                mesoToday.weekIndex,
                                baseKg,
                            )
                        },
                    )
                } else {
                    container.workoutEngine.startFromRoutine(routineId)
                }
                if (created != null) {
                    val settings = container.settingsRepository.getSettings()
                    onStarted(settings.warmupScreenEnabled)
                }
            } finally {
                _isStarting.value = false
            }
        }
    }

    fun startFreeWorkout(onStarted: (withWarmup: Boolean) -> Unit) {
        if (_isStarting.value) return
        _isStarting.value = true
        viewModelScope.launch {
            try {
                val activeBefore = container.workoutRepository.getActiveSession()
                if (activeBefore != null) {
                    onStarted(false)
                    return@launch
                }
                container.workoutEngine.startFreeWorkout()
                val settings = container.settingsRepository.getSettings()
                onStarted(settings.warmupScreenEnabled)
            } finally {
                _isStarting.value = false
            }
        }
    }

    fun repeatSession(sessionId: String, onStarted: () -> Unit) {
        viewModelScope.launch {
            val repeated = container.workoutEngine.repeatSession(sessionId)
            if (repeated != null) {
                onStarted()
            }
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return TodayViewModel(container) as T
                }
            }
    }
}
