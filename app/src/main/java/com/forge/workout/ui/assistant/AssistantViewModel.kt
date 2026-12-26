package com.forge.workout.ui.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.data.ai.AiErrorCode
import com.forge.workout.data.ai.AssistantStatus
import com.forge.workout.data.ai.ChatMessage
import com.forge.workout.data.ai.Conversation
import com.forge.workout.data.ai.PendingToolApproval
import com.forge.workout.di.AppContainer
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class AssistantViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val controller = container.aiAssistantController

    val conversations: StateFlow<List<Conversation>> = controller.conversations
    val activeId: StateFlow<String?> = controller.activeId
    val activeConversation: StateFlow<Conversation?> = controller.activeConversation
    val messages: StateFlow<List<ChatMessage>> = controller.messages
    val status: StateFlow<AssistantStatus> = controller.status
    val error: StateFlow<AiErrorCode?> = controller.error
    val errorDetail: StateFlow<String?> = controller.errorDetail
    val iterationLimitHit: StateFlow<Boolean> = controller.iterationLimitHit
    val pendingToolApproval: StateFlow<PendingToolApproval?> = controller.pendingToolApproval
    val isOnline: StateFlow<Boolean> = container.networkMonitor.isOnline

    fun refreshConnectivity() {
        container.networkMonitor.refreshOnline()
    }

    fun send(text: String) {
        viewModelScope.launch {
            controller.send(text)
        }
    }

    fun startNewConversation() = controller.startNewConversation()
    fun selectConversation(id: String) = controller.selectConversation(id)
    fun deleteConversation(id: String) = controller.deleteConversation(id)
    fun dismissError() = controller.dismissError()
    fun resolveToolApproval(approved: Boolean) = controller.resolveToolApproval(approved)

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AssistantViewModel(container) as T
                }
            }
    }
}
