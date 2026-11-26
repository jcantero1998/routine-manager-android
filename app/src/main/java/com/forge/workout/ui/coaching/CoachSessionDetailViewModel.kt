package com.forge.workout.ui.coaching

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.R
import com.forge.workout.data.coaching.CoachNote
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.ui.i18n.UiText
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CoachSessionDetailUiState(
    val isLoading: Boolean = true,
    val session: WorkoutSessionWithDetails? = null,
    val notes: List<CoachNote> = emptyList(),
    val isAddingNote: Boolean = false,
    val deletingNoteIds: Set<String> = emptySet(),
    val error: UiText? = null,
)

class CoachSessionDetailViewModel(
    private val container: AppContainer,
    private val clientId: String,
    private val sessionId: String,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CoachSessionDetailUiState())
    val uiState: StateFlow<CoachSessionDetailUiState> = _uiState.asStateFlow()

    private val _statusMessage = MutableStateFlow<UiText?>(null)
    val statusMessage: StateFlow<UiText?> = _statusMessage.asStateFlow()

    init {
        refresh()
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            try {
                coroutineScope {
                    val snapDef = async { container.coachingApi.loadClientData(clientId) }
                    val notesDef = async { container.coachingApi.listNotes(clientId, sessionId = sessionId) }

                    val session = snapDef.await().sessions.firstOrNull { it.session.id == sessionId }
                    if (session == null) {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            session = null,
                            error = UiText.Res(R.string.coach_session_not_found),
                        )
                    } else {
                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            session = session,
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

    fun addNote(body: String) {
        if (_uiState.value.isAddingNote) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isAddingNote = true)
            try {
                val created = container.coachingApi.createNote(clientId, sessionId = sessionId, body = body)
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

    fun deleteNote(noteId: String) {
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

    companion object {
        fun factory(
            container: AppContainer,
            clientId: String,
            sessionId: String,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return CoachSessionDetailViewModel(container, clientId, sessionId) as T
                }
            }
    }
}
