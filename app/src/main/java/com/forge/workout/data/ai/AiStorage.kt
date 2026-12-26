package com.forge.workout.data.ai

import android.content.Context
import com.forge.workout.data.security.KeystoreAesGcmCipher
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

interface AiConfigStorage {
    suspend fun getApiKey(): String
    suspend fun setApiKey(key: String)
    suspend fun clearApiKey()
    suspend fun getModel(): String
    suspend fun setModel(model: String)
}

interface AiConversationStorage {
    suspend fun load(): ConversationsState
    suspend fun save(state: ConversationsState)
}

data class LocalBackupEntry(
    val key: String,
    val createdAt: Long,
)

interface LocalBackupSnapshotStore {
    suspend fun list(): List<LocalBackupEntry>
    suspend fun create(jsonPayload: String): LocalBackupEntry
    suspend fun read(key: String): String?
    suspend fun delete(key: String): Boolean
    suspend fun clearAll() {}
}

class InMemoryAiConfigStorage(
    private var apiKey: String = "",
    private var model: String = DEFAULT_AI_MODEL,
) : AiConfigStorage {
    override suspend fun getApiKey(): String = apiKey
    override suspend fun setApiKey(key: String) {
        apiKey = key.trim()
    }
    override suspend fun clearApiKey() {
        apiKey = ""
    }
    override suspend fun getModel(): String = model
    override suspend fun setModel(model: String) {
        if (model.isNotBlank()) this.model = model.trim()
    }
}

class InMemoryAiConversationStorage(
    private var state: ConversationsState = ConversationsState(),
) : AiConversationStorage {
    override suspend fun load(): ConversationsState = state
    override suspend fun save(state: ConversationsState) {
        this.state = state
    }
}

class InMemoryLocalBackupSnapshotStore(
    private var clockMs: Long = System.currentTimeMillis(),
) : LocalBackupSnapshotStore {
    private val map = LinkedHashMap<String, Pair<LocalBackupEntry, String>>()

    override suspend fun list(): List<LocalBackupEntry> =
        map.values.map { it.first }.sortedByDescending { it.createdAt }

    override suspend fun create(jsonPayload: String): LocalBackupEntry {
        val ts = ++clockMs
        val key = "backup-$ts"
        val entry = LocalBackupEntry(key = key, createdAt = ts)
        map[key] = entry to jsonPayload
        return entry
    }

    override suspend fun read(key: String): String? = map[key]?.second

    override suspend fun delete(key: String): Boolean = map.remove(key) != null

    override suspend fun clearAll() {
        map.clear()
    }
}

class EncryptedAiConfigStorage(
    context: Context,
) : AiConfigStorage {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val cipher = KeystoreAesGcmCipher(keyAlias = KEY_ALIAS, tag = TAG)

    override suspend fun getApiKey(): String = withContext(Dispatchers.IO) {
        val encoded = prefs.getString(KEY_API_KEY_ENC, null) ?: return@withContext ""
        runCatching { cipher.decrypt(encoded) }.getOrElse {
            prefs.edit().remove(KEY_API_KEY_ENC).apply()
            ""
        }
    }

    override suspend fun setApiKey(key: String) {
        withContext(Dispatchers.IO) {
            val clean = key.trim()
            if (clean.isEmpty()) {
                prefs.edit().remove(KEY_API_KEY_ENC).apply()
            } else {
                val encrypted = cipher.encryptWithRecovery(clean) ?: return@withContext
                prefs.edit().putString(KEY_API_KEY_ENC, encrypted).apply()
            }
        }
    }

    override suspend fun clearApiKey() {
        withContext(Dispatchers.IO) {
            prefs.edit().remove(KEY_API_KEY_ENC).apply()
        }
    }

    override suspend fun getModel(): String = withContext(Dispatchers.IO) {
        prefs.getString(KEY_MODEL, DEFAULT_AI_MODEL)?.takeIf { it.isNotBlank() } ?: DEFAULT_AI_MODEL
    }

    override suspend fun setModel(model: String) {
        withContext(Dispatchers.IO) {
            val clean = model.trim()
            if (clean.isNotEmpty()) {
                prefs.edit().putString(KEY_MODEL, clean).apply()
            }
        }
    }

    private companion object {
        const val TAG = "EncryptedAiStorage"
        const val PREFS_NAME = "forge_ai_secure"
        const val KEY_API_KEY_ENC = "gemini_api_key_enc"
        const val KEY_MODEL = "gemini_model"
        const val KEY_ALIAS = "forge_ai_key_aes"
    }
}

