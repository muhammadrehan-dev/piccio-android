package com.piccio.app.ui.chats

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.VerifiedUser
import com.piccio.app.ui.games.ChessGameDialog
import com.piccio.app.ui.games.ChessPlayMode
import com.piccio.app.ui.games.OfflineGamesHubSheet
import com.piccio.app.ui.games.OfflineLudoDialog
import com.piccio.app.ui.games.OfflinePokerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.piccio.app.core.di.AppContainer
import com.piccio.app.core.network.WsConnectionState
import com.piccio.app.data.model.ConversationSummary
import com.piccio.app.data.model.MessageStatus
import com.piccio.app.ui.theme.GlassCircleButton
import com.piccio.app.ui.theme.PiccioColors
import com.piccio.app.ui.theme.bouncyClick
import com.piccio.app.ui.theme.glassSurface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatsListScreen(
    container: AppContainer,
    conversations: List<ConversationSummary>,
    groupsOnly: Boolean = false,
    onOpenConversation: (ConversationSummary) -> Unit,
    onOpenUserSearch: () -> Unit,
    onOpenCreateGroup: () -> Unit,
    onOpenFriends: () -> Unit = {},
    onOpenLinkedDevices: () -> Unit = {},
    onOpenSafetyNumbers: () -> Unit = {},
) {
    // 0 = All, 1 = Unread, 2 = Groups
    var filterIndex by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showGamesHub by remember { mutableStateOf(false) }
    var showOfflineChessBot by remember { mutableStateOf(false) }
    var showLearnChess by remember { mutableStateOf(false) }
    var showOfflinePoker by remember { mutableStateOf(false) }
    var showOfflineLudo by remember { mutableStateOf(false) }

    val wsState by container.wsClient.connectionState.collectAsState()
    val presenceMap by container.chatEngine.presenceMap.collectAsState()
    val typingMap by container.chatEngine.typingMap.collectAsState()
    val incomingRequests by container.socialRepo.incomingRequests.collectAsState()

    val scopedConversations = remember(conversations, groupsOnly) {
        if (groupsOnly) conversations.filter { it.isGroup }
        else conversations
    }

    val unreadChatsCount = remember(scopedConversations) {
        scopedConversations.count { it.unreadCount > 0 }
    }
    val groupsCount = remember(scopedConversations) {
        scopedConversations.count { it.isGroup }
    }

    val filtered = remember(scopedConversations, filterIndex, searchQuery) {
        val byTab = when (filterIndex) {
            1 -> scopedConversations.filter { it.unreadCount > 0 }
            2 -> scopedConversations.filter { it.isGroup }
            else -> scopedConversations
        }
        val q = searchQuery.trim()
        if (q.isEmpty()) byTab
        else byTab.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.lastMessagePreview.contains(q, ignoreCase = true)
        }
    }

    val dmPeerIds = remember(filtered) {
        filtered.mapNotNull { if (!it.isGroup) it.peerUserId else null }
    }
    LaunchedEffect(dmPeerIds) {
        if (dmPeerIds.isNotEmpty()) {
            container.chatEngine.subscribePresence(dmPeerIds)
            container.authRepo.refreshContactsProfiles(dmPeerIds)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        // 1. Top circular glass action bar (matching screenshot: (...) on left, Group & green (+) on right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box {
                GlassCircleButton(onClick = { showMoreMenu = true }, size = 34.dp) {
                    Icon(
                        Icons.Rounded.MoreHoriz,
                        contentDescription = "More",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp),
                    )
                }
                DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false },
                    shape = RoundedCornerShape(14.dp),
                    containerColor = Color(0xFA181B22),
                    border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.08f)),
                ) {
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.GroupAdd,
                                contentDescription = null,
                                tint = PiccioColors.SoftActionIcon,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        text = { Text("New Group", color = Color(0xFFECEFF4), fontSize = 14.sp) },
                        onClick = {
                            showMoreMenu = false
                            onOpenCreateGroup()
                        },
                    )
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = Color.White.copy(alpha = 0.07f),
                    )
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Devices,
                                contentDescription = null,
                                tint = PiccioColors.SoftActionIcon,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        text = { Text("Linked Devices", color = Color(0xFFECEFF4), fontSize = 14.sp) },
                        onClick = {
                            showMoreMenu = false
                            onOpenLinkedDevices()
                        },
                    )
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = Color.White.copy(alpha = 0.07f),
                    )
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = PiccioColors.SoftActionIcon,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        text = { Text("Safety Numbers", color = Color(0xFFECEFF4), fontSize = 14.sp) },
                        onClick = {
                            showMoreMenu = false
                            onOpenSafetyNumbers()
                        },
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!groupsOnly) {
                    GlassCircleButton(onClick = { showGamesHub = true }, size = 34.dp) {
                        Icon(
                            Icons.Rounded.SportsEsports,
                            contentDescription = "Games & Practice",
                            tint = PiccioColors.SoftActionIcon,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    GlassCircleButton(onClick = onOpenCreateGroup, size = 34.dp) {
                        Icon(
                            Icons.Rounded.GroupAdd,
                            contentDescription = "New Group",
                            tint = PiccioColors.SoftActionIcon,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                // Minimal iOS frosted '+' action button (matching sleek dark chat header theme)
                GlassCircleButton(
                    onClick = if (groupsOnly) onOpenCreateGroup else onOpenUserSearch,
                    size = 34.dp,
                    fillColor = Color(0x28FFFFFF),
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = if (groupsOnly) "New Group" else "New Chat",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // 2. Large iOS 'Chats' / 'Groups' title + live WebSocket connection dot
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (groupsOnly) "Groups" else "Chats",
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                letterSpacing = (-0.5).sp,
            )
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(
                        when (wsState) {
                            WsConnectionState.CONNECTED -> PiccioColors.OnlineDot
                            WsConnectionState.CONNECTING -> Color(0xFFFFC107)
                            WsConnectionState.DISCONNECTED -> Color.Gray
                        },
                    ),
            )
        }

        Spacer(Modifier.height(10.dp))

        // 3. Frosted Glass Pill Search Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(42.dp)
                .glassSurface(
                    shape = RoundedCornerShape(14.dp),
                    fillColor = PiccioColors.GlassFillLight,
                )
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.Search,
                contentDescription = "Search",
                tint = PiccioColors.DarkTextSecondary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = when {
                            groupsOnly && filterIndex == 1 -> "Search unread groups"
                            groupsOnly || filterIndex == 2 -> "Search groups"
                            filterIndex == 1 -> "Search unread chats"
                            else -> "Search chats"
                        },
                        color = PiccioColors.DarkTextSecondary,
                        fontSize = 15.sp,
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                    cursorBrush = SolidColor(PiccioColors.IosBlue),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (searchQuery.isNotEmpty()) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Clear",
                    tint = PiccioColors.DarkTextSecondary,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { searchQuery = "" },
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // 4. Horizontal Glass Filter Chips (All | Unread | Groups)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassFilterPill(
                label = "All",
                selected = filterIndex == 0,
                onClick = { filterIndex = 0 },
            )
            GlassFilterPill(
                label = if (unreadChatsCount > 0) "Unread $unreadChatsCount" else "Unread",
                selected = filterIndex == 1,
                onClick = { filterIndex = 1 },
            )
            if (!groupsOnly) {
                GlassFilterPill(
                    label = if (groupsCount > 0) "Groups $groupsCount" else "Groups",
                    selected = filterIndex == 2,
                    onClick = { filterIndex = 2 },
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // 5. Conversations List
        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 96.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .padding(horizontal = 28.dp)
                        .glassSurface(shape = RoundedCornerShape(24.dp))
                        .padding(horizontal = 24.dp, vertical = 22.dp),
                ) {
                    Text(
                        text = when {
                            searchQuery.isNotBlank() -> "No matching local chats"
                            filterIndex == 1 -> "All caught up!"
                            filterIndex == 2 -> "No encrypted groups yet"
                            else -> "No encrypted chats yet"
                        },
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (searchQuery.isNotBlank()) {
                            "Tap below to search all Piccio users."
                        } else {
                            "Tap + at the top right to find contacts or start an E2EE group."
                        },
                        fontSize = 13.sp,
                        color = PiccioColors.DarkTextSecondary,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(PiccioColors.IosBlue)
                            .clickable(onClick = onOpenUserSearch)
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.PersonSearch,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Find People",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(bottom = 124.dp),
            ) {
                items(filtered, key = { it.conversationId }) { conv ->
                    val isOnline = !conv.isGroup &&
                        conv.peerUserId != null &&
                        (presenceMap[conv.peerUserId]?.isOnline == true)
                    val isTyping = !typingMap[conv.conversationId].isNullOrEmpty()
                    ConversationRow(
                        conv = conv,
                        isOnline = isOnline,
                        isTyping = isTyping,
                        onClick = { onOpenConversation(conv) },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 80.dp, end = 16.dp),
                        thickness = 0.6.dp,
                        color = Color.White.copy(alpha = 0.08f),
                    )
                }

                if (searchQuery.isNotBlank()) {
                    item(key = "find_global_user") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Search all Piccio users for \"$searchQuery\"",
                                color = PiccioColors.IosBlueLight,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = onOpenUserSearch)
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showGamesHub) {
        OfflineGamesHubSheet(
            onPlayChessBots = { showOfflineChessBot = true },
            onLearnChess = { showLearnChess = true },
            onPlayPokerBots = { showOfflinePoker = true },
            onPlayLudoBots = { showOfflineLudo = true },
            onDismiss = { showGamesHub = false },
        )
    }

    if (showOfflineChessBot) {
        ChessGameDialog(
            container = container,
            initialMode = ChessPlayMode.BOT,
            onDismiss = { showOfflineChessBot = false },
        )
    }

    if (showLearnChess) {
        ChessGameDialog(
            container = container,
            initialMode = ChessPlayMode.TUTORIAL,
            onDismiss = { showLearnChess = false },
        )
    }

    if (showOfflinePoker) {
        OfflinePokerDialog(
            humanName = container.vault.currentUser?.bestName?.ifBlank { null } ?: "You",
            onDismiss = { showOfflinePoker = false },
        )
    }

    if (showOfflineLudo) {
        OfflineLudoDialog(
            humanName = container.vault.currentUser?.bestName?.ifBlank { null } ?: "You",
            onDismiss = { showOfflineLudo = false },
        )
    }
}

@Composable
private fun GlassFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val fill by animateColorAsState(
        targetValue = if (selected) PiccioColors.GlassActiveNeutralFill else PiccioColors.GlassFillLight,
        animationSpec = tween(160),
        label = "chipFill",
    )
    val borderStart by animateColorAsState(
        targetValue = if (selected) PiccioColors.GlassActiveNeutralBorder else PiccioColors.GlassSheenTop,
        animationSpec = tween(160),
        label = "chipBorderStart",
    )
    val borderEnd by animateColorAsState(
        targetValue = if (selected) Color.White.copy(alpha = 0.08f) else PiccioColors.GlassSheenMid,
        animationSpec = tween(160),
        label = "chipBorderEnd",
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) Color.White else PiccioColors.DarkTextSecondary,
        animationSpec = tween(160),
        label = "chipText",
    )
    Box(
        modifier = Modifier
            .height(32.dp)
            .bouncyClick(onClick = onClick)
            .glassSurface(
                shape = shape,
                fillColor = fill,
                borderWidth = 0.75.dp,
                borderBrush = Brush.linearGradient(listOf(borderStart, borderEnd)),
            )
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = textColor,
        )
    }
}

