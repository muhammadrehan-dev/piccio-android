package com.piccio.app.data.repository

import android.util.Log
import com.piccio.app.core.config.AppConfig
import com.piccio.app.core.crypto.SignalEngine
import com.piccio.app.core.network.ApiClient
import com.piccio.app.core.network.PiccioApiException
import com.piccio.app.core.network.WebSocketClient
import com.piccio.app.core.network.WsConnectionState
import com.piccio.app.core.storage.KeystoreVault
import com.piccio.app.core.storage.PiccioDatabase
import com.piccio.app.data.model.ChatMessage
import com.piccio.app.data.model.MediaAttachment
import com.piccio.app.data.model.MessageKind
import com.piccio.app.data.model.MessageStatus
import com.piccio.app.data.model.PiccioJson
import com.piccio.app.data.model.ReplyReference
import com.piccio.app.data.model.UserPresence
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class IncomingMessageEvent(
    val message: ChatMessage,
    val senderTitle: String,
)

enum class ChatRestriction {
    BLOCKED_BY_PEER,
    FRIENDS_ONLY,
    GROUP_ADMINS_ONLY,
    NOT_GROUP_MEMBER,
    USER_LOGGED_OUT,
}

private data class PendingSend(
    val clientMsgId: String,
    val frames: List<String>,
    var retryCount: Int = 0,
    var watchdogJob: Job? = null,
)

/**
 * Real-time E2EE messaging coordinator:
 * - Processes WS frames strictly sequentially (zero message.sent vs message.status races)
 * - Enforces monotonic timestamps per conversation
 * - Tracks outbound sends with 6s ACK watchdog & automatic WS reconnect replay
 * - Automatically registers incoming sender_device_id in peer_devices
 * - Handles 1:1 X3DH/Double Ratchet, Group Sender Keys, SKDM + SFrame distribution,
 *   ticks (✓, ✓✓, blue ✓✓), presence, and typing
 */
