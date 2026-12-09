package com.forge.workout.ui.exercises

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.R
import com.forge.workout.data.ai.AiClientException
import com.forge.workout.data.ai.AiErrorCode
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.ExerciseCatalogTemplate
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.ModalityConfig
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.SetTarget
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.model.formatRangeInput
import com.forge.workout.domain.model.parseIntRange
import com.forge.workout.domain.util.UnitConverter
import com.forge.workout.ui.i18n.ForgeLocale
import com.forge.workout.ui.i18n.UiText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class SetTargetRowDraft(
    val weightText: String = "",
    val repsText: String = "",
    val timeText: String = "",
    val distanceText: String = "",
    val rirText: String = "",
)

data class ExerciseEditUiState(
    val isEditing: Boolean = false,
    val isLoaded: Boolean = false,
    val name: String = "",
    val nameError: UiText? = null,
    val kind: ExerciseKind = ExerciseKind.WEIGHT_REPS,
    val modalityConfig: ModalityConfig = ModalityConfig(),
    val muscleGroups: Set<MuscleGroup> = emptySet(),
    val equipment: Set<Equipment> = emptySet(),
    val unilateral: Boolean = false,
    val defaultSetsText: String = "3",
    val defaultWeightText: String = "",
    val defaultRepsText: String = "8-12",
    val defaultTimeText: String = "",
    val defaultDistanceText: String = "",
    val defaultRestText: String = "90",
    val defaultRirText: String = "",
    val weightCountMode: WeightCountMode = WeightCountMode.TOTAL,
    val weightIncludesBar: Boolean = true,
    val customBarWeightText: String = "",
    val perSetEnabled: Boolean = false,
    val setTargetRows: List<SetTargetRowDraft> = emptyList(),
    val alternativeIds: List<String> = emptyList(),
    val allCatalogExercises: List<Exercise> = emptyList(),
    val notes: String = "",
    val imagePaths: List<String> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val isSaving: Boolean = false,
    val templateSuggestions: List<ExerciseCatalogTemplate> = emptyList(),
    val appliedTemplateName: String? = null,
    val isAiFilling: Boolean = false,
    val aiFillError: UiText? = null,
    val appliedSourceIsAi: Boolean = false,
)

