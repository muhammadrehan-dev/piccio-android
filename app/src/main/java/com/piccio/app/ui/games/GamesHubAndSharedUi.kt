package com.piccio.app.ui.games

import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.piccio.app.core.di.AppContainer
import com.piccio.app.core.games.GameChatMessage
import com.piccio.app.ui.theme.PiccioColors

enum class ActiveGameKind(val wireName: String, val label: String) {
    POKER("poker", "Texas Hold'em Poker"),
    CHESS("chess", "1v1 Chess"),
    LUDO("ludo", "Ludo"),
}

private val HubBg = Color(0xF512151C)
private val HubCard = Color(0xFF1A1F28)
private val HubMuted = Color(0xFF8E95A3)

/**
 * Minimal dark iOS sheet inside ChatScreen for Music Jam & Multiplayer Games.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivitiesLauncherSheet(
    isGroup: Boolean,
    onOpenMusicJam: () -> Unit,
    onOpenGame: (ActiveGameKind) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFA14161B),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 8.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Play & Listen",
                color = Color.White,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 4.dp),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF1A1D24)),
            ) {
                ActivityTileRow(
                    icon = Icons.Rounded.MusicNote,
                    title = "Music Jam",
                    subtitle = "Listen synced together",
                    onClick = {
                        onDismiss()
                        onOpenMusicJam()
                    },
                )
                if (isGroup) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 56.dp),
                        thickness = 0.5.dp,
                        color = Color.White.copy(alpha = 0.07f),
                    )
                    ActivityTileRow(
                        icon = Icons.Rounded.Style,
                        title = "Texas Hold'em Poker",
                        subtitle = "Group table • 20,000-chip economy",
                        onClick = {
                            onDismiss()
                            onOpenGame(ActiveGameKind.POKER)
                        },
                    )
                }
                HorizontalDivider(
                    modifier = Modifier.padding(start = 56.dp),
                    thickness = 0.5.dp,
                    color = Color.White.copy(alpha = 0.07f),
                )
                ActivityTileRow(
                    icon = Icons.Rounded.GridOn,
                    title = "1v1 Live Chess",
                    subtitle = if (isGroup) "Challenge a member • others spectate" else "Live 1v1 FIDE Chess",
                    onClick = {
                        onDismiss()
                        onOpenGame(ActiveGameKind.CHESS)
                    },
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 56.dp),
                    thickness = 0.5.dp,
                    color = Color.White.copy(alpha = 0.07f),
                )
                ActivityTileRow(
                    icon = Icons.Rounded.Casino,
                    title = "Ludo",
                    subtitle = "Up to 4 players • live dice",
                    onClick = {
                        onDismiss()
                        onOpenGame(ActiveGameKind.LUDO)
                    },
                )
            }
        }
    }
}

/**
 * Minimal dark iOS Offline Games & Practice Hub opened from the Chats header Gaming button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineGamesHubSheet(
    onPlayChessBots: () -> Unit,
    onLearnChess: () -> Unit,
    onPlayPokerBots: () -> Unit,
    onPlayLudoBots: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFA14161B),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 8.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Games & Practice",
                color = Color.White,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 4.dp),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF1A1D24)),
            ) {
                ActivityTileRow(
                    icon = Icons.Rounded.SmartToy,
                    title = "Chess vs Bots",
                    subtitle = "4 offline AI bots with live tips",
                    onClick = {
                        onDismiss()
                        onPlayChessBots()
                    },
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 56.dp),
                    thickness = 0.5.dp,
                    color = Color.White.copy(alpha = 0.07f),
                )
                ActivityTileRow(
                    icon = Icons.Rounded.School,
                    title = "Learn Chess",
                    subtitle = "8 interactive Coach lessons",
                    onClick = {
                        onDismiss()
                        onLearnChess()
                    },
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 56.dp),
                    thickness = 0.5.dp,
                    color = Color.White.copy(alpha = 0.07f),
                )
                ActivityTileRow(
                    icon = Icons.Rounded.Style,
                    title = "Poker vs Bots",
                    subtitle = "Offline Texas Hold'em table",
                    onClick = {
                        onDismiss()
                        onPlayPokerBots()
                    },
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 56.dp),
                    thickness = 0.5.dp,
                    color = Color.White.copy(alpha = 0.07f),
                )
                ActivityTileRow(
                    icon = Icons.Rounded.Casino,
                    title = "Ludo vs Bots",
                    subtitle = "Offline 2–4 player Ludo",
                    onClick = {
                        onDismiss()
                        onPlayLudoBots()
                    },
                )
            }
        }
    }
}

@Composable
private fun ActivityTileRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(Color(0xFF262A34)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = PiccioColors.SoftActionIcon, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = HubMuted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = HubMuted.copy(alpha = 0.6f),
            modifier = Modifier.size(17.dp),
        )
    }
}

/**
 * Compact live countdown pill rendered from server `turn_deadline_ms` on Poker & Ludo turns.
 */
