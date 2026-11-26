package com.forge.workout.ui.coaching

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.data.coaching.AppView
import com.forge.workout.data.coaching.CoachClientView
import com.forge.workout.data.coaching.CoachingRealtimeEvent
import com.forge.workout.di.AppContainer
import com.forge.workout.ui.i18n.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CoachClientsUiState(
    val isLoading: Boolean = true,
    val clients: List<CoachClientView> = emptyList(),
    val error: UiText? = null,
)

class CoachClientsViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CoachClientsUiState())
    val uiState: StateFlow<CoachClientsUiState> = _uiState.asStateFlow()

    init {
        refresh()
        viewModelScope.launch {
            container.coachingRealtimeClient.events.collect { event ->
                if (event is CoachingRealtimeEvent.RelationshipsChanged) {
                    refresh()
                }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            try {
                val clients = container.coachingApi.listMyClients()
                _uiState.value = CoachClientsUiState(
                    isLoading = false,
                    clients = clients,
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

    fun switchToAthleteMode() {
        container.appModeManager.setAppView(AppView.CLIENT)
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return CoachClientsViewModel(container) as T
                }
            }
    }
}
