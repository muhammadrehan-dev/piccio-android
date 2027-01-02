package com.piccio.app.data.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

val PiccioJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

@Immutable
@Serializable
data class PublicUser(
    val id: String = "",
    val username: String = "",
    @SerialName("display_name") val displayName: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null,
) {
    val bestName: String get() = displayName.ifBlank { username }
}

@Serializable
data class AuthResponse(
    val user: PublicUser,
    @SerialName("device_id") val deviceId: String,
    @SerialName("access_token") val accessToken: String,
    @SerialName("refresh_token") val refreshToken: String,
    @SerialName("expires_in") val expiresIn: Int = 900,
)

@Immutable
@Serializable
data class LinkedDevice(
    val id: String,
    @SerialName("device_name") val deviceName: String = "Android Device",
    val platform: String = "android",
    @SerialName("last_seen_at") val lastSeenAt: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("is_current") val isCurrent: Boolean = false,
)

@Immutable
@Serializable
data class UserPresence(
    @SerialName("user_id") val userId: String,
    @SerialName("is_online") val isOnline: Boolean = false,
    @SerialName("last_seen_at") val lastSeenAt: String? = null,
)

@Immutable
@Serializable
data class GroupInfo(
    val id: String,
    val name: String = "Group",
    val description: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("edit_info_policy") val editInfoPolicy: String = "admins",
    @SerialName("send_message_policy") val sendMessagePolicy: String = "all",
    @SerialName("add_member_policy") val addMemberPolicy: String = "admins",
    @SerialName("created_by") val createdBy: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
)

@Immutable
@Serializable
data class GroupMember(
    @SerialName("user_id") val userId: String,
    val username: String = "",
    @SerialName("display_name") val displayName: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val role: String = "member",
    @SerialName("joined_at") val joinedAt: String = "",
    @SerialName("poker_chips") val pokerChips: Long = 20_000L,
) {
    val isAdmin: Boolean get() = role.equals("admin", ignoreCase = true)
    val bestName: String get() = displayName.ifBlank { username }
}

@Serializable
data class TotpStatusResponse(
    @SerialName("totp_enabled") val totpEnabled: Boolean = false,
)

@Serializable
data class TotpSetupResponse(
    val secret: String = "",
    @SerialName("otpauth_uri") val otpauthUri: String = "",
)

@Serializable
data class TotpVerifyResponse(
    @SerialName("recovery_codes") val recoveryCodes: List<String> = emptyList(),
)

@Immutable
@Serializable
data class ReplyReference(
    @SerialName("message_id") val messageId: String,
    @SerialName("sender_user_id") val senderUserId: String,
    val preview: String,
)

@Immutable
data class PinnedMessageInfo(
    val conversationId: String,
    val messageId: String,
    val preview: String,
    val pinnedByUserId: String? = null,
    val pinnedAtMs: Long = 0L,
    val expiresAtIso: String? = null,
)

@Immutable
@Serializable
data class GroupDetail(
    val group: GroupInfo,
    val members: List<GroupMember> = emptyList(),
)

@Immutable
@Serializable
data class GroupMessageReceiptMember(
    @SerialName("user_id") val userId: String = "",
    val username: String = "",
    @SerialName("display_name") val displayName: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("delivered_at") val deliveredAt: String? = null,
    @SerialName("read_at") val readAt: String? = null,
) {
    val bestName: String get() = displayName.ifBlank { username.ifBlank { "Member" } }
}

@Immutable
@Serializable
data class GroupMessageInfo(
    @SerialName("message_id") val messageId: String = "",
    @SerialName("group_id") val groupId: String = "",
    @SerialName("read_by") val readBy: List<GroupMessageReceiptMember> = emptyList(),
    @SerialName("delivered_to") val deliveredTo: List<GroupMessageReceiptMember> = emptyList(),
    val pending: List<GroupMessageReceiptMember> = emptyList(),
)

