package com.forge.workout.ui.coaching

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.R
import com.forge.workout.data.coaching.ClientDataSnapshot
import com.forge.workout.data.coaching.CoachClientView
import com.forge.workout.data.coaching.CoachNote
import com.forge.workout.data.coaching.CoachingRealtimeEvent
import com.forge.workout.data.coaching.RelationshipStatus
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.Exercise
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.RoutineWithExercises
import com.forge.workout.ui.i18n.UiText
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class CoachClientSection {
    OVERVIEW,
    ROUTINES,
    EXERCISES,
    MESOCYCLES,
    SESSIONS,
    METRICS,
}

data class CoachClientDetailUiState(
    val isLoading: Boolean = true,
    val client: CoachClientView? = null,
    val snapshot: ClientDataSnapshot = ClientDataSnapshot(),
    val notes: List<CoachNote> = emptyList(),
    val isAddingNote: Boolean = false,
    val deletingNoteIds: Set<String> = emptySet(),
    val isMutatingRelationship: Boolean = false,
    val isSavingCatalog: Boolean = false,
    val error: UiText? = null,
)

class CoachClientDetailViewModel(
    private val container: AppContainer,
    private val clientId: String,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CoachClientDetailUiState())
    val uiState: StateFlow<CoachClientDetailUiState> = _uiState.asStateFlow()

    private val _statusMessage = MutableStateFlow<UiText?>(null)
    val statusMessage: StateFlow<UiText?> = _statusMessage.asStateFlow()

    init {
        refresh()
        container.coachingRealtimeClient.watchClient(clientId)
        viewModelScope.launch {
            container.coachingRealtimeClient.events.collect { event ->
                when (event) {
                    is CoachingRealtimeEvent.RelationshipsChanged -> refresh()
                    is CoachingRealtimeEvent.NotesChanged ->
                        if (event.clientId == null || event.clientId == clientId) refresh()
                    is CoachingRealtimeEvent.ClientDataChanged ->
                        if (event.clientId == clientId) refresh()
                    is CoachingRealtimeEvent.InvitationsChanged -> Unit
                }
            }
        }
    }

    override fun onCleared() {
        container.coachingRealtimeClient.watchClient(null)
        super.onCleared()
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            try {
                coroutineScope {
                    val clientsDef = async { container.coachingApi.listMyClients() }
                    val snapshotDef = async { container.coachingApi.loadClientData(clientId) }
                    val notesDef = async { container.coachingApi.listNotes(clientId, sessionId = null) }

                    val client = clientsDef.await().firstOrNull { it.relationship.clientUserId == clientId }
                    if (client == null) {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            client = null,
                            error = UiText.Res(R.string.coach_client_not_found),
                        )
                    } else {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            client = client,
                            snapshot = snapshotDef.await(),
                            notes = notesDef.await(),
                            error = null,
                        )
                    }
                }
            } catch (t: Throwable) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = t.toCoachingUiText(),
                )
            }
        }
    }

    fun togglePauseResume() {
        val current = _uiState.value.client ?: return
        if (_uiState.value.isMutatingRelationship) return
        val nextStatus = if (current.relationship.status == RelationshipStatus.PAUSED) {
            RelationshipStatus.ACTIVE
        } else {
            RelationshipStatus.PAUSED
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isMutatingRelationship = true)
            try {
                val updated = container.coachingApi.updateRelationshipStatus(current.relationship.id, nextStatus)
                _uiState.value = _uiState.value.copy(
                    client = current.copy(relationship = updated),
                    isMutatingRelationship = false,
                )
                _statusMessage.value = UiText.Res(
                    if (nextStatus == RelationshipStatus.PAUSED) {
                        R.string.coach_client_paused_toast
                    } else {
                        R.string.coach_client_resumed_toast
                    },
                )
            } catch (t: Throwable) {
                _uiState.value = _uiState.value.copy(isMutatingRelationship = false)
                _statusMessage.value = t.toCoachingUiText()
            }
        }
    }

    fun endRelationship(onEnded: () -> Unit) {
        val current = _uiState.value.client ?: return
        if (_uiState.value.isMutatingRelationship) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isMutatingRelationship = true)
            try {
                container.coachingApi.endRelationship(current.relationship.id)
                _uiState.value = _uiState.value.copy(isMutatingRelationship = false)
                onEnded()
            } catch (t: Throwable) {
                _uiState.value = _uiState.value.copy(isMutatingRelationship = false)
                _statusMessage.value = t.toCoachingUiText()
            }
        }
    }

    fun addGeneralNote(body: String) {
        if (_uiState.value.isAddingNote) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isAddingNote = true)
            try {
                val created = container.coachingApi.createNote(clientId, sessionId = null, body = body)
                _uiState.value = _uiState.value.copy(
                    isAddingNote = false,
                    notes = listOf(created) + _uiState.value.notes,
                )
                _statusMessage.value = UiText.Res(R.string.coach_notes_added_toast)
            } catch (t: Throwable) {
                _uiState.value = _uiState.value.copy(isAddingNote = false)
                _statusMessage.value = t.toCoachingUiText()
            }
        }
    }

    fun deleteGeneralNote(noteId: String) {
        val previous = _uiState.value.notes
        if (noteId in _uiState.value.deletingNoteIds) return
        _uiState.value = _uiState.value.copy(
            notes = previous.filterNot { it.id == noteId },
            deletingNoteIds = _uiState.value.deletingNoteIds + noteId,
        )
        viewModelScope.launch {
            try {
                container.coachingApi.deleteNote(noteId)
                _uiState.value = _uiState.value.copy(
                    deletingNoteIds = _uiState.value.deletingNoteIds - noteId,
                )
            } catch (t: Throwable) {
                _uiState.value = _uiState.value.copy(
                    notes = previous,
                    deletingNoteIds = _uiState.value.deletingNoteIds - noteId,
                )
                _statusMessage.value = t.toCoachingUiText()
            }
        }
    }

    // -------------------------------------------------------------------------
    // Trainer-managed Routines CRUD
    // -------------------------------------------------------------------------

    fun saveRoutine(routine: RoutineWithExercises, isNew: Boolean, onDone: () -> Unit = {}) {
        if (_uiState.value.isSavingCatalog) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSavingCatalog = true)
            try {
                val saved = if (isNew) {
                    container.coachingApi.createClientRoutine(clientId, routine)
                } else {
                    container.coachingApi.updateClientRoutine(clientId, routine)
                }
                val snap = _uiState.value.snapshot
                val updatedList = if (isNew) {
                    snap.routines + saved
                } else {
                    snap.routines.map { if (it.routine.id == saved.routine.id) saved else it }
                }
                _uiState.value = _uiState.value.copy(
                    isSavingCatalog = false,
                    snapshot = snap.copy(routines = updatedList),
                )
                _statusMessage.value = UiText.Res(R.string.coach_catalog_saved_toast)
                onDone()
            } catch (t: Throwable) {
                _uiState.value = _uiState.value.copy(isSavingCatalog = false)
                _statusMessage.value = t.toCoachingUiText()
            }
        }
    }

    fun toggleArchiveRoutine(routine: RoutineWithExercises) {
        val toggled = routine.copy(
            routine = routine.routine.copy(
                isArchived = !routine.routine.isArchived,
                updatedAt = System.currentTimeMillis(),
            ),
        )
        saveRoutine(toggled, isNew = false)
    }

    fun deleteRoutine(routine: RoutineWithExercises) {
        val previous = _uiState.value.snapshot
        _uiState.value = _uiState.value.copy(
            snapshot = previous.copy(
                routines = previous.routines.filterNot { it.routine.id == routine.routine.id },
            ),
        )
        viewModelScope.launch {
            try {
                container.coachingApi.deleteClientRoutine(clientId, routine)
                _statusMessage.value = UiText.Res(R.string.coach_catalog_deleted_toast)
            } catch (t: Throwable) {
                _uiState.value = _uiState.value.copy(snapshot = previous)
                _statusMessage.value = t.toCoachingUiText()
            }
        }
    }

    // -------------------------------------------------------------------------
    // Trainer-managed Exercises CRUD
    // -------------------------------------------------------------------------

    fun saveExercise(exercise: Exercise, isNew: Boolean, onDone: () -> Unit = {}) {
        if (_uiState.value.isSavingCatalog) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSavingCatalog = true)
            try {
                val saved = if (isNew) {
                    container.coachingApi.createClientExercise(clientId, exercise)
                } else {
                    container.coachingApi.updateClientExercise(clientId, exercise)
                }
                val snap = _uiState.value.snapshot
                val updatedList = if (isNew) {
                    snap.exercises + saved
                } else {
                    snap.exercises.map { if (it.id == saved.id) saved else it }
                }
                _uiState.value = _uiState.value.copy(
                    isSavingCatalog = false,
                    snapshot = snap.copy(exercises = updatedList),
                )
                _statusMessage.value = UiText.Res(R.string.coach_catalog_saved_toast)
                onDone()
            } catch (t: Throwable) {
                _uiState.value = _uiState.value.copy(isSavingCatalog = false)
                _statusMessage.value = t.toCoachingUiText()
            }
        }
    }

    fun toggleArchiveExercise(exercise: Exercise) {
        saveExercise(
            exercise.copy(
                isArchived = !exercise.isArchived,
                updatedAt = System.currentTimeMillis(),
            ),
            isNew = false,
        )
    }

    fun deleteExercise(exercise: Exercise) {
        val previous = _uiState.value.snapshot
        _uiState.value = _uiState.value.copy(
            snapshot = previous.copy(
                exercises = previous.exercises.filterNot { it.id == exercise.id },
            ),
        )
        viewModelScope.launch {
            try {
                container.coachingApi.deleteClientExercise(clientId, exercise)
                _statusMessage.value = UiText.Res(R.string.coach_catalog_deleted_toast)
            } catch (t: Throwable) {
                _uiState.value = _uiState.value.copy(snapshot = previous)
                _statusMessage.value = t.toCoachingUiText()
            }
        }
    }

    // -------------------------------------------------------------------------
    // Trainer-managed Mesocycles CRUD & Reorder
    // -------------------------------------------------------------------------

    fun saveMesocycle(mesocycle: Mesocycle, isNew: Boolean, onDone: () -> Unit = {}) {
        if (_uiState.value.isSavingCatalog) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSavingCatalog = true)
            try {
                val saved = if (isNew) {
                    container.coachingApi.createClientMesocycle(clientId, mesocycle)
                } else {
                    container.coachingApi.updateClientMesocycle(clientId, mesocycle)
                }
                val snap = _uiState.value.snapshot
                val updatedList = if (isNew) {
                    snap.mesocycles + saved
                } else {
                    snap.mesocycles.map { if (it.id == saved.id) saved else it }
                }
                _uiState.value = _uiState.value.copy(
                    isSavingCatalog = false,
                    snapshot = snap.copy(mesocycles = updatedList),
                )
                _statusMessage.value = UiText.Res(R.string.coach_catalog_saved_toast)
                onDone()
            } catch (t: Throwable) {
                _uiState.value = _uiState.value.copy(isSavingCatalog = false)
                _statusMessage.value = t.toCoachingUiText()
            }
        }
    }

    fun toggleArchiveMesocycle(mesocycle: Mesocycle) {
        saveMesocycle(
            mesocycle.copy(
                isArchived = !mesocycle.isArchived,
                updatedAt = System.currentTimeMillis(),
            ),
            isNew = false,
        )
    }

    fun deleteMesocycle(mesocycle: Mesocycle) {
        val previous = _uiState.value.snapshot
        _uiState.value = _uiState.value.copy(
            snapshot = previous.copy(
                mesocycles = previous.mesocycles.filterNot { it.id == mesocycle.id },
            ),
        )
        viewModelScope.launch {
            try {
                container.coachingApi.deleteClientMesocycle(clientId, mesocycle)
                _statusMessage.value = UiText.Res(R.string.coach_catalog_deleted_toast)
            } catch (t: Throwable) {
                _uiState.value = _uiState.value.copy(snapshot = previous)
                _statusMessage.value = t.toCoachingUiText()
            }
        }
    }

    fun moveMesocycle(mesocycleId: String, delta: Int, showArchived: Boolean) {
        val previousSnapshot = _uiState.value.snapshot
        val allSorted = previousSnapshot.mesocycles.sortedWith(
            compareBy<Mesocycle> { it.sortOrder }.thenBy { it.name.lowercase() },
        )
        val visible = allSorted.filter { showArchived || !it.isArchived }.toMutableList()
        val oldIdx = visible.indexOfFirst { it.id == mesocycleId }
        val newIdx = oldIdx + delta
        if (oldIdx < 0 || newIdx !in visible.indices) return

        val moved = visible.removeAt(oldIdx)
        visible.add(newIdx, moved)

        val visibleIds = visible.mapTo(mutableSetOf()) { it.id }
        var cursor = 0
        val merged = allSorted.map { item ->
            if (item.id in visibleIds) visible[cursor++] else item
        }
        val now = System.currentTimeMillis()
        val reindexed = merged.mapIndexed { idx, meso ->
            meso.copy(sortOrder = idx, updatedAt = now)
        }
        val prevById = previousSnapshot.mesocycles.associateBy { it.id }
        val changed = reindexed.filter { prevById[it.id]?.sortOrder != it.sortOrder }
        if (changed.isEmpty()) return

        _uiState.value = _uiState.value.copy(
            snapshot = previousSnapshot.copy(mesocycles = reindexed),
        )
        viewModelScope.launch {
            try {
                container.coachingApi.reorderClientMesocycles(clientId, changed)
            } catch (t: Throwable) {
                _uiState.value = _uiState.value.copy(snapshot = previousSnapshot)
                _statusMessage.value = t.toCoachingUiText()
            }
        }
    }

    companion object {
        fun factory(container: AppContainer, clientId: String): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return CoachClientDetailViewModel(container, clientId) as T
                }
            }
    }
}
