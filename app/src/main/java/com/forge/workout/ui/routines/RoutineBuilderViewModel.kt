package com.forge.workout.ui.routines

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.RoutineExercise
import com.forge.workout.domain.model.RoutineExerciseDetail
import com.forge.workout.domain.model.SupersetLayout
import com.forge.workout.domain.model.normalizeFolderGroup
import com.forge.workout.ui.i18n.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class RoutineBuilderUiState(
    val isEditing: Boolean = false,
    val isLoaded: Boolean = false,
    val name: String = "",
    val nameError: UiText? = null,
    val description: String = "",
    val folderGroup: String = "",
    val existingGroups: List<String> = emptyList(),
    val scheduledDays: Set<Int> = emptySet(),
    val automatic: Boolean = false,
    val items: List<RoutineExerciseDetail> = emptyList(),
    val catalogExercises: List<Exercise> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val isSaving: Boolean = false,
)

class RoutineBuilderViewModel(
    private val routineId: String?,
    private val container: AppContainer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RoutineBuilderUiState(isEditing = routineId != null))
    val uiState: StateFlow<RoutineBuilderUiState> = _uiState.asStateFlow()

    private var existingRoutine: Routine? = null
    private var initialState: RoutineBuilderUiState? = null

    private fun normalizedSnapshot(s: RoutineBuilderUiState): RoutineBuilderUiState = s.copy(
        nameError = null,
        isSaving = false,
        existingGroups = emptyList(),
        catalogExercises = emptyList(),
        settings = AppSettings(),
    )

    fun hasUnsavedChanges(): Boolean {
        val base = initialState ?: return false
        val cur = _uiState.value
        if (!cur.isLoaded) return false
        return normalizedSnapshot(cur) != base
    }

    init {
        viewModelScope.launch {
            val settings = container.settingsRepository.getSettings()
            val allExercises = container.exerciseRepository.getAll()
                .filterNot { it.isArchived }
            val allRoutines = container.routineRepository.getAllWithExercises()
            val groups = allRoutines.map { it.routine.folderGroup }
                .filter { it.isNotEmpty() }
                .distinct()
                .sortedBy { it.lowercase() }

            val existing = routineId?.let { id -> allRoutines.firstOrNull { it.routine.id == id } }
            existingRoutine = existing?.routine

            if (existing != null) {
                _uiState.update {
                    it.copy(
                        isLoaded = true,
                        name = existing.routine.name,
                        description = existing.routine.description,
                        folderGroup = existing.routine.folderGroup,
                        existingGroups = groups,
                        scheduledDays = existing.routine.scheduledDays.toSet(),
                        automatic = existing.routine.automatic,
                        items = existing.items,
                        catalogExercises = allExercises,
                        settings = settings,
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isLoaded = true,
                        existingGroups = groups,
                        catalogExercises = allExercises,
                        settings = settings,
                    )
                }
            }
            initialState = normalizedSnapshot(_uiState.value)
        }
    }

    fun refreshCatalogAndAttach(newExerciseId: String, replaceIndex: Int? = null) {
        viewModelScope.launch {
            val allExercises = container.exerciseRepository.getAll().filterNot { it.isArchived }
            _uiState.update { it.copy(catalogExercises = allExercises) }
            val newlyCreated = allExercises.firstOrNull { it.id == newExerciseId } ?: return@launch
            if (replaceIndex != null && replaceIndex in _uiState.value.items.indices) {
                replaceExercise(replaceIndex, newlyCreated)
            } else {
                addExercises(listOf(newlyCreated))
            }
        }
    }

    fun setName(value: String) = _uiState.update { it.copy(name = value, nameError = null) }
    fun setDescription(value: String) = _uiState.update { it.copy(description = value) }
    fun setFolderGroup(value: String) = _uiState.update { it.copy(folderGroup = value) }
    fun setAutomatic(value: Boolean) = _uiState.update { it.copy(automatic = value) }

    fun toggleScheduledDay(isoDay: Int) {
        _uiState.update { s ->
            val next = if (isoDay in s.scheduledDays) s.scheduledDays - isoDay else s.scheduledDays + isoDay
            s.copy(scheduledDays = next)
        }
    }

    fun addExercises(selected: List<Exercise>) {
        if (selected.isEmpty()) return
        val targetRoutineId = existingRoutine?.id ?: "draft"
        _uiState.update { s ->
            var pos = s.items.size
            val added = selected.map { ex ->
                val fallbackSets = if (ex.kind.isTimedBlock || ex.kind == com.forge.workout.domain.model.ExerciseKind.REST_PAUSE) 1 else 3
                val prescription = RoutineExercise(
                    id = UUID.randomUUID().toString(),
                    routineId = targetRoutineId,
                    exerciseId = ex.id,
                    position = pos++,
                    targetSets = (ex.defaultSets ?: fallbackSets).coerceAtLeast(1),
                    targetWeightKg = ex.defaultWeightKg,
                    targetReps = ex.defaultReps,
                    targetRepsMax = ex.defaultRepsMax,
                    targetTimeSeconds = ex.defaultTimeSeconds,
                    targetDistanceMeters = ex.defaultDistanceMeters,
                    targetRir = ex.defaultRir,
                    targetRirMax = ex.defaultRirMax,
                    restSeconds = ex.defaultRestSeconds,
                    setTargets = ex.defaultSetTargets,
                    modalityConfig = ex.modalityConfig,
                    notes = "",
                )
                RoutineExerciseDetail(prescription = prescription, exercise = ex)
            }
            s.copy(items = s.items + added)
        }
    }

    fun updatePrescription(index: Int, updated: RoutineExercise) {
        _uiState.update { s ->
            val mutable = s.items.toMutableList()
            if (index in mutable.indices) {
                mutable[index] = mutable[index].copy(prescription = updated)
            }
            s.copy(items = mutable)
        }
    }

    fun replaceExercise(index: Int, replacement: Exercise) {
        _uiState.update { s ->
            val mutable = s.items.toMutableList()
            val current = mutable.getOrNull(index) ?: return@update s
            val oldKind = current.exercise.kind
            val newKind = replacement.kind
            val oldRx = current.prescription

            val compatibleKind = oldKind == newKind
            val preserveWeight = compatibleKind ||
                (!newKind.usesBodyweight && oldKind.requiresWeight && newKind.requiresWeight)

            val rawRepsMin = if (newKind.requiresReps) {
                if (oldKind.requiresReps) oldRx.targetReps ?: replacement.defaultReps else replacement.defaultReps
            } else null
            val rawRepsMax = if (newKind.requiresReps) {
                if (oldKind.requiresReps) oldRx.targetRepsMax ?: replacement.defaultRepsMax else replacement.defaultRepsMax
            } else null
            val safeRepsMax = if (rawRepsMin != null && rawRepsMax != null && rawRepsMax < rawRepsMin) null else rawRepsMax

            val rawRirMin = oldRx.targetRir ?: replacement.defaultRir
            val rawRirMax = oldRx.targetRirMax ?: replacement.defaultRirMax
            val safeRirMax = if (rawRirMin != null && rawRirMax != null && rawRirMax < rawRirMin) null else rawRirMax

            val nextSetTargets = if (compatibleKind && oldRx.setTargets.isNotEmpty()) {
                oldRx.setTargets
            } else {
                replacement.defaultSetTargets
            }
            val nextTargetSets = if (nextSetTargets.isNotEmpty()) {
                nextSetTargets.size.coerceIn(1, 20)
            } else {
                oldRx.targetSets.coerceIn(1, 20)
            }

            val updatedRx = RoutineExercise(
                id = oldRx.id,
                routineId = oldRx.routineId,
                exerciseId = replacement.id,
                position = index,
                targetSets = nextTargetSets,
                targetWeightKg = if (newKind.allowsOptionalWeight) {
                    if (preserveWeight) oldRx.targetWeightKg ?: replacement.defaultWeightKg else replacement.defaultWeightKg
                } else null,
                targetReps = rawRepsMin,
                targetRepsMax = safeRepsMax,
                targetTimeSeconds = if (newKind.requiresTime) {
                    if (oldKind.requiresTime) oldRx.targetTimeSeconds ?: replacement.defaultTimeSeconds else replacement.defaultTimeSeconds
                } else null,
                targetDistanceMeters = if (newKind.requiresDistance) {
                    if (oldKind.requiresDistance) oldRx.targetDistanceMeters ?: replacement.defaultDistanceMeters else replacement.defaultDistanceMeters
                } else null,
                targetRir = rawRirMin,
                targetRirMax = safeRirMax,
                restSeconds = oldRx.restSeconds ?: replacement.defaultRestSeconds,
                setTargets = nextSetTargets,
                supersetGroup = oldRx.supersetGroup,
                modalityConfig = replacement.modalityConfig?.let { repCfg ->
                    // Preserve any circuit metadata on oldRx if present
                    val oldCfg = oldRx.modalityConfig
                    if (oldCfg != null && (oldCfg.circuitTransitionSeconds != null || oldCfg.circuitRoundRestSeconds != null || oldCfg.circuitStationWorkSeconds != null)) {
                        repCfg.copy(
                            circuitTransitionSeconds = oldCfg.circuitTransitionSeconds,
                            circuitRoundRestSeconds = oldCfg.circuitRoundRestSeconds,
                            circuitStationWorkSeconds = oldCfg.circuitStationWorkSeconds,
                        )
                    } else repCfg
                } ?: oldRx.modalityConfig?.let { oldCfg ->
                    if (oldCfg.circuitTransitionSeconds != null || oldCfg.circuitRoundRestSeconds != null || oldCfg.circuitStationWorkSeconds != null) {
                        com.forge.workout.domain.model.ModalityConfig(
                            circuitTransitionSeconds = oldCfg.circuitTransitionSeconds,
                            circuitRoundRestSeconds = oldCfg.circuitRoundRestSeconds,
                            circuitStationWorkSeconds = oldCfg.circuitStationWorkSeconds,
                        )
                    } else null
                },
                notes = oldRx.notes,
            )
            mutable[index] = RoutineExerciseDetail(prescription = updatedRx, exercise = replacement)
            s.copy(items = mutable)
        }
    }

    fun moveExercise(fromIndex: Int, toIndex: Int) {
        _uiState.update { s ->
            val mutable = s.items.toMutableList()
            if (fromIndex !in mutable.indices || toIndex !in mutable.indices || fromIndex == toIndex) {
                return@update s
            }
            val item = mutable.removeAt(fromIndex)
            mutable.add(toIndex, item)
            val reindexed = mutable.mapIndexed { idx, detail ->
                detail.copy(prescription = detail.prescription.copy(position = idx))
            }
            s.copy(items = reindexed)
        }
    }

    fun toggleSupersetWithPrevious(index: Int) {
        _uiState.update { s ->
            if (index <= 0 || index !in s.items.indices) return@update s
            val prevGroup = s.items[index - 1].prescription.supersetGroup
            val curGroup = s.items[index].prescription.supersetGroup
            val rawGroups = s.items.map { it.prescription.supersetGroup }.toMutableList()
            if (!curGroup.isNullOrBlank() && curGroup == prevGroup) {
                rawGroups[index] = null
            } else {
                val targetGroup = prevGroup?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString().take(8)
                rawGroups[index - 1] = targetGroup
                rawGroups[index] = targetGroup
            }
            val cleaned = SupersetLayout.cleanupSingletonGroups(rawGroups)
            val updated = s.items.mapIndexed { idx, detail ->
                detail.copy(prescription = detail.prescription.copy(supersetGroup = cleaned[idx]))
            }
            s.copy(items = updated)
        }
    }

    fun applyCircuit(
        stationIds: List<String>,
        transitionSeconds: Int,
        roundRestSeconds: Int,
        stationWorkSeconds: Int?,
        rounds: Int? = null,
    ) {
        _uiState.update { s ->
            val selectedSet = stationIds.toSet()
            if (selectedSet.size < 2) return@update s
            val groupId = s.items.firstOrNull { it.prescription.id in selectedSet && it.prescription.isCircuitStation }
                ?.prescription?.supersetGroup
                ?: "${SupersetLayout.CIRCUIT_PREFIX}${UUID.randomUUID().toString().take(8)}"
            val safeTransition = transitionSeconds.coerceIn(0, 120)
            val safeRoundRest = roundRestSeconds.coerceIn(0, 600)
            val safeStationWork = stationWorkSeconds?.coerceIn(5, 600)
            val targetRounds = rounds?.coerceIn(1, 20)
            val updated = s.items.map { detail ->
                val rx = detail.prescription
                if (rx.id in selectedSet) {
                    val baseCfg = rx.modalityConfig ?: detail.exercise.modalityConfig ?: com.forge.workout.domain.model.ModalityConfig()
                    detail.copy(
                        prescription = rx.copy(
                            targetSets = targetRounds ?: rx.targetSets,
                            supersetGroup = groupId,
                            modalityConfig = baseCfg.copy(
                                circuitTransitionSeconds = safeTransition,
                                circuitRoundRestSeconds = safeRoundRest,
                                circuitStationWorkSeconds = safeStationWork,
                            ),
                        ),
                    )
                } else if (rx.isCircuitStation) {
                    detail.copy(
                        prescription = rx.copy(
                            supersetGroup = null,
                            modalityConfig = rx.modalityConfig?.copy(
                                circuitTransitionSeconds = null,
                                circuitRoundRestSeconds = null,
                                circuitStationWorkSeconds = null,
                            )?.takeUnless { it.isEmpty() },
                        ),
                    )
                } else {
                    detail
                }
            }
            val cleaned = SupersetLayout.cleanupSingletonGroups(updated.map { it.prescription.supersetGroup })
            s.copy(
                items = updated.mapIndexed { idx, d ->
                    d.copy(prescription = d.prescription.copy(supersetGroup = cleaned[idx]))
                },
            )
        }
    }

    fun clearCircuit() {
        _uiState.update { s ->
            val updated = s.items.map { detail ->
                val rx = detail.prescription
                if (rx.isCircuitStation) {
                    detail.copy(
                        prescription = rx.copy(
                            supersetGroup = null,
                            modalityConfig = rx.modalityConfig?.copy(
                                circuitTransitionSeconds = null,
                                circuitRoundRestSeconds = null,
                                circuitStationWorkSeconds = null,
                            )?.takeUnless { it.isEmpty() },
                        ),
                    )
                } else {
                    detail
                }
            }
            s.copy(items = updated)
        }
    }

    fun removeExercise(index: Int) {
        _uiState.update { s ->
            val filtered = s.items.filterIndexed { i, _ -> i != index }
            val cleanedGroups = SupersetLayout.cleanupSingletonGroups(filtered.map { it.prescription.supersetGroup })
            val next = filtered.mapIndexed { idx, detail ->
                detail.copy(prescription = detail.prescription.copy(position = idx, supersetGroup = cleanedGroups[idx]))
            }
            s.copy(items = next)
        }
    }

    fun save(onSaved: (String) -> Unit) {
        val s = _uiState.value
        val trimmedName = s.name.trim()
        if (trimmedName.isEmpty()) {
            _uiState.update { it.copy(nameError = UiText.Res(R.string.rt_builder_name_required)) }
            return
        }
        _uiState.update { it.copy(isSaving = true) }

        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val id = existingRoutine?.id ?: UUID.randomUUID().toString()
            val nextSort = existingRoutine?.sortOrder ?: (
                (container.routineRepository.getAllWithExercises().maxOfOrNull { it.routine.sortOrder } ?: -1) + 1
                )
            val routine = Routine(
                id = id,
                name = trimmedName,
                description = s.description.trim(),
                folderGroup = normalizeFolderGroup(s.folderGroup),
                scheduledDays = s.scheduledDays.sorted(),
                isArchived = existingRoutine?.isArchived ?: false,
                automatic = s.automatic,
                sortOrder = nextSort,
                createdAt = existingRoutine?.createdAt ?: now,
                updatedAt = now,
            )
            val prescriptions = s.items.mapIndexed { idx, detail ->
                detail.prescription.copy(routineId = id, position = idx)
            }
            container.routineRepository.saveRoutineWithExercises(routine, prescriptions)
            onSaved(id)
        }
    }

    companion object {
        fun factory(routineId: String?, container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return RoutineBuilderViewModel(routineId, container) as T
                }
            }
    }
}
