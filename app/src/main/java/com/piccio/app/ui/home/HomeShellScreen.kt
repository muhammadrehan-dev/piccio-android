package com.piccio.app.ui.home

import android.content.Context
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piccio.app.core.di.AppContainer
import com.piccio.app.data.model.CallOutcome
import com.piccio.app.data.model.ConversationSummary
import com.piccio.app.data.model.PublicUser
import com.piccio.app.ui.calls.CallsHistoryScreen
import com.piccio.app.ui.chats.ChatsListScreen
import com.piccio.app.ui.friends.FriendsScreen
import com.piccio.app.ui.music.FullScreenMusicPlayerDialog
import com.piccio.app.ui.music.MusicScreen
import com.piccio.app.ui.music.SimpMusicMiniPlayer
import com.piccio.app.ui.settings.SettingsScreen
import com.piccio.app.ui.theme.GlassAmbientBackground
import com.piccio.app.ui.theme.PiccioColors
import com.piccio.app.ui.theme.glassSurface

private const val PREFS_UI = "piccio_ui_prefs"
private const val KEY_CALLS_SEEN_AT_MS = "calls_seen_at_ms"

/**
 * Minimal iOS Liquid Glass shell with slim GPU-accelerated 5-tab dock:
 * 0: Chats | 1: Groups | 2: Calls | 3: Friends | 4: Settings
 * Neutral smoked glass primary surfaces, iOS Blue strictly as secondary badge accent.
 */
