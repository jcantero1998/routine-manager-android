package com.forge.workout.data.sync

import com.forge.workout.data.auth.AuthManager
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

enum class RealtimeStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
}

data class RealtimeUiState(
    val status: RealtimeStatus = RealtimeStatus.DISCONNECTED,
    val lastEventAt: Long? = null,
    val lastError: String? = null,
)

class SupabaseRealtimeClient(
    private val httpClient: OkHttpClient,
    rawBaseUrl: String,
    private val publishableKey: String,
    private val authManager: AuthManager,
    private val applier: SyncApplier,
    private val applierBackend: SyncApplierBackend,
    private val pullExercisesFirst: suspend () -> Unit,
    private val pullTableFallback: suspend (SyncTable) -> Unit,
    private val scope: CoroutineScope,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val wsBaseUrl = rawBaseUrl.trimEnd('/')
        .replaceFirst("https://", "wss://")
        .replaceFirst("http://", "ws://")

    private val _state = MutableStateFlow(RealtimeUiState())
    val state: StateFlow<RealtimeUiState> = _state.asStateFlow()

    private val refCounter = AtomicInteger(1)
    private val messageMutex = Mutex()

    @Volatile
    private var activeUserId: String? = null
    @Volatile
    private var activeSocket: WebSocket? = null
    @Volatile
    private var joinRef: String? = null
    @Volatile
    private var reconnectAttempts = 0

    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null

    fun start(userId: String) {
        if (activeUserId == userId && activeSocket != null) return
        stop()
        activeUserId = userId
        reconnectAttempts = 0
        connectSocket(userId)
    }

    fun stop() {
        activeUserId = null
        heartbeatJob?.cancel()
        heartbeatJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        joinRef = null
        val ws = activeSocket
        activeSocket = null
        runCatching { ws?.close(1000, "Signed out") }
        _state.value = RealtimeUiState(status = RealtimeStatus.DISCONNECTED)
    }

    fun reconnectIfNeeded() {
        val userId = activeUserId ?: return
        if (_state.value.status == RealtimeStatus.DISCONNECTED) {
            reconnectJob?.cancel()
            reconnectJob = null
            connectSocket(userId)
        }
    }

    private fun connectSocket(userId: String) {
        if (activeUserId != userId) return
        _state.update { it.copy(status = RealtimeStatus.CONNECTING, lastError = null) }

        val url = "$wsBaseUrl/realtime/v1/websocket?apikey=$publishableKey&vsn=1.0.0"
        val request = Request.Builder().url(url).build()
        val socket = httpClient.newWebSocket(request, Listener(userId))
        activeSocket = socket
    }

    private inner class Listener(
        private val ownerUserId: String,
    ) : WebSocketListener() {

        override fun onOpen(webSocket: WebSocket, response: Response) {
            if (activeUserId != ownerUserId || activeSocket !== webSocket) {
                webSocket.close(1000, "Stale socket")
                return
            }
            scope.launch {
                val token = authManager.getValidAccessToken()
                if (token.isNullOrBlank() || activeUserId != ownerUserId || activeSocket !== webSocket) {
                    webSocket.close(1000, "No token")
                    return@launch
                }
                sendJoin(webSocket, ownerUserId, token)
                startHeartbeat(webSocket, ownerUserId)
            }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (activeUserId != ownerUserId || activeSocket !== webSocket) return
            scope.launch {
                messageMutex.withLock {
                    if (activeUserId != ownerUserId || activeSocket !== webSocket) return@withLock
                    handleIncomingMessage(text)
                }
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (activeSocket !== webSocket) return
            handleDisconnect(ownerUserId, t.message ?: "Realtime connection failed")
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (activeSocket !== webSocket) return
            handleDisconnect(ownerUserId, if (code == 1000) null else reason.ifBlank { "Closed ($code)" })
        }
    }

    private fun sendJoin(socket: WebSocket, userId: String, accessToken: String) {
        val ref = refCounter.getAndIncrement().toString()
        joinRef = ref
        val topic = "realtime:sync-user-$userId"
        val changes = buildJsonArray {
            for (table in SyncTable.entries) {
                add(
                    buildJsonObject {
                        put("event", "*")
                        put("schema", "public")
                        put("table", table.wireName)
                        put("filter", "user_id=eq.$userId")
                    },
                )
            }
        }
        val frame = buildJsonObject {
            put("topic", topic)
            put("event", "phx_join")
            put(
                "payload",
                buildJsonObject {
                    put(
                        "config",
                        buildJsonObject {
                            put("broadcast", buildJsonObject { put("self", false) })
                            put("presence", buildJsonObject { put("key", "") })
                            put("postgres_changes", changes)
                        },
                    )
                    put("access_token", accessToken)
                },
            )
            put("ref", ref)
            put("join_ref", ref)
        }.toString()
        socket.send(frame)
    }

    private fun startHeartbeat(socket: WebSocket, userId: String) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (activeUserId == userId && activeSocket === socket) {
                delay(HEARTBEAT_INTERVAL_MS)
                if (activeUserId != userId || activeSocket !== socket) break
                val ref = refCounter.getAndIncrement().toString()
                val heartbeat = buildJsonObject {
                    put("topic", "phoenix")
                    put("event", "heartbeat")
                    put("payload", buildJsonObject { })
                    put("ref", ref)
                }.toString()
                socket.send(heartbeat)

                val freshToken = authManager.getValidAccessToken(forceRefresh = false)
                if (!freshToken.isNullOrBlank()) {
                    val tokenRef = refCounter.getAndIncrement().toString()
                    val tokenMsg = buildJsonObject {
                        put("topic", "realtime:sync-user-$userId")
                        put("event", "access_token")
                        put("payload", buildJsonObject { put("access_token", freshToken) })
                        put("ref", tokenRef)
                    }.toString()
                    socket.send(tokenMsg)
                }
            }
        }
    }

    private suspend fun handleIncomingMessage(text: String) {
        val frame = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return
        val event = (frame["event"] as? JsonPrimitive)?.content ?: return
        val ref = (frame["ref"] as? JsonPrimitive)?.content
        val payload = frame["payload"] as? JsonObject ?: return

        when (event) {
            "phx_reply" -> {
                if (ref != null && ref == joinRef) {
                    val status = (payload["status"] as? JsonPrimitive)?.content
                    if (status == "ok") {
                        reconnectAttempts = 0
                        _state.update {
                            it.copy(
                                status = RealtimeStatus.CONNECTED,
                                lastError = null,
                            )
                        }
                    } else {
                        val reason = (payload["response"] as? JsonObject)?.toString() ?: "Join rejected"
                        _state.update {
                            it.copy(
                                status = RealtimeStatus.DISCONNECTED,
                                lastError = reason,
                            )
                        }
                    }
                }
            }

            "postgres_changes" -> {
                val dataObj = payload["data"] as? JsonObject ?: return
                handlePostgresChange(dataObj)
            }
        }
    }

    private suspend fun handlePostgresChange(dataObj: JsonObject) {
        val tableName = (dataObj["table"] as? JsonPrimitive)?.content ?: return
        val table = SyncTable.fromWireName(tableName) ?: return
        val eventType = (dataObj["type"] as? JsonPrimitive)?.content?.uppercase() ?: return

        if (eventType == "DELETE") {
            pullTableFallback(table)
            _state.update { it.copy(lastEventAt = nowMs()) }
            return
        }

        val record = dataObj["record"] as? JsonObject ?: return
        val rowUserId = (record["user_id"] as? JsonPrimitive)?.content
        val ownerId = activeUserId
        if (rowUserId != null && ownerId != null && rowUserId != ownerId) return
        val id = (record["id"] as? JsonPrimitive)?.content ?: return
        val rowData = record["data"] as? JsonObject ?: return
        val updatedAt = (record["updated_at"] as? JsonPrimitive)?.longOrNull
            ?: PwaSyncCodec.extractEnvelope(rowData)?.updatedAt
            ?: return
        val deletedAt = (record["deleted_at"] as? JsonPrimitive)?.longOrNull
            ?: PwaSyncCodec.extractEnvelope(rowData)?.deletedAt

        if (table == SyncTable.ROUTINES) {
            val exMap = applierBackend.getAllExercisesMap()
            val referencedIds = (rowData["exerciseIds"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.content }
                .orEmpty()
            if (referencedIds.any { it !in exMap }) {
                pullExercisesFirst()
            }
        }

        applier.applyRow(
            table = table,
            row = RemoteRow(
                id = id,
                dataJson = rowData,
                updatedAt = updatedAt,
                deletedAt = deletedAt,
            ),
        )
        // Do not advance the pull cursor from live Realtime events: doing so could leapfrog
        // over missed offline rows with lower updated_at timestamps before the next ordered pull.
        _state.update { it.copy(lastEventAt = nowMs()) }
    }

    private fun handleDisconnect(ownerUserId: String, error: String?) {
        heartbeatJob?.cancel()
        heartbeatJob = null
        activeSocket = null
        if (activeUserId != ownerUserId) {
            _state.value = RealtimeUiState(status = RealtimeStatus.DISCONNECTED)
            return
        }
        _state.update {
            it.copy(
                status = RealtimeStatus.DISCONNECTED,
                lastError = error,
            )
        }
        scheduleReconnect(ownerUserId)
    }

    private fun scheduleReconnect(ownerUserId: String) {
        reconnectJob?.cancel()
        val shift = reconnectAttempts.coerceIn(0, 6)
        reconnectAttempts++
        val delayMs = minOf(MAX_RECONNECT_MS, BASE_RECONNECT_MS * (1L shl shift))
        reconnectJob = scope.launch {
            delay(delayMs)
            if (activeUserId == ownerUserId && activeSocket == null) {
                connectSocket(ownerUserId)
            }
        }
    }

    companion object {
        const val HEARTBEAT_INTERVAL_MS = 25_000L
        const val BASE_RECONNECT_MS = 2_000L
        const val MAX_RECONNECT_MS = 30_000L
    }
}
