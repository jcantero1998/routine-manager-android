package com.forge.workout.data.auth

import com.forge.workout.data.security.BoundedIo
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

sealed interface SignUpApiResponse {
    data class Authenticated(val session: AuthSession) : SignUpApiResponse
    data class ConfirmationPending(val email: String) : SignUpApiResponse
}

interface SupabaseAuthApi {
    suspend fun signInWithPassword(email: String, password: String): AuthSession
    suspend fun signUpWithPassword(email: String, password: String, emailRedirectTo: String? = null): SignUpApiResponse
    suspend fun refreshSession(refreshToken: String): AuthSession
    suspend fun exchangePkceCode(authCode: String, codeVerifier: String): AuthSession
    suspend fun fetchUser(accessToken: String): AuthUser
    suspend fun sendPasswordReset(email: String, redirectTo: String? = null)
    suspend fun updatePassword(accessToken: String, newPassword: String)
    suspend fun signOut(accessToken: String)
    suspend fun deleteAccount(accessToken: String)
    fun buildGoogleOAuthUrl(codeChallenge: String, redirectTo: String): String
}

class OkHttpSupabaseAuthApi(
    private val httpClient: OkHttpClient,
    rawBaseUrl: String,
    private val publishableKey: String,
    private val clockSec: () -> Long = { System.currentTimeMillis() / 1000L },
) : SupabaseAuthApi {

    private val baseUrl = rawBaseUrl.trimEnd('/')
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override suspend fun signInWithPassword(email: String, password: String): AuthSession {
        val body = buildJsonObject {
            put("email", email)
            put("password", password)
        }.toString()
        val obj = executeUnauthenticatedJson("POST", "$baseUrl/auth/v1/token?grant_type=password", body)
        return parseSession(obj, fallbackEmail = email)
    }

    override suspend fun signUpWithPassword(
        email: String,
        password: String,
        emailRedirectTo: String?,
    ): SignUpApiResponse {
        val url = if (!emailRedirectTo.isNullOrBlank()) {
            "$baseUrl/auth/v1/signup?redirect_to=${urlEncode(emailRedirectTo)}"
        } else {
            "$baseUrl/auth/v1/signup"
        }
        val body = buildJsonObject {
            put("email", email)
            put("password", password)
        }.toString()
        val obj = executeUnauthenticatedJson("POST", url, body)
        val accessToken = obj["access_token"]?.strOrNull()
        return if (!accessToken.isNullOrBlank()) {
            SignUpApiResponse.Authenticated(parseSession(obj, fallbackEmail = email))
        } else {
            val resolvedEmail = obj["email"]?.strOrNull()
                ?: (obj["user"] as? JsonObject)?.get("email")?.strOrNull()
                ?: email
            SignUpApiResponse.ConfirmationPending(resolvedEmail)
        }
    }

    override suspend fun refreshSession(refreshToken: String): AuthSession {
        val body = buildJsonObject {
            put("refresh_token", refreshToken)
        }.toString()
        val obj = executeUnauthenticatedJson(
            method = "POST",
            url = "$baseUrl/auth/v1/token?grant_type=refresh_token",
            jsonBody = body,
            isRefresh = true,
        )
        return parseSession(obj, fallbackEmail = "")
    }

    override suspend fun exchangePkceCode(authCode: String, codeVerifier: String): AuthSession {
        val body = buildJsonObject {
            put("auth_code", authCode)
            put("code_verifier", codeVerifier)
        }.toString()
        val obj = executeUnauthenticatedJson("POST", "$baseUrl/auth/v1/token?grant_type=pkce", body)
        return parseSession(obj, fallbackEmail = "")
    }

    override suspend fun fetchUser(accessToken: String): AuthUser {
        val obj = executeAuthenticatedJson("GET", "$baseUrl/auth/v1/user", accessToken, null)
        val id = obj["id"]?.strOrNull().orEmpty()
        val email = obj["email"]?.strOrNull().orEmpty()
        if (id.isBlank()) throw AuthException(AuthErrorCode.SESSION_EXPIRED, "Missing user id")
        return AuthUser(id = id, email = email)
    }

    override suspend fun sendPasswordReset(email: String, redirectTo: String?) {
        val url = if (!redirectTo.isNullOrBlank()) {
            "$baseUrl/auth/v1/recover?redirect_to=${urlEncode(redirectTo)}"
        } else {
            "$baseUrl/auth/v1/recover"
        }
        val body = buildJsonObject { put("email", email) }.toString()
        executeUnauthenticatedJson("POST", url, body, allowEmptyBody = true)
    }

    override suspend fun updatePassword(accessToken: String, newPassword: String) {
        val body = buildJsonObject { put("password", newPassword) }.toString()
        executeAuthenticatedJson("PUT", "$baseUrl/auth/v1/user", accessToken, body)
    }

    override suspend fun signOut(accessToken: String) {
        executeAuthenticatedJson("POST", "$baseUrl/auth/v1/logout", accessToken, "{}", allowEmptyBody = true)
    }

    override suspend fun deleteAccount(accessToken: String) {
        executeAuthenticatedJson(
            method = "POST",
            url = "$baseUrl/functions/v1/delete-account",
            accessToken = accessToken,
            jsonBody = "{}",
            allowEmptyBody = true,
        )
    }

    override fun buildGoogleOAuthUrl(codeChallenge: String, redirectTo: String): String {
        return "$baseUrl/auth/v1/authorize" +
            "?provider=google" +
            "&redirect_to=${urlEncode(redirectTo)}" +
            "&code_challenge=${urlEncode(codeChallenge)}" +
            "&code_challenge_method=S256"
    }

    private suspend fun executeUnauthenticatedJson(
        method: String,
        url: String,
        jsonBody: String?,
        isRefresh: Boolean = false,
        allowEmptyBody: Boolean = false,
    ): JsonObject = withContext(Dispatchers.IO) {
        // CRITICAL: Never send publishable key in Authorization header.
        val reqBuilder = Request.Builder()
            .url(url)
            .header("apikey", publishableKey)
            .header("Accept", "application/json")
        if (jsonBody != null) {
            reqBuilder.method(method, jsonBody.toRequestBody(jsonMediaType))
        } else {
            reqBuilder.method(method, null)
        }
        executeRequest(reqBuilder.build(), isRefresh = isRefresh, allowEmptyBody = allowEmptyBody)
    }

    private suspend fun executeAuthenticatedJson(
        method: String,
        url: String,
        accessToken: String,
        jsonBody: String?,
        allowEmptyBody: Boolean = false,
    ): JsonObject = withContext(Dispatchers.IO) {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("apikey", publishableKey)
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")
        if (jsonBody != null) {
            reqBuilder.method(method, jsonBody.toRequestBody(jsonMediaType))
        } else {
            reqBuilder.method(method, null)
        }
        executeRequest(reqBuilder.build(), isRefresh = false, allowEmptyBody = allowEmptyBody)
    }

    private fun executeRequest(
        request: Request,
        isRefresh: Boolean,
        allowEmptyBody: Boolean,
    ): JsonObject {
        val response = try {
            httpClient.newCall(request).execute()
        } catch (e: IOException) {
            throw AuthException(AuthErrorCode.NETWORK, e.message ?: "Network error", e)
        }
        response.use { res ->
            val raw = BoundedIo.readBodyStringBounded(res.body, BoundedIo.MAX_AUTH_RESPONSE_BYTES)
            if (!res.isSuccessful) {
                throw mapError(res.code, raw, isRefresh = isRefresh)
            }
            if (raw.isBlank()) {
                if (allowEmptyBody) return buildJsonObject {}
                throw AuthException(AuthErrorCode.UNKNOWN, "Empty response body (HTTP ${res.code})")
            }
            return runCatching { json.parseToJsonElement(raw).jsonObject }.getOrElse { e ->
                if (allowEmptyBody) buildJsonObject {} else throw AuthException(AuthErrorCode.UNKNOWN, "Invalid JSON", e)
            }
        }
    }

    private fun parseSession(obj: JsonObject, fallbackEmail: String): AuthSession {
        val accessToken = obj["access_token"]?.strOrNull().orEmpty()
        val refreshToken = obj["refresh_token"]?.strOrNull().orEmpty()
        val expiresAt = obj["expires_at"]?.longOrNullSafe()
            ?: obj["expires_in"]?.longOrNullSafe()?.let { clockSec() + it }
            ?: (clockSec() + 3600L)
        val userObj = obj["user"] as? JsonObject
        val userId = userObj?.get("id")?.strOrNull().orEmpty()
        val email = userObj?.get("email")?.strOrNull().orEmpty().ifBlank { fallbackEmail }
        if (accessToken.isBlank() || refreshToken.isBlank() || userId.isBlank()) {
            throw AuthException(AuthErrorCode.UNKNOWN, "Incomplete session payload")
        }
        return AuthSession(
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtEpochSec = expiresAt,
            user = AuthUser(id = userId, email = email),
        )
    }

    private fun mapError(httpCode: Int, rawBody: String, isRefresh: Boolean): AuthException {
        val obj = runCatching { json.parseToJsonElement(rawBody).jsonObject }.getOrNull()
        val errorCode = obj?.get("error_code")?.strOrNull()?.lowercase().orEmpty()
        val shortErr = obj?.get("error")?.strOrNull()?.lowercase().orEmpty()
        val message = obj?.get("msg")?.strOrNull()
            ?: obj?.get("error_description")?.strOrNull()
            ?: obj?.get("message")?.strOrNull()
            ?: rawBody.ifBlank { "HTTP $httpCode" }
        val lower = "$errorCode $shortErr ${message.lowercase()}"

        val mapped = when {
            isRefresh && httpCode in listOf(400, 401, 403) -> AuthErrorCode.SESSION_EXPIRED
            "invalid_grant" in lower || "refresh_token_not_found" in lower -> AuthErrorCode.SESSION_EXPIRED
            "email_not_confirmed" in lower || "not confirmed" in lower -> AuthErrorCode.EMAIL_NOT_CONFIRMED
            "invalid_credentials" in lower || "invalid login credentials" in lower -> AuthErrorCode.INVALID_CREDENTIALS
            "user_already_exists" in lower || "already registered" in lower || "already exists" in lower -> AuthErrorCode.EMAIL_ALREADY_IN_USE
            "weak_password" in lower || "password should be" in lower || "at least 6 characters" in lower -> AuthErrorCode.WEAK_PASSWORD
            httpCode == 401 -> AuthErrorCode.SESSION_EXPIRED
            else -> AuthErrorCode.UNKNOWN
        }
        return AuthException(mapped, message)
    }

    private fun kotlinx.serialization.json.JsonElement.strOrNull(): String? =
        (this as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun kotlinx.serialization.json.JsonElement.longOrNullSafe(): Long? =
        (this as? JsonPrimitive)?.longOrNull

    private fun urlEncode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())
}
