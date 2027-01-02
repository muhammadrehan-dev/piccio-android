package com.piccio.app.core.storage

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.util.Base64
import com.piccio.app.data.model.CallLogEntry
import com.piccio.app.data.model.CallOutcome
import com.piccio.app.data.model.CallType
import com.piccio.app.data.model.ChatMessage
import com.piccio.app.data.model.ConversationSummary
import com.piccio.app.data.model.GroupInfo
import com.piccio.app.data.model.GroupMember
import com.piccio.app.data.model.MediaAttachment
import com.piccio.app.data.model.MessageKind
import com.piccio.app.data.model.MessageStatus
import com.piccio.app.data.model.PiccioJson
import com.piccio.app.data.model.PinnedMessageInfo
import com.piccio.app.data.model.PublicUser
import com.piccio.app.data.model.ReplyReference
import com.piccio.app.data.model.UserPresence
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SQLiteOpenHelper
import java.io.File
import java.security.SecureRandom

/**
 * High-speed encrypted SQLCipher database for all Piccio state:
 * - Zero KSP/Room annotation overhead
 * - Raw 256-bit hex key (`x'...'`) from Android Keystore (<15 ms cold open!)
 * - Holds chats, messages, contacts, groups, call logs, and all libsignal stores
 */
class PiccioDatabase(
    private val context: Context,
    private val vault: KeystoreVault,
) {
    private val changeEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 64)
    private val openLock = Any()

    @Volatile
    private var helper: SqlCipherHelper? = null

    @Volatile
    private var nativeLibLoaded = false

    private fun ensureDb(): SQLiteDatabase {
        helper?.let { return it.writableDatabase }
        synchronized(openLock) {
            helper?.let { return it.writableDatabase }
            if (!nativeLibLoaded) {
                System.loadLibrary("sqlcipher")
                nativeLibLoaded = true
            }
            val rawHexKey = vault.getOrCreateDatabaseKeyHex()
            // Raw hex key notation x'...' bypasses 256,000 PBKDF2 rounds while
            // keeping full 256-bit AES encryption.
            val passphrase = "x'$rawHexKey'".toByteArray(Charsets.UTF_8)
            val created = SqlCipherHelper(context.applicationContext, passphrase)
            helper = created
            return created.writableDatabase
        }
    }

    fun notifyChanged() {
        changeEvents.tryEmit(Unit)
    }

    /**
     * Wipes all chats, contacts, call logs, and Signal Protocol keys/sessions when
     * logging out or switching accounts so the next account starts completely clean.
     */
    suspend fun clearAllUserData() = withContext(Dispatchers.IO) {
        val db = ensureDb()
        db.beginTransaction()
        try {
            val tables = listOf(
                "messages",
                "pinned_messages",
                "message_server_ids",
                "outbound_queue",
                "processed_deliveries",
                "conversations",
                "contacts",
                "groups",
                "group_members",
                "call_logs",
                "peer_devices",
                "group_skdm_sent",
                "signal_local_identity",
                "signal_identities",
                "signal_prekeys",
                "signal_signed_prekeys",
                "signal_kyber_prekeys",
                "signal_sessions",
                "signal_sender_keys",
            )
            for (t in tables) {
                db.delete(t, null, null)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
    }

    private fun <T> observe(query: () -> T): Flow<T> = flow {
        emit(query())
        changeEvents.collect { emit(query()) }
    }.flowOn(Dispatchers.IO)

    // -------------------------------------------------------------------------
    // Contacts & Presence
    // -------------------------------------------------------------------------

    suspend fun upsertContact(user: PublicUser) = withContext(Dispatchers.IO) {
        val db = ensureDb()
        val now = System.currentTimeMillis()
        val existing = db.rawQuery(
            "SELECT user_id FROM contacts WHERE user_id = ? LIMIT 1",
            arrayOf(user.id),
        ).use { it.moveToFirst() }

        val cv = ContentValues().apply {
            put("username", user.username)
            put("display_name", user.bestName)
            put("avatar_url", user.avatarUrl)
            put("updated_at_ms", now)
        }
        if (!existing) {
            cv.put("user_id", user.id)
            cv.put("is_online", 0)
            db.insert("contacts", null, cv)
        } else {
            db.update("contacts", cv, "user_id = ?", arrayOf(user.id))
        }

        val convUpdate = ContentValues().apply {
            put("title", user.bestName)
            put("avatar_url", user.avatarUrl)
        }
        db.update(
            "conversations",
            convUpdate,
            "id = ?",
            arrayOf(ChatMessage.dmConversationId(user.id)),
        )
        notifyChanged()
    }

    suspend fun getContact(userId: String): PublicUser? = withContext(Dispatchers.IO) {
        ensureDb().rawQuery(
            "SELECT user_id, username, display_name, avatar_url FROM contacts WHERE user_id = ? LIMIT 1",
            arrayOf(userId),
        ).use { c ->
            if (!c.moveToFirst()) null
            else PublicUser(
                id = c.getString(0),
                username = c.getString(1),
                displayName = c.getString(2),
                avatarUrl = c.getStringOrNull(3),
            )
        }
    }

    suspend fun getAllContacts(): List<PublicUser> = withContext(Dispatchers.IO) {
        ensureDb().rawQuery(
            "SELECT user_id, username, display_name, avatar_url FROM contacts ORDER BY display_name ASC",
            emptyArray(),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        PublicUser(
                            id = c.getString(0),
                            username = c.getString(1),
                            displayName = c.getString(2),
                            avatarUrl = c.getStringOrNull(3),
                        ),
                    )
                }
            }
        }
    }

    suspend fun updatePresence(presence: UserPresence) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("is_online", if (presence.isOnline) 1 else 0)
            put("last_seen_at", presence.lastSeenAt)
            put("updated_at_ms", System.currentTimeMillis())
        }
        ensureDb().update("contacts", cv, "user_id = ?", arrayOf(presence.userId))
        // Intentionally do NOT call notifyChanged() here so presence updates
        // stream in-memory without forcing SQLCipher re-queries!
    }

    // -------------------------------------------------------------------------
    // Groups & SFrame Group Call Keys
    // -------------------------------------------------------------------------

    suspend fun upsertGroup(
        group: GroupInfo,
        members: List<GroupMember>? = null,
    ) = withContext(Dispatchers.IO) {
        val db = ensureDb()
        db.beginTransaction()
        try {
            val existingKey = db.rawQuery(
                "SELECT sframe_key_b64 FROM groups WHERE id = ? LIMIT 1",
                arrayOf(group.id),
            ).use { if (it.moveToFirst()) it.getStringOrNull(0) else null }

            val cv = ContentValues().apply {
                put("id", group.id)
                put("name", group.name)
                put("description", group.description)
                put("avatar_url", group.avatarUrl)
                put("created_by", group.createdBy)
                put("sframe_key_b64", existingKey)
                put("created_at", group.createdAt)
                put("updated_at", group.updatedAt)
            }
            db.insertWithOnConflict("groups", null, cv, SQLiteDatabase.CONFLICT_REPLACE)

            if (members != null) {
                db.delete("group_members", "group_id = ?", arrayOf(group.id))
                for (m in members) {
                    val mcv = ContentValues().apply {
                        put("group_id", group.id)
                        put("user_id", m.userId)
                        put("username", m.username)
                        put("display_name", m.bestName)
                        put("role", m.role)
                        put("joined_at", m.joinedAt)
                        put("poker_chips", m.pokerChips)
                    }
                    db.insertWithOnConflict(
                        "group_members",
                        null,
                        mcv,
                        SQLiteDatabase.CONFLICT_REPLACE,
                    )
                }
            }

            val convId = ChatMessage.groupConversationId(group.id)
            val convExists = db.rawQuery(
                "SELECT id FROM conversations WHERE id = ? LIMIT 1",
                arrayOf(convId),
            ).use { it.moveToFirst() }

            if (!convExists) {
                val ccv = ContentValues().apply {
                    put("id", convId)
                    put("is_group", 1)
                    putNull("peer_user_id")
                    put("group_id", group.id)
                    put("title", group.name)
                    put("avatar_url", group.avatarUrl)
                    put("last_message_preview", "End-to-end encrypted group")
                    put("last_message_at_ms", System.currentTimeMillis())
                    putNull("last_message_status")
                    put("last_message_outgoing", 0)
                    put("unread_count", 0)
                }
                db.insert("conversations", null, ccv)
            } else {
                val ccv = ContentValues().apply {
                    put("title", group.name)
                    put("avatar_url", group.avatarUrl)
                }
                db.update("conversations", ccv, "id = ?", arrayOf(convId))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
    }

    suspend fun getGroup(groupId: String): GroupInfo? = withContext(Dispatchers.IO) {
        ensureDb().rawQuery(
            "SELECT id, name, description, avatar_url, created_by, created_at, updated_at FROM groups WHERE id = ? LIMIT 1",
            arrayOf(groupId),
        ).use { c ->
            if (!c.moveToFirst()) null
            else GroupInfo(
                id = c.getString(0),
                name = c.getString(1),
                description = c.getStringOrNull(2),
                avatarUrl = c.getStringOrNull(3),
                createdBy = c.getString(4),
                createdAt = c.getString(5),
                updatedAt = c.getString(6),
            )
        }
    }

    suspend fun getGroupMembers(groupId: String): List<GroupMember> = withContext(Dispatchers.IO) {
        ensureDb().rawQuery(
            "SELECT user_id, username, display_name, role, joined_at, poker_chips FROM group_members WHERE group_id = ? ORDER BY role ASC, display_name ASC",
            arrayOf(groupId),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        GroupMember(
                            userId = c.getString(0),
                            username = c.getString(1),
                            displayName = c.getString(2),
                            role = c.getString(3),
                            joinedAt = c.getString(4),
                            pokerChips = if (c.columnCount > 5 && !c.isNull(5)) c.getLong(5) else 20_000L,
                        ),
                    )
                }
            }
        }
    }

    suspend fun getOrCreateGroupSFrameKey(groupId: String): String = withContext(Dispatchers.IO) {
        val db = ensureDb()
        val existing = db.rawQuery(
            "SELECT sframe_key_b64 FROM groups WHERE id = ? LIMIT 1",
            arrayOf(groupId),
        ).use { if (it.moveToFirst()) it.getStringOrNull(0) else null }
        if (!existing.isNullOrBlank()) return@withContext existing

        val raw = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val encoded = Base64.encodeToString(raw, Base64.NO_WRAP)
        setGroupSFrameKey(groupId, encoded)
        encoded
    }

    suspend fun rotateGroupSFrameKey(groupId: String): String = withContext(Dispatchers.IO) {
        val raw = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val encoded = Base64.encodeToString(raw, Base64.NO_WRAP)
        setGroupSFrameKey(groupId, encoded)
        encoded
    }

    suspend fun setGroupSFrameKey(groupId: String, keyB64: String) = withContext(Dispatchers.IO) {
        val db = ensureDb()
        val cv = ContentValues().apply { put("sframe_key_b64", keyB64) }
        val rows = db.update("groups", cv, "id = ?", arrayOf(groupId))
        if (rows == 0) {
            val ins = ContentValues().apply {
                put("id", groupId)
                put("name", "Group")
                put("created_by", "")
                put("sframe_key_b64", keyB64)
                put("created_at", "")
                put("updated_at", "")
            }
            db.insert("groups", null, ins)
        }
    }

    // -------------------------------------------------------------------------
    // Conversations & Messages
    // -------------------------------------------------------------------------

    suspend fun ensureDmConversation(peer: PublicUser) = withContext(Dispatchers.IO) {
        upsertContact(peer)
        val db = ensureDb()
        val convId = ChatMessage.dmConversationId(peer.id)
        val exists = db.rawQuery(
            "SELECT id FROM conversations WHERE id = ? LIMIT 1",
            arrayOf(convId),
        ).use { it.moveToFirst() }
        if (!exists) {
            val cv = ContentValues().apply {
                put("id", convId)
                put("is_group", 0)
                put("peer_user_id", peer.id)
                putNull("group_id")
                put("title", peer.bestName)
                put("avatar_url", peer.avatarUrl)
                put("last_message_preview", "")
                put("last_message_at_ms", System.currentTimeMillis())
                putNull("last_message_status")
                put("last_message_outgoing", 0)
                put("unread_count", 0)
            }
            db.insert("conversations", null, cv)
            notifyChanged()
        }
    }

    fun observeConversations(): Flow<List<ConversationSummary>> = observe {
        ensureDb().rawQuery(
            """
            SELECT c.id, c.is_group, c.peer_user_id, c.group_id, c.title, c.avatar_url,
                   CASE
                       WHEN c.is_group = 1 AND m.id IS NOT NULL THEN
                           CASE
                               WHEN m.is_deleted = 1 THEN 'This message was deleted'
                               WHEN m.is_outgoing = 1 THEN 'You: ' ||
                                   CASE m.kind
                                       WHEN 'image' THEN 'Photo'
                                       WHEN 'audio' THEN 'Voice message'
                                       WHEN 'file' THEN 'File'
                                       ELSE m.text
                                   END
                               ELSE COALESCE(
                                   NULLIF((SELECT ct.display_name FROM contacts ct WHERE ct.user_id = m.sender_user_id LIMIT 1), ''),
                                   NULLIF((SELECT ct.username FROM contacts ct WHERE ct.user_id = m.sender_user_id LIMIT 1), ''),
                                   NULLIF((SELECT gm.display_name FROM group_members gm WHERE gm.group_id = c.group_id AND gm.user_id = m.sender_user_id LIMIT 1), ''),
                                   NULLIF((SELECT gm.username FROM group_members gm WHERE gm.group_id = c.group_id AND gm.user_id = m.sender_user_id LIMIT 1), ''),
                                   'Member'
                               ) || ': ' ||
                                   CASE m.kind
                                       WHEN 'image' THEN 'Photo'
                                       WHEN 'audio' THEN 'Voice message'
                                       WHEN 'file' THEN 'File'
                                       ELSE m.text
                                   END
                           END
                       WHEN (c.last_message_preview IS NULL OR c.last_message_preview = '') AND m.id IS NOT NULL THEN
                           CASE
                               WHEN m.is_deleted = 1 THEN 'This message was deleted'
                               WHEN m.kind = 'image' THEN 'Photo'
                               WHEN m.kind = 'audio' THEN 'Voice message'
                               WHEN m.kind = 'file' THEN 'File'
                               ELSE m.text
                           END
                       ELSE c.last_message_preview
                   END AS resolved_preview,
                   COALESCE(m.created_at_ms, c.last_message_at_ms) AS resolved_ts,
                   COALESCE(m.status, c.last_message_status) AS resolved_status,
                   COALESCE(m.is_outgoing, c.last_message_outgoing) AS resolved_outgoing,
                   c.unread_count
            FROM conversations c
            LEFT JOIN messages m ON m.id = (
                SELECT m2.id FROM messages m2
                WHERE m2.conversation_id = c.id
                ORDER BY m2.created_at_ms DESC
                LIMIT 1
            )
            ORDER BY COALESCE(resolved_ts, 0) DESC
            """.trimIndent(),
            emptyArray(),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        ConversationSummary(
                            conversationId = c.getString(0),
                            isGroup = c.getInt(1) == 1,
                            peerUserId = c.getStringOrNull(2),
                            groupId = c.getStringOrNull(3),
                            title = c.getString(4),
                            avatarUrl = c.getStringOrNull(5),
                            lastMessagePreview = c.getStringOrNull(6).orEmpty(),
                            lastMessageAtMs = if (c.isNull(7)) null else c.getLong(7),
                            lastMessageStatus = c.getStringOrNull(8)
                                ?.let { MessageStatus.fromString(it) },
                            lastMessageOutgoing = c.getInt(9) == 1,
                            unreadCount = c.getInt(10),
                        ),
                    )
                }
            }
        }
    }

    fun observeMessages(conversationId: String, limit: Int = 0): Flow<List<ChatMessage>> =
        observe { getMessagesSync(conversationId, limit) }

    private fun getMessagesSync(conversationId: String, limit: Int = 0): List<ChatMessage> {
        // When limit <= 0, return ALL messages in chronological order (no artificial cap).
        // When limit > 0, return newest `limit` messages in chronological order.
        val sql = if (limit > 0) {
            """
            SELECT id, client_msg_id, conversation_id, sender_user_id, sender_device_id,
                   recipient_user_id, group_id, kind, text, media_json, local_media_path,
                   status, is_outgoing, created_at_ms,
                   is_edited, edited_at_ms, is_deleted, reactions_json,
                   reply_to_json, is_forwarded, is_pinned, is_starred,
                   delivered_at_ms, read_at_ms
            FROM messages
            WHERE conversation_id = ?
            ORDER BY created_at_ms DESC
            LIMIT ?
            """.trimIndent()
        } else {
            """
            SELECT id, client_msg_id, conversation_id, sender_user_id, sender_device_id,
                   recipient_user_id, group_id, kind, text, media_json, local_media_path,
                   status, is_outgoing, created_at_ms,
                   is_edited, edited_at_ms, is_deleted, reactions_json,
                   reply_to_json, is_forwarded, is_pinned, is_starred,
                   delivered_at_ms, read_at_ms
            FROM messages
            WHERE conversation_id = ?
            ORDER BY created_at_ms ASC
            """.trimIndent()
        }
        val args = if (limit > 0) arrayOf(conversationId, limit.toString()) else arrayOf(conversationId)
        return ensureDb().rawQuery(sql, args).use { c ->
            val list = buildList {
                while (c.moveToNext()) {
                    add(c.toChatMessage())
                }
            }
            if (limit > 0) list.reversed() else list
        }
    }

    suspend fun getLatestMessageTimestampMs(conversationId: String): Long? =
        withContext(Dispatchers.IO) {
            ensureDb().rawQuery(
                "SELECT created_at_ms FROM messages WHERE conversation_id = ? ORDER BY created_at_ms DESC LIMIT 1",
                arrayOf(conversationId),
            ).use { if (it.moveToFirst()) it.getLong(0) else null }
        }

    suspend fun saveMessage(
        msg: ChatMessage,
        incrementUnread: Boolean = false,
        fallbackTitle: String? = null,
    ) = withContext(Dispatchers.IO) {
        val db = ensureDb()
        val mediaJson = msg.media?.let {
            PiccioJson.encodeToString(MediaAttachment.serializer(), it)
        }
        val reactionsJson = encodeReactions(msg.reactions)
        val replyToJson = msg.replyTo?.let {
            PiccioJson.encodeToString(ReplyReference.serializer(), it)
        }
        val mcv = ContentValues().apply {
            put("id", msg.id)
            put("client_msg_id", msg.clientMsgId)
            put("conversation_id", msg.conversationId)
            put("sender_user_id", msg.senderUserId)
            put("sender_device_id", msg.senderDeviceId)
            put("recipient_user_id", msg.recipientUserId)
            put("group_id", msg.groupId)
            put("kind", msg.kind.wireName)
            put("text", msg.text)
            put("media_json", mediaJson)
            put("local_media_path", msg.media?.localPath)
            put("status", msg.status.wireName)
            put("is_outgoing", if (msg.isOutgoing) 1 else 0)
            put("created_at_ms", msg.createdAtMs)
            put("is_edited", if (msg.isEdited) 1 else 0)
            if (msg.editedAtMs != null) put("edited_at_ms", msg.editedAtMs) else putNull("edited_at_ms")
            put("is_deleted", if (msg.isDeleted) 1 else 0)
            put("reactions_json", reactionsJson)
            if (replyToJson != null) put("reply_to_json", replyToJson) else putNull("reply_to_json")
            put("is_forwarded", if (msg.isForwarded) 1 else 0)
            put("is_pinned", if (msg.isPinned) 1 else 0)
            put("is_starred", if (msg.isStarred) 1 else 0)
            if (msg.deliveredAtMs != null) put("delivered_at_ms", msg.deliveredAtMs) else putNull("delivered_at_ms")
            if (msg.readAtMs != null) put("read_at_ms", msg.readAtMs) else putNull("read_at_ms")
        }
        db.insertWithOnConflict("messages", null, mcv, SQLiteDatabase.CONFLICT_REPLACE)

        val existingUnread = db.rawQuery(
            "SELECT unread_count FROM conversations WHERE id = ? LIMIT 1",
            arrayOf(msg.conversationId),
        ).use { if (it.moveToFirst()) it.getInt(0) else null }

        val isGroup = !msg.groupId.isNullOrBlank()
        if (existingUnread == null) {
            var title = fallbackTitle ?: if (isGroup) "Group" else "Contact"
            var avatarUrl: String? = null
            if (isGroup) {
                getGroup(msg.groupId!!)?.let {
                    title = it.name
                    avatarUrl = it.avatarUrl
                }
            } else {
                val peerId = if (msg.isOutgoing) msg.recipientUserId else msg.senderUserId
                if (peerId != null) {
                    getContact(peerId)?.let {
                        title = it.bestName
                        avatarUrl = it.avatarUrl
                    }
                }
            }
            val ccv = ContentValues().apply {
                put("id", msg.conversationId)
                put("is_group", if (isGroup) 1 else 0)
                put("peer_user_id", if (isGroup) null else (if (msg.isOutgoing) msg.recipientUserId else msg.senderUserId))
                put("group_id", msg.groupId)
                put("title", title)
                put("avatar_url", avatarUrl)
                put("last_message_preview", msg.previewText)
                put("last_message_at_ms", msg.createdAtMs)
                put("last_message_status", msg.status.wireName)
                put("last_message_outgoing", if (msg.isOutgoing) 1 else 0)
                put("unread_count", if (incrementUnread) 1 else 0)
            }
            db.insert("conversations", null, ccv)
        } else {
            val ccv = ContentValues().apply {
                put("last_message_preview", msg.previewText)
                put("last_message_at_ms", msg.createdAtMs)
                put("last_message_status", msg.status.wireName)
                put("last_message_outgoing", if (msg.isOutgoing) 1 else 0)
                if (incrementUnread) put("unread_count", existingUnread + 1)
            }
            db.update("conversations", ccv, "id = ?", arrayOf(msg.conversationId))
        }
        notifyChanged()
    }

    suspend fun markMessageSent(
        clientMsgId: String,
        serverMessageIds: List<String>,
    ) = withContext(Dispatchers.IO) {
        val db = ensureDb()
        var convId: String? = null
        db.beginTransaction()
        try {
            val found = db.rawQuery(
                "SELECT id, conversation_id, status FROM messages WHERE id = ? OR client_msg_id = ? LIMIT 1",
                arrayOf(clientMsgId, clientMsgId),
            ).use { c ->
                if (!c.moveToFirst()) null
                else Triple(c.getString(0), c.getString(1), MessageStatus.fromString(c.getString(2)))
            }

            if (found != null) {
                val (localId, cId, currentStatus) = found
                convId = cId
                if (currentStatus.rank < MessageStatus.SENT.rank) {
                    val cv = ContentValues().apply { put("status", MessageStatus.SENT.wireName) }
                    db.update("messages", cv, "id = ?", arrayOf(localId))
                }
                // Persist every server message_id -> local message id (supports multi-device fan-out)
                for (srvId in serverMessageIds) {
                    if (srvId.isNotBlank()) {
                        val mapCv = ContentValues().apply {
                            put("server_msg_id", srvId)
                            put("local_msg_id", localId)
                        }
                        db.insertWithOnConflict(
                            "message_server_ids",
                            null,
                            mapCv,
                            SQLiteDatabase.CONFLICT_REPLACE,
                        )
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (convId != null) {
            refreshConversationLastStatus(db, convId!!)
            notifyChanged()
        }
    }

    suspend fun resolveLocalMessageTarget(messageIdOrClientId: String): Pair<String, String?>? =
        withContext(Dispatchers.IO) {
            val db = ensureDb()
            val mappedLocalId = db.rawQuery(
                "SELECT local_msg_id FROM message_server_ids WHERE server_msg_id = ? LIMIT 1",
                arrayOf(messageIdOrClientId),
            ).use { if (it.moveToFirst()) it.getString(0) else null }
            val lookupId = mappedLocalId ?: messageIdOrClientId
            db.rawQuery(
                "SELECT id, group_id FROM messages WHERE id = ? OR client_msg_id = ? LIMIT 1",
                arrayOf(lookupId, lookupId),
            ).use { c ->
                if (!c.moveToFirst()) null
                else c.getString(0) to (if (c.isNull(1)) null else c.getString(1))
            }
        }

    suspend fun setAuthoritativeMessageStatus(
        localMessageId: String,
        newStatus: MessageStatus,
    ) = withContext(Dispatchers.IO) {
        val db = ensureDb()
        val found = db.rawQuery(
            "SELECT id, conversation_id, status FROM messages WHERE id = ? OR client_msg_id = ? LIMIT 1",
            arrayOf(localMessageId, localMessageId),
        ).use { c ->
            if (!c.moveToFirst()) null
            else Triple(c.getString(0), c.getString(1), MessageStatus.fromString(c.getString(2)))
        } ?: return@withContext

        val (rowId, convId, currentStatus) = found
        if (currentStatus == newStatus) return@withContext
        val cv = ContentValues().apply { put("status", newStatus.wireName) }
        db.update("messages", cv, "id = ?", arrayOf(rowId))
        refreshConversationLastStatus(db, convId)
        notifyChanged()
    }

    suspend fun clearConversationUnreadCount(conversationId: String) =
        withContext(Dispatchers.IO) {
            val db = ensureDb()
            val ccv = ContentValues().apply { put("unread_count", 0) }
            db.update("conversations", ccv, "id = ?", arrayOf(conversationId))
            notifyChanged()
        }

    suspend fun updateMessageStatus(
        messageIdOrClientId: String,
        newStatus: MessageStatus,
        eventAtMs: Long = System.currentTimeMillis(),
    ) = withContext(Dispatchers.IO) {
        val db = ensureDb()
        val mappedLocalId = db.rawQuery(
            "SELECT local_msg_id FROM message_server_ids WHERE server_msg_id = ? LIMIT 1",
            arrayOf(messageIdOrClientId),
        ).use { if (it.moveToFirst()) it.getString(0) else null }

        val lookupId = mappedLocalId ?: messageIdOrClientId
        val found = db.rawQuery(
            "SELECT id, conversation_id, status, delivered_at_ms, read_at_ms FROM messages WHERE id = ? OR client_msg_id = ? LIMIT 1",
            arrayOf(lookupId, lookupId),
        ).use { c ->
            if (!c.moveToFirst()) null
            else listOf<Any?>(
                c.getString(0),
                c.getString(1),
                MessageStatus.fromString(c.getString(2)),
                if (c.isNull(3)) null else c.getLong(3),
                if (c.isNull(4)) null else c.getLong(4),
            )
        } ?: return@withContext

        val rowId = found[0] as String
        val convId = found[1] as String
        val currentStatus = found[2] as MessageStatus
        val existingDeliveredAt = found[3] as Long?
        val existingReadAt = found[4] as Long?

        val statusShouldAdvance = newStatus == MessageStatus.FAILED || newStatus.rank > currentStatus.rank
        val needsDeliveredTs = (newStatus == MessageStatus.DELIVERED || newStatus == MessageStatus.READ) && existingDeliveredAt == null
        val needsReadTs = newStatus == MessageStatus.READ && existingReadAt == null

        if (!statusShouldAdvance && !needsDeliveredTs && !needsReadTs) {
            return@withContext
        }
        val cv = ContentValues().apply {
            if (statusShouldAdvance) put("status", newStatus.wireName)
            if (needsDeliveredTs) put("delivered_at_ms", eventAtMs)
            if (needsReadTs) put("read_at_ms", eventAtMs)
        }
        db.update("messages", cv, "id = ?", arrayOf(rowId))
        refreshConversationLastStatus(db, convId)
        notifyChanged()
    }

    suspend fun updateMessageLocalMediaPath(messageId: String, localPath: String) =
        withContext(Dispatchers.IO) {
            val cv = ContentValues().apply { put("local_media_path", localPath) }
            ensureDb().update("messages", cv, "id = ?", arrayOf(messageId))
            notifyChanged()
        }

    suspend fun getUnreadIncomingMessages(
        conversationId: String,
        includeUnplayedAudio: Boolean = false,
    ): List<ChatMessage> =
        withContext(Dispatchers.IO) {
            val sql = if (includeUnplayedAudio) {
                """
                SELECT id, client_msg_id, conversation_id, sender_user_id, sender_device_id,
                       recipient_user_id, group_id, kind, text, media_json, local_media_path,
                       status, is_outgoing, created_at_ms,
                       is_edited, edited_at_ms, is_deleted, reactions_json,
                       reply_to_json, is_forwarded, is_pinned, is_starred,
                       delivered_at_ms, read_at_ms
                FROM messages
                WHERE conversation_id = ? AND is_outgoing = 0 AND status != ?
                """.trimIndent()
            } else {
                // Keep incoming voice notes in DELIVERED until played (WhatsApp blue-mic behavior)
                """
                SELECT id, client_msg_id, conversation_id, sender_user_id, sender_device_id,
                       recipient_user_id, group_id, kind, text, media_json, local_media_path,
                       status, is_outgoing, created_at_ms,
                       is_edited, edited_at_ms, is_deleted, reactions_json,
                       reply_to_json, is_forwarded, is_pinned, is_starred,
                       delivered_at_ms, read_at_ms
                FROM messages
                WHERE conversation_id = ? AND is_outgoing = 0 AND status != ? AND kind != 'audio'
                """.trimIndent()
            }
            ensureDb().rawQuery(
                sql,
                arrayOf(conversationId, MessageStatus.READ.wireName),
            ).use { c ->
                buildList { while (c.moveToNext()) add(c.toChatMessage()) }
            }
        }

    suspend fun markConversationReadLocally(conversationId: String) =
        withContext(Dispatchers.IO) {
            val db = ensureDb()
            val mcv = ContentValues().apply { put("status", MessageStatus.READ.wireName) }
            db.update(
                "messages",
                mcv,
                "conversation_id = ? AND is_outgoing = 0 AND kind != 'audio'",
                arrayOf(conversationId),
            )
            val ccv = ContentValues().apply { put("unread_count", 0) }
            db.update("conversations", ccv, "id = ?", arrayOf(conversationId))
            notifyChanged()
        }

    private fun refreshConversationLastStatus(db: SQLiteDatabase, conversationId: String) {
        db.rawQuery(
            """
            SELECT id, client_msg_id, conversation_id, sender_user_id, sender_device_id,
                   recipient_user_id, group_id, kind, text, media_json, local_media_path,
                   status, is_outgoing, created_at_ms,
                   is_edited, edited_at_ms, is_deleted, reactions_json,
                   reply_to_json, is_forwarded, is_pinned, is_starred,
                   delivered_at_ms, read_at_ms
            FROM messages
            WHERE conversation_id = ?
            ORDER BY created_at_ms DESC
            LIMIT 1
            """.trimIndent(),
            arrayOf(conversationId),
        ).use { c ->
            if (!c.moveToFirst()) {
                val emptyCv = ContentValues().apply {
                    put("last_message_preview", "")
                    putNull("last_message_status")
                    put("last_message_outgoing", 0)
                }
                db.update("conversations", emptyCv, "id = ?", arrayOf(conversationId))
                return
            }
            val latest = c.toChatMessage()
            val cv = ContentValues().apply {
                put("last_message_preview", latest.previewText)
                put("last_message_status", latest.status.wireName)
                put("last_message_outgoing", if (latest.isOutgoing) 1 else 0)
            }
            db.update("conversations", cv, "id = ?", arrayOf(conversationId))
        }
    }

    suspend fun deleteMessageForMe(targetId: String): Boolean = withContext(Dispatchers.IO) {
        val db = ensureDb()
        val (rowId, convId) = resolveLocalMessageRow(db, targetId) ?: return@withContext false
        val oldMediaPath = db.rawQuery(
            "SELECT local_media_path FROM messages WHERE id = ? LIMIT 1",
            arrayOf(rowId),
        ).use { if (it.moveToFirst()) it.getStringOrNull(0) else null }

        db.beginTransaction()
        try {
            db.delete("message_server_ids", "local_msg_id = ?", arrayOf(rowId))
            db.delete("pinned_messages", "conversation_id = ? AND message_id = ?", arrayOf(convId, rowId))
            db.delete("messages", "id = ?", arrayOf(rowId))
            refreshConversationLastStatus(db, convId)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (!oldMediaPath.isNullOrBlank()) {
            runCatching { File(oldMediaPath).delete() }
        }
        notifyChanged()
        true
    }

    suspend fun getServerMessageIds(localMsgId: String): List<String> = withContext(Dispatchers.IO) {
        ensureDb().rawQuery(
            "SELECT server_msg_id FROM message_server_ids WHERE local_msg_id = ?",
            arrayOf(localMsgId),
        ).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }
    }

    private fun resolveLocalMessageRow(
        db: SQLiteDatabase,
        targetId: String,
        fallbackClientId: String? = null,
    ): Pair<String, String>? {
        val candidates = buildList {
            if (targetId.isNotBlank()) add(targetId)
            if (!fallbackClientId.isNullOrBlank() && fallbackClientId != targetId) add(fallbackClientId)
        }
        for (cand in candidates) {
            val mappedLocalId = db.rawQuery(
                "SELECT local_msg_id FROM message_server_ids WHERE server_msg_id = ? LIMIT 1",
                arrayOf(cand),
            ).use { if (it.moveToFirst()) it.getString(0) else null }

            val lookup = mappedLocalId ?: cand
            val found = db.rawQuery(
                "SELECT id, conversation_id FROM messages WHERE id = ? OR client_msg_id = ? LIMIT 1",
                arrayOf(lookup, lookup),
            ).use { c ->
                if (c.moveToFirst()) c.getString(0) to c.getString(1) else null
            }
            if (found != null) return found
        }
        return null
    }

    suspend fun applyMessageEdit(
        targetId: String,
        newText: String,
        editedAtMs: Long,
        fallbackClientId: String? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        val db = ensureDb()
        val (rowId, convId) = resolveLocalMessageRow(db, targetId, fallbackClientId)
            ?: return@withContext false

        val alreadyDeleted = db.rawQuery(
            "SELECT is_deleted FROM messages WHERE id = ? LIMIT 1",
            arrayOf(rowId),
        ).use { if (it.moveToFirst()) it.getInt(0) == 1 else true }
        if (alreadyDeleted) return@withContext false

        val cv = ContentValues().apply {
            put("text", newText)
            put("is_edited", 1)
            put("edited_at_ms", editedAtMs)
        }
        db.update("messages", cv, "id = ?", arrayOf(rowId))
        refreshConversationLastStatus(db, convId)
        notifyChanged()
        true
    }

    suspend fun applyMessageDelete(
        targetId: String,
        fallbackClientId: String? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        val db = ensureDb()
        val (rowId, convId) = resolveLocalMessageRow(db, targetId, fallbackClientId)
            ?: return@withContext false

        val oldMediaPath = db.rawQuery(
            "SELECT local_media_path FROM messages WHERE id = ? LIMIT 1",
            arrayOf(rowId),
        ).use { if (it.moveToFirst()) it.getStringOrNull(0) else null }

        val cv = ContentValues().apply {
            put("is_deleted", 1)
            put("text", "")
            putNull("media_json")
            putNull("local_media_path")
            put("reactions_json", "{}")
        }
        db.update("messages", cv, "id = ?", arrayOf(rowId))
        if (!oldMediaPath.isNullOrBlank()) {
            runCatching { File(oldMediaPath).delete() }
        }
        refreshConversationLastStatus(db, convId)
        notifyChanged()
        true
    }

    suspend fun applyMessageReaction(
        targetId: String,
        userId: String,
        emoji: String,
        action: String,
        fallbackClientId: String? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        if (emoji.isBlank() || userId.isBlank()) return@withContext false
        val db = ensureDb()
        val (rowId, _) = resolveLocalMessageRow(db, targetId, fallbackClientId)
            ?: return@withContext false

        val row = db.rawQuery(
            "SELECT is_deleted, reactions_json FROM messages WHERE id = ? LIMIT 1",
            arrayOf(rowId),
        ).use { c ->
            if (!c.moveToFirst()) null else (c.getInt(0) == 1) to (c.getStringOrNull(1) ?: "{}")
        } ?: return@withContext false
        if (row.first) return@withContext false

        val parsed = decodeReactions(row.second)
            .mapValues { (_, users) -> users.toMutableList() }
            .toMutableMap()

        if (action.equals("remove", ignoreCase = true)) {
            val list = parsed[emoji]
            if (list != null) {
                list.remove(userId)
                if (list.isEmpty()) parsed.remove(emoji)
            }
        } else {
            val list = parsed.getOrPut(emoji) { mutableListOf() }
            if (userId !in list) list.add(userId)
        }

        val cv = ContentValues().apply {
            put("reactions_json", encodeReactions(parsed))
        }
        db.update("messages", cv, "id = ?", arrayOf(rowId))
        notifyChanged()
        true
    }

    suspend fun setMessageStarred(messageId: String, starred: Boolean) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply { put("is_starred", if (starred) 1 else 0) }
        ensureDb().update("messages", cv, "id = ? OR client_msg_id = ?", arrayOf(messageId, messageId))
        notifyChanged()
    }

    fun observeStarredMessages(limit: Int = 200): Flow<List<ChatMessage>> = observe {
        ensureDb().rawQuery(
            """
            SELECT id, client_msg_id, conversation_id, sender_user_id, sender_device_id,
                   recipient_user_id, group_id, kind, text, media_json, local_media_path,
                   status, is_outgoing, created_at_ms,
                   is_edited, edited_at_ms, is_deleted, reactions_json,
                   reply_to_json, is_forwarded, is_pinned, is_starred,
                   delivered_at_ms, read_at_ms
            FROM messages
            WHERE is_starred = 1 AND is_deleted = 0
            ORDER BY created_at_ms DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(limit.toString()),
        ).use { c ->
            buildList { while (c.moveToNext()) add(c.toChatMessage()) }
        }
    }

    fun observePinnedMessage(conversationId: String): Flow<PinnedMessageInfo?> = observe {
        ensureDb().rawQuery(
            """
            SELECT conversation_id, message_id, preview, pinned_by_user_id, pinned_at_ms, expires_at_iso
            FROM pinned_messages
            WHERE conversation_id = ?
            LIMIT 1
            """.trimIndent(),
            arrayOf(conversationId),
        ).use { c ->
            if (!c.moveToFirst()) null
            else PinnedMessageInfo(
                conversationId = c.getString(0),
                messageId = c.getString(1),
                preview = c.getString(2),
                pinnedByUserId = c.getStringOrNull(3),
                pinnedAtMs = c.getLong(4),
                expiresAtIso = c.getStringOrNull(5),
            )
        }
    }

    suspend fun setPinnedMessage(
        conversationId: String,
        targetId: String,
        preview: String,
        pinnedByUserId: String?,
        expiresAtIso: String? = null,
        fallbackClientId: String? = null,
    ) = withContext(Dispatchers.IO) {
        val db = ensureDb()
        val resolvedRowId = resolveLocalMessageRow(db, targetId, fallbackClientId)?.first ?: targetId
        db.beginTransaction()
        try {
            val clearCv = ContentValues().apply { put("is_pinned", 0) }
            db.update("messages", clearCv, "conversation_id = ?", arrayOf(conversationId))
            val pinCv = ContentValues().apply { put("is_pinned", 1) }
            db.update("messages", pinCv, "id = ?", arrayOf(resolvedRowId))

            val pcv = ContentValues().apply {
                put("conversation_id", conversationId)
                put("message_id", resolvedRowId)
                put("preview", preview.ifBlank { "Pinned message" })
                put("pinned_by_user_id", pinnedByUserId)
                put("pinned_at_ms", System.currentTimeMillis())
                put("expires_at_iso", expiresAtIso)
            }
            db.insertWithOnConflict("pinned_messages", null, pcv, SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
    }

    suspend fun clearPinnedMessage(conversationId: String) = withContext(Dispatchers.IO) {
        val db = ensureDb()
        db.beginTransaction()
        try {
            val clearCv = ContentValues().apply { put("is_pinned", 0) }
            db.update("messages", clearCv, "conversation_id = ?", arrayOf(conversationId))
            db.delete("pinned_messages", "conversation_id = ?", arrayOf(conversationId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
    }

    suspend fun getMessageById(idOrClientId: String): ChatMessage? = withContext(Dispatchers.IO) {
        ensureDb().rawQuery(
            """
            SELECT id, client_msg_id, conversation_id, sender_user_id, sender_device_id,
                   recipient_user_id, group_id, kind, text, media_json, local_media_path,
                   status, is_outgoing, created_at_ms,
                   is_edited, edited_at_ms, is_deleted, reactions_json,
                   reply_to_json, is_forwarded, is_pinned, is_starred,
                   delivered_at_ms, read_at_ms
            FROM messages
            WHERE id = ? OR client_msg_id = ?
            LIMIT 1
            """.trimIndent(),
            arrayOf(idOrClientId, idOrClientId),
        ).use { c -> if (c.moveToFirst()) c.toChatMessage() else null }
    }

    suspend fun getPendingOutgoingMessagesForRecipient(recipientUserId: String): List<ChatMessage> =
        withContext(Dispatchers.IO) {
            val convId = ChatMessage.dmConversationId(recipientUserId)
            ensureDb().rawQuery(
                """
                SELECT id, client_msg_id, conversation_id, sender_user_id, sender_device_id,
                       recipient_user_id, group_id, kind, text, media_json, local_media_path,
                       status, is_outgoing, created_at_ms,
                       is_edited, edited_at_ms, is_deleted, reactions_json,
                       reply_to_json, is_forwarded, is_pinned, is_starred,
                       delivered_at_ms, read_at_ms
                FROM messages
                WHERE conversation_id = ? AND is_outgoing = 1 AND status IN ('pending', 'failed')
                ORDER BY created_at_ms ASC
                LIMIT 20
                """.trimIndent(),
                arrayOf(convId),
            ).use { c ->
                buildList { while (c.moveToNext()) add(c.toChatMessage()) }
            }
        }

    private fun encodeReactions(reactions: Map<String, List<String>>): String {
        if (reactions.isEmpty()) return "{}"
        return runCatching {
            PiccioJson.encodeToString(
                MapSerializer(String.serializer(), ListSerializer(String.serializer())),
                reactions,
            )
        }.getOrDefault("{}")
    }

    private fun decodeReactions(raw: String?): Map<String, List<String>> {
        if (raw.isNullOrBlank() || raw == "{}") return emptyMap()
        return runCatching {
            PiccioJson.decodeFromString(
                MapSerializer(String.serializer(), ListSerializer(String.serializer())),
                raw,
            )
        }.getOrDefault(emptyMap())
    }

    // -------------------------------------------------------------------------
    // Call Logs
    // -------------------------------------------------------------------------

    suspend fun saveCallLog(entry: CallLogEntry) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("id", entry.id)
            put("conversation_id", entry.conversationId)
            put("is_group", if (entry.isGroup) 1 else 0)
            put("peer_user_id", entry.peerUserId)
            put("group_id", entry.groupId)
            put("title", entry.title)
            put("call_type", entry.callType.wireName)
            put("outcome", entry.outcome.wireName)
            put("duration_seconds", entry.durationSeconds)
            put("created_at_ms", entry.createdAtMs)
        }
        ensureDb().insertWithOnConflict("call_logs", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    fun observeCallLogs(limit: Int = 100): Flow<List<CallLogEntry>> = observe {
        ensureDb().rawQuery(
            """
            SELECT id, conversation_id, is_group, peer_user_id, group_id, title,
                   call_type, outcome, duration_seconds, created_at_ms
            FROM call_logs
            ORDER BY created_at_ms DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(limit.toString()),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        CallLogEntry(
                            id = c.getString(0),
                            conversationId = c.getString(1),
                            isGroup = c.getInt(2) == 1,
                            peerUserId = c.getStringOrNull(3),
                            groupId = c.getStringOrNull(4),
                            title = c.getString(5),
                            callType = CallType.fromString(c.getString(6)),
                            outcome = CallOutcome.fromString(c.getString(7)),
                            durationSeconds = c.getInt(8),
                            createdAtMs = c.getLong(9),
                        ),
                    )
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Peer Devices & Group SKDM Tracking
    // -------------------------------------------------------------------------

    suspend fun savePeerDevices(userId: String, devices: List<Pair<String, Int>>) =
        withContext(Dispatchers.IO) {
            val db = ensureDb()
            val now = System.currentTimeMillis()
            val activeAddresses = devices.map { (devId, _) -> "$userId::$devId:1" }.toSet()
            db.beginTransaction()
            try {
                db.delete("peer_devices", "user_id = ?", arrayOf(userId))
                for ((devId, regId) in devices) {
                    val cv = ContentValues().apply {
                        put("user_id", userId)
                        put("device_id", devId)
                        put("registration_id", regId)
                        put("updated_at_ms", now)
                    }
                    db.insert("peer_devices", null, cv)
                }
                // Prune identity keys belonging to revoked/deleted devices of this peer
                if (activeAddresses.isNotEmpty()) {
                    val existingAddrs = db.rawQuery(
                        "SELECT address FROM signal_identities WHERE address LIKE ?",
                        arrayOf("$userId::%"),
                    ).use { c ->
                        buildList { while (c.moveToNext()) add(c.getString(0)) }
                    }
                    for (addr in existingAddrs) {
                        if (addr !in activeAddresses) {
                            db.delete("signal_identities", "address = ?", arrayOf(addr))
                        }
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }

    suspend fun upsertPeerDevice(userId: String, deviceId: String) = withContext(Dispatchers.IO) {
        if (userId.isBlank() || deviceId.isBlank()) return@withContext
        val cv = ContentValues().apply {
            put("user_id", userId)
            put("device_id", deviceId)
            put("registration_id", 0)
            put("updated_at_ms", System.currentTimeMillis())
        }
        ensureDb().insertWithOnConflict("peer_devices", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
    }

    suspend fun getPeerDeviceIds(userId: String): List<String> = withContext(Dispatchers.IO) {
        ensureDb().rawQuery(
            "SELECT device_id FROM peer_devices WHERE user_id = ?",
            arrayOf(userId),
        ).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }
    }

    suspend fun hasSentSkdm(groupId: String, recipientUserId: String, recipientDeviceId: String): Boolean =
        withContext(Dispatchers.IO) {
            ensureDb().rawQuery(
                "SELECT 1 FROM group_skdm_sent WHERE group_id = ? AND recipient_user_id = ? AND recipient_device_id = ? LIMIT 1",
                arrayOf(groupId, recipientUserId, recipientDeviceId),
            ).use { it.moveToFirst() }
        }

    suspend fun markSkdmSent(groupId: String, recipientUserId: String, recipientDeviceId: String) =
        withContext(Dispatchers.IO) {
            val cv = ContentValues().apply {
                put("group_id", groupId)
                put("recipient_user_id", recipientUserId)
                put("recipient_device_id", recipientDeviceId)
                put("sent_at_ms", System.currentTimeMillis())
            }
            ensureDb().insertWithOnConflict(
                "group_skdm_sent",
                null,
                cv,
                SQLiteDatabase.CONFLICT_REPLACE,
            )
        }

    suspend fun clearGroupSkdmSent(groupId: String) = withContext(Dispatchers.IO) {
        ensureDb().delete("group_skdm_sent", "group_id = ?", arrayOf(groupId))
    }

    // -------------------------------------------------------------------------
    // Direct Synchronous Signal Store Accessors (used inside SignalEngine Mutex)
    // -------------------------------------------------------------------------

    fun rawDb(): SQLiteDatabase = ensureDb()

    private fun Cursor.getStringOrNull(index: Int): String? =
        if (isNull(index)) null else getString(index)

    private fun Cursor.toChatMessage(): ChatMessage {
        val mediaJson = getStringOrNull(9)
        val localPath = getStringOrNull(10)
        val parsedMedia = mediaJson?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching {
                PiccioJson.decodeFromString(MediaAttachment.serializer(), raw)
                    .let { if (localPath != null) it.copy(localPath = localPath) else it }
            }.getOrNull()
        }
        val parsedReply = if (columnCount > 18) {
            getStringOrNull(18)?.takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { PiccioJson.decodeFromString(ReplyReference.serializer(), raw) }.getOrNull()
            }
        } else {
            null
        }
        return ChatMessage(
            id = getString(0),
            clientMsgId = getString(1),
            conversationId = getString(2),
            senderUserId = getString(3),
            senderDeviceId = getStringOrNull(4),
            recipientUserId = getStringOrNull(5),
            groupId = getStringOrNull(6),
            kind = MessageKind.fromString(getString(7)),
            text = getString(8),
            media = parsedMedia,
            status = MessageStatus.fromString(getString(11)),
            isOutgoing = getInt(12) == 1,
            createdAtMs = getLong(13),
            isEdited = if (columnCount > 14) getInt(14) == 1 else false,
            editedAtMs = if (columnCount > 15 && !isNull(15)) getLong(15) else null,
            isDeleted = if (columnCount > 16) getInt(16) == 1 else false,
            reactions = if (columnCount > 17) decodeReactions(getStringOrNull(17)) else emptyMap(),
            replyTo = parsedReply,
            isForwarded = if (columnCount > 19) getInt(19) == 1 else false,
            isPinned = if (columnCount > 20) getInt(20) == 1 else false,
            isStarred = if (columnCount > 21) getInt(21) == 1 else false,
            deliveredAtMs = if (columnCount > 22 && !isNull(22)) getLong(22) else null,
            readAtMs = if (columnCount > 23 && !isNull(23)) getLong(23) else null,
        )
    }

    private class SqlCipherHelper(
        context: Context,
        passphrase: ByteArray,
    ) : SQLiteOpenHelper(
        context,
        DB_NAME,
        passphrase,
        null,
        DB_VERSION,
        0,
        null,
        null,
        false,
    ) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE contacts (
                    user_id TEXT PRIMARY KEY,
                    username TEXT NOT NULL,
                    display_name TEXT NOT NULL,
                    avatar_url TEXT,
                    is_online INTEGER NOT NULL DEFAULT 0,
                    last_seen_at TEXT,
                    updated_at_ms INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE groups (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    description TEXT,
                    avatar_url TEXT,
                    created_by TEXT NOT NULL,
                    sframe_key_b64 TEXT,
                    created_at TEXT NOT NULL,
                    updated_at TEXT NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE group_members (
                    group_id TEXT NOT NULL,
                    user_id TEXT NOT NULL,
                    username TEXT NOT NULL,
                    display_name TEXT NOT NULL,
                    role TEXT NOT NULL,
                    joined_at TEXT NOT NULL,
                    poker_chips INTEGER NOT NULL DEFAULT 20000,
                    PRIMARY KEY (group_id, user_id)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE conversations (
                    id TEXT PRIMARY KEY,
                    is_group INTEGER NOT NULL DEFAULT 0,
                    peer_user_id TEXT,
                    group_id TEXT,
                    title TEXT NOT NULL,
                    avatar_url TEXT,
                    last_message_preview TEXT NOT NULL DEFAULT '',
                    last_message_at_ms INTEGER,
                    last_message_status TEXT,
                    last_message_outgoing INTEGER NOT NULL DEFAULT 0,
                    unread_count INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE messages (
                    id TEXT PRIMARY KEY,
                    client_msg_id TEXT NOT NULL,
                    conversation_id TEXT NOT NULL,
                    sender_user_id TEXT NOT NULL,
                    sender_device_id TEXT,
                    recipient_user_id TEXT,
                    group_id TEXT,
                    kind TEXT NOT NULL,
                    text TEXT NOT NULL DEFAULT '',
                    media_json TEXT,
                    local_media_path TEXT,
                    status TEXT NOT NULL,
                    is_outgoing INTEGER NOT NULL DEFAULT 0,
                    created_at_ms INTEGER NOT NULL,
                    is_edited INTEGER NOT NULL DEFAULT 0,
                    edited_at_ms INTEGER,
                    is_deleted INTEGER NOT NULL DEFAULT 0,
                    reactions_json TEXT NOT NULL DEFAULT '{}',
                    reply_to_json TEXT,
                    is_forwarded INTEGER NOT NULL DEFAULT 0,
                    is_pinned INTEGER NOT NULL DEFAULT 0,
                    is_starred INTEGER NOT NULL DEFAULT 0,
                    delivered_at_ms INTEGER,
                    read_at_ms INTEGER
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS pinned_messages (
                    conversation_id TEXT PRIMARY KEY,
                    message_id TEXT NOT NULL,
                    preview TEXT NOT NULL,
                    pinned_by_user_id TEXT,
                    pinned_at_ms INTEGER NOT NULL,
                    expires_at_iso TEXT
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX idx_messages_conv_ts ON messages (conversation_id, created_at_ms)")
            db.execSQL("CREATE INDEX idx_messages_client_id ON messages (client_msg_id)")

            db.execSQL(
                """
                CREATE TABLE call_logs (
                    id TEXT PRIMARY KEY,
                    conversation_id TEXT NOT NULL,
                    is_group INTEGER NOT NULL DEFAULT 0,
                    peer_user_id TEXT,
                    group_id TEXT,
                    title TEXT NOT NULL,
                    call_type TEXT NOT NULL,
                    outcome TEXT NOT NULL,
                    duration_seconds INTEGER NOT NULL DEFAULT 0,
                    created_at_ms INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX idx_call_logs_ts ON call_logs (created_at_ms DESC)")

            db.execSQL(
                """
                CREATE TABLE peer_devices (
                    user_id TEXT NOT NULL,
                    device_id TEXT NOT NULL,
                    registration_id INTEGER NOT NULL DEFAULT 0,
                    updated_at_ms INTEGER NOT NULL,
                    PRIMARY KEY (user_id, device_id)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE group_skdm_sent (
                    group_id TEXT NOT NULL,
                    recipient_user_id TEXT NOT NULL,
                    recipient_device_id TEXT NOT NULL,
                    sent_at_ms INTEGER NOT NULL,
                    PRIMARY KEY (group_id, recipient_user_id, recipient_device_id)
                )
                """.trimIndent(),
            )

            // Native libsignal-android encrypted persistent stores
            db.execSQL(
                """
                CREATE TABLE signal_local_identity (
                    id INTEGER PRIMARY KEY CHECK (id = 1),
                    registration_id INTEGER NOT NULL,
                    identity_key_pair BLOB NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE signal_identities (
                    address TEXT PRIMARY KEY,
                    identity_key BLOB NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE signal_prekeys (
                    key_id INTEGER PRIMARY KEY,
                    record BLOB NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE signal_signed_prekeys (
                    key_id INTEGER PRIMARY KEY,
                    record BLOB NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE signal_kyber_prekeys (
                    key_id INTEGER PRIMARY KEY,
                    record BLOB NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE signal_sessions (
                    name TEXT NOT NULL,
                    device_id INTEGER NOT NULL,
                    record BLOB NOT NULL,
                    PRIMARY KEY (name, device_id)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE signal_sender_keys (
                    distribution_id TEXT NOT NULL,
                    sender_name TEXT NOT NULL,
                    sender_device_id INTEGER NOT NULL,
                    record BLOB NOT NULL,
                    PRIMARY KEY (distribution_id, sender_name, sender_device_id)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS message_server_ids (
                    server_msg_id TEXT PRIMARY KEY,
                    local_msg_id TEXT NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS outbound_queue (
                    client_msg_id TEXT PRIMARY KEY,
                    frames_json TEXT NOT NULL,
                    created_at_ms INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS processed_deliveries (
                    server_msg_id TEXT PRIMARY KEY,
                    processed_at_ms INTEGER NOT NULL
                )
                """.trimIndent(),
            )
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion < 2) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS message_server_ids (
                        server_msg_id TEXT PRIMARY KEY,
                        local_msg_id TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
            }
            if (oldVersion < 3) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS outbound_queue (
                        client_msg_id TEXT PRIMARY KEY,
                        frames_json TEXT NOT NULL,
                        created_at_ms INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS processed_deliveries (
                        server_msg_id TEXT PRIMARY KEY,
                        processed_at_ms INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
            }
            if (oldVersion < 4) {
                runCatching { db.execSQL("ALTER TABLE messages ADD COLUMN is_edited INTEGER NOT NULL DEFAULT 0") }
                runCatching { db.execSQL("ALTER TABLE messages ADD COLUMN edited_at_ms INTEGER") }
                runCatching { db.execSQL("ALTER TABLE messages ADD COLUMN is_deleted INTEGER NOT NULL DEFAULT 0") }
                runCatching { db.execSQL("ALTER TABLE messages ADD COLUMN reactions_json TEXT NOT NULL DEFAULT '{}'") }
            }
            if (oldVersion < 5) {
                runCatching { db.execSQL("ALTER TABLE messages ADD COLUMN reply_to_json TEXT") }
                runCatching { db.execSQL("ALTER TABLE messages ADD COLUMN is_forwarded INTEGER NOT NULL DEFAULT 0") }
                runCatching { db.execSQL("ALTER TABLE messages ADD COLUMN is_pinned INTEGER NOT NULL DEFAULT 0") }
                runCatching { db.execSQL("ALTER TABLE messages ADD COLUMN is_starred INTEGER NOT NULL DEFAULT 0") }
                runCatching { db.execSQL("ALTER TABLE group_members ADD COLUMN poker_chips INTEGER NOT NULL DEFAULT 20000") }
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pinned_messages (
                        conversation_id TEXT PRIMARY KEY,
                        message_id TEXT NOT NULL,
                        preview TEXT NOT NULL,
                        pinned_by_user_id TEXT,
                        pinned_at_ms INTEGER NOT NULL,
                        expires_at_iso TEXT
                    )
                    """.trimIndent(),
                )
            }
            if (oldVersion < 6) {
                runCatching { db.execSQL("ALTER TABLE messages ADD COLUMN delivered_at_ms INTEGER") }
                runCatching { db.execSQL("ALTER TABLE messages ADD COLUMN read_at_ms INTEGER") }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Signal Delivery Deduplication & Encrypted Outbound Queue
    // -------------------------------------------------------------------------

    suspend fun hasProcessedDelivery(serverMsgId: String): Boolean = withContext(Dispatchers.IO) {
        val db = ensureDb()
        val inProcessed = db.rawQuery(
            "SELECT 1 FROM processed_deliveries WHERE server_msg_id = ? LIMIT 1",
            arrayOf(serverMsgId),
        ).use { it.moveToFirst() }
        if (inProcessed) return@withContext true
        db.rawQuery(
            "SELECT 1 FROM messages WHERE id = ? LIMIT 1",
            arrayOf(serverMsgId),
        ).use { it.moveToFirst() }
    }

    suspend fun markDeliveryProcessed(serverMsgId: String) = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("server_msg_id", serverMsgId)
            put("processed_at_ms", System.currentTimeMillis())
        }
        ensureDb().insertWithOnConflict(
            "processed_deliveries",
            null,
            cv,
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    suspend fun saveOutboundQueue(clientMsgId: String, frames: List<String>) =
        withContext(Dispatchers.IO) {
            val encoded = PiccioJson.encodeToString(
                ListSerializer(String.serializer()),
                frames,
            )
            val cv = ContentValues().apply {
                put("client_msg_id", clientMsgId)
                put("frames_json", encoded)
                put("created_at_ms", System.currentTimeMillis())
            }
            ensureDb().insertWithOnConflict(
                "outbound_queue",
                null,
                cv,
                SQLiteDatabase.CONFLICT_REPLACE,
            )
        }

    suspend fun getOutboundQueue(clientMsgId: String): List<String>? = withContext(Dispatchers.IO) {
        ensureDb().rawQuery(
            "SELECT frames_json FROM outbound_queue WHERE client_msg_id = ? LIMIT 1",
            arrayOf(clientMsgId),
        ).use { c ->
            if (!c.moveToFirst()) null
            else runCatching {
                PiccioJson.decodeFromString(
                    ListSerializer(String.serializer()),
                    c.getString(0),
                )
            }.getOrNull()
        }
    }

    suspend fun getAllOutboundQueue(): List<Pair<String, List<String>>> = withContext(Dispatchers.IO) {
        ensureDb().rawQuery(
            "SELECT client_msg_id, frames_json FROM outbound_queue ORDER BY created_at_ms ASC",
            emptyArray(),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val id = c.getString(0)
                    val frames = runCatching {
                        PiccioJson.decodeFromString(
                            ListSerializer(String.serializer()),
                            c.getString(1),
                        )
                    }.getOrNull()
                    if (!frames.isNullOrEmpty()) add(id to frames)
                }
            }
        }
    }

    suspend fun removeOutboundQueue(clientMsgId: String) = withContext(Dispatchers.IO) {
        ensureDb().delete("outbound_queue", "client_msg_id = ?", arrayOf(clientMsgId))
    }

    companion object {
        private const val DB_NAME = "piccio_native_encrypted.db"
        private const val DB_VERSION = 6
    }
}
