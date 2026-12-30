package com.piccio.app.ui.games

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.piccio.app.core.games.OfflinePokerEngine
import kotlinx.coroutines.delay

/**
 * Dedicated Offline Texas Hold'em Poker vs AI Bots screen.
 * Uses the exact PokerNow emerald stadium table UI with zero internet required.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflinePokerDialog(
    humanName: String,
    onDismiss: () -> Unit,
) {
    var botCount by remember { mutableIntStateOf(3) }
    var state by remember(humanName, botCount) {
        mutableStateOf(OfflinePokerEngine.createTable(humanName, botCount))
    }
    var showRaiseTray by remember { mutableStateOf(false) }
    var raiseAmount by remember { mutableLongStateOf(40L) }
    var showOptionsSheet by remember { mutableStateOf(false) }
    var showLogSheet by remember { mutableStateOf(false) }

    // Bot turn loop (natural pacing, non-blocking)
    LaunchedEffect(state.phase, state.turnIndex, state.pot, state.actedIds) {
        val turnP = state.turnPlayer ?: return@LaunchedEffect
        if (state.phase !in listOf("preflop", "flop", "turn", "river")) return@LaunchedEffect
        if (turnP.isHuman) return@LaunchedEffect
        delay(650)
        val (act, raiseTo) = OfflinePokerEngine.chooseBotDecision(state)
        state = OfflinePokerEngine.applyAction(state, act, raiseTo)
    }

    val human = state.humanSeat
    val toCall = (state.currentBet - human.bet).coerceAtLeast(0L)
    val minRaiseTarget = (state.currentBet + state.minRaise).coerceAtLeast(OfflinePokerEngine.BIG_BLIND)
    val maxRaiseTarget = (human.bet + human.chips).coerceAtLeast(minRaiseTarget)

    // Anchor Human at bottom center (slot 0), distribute bots around the perimeter
    val seatSlots: Map<Int, OfflinePokerEngine.OfflinePokerSeat> = remember(state.seats) {
        val others = state.seats.filter { !it.isHuman }
        val slots = when (others.size) {
            1 -> listOf(4)
            2 -> listOf(3, 5)
            3 -> listOf(2, 4, 6)
            4 -> listOf(1, 3, 5, 7)
            else -> listOf(1, 3, 4, 5, 7)
        }
        buildMap {
            put(0, state.humanSeat)
            others.forEachIndexed { i, bot ->
                slots.getOrNull(i)?.let { put(it, bot) }
            }
        }
    }

    val seatSpecs = remember {
        listOf(
            SeatCoord(0, 1, Alignment.BottomCenter, 0.dp, (-2).dp, BetDir.TOP),
            SeatCoord(1, 2, Alignment.BottomStart, 0.dp, (-64).dp, BetDir.RIGHT),
            SeatCoord(2, 3, Alignment.CenterStart, 0.dp, 26.dp, BetDir.RIGHT),
            SeatCoord(3, 4, Alignment.TopStart, 0.dp, 82.dp, BetDir.RIGHT),
            SeatCoord(4, 6, Alignment.TopCenter, 0.dp, 0.dp, BetDir.BOTTOM),
            SeatCoord(5, 7, Alignment.TopEnd, 0.dp, 82.dp, BetDir.LEFT),
            SeatCoord(6, 8, Alignment.CenterEnd, 0.dp, 26.dp, BetDir.LEFT),
            SeatCoord(7, 9, Alignment.BottomEnd, 0.dp, (-64).dp, BetDir.LEFT),
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(PokerNowPalette.OuterBg)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // 1. Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showOptionsSheet = true }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Rounded.Menu, "Options", tint = Color.White, modifier = Modifier.size(22.dp))
                    Text("BOTS ($botCount)", color = PokerNowPalette.Muted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(PokerNowPalette.BottomBtnBg)
                        .border(0.8.dp, PokerNowPalette.BottomBtnBorder, RoundedCornerShape(20.dp))
                        .clickable {
                            if (human.chips <= 0L) state = OfflinePokerEngine.rebuyHuman(state)
                            else showOptionsSheet = true
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.AccountBalanceWallet, null, tint = Color(0xFFFFD60A), modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("${human.chips}", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (human.chips <= 0L) "• Rebuy" else "• Offline",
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
                    Icon(Icons.Rounded.Close, "Close", tint = Color.White, modifier = Modifier.size(19.dp))
                }
            }

            // 2. Vertical Stadium Emerald Felt Table
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp, vertical = 24.dp)
                        .shadow(18.dp, RoundedCornerShape(54.dp))
                        .clip(RoundedCornerShape(54.dp))
                        .background(PokerNowPalette.RailOuter)
                        .border(2.dp, PokerNowPalette.RailInner, RoundedCornerShape(54.dp))
                        .padding(10.dp)
                        .clip(RoundedCornerShape(46.dp))
                        .background(Brush.radialGradient(listOf(PokerNowPalette.FeltCenter, PokerNowPalette.FeltEdge)))
                        .border(1.5.dp, Color.Black.copy(alpha = 0.25f), RoundedCornerShape(46.dp)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 52.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        // Center POT + Current Bet (cleanly stacked, zero overlap)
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
                                Text("POT", color = Color.White.copy(alpha = 0.68f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text("${state.pot}", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            if (state.currentBet > 0L) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF144229))
                                        .border(0.7.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 10.dp, vertical = 2.dp),
                                ) {
                                    Text("Bet ${state.currentBet}", color = Color(0xFFFFE57F), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        // Community Cards
                        if (state.community.isNotEmpty()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                state.community.forEach { card ->
                                    PokerNowFaceCard(code = card, width = 44.dp, height = 62.dp)
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                        } else {
                            Spacer(Modifier.height(22.dp))
                        }

                        // Winner Banner
                        if (state.winners.isNotEmpty()) {
                            val winnerNames = state.winners.mapNotNull { id ->
                                state.seats.firstOrNull { it.id == id }?.name
                            }.joinToString(", ")
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.Black.copy(alpha = 0.42f))
                                    .border(1.dp, Color(0xFFFFD60A), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = buildString {
                                        append("$winnerNames wins!")
                                        if (!state.winningHand.isNullOrBlank()) append(" (${state.winningHand})")
                                    },
                                    color = Color(0xFFFFE57F),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                        }

                        // Deal / Rebuy CTA when waiting or showdown
                        if (state.phase == "waiting" || state.phase == "showdown") {
                            val needsRebuy = human.chips <= 0L
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(PokerNowPalette.GreenCta)
                                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                                    .clickable {
                                        state = if (needsRebuy) {
                                            OfflinePokerEngine.startNewHand(OfflinePokerEngine.rebuyHuman(state))
                                        } else {
                                            OfflinePokerEngine.startNewHand(state)
                                        }
                                        showRaiseTray = false
                                    }
                                    .padding(horizontal = 18.dp, vertical = 9.dp),
                            ) {
                                Text(
                                    text = when {
                                        needsRebuy -> "REBUY 20,000 & DEAL"
                                        state.phase == "showdown" -> "DEAL NEXT HAND"
                                        else -> "START HAND"
                                    },
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp,
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                        }

                        Text("OFFLINE NLH ~ 10/20", color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(10.dp))
                        Text("PICCIO POKER", color = Color.White.copy(alpha = 0.16f), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
                    }
                }

                // Perimeter Seated Players
                val dealerId = state.seats.getOrNull(state.dealerIndex)?.id
                seatSpecs.forEach { spec ->
                    val seat = seatSlots[spec.slotIndex] ?: return@forEach
                    val isShowdownVisible = state.phase == "showdown" && !seat.folded && state.winners.isNotEmpty()
                    val showFaceUp = seat.isHuman || isShowdownVisible
                    val inActiveHand = state.phase != "waiting" && seat.holeCards.isNotEmpty() && !seat.folded
                    Box(
                        modifier = Modifier
                            .align(spec.alignment)
                            .offset(x = spec.offsetX, y = spec.offsetY),
                    ) {
                        PokerNowPlayerSeat(
                            player = seat.toDto(),
                            isMe = seat.isHuman,
                            isTurn = state.turnPlayer?.id == seat.id && state.phase in listOf("preflop", "flop", "turn", "river"),
                            isWinner = seat.id in state.winners,
                            isDealer = seat.id == dealerId,
                            faceUpCards = if (showFaceUp && seat.holeCards.isNotEmpty()) seat.holeCards else null,
                            showCardBacks = !showFaceUp && inActiveHand,
                            betDir = spec.betDir,
                        )
                    }
                }
            }

            // 3. Raise Slider Tray (when active)
            if (showRaiseTray && state.isHumanTurn && maxRaiseTarget > minRaiseTarget) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(PokerNowPalette.BottomBtnBg)
                        .border(0.8.dp, PokerNowPalette.BottomBtnBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Raise to $raiseAmount", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("2x" to (state.currentBet * 2).coerceAtLeast(minRaiseTarget), "Pot" to (state.currentBet + state.pot).coerceAtLeast(minRaiseTarget), "Max" to maxRaiseTarget)
                                .forEach { (lbl, amt) ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color.White.copy(alpha = 0.10f))
                                            .clickable { raiseAmount = amt.coerceIn(minRaiseTarget, maxRaiseTarget) }
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                    ) {
                                        Text(lbl, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                        }
                    }
                    Slider(
                        value = raiseAmount.coerceIn(minRaiseTarget, maxRaiseTarget).toFloat(),
                        onValueChange = { raiseAmount = (it.toLong() / 10L) * 10L },
                        valueRange = minRaiseTarget.toFloat()..maxRaiseTarget.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = PokerNowPalette.GreenCta,
                            activeTrackColor = PokerNowPalette.GreenCta,
                        ),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PokerTurnPill("CANCEL", PokerNowPalette.PlateDark, Modifier.weight(1f)) { showRaiseTray = false }
                        PokerTurnPill("CONFIRM $raiseAmount", PokerNowPalette.GreenCta, Modifier.weight(1.4f)) {
                            val amt = raiseAmount.coerceIn(minRaiseTarget, maxRaiseTarget)
                            showRaiseTray = false
                            state = OfflinePokerEngine.applyAction(state, OfflinePokerEngine.PokerAction.RAISE, amt)
                        }
                    }
                }
            }

            // 4. Bottom Action Bar (LOG + Turn Action Buttons)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(PokerNowPalette.BottomBtnBg)
                        .border(0.8.dp, PokerNowPalette.BottomBtnBorder, RoundedCornerShape(9.dp))
                        .clickable { showLogSheet = true }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("LOG", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }

                if (state.isHumanTurn) {
                    PokerTurnPill("FOLD", PokerNowPalette.FoldRed, Modifier.weight(1f)) {
                        showRaiseTray = false
                        state = OfflinePokerEngine.applyAction(state, OfflinePokerEngine.PokerAction.FOLD)
                    }
                    PokerTurnPill(
                        label = if (toCall == 0L) "CHECK" else if (toCall >= human.chips) "ALL-IN" else "CALL $toCall",
                        bg = PokerNowPalette.GreenCta,
                        modifier = Modifier.weight(1.25f),
                    ) {
                        showRaiseTray = false
                        val act = when {
                            toCall == 0L -> OfflinePokerEngine.PokerAction.CHECK
                            toCall >= human.chips -> OfflinePokerEngine.PokerAction.ALL_IN
                            else -> OfflinePokerEngine.PokerAction.CALL
                        }
                        state = OfflinePokerEngine.applyAction(state, act)
                    }
                    if (human.chips > toCall) {
                        PokerTurnPill(
                            label = if (state.currentBet == 0L) "BET" else "RAISE",
                            bg = Color(0xFF0A84FF),
                            modifier = Modifier.weight(1f),
                        ) {
                            raiseAmount = minRaiseTarget.coerceAtMost(maxRaiseTarget)
                            if (maxRaiseTarget <= minRaiseTarget) {
                                state = OfflinePokerEngine.applyAction(state, OfflinePokerEngine.PokerAction.ALL_IN)
                            } else {
                                showRaiseTray = !showRaiseTray
                            }
                        }
                    }
                } else {
                    val statusLabel = when {
                        state.phase == "waiting" -> "Tap START HAND to play vs $botCount AI bots"
                        state.phase == "showdown" -> state.winningHand?.let { "Showdown • $it" } ?: "Hand finished"
                        else -> "${state.turnPlayer?.name ?: "Bot"} is thinking..."
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(PokerNowPalette.BottomBtnBg)
                            .border(0.8.dp, PokerNowPalette.BottomBtnBorder, RoundedCornerShape(9.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(statusLabel, color = PokerNowPalette.Muted, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    // Bot Count & Table Reset Sheet
    if (showOptionsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showOptionsSheet = false },
            containerColor = Color(0xFF181A1F),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Offline Poker Table", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Choose number of AI opponents", color = PokerNowPalette.Muted, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(1, 2, 3, 4, 5).forEach { count ->
                        val active = botCount == count
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) PokerNowPalette.GreenCta else PokerNowPalette.BottomBtnBg)
                                .clickable {
                                    botCount = count
                                    state = OfflinePokerEngine.createTable(humanName, count)
                                    showOptionsSheet = false
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("$count", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(PokerNowPalette.BottomBtnBg)
                        .clickable {
                            state = OfflinePokerEngine.createTable(humanName, botCount)
                            showOptionsSheet = false
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Refresh, null, tint = Color(0xFF7CEEFF), modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Reset Chips to 20,000", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }

    // Hand History Log Sheet
    if (showLogSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLogSheet = false },
            containerColor = Color(0xFF181A1F),
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item {
                    Text("Hand Log", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp))
                }
                items(state.handLog.reversed()) { line ->
                    Text(line, color = Color(0xFFD1D5DB), fontSize = 13.sp)
                }
            }
        }
    }
}
