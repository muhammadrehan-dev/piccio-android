package com.piccio.app.ui.games

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.piccio.app.core.games.OfflineLudoEngine
import com.piccio.app.ui.theme.PiccioColors
import kotlinx.coroutines.delay

/**
 * Dedicated Offline Ludo vs AI Bots dialog reusing the Yalla Ludo gold-framed board & 3D pip dice.
 */
@Composable
fun OfflineLudoDialog(
    humanName: String,
    onDismiss: () -> Unit,
) {
    var selectedColor by remember { mutableStateOf("red") }
    var botCount by remember { mutableIntStateOf(3) }
    var state by remember { mutableStateOf(OfflineLudoEngine.OfflineLudoState()) }
    var diceSpinKey by remember { mutableIntStateOf(0) }

    // Bot turn automation (roll -> pause -> move smart pawn)
    LaunchedEffect(state.phase, state.turnIndex, state.awaitingMove, state.lastDice, state.consecutiveSixes) {
        if (state.phase != "playing") return@LaunchedEffect
        val cur = state.currentPlayer ?: return@LaunchedEffect
        if (cur.userId == OfflineLudoEngine.HUMAN_ID) return@LaunchedEffect

        if (!state.awaitingMove) {
            delay(550)
            diceSpinKey++
            state = OfflineLudoEngine.rollDice(state)
        } else {
            delay(520)
            val chosenToken = OfflineLudoEngine.chooseBotToken(state)
            if (chosenToken != null) {
                state = OfflineLudoEngine.moveToken(state, chosenToken)
            }
        }
    }

    val humanPlayer = state.players.firstOrNull { it.userId == OfflineLudoEngine.HUMAN_ID }
    val humanMovable: Set<Int> = remember(state) {
        if (state.isHumanTurn && state.awaitingMove && humanPlayer != null && state.lastDice != null) {
            OfflineLudoEngine.movableTokenIndices(humanPlayer, state.lastDice!!).toSet()
        } else {
            emptySet()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(YallaNavyTop, YallaNavyBot)))
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Minimal Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(start = 2.dp)) {
                    Text("Ludo vs Bots", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = state.statusText,
                        color = if (state.isHumanTurn) Color(0xFF30D158) else Color(0xFF9EA6B4),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (state.phase != "lobby") {
                    IconButton(
                        onClick = { state = OfflineLudoEngine.OfflineLudoState() },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(Icons.Rounded.Refresh, "Change Setup", tint = Color(0xFF9EA6B4), modifier = Modifier.size(18.dp))
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, "Close", tint = Color(0xFF9EA6B4), modifier = Modifier.size(19.dp))
                }
            }

            // Ultra-Slim Player Strip
            if (state.players.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    state.players.forEachIndexed { idx, p ->
                        val active = state.phase == "playing" && state.turnIndex == idx
                        val teamColor = ludoColor(p.color)
                        val homeCount = p.tokens.count { it >= 56 }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) teamColor.copy(alpha = 0.24f) else Color(0xFF121A28))
                                .border(
                                    width = if (active) 1.dp else 0.dp,
                                    color = if (active) teamColor else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp),
                                )
                                .padding(horizontal = 6.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(teamColor),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = p.username,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text("$homeCount/4", color = Color.White.copy(alpha = 0.55f), fontSize = 10.sp)
                        }
                    }
                }
            }

            // Clean Self-Contained Square 15x15 Ludo Board (rotated so player's color sits at Bottom-Left!)
            YallaLudoBoardCanvas(
                players = state.players,
                myUserId = OfflineLudoEngine.HUMAN_ID,
                bottomLeftColor = humanPlayer?.color ?: selectedColor,
                movableTokenIndices = humanMovable,
                onTapMyToken = { tIdx ->
                    if (tIdx in humanMovable) {
                        state = OfflineLudoEngine.moveToken(state, tIdx)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
            )

            // Lobby Setup OR Active Turn Dice & Pawn Controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0E1726))
                    .border(0.8.dp, YallaGold.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.phase == "lobby" || state.phase == "finished") {
                    Text(
                        text = if (state.phase == "finished") "Play Again — Choose Color & Bots" else "Pick Your Team Color",
                        color = Color(0xFFD5DCE8),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LUDO_TEAM_COLORS.forEach { color ->
                            val picked = selectedColor == color
                            val tint = ludoColor(color)
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (picked) tint.copy(alpha = 0.28f) else Color(0xFF152033))
                                    .border(
                                        width = if (picked) 1.5.dp else 0.7.dp,
                                        color = if (picked) YallaGold else tint.copy(alpha = 0.4f),
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                    .clickable { selectedColor = color }
                                    .padding(vertical = 7.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier.size(12.dp).clip(CircleShape).background(tint),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (picked) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(9.dp))
                                }
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = color.replaceFirstChar { it.uppercase() },
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Opponents:", color = Color(0xFF9EA6B4), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        listOf(1 to "1 Bot", 2 to "2 Bots", 3 to "3 Bots").forEach { (count, lbl) ->
                            val picked = botCount == count
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (picked) PiccioColors.IosBlue else Color(0xFF152033))
                                    .clickable { botCount = count }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(lbl, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    LudoActionBtn(
                        label = "Start Offline Match",
                        color = ludoColor(selectedColor),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        state = OfflineLudoEngine.startMatch(humanName, selectedColor, botCount)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        YallaPipDice(
                            value = state.lastDice,
                            canRoll = state.isHumanTurn && !state.awaitingMove,
                            spinKey = diceSpinKey,
                            accentColor = humanPlayer?.let { ludoColor(it.color) } ?: YallaGold,
                            onRoll = {
                                diceSpinKey++
                                state = OfflineLudoEngine.rollDice(state)
                            },
                        )

                        if (state.isHumanTurn && !state.awaitingMove) {
                            LudoActionBtn("Roll Dice", YallaGoldDark, Modifier.weight(1f)) {
                                diceSpinKey++
                                state = OfflineLudoEngine.rollDice(state)
                            }
                        } else if (state.isHumanTurn && state.awaitingMove && humanPlayer != null) {
                            val myColor = ludoColor(humanPlayer.color)
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                humanPlayer.tokens.forEachIndexed { idx, pos ->
                                    val movable = idx in humanMovable
                                    val label = when {
                                        pos < 0 -> "P${idx + 1} Base"
                                        pos >= 56 -> "Home"
                                        else -> "P${idx + 1} (${pos + 1})"
                                    }
                                    LudoActionBtn(
                                        label = label,
                                        color = if (movable) myColor else Color(0xFF222A3A),
                                        enabled = movable,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        state = OfflineLudoEngine.moveToken(state, idx)
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = state.statusText,
                                color = Color(0xFF9EA6B4),
                                fontSize = 12.5.sp,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}
