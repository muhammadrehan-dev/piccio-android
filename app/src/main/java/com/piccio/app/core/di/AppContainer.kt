package com.piccio.app.core.di

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.util.Log
import com.google.firebase.messaging.FirebaseMessaging
import com.piccio.app.core.crypto.SignalEngine
import com.piccio.app.core.crypto.SignalProtocolStoreImpl
import com.piccio.app.core.games.GameEngine
import com.piccio.app.core.media.VoicePlayerController
import com.piccio.app.core.music.InnerTubeMusicService
import com.piccio.app.core.music.JamEngine
import com.piccio.app.core.music.MusicRepository
import com.piccio.app.core.network.ApiClient
import com.piccio.app.core.network.PiccioApiException
import com.piccio.app.core.network.WebSocketClient
import com.piccio.app.core.notifications.CallAudioController
import com.piccio.app.core.notifications.CallNotificationManager
import com.piccio.app.core.storage.KeystoreVault
import com.piccio.app.core.storage.PiccioDatabase
import com.piccio.app.data.model.PublicUser
import com.piccio.app.data.repository.AuthRepository
import com.piccio.app.data.repository.CallEngine
import com.piccio.app.data.repository.ChatEngine
import com.piccio.app.data.repository.GroupRepository
import com.piccio.app.data.repository.MediaRepository
import com.piccio.app.data.repository.SocialRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class AuthStatus { INITIALIZING, UNAUTHENTICATED, AUTHENTICATED }

data class AuthUiState(
    val status: AuthStatus = AuthStatus.INITIALIZING,
    val user: PublicUser? = null,
    val deviceId: String? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val totpRequired: Boolean = false,
)

/**
 * Lightweight zero-reflection DI container.
 * Everything initializes lazily off the main thread so cold start stays <250 ms.
 */
class AppContainer(private val appContext: Context) {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val vault: KeystoreVault by lazy { KeystoreVault(appContext) }
    val db: PiccioDatabase by lazy { PiccioDatabase(appContext, vault) }
    val signalStore: SignalProtocolStoreImpl by lazy { SignalProtocolStoreImpl(db) }
    val signalEngine: SignalEngine by lazy {
        SignalEngine(
            signalStore = signalStore,
            senderKeyStore = signalStore,
            sqliteStore = signalStore,
            db = db,
            vault = vault,
        )
    }

    val apiClient: ApiClient by lazy { ApiClient(vault) }
    val wsClient: WebSocketClient by lazy { WebSocketClient(vault, apiClient) }
    val notifications: CallNotificationManager by lazy { CallNotificationManager(appContext) }
    val audioController: CallAudioController by lazy { CallAudioController(appContext) }

    val authRepo: AuthRepository by lazy { AuthRepository(apiClient, vault, signalEngine, db) }
    val mediaRepo: MediaRepository by lazy { MediaRepository(appContext, apiClient, db) }
    val chatEngine: ChatEngine by lazy {
        ChatEngine(apiClient, wsClient, signalEngine, authRepo, mediaRepo, db, vault).also { ce ->
            ce.onGroupSFrameKeyRotated = { gId, newKey ->
                callEngine.applyRotatedGroupSFrameKey(gId, newKey)
            }
        }
    }
    val voicePlayer: VoicePlayerController by lazy {
        VoicePlayerController(appContext, mediaRepo, chatEngine)
    }
    val socialRepo: SocialRepository by lazy {
        SocialRepository(apiClient, wsClient)
    }
    val groupRepo: GroupRepository by lazy { GroupRepository(apiClient, wsClient, db, chatEngine) }
    val callEngine: CallEngine by lazy {
        CallEngine(appContext, apiClient, wsClient, db, vault, audioController, notifications)
    }
    val musicService: InnerTubeMusicService by lazy {
        InnerTubeMusicService()
    }
    val musicRepo: MusicRepository by lazy {
        MusicRepository(appContext, apiClient, musicService)
    }
    val jamEngine: JamEngine by lazy {
        JamEngine(appContext, wsClient, musicService, musicRepo)
    }
    val gameEngine: GameEngine by lazy {
        GameEngine(appContext, apiClient, wsClient, audioController, vault)
    }

