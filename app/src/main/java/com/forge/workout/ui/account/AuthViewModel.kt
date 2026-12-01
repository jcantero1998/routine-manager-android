package com.forge.workout.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.forge.workout.R
import com.forge.workout.data.auth.AuthErrorCode
import com.forge.workout.data.auth.AuthException
import com.forge.workout.data.auth.AuthState
import com.forge.workout.data.auth.SignUpResult
import com.forge.workout.di.AppContainer
import com.forge.workout.ui.i18n.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AuthBusyMode {
    PASSWORD,
    GOOGLE,
    RESET,
}

data class AuthFormState(
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val isBusy: Boolean = false,
    val busyMode: AuthBusyMode? = null,
    val errorMessage: UiText? = null,
    val infoMessage: UiText? = null,
    val resetEmailSent: Boolean = false,
    val passwordUpdated: Boolean = false,
)

class AuthViewModel(
    private val container: AppContainer,
) : ViewModel() {

    val authState: StateFlow<AuthState> = container.authManager.authState

    private val _form = MutableStateFlow(AuthFormState())
    val form: StateFlow<AuthFormState> = _form.asStateFlow()

    fun updateEmail(value: String) {
        _form.update { it.copy(email = value, errorMessage = null, infoMessage = null) }
    }

    fun updatePassword(value: String) {
        _form.update { it.copy(password = value, errorMessage = null, infoMessage = null) }
    }

    fun updateConfirmPassword(value: String) {
        _form.update { it.copy(confirmPassword = value, errorMessage = null, infoMessage = null) }
    }

    fun signInWithPassword() {
        val current = _form.value
        val email = current.email.trim()
        if (!isValidEmail(email)) {
            _form.update { it.copy(errorMessage = UiText.Res(R.string.auth_invalid_email_inline)) }
            return
        }
        if (current.password.isEmpty()) {
            _form.update { it.copy(errorMessage = UiText.Res(R.string.auth_error_invalid_credentials)) }
            return
        }
        viewModelScope.launch {
            _form.update { it.copy(isBusy = true, busyMode = AuthBusyMode.PASSWORD, errorMessage = null, infoMessage = null) }
            try {
                container.authManager.signInWithPassword(email, current.password)
                _form.update { it.copy(isBusy = false, busyMode = null) }
            } catch (e: AuthException) {
                _form.update { it.copy(isBusy = false, busyMode = null, errorMessage = e.code.toUiText()) }
            } catch (_: Throwable) {
                _form.update { it.copy(isBusy = false, busyMode = null, errorMessage = AuthErrorCode.UNKNOWN.toUiText()) }
            }
        }
    }

    fun signUpWithPassword() {
        val current = _form.value
        val email = current.email.trim()
        if (!isValidEmail(email)) {
            _form.update { it.copy(errorMessage = UiText.Res(R.string.auth_invalid_email_inline)) }
            return
        }
        if (current.password.length < 6) {
            _form.update { it.copy(errorMessage = UiText.Res(R.string.account_pw_min_length)) }
            return
        }
        if (current.password != current.confirmPassword) {
            _form.update { it.copy(errorMessage = UiText.Res(R.string.account_pw_mismatch)) }
            return
        }
        viewModelScope.launch {
            _form.update { it.copy(isBusy = true, busyMode = AuthBusyMode.PASSWORD, errorMessage = null, infoMessage = null) }
            try {
                when (val result = container.authManager.signUpWithPassword(email, current.password)) {
                    is SignUpResult.SignedIn -> {
                        _form.update { it.copy(isBusy = false, busyMode = null) }
                    }
                    is SignUpResult.AwaitingConfirmation -> {
                        _form.update {
                            it.copy(
                                isBusy = false,
                                busyMode = null,
                                infoMessage = UiText.Res(R.string.auth_check_email_signup, result.email),
                            )
                        }
                    }
                }
            } catch (e: AuthException) {
                _form.update { it.copy(isBusy = false, busyMode = null, errorMessage = e.code.toUiText()) }
            } catch (_: Throwable) {
                _form.update { it.copy(isBusy = false, busyMode = null, errorMessage = AuthErrorCode.UNKNOWN.toUiText()) }
            }
        }
    }

    fun startGoogleSignIn(onLaunchUrl: (String) -> Unit) {
        viewModelScope.launch {
            _form.update { it.copy(isBusy = true, busyMode = AuthBusyMode.GOOGLE, errorMessage = null, infoMessage = null) }
            try {
                val url = container.authManager.prepareGoogleSignInUrl()
                _form.update { it.copy(isBusy = false, busyMode = null) }
                onLaunchUrl(url)
            } catch (e: AuthException) {
                _form.update { it.copy(isBusy = false, busyMode = null, errorMessage = e.code.toUiText()) }
            } catch (_: Throwable) {
                _form.update { it.copy(isBusy = false, busyMode = null, errorMessage = AuthErrorCode.UNKNOWN.toUiText()) }
            }
        }
    }

    fun sendPasswordReset() {
        val current = _form.value
        val email = current.email.trim()
        if (!isValidEmail(email)) {
            _form.update { it.copy(errorMessage = UiText.Res(R.string.auth_invalid_email_inline)) }
            return
        }
        viewModelScope.launch {
            _form.update { it.copy(isBusy = true, busyMode = AuthBusyMode.RESET, errorMessage = null, infoMessage = null) }
            try {
                container.authManager.sendPasswordReset(email)
                _form.update {
                    it.copy(
                        isBusy = false,
                        busyMode = null,
                        resetEmailSent = true,
                        infoMessage = UiText.Res(R.string.auth_check_email_reset, email),
                    )
                }
            } catch (e: AuthException) {
                _form.update { it.copy(isBusy = false, busyMode = null, errorMessage = e.code.toUiText()) }
            } catch (_: Throwable) {
                _form.update { it.copy(isBusy = false, busyMode = null, errorMessage = AuthErrorCode.UNKNOWN.toUiText()) }
            }
        }
    }

    fun updateRecoveryPassword() {
        val current = _form.value
        if (current.password.length < 6) {
            _form.update { it.copy(errorMessage = UiText.Res(R.string.account_pw_min_length)) }
            return
        }
        if (current.password != current.confirmPassword) {
            _form.update { it.copy(errorMessage = UiText.Res(R.string.account_pw_mismatch)) }
            return
        }
        viewModelScope.launch {
            _form.update { it.copy(isBusy = true, busyMode = AuthBusyMode.RESET, errorMessage = null, infoMessage = null) }
            try {
                container.authManager.updatePassword(current.password)
                _form.update {
                    it.copy(
                        isBusy = false,
                        busyMode = null,
                        passwordUpdated = true,
                        infoMessage = UiText.Res(R.string.account_pw_updated),
                    )
                }
            } catch (e: AuthException) {
                _form.update { it.copy(isBusy = false, busyMode = null, errorMessage = e.code.toUiText()) }
            } catch (_: Throwable) {
                _form.update { it.copy(isBusy = false, busyMode = null, errorMessage = AuthErrorCode.UNKNOWN.toUiText()) }
            }
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AuthViewModel(container) as T
                }
            }
    }
}