enum class MessageStatus(val rank: Int) {
    FAILED(-1),
    PENDING(0),
    SENT(1),
    DELIVERED(2),
    READ(3);

    val wireName: String get() = name.lowercase()

    companion object {
        fun fromString(raw: String?): MessageStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SENT
    }
}

enum class MessageKind {
    TEXT,
    IMAGE,
    AUDIO,
    FILE,
    CALL,
    SYSTEM;

    val wireName: String get() = name.lowercase()

    companion object {
        fun fromString(raw: String?): MessageKind =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TEXT
    }
}

@Immutable
@Serializable
data class MediaAttachment(
    @SerialName("media_id") val mediaId: String,
    @SerialName("aes_key") val aesKeyBase64: String,
    @SerialName("iv") val ivBase64: String,
    @SerialName("mime_type") val mimeType: String = "application/octet-stream",
    @SerialName("file_name") val fileName: String = "attachment",
    @SerialName("size_bytes") val sizeBytes: Long? = null,
    @SerialName("duration_ms") val durationMs: Long? = null,
    @SerialName("local_path") val localPath: String? = null,
)

@Immutable
data class ChatMessage(
    val id: String,
    val clientMsgId: String,
    val conversationId: String,
    val senderUserId: String,
    val senderDeviceId: String? = null,
    val recipientUserId: String? = null,
    val groupId: String? = null,
    val kind: MessageKind,
    val text: String,
    val media: MediaAttachment? = null,
    val status: MessageStatus,
    val isOutgoing: Boolean,
    val createdAtMs: Long,
    val isEdited: Boolean = false,
    val editedAtMs: Long? = null,
    val isDeleted: Boolean = false,
    val reactions: Map<String, List<String>> = emptyMap(),
    val replyTo: ReplyReference? = null,
    val isForwarded: Boolean = false,
    val isPinned: Boolean = false,
    val isStarred: Boolean = false,
    val deliveredAtMs: Long? = null,
    val readAtMs: Long? = null,
) {
    val previewText: String
        get() = when {
            isDeleted -> "This message was deleted"
            kind == MessageKind.IMAGE -> if (text.isNotBlank()) "Photo: $text" else "Photo"
            kind == MessageKind.AUDIO -> "Voice message"
            kind == MessageKind.FILE -> "File: ${media?.fileName ?: "Attachment"}"
            kind == MessageKind.CALL -> formatCallPreview(text)
            else -> text
        }

    companion object {
        fun dmConversationId(peerUserId: String): String = "dm:$peerUserId"
        fun groupConversationId(groupId: String): String = "group:$groupId"

        fun formatCallPreview(rawText: String): String {
            return runCatching {
                val obj = PiccioJson.parseToJsonElement(rawText) as? JsonObject
                    ?: return rawText.ifBlank { "Voice call" }
                val outcome = obj["outcome"]?.jsonPrimitive?.content ?: "outgoing"
                val callType = obj["call_type"]?.jsonPrimitive?.content ?: "audio"
                val dur = obj["duration_seconds"]?.jsonPrimitive?.intOrNull ?: 0
                val kind = if (callType == "video") "video" else "voice"
                val label = when (outcome) {
                    "missed" -> "Missed $kind call"
                    "rejected" -> "Rejected $kind call"
                    "incoming" -> "Incoming $kind call"
                    else -> "Outgoing $kind call"
                }
                if (dur > 0) "$label • ${formatDuration(dur)}" else label
            }.getOrElse { rawText.ifBlank { "Voice call" } }
        }

        fun formatDuration(seconds: Int): String {
            val h = seconds / 3600
            val m = (seconds % 3600) / 60
            val s = seconds % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
        }
    }
}

@Immutable
data class ConversationSummary(
    val conversationId: String,
    val isGroup: Boolean,
    val peerUserId: String?,
    val groupId: String?,
    val title: String,
    val avatarUrl: String?,
    val lastMessagePreview: String,
    val lastMessageAtMs: Long?,
    val lastMessageStatus: MessageStatus?,
    val lastMessageOutgoing: Boolean,
    val unreadCount: Int,
)

