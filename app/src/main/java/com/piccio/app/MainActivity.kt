package com.piccio.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.piccio.app.core.di.AppContainer
import com.piccio.app.core.di.AuthStatus
import com.piccio.app.core.notifications.CallNotificationManager
import com.piccio.app.data.model.CallPhase
import com.piccio.app.data.model.CallType
import com.piccio.app.data.model.ChatMessage
import com.piccio.app.ui.auth.AuthScreen
import com.piccio.app.ui.calls.ActiveCallScreen
import com.piccio.app.ui.chats.ChatScreen
import com.piccio.app.ui.chats.ContactInfoScreen
import com.piccio.app.ui.chats.UserSearchScreen
import com.piccio.app.ui.friends.FriendsScreen
import com.piccio.app.ui.groups.CreateGroupScreen
import com.piccio.app.ui.groups.GroupInfoScreen
import com.piccio.app.ui.home.HomeShellScreen
import com.piccio.app.ui.settings.AboutScreen
import com.piccio.app.ui.settings.LinkedDevicesScreen
import com.piccio.app.ui.settings.MusicLibraryScreen
import com.piccio.app.ui.settings.PrivacySettingsScreen
import com.piccio.app.ui.settings.SafetyNumberScreen
import com.piccio.app.ui.settings.StarredMessagesScreen
import com.piccio.app.ui.settings.TwoFactorSettingsScreen
import com.piccio.app.ui.theme.PiccioColors
import com.piccio.app.ui.theme.PiccioTheme
import kotlinx.coroutines.launch

private sealed interface ScreenRoute {
    data object Home : ScreenRoute
    data object UserSearch : ScreenRoute
    data object CreateGroup : ScreenRoute
    data object LinkedDevices : ScreenRoute
    data object TwoFactorSettings : ScreenRoute
    data object StarredMessages : ScreenRoute
    data object MusicLibrary : ScreenRoute
    data object PrivacySettings : ScreenRoute
    data object Friends : ScreenRoute
    data object About : ScreenRoute
    data class SafetyNumbers(val peerUserId: String?) : ScreenRoute
    data class ContactInfo(val peerUserId: String, val fallbackTitle: String) : ScreenRoute
    data class GroupInfo(val groupId: String) : ScreenRoute
    data class Chat(
        val conversationId: String,
        val isGroup: Boolean,
        val peerUserId: String?,
        val groupId: String?,
        val title: String,
    ) : ScreenRoute
}

class MainActivity : ComponentActivity() {

    private lateinit var container: AppContainer
    private var pendingCallAction: (() -> Unit)? = null
    private val pendingOpenChat = kotlinx.coroutines.flow.MutableStateFlow<ScreenRoute.Chat?>(null)
    private val pendingOpenFriends = kotlinx.coroutines.flow.MutableStateFlow(false)
    private val pendingOpenMusic = kotlinx.coroutines.flow.MutableStateFlow(false)