class FileAiConversationStorage(
    context: Context,
) : AiConversationStorage {

    private val file = File(context.applicationContext.filesDir, "ai_conversations_v1.json")
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override suspend fun load(): ConversationsState = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext ConversationsState()
        runCatching {
            val raw = file.readText(Charsets.UTF_8)
            json.decodeFromString<ConversationsState>(raw)
        }.getOrElse {
            ConversationsState()
        }
    }

    override suspend fun save(state: ConversationsState) {
        withContext(Dispatchers.IO) {
            val parent = file.parentFile ?: return@withContext
            if (!parent.exists()) parent.mkdirs()
            val temp = File(parent, "${file.name}.tmp")
            temp.writeText(json.encodeToString(state), Charsets.UTF_8)
            if (!temp.renameTo(file)) {
                file.writeText(temp.readText(Charsets.UTF_8), Charsets.UTF_8)
                temp.delete()
            }
        }
    }
}

class FileLocalBackupSnapshotStore(
    context: Context,
) : LocalBackupSnapshotStore {

    private val dir = File(context.applicationContext.filesDir, "ai_backups")

    override suspend fun list(): List<LocalBackupEntry> = withContext(Dispatchers.IO) {
        if (!dir.exists()) return@withContext emptyList()
        dir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("backup-") && it.name.endsWith(".json") }
            ?.mapNotNull { f ->
                val key = f.nameWithoutExtension
                val ts = key.removePrefix("backup-").toLongOrNull() ?: f.lastModified()
                LocalBackupEntry(key = key, createdAt = ts)
            }
            ?.sortedByDescending { it.createdAt }
            .orEmpty()
    }

    override suspend fun create(jsonPayload: String): LocalBackupEntry = withContext(Dispatchers.IO) {
        if (!dir.exists()) dir.mkdirs()
        val now = System.currentTimeMillis()
        var key = "backup-$now"
        var file = File(dir, "$key.json")
        var suffix = 1
        while (file.exists()) {
            key = "backup-${now + suffix++}"
            file = File(dir, "$key.json")
        }
        file.writeText(jsonPayload, Charsets.UTF_8)
        // Rotate oldest beyond MAX_COPIES
        val all = dir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("backup-") && it.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        all.drop(MAX_COPIES).forEach { it.delete() }
        LocalBackupEntry(key = key, createdAt = now)
    }

    override suspend fun read(key: String): String? = withContext(Dispatchers.IO) {
        val safeName = key.replace(Regex("[^A-Za-z0-9_-]"), "")
        if (safeName.isEmpty()) return@withContext null
        val file = File(dir, "$safeName.json")
        if (!file.exists()) return@withContext null
        runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    override suspend fun delete(key: String): Boolean = withContext(Dispatchers.IO) {
        val safeName = key.replace(Regex("[^A-Za-z0-9_-]"), "")
        if (safeName.isEmpty()) return@withContext false
        val file = File(dir, "$safeName.json")
        file.exists() && file.delete()
    }

    override suspend fun clearAll() = withContext(Dispatchers.IO) {
        if (!dir.exists()) return@withContext
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.startsWith("backup-") && file.name.endsWith(".json")) {
                runCatching { file.delete() }
            }
        }
    }

    private companion object {
        const val MAX_COPIES = 10
    }
}
