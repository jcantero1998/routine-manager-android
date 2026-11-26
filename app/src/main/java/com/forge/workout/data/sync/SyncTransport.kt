package com.forge.workout.data.sync

import java.io.IOException
import kotlinx.serialization.json.JsonObject

enum class PushStatus {
    OK,
    RETRY,
    FATAL,
}

data class SyncOutboxItem(
    val outboxKey: String,
    val table: SyncTable,
    val entityId: String,
    val op: String,
    val payloadJson: String,
    val updatedAt: Long,
    val deletedAt: Long?,
    val enqueuedAt: Long,
    val attempts: Int = 0,
    val lastError: String? = null,
    val fatal: Boolean = false,
)

data class PushResult(
    val key: String,
    val status: PushStatus,
    val error: String? = null,
)

data class RemoteRow(
    val id: String,
    val dataJson: JsonObject,
    val updatedAt: Long,
    val deletedAt: Long?,
)

data class PullResult(
    val rows: List<RemoteRow>,
    val cursor: Long,
    val hasMore: Boolean,
)

class TransportException(
    val retryable: Boolean,
    override val message: String,
    val statusCode: Int? = null,
) : IOException(message)

interface SyncTransport {
    suspend fun push(entries: List<SyncOutboxItem>): List<PushResult>
    suspend fun pull(table: SyncTable, since: Long): PullResult
}