class ChatEngine(
    private val api: ApiClient,
    private val ws: WebSocketClient,
    private val signal: SignalEngine,
    private val auth: AuthRepository,
    private val media: MediaRepository,
    private val db: PiccioDatabase,
    private val vault: KeystoreVault,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    var activeConversationId: String? = null

    @Volatile
    var isAppInForeground: Boolean = true

    val currentUserId: String? get() = vault.currentUser?.id

    private var wsCollectJob: Job? = null
    private var wsStateJob: Job? = null

    private val _presenceMap = MutableStateFlow<Map<String, UserPresence>>(emptyMap())
    val presenceMap: StateFlow<Map<String, UserPresence>> = _presenceMap.asStateFlow()

    private val _typingMap = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    val typingMap: StateFlow<Map<String, Set<String>>> = _typingMap.asStateFlow()
    private val typingExpiryJobs = ConcurrentHashMap<String, Job>()

    private val _incomingNotifications = MutableSharedFlow<IncomingMessageEvent>(extraBufferCapacity = 32)
    val incomingNotifications: SharedFlow<IncomingMessageEvent> = _incomingNotifications.asSharedFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val errors: SharedFlow<String> = _errors.asSharedFlow()

    private val _chatRestrictions = MutableStateFlow<Map<String, ChatRestriction>>(emptyMap())
    val chatRestrictions: StateFlow<Map<String, ChatRestriction>> = _chatRestrictions.asStateFlow()

    val identityChangedUserIds: StateFlow<Set<String>>
        get() = signal.changedIdentityUserIds ?: MutableStateFlow(emptySet())

    fun trustNewIdentityKey(userId: String) {
        signal.trustPendingIdentityForUser(userId)
        scope.launch {
            runCatching { ensureSessionsForUser(userId, forceFetch = true) }
        }
    }

    fun dismissIdentityChangeAlert(userId: String) {
        signal.dismissIdentityChangeForUser(userId)
    }

    @Volatile
    var onGroupSFrameKeyRotated: ((groupId: String, newKeyB64: String) -> Unit)? = null

    fun clearRestriction(conversationId: String) {
        if (_chatRestrictions.value.containsKey(conversationId)) {
            _chatRestrictions.value = _chatRestrictions.value - conversationId
        }
    }

    fun setRestriction(conversationId: String, restriction: ChatRestriction) {
        _chatRestrictions.value = _chatRestrictions.value + (conversationId to restriction)
    }

    suspend fun deleteMessageForMe(message: ChatMessage) {
        db.deleteMessageForMe(message.id)
    }

    private val pendingSends = ConcurrentHashMap<String, PendingSend>()
    private val serverIdToClientId = ConcurrentHashMap<String, String>()
    private val groupMemberReceipts = ConcurrentHashMap<String, ConcurrentHashMap<String, MessageStatus>>()
    private val deliverMutex = Mutex()
    private val sendMutex = Mutex()

    @Volatile
    private var lastKeyRecoveryAtMs: Long = 0L
    private val lastStaleDeviceRefreshAtMs = ConcurrentHashMap<String, Long>()

    private var lastSubscribedPresence: Set<String> = emptySet()
    private var lastPresenceSubAtMs: Long = 0L

    fun startListening() {
        wsCollectJob?.cancel()
        wsCollectJob = scope.launch {
            // Sequential collection guarantees message.sent commits before message.status runs
            ws.frames.collect { frame ->
                runCatching { handleWsFrame(frame) }
            }
        }

        wsStateJob?.cancel()
        wsStateJob = scope.launch {
            ws.connectionState.collect { st ->
                if (st == WsConnectionState.CONNECTED) {
                    resubscribeKnownContactsPresence()
                    resendPendingOnReconnect()
                    activeConversationId?.let { activeId ->
                        runCatching { markConversationRead(activeId) }
                    }
                }
            }
        }
    }

    fun clearMemoryState() {
        _presenceMap.value = emptyMap()
        _typingMap.value = emptyMap()
        _chatRestrictions.value = emptyMap()
        serverIdToClientId.clear()
        groupMemberReceipts.clear()
        lastSubscribedPresence = emptySet()
        lastPresenceSubAtMs = 0L
        activeConversationId = null
    }

    fun stopListening() {
        wsCollectJob?.cancel()
        wsCollectJob = null
        wsStateJob?.cancel()
        wsStateJob = null
        typingExpiryJobs.values.forEach { it.cancel() }
        typingExpiryJobs.clear()
        pendingSends.values.forEach { it.watchdogJob?.cancel() }
        pendingSends.clear()
    }

    // -------------------------------------------------------------------------
    // E2EE Sessions
    // -------------------------------------------------------------------------

    suspend fun ensureSessionsForUser(
        remoteUserId: String,
        forceFetch: Boolean = false,
    ): List<String> {
        var deviceIds = db.getPeerDeviceIds(remoteUserId)
        // Rule 3: NEVER burn OPKs or re-fetch bundles while valid Signal sessions already exist!
        var needsFetch = forceFetch || deviceIds.isEmpty()
        if (!needsFetch) {
            for (dId in deviceIds) {
                if (!signal.hasSession(remoteUserId, dId)) {
                    needsFetch = true
                    break
                }
            }
        }
        if (needsFetch) {
            val bundles = runCatching { auth.fetchPreKeyBundles(remoteUserId) }.getOrElse { err ->
                val apiErr = err as? PiccioApiException
                val errCode = apiErr?.code?.lowercase()
                if (apiErr?.statusCode == 404 ||
                    errCode == "user_logged_out" ||
                    errCode == "no_active_device"
                ) {
                    setRestriction(ChatMessage.dmConversationId(remoteUserId), ChatRestriction.USER_LOGGED_OUT)
                    throw IllegalStateException("This person is not on Piccio right now until they log back in")
                }
                if (deviceIds.isNotEmpty() && !forceFetch) return deviceIds
                throw err
            }
            if (bundles.isEmpty()) {
                setRestriction(ChatMessage.dmConversationId(remoteUserId), ChatRestriction.USER_LOGGED_OUT)
                throw IllegalStateException("This person is not on Piccio right now until they log back in")
            }
            db.savePeerDevices(remoteUserId, bundles.map { it.deviceId to it.registrationId })
            for (b in bundles) {
                if (!signal.hasSession(remoteUserId, b.deviceId) || forceFetch) {
                    signal.processRemoteDeviceBundle(remoteUserId, b)
                }
            }
            deviceIds = bundles.map { it.deviceId }
        }
        return deviceIds
    }

    private suspend fun monotonicTimestampMs(conversationId: String, candidateMs: Long): Long {
        val latest = db.getLatestMessageTimestampMs(conversationId)
        return if (latest != null && candidateMs <= latest) latest + 1L else candidateMs
    }

    // -------------------------------------------------------------------------
    // Sending Messages
    // -------------------------------------------------------------------------

    suspend fun sendTextMessage(
        recipientUserId: String? = null,
        groupId: String? = null,
        text: String,
        replyTo: ReplyReference? = null,
        isForwarded: Boolean = false,
    ): ChatMessage {
        val trimmed = text.trim()
        require(trimmed.isNotEmpty()) { "Message cannot be empty." }
        return sendPayload(
            recipientUserId = recipientUserId,
            groupId = groupId,
            kind = MessageKind.TEXT,
            text = trimmed,
            replyTo = replyTo,
            isForwarded = isForwarded,
        )
    }

    suspend fun sendMediaMessage(
        recipientUserId: String? = null,
        groupId: String? = null,
        rawBytes: ByteArray,
        kind: MessageKind,
        mimeType: String,
        fileName: String,
        caption: String = "",
        durationMs: Long? = null,
        replyTo: ReplyReference? = null,
        isForwarded: Boolean = false,
    ): ChatMessage {
        val attachment = media.encryptAndUploadBytes(
            rawBytes = rawBytes,
            mimeType = mimeType,
            fileName = fileName,
            durationMs = durationMs,
        )
        return sendPayload(
            recipientUserId = recipientUserId,
            groupId = groupId,
            kind = kind,
            text = caption.trim(),
            media = attachment,
            replyTo = replyTo,
            isForwarded = isForwarded,
        )
    }

    suspend fun forwardMessage(
        source: ChatMessage,
        recipientUserId: String?,
        groupId: String?,
    ): ChatMessage {
        require(!source.isDeleted) { "Cannot forward a deleted message." }
        val srcMedia = source.media
        return if (srcMedia != null && source.kind != MessageKind.TEXT) {
            val file = media.downloadAndDecrypt(source.id, srcMedia)
            val bytes = file.readBytes()
            sendMediaMessage(
                recipientUserId = recipientUserId,
                groupId = groupId,
                rawBytes = bytes,
                kind = source.kind,
                mimeType = srcMedia.mimeType,
                fileName = srcMedia.fileName,
                caption = source.text,
                durationMs = srcMedia.durationMs,
                isForwarded = true,
            )
        } else {
            sendTextMessage(
                recipientUserId = recipientUserId,
                groupId = groupId,
                text = source.text.ifBlank { source.previewText },
                isForwarded = true,
            )
        }
    }

    suspend fun retryMessage(msg: ChatMessage) {
        if (!msg.isOutgoing) return
        if (_chatRestrictions.value[msg.conversationId] == ChatRestriction.USER_LOGGED_OUT) {
            _errors.tryEmit("This person is not on Piccio right now until they log back in")
            return
        }
        db.updateMessageStatus(msg.id, MessageStatus.PENDING)
        // Rule 3: NEVER re-encrypt or re-fetch /keys/bundle on retry — resend the exact stored ciphertext!
        val queuedFrames = db.getOutboundQueue(msg.clientMsgId)
        if (!queuedFrames.isNullOrEmpty()) {
            if (!ws.isConnected) ws.connect()
            trackAndSend(msg.clientMsgId, queuedFrames)
            return
        }
        encryptAndDispatch(
            clientMsgId = msg.clientMsgId,
            recipientUserId = msg.recipientUserId,
            groupId = msg.groupId,
            kind = msg.kind,
            text = msg.text,
            media = msg.media,
            replyTo = msg.replyTo,
            isForwarded = msg.isForwarded,
            forceRefreshBundles = false,
        )
    }

    private suspend fun sendPayload(
        recipientUserId: String?,
        groupId: String?,
        kind: MessageKind,
        text: String,
        media: MediaAttachment? = null,
        replyTo: ReplyReference? = null,
        isForwarded: Boolean = false,
    ): ChatMessage {
        val me = checkNotNull(vault.currentUser) { "Not authenticated." }
        val localDeviceId = checkNotNull(vault.deviceId) { "No local device ID." }

        val isGroup = !groupId.isNullOrBlank()
        if (!isGroup) {
            require(!recipientUserId.isNullOrBlank() && recipientUserId != me.id) {
                "Cannot send a message to your own account."
            }
        }
        val convId = if (isGroup) {
            ChatMessage.groupConversationId(groupId!!)
        } else {
            ChatMessage.dmConversationId(recipientUserId!!)
        }
        if (!isGroup && _chatRestrictions.value[convId] == ChatRestriction.USER_LOGGED_OUT) {
            throw IllegalStateException("This person is not on Piccio right now until they log back in")
        }
        val clientMsgId = UUID.randomUUID().toString()
        val nowMs = monotonicTimestampMs(convId, System.currentTimeMillis())

        val localMsg = ChatMessage(
            id = clientMsgId,
            clientMsgId = clientMsgId,
            conversationId = convId,
            senderUserId = me.id,
            senderDeviceId = localDeviceId,
            recipientUserId = recipientUserId,
            groupId = groupId,
            kind = kind,
            text = text,
            media = media,
            status = MessageStatus.PENDING,
            isOutgoing = true,
            createdAtMs = nowMs,
            replyTo = replyTo,
            isForwarded = isForwarded,
        )
        db.saveMessage(localMsg)

        encryptAndDispatch(
            clientMsgId = clientMsgId,
            recipientUserId = recipientUserId,
            groupId = groupId,
            kind = kind,
            text = text,
            media = media,
            replyTo = replyTo,
            isForwarded = isForwarded,
        )
        return localMsg
    }

    private suspend fun encryptAndDispatch(
        clientMsgId: String,
        recipientUserId: String?,
        groupId: String?,
        kind: MessageKind,
        text: String,
        media: MediaAttachment? = null,
        replyTo: ReplyReference? = null,
        isForwarded: Boolean = false,
        forceRefreshBundles: Boolean = false,
    ) {
        val me = checkNotNull(vault.currentUser) { "Not authenticated." }
        val localDeviceId = checkNotNull(vault.deviceId) { "No local device ID." }
        val isGroup = !groupId.isNullOrBlank()

        val innerJson = buildJsonObject {
            put("client_msg_id", clientMsgId)
            put("kind", kind.wireName)
            put("text", text)
            if (media != null) {
                put(
                    "media",
                    PiccioJson.encodeToJsonElement(
                        MediaAttachment.serializer(),
                        media.copy(localPath = null),
                    ),
                )
            }
            if (replyTo != null) {
                put(
                    "reply_to",
                    PiccioJson.encodeToJsonElement(ReplyReference.serializer(), replyTo),
                )
            }
            if (isForwarded) {
                put("forwarded", true)
            }
        }.toString()

        try {
            if (!ws.isConnected) ws.connect()

            val frames = mutableListOf<String>()
            if (isGroup) {
                distributeGroupSenderKey(groupId = groupId!!)
                val ct = signal.encryptForGroup(groupId, me.id, localDeviceId, innerJson)
                frames.add(
                    buildJsonObject {
                        put("type", "message.send")
                        put("client_msg_id", clientMsgId)
                        put("group_id", groupId)
                        put("message_type", "signal_ciphertext")
                        put("ciphertext", ct)
                    }.toString(),
                )
            } else {
                val targetDevices = ensureSessionsForUser(recipientUserId!!, forceRefreshBundles)
                targetDevices.forEachIndexed { idx, targetDev ->
                    val ct = signal.encryptForDevice(recipientUserId, targetDev, innerJson)
                    frames.add(
                        buildJsonObject {
                            put("type", "message.send")
                            put("client_msg_id", if (idx == 0) clientMsgId else "$clientMsgId:$idx")
                            put("recipient_user_id", recipientUserId)
                            put("recipient_device_id", targetDev)
                            put("message_type", "signal_ciphertext")
                            put("ciphertext", ct)
                        }.toString(),
                    )
                }
            }
            // Rule 3: Persist exact encrypted ciphertext frames BEFORE sending so retries NEVER re-encrypt
            db.saveOutboundQueue(clientMsgId, frames)
            trackAndSend(clientMsgId, frames)
        } catch (untrusted: org.signal.libsignal.protocol.UntrustedIdentityException) {
            db.updateMessageStatus(clientMsgId, MessageStatus.FAILED)
            _errors.tryEmit("Safety number changed. Verify contact's identity key before sending.")
            throw untrusted
        } catch (e: Exception) {
            db.updateMessageStatus(clientMsgId, MessageStatus.FAILED)
            throw e
        }
    }

    private fun trackAndSend(clientMsgId: String, frames: List<String>) {
        pendingSends[clientMsgId]?.watchdogJob?.cancel()
        val tracker = PendingSend(clientMsgId = clientMsgId, frames = frames)
        pendingSends[clientMsgId] = tracker
        frames.forEach { ws.sendJson(it) }
        armWatchdog(tracker)
    }

    private fun armWatchdog(tracker: PendingSend) {
        tracker.watchdogJob?.cancel()
        tracker.watchdogJob = scope.launch {
            delay(8_000L)
            if (!pendingSends.containsKey(tracker.clientMsgId)) return@launch
            if (tracker.retryCount < 2) {
                tracker.retryCount++
                if (!ws.isConnected) {
                    ws.forceReconnect()
                } else {
                    // Resend exact same encrypted frames (never re-encrypt!)
                    tracker.frames.forEach { ws.sendJson(it) }
                }
                armWatchdog(tracker)
            } else {
                pendingSends.remove(tracker.clientMsgId)
                // Keep outbound_queue row so manual tap-to-retry still reuses the exact same ciphertext!
                if (!tracker.clientMsgId.startsWith("ctrl:")) {
                    db.updateMessageStatus(tracker.clientMsgId, MessageStatus.FAILED)
                }
            }
        }
    }

    private fun resendPendingOnReconnect() {
        scope.launch {
            sendMutex.withLock {
                // Flush both in-memory pending sends and any persisted encrypted frames from SQLite
                val persisted = runCatching { db.getAllOutboundQueue() }.getOrDefault(emptyList())
                for ((clientId, frames) in persisted) {
                    if (!pendingSends.containsKey(clientId)) {
                        pendingSends[clientId] = PendingSend(clientMsgId = clientId, frames = frames)
                        if (!clientId.startsWith("ctrl:")) {
                            db.updateMessageStatus(clientId, MessageStatus.PENDING)
                        }
                    }
                }
                for (tracker in pendingSends.values.toList()) {
                    tracker.frames.forEach { ws.sendJson(it) }
                    armWatchdog(tracker)
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // E2EE Message Edit, Delete for Everyone, & Reactions
    // -------------------------------------------------------------------------

    suspend fun editMessage(msg: ChatMessage, newText: String) {
        val trimmed = newText.trim()
        require(msg.isOutgoing && !msg.isDeleted) { "Only your own active messages can be edited." }
        require(trimmed.isNotEmpty()) { "Edited message cannot be empty." }
        if (trimmed == msg.text) return

        val editedAtMs = System.currentTimeMillis()
        val editedAtIso = Instant.ofEpochMilli(editedAtMs).toString()
        db.applyMessageEdit(msg.id, trimmed, editedAtMs, msg.clientMsgId)

        val targetId = db.getServerMessageIds(msg.id).firstOrNull() ?: msg.id
        val innerJson = buildJsonObject {
            put("target_message_id", targetId)
            put("target_client_msg_id", msg.clientMsgId)
            put("text", trimmed)
            put("edited_at", editedAtIso)
        }.toString()

        sendControlPayload(
            recipientUserId = if (msg.groupId.isNullOrBlank()) msg.recipientUserId else null,
            groupId = msg.groupId,
            messageType = "edit",
            innerJson = innerJson,
        )
    }

    suspend fun deleteMessageForEveryone(msg: ChatMessage) {
        require(msg.isOutgoing && !msg.isDeleted) { "Only your own active messages can be deleted." }
        val serverIds = db.getServerMessageIds(msg.id)
        val targetId = serverIds.firstOrNull() ?: msg.id

        // Immediately wipe local content while keeping the row
        db.applyMessageDelete(msg.id, msg.clientMsgId)

        val innerJson = buildJsonObject {
            put("target_message_id", targetId)
            put("target_client_msg_id", msg.clientMsgId)
        }.toString()

        sendControlPayload(
            recipientUserId = if (msg.groupId.isNullOrBlank()) msg.recipientUserId else null,
            groupId = msg.groupId,
            messageType = "delete",
            innerJson = innerJson,
        )

        // Best-effort purge any un-delivered offline ciphertext queued on server
        if (serverIds.isNotEmpty()) {
            scope.launch {
                for (srvId in serverIds) {
                    runCatching { api.delete("/messages/$srvId") }
                }
            }
        }
    }

    suspend fun toggleReaction(msg: ChatMessage, emoji: String) {
        if (msg.isDeleted || emoji.isBlank()) return
        val me = checkNotNull(vault.currentUser) { "Not authenticated." }
        val alreadyReacted = msg.reactions[emoji]?.contains(me.id) == true
        val action = if (alreadyReacted) "remove" else "add"

        db.applyMessageReaction(msg.id, me.id, emoji, action, msg.clientMsgId)

        val targetId = if (msg.isOutgoing) {
            db.getServerMessageIds(msg.id).firstOrNull() ?: msg.id
        } else {
            msg.id
        }
        val peerId = if (msg.groupId.isNullOrBlank()) {
            if (msg.isOutgoing) msg.recipientUserId else msg.senderUserId
        } else {
            null
        }
        val innerJson = buildJsonObject {
            put("target_message_id", targetId)
            put("target_client_msg_id", msg.clientMsgId)
            put("emoji", emoji)
            put("action", action)
        }.toString()

        sendControlPayload(
            recipientUserId = peerId,
            groupId = msg.groupId,
            messageType = "reaction",
            innerJson = innerJson,
        )
    }

    suspend fun pinMessage(msg: ChatMessage, pin: Boolean) {
        if (msg.isDeleted) return
        val me = checkNotNull(vault.currentUser) { "Not authenticated." }
        val preview = msg.previewText.take(120).ifBlank { "Pinned message" }
        val action = if (pin) "pin" else "unpin"

        if (pin) {
            db.setPinnedMessage(
                conversationId = msg.conversationId,
                targetId = msg.id,
                preview = preview,
                pinnedByUserId = me.id,
                fallbackClientId = msg.clientMsgId,
            )
        } else {
            db.clearPinnedMessage(msg.conversationId)
        }

        val targetId = if (msg.isOutgoing) {
            db.getServerMessageIds(msg.id).firstOrNull() ?: msg.id
        } else {
            msg.id
        }
        val peerId = if (msg.groupId.isNullOrBlank()) {
            if (msg.isOutgoing) msg.recipientUserId else msg.senderUserId
        } else {
            null
        }
        val innerJson = buildJsonObject {
            put("target_message_id", targetId)
            put("target_client_msg_id", msg.clientMsgId)
            put("action", action)
            put("preview", preview)
        }.toString()

        sendControlPayload(
            recipientUserId = peerId,
            groupId = msg.groupId,
            messageType = "pin",
            innerJson = innerJson,
        )
    }

    suspend fun toggleStarMessage(msg: ChatMessage) {
        if (msg.isDeleted) return
        db.setMessageStarred(msg.id, !msg.isStarred)
    }

    private suspend fun recoverStaleDeviceAndResend(recipientUserId: String) {
        val now = System.currentTimeMillis()
        val last = lastStaleDeviceRefreshAtMs[recipientUserId] ?: 0L
        if (now - last < 8_000L) return
        lastStaleDeviceRefreshAtMs[recipientUserId] = now

        sendMutex.withLock {
            runCatching {
                Log.i("PiccioChat", "stale_device for $recipientUserId -> re-fetching fresh PreKey bundle & resending")
                ensureSessionsForUser(recipientUserId, forceFetch = true)
                val pendingMsgs = db.getPendingOutgoingMessagesForRecipient(recipientUserId)
                for (m in pendingMsgs) {
                    pendingSends.remove(m.clientMsgId)?.watchdogJob?.cancel()
                    db.removeOutboundQueue(m.clientMsgId)
                    db.updateMessageStatus(m.id, MessageStatus.PENDING)
                    encryptAndDispatch(
                        clientMsgId = m.clientMsgId,
                        recipientUserId = recipientUserId,
                        groupId = null,
                        kind = m.kind,
                        text = m.text,
                        media = m.media,
                        replyTo = m.replyTo,
                        isForwarded = m.isForwarded,
                        forceRefreshBundles = false,
                    )
                }
            }.onFailure { err ->
                Log.e("PiccioChat", "stale_device recovery failed for $recipientUserId: ${err.message}", err)
                val dmConvId = ChatMessage.dmConversationId(recipientUserId)
                if (_chatRestrictions.value[dmConvId] == ChatRestriction.USER_LOGGED_OUT) {
                    val pendingMsgs = db.getPendingOutgoingMessagesForRecipient(recipientUserId)
                    for (m in pendingMsgs) {
                        pendingSends.remove(m.clientMsgId)?.watchdogJob?.cancel()
                        db.removeOutboundQueue(m.clientMsgId)
                        db.updateMessageStatus(m.id, MessageStatus.FAILED)
                    }
                } else {
                    _errors.tryEmit("Peer switched devices. Tap retry to resend.")
                }
            }
        }
    }

    private suspend fun sendControlPayload(
        recipientUserId: String?,
        groupId: String?,
        messageType: String,
        innerJson: String,
    ) {
        val me = checkNotNull(vault.currentUser) { "Not authenticated." }
        val localDeviceId = checkNotNull(vault.deviceId) { "No local device ID." }
        val isGroup = !groupId.isNullOrBlank()
        val ctrlId = "ctrl:${UUID.randomUUID()}"

        if (!ws.isConnected) ws.connect()

        val frames = mutableListOf<String>()
        if (isGroup) {
            distributeGroupSenderKey(groupId = groupId!!)
            val ct = signal.encryptForGroup(groupId, me.id, localDeviceId, innerJson)
            frames.add(
                buildJsonObject {
                    put("type", "message.send")
                    put("client_msg_id", ctrlId)
                    put("group_id", groupId)
                    put("message_type", messageType)
                    put("ciphertext", ct)
                }.toString(),
            )
        } else {
            val targetUser = recipientUserId ?: return
            val targetDevices = ensureSessionsForUser(targetUser, forceFetch = false)
            targetDevices.forEachIndexed { idx, targetDev ->
                val ct = signal.encryptForDevice(targetUser, targetDev, innerJson)
                frames.add(
                    buildJsonObject {
                        put("type", "message.send")
                        put("client_msg_id", if (idx == 0) ctrlId else "$ctrlId:$idx")
                        put("recipient_user_id", targetUser)
                        put("recipient_device_id", targetDev)
                        put("message_type", messageType)
                        put("ciphertext", ct)
                    }.toString(),
                )
            }
        }
        if (frames.isNotEmpty()) {
            db.saveOutboundQueue(ctrlId, frames)
            trackAndSend(ctrlId, frames)
        }
    }

    // -------------------------------------------------------------------------
    // Group Sender Key + SFrame Key Distribution
    // -------------------------------------------------------------------------

    suspend fun distributeGroupSenderKey(
        groupId: String,
        onlyMemberIds: List<String>? = null,
        forceAll: Boolean = false,
    ) {
        val me = vault.currentUser ?: return
        val localDeviceId = vault.deviceId ?: return

        val skdmB64 = signal.createGroupSenderKeyDistribution(groupId, me.id, localDeviceId)
        val sframeKeyB64 = db.getOrCreateGroupSFrameKey(groupId)
        val members = db.getGroupMembers(groupId)
            .filter { it.userId != me.id }
            .filter { onlyMemberIds == null || it.userId in onlyMemberIds }

        val skdmPayload = buildJsonObject {
            put("kind", "skdm")
            put("group_id", groupId)
            put("skdm", skdmB64)
            put("group_call_key", sframeKeyB64)
        }.toString()

        for (member in members) {
            runCatching {
                val devices = ensureSessionsForUser(member.userId)
                for (devId in devices) {
                    if (!forceAll && db.hasSentSkdm(groupId, member.userId, devId)) continue
                    val ct = signal.encryptForDevice(member.userId, devId, skdmPayload)
                    ws.sendJson(
                        buildJsonObject {
                            put("type", "message.send")
                            put("client_msg_id", "skdm:${UUID.randomUUID()}")
                            put("recipient_user_id", member.userId)
                            put("recipient_device_id", devId)
                            put("message_type", "signal_ciphertext")
                            put("ciphertext", ct)
                        }.toString(),
                    )
                    db.markSkdmSent(groupId, member.userId, devId)
                }
            }
        }
    }

    suspend fun rotateAndDistributeGroupKeys(groupId: String) {
        val me = vault.currentUser ?: return
        val localDeviceId = vault.deviceId ?: return
        // Rotate BOTH every member's Signal Sender Key AND the SFrame group call key
        signal.rotateGroupSenderKey(groupId, me.id, localDeviceId)
        val newSFrameKey = db.rotateGroupSFrameKey(groupId)
        onGroupSFrameKeyRotated?.invoke(groupId, newSFrameKey)
        distributeGroupSenderKey(groupId = groupId, forceAll = true)
    }

    // -------------------------------------------------------------------------
    // Incoming WS Frame Processing
    // -------------------------------------------------------------------------

    private suspend fun handleWsFrame(frame: JsonObject) {
        when (frame["type"]?.jsonPrimitive?.content) {
            "message.sent" -> {
                val clientMsgId = frame["client_msg_id"]?.jsonPrimitive?.content ?: return
                if (clientMsgId.startsWith("skdm:")) return
                if (clientMsgId.startsWith("ctrl:")) {
                    val baseCtrlId = if (clientMsgId.count { it == ':' } >= 2) {
                        clientMsgId.substringBeforeLast(':')
                    } else {
                        clientMsgId
                    }
                    pendingSends.remove(baseCtrlId)?.watchdogJob?.cancel()
                    db.removeOutboundQueue(baseCtrlId)
                    return
                }
                val ids = frame["message_ids"]?.jsonArray
                    ?.mapNotNull { it.jsonPrimitive.content }
                    ?: emptyList()
                val baseId = clientMsgId.substringBefore(':')
                ids.forEach { serverIdToClientId[it] = baseId }
                pendingSends.remove(baseId)?.watchdogJob?.cancel()
                db.removeOutboundQueue(baseId)
                db.markMessageSent(baseId, ids)
            }

            "message.deliver" -> {
                handleIncomingDeliverFrame(frame)
            }

            "message.status" -> {
                val msgId = frame["message_id"]?.jsonPrimitive?.content ?: return
                val statusStr = frame["status"]?.jsonPrimitive?.content?.lowercase() ?: return
                val receiptUserId = frame["user_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
                val receiptGroupId = frame["group_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content

                // Never let our own companion device (e.g. Piccio Web) mark our sent bubble Delivered/Read!
                if (!receiptUserId.isNullOrBlank() && receiptUserId == currentUserId) return

                val status = when (statusStr) {
                    "read" -> MessageStatus.READ
                    "delivered" -> MessageStatus.DELIVERED
                    "sent" -> MessageStatus.SENT
                    else -> return
                }
                val receiptTsMs = listOf("read_at", "delivered_at", "timestamp", "updated_at")
                    .firstNotNullOfOrNull { key ->
                        frame[key]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content?.let { iso ->
                            runCatching { Instant.parse(iso).toEpochMilli() }.getOrNull()
                        }
                    } ?: System.currentTimeMillis()

                val targetId = serverIdToClientId[msgId] ?: msgId
                val resolved = db.resolveLocalMessageTarget(targetId)
                val localMsgId = resolved?.first ?: targetId
                val effectiveGroupId = receiptGroupId?.takeIf { it.isNotBlank() } ?: resolved?.second

                if (!effectiveGroupId.isNullOrBlank() && !receiptUserId.isNullOrBlank()) {
                    // WhatsApp-style Group Receipt Rule:
                    // Only show double-tick DELIVERED once ALL other members received it,
                    // and only show teal READ once ALL other members read it.
                    val receipts = groupMemberReceipts.getOrPut(localMsgId) { ConcurrentHashMap() }
                    val prev = receipts[receiptUserId]
                    if (prev == null || status.rank > prev.rank) {
                        receipts[receiptUserId] = status
                    }
                    val otherMembers = db.getGroupMembers(effectiveGroupId)
                        .map { it.userId }
                        .filter { it.isNotBlank() && it != currentUserId }
                    if (otherMembers.isNotEmpty()) {
                        val allRead = otherMembers.all { receipts[it] == MessageStatus.READ }
                        val allDelivered = otherMembers.all {
                            (receipts[it]?.rank ?: 0) >= MessageStatus.DELIVERED.rank
                        }
                        when {
                            allRead -> db.updateMessageStatus(localMsgId, MessageStatus.READ, receiptTsMs)
                            allDelivered -> db.updateMessageStatus(localMsgId, MessageStatus.DELIVERED, receiptTsMs)
                            else -> Unit // stay single-tick SENT until every member receives it
                        }
                    } else {
                        db.updateMessageStatus(localMsgId, status, receiptTsMs)
                    }
                } else {
                    db.updateMessageStatus(localMsgId, status, receiptTsMs)
                }
            }

            "presence" -> {
                val userId = frame["user_id"]?.jsonPrimitive?.content ?: return
                val isOnline = frame["is_online"]?.jsonPrimitive?.booleanOrNull ?: false
                val lastSeen = frame["last_seen_at"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
                val p = UserPresence(userId, isOnline, lastSeen)
                _presenceMap.value = _presenceMap.value + (userId to p)
                db.updatePresence(p)
                if (isOnline) {
                    val dmConv = ChatMessage.dmConversationId(userId)
                    if (_chatRestrictions.value[dmConv] == ChatRestriction.USER_LOGGED_OUT) {
                        clearRestriction(dmConv)
                    }
                }
            }

            "typing" -> handleIncomingTyping(frame)

            "error" -> {
                val rawMsg = frame["message"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: "Server WebSocket error"
                val code = frame["code"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content?.lowercase()
                val recipientIdFromErr = frame["recipient_user_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content

                // Automatic stale_device recovery: peer logged in on a new device -> refresh PreKeys & resend
                if (code == "stale_device" && !recipientIdFromErr.isNullOrBlank()) {
                    scope.launch { recoverStaleDeviceAndResend(recipientIdFromErr) }
                    return
                }

                val lower = rawMsg.lowercase()
                val targetConv = frame["group_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
                    ?.let { ChatMessage.groupConversationId(it) }
                    ?: recipientIdFromErr?.let { ChatMessage.dmConversationId(it) }
                    ?: activeConversationId

                val restriction = when {
                    code == "not_group_member" || lower.contains("not a member") ||
                        ((code == "forbidden" || lower == "forbidden") && targetConv?.startsWith("group:") == true) ->
                        ChatRestriction.NOT_GROUP_MEMBER
                    code == "user_logged_out" || code == "no_active_device" -> ChatRestriction.USER_LOGGED_OUT
                    code == "blocked_by_user" || lower.contains("blocked") -> ChatRestriction.BLOCKED_BY_PEER
                    code == "friends_only" || lower.contains("friend") -> ChatRestriction.FRIENDS_ONLY
                    code == "group_admins_only" || (lower.contains("admin") && lower.contains("group")) ->
                        ChatRestriction.GROUP_ADMINS_ONLY
                    else -> null
                }

                if (restriction != null && targetConv != null) {
                    setRestriction(targetConv, restriction)
                    pendingSends.values.toList().forEach { tracker ->
                        tracker.watchdogJob?.cancel()
                        pendingSends.remove(tracker.clientMsgId)
                        db.removeOutboundQueue(tracker.clientMsgId)
                        db.updateMessageStatus(tracker.clientMsgId, MessageStatus.FAILED)
                    }
                }

                val friendly = when (restriction) {
                    ChatRestriction.NOT_GROUP_MEMBER -> "You are no longer a member of this group"
                    ChatRestriction.USER_LOGGED_OUT -> "This person is not on Piccio right now until they log back in"
                    ChatRestriction.BLOCKED_BY_PEER -> "This user has blocked you. You can't send messages."
                    ChatRestriction.FRIENDS_ONLY -> "This user only accepts messages from friends. Add as friend first."
                    ChatRestriction.GROUP_ADMINS_ONLY -> "Only group admins can send messages in this group."
                    null -> rawMsg
                }
                if (restriction != ChatRestriction.NOT_GROUP_MEMBER &&
                    restriction != ChatRestriction.USER_LOGGED_OUT
                ) {
                    _errors.tryEmit(friendly)
                }
            }
        }
    }

    suspend fun handleIncomingDeliverFrame(
        frame: JsonObject,
        ackSender: ((String) -> Unit)? = null,
    ): ChatMessage? = deliverMutex.withLock {
        val msgId = frame["id"]?.jsonPrimitive?.content ?: UUID.randomUUID().toString()
        val senderUserId = frame["sender_user_id"]?.jsonPrimitive?.content ?: ""
        val senderDeviceId = frame["sender_device_id"]?.jsonPrimitive?.content ?: "default"
        val groupId = frame["group_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
        val wireMessageType = frame["message_type"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
            ?.lowercase()
            ?: "signal_ciphertext"
        val ciphertext = frame["ciphertext"]?.jsonPrimitive?.content ?: ""
        val createdAtStr = frame["created_at"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
        val serverTimeMs = createdAtStr?.let {
            runCatching { Instant.parse(it).toEpochMilli() }.getOrNull()
        } ?: System.currentTimeMillis()

        val ackJson = buildJsonObject {
            put("type", "message.ack")
            put("message_id", msgId)
            put("sender_user_id", senderUserId)
            if (groupId != null) put("group_id", groupId) else put("group_id", JsonNull)
            put("status", "delivered")
        }.toString()

        fun sendAckNow() {
            if (ackSender != null) ackSender(ackJson) else ws.sendJson(ackJson)
        }

        // Rule 1: Deduplicate incoming message.deliver by ID BEFORE calling Signal decrypt()!
        // Prevents DuplicateMessageException & prevents overwriting already-decrypted messages on reconnect.
        if (db.hasProcessedDelivery(msgId)) {
            Log.i("PiccioChat", "Skipping already-processed message.deliver id=$msgId -> sending ACK")
            sendAckNow()
            return@withLock null
        }

        val isGroup = !groupId.isNullOrBlank()
        if (senderUserId.isNotBlank() && senderDeviceId.isNotBlank()) {
            db.upsertPeerDevice(senderUserId, senderDeviceId)
        }

        val decrypted = try {
            if (isGroup) {
                signal.decryptFromGroup(groupId!!, senderUserId, senderDeviceId, ciphertext)
            } else {
                signal.decryptFromDevice(senderUserId, senderDeviceId, ciphertext)
            }
        } catch (dup: org.signal.libsignal.protocol.DuplicateMessageException) {
            Log.w("PiccioChat", "Duplicate Signal ciphertext for msg=$msgId; ignoring & ACKing", dup)
            db.markDeliveryProcessed(msgId)
            sendAckNow()
            return@withLock null
        } catch (keyErr: org.signal.libsignal.protocol.InvalidKeyIdException) {
            // Rule 4: Local PreKey missing while server still handed out old OPK -> re-upload fresh bundle gracefully
            Log.e("PiccioChat", "InvalidKeyIdException msg=$msgId from=$senderUserId::$senderDeviceId", keyErr)
            val now = System.currentTimeMillis()
            val myDevId = vault.deviceId
            if (!myDevId.isNullOrBlank() && now - lastKeyRecoveryAtMs > 60_000L) {
                lastKeyRecoveryAtMs = now
                scope.launch {
                    runCatching { auth.ensureE2eeKeysUploaded(myDevId, forceUpload = true) }
                        .onSuccess { Log.i("PiccioChat", "Re-uploaded fresh PreKey bundle after InvalidKeyIdException") }
                }
            }
            """{"kind":"text","text":"Encrypted message could not be decrypted on this device."}"""
        } catch (untrusted: org.signal.libsignal.protocol.UntrustedIdentityException) {
            Log.w("PiccioChat", "UntrustedIdentityException msg=$msgId from=$senderUserId::$senderDeviceId", untrusted)
            """{"kind":"text","text":"Security number changed. Verify identity key to resume encrypted messaging."}"""
        } catch (err: Exception) {
            Log.e(
                "PiccioChat",
                "Decrypt failed msg=$msgId from=$senderUserId::$senderDeviceId group=$groupId: ${err.javaClass.simpleName}: ${err.message}",
                err,
            )
            """{"kind":"text","text":"Encrypted message could not be decrypted on this device."}"""
        }

        val payloadObj = runCatching {
            PiccioJson.parseToJsonElement(decrypted) as? JsonObject
        }.getOrNull()

        val kindStr = payloadObj?.get("kind")?.jsonPrimitive?.content
        if (kindStr == "skdm") {
            val targetGroupId = payloadObj["group_id"]?.jsonPrimitive?.content
            val skdm = payloadObj["skdm"]?.jsonPrimitive?.content
            val groupCallKey = payloadObj["group_call_key"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
            if (!targetGroupId.isNullOrBlank()) {
                // Security check: verify sender is currently a member of targetGroupId BEFORE trusting SKDM or group_call_key
                var members = db.getGroupMembers(targetGroupId)
                if (members.none { it.userId == senderUserId }) {
                    // Refresh member list once from backend in case a new member just joined
                    runCatching {
                        val raw = api.getString("/groups/$targetGroupId")
                        val detail = PiccioJson.decodeFromString(com.piccio.app.data.model.GroupDetail.serializer(), raw)
                        db.upsertGroup(detail.group, detail.members)
                        members = detail.members
                    }
                }
                val isCurrentMember = members.any { it.userId == senderUserId }
                if (!isCurrentMember) {
                    Log.w(
                        "PiccioChat",
                        "SECURITY: Rejected SKDM / group_call_key for group=$targetGroupId from non-member=$senderUserId",
                    )
                    db.markDeliveryProcessed(msgId)
                    sendAckNow()
                    return@withLock null
                }

                if (!skdm.isNullOrBlank()) {
                    runCatching {
                        signal.processGroupSenderKeyDistribution(
                            groupId = targetGroupId,
                            senderUserId = senderUserId,
                            senderDeviceId = senderDeviceId,
                            skdmBase64 = skdm,
                        )
                    }
                }
                if (!groupCallKey.isNullOrBlank()) {
                    db.setGroupSFrameKey(targetGroupId, groupCallKey)
                    onGroupSFrameKeyRotated?.invoke(targetGroupId, groupCallKey)
                }
            }
            db.markDeliveryProcessed(msgId)
            sendAckNow()
            return@withLock null
        }

        // Handle E2EE control payloads: edit, delete, reaction, pin
        if (wireMessageType == "edit" || wireMessageType == "delete" || wireMessageType == "reaction" || wireMessageType == "pin") {
            val targetId = payloadObj?.get("target_message_id")
                ?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
            val targetClientId = payloadObj?.get("target_client_msg_id")
                ?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
            if (!targetId.isNullOrBlank()) {
                when (wireMessageType) {
                    "edit" -> {
                        val newText = payloadObj["text"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
                        val editedAtIso = payloadObj["edited_at"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
                        val editedAtMs = editedAtIso?.let {
                            runCatching { Instant.parse(it).toEpochMilli() }.getOrNull()
                        } ?: serverTimeMs
                        if (newText != null) {
                            db.applyMessageEdit(targetId, newText, editedAtMs, targetClientId)
                        }
                    }

                    "delete" -> {
                        db.applyMessageDelete(targetId, targetClientId)
                    }

                    "reaction" -> {
                        val emoji = payloadObj["emoji"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
                        val action = payloadObj["action"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: "add"
                        if (!emoji.isNullOrBlank()) {
                            db.applyMessageReaction(targetId, senderUserId, emoji, action, targetClientId)
                        }
                    }

                    "pin" -> {
                        val action = payloadObj["action"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: "pin"
                        val preview = payloadObj["preview"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: "Pinned message"
                        val expiresAt = payloadObj["expires_at"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
                        val targetConvId = if (isGroup) {
                            ChatMessage.groupConversationId(groupId!!)
                        } else {
                            ChatMessage.dmConversationId(senderUserId)
                        }
                        if (action.equals("unpin", ignoreCase = true)) {
                            db.clearPinnedMessage(targetConvId)
                        } else {
                            db.setPinnedMessage(
                                conversationId = targetConvId,
                                targetId = targetId,
                                preview = preview,
                                pinnedByUserId = senderUserId,
                                expiresAtIso = expiresAt,
                                fallbackClientId = targetClientId,
                            )
                        }
                    }
                }
            }
            db.markDeliveryProcessed(msgId)
            sendAckNow()
            return@withLock null
        }

        val kind = MessageKind.fromString(kindStr)
        val remoteClientMsgId = payloadObj?.get("client_msg_id")
            ?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
            ?.takeIf { it.isNotBlank() }
            ?: msgId
        val text = payloadObj?.get("text")?.jsonPrimitive?.content ?: decrypted
        val media = payloadObj?.get("media")?.takeIf { it is JsonObject }?.let {
            runCatching {
                PiccioJson.decodeFromJsonElement(MediaAttachment.serializer(), it.jsonObject)
            }.getOrNull()
        }
        val replyTo = payloadObj?.get("reply_to")?.takeIf { it is JsonObject }?.let {
            runCatching {
                PiccioJson.decodeFromJsonElement(ReplyReference.serializer(), it.jsonObject)
            }.getOrNull()
        }
        val isForwarded = payloadObj?.get("forwarded")?.takeIf { it !is JsonNull }?.jsonPrimitive?.booleanOrNull == true

        val convId = if (isGroup) {
            ChatMessage.groupConversationId(groupId!!)
        } else {
            ChatMessage.dmConversationId(senderUserId)
        }
        val safeTs = monotonicTimestampMs(convId, serverTimeMs)
        val isViewing = isAppInForeground && activeConversationId == convId
        // Incoming voice notes stay DELIVERED until played so sender sees blue ticks/mic only once listened
        val autoReadNow = isViewing && kind != MessageKind.AUDIO

        val msg = ChatMessage(
            id = msgId,
            clientMsgId = remoteClientMsgId,
            conversationId = convId,
            senderUserId = senderUserId,
            senderDeviceId = senderDeviceId,
            recipientUserId = vault.currentUser?.id,
            groupId = groupId,
            kind = kind,
            text = text,
            media = media,
            status = if (autoReadNow) MessageStatus.READ else MessageStatus.DELIVERED,
            isOutgoing = false,
            createdAtMs = safeTs,
            replyTo = replyTo,
            isForwarded = isForwarded,
        )

        val contact = db.getContact(senderUserId)
        val group = if (isGroup) db.getGroup(groupId!!) else null
        val senderTitle = group?.name ?: contact?.bestName ?: "New Message"

        // Rule 2: Persist decrypted message & mark delivery processed FIRST, then send message.ack immediately
        db.saveMessage(msg, incrementUnread = !isViewing, fallbackTitle = senderTitle)
        db.markDeliveryProcessed(msgId)
        sendAckNow()

        if (autoReadNow) {
            ws.sendJson(
                buildJsonObject {
                    put("type", "message.read")
                    put("message_ids", buildJsonArray { add(JsonPrimitive(msgId)) })
                    put("sender_user_id", senderUserId)
                    if (groupId != null) put("group_id", groupId) else put("group_id", JsonNull)
                }.toString(),
            )
        } else {
            _incomingNotifications.tryEmit(IncomingMessageEvent(msg, senderTitle))
        }
        msg
    }

    // -------------------------------------------------------------------------
    // Read Receipts, Presence & Typing
    // -------------------------------------------------------------------------

    suspend fun markVoiceNotePlayed(msg: ChatMessage) {
        if (msg.isOutgoing || msg.status == MessageStatus.READ) return
        db.updateMessageStatus(msg.id, MessageStatus.READ)
        ws.sendJson(
            buildJsonObject {
                put("type", "message.read")
                put("message_ids", buildJsonArray { add(JsonPrimitive(msg.id)) })
                put("sender_user_id", msg.senderUserId)
                if (msg.groupId != null) put("group_id", msg.groupId) else put("group_id", JsonNull)
            }.toString(),
        )
    }

    suspend fun markConversationRead(conversationId: String) {
        val unread = db.getUnreadIncomingMessages(conversationId)
        if (unread.isEmpty()) {
            db.clearConversationUnreadCount(conversationId)
            return
        }
        // Clear badge immediately for crisp UI, but only mark messages READ locally once WS is connected
        // and message.read is actually sent so read receipts are never dropped on wake/reconnect.
        db.clearConversationUnreadCount(conversationId)
        if (!ws.isConnected) return

        val bySender = unread.groupBy { it.senderUserId }
        val groupId = unread.firstOrNull()?.groupId
        for ((senderId, msgs) in bySender) {
            ws.sendJson(
                buildJsonObject {
                    put("type", "message.read")
                    put(
                        "message_ids",
                        buildJsonArray { msgs.forEach { add(JsonPrimitive(it.id)) } },
                    )
                    put("sender_user_id", senderId)
                    if (groupId != null) put("group_id", groupId) else put("group_id", JsonNull)
                }.toString(),
            )
        }
        if (ws.isConnected) {
            db.markConversationReadLocally(conversationId)
        }
    }

    suspend fun fetchAndSubscribePresence(userId: String): UserPresence {
        subscribePresence(listOf(userId))
        return runCatching {
            val p = auth.fetchUserPresence(userId)
            _presenceMap.value = _presenceMap.value + (userId to p)
            p
        }.getOrElse {
            _presenceMap.value[userId] ?: UserPresence(userId, false)
        }
    }

    fun subscribePresence(userIds: List<String>, force: Boolean = false) {
        val cleaned = userIds.filter { it.isNotBlank() }.toSet()
        if (cleaned.isEmpty()) return
        val now = System.currentTimeMillis()
        if (!force &&
            now - lastPresenceSubAtMs < 30_000L &&
            cleaned == lastSubscribedPresence
        ) {
            return
        }
        lastSubscribedPresence = cleaned
        lastPresenceSubAtMs = now
        ws.sendJson(
            buildJsonObject {
                put("type", "presence.subscribe")
                put("user_ids", buildJsonArray { cleaned.forEach { add(JsonPrimitive(it)) } })
            }.toString(),
        )
    }

    private suspend fun resubscribeKnownContactsPresence() {
        val contacts = db.getAllContacts()
        if (contacts.isNotEmpty()) {
            subscribePresence(contacts.map { it.id }, force = true)
        }
    }

    fun sendTyping(recipientUserId: String?, groupId: String?, isTyping: Boolean) {
        ws.sendJson(
            buildJsonObject {
                put("type", "typing")
                if (recipientUserId != null) put("recipient_user_id", recipientUserId)
                else put("recipient_user_id", JsonNull)
                if (groupId != null) put("group_id", groupId)
                else put("group_id", JsonNull)
                put("is_typing", isTyping)
            }.toString(),
        )
    }

    private fun handleIncomingTyping(frame: JsonObject) {
        val fromUserId = frame["from_user_id"]?.jsonPrimitive?.content ?: return
        val groupId = frame["group_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
        val isTyping = frame["is_typing"]?.jsonPrimitive?.booleanOrNull ?: false

        val convId = if (!groupId.isNullOrBlank()) {
            ChatMessage.groupConversationId(groupId)
        } else {
            ChatMessage.dmConversationId(fromUserId)
        }

        val timerKey = "$convId::$fromUserId"
        typingExpiryJobs.remove(timerKey)?.cancel()

        val current = _typingMap.value.toMutableMap()
        val set = current[convId]?.toMutableSet() ?: mutableSetOf()
        if (isTyping) {
            set.add(fromUserId)
            current[convId] = set
            typingExpiryJobs[timerKey] = scope.launch {
                delay(AppConfig.REMOTE_TYPING_TIMEOUT_MS)
                val updated = _typingMap.value.toMutableMap()
                val remaining = updated[convId]?.toMutableSet() ?: return@launch
                remaining.remove(fromUserId)
                if (remaining.isEmpty()) updated.remove(convId) else updated[convId] = remaining
                _typingMap.value = updated
            }
        } else {
            set.remove(fromUserId)
            if (set.isEmpty()) current.remove(convId) else current[convId] = set
        }
        _typingMap.value = current
    }
}
