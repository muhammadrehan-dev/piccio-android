package com.piccio.app.data.repository

import com.piccio.app.core.network.ApiClient
import com.piccio.app.core.network.PiccioApiException
import com.piccio.app.core.network.WebSocketClient
import com.piccio.app.core.storage.PiccioDatabase
import com.piccio.app.data.model.ChatMessage
import com.piccio.app.data.model.GroupDetail
import com.piccio.app.data.model.GroupInfo
import com.piccio.app.data.model.GroupMessageInfo
import com.piccio.app.data.model.PiccioJson
import com.piccio.app.data.model.PublicUser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType

@Serializable
private data class CreateGroupRequest(
    val name: String,
    val description: String? = null,
    @SerialName("member_ids") val memberIds: List<String>,
)

@Serializable
private data class AddMemberRequest(
    @SerialName("user_id") val userId: String,
)

class GroupRepository(
    private val apiClient: ApiClient,
    private val wsClient: WebSocketClient,
    private val db: PiccioDatabase,
    private val chatEngine: ChatEngine,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var wsJob: Job? = null

    private val _groupUpdated = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val groupUpdated: SharedFlow<String> = _groupUpdated.asSharedFlow()

    fun startListening() {
        if (wsJob?.isActive == true) return
        wsJob = scope.launch {
            wsClient.frames.collect { frame ->
                val type = frame["type"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: return@collect
                if (type == "group.updated") {
                    val gId = frame["group_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: return@collect
                    val convId = ChatMessage.groupConversationId(gId)
                    val previousMemberIds = runCatching { db.getGroupMembers(gId).map { it.userId }.toSet() }
                        .getOrDefault(emptySet())
                    runCatching { fetchGroupDetail(gId) }
                        .onSuccess { detail ->
                            val myId = chatEngine.currentUserId
                            val newMemberIds = detail.members.map { it.userId }.toSet()
                            if (!myId.isNullOrBlank() && myId !in newMemberIds) {
                                chatEngine.setRestriction(convId, ChatRestriction.NOT_GROUP_MEMBER)
                            } else if (previousMemberIds.isNotEmpty() && previousMemberIds.any { it !in newMemberIds }) {
                                // A member left or was removed -> rotate ALL group sender keys + SFrame group call key
                                runCatching { chatEngine.rotateAndDistributeGroupKeys(gId) }
                            }
                        }
                        .onFailure { err ->
                            val apiErr = err as? PiccioApiException
                            if (apiErr?.statusCode == 403 ||
                                apiErr?.code == "forbidden" ||
                                apiErr?.code == "not_group_member"
                            ) {
                                chatEngine.setRestriction(convId, ChatRestriction.NOT_GROUP_MEMBER)
                            }
                        }
                    _groupUpdated.tryEmit(gId)
                }
            }
        }
    }

    fun stopListening() {
        wsJob?.cancel()
        wsJob = null
    }

    suspend fun createGroup(
        name: String,
        description: String?,
        memberIds: List<String>,
    ): GroupDetail {
        val body = PiccioJson.encodeToString(
            CreateGroupRequest.serializer(),
            CreateGroupRequest(
                name = name.trim(),
                description = description?.trim()?.takeIf { it.isNotEmpty() },
                memberIds = memberIds,
            ),
        )
        val raw = apiClient.postJson("/groups", body)
        val detail = PiccioJson.decodeFromString(GroupDetail.serializer(), raw)
        persistDetail(detail)
        chatEngine.distributeGroupSenderKey(groupId = detail.group.id, forceAll = true)
        return detail
    }

    suspend fun syncGroups(): List<GroupInfo> {
        val raw = apiClient.getString("/groups")
        val elem = PiccioJson.parseToJsonElement(raw)
        val arr = when (elem) {
            is JsonArray -> elem
            is JsonObject -> elem["groups"]?.jsonArray ?: JsonArray(emptyList())
            else -> JsonArray(emptyList())
        }
        val groups = PiccioJson.decodeFromJsonElement(ListSerializer(GroupInfo.serializer()), arr)
            .map { it.copy(avatarUrl = normalizeAvatarUrl(it.avatarUrl)) }
        for (g in groups) {
            db.upsertGroup(g)
        }
        return groups
    }

    suspend fun fetchGroupDetail(groupId: String): GroupDetail {
        val raw = apiClient.getString("/groups/$groupId")
        val detail = PiccioJson.decodeFromString(GroupDetail.serializer(), raw)
        persistDetail(detail)
        return detail
    }

    suspend fun updateGroup(
        groupId: String,
        name: String? = null,
        description: String? = null,
        editInfoPolicy: String? = null,
        sendMessagePolicy: String? = null,
        addMemberPolicy: String? = null,
    ): GroupInfo {
        val body = buildJsonObject {
            if (name != null) put("name", name.trim())
            if (description != null) put("description", description.trim())
            if (editInfoPolicy != null) put("edit_info_policy", editInfoPolicy)
            if (sendMessagePolicy != null) put("send_message_policy", sendMessagePolicy)
            if (addMemberPolicy != null) put("add_member_policy", addMemberPolicy)
        }.toString()
        val raw = apiClient.putJson("/groups/$groupId", body)
        val info = parseGroupInfoResponse(raw)
        db.upsertGroup(info)
        _groupUpdated.tryEmit(groupId)
        return info
    }

    suspend fun uploadGroupAvatar(groupId: String, jpegBytes: ByteArray): GroupInfo {
        val raw = apiClient.postBinary(
            path = "/groups/$groupId/avatar",
            bytes = jpegBytes,
            mediaType = "image/jpeg".toMediaType(),
        )
        val info = parseGroupInfoResponse(raw)
        db.upsertGroup(info)
        _groupUpdated.tryEmit(groupId)
        return info
    }

    suspend fun deleteGroupAvatar(groupId: String): GroupInfo {
        val raw = apiClient.delete("/groups/$groupId/avatar")
        val info = parseGroupInfoResponse(raw)
        db.upsertGroup(info)
        _groupUpdated.tryEmit(groupId)
        return info
    }

    suspend fun updateMemberRole(groupId: String, userId: String, role: String) {
        val body = buildJsonObject { put("role", role) }.toString()
        apiClient.putJson("/groups/$groupId/members/$userId/role", body)
        fetchGroupDetail(groupId)
        _groupUpdated.tryEmit(groupId)
    }

    suspend fun addMember(groupId: String, userId: String) {
        val body = PiccioJson.encodeToString(
            AddMemberRequest.serializer(),
            AddMemberRequest(userId),
        )
        apiClient.postJson("/groups/$groupId/members", body)
        fetchGroupDetail(groupId)
        chatEngine.distributeGroupSenderKey(
            groupId = groupId,
            onlyMemberIds = listOf(userId),
            forceAll = true,
        )
        _groupUpdated.tryEmit(groupId)
    }

    suspend fun removeMember(groupId: String, userId: String) {
        apiClient.delete("/groups/$groupId/members/$userId")
        if (userId == chatEngine.currentUserId) {
            chatEngine.setRestriction(
                ChatMessage.groupConversationId(groupId),
                ChatRestriction.NOT_GROUP_MEMBER,
            )
        } else {
            runCatching {
                fetchGroupDetail(groupId)
                chatEngine.rotateAndDistributeGroupKeys(groupId)
            }
        }
        _groupUpdated.tryEmit(groupId)
    }

    suspend fun fetchGroupMessageInfo(groupId: String, localMessageId: String): GroupMessageInfo {
        val serverIds = db.getServerMessageIds(localMessageId)
        val candidates = (serverIds + localMessageId).distinct().filter { it.isNotBlank() }
        var lastErr: Exception? = null
        for (msgId in candidates) {
            try {
                val raw = apiClient.getString("/groups/$groupId/messages/$msgId/info")
                val info = PiccioJson.decodeFromString(GroupMessageInfo.serializer(), raw)
                // Reconcile local bubble tick with authoritative server receipt counts
                val totalRecipients = info.readBy.size + info.deliveredTo.size + info.pending.size
                if (totalRecipients > 0) {
                    val authoritativeStatus = when {
                        info.pending.isEmpty() && info.deliveredTo.isEmpty() && info.readBy.isNotEmpty() ->
                            com.piccio.app.data.model.MessageStatus.READ
                        info.pending.isEmpty() ->
                            com.piccio.app.data.model.MessageStatus.DELIVERED
                        else ->
                            com.piccio.app.data.model.MessageStatus.SENT
                    }
                    runCatching { db.setAuthoritativeMessageStatus(localMessageId, authoritativeStatus) }
                }
                return info
            } catch (e: Exception) {
                lastErr = e
            }
        }
        throw lastErr ?: IllegalStateException("Message receipt info unavailable")
    }

    private suspend fun persistDetail(detail: GroupDetail) {
        val normalizedGroup = detail.group.copy(avatarUrl = normalizeAvatarUrl(detail.group.avatarUrl))
        val normalizedMembers = detail.members.map { it.copy(avatarUrl = normalizeAvatarUrl(it.avatarUrl)) }
        db.upsertGroup(normalizedGroup, normalizedMembers)
        for (m in normalizedMembers) {
            if (!m.avatarUrl.isNullOrBlank() || m.username.isNotBlank()) {
                runCatching {
                    db.upsertContact(
                        PublicUser(
                            id = m.userId,
                            username = m.username,
                            displayName = m.displayName.ifBlank { m.username },
                            avatarUrl = m.avatarUrl,
                        ),
                    )
                }
            }
        }
    }

    private fun normalizeAvatarUrl(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("/") -> "https://piccio.muhammadrehan-dev.me$trimmed"
            else -> "https://piccio.muhammadrehan-dev.me/$trimmed"
        }
    }

    private fun parseGroupInfoResponse(raw: String): GroupInfo {
        val el = PiccioJson.parseToJsonElement(raw)
        val obj = el as? JsonObject
        val nested = obj?.get("group") as? JsonObject
        val parsed = PiccioJson.decodeFromJsonElement(GroupInfo.serializer(), nested ?: el)
        return parsed.copy(avatarUrl = normalizeAvatarUrl(parsed.avatarUrl))
    }
}
