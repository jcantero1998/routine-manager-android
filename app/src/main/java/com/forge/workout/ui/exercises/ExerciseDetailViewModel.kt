package com.forge.workout.ui.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.stats.BestMetric
import com.forge.workout.domain.stats.BestRecord
import com.forge.workout.domain.stats.StatsEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ExerciseDetailUiState(
    val isLoading: Boolean = true,
    val exercise: Exercise? = null,
    val alternatives: List<Exercise> = emptyList(),
    val usedInRoutines: List<Routine> = emptyList(),
    val bestRecord: BestRecord? = null,
    val bestMetric: BestMetric = BestMetric.E1RM,
    val sessionCount: Int = 0,
    val hasHistory: Boolean = false,
    val settings: AppSettings = AppSettings(),
)

class ExerciseDetailViewModel(
    private val exerciseId: String,
    private val container: AppContainer,
) : ViewModel() {

    private val hasHistoryState = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            hasHistoryState.value = container.exerciseRepository.hasWorkoutHistory(exerciseId)
        }
    }

    val uiState: StateFlow<ExerciseDetailUiState> = combine(
        container.exerciseRepository.observeAll(),
        container.routineRepository.observeAllWithExercises(),
        container.workoutRepository.observeCompletedSessions(),
        container.settingsRepository.settingsFlow,
        container.metricsRepository.observeBodyweight(),
        hasHistoryState,
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val allExercises = arr[0] as List<Exercise>
        @Suppress("UNCHECKED_CAST")
        val allRoutines = arr[1] as List<com.forge.workout.domain.model.RoutineWithExercises>
        @Suppress("UNCHECKED_CAST")
        val sessions = arr[2] as List<com.forge.workout.domain.model.WorkoutSessionWithDetails>
        val settings = arr[3] as AppSettings
        @Suppress("UNCHECKED_CAST")
        val bwList = arr[4] as List<com.forge.workout.domain.model.BodyweightEntry>
        val hasHistory = arr[5] as Boolean

        val exercise = allExercises.firstOrNull { it.id == exerciseId }
        if (exercise == null) {
            return@combine ExerciseDetailUiState(isLoading = false, exercise = null, settings = settings)
        }
        val byId = allExercises.associateBy { it.id }
        val alts = exercise.alternativeIds.mapNotNull { byId[it] }
        val usedRoutines = allRoutines.filter { r ->
            r.items.any { it.exercise.id == exerciseId }
        }.map { it.routine }

        val latestBw = bwList.firstOrNull()?.weightKg
        val bwActive = StatsEngine.isBodyweightContributionActive(exercise.kind, settings, latestBw)
        val metric = StatsEngine.defaultBestMetric(exercise.kind, bwActive)
        val lowerIsBetter = StatsEngine.isLowerBetter(exercise.kind, metric, bwActive)
        val norm = StatsEngine.normalizationForExercise(exercise, settings, latestBw)
        val best = StatsEngine.bestRecord(sessions, exerciseId, metric, norm = norm, lowerIsBetter = lowerIsBetter)
        val count = sessions.count { s -> s.entries.any { it.entry.exerciseId == exerciseId } }

        ExerciseDetailUiState(
            isLoading = false,
            exercise = exercise,
            alternatives = alts,
            usedInRoutines = usedRoutines,
            bestRecord = best,
            bestMetric = metric,
            sessionCount = count,
            hasHistory = hasHistory || count > 0,
            settings = settings,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ExerciseDetailUiState())

    fun toggleArchive() {
        val current = uiState.value.exercise ?: return
        viewModelScope.launch {
            container.exerciseRepository.setArchived(current.id, !current.isArchived)
        }
    }

    fun duplicate(onDuplicated: (String) -> Unit) {
        viewModelScope.launch {
            val copy = container.exerciseRepository.duplicate(exerciseId)
            if (copy != null) {
                onDuplicated(copy.id)
            }
        }
    }

    fun deleteExercise(onDeleted: () -> Unit) {
        viewModelScope.launch {
            container.exerciseRepository.deleteExercise(exerciseId)
            onDeleted()
        }
    }

    companion object {
        fun factory(exerciseId: String, container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ExerciseDetailViewModel(exerciseId, container) as T
                }
            }
    }
}
