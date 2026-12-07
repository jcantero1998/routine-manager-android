package com.forge.workout.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.BodyMeasurementEntry
import com.forge.workout.domain.model.BodyweightEntry
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.stats.BestMetric
import com.forge.workout.domain.stats.BestRecord
import com.forge.workout.domain.stats.DayActivity
import com.forge.workout.domain.stats.MonthlySummary
import com.forge.workout.domain.stats.PrAchievement
import com.forge.workout.domain.stats.SeriesPoint
import com.forge.workout.domain.stats.StatsEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID

enum class ProgressRange(val label: String, val days: Long?) {
    ONE_MONTH("1M", 30L),
    THREE_MONTHS("3M", 90L),
    SIX_MONTHS("6M", 180L),
    ALL("All", null),
}

data class TrainedExerciseSummary(
    val exerciseId: String,
    val name: String,
    val kind: ExerciseKind,
    val sessionCount: Int,
    val bestRecord: BestRecord?,
    val bestMetric: BestMetric,
)

data class ProgressUiState(
    val isLoading: Boolean = true,
    val totalWorkouts: Int = 0,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val displayedMonth: YearMonth = YearMonth.now(),
    val monthlySummary: MonthlySummary = MonthlySummary(0, 0, 0.0, 0L),
    val dayActivity: Map<LocalDate, DayActivity> = emptyMap(),
    val sessionsById: Map<String, WorkoutSessionWithDetails> = emptyMap(),
    val muscleFocusLast30d: List<StatsEngine.MuscleFocusSummary> = emptyList(),
    val muscleFocusLast30dGrouped: List<StatsEngine.MuscleFocusSummary> = emptyList(),
    val recentPrs: List<PrAchievement> = emptyList(),
    val trainedExercises: List<TrainedExerciseSummary> = emptyList(),
    val bodyweightEntries: List<BodyweightEntry> = emptyList(),
    val measurementEntries: List<BodyMeasurementEntry> = emptyList(),
    val settings: AppSettings = AppSettings(),
)

class ProgressViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val displayedMonth = MutableStateFlow(YearMonth.now())

    val uiState: StateFlow<ProgressUiState> = combine(
        container.workoutRepository.observeCompletedSessions(),
        container.exerciseRepository.observeAll(),
        container.metricsRepository.observeBodyweight(),
        container.metricsRepository.observeMeasurements(),
        container.settingsRepository.settingsFlow,
        displayedMonth,
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val sessions = arr[0] as List<WorkoutSessionWithDetails>
        @Suppress("UNCHECKED_CAST")
        val exercises = arr[1] as List<Exercise>
        @Suppress("UNCHECKED_CAST")
        val bwList = arr[2] as List<BodyweightEntry>
        @Suppress("UNCHECKED_CAST")
        val measList = arr[3] as List<BodyMeasurementEntry>
        val settings = arr[4] as AppSettings
        val month = arr[5] as YearMonth

        val exById = exercises.associateBy { it.id }
        val latestBw = bwList.firstOrNull()?.weightKg
        val zone = ZoneId.systemDefault()

        val activity = StatsEngine.groupSessionsByDay(sessions, exById, settings, latestBw, zone)
        val monthSum = StatsEngine.monthlySummary(sessions, month, exById, settings, latestBw, zone)
        val prs = StatsEngine.recentPrs(sessions, exById, settings, latestBw, limit = 8)

        // Trained exercises (includes exercises from catalog OR deleted exercises still in history)
        val entrySnapshots = sessions.flatMap { it.entries }
            .groupBy { it.entry.exerciseId }

        val trained = entrySnapshots.map { (exId, entriesForEx) ->
            val catalogEx = exById[exId]
            val firstSnap = entriesForEx.first().entry
            val kind = catalogEx?.kind ?: firstSnap.effectiveKind
            val name = catalogEx?.name ?: firstSnap.exerciseNameSnapshot
            val bwActive = StatsEngine.isBodyweightContributionActive(kind, settings, latestBw)
            val norm = if (catalogEx != null) {
                StatsEngine.normalizationForExercise(catalogEx, settings, latestBw)
            } else {
                StatsEngine.normalizationForEntry(entriesForEx.first(), exById, settings, latestBw)
            }
            val metric = StatsEngine.defaultBestMetric(kind, bwActive)
            val lowerIsBetter = StatsEngine.isLowerBetter(kind, metric, bwActive)
            val best = StatsEngine.bestRecord(
                sessions = sessions,
                exerciseId = exId,
                metric = metric,
                normForEntry = { entry ->
                    StatsEngine.normalizationForEntry(entry, exById, settings, latestBw)
                },
                lowerIsBetter = lowerIsBetter,
            )
            val sessionCount = sessions.count { s -> s.entries.any { it.entry.exerciseId == exId } }
            TrainedExerciseSummary(
                exerciseId = exId,
                name = name,
                kind = kind,
                sessionCount = sessionCount,
                bestRecord = best,
                bestMetric = metric,
            )
        }.sortedByDescending { it.sessionCount }

        ProgressUiState(
            isLoading = false,
            totalWorkouts = sessions.size,
            currentStreak = StatsEngine.currentStreak(activity),
            longestStreak = StatsEngine.longestStreak(activity),
            displayedMonth = month,
            monthlySummary = monthSum,
            dayActivity = activity,
            sessionsById = sessions.associateBy { it.session.id },
            muscleFocusLast30d = StatsEngine.muscleFocusLast30Days(sessions, exById),
            muscleFocusLast30dGrouped = StatsEngine.muscleFocusLast30Days(sessions, exById, groupByParent = true),
            recentPrs = prs,
            trainedExercises = trained,
            bodyweightEntries = bwList,
            measurementEntries = measList,
            settings = settings,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProgressUiState())

    fun shiftMonth(delta: Long) {
        displayedMonth.value = displayedMonth.value.plusMonths(delta)
    }

    fun saveBodyweight(id: String?, takenAt: Long, weightKg: Double, notes: String) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val existing = id?.let { target -> uiState.value.bodyweightEntries.firstOrNull { it.id == target } }
            container.metricsRepository.upsertBodyweight(
                BodyweightEntry(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    takenAt = takenAt,
                    weightKg = weightKg,
                    notes = notes.trim(),
                    createdAt = existing?.createdAt ?: now,
                    updatedAt = now,
                )
            )
        }
    }

    fun deleteBodyweight(id: String) {
        viewModelScope.launch {
            container.metricsRepository.deleteBodyweight(id)
        }
    }

    fun saveMeasurement(entry: BodyMeasurementEntry) {
        viewModelScope.launch {
            container.metricsRepository.upsertMeasurement(entry)
        }
    }

    fun deleteMeasurement(id: String) {
        viewModelScope.launch {
            container.metricsRepository.deleteMeasurement(id)
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ProgressViewModel(container) as T
                }
            }
    }
}

data class ExerciseProgressUiState(
    val isLoading: Boolean = true,
    val exerciseName: String = "",
    val exerciseKind: ExerciseKind = ExerciseKind.WEIGHT_REPS,
    val availableMetrics: List<BestMetric> = listOf(BestMetric.E1RM),
    val selectedMetric: BestMetric = BestMetric.E1RM,
    val selectedRange: ProgressRange = ProgressRange.ALL,
    val bestRecord: BestRecord? = null,
    val allTimeSessionCount: Int = 0,
    val sessionCount: Int = 0,
    val metricSeries: List<SeriesPoint> = emptyList(),
    val prSessionIds: Set<String> = emptySet(),
    val volumeSeries: List<SeriesPoint> = emptyList(),
    val settings: AppSettings = AppSettings(),
)

