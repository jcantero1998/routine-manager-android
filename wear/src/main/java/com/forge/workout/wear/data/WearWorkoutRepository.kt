package com.forge.workout.wear.data

import android.content.Context
import android.net.Uri
import android.util.Log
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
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

    private val _connectionState = MutableStateFlow(WearConnectionState.CONNECTING)
    val connectionState: StateFlow<WearConnectionState> = _connectionState.asStateFlow()

    @Volatile
    private var started = false

    fun start() {
        if (started) return
        started = true
        runCatching {
            dataClient.addListener(this)
        }
        scope.launch {
            loadInitialDataItem()
            requestSync()
        }
    }

    fun onSnapshotBytesReceived(bytes: ByteArray) {
        val decoded = WearProtocolCodec.decodeSnapshot(bytes) ?: return
        _snapshot.value = decoded
        _connectionState.value = WearConnectionState.CONNECTED
        WearOngoingActivityHelper.sync(appContext, decoded)
        WearRestAlertScheduler.sync(appContext, decoded)
    }

    fun requestSync() {
        sendCommand(WearCommand(type = WearCommand.Type.REQUEST_SYNC, sentAtEpochMs = System.currentTimeMillis()))
    }

    fun sendCommand(command: WearCommand) {
        scope.launch {
            val payload = WearProtocolCodec.encodeCommand(
                command.copy(sentAtEpochMs = System.currentTimeMillis()),
            )
            val nodeId = resolvePhoneNodeId()
            if (nodeId == null) {
                _connectionState.value = WearConnectionState.PHONE_UNREACHABLE
                return@launch
            }
            val sent = runCatching {
                messageClient.sendMessage(nodeId, WearProtocolPaths.WORKOUT_COMMAND_PATH, payload).await()
                true
            }.onFailure { err ->
                Log.w("WearWorkoutRepo", "sendMessage failed for ${command.type}", err)
            }.getOrDefault(false)

            _connectionState.value = if (sent) {
                WearConnectionState.CONNECTED
            } else {
                WearConnectionState.PHONE_UNREACHABLE
            }
        }
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        try {
            for (event in dataEvents) {
                if (event.type == DataEvent.TYPE_CHANGED &&
                    event.dataItem.uri.path == WearProtocolPaths.WORKOUT_STATE_DATA_PATH
                ) {
                    val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                    val bytes = dataMap.getByteArray(WearProtocolPaths.KEY_STATE_JSON) ?: continue
                    onSnapshotBytesReceived(bytes)
                }
            }
        } finally {
            dataEvents.release()
        }
    }

    private suspend fun loadInitialDataItem() {
        runCatching {
            val uri = Uri.parse("wear://*${WearProtocolPaths.WORKOUT_STATE_DATA_PATH}")
            val items = dataClient.getDataItems(uri).await()
            try {
                for (item in items) {
                    val dataMap = DataMapItem.fromDataItem(item).dataMap
                    val bytes = dataMap.getByteArray(WearProtocolPaths.KEY_STATE_JSON) ?: continue
                    onSnapshotBytesReceived(bytes)
                }
            } finally {
                items.release()
            }
        }
    }

    private suspend fun resolvePhoneNodeId(): String? {
        val capNodes = runCatching {
            capabilityClient
                .getCapability(WearProtocolPaths.CAPABILITY_PHONE_APP, CapabilityClient.FILTER_REACHABLE)
                .await()
                .nodes
        }.getOrNull().orEmpty()

        val bestCap = capNodes.firstOrNull { it.isNearby } ?: capNodes.firstOrNull()
        if (bestCap != null) return bestCap.id

        val connected = runCatching {
            nodeClient.connectedNodes.await()
        }.getOrNull().orEmpty()
        return (connected.firstOrNull { it.isNearby } ?: connected.firstOrNull())?.id
    }
}
