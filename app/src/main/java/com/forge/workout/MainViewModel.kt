package com.forge.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.R
import com.forge.workout.data.auth.AuthCallbackOutcome
import com.forge.workout.data.coaching.InviteTokenParser
import com.forge.workout.di.AppContainer
import com.forge.workout.domain.model.ActiveRestTimerState
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.ui.account.toUiText
import com.forge.workout.ui.i18n.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(
    private val container: AppContainer,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = container.settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val activeSession: StateFlow<WorkoutSessionWithDetails?> =
        container.workoutRepository.observeActiveSession()
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val restTimerState: StateFlow<ActiveRestTimerState> =
        container.restTimerController.stateFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, ActiveRestTimerState())

    private val _pendingRecovery = MutableStateFlow<WorkoutSessionWithDetails?>(null)
    val pendingRecovery: StateFlow<WorkoutSessionWithDetails?> = _pendingRecovery.asStateFlow()

    private val _pendingSharedRoutineText = MutableStateFlow<String?>(null)
    val pendingSharedRoutineText: StateFlow<String?> = _pendingSharedRoutineText.asStateFlow()

    private val _pendingPasswordRecovery = MutableStateFlow(false)
    val pendingPasswordRecovery: StateFlow<Boolean> = _pendingPasswordRecovery.asStateFlow()

    private val _pendingInviteToken = MutableStateFlow<String?>(null)
    val pendingInviteToken: StateFlow<String?> = _pendingInviteToken.asStateFlow()

    private val _authFeedback = MutableStateFlow<UiText?>(null)
    val authFeedback: StateFlow<UiText?> = _authFeedback.asStateFlow()

    private val _sessionBootChecked = MutableStateFlow(false)
    val sessionBootChecked: StateFlow<Boolean> = _sessionBootChecked.asStateFlow()

    private var bootCheckCompleted = false
    private var hasObservedDbSession = false

    init {
        checkUnfinishedSessionOnBoot()
        viewModelScope.launch {
            container.workoutRepository.observeActiveSession().collect { current ->
                if (current != null) {
                    hasObservedDbSession = true
                } else if (bootCheckCompleted && hasObservedDbSession) {
                    _pendingRecovery.value = null
                }
            }
        }
    }

    private fun checkUnfinishedSessionOnBoot() {
        if (bootCheckCompleted) return
        viewModelScope.launch {
            val active = container.workoutRepository.getActiveSession()
            bootCheckCompleted = true
            _sessionBootChecked.value = true
            if (active != null) {
                hasObservedDbSession = true
                _pendingRecovery.value = active
            }
            container.restTimerController.reattachOnBoot(hasActiveSession = active != null)
        }
    }

    fun dismissRecoveryPrompt() {
        _pendingRecovery.value = null
    }

    fun discardPendingRecovery() {
        val pending = _pendingRecovery.value ?: return
        _pendingRecovery.value = null
        viewModelScope.launch {
            container.autoWorkoutRunner.stop(clearRest = false)
            container.restTimerController.skip()
            container.workoutEngine.discardWorkout(pending.session.id)
        }
    }

    fun finishIdleSession() {
        val sessionId = activeSession.value?.session?.id ?: return
        viewModelScope.launch {
            container.autoWorkoutRunner.stop(clearRest = true)
            container.restTimerController.skip()
            container.workoutEngine.finishWorkout(sessionId)
        }
    }

    fun onIncomingSharedRoutineText(text: String) {
        if (text.contains("#share=")) {
            _pendingSharedRoutineText.value = text
        }
    }

    fun consumeSharedRoutineText() {
        _pendingSharedRoutineText.value = null
    }

    fun onIncomingInviteText(raw: String) {
        val token = InviteTokenParser.extractToken(raw)
        if (!token.isNullOrBlank()) {
            _pendingInviteToken.value = token
        }
    }

    fun consumePendingInviteToken() {
        _pendingInviteToken.value = null
    }

    fun handleAuthCallbackUri(rawUri: String) {
        viewModelScope.launch {
            when (val outcome = container.authManager.handleCallbackUri(rawUri)) {
                is AuthCallbackOutcome.SignedIn -> {
                    _authFeedback.value = UiText.Res(R.string.auth_callback_signed_in)
                }
                is AuthCallbackOutcome.PasswordRecovery -> {
                    _pendingPasswordRecovery.value = true
                }
                is AuthCallbackOutcome.Failed -> {
                    _authFeedback.value = outcome.code.toUiText()
                }
                AuthCallbackOutcome.Ignored -> Unit
            }
        }
    }

    fun consumePasswordRecovery() {
        _pendingPasswordRecovery.value = false
    }

    fun consumeAuthFeedback() {
        _authFeedback.value = null
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MainViewModel(container) as T
                }
            }
    }
}
