package com.forge.workout.wear.data

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.core.net.toUri
import com.forge.workout.wear.protocol.WearCommand
import com.forge.workout.wear.protocol.WearProtocolCodec
import com.forge.workout.wear.protocol.WearProtocolPaths
import com.forge.workout.wear.protocol.WearWorkoutSnapshot
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

enum class WearConnectionState {
    CONNECTING,
    CONNECTED,
    PHONE_UNREACHABLE,
}

class WearWorkoutRepository(context: Context) : DataClient.OnDataChangedListener {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val dataClient by lazy { Wearable.getDataClient(appContext) }
    private val messageClient by lazy { Wearable.getMessageClient(appContext) }
    private val capabilityClient by lazy { Wearable.getCapabilityClient(appContext) }
    private val nodeClient by lazy { Wearable.getNodeClient(appContext) }

    private val _snapshot = MutableStateFlow(WearWorkoutSnapshot())
    val snapshot: StateFlow<WearWorkoutSnapshot> = _snapshot.asStateFlow()

    private val _clockAnchor = MutableStateFlow<WearClockAnchor?>(null)
    val clockAnchor: StateFlow<WearClockAnchor?> = _clockAnchor.asStateFlow()

    private val _connectionState = MutableStateFlow(WearConnectionState.CONNECTING)
    val connectionState: StateFlow<WearConnectionState> = _connectionState.asStateFlow()

    private val snapshotLock = Any()
    private var lastUpdatedAtEpochMs: Long = 0L

    private val commandMutex = Mutex()
    private var cachedPhoneNodeId: String? = null

    @Volatile
    private var lastSyncRequestElapsedMs: Long = 0L

    @Volatile
    private var started = false

    fun start() {
        if (started) return
        started = true
        try {
            dataClient.addListener(this)
        } catch (err: Exception) {
            Log.w(TAG, "Failed to register DataClient listener", err)
        }
        scope.launch {
            loadInitialDataItem()
            requestSync(force = true)
        }
    }

    fun onSnapshotBytesReceived(bytes: ByteArray, fromLiveEvent: Boolean = true) {
        val decoded = WearProtocolCodec.decodeSnapshot(bytes) ?: return
        val anchor: WearClockAnchor?
        synchronized(snapshotLock) {
            if (decoded.updatedAtEpochMs > 0L && decoded.updatedAtEpochMs <= lastUpdatedAtEpochMs) {
                if (fromLiveEvent) {
                    _connectionState.value = WearConnectionState.CONNECTED
                }
                return
            }
            if (decoded.updatedAtEpochMs > 0L) {
                lastUpdatedAtEpochMs = decoded.updatedAtEpochMs
            }
            anchor = if (fromLiveEvent && decoded.updatedAtEpochMs > 0L) {
                WearClockAnchor(
                    receivedElapsedMs = SystemClock.elapsedRealtime(),
                    snapshotUpdatedAtEpochMs = decoded.updatedAtEpochMs,
                )
            } else {
                _clockAnchor.value
            }
            _snapshot.value = decoded
            _clockAnchor.value = anchor
            if (fromLiveEvent) {
                _connectionState.value = WearConnectionState.CONNECTED
            }
        }
        WearOngoingActivityHelper.sync(appContext, decoded, anchor)
        WearRestAlertScheduler.sync(appContext, decoded, anchor)
    }

    fun onSnapshotDeleted() {
        synchronized(snapshotLock) {
            lastUpdatedAtEpochMs = 0L
            _snapshot.value = WearWorkoutSnapshot()
            _clockAnchor.value = null
        }
        WearOngoingActivityHelper.cancel(appContext)
        WearRestAlertScheduler.cancelAlarm(appContext)
        WearRestAlertScheduler.cancelCompletionNotification(appContext)
    }

    fun requestSync(force: Boolean = false) {
        val nowElapsed = SystemClock.elapsedRealtime()
        if (!force && lastSyncRequestElapsedMs > 0L && nowElapsed - lastSyncRequestElapsedMs < SYNC_DEBOUNCE_MS) {
            return
        }
        lastSyncRequestElapsedMs = nowElapsed
        sendCommand(WearCommand(type = WearCommand.Type.REQUEST_SYNC, sentAtEpochMs = System.currentTimeMillis()))
    }