    private val callPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val micOk = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (micOk) {
            pendingCallAction?.invoke()
        }
        pendingCallAction = null
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* handled silently */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)

        container = (application as PiccioApplication).container
        container.bootstrapAsync()

        // Request Android 13+ notification permission once
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        // Keep screen awake automatically during video calls (only subscribe once authenticated so cold start never eagerly loads CallEngine/DB on main thread)
        lifecycleScope.launch {
            container.authState.collect { st ->
                if (st.status == AuthStatus.AUTHENTICATED) {
                    container.callEngine.keepScreenOn.collect { keepOn ->
                        if (keepOn) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                    }
                }
            }
        }

        handleCallIntent(intent)
        handleNotificationChatIntent(intent)

        setContent {
            PiccioTheme {
                PiccioRoot(
                    container = container,
                    pendingOpenChat = pendingOpenChat,
                    pendingOpenFriends = pendingOpenFriends,
                    pendingOpenMusic = pendingOpenMusic,
                    onConsumePendingChat = { pendingOpenChat.value = null },
                    onConsumePendingFriends = { pendingOpenFriends.value = false },
                    onConsumePendingMusic = { pendingOpenMusic.value = false },
                    onEnsureCallPermissions = { callType, action ->
                        requestCallPermissionsAndRun(callType, action)
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleCallIntent(intent)
        handleNotificationChatIntent(intent)
    }

    private fun handleNotificationChatIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(com.piccio.app.core.music.MusicPlaybackService.EXTRA_OPEN_MUSIC, false) == true) {
            pendingOpenMusic.value = true
            return
        }
        if (intent?.getBooleanExtra(CallNotificationManager.EXTRA_OPEN_FRIENDS, false) == true) {
            pendingOpenFriends.value = true
            return
        }
        val convId = intent?.getStringExtra(CallNotificationManager.EXTRA_CONVERSATION_ID) ?: return
        val isGroup = intent.getBooleanExtra(CallNotificationManager.EXTRA_IS_GROUP, convId.startsWith("group:"))
        val peerId = intent.getStringExtra(CallNotificationManager.EXTRA_PEER_USER_ID)
            ?: if (!isGroup) convId.removePrefix("dm:") else null
        val groupId = intent.getStringExtra(CallNotificationManager.EXTRA_GROUP_ID)
            ?: if (isGroup) convId.removePrefix("group:") else null
        val title = intent.getStringExtra(CallNotificationManager.EXTRA_CONVERSATION_TITLE) ?: "Chat"
        pendingOpenChat.value = ScreenRoute.Chat(
            conversationId = convId,
            isGroup = isGroup,
            peerUserId = peerId,
            groupId = groupId,
            title = title,
        )
    }

    private fun handleCallIntent(intent: Intent?) {
        val callId = intent?.getStringExtra(CallNotificationManager.EXTRA_CALL_ID) ?: return
        val callerUserId = intent.getStringExtra(CallNotificationManager.EXTRA_CALLER_USER_ID) ?: return
        val callType = CallType.fromString(intent.getStringExtra(CallNotificationManager.EXTRA_CALL_TYPE))
        val groupId = intent.getStringExtra(CallNotificationManager.EXTRA_GROUP_ID)
        val callerName = intent.getStringExtra(CallNotificationManager.EXTRA_CALLER_NAME)
        val autoAccept = intent.getBooleanExtra(CallNotificationManager.EXTRA_AUTO_ACCEPT, false)

        lifecycleScope.launch {
            container.callEngine.registerIncomingCallFromPush(
                callId = callId,
                callerUserId = callerUserId,
                callType = callType,
                groupId = groupId,
                callerName = callerName,
            )
            if (autoAccept) {
                requestCallPermissionsAndRun(callType) {
                    container.callEngine.acceptIncomingCall()
                }
            }
        }
    }

    private fun requestCallPermissionsAndRun(callType: CallType, action: () -> Unit) {
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (callType == CallType.VIDEO &&
                ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CAMERA) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.CAMERA)
            }
        }
        if (needed.isEmpty()) {
            action()
        } else {
            pendingCallAction = action
            callPermissionLauncher.launch(needed.toTypedArray())
        }
    }
}

