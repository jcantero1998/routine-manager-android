package com.forge.workout.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.R
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.Side
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.util.UnitConverter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

data class LogPastSetDraft(
    val id: String = UUID.randomUUID().toString(),
    val setType: SetType = SetType.WORKING,
    val side: Side = Side.BOTH,
    val weightText: String = "",
    val repsText: String = "",
    val timeText: String = "",
    val distanceText: String = "",
)

data class LogPastEntryDraft(
    val localId: String = UUID.randomUUID().toString(),
    val exercise: Exercise,
    val sets: List<LogPastSetDraft>,
)

data class LogPastUiState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val routines: List<RoutineWithExercises> = emptyList(),
    val allExercises: List<Exercise> = emptyList(),
    val selectedRoutineId: String? = null,
    val title: String = "",
    val date: LocalDate = LocalDate.now(),
    val startHour: Int = 9,
    val startMinute: Int = 0,
    val durationText: String = "45",
    val notes: String = "",
    val entries: List<LogPastEntryDraft> = emptyList(),
    val settings: AppSettings = AppSettings(),
)

class LogPastWorkoutViewModel(
    private val initialRoutineId: String?,
    private val container: AppContainer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LogPastUiState())
    val uiState: StateFlow<LogPastUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val settings = container.settingsRepository.getSettings()
            val exercises = container.exerciseRepository.getAll().filterNot { it.isArchived }
            val allRoutines = container.routineRepository.getAllWithExercises()
            val activeRoutines = allRoutines.filterNot { it.routine.isArchived }
            val initialRoutine = initialRoutineId?.let { id ->
                allRoutines.firstOrNull { it.routine.id == id } ?: container.routineRepository.getWithExercises(id)
            }
            val pickerRoutines = if (initialRoutine != null && activeRoutines.none { it.routine.id == initialRoutine.routine.id }) {
                listOf(initialRoutine) + activeRoutines
            } else {
                activeRoutines
            }

            val nowTime = LocalTime.now().minusMinutes(45)
            _uiState.value = LogPastUiState(
                isLoading = false,
                routines = pickerRoutines,
                allExercises = exercises,
                selectedRoutineId = initialRoutine?.routine?.id,
                title = initialRoutine?.routine?.name.orEmpty(),
                date = LocalDate.now(),
                startHour = nowTime.hour,
                startMinute = (nowTime.minute / 5) * 5,
                durationText = "45",
                entries = initialRoutine?.let { buildDraftEntriesFromRoutine(it, settings.weightUnit) }.orEmpty(),
                settings = settings,
            )
        }
    }

    fun selectRoutine(routineId: String?) {
        val state = _uiState.value
        val unit = state.settings.weightUnit
        if (routineId == null) {
            _uiState.update { it.copy(selectedRoutineId = null) }
            return
        }
        val match = state.routines.firstOrNull { it.routine.id == routineId } ?: return
        _uiState.update {
            it.copy(
                selectedRoutineId = match.routine.id,
                title = match.routine.name,
                entries = buildDraftEntriesFromRoutine(match, unit),
            )
        }
    }

    fun setTitle(value: String) {
        _uiState.update { it.copy(title = value) }
    }

    fun setDate(date: LocalDate) {
        _uiState.update { it.copy(date = date) }
    }

    fun setStartTime(hour: Int, minute: Int) {
        _uiState.update { it.copy(startHour = hour, startMinute = minute) }
    }

    fun setDurationText(raw: String) {
        _uiState.update { it.copy(durationText = raw.filter { ch -> ch.isDigit() }.take(4)) }
    }

    fun setNotes(value: String) {
        _uiState.update { it.copy(notes = value) }
    }

    fun addExercises(picked: List<Exercise>) {
        val unit = _uiState.value.settings.weightUnit
        _uiState.update { cur ->
            val added = picked.map { ex ->
                LogPastEntryDraft(
                    exercise = ex,
                    sets = listOf(defaultSetDraft(ex, unit)),
                )
            }
            cur.copy(entries = cur.entries + added)
        }
    }

    fun removeEntry(localId: String) {
        _uiState.update { cur ->
            cur.copy(entries = cur.entries.filterNot { it.localId == localId })
        }
    }

    fun addSet(entryLocalId: String) {
        _uiState.update { cur ->
            cur.copy(
                entries = cur.entries.map { entry ->
                    if (entry.localId != entryLocalId) entry
                    else {
                        val last = entry.sets.lastOrNull() ?: defaultSetDraft(entry.exercise, cur.settings.weightUnit)
                        entry.copy(sets = entry.sets + last.copy(id = UUID.randomUUID().toString()))
                    }
                },
            )
        }
    }

    fun removeSet(entryLocalId: String, setId: String) {
        _uiState.update { cur ->
            cur.copy(
                entries = cur.entries.map { entry ->
                    if (entry.localId != entryLocalId) entry
                    else entry.copy(sets = entry.sets.filterNot { it.id == setId })
                },
            )
        }
    }

    fun updateSetDraft(entryLocalId: String, updated: LogPastSetDraft) {
        _uiState.update { cur ->
            cur.copy(
                entries = cur.entries.map { entry ->
                    if (entry.localId != entryLocalId) entry
                    else entry.copy(
                        sets = entry.sets.map { if (it.id == updated.id) updated else it },
                    )
                },
            )
        }
    }

    fun saveWorkout(onSaved: (sessionId: String) -> Unit) {
        val cur = _uiState.value
        if (cur.isSaving || cur.entries.isEmpty()) return
        _uiState.update { it.copy(isSaving = true) }

        viewModelScope.launch {
            val zone = ZoneId.systemDefault()
            val startedAt = cur.date
                .atTime(cur.startHour.coerceIn(0, 23), cur.startMinute.coerceIn(0, 59))
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
            val parsedMins = (cur.durationText.toIntOrNull() ?: 45).coerceIn(1, 1440)
            val durationMs = parsedMins * 60_000L
            val endedAt = startedAt + durationMs
            val now = System.currentTimeMillis()
            val sessionId = UUID.randomUUID().toString()
            val unit = cur.settings.weightUnit

            val session = WorkoutSession(
                id = sessionId,
                routineId = cur.selectedRoutineId,
                routineNameSnapshot = cur.title.trim().ifBlank {
                    container.localizedContext(cur.settings.language).getString(R.string.log_past_default_title)
                },
                status = SessionStatus.COMPLETED,
                startedAt = startedAt,
                endedAt = endedAt,
                notes = cur.notes.trim(),
                createdAt = now,
                updatedAt = now,
            )

            val entriesWithSets = cur.entries.mapIndexed { entryIdx, draft ->
                val ex = draft.exercise
                val entryId = UUID.randomUUID().toString()
                val sessionEntry = SessionEntry(
                    id = entryId,
                    sessionId = sessionId,
                    exerciseId = ex.id,
                    position = entryIdx,
                    exerciseNameSnapshot = ex.name,
                    exerciseKindSnapshot = ex.kind,
                    unilateralSnapshot = ex.unilateral,
                    weightCountModeSnapshot = ex.weightCountMode,
                    weightIncludesBarSnapshot = ex.weightIncludesBar,
                    barWeightKgSnapshot = ex.customBarWeightKg,
                    defaultRestSecondsSnapshot = ex.defaultRestSeconds,
                    modalityConfig = ex.modalityConfig,
                )
                val loggedSets = draft.sets.mapIndexed { setIdx, s ->
                    val wKg = if (ex.kind.allowsOptionalWeight) {
                        s.weightText.trim().replace(',', '.').toDoubleOrNull()
                            ?.let { w -> if (ex.kind.usesBodyweight) w else w.coerceAtLeast(0.0) }
                            ?.let { UnitConverter.displayToKg(it, unit) }
                    } else null
                    val r = if (ex.kind.tracksRepsOrRounds) s.repsText.trim().toIntOrNull()?.coerceAtLeast(0) else null
                    val t = if (ex.kind.tracksDuration) s.timeText.trim().toIntOrNull()?.coerceAtLeast(0) else null
                    val d = if (ex.kind.requiresDistance) {
                        s.distanceText.trim().replace(',', '.').toDoubleOrNull()
                    } else null
                    LoggedSet(
                        id = UUID.randomUUID().toString(),
                        sessionEntryId = entryId,
                        position = setIdx,
                        setType = s.setType,
                        side = if (ex.unilateral) s.side else Side.BOTH,
                        weightKg = wKg,
                        reps = r,
                        timeSeconds = t,
                        distanceMeters = d,
                        completedAt = endedAt,
                    )
                }
                SessionEntryWithSets(entry = sessionEntry, sets = loggedSets)
            }

            container.workoutRepository.saveFullSession(
                WorkoutSessionWithDetails(session = session, entries = entriesWithSets),
            )
            _uiState.update { it.copy(isSaving = false) }
            onSaved(sessionId)
        }
    }

    private fun buildDraftEntriesFromRoutine(
        routine: RoutineWithExercises,
        unit: WeightUnit,
    ): List<LogPastEntryDraft> {
        return routine.items.map { item ->
            val ex = item.exercise
            val rx = item.prescription
            val setCount = rx.targetSets.coerceIn(1, 20)
            val sets = (0 until setCount).map { idx ->
                val perSet = rx.setTargets.getOrNull(idx)
                val wKg = perSet?.weightKg ?: rx.targetWeightKg ?: ex.defaultWeightKg
                val reps = perSet?.reps ?: rx.targetReps ?: ex.defaultReps
                val time = perSet?.timeSeconds ?: rx.targetTimeSeconds ?: ex.defaultTimeSeconds
                val dist = perSet?.distanceMeters ?: rx.targetDistanceMeters ?: ex.defaultDistanceMeters
                LogPastSetDraft(
                    side = if (ex.unilateral) Side.LEFT else Side.BOTH,
                    weightText = wKg?.let { UnitConverter.formatDecimal(UnitConverter.kgToDisplay(it, unit), 1) }.orEmpty(),
                    repsText = reps?.toString().orEmpty(),
                    timeText = time?.toString().orEmpty(),
                    distanceText = dist?.let { UnitConverter.formatDecimal(it, 2) }.orEmpty(),
                )
            }
            LogPastEntryDraft(exercise = ex, sets = sets)
        }
    }

    private fun defaultSetDraft(ex: Exercise, unit: WeightUnit): LogPastSetDraft {
        return LogPastSetDraft(
            side = if (ex.unilateral) Side.LEFT else Side.BOTH,
            weightText = ex.defaultWeightKg?.let {
                UnitConverter.formatDecimal(UnitConverter.kgToDisplay(it, unit), 1)
            }.orEmpty(),
            repsText = ex.defaultReps?.toString().orEmpty(),
            timeText = ex.defaultTimeSeconds?.toString().orEmpty(),
            distanceText = ex.defaultDistanceMeters?.let { UnitConverter.formatDecimal(it, 2) }.orEmpty(),
        )
    }

    companion object {
        fun factory(initialRoutineId: String?, container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return LogPastWorkoutViewModel(initialRoutineId, container) as T
                }
            }
    }
}
