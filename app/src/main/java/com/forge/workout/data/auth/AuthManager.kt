package com.forge.workout.data.auth

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class AuthManager(
    private val api: SupabaseAuthApi,
    private val storage: AuthTokenStorage,
    private val scope: CoroutineScope,
    private val clockSec: () -> Long = { System.currentTimeMillis() / 1000L },
    private val pkceRedirectUrl: String = DEFAULT_REDIRECT_URL,
) {
    private val refreshMutex = Mutex()
    private val initMutex = Mutex()
    private var initialized = false

    @Volatile
    private var cachedSession: AuthSession? = null

    private val _authState = MutableStateFlow<AuthState>(AuthState.Loading)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    val currentUser: StateFlow<AuthUser?> = authState
        .map { (it as? AuthState.SignedIn)?.user }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, null)

    suspend fun init() {
        initMutex.withLock {
            if (initialized) return
            val stored = storage.loadSession()
            if (stored != null) {
                cachedSession = stored
                _authState.value = AuthState.SignedIn(stored.user)
                if (stored.expiresAtEpochSec - clockSec() <= REFRESH_MARGIN_SEC) {
                    scope.launch {
                        runCatching { refreshLocked(force = true) }
                    }
                }
            } else {
                _authState.value = AuthState.SignedOut
            }
            initialized = true
        }
    }

    suspend fun getValidAccessToken(forceRefresh: Boolean = false): String? {
        if (!initialized) init()
        val snap = cachedSession ?: return null
        if (!forceRefresh && snap.expiresAtEpochSec - clockSec() > REFRESH_MARGIN_SEC) {
            return snap.accessToken
        }
        return refreshLocked(force = forceRefresh)?.accessToken
    }

    private suspend fun refreshLocked(force: Boolean): AuthSession? = refreshMutex.withLock {
        val current = cachedSession ?: return@withLock null
        if (!force && current.expiresAtEpochSec - clockSec() > REFRESH_MARGIN_SEC) {
            return@withLock current
        }
        try {
            val refreshed = api.refreshSession(current.refreshToken)
            val normalized = if (refreshed.user.email.isBlank()) {
                refreshed.copy(user = refreshed.user.copy(email = current.user.email))
            } else {
                refreshed
            }
            persistSession(normalized)
            normalized
        } catch (e: AuthException) {
            if (e.code == AuthErrorCode.SESSION_EXPIRED) {
                clearLocalSession()
                null
            } else {
                // Network/transient error: retain offline-first session without dropping user.
                current
            }
        }
    }

    suspend fun signInWithPassword(email: String, password: String): AuthUser {
        val session = api.signInWithPassword(email.trim(), password)
        persistSession(session)
        initialized = true
        return session.user
    }

    suspend fun signUpWithPassword(email: String, password: String): SignUpResult {
        val trimmedEmail = email.trim()
        return when (val res = api.signUpWithPassword(trimmedEmail, password, pkceRedirectUrl)) {
            is SignUpApiResponse.Authenticated -> {
                persistSession(res.session)
                initialized = true
                SignUpResult.SignedIn(res.session.user)
            }
            is SignUpApiResponse.ConfirmationPending -> {
                SignUpResult.AwaitingConfirmation(res.email)
            }
        }
    }

    suspend fun prepareGoogleSignInUrl(): String {
        val verifier = PkceUtils.generateCodeVerifier()
        storage.savePkceVerifier(verifier)
        storage.savePkceExpiresAt(clockSec() + PKCE_TTL_SEC)
        val challenge = PkceUtils.computeCodeChallenge(verifier)
        return api.buildGoogleOAuthUrl(codeChallenge = challenge, redirectTo = pkceRedirectUrl)
    }

    suspend fun handleCallbackUri(rawUri: String): AuthCallbackOutcome {
        val parsed = runCatching { URI.create(rawUri) }.getOrNull() ?: return AuthCallbackOutcome.Ignored
        if (parsed.scheme != CALLBACK_SCHEME || parsed.host != CALLBACK_HOST) {
            return AuthCallbackOutcome.Ignored
        }
        val queryParams = parseParams(parsed.rawQuery)
        val fragmentParams = parseParams(parsed.rawFragment)
        val queryError = queryParams["error"] ?: fragmentParams["error"]
        val queryErrorDesc = queryParams["error_description"] ?: fragmentParams["error_description"]
        if (!queryError.isNullOrBlank()) {
            storage.savePkceVerifier(null)
            storage.savePkceExpiresAt(null)
            storage.savePendingRecovery(null, null)
            return AuthCallbackOutcome.Failed(
                AuthErrorCode.UNKNOWN,
                queryErrorDesc ?: queryError,
            )
        }

        val authCode = queryParams["code"]
        val flowType = queryParams["type"] ?: fragmentParams["type"]
        if (!authCode.isNullOrBlank()) {
            val verifier = storage.loadPkceVerifier()
            val expiresAt = storage.loadPkceExpiresAt()
            storage.savePkceVerifier(null)
            storage.savePkceExpiresAt(null)
            if (verifier.isNullOrBlank()) {
                return AuthCallbackOutcome.Failed(AuthErrorCode.SESSION_EXPIRED, "Missing PKCE verifier")
            }
            if (expiresAt != null && clockSec() > expiresAt) {
                return AuthCallbackOutcome.Failed(AuthErrorCode.SESSION_EXPIRED, "PKCE session expired")
            }
            return try {
                val session = api.exchangePkceCode(authCode, verifier)
                val existing = cachedSession
                if (existing != null && existing.user.id != session.user.id) {
                    return AuthCallbackOutcome.Failed(
                        AuthErrorCode.SESSION_EXPIRED,
                        "Active session belongs to another user",
                    )
                }
                persistSession(session)
                initialized = true
                if (flowType == "recovery") {
                    AuthCallbackOutcome.PasswordRecovery(session.user)
                } else {
                    AuthCallbackOutcome.SignedIn(session.user)
                }
            } catch (e: AuthException) {
                AuthCallbackOutcome.Failed(e.code, e.message)
            }
        }

        val accessToken = fragmentParams["access_token"]
        val refreshToken = fragmentParams["refresh_token"]
        if (!accessToken.isNullOrBlank() && !refreshToken.isNullOrBlank()) {
            // Reject all unsolicited implicit-flow token injections; only permit password
            // recovery callbacks matching a locally initiated, unexpired sendPasswordReset().
            if (flowType != "recovery" || parsed.path != "/reset") {
                return AuthCallbackOutcome.Failed(
                    AuthErrorCode.SESSION_EXPIRED,
                    "Unexpected implicit auth callback",
                )
            }
            val pending = storage.loadPendingRecovery()
            if (pending == null || clockSec() > pending.second) {
                storage.savePendingRecovery(null, null)
                return AuthCallbackOutcome.Failed(
                    AuthErrorCode.SESSION_EXPIRED,
                    "Unexpected implicit auth callback",
                )
            }
            storage.savePendingRecovery(null, null)
            val expiresIn = fragmentParams["expires_in"]?.toLongOrNull() ?: 3600L
            return try {
                val user = api.fetchUser(accessToken)
                val existing = cachedSession
                if (!user.email.equals(pending.first, ignoreCase = true) ||
                    (existing != null && existing.user.id != user.id)
                ) {
                    return AuthCallbackOutcome.Failed(
                        AuthErrorCode.SESSION_EXPIRED,
                        "Recovery email mismatch",
                    )
                }
                val session = AuthSession(
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    expiresAtEpochSec = clockSec() + expiresIn,
                    user = user,
                )
                persistSession(session)
                initialized = true
                AuthCallbackOutcome.PasswordRecovery(user)
            } catch (e: AuthException) {
                AuthCallbackOutcome.Failed(e.code, e.message)
            }
        }

        return AuthCallbackOutcome.Ignored
    }

    suspend fun sendPasswordReset(email: String) {
        val clean = email.trim()
        api.sendPasswordReset(clean, resetRedirectUrl)
        storage.savePendingRecovery(clean.lowercase(), clockSec() + RECOVERY_TTL_SEC)
    }

    suspend fun updatePassword(newPassword: String) {
        val token = getValidAccessToken() ?: throw AuthException(AuthErrorCode.SESSION_EXPIRED, "No session")
        try {
            api.updatePassword(token, newPassword)
        } catch (e: AuthException) {
            if (e.code == AuthErrorCode.SESSION_EXPIRED) {
                val refreshedToken = getValidAccessToken(forceRefresh = true)
                    ?: throw AuthException(AuthErrorCode.SESSION_EXPIRED, "Session expired")
                api.updatePassword(refreshedToken, newPassword)
            } else {
                throw e
            }
        }
    }

    suspend fun signOut() {
        val token = cachedSession?.accessToken
        clearLocalSession()
        if (!token.isNullOrBlank()) {
            runCatching { api.signOut(token) }
        }
    }

    suspend fun deleteAccount() {
        val token = getValidAccessToken() ?: throw AuthException(AuthErrorCode.SESSION_EXPIRED, "No session")
        try {
            api.deleteAccount(token)
        } catch (e: AuthException) {
            if (e.code == AuthErrorCode.SESSION_EXPIRED) {
                val refreshedToken = getValidAccessToken(forceRefresh = true)
                    ?: throw AuthException(AuthErrorCode.SESSION_EXPIRED, "Session expired")
                api.deleteAccount(refreshedToken)
            } else {
                throw e
            }
        }
        clearLocalSession()
    }

    /**
     * Instrumentation/unit test helper to inject or clear a local session cleanly without network calls.
     */
    suspend fun setSessionForTest(session: AuthSession?) {
        if (session == null) {
            clearLocalSession()
        } else {
            persistSession(session)
        }
        initialized = true
    }

    private suspend fun persistSession(session: AuthSession) {
        cachedSession = session
        storage.saveSession(session)
        _authState.value = AuthState.SignedIn(session.user)
    }

    private suspend fun clearLocalSession() {
        cachedSession = null
        storage.clearSession()
        _authState.value = AuthState.SignedOut
    }

    private fun parseParams(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            val key = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8.name())
            val value = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8.name())
            key to value
        }.toMap()
    }

    private val resetRedirectUrl: String
        get() = "$CALLBACK_SCHEME://$CALLBACK_HOST/reset"

    companion object {
        const val CALLBACK_SCHEME = "com.forge.workout"
        const val CALLBACK_HOST = "auth"
        const val DEFAULT_REDIRECT_URL = "$CALLBACK_SCHEME://$CALLBACK_HOST/callback"
        private const val REFRESH_MARGIN_SEC = 60L
        const val PKCE_TTL_SEC = 600L
        const val RECOVERY_TTL_SEC = 1800L
    }
}
