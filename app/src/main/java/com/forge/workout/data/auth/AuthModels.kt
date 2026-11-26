package com.forge.workout.data.auth

import kotlinx.serialization.Serializable

@Serializable
data class AuthUser(
    val id: String,
    val email: String,
)

@Serializable
data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochSec: Long,
    val user: AuthUser,
)

sealed interface AuthState {
    data object Loading : AuthState
    data object SignedOut : AuthState
    data class SignedIn(val user: AuthUser) : AuthState
}

sealed interface SignUpResult {
    data class SignedIn(val user: AuthUser) : SignUpResult
    data class AwaitingConfirmation(val email: String) : SignUpResult
}

enum class AuthErrorCode {
    INVALID_CREDENTIALS,
    EMAIL_NOT_CONFIRMED,
    EMAIL_ALREADY_IN_USE,
    WEAK_PASSWORD,
    NETWORK,
    SESSION_EXPIRED,
    UNKNOWN,
}

class AuthException(
    val code: AuthErrorCode,
    override val message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

sealed interface AuthCallbackOutcome {
    data class SignedIn(val user: AuthUser) : AuthCallbackOutcome
    data class PasswordRecovery(val user: AuthUser) : AuthCallbackOutcome
    data class Failed(val code: AuthErrorCode, val message: String) : AuthCallbackOutcome
    data object Ignored : AuthCallbackOutcome
}

@Serializable
data class UserProfile(
    val id: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val locale: String? = null,
    val isTrainer: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class TrainerProfile(
    val id: String,
    val businessName: String = "",
    val bio: String = "",
    val brandColor: String? = null,
    val certificationsJson: String = "[]",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)