@Composable
fun TurnTimerBadge(
    deadlineMs: Long?,
    modifier: Modifier = Modifier,
) {
    if (deadlineMs == null || deadlineMs <= 0L) return
    var nowMs by remember(deadlineMs) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(deadlineMs) {
        while (System.currentTimeMillis() < deadlineMs) {
            delay(500L)
            nowMs = System.currentTimeMillis()
        }
        nowMs = System.currentTimeMillis()
    }
    val remainingSec = ((deadlineMs - nowMs).coerceAtLeast(0L) / 1000L).toInt()
    val tint = when {
        remainingSec <= 5 -> PiccioColors.Danger
        remainingSec <= 10 -> Color(0xFFFFD60A)
        else -> Color(0xFF7CEEFF)
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.16f))
            .border(0.7.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Timer,
            contentDescription = "Turn timer",
            tint = tint,
            modifier = Modifier.size(11.dp),
        )
        Text(
            text = "${remainingSec}s",
            color = tint,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/**
 * Shared Drop-In LiveKit Voice Bar + Simple In-Game Chat used inside Poker, Chess, and Ludo screens.
 */
@Composable
fun InGameVoiceAndChatBar(
    container: AppContainer,
    conversationId: String,
    peerUserId: String?,
    groupId: String?,
    gameKind: ActiveGameKind,
    onEnsureMicPermission: (() -> Unit) -> Unit,
) {
    val voiceMap by container.gameEngine.voiceParticipants.collectAsState()
    val activeVoiceConvId by container.gameEngine.activeVoiceConvId.collectAsState()
    val isVoiceConnecting by container.gameEngine.isVoiceConnecting.collectAsState()
    val isMuted by container.gameEngine.isVoiceMuted.collectAsState()
    val chatsMap by container.gameEngine.gameChats.collectAsState()

    val participants = voiceMap[conversationId].orEmpty()
    val inVoiceHere = activeVoiceConvId == conversationId
    val connectingHere = inVoiceHere && isVoiceConnecting
    val messages = chatsMap["$conversationId::${gameKind.wireName}"].orEmpty()

    var showChatOverlay by remember { mutableStateOf(false) }

    LaunchedEffect(peerUserId, groupId) {
        container.gameEngine.syncVoice(peerUserId, groupId)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(Color(0xFF141820))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Voice pill
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (inVoiceHere) Color(0xFF1E8E6E).copy(alpha = 0.24f)
                        else Color.White.copy(alpha = 0.08f),
                    )
                    .clickable {
                        if (inVoiceHere) {
                            container.gameEngine.leaveVoiceChat(peerUserId, groupId)
                        } else {
                            onEnsureMicPermission {
                                container.gameEngine.joinVoiceChat(peerUserId, groupId)
                            }
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Headphones,
                    contentDescription = "Drop-in Voice",
                    tint = if (inVoiceHere) Color(0xFF30D158) else PiccioColors.IosBlue,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = when {
                        connectingHere -> "Connecting…"
                        inVoiceHere -> "In Voice (${participants.size})"
                        participants.isNotEmpty() -> "Join Voice (${participants.size})"
                        else -> "Drop-in Voice"
                    },
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            if (inVoiceHere) {
                Spacer(Modifier.width(6.dp))
                if (!connectingHere) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(if (isMuted) PiccioColors.Danger.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.10f))
                            .clickable { container.gameEngine.toggleVoiceMute() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = "Mute",
                            tint = if (isMuted) PiccioColors.Danger else Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                }
                // Always-visible red Hang Up button (works even while still connecting!)
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(PiccioColors.Danger)
                        .clickable { container.gameEngine.leaveVoiceChat(peerUserId, groupId) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CallEnd,
                        contentDescription = "Hang Up Voice",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            // In-Game Chat Button (opens keyboard-aware IME-safe chat overlay!)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (showChatOverlay) PiccioColors.IosBlue.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
                    .clickable { showChatOverlay = true }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Chat,
                    contentDescription = "Game Chat",
                    tint = PiccioColors.IosBlue,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (messages.isEmpty()) "Chat" else "Chat (${messages.size})",
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        if (participants.isNotEmpty()) {
            Text(
                text = "In voice: ${participants.joinToString(", ") { it.username }}",
                color = Color(0xFF7CEEFF),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    if (showChatOverlay) {
        InGameChatOverlayDialog(
            title = "${gameKind.label} Chat",
            messages = messages,
            onSend = { text ->
                container.gameEngine.sendGameChat(peerUserId, groupId, gameKind.wireName, text)
            },
            onDismiss = { showChatOverlay = false },
        )
    }
}

/**
 * Scrollable live in-game chat feed designed to sit neatly in the open space below Chess & Ludo boards.
 * Every new message slides in smoothly from the LEFT (opponent) or RIGHT (you) on GPU graphicsLayer
 * so players immediately notice new messages without leaving the board.
 */
@Composable
fun LiveGameChatFeed(
    container: AppContainer,
    conversationId: String,
    peerUserId: String?,
    groupId: String?,
    gameKind: ActiveGameKind,
    modifier: Modifier = Modifier,
) {
    val chatsMap by container.gameEngine.gameChats.collectAsState()
    val messages = chatsMap["$conversationId::${gameKind.wireName}"].orEmpty()
    val myUserId = container.vault.currentUser?.id
    val listState = rememberLazyListState()
    var showChatOverlay by remember { mutableStateOf(false) }

    // Remember how many messages already existed on open so only newly arriving messages slide in
    val baselineCount = remember(conversationId, gameKind) { messages.size }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { showChatOverlay = true },
    ) {
        if (messages.isEmpty()) {
            Text(
                text = "Tap Chat to send a message while playing",
                color = Color.White.copy(alpha = 0.28f),
                fontSize = 11.5.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                items(
                    count = messages.size,
                    key = { idx -> "${messages[idx].at}_${messages[idx].fromUserId}_$idx" },
                ) { idx ->
                    val msg = messages[idx]
                    val isMine = myUserId != null && msg.fromUserId == myUserId
                    val shouldSlide = idx >= baselineCount
                    SlidingGameChatBubble(
                        message = msg,
                        isMine = isMine,
                        animateEntry = shouldSlide,
                        onTap = { showChatOverlay = true },
                    )
                }
            }
        }
    }

    if (showChatOverlay) {
        InGameChatOverlayDialog(
            title = "${gameKind.label} Chat",
            messages = messages,
            onSend = { text ->
                container.gameEngine.sendGameChat(peerUserId, groupId, gameKind.wireName, text)
            },
            onDismiss = { showChatOverlay = false },
        )
    }
}

@Composable
private fun SlidingGameChatBubble(
    message: GameChatMessage,
    isMine: Boolean,
    animateEntry: Boolean,
    onTap: () -> Unit,
) {
    val startOffset = if (isMine) 140f else -140f
    val slideX = remember { Animatable(if (animateEntry) startOffset else 0f) }
    val fade = remember { Animatable(if (animateEntry) 0f else 1f) }

    LaunchedEffect(animateEntry) {
        if (animateEntry) {
            fade.animateTo(1f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
        }
    }
    LaunchedEffect(animateEntry) {
        if (animateEntry) {
            slideX.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.74f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationX = slideX.value
                alpha = fade.value
            },
        contentAlignment = if (isMine) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier
                .clip(
                    RoundedCornerShape(
                        topStart = 12.dp,
                        topEnd = 12.dp,
                        bottomStart = if (isMine) 12.dp else 4.dp,
                        bottomEnd = if (isMine) 4.dp else 12.dp,
                    ),
                )
                .background(if (isMine) Color(0xFF13303E) else Color(0xFF1B1F27))
                .clickable(onClick = onTap)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!isMine) {
                Text(
                    text = "${message.fromUsername}: ",
                    color = Color(0xFF7CEEFF),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            Text(
                text = message.text,
                color = Color(0xFFF3F4F6),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Keyboard-safe OLED in-game chat overlay used by Ludo, Chess, and Poker.
 * Forces `SOFT_INPUT_ADJUST_RESIZE` + `imePadding()` so the text input and send button
 * ALWAYS stay cleanly visible right above the keyboard on Android 7 through Android 16.
 */
@Composable
fun InGameChatOverlayDialog(
    title: String,
    messages: List<GameChatMessage>,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    fun submitDraft() {
        val cleaned = draft.trim()
        if (cleaned.isNotEmpty()) {
            onSend(cleaned)
            draft = ""
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(dialogWindow) {
            @Suppress("DEPRECATION")
            dialogWindow?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            onDispose {}
        }

        LaunchedEffect(Unit) {
            runCatching { focusRequester.requestFocus() }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.48f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    .background(Color(0xFA12161E))
                    .border(
                        width = 0.8.dp,
                        color = Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Chat,
                            contentDescription = null,
                            tint = PiccioColors.IosBlue,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, "Close Chat", tint = HubMuted, modifier = Modifier.size(20.dp))
                    }
                }

                HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.08f))

                if (messages.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(74.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Say something to the table...", color = HubMuted, fontSize = 13.sp)
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 72.dp, max = 180.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(messages) { m ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.05f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = "${m.fromUsername}: ",
                                    color = Color(0xFF7CEEFF),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = m.text,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF1D2330))
                        .border(0.8.dp, PiccioColors.IosBlue.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                        .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (draft.isEmpty()) {
                            Text("Type a message...", color = HubMuted, fontSize = 14.sp)
                        }
                        BasicTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 14.5.sp),
                            cursorBrush = SolidColor(PiccioColors.IosBlue),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { submitDraft() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (draft.isNotBlank()) PiccioColors.IosBlue else Color.White.copy(alpha = 0.10f))
                            .clickable(enabled = draft.isNotBlank()) { submitDraft() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send",
                            tint = if (draft.isNotBlank()) Color.White else HubMuted,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }
        }
    }
}