@Composable
private fun PiccioRoot(
    container: AppContainer,
    pendingOpenChat: kotlinx.coroutines.flow.StateFlow<ScreenRoute.Chat?>,
    pendingOpenFriends: kotlinx.coroutines.flow.StateFlow<Boolean>,
    pendingOpenMusic: kotlinx.coroutines.flow.StateFlow<Boolean>,
    onConsumePendingChat: () -> Unit,
    onConsumePendingFriends: () -> Unit,
    onConsumePendingMusic: () -> Unit,
    onEnsureCallPermissions: (CallType, () -> Unit) -> Unit,
) {
    val authState by container.authState.collectAsState()
    val pendingChat by pendingOpenChat.collectAsState()
    val openFriendsFlag by pendingOpenFriends.collectAsState()
    val openMusicFlag by pendingOpenMusic.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val backStack = remember { mutableStateListOf<ScreenRoute>(ScreenRoute.Home) }
    var selectedHomeTab by rememberSaveable { mutableIntStateOf(0) }
    val isAuthenticated = authState.status == AuthStatus.AUTHENTICATED
    val homeOpenMusicTrigger = remember { kotlinx.coroutines.flow.MutableStateFlow(0) }

    LaunchedEffect(isAuthenticated, openMusicFlag) {
        if (isAuthenticated && openMusicFlag) {
            backStack.clear()
            backStack.add(ScreenRoute.Home)
            homeOpenMusicTrigger.value = homeOpenMusicTrigger.value + 1
            onConsumePendingMusic()
        }
    }

    LaunchedEffect(isAuthenticated, pendingChat) {
        val target = pendingChat
        if (isAuthenticated && target != null) {
            backStack.clear()
            backStack.add(ScreenRoute.Home)
            backStack.add(target)
            onConsumePendingChat()
        }
    }

    LaunchedEffect(isAuthenticated, openFriendsFlag) {
        if (isAuthenticated && openFriendsFlag) {
            backStack.clear()
            backStack.add(ScreenRoute.Home)
            backStack.add(ScreenRoute.Friends)
            onConsumePendingFriends()
        }
    }

    // Only touch CallEngine / ChatEngine once authenticated so cold start stays instant
    val callState = if (isAuthenticated) {
        container.callEngine.state.collectAsState().value
    } else {
        com.piccio.app.data.model.ActiveCallState()
    }
    val voiceState = if (isAuthenticated) {
        container.voicePlayer.state.collectAsState().value
    } else {
        com.piccio.app.core.media.VoicePlaybackState()
    }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val rootView = LocalView.current
    var callMinimized by remember { mutableStateOf(false) }

    LaunchedEffect(callState.isActive, callState.phase) {
        if (!callState.isActive || callState.phase == CallPhase.INCOMING_RINGING) {
            callMinimized = false
        }
        if (callState.isActive && !callMinimized) {
            // Immediately drop chat input focus & soft keyboard so incoming/active call controls are never covered
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
            runCatching {
                val imm = rootView.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.hideSoftInputFromWindow(rootView.windowToken, 0)
            }
            if (isAuthenticated) {
                container.voicePlayer.stop()
                if (callState.phase == CallPhase.INCOMING_RINGING || callState.phase == CallPhase.OUTGOING_RINGING) {
                    container.jamEngine.pauseForCall()
                }
            }
        }
    }

    fun showToast(msg: String) {
        val clean = msg.trim()
            .replace(Regex("^(validation error|bad request|error):\\s*", RegexOption.IGNORE_CASE), "")
            .trim()
        if (clean.isEmpty()) return
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(clean)
        }
    }

    LaunchedEffect(isAuthenticated) {
        if (!isAuthenticated) return@LaunchedEffect
        launch { container.callEngine.errors.collect { showToast(it) } }
        launch { container.chatEngine.errors.collect { showToast(it) } }
        launch { container.socialRepo.events.collect { showToast(it) } }
        launch { container.gameEngine.events.collect { showToast(it) } }
    }

    LaunchedEffect(authState.status) {
        if (authState.status != AuthStatus.AUTHENTICATED) {
            backStack.clear()
            backStack.add(ScreenRoute.Home)
            selectedHomeTab = 0
        }
    }

    fun push(route: ScreenRoute) {
        backStack.add(route)
    }

    fun pop() {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }

    BackHandler(enabled = authState.status == AuthStatus.AUTHENTICATED && backStack.size > 1 && (!callState.isActive || callMinimized)) {
        pop()
    }

    val isChatTop = authState.status == AuthStatus.AUTHENTICATED && backStack.lastOrNull() is ScreenRoute.Chat

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = if (isChatTop) androidx.compose.ui.graphics.Color(0xFF161717) else PiccioColors.DarkBg,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(
                        bottom = if (isChatTop) 14.dp else 84.dp,
                        start = 18.dp,
                        end = 18.dp,
                    ),
                ) { data ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xF21C1F26))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = data.visuals.message,
                            color = Color(0xFFF3F4F6),
                            fontSize = 13.5.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Normal,
                        )
                    }
                }
            },
        ) { _ ->
            val topChatConvId = (backStack.lastOrNull() as? ScreenRoute.Chat)?.conversationId
            val showMinimizedCallBar = authState.status == AuthStatus.AUTHENTICATED &&
                callState.isActive &&
                callMinimized
            val showGlobalVoiceBar = isAuthenticated &&
                !callState.isActive &&
                voiceState.messageId != null &&
                voiceState.conversationId != topChatConvId
            val hasTopOverlayBanner = showMinimizedCallBar || showGlobalVoiceBar

            Column(modifier = Modifier.fillMaxSize()) {
                // Docked iOS Top Call / Voice Banner (pushes screen content cleanly below so header icons are NEVER covered)
                if (showMinimizedCallBar) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF102A20))
                            .statusBarsPadding(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { callMinimized = false }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF30D158)),
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Rounded.PhoneInTalk,
                                contentDescription = "Active Call",
                                tint = Color(0xFF30D158),
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = callState.displayTitle,
                                color = Color(0xFFECEFF4),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (callState.isOnHold) "On hold" else "Return",
                                color = Color(0xFF30D158),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.width(10.dp))
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFE5484D))
                                    .clickable { container.callEngine.endCall() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CallEnd,
                                    contentDescription = "End Call",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = Color(0xFF30D158).copy(alpha = 0.22f),
                        )
                    }
                } else if (showGlobalVoiceBar) {
                    GlobalVoiceMiniPlayer(
                        state = voiceState,
                        onTogglePlayPause = { container.voicePlayer.toggleCurrentPlayPause() },
                        onSeek = { frac -> container.voicePlayer.seekCurrentTo(frac) },
                        onCycleSpeed = { container.voicePlayer.cycleSpeed() },
                        onClose = { container.voicePlayer.stop() },
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .let { mod ->
                            if (hasTopOverlayBanner) mod.consumeWindowInsets(WindowInsets.statusBars)
                            else mod
                        },
                ) {
                when (authState.status) {
                    AuthStatus.INITIALIZING -> Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(PiccioColors.DarkBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_piccio_mark),
                            contentDescription = "Piccio",
                            modifier = Modifier.size(88.dp),
                        )
                    }

                    AuthStatus.UNAUTHENTICATED -> AuthScreen(
                        authState = authState,
                        onLogin = { u, p, totp, recovery -> container.login(u, p, totp, recovery) },
                        onCancelTotp = { container.clearTotpPrompt() },
                        onRegister = { u, d, p -> container.register(u, d, p) },
                    )

                    AuthStatus.AUTHENTICATED -> when (val top = backStack.lastOrNull() ?: ScreenRoute.Home) {
                        is ScreenRoute.Home -> HomeShellScreen(
                            container = container,
                            selectedTab = selectedHomeTab,
                            onSelectTab = { selectedHomeTab = it },
                            openMusicTrigger = homeOpenMusicTrigger.collectAsState().value,
                            onOpenConversation = { conv ->
                                push(
                                    ScreenRoute.Chat(
                                        conversationId = conv.conversationId,
                                        isGroup = conv.isGroup,
                                        peerUserId = conv.peerUserId,
                                        groupId = conv.groupId,
                                        title = conv.title,
                                    ),
                                )
                            },
                            onMessageUser = { user ->
                                scope.launch {
                                    container.db.ensureDmConversation(user)
                                    push(
                                        ScreenRoute.Chat(
                                            conversationId = ChatMessage.dmConversationId(user.id),
                                            isGroup = false,
                                            peerUserId = user.id,
                                            groupId = null,
                                            title = user.bestName,
                                        ),
                                    )
                                }
                            },
                            onOpenUserSearch = { push(ScreenRoute.UserSearch) },
                            onOpenCreateGroup = { push(ScreenRoute.CreateGroup) },
                            onOpenLinkedDevices = { push(ScreenRoute.LinkedDevices) },
                            onOpenTwoFactor = { push(ScreenRoute.TwoFactorSettings) },
                            onOpenStarredMessages = { push(ScreenRoute.StarredMessages) },
                            onOpenMusicLibrary = { push(ScreenRoute.MusicLibrary) },
                            onOpenPrivacySettings = { push(ScreenRoute.PrivacySettings) },
                            onOpenFriends = { push(ScreenRoute.Friends) },
                            onOpenAbout = { push(ScreenRoute.About) },
                            onOpenSafetyNumbers = { peer -> push(ScreenRoute.SafetyNumbers(peer)) },
                            onShowMessage = ::showToast,
                        )

                        is ScreenRoute.UserSearch -> UserSearchScreen(
                            container = container,
                            onBack = ::pop,
                            onSelectUser = { user ->
                                scope.launch {
                                    container.db.ensureDmConversation(user)
                                    pop()
                                    push(
                                        ScreenRoute.Chat(
                                            conversationId = ChatMessage.dmConversationId(user.id),
                                            isGroup = false,
                                            peerUserId = user.id,
                                            groupId = null,
                                            title = user.bestName,
                                        ),
                                    )
                                }
                            },
                        )

                        is ScreenRoute.CreateGroup -> CreateGroupScreen(
                            container = container,
                            onBack = ::pop,
                            onGroupCreated = { detail ->
                                pop()
                                push(
                                    ScreenRoute.Chat(
                                        conversationId = ChatMessage.groupConversationId(detail.group.id),
                                        isGroup = true,
                                        peerUserId = null,
                                        groupId = detail.group.id,
                                        title = detail.group.name,
                                    ),
                                )
                            },
                            onShowMessage = ::showToast,
                        )

                        is ScreenRoute.GroupInfo -> GroupInfoScreen(
                            container = container,
                            groupId = top.groupId,
                            onBack = ::pop,
                            onLeftGroup = {
                                backStack.clear()
                                backStack.add(ScreenRoute.Home)
                            },
                            onStartGroupCall = { gId, gName, type ->
                                onEnsureCallPermissions(type) {
                                    container.callEngine.startOrJoinGroupCall(gId, gName, type)
                                }
                            },
                            onShowMessage = ::showToast,
                        )

                        is ScreenRoute.LinkedDevices -> LinkedDevicesScreen(
                            container = container,
                            onBack = ::pop,
                            onShowMessage = ::showToast,
                        )

                        is ScreenRoute.TwoFactorSettings -> TwoFactorSettingsScreen(
                            container = container,
                            onBack = ::pop,
                            onShowMessage = ::showToast,
                        )

                        is ScreenRoute.StarredMessages -> StarredMessagesScreen(
                            container = container,
                            onBack = ::pop,
                            onOpenChat = { convId, isGrp, peerId, gId, convTitle ->
                                pop()
                                push(
                                    ScreenRoute.Chat(
                                        conversationId = convId,
                                        isGroup = isGrp,
                                        peerUserId = peerId,
                                        groupId = gId,
                                        title = convTitle,
                                    ),
                                )
                            },
                        )

                        is ScreenRoute.MusicLibrary -> MusicLibraryScreen(
                            container = container,
                            onBack = ::pop,
                            onShowMessage = ::showToast,
                        )

                        is ScreenRoute.PrivacySettings -> PrivacySettingsScreen(
                            container = container,
                            onBack = ::pop,
                            onShowMessage = ::showToast,
                        )

                        is ScreenRoute.About -> AboutScreen(onBack = ::pop)

                        is ScreenRoute.Friends -> FriendsScreen(
                            container = container,
                            onBack = ::pop,
                            onOpenUserSearch = { push(ScreenRoute.UserSearch) },
                            onMessageFriend = { user ->
                                scope.launch {
                                    container.db.ensureDmConversation(user)
                                    push(
                                        ScreenRoute.Chat(
                                            conversationId = ChatMessage.dmConversationId(user.id),
                                            isGroup = false,
                                            peerUserId = user.id,
                                            groupId = null,
                                            title = user.bestName,
                                        ),
                                    )
                                }
                            },
                            onShowMessage = ::showToast,
                        )

                        is ScreenRoute.SafetyNumbers -> SafetyNumberScreen(
                            container = container,
                            initialPeerUserId = top.peerUserId,
                            onBack = ::pop,
                        )

                        is ScreenRoute.ContactInfo -> ContactInfoScreen(
                            container = container,
                            peerUserId = top.peerUserId,
                            fallbackTitle = top.fallbackTitle,
                            onBack = ::pop,
                            onRequestCall = { callType ->
                                onEnsureCallPermissions(callType) {
                                    container.callEngine.startP2PCall(
                                        top.peerUserId,
                                        top.fallbackTitle,
                                        callType,
                                    )
                                }
                            },
                            onOpenSafetyNumber = { push(ScreenRoute.SafetyNumbers(top.peerUserId)) },
                            onShowMessage = ::showToast,
                        )

                        is ScreenRoute.Chat -> ChatScreen(
                            container = container,
                            conversationId = top.conversationId,
                            isGroup = top.isGroup,
                            peerUserId = top.peerUserId,
                            groupId = top.groupId,
                            title = top.title,
                            onBack = ::pop,
                            onOpenGroupInfo = { gId -> push(ScreenRoute.GroupInfo(gId)) },
                            onOpenSafetyNumber = { pId ->
                                push(ScreenRoute.ContactInfo(peerUserId = pId, fallbackTitle = top.title))
                            },
                            onRequestCall = { callType ->
                                onEnsureCallPermissions(callType) {
                                    if (top.isGroup && top.groupId != null) {
                                        container.callEngine.startOrJoinGroupCall(
                                            top.groupId,
                                            top.title,
                                            callType,
                                        )
                                    } else if (top.peerUserId != null) {
                                        container.callEngine.startP2PCall(
                                            top.peerUserId,
                                            top.title,
                                            callType,
                                        )
                                    }
                                }
                            },
                            onShowMessage = ::showToast,
                        )
                    }
                }
                }
            }
        }

        // Full-screen ActiveCallScreen overlay preserving underlying chat stack
        if (authState.status == AuthStatus.AUTHENTICATED && callState.isActive && !callMinimized) {
            ActiveCallScreen(
                container = container,
                onAcceptCall = { callType ->
                    onEnsureCallPermissions(callType) {
                        container.callEngine.acceptIncomingCall()
                    }
                },
                onSwitchToVideo = {
                    onEnsureCallPermissions(CallType.VIDEO) {
                        container.callEngine.requestSwitchToVideo()
                    }
                },
                onAcceptVideoRequest = {
                    onEnsureCallPermissions(CallType.VIDEO) {
                        container.callEngine.respondToVideoRequest(accept = true)
                    }
                },
                onDeclineVideoRequest = {
                    container.callEngine.respondToVideoRequest(accept = false)
                },
                onDeclineAndMessage = { peerId, grpId, callTitle ->
                    val convId = when {
                        !grpId.isNullOrBlank() -> ChatMessage.groupConversationId(grpId)
                        !peerId.isNullOrBlank() -> ChatMessage.dmConversationId(peerId)
                        else -> null
                    }
                    if (convId != null) {
                        val isGrp = !grpId.isNullOrBlank()
                        backStack.clear()
                        backStack.add(ScreenRoute.Home)
                        backStack.add(
                            ScreenRoute.Chat(
                                conversationId = convId,
                                isGroup = isGrp,
                                peerUserId = peerId,
                                groupId = grpId,
                                title = callTitle,
                            ),
                        )
                    }
                },
                onMinimizeToChat = { peerId, grpId, callTitle ->
                    callMinimized = true
                    val convId = when {
                        !grpId.isNullOrBlank() -> ChatMessage.groupConversationId(grpId)
                        !peerId.isNullOrBlank() -> ChatMessage.dmConversationId(peerId)
                        else -> null
                    }
                    if (convId != null && (backStack.lastOrNull() as? ScreenRoute.Chat)?.conversationId != convId) {
                        val isGrp = !grpId.isNullOrBlank()
                        backStack.clear()
                        backStack.add(ScreenRoute.Home)
                        backStack.add(
                            ScreenRoute.Chat(
                                conversationId = convId,
                                isGroup = isGrp,
                                peerUserId = peerId,
                                groupId = grpId,
                                title = callTitle,
                            ),
                        )
                    }
                },
                onShowMessage = ::showToast,
            )
        }
    }
}

