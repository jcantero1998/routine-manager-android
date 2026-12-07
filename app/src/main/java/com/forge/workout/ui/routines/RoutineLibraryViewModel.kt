package com.forge.workout.ui.routines

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.model.formatRange
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.i18n.localizedShortLabel
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RoutineListItemUi(
    val detail: RoutineWithExercises,
    val sessionCount: Int,
    val lastPerformedAt: Long?,
)

data class RoutineLibraryUiState(
    val searchQuery: String = "",
    val selectedGroup: String? = null, // null = All, "" = Ungrouped, else exact group
    val showArchived: Boolean = false,
    val hasArchivedRoutines: Boolean = false,
    val availableGroups: List<String> = emptyList(),
    val items: List<RoutineListItemUi> = emptyList(),
    val totalRoutineCount: Int = 0,
    val hasActiveWorkout: Boolean = false,
    val settings: AppSettings = AppSettings(),
)

class RoutineLibraryViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedGroup = MutableStateFlow<String?>(null)
    private val showArchived = MutableStateFlow(false)

    private val filterFlow = combine(searchQuery, selectedGroup, showArchived) { q, g, arch ->
        Triple(q, g, arch)
    }

    val uiState: StateFlow<RoutineLibraryUiState> = combine(
        container.routineRepository.observeAllWithExercises(),
        container.workoutRepository.observeCompletedSessions(),
        container.workoutRepository.observeActiveSession(),
        container.settingsRepository.settingsFlow,
        filterFlow,
    ) { routines, sessions, active, settings, (query, groupFilter, includeArchived) ->
        val groups = routines.map { it.routine.folderGroup }
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedBy { it.lowercase() }

        val sessionsByRoutine = sessions.filter { it.session.routineId != null }
            .groupBy { it.session.routineId!! }

        val filtered = routines.filter { rwe ->
            val r = rwe.routine
            val archOk = includeArchived || !r.isArchived
            val qOk = UnitConverter.matchesSearch(r.name, query) ||
                UnitConverter.matchesSearch(r.description, query)
            val gOk = when (groupFilter) {
                null -> true
                else -> r.folderGroup == groupFilter
            }
            archOk && qOk && gOk
        }.map { rwe ->
            val rSessions = sessionsByRoutine[rwe.routine.id].orEmpty()
            RoutineListItemUi(
                detail = rwe,
                sessionCount = rSessions.size,
                lastPerformedAt = rSessions.maxOfOrNull { it.session.startedAt },
            )
        }

        RoutineLibraryUiState(
            searchQuery = query,
            selectedGroup = groupFilter,
            showArchived = includeArchived,
            hasArchivedRoutines = routines.any { it.routine.isArchived },
            availableGroups = groups,
            items = filtered,
            totalRoutineCount = routines.size,
            hasActiveWorkout = active != null,
            settings = settings,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RoutineLibraryUiState())

    fun setSearchQuery(q: String) {
        searchQuery.value = q
    }

    fun selectGroup(group: String?) {
        selectedGroup.value = group
    }

    fun toggleShowArchived() {
        showArchived.value = !showArchived.value
    }

    fun clearFilters() {
        searchQuery.value = ""
        selectedGroup.value = null
        showArchived.value = false
    }

    fun duplicateRoutine(routineId: String, newName: String) {
        viewModelScope.launch {
            container.routineRepository.duplicateRoutine(routineId, newName)
        }
    }

    fun moveRoutine(routineId: String, delta: Int) {
        val visibleIds = uiState.value.items.map { it.detail.routine.id }
        val fromVisible = visibleIds.indexOf(routineId)
        val toVisible = fromVisible + delta
        if (fromVisible !in visibleIds.indices || toVisible !in visibleIds.indices) return
        val targetVisibleId = visibleIds[toVisible]
        viewModelScope.launch {
            val allIds = container.routineRepository.getAllWithExercises()
                .map { it.routine.id }
                .toMutableList()
            val fromAll = allIds.indexOf(routineId)
            val toAll = allIds.indexOf(targetVisibleId)
            if (fromAll !in allIds.indices || toAll !in allIds.indices || fromAll == toAll) return@launch
            val moved = allIds.removeAt(fromAll)
            allIds.add(toAll, moved)
            container.routineRepository.reorderRoutines(allIds)
        }
    }

    fun toggleArchive(routineId: String, currentlyArchived: Boolean) {
        viewModelScope.launch {
            container.routineRepository.setArchived(routineId, !currentlyArchived)
        }
    }

    fun setArchived(routineId: String, archived: Boolean) {
        viewModelScope.launch {
            container.routineRepository.setArchived(routineId, archived)
        }
    }

    fun bulkSetArchived(ids: Set<String>, archived: Boolean) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ids.forEach { container.routineRepository.setArchived(it, archived) }
        }
    }

    fun bulkDelete(ids: Set<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ids.forEach { container.routineRepository.deleteRoutine(it) }
        }
    }

    fun deleteRoutine(routineId: String) {
        viewModelScope.launch {
            container.routineRepository.deleteRoutine(routineId)
        }
    }

    fun startRoutineWorkout(routineId: String, onStarted: (withWarmup: Boolean) -> Unit) {
        viewModelScope.launch {
            val activeBefore = container.workoutRepository.getActiveSession()
            if (activeBefore != null) {
                onStarted(false)
                return@launch
            }
            val started = container.workoutEngine.startFromRoutine(routineId)
            if (started != null) {
                val settings = container.settingsRepository.getSettings()
                onStarted(settings.warmupScreenEnabled)
            }
        }
    }

    fun startFreeWorkout(onStarted: (withWarmup: Boolean) -> Unit) {
        viewModelScope.launch {
            val activeBefore = container.workoutRepository.getActiveSession()
            if (activeBefore != null) {
                onStarted(false)
                return@launch
            }
            container.workoutEngine.startFreeWorkout()
            val settings = container.settingsRepository.getSettings()
            onStarted(settings.warmupScreenEnabled)
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return RoutineLibraryViewModel(container) as T
                }
            }
    }
}

