package com.forge.workout.data.auth

import android.content.Context
import com.forge.workout.data.security.KeystoreAesGcmCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

interface AuthTokenStorage {
    suspend fun loadSession(): AuthSession?
    suspend fun saveSession(session: AuthSession)
    suspend fun clearSession()
    suspend fun savePkceVerifier(verifier: String?)
    suspend fun loadPkceVerifier(): String?
    suspend fun savePkceExpiresAt(expiresAtEpochSec: Long?) {}
    suspend fun loadPkceExpiresAt(): Long? = null
    suspend fun savePendingRecovery(email: String?, expiresAtEpochSec: Long?) {}
    suspend fun loadPendingRecovery(): Pair<String, Long>? = null
}

interface SyncMetadataStorage {
    fun getLastSyncedUserId(): String?
    fun setLastSyncedUserId(userId: String?)
    fun getSeededUsers(): Set<String>
    fun markUserSeeded(userId: String)
    fun clearSeededUsers()
}

class EncryptedAuthTokenStorage(
    context: Context,
) : AuthTokenStorage {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val cipher = KeystoreAesGcmCipher(keyAlias = KEY_ALIAS, tag = TAG)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    override suspend fun loadSession(): AuthSession? = withContext(Dispatchers.IO) {
        val encoded = prefs.getString(KEY_SESSION_ENC, null) ?: return@withContext null
        runCatching {
            val plaintext = cipher.decrypt(encoded)
            json.decodeFromString<AuthSession>(plaintext)
        }.getOrElse {
            prefs.edit().remove(KEY_SESSION_ENC).apply()
            null
        }
    }

    override suspend fun saveSession(session: AuthSession) = withContext(Dispatchers.IO) {
        val plaintext = json.encodeToString(session)
        val encrypted = cipher.encryptWithRecovery(plaintext) ?: return@withContext
        prefs.edit().putString(KEY_SESSION_ENC, encrypted).apply()
    }

    override suspend fun clearSession() = withContext(Dispatchers.IO) {
        prefs.edit()
            .remove(KEY_SESSION_ENC)
            .remove(KEY_PKCE_VERIFIER_ENC)
            .remove(KEY_PKCE_EXPIRES_ENC)
            .remove(KEY_RECOVERY_ENC)
            .remove(KEY_PKCE_VERIFIER)
            .apply()
    }

    override suspend fun savePkceVerifier(verifier: String?) = withContext(Dispatchers.IO) {
        val editor = prefs.edit().remove(KEY_PKCE_VERIFIER)
        if (verifier == null) {
            editor.remove(KEY_PKCE_VERIFIER_ENC)
        } else {
            val encrypted = cipher.encryptWithRecovery(verifier) ?: return@withContext
            editor.putString(KEY_PKCE_VERIFIER_ENC, encrypted)
        }
        editor.apply()
    }

    override suspend fun loadPkceVerifier(): String? = withContext(Dispatchers.IO) {
        if (prefs.contains(KEY_PKCE_VERIFIER)) {
            prefs.edit().remove(KEY_PKCE_VERIFIER).apply()
        }
        val encoded = prefs.getString(KEY_PKCE_VERIFIER_ENC, null) ?: return@withContext null
        runCatching { cipher.decrypt(encoded) }.getOrElse {
            prefs.edit().remove(KEY_PKCE_VERIFIER_ENC).apply()
            null
        }
    }

    override suspend fun savePkceExpiresAt(expiresAtEpochSec: Long?) = withContext(Dispatchers.IO) {
        if (expiresAtEpochSec == null) {
            prefs.edit().remove(KEY_PKCE_EXPIRES_ENC).apply()
        } else {
            val encrypted = cipher.encryptWithRecovery(expiresAtEpochSec.toString()) ?: return@withContext
            prefs.edit().putString(KEY_PKCE_EXPIRES_ENC, encrypted).apply()
        }
    }

    override suspend fun loadPkceExpiresAt(): Long? = withContext(Dispatchers.IO) {
        val encoded = prefs.getString(KEY_PKCE_EXPIRES_ENC, null) ?: return@withContext null
        runCatching { cipher.decrypt(encoded).toLongOrNull() }.getOrElse {
            prefs.edit().remove(KEY_PKCE_EXPIRES_ENC).apply()
            null
        }
    }

    override suspend fun savePendingRecovery(email: String?, expiresAtEpochSec: Long?) = withContext(Dispatchers.IO) {
        if (email.isNullOrBlank() || expiresAtEpochSec == null) {
            prefs.edit().remove(KEY_RECOVERY_ENC).apply()
        } else {
            val raw = "${email.trim().lowercase()}|$expiresAtEpochSec"
            val encrypted = cipher.encryptWithRecovery(raw) ?: return@withContext
            prefs.edit().putString(KEY_RECOVERY_ENC, encrypted).apply()
        }
    }

    override suspend fun loadPendingRecovery(): Pair<String, Long>? = withContext(Dispatchers.IO) {
        val encoded = prefs.getString(KEY_RECOVERY_ENC, null) ?: return@withContext null
        runCatching {
            val raw = cipher.decrypt(encoded)
            val sep = raw.lastIndexOf('|')
            if (sep <= 0) return@runCatching null
            val email = raw.substring(0, sep)
            val exp = raw.substring(sep + 1).toLongOrNull() ?: return@runCatching null
            email to exp
        }.getOrElse {
            prefs.edit().remove(KEY_RECOVERY_ENC).apply()
            null
        }
    }

    companion object {
        private const val TAG = "EncryptedAuthStorage"
        private const val PREFS_NAME = "forge_auth_secure"
        private const val KEY_SESSION_ENC = "session_enc"
        private const val KEY_PKCE_VERIFIER = "pkce_verifier"
        private const val KEY_PKCE_VERIFIER_ENC = "pkce_verifier_enc"
        private const val KEY_PKCE_EXPIRES_ENC = "pkce_expires_enc"
        private const val KEY_RECOVERY_ENC = "pending_recovery_enc"
        private const val KEY_ALIAS = "forge_auth_session_aes"
    }
}

class SharedPrefsSyncMetadataStorage(
    context: Context,
) : SyncMetadataStorage {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun getLastSyncedUserId(): String? = prefs.getString(KEY_LAST_USER_ID, null)

    override fun setLastSyncedUserId(userId: String?) {
        val editor = prefs.edit()
        if (userId.isNullOrBlank()) {
            editor.remove(KEY_LAST_USER_ID)
        } else {
            editor.putString(KEY_LAST_USER_ID, userId)
        }
        editor.apply()
    }

    override fun getSeededUsers(): Set<String> =
        prefs.getStringSet(KEY_SEEDED_USERS, emptySet())?.toSet() ?: emptySet()

    override fun markUserSeeded(userId: String) {
        val next = getSeededUsers().toMutableSet().apply { add(userId) }
        prefs.edit().putStringSet(KEY_SEEDED_USERS, next).apply()
    }

    override fun clearSeededUsers() {
        prefs.edit().remove(KEY_SEEDED_USERS).apply()
    }

    companion object {
        private const val PREFS_NAME = "forge_sync_meta"
        private const val KEY_LAST_USER_ID = "last_synced_user_id"
        private const val KEY_SEEDED_USERS = "seeded_users"
    }
}
