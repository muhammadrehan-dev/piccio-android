package com.piccio.app.ui.games

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.piccio.app.core.di.AppContainer
import com.piccio.app.core.games.LudoPlayerDto
import com.piccio.app.ui.theme.PiccioColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

// Standard 52-cell clockwise outer Ludo track on a 15x15 grid (row, col)
private val LUDO_OUTER_TRACK: List<Pair<Int, Int>> = listOf(
    6 to 1, 6 to 2, 6 to 3, 6 to 4, 6 to 5,
    5 to 6, 4 to 6, 3 to 6, 2 to 6, 1 to 6, 0 to 6,
    0 to 7, 0 to 8,
    1 to 8, 2 to 8, 3 to 8, 4 to 8, 5 to 8,
    6 to 9, 6 to 10, 6 to 11, 6 to 12, 6 to 13, 6 to 14,
    7 to 14, 8 to 14,
    8 to 13, 8 to 12, 8 to 11, 8 to 10, 8 to 9,
    9 to 8, 10 to 8, 11 to 8, 12 to 8, 13 to 8, 14 to 8,
    14 to 7, 14 to 6,
    13 to 6, 12 to 6, 11 to 6, 10 to 6, 9 to 6,
    8 to 5, 8 to 4, 8 to 3, 8 to 2, 8 to 1, 8 to 0,
    7 to 0, 6 to 0,
)

internal val LUDO_SAFE_INDICES = setOf(0, 8, 13, 21, 26, 34, 39, 47)
internal val LUDO_TEAM_COLORS = listOf("red", "green", "yellow", "blue")

internal val YallaGold = Color(0xFFF3C65F)
internal val YallaGoldDark = Color(0xFFB5862B)
internal val YallaNavyTop = Color(0xFF0A1426)
internal val YallaNavyBot = Color(0xFF050912)
private val YallaTileLight = Color(0xFFF7F4EC)
private val YallaTileBorder = Color(0xFFCBD2DF)

