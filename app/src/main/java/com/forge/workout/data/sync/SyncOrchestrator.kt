package com.forge.workout.data.sync

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class SyncStatus {
    DISABLED,
    IDLE,
    SYNCING,
    ERROR,
}

data class SyncUiState(
    val status: SyncStatus = SyncStatus.DISABLED,
    val pendingCount: Int = 0,
    val fatalCount: Int = 0,
    val conflictCount: Int = 0,
    val lastSyncedAt: Long? = null,
    val lastError: String? = null,
    val consecutiveFailures: Int = 0,
)

class SyncOrchestrator(
    private val outbox: SyncOutboxStore,
    private val cursors: SyncCursorStorage,
    private val transport: SyncTransport,
    private val applier: SyncApplier,
    private val scope: CoroutineScope,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val debounceMs: Long = 350L,
    private val baseBackoffMs: Long = 2_000L,
    private val maxBackoffMs: Long = 60_000L,
) {
    private val syncMutex = Mutex()
    private val _state = MutableStateFlow(SyncUiState())
    val state: StateFlow<SyncUiState> = _state.asStateFlow()

    val outboxPendingCount: Flow<Int> = outbox.observePendingCount()
    val outboxFatals: Flow<List<SyncOutboxItem>> = outbox.observeFatals()
    val tableCursors: Flow<Map<SyncTable, Long>> = cursors.observeAllCursors()

    @Volatile
    private var started = false
    private var debounceJob: Job? = null
    private var retryJob: Job? = null
    private var observerJob: Job? = null
    private var activeSyncJob: Job? = null

    fun start(triggerInitialSync: Boolean = true) {
        if (started) return
        started = true
        _state.update { it.copy(status = SyncStatus.IDLE, lastError = null) }
        ensureObservingOutbox()
        if (triggerInitialSync) {
            launchBackgroundSync()
        }
    }

    fun stop() {
        started = false
        debounceJob?.cancel()
        debounceJob = null
        retryJob?.cancel()
        retryJob = null
        observerJob?.cancel()
        observerJob = null
        activeSyncJob?.cancel()
        activeSyncJob = null
        _state.value = SyncUiState(status = SyncStatus.DISABLED)
    }

    /**
     * Stops scheduling, cancels any running background sync job, and waits for any in-flight
     * pull/push holding [syncMutex] to finish so a subsequent database wipe cannot race with it.
     */
    suspend fun stopAndAwait() {
        val jobToJoin = activeSyncJob
        stop()
        jobToJoin?.join()
        syncMutex.withLock {
            _state.value = SyncUiState(status = SyncStatus.DISABLED)
        }
    }

    fun notifyLocalChange() {
        if (!started) return
        debounceJob?.cancel()
        debounceJob = scope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            if (!started) return@launch
            runCatching { flushNow() }
        }
    }

    fun onNetworkAvailable() {
        if (!started) return
        retryJob?.cancel()
        retryJob = null
        launchBackgroundSync()
    }

    private fun launchBackgroundSync() {
        activeSyncJob?.cancel()
        activeSyncJob = scope.launch {
            try {
                syncNow()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Error state is already recorded by syncNow().
            }
        }
    }

    suspend fun syncNow(): Boolean = syncMutex.withLock {
        if (!started) return false
        retryJob?.cancel()
        retryJob = null
        _state.update { it.copy(status = SyncStatus.SYNCING, lastError = null) }

        val pullOk = pullAllInternal()
        val pushOk = flushInternal()
        val allOk = pullOk && pushOk

        if (allOk) {
            _state.update {
                it.copy(
                    status = SyncStatus.IDLE,
                    lastSyncedAt = nowMs(),
                    lastError = null,
                    consecutiveFailures = 0,
                )
            }
        } else {
            scheduleBackoffRetry()
        }
        allOk
    }

    suspend fun flushNow(): Boolean = syncMutex.withLock {
        if (!started) return false
        retryJob?.cancel()
        retryJob = null
        _state.update { it.copy(status = SyncStatus.SYNCING, lastError = null) }

        val ok = flushInternal()
        if (ok) {
            _state.update {
                it.copy(
                    status = SyncStatus.IDLE,
                    lastSyncedAt = nowMs(),
                    lastError = null,
                    consecutiveFailures = 0,
                )
            }
        } else {
            scheduleBackoffRetry()
        }
        ok
    }

    suspend fun pullTable(table: SyncTable): Int = syncMutex.withLock {
        if (!started) return 0
        pullTableInternal(table)
    }

    suspend fun retryFatals(): Int {
        val count = outbox.retryFatals()
        if (count > 0 && started) {
            flushNow()
        }
        return count
    }

    suspend fun discardFatals(): Int = outbox.discardFatals()

    suspend fun discardConflicts(): Int = outbox.discardConflicts()

    private fun ensureObservingOutbox() {
        if (observerJob != null) return
        observerJob = scope.launch {
            launch {
                outbox.observePendingCount().collectLatest { pending ->
                    _state.update { it.copy(pendingCount = pending) }
                }
            }
            launch {
                outbox.observeFatals().collectLatest { fatals ->
                    val conflicts = fatals.count { it.lastError == CONFLICT_REMOTE_NEWER }
                    _state.update {
                        it.copy(
                            fatalCount = fatals.size,
                            conflictCount = conflicts,
                        )
                    }
                }
            }
        }
    }

    private suspend fun flushInternal(): Boolean {
        var sawConflict = false
        for (round in 0 until MAX_PUSH_ROUNDS) {
            if (!started) return false
            val batch = outbox.peekPushable(SyncOutboxStore.DEFAULT_BATCH_SIZE)
            if (batch.isEmpty()) break

            val results = try {
                transport.push(batch)
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                val msg = t.message ?: "Push failed"
                recordRetryFailure(msg)
                return false
            }

            val byKey = results.associateBy { it.key }
            val succeeded = mutableListOf<SyncOutboxItem>()
            var anyRetry = false
            var firstRetryErr: String? = null

            for (item in batch) {
                val res = byKey[item.outboxKey]
                when (res?.status) {
                    PushStatus.OK -> succeeded += item
                    PushStatus.FATAL -> {
                        if (res.error == CONFLICT_REMOTE_NEWER) {
                            sawConflict = true
                        }
                        outbox.markFailed(
                            key = item.outboxKey,
                            error = res.error,
                            fatal = true,
                            expectedUpdatedAt = item.updatedAt,
                            expectedOp = item.op,
                        )
                    }
                    PushStatus.RETRY, null -> {
                        anyRetry = true
                        val err = res?.error ?: "Retry requested"
                        if (firstRetryErr == null) firstRetryErr = err
                        outbox.markFailed(
                            key = item.outboxKey,
                            error = err,
                            fatal = false,
                            expectedUpdatedAt = item.updatedAt,
                            expectedOp = item.op,
                        )
                    }
                }
            }

            outbox.markPushed(succeeded)

            if (anyRetry) {
                recordRetryFailure(firstRetryErr ?: "Push retry needed")
                return false
            }
            if (batch.size < SyncOutboxStore.DEFAULT_BATCH_SIZE) {
                break
            }
        }

        if (sawConflict && started) {
            // Pull latest remote state immediately so conflicts converge cleanly.
            pullAllInternal()
        }
        return true
    }

    private suspend fun pullAllInternal(): Boolean {
        return try {
            pullTableInternal(SyncTable.EXERCISES)
            pullTableInternal(SyncTable.ROUTINES)
            val remaining = listOf(
                SyncTable.MESOCYCLES,
                SyncTable.SESSIONS,
                SyncTable.BODYWEIGHT,
                SyncTable.MEASUREMENTS,
                SyncTable.PROFILES,
                SyncTable.TRAINER_PROFILES,
            )
            coroutineScope {
                remaining.map { table ->
                    async { pullTableInternal(table) }
                }.awaitAll()
            }
            true
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            recordRetryFailure(t.message ?: "Pull failed")
            false
        }
    }

    private suspend fun pullTableInternal(table: SyncTable): Int {
        var appliedCount = 0
        for (page in 0 until MAX_PULL_PAGES) {
            if (!started) break
            val cursor = cursors.getCursor(table)
            val result = transport.pull(table, cursor)
            if (result.rows.isNotEmpty()) {
                val outcomes = applier.applyBatch(table, result.rows)
                appliedCount += outcomes.count { it == SyncApplyOutcome.APPLIED }
            }
            if (result.cursor > cursor) {
                cursors.setCursor(table, result.cursor)
            }
            if (!result.hasMore) break
        }
        return appliedCount
    }

    private fun recordRetryFailure(error: String) {
        _state.update {
            it.copy(
                status = if (started) SyncStatus.ERROR else SyncStatus.DISABLED,
                lastError = error,
                consecutiveFailures = it.consecutiveFailures + 1,
            )
        }
    }

    private fun scheduleBackoffRetry() {
        if (!started) return
        retryJob?.cancel()
        val failures = _state.value.consecutiveFailures.coerceAtLeast(1)
        val shift = (failures - 1).coerceIn(0, 10)
        val waitMs = minOf(maxBackoffMs, baseBackoffMs * (1L shl shift))
        retryJob = scope.launch {
            delay(waitMs)
            retryJob = null
            if (started) {
                runCatching { syncNow() }
            }
        }
    }

    companion object {
        const val MAX_PULL_PAGES = 100
        const val MAX_PUSH_ROUNDS = 40
    }
}
