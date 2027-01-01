package com.piccio.app.core.network

import android.util.Log
import com.piccio.app.core.config.AppConfig
import com.piccio.app.core.storage.KeystoreVault
import com.piccio.app.data.model.PiccioJson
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
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.net.URLEncoder
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.min

enum class WsConnectionState { DISCONNECTED, CONNECTING, CONNECTED }

/**
 * Native OkHttp WebSocket engine with:
 * - `Authorization: Bearer <access_token>` header authentication (no token in URL)
 * - 15s application ping + 10s pong watchdog (instantly detects half-open sockets)
 * - Exponential backoff auto-reconnect + automatic JWT refresh on failure
 * - Outbound frame queuing while reconnecting
 */
class WebSocketClient(
    private val vault: KeystoreVault,
    private val apiClient: ApiClient,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(WsConnectionState.DISCONNECTED)
    val connectionState: StateFlow<WsConnectionState> = _state.asStateFlow()

    private val _frames = MutableSharedFlow<JsonObject>(extraBufferCapacity = 256)
    val frames: SharedFlow<JsonObject> = _frames.asSharedFlow()

    private val _sessionRevoked = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val onSessionRevoked: SharedFlow<String> = _sessionRevoked.asSharedFlow()

    private val pendingOutbound = ConcurrentLinkedQueue<String>()

    @Volatile
    private var webSocket: WebSocket? = null

    @Volatile
    private var shouldStayConnected = false

    @Volatile
    private var reconnectAttempt = 0

    @Volatile
    private var lastOpenedToken: String? = null

    private var pingJob: Job? = null
    private var pongWatchdogJob: Job? = null
    private var reconnectJob: Job? = null

    val isConnected: Boolean get() = _state.value == WsConnectionState.CONNECTED

    fun connect() {
        shouldStayConnected = true
        reconnectJob?.cancel()
        if (_state.value == WsConnectionState.CONNECTED ||
            _state.value == WsConnectionState.CONNECTING
        ) {
            return
        }

        _state.value = WsConnectionState.CONNECTING
        scope.launch {
            var token = vault.accessToken
            if (token.isNullOrBlank()) {
                token = apiClient.refreshAccessTokenSync()?.accessToken
            }
            if (token.isNullOrBlank()) {
                _state.value = WsConnectionState.DISCONNECTED
                return@launch
            }
            openSocket(token)
        }
    }

    fun forceReconnect() {
        shouldStayConnected = true
        pingJob?.cancel()
        pongWatchdogJob?.cancel()
        reconnectJob?.cancel()
        runCatching { webSocket?.cancel() }
        webSocket = null
        _state.value = WsConnectionState.DISCONNECTED
        connect()
    }

    fun sendJson(rawJson: String) {
        val ws = webSocket
        if (_state.value == WsConnectionState.CONNECTED && ws != null) {
            val queued = ws.send(rawJson)
            if (queued) return
            handleDisconnect(tryRefresh = false)
        }
        if (!rawJson.contains(""""type":"ping"""")) {
            pendingOutbound.offer(rawJson)
        }
        if (shouldStayConnected && _state.value == WsConnectionState.DISCONNECTED) {
            connect()
        }
    }

    fun disconnect() {
        shouldStayConnected = false
        pingJob?.cancel()
        pongWatchdogJob?.cancel()
        reconnectJob?.cancel()
        pendingOutbound.clear()
        runCatching { webSocket?.close(1000, "Client disconnect") }
        webSocket = null
        _state.value = WsConnectionState.DISCONNECTED
    }

    private fun openSocket(token: String) {
        lastOpenedToken = token
        val request = Request.Builder()
            .url(AppConfig.WS_BASE_URL)
            .header("Authorization", "Bearer $token")
            .build()

        webSocket = apiClient.httpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    reconnectAttempt = 0
                    _state.value = WsConnectionState.CONNECTED
                    startHeartbeat()
                    flushPending()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    pongWatchdogJob?.cancel()
                    runCatching {
                        val obj = PiccioJson.parseToJsonElement(text) as? JsonObject ?: return
                        val type = obj["type"]?.jsonPrimitive?.content
                        if (type == "pong") return
                        if (type == "session.revoked") {
                            val reason = obj["reason"]?.jsonPrimitive?.content ?: "logged_in_on_new_device"
                            Log.w(TAG, "Session revoked by server: $reason")
                            shouldStayConnected = false
                            pingJob?.cancel()
                            pongWatchdogJob?.cancel()
                            reconnectJob?.cancel()
                            pendingOutbound.clear()
                            runCatching { webSocket.close(1000, "Session revoked") }
                            this@WebSocketClient.webSocket = null
                            _state.value = WsConnectionState.DISCONNECTED
                            _sessionRevoked.tryEmit(reason)
                            return
                        }
                        _frames.tryEmit(obj)
                    }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(1000, null)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    handleDisconnect(tryRefresh = false)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    Log.w(TAG, "WS failure (${response?.code}): ${t.message}")
                    handleDisconnect(tryRefresh = response?.code == 401, httpStatus = response?.code)
                }
            },
        )
    }

    private fun flushPending() {
        while (true) {
            val next = pendingOutbound.poll() ?: break
            val ws = webSocket
            if (ws == null || !ws.send(next)) {
                pendingOutbound.offer(next)
                break
            }
        }
    }

    private fun startHeartbeat() {
        pingJob?.cancel()
        pongWatchdogJob?.cancel()
        pingJob = scope.launch {
            while (shouldStayConnected && _state.value == WsConnectionState.CONNECTED) {
                delay(AppConfig.WS_PING_INTERVAL_MS)
                if (_state.value != WsConnectionState.CONNECTED) break
                webSocket?.send("""{"type":"ping"}""")
                pongWatchdogJob?.cancel()
                pongWatchdogJob = scope.launch {
                    delay(AppConfig.WS_PONG_TIMEOUT_MS)
                    handleDisconnect(tryRefresh = false)
                }
            }
        }
    }

    private fun handleDisconnect(tryRefresh: Boolean, httpStatus: Int? = null) {
        pingJob?.cancel()
        pongWatchdogJob?.cancel()
        webSocket = null
        _state.value = WsConnectionState.DISCONNECTED
        if (!shouldStayConnected) return

        reconnectAttempt++
        val delayMs = min(
            AppConfig.WS_RECONNECT_MAX_MS,
            AppConfig.WS_RECONNECT_BASE_MS shl min(reconnectAttempt - 1, 5),
        )
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(delayMs)
            if (!shouldStayConnected) return@launch
            if (tryRefresh) {
                val res = apiClient.refreshAccessTokenDetailed(staleToken = lastOpenedToken)
                if (res is ApiClient.TokenRefreshResult.Unauthorized) {
                    shouldStayConnected = false
                    pendingOutbound.clear()
                    _sessionRevoked.tryEmit("logged_in_on_new_device")
                    return@launch
                }
            }
            connect()
        }
    }

    companion object {
        private const val TAG = "PiccioWS"
    }
}