    private val _authState = MutableStateFlow(AuthUiState())
    val authState: StateFlow<AuthUiState> = _authState.asStateFlow()

    @Volatile
    private var bootstrapped = false

    fun bootstrapAsync() {
        if (bootstrapped) return
        bootstrapped = true
        appScope.launch {
            notifications.ensureChannels()

            // Listen for expired/revoked sessions from OkHttp 401 Authenticator or WS session.revoked
            launch {
                apiClient.onSessionExpired.collect {
                    handleForcedLogout("Signed out because your account was logged in on another device.")
                }
            }
            launch {
                wsClient.onSessionRevoked.collect { reason ->
                    val msg = when (reason) {
                        "logged_in_on_new_device" -> "Signed out because your account was logged in on another device."
                        "refresh_token_reused" -> "Your session expired for security. Please sign in again."
                        else -> "Your session was revoked. Please sign in again."
                    }
                    handleForcedLogout(msg)
                }
            }
            // Listen for incoming decrypted messages when chat isn't open (WhatsApp MessagingStyle)
            launch {
                chatEngine.incomingNotifications.collect { ev ->
                    postWhatsAppStyleNotification(ev.message, ev.senderTitle)
                }
            }
            // Post friend notifications when app is backgrounded & WS delivers friend.request / friend.accepted
            launch {
                socialRepo.events.collect { msg ->
                    if (!isAppInForeground) {
                        val isAccepted = msg.contains("accepted", ignoreCase = true)
                        notifications.showFriendNotification(
                            title = if (isAccepted) "Friend Request Accepted" else "New Friend Request",
                            body = msg,
                        )
                    }
                }
            }

            // Single Keystore read (~2 ms)
            val snap = vault.snapshot()
            if (snap.accessToken.isNullOrBlank() && snap.refreshToken.isNullOrBlank()) {
                _authState.value = AuthUiState(status = AuthStatus.UNAUTHENTICATED)
                return@launch
            }

            if (snap.user != null) {
                // Immediately show HomeShell / ChatsList while DB, WS, and FCM start in background
                _authState.value = AuthUiState(
                    status = AuthStatus.AUTHENTICATED,
                    user = snap.user,
                    deviceId = snap.deviceId,
                )
                startRealtimeServicesAsync(snap.deviceId)
                runCatching { authRepo.fetchMe() }.onSuccess { fresh ->
                    _authState.value = _authState.value.copy(user = fresh)
                }
            } else {
                runCatching { authRepo.fetchMe() }.onSuccess { fresh ->
                    _authState.value = AuthUiState(
                        status = AuthStatus.AUTHENTICATED,
                        user = fresh,
                        deviceId = snap.deviceId,
                    )
                    startRealtimeServicesAsync(snap.deviceId)
                }.onFailure {
                    _authState.value = AuthUiState(status = AuthStatus.UNAUTHENTICATED)
                }
            }
        }
    }

    suspend fun postWhatsAppStyleNotification(
        latestMessage: com.piccio.app.data.model.ChatMessage,
        fallbackTitle: String,
    ) {
        val convId = latestMessage.conversationId
        val isGroup = !latestMessage.groupId.isNullOrBlank()
        val peerId = if (isGroup) null else latestMessage.senderUserId
        if (!peerId.isNullOrBlank()) {
            runCatching { authRepo.refreshContactProfile(peerId) }
        }
        val unread = runCatching { db.getUnreadIncomingMessages(convId, includeUnplayedAudio = true) }
            .getOrDefault(listOf(latestMessage))
            .ifEmpty { listOf(latestMessage) }

        val groupName = if (isGroup) {
            runCatching { db.getGroup(latestMessage.groupId!!)?.name }.getOrNull()
        } else {
            null
        }
        val peerContact = peerId?.let { runCatching { db.getContact(it) }.getOrNull() }
        val convTitle = groupName ?: peerContact?.bestName ?: fallbackTitle

        val lines = unread.map { m ->
            val senderContact = runCatching { db.getContact(m.senderUserId) }.getOrNull()
            com.piccio.app.core.notifications.NotificationMessageLine(
                senderName = senderContact?.bestName ?: fallbackTitle,
                senderId = m.senderUserId,
                senderAvatarUrl = senderContact?.avatarUrl,
                text = m.previewText,
                timestampMs = m.createdAtMs,
            )
        }

        notifications.showWhatsAppMessageNotification(
            conversationId = convId,
            conversationTitle = convTitle,
            isGroup = isGroup,
            peerUserId = peerId,
            groupId = latestMessage.groupId,
            messages = lines,
            localUserName = vault.currentUser?.bestName ?: "You",
        )
    }