class ExerciseProgressViewModel(
    private val exerciseId: String,
    private val container: AppContainer,
) : ViewModel() {

    private val chosenMetric = MutableStateFlow<BestMetric?>(null)
    private val chosenRange = MutableStateFlow(ProgressRange.ALL)

    val uiState: StateFlow<ExerciseProgressUiState> = combine(
        container.exerciseRepository.observeAll(),
        container.workoutRepository.observeCompletedSessions(),
        container.settingsRepository.settingsFlow,
        container.metricsRepository.observeBodyweight(),
        chosenMetric,
        chosenRange,
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val exercises = arr[0] as List<Exercise>
        @Suppress("UNCHECKED_CAST")
        val sessions = arr[1] as List<WorkoutSessionWithDetails>
        val settings = arr[2] as AppSettings
        @Suppress("UNCHECKED_CAST")
        val bwList = arr[3] as List<BodyweightEntry>
        val explicitMetric = arr[4] as BestMetric?
        val range = arr[5] as ProgressRange

        val exById = exercises.associateBy { it.id }
        val catalogEx = exById[exerciseId]
        val latestBw = bwList.firstOrNull()?.weightKg

        val firstHistoryEntry = sessions.flatMap { it.entries }
            .firstOrNull { it.entry.exerciseId == exerciseId }

        val kind = catalogEx?.kind ?: firstHistoryEntry?.entry?.effectiveKind ?: ExerciseKind.WEIGHT_REPS
        val name = catalogEx?.name ?: firstHistoryEntry?.entry?.exerciseNameSnapshot.orEmpty()

        val bwActive = StatsEngine.isBodyweightContributionActive(kind, settings, latestBw)

        val available = StatsEngine.availableMetricsFor(kind, bwActive)
        val activeMetric = if (explicitMetric != null && explicitMetric in available) {
            explicitMetric
        } else {
            StatsEngine.defaultBestMetric(kind, bwActive)
        }
        val lowerIsBetter = StatsEngine.isLowerBetter(kind, activeMetric, bwActive)

        val norm = if (catalogEx != null) {
            StatsEngine.normalizationForExercise(catalogEx, settings, latestBw)
        } else if (firstHistoryEntry != null) {
            StatsEngine.normalizationForEntry(firstHistoryEntry, exById, settings, latestBw)
        } else null

        val entryNormProvider: (com.forge.workout.domain.model.SessionEntryWithSets) -> com.forge.workout.domain.stats.WeightNormalization? = { entry ->
            StatsEngine.normalizationForEntry(entry, exById, settings, latestBw)
        }
        val allSeries = StatsEngine.bestPerSessionSeries(
            sessions = sessions,
            exerciseId = exerciseId,
            metric = activeMetric,
            normForEntry = entryNormProvider,
            lowerIsBetter = lowerIsBetter,
        )
        val prIds = StatsEngine.prSessionIdsFromSeries(allSeries, lowerIsBetter = lowerIsBetter)
        val allVolSeries = StatsEngine.volumePerSessionSeries(sessions, exerciseId, normForEntry = entryNormProvider)
        val best = StatsEngine.bestRecord(
            sessions = sessions,
            exerciseId = exerciseId,
            metric = activeMetric,
            normForEntry = entryNormProvider,
            lowerIsBetter = lowerIsBetter,
        )

        val cutoff = range.days?.let { System.currentTimeMillis() - it * 24L * 60 * 60 * 1000L }
        val filteredSeries = if (cutoff == null) allSeries else allSeries.filter { it.date >= cutoff }
        val filteredVolSeries = if (cutoff == null) allVolSeries else allVolSeries.filter { it.date >= cutoff }
        val allTimeCount = sessions.count { s -> s.entries.any { it.entry.exerciseId == exerciseId } }
        val rangeCount = if (cutoff == null) {
            allTimeCount
        } else {
            sessions.count { s -> s.session.startedAt >= cutoff && s.entries.any { it.entry.exerciseId == exerciseId } }
        }

        ExerciseProgressUiState(
            isLoading = false,
            exerciseName = name,
            exerciseKind = kind,
            availableMetrics = available,
            selectedMetric = activeMetric,
            selectedRange = range,
            bestRecord = best,
            allTimeSessionCount = allTimeCount,
            sessionCount = rangeCount,
            metricSeries = filteredSeries,
            prSessionIds = prIds,
            volumeSeries = filteredVolSeries,
            settings = settings,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ExerciseProgressUiState())

    fun selectMetric(metric: BestMetric) {
        chosenMetric.value = metric
    }

    fun selectRange(range: ProgressRange) {
        chosenRange.value = range
    }

    companion object {
        fun factory(exerciseId: String, container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ExerciseProgressViewModel(exerciseId, container) as T
                }
            }
    }
}
