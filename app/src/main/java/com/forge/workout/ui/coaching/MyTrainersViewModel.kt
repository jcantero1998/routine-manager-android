package com.forge.workout.ui.coaching

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.R
import com.forge.workout.data.coaching.AllowEditCategory
import com.forge.workout.data.coaching.ClientTrainerView
import com.forge.workout.data.coaching.CoachingException
import com.forge.workout.data.coaching.CoachingRealtimeEvent
import com.forge.workout.data.coaching.ShareCategory
import com.forge.workout.di.AppContainer
import com.forge.workout.ui.i18n.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class MyTrainersUiState(
    val isLoading: Boolean = true,
    val trainers: List<ClientTrainerView> = emptyList(),
    val error: UiText? = null,
    val mutatingIds: Set<String> = emptySet(),
)

class MyTrainersViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MyTrainersUiState())
    val uiState: StateFlow<MyTrainersUiState> = _uiState.asStateFlow()

    private val _statusMessage = MutableStateFlow<UiText?>(null)
    val statusMessage: StateFlow<UiText?> = _statusMessage.asStateFlow()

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

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            try {
                val list = container.coachingApi.listMyTrainers()
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    trainers = list,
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

    fun setShareFlag(relationshipId: String, category: ShareCategory, enabled: Boolean) {
        val currentList = _uiState.value.trainers
        val target = currentList.firstOrNull { it.relationship.id == relationshipId } ?: return
        if (relationshipId in _uiState.value.mutatingIds) return

        val nextScope = target.relationship.shareScope.withReadFlag(category, enabled)
        applyOptimisticScope(relationshipId, nextScope, currentList, addMutating = true)

        viewModelScope.launch {
            try {
                val updatedRel = container.coachingApi.updateShareScope(relationshipId, nextScope)
                _uiState.value = _uiState.value.copy(
                    trainers = _uiState.value.trainers.map {
                        if (it.relationship.id == relationshipId) it.copy(relationship = updatedRel) else it
                    },
                    mutatingIds = _uiState.value.mutatingIds - relationshipId,
                )
            } catch (e: CoachingException) {
                _uiState.value = _uiState.value.copy(
                    trainers = currentList,
                    mutatingIds = _uiState.value.mutatingIds - relationshipId,
                )
                _statusMessage.value = e.code.toUiText()
            } catch (_: Throwable) {
                _uiState.value = _uiState.value.copy(
                    trainers = currentList,
                    mutatingIds = _uiState.value.mutatingIds - relationshipId,
                )
                _statusMessage.value = UiText.Res(R.string.my_trainers_scope_update_failed)
            }
        }
    }

    fun setAllowEditFlag(relationshipId: String, category: AllowEditCategory, enabled: Boolean) {
        val currentList = _uiState.value.trainers
        val target = currentList.firstOrNull { it.relationship.id == relationshipId } ?: return
        if (relationshipId in _uiState.value.mutatingIds) return

        val nextScope = target.relationship.shareScope.withAllowEditFlag(category, enabled)
        if (nextScope == target.relationship.shareScope) return
        applyOptimisticScope(relationshipId, nextScope, currentList, addMutating = true)

        viewModelScope.launch {
            try {
                val updatedRel = container.coachingApi.updateShareScope(relationshipId, nextScope)
                _uiState.value = _uiState.value.copy(
                    trainers = _uiState.value.trainers.map {
                        if (it.relationship.id == relationshipId) it.copy(relationship = updatedRel) else it
                    },
                    mutatingIds = _uiState.value.mutatingIds - relationshipId,
                )
            } catch (_: Throwable) {
                _uiState.value = _uiState.value.copy(
                    trainers = currentList,
                    mutatingIds = _uiState.value.mutatingIds - relationshipId,
                )
                _statusMessage.value = UiText.Res(R.string.my_trainers_scope_update_failed)
            }
        }
    }

    fun endRelationship(relationshipId: String) {
        val currentList = _uiState.value.trainers
        if (relationshipId in _uiState.value.mutatingIds) return

        _uiState.value = _uiState.value.copy(
            trainers = currentList.filterNot { it.relationship.id == relationshipId },
            mutatingIds = _uiState.value.mutatingIds + relationshipId,
        )
        viewModelScope.launch {
            try {
                container.coachingApi.endRelationship(relationshipId)
                _uiState.value = _uiState.value.copy(
                    mutatingIds = _uiState.value.mutatingIds - relationshipId,
                )
                _statusMessage.value = UiText.Res(R.string.my_trainers_end_success)
            } catch (_: Throwable) {
                _uiState.value = _uiState.value.copy(
                    trainers = currentList,
                    mutatingIds = _uiState.value.mutatingIds - relationshipId,
                )
                _statusMessage.value = UiText.Res(R.string.my_trainers_end_failed)
            }
        }
    }

    private fun applyOptimisticScope(
        relationshipId: String,
        nextScope: com.forge.workout.data.coaching.ShareScope,
        base: List<ClientTrainerView>,
        addMutating: Boolean,
    ) {
        _uiState.value = _uiState.value.copy(
            trainers = base.map { view ->
                if (view.relationship.id == relationshipId) {
                    view.copy(relationship = view.relationship.copy(shareScope = nextScope))
                } else {
                    view
                }
            },
            mutatingIds = if (addMutating) _uiState.value.mutatingIds + relationshipId else _uiState.value.mutatingIds,
        )
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MyTrainersViewModel(container) as T
                }
            }
    }
}
