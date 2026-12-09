package com.forge.workout.ui.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseCatalogTemplate
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.stats.BestMetric
import com.forge.workout.domain.stats.BestRecord
import com.forge.workout.domain.stats.StatsEngine
import com.forge.workout.domain.util.StarterCatalog
import com.forge.workout.domain.util.UnitConverter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

enum class ExerciseSortOrder(val label: String) {
    ALPHABETICAL("A–Z"),
    RECENTLY_USED("Recently Used"),
    MOST_USED("Most Used"),
}

data class ExerciseListItemUi(
    val exercise: Exercise,
    val sessionCount: Int,
    val lastUsedAt: Long?,
    val bestRecord: BestRecord?,
    val bestMetric: BestMetric = BestMetric.E1RM,
)

data class ExerciseLibraryUiState(
    val searchQuery: String = "",
    val selectedKind: ExerciseKind? = null,
    val selectedMuscles: Set<MuscleGroup> = emptySet(),
    val selectedEquipment: Set<Equipment> = emptySet(),
    val showArchived: Boolean = false,
    val sortOrder: ExerciseSortOrder = ExerciseSortOrder.ALPHABETICAL,
    val items: List<ExerciseListItemUi> = emptyList(),
    val allNormalizedNames: Set<String> = emptySet(),
    val totalCatalogCount: Int = 0,
    val hasArchivedExercises: Boolean = false,
    val settings: AppSettings = AppSettings(),
)

class ExerciseLibraryViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedKind = MutableStateFlow<ExerciseKind?>(null)
    private val selectedMuscles = MutableStateFlow<Set<MuscleGroup>>(emptySet())
    private val selectedEquipment = MutableStateFlow<Set<Equipment>>(emptySet())
    private val showArchived = MutableStateFlow(false)
    private val sortOrder = MutableStateFlow(ExerciseSortOrder.ALPHABETICAL)

    private data class FilterState(
        val query: String,
        val kind: ExerciseKind?,
        val muscles: Set<MuscleGroup>,
        val equipment: Set<Equipment>,
        val archived: Boolean,
        val sort: ExerciseSortOrder,
    )

    private val filterFlow = combine(
        combine(searchQuery, selectedKind, selectedMuscles) { q, k, m -> Triple(q, k, m) },
        combine(selectedEquipment, showArchived, sortOrder) { e, arch, s -> Triple(e, arch, s) },
    ) { (q, k, m), (e, arch, s) ->
        FilterState(q, k, m, e, arch, s)
    }

    val uiState: StateFlow<ExerciseLibraryUiState> = combine(
        container.exerciseRepository.observeAll(),
        container.workoutRepository.observeCompletedSessions(),
        container.settingsRepository.settingsFlow,
        container.metricsRepository.observeBodyweight(),
        filterFlow,
    ) { exercises, sessions, settings, bwList, filter ->
        val latestBw = bwList.firstOrNull()?.weightKg
        val statsByEx = computeExerciseUsageMap(sessions)

        val filtered = exercises.filter { ex ->
            val archivedOk = filter.archived || !ex.isArchived
            val queryOk = UnitConverter.matchesSearch(ex.name, filter.query)
            val kindOk = filter.kind == null || ex.kind == filter.kind
            val muscleOk = filter.muscles.isEmpty() || ex.muscleGroups.any { m ->
                filter.muscles.any { f -> m.matchesFilter(f) }
            }
            val equipOk = filter.equipment.isEmpty() || ex.equipment.any { it in filter.equipment }
            archivedOk && queryOk && kindOk && muscleOk && equipOk
        }

        val items = filtered.map { ex ->
            val (count, lastUsed) = statsByEx[ex.id] ?: (0 to null)
            val bwActive = settings.showEffectiveWeight &&
                settings.includeBodyweightInE1rm &&
                (latestBw ?: 0.0) > 0.0
            val exById = exercises.associateBy { it.id }
            val metric = StatsEngine.defaultBestMetric(ex.kind, bwActive)
            val best = StatsEngine.bestRecord(
                sessions = sessions,
                exerciseId = ex.id,
                metric = metric,
                normForEntry = { entry ->
                    StatsEngine.normalizationForEntry(entry, exById, settings, latestBw)
                },
            )
            ExerciseListItemUi(
                exercise = ex,
                sessionCount = count,
                lastUsedAt = lastUsed,
                bestRecord = best,
                bestMetric = metric,
            )
        }

        val sorted = when (filter.sort) {
            ExerciseSortOrder.ALPHABETICAL -> items.sortedBy { it.exercise.name.lowercase() }
            ExerciseSortOrder.RECENTLY_USED -> items.sortedWith(
                compareByDescending<ExerciseListItemUi> { it.lastUsedAt ?: Long.MIN_VALUE }
                    .thenBy { it.exercise.name.lowercase() }
            )
            ExerciseSortOrder.MOST_USED -> items.sortedWith(
                compareByDescending<ExerciseListItemUi> { it.sessionCount }
                    .thenBy { it.exercise.name.lowercase() }
            )
        }

        ExerciseLibraryUiState(
            searchQuery = filter.query,
            selectedKind = filter.kind,
            selectedMuscles = filter.muscles,
            selectedEquipment = filter.equipment,
            showArchived = filter.archived,
            sortOrder = filter.sort,
            items = sorted,
            allNormalizedNames = exercises.mapTo(mutableSetOf()) { UnitConverter.normalizeSearch(it.name) },
            totalCatalogCount = exercises.size,
            hasArchivedExercises = exercises.any { it.isArchived },
            settings = settings,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ExerciseLibraryUiState())

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setKindFilter(kind: ExerciseKind?) {
        selectedKind.value = if (selectedKind.value == kind) null else kind
    }

    fun toggleMuscleFilter(muscle: MuscleGroup) {
        selectedMuscles.value = if (muscle in selectedMuscles.value) {
            selectedMuscles.value - muscle
        } else {
            selectedMuscles.value + muscle
        }
    }

    fun toggleEquipmentFilter(equipment: Equipment) {
        selectedEquipment.value = if (equipment in selectedEquipment.value) {
            selectedEquipment.value - equipment
        } else {
            selectedEquipment.value + equipment
        }
    }

    fun toggleShowArchived() {
        showArchived.value = !showArchived.value
    }

    fun setSortOrder(order: ExerciseSortOrder) {
        sortOrder.value = order
    }

    fun clearFilters() {
        searchQuery.value = ""
        selectedKind.value = null
        selectedMuscles.value = emptySet()
        selectedEquipment.value = emptySet()
        showArchived.value = false
    }

    fun importStarterExercises(selected: List<Exercise>) {
        if (selected.isEmpty()) return
        viewModelScope.launch {
            val existingNames = container.exerciseRepository.getAll()
                .map { UnitConverter.normalizeSearch(it.name) }
                .toSet()
            val now = System.currentTimeMillis()
            val toInsert = selected
                .filterNot { UnitConverter.normalizeSearch(it.name) in existingNames }
                .map { starter ->
                    starter.copy(
                        id = if (container.exerciseRepository.getById(starter.id) == null) {
                            starter.id
                        } else {
                            UUID.randomUUID().toString()
                        },
                        createdAt = now,
                        updatedAt = now,
                    )
                }
            if (toInsert.isNotEmpty()) {
                container.exerciseRepository.upsertAll(toInsert)
            }
        }
    }

    fun importCatalogTemplates(
        templates: List<ExerciseCatalogTemplate>,
        isSpanish: Boolean,
    ) {
        if (templates.isEmpty()) return
        viewModelScope.launch {
            container.importCatalogTemplates(templates, isSpanish)
        }
    }

    fun toggleArchive(exercise: Exercise) {
        viewModelScope.launch {
            container.exerciseRepository.setArchived(exercise.id, !exercise.isArchived)
        }
    }

    fun setArchived(id: String, archived: Boolean) {
        viewModelScope.launch {
            container.exerciseRepository.setArchived(id, archived)
        }
    }

    fun bulkSetArchived(ids: Set<String>, archived: Boolean) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ids.forEach { container.exerciseRepository.setArchived(it, archived) }
        }
    }

    fun bulkDelete(ids: Set<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ids.forEach { container.exerciseRepository.deleteExercise(it) }
        }
    }

    private fun computeExerciseUsageMap(
        sessions: List<WorkoutSessionWithDetails>,
    ): Map<String, Pair<Int, Long>> {
        val counts = mutableMapOf<String, Int>()
        val latest = mutableMapOf<String, Long>()
        for (s in sessions) {
            val seenInSession = mutableSetOf<String>()
            for (entry in s.entries) {
                val exId = entry.entry.exerciseId
                if (seenInSession.add(exId)) {
                    counts[exId] = (counts[exId] ?: 0) + 1
                    val prevMax = latest[exId] ?: Long.MIN_VALUE
                    if (s.session.startedAt > prevMax) {
                        latest[exId] = s.session.startedAt
                    }
                }
            }
        }
        return counts.keys.associateWith { id ->
            (counts[id] ?: 0) to (latest[id] ?: 0L)
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ExerciseLibraryViewModel(container) as T
                }
            }
    }
}
