package com.piccio.app.data.repository

import android.os.Build
import com.piccio.app.core.config.AppConfig
import com.piccio.app.core.crypto.KeyBundleUploadPayload
import com.piccio.app.core.crypto.OpkReplenishPayload
import com.piccio.app.core.crypto.SignalEngine
import com.piccio.app.core.network.ApiClient
import com.piccio.app.core.storage.KeystoreVault
import com.piccio.app.core.storage.PiccioDatabase
import com.piccio.app.data.model.AuthResponse
import com.piccio.app.data.model.LinkedDevice
import com.piccio.app.data.model.PiccioJson
import com.piccio.app.data.model.PublicUser
import com.piccio.app.data.model.RemoteDevicePreKeyBundle
import com.piccio.app.data.model.TotpSetupResponse
import com.piccio.app.data.model.TotpStatusResponse
import com.piccio.app.data.model.TotpVerifyResponse
import com.piccio.app.data.model.UserKeyBundlesResponse
import com.piccio.app.data.model.UserPresence
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import android.net.Uri
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

@Serializable
private data class RegisterRequest(
    val username: String,
    @SerialName("display_name") val displayName: String,
    val password: String,
    @SerialName("device_name") val deviceName: String,
    val platform: String = AppConfig.PLATFORM,
)

@Serializable
private data class LoginRequest(
    val username: String,
    val password: String,
    @SerialName("device_id") val deviceId: String? = null,
    @SerialName("device_name") val deviceName: String,
    val platform: String = AppConfig.PLATFORM,
    @SerialName("totp_code") val totpCode: String? = null,
    @SerialName("recovery_code") val recoveryCode: String? = null,
)

@Serializable
private data class UpdateProfileRequest(
    @SerialName("display_name") val displayName: String,
    @SerialName("avatar_url") val avatarUrl: String? = null,
)

@Serializable
private data class PushTokenRequest(
    @SerialName("push_token") val pushToken: String,
)

