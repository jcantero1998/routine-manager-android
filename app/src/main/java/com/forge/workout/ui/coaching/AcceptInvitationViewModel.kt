package com.forge.workout.ui.coaching

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.data.auth.AuthState
import com.forge.workout.data.coaching.AcceptInvitationResult
import com.forge.workout.data.coaching.CoachingErrorCode
import com.forge.workout.data.coaching.InviteTokenParser
import com.forge.workout.di.AppContainer
import com.forge.workout.ui.i18n.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface AcceptInvitationUiState {
    data object Idle : AcceptInvitationUiState
    data object NeedsAuth : AcceptInvitationUiState
    data object Loading : AcceptInvitationUiState
    data class Accepted(val result: AcceptInvitationResult) : AcceptInvitationUiState
    data class Failed(val message: UiText) : AcceptInvitationUiState
}

class AcceptInvitationViewModel internal constructor(
    val authState: StateFlow<AuthState>,
    private val acceptInvitationFn: suspend (String) -> AcceptInvitationResult,
    initialRawToken: String?,
    private val autoSubmit: Boolean = false,
) : ViewModel() {

    constructor(
        container: AppContainer,
        initialRawToken: String?,
        autoSubmit: Boolean = false,
    ) : this(
        authState = container.authManager.authState,
        acceptInvitationFn = { token -> container.coachingApi.acceptInvitation(token) },
        initialRawToken = initialRawToken,
        autoSubmit = autoSubmit,
    )

    private val _tokenInput = MutableStateFlow(
        initialRawToken?.let { InviteTokenParser.extractToken(it) ?: it.trim() }.orEmpty(),
    )
    val tokenInput: StateFlow<String> = _tokenInput.asStateFlow()

    private val _uiState = MutableStateFlow<AcceptInvitationUiState>(
        if (authState.value is AuthState.Loading) AcceptInvitationUiState.Loading else AcceptInvitationUiState.Idle,
    )
    val uiState: StateFlow<AcceptInvitationUiState> = _uiState.asStateFlow()

    private var autoSubmitted = false

    init {
        viewModelScope.launch {
            authState.collect { auth ->
                when (auth) {
                    is AuthState.Loading -> {
                        if (_uiState.value is AcceptInvitationUiState.Idle) {
                            _uiState.value = AcceptInvitationUiState.Loading
                        }
                    }
                    AuthState.SignedOut -> {
                        if (_uiState.value !is AcceptInvitationUiState.Accepted) {
                            _uiState.value = AcceptInvitationUiState.NeedsAuth
                        }
                    }
                    is AuthState.SignedIn -> {
                        if (_uiState.value is AcceptInvitationUiState.NeedsAuth || _uiState.value is AcceptInvitationUiState.Loading) {
                            _uiState.value = AcceptInvitationUiState.Idle
                        }
                        val token = InviteTokenParser.extractToken(_tokenInput.value)
                        if (!autoSubmitted && autoSubmit && token != null && !initialRawToken.isNullOrBlank()) {
                            autoSubmitted = true
                            redeem(token)
                        }
                    }
                }
            }
        }
    }

    fun onTokenInputChange(value: String) {
        _tokenInput.value = value
        if (_uiState.value is AcceptInvitationUiState.Failed) {
            _uiState.value = AcceptInvitationUiState.Idle
        }
    }

    fun submitCurrent() {
        val parsed = InviteTokenParser.extractToken(_tokenInput.value)
        if (parsed == null) {
            _uiState.value = AcceptInvitationUiState.Failed(CoachingErrorCode.MISSING_TOKEN.toUiText())
            return
        }
        redeem(parsed)
    }

    fun retry() {
        autoSubmitted = true
        submitCurrent()
    }

    private fun redeem(token: String) {
        if (authState.value !is AuthState.SignedIn) {
            _uiState.value = AcceptInvitationUiState.NeedsAuth
            return
        }
        viewModelScope.launch {
            _uiState.value = AcceptInvitationUiState.Loading
            try {
                val res = acceptInvitationFn(token)
                _uiState.value = AcceptInvitationUiState.Accepted(res)
            } catch (t: Throwable) {
                _uiState.value = AcceptInvitationUiState.Failed(t.toCoachingUiText())
            }
        }
    }

    companion object {
        fun factory(
            container: AppContainer,
            initialRawToken: String?,
            autoSubmit: Boolean = false,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AcceptInvitationViewModel(container, initialRawToken, autoSubmit) as T
                }
            }
    }
}