@Composable
private fun ConversationRow(
    conv: ConversationSummary,
    isOnline: Boolean,
    isTyping: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .glassSurface(
                        shape = CircleShape,
                        fillColor = PiccioColors.GlassAvatarNeutral,
                        borderWidth = 0.7.dp,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (!conv.avatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = conv.avatarUrl,
                        contentDescription = conv.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (conv.isGroup) {
                    val palette = groupAvatarBrush(conv.groupId ?: conv.title)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(palette),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = groupInitials(conv.title),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                        )
                    }
                } else {
                    Text(
                        text = conv.title.firstOrNull()?.uppercase() ?: "?",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 19.sp,
                    )
                }
            }
            if (isOnline) {
                Box(
                    modifier = Modifier
                        .size(13.dp)
                        .align(Alignment.BottomEnd)
                        .clip(CircleShape)
                        .background(PiccioColors.OnlineDot)
                        .border(2.dp, PiccioColors.DarkBg, CircleShape),
                )
            }
        }

        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = conv.title,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.5.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatShortTime(conv.lastMessageAtMs),
                    fontSize = 12.5.sp,
                    fontWeight = if (conv.unreadCount > 0) FontWeight.Medium else FontWeight.Normal,
                    color = if (conv.unreadCount > 0) PiccioColors.IosBlueLight else PiccioColors.DarkTextSecondary,
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val parsedPreview = remember(conv.lastMessagePreview) {
                    parseCleanPreview(conv.lastMessagePreview)
                }
                if (!isTyping &&
                    !parsedPreview.isCall &&
                    conv.lastMessageOutgoing &&
                    conv.lastMessageStatus != null
                ) {
                    StatusTickIcon(conv.lastMessageStatus, size = 15.dp)
                    Spacer(Modifier.width(4.dp))
                }
                if (!isTyping && parsedPreview.icon != null) {
                    Icon(
                        imageVector = parsedPreview.icon,
                        contentDescription = null,
                        tint = parsedPreview.iconTint,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    text = when {
                        isTyping -> "typing…"
                        parsedPreview.text.isNotBlank() -> parsedPreview.text
                        else -> "End-to-end encrypted"
                    },
                    fontSize = 14.sp,
                    color = when {
                        isTyping -> PiccioColors.IosBlueLight
                        parsedPreview.isMissed -> PiccioColors.Danger
                        else -> PiccioColors.DarkTextSecondary
                    },
                    fontStyle = if (isTyping) FontStyle.Italic else FontStyle.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (conv.unreadCount > 0) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(21.dp)
                            .clip(CircleShape)
                            .background(PiccioColors.IosBlue),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (conv.unreadCount > 99) "99+" else "${conv.unreadCount}",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

fun groupInitials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> "G"
    }
}

