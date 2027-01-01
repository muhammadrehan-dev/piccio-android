package com.piccio.app.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.piccio.app.core.di.AppContainer
import com.piccio.app.core.games.PokerPlayerDto
import com.piccio.app.data.model.ChatMessage
import com.piccio.app.data.model.GroupMember
import com.piccio.app.ui.theme.PiccioColors
import kotlinx.coroutines.launch

internal object PokerNowPalette {
    val OuterBg = Color(0xFF1A1B1D)
    val RailOuter = Color(0xFF101113)
    val RailInner = Color(0xFF232529)
    val FeltCenter = Color(0xFF33965E)
    val FeltEdge = Color(0xFF237447)
    val PotPill = Color(0xFF1C623B)
    val PlateDark = Color(0xFF2E3035)
    val PlateActive = Color(0xFFFFFFFF)
    val CardBackRed = Color(0xFFC95C5C)
    val CardBackBorder = Color(0xFFF3F4F6)
    val BetYellow = Color(0xFFEAE338)
    val GreenCta = Color(0xFF3CA36B)
    val FoldRed = Color(0xFFD93F3C)
    val BottomBtnBg = Color(0xFF232528)
    val BottomBtnBorder = Color(0xFF474A50)
    val Muted = Color(0xFF9CA3AF)
}

