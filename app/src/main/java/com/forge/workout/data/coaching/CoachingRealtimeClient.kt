package com.forge.workout.data.coaching

import com.forge.workout.data.auth.AuthManager
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

sealed interface CoachingRealtimeEvent {
    data object RelationshipsChanged : CoachingRealtimeEvent
    data object InvitationsChanged : CoachingRealtimeEvent
    data class NotesChanged(val clientId: String?) : CoachingRealtimeEvent
    data class ClientDataChanged(val clientId: String) : CoachingRealtimeEvent
}

class CoachingRealtimeClient(
    private val httpClient: OkHttpClient,
    rawBaseUrl: String,
    private val publishableKey: String,
    private val authManager: AuthManager,
    private val scope: CoroutineScope,
    private val isPaused: () -> Boolean = { false },
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val wsBaseUrl = rawBaseUrl.trimEnd('/')
        .replaceFirst("https://", "wss://")
        .replaceFirst("http://", "ws://")

    private val _events = MutableSharedFlow<CoachingRealtimeEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<CoachingRealtimeEvent> = _events.asSharedFlow()

    private val refCounter = AtomicInteger(1)

    @Volatile
    private var activeUserId: String? = null
    @Volatile
    private var watchedClientId: String? = null
    @Volatile
    private var activeSocket: WebSocket? = null
    @Volatile
    private var reconnectAttempts = 0
    @Volatile
    private var pausedForTest = false

    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null

    fun setPausedForTest(paused: Boolean) {
        pausedForTest = paused
        if (paused) stop()
    }

    fun start(userId: String) {
        if (pausedForTest || isPaused()) return
        if (activeUserId == userId && activeSocket != null) return
        stop()
        activeUserId = userId
        reconnectAttempts = 0
        connectSocket(userId)
    }

    fun watchClient(clientId: String?) {
        val clean = clientId?.takeIf { it.isNotBlank() }
        if (watchedClientId == clean) return
        watchedClientId = clean
        val uid = activeUserId ?: return
        if (!pausedForTest && !isPaused()) {
            stop()
            activeUserId = uid
            connectSocket(uid)
        }
    }

    fun stop() {
        activeUserId = null
        heartbeatJob?.cancel()
        heartbeatJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        val ws = activeSocket
        activeSocket = null
        runCatching { ws?.close(1000, "Stopped") }
    }

    private fun connectSocket(userId: String) {
        if (activeUserId != userId || pausedForTest || isPaused()) return
        val url = "$wsBaseUrl/realtime/v1/websocket?apikey=$publishableKey&vsn=1.0.0"
        val request = Request.Builder().url(url).build()
        activeSocket = httpClient.newWebSocket(request, Listener(userId, watchedClientId))
    }

    private inner class Listener(
        private val ownerUserId: String,
        private val ownerClientId: String?,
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
                reconnectAttempts = 0
                sendJoin(webSocket, ownerUserId, ownerClientId, token)
                startHeartbeat(webSocket, ownerUserId)
            }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (activeUserId != ownerUserId || activeSocket !== webSocket) return
            parseEvent(text)?.let { _events.tryEmit(it) }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (activeSocket !== webSocket) return
            scheduleReconnect(ownerUserId)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (activeSocket !== webSocket) return
            if (code != 1000) scheduleReconnect(ownerUserId)
        }
    }

    private fun sendJoin(socket: WebSocket, userId: String, clientId: String?, accessToken: String) {
        val ref = refCounter.getAndIncrement().toString()
        val changes = buildJsonArray {
            add(pgFilter("coaching_relationships", "trainer_user_id=eq.$userId"))
            add(pgFilter("coaching_relationships", "client_user_id=eq.$userId"))
            add(pgFilter("coaching_invitations", "trainer_user_id=eq.$userId"))
            add(pgFilter("coach_notes", "trainer_user_id=eq.$userId"))
            if (!clientId.isNullOrBlank()) {
                add(pgFilter("routines", "user_id=eq.$clientId"))
                add(pgFilter("exercises", "user_id=eq.$clientId"))
                add(pgFilter("mesocycles", "user_id=eq.$clientId"))
                add(pgFilter("sessions", "user_id=eq.$clientId"))
            }
        }
        val frame = buildJsonObject {
            put("topic", "realtime:coaching-$userId")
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

    private fun pgFilter(table: String, filter: String): JsonObject = buildJsonObject {
        put("event", "*")
        put("schema", "public")
        put("table", table)
        put("filter", filter)
    }

    private fun startHeartbeat(socket: WebSocket, userId: String) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (activeUserId == userId && activeSocket === socket) {
                delay(HEARTBEAT_INTERVAL_MS)
                if (activeUserId != userId || activeSocket !== socket) break
                val ref = refCounter.getAndIncrement().toString()
                socket.send(
                    buildJsonObject {
                        put("topic", "phoenix")
                        put("event", "heartbeat")
                        put("payload", buildJsonObject {})
                        put("ref", ref)
                    }.toString(),
                )
                val freshToken = authManager.getValidAccessToken(forceRefresh = false)
                if (!freshToken.isNullOrBlank()) {
                    socket.send(
                        buildJsonObject {
                            put("topic", "realtime:coaching-$userId")
                            put("event", "access_token")
                            put("payload", buildJsonObject { put("access_token", freshToken) })
                            put("ref", refCounter.getAndIncrement().toString())
                        }.toString(),
                    )
                }
            }
        }
    }

    private fun scheduleReconnect(ownerUserId: String) {
        heartbeatJob?.cancel()
        activeSocket = null
        if (activeUserId != ownerUserId || pausedForTest || isPaused()) return
        reconnectJob?.cancel()
        val exp = reconnectAttempts.coerceAtMost(5)
        reconnectAttempts += 1
        val delayMs = (2_000L shl exp).coerceAtMost(60_000L)
        reconnectJob = scope.launch {
            delay(delayMs)
            if (activeUserId == ownerUserId) {
                connectSocket(ownerUserId)
            }
        }
    }

    internal fun parseEvent(frameText: String): CoachingRealtimeEvent? {
        val frame = runCatching { json.parseToJsonElement(frameText) as? JsonObject }.getOrNull() ?: return null
        if ((frame["event"] as? JsonPrimitive)?.content != "postgres_changes") return null
        val outerPayload = frame["payload"] as? JsonObject ?: return null
        val data = (outerPayload["data"] as? JsonObject) ?: outerPayload
        val table = (data["table"] as? JsonPrimitive)?.content ?: return null
        val record = (data["record"] as? JsonObject) ?: (data["old_record"] as? JsonObject)
        return when (table) {
            "coaching_relationships" -> CoachingRealtimeEvent.RelationshipsChanged
            "coaching_invitations", "coach_invitations" -> CoachingRealtimeEvent.InvitationsChanged
            "coach_notes" -> {
                val clientId = (record?.get("client_user_id") as? JsonPrimitive)?.content
                CoachingRealtimeEvent.NotesChanged(clientId)
            }
            "routines", "exercises", "mesocycles", "sessions" -> {
                val clientId = (record?.get("user_id") as? JsonPrimitive)?.content ?: watchedClientId ?: return null
                CoachingRealtimeEvent.ClientDataChanged(clientId)
            }
            else -> null
        }
    }

    private companion object {
        const val HEARTBEAT_INTERVAL_MS = 25_000L
    }
}