fun groupAvatarBrush(seed: String): Brush {
    val palettes = listOf(
        listOf(Color(0xFF283848), Color(0xFF1A2530)),
        listOf(Color(0xFF1E3B42), Color(0xFF13272D)),
        listOf(Color(0xFF2E2D42), Color(0xFF1E1E2E)),
        listOf(Color(0xFF3A3128), Color(0xFF251F19)),
        listOf(Color(0xFF3A2831), Color(0xFF24191F)),
        listOf(Color(0xFF233931), Color(0xFF162620)),
    )
    val idx = (seed.hashCode() and 0x7FFFFFFF) % palettes.size
    return Brush.linearGradient(palettes[idx])
}

@Composable
fun StatusTickIcon(status: MessageStatus, size: androidx.compose.ui.unit.Dp = 15.dp) {
    when (status) {
        MessageStatus.PENDING -> Icon(
            Icons.Rounded.AccessTime,
            null,
            tint = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.size(size),
        )

        MessageStatus.SENT -> Icon(
            Icons.Rounded.Done,
            null,
            tint = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.size(size),
        )

        MessageStatus.DELIVERED -> Icon(
            Icons.Rounded.DoneAll,
            null,
            tint = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.size(size),
        )

        MessageStatus.READ -> Icon(
            Icons.Rounded.DoneAll,
            null,
            tint = PiccioColors.BlueTick,
            modifier = Modifier.size(size),
        )

        MessageStatus.FAILED -> Icon(
            Icons.Rounded.ErrorOutline,
            null,
            tint = PiccioColors.Danger,
            modifier = Modifier.size(size),
        )
    }
}

