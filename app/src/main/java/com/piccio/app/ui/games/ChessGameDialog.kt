package com.piccio.app.ui.games

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.piccio.app.core.di.AppContainer
import com.piccio.app.core.games.OfflineChessEngine
import com.piccio.app.data.model.GroupMember
import com.piccio.app.ui.theme.PiccioColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ChessPlayMode(val title: String) {
    ONLINE("1v1 Live Chess"),
    BOT("Chess vs Bot"),
    TUTORIAL("Learn Chess"),
}

private data class BotHistorySnapshot(
    val position: OfflineChessEngine.ChessPosition,
    val lastFrom: Int?,
    val lastTo: Int?,
    val sanMove: String?,
)

/**
 * Chess.com-style Chess Dialog with strict, focused mode separation:
 * - Chat (DM or Group): strictly 1v1 Live (with Group Member Invite + Live Spectating)
 * - Settings -> Chess vs Bots: strictly Offline Bot matches with live Coach commentary
 * - Settings -> Learn Chess: strictly 8 interactive playable tutorials & glossary
 *
 * Uses pinned Top Bar + vertically scrollable center + pinned Bottom Bar so expanding
 * Coach explanations NEVER hides the board or bottom controls on compact screens.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChessGameDialog(
    container: AppContainer,
    conversationId: String? = null,
    peerUserId: String? = null,
    groupId: String? = null,
    initialMode: ChessPlayMode = if (conversationId != null) ChessPlayMode.ONLINE else ChessPlayMode.BOT,
    onEnsureMicPermission: ((() -> Unit) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val mode = if (conversationId == null && initialMode == ChessPlayMode.ONLINE) ChessPlayMode.BOT else initialMode
    val isGroup = !groupId.isNullOrBlank()
    val scope = rememberCoroutineScope()

    var boardTheme by remember { mutableStateOf(ChessBoardTheme.CLASSIC_GREEN) }
    var manualFlip by remember { mutableStateOf(false) }

    // Online state (only active in ONLINE mode)
    val games by container.gameEngine.chessGames.collectAsState()
    val onlineGame = if (conversationId != null) games[conversationId] else null
    val myId = container.vault.currentUser?.id
    val myName = container.vault.currentUser?.bestName?.ifBlank { null } ?: "You"

    var groupMembers by remember(groupId) { mutableStateOf<List<GroupMember>>(emptyList()) }
    var peerDisplayName by remember(peerUserId) { mutableStateOf("Opponent") }
    var showInviteSheet by remember { mutableStateOf(false) }

    LaunchedEffect(peerUserId, groupId, mode) {
        if (mode != ChessPlayMode.ONLINE) return@LaunchedEffect
        container.gameEngine.chessSync(peerUserId, groupId)
        if (!groupId.isNullOrBlank()) {
            groupMembers = runCatching { container.groupRepo.fetchGroupDetail(groupId).members }.getOrDefault(emptyList())
        } else if (!peerUserId.isNullOrBlank()) {
            val contact = runCatching { container.db.getContact(peerUserId) }.getOrNull()
            if (contact != null) peerDisplayName = contact.bestName.ifBlank { contact.username }
        }
    }

    // Automatically stop drop-in voice when leaving online Chess
    DisposableEffect(conversationId, mode) {
        onDispose {
            if (mode == ChessPlayMode.ONLINE &&
                conversationId != null &&
                container.gameEngine.activeVoiceConvId.value == conversationId
            ) {
                container.gameEngine.leaveVoiceChat(peerUserId, groupId)
            }
        }
    }

    fun resolveOnlineName(uid: String?, fallback: String): String {
        if (uid.isNullOrBlank()) return fallback
        if (uid == myId) return myName
        if (isGroup) {
            val m = groupMembers.firstOrNull { it.userId == uid }
            if (m != null) return m.bestName.ifBlank { m.username }
        }
        return peerDisplayName
    }

    // =========================================================================
    // OFFLINE BOT GAME STATE
    // =========================================================================
    var selectedBot by remember { mutableStateOf(OfflineChessEngine.BOTS.first()) }
    var humanPlaysWhite by remember { mutableStateOf(true) }
    var botPos by remember { mutableStateOf(OfflineChessEngine.fromFen(OfflineChessEngine.INITIAL_FEN)) }
    var botSelectedSq by remember { mutableStateOf<Int?>(null) }
    var botLastFrom by remember { mutableStateOf<Int?>(null) }
    var botLastTo by remember { mutableStateOf<Int?>(null) }
    var botThinking by remember { mutableStateOf(false) }
    var botHintArrow by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var botQualityBadge by remember { mutableStateOf<Pair<Int, OfflineChessEngine.MoveQuality>?>(null) }
    var botEvalCp by remember { mutableIntStateOf(0) }
    val botSanMoves = remember { mutableStateListOf<String>() }
    val botHistory = remember { mutableStateListOf<BotHistorySnapshot>() }
    var botCoachMsg by remember {
        mutableStateOf(
            OfflineChessEngine.CoachMessage(
                headline = "${OfflineChessEngine.BOTS.first().name} • Ready to play!",
                detail = OfflineChessEngine.BOTS.first().greeting,
                whatItMeansTitle = "How do I start?",
                whatItMeansBody = "Tap any White piece (try pushing the e2 pawn to e4 or Knight g1 to f3) to see green legal move dots. Tap Show Move anytime for a live hint arrow!",
            ),
        )
    }

    // =========================================================================
    // INTERACTIVE TUTORIAL STATE (8 HANDS-ON LESSONS)
    // =========================================================================
    val lessons = OfflineChessEngine.LESSONS
    var lessonIdx by remember { mutableIntStateOf(0) }
    val currentLesson = lessons[lessonIdx]
    var tutPos by remember(lessonIdx) { mutableStateOf(OfflineChessEngine.fromFen(currentLesson.fen)) }
    var tutSelectedSq by remember(lessonIdx) { mutableStateOf<Int?>(null) }
    var tutLastFrom by remember(lessonIdx) { mutableStateOf<Int?>(null) }
    var tutLastTo by remember(lessonIdx) { mutableStateOf<Int?>(null) }
    var tutSolved by remember(lessonIdx) { mutableStateOf(false) }
    var tutShowHintArrow by remember(lessonIdx) { mutableStateOf(false) }
    val completedLessons = remember { mutableStateListOf<String>() }
    var tutCoachMsg by remember(lessonIdx) {
        mutableStateOf(
            OfflineChessEngine.CoachMessage(
                headline = currentLesson.title,
                detail = currentLesson.prompt,
                whatItMeansTitle = "What does this mean?",
                whatItMeansBody = currentLesson.whatItMeans,
            ),
        )
    }

    // =========================================================================
    // ONLINE 1v1 SELECTION STATE
    // =========================================================================
    var onlineSelectedSq by remember { mutableStateOf<Int?>(null) }

    // Shared Popups / Sheets
    var pendingPromo by remember { mutableStateOf<Triple<ChessPlayMode, Int, Int>?>(null) }
    var showBotPickerSheet by remember { mutableStateOf(false) }
    var showLessonListSheet by remember { mutableStateOf(false) }
    var showGlossarySheet by remember { mutableStateOf(false) }
    var botExplainSheetMsg by remember { mutableStateOf<OfflineChessEngine.CoachMessage?>(null) }

    fun resetBotGame(
        bot: OfflineChessEngine.ChessBotProfile = selectedBot,
        playAsWhite: Boolean = humanPlaysWhite,
    ) {
        selectedBot = bot
        humanPlaysWhite = playAsWhite
        manualFlip = false
        botPos = OfflineChessEngine.fromFen(OfflineChessEngine.INITIAL_FEN)
        botSelectedSq = null
        botLastFrom = null
        botLastTo = null
        botThinking = false
        botHintArrow = null
        botQualityBadge = null
        botEvalCp = 0
        botSanMoves.clear()
        botHistory.clear()
        botCoachMsg = OfflineChessEngine.CoachMessage(
            headline = "${bot.name} (${bot.elo} ELO)",
            detail = bot.greeting,
            whatItMeansTitle = "Playing as ${if (playAsWhite) "White" else "Black"}",
            whatItMeansBody = if (playAsWhite) {
                "White moves first! Good opening moves push a central pawn (e4 or d4) or develop a Knight (Nf3). Tap Show Move anytime if you're unsure."
            } else {
                "Black responds to White's opening! Watch what ${bot.name} plays first, then challenge the center and develop your Knights & Bishops."
            },
        )
    }

    // Trigger Bot's turn asynchronously
    LaunchedEffect(mode, botPos, selectedBot, humanPlaysWhite) {
        if (mode != ChessPlayMode.BOT) return@LaunchedEffect
        val outcome = OfflineChessEngine.gameOutcome(botPos)
        if (outcome.isOver) {
            botThinking = false
            return@LaunchedEffect
        }
        val isBotsTurn = botPos.whiteToMove != humanPlaysWhite
        if (!isBotsTurn) return@LaunchedEffect

        botThinking = true
        val startPos = botPos
        val activeBot = selectedBot
        val playWhite = humanPlaysWhite
        delay(340)
        val result = withContext(Dispatchers.Default) {
            val chosen = OfflineChessEngine.chooseBotMove(startPos, activeBot) ?: return@withContext null
            val san = OfflineChessEngine.toSan(startPos, chosen)
            val next = OfflineChessEngine.applyMove(startPos, chosen)
            val explain = OfflineChessEngine.explainBotMove(startPos, chosen, next, activeBot, playWhite)
            Triple(chosen, san, next to explain)
        }
        if (result != null && botPos == startPos && mode == ChessPlayMode.BOT) {
            val (chosen, san, pair) = result
            val (nextPos, explain) = pair
            botHistory.add(BotHistorySnapshot(startPos, botLastFrom, botLastTo, san))
            botPos = nextPos
            botLastFrom = chosen.from
            botLastTo = chosen.to
            botSanMoves.add(san)
            botEvalCp = explain.evalCpWhite
            botQualityBadge = null
            botHintArrow = null
            botCoachMsg = explain
        }
        botThinking = false
    }

    fun executeBotHumanMove(move: OfflineChessEngine.ChessMove) {
        val before = botPos
        val san = OfflineChessEngine.toSan(before, move)
        val after = OfflineChessEngine.applyMove(before, move)
        botHistory.add(BotHistorySnapshot(before, botLastFrom, botLastTo, san))
        botPos = after
        botLastFrom = move.from
        botLastTo = move.to
        botSelectedSq = null
        botHintArrow = null
        botSanMoves.add(san)

        val playWhite = humanPlaysWhite
        scope.launch {
            val review = withContext(Dispatchers.Default) {
                OfflineChessEngine.reviewHumanMove(before, move, after, playWhite)
            }
            botEvalCp = review.evalCpWhite
            botQualityBadge = move.to to review.quality
            botCoachMsg = review
        }
    }

    fun executeTutorialMove(move: OfflineChessEngine.ChessMove) {
        val lesson = currentLesson
        if (move.uci in lesson.acceptedUcis) {
            tutPos = OfflineChessEngine.applyMove(tutPos, move)
            tutLastFrom = move.from
            tutLastTo = move.to
            tutSelectedSq = null
            tutShowHintArrow = false
            tutSolved = true
            if (lesson.id !in completedLessons) completedLessons.add(lesson.id)
            tutCoachMsg = OfflineChessEngine.CoachMessage(
                headline = "Lesson Complete!",
                detail = lesson.successMessage,
                quality = OfflineChessEngine.MoveQuality.BEST,
            )
        } else {
            tutSelectedSq = null
            tutCoachMsg = OfflineChessEngine.CoachMessage(
                headline = "Almost! Try another move",
                detail = lesson.wrongMoveTip,
                whatItMeansTitle = "Review this concept",
                whatItMeansBody = lesson.whatItMeans,
                quality = OfflineChessEngine.MoveQuality.INACCURACY,
            )
        }
    }

    fun triggerCoachHint() {
        if (mode == ChessPlayMode.TUTORIAL) {
            tutShowHintArrow = true
            OfflineChessEngine.findMoveByUci(tutPos, currentLesson.hintUci)?.let { tutSelectedSq = it.from }
            return
        }
        if (mode == ChessPlayMode.BOT && !botThinking && botPos.whiteToMove == humanPlaysWhite) {
            val snapshotPos = botPos
            val playWhite = humanPlaysWhite
            scope.launch {
                val advice = withContext(Dispatchers.Default) {
                    OfflineChessEngine.coachAdviceForTurn(snapshotPos, playWhite)
                }
                botCoachMsg = advice
                botEvalCp = advice.evalCpWhite
                advice.suggestedMove?.let { m ->
                    botHintArrow = m.from to m.to
                    botSelectedSq = m.from
                }
            }
        }
    }

    fun undoBotMove() {
        if (botThinking || botHistory.isEmpty()) return
        var target: BotHistorySnapshot? = null
        while (botHistory.isNotEmpty()) {
            val snap = botHistory.removeAt(botHistory.lastIndex)
            if (botSanMoves.isNotEmpty()) botSanMoves.removeAt(botSanMoves.lastIndex)
            target = snap
            if (snap.position.whiteToMove == humanPlaysWhite) break
        }
        if (target != null) {
            botPos = target.position
            botLastFrom = target.lastFrom
            botLastTo = target.lastTo
            botSelectedSq = null
            botHintArrow = null
            botQualityBadge = null
            botEvalCp = OfflineChessEngine.evaluateCentipawns(target.position)
            botCoachMsg = OfflineChessEngine.CoachMessage(
                headline = "Move taken back!",
                detail = "Try a fresh idea! Tap Show Move if you want Coach's suggestion.",
                whatItMeansTitle = "Why use Takeback?",
                whatItMeansBody = "Testing different moves in the same position is one of the fastest ways to spot tactics and learn chess patterns!",
            )
        }
    }

    // Derive board state for active mode
    val onlinePos = remember(onlineGame?.fen) { OfflineChessEngine.fromFen(onlineGame?.fen) }
    val amOnlineWhite = onlineGame != null && myId != null && onlineGame.whiteUserId == myId
    val amOnlineBlack = onlineGame != null && myId != null && onlineGame.blackUserId == myId
    val isSpectator = mode == ChessPlayMode.ONLINE && onlineGame != null && !amOnlineWhite && !amOnlineBlack &&
        (onlineGame.status == "active" || (onlineGame.status == "waiting" && onlineGame.invitedUserId != null && onlineGame.invitedUserId != myId))
    val isOnlineMyTurn = onlineGame != null && onlineGame.status == "active" &&
        ((onlineGame.turn == "white" && amOnlineWhite) || (onlineGame.turn == "black" && amOnlineBlack))

    val activePos = when (mode) {
        ChessPlayMode.ONLINE -> onlinePos
        ChessPlayMode.BOT -> botPos
        ChessPlayMode.TUTORIAL -> tutPos
    }
    val baseFlip = when (mode) {
        ChessPlayMode.ONLINE -> amOnlineBlack && !amOnlineWhite
        ChessPlayMode.BOT -> !humanPlaysWhite
        ChessPlayMode.TUTORIAL -> !currentLesson.playerIsWhite
    }
    val flipBoard = if (manualFlip) !baseFlip else baseFlip

    val activeSelectedSq = when (mode) {
        ChessPlayMode.ONLINE -> onlineSelectedSq
        ChessPlayMode.BOT -> botSelectedSq
        ChessPlayMode.TUTORIAL -> tutSelectedSq
    }
    val legalTargets: Set<Int> = remember(mode, activePos, activeSelectedSq) {
        val sel = activeSelectedSq ?: return@remember emptySet()
        OfflineChessEngine.legalMovesFrom(activePos, sel).map { it.to }.toSet()
    }
    val lastFrom = when (mode) {
        ChessPlayMode.ONLINE -> onlineGame?.lastMove?.take(2)?.let { OfflineChessEngine.nameToSq(it) }?.takeIf { it >= 0 }
        ChessPlayMode.BOT -> botLastFrom
        ChessPlayMode.TUTORIAL -> tutLastFrom
    }
    val lastTo = when (mode) {
        ChessPlayMode.ONLINE -> onlineGame?.lastMove?.drop(2)?.take(2)?.let { OfflineChessEngine.nameToSq(it) }?.takeIf { it >= 0 }
        ChessPlayMode.BOT -> botLastTo
        ChessPlayMode.TUTORIAL -> tutLastTo
    }
    val activeHintArrow: Pair<Int, Int>? = when (mode) {
        ChessPlayMode.BOT -> botHintArrow
        ChessPlayMode.TUTORIAL -> if (tutShowHintArrow && !tutSolved) {
            OfflineChessEngine.findMoveByUci(tutPos, currentLesson.hintUci)?.let { it.from to it.to }
        } else null
        ChessPlayMode.ONLINE -> null
    }

    val material = remember(activePos) { OfflineChessEngine.materialSummary(activePos) }
    val bodyScroll = rememberScrollState()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ChessComPalette.Bg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            // 1. Pinned Minimal Chess.com Top Bar (Clean status folded right into header)
            val whiteName = resolveOnlineName(onlineGame?.whiteUserId, "White")
            val blackName = resolveOnlineName(onlineGame?.blackUserId, "Black")
            val invitedName = resolveOnlineName(onlineGame?.invitedUserId, "Invited Player")
            val onlineStatusSubtitle = when {
                onlineGame == null -> if (isGroup) "Challenge a member • Others spectate" else "Tap New Game to play"
                onlineGame.status == "waiting" -> when {
                    onlineGame.invitedUserId != null && onlineGame.invitedUserId == myId -> "$whiteName invited you"
                    onlineGame.invitedUserId != null -> "Waiting for $invitedName…"
                    else -> "Waiting for Black…"
                }
                onlineGame.status == "active" -> when {
                    isSpectator -> "Spectating • $whiteName vs $blackName"
                    isOnlineMyTurn -> "Your turn"
                    else -> "Opponent's turn"
                }
                else -> "Game Over • ${onlineGame.status.replaceFirstChar { it.uppercase() }}"
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(modifier = Modifier.weight(1f).padding(start = 2.dp)) {
                    Text(
                        text = when (mode) {
                            ChessPlayMode.ONLINE -> "1v1 Chess"
                            ChessPlayMode.BOT -> selectedBot.name
                            ChessPlayMode.TUTORIAL -> "Learn Chess"
                        },
                        color = Color.White,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val topSubtitle = when (mode) {
                        ChessPlayMode.ONLINE -> onlineStatusSubtitle
                        ChessPlayMode.BOT -> "${selectedBot.elo} ELO • Offline"
                        ChessPlayMode.TUTORIAL -> "Lesson ${lessonIdx + 1}/${lessons.size} • ${currentLesson.category}"
                    }
                    Text(
                        text = topSubtitle,
                        color = if (mode == ChessPlayMode.ONLINE && isOnlineMyTurn) ChessComPalette.AccentGreen else ChessComPalette.Muted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (mode == ChessPlayMode.ONLINE && onlineGame != null &&
                    (onlineGame.status == "active" || onlineGame.status == "waiting") &&
                    (amOnlineWhite || amOnlineBlack) && conversationId != null
                ) {
                    SmallChessTopIconBtn(
                        icon = Icons.Rounded.Flag,
                        contentDesc = "Resign Match",
                        tint = PiccioColors.Danger,
                        onClick = {
                            container.gameEngine.closeChess(conversationId, peerUserId, groupId)
                            onDismiss()
                        },
                    )
                }
                SmallChessTopIconBtn(
                    icon = Icons.Rounded.Palette,
                    contentDesc = "Board Theme: ${boardTheme.label}",
                    onClick = { boardTheme = boardTheme.next() },
                )
                SmallChessTopIconBtn(
                    icon = Icons.Rounded.SwapVert,
                    contentDesc = "Flip Board",
                    onClick = { manualFlip = !manualFlip },
                )
                SmallChessTopIconBtn(
                    icon = Icons.Rounded.Close,
                    contentDesc = "Close Chess",
                    onClick = onDismiss,
                )
            }

            // 2. Middle Content (ONLINE fills remaining space with live sliding chat feed; BOT & TUTORIAL stay clean & scrollable)
            val middleModifier = if (mode == ChessPlayMode.ONLINE) {
                Modifier.weight(1f).fillMaxWidth()
            } else {
                Modifier.weight(1f).fillMaxWidth().verticalScroll(bodyScroll)
            }
            Column(
                modifier = middleModifier,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                // Minimal Coach Strip for Bot mode; full Coach Card for Learn Chess
                when (mode) {
                    ChessPlayMode.BOT -> {
                        val bubbleMsg = if (botThinking) {
                            OfflineChessEngine.CoachMessage(
                                headline = "${selectedBot.name} is thinking…",
                                detail = "Looking at candidate moves.",
                                evalCpWhite = botEvalCp,
                            )
                        } else {
                            botCoachMsg
                        }
                        CompactBotCoachStrip(
                            coachBadgeColor = Color(selectedBot.avatarHex),
                            message = bubbleMsg,
                            onTapExplain = if (!botThinking && !bubbleMsg.whatItMeansBody.isNullOrBlank()) {
                                { botExplainSheetMsg = bubbleMsg }
                            } else null,
                        )
                    }

                    ChessPlayMode.TUTORIAL -> {
                        ChessCoachBubble(
                            coachName = "Chess Coach",
                            coachBadgeColor = ChessComPalette.AccentGreen,
                            isTutorial = true,
                            message = tutCoachMsg,
                            onTapHint = if (!tutSolved) {
                                { triggerCoachHint() }
                            } else null,
                            onOpenGlossary = { showGlossarySheet = true },
                        )
                    }

                    ChessPlayMode.ONLINE -> Unit
                }

                // Top Player Strip
                val topIsWhite = flipBoard
                val topCaptured = if (topIsWhite) material.capturedByWhite else material.capturedByBlack
                val topAdv = if (topIsWhite) material.whiteAdvantage else -material.whiteAdvantage
                when (mode) {
                    ChessPlayMode.BOT -> {
                        val humanAtTop = manualFlip
                        val topName = if (humanAtTop) myName else selectedBot.name
                        val topElo = if (humanAtTop) "You" else "${selectedBot.elo}"
                        val topColor = if (humanAtTop) PiccioColors.IosBlue else Color(selectedBot.avatarHex)
                        val topTurn = activePos.whiteToMove == topIsWhite && !OfflineChessEngine.gameOutcome(botPos).isOver
                        ChessPlayerStrip(
                            name = topName,
                            subtitle = if (humanAtTop) null else selectedBot.title,
                            eloBadge = topElo,
                            avatarBg = topColor,
                            isActiveTurn = topTurn,
                            capturedPieces = topCaptured,
                            materialAdvantage = topAdv,
                        )
                    }
                    ChessPlayMode.TUTORIAL -> {
                        ChessPlayerStrip(
                            name = "Practice Board",
                            subtitle = "${currentLesson.category} • Lesson ${lessonIdx + 1}/${lessons.size}",
                            eloBadge = "${completedLessons.size}/${lessons.size} done",
                            avatarBg = Color(0xFF475569),
                            isActiveTurn = false,
                            capturedPieces = emptyList(),
                            materialAdvantage = 0,
                        )
                    }
                    ChessPlayMode.ONLINE -> {
                        val topUid = if (topIsWhite) onlineGame?.whiteUserId else onlineGame?.blackUserId
                        val topTurn = onlineGame?.status == "active" &&
                            ((onlineGame.turn == "white" && topIsWhite) || (onlineGame.turn == "black" && !topIsWhite))
                        ChessPlayerStrip(
                            name = resolveOnlineName(topUid, if (topIsWhite) "White" else "Black"),
                            avatarBg = if (topUid == myId) PiccioColors.IosBlue else Color(0xFF334155),
                            isActiveTurn = topTurn,
                            capturedPieces = topCaptured,
                            materialAdvantage = topAdv,
                        )
                    }
                }

                // Center Chess.com Board (+ Exact-Height Animated Eval Bar in Bot mode)
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val showEval = mode == ChessPlayMode.BOT
                    val boardSide = if (showEval) (maxWidth - 14.dp).coerceAtLeast(220.dp) else maxWidth
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (showEval) {
                            ChessEvalBar(
                                evalCpWhite = botEvalCp,
                                flipBoard = flipBoard,
                                modifier = Modifier.height(boardSide),
                            )
                        }

                        ChessComBoard(
                            position = activePos,
                            flipBoard = flipBoard,
                            theme = boardTheme,
                            selectedSq = activeSelectedSq,
                            legalTargets = legalTargets,
                            lastMoveFrom = lastFrom,
                            lastMoveTo = lastTo,
                            hintArrow = activeHintArrow,
                            moveQualityBadge = if (mode == ChessPlayMode.BOT) botQualityBadge else null,
                            enabled = when (mode) {
                                ChessPlayMode.ONLINE -> isOnlineMyTurn
                                ChessPlayMode.BOT -> !botThinking && !OfflineChessEngine.gameOutcome(botPos).isOver &&
                                    botPos.whiteToMove == humanPlaysWhite
                                ChessPlayMode.TUTORIAL -> !tutSolved
                            },
                            modifier = Modifier.size(boardSide),
                            onSquareTap = { sq ->
                                val piece = activePos.board[sq]
                                val sideWhite = activePos.whiteToMove
                                val currentSel = activeSelectedSq

                                if (currentSel == null) {
                                    if (OfflineChessEngine.isOwnPiece(piece, sideWhite)) {
                                        when (mode) {
                                            ChessPlayMode.ONLINE -> onlineSelectedSq = sq
                                            ChessPlayMode.BOT -> botSelectedSq = sq
                                            ChessPlayMode.TUTORIAL -> tutSelectedSq = sq
                                        }
                                    }
                                } else if (currentSel == sq) {
                                    when (mode) {
                                        ChessPlayMode.ONLINE -> onlineSelectedSq = null
                                        ChessPlayMode.BOT -> botSelectedSq = null
                                        ChessPlayMode.TUTORIAL -> tutSelectedSq = null
                                    }
                                } else if (OfflineChessEngine.isOwnPiece(piece, sideWhite)) {
                                    when (mode) {
                                        ChessPlayMode.ONLINE -> onlineSelectedSq = sq
                                        ChessPlayMode.BOT -> botSelectedSq = sq
                                        ChessPlayMode.TUTORIAL -> tutSelectedSq = sq
                                    }
                                } else {
                                    val matching = OfflineChessEngine.legalMovesFrom(activePos, currentSel)
                                        .filter { it.to == sq }
                                    if (matching.isEmpty()) {
                                        when (mode) {
                                            ChessPlayMode.ONLINE -> onlineSelectedSq = null
                                            ChessPlayMode.BOT -> botSelectedSq = null
                                            ChessPlayMode.TUTORIAL -> tutSelectedSq = null
                                        }
                                    } else if (matching.size > 1 && matching.any { it.promotion != null }) {
                                        pendingPromo = Triple(mode, currentSel, sq)
                                    } else {
                                        val chosen = matching.first()
                                        when (mode) {
                                            ChessPlayMode.ONLINE -> {
                                                onlineSelectedSq = null
                                                container.gameEngine.chessMove(peerUserId, groupId, chosen.uci)
                                            }
                                            ChessPlayMode.BOT -> executeBotHumanMove(chosen)
                                            ChessPlayMode.TUTORIAL -> executeTutorialMove(chosen)
                                        }
                                    }
                                }
                            },
                        )
                    }
                }

                // Bottom Player Strip
                val botIsWhite = !flipBoard
                val bottomCaptured = if (botIsWhite) material.capturedByWhite else material.capturedByBlack
                val bottomAdv = if (botIsWhite) material.whiteAdvantage else -material.whiteAdvantage
                when (mode) {
                    ChessPlayMode.BOT -> {
                        val meAtBottom = !manualFlip
                        val bottomName = if (meAtBottom) myName else selectedBot.name
                        val bottomElo = if (meAtBottom) "You" else "${selectedBot.elo}"
                        val bottomColor = if (meAtBottom) PiccioColors.IosBlue else Color(selectedBot.avatarHex)
                        val bottomTurn = activePos.whiteToMove == botIsWhite && !OfflineChessEngine.gameOutcome(botPos).isOver
                        ChessPlayerStrip(
                            name = bottomName,
                            eloBadge = bottomElo,
                            avatarBg = bottomColor,
                            isActiveTurn = bottomTurn,
                            capturedPieces = bottomCaptured,
                            materialAdvantage = bottomAdv,
                        )
                    }
                    ChessPlayMode.TUTORIAL -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ChessComPalette.Surface)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = if (tutSolved) Icons.Rounded.CheckCircle else Icons.Rounded.School,
                                contentDescription = null,
                                tint = if (tutSolved) ChessComPalette.AccentGreen else Color(0xFF7CEEFF),
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = if (tutSolved) "Great job! Tap Next to continue." else "Tap a piece to see its legal move dots",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    ChessPlayMode.ONLINE -> {
                        val bottomUid = if (botIsWhite) onlineGame?.whiteUserId else onlineGame?.blackUserId
                        val bottomTurn = onlineGame?.status == "active" &&
                            ((onlineGame.turn == "white" && botIsWhite) || (onlineGame.turn == "black" && !botIsWhite))
                        ChessPlayerStrip(
                            name = resolveOnlineName(bottomUid, if (botIsWhite) "White" else "Black"),
                            avatarBg = if (bottomUid == myId) PiccioColors.IosBlue else Color(0xFF475569),
                            isActiveTurn = bottomTurn,
                            capturedPieces = bottomCaptured,
                            materialAdvantage = bottomAdv,
                        )
                    }
                }

                // Live Scrollable In-Game Chat Feed in the open space below Online 1v1 Chess
                if (mode == ChessPlayMode.ONLINE && conversationId != null) {
                    LiveGameChatFeed(
                        container = container,
                        conversationId = conversationId,
                        peerUserId = peerUserId,
                        groupId = groupId,
                        gameKind = ActiveGameKind.CHESS,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                    )
                }

                // SAN Move History Strip (Bot mode only)
                val sanList: List<String> = if (mode == ChessPlayMode.BOT) botSanMoves else emptyList()
                if (sanList.isNotEmpty()) {
                    val moveScroll = rememberScrollState()
                    LaunchedEffect(sanList.size) { moveScroll.animateScrollTo(moveScroll.maxValue) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(ChessComPalette.Surface)
                            .horizontalScroll(moveScroll)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        var i = 0
                        var moveNum = 1
                        while (i < sanList.size) {
                            Text("$moveNum.", color = ChessComPalette.Muted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            Text(sanList[i], color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            if (i + 1 < sanList.size) {
                                Text(sanList[i + 1], color = Color(0xFFD5D4D0), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                            Spacer(Modifier.width(4.dp))
                            i += 2
                            moveNum++
                        }
                    }
                }
            }

            // 3. Pinned Bottom Controls Bar (Always reachable — never clipped!)
            when (mode) {
                ChessPlayMode.BOT -> {
                    val outcome = OfflineChessEngine.gameOutcome(botPos)
                    if (outcome.isOver) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ChessComPrimaryButton(
                                label = "Play Rematch",
                                bg = ChessComPalette.AccentGreen,
                                modifier = Modifier.weight(1f),
                                onClick = { resetBotGame() },
                            )
                            ChessComPrimaryButton(
                                label = "Switch Bot",
                                bg = ChessComPalette.Card,
                                modifier = Modifier.weight(1f),
                                onClick = { showBotPickerSheet = true },
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ChessComPalette.Surface)
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            ChessBottomToolBtn(
                                icon = Icons.Rounded.SmartToy,
                                label = "Bots",
                                tint = Color(selectedBot.avatarHex),
                                modifier = Modifier.weight(1f),
                                onClick = { showBotPickerSheet = true },
                            )
                            ChessBottomToolBtn(
                                icon = Icons.Rounded.Lightbulb,
                                label = "Hint",
                                tint = ChessComPalette.AccentGreen,
                                modifier = Modifier.weight(1f),
                                onClick = { triggerCoachHint() },
                            )
                            ChessBottomToolBtn(
                                icon = Icons.AutoMirrored.Rounded.Undo,
                                label = "Undo",
                                tint = Color(0xFFF59E0B),
                                enabled = botHistory.isNotEmpty() && !botThinking,
                                modifier = Modifier.weight(1f),
                                onClick = { undoBotMove() },
                            )
                            ChessBottomToolBtn(
                                icon = Icons.AutoMirrored.Rounded.MenuBook,
                                label = "Terms",
                                tint = Color(0xFF7CEEFF),
                                modifier = Modifier.weight(1f),
                                onClick = { showGlossarySheet = true },
                            )
                            ChessBottomToolBtn(
                                icon = Icons.Rounded.Refresh,
                                label = "New",
                                tint = Color.White,
                                modifier = Modifier.weight(1f),
                                onClick = { resetBotGame() },
                            )
                        }
                    }
                }

                ChessPlayMode.TUTORIAL -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ChessBottomToolBtn(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            label = "Prev",
                            tint = Color.White,
                            enabled = lessonIdx > 0,
                            modifier = Modifier.weight(1f),
                            onClick = { if (lessonIdx > 0) lessonIdx-- },
                        )
                        ChessBottomToolBtn(
                            icon = Icons.Rounded.Lightbulb,
                            label = "Hint",
                            tint = ChessComPalette.AccentGreen,
                            enabled = !tutSolved,
                            modifier = Modifier.weight(1f),
                            onClick = { triggerCoachHint() },
                        )
                        ChessBottomToolBtn(
                            icon = Icons.Rounded.Tune,
                            label = "Lessons",
                            tint = Color(0xFF7CEEFF),
                            modifier = Modifier.weight(1f),
                            onClick = { showLessonListSheet = true },
                        )
                        ChessBottomToolBtn(
                            icon = Icons.AutoMirrored.Rounded.MenuBook,
                            label = "Terms",
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.weight(1f),
                            onClick = { showGlossarySheet = true },
                        )
                        ChessBottomToolBtn(
                            icon = Icons.AutoMirrored.Rounded.ArrowForward,
                            label = if (lessonIdx < lessons.lastIndex) "Next" else "Done",
                            tint = ChessComPalette.AccentGreen,
                            highlight = tutSolved,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (lessonIdx < lessons.lastIndex) {
                                    lessonIdx++
                                } else {
                                    onDismiss()
                                }
                            },
                        )
                    }
                }

                ChessPlayMode.ONLINE -> {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        val canAccept = onlineGame != null && onlineGame.status == "waiting" &&
                            !amOnlineWhite && !amOnlineBlack &&
                            (onlineGame.invitedUserId == null || onlineGame.invitedUserId == myId)

                        if (onlineGame == null || onlineGame.status !in listOf("waiting", "active")) {
                            ChessComPrimaryButton(
                                label = if (isGroup) "Challenge Member" else "New Game",
                                bg = ChessComPalette.AccentGreen,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    onlineSelectedSq = null
                                    if (isGroup && groupMembers.size > 1) {
                                        showInviteSheet = true
                                    } else {
                                        container.gameEngine.chessCreate(peerUserId, groupId)
                                    }
                                },
                            )
                        } else if (canAccept) {
                            ChessComPrimaryButton(
                                label = if (onlineGame.invitedUserId == myId) "Accept Challenge" else "Join Match",
                                bg = ChessComPalette.AccentGreen,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { container.gameEngine.chessJoin(peerUserId, groupId) },
                            )
                        }
                        if (conversationId != null && onEnsureMicPermission != null) {
                            InGameVoiceAndChatBar(
                                container = container,
                                conversationId = conversationId,
                                peerUserId = peerUserId,
                                groupId = groupId,
                                gameKind = ActiveGameKind.CHESS,
                                onEnsureMicPermission = onEnsureMicPermission,
                            )
                        }
                    }
                }
            }
        }
    }

    // =========================================================================
    // GROUP CHESS INVITE MEMBER SHEET (CHALLENGE SPECIFIC MEMBER OR OPEN TABLE)
    // =========================================================================
    if (showInviteSheet && isGroup) {
        val otherMembers = remember(groupMembers, myId) {
            groupMembers.filter { it.userId != myId }
        }
        ModalBottomSheet(
            onDismissRequest = { showInviteSheet = false },
            containerColor = ChessComPalette.Surface,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Text(
                        text = "Challenge a Group Member",
                        color = Color.White,
                        fontSize = 17.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Other members in this group can watch the match live as spectators.",
                        color = ChessComPalette.Muted,
                        fontSize = 12.5.sp,
                        modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
                    )
                }
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ChessComPalette.AccentGreen.copy(alpha = 0.18f))
                            .border(0.8.dp, ChessComPalette.AccentGreen.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                            .clickable {
                                showInviteSheet = false
                                container.gameEngine.chessCreate(peerUserId, groupId, invitedUserId = null)
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Group, null, tint = ChessComPalette.AccentGreen, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Open Table (Anyone Can Join)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("First group member to tap Join plays Black", color = ChessComPalette.Muted, fontSize = 12.sp)
                        }
                    }
                }
                items(otherMembers, key = { it.userId }) { member ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ChessComPalette.Card)
                            .border(0.6.dp, ChessComPalette.Border, RoundedCornerShape(12.dp))
                            .clickable {
                                showInviteSheet = false
                                container.gameEngine.chessCreate(peerUserId, groupId, invitedUserId = member.userId)
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(PiccioColors.IosBlue.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = member.bestName.take(1).uppercase().ifEmpty { "U" },
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(member.bestName, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("@${member.username}", color = ChessComPalette.Muted, fontSize = 11.5.sp)
                        }
                        Icon(Icons.Rounded.PersonAdd, null, tint = ChessComPalette.AccentGreen, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    // =========================================================================
    // PROMOTION PICKER (CRISP VECTOR PIECES)
    // =========================================================================
    pendingPromo?.let { (promoMode, fromSq, toSq) ->
        val isWhitePromo = activePos.whiteToMove
        AlertDialog(
            containerColor = ChessComPalette.Surface,
            onDismissRequest = { pendingPromo = null },
            title = { Text("Promote Pawn", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    listOf('q' to "Queen", 'r' to "Rook", 'b' to "Bishop", 'n' to "Knight").forEach { (code, label) ->
                        val pieceChar = if (isWhitePromo) code.uppercaseChar() else code
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(ChessComPalette.Card)
                                .border(0.8.dp, ChessComPalette.Border, RoundedCornerShape(12.dp))
                                .clickable {
                                    pendingPromo = null
                                    val chosen = OfflineChessEngine.legalMovesFrom(activePos, fromSq)
                                        .firstOrNull { it.to == toSq && it.promotion == code }
                                    if (chosen != null) {
                                        when (promoMode) {
                                            ChessPlayMode.ONLINE -> {
                                                onlineSelectedSq = null
                                                container.gameEngine.chessMove(peerUserId, groupId, chosen.uci)
                                            }
                                            ChessPlayMode.BOT -> executeBotHumanMove(chosen)
                                            ChessPlayMode.TUTORIAL -> executeTutorialMove(chosen)
                                        }
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            ChessPieceVector(piece = pieceChar, modifier = Modifier.size(38.dp))
                            Spacer(Modifier.height(4.dp))
                            Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            },
            confirmButton = {},
        )
    }

    // =========================================================================
    // BOT ROSTER & SIDE PICKER SHEET
    // =========================================================================
    if (showBotPickerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showBotPickerSheet = false },
            containerColor = ChessComPalette.Surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Choose Your Offline Bot", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ChessComPalette.Card)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(true to "Play as White (1st)", false to "Play as Black (2nd)").forEach { (w, lbl) ->
                        val picked = humanPlaysWhite == w
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (picked) ChessComPalette.AccentGreen else Color.Transparent)
                                .clickable {
                                    humanPlaysWhite = w
                                    resetBotGame(selectedBot, w)
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(lbl, color = if (picked) Color.White else ChessComPalette.Muted, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                OfflineChessEngine.BOTS.forEach { bot ->
                    val isCurrent = bot.id == selectedBot.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isCurrent) Color(bot.avatarHex).copy(alpha = 0.16f) else ChessComPalette.Card)
                            .border(
                                width = if (isCurrent) 1.2.dp else 0.7.dp,
                                color = if (isCurrent) Color(bot.avatarHex) else ChessComPalette.Border,
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable {
                                showBotPickerSheet = false
                                resetBotGame(bot, humanPlaysWhite)
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.size(42.dp).clip(CircleShape).background(Color(bot.avatarHex)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.SmartToy, null, tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(bot.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.White.copy(alpha = 0.10f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text("${bot.elo} ELO", color = Color(0xFFE5E7EB), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Text(bot.tagline, color = ChessComPalette.Muted, fontSize = 12.sp, lineHeight = 16.sp)
                        }
                    }
                }
            }
        }
    }

    // =========================================================================
    // INTERACTIVE TUTORIAL LESSONS LIST SHEET
    // =========================================================================
    if (showLessonListSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLessonListSheet = false },
            containerColor = ChessComPalette.Surface,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Text(
                        text = "Interactive Chess Lessons (${completedLessons.size}/${lessons.size})",
                        color = Color.White,
                        fontSize = 17.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                itemsIndexed(lessons) { idx, lesson ->
                    val done = lesson.id in completedLessons
                    val active = idx == lessonIdx
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active) ChessComPalette.AccentGreen.copy(alpha = 0.18f) else ChessComPalette.Card)
                            .border(
                                width = if (active) 1.dp else 0.6.dp,
                                color = if (active) ChessComPalette.AccentGreen else ChessComPalette.Border,
                                shape = RoundedCornerShape(12.dp),
                            )
                            .clickable {
                                lessonIdx = idx
                                showLessonListSheet = false
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.School,
                            contentDescription = null,
                            tint = if (done) ChessComPalette.AccentGreen else Color(0xFF7CEEFF),
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(lesson.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(lesson.category, color = ChessComPalette.Muted, fontSize = 11.5.sp)
                        }
                    }
                }
            }
        }
    }

    // Compact "Why?" Coach Explanation Sheet (keeps Bot Chess board rock-steady)
    botExplainSheetMsg?.let { msg ->
        ModalBottomSheet(
            onDismissRequest = { botExplainSheetMsg = null },
            containerColor = ChessComPalette.Surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = msg.whatItMeansTitle ?: msg.headline,
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = msg.whatItMeansBody.orEmpty(),
                    color = Color(0xFFD5D4D0),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
            }
        }
    }

    // =========================================================================
    // FRIENDLY "WHAT DOES THAT MEAN?" CHESS GLOSSARY SHEET
    // =========================================================================
    if (showGlossarySheet) {
        val terms = remember {
            listOf(
                "Piece Values (Material)" to "Pawn = 1, Knight = 3, Bishop = 3, Rook = 5, Queen = 9. The King is priceless! Trading a 3-point Knight for a 5-point Rook is winning the 'exchange'.",
                "Check (+) & The ABC Rule" to "Check means a King is directly attacked. You MUST escape immediately using ABC: Avoid (move the King), Block the attacking line, or Capture the attacker.",
                "Checkmate (#)" to "The King is in check with ZERO legal ways to escape. Checkmate wins the game instantly — even if you're behind in pieces!",
                "Stalemate (Draw)" to "The player whose turn it is has NO legal moves left, yet their King is NOT in check. That ends the game in a Draw (tie)!",
                "Castling (O-O / O-O-O)" to "Slide your King 2 squares toward a Rook and the Rook jumps over! It tucks your King behind pawns and activates your Rook in one move.",
                "Fork (Double Attack)" to "One piece attacks TWO enemy pieces at the same time. Knights are famous for Royal Forks (attacking the King and Queen together).",
                "Pin" to "An attacked piece can't move without exposing a more valuable piece (or the King) standing directly behind it.",
                "En Passant" to "If an enemy pawn advances 2 squares past your pawn on the 5th rank, you can capture it diagonally on the very next move as if it only moved 1 square.",
                "Reading Chess Notation" to "K=King, Q=Queen, R=Rook, B=Bishop, N=Knight, no letter=Pawn. 'x' means capture, '+' means Check, '#' means Checkmate. Example: Nxf7+ means Knight captures on f7 with Check!",
            )
        }
        ModalBottomSheet(
            onDismissRequest = { showGlossarySheet = false },
            containerColor = ChessComPalette.Surface,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Text(
                        text = "What Does That Mean? — Chess Guide",
                        color = Color.White,
                        fontSize = 17.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                items(terms) { (title, body) ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ChessComPalette.Card)
                            .border(0.6.dp, ChessComPalette.Border, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(title, color = ChessComPalette.AccentGreen, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        Text(body, color = Color(0xFFE5E5E0), fontSize = 12.sp, lineHeight = 17.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallChessTopIconBtn(
    icon: ImageVector,
    contentDesc: String,
    tint: Color = Color(0xFFD5D4D0),
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(ChessComPalette.Surface)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDesc, tint = tint, modifier = Modifier.size(17.dp))
    }
}

@Composable
private fun ChessBottomToolBtn(
    icon: ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean = true,
    highlight: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val bg = if (highlight) ChessComPalette.AccentGreen else Color.Transparent
    val fgTint = if (highlight) Color.White else if (enabled) tint else ChessComPalette.Muted.copy(alpha = 0.40f)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(icon, contentDescription = label, tint = fgTint, modifier = Modifier.size(18.dp))
        Text(
            text = label,
            color = if (highlight) Color.White else if (enabled) Color(0xFFE5E5E0) else ChessComPalette.Muted.copy(alpha = 0.40f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun ChessComPrimaryButton(
    label: String,
    bg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    }
}