@Composable
fun formatPrescriptionSummary(
    prescription: RoutineExercise,
    exercise: Exercise,
    settings: AppSettings,
): String {
    val parts = mutableListOf<String>()
    val targets = prescription.setTargets
    val kind = prescription.effectiveKind(exercise)
    val modCfg = prescription.resolvedModalityConfig(exercise)

    when (kind) {
        ExerciseKind.TABATA -> {
            val w = modCfg?.tabataWorkSeconds ?: 20
            val r = modCfg?.tabataRestSeconds ?: 10
            val rounds = modCfg?.tabataRounds ?: 8
            parts += if (prescription.targetSets > 1) {
                stringResource(R.string.tabata_summary_blocks, prescription.targetSets, rounds, w, r)
            } else {
                stringResource(R.string.tabata_summary_compact, rounds, w, r)
            }
        }
        ExerciseKind.EMOM -> {
            val interval = modCfg?.resolvedEmomInterval() ?: 60
            val rounds = modCfg?.resolvedEmomRounds() ?: 10
            val reps = modCfg?.resolvedEmomTargetReps() ?: prescription.targetReps ?: 10
            parts += stringResource(R.string.modality_emom_summary, rounds, interval, reps)
        }
        ExerciseKind.AMRAP -> {
            val durSec = modCfg?.resolvedAmrapDuration() ?: 600
            parts += stringResource(R.string.modality_amrap_summary, (durSec / 60).coerceAtLeast(1))
        }
        ExerciseKind.ISOMETRIC_HOLD -> {
            val hold = modCfg?.resolvedHoldTarget() ?: prescription.targetTimeSeconds ?: 30
            parts += pluralStringResource(R.plurals.plural_sets, prescription.targetSets, prescription.targetSets)
            parts += stringResource(R.string.modality_hold_summary, hold)
        }
        ExerciseKind.REST_PAUSE -> {
            val mini = modCfg?.resolvedRestPauseMiniRest() ?: 15
            parts += pluralStringResource(R.plurals.plural_sets, prescription.targetSets, prescription.targetSets)
            parts += stringResource(R.string.modality_rp_summary, mini)
        }
        ExerciseKind.TEMPO -> {
            val pattern = modCfg?.tempoNotation() ?: "3-1-1-0"
            parts += pluralStringResource(R.plurals.plural_sets, prescription.targetSets, prescription.targetSets)
            parts += stringResource(R.string.modality_tempo_summary, pattern)
        }
        ExerciseKind.ASSISTED_REPS -> {
            parts += pluralStringResource(R.plurals.plural_sets, prescription.targetSets, prescription.targetSets)
            parts += kind.localizedShortLabel()
        }
        else -> {
            parts += pluralStringResource(R.plurals.plural_sets, prescription.targetSets, prescription.targetSets)
        }
    }

    if (targets.isNotEmpty()) {
        if (kind.requiresReps) {
            val minR = targets.mapNotNull { it.reps }.minOrNull()
            val maxR = targets.mapNotNull { it.repsMax ?: it.reps }.maxOrNull()
            val r = formatRange(minR, maxR)
            if (r.isNotEmpty()) parts += stringResource(R.string.common_reps_value, r)
        }
        if (kind.allowsOptionalWeight) {
            val weights = targets.mapNotNull { it.weightKg }
            val minW = weights.minOrNull()
            val maxW = weights.maxOrNull()
            if (minW != null && maxW != null) {
                val formatted = if (abs(maxW - minW) < 0.05) {
                    UnitConverter.formatWeight(minW, settings.weightUnit)
                } else {
                    "${UnitConverter.formatWeight(minW, settings.weightUnit, includeUnit = false)}–${UnitConverter.formatWeight(maxW, settings.weightUnit)}"
                }
                parts += if (kind.isAssisted) "-$formatted" else formatted
            }
        }
        if (kind.requiresTime && kind != ExerciseKind.ISOMETRIC_HOLD) {
            val times = targets.mapNotNull { it.timeSeconds }
            val minT = times.minOrNull()
            val maxT = times.maxOrNull()
            if (minT != null && maxT != null) {
                parts += if (minT == maxT) {
                    stringResource(R.string.common_seconds_short, minT)
                } else {
                    "${minT}–${maxT}s"
                }
            }
        }
        if (kind.requiresDistance) {
            val dists = targets.mapNotNull { it.distanceMeters }
            val minD = dists.minOrNull()
            val maxD = dists.maxOrNull()
            if (minD != null && maxD != null) {
                parts += if (abs(maxD - minD) < 0.05) {
                    UnitConverter.formatDistanceMeters(minD)
                } else {
                    "${UnitConverter.formatDistanceMeters(minD)}–${UnitConverter.formatDistanceMeters(maxD)}"
                }
            }
        }
        val minRir = targets.mapNotNull { it.rir }.minOrNull()
        val maxRir = targets.mapNotNull { it.rirMax ?: it.rir }.maxOrNull()
        val rir = formatRange(minRir, maxRir)
        if (rir.isNotEmpty()) parts += stringResource(R.string.common_rir_value, rir)
    } else {
        if (kind.requiresReps) {
            val r = formatRange(prescription.targetReps, prescription.targetRepsMax)
            if (r.isNotEmpty()) parts += stringResource(R.string.common_reps_value, r)
        }
        if (kind.allowsOptionalWeight) {
            prescription.targetWeightKg?.let {
                val formatted = UnitConverter.formatWeight(it, settings.weightUnit)
                parts += if (kind.isAssisted) "-$formatted" else formatted
            }
        }
        if (kind.requiresTime && kind != ExerciseKind.ISOMETRIC_HOLD) {
            prescription.targetTimeSeconds?.let { parts += stringResource(R.string.common_seconds_short, it) }
        }
        if (kind.requiresDistance) {
            prescription.targetDistanceMeters?.let { parts += UnitConverter.formatDistanceMeters(it) }
        }
        val rir = formatRange(prescription.targetRir, prescription.targetRirMax)
        if (rir.isNotEmpty()) parts += stringResource(R.string.common_rir_value, rir)
    }
    val rest = prescription.restSeconds ?: exercise.defaultRestSeconds
    if (rest != null) parts += stringResource(R.string.common_rest_seconds_short, rest)
    return parts.joinToString(" · ")
}
