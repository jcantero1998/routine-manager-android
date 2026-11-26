package com.forge.workout.ui.coaching

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.R
import com.forge.workout.data.coaching.AppView
import com.forge.workout.data.coaching.CoachingInvitation
import com.forge.workout.data.coaching.CoachingRealtimeEvent
import com.forge.workout.di.AppContainer
import com.forge.workout.ui.i18n.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CoachInvitationsUiState(
    val isLoading: Boolean = true,
    val isCreating: Boolean = false,
    val invitations: List<CoachingInvitation> = emptyList(),
    val selectedExpiryDays: Int = 14,
    val selectedMaxUses: Int = 1,
    val error: UiText? = null,
    val revokingIds: Set<String> = emptySet(),
)

class CoachInvitationsViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CoachInvitationsUiState())
    val uiState: StateFlow<CoachInvitationsUiState> = _uiState.asStateFlow()

    private val _statusMessage = MutableStateFlow<UiText?>(null)
    val statusMessage: StateFlow<UiText?> = _statusMessage.asStateFlow()

    init {
        refresh()
        viewModelScope.launch {
            container.coachingRealtimeClient.events.collect { event ->
                if (event is CoachingRealtimeEvent.InvitationsChanged) {
                    refresh()
                }
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun selectExpiryDays(days: Int) {
        _uiState.value = _uiState.value.copy(selectedExpiryDays = days)
    }

    fun selectMaxUses(maxUses: Int) {
        _uiState.value = _uiState.value.copy(selectedMaxUses = maxUses)
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            try {
                val list = container.coachingApi.listMyInvitations()
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    invitations = list,
                    error = null,
                )
            } catch (t: Throwable) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = t.toCoachingUiText(),
                )
            }
        }
    }

    fun createInvitation() {
        val current = _uiState.value
        if (current.isCreating) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isCreating = true)
            try {
                val created = container.coachingApi.createInvitation(
                    expiresInDays = current.selectedExpiryDays,
                    maxUses = current.selectedMaxUses,
                )
                _uiState.value = _uiState.value.copy(
                    isCreating = false,
                    invitations = listOf(created) + _uiState.value.invitations,
                )
                _statusMessage.value = UiText.Res(R.string.coach_invite_created_toast)
            } catch (t: Throwable) {
                _uiState.value = _uiState.value.copy(isCreating = false)
                _statusMessage.value = t.toCoachingUiText()
            }
        }
    }

    fun revokeInvitation(invitationId: String) {
        val previous = _uiState.value.invitations
        if (invitationId in _uiState.value.revokingIds) return
        _uiState.value = _uiState.value.copy(
            invitations = previous.filterNot { it.id == invitationId },
            revokingIds = _uiState.value.revokingIds + invitationId,
        )
        viewModelScope.launch {
            try {
                container.coachingApi.revokeInvitation(invitationId)
                _uiState.value = _uiState.value.copy(
                    revokingIds = _uiState.value.revokingIds - invitationId,
                )
                _statusMessage.value = UiText.Res(R.string.coach_invite_revoked_toast)
            } catch (t: Throwable) {
                _uiState.value = _uiState.value.copy(
                    invitations = previous,
                    revokingIds = _uiState.value.revokingIds - invitationId,
                )
                _statusMessage.value = t.toCoachingUiText()
            }
        }
    }

    fun switchToAthleteMode() {
        container.appModeManager.setAppView(AppView.CLIENT)
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return CoachInvitationsViewModel(container) as T
                }
            }
    }
}
