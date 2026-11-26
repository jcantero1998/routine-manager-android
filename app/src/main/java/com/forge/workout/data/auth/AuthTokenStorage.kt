package com.forge.workout.data.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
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
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    override suspend fun loadSession(): AuthSession? = withContext(Dispatchers.IO) {
        val encoded = prefs.getString(KEY_SESSION_ENC, null) ?: return@withContext null
        runCatching {
            val plaintext = decrypt(encoded)
            json.decodeFromString<AuthSession>(plaintext)
        }.getOrElse {
            prefs.edit().remove(KEY_SESSION_ENC).apply()
            null
        }
    }

    override suspend fun saveSession(session: AuthSession) = withContext(Dispatchers.IO) {
        val plaintext = json.encodeToString(session)
        val encrypted = encrypt(plaintext)
        prefs.edit().putString(KEY_SESSION_ENC, encrypted).apply()
    }

    override suspend fun clearSession() = withContext(Dispatchers.IO) {
        prefs.edit().remove(KEY_SESSION_ENC).remove(KEY_PKCE_VERIFIER).apply()
    }

    override suspend fun savePkceVerifier(verifier: String?) = withContext(Dispatchers.IO) {
        val editor = prefs.edit()
        if (verifier == null) {
            editor.remove(KEY_PKCE_VERIFIER)
        } else {
            editor.putString(KEY_PKCE_VERIFIER, verifier)
        }
        editor.apply()
    }

    override suspend fun loadPkceVerifier(): String? = withContext(Dispatchers.IO) {
        prefs.getString(KEY_PKCE_VERIFIER, null)
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).apply {
            init(spec)
        }.generateKey()
    }

    private fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        require(combined.size > GCM_IV_LENGTH) { "Invalid ciphertext" }
        val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
        val ciphertext = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        val plainBytes = cipher.doFinal(ciphertext)
        return String(plainBytes, Charsets.UTF_8)
    }

    companion object {
        private const val PREFS_NAME = "forge_auth_secure"
        private const val KEY_SESSION_ENC = "session_enc"
        private const val KEY_PKCE_VERIFIER = "pkce_verifier"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "forge_auth_session_aes"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128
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
