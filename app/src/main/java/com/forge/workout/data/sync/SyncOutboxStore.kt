package com.forge.workout.data.sync

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface SyncOutboxBackend {
    suspend fun <T> inTransaction(block: suspend () -> T): T
    fun observePendingCount(): Flow<Int>
    fun observeFatals(): Flow<List<SyncOutboxItem>>
    suspend fun getAll(): List<SyncOutboxItem>
    suspend fun getByKey(key: String): SyncOutboxItem?
    suspend fun peekPushable(limit: Int): List<SyncOutboxItem>
    suspend fun upsert(item: SyncOutboxItem)
    suspend fun deleteByKey(key: String)
    suspend fun retryFatals(): Int
    suspend fun discardFatals(): Int
    suspend fun discardConflicts(): Int
    suspend fun deleteAll()
}

class SyncOutboxStore(
    private val backend: SyncOutboxBackend,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {
    private val mutex = Mutex()

    fun observePendingCount(): Flow<Int> = backend.observePendingCount()

    fun observeFatals(): Flow<List<SyncOutboxItem>> = backend.observeFatals()

    suspend fun getAll(): List<SyncOutboxItem> = backend.getAll()

    suspend fun getByKey(key: String): SyncOutboxItem? = backend.getByKey(key)

    suspend fun peekPushable(limit: Int = DEFAULT_BATCH_SIZE): List<SyncOutboxItem> =
        backend.peekPushable(limit)

    suspend fun enqueue(
        table: SyncTable,
        entityId: String,
        op: String,
        payloadJson: String,
        updatedAt: Long,
        deletedAt: Long? = null,
    ) {
        val key = outboxKey(table, entityId)
        mutex.withLock {
            backend.inTransaction {
                val existing = backend.getByKey(key)
                if (existing != null && existing.updatedAt > updatedAt) {
                    // Newer local mutation already queued; do not regress it.
                    return@inTransaction
                }

                val effectiveDeletedAt = if (op == OP_DELETE) {
                    deletedAt ?: updatedAt
                } else {
                    null
                }
                val mergedPayload = if (op == OP_DELETE) {
                    // Keep rich payload fields when downgrading an existing upsert to a delete tombstone.
                    val basePayload = if (
                        existing != null &&
                        payloadJson.length < existing.payloadJson.length
                    ) {
                        existing.payloadJson
                    } else {
                        payloadJson
                    }
                    PwaSyncCodec.stampTombstone(basePayload, effectiveDeletedAt!!, updatedAt)
                } else {
                    payloadJson
                }

                backend.upsert(
                    SyncOutboxItem(
                        outboxKey = key,
                        table = table,
                        entityId = entityId,
                        op = op,
                        payloadJson = mergedPayload,
                        updatedAt = updatedAt,
                        deletedAt = effectiveDeletedAt,
                        enqueuedAt = nowMs(),
                        attempts = 0,
                        lastError = null,
                        fatal = false,
                    ),
                )
            }
        }
    }

    suspend fun markPushed(items: List<SyncOutboxItem>) {
        if (items.isEmpty()) return
        mutex.withLock {
            backend.inTransaction {
                for (pushed in items) {
                    val current = backend.getByKey(pushed.outboxKey) ?: continue
                    if (
                        current.op == pushed.op &&
                        current.updatedAt == pushed.updatedAt &&
                        current.deletedAt == pushed.deletedAt
                    ) {
                        backend.deleteByKey(pushed.outboxKey)
                    }
                }
            }
        }
    }

    suspend fun markFailed(
        key: String,
        error: String?,
        fatal: Boolean,
        expectedUpdatedAt: Long? = null,
        expectedOp: String? = null,
    ) {
        mutex.withLock {
            backend.inTransaction {
                val current = backend.getByKey(key) ?: return@inTransaction
                if (expectedUpdatedAt != null && current.updatedAt != expectedUpdatedAt) {
                    // A newer local edit replaced this outbox item while the old push was in flight.
                    return@inTransaction
                }
                if (expectedOp != null && current.op != expectedOp) {
                    return@inTransaction
                }
                backend.upsert(
                    current.copy(
                        attempts = current.attempts + 1,
                        lastError = error,
                        fatal = fatal,
                    ),
                )
            }
        }
    }

    suspend fun retryFatals(): Int = mutex.withLock {
        backend.inTransaction {
            backend.retryFatals()
        }
    }

    suspend fun discardFatals(): Int = mutex.withLock {
        backend.inTransaction {
            backend.discardFatals()
        }
    }

    suspend fun discardConflicts(): Int = mutex.withLock {
        backend.inTransaction {
            backend.discardConflicts()
        }
    }

    suspend fun clear() = mutex.withLock {
        backend.deleteAll()
    }

    companion object {
        const val OP_UPSERT = "upsert"
        const val OP_DELETE = "delete"
        const val DEFAULT_BATCH_SIZE = 25
    }
}
