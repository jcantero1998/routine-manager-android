package com.forge.workout.ui.routines

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.domain.stats.StatsEngine
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RoutineDetailUiState(
    val isLoading: Boolean = true,
    val detail: RoutineWithExercises? = null,
    val sessionCount: Int = 0,
    val avgDurationMs: Long = 0L,
    val avgVolumeKg: Double = 0.0,
    val hasActiveWorkout: Boolean = false,
    val settings: AppSettings = AppSettings(),
)

class RoutineDetailViewModel(
    private val routineId: String,
    private val container: AppContainer,
) : ViewModel() {

    val uiState: StateFlow<RoutineDetailUiState> = combine(
        container.routineRepository.observeWithExercises(routineId),
        container.workoutRepository.observeCompletedSessions(),
        container.workoutRepository.observeActiveSession(),
        container.exerciseRepository.observeAll(),
        container.settingsRepository.settingsFlow,
        container.metricsRepository.observeBodyweight(),
    ) { arr ->
        val detail = arr[0] as RoutineWithExercises?
        @Suppress("UNCHECKED_CAST")
        val sessions = arr[1] as List<com.forge.workout.domain.model.WorkoutSessionWithDetails>
        val active = arr[2] as com.forge.workout.domain.model.WorkoutSessionWithDetails?
        @Suppress("UNCHECKED_CAST")
        val allExercises = arr[3] as List<com.forge.workout.domain.model.Exercise>
        val settings = arr[4] as AppSettings
        @Suppress("UNCHECKED_CAST")
        val bwList = arr[5] as List<com.forge.workout.domain.model.BodyweightEntry>

        if (detail == null) {
            return@combine RoutineDetailUiState(isLoading = false, detail = null, settings = settings)
        }
        val exById = allExercises.associateBy { it.id }
        val latestBw = bwList.firstOrNull()?.weightKg
        val matchingSessions = sessions.filter { it.session.routineId == routineId }
        val avgDuration = if (matchingSessions.isEmpty()) {
            0L
        } else {
            matchingSessions.map { it.session.netDurationMs() }.average().toLong()
        }
        val avgVolume = if (matchingSessions.isEmpty()) {
            0.0
        } else {
            matchingSessions.map { s ->
                StatsEngine.volumeOfSession(s) { entry ->
                    StatsEngine.normalizationForEntry(entry, exById, settings, latestBw)
                }
            }.average()
        }

        RoutineDetailUiState(
            isLoading = false,
            detail = detail,
            sessionCount = matchingSessions.size,
            avgDurationMs = avgDuration,
            avgVolumeKg = avgVolume,
            hasActiveWorkout = active != null,
            settings = settings,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RoutineDetailUiState())

    fun startWorkout(forceWarmup: Boolean? = null, onStarted: (withWarmup: Boolean) -> Unit) {
        viewModelScope.launch {
            val activeBefore = container.workoutRepository.getActiveSession()
            if (activeBefore != null) {
                onStarted(false)
                return@launch
            }
            val started = container.workoutEngine.startFromRoutine(routineId)
            if (started != null) {
                val settings = container.settingsRepository.getSettings()
                onStarted(forceWarmup ?: settings.warmupScreenEnabled)
            }
        }
    }

    fun duplicate(newName: String, onDuplicated: (String) -> Unit) {
        viewModelScope.launch {
            val copy = container.routineRepository.duplicateRoutine(routineId, newName)
            if (copy != null) {
                onDuplicated(copy.routine.id)
            }
        }
    }

    fun toggleArchive() {
        val current = uiState.value.detail?.routine ?: return
        viewModelScope.launch {
            container.routineRepository.setArchived(current.id, !current.isArchived)
        }
    }

    fun updatePrescription(updated: RoutineExercise) {
        val detail = uiState.value.detail ?: return
        viewModelScope.launch {
            val nextPrescriptions = detail.items.map { item ->
                if (item.prescription.id == updated.id) updated else item.prescription
            }
            container.routineRepository.saveRoutineWithExercises(
                routine = detail.routine.copy(updatedAt = System.currentTimeMillis()),
                prescriptions = nextPrescriptions,
            )
        }
    }

    fun deleteRoutine(onDeleted: () -> Unit) {
        viewModelScope.launch {
            container.routineRepository.deleteRoutine(routineId)
            onDeleted()
        }
    }

    companion object {
        fun factory(routineId: String, container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return RoutineDetailViewModel(routineId, container) as T
                }
            }
    }
}
