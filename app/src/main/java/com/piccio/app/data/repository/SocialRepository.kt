package com.piccio.app.data.repository

import android.util.Log
import com.piccio.app.core.network.ApiClient
import com.piccio.app.core.network.PiccioApiException
import com.piccio.app.core.network.WebSocketClient
import com.piccio.app.data.model.PiccioJson
import com.piccio.app.data.model.PublicUser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class PrivacySettings(
    val groupAddPolicy: String = "everyone", // everyone | friends | nobody
    val messagePolicy: String = "everyone",  // everyone | friends
)

data class BlockedUserItem(
    val userId: String,
    val username: String,
    val displayName: String? = null,
    val avatarUrl: String? = null,
    val blockedAt: String? = null,
) {
    val bestName: String get() = displayName?.takeIf { it.isNotBlank() } ?: username.ifBlank { "User" }
}

data class FriendItem(
    val userId: String,
    val username: String,
    val displayName: String? = null,
    val avatarUrl: String? = null,
    val isOnline: Boolean = false,
    val lastSeenAt: String? = null,
) {
    val bestName: String get() = displayName?.takeIf { it.isNotBlank() } ?: username.ifBlank { "Friend" }

    fun toPublicUser(): PublicUser = PublicUser(
        id = userId,
        username = username,
        displayName = displayName ?: username,
        avatarUrl = avatarUrl,
    )
}

data class FriendRequestItem(
    val requestId: String,
    val userId: String,
    val username: String,
    val displayName: String? = null,
    val avatarUrl: String? = null,
    val status: String = "pending",
    val createdAt: String? = null,
    val isIncoming: Boolean = true,
) {
    val bestName: String get() = displayName?.takeIf { it.isNotBlank() } ?: username.ifBlank { "User" }
}

enum class SocialRelation {
    NONE,
    FRIEND,
    INCOMING_REQUEST,
    OUTGOING_REQUEST,
    BLOCKED,
}

data class UserRelationship(
    val userId: String,
    val canMessage: Boolean = true,
    val reason: String? = null, // blocked_by_user | blocked_user | friends_only | user_logged_out | null
    val friendshipStatus: String = "none", // none | pending_incoming | pending_outgoing | accepted
    val isBlockedByMe: Boolean = false,
    val isBlockedByThem: Boolean = false,
    val peerMessagePolicy: String = "everyone",
    val peerHasActiveDevice: Boolean = true,
)

/**
 * Manages Privacy Policies (`GET/PUT /privacy`), Block / Unblock (`/users/:id/block`, `/users/blocked`),
 * and Friends / Friend Requests (`/friends`, `/friends/request`, `/friends/requests`, plus live WS
 * `friend.request` and `friend.accepted` events).
 */