@Composable
fun LudoGameDialog(
    container: AppContainer,
    conversationId: String,
    peerUserId: String?,
    groupId: String?,
    onEnsureMicPermission: (() -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val games by container.gameEngine.ludoGames.collectAsState()
    val game = games[conversationId]
    val myId = container.vault.currentUser?.id

    LaunchedEffect(peerUserId, groupId) {
        container.gameEngine.ludoSync(peerUserId, groupId)
    }

    // Always leave/stop drop-in voice when leaving the Ludo screen
    DisposableEffect(conversationId) {
        onDispose {
            if (container.gameEngine.activeVoiceConvId.value == conversationId) {
                container.gameEngine.leaveVoiceChat(peerUserId, groupId)
            }
        }
    }

    val myPlayer = game?.players?.firstOrNull { it.userId == myId }
    val isMyTurn = game != null && game.phase == "playing" && myId != null && game.turnUserId == myId
    val takenColors = remember(game?.players) {
        game?.players?.map { it.color.lowercase() }?.toSet().orEmpty()
    }
    var selectedColor by remember { mutableStateOf("red") }
    var diceSpinKey by remember { mutableStateOf(0) }

    // Automatically select the first open team color if our preferred color is taken in a waiting lobby
    LaunchedEffect(takenColors, game?.phase, myPlayer?.color) {
        if (myPlayer != null) {
            selectedColor = myPlayer.color.lowercase()
        } else if (game?.phase == "waiting" && selectedColor in takenColors) {
            LUDO_TEAM_COLORS.firstOrNull { it !in takenColors }?.let { selectedColor = it }
        }
    }

    // Auto-resync watchdog: if turn_deadline_ms expires without a pushed ludo.state update,
    // re-request ludo.sync so neither player ever stays stuck waiting for the other.
    LaunchedEffect(game?.phase, game?.turnUserId, game?.turnDeadlineMs, game?.awaitingMove) {
        val g = game ?: return@LaunchedEffect
        val deadline = g.turnDeadlineMs ?: return@LaunchedEffect
        if (g.phase != "playing") return@LaunchedEffect
        val waitMs = (deadline - System.currentTimeMillis()).coerceAtLeast(0L) + 1_200L
        delay(waitMs)
        repeat(6) {
            container.gameEngine.ludoSync(peerUserId, groupId)
            delay(2_500L)
        }
    }

    val boardPerspectiveColor = myPlayer?.color ?: selectedColor

    val canMoveTokenIndices = remember(isMyTurn, game?.awaitingMove, game?.lastDice, myPlayer?.tokens) {
        if (!isMyTurn || game?.awaitingMove != true || myPlayer == null) {
            emptySet()
        } else {
            val dice = game.lastDice ?: 0
            myPlayer.tokens.mapIndexedNotNull { idx, step ->
                val movable = when {
                    step >= 56 -> false
                    step < 0 -> dice == 6
                    else -> step + dice <= 56
                }
                if (movable) idx else null
            }.toSet()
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
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Minimal Slim Header Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(start = 2.dp)) {
                    Text(
                        text = "Ludo",
                        color = Color.White,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    val statusText = when {
                        game == null -> "Pick a color & start a match"
                        game.phase == "waiting" -> "Lobby (${game.players.size}/4) • Waiting to start"
                        game.phase == "finished" -> {
                            val wName = game.players.firstOrNull { it.userId == game.winnerUserId }?.username ?: "Winner"
                            "Winner: $wName"
                        }
                        isMyTurn -> if (game.awaitingMove) "Rolled ${game.lastDice ?: ""} • Tap a pawn" else "Your turn • Roll dice"
                        else -> {
                            val tName = game.players.firstOrNull { it.userId == game.turnUserId }?.username ?: "Player"
                            "$tName's turn"
                        }
                    }
                    Text(
                        text = statusText,
                        color = if (isMyTurn) Color(0xFF30D158) else Color(0xFF9EA6B4),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (game != null && game.phase == "playing" && game.turnDeadlineMs != null) {
                    TurnTimerBadge(deadlineMs = game.turnDeadlineMs)
                    Spacer(Modifier.width(6.dp))
                }
                if (game != null && (game.phase == "waiting" || game.phase == "playing")) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(PiccioColors.Danger.copy(alpha = 0.16f))
                            .clickable {
                                container.gameEngine.closeLudo(conversationId, peerUserId, groupId)
                                onDismiss()
                            }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Text("Leave", color = PiccioColors.Danger, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.width(4.dp))
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, "Close", tint = Color(0xFF8E95A3), modifier = Modifier.size(19.dp))
                }
            }

            // Ultra-Slim Single-Row Player Strip (frees vertical space for board + live chat)
            if (game != null && game.players.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    game.players.forEach { p ->
                        val pColor = ludoColor(p.color)
                        val active = p.userId == game.turnUserId && game.phase == "playing"
                        val finishedCount = p.tokens.count { it >= 56 }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) pColor.copy(alpha = 0.24f) else Color(0xFF121A28))
                                .border(
                                    width = if (active) 1.dp else 0.dp,
                                    color = if (active) pColor else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp),
                                )
                                .padding(horizontal = 6.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(pColor),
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
                            if (game.phase == "playing") {
                                Text(
                                    text = "$finishedCount/4",
                                    color = Color.White.copy(alpha = 0.55f),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            } else if (game.phase == "waiting") {
                                Text(
                                    text = if (p.ready) "Ready" else "Wait",
                                    color = if (p.ready) Color(0xFF30D158) else Color(0xFFFFD60A),
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }

            // Clean Compact 15x15 Ludo Board (always rotated so YOUR color sits at Bottom-Left!)
            YallaLudoBoardCanvas(
                players = game?.players.orEmpty(),
                myUserId = myId,
                bottomLeftColor = boardPerspectiveColor,
                movableTokenIndices = canMoveTokenIndices,
                onTapMyToken = { tokenIdx ->
                    container.gameEngine.ludoMove(peerUserId, groupId, tokenIdx)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
            )

            // Lobby Available Color Picker OR Compact Single-Row Dice & Pawn Controls
            val isLobbyOrDone = game == null || game.phase == "finished" || game.phase == "waiting"
            if (isLobbyOrDone) {
                val isJoining = game?.phase == "waiting" && myPlayer == null
                val alreadyJoinedWaiting = game?.phase == "waiting" && myPlayer != null
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF101827))
                        .padding(horizontal = 9.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text(
                        text = when {
                            isJoining -> "Pick an available color to join"
                            alreadyJoinedWaiting -> if (myPlayer?.ready == true) "Unready to switch your color" else "Tap any available color to switch"
                            else -> "Choose your color"
                        },
                        color = Color(0xFF9EA6B4),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        LUDO_TEAM_COLORS.forEach { colorKey ->
                            val takenBy = if (game?.phase == "waiting") {
                                game.players.firstOrNull { it.color.equals(colorKey, ignoreCase = true) }
                            } else null
                            val isMyColor = alreadyJoinedWaiting && myPlayer?.color.equals(colorKey, ignoreCase = true)
                            val isTakenByOther = takenBy != null && !isMyColor
                            val isSelected = (!alreadyJoinedWaiting && selectedColor == colorKey && !isTakenByOther) || isMyColor
                            val canSwitchWhileJoined = alreadyJoinedWaiting && myPlayer?.ready != true && !isTakenByOther && !isMyColor
                            val canPick = (!alreadyJoinedWaiting && !isTakenByOther) || canSwitchWhileJoined
                            val teamColor = ludoColor(colorKey)
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(
                                        when {
                                            isSelected -> teamColor.copy(alpha = 0.28f)
                                            isTakenByOther -> Color(0xFF141922)
                                            else -> Color(0xFF182234)
                                        },
                                    )
                                    .border(
                                        width = if (isSelected) 1.4.dp else 0.6.dp,
                                        color = if (isSelected) teamColor else Color.White.copy(alpha = if (isTakenByOther) 0.05f else 0.14f),
                                        shape = RoundedCornerShape(9.dp),
                                    )
                                    .clickable(enabled = canPick) {
                                        selectedColor = colorKey
                                        if (alreadyJoinedWaiting) {
                                            container.gameEngine.ludoJoin(peerUserId, groupId, color = colorKey)
                                        }
                                    }
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(11.dp)
                                        .clip(CircleShape)
                                        .background(if (isTakenByOther) teamColor.copy(alpha = 0.30f) else teamColor),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isSelected) {
                                        Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(8.dp))
                                    }
                                }
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = colorKey.replaceFirstChar { it.uppercase() },
                                    color = if (isTakenByOther) Color(0xFF555E6F) else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    if (game == null || game.phase == "finished") {
                        LudoActionBtn(
                            label = "Create Match (${selectedColor.replaceFirstChar { it.uppercase() }})",
                            color = ludoColor(selectedColor),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            container.gameEngine.ludoCreate(peerUserId, groupId, color = selectedColor)
                        }
                    } else if (game.phase == "waiting") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            if (myPlayer == null && game.players.size < 4) {
                                val joinColor = if (selectedColor in takenColors) {
                                    LUDO_TEAM_COLORS.firstOrNull { it !in takenColors } ?: selectedColor
                                } else selectedColor
                                LudoActionBtn(
                                    label = "Join as ${joinColor.replaceFirstChar { it.uppercase() }}",
                                    color = ludoColor(joinColor),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    container.gameEngine.ludoJoin(peerUserId, groupId, color = joinColor)
                                }
                            }
                            if (myPlayer != null) {
                                val allReady = game.players.size >= 2 && game.players.all { it.ready }
                                LudoActionBtn(
                                    label = if (myPlayer.ready) "Unready" else "Ready",
                                    color = if (myPlayer.ready) Color(0xFF28A745) else Color(0xFF263042),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    container.gameEngine.ludoReady(peerUserId, groupId, !myPlayer.ready)
                                }
                                if (game.players.size >= 2) {
                                    LudoActionBtn(
                                        label = "Start Match",
                                        color = if (allReady) PiccioColors.IosBlue else Color(0xFF1D2433),
                                        enabled = allReady,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        container.gameEngine.ludoStart(peerUserId, groupId)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    YallaPipDice(
                        value = game.lastDice,
                        canRoll = isMyTurn && !game.awaitingMove,
                        spinKey = diceSpinKey,
                        accentColor = myPlayer?.let { ludoColor(it.color) } ?: YallaGold,
                        onRoll = {
                            diceSpinKey++
                            container.gameEngine.ludoRoll(peerUserId, groupId)
                        },
                    )

                    if (isMyTurn && !game.awaitingMove) {
                        LudoActionBtn("Roll Dice", YallaGoldDark, Modifier.weight(1f)) {
                            diceSpinKey++
                            container.gameEngine.ludoRoll(peerUserId, groupId)
                        }
                    } else if (isMyTurn && game.awaitingMove && myPlayer != null) {
                        val myColor = ludoColor(myPlayer.color)
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            myPlayer.tokens.forEachIndexed { idx, pos ->
                                val movable = idx in canMoveTokenIndices
                                val label = if (pos >= 56) "Done" else "P${idx + 1}"
                                LudoActionBtn(
                                    label = label,
                                    color = if (movable) myColor else Color(0xFF1D2433),
                                    enabled = movable,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    container.gameEngine.ludoMove(peerUserId, groupId, idx)
                                }
                            }
                        }
                    } else {
                        val turnPlayer = game.players.firstOrNull { it.userId == game.turnUserId }
                        Text(
                            text = if (game.awaitingMove) "${turnPlayer?.username ?: "Player"} rolled ${game.lastDice ?: ""}…"
                            else "Waiting for ${turnPlayer?.username ?: "opponent"}…",
                            color = Color(0xFF9EA6B4),
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Live Scrollable Sliding In-Game Chat Feed (fills open space cleanly!)
            LiveGameChatFeed(
                container = container,
                conversationId = conversationId,
                peerUserId = peerUserId,
                groupId = groupId,
                gameKind = ActiveGameKind.LUDO,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )

            InGameVoiceAndChatBar(
                container = container,
                conversationId = conversationId,
                peerUserId = peerUserId,
                groupId = groupId,
                gameKind = ActiveGameKind.LUDO,
                onEnsureMicPermission = onEnsureMicPermission,
            )
        }
    }
}

@Composable
internal fun YallaLudoBoardCanvas(
    players: List<LudoPlayerDto>,
    myUserId: String?,
    bottomLeftColor: String = "blue",
    movableTokenIndices: Set<Int>,
    onTapMyToken: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cwSteps = remember(bottomLeftColor) { ludoRotationStepsForBottomLeft(bottomLeftColor) }
    val pulseTransition = rememberInfiniteTransition(label = "ludo_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_scale",
    )

    // Smooth animated coordinates for every pawn across all 4 teams (rotated so bottomLeftColor is at Bottom-Left)
    val animatedCoords = players.associate { p ->
        val coords = p.tokens.mapIndexed { tIdx, step ->
            val (rawR, rawC) = tokenGridCoord(p.color, p.startOffset, tIdx, step)
            val (targetR, targetC) = rotateLudoCell(rawR, rawC, cwSteps)
            val animR by animateFloatAsState(
                targetValue = targetR,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
                label = "r_${p.userId}_$tIdx",
            )
            val animC by animateFloatAsState(
                targetValue = targetC,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
                label = "c_${p.userId}_$tIdx",
            )
            animR to animC
        }
        p.userId to coords
    }

    // Group pawns sharing the same on-board cell so 2+ pawns render cleanly smaller & side-by-side
    val stackLayouts: Map<Pair<String, Int>, Triple<Float, Float, Float>> = remember(players, cwSteps) {
        val buckets = LinkedHashMap<Pair<Int, Int>, MutableList<Pair<String, Int>>>()
        players.forEach { p ->
            p.tokens.forEachIndexed { tIdx, step ->
                if (step >= 0) {
                    val (rawR, rawC) = tokenGridCoord(p.color, p.startOffset, tIdx, step)
                    val (tr, tc) = rotateLudoCell(rawR, rawC, cwSteps)
                    val key = (tr * 10f).toInt() to (tc * 10f).toInt()
                    buckets.getOrPut(key) { mutableListOf() }.add(p.userId to tIdx)
                }
            }
        }
        val out = HashMap<Pair<String, Int>, Triple<Float, Float, Float>>()
        buckets.values.forEach { group ->
            when (group.size) {
                1 -> out[group[0]] = Triple(0f, 0f, 1f)
                2 -> {
                    out[group[0]] = Triple(-0.22f, 0f, 0.74f)
                    out[group[1]] = Triple(0.22f, 0f, 0.74f)
                }
                3 -> {
                    out[group[0]] = Triple(-0.21f, -0.15f, 0.66f)
                    out[group[1]] = Triple(0.21f, -0.15f, 0.66f)
                    out[group[2]] = Triple(0f, 0.20f, 0.66f)
                }
                else -> {
                    val slots = listOf(
                        -0.21f to -0.21f,
                        0.21f to -0.21f,
                        -0.21f to 0.21f,
                        0.21f to 0.21f,
                    )
                    group.forEachIndexed { i, item ->
                        val (dx, dy) = slots[i % slots.size]
                        out[item] = Triple(dx, dy, 0.62f)
                    }
                }
            }
        }
        out
    }

    // Self-contained square Ludo board with crisp modern frame & guaranteed 1:1 aspect ratio
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF1F2735))
            .padding(2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(YallaTileLight),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(players, myUserId, movableTokenIndices, stackLayouts, cwSteps) {
            detectTapGestures { tap ->
                if (myUserId == null || movableTokenIndices.isEmpty()) return@detectTapGestures
                val me = players.firstOrNull { it.userId == myUserId } ?: return@detectTapGestures
                val cell = size.width / 15f
                var bestIdx = -1
                var bestDist = cell * 1.15f
                me.tokens.forEachIndexed { tIdx, step ->
                    if (tIdx !in movableTokenIndices) return@forEachIndexed
                    val (rawR, rawC) = tokenGridCoord(me.color, me.startOffset, tIdx, step)
                    val (r, c) = rotateLudoCell(rawR, rawC, cwSteps)
                    val (dx, dy, _) = stackLayouts[me.userId to tIdx] ?: Triple(0f, 0f, 1f)
                    val cx = (c + 0.5f + dx) * cell
                    val cy = (r + 0.5f + dy) * cell
                    val d = hypot(tap.x - cx, tap.y - cy)
                    if (d < bestDist) {
                        bestDist = d
                        bestIdx = tIdx
                    }
                }
                if (bestIdx >= 0) onTapMyToken(bestIdx)
            }
        },
    ) {
        val cell = size.width / 15f
        val lineStroke = Stroke(width = 0.9.dp.toPx())

        val red = Color(0xFFE63946)
        val green = Color(0xFF28A745)
        val yellow = Color(0xFFF5B700)
        val blue = Color(0xFF0A84FF)
        val naturalOrder = listOf(red, green, yellow, blue)
        val tlColor = naturalOrder[(0 - cwSteps + 4) % 4]
        val trColor = naturalOrder[(1 - cwSteps + 4) % 4]
        val brColor = naturalOrder[(2 - cwSteps + 4) % 4]
        val blColor = naturalOrder[(3 - cwSteps + 4) % 4]

        // Cream cross track base
        drawRect(YallaTileLight, Offset.Zero, size)

        // 4 Vibrant Home Yards rotated so YOUR selected color sits at Bottom-Left
        drawHomeYard(Offset(0f, 0f), cell, tlColor)
        drawHomeYard(Offset(9 * cell, 0f), cell, trColor)
        drawHomeYard(Offset(9 * cell, 9 * cell), cell, brColor)
        drawHomeYard(Offset(0f, 9 * cell), cell, blColor)

        // Colored Start Squares (indices 0=red, 13=green, 26=yellow, 39=blue)
        val startSquareColors = mapOf(0 to red, 13 to green, 26 to yellow, 39 to blue)

        // Colored 5-cell Home Corridors (rotated with the 4 corners)
        for (i in 1..5) {
            drawRect(tlColor, Offset(i * cell, 7 * cell), Size(cell, cell))
            drawRect(trColor, Offset(7 * cell, i * cell), Size(cell, cell))
            drawRect(brColor, Offset((14 - i) * cell, 7 * cell), Size(cell, cell))
            drawRect(blColor, Offset(7 * cell, (14 - i) * cell), Size(cell, cell))

            drawRect(Color.White.copy(alpha = 0.55f), Offset(i * cell, 7 * cell), Size(cell, cell), style = lineStroke)
            drawRect(Color.White.copy(alpha = 0.55f), Offset(7 * cell, i * cell), Size(cell, cell), style = lineStroke)
            drawRect(Color.White.copy(alpha = 0.55f), Offset((14 - i) * cell, 7 * cell), Size(cell, cell), style = lineStroke)
            drawRect(Color.White.copy(alpha = 0.55f), Offset(7 * cell, (14 - i) * cell), Size(cell, cell), style = lineStroke)
        }

        // Outer 52-cell track + Safe Stars + Start Highlights (rotated rigidly)
        LUDO_OUTER_TRACK.forEachIndexed { idx, (rawR, rawC) ->
            val (r, c) = rotateLudoCell(rawR.toFloat(), rawC.toFloat(), cwSteps)
            val topLeft = Offset(c * cell, r * cell)
            val startCol = startSquareColors[idx]
            if (startCol != null) {
                drawRect(startCol, topLeft, Size(cell, cell))
            } else if (idx in LUDO_SAFE_INDICES) {
                drawRect(Color(0xFFEBE4D2), topLeft, Size(cell, cell))
            }
            drawRect(YallaTileBorder, topLeft, Size(cell, cell), style = lineStroke)

            if (idx in LUDO_SAFE_INDICES) {
                drawFivePointStar(
                    center = Offset((c + 0.5f) * cell, (r + 0.5f) * cell),
                    outerRadius = cell * 0.34f,
                    innerRadius = cell * 0.15f,
                    color = if (startCol != null) Color.White else YallaGoldDark,
                )
            }
        }

        // Center 3x3 Finish Crown Triangles (rotated so YOUR team's triangle is at Bottom)
        val cx = 7.5f * cell
        val cy = 7.5f * cell
        val left = 6 * cell
        val right = 9 * cell
        val top = 6 * cell
        val bottom = 9 * cell
        drawPath(Path().apply { moveTo(left, top); lineTo(cx, cy); lineTo(left, bottom); close() }, tlColor)
        drawPath(Path().apply { moveTo(left, top); lineTo(right, top); lineTo(cx, cy); close() }, trColor)
        drawPath(Path().apply { moveTo(right, top); lineTo(right, bottom); lineTo(cx, cy); close() }, brColor)
        drawPath(Path().apply { moveTo(left, bottom); lineTo(right, bottom); lineTo(cx, cy); close() }, blColor)
        drawRect(YallaGoldDark, Offset(left, top), Size(3 * cell, 3 * cell), style = Stroke(width = 1.5.dp.toPx()))
        drawFivePointStar(Offset(cx, cy), cell * 0.45f, cell * 0.21f, Color.White.copy(alpha = 0.92f))

        // Draw every player's 4 glossy 3D pawns (smaller side-by-side when stacked; movable pawns on top)
        data class DrawablePawn(
            val color: Color,
            val center: Offset,
            val scale: Float,
            val isMovable: Boolean,
        )
        val drawList = ArrayList<DrawablePawn>(players.size * 4)
        players.forEach { player ->
            val pColor = ludoColor(player.color)
            val isMe = player.userId == myUserId
            val coords = animatedCoords[player.userId].orEmpty()
            coords.forEachIndexed { tIdx, (r, c) ->
                val isMovable = isMe && tIdx in movableTokenIndices
                val (dx, dy, scale) = stackLayouts[player.userId to tIdx] ?: Triple(0f, 0f, 1f)
                val center = Offset((c + 0.5f + dx) * cell, (r + 0.5f + dy) * cell)
                drawList.add(DrawablePawn(pColor, center, scale, isMovable))
            }
        }
        drawList.sortedBy { if (it.isMovable) 1 else 0 }.forEach { pawn ->
            val s = pawn.scale
            val center = pawn.center
            if (pawn.isMovable) {
                drawCircle(
                    color = YallaGold.copy(alpha = 0.45f),
                    radius = cell * 0.48f * s * pulseScale,
                    center = center,
                )
                drawCircle(
                    color = Color.White,
                    radius = cell * 0.46f * s * pulseScale,
                    center = center,
                    style = Stroke(width = (1.8.dp * s).toPx()),
                )
            }
            // Drop shadow
            drawCircle(
                color = Color.Black.copy(alpha = 0.35f),
                radius = cell * 0.36f * s,
                center = Offset(center.x, center.y + (1.8.dp * s).toPx()),
            )
            // White outer pawn rim
            drawCircle(Color.White, radius = cell * 0.36f * s, center = center)
            // Colored glossy core
            drawCircle(pawn.color, radius = cell * 0.29f * s, center = center)
            // Specular highlight dot
            drawCircle(
                color = Color.White.copy(alpha = 0.55f),
                radius = cell * 0.10f * s,
                center = Offset(center.x - cell * 0.09f * s, center.y - cell * 0.09f * s),
            )
        }
    }
    }
}

private fun DrawScope.drawHomeYard(origin: Offset, cell: Float, teamColor: Color) {
    val yardSize = Size(6 * cell, 6 * cell)
    drawRect(teamColor, origin, yardSize)
    drawRect(Color.Black.copy(alpha = 0.16f), origin, yardSize, style = Stroke(width = 1.2.dp.toPx()))

    // Rounded white inner sanctuary pad
    val padOrigin = Offset(origin.x + cell * 0.85f, origin.y + cell * 0.85f)
    val padSize = Size(4.3f * cell, 4.3f * cell)
    drawRoundRect(
        color = Color.White,
        topLeft = padOrigin,
        size = padSize,
        cornerRadius = CornerRadius(cell * 0.55f, cell * 0.55f),
    )

    // 4 circular token wells centered symmetrically inside the 0.85..5.15 sanctuary pad (centers at 2.0 & 4.0)
    val wells = listOf(1.5f to 1.5f, 1.5f to 3.5f, 3.5f to 1.5f, 3.5f to 3.5f)
    wells.forEach { (dr, dc) ->
        val c = Offset(origin.x + (dc + 0.5f) * cell, origin.y + (dr + 0.5f) * cell)
        drawCircle(teamColor.copy(alpha = 0.22f), radius = cell * 0.56f, center = c)
        drawCircle(teamColor, radius = cell * 0.56f, center = c, style = Stroke(width = 1.8.dp.toPx()))
    }
}

private fun DrawScope.drawFivePointStar(
    center: Offset,
    outerRadius: Float,
    innerRadius: Float,
    color: Color,
) {
    val path = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) outerRadius else innerRadius
        val angle = (-PI / 2.0) + i * (PI / 5.0)
        val x = center.x + (r * cos(angle)).toFloat()
        val y = center.y + (r * sin(angle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color = color)
}

@Composable
internal fun YallaPipDice(
    value: Int?,
    canRoll: Boolean,
    spinKey: Int,
    accentColor: Color,
    onRoll: () -> Unit,
) {
    val spinDeg by animateFloatAsState(
        targetValue = (spinKey % 4) * 360f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 260f),
        label = "dice_spin",
    )
    val pulse by rememberInfiniteTransition(label = "dice_pulse").animateFloat(
        initialValue = 1f,
        targetValue = if (canRoll) 1.08f else 1f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "dice_scale",
    )

    Box(
        modifier = Modifier
            .size(44.dp)
            .graphicsLayer {
                rotationZ = spinDeg
                scaleX = pulse
                scaleY = pulse
            }
            .clip(RoundedCornerShape(11.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE7EBF3))))
            .border(
                width = if (canRoll) 1.6.dp else 0.8.dp,
                color = if (canRoll) accentColor else Color(0xFFB8C0D0),
                shape = RoundedCornerShape(11.dp),
            )
            .clickable(enabled = canRoll, onClick = onRoll)
            .padding(7.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (value == null || value !in 1..6) {
            Icon(Icons.Rounded.Casino, "Roll Dice", tint = Color(0xFF1A2233), modifier = Modifier.size(28.dp))
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension * 0.135f
                val pipColor = if (value == 6) Color(0xFFD92D20) else Color(0xFF101828)
                val lo = size.width * 0.2f
                val mid = size.width * 0.5f
                val hi = size.width * 0.8f
                val pts = when (value) {
                    1 -> listOf(Offset(mid, mid))
                    2 -> listOf(Offset(lo, lo), Offset(hi, hi))
                    3 -> listOf(Offset(lo, lo), Offset(mid, mid), Offset(hi, hi))
                    4 -> listOf(Offset(lo, lo), Offset(hi, lo), Offset(lo, hi), Offset(hi, hi))
                    5 -> listOf(Offset(lo, lo), Offset(hi, lo), Offset(mid, mid), Offset(lo, hi), Offset(hi, hi))
                    else -> listOf(
                        Offset(lo, lo), Offset(hi, lo),
                        Offset(lo, mid), Offset(hi, mid),
                        Offset(lo, hi), Offset(hi, hi),
                    )
                }
                pts.forEach { drawCircle(pipColor, radius = r, center = it) }
            }
        }
    }
}