@Composable
private fun GlobalVoiceMiniPlayer(
    state: com.piccio.app.core.media.VoicePlaybackState,
    onTogglePlayPause: () -> Unit,
    onSeek: (Float) -> Unit,
    onCycleSpeed: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val speedLabel = when {
        state.speed >= 1.9f -> "2x"
        state.speed >= 1.4f -> "1.5x"
        else -> "1x"
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF11141B))
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.13f))
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (state.isPlaying) "Pause" else "Play",
                    tint = Color(0xFFECEFF4),
                    modifier = Modifier.size(17.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = state.senderTitle.ifBlank { "Voice message" },
                        color = Color(0xFFECEFF4),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = ChatMessage.formatDuration(state.elapsedSec),
                        color = Color(0xFF8C94A3),
                        fontSize = 11.sp,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                        .pointerInput(state.messageId) {
                            detectTapGestures { offset ->
                                if (size.width > 0) {
                                    onSeek((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                                }
                            }
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(state.progress.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color(0xFF5EEAD4)),
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.09f))
                    .clickable(onClick = onCycleSpeed)
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = speedLabel,
                    color = Color(0xFFECEFF4),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.width(2.dp))
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Stop Voice Message",
                    tint = Color(0xFF8C94A3),
                    modifier = Modifier.size(17.dp),
                )
            }
        }
        HorizontalDivider(
            thickness = 0.5.dp,
            color = Color.White.copy(alpha = 0.07f),
        )
    }
}
