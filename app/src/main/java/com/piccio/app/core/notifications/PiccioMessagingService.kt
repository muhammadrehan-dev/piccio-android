package com.piccio.app.core.notifications

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.piccio.app.PiccioApplication
import com.piccio.app.core.config.AppConfig
import com.piccio.app.data.model.CallType
import com.piccio.app.data.model.PiccioJson
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicInteger

/**
 * Native in-process Firebase Cloud Messaging service.
 * Zero Flutter isolate overhead — wakes up directly inside the Android process:
 * - `type == "incoming_call"`: displays native Android CallStyle full-screen incoming call UI
 * - `type == "new_message"`: opens short-lived authenticated `/ws` (refreshing expired JWT if
 *   needed), decrypts flushed `offline_messages`, saves to SQLCipher, sends `message.ack`,
 *   and posts decrypted local notifications.
 */
class PiccioMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.i(TAG, "FCM token refreshed (${token.take(16)}...)")
        val container = (applicationContext as? PiccioApplication)?.container ?: return
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { container.authRepo.updatePushToken(token) }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        Log.i(TAG, "FCM data received: $data")
        val type = data["type"] ?: return
        val container = (applicationContext as? PiccioApplication)?.container ?: return

        runBlocking(Dispatchers.IO) {
            when (type) {
                "incoming_call" -> handleIncomingCallWakeup(container, data)
                "new_message" -> handleNewMessageWakeup(container, data)
                "friend_request", "friend.request" -> handleFriendWakeup(container, data, accepted = false)
                "friend_accepted", "friend.accepted" -> handleFriendWakeup(container, data, accepted = true)
                "chess_invite" -> handleChessInviteWakeup(container, data)
                "game_turn" -> handleGameTurnWakeup(container, data)
            }
        }
    }

    private suspend fun handleGameTurnWakeup(
        container: com.piccio.app.core.di.AppContainer,
        data: Map<String, String>,
    ) {
        val gameRaw = data["game"]?.trim().orEmpty().lowercase()
        val gameName = when (gameRaw) {
            "poker" -> "Poker"
            "ludo" -> "Ludo"
            "chess" -> "Chess"
            else -> gameRaw.replaceFirstChar { it.uppercase() }.ifBlank { "Game" }
        }
        val groupId = data["group_id"]?.takeIf { it.isNotBlank() }
        val peerUserId = data["peer_user_id"]?.takeIf { it.isNotBlank() }
            ?: data["from_user_id"]?.takeIf { it.isNotBlank() }
        val group = groupId?.let { runCatching { container.db.getGroup(it) }.getOrNull() }
        val contact = peerUserId?.let { runCatching { container.db.getContact(it) }.getOrNull() }
        val title = group?.name ?: contact?.bestName ?: "Piccio $gameName"
        val convId = groupId?.let { "group:$it" } ?: peerUserId?.let { "dm:$it" }
        container.notifications.showMessageNotification(
            title = title,
            body = "It's your turn in $gameName!",
            conversationId = convId,
        )
    }

    private suspend fun handleChessInviteWakeup(
        container: com.piccio.app.core.di.AppContainer,
        data: Map<String, String>,
    ) {
        val groupId = data["group_id"]?.takeIf { it.isNotBlank() }
        val fromUserId = data["from_user_id"] ?: data["inviter_user_id"] ?: data["sender_user_id"]
        val contact = fromUserId?.let { runCatching { container.db.getContact(it) }.getOrNull() }
        val group = groupId?.let { runCatching { container.db.getGroup(it) }.getOrNull() }
        val challenger = data["from_display_name"]?.takeIf { it.isNotBlank() }
            ?: data["from_username"]?.takeIf { it.isNotBlank() }
            ?: data["inviter_username"]?.takeIf { it.isNotBlank() }
            ?: contact?.bestName
            ?: "Someone"
        val title = group?.name ?: "Piccio Chess"
        val convId = groupId?.let { "group:$it" } ?: fromUserId?.let { "dm:$it" }
        container.notifications.showMessageNotification(
            title = title,
            body = "$challenger invited you to a 1v1 Chess match",
            conversationId = convId,
        )
    }

    private suspend fun handleFriendWakeup(
        container: com.piccio.app.core.di.AppContainer,
        data: Map<String, String>,
        accepted: Boolean,
    ) {
        val fromUserId = data["from_user_id"] ?: data["user_id"] ?: data["sender_user_id"]
        val contact = fromUserId?.let { runCatching { container.db.getContact(it) }.getOrNull() }
        val displayName = data["from_display_name"]?.takeIf { it.isNotBlank() }
            ?: data["display_name"]?.takeIf { it.isNotBlank() }
            ?: data["from_username"]?.takeIf { it.isNotBlank() }
            ?: data["username"]?.takeIf { it.isNotBlank() }
            ?: contact?.bestName
            ?: "Someone"
        val avatarUrl = data["from_avatar_url"]?.takeIf { it.isNotBlank() }
            ?: data["avatar_url"]?.takeIf { it.isNotBlank() }
            ?: contact?.avatarUrl

        runCatching { container.socialRepo.refreshFriendRequests() }
        if (accepted) {
            runCatching { container.socialRepo.refreshFriends() }
        }

        val title = if (accepted) "Friend Request Accepted" else "New Friend Request"
        val body = if (accepted) {
            "$displayName accepted your friend request"
        } else {
            "$displayName sent you a friend request"
        }
        container.notifications.showFriendNotification(
            title = title,
            body = body,
            avatarUrl = avatarUrl,
            userId = fromUserId,
        )
    }

    private suspend fun handleIncomingCallWakeup(
        container: com.piccio.app.core.di.AppContainer,
        data: Map<String, String>,
    ) {
        val callId = data["call_id"] ?: return
        val callerUserId = data["caller_user_id"]
            ?: data["from_user_id"]
            ?: data["caller_id"]
            ?: data["sender_user_id"]
            ?: return
        val callType = CallType.fromString(data["call_type"])
        val groupId = data["group_id"]?.takeIf { it.isNotBlank() }

        val contact = runCatching { container.db.getContact(callerUserId) }.getOrNull()
        val group = if (groupId != null) {
            runCatching { container.db.getGroup(groupId) }.getOrNull()
        } else {
            null
        }
        val title = group?.name ?: contact?.bestName ?: "Piccio Caller"

        container.callEngine.registerIncomingCallFromPush(
            callId = callId,
            callerUserId = callerUserId,
            callType = callType,
            groupId = groupId,
            callerName = title,
        )
        container.notifications.showIncomingCallNotification(
            callId = callId,
            callerName = title,
            callerUserId = callerUserId,
            callType = callType,
            groupId = groupId,
        )
    }

    private suspend fun handleNewMessageWakeup(
        container: com.piccio.app.core.di.AppContainer,
        data: Map<String, String>,
    ) {
        // Only connect/reconnect the main foreground WebSocket (without background=true)
        // when the app is genuinely in the foreground!
        if (container.isAppInForeground && container.chatEngine.isAppInForeground) {
            Log.i(TAG, "Foreground FCM new_message wakeup -> forcing main WS reconnect")
            container.wsClient.forceReconnect()
            return
        }

        // In background: NEVER open or reconnect a foreground /ws (which would show user Online).
        // Always use a short-lived `&background=true` socket, decrypt/ACK, and close cleanly.
        val senderHint = data["sender_user_id"]
        val groupHint = data["group_id"]?.takeIf { it.isNotBlank() }

        val shownCount = syncOfflineMessagesOnce(container)
        if (shownCount == 0) {
            val title = when {
                groupHint != null -> runCatching { container.db.getGroup(groupHint)?.name }.getOrNull()
                senderHint != null -> runCatching { container.db.getContact(senderHint)?.bestName }.getOrNull()
                else -> null
            } ?: "Piccio"
            container.notifications.showMessageNotification(
                title = title,
                body = "New encrypted message",
                conversationId = groupHint?.let { "group:$it" } ?: senderHint?.let { "dm:$it" },
            )
        }
    }

    private suspend fun syncOfflineMessagesOnce(
        container: com.piccio.app.core.di.AppContainer,
    ): Int {
        val shown = AtomicInteger(0)

        suspend fun attemptWithToken(token: String): Boolean {
            val done = CompletableDeferred<Boolean>()
            val req = Request.Builder()
                .url("${AppConfig.WS_BASE_URL}?background=true")
                .header("Authorization", "Bearer $token")
                .build()

            val scope = CoroutineScope(Dispatchers.IO)
            var idleJob: Job? = null
            var opened = false
            var socketRef: WebSocket? = null
            val activeJobs = java.util.concurrent.CopyOnWriteArrayList<Job>()

            fun resetIdle() {
                idleJob?.cancel()
                idleJob = scope.launch {
                    delay(2_200L)
                    done.complete(true)
                }
            }

            socketRef = container.apiClient.httpClient.newWebSocket(
                req,
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        opened = true
                        resetIdle()
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        resetIdle()
                        val job = scope.launch {
                            runCatching {
                                val obj = PiccioJson.parseToJsonElement(text) as? JsonObject
                                    ?: return@launch
                                if (obj["type"]?.jsonPrimitive?.content == "message.deliver") {
                                    val saved = container.chatEngine.handleIncomingDeliverFrame(
                                        frame = obj,
                                        ackSender = { ack -> webSocket.send(ack) },
                                    )
                                    if (saved != null) {
                                        shown.incrementAndGet()
                                        val contact = container.db.getContact(saved.senderUserId)
                                        val group = saved.groupId?.let { container.db.getGroup(it) }
                                        val title = group?.name ?: contact?.bestName ?: "Piccio"
                                        container.postWhatsAppStyleNotification(saved, title)
                                    }
                                    resetIdle()
                                }
                            }
                        }
                        activeJobs.add(job)
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        done.complete(opened)
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        done.complete(false)
                    }
                },
            )

            val ok = withTimeoutOrNull(10_000L) { done.await() } ?: opened
            idleJob?.cancel()
            // Wait for every in-flight decrypt + persist + message.ack to complete before closing /ws
            withTimeoutOrNull(3_000L) {
                activeJobs.forEach { it.join() }
            }
            delay(350L)
            runCatching { socketRef.close(1000, "FCM sync done") }
            return ok
        }

        val currentToken = container.vault.accessToken
        if (!currentToken.isNullOrBlank() && attemptWithToken(currentToken)) {
            return shown.get()
        }
        // Retry once after single-flight refresh (passing currentToken so concurrent refreshes never collide)
        val refreshed = container.apiClient.refreshAccessTokenSync(staleToken = currentToken)?.accessToken
        if (!refreshed.isNullOrBlank() && refreshed != currentToken) {
            attemptWithToken(refreshed)
        }
        return shown.get()
    }

    companion object {
        private const val TAG = "PiccioFCM"
    }
}