private fun ludoRotationStepsForBottomLeft(color: String): Int = when (color.lowercase()) {
    "blue" -> 0    // Blue natively sits at Bottom-Left
    "yellow" -> 1  // 90° CW puts Yellow at Bottom-Left
    "green" -> 2   // 180° puts Green at Bottom-Left
    else -> 3      // 270° CW (90° CCW) puts Red at Bottom-Left
}

private fun rotateLudoCell(r: Float, c: Float, cwSteps: Int): Pair<Float, Float> = when (cwSteps and 3) {
    1 -> c to (14f - r)
    2 -> (14f - r) to (14f - c)
    3 -> (14f - c) to r
    else -> r to c
}

private fun tokenGridCoord(color: String, startOffset: Int, tokenIdx: Int, step: Int): Pair<Float, Float> {
    if (step < 0) {
        val baseOffsets = listOf(1.5f to 1.5f, 1.5f to 3.5f, 3.5f to 1.5f, 3.5f to 3.5f)
        val (dr, dc) = baseOffsets[tokenIdx.coerceIn(0, 3)]
        return when (color.lowercase()) {
            "green" -> dr to (9f + dc)
            "yellow" -> (9f + dr) to (9f + dc)
            "blue" -> (9f + dr) to dc
            else -> dr to dc
        }
    }
    if (step in 0..50) {
        val trackIdx = (startOffset + step) % LUDO_OUTER_TRACK.size
        val (r, c) = LUDO_OUTER_TRACK[trackIdx]
        return r.toFloat() to c.toFloat()
    }
    if (step in 51..55) {
        val k = (step - 50).toFloat()
        return when (color.lowercase()) {
            "green" -> k to 7f
            "yellow" -> 7f to (14f - k)
            "blue" -> (14f - k) to 7f
            else -> 7f to k
        }
    }
    return when (color.lowercase()) {
        "green" -> 6.5f to 7.0f
        "yellow" -> 7.0f to 7.8f
        "blue" -> 7.8f to 7.0f
        else -> 7.0f to 6.5f
    }
}

internal fun ludoColor(color: String): Color = when (color.lowercase()) {
    "green" -> Color(0xFF28A745)
    "yellow" -> Color(0xFFE5A800)
    "blue" -> Color(0xFF0A84FF)
    else -> Color(0xFFE63946)
}

@Composable
internal fun LudoActionBtn(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(color)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (enabled) Color.White else Color.White.copy(alpha = 0.45f),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