class AuthRepository(
    private val apiClient: ApiClient,
    private val vault: KeystoreVault,
    private val signalEngine: SignalEngine,
    private val db: PiccioDatabase,
) {
    private fun deviceName(): String =
        "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Android Device" }

    suspend fun register(
        username: String,
        displayName: String,
        password: String,
    ): AuthResponse {
        // Always start fresh on a new account registration
        db.clearAllUserData()
        vault.clearAllSessionData()
        val body = PiccioJson.encodeToString(
            RegisterRequest.serializer(),
            RegisterRequest(
                username = username.trim(),
                displayName = displayName.trim(),
                password = password,
                deviceName = deviceName(),
            ),
        )
        val raw = apiClient.postJson("/auth/register", body, skipAuth = true)
        val auth = PiccioJson.decodeFromString(AuthResponse.serializer(), raw)
        vault.saveAuthSession(auth)
        ensureE2eeKeysUploaded(deviceId = auth.deviceId, forceUpload = true)
        return auth
    }

    suspend fun login(
        username: String,
        password: String,
        totpCode: String? = null,
        recoveryCode: String? = null,
    ): AuthResponse {
        val prevUser = vault.currentUser
        val sameAccount = prevUser != null && prevUser.username.equals(username.trim(), ignoreCase = true)
        val reuseDeviceId = if (sameAccount) vault.deviceId else null

        val body = PiccioJson.encodeToString(
            LoginRequest.serializer(),
            LoginRequest(
                username = username.trim(),
                password = password,
                deviceId = reuseDeviceId,
                deviceName = deviceName(),
                totpCode = totpCode?.trim()?.takeIf { it.isNotEmpty() },
                recoveryCode = recoveryCode?.trim()?.takeIf { it.isNotEmpty() },
            ),
        )
        // Perform network login BEFORE wiping local state so a totp_required 401 never wipes data prematurely
        val raw = apiClient.postJson("/auth/login", body, skipAuth = true)
        val auth = PiccioJson.decodeFromString(AuthResponse.serializer(), raw)
        if (!sameAccount) {
            db.clearAllUserData()
            vault.clearAllSessionData()
        }
        vault.saveAuthSession(auth)
        ensureE2eeKeysUploaded(deviceId = auth.deviceId, forceUpload = !sameAccount || reuseDeviceId == null)
        return auth
    }

    // -------------------------------------------------------------------------
    // Two-Factor Authentication (TOTP) & Piccio Web Companion QR Login
    // -------------------------------------------------------------------------

    suspend fun getTotpStatus(): Boolean {
        val raw = apiClient.getString("/auth/2fa/status")
        return PiccioJson.decodeFromString(TotpStatusResponse.serializer(), raw).totpEnabled
    }

    suspend fun setupTotp(): TotpSetupResponse {
        val raw = apiClient.postJson("/auth/2fa/setup", "{}")
        return PiccioJson.decodeFromString(TotpSetupResponse.serializer(), raw)
    }

    suspend fun verifyTotp(code: String): List<String> {
        val body = buildJsonObject { put("code", code.trim()) }.toString()
        val raw = apiClient.postJson("/auth/2fa/verify", body)
        return runCatching {
            PiccioJson.decodeFromString(TotpVerifyResponse.serializer(), raw).recoveryCodes
        }.getOrDefault(emptyList())
    }

    suspend fun disableTotp(password: String, code: String) {
        val body = buildJsonObject {
            put("password", password)
            put("code", code.trim())
        }.toString()
        apiClient.postJson("/auth/2fa/disable", body)
    }

    suspend fun approveWebQrLogin(rawQrOrToken: String, deviceName: String = "Piccio Web") {
        val trimmed = rawQrOrToken.trim()
        require(trimmed.isNotEmpty()) { "QR code is empty." }
        val token = if (trimmed.contains("token=")) {
            runCatching { Uri.parse(trimmed).getQueryParameter("token") }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: trimmed.substringAfter("token=").substringBefore("&")
        } else {
            trimmed
        }
        require(token.isNotBlank()) { "Invalid Piccio Web QR code." }
        val body = buildJsonObject {
            put("qr_token", token)
            put("device_name", deviceName)
        }.toString()
        apiClient.postJson("/auth/qr/approve", body)
    }

    suspend fun logout() {
        runCatching { apiClient.postJson("/auth/logout", "{}") }
        db.clearAllUserData()
        vault.clearAllSessionData()
    }

    suspend fun fetchMe(): PublicUser {
        val raw = apiClient.getString("/auth/me")
        val user = PiccioJson.decodeFromString(PublicUser.serializer(), raw)
        vault.updateCurrentUser(user)
        return user
    }

    suspend fun updateProfile(displayName: String, avatarUrl: String?): PublicUser {
        val body = PiccioJson.encodeToString(
            UpdateProfileRequest.serializer(),
            UpdateProfileRequest(
                displayName = displayName.trim(),
                avatarUrl = avatarUrl?.trim()?.takeIf { it.isNotEmpty() },
            ),
        )
        val raw = apiClient.putJson("/auth/me", body)
        val user = PiccioJson.decodeFromString(PublicUser.serializer(), raw)
        vault.updateCurrentUser(user)
        return user
    }

    suspend fun uploadAvatar(jpegBytes: ByteArray): PublicUser {
        val raw = apiClient.postBinary(
            path = "/auth/me/avatar",
            bytes = jpegBytes,
            mediaType = "image/jpeg".toMediaType(),
        )
        val user = PiccioJson.decodeFromString(PublicUser.serializer(), raw)
        vault.updateCurrentUser(user)
        return user
    }

    suspend fun deleteAvatar(): PublicUser {
        val raw = apiClient.delete("/auth/me/avatar")
        val user = PiccioJson.decodeFromString(PublicUser.serializer(), raw)
        vault.updateCurrentUser(user)
        return user
    }

    suspend fun getDevices(): List<LinkedDevice> {
        val raw = apiClient.getString("/devices")
        val elem = PiccioJson.parseToJsonElement(raw)
        val arr = when (elem) {
            is JsonArray -> elem
            is JsonObject -> elem["devices"]?.jsonArray ?: JsonArray(emptyList())
            else -> JsonArray(emptyList())
        }
        return PiccioJson.decodeFromJsonElement(ListSerializer(LinkedDevice.serializer()), arr)
    }

    suspend fun revokeDevice(deviceId: String) {
        apiClient.delete("/devices/$deviceId")
    }

    suspend fun updatePushToken(pushToken: String) {
        vault.saveFcmToken(pushToken)
        if (vault.accessToken.isNullOrBlank()) return
        val body = PiccioJson.encodeToString(
            PushTokenRequest.serializer(),
            PushTokenRequest(pushToken),
        )
        apiClient.putJson("/devices/push-token", body)
    }

    suspend fun searchUsers(query: String): List<PublicUser> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val raw = apiClient.getString("/users/search?q=$encoded")
        val elem = PiccioJson.parseToJsonElement(raw)
        val arr = when (elem) {
            is JsonArray -> elem
            is JsonObject -> elem["users"]?.jsonArray ?: JsonArray(emptyList())
            else -> JsonArray(emptyList())
        }
        val users = PiccioJson.decodeFromJsonElement(ListSerializer(PublicUser.serializer()), arr)
        for (u in users) {
            db.upsertContact(u)
        }
        return users
    }

    private val lastProfileRefreshAtMs = ConcurrentHashMap<String, Long>()

    suspend fun refreshContactProfile(userId: String, force: Boolean = false): PublicUser? {
        if (userId.isBlank()) return null
        val now = System.currentTimeMillis()
        val last = lastProfileRefreshAtMs[userId] ?: 0L
        if (!force && now - last < 45_000L) return null
        lastProfileRefreshAtMs[userId] = now

        val existing = db.getContact(userId)
        val queryCandidates = buildList {
            existing?.username?.trim()?.takeIf { it.length >= 2 }?.let { add(it) }
            existing?.displayName?.trim()?.takeIf { it.length >= 2 }?.let { add(it) }
            if (isEmpty()) {
                add("a")
                add("e")
            }
        }.distinct()

        for (q in queryCandidates) {
            val found = runCatching { searchUsers(q) }
                .getOrDefault(emptyList())
                .firstOrNull { it.id == userId }
            if (found != null) {
                db.upsertContact(found)
                return found
            }
        }
        return existing
    }

    suspend fun refreshContactsProfiles(userIds: List<String>) {
        for (id in userIds.distinct().take(15)) {
            runCatching { refreshContactProfile(id, force = false) }
        }
    }

    suspend fun fetchUserPresence(userId: String): UserPresence {
        val raw = apiClient.getString("/users/$userId/presence")
        val presence = PiccioJson.decodeFromString(UserPresence.serializer(), raw)
        db.updatePresence(presence)
        return presence
    }

    // -------------------------------------------------------------------------
    // Signal Key Directory
    // -------------------------------------------------------------------------

    suspend fun ensureE2eeKeysUploaded(deviceId: String, forceUpload: Boolean = false) {
        if (!forceUpload && vault.keysUploadedDeviceId == deviceId) {
            checkAndReplenishPreKeys()
            return
        }
        val payload = signalEngine.ensureKeysAndBuildUploadPayload()
        val json = PiccioJson.encodeToString(KeyBundleUploadPayload.serializer(), payload)
        apiClient.postJson("/keys/bundle", json)
        vault.setKeysUploadedDeviceId(deviceId)
    }

    suspend fun getRemoteOpkCount(): Int {
        val raw = apiClient.getString("/keys/count")
        val obj = PiccioJson.parseToJsonElement(raw) as? JsonObject
        return obj?.get("count")?.jsonPrimitive?.intOrNull ?: 0
    }

    suspend fun checkAndReplenishPreKeys(): Int {
        return runCatching {
            val count = getRemoteOpkCount()
            if (count < AppConfig.MIN_OPK_THRESHOLD) {
                val payload = signalEngine.generateOpkReplenishPayload()
                val json = PiccioJson.encodeToString(OpkReplenishPayload.serializer(), payload)
                apiClient.postJson("/keys/opk", json)
                count + AppConfig.REPLENISH_OPK_BATCH_SIZE
            } else {
                count
            }
        }.getOrDefault(-1)
    }

    suspend fun fetchPreKeyBundles(userId: String): List<RemoteDevicePreKeyBundle> {
        val raw = apiClient.getString("/keys/bundle/$userId")
        return PiccioJson.decodeFromString(UserKeyBundlesResponse.serializer(), raw).devices
    }
}