class ExerciseEditViewModel(
    private val exerciseId: String?,
    private val templateId: String? = null,
    private val container: AppContainer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExerciseEditUiState(isEditing = exerciseId != null))
    val uiState: StateFlow<ExerciseEditUiState> = _uiState.asStateFlow()

    private var existingExercise: Exercise? = null
    private var initialState: ExerciseEditUiState? = null
    private val pendingAddedImages = mutableListOf<String>()
    private val pendingDeletedImages = mutableListOf<String>()

    private fun normalizedSnapshot(s: ExerciseEditUiState): ExerciseEditUiState = s.copy(
        nameError = null,
        isSaving = false,
        allCatalogExercises = emptyList(),
        settings = AppSettings(),
        templateSuggestions = emptyList(),
        appliedTemplateName = null,
        isAiFilling = false,
        aiFillError = null,
        appliedSourceIsAi = false,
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
            val all = container.exerciseRepository.getAll()
            val existing = exerciseId?.let { id -> all.firstOrNull { it.id == id } }
            existingExercise = existing

            if (existing != null) {
                val weightStr = existing.defaultWeightKg?.let {
                    UnitConverter.formatDecimal(UnitConverter.kgToDisplay(it, settings.weightUnit), 1)
                }.orEmpty()
                val barStr = existing.customBarWeightKg?.let {
                    UnitConverter.formatDecimal(UnitConverter.kgToDisplay(it, settings.weightUnit), 1)
                }.orEmpty()
                val perSetRows = existing.defaultSetTargets.map { st ->
                    SetTargetRowDraft(
                        weightText = st.weightKg?.let {
                            UnitConverter.formatDecimal(UnitConverter.kgToDisplay(it, settings.weightUnit), 1)
                        }.orEmpty(),
                        repsText = formatRangeInput(st.reps, st.repsMax),
                        timeText = st.timeSeconds?.toString().orEmpty(),
                        distanceText = st.distanceMeters?.let { UnitConverter.formatDecimal(it, 2) }.orEmpty(),
                        rirText = formatRangeInput(st.rir, st.rirMax),
                    )
                }
                _uiState.update {
                    it.copy(
                        isLoaded = true,
                        name = existing.name,
                        kind = existing.kind,
                        modalityConfig = existing.modalityConfig ?: ModalityConfig.defaultFor(existing.kind) ?: ModalityConfig(),
                        muscleGroups = existing.muscleGroups.toSet(),
                        equipment = existing.equipment.toSet(),
                        unilateral = existing.unilateral,
                        defaultSetsText = existing.defaultSets?.toString().orEmpty(),
                        defaultWeightText = weightStr,
                        defaultRepsText = formatRangeInput(existing.defaultReps, existing.defaultRepsMax),
                        defaultTimeText = existing.defaultTimeSeconds?.toString().orEmpty(),
                        defaultDistanceText = existing.defaultDistanceMeters?.let { d ->
                            UnitConverter.formatDecimal(d, 2)
                        }.orEmpty(),
                        defaultRestText = existing.defaultRestSeconds?.toString().orEmpty(),
                        defaultRirText = formatRangeInput(existing.defaultRir, existing.defaultRirMax),
                        weightCountMode = existing.weightCountMode,
                        weightIncludesBar = existing.weightIncludesBar,
                        customBarWeightText = barStr,
                        perSetEnabled = existing.defaultSetTargets.isNotEmpty(),
                        setTargetRows = perSetRows,
                        alternativeIds = existing.alternativeIds,
                        allCatalogExercises = all.filterNot { ex -> ex.id == existing.id },
                        notes = existing.notes,
                        imagePaths = existing.imagePaths,
                        settings = settings,
                    )
                }
            } else {
                val initialTemplate = templateId?.let { container.exerciseCatalogRepository.findById(it) }
                _uiState.update {
                    it.copy(
                        isLoaded = true,
                        defaultRestText = settings.defaultRestSeconds.toString(),
                        allCatalogExercises = all,
                        settings = settings,
                    )
                }
                if (initialTemplate != null) {
                    applyTemplate(initialTemplate)
                }
            }
            initialState = normalizedSnapshot(_uiState.value)
        }
    }

    fun setName(value: String) {
        _uiState.update { s ->
            val suggestions = if (!s.isEditing && value.trim().length >= 2 && value != s.appliedTemplateName) {
                container.exerciseCatalogRepository.search(
                    query = value,
                    isSpanish = ForgeLocale.isSpanish(s.settings.language),
                    limit = 5,
                )
            } else {
                emptyList()
            }
            s.copy(
                name = value,
                nameError = null,
                templateSuggestions = suggestions,
                appliedTemplateName = if (value == s.appliedTemplateName) s.appliedTemplateName else null,
                appliedSourceIsAi = if (value == s.appliedTemplateName) s.appliedSourceIsAi else false,
                aiFillError = null,
            )
        }
    }

    fun applyTemplate(
        template: ExerciseCatalogTemplate,
        fromAi: Boolean = false,
    ) {
        _uiState.update { s ->
            val isSpanish = ForgeLocale.isSpanish(s.settings.language)
            val resolvedName = template.localizedName(isSpanish)
            s.copy(
                name = resolvedName,
                nameError = null,
                kind = template.kind,
                modalityConfig = ModalityConfig.defaultFor(template.kind) ?: ModalityConfig(),
                muscleGroups = template.muscleGroups.toSet(),
                equipment = template.equipment.toSet(),
                unilateral = template.unilateral,
                weightCountMode = template.weightCountMode,
                weightIncludesBar = template.weightIncludesBar,
                defaultSetsText = (template.defaultSets ?: 3).toString(),
                defaultRepsText = formatRangeInput(template.defaultReps, template.defaultRepsMax),
                defaultTimeText = template.defaultTimeSeconds?.toString().orEmpty(),
                defaultDistanceText = template.defaultDistanceMeters?.let { UnitConverter.formatDecimal(it, 2) }.orEmpty(),
                defaultRestText = (template.defaultRestSeconds ?: s.settings.defaultRestSeconds).toString(),
                defaultRirText = formatRangeInput(template.defaultRir, null),
                perSetEnabled = false,
                setTargetRows = emptyList(),
                notes = template.localizedNotes(isSpanish),
                templateSuggestions = emptyList(),
                appliedTemplateName = resolvedName,
                appliedSourceIsAi = fromAi,
                aiFillError = null,
            )
        }
    }

    fun autofillWithAi(isSpanish: Boolean) {
        val current = _uiState.value
        val query = current.name.trim()
        if (query.length < 2 || current.isAiFilling) return

        _uiState.update {
            it.copy(
                isAiFilling = true,
                aiFillError = null,
                templateSuggestions = emptyList(),
            )
        }

        viewModelScope.launch {
            val result = container.exerciseAiAutofillService.suggestExercise(query, isSpanish)
            result.onSuccess { template ->
                applyTemplate(template, fromAi = true)
                _uiState.update { it.copy(isAiFilling = false) }
            }.onFailure { err ->
                val errorText = when ((err as? AiClientException)?.code) {
                    AiErrorCode.NETWORK, AiErrorCode.TIMEOUT -> UiText.Res(R.string.ex_edit_ai_err_network)
                    AiErrorCode.RATE_LIMIT -> UiText.Res(R.string.ex_edit_ai_err_rate_limit)
                    AiErrorCode.INVALID_KEY -> UiText.Res(R.string.ex_edit_ai_err_auth)
                    else -> UiText.Res(R.string.ex_edit_ai_err_generic)
                }
                _uiState.update {
                    it.copy(
                        isAiFilling = false,
                        aiFillError = errorText,
                    )
                }
            }
        }
    }

    fun dismissTemplateSuggestions() {
        _uiState.update { it.copy(templateSuggestions = emptyList()) }
    }

    fun setKind(kind: ExerciseKind) {
        _uiState.update { s ->
            val seededConfig = ModalityConfig.defaultFor(kind)?.let { def ->
                val cur = s.modalityConfig
                when (kind) {
                    ExerciseKind.TABATA -> cur.copy(
                        tabataWorkSeconds = cur.tabataWorkSeconds ?: def.tabataWorkSeconds,
                        tabataRestSeconds = cur.tabataRestSeconds ?: def.tabataRestSeconds,
                        tabataRounds = cur.tabataRounds ?: def.tabataRounds,
                    )
                    ExerciseKind.EMOM -> cur.copy(
                        emomIntervalSeconds = cur.emomIntervalSeconds ?: def.emomIntervalSeconds,
                        emomRounds = cur.emomRounds ?: def.emomRounds,
                        emomTargetReps = cur.emomTargetReps ?: def.emomTargetReps,
                    )
                    ExerciseKind.AMRAP -> cur.copy(
                        amrapDurationSeconds = cur.amrapDurationSeconds ?: def.amrapDurationSeconds,
                    )
                    ExerciseKind.ISOMETRIC_HOLD -> cur.copy(
                        holdTargetSeconds = cur.holdTargetSeconds ?: def.holdTargetSeconds,
                        holdPrepSeconds = cur.holdPrepSeconds ?: def.holdPrepSeconds,
                    )
                    ExerciseKind.REST_PAUSE -> cur.copy(
                        restPauseMiniRestSeconds = cur.restPauseMiniRestSeconds ?: def.restPauseMiniRestSeconds,
                        restPauseTargetMiniSets = cur.restPauseTargetMiniSets ?: def.restPauseTargetMiniSets,
                        restPauseRepThreshold = cur.restPauseRepThreshold ?: def.restPauseRepThreshold,
                    )
                    ExerciseKind.TEMPO -> cur.copy(
                        tempoEccentricSec = cur.tempoEccentricSec ?: def.tempoEccentricSec,
                        tempoBottomPauseSec = cur.tempoBottomPauseSec ?: def.tempoBottomPauseSec,
                        tempoConcentricSec = cur.tempoConcentricSec ?: def.tempoConcentricSec,
                        tempoTopPauseSec = cur.tempoTopPauseSec ?: def.tempoTopPauseSec,
                    )
                    else -> cur
                }
            } ?: s.modalityConfig
            val adjustedSets = when {
                s.isEditing -> s.defaultSetsText
                (kind.isTimedBlock || kind == ExerciseKind.REST_PAUSE) && s.defaultSetsText == "3" -> "1"
                !kind.isTimedBlock && kind != ExerciseKind.REST_PAUSE && s.defaultSetsText == "1" -> "3"
                else -> s.defaultSetsText
            }
            val nextPerSet = if (kind.isTimedBlock) false else s.perSetEnabled
            s.copy(
                kind = kind,
                modalityConfig = seededConfig,
                defaultSetsText = adjustedSets,
                perSetEnabled = nextPerSet,
            )
        }
    }

    fun setModalityConfig(config: ModalityConfig) {
        _uiState.update { it.copy(modalityConfig = config) }
    }

    fun toggleMuscle(muscle: MuscleGroup) {
        _uiState.update { s ->
            val next = if (muscle in s.muscleGroups) s.muscleGroups - muscle else s.muscleGroups + muscle
            s.copy(muscleGroups = next)
        }
    }

    fun toggleEquipment(eq: Equipment) {
        _uiState.update { s ->
            val next = if (eq in s.equipment) s.equipment - eq else s.equipment + eq
            s.copy(equipment = next)
        }
    }

    fun setUnilateral(value: Boolean) = _uiState.update { it.copy(unilateral = value) }
    fun setDefaultSets(value: String) {
        _uiState.update { s ->
            val count = value.toIntOrNull()?.coerceIn(1, 20)
            val rows = if (s.perSetEnabled && count != null) {
                resizeSetTargetRows(s, count)
            } else {
                s.setTargetRows
            }
            s.copy(defaultSetsText = value, setTargetRows = rows)
        }
    }

    fun setDefaultWeight(value: String) = _uiState.update { it.copy(defaultWeightText = value) }
    fun setDefaultReps(value: String) = _uiState.update { it.copy(defaultRepsText = value) }
    fun setDefaultTime(value: String) = _uiState.update { it.copy(defaultTimeText = value) }
    fun setDefaultDistance(value: String) = _uiState.update { it.copy(defaultDistanceText = value) }
    fun setDefaultRest(value: String) = _uiState.update { it.copy(defaultRestText = value) }
    fun setDefaultRir(value: String) = _uiState.update { it.copy(defaultRirText = value) }
    fun setWeightCountMode(mode: WeightCountMode) = _uiState.update { it.copy(weightCountMode = mode) }
    fun setWeightIncludesBar(value: Boolean) = _uiState.update { it.copy(weightIncludesBar = value) }
    fun setCustomBarWeight(value: String) = _uiState.update { it.copy(customBarWeightText = value) }
    fun setNotes(value: String) = _uiState.update { it.copy(notes = value) }

    fun togglePerSetEnabled(enabled: Boolean) {
        _uiState.update { s ->
            if (enabled) {
                val count = (s.defaultSetsText.toIntOrNull() ?: 3).coerceIn(1, 20)
                val seeded = if (s.setTargetRows.isEmpty()) {
                    List(count) {
                        SetTargetRowDraft(
                            weightText = s.defaultWeightText,
                            repsText = s.defaultRepsText,
                            timeText = s.defaultTimeText,
                            distanceText = s.defaultDistanceText,
                            rirText = s.defaultRirText,
                        )
                    }
                } else {
                    resizeSetTargetRows(s, count)
                }
                s.copy(perSetEnabled = true, setTargetRows = seeded)
            } else {
                s.copy(perSetEnabled = false)
            }
        }
    }

    fun updateSetTargetRow(index: Int, transform: (SetTargetRowDraft) -> SetTargetRowDraft) {
        _uiState.update { s ->
            val next = s.setTargetRows.toMutableList()
            if (index in next.indices) {
                next[index] = transform(next[index])
            }
            s.copy(setTargetRows = next)
        }
    }

    fun addAlternative(id: String) {
        _uiState.update { s ->
            if (id in s.alternativeIds) s else s.copy(alternativeIds = s.alternativeIds + id)
        }
    }

    fun removeAlternative(id: String) {
        _uiState.update { s ->
            s.copy(alternativeIds = s.alternativeIds.filterNot { it == id })
        }
    }

    fun addPhotoFromUri(uri: Uri) {
        viewModelScope.launch {
            val savedPath = container.imageStorageManager.importFromUri(uri) ?: return@launch
            pendingAddedImages += savedPath
            _uiState.update { it.copy(imagePaths = it.imagePaths + savedPath) }
        }
    }

    fun removePhoto(path: String) {
        if (pendingAddedImages.remove(path)) {
            viewModelScope.launch {
                container.imageStorageManager.deleteImages(listOf(path))
            }
        } else {
            pendingDeletedImages += path
        }
        _uiState.update { s ->
            s.copy(imagePaths = s.imagePaths.filterNot { it == path })
        }
    }

    override fun onCleared() {
        val orphans = pendingAddedImages.toList()
        if (orphans.isNotEmpty()) {
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                container.imageStorageManager.deleteImages(orphans)
            }
        }
        super.onCleared()
    }

    fun save(onSaved: (String) -> Unit) {
        val s = _uiState.value
        val trimmedName = s.name.trim()
        if (trimmedName.isEmpty()) {
            _uiState.update { it.copy(nameError = UiText.Res(R.string.ex_edit_name_required)) }
            return
        }
        _uiState.update { it.copy(isSaving = true) }

        viewModelScope.launch {
            val unit = s.settings.weightUnit
            val setsCount = s.defaultSetsText.trim().toIntOrNull()?.coerceIn(1, 20)

            val scalarWeightKg = if (s.kind.allowsOptionalWeight) {
                s.defaultWeightText.replace(',', '.').toDoubleOrNull()
                    ?.let { raw -> if (s.kind.usesBodyweight) raw else raw.coerceAtLeast(0.0) }
                    ?.let { UnitConverter.displayToKg(it, unit) }
            } else {
                null
            }
            val (repsMin, repsMax) = if (s.kind.requiresReps) {
                parseIntRange(s.defaultRepsText) ?: (null to null)
            } else {
                null to null
            }
            val scalarTime = if (s.kind.requiresTime) {
                s.defaultTimeText.trim().toIntOrNull()?.coerceAtLeast(0)
            } else {
                null
            }
            val scalarDistance = if (s.kind.requiresDistance) {
                s.defaultDistanceText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0)
            } else {
                null
            }
            val (rirMin, rirMax) = parseIntRange(s.defaultRirText) ?: (null to null)
            val restSec = s.defaultRestText.trim().toIntOrNull()?.coerceAtLeast(0)
            val customBarKg = if (s.equipment.any { it.usesBar }) {
                s.customBarWeightText.replace(',', '.').toDoubleOrNull()
                    ?.takeIf { it > 0.0 }
                    ?.let { UnitConverter.displayToKg(it, unit) }
            } else {
                null
            }

            val compiledSetTargets = if (s.perSetEnabled && s.setTargetRows.isNotEmpty()) {
                s.setTargetRows.map { row ->
                    val rWeight = if (s.kind.allowsOptionalWeight) {
                        row.weightText.replace(',', '.').toDoubleOrNull()
                            ?.let { raw -> if (s.kind.usesBodyweight) raw else raw.coerceAtLeast(0.0) }
                            ?.let { UnitConverter.displayToKg(it, unit) }
                    } else null
                    val (rMin, rMax) = if (s.kind.requiresReps) {
                        parseIntRange(row.repsText) ?: (null to null)
                    } else null to null
                    val rTime = if (s.kind.requiresTime) {
                        row.timeText.trim().toIntOrNull()?.coerceAtLeast(0)
                    } else null
                    val rDist = if (s.kind.requiresDistance) {
                        row.distanceText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0)
                    } else null
                    val (rRir, rRirMax) = parseIntRange(row.rirText) ?: (null to null)
                    SetTarget(
                        weightKg = rWeight,
                        reps = rMin,
                        repsMax = rMax,
                        timeSeconds = rTime,
                        distanceMeters = rDist,
                        rir = rRir,
                        rirMax = rRirMax,
                    )
                }
            } else {
                emptyList()
            }

            val firstTarget = compiledSetTargets.firstOrNull()
            val now = System.currentTimeMillis()
            val id = existingExercise?.id ?: UUID.randomUUID().toString()

            val entity = Exercise(
                id = id,
                name = trimmedName,
                kind = s.kind,
                modalityConfig = if (s.kind.hasModalityConfig) s.modalityConfig.takeUnless { it.isEmpty() } else null,
                muscleGroups = s.muscleGroups.toList(),
                equipment = s.equipment.toList(),
                unilateral = s.unilateral,
                alternativeIds = s.alternativeIds,
                notes = s.notes.trim(),
                imagePaths = s.imagePaths,
                defaultSets = if (s.perSetEnabled) compiledSetTargets.size else setsCount,
                defaultWeightKg = if (s.perSetEnabled) firstTarget?.weightKg else scalarWeightKg,
                defaultReps = if (s.perSetEnabled) firstTarget?.reps else repsMin,
                defaultRepsMax = if (s.perSetEnabled) firstTarget?.repsMax else repsMax,
                defaultTimeSeconds = if (s.perSetEnabled) firstTarget?.timeSeconds else scalarTime,
                defaultDistanceMeters = if (s.perSetEnabled) firstTarget?.distanceMeters else scalarDistance,
                defaultRir = if (s.perSetEnabled) firstTarget?.rir else rirMin,
                defaultRirMax = if (s.perSetEnabled) firstTarget?.rirMax else rirMax,
                defaultRestSeconds = restSec,
                defaultSetTargets = compiledSetTargets,
                weightCountMode = if (s.kind.allowsOptionalWeight) s.weightCountMode else WeightCountMode.TOTAL,
                weightIncludesBar = if (s.equipment.any { it.usesBar }) s.weightIncludesBar else true,
                customBarWeightKg = customBarKg,
                isArchived = existingExercise?.isArchived ?: false,
                createdAt = existingExercise?.createdAt ?: now,
                updatedAt = now,
            )

            container.exerciseRepository.upsert(entity)
            pendingAddedImages.clear()
            if (pendingDeletedImages.isNotEmpty()) {
                container.imageStorageManager.deleteImages(pendingDeletedImages.toList())
                pendingDeletedImages.clear()
            }
            onSaved(id)
        }
    }

    private fun resizeSetTargetRows(
        state: ExerciseEditUiState,
        newCount: Int,
    ): List<SetTargetRowDraft> {
        val current = state.setTargetRows
        if (current.size == newCount) return current
        return if (current.size > newCount) {
            current.take(newCount)
        } else {
            val template = current.lastOrNull() ?: SetTargetRowDraft(
                weightText = state.defaultWeightText,
                repsText = state.defaultRepsText,
                timeText = state.defaultTimeText,
                distanceText = state.defaultDistanceText,
                rirText = state.defaultRirText,
            )
            current + List(newCount - current.size) { template }
        }
    }

    companion object {
        fun factory(
            exerciseId: String?,
            templateId: String? = null,
            container: AppContainer,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ExerciseEditViewModel(exerciseId, templateId, container) as T
                }
            }
    }
}