enum class CallType {
    AUDIO,
    VIDEO;

    val wireName: String get() = name.lowercase()

    companion object {
        fun fromString(raw: String?): CallType =
            if (raw.equals("video", ignoreCase = true)) VIDEO else AUDIO
    }
}

enum class CallMode { P2P, GROUP }

enum class CallPhase {
    IDLE,
    OUTGOING_RINGING,
    INCOMING_RINGING,
    CONNECTING,
    CONNECTED,
    ENDED,
}

enum class CallOutcome {
    OUTGOING,
    INCOMING,
    MISSED,
    REJECTED;

    val wireName: String get() = name.lowercase()

    companion object {
        fun fromString(raw: String?): CallOutcome =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OUTGOING
    }
}

@Immutable
data class CallLogEntry(
    val id: String,
    val conversationId: String,
    val isGroup: Boolean,
    val peerUserId: String?,
    val groupId: String?,
    val title: String,
    val callType: CallType,
    val outcome: CallOutcome,
    val durationSeconds: Int,
    val createdAtMs: Long,
) {
    val formattedDuration: String
        get() = if (durationSeconds > 0) ChatMessage.formatDuration(durationSeconds) else ""
}

@Serializable
data class IceServerConfig(
    val urls: List<String> = emptyList(),
    val username: String? = null,
    val credential: String? = null,
)

@Serializable
data class GroupCallToken(
    @SerialName("livekit_url") val livekitUrl: String = "",
    @SerialName("room_name") val roomName: String = "",
    val token: String = "",
)

@Immutable
data class ActiveCallState(
    val callId: String? = null,
    val mode: CallMode = CallMode.P2P,
    val callType: CallType = CallType.AUDIO,
    val phase: CallPhase = CallPhase.IDLE,
    val peerUserId: String? = null,
    val peerName: String? = null,
    val groupId: String? = null,
    val groupName: String? = null,
    val isMuted: Boolean = false,
    val isPeerMuted: Boolean = false,
    val isOnHold: Boolean = false,
    val isPeerOnHold: Boolean = false,
    val outgoingVideoRequestPending: Boolean = false,
    val incomingVideoRequest: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isVideoEnabled: Boolean = false,
    val isFrontCamera: Boolean = true,
    val isScreenSharing: Boolean = false,
    val isPeerScreenSharing: Boolean = false,
    val e2eeEnabled: Boolean = true,
    val startedAtMs: Long? = null,
    val pendingOfferSdp: String? = null,
    val statusMessage: String? = null,
) {
    val isActive: Boolean get() = phase != CallPhase.IDLE && phase != CallPhase.ENDED
    val displayTitle: String
        get() = if (mode == CallMode.GROUP) (groupName ?: "Group Call") else (peerName ?: "Call")
}

@Serializable
data class SignedPreKeyDto(
    @SerialName("key_id") val keyId: Int,
    @SerialName("public_key") val publicKey: String,
    val signature: String,
)

@Serializable
data class OneTimePreKeyDto(
    @SerialName("key_id") val keyId: Int,
    @SerialName("public_key") val publicKey: String,
)

@Serializable
data class RemoteDevicePreKeyBundle(
    @SerialName("device_id") val deviceId: String,
    @SerialName("registration_id") val registrationId: Int,
    @SerialName("identity_key") val identityKey: String,
    @SerialName("signed_prekey") val signedPreKey: SignedPreKeyDto,
    @SerialName("one_time_prekey") val oneTimePreKey: OneTimePreKeyDto? = null,
)

@Serializable
data class UserKeyBundlesResponse(
    @SerialName("user_id") val userId: String,
    val devices: List<RemoteDevicePreKeyBundle> = emptyList(),
)
