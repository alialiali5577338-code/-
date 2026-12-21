package com.example.core.network

import com.example.core.config.RitaConfig
import com.example.core.security.EncryptedSessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger

data class RealtimeEvent(
    val topic: String,
    val event: String,
    val payload: JSONObject
)

enum class RealtimeConnectionState {
    DISCONNECTED, CONNECTING, CONNECTED
}

/**
 * Phoenix-protocol WebSocket client for Arianet BaaS Realtime:
 * wss://anheubxyoe0y14u5je9j.baas.arianet.app/realtime/v1/websocket
 * Used for real-time chat broadcasts, delivery/read receipts, presence, and WebRTC signaling.
 */
class ArianetRealtimeClient(
    private val okHttp: OkHttpClient,
    private val sessionStore: EncryptedSessionStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var webSocket: WebSocket? = null
    private var heartbeatJob: Job? = null
    private val refCounter = AtomicInteger(1)
    private val joinedTopics = mutableSetOf<String>()

    private val _state = MutableStateFlow(RealtimeConnectionState.DISCONNECTED)
    val state: StateFlow<RealtimeConnectionState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<RealtimeEvent> = _events.asSharedFlow()

    fun connect() {
        if (_state.value == RealtimeConnectionState.CONNECTED ||
            _state.value == RealtimeConnectionState.CONNECTING
        ) return
        val wsUrl = "${RitaConfig.realtimeUrl}?apikey=${RitaConfig.publishableKey}&vsn=1.0.0"
        _state.value = RealtimeConnectionState.CONNECTING

        val req = Request.Builder().url(wsUrl).build()
        webSocket = okHttp.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                _state.value = RealtimeConnectionState.CONNECTED
                startHeartbeat()
                joinedTopics.forEach { sendJoin(it) }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val obj = JSONObject(text)
                    val topic = obj.optString("topic")
                    val event = obj.optString("event")
                    val payload = obj.optJSONObject("payload") ?: JSONObject()
                    if (event == "broadcast") {
                        val innerEvent = payload.optString("event", "broadcast")
                        val innerPayload = payload.optJSONObject("payload") ?: payload
                        _events.tryEmit(RealtimeEvent(topic, innerEvent, innerPayload))
                    } else if (event != "phx_reply" && event != "heartbeat") {
                        _events.tryEmit(RealtimeEvent(topic, event, payload))
                    }
                } catch (_: Exception) {
                    // Ignore malformed frames
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                cleanupSocket()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                cleanupSocket()
            }
        })
    }

    fun joinChannel(topic: String) {
        val fullTopic = if (topic.startsWith("realtime:")) topic else "realtime:$topic"
        if (joinedTopics.add(fullTopic) && _state.value == RealtimeConnectionState.CONNECTED) {
            sendJoin(fullTopic)
        }
    }

    fun broadcast(topic: String, eventName: String, payload: JSONObject) {
        val fullTopic = if (topic.startsWith("realtime:")) topic else "realtime:$topic"
        val frame = JSONObject()
            .put("topic", fullTopic)
            .put("event", "broadcast")
            .put("ref", refCounter.getAndIncrement().toString())
            .put(
                "payload",
                JSONObject()
                    .put("type", "broadcast")
                    .put("event", eventName)
                    .put("payload", payload)
            )
        webSocket?.send(frame.toString())
    }

    private fun sendJoin(fullTopic: String) {
        val token = sessionStore.getSession()?.accessToken.orEmpty()
        val config = JSONObject()
            .put("broadcast", JSONObject().put("self", false))
            .put("presence", JSONObject().put("key", sessionStore.getSession()?.userId.orEmpty()))
            .put("postgres_changes", JSONArray())
        val payload = JSONObject().put("config", config)
        if (token.isNotBlank()) payload.put("access_token", token)

        val joinFrame = JSONObject()
            .put("topic", fullTopic)
            .put("event", "phx_join")
            .put("payload", payload)
            .put("ref", refCounter.getAndIncrement().toString())
        webSocket?.send(joinFrame.toString())
    }

    private fun startHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive && _state.value == RealtimeConnectionState.CONNECTED) {
                delay(25_000)
                val hb = JSONObject()
                    .put("topic", "phoenix")
                    .put("event", "heartbeat")
                    .put("payload", JSONObject())
                    .put("ref", refCounter.getAndIncrement().toString())
                webSocket?.send(hb.toString())
            }
        }
    }

    private fun cleanupSocket() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        webSocket = null
        _state.value = RealtimeConnectionState.DISCONNECTED
    }

    fun disconnect() {
        webSocket?.close(1000, "logout")
        cleanupSocket()
        joinedTopics.clear()
    }
}