class SocialRepository(
    private val api: ApiClient,
    private val ws: WebSocketClient,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var wsJob: Job? = null

    private val _privacy = MutableStateFlow(PrivacySettings())
    val privacy: StateFlow<PrivacySettings> = _privacy.asStateFlow()

    private val _blockedUsers = MutableStateFlow<List<BlockedUserItem>>(emptyList())
    val blockedUsers: StateFlow<List<BlockedUserItem>> = _blockedUsers.asStateFlow()

    private val _blockedIds = MutableStateFlow<Set<String>>(emptySet())
    val blockedIds: StateFlow<Set<String>> = _blockedIds.asStateFlow()

    private val _friends = MutableStateFlow<List<FriendItem>>(emptyList())
    val friends: StateFlow<List<FriendItem>> = _friends.asStateFlow()

    private val _friendIds = MutableStateFlow<Set<String>>(emptySet())
    val friendIds: StateFlow<Set<String>> = _friendIds.asStateFlow()

    private val _incomingRequests = MutableStateFlow<List<FriendRequestItem>>(emptyList())
    val incomingRequests: StateFlow<List<FriendRequestItem>> = _incomingRequests.asStateFlow()

    private val _outgoingRequests = MutableStateFlow<List<FriendRequestItem>>(emptyList())
    val outgoingRequests: StateFlow<List<FriendRequestItem>> = _outgoingRequests.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    fun startListening() {
        if (wsJob?.isActive == true) return
        wsJob = scope.launch {
            ws.frames.collect { frame ->
                val type = frame["type"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: return@collect
                when (type) {
                    "friend.request" -> {
                        val fromName = extractDisplayLabel(frame) ?: "Someone"
                        _events.tryEmit("New friend request from $fromName")
                        runCatching { refreshFriendRequests() }
                    }

                    "friend.accepted" -> {
                        val fromName = extractDisplayLabel(frame) ?: "A user"
                        _events.tryEmit("$fromName accepted your friend request")
                        runCatching { refreshFriends() }
                        runCatching { refreshFriendRequests() }
                    }
                }
            }
        }
    }

    fun stopListening() {
        wsJob?.cancel()
        wsJob = null
    }

    fun clearMemoryState() {
        _privacy.value = PrivacySettings()
        _blockedUsers.value = emptyList()
        _blockedIds.value = emptySet()
        _friends.value = emptyList()
        _friendIds.value = emptySet()
        _incomingRequests.value = emptyList()
        _outgoingRequests.value = emptyList()
    }

    suspend fun refreshAll() {
        runCatching { refreshPrivacy() }
        runCatching { refreshBlocked() }
        runCatching { refreshFriends() }
        runCatching { refreshFriendRequests() }
    }

    // -------------------------------------------------------------------------
    // Privacy Policies
    // -------------------------------------------------------------------------

    suspend fun refreshPrivacy(): PrivacySettings {
        val raw = api.getString("/privacy")
        val parsed = parsePrivacy(raw)
        _privacy.value = parsed
        return parsed
    }

    suspend fun updatePrivacy(groupAddPolicy: String, messagePolicy: String): PrivacySettings {
        val body = buildJsonObject {
            put("group_add_policy", groupAddPolicy)
            put("message_policy", messagePolicy)
        }.toString()
        val raw = api.putJson("/privacy", body)
        val parsed = parsePrivacy(raw)
        _privacy.value = parsed
        return parsed
    }

    // -------------------------------------------------------------------------
    // Block / Unblock
    // -------------------------------------------------------------------------

    suspend fun refreshBlocked(): List<BlockedUserItem> {
        val raw = api.getString("/users/blocked")
        val list = parseBlockedList(raw)
        _blockedUsers.value = list
        _blockedIds.value = list.map { it.userId }.toSet()
        return list
    }

    suspend fun blockUser(userId: String) {
        api.postJson("/users/$userId/block", "{}")
        _blockedIds.value = _blockedIds.value + userId
        _friends.value = _friends.value.filterNot { it.userId == userId }
        _friendIds.value = _friendIds.value - userId
        _incomingRequests.value = _incomingRequests.value.filterNot { it.userId == userId }
        _outgoingRequests.value = _outgoingRequests.value.filterNot { it.userId == userId }
        runCatching { refreshBlocked() }
    }

    suspend fun unblockUser(userId: String) {
        api.delete("/users/$userId/block")
        _blockedIds.value = _blockedIds.value - userId
        _blockedUsers.value = _blockedUsers.value.filterNot { it.userId == userId }
    }

    // -------------------------------------------------------------------------
    // Friends & Friend Requests
    // -------------------------------------------------------------------------

    suspend fun refreshFriends(): List<FriendItem> {
        val raw = api.getString("/friends")
        val list = parseFriendsList(raw)
        _friends.value = list
        _friendIds.value = list.map { it.userId }.toSet()
        return list
    }

    suspend fun refreshFriendRequests(): Pair<List<FriendRequestItem>, List<FriendRequestItem>> {
        val raw = api.getString("/friends/requests")
        val (incoming, outgoing) = parseFriendRequests(raw)
        _incomingRequests.value = incoming
        _outgoingRequests.value = outgoing
        return incoming to outgoing
    }

    suspend fun sendFriendRequest(targetUserId: String) {
        // Send standard `user_id` body; if backend expects `target_user_id` or `addressee_id`, retry seamlessly
        val payloads = listOf(
            buildJsonObject { put("user_id", targetUserId) }.toString(),
            buildJsonObject { put("target_user_id", targetUserId) }.toString(),
            buildJsonObject { put("addressee_id", targetUserId) }.toString(),
        )
        var lastError: Throwable? = null
        var succeeded = false
        for (body in payloads) {
            try {
                api.postJson("/friends/request", body)
                succeeded = true
                break
            } catch (e: PiccioApiException) {
                lastError = e
                // Only retry alternate field names on JSON deserialization / validation 400/422 errors
                if (e.statusCode != 400 && e.statusCode != 422) {
                    throw e
                }
            }
        }
        if (!succeeded && lastError != null) throw lastError
        // Refresh both lists (handles mutual auto-accept too!)
        runCatching { refreshFriends() }
        runCatching { refreshFriendRequests() }
    }

    suspend fun acceptFriendRequest(requestId: String) {
        api.postJson("/friends/requests/$requestId/accept", "{}")
        runCatching { refreshFriends() }
        runCatching { refreshFriendRequests() }
    }

    suspend fun declineFriendRequest(requestId: String) {
        api.postJson("/friends/requests/$requestId/decline", "{}")
        _incomingRequests.value = _incomingRequests.value.filterNot { it.requestId == requestId }
        runCatching { refreshFriendRequests() }
    }

    suspend fun removeFriend(userId: String) {
        api.delete("/friends/$userId")
        _friends.value = _friends.value.filterNot { it.userId == userId }
        _friendIds.value = _friendIds.value - userId
    }

    suspend fun fetchRelationship(userId: String): UserRelationship? {
        val raw = runCatching { api.getString("/users/$userId/relationship") }.getOrNull() ?: return null
        val obj = runCatching { PiccioJson.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
        val rel = UserRelationship(
            userId = obj.str("user_id") ?: userId,
            canMessage = obj.bool("can_message") ?: true,
            reason = obj.str("reason"),
            friendshipStatus = obj.str("friendship_status") ?: "none",
            isBlockedByMe = obj.bool("is_blocked_by_me") ?: false,
            isBlockedByThem = obj.bool("is_blocked_by_them") ?: false,
            peerMessagePolicy = obj.str("peer_message_policy") ?: "everyone",
            peerHasActiveDevice = obj.bool("peer_has_active_device") ?: true,
        )
        // Keep local reactive sets synchronized with authoritative server relationship
        if (rel.isBlockedByMe) {
            _blockedIds.value = _blockedIds.value + userId
        } else if (userId in _blockedIds.value) {
            _blockedIds.value = _blockedIds.value - userId
        }
        if (rel.friendshipStatus.equals("accepted", ignoreCase = true)) {
            _friendIds.value = _friendIds.value + userId
        }
        return rel
    }

    fun relationFor(userId: String): SocialRelation {
        if (userId in _blockedIds.value) return SocialRelation.BLOCKED
        if (userId in _friendIds.value) return SocialRelation.FRIEND
        if (_incomingRequests.value.any { it.userId == userId }) return SocialRelation.INCOMING_REQUEST
        if (_outgoingRequests.value.any { it.userId == userId }) return SocialRelation.OUTGOING_REQUEST
        return SocialRelation.NONE
    }

    fun incomingRequestFor(userId: String): FriendRequestItem? =
        _incomingRequests.value.firstOrNull { it.userId == userId }

    // -------------------------------------------------------------------------
    // Resilient JSON Parsers
    // -------------------------------------------------------------------------

    private fun parsePrivacy(raw: String): PrivacySettings {
        val el = runCatching { PiccioJson.parseToJsonElement(raw) }.getOrNull() ?: return PrivacySettings()
        val obj = (el as? JsonObject)?.let {
            (it["privacy"] as? JsonObject) ?: it
        } ?: return PrivacySettings()
        return PrivacySettings(
            groupAddPolicy = obj.str("group_add_policy") ?: "everyone",
            messagePolicy = obj.str("message_policy") ?: "everyone",
        )
    }

    private fun parseBlockedList(raw: String): List<BlockedUserItem> {
        val el = runCatching { PiccioJson.parseToJsonElement(raw) }.getOrNull() ?: return emptyList()
        val arr = extractArray(el, "blocked", "blocked_users", "users", "items") ?: return emptyList()
        return arr.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val userObj = (obj["user"] as? JsonObject) ?: (obj["blocked_user"] as? JsonObject) ?: obj
            val id = obj.str("blocked_user_id") ?: userObj.str("user_id") ?: userObj.str("id") ?: return@mapNotNull null
            BlockedUserItem(
                userId = id,
                username = userObj.str("username") ?: "",
                displayName = userObj.str("display_name"),
                avatarUrl = userObj.str("avatar_url"),
                blockedAt = obj.str("blocked_at") ?: obj.str("created_at"),
            )
        }
    }

    private fun parseFriendsList(raw: String): List<FriendItem> {
        val el = runCatching { PiccioJson.parseToJsonElement(raw) }.getOrNull() ?: return emptyList()
        val arr = extractArray(el, "friends", "users", "items") ?: return emptyList()
        return arr.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val userObj = (obj["user"] as? JsonObject) ?: (obj["friend"] as? JsonObject) ?: obj
            val id = obj.str("user_id") ?: userObj.str("user_id") ?: userObj.str("id") ?: return@mapNotNull null
            FriendItem(
                userId = id,
                username = userObj.str("username") ?: "",
                displayName = userObj.str("display_name"),
                avatarUrl = userObj.str("avatar_url"),
                isOnline = obj.bool("is_online") ?: userObj.bool("is_online") ?: false,
                lastSeenAt = obj.str("last_seen_at") ?: userObj.str("last_seen_at"),
            )
        }
    }

    private fun parseFriendRequests(raw: String): Pair<List<FriendRequestItem>, List<FriendRequestItem>> {
        val el = runCatching { PiccioJson.parseToJsonElement(raw) }.getOrNull()
            ?: return emptyList<FriendRequestItem>() to emptyList()
        val root = el as? JsonObject
        if (root != null) {
            val incArr = (root["incoming"] as? JsonArray) ?: (root["received"] as? JsonArray)
            val outArr = (root["outgoing"] as? JsonArray) ?: (root["sent"] as? JsonArray)
            if (incArr != null || outArr != null) {
                val incoming = incArr?.mapNotNull { parseOneRequest(it, isIncoming = true) }.orEmpty()
                val outgoing = outArr?.mapNotNull { parseOneRequest(it, isIncoming = false) }.orEmpty()
                return incoming to outgoing
            }
        }
        val flat = extractArray(el, "requests", "items") ?: return emptyList<FriendRequestItem>() to emptyList()
        val incoming = mutableListOf<FriendRequestItem>()
        val outgoing = mutableListOf<FriendRequestItem>()
        for (item in flat) {
            val obj = item as? JsonObject ?: continue
            val direction = obj.str("direction")
            val isInc = direction == null || direction.equals("incoming", ignoreCase = true)
            parseOneRequest(obj, isIncoming = isInc)?.let {
                if (isInc) incoming.add(it) else outgoing.add(it)
            }
        }
        return incoming to outgoing
    }

    private fun parseOneRequest(el: JsonElement, isIncoming: Boolean): FriendRequestItem? {
        val obj = el as? JsonObject ?: return null
        val reqId = obj.str("request_id") ?: obj.str("id") ?: return null
        val peerObj = when {
            isIncoming -> (obj["from_user"] as? JsonObject)
                ?: (obj["requester"] as? JsonObject)
                ?: (obj["user"] as? JsonObject)
                ?: obj
            else -> (obj["to_user"] as? JsonObject)
                ?: (obj["addressee"] as? JsonObject)
                ?: (obj["user"] as? JsonObject)
                ?: obj
        }
        val userId = when {
            isIncoming -> obj.str("requester_id")
                ?: obj.str("from_user_id")
                ?: obj.str("user_id")
                ?: peerObj.str("user_id")
                ?: peerObj.str("id")
            else -> obj.str("addressee_id")
                ?: obj.str("to_user_id")
                ?: obj.str("target_user_id")
                ?: obj.str("user_id")
                ?: peerObj.str("user_id")
                ?: peerObj.str("id")
        } ?: return null

        val status = obj.str("status") ?: "pending"
        if (!status.equals("pending", ignoreCase = true)) return null

        return FriendRequestItem(
            requestId = reqId,
            userId = userId,
            username = peerObj.str("username") ?: obj.str("username") ?: "",
            displayName = peerObj.str("display_name") ?: obj.str("display_name"),
            avatarUrl = peerObj.str("avatar_url") ?: obj.str("avatar_url"),
            status = status,
            createdAt = obj.str("created_at"),
            isIncoming = isIncoming,
        )
    }

    private fun extractDisplayLabel(frame: JsonObject): String? {
        val userObj = (frame["from_user"] as? JsonObject) ?: (frame["user"] as? JsonObject)
        return userObj?.str("display_name")
            ?: userObj?.str("username")
            ?: frame.str("from_display_name")
            ?: frame.str("display_name")
            ?: frame.str("from_username")
            ?: frame.str("username")
    }

    private fun extractArray(el: JsonElement, vararg keys: String): JsonArray? {
        if (el is JsonArray) return el
        if (el is JsonObject) {
            for (k in keys) {
                val found = el[k] as? JsonArray
                if (found != null) return found
            }
        }
        return null
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.takeIf { it.isNotBlank() }

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull

    companion object {
        private const val TAG = "SocialRepository"
    }
}