/**
 * PokerNow-inspired vertical portrait Texas Hold'em table:
 * - Stadium emerald felt with dark padded leather rail & subtle watermark
 * - 8 perimeter seats (Seat 1 bottom center always anchored to you when seated)
 * - Dashed "SIT" boxes with PokerNow "Take the Seat" card popover
 * - Crimson card backs for opponents, white face-up cards for you & showdown
 * - White glowing active-turn plate with green/purple bottom bar & yellow bet chips
 * - Bottom-left CHAT / LOG + JOIN drop-in voice box + crisp turn action bar
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PokerGameDialog(
    container: AppContainer,
    groupId: String,
    groupMembers: List<GroupMember>,
    onEnsureMicPermission: (() -> Unit) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val tables by container.gameEngine.pokerTables.collectAsState()
    val hands by container.gameEngine.pokerHands.collectAsState()
    val voiceMap by container.gameEngine.voiceParticipants.collectAsState()
    val activeVoiceConvId by container.gameEngine.activeVoiceConvId.collectAsState()
    val isVoiceConnecting by container.gameEngine.isVoiceConnecting.collectAsState()
    val isVoiceMuted by container.gameEngine.isVoiceMuted.collectAsState()
    val chatsMap by container.gameEngine.gameChats.collectAsState()
    val pendingTransfersMap by container.gameEngine.pendingPokerTransfers.collectAsState()
    val scope = rememberCoroutineScope()

    val table = tables[groupId]
    val myHand = hands[groupId].orEmpty()
    val me = container.vault.currentUser
    val myId = me?.id
    val convId = ChatMessage.groupConversationId(groupId)
    val myMemberChips = groupMembers.firstOrNull { it.userId == myId }?.pokerChips ?: 20_000L

    val voiceParticipants = voiceMap[convId].orEmpty()
    val inVoiceHere = activeVoiceConvId == convId
    val connectingHere = inVoiceHere && isVoiceConnecting
    val chatMessages = chatsMap["$convId::poker"].orEmpty()
    val pendingTransfers = pendingTransfersMap[groupId].orEmpty()

    var showSitModal by remember { mutableStateOf(false) }
    var showOptionsSheet by remember { mutableStateOf(false) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var showRaiseSheet by remember { mutableStateOf(false) }
    var showChatSheet by remember { mutableStateOf(false) }
    var showLogSheet by remember { mutableStateOf(false) }
    var anchorMeAtBottom by remember { mutableStateOf(true) }
    var raiseAmount by remember { mutableLongStateOf(60L) }

    LaunchedEffect(groupId) {
        container.gameEngine.pokerSync(groupId)
        container.gameEngine.syncVoice(null, groupId)
    }

    // Always leave/stop drop-in voice when leaving the Poker table
    DisposableEffect(convId) {
        onDispose {
            if (container.gameEngine.activeVoiceConvId.value == convId) {
                container.gameEngine.leaveVoiceChat(null, groupId)
            }
        }
    }

    val players = table?.players.orEmpty()
    val myPlayer = players.firstOrNull { it.userId == myId }
    val isHandRunning = table != null && table.phase != "waiting" && table.phase != "showdown"
    val isMyTurn = isHandRunning && myId != null && table?.turnUserId == myId
    val toCall = if (table != null && myPlayer != null) {
        (table.currentBet - myPlayer.bet).coerceAtLeast(0L)
    } else 0L

    LaunchedEffect(table?.currentBet, myPlayer?.chips) {
        val minRaise = ((table?.currentBet ?: 0L) + 40L).coerceAtLeast(40L)
        if (raiseAmount < minRaise) raiseAmount = minRaise
    }

    // Optionally anchor local user at Seat 1 (bottom center) or keep fixed server table seat order
    val seatOrder: List<PokerPlayerDto?> = remember(players, myId, anchorMeAtBottom) {
        val slots = arrayOfNulls<PokerPlayerDto>(8)
        if (players.isNotEmpty()) {
            val myIdx = if (anchorMeAtBottom) players.indexOfFirst { it.userId == myId } else -1
            val rotated = if (myIdx >= 0) {
                players.drop(myIdx) + players.take(myIdx)
            } else {
                players
            }
            // Visual spread order around an 8-seat vertical table:
            // 0=Bottom(You), 4=Top, 2=MidLeft, 6=MidRight, 1=BotLeft, 7=BotRight, 3=TopLeft, 5=TopRight
            val spreadOrder = when (rotated.size) {
                1 -> listOf(0)
                2 -> listOf(0, 4)
                3 -> listOf(0, 3, 5)
                4 -> listOf(0, 2, 4, 6)
                5 -> listOf(0, 1, 3, 5, 7)
                6 -> listOf(0, 1, 3, 4, 5, 7)
                else -> listOf(0, 1, 2, 3, 4, 5, 6, 7)
            }
            rotated.take(8).forEachIndexed { i, p ->
                slots[spreadOrder[i]] = p
            }
        }
        slots.toList()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PokerNowPalette.OuterBg)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 1. Minimal PokerNow Top Corner Controls (OPTIONS on left, Close on right)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showOptionsSheet = true }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Menu,
                            contentDescription = "Options",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            text = "OPTIONS",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp,
                        )
                    }

                    // Compact chip bank pill in center
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF26282D))
                            .border(0.7.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
                            .clickable { showTransferDialog = true }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = null,
                            tint = Color(0xFFFFD60A),
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "${myPlayer?.chips ?: myMemberChips}",
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "• Send",
                            color = Color(0xFF7CEEFF),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(PokerNowPalette.BottomBtnBg)
                            .border(0.8.dp, PokerNowPalette.BottomBtnBorder, RoundedCornerShape(8.dp))
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close Table",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }

                // 2. Vertical Stadium Emerald Felt Table + 8 Perimeter Seats
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                ) {
                    val areaW = maxWidth
                    val areaH = maxHeight
                    val tableHorizInset = 32.dp
                    val tableVertInset = 24.dp

                    // Thick Dark Padded Rail + Emerald Felt Stadium
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = tableHorizInset, vertical = tableVertInset)
                            .shadow(18.dp, RoundedCornerShape(54.dp))
                            .clip(RoundedCornerShape(54.dp))
                            .background(PokerNowPalette.RailOuter)
                            .border(2.dp, PokerNowPalette.RailInner, RoundedCornerShape(54.dp))
                            .padding(10.dp)
                            .clip(RoundedCornerShape(46.dp))
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(PokerNowPalette.FeltCenter, PokerNowPalette.FeltEdge),
                                ),
                            )
                            .border(1.5.dp, Color.Black.copy(alpha = 0.25f), RoundedCornerShape(46.dp)),
                    ) {
                        // Center Felt Contents: Pot Pill, Community Cards, Watermark, Winner/Deal CTA
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp, vertical = 52.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            // Pot Pill + Current Bet Pill stacked cleanly (never overlapping digits)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(PokerNowPalette.PotPill)
                                        .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                                        .padding(horizontal = 16.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "POT",
                                        color = Color.White.copy(alpha = 0.68f),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp,
                                    )
                                    Text(
                                        text = "${table?.pot ?: 0}",
                                        color = Color.White,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                }
                                if ((table?.currentBet ?: 0L) > 0L) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF144229))
                                            .border(0.7.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                                            .padding(horizontal = 10.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = "Bet ${table?.currentBet}",
                                            color = Color(0xFFFFE57F),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                                if (isHandRunning && table?.turnDeadlineMs != null) {
                                    TurnTimerBadge(deadlineMs = table.turnDeadlineMs)
                                }
                            }

                            Spacer(Modifier.height(14.dp))

                            // Community Cards (Flop / Turn / River)
                            val comm = table?.community.orEmpty()
                            if (comm.isNotEmpty()) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    comm.forEach { cardCode ->
                                        PokerNowFaceCard(code = cardCode, width = 44.dp, height = 62.dp)
                                    }
                                }
                                Spacer(Modifier.height(14.dp))
                            } else {
                                Spacer(Modifier.height(22.dp))
                            }

                            // Winner Announcement Banner on Showdown
                            if (table != null && table.winners.isNotEmpty()) {
                                val winnerNames = table.winners.map { uid ->
                                    players.firstOrNull { it.userId == uid }?.username
                                        ?: groupMembers.firstOrNull { it.userId == uid }?.bestName
                                        ?: uid.take(6)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.Black.copy(alpha = 0.42f))
                                        .border(1.dp, Color(0xFFFFD60A), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        text = buildString {
                                            append("${winnerNames.joinToString(", ")} wins!")
                                            if (!table.winningHand.isNullOrBlank()) append(" (${table.winningHand})")
                                        },
                                        color = Color(0xFFFFE57F),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                            }

                            // Center Start / Deal Hand button when seated and waiting/showdown
                            if (myPlayer != null && (table?.phase == "waiting" || table?.phase == "showdown")) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(PokerNowPalette.GreenCta)
                                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                                        .clickable { container.gameEngine.pokerStart(groupId) }
                                        .padding(horizontal = 18.dp, vertical = 9.dp),
                                ) {
                                    Text(
                                        text = if (table.phase == "showdown") "DEAL NEXT HAND" else "START HAND",
                                        color = Color.White,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp,
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                            }

                            // Subtle Felt Watermark (matching PokerNow center text)
                            Text(
                                text = "NLH ~ 10/20",
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "PICCIO POKER",
                                color = Color.White.copy(alpha = 0.16f),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 2.sp,
                            )
                        }
                    }

                    // 8 Perimeter Seat Slots (exact PokerNow vertical coordinates)
                    val seatSpecs = listOf(
                        SeatCoord(0, 1, Alignment.BottomCenter, 0.dp, (-2).dp, BetDir.TOP),
                        SeatCoord(1, 2, Alignment.BottomStart, 0.dp, (-64).dp, BetDir.RIGHT),
                        SeatCoord(2, 3, Alignment.CenterStart, 0.dp, 26.dp, BetDir.RIGHT),
                        SeatCoord(3, 4, Alignment.TopStart, 0.dp, 82.dp, BetDir.RIGHT),
                        SeatCoord(4, 6, Alignment.TopCenter, 0.dp, 0.dp, BetDir.BOTTOM),
                        SeatCoord(5, 7, Alignment.TopEnd, 0.dp, 82.dp, BetDir.LEFT),
                        SeatCoord(6, 8, Alignment.CenterEnd, 0.dp, 26.dp, BetDir.LEFT),
                        SeatCoord(7, 9, Alignment.BottomEnd, 0.dp, (-64).dp, BetDir.LEFT),
                    )

                    seatSpecs.forEach { spec ->
                        val seated = seatOrder[spec.slotIndex]
                        Box(
                            modifier = Modifier
                                .align(spec.alignment)
                                .offset(x = spec.offsetX, y = spec.offsetY),
                        ) {
                            if (seated == null) {
                                EmptySitSlot(
                                    seatNumber = spec.seatNumber,
                                    canSit = myPlayer == null,
                                    onTapSit = { showSitModal = true },
                                )
                            } else {
                                val isMe = seated.userId == myId
                                val isTurn = isHandRunning && table?.turnUserId == seated.userId
                                val isWinner = seated.userId in (table?.winners.orEmpty())
                                val showCards: List<String>? = when {
                                    isMe && myHand.isNotEmpty() -> myHand
                                    !seated.holeCards.isNullOrEmpty() -> seated.holeCards
                                    else -> null
                                }
                                val showCardBacks = isHandRunning && !seated.folded && showCards == null
                                val isDealer = players.firstOrNull()?.userId == seated.userId && isHandRunning

                                PokerNowPlayerSeat(
                                    player = seated,
                                    isMe = isMe,
                                    isTurn = isTurn,
                                    isWinner = isWinner,
                                    isDealer = isDealer,
                                    faceUpCards = showCards,
                                    showCardBacks = showCardBacks,
                                    betDir = spec.betDir,
                                )
                            }
                        }
                    }

                    // PokerNow White "TAKE THE SEAT" Card Popover (when tapping any empty SIT seat)
                    if (showSitModal && myPlayer == null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.45f))
                                .clickable { showSitModal = false },
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                modifier = Modifier
                                    .width(268.dp)
                                    .shadow(20.dp, RoundedCornerShape(16.dp))
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White)
                                    .clickable(enabled = false) {}
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "Your Nickname",
                                    color = Color(0xFF374151),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .border(1.dp, Color(0xFFD1D5DB), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = me?.bestName ?: me?.username ?: "Player",
                                        color = Color(0xFF111827),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                                Text(
                                    text = "Your Stack (Group Chips)",
                                    color = Color(0xFF374151),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .border(1.dp, Color(0xFFD1D5DB), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = "$myMemberChips",
                                        color = Color(0xFF111827),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(PokerNowPalette.GreenCta)
                                        .clickable {
                                            showSitModal = false
                                            if (table == null || players.isEmpty()) {
                                                container.gameEngine.pokerCreate(groupId)
                                            } else {
                                                container.gameEngine.pokerJoin(groupId)
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "TAKE THE SEAT",
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.8.sp,
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Bottom PokerNow Dock: [CHAT/LOG] + [JOIN VOICE] + Active Turn Controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Stacked CHAT + LOG box (exact match to screenshots)
                    Column(
                        modifier = Modifier
                            .width(74.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(PokerNowPalette.BottomBtnBg)
                            .border(0.9.dp, PokerNowPalette.BottomBtnBorder, RoundedCornerShape(8.dp)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(30.dp)
                                .clickable { showChatSheet = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (chatMessages.isNotEmpty()) "CHAT (${chatMessages.size})" else "CHAT",
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        HorizontalDivider(thickness = 0.8.dp, color = PokerNowPalette.BottomBtnBorder)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(30.dp)
                                .clickable { showLogSheet = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "LOG",
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    // Outlined JOIN Voice Box (exact PokerNow voice tile)
                    Column(
                        modifier = Modifier
                            .width(56.dp)
                            .height(61.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (inVoiceHere) PokerNowPalette.GreenCta.copy(alpha = 0.28f)
                                else PokerNowPalette.BottomBtnBg,
                            )
                            .border(
                                width = 0.9.dp,
                                color = if (inVoiceHere) PokerNowPalette.GreenCta else PokerNowPalette.BottomBtnBorder,
                                shape = RoundedCornerShape(8.dp),
                            )
                            .clickable {
                                if (connectingHere) {
                                    container.gameEngine.leaveVoiceChat(null, groupId)
                                } else if (inVoiceHere) {
                                    container.gameEngine.toggleVoiceMute()
                                } else {
                                    onEnsureMicPermission {
                                        container.gameEngine.joinVoiceChat(null, groupId)
                                    }
                                }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = when {
                                connectingHere -> "CONN…"
                                inVoiceHere -> if (isVoiceMuted) "MUTED" else "LIVE"
                                else -> "JOIN"
                            },
                            color = if (inVoiceHere) Color(0xFF7CEEFF) else Color.White.copy(alpha = 0.88f),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(3.dp))
                        Icon(
                            imageVector = when {
                                inVoiceHere && isVoiceMuted -> Icons.Rounded.MicOff
                                inVoiceHere -> Icons.Rounded.Mic
                                else -> Icons.Rounded.Headphones
                            },
                            contentDescription = "Voice",
                            tint = if (inVoiceHere && isVoiceMuted) PokerNowPalette.FoldRed else Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        if (voiceParticipants.isNotEmpty()) {
                            Text(
                                text = "${voiceParticipants.size}",
                                color = Color(0xFF7CEEFF),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    // Always-visible red Hang Up tile when in voice or connecting
                    if (inVoiceHere) {
                        Box(
                            modifier = Modifier
                                .width(38.dp)
                                .height(61.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(PokerNowPalette.FoldRed)
                                .clickable { container.gameEngine.leaveVoiceChat(null, groupId) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = "Leave Voice",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    // Right Area: Betting Buttons when it's YOUR turn, or Status / Take Seat CTA
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(61.dp),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        when {
                            isMyTurn -> {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    PokerTurnPill(
                                        label = "FOLD",
                                        bg = PokerNowPalette.FoldRed,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        container.gameEngine.pokerAction(groupId, "fold")
                                    }
                                    PokerTurnPill(
                                        label = if (toCall == 0L) "CHECK" else "CALL $toCall",
                                        bg = PiccioColors.IosBlue,
                                        modifier = Modifier.weight(1.15f),
                                    ) {
                                        container.gameEngine.pokerAction(groupId, if (toCall == 0L) "check" else "call")
                                    }
                                    PokerTurnPill(
                                        label = "RAISE",
                                        bg = PokerNowPalette.GreenCta,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        showRaiseSheet = true
                                    }
                                }
                            }

                            myPlayer == null -> {
                                PokerTurnPill(
                                    label = "TAP ANY SEAT TO SIT",
                                    bg = PokerNowPalette.GreenCta,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    showSitModal = true
                                }
                            }

                            isHandRunning -> {
                                val turnName = players.firstOrNull { it.userId == table?.turnUserId }?.username ?: "opponent"
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(PokerNowPalette.BottomBtnBg)
                                        .border(0.8.dp, PokerNowPalette.BottomBtnBorder, RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "Waiting for $turnName...",
                                        color = PokerNowPalette.Muted,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                    )
                                }
                            }

                            else -> {
                                PokerTurnPill(
                                    label = if (table?.phase == "showdown") "DEAL NEXT" else "START HAND",
                                    bg = PokerNowPalette.GreenCta,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    container.gameEngine.pokerStart(groupId)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Raise Slider Bottom Sheet
    if (showRaiseSheet && isMyTurn && myPlayer != null) {
        val minRaise = ((table?.currentBet ?: 0L) + 40L).coerceAtLeast(40L)
        val maxRaise = (myPlayer.chips + myPlayer.bet).coerceAtLeast(minRaise)
        val clamped = raiseAmount.coerceIn(minRaise, maxRaise)
        ModalBottomSheet(
            onDismissRequest = { showRaiseSheet = false },
            containerColor = Color(0xF516181D),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Raise Bet", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("$clamped chips", color = Color(0xFFFFD60A), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = clamped.toFloat(),
                    onValueChange = { raiseAmount = it.toLong() },
                    valueRange = minRaise.toFloat()..maxRaise.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = PokerNowPalette.GreenCta,
                    ),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    val pot = (table?.pot ?: 40L).coerceAtLeast(40L)
                    listOf("Min" to minRaise, "½ Pot" to (pot / 2 + minRaise), "Pot" to (pot + minRaise), "All-In" to maxRaise)
                        .forEach { (lbl, amt) ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF252830))
                                    .clickable { raiseAmount = amt.coerceIn(minRaise, maxRaise) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(lbl, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    PokerTurnPill("ALL-IN", Color(0xFFD97706), Modifier.weight(1f)) {
                        showRaiseSheet = false
                        container.gameEngine.pokerAction(groupId, "all_in")
                    }
                    PokerTurnPill("RAISE TO $clamped", PokerNowPalette.GreenCta, Modifier.weight(1.4f)) {
                        showRaiseSheet = false
                        container.gameEngine.pokerAction(groupId, "raise", amount = clamped)
                    }
                }
            }
        }
    }

    // Options Sheet (Send Chips, Leave Voice, Stand Up, Sync)
    if (showOptionsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showOptionsSheet = false },
            containerColor = Color(0xF516181D),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Table Options", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                PokerOptionRow(Icons.Rounded.AccountBalanceWallet, "Send / Lend Chips", Color(0xFFFFD60A)) {
                    showOptionsSheet = false
                    showTransferDialog = true
                }
                PokerOptionRow(
                    Icons.Rounded.SwapHoriz,
                    if (anchorMeAtBottom) "Seating: Me at Bottom (tap for Table Order)" else "Seating: Table Order (tap for Me at Bottom)",
                    Color(0xFF7CEEFF),
                ) {
                    anchorMeAtBottom = !anchorMeAtBottom
                    showOptionsSheet = false
                }
                PokerOptionRow(Icons.Rounded.Refresh, "Sync Table State", PiccioColors.IosBlue) {
                    showOptionsSheet = false
                    container.gameEngine.pokerSync(groupId)
                }
                if (inVoiceHere) {
                    PokerOptionRow(Icons.Rounded.Headphones, "Leave Voice Chat", PokerNowPalette.FoldRed) {
                        showOptionsSheet = false
                        container.gameEngine.leaveVoiceChat(null, groupId)
                    }
                }
                if (myPlayer != null) {
                    PokerOptionRow(Icons.AutoMirrored.Rounded.ExitToApp, "Stand Up & Leave Seat", PokerNowPalette.FoldRed) {
                        showOptionsSheet = false
                        container.gameEngine.leaveOrClosePoker(groupId, myId)
                        if (players.size <= 1) onDismiss()
                    }
                }
            }
        }
    }

    // In-Game Chat Overlay (keyboard-safe above IME on Android 7-16)
    if (showChatSheet) {
        InGameChatOverlayDialog(
            title = "Table Chat",
            messages = chatMessages,
            onSend = { text ->
                container.gameEngine.sendGameChat(null, groupId, "poker", text)
            },
            onDismiss = { showChatSheet = false },
        )
    }

    // Table Standings & Chip Log Sheet
    if (showLogSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLogSheet = false },
            containerColor = Color(0xF516181D),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Table Ledger & Group Chips", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "Phase: ${table?.phase?.uppercase() ?: "IDLE"} • Pot: ${table?.pot ?: 0} • In Voice: ${voiceParticipants.size}",
                    color = Color(0xFF7CEEFF),
                    fontSize = 12.5.sp,
                )
                groupMembers.forEach { m ->
                    val seatedChips = players.firstOrNull { it.userId == m.userId }?.chips ?: m.pokerChips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF22252C))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(m.bestName, color = Color.White, fontSize = 14.sp)
                        Text("$seatedChips chips", color = Color(0xFFFFD60A), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    // Send / Lend Chips Dialog
    if (showTransferDialog) {
        val recipients = groupMembers.filter { it.userId != myId }
        var selectedRecipient by remember { mutableStateOf(recipients.firstOrNull()) }
        var amountText by remember { mutableStateOf("1000") }
        AlertDialog(
            containerColor = PiccioColors.DarkCard,
            onDismissRequest = { showTransferDialog = false },
            title = {
                Text(
                    if (isHandRunning) "Send Chips After This Hand" else "Send / Lend Chips",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (isHandRunning) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFFFD60A).copy(alpha = 0.14f))
                                .border(0.7.dp, Color(0xFFFFD60A).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Text(
                                "A hand is currently in progress. This transfer will be queued and sent automatically after showdown.",
                                color = Color(0xFFFFE57F),
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                            )
                        }
                    }
                    if (pendingTransfers.isNotEmpty()) {
                        Text(
                            "Queued: ${pendingTransfers.joinToString { "${it.amount} → ${it.recipientName}" }}",
                            color = Color(0xFF7CEEFF),
                            fontSize = 11.5.sp,
                        )
                    }
                    if (recipients.isEmpty()) {
                        Text("No other members in this group.", color = PiccioColors.DarkTextSecondary)
                    } else {
                        Text("Select recipient:", color = PiccioColors.DarkTextSecondary, fontSize = 12.5.sp)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            recipients.take(8).forEach { m ->
                                val active = selectedRecipient?.userId == m.userId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active) PiccioColors.IosBlue.copy(alpha = 0.24f) else Color(0xFF1C2028))
                                        .clickable { selectedRecipient = m }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(m.bestName, color = Color.White, fontSize = 14.sp)
                                    Text("${m.pokerChips} chips", color = Color(0xFFFFD60A), fontSize = 12.5.sp)
                                }
                            }
                        }
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it.filter { c -> c.isDigit() } },
                            label = { Text("Chip amount") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = selectedRecipient != null && (amountText.toLongOrNull() ?: 0L) > 0L,
                    onClick = {
                        val target = selectedRecipient ?: return@TextButton
                        val amt = amountText.toLongOrNull() ?: return@TextButton
                        showTransferDialog = false
                        if (isHandRunning) {
                            container.gameEngine.queuePokerTransferAfterHand(groupId, target.userId, target.bestName, amt)
                            onShowMessage("Will send $amt chips to ${target.bestName} after this hand")
                        } else {
                            scope.launch {
                                runCatching { container.gameEngine.transferPokerChips(groupId, target.userId, amt) }
                                    .onSuccess { (fromBal, _) ->
                                        onShowMessage("Sent $amt chips to ${target.bestName} (Balance: $fromBal)")
                                    }
                                    .onFailure { onShowMessage("Transfer failed: ${it.message}") }
                            }
                        }
                    },
                ) {
                    Text(
                        if (isHandRunning) "Send after this hand" else "Send",
                        color = PiccioColors.IosBlue,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showTransferDialog = false }) {
                    Text("Cancel", color = PiccioColors.DarkTextSecondary)
                }
            },
        )
    }
}

internal enum class BetDir { TOP, BOTTOM, LEFT, RIGHT }

internal data class SeatCoord(
    val slotIndex: Int,
    val seatNumber: Int,
    val alignment: Alignment,
    val offsetX: Dp,
    val offsetY: Dp,
    val betDir: BetDir,
)

@Composable
private fun EmptySitSlot(
    seatNumber: Int,
    canSit: Boolean,
    onTapSit: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(width = 86.dp, height = 60.dp)
            .drawBehind {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.24f),
                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                    style = Stroke(
                        width = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                    ),
                )
            }
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = canSit, onClick = onTapSit)
            .padding(6.dp),
    ) {
        Text(
            text = seatNumber.toString(),
            color = Color.White.copy(alpha = 0.35f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.align(Alignment.TopStart),
        )
        Text(
            text = "S I T",
            color = Color.White.copy(alpha = if (canSit) 0.90f else 0.45f),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@Composable
internal fun PokerNowPlayerSeat(
    player: PokerPlayerDto,
    isMe: Boolean,
    isTurn: Boolean,
    isWinner: Boolean,
    isDealer: Boolean,
    faceUpCards: List<String>?,
    showCardBacks: Boolean,
    betDir: BetDir,
) {
    val plateBg = when {
        isTurn -> PokerNowPalette.PlateActive
        player.folded -> Color(0xFF1F2124)
        else -> PokerNowPalette.PlateDark
    }
    val textPrimary = if (isTurn) Color(0xFF111827) else if (player.folded) Color(0xFF6B7280) else Color.White

    val seatBody: @Composable () -> Unit = {
        Box {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // Peeking Hole Cards on top of the player plate (exact PokerNow style!)
                if (faceUpCards != null && faceUpCards.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy((-4).dp),
                        modifier = Modifier.offset(y = 6.dp),
                    ) {
                        faceUpCards.take(2).forEachIndexed { idx, code ->
                            Box(modifier = Modifier.rotate(if (idx == 0) -4f else 4f)) {
                                PokerNowFaceCard(
                                    code = code,
                                    width = if (isMe) 44.dp else 36.dp,
                                    height = if (isMe) 58.dp else 48.dp,
                                )
                            }
                        }
                    }
                } else if (showCardBacks) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy((-6).dp),
                        modifier = Modifier.offset(y = 6.dp),
                    ) {
                        Box(modifier = Modifier.rotate(-6f)) { PokerNowCardBack() }
                        Box(modifier = Modifier.rotate(6f)) { PokerNowCardBack() }
                    }
                }

                // Player Plate
                Column(
                    modifier = Modifier
                        .width(102.dp)
                        .shadow(
                            elevation = if (isTurn) 18.dp else 6.dp,
                            shape = RoundedCornerShape(8.dp),
                            ambientColor = if (isTurn) Color.White else Color.Black,
                            spotColor = if (isTurn) Color.White else Color.Black,
                        )
                        .clip(RoundedCornerShape(8.dp))
                        .background(plateBg)
                        .border(
                            width = if (isWinner) 1.6.dp else 0.7.dp,
                            color = if (isWinner) Color(0xFFFFD60A) else Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp),
                        ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = player.username,
                            color = textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${player.chips}",
                                color = textPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                            )
                            val badge = when {
                                isWinner -> "WIN"
                                player.folded -> "FOLD"
                                player.allIn -> "ALL-IN"
                                else -> null
                            }
                            if (badge != null) {
                                Text(
                                    text = badge,
                                    color = when {
                                        isWinner -> Color(0xFFFFD60A)
                                        player.folded -> PokerNowPalette.FoldRed
                                        else -> Color(0xFFFF9F0A)
                                    },
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }
                    }
                    // Active Turn Bottom Timer Bar (purple + green accent just like PokerNow screenshots!)
                    if (isTurn) {
                        Row(modifier = Modifier.fillMaxWidth().height(3.5.dp)) {
                            Box(modifier = Modifier.weight(0.35f).fillMaxSize().background(Color(0xFF9E84C9)))
                            Box(modifier = Modifier.weight(0.65f).fillMaxSize().background(Color(0xFF68C96D)))
                        }
                    }
                }
            }

            // White Dealer Button ('D') pinned beside the plate (never covers hole card rank or stack)
            if (isDealer) {
                val dealerAlign = if (betDir == BetDir.LEFT) Alignment.BottomEnd else Alignment.BottomStart
                val dealerX = if (betDir == BetDir.LEFT) 14.dp else (-14).dp
                Box(
                    modifier = Modifier
                        .align(dealerAlign)
                        .offset(x = dealerX, y = (-12).dp)
                        .size(20.dp)
                        .shadow(3.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(0.8.dp, Color(0xFF111827).copy(alpha = 0.25f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("D", color = Color(0xFF111827), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }

    // Place the yellow bet pill structurally outside the seat toward the center of the felt
    // so it NEVER covers hole cards, usernames, or stack numbers regardless of bet size.
    when (betDir) {
        BetDir.TOP -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (player.bet > 0L) {
                PokerBetChipPill(amount = player.bet)
                Spacer(Modifier.height(4.dp))
            }
            seatBody()
        }
        BetDir.BOTTOM -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            seatBody()
            if (player.bet > 0L) {
                Spacer(Modifier.height(6.dp))
                PokerBetChipPill(amount = player.bet)
            }
        }
        BetDir.RIGHT -> Row(verticalAlignment = Alignment.Bottom) {
            seatBody()
            if (player.bet > 0L) {
                Spacer(Modifier.width(6.dp))
                Box(modifier = Modifier.padding(bottom = 10.dp)) {
                    PokerBetChipPill(amount = player.bet)
                }
            }
        }
        BetDir.LEFT -> Row(verticalAlignment = Alignment.Bottom) {
            if (player.bet > 0L) {
                Box(modifier = Modifier.padding(bottom = 10.dp)) {
                    PokerBetChipPill(amount = player.bet)
                }
                Spacer(Modifier.width(6.dp))
            }
            seatBody()
        }
    }
}

@Composable
private fun PokerBetChipPill(amount: Long) {
    Box(
        modifier = Modifier
            .height(24.dp)
            .widthIn(min = 26.dp)
            .shadow(4.dp, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .background(PokerNowPalette.BetYellow)
            .border(1.dp, Color.Black.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "$amount",
            color = Color(0xFF111827),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
        )
    }
}

@Composable
internal fun PokerNowCardBack() {
    Box(
        modifier = Modifier
            .size(width = 34.dp, height = 46.dp)
            .shadow(4.dp, RoundedCornerShape(5.dp))
            .clip(RoundedCornerShape(5.dp))
            .background(PokerNowPalette.CardBackBorder)
            .padding(2.dp)
            .clip(RoundedCornerShape(3.5.dp))
            .background(PokerNowPalette.CardBackRed),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "P",
            color = Color.White.copy(alpha = 0.35f),
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}

@Composable
internal fun PokerNowFaceCard(code: String, width: Dp, height: Dp) {
    val rank = code.dropLast(1).let { if (it == "T") "10" else it }
    val suitChar = code.lastOrNull()?.lowercaseChar()
    val suitSym = when (suitChar) {
        'h' -> "♥"
        'd' -> "♦"
        'c' -> "♣"
        else -> "♠"
    }
    val fg = if (suitChar == 'h' || suitChar == 'd') Color(0xFFD92D20) else Color(0xFF111827)

    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .shadow(6.dp, RoundedCornerShape(6.dp))
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White)
            .border(0.8.dp, Color(0xFFD1D5DB), RoundedCornerShape(6.dp))
            .padding(horizontal = 4.dp, vertical = 3.dp),
    ) {
        Text(
            text = rank,
            color = fg,
            fontSize = if (width >= 42.dp) 16.sp else 13.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.align(Alignment.TopStart),
        )
        Text(
            text = suitSym,
            color = fg,
            fontSize = if (width >= 42.dp) 22.sp else 17.sp,
            modifier = Modifier.align(Alignment.BottomEnd),
        )
    }
}

@Composable
internal fun PokerTurnPill(
    label: String,
    bg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PokerOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF22252C))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}