@Composable
fun HomeShellScreen(
    container: AppContainer,
    openMusicTrigger: Int = 0,
    onOpenConversation: (ConversationSummary) -> Unit,
    onMessageUser: (PublicUser) -> Unit,
    onOpenUserSearch: () -> Unit,
    onOpenCreateGroup: () -> Unit,
    onOpenLinkedDevices: () -> Unit,
    onOpenTwoFactor: () -> Unit,
    onOpenStarredMessages: () -> Unit,
    onOpenMusicLibrary: () -> Unit,
    onOpenPrivacySettings: () -> Unit,
    onOpenFriends: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenSafetyNumbers: (String?) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences(PREFS_UI, Context.MODE_PRIVATE) }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var lastCallsViewedAtMs by remember {
        mutableLongStateOf(prefs.getLong(KEY_CALLS_SEEN_AT_MS, 0L))
    }

    val conversations by container.db.observeConversations().collectAsState(initial = emptyList())
    val callLogs by container.db.observeCallLogs().collectAsState(initial = emptyList())
    val incomingRequests by container.socialRepo.incomingRequests.collectAsState()
    val jamState by container.jamEngine.state.collectAsState()
    val likedTracks by container.jamEngine.likedTracks.collectAsState()
    var showFullMusicPlayer by remember { mutableStateOf(false) }

    LaunchedEffect(openMusicTrigger) {
        if (openMusicTrigger > 0) {
            selectedTab = 1
            if (jamState.active && jamState.track != null) {
                showFullMusicPlayer = true
            }
        }
    }

    val totalUnreadChats = remember(conversations) {
        conversations.sumOf { it.unreadCount }
    }
    val unseenMissedCalls = remember(callLogs, lastCallsViewedAtMs) {
        callLogs.count { it.outcome == CallOutcome.MISSED && it.createdAtMs > lastCallsViewedAtMs }
    }

    // Clear the missed-call badge immediately once the user opens/views the Calls tab
    val latestCallTs = callLogs.firstOrNull()?.createdAtMs ?: 0L
    LaunchedEffect(selectedTab, latestCallTs) {
        if (selectedTab == 2) {
            val seenTs = maxOf(System.currentTimeMillis(), latestCallTs)
            if (seenTs > lastCallsViewedAtMs) {
                lastCallsViewedAtMs = seenTs
                prefs.edit().putLong(KEY_CALLS_SEEN_AT_MS, seenTs).apply()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        GlassAmbientBackground(modifier = Modifier.fillMaxSize())

        // Lazy-mount each tab once on first visit, then keep alive with zero draw/touch cost when hidden
        var visitedMusic by rememberSaveable { mutableStateOf(false) }
        var visitedCalls by rememberSaveable { mutableStateOf(false) }
        var visitedFriends by rememberSaveable { mutableStateOf(false) }
        var visitedSettings by rememberSaveable { mutableStateOf(false) }
        if (selectedTab == 1) visitedMusic = true
        if (selectedTab == 2) visitedCalls = true
        if (selectedTab == 3) visitedFriends = true
        if (selectedTab == 4) visitedSettings = true

        Box(modifier = Modifier.fillMaxSize()) {
            TabLayer(visible = selectedTab == 0) {
                ChatsListScreen(
                    container = container,
                    conversations = conversations,
                    groupsOnly = false,
                    onOpenConversation = onOpenConversation,
                    onOpenUserSearch = onOpenUserSearch,
                    onOpenCreateGroup = onOpenCreateGroup,
                    onOpenFriends = { selectedTab = 3 },
                    onOpenLinkedDevices = onOpenLinkedDevices,
                    onOpenSafetyNumbers = { onOpenSafetyNumbers(null) },
                )
            }
            if (visitedMusic) {
                TabLayer(visible = selectedTab == 1) {
                    MusicScreen(
                        container = container,
                        onOpenFullPlayer = { showFullMusicPlayer = true },
                        onShowMessage = onShowMessage,
                    )
                }
            }
            if (visitedCalls) {
                TabLayer(visible = selectedTab == 2) {
                    CallsHistoryScreen(
                        container = container,
                        conversations = conversations,
                    )
                }
            }
            if (visitedFriends) {
                TabLayer(visible = selectedTab == 3) {
                    FriendsScreen(
                        container = container,
                        embeddedInTab = true,
                        onOpenUserSearch = onOpenUserSearch,
                        onMessageFriend = onMessageUser,
                        onShowMessage = onShowMessage,
                    )
                }
            }
            if (visitedSettings) {
                TabLayer(visible = selectedTab == 4) {
                    SettingsScreen(
                        container = container,
                        onOpenLinkedDevices = onOpenLinkedDevices,
                        onOpenTwoFactor = onOpenTwoFactor,
                        onOpenStarredMessages = onOpenStarredMessages,
                        onOpenMusicLibrary = onOpenMusicLibrary,
                        onOpenPrivacySettings = onOpenPrivacySettings,
                        onOpenFriends = onOpenFriends,
                        onOpenAbout = onOpenAbout,
                        onOpenSafetyNumbers = { onOpenSafetyNumbers(null) },
                        bottomBarClearance = if (jamState.active && jamState.track != null) 196.dp else 124.dp,
                    )
                }
            }
        }

        // Floating SimpMusic Mini-Player + Slim 5-tab iOS Liquid Glass capsule
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (jamState.active && jamState.track != null) {
                val curTrack = jamState.track!!
                val isLiked = likedTracks.any { it.trackId == curTrack.trackId }
                SimpMusicMiniPlayer(
                    jamState = jamState,
                    isLiked = isLiked,
                    onExpand = { showFullMusicPlayer = true },
                    onToggleLike = { container.jamEngine.toggleLike(curTrack) },
                    onTogglePlayPause = { container.jamEngine.togglePlayPause() },
                    onNext = { container.jamEngine.skipNext() },
                    onClose = {
                        if (jamState.isJamSynced) {
                            container.jamEngine.sendControl(jamState.peerUserId, jamState.groupId, "stop")
                        } else {
                            container.jamEngine.stopLocalPlayback()
                        }
                    },
                    modifier = Modifier.widthIn(max = 400.dp),
                )
            }

            val dockShape = remember { RoundedCornerShape(28.dp) }
            val activePillShape = remember { RoundedCornerShape(24.dp) }

            BoxWithConstraints(
                modifier = Modifier
                    .widthIn(max = 400.dp)
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(dockShape)
                    .background(Color(0xEE12151B))
                    .glassSurface(
                        shape = dockShape,
                        fillColor = Color(0xCC12151B),
                        borderWidth = 0.7.dp,
                    )
                    .padding(4.dp),
            ) {
                val tabWidth = maxWidth / 5
                val tabWidthPx = with(LocalDensity.current) { tabWidth.toPx() }
                val animatedFraction = animateFloatAsState(
                    targetValue = selectedTab.toFloat(),
                    animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                    label = "pillSlideFraction",
                )

                // Clean sleek frosted active pill with subtle horizontal breathing inset
                Box(
                    modifier = Modifier
                        .width(tabWidth)
                        .fillMaxHeight()
                        .graphicsLayer {
                            translationX = animatedFraction.value * tabWidthPx
                        }
                        .padding(horizontal = 2.dp)
                        .clip(activePillShape)
                        .background(Color.White.copy(alpha = 0.14f)),
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassDockItem(
                        label = "Chats",
                        icon = if (selectedTab == 0) Icons.Rounded.ChatBubble else Icons.Outlined.ChatBubbleOutline,
                        selected = selectedTab == 0,
                        badgeCount = totalUnreadChats,
                        onClick = { selectedTab = 0 },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    GlassDockItem(
                        label = "Haze",
                        icon = if (selectedTab == 1) Icons.Rounded.LibraryMusic else Icons.Outlined.LibraryMusic,
                        selected = selectedTab == 1,
                        badgeCount = 0,
                        showActiveDot = jamState.active && jamState.isPlaying,
                        onClick = { selectedTab = 1 },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    GlassDockItem(
                        label = "Calls",
                        icon = if (selectedTab == 2) Icons.Rounded.Call else Icons.Outlined.Call,
                        selected = selectedTab == 2,
                        badgeCount = unseenMissedCalls,
                        onClick = { selectedTab = 2 },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    GlassDockItem(
                        label = "Friends",
                        icon = if (selectedTab == 3) Icons.Rounded.PersonAdd else Icons.Outlined.PersonAdd,
                        selected = selectedTab == 3,
                        badgeCount = incomingRequests.size,
                        onClick = { selectedTab = 3 },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    GlassDockItem(
                        label = "Profile",
                        icon = if (selectedTab == 4) Icons.Rounded.Person else Icons.Outlined.Person,
                        selected = selectedTab == 4,
                        badgeCount = 0,
                        onClick = { selectedTab = 4 },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        }
    }

    if (showFullMusicPlayer && jamState.active && jamState.track != null) {
        FullScreenMusicPlayerDialog(
            container = container,
            conversations = conversations,
            onShowMessage = onShowMessage,
            onDismiss = { showFullMusicPlayer = false },
        )
    }
}

@Composable
private fun TabLayer(
    visible: Boolean,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .layout { measurable, constraints ->
                if (!visible) {
                    layout(0, 0) {}
                } else {
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) {
                        placeable.place(0, 0)
                    }
                }
            },
    ) {
        content()
    }
}

@Composable
private fun GlassDockItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    badgeCount: Int,
    showActiveDot: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = if (selected) Color.White else PiccioColors.DarkTextSecondary
    val iconScale = animateFloatAsState(
        targetValue = if (selected) 1.07f else 1.0f,
        animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing),
        label = "dockIconScale",
    )

    Column(
        modifier = modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick,
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        val s = iconScale.value
                        scaleX = s
                        scaleY = s
                    },
            )
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .offset(x = 8.dp, y = (-4).dp)
                        .clip(CircleShape)
                        .background(PiccioColors.IosBlue)
                        .padding(horizontal = 4.5.dp, vertical = 0.5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else "$badgeCount",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 10.sp,
                    )
                }
            } else if (showActiveDot) {
                Box(
                    modifier = Modifier
                        .offset(x = 5.dp, y = (-2).dp)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(PiccioColors.IosBlue),
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 9.5.sp,
            lineHeight = 11.sp,
            maxLines = 1,
            softWrap = false,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = tint,
        )
    }
}