    fun sendCommand(command: WearCommand) {
        scope.launch {
            commandMutex.withLock {
                val enriched = command.copy(
                    sentAtEpochMs = System.currentTimeMillis(),
                    sessionId = command.sessionId ?: if (command.type != WearCommand.Type.REQUEST_SYNC) {
                        _snapshot.value.sessionId
                    } else {
                        null
                    },
                    commandId = command.commandId ?: UUID.randomUUID().toString(),
                )
                val payload = WearProtocolCodec.encodeCommand(enriched)
                val sent = sendToPhoneWithRetry(command.type, payload)
                _connectionState.value = if (sent) {
                    WearConnectionState.CONNECTED
                } else {
                    WearConnectionState.PHONE_UNREACHABLE
                }
            }
        }
    }

    private suspend fun sendToPhoneWithRetry(type: WearCommand.Type, payload: ByteArray): Boolean {
        val firstNodeId = cachedPhoneNodeId ?: resolvePhoneNodeId()?.also { cachedPhoneNodeId = it }
            ?: return false

        if (trySendMessage(firstNodeId, type, payload)) {
            return true
        }

        // Cached node may have become stale; refresh once and retry.
        cachedPhoneNodeId = null
        val refreshedNodeId = resolvePhoneNodeId()?.also { cachedPhoneNodeId = it } ?: return false
        if (refreshedNodeId == firstNodeId) {
            return false
        }
        return trySendMessage(refreshedNodeId, type, payload)
    }

    private suspend fun trySendMessage(
        nodeId: String,
        type: WearCommand.Type,
        payload: ByteArray,
    ): Boolean = try {
        messageClient.sendMessage(nodeId, WearProtocolPaths.WORKOUT_COMMAND_PATH, payload).await()
        true
    } catch (ce: CancellationException) {
        throw ce
    } catch (err: Exception) {
        Log.w(TAG, "sendMessage failed for $type to $nodeId", err)
        false
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        try {
            for (event in dataEvents) {
                if (event.dataItem.uri.path != WearProtocolPaths.WORKOUT_STATE_DATA_PATH) continue
                when (event.type) {
                    DataEvent.TYPE_CHANGED -> {
                        val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                        val bytes = dataMap.getByteArray(WearProtocolPaths.KEY_STATE_JSON) ?: continue
                        onSnapshotBytesReceived(bytes, fromLiveEvent = true)
                    }
                    DataEvent.TYPE_DELETED -> onSnapshotDeleted()
                }
            }
        } finally {
            dataEvents.release()
        }
    }

    private suspend fun loadInitialDataItem() {
        try {
            val uri = "wear://*${WearProtocolPaths.WORKOUT_STATE_DATA_PATH}".toUri()
            val items = dataClient.getDataItems(uri).await()
            var newestBytes: ByteArray? = null
            var newestUpdatedAt = Long.MIN_VALUE
            try {
                for (item in items) {
                    val dataMap = DataMapItem.fromDataItem(item).dataMap
                    val bytes = dataMap.getByteArray(WearProtocolPaths.KEY_STATE_JSON) ?: continue
                    val updatedAt = dataMap.getLong(WearProtocolPaths.KEY_UPDATED_AT, 0L)
                    if (newestBytes == null || updatedAt >= newestUpdatedAt) {
                        newestBytes = bytes
                        newestUpdatedAt = updatedAt
                    }
                }
            } finally {
                items.release()
            }
            if (newestBytes != null) {
                onSnapshotBytesReceived(newestBytes, fromLiveEvent = false)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Exception) {
            Log.d(TAG, "Failed to load cached DataItem", err)
        }
    }

    private suspend fun resolvePhoneNodeId(): String? {
        val capNodes = try {
            capabilityClient
                .getCapability(WearProtocolPaths.CAPABILITY_PHONE_APP, CapabilityClient.FILTER_REACHABLE)
                .await()
                .nodes
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            emptySet()
        }

        val bestCap = capNodes.firstOrNull { it.isNearby } ?: capNodes.firstOrNull()
        if (bestCap != null) return bestCap.id

        val connected = try {
            nodeClient.connectedNodes.await()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            emptyList()
        }
        return (connected.firstOrNull { it.isNearby } ?: connected.firstOrNull())?.id
    }

    private companion object {
        const val TAG = "WearWorkoutRepo"
        const val SYNC_DEBOUNCE_MS = 1_500L
    }
}
