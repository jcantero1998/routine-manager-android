package com.forge.workout.data.sync

import com.forge.workout.data.auth.AuthManager
import com.forge.workout.data.security.BoundedIo
import java.io.IOException
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class SupabaseSyncTransport(
    private val httpClient: OkHttpClient,
    rawBaseUrl: String,
    private val publishableKey: String,
    private val authManager: AuthManager,
) : SyncTransport {

    private val baseUrl = rawBaseUrl.trimEnd('/')
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override suspend fun push(entries: List<SyncOutboxItem>): List<PushResult> {
        if (entries.isEmpty()) return emptyList()
        val userId = authManager.currentUser.value?.id
        val token = authManager.getValidAccessToken()
        if (userId.isNullOrBlank() || token.isNullOrBlank()) {
            return entries.map { PushResult(it.outboxKey, PushStatus.RETRY, "Not authenticated") }
        }

        val resultsByKey = LinkedHashMap<String, PushResult>(entries.size)
        val byTable = entries.groupBy { it.table }

        for ((table, tableEntries) in byTable) {
            if (tableEntries.size == 1) {
                val single = tableEntries.first()
                resultsByKey[single.outboxKey] = pushSingle(table, single, userId, token)
            } else {
                val batchResults = pushBatchWithFallback(table, tableEntries, userId, token)
                for (res in batchResults) {
                    resultsByKey[res.key] = res
                }
            }
        }

        return entries.map { entry ->
            resultsByKey[entry.outboxKey] ?: PushResult(entry.outboxKey, PushStatus.RETRY, "Missing result")
        }
    }

    private suspend fun pushBatchWithFallback(
        table: SyncTable,
        entries: List<SyncOutboxItem>,
        userId: String,
        initialToken: String,
    ): List<PushResult> {
        val validEntries = mutableListOf<Pair<SyncOutboxItem, JsonObject>>()
        val immediateResults = mutableMapOf<String, PushResult>()
        for (entry in entries) {
            val row = buildUpsertRow(entry, userId)
            if (row == null) {
                immediateResults[entry.outboxKey] =
                    PushResult(entry.outboxKey, PushStatus.FATAL, "Invalid local payload JSON")
            } else {
                validEntries += entry to row
            }
        }

        if (validEntries.isEmpty()) {
            return entries.mapNotNull { immediateResults[it.outboxKey] }
        }

        val payload = buildJsonArray {
            for ((_, row) in validEntries) add(row)
        }.toString()

        return when (val outcome = executeUpsert(table, payload, initialToken)) {
            is UpsertHttpOutcome.Success -> {
                for ((entry, _) in validEntries) {
                    immediateResults[entry.outboxKey] = PushResult(entry.outboxKey, PushStatus.OK)
                }
                entries.mapNotNull { immediateResults[it.outboxKey] }
            }

            is UpsertHttpOutcome.Retryable -> {
                for ((entry, _) in validEntries) {
                    immediateResults[entry.outboxKey] =
                        PushResult(entry.outboxKey, PushStatus.RETRY, outcome.error)
                }
                entries.mapNotNull { immediateResults[it.outboxKey] }
            }

            is UpsertHttpOutcome.Rejected -> {
                // One row in the batch may have triggered a conflict or constraint failure.
                // Re-run rows individually so healthy siblings succeed.
                val freshToken = authManager.getValidAccessToken() ?: initialToken
                for ((entry, _) in validEntries) {
                    immediateResults[entry.outboxKey] = pushSingle(table, entry, userId, freshToken)
                }
                entries.mapNotNull { immediateResults[it.outboxKey] }
            }
        }
    }

    private suspend fun pushSingle(
        table: SyncTable,
        entry: SyncOutboxItem,
        userId: String,
        initialToken: String,
    ): PushResult {
        val row = buildUpsertRow(entry, userId)
            ?: return PushResult(entry.outboxKey, PushStatus.FATAL, "Invalid local payload JSON")
        val payload = JsonArray(listOf(row)).toString()
        return when (val outcome = executeUpsert(table, payload, initialToken)) {
            is UpsertHttpOutcome.Success -> PushResult(entry.outboxKey, PushStatus.OK)
            is UpsertHttpOutcome.Retryable -> PushResult(entry.outboxKey, PushStatus.RETRY, outcome.error)
            is UpsertHttpOutcome.Rejected -> PushResult(entry.outboxKey, outcome.status, outcome.error)
        }
    }

    private suspend fun executeUpsert(
        table: SyncTable,
        bodyJson: String,
        initialToken: String,
    ): UpsertHttpOutcome {
        val url = "$baseUrl/rest/v1/${table.wireName}?on_conflict=user_id,id"
        var activeToken = initialToken
        for (attempt in 0..1) {
            val request = Request.Builder()
                .url(url)
                .post(bodyJson.toRequestBody(jsonMediaType))
                .header("apikey", publishableKey)
                .header("Authorization", "Bearer $activeToken")
                .header("Prefer", "resolution=merge-duplicates,return=minimal")
                .header("Content-Type", "application/json; charset=utf-8")
                .header("Accept", "application/json")
                .build()

            val response = try {
                withContext(Dispatchers.IO) {
                    httpClient.newCall(request).execute()
                }
            } catch (e: IOException) {
                return UpsertHttpOutcome.Retryable(e.message ?: "Network error")
            }

            var retryUnauthorized = false
            val outcome: UpsertHttpOutcome? = response.use { resp ->
                val rawBody = BoundedIo.readBodyStringBounded(resp.body, BoundedIo.MAX_SYNC_RESPONSE_BYTES)
                when {
                    resp.isSuccessful -> UpsertHttpOutcome.Success
                    resp.code == 401 && attempt == 0 -> {
                        retryUnauthorized = true
                        null
                    }
                    resp.code == 401 || resp.code == 408 || resp.code == 429 || resp.code >= 500 -> {
                        UpsertHttpOutcome.Retryable("HTTP ${resp.code}: ${extractErrorMessage(rawBody)}")
                    }
                    else -> classifyPostgrestError(resp.code, rawBody)
                }
            }

            if (outcome != null) return outcome
            if (retryUnauthorized) {
                val refreshed = authManager.getValidAccessToken(forceRefresh = true)
                if (refreshed.isNullOrBlank()) {
                    return UpsertHttpOutcome.Retryable("Authentication expired")
                }
                activeToken = refreshed
            }
        }
        return UpsertHttpOutcome.Retryable("Authentication retry exhausted")
    }

    override suspend fun pull(table: SyncTable, since: Long): PullResult {
        val userId = authManager.currentUser.value?.id
            ?: throw TransportException(retryable = false, message = "Not authenticated", statusCode = 401)
        val initialFilter = if (since > 0L) "&updated_at=gt.$since" else ""
        val encodedUserId = URLEncoder.encode(userId, "UTF-8")
        val primaryUrl = "$baseUrl/rest/v1/${table.wireName}" +
            "?select=id,data,updated_at,deleted_at&user_id=eq.$encodedUserId$initialFilter&order=updated_at.asc,id.asc&limit=$PULL_LIMIT"

        val primaryRows = fetchPullPage(primaryUrl)
        val allRows = primaryRows.toMutableList()
        var boundaryTs = primaryRows.maxOfOrNull { it.updatedAt } ?: since

        // If a page fills up, drain any remaining rows sharing the boundary updated_at timestamp
        // using id keyset pagination so the next `updated_at=gt.$boundaryTs` pull never skips them.
        if (primaryRows.size >= PULL_LIMIT && primaryRows.isNotEmpty()) {
            var lastId = primaryRows.last().id
            while (true) {
                val encodedId = URLEncoder.encode(lastId, "UTF-8")
                val tieBreakerUrl = "$baseUrl/rest/v1/${table.wireName}" +
                    "?select=id,data,updated_at,deleted_at&user_id=eq.$encodedUserId" +
                    "&updated_at=eq.$boundaryTs&id=gt.$encodedId&order=id.asc&limit=$PULL_LIMIT"
                val extra = fetchPullPage(tieBreakerUrl)
                if (extra.isEmpty()) break
                allRows += extra
                val nextLastId = extra.last().id
                if (extra.size < PULL_LIMIT || nextLastId == lastId) break
                lastId = nextLastId
            }
        }

        val nextCursor = maxOf(since, boundaryTs)
        val hasMore = primaryRows.size >= PULL_LIMIT && nextCursor > since
        return PullResult(rows = allRows, cursor = nextCursor, hasMore = hasMore)
    }

    private suspend fun fetchPullPage(url: String): List<RemoteRow> {
        var activeToken = authManager.getValidAccessToken()
            ?: throw TransportException(retryable = false, message = "Not authenticated", statusCode = 401)

        for (attempt in 0..1) {
            val request = Request.Builder()
                .url(url)
                .get()
                .header("apikey", publishableKey)
                .header("Authorization", "Bearer $activeToken")
                .header("Accept", "application/json")
                .build()

            val response = try {
                withContext(Dispatchers.IO) {
                    httpClient.newCall(request).execute()
                }
            } catch (e: IOException) {
                throw TransportException(retryable = true, message = e.message ?: "Network error")
            }

            var retryUnauthorized = false
            val pageRows: List<RemoteRow>? = response.use { resp ->
                val rawBody = BoundedIo.readBodyStringBounded(resp.body, BoundedIo.MAX_SYNC_RESPONSE_BYTES)
                if (resp.isSuccessful) {
                    parsePullRows(rawBody)
                } else if (resp.code == 401 && attempt == 0) {
                    retryUnauthorized = true
                    null
                } else {
                    val retryable = resp.code == 408 || resp.code == 429 || resp.code >= 500
                    throw TransportException(
                        retryable = retryable,
                        message = "HTTP ${resp.code}: ${extractErrorMessage(rawBody)}",
                        statusCode = resp.code,
                    )
                }
            }

            if (pageRows != null) return pageRows
            if (retryUnauthorized) {
                val refreshed = authManager.getValidAccessToken(forceRefresh = true)
                if (refreshed.isNullOrBlank()) {
                    throw TransportException(retryable = true, message = "Authentication expired", statusCode = 401)
                }
                activeToken = refreshed
            }
        }
        throw TransportException(retryable = true, message = "Authentication retry exhausted", statusCode = 401)
    }

    private fun buildUpsertRow(entry: SyncOutboxItem, userId: String): JsonObject? {
        val dataObj = runCatching { json.parseToJsonElement(entry.payloadJson).jsonObject }.getOrNull()
            ?: return null
        return buildJsonObject {
            put("user_id", userId)
            put("id", entry.entityId)
            put("data", dataObj)
            put("updated_at", entry.updatedAt)
            if (entry.deletedAt != null) {
                put("deleted_at", entry.deletedAt)
            } else {
                put("deleted_at", JsonNull)
            }
        }
    }

    private fun parsePullRows(rawBody: String): List<RemoteRow> {
        if (rawBody.isBlank()) return emptyList()
        val array = runCatching { json.parseToJsonElement(rawBody).jsonArray }.getOrNull()
            ?: return emptyList()
        val result = ArrayList<RemoteRow>(array.size)
        for (element in array) {
            val obj = element as? JsonObject ?: continue
            val id = (obj["id"] as? JsonPrimitive)?.content ?: continue
            val dataObj = obj["data"] as? JsonObject ?: continue
            val updatedAt = (obj["updated_at"] as? JsonPrimitive)?.longOrNull
                ?: PwaSyncCodec.extractEnvelope(dataObj)?.updatedAt
                ?: 0L
            val deletedAt = (obj["deleted_at"] as? JsonPrimitive)?.longOrNull
                ?: PwaSyncCodec.extractEnvelope(dataObj)?.deletedAt
            result += RemoteRow(
                id = id,
                dataJson = dataObj,
                updatedAt = updatedAt,
                deletedAt = deletedAt,
            )
        }
        return result
    }

    private fun classifyPostgrestError(statusCode: Int, rawBody: String): UpsertHttpOutcome.Rejected {
        val parsed = runCatching { json.parseToJsonElement(rawBody).jsonObject }.getOrNull()
        val pgCode = (parsed?.get("code") as? JsonPrimitive)?.content
        val msg = (parsed?.get("message") as? JsonPrimitive)?.content
            ?: (parsed?.get("details") as? JsonPrimitive)?.content
            ?: (parsed?.get("hint") as? JsonPrimitive)?.content
            ?: rawBody.ifBlank { "HTTP $statusCode" }

        if (msg.contains(CONFLICT_REMOTE_NEWER, ignoreCase = true) ||
            rawBody.contains(CONFLICT_REMOTE_NEWER, ignoreCase = true)
        ) {
            return UpsertHttpOutcome.Rejected(PushStatus.FATAL, CONFLICT_REMOTE_NEWER)
        }
        if (pgCode != null && pgCode in FATAL_PG_CODES) {
            return UpsertHttpOutcome.Rejected(PushStatus.FATAL, "pg:$pgCode: $msg")
        }
        val status = if (statusCode in 400..499) PushStatus.FATAL else PushStatus.RETRY
        return UpsertHttpOutcome.Rejected(status, "HTTP $statusCode: $msg")
    }

    private fun extractErrorMessage(rawBody: String): String {
        val parsed = runCatching { json.parseToJsonElement(rawBody).jsonObject }.getOrNull()
        return (parsed?.get("message") as? JsonPrimitive)?.content
            ?: (parsed?.get("error_description") as? JsonPrimitive)?.content
            ?: (parsed?.get("error") as? JsonPrimitive)?.content
            ?: rawBody.take(160)
    }

    private sealed interface UpsertHttpOutcome {
        data object Success : UpsertHttpOutcome
        data class Retryable(val error: String) : UpsertHttpOutcome
        data class Rejected(val status: PushStatus, val error: String) : UpsertHttpOutcome
    }

    companion object {
        const val PULL_LIMIT = 500
        val FATAL_PG_CODES = setOf("22P02", "23502", "23503", "23505", "42P01", "42501")
    }
}