private data class CleanPreview(
    val text: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    val iconTint: Color = PiccioColors.DarkTextSecondary,
    val isCall: Boolean = false,
    val isMissed: Boolean = false,
)

private val LEGACY_EMOJI_PREFIXES = listOf(
    "\uD83D\uDCDE", // telephone
    "\uD83D\uDCF9", // video camera
    "\uD83D\uDCF7", // camera
    "\uD83C\uDFA4", // microphone
    "\uD83D\uDCCE", // paperclip
    "\uD83D\uDD12", // lock
)

private fun parseCleanPreview(raw: String): CleanPreview {
    var clean = raw.trim()
    for (prefix in LEGACY_EMOJI_PREFIXES) {
        if (clean.startsWith(prefix)) {
            clean = clean.removePrefix(prefix).trimStart()
        }
    }
    val lower = clean.lowercase()
    return when {
        lower.startsWith("missed video call") -> CleanPreview(
            text = clean,
            icon = Icons.AutoMirrored.Rounded.CallMissed,
            iconTint = PiccioColors.Danger,
            isCall = true,
            isMissed = true,
        )

        lower.startsWith("missed voice call") || lower.startsWith("rejected") -> CleanPreview(
            text = clean,
            icon = Icons.AutoMirrored.Rounded.CallMissed,
            iconTint = PiccioColors.Danger,
            isCall = true,
            isMissed = true,
        )

        lower.contains("video call") -> CleanPreview(
            text = clean,
            icon = Icons.Outlined.Videocam,
            isCall = true,
        )

        lower.contains("voice call") || lower == "call" -> CleanPreview(
            text = clean,
            icon = Icons.Outlined.Call,
            isCall = true,
        )

        lower == "photo" || lower.startsWith("photo:") -> CleanPreview(
            text = clean.removePrefix("Photo:").trim().ifBlank { "Photo" },
            icon = Icons.Outlined.Image,
        )

        lower == "voice message" -> CleanPreview(
            text = clean,
            icon = Icons.Outlined.Mic,
        )

        lower.startsWith("file:") -> CleanPreview(
            text = clean.removePrefix("File:").trim().ifBlank { "File" },
            icon = Icons.Outlined.AttachFile,
        )

        else -> CleanPreview(text = clean)
    }
}

fun formatShortTime(epochMs: Long?): String {
    if (epochMs == null) return ""
    val now = Date()
    val d = Date(epochMs)
    val dayFmt = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
    return if (dayFmt.format(now) == dayFmt.format(d)) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(d)
    } else {
        SimpleDateFormat("MMM d", Locale.getDefault()).format(d)
    }
}