    @Volatile
    private var networkCallbackRegistered = false

    private fun registerNetworkCallbackOnce() {
        if (networkCallbackRegistered) return
        networkCallbackRegistered = true
        runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return
            var sawLoss = false
            cm.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        if (!isAppInForeground || _authState.value.status != AuthStatus.AUTHENTICATED) return
                        if (sawLoss || !wsClient.isConnected) {
                            sawLoss = false
                            Log.i("PiccioWS", "Network restored -> reconnecting WebSocket immediately")
                            wsClient.forceReconnect()
                        }
                    }

                    override fun onLost(network: Network) {
                        sawLoss = true
                    }
                },
            )
        }
    }

    private fun startRealtimeServicesAsync(deviceId: String?) {
        chatEngine.startListening()
        callEngine.startListening()
        socialRepo.startListening()
        groupRepo.startListening()
        jamEngine.startListening()
        gameEngine.startListening()
        registerNetworkCallbackOnce()
        if (isAppInForeground) {
            wsClient.connect()
        }
        syncFcmTokenAsync()
        appScope.launch {
            if (!deviceId.isNullOrBlank()) {
                runCatching { authRepo.ensureE2eeKeysUploaded(deviceId) }
            }
            runCatching { groupRepo.syncGroups() }
            runCatching { socialRepo.refreshAll() }
            runCatching { musicRepo.syncAll() }
        }
    }

    fun syncFcmTokenAsync() {
        runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                if (!token.isNullOrBlank()) {
                    appScope.launch {
                        runCatching { authRepo.updatePushToken(token) }
                            .onSuccess { Log.i("PiccioFCM", "Uploaded push_token (${token.take(16)}...)") }
                            .onFailure { Log.w("PiccioFCM", "Push token upload failed: ${it.message}") }
                    }
                }
            }
        }
    }

    @Volatile
    var isAppInForeground: Boolean = false
        private set

    @Volatile
    private var lastBackgroundedAtMs: Long = 0L

    fun onAppForegroundChanged(inForeground: Boolean) {
        isAppInForeground = inForeground
        if (!inForeground) {
            lastBackgroundedAtMs = System.currentTimeMillis()
        }
        appScope.launch {
            if (_authState.value.status != AuthStatus.AUTHENTICATED) {
                return@launch
            }
            chatEngine.isAppInForeground = inForeground
            callEngine.isAppInForeground = inForeground

            if (inForeground) {
                // Immediately reconnect /ws on resume so queued messages flush right away
                wsClient.connect()
                syncFcmTokenAsync()
                runCatching { authRepo.checkAndReplenishPreKeys() }
                chatEngine.activeConversationId?.let { activeId ->
                    runCatching { chatEngine.markConversationRead(activeId) }
                }
            } else {
                // Cleanly close /ws on background/exit (unless an active call or live music jam needs signaling)
                // so contacts see "offline / last seen" instantly (0s) and new messages fire FCM
                if (!callEngine.state.value.isActive && !jamEngine.state.value.isJamSynced) {
                    wsClient.disconnect()
                }
            }
        }
    }

    fun clearTotpPrompt() {
        _authState.value = _authState.value.copy(totpRequired = false, error = null)
    }

    fun login(
        username: String,
        password: String,
        totpCode: String? = null,
        recoveryCode: String? = null,
    ) {
        appScope.launch {
            _authState.value = _authState.value.copy(isLoading = true, error = null)
            signalStore.clearMemoryCache()
            chatEngine.clearMemoryState()
            socialRepo.clearMemoryState()
            runCatching { authRepo.login(username, password, totpCode, recoveryCode) }
                .onSuccess { res ->
                    _authState.value = AuthUiState(
                        status = AuthStatus.AUTHENTICATED,
                        user = res.user,
                        deviceId = res.deviceId,
                        totpRequired = false,
                    )
                    startRealtimeServicesAsync(res.deviceId)
                }
                .onFailure { err ->
                    val apiErr = err as? PiccioApiException
                    if (apiErr?.code == "totp_required") {
                        _authState.value = _authState.value.copy(
                            isLoading = false,
                            totpRequired = true,
                            error = null,
                        )
                    } else {
                        _authState.value = _authState.value.copy(
                            isLoading = false,
                            error = err.message ?: "Login failed",
                        )
                    }
                }
        }
    }

    fun register(username: String, displayName: String, password: String) {
        appScope.launch {
            _authState.value = _authState.value.copy(isLoading = true, error = null)
            signalStore.clearMemoryCache()
            chatEngine.clearMemoryState()
            socialRepo.clearMemoryState()
            runCatching { authRepo.register(username, displayName, password) }
                .onSuccess { res ->
                    _authState.value = AuthUiState(
                        status = AuthStatus.AUTHENTICATED,
                        user = res.user,
                        deviceId = res.deviceId,
                    )
                    startRealtimeServicesAsync(res.deviceId)
                }
                .onFailure { err ->
                    _authState.value = _authState.value.copy(
                        isLoading = false,
                        error = err.message ?: "Registration failed",
                    )
                }
        }
    }

    suspend fun updateProfile(displayName: String, avatarUrl: String?) {
        val updated = authRepo.updateProfile(displayName, avatarUrl)
        _authState.value = _authState.value.copy(user = updated)
    }

    suspend fun uploadAvatar(jpegBytes: ByteArray): PublicUser {
        val updated = authRepo.uploadAvatar(jpegBytes)
        _authState.value = _authState.value.copy(user = updated)
        return updated
    }

    suspend fun deleteAvatar(): PublicUser {
        val updated = authRepo.deleteAvatar()
        _authState.value = _authState.value.copy(user = updated)
        return updated
    }

    private fun handleForcedLogout(reasonMessage: String) {
        if (_authState.value.status == AuthStatus.UNAUTHENTICATED) return
        appScope.launch {
            runCatching { voicePlayer.stop() }
            runCatching { jamEngine.clearUserState() }
            runCatching { jamEngine.stopListening() }
            runCatching { gameEngine.stopListening() }
            socialRepo.stopListening()
            socialRepo.clearMemoryState()
            groupRepo.stopListening()
            chatEngine.stopListening()
            chatEngine.clearMemoryState()
            callEngine.stopListening()
            runCatching { callEngine.endCall() }
            wsClient.disconnect()
            signalStore.clearMemoryCache()
            runCatching { db.clearAllUserData() }
            vault.clearAllSessionData()
            _authState.value = AuthUiState(
                status = AuthStatus.UNAUTHENTICATED,
                error = reasonMessage,
            )
        }
    }

    fun logout() {
        appScope.launch {
            runCatching { voicePlayer.stop() }
            runCatching { jamEngine.clearUserState() }
            runCatching { jamEngine.stopListening() }
            runCatching { gameEngine.stopListening() }
            socialRepo.stopListening()
            socialRepo.clearMemoryState()
            groupRepo.stopListening()
            chatEngine.stopListening()
            chatEngine.clearMemoryState()
            callEngine.stopListening()
            runCatching { callEngine.endCall() }
            wsClient.disconnect()
            signalStore.clearMemoryCache()
            authRepo.logout()
            _authState.value = AuthUiState(status = AuthStatus.UNAUTHENTICATED)
        }
    }
}
