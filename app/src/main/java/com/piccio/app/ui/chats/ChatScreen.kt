package com.piccio.app.ui.chats

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Patterns
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import com.piccio.app.core.config.AppConfig
import com.piccio.app.core.di.AppContainer
import com.piccio.app.data.model.CallOutcome
import com.piccio.app.data.model.CallType
import com.piccio.app.data.model.ChatMessage
import com.piccio.app.data.model.GroupMember
import com.piccio.app.data.model.MessageKind
import com.piccio.app.data.model.MessageStatus
import com.piccio.app.data.model.PiccioJson
import com.piccio.app.data.model.ReplyReference
import com.piccio.app.data.repository.ChatRestriction
import com.piccio.app.ui.games.ActiveGameKind
import com.piccio.app.ui.games.ActivitiesLauncherSheet
import com.piccio.app.ui.games.ChessGameDialog
import com.piccio.app.ui.games.LudoGameDialog
import com.piccio.app.ui.games.PokerGameDialog
import com.piccio.app.ui.music.ChatJamBanner
import com.piccio.app.ui.music.MusicJamSheet
import com.piccio.app.ui.theme.PiccioColors
import com.piccio.app.ui.theme.glassSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Calendar
import java.util.Date
import java.util.Locale

private object ChatUiPalette {
    val HeaderBg = Color(0xFF0E1116)
    val HeaderDivider = Color(0xFF1A1E26)
    val IosBlue = Color(0xFF0A84FF)
    val LinkBlue = Color(0xFF7CC0FF)
    val WallpaperBg = Color(0xFF080A0D)
    val WallpaperDoodle = Color(0xFF12161E)
    val DatePillBg = Color(0xFF151820)
    val DatePillText = Color(0xFFA6AEBC)
    val E2eePillBg = Color(0xFF131720)
    val E2eeLockTint = Color(0xFF7BA6C9)
    val IncomingBubble = Color(0xFF1B1E25)
    val OutgoingBubble = Color(0xFF153844) // calm deep midnight-teal (easy on OLED eyes, crisp contrast)
    val SendButtonBg = Color(0xFF1E4F5E)
    val PrimaryText = Color(0xFFECEFF4)
    val SecondaryText = Color(0xFF8C94A3)
    val TimeText = Color(0xFF858D9B)
    val OutgoingTimeText = Color(0x94DCE8EE)
    val ReadBlueTick = Color(0xFF5EEAD4) // calm luminous sea-teal on deep #153844 outgoing bubble
    val HeaderActionIcon = Color(0xFFD6DBE4)
    val ComposerBg = Color(0xFF0E1116)
    val InputFill = Color(0xFF171A21)
    val InputBorder = Color(0xFF252A34)
    val SheetBg = Color(0xFF14171E)
    val Danger = Color(0xFFFF453A)
    val AvatarTint = Color(0xFF1F232B)
}

private enum class VoiceRecMode {
    IDLE,
    HOLD_RECORDING,
    LOCKED_REC,
    PREVIEW,
}

private sealed interface ChatListItem {
    val key: String

    data class DateHeader(val label: String, override val key: String) : ChatListItem
    data class MsgItem(
        val message: ChatMessage,
        val showTail: Boolean,
        override val key: String = message.id,
    ) : ChatListItem
}

/**
 * Classic WhatsApp bubble shape with a subtle speech tail on the bottom corner.
 */
private class WhatsAppBubbleShape(
    private val isOutgoing: Boolean,
    private val showTail: Boolean,
    private val cornerRadiusDp: Dp = 12.dp,
    private val tailWidthDp: Dp = 7.dp,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val r = with(density) { cornerRadiusDp.toPx() }
        val tw = if (showTail) with(density) { tailWidthDp.toPx() } else 0f
        val left = if (!isOutgoing) tw else 0f
        val right = if (isOutgoing) size.width - tw else size.width
        val bottom = size.height

        val path = Path().apply {
            if (isOutgoing) {
                moveTo(left + r, 0f)
                lineTo(right - r, 0f)
                arcTo(Rect(right - 2 * r, 0f, right, 2 * r), -90f, 90f, false)
                if (showTail) {
                    lineTo(right, bottom - r * 0.85f)
                    quadraticTo(right, bottom - 2f, size.width, bottom)
                    quadraticTo(right - 2f, bottom, right - r * 0.55f, bottom)
                } else {
                    lineTo(right, bottom - r)
                    arcTo(Rect(right - 2 * r, bottom - 2 * r, right, bottom), 0f, 90f, false)
                }
                lineTo(left + r, bottom)
                arcTo(Rect(left, bottom - 2 * r, left + 2 * r, bottom), 90f, 90f, false)
                lineTo(left, r)
                arcTo(Rect(left, 0f, left + 2 * r, 2 * r), 180f, 90f, false)
                close()
            } else {
                moveTo(left + r, 0f)
                lineTo(right - r, 0f)
                arcTo(Rect(right - 2 * r, 0f, right, 2 * r), -90f, 90f, false)
                lineTo(right, bottom - r)
                arcTo(Rect(right - 2 * r, bottom - 2 * r, right, bottom), 0f, 90f, false)
                if (showTail) {
                    lineTo(left + r * 0.55f, bottom)
                    quadraticTo(left + 2f, bottom, 0f, bottom)
                    quadraticTo(left, bottom - 2f, left, bottom - r * 0.85f)
                } else {
                    lineTo(left + r, bottom)
                    arcTo(Rect(left, bottom - 2 * r, left + 2 * r, bottom), 90f, 90f, false)
                }
                lineTo(left, r)
                arcTo(Rect(left, 0f, left + 2 * r, 2 * r), 180f, 90f, false)
                close()
            }
        }
        return Outline.Generic(path)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    container: AppContainer,
    conversationId: String,
    isGroup: Boolean,
    peerUserId: String?,
    groupId: String?,
    title: String,
    onBack: () -> Unit,
    onOpenGroupInfo: (String) -> Unit,
    onOpenSafetyNumber: (String) -> Unit,
    onRequestCall: (CallType) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    // Load ALL messages from SQLCipher on one stable Flow (zero artificial 50/200 cap, zero list reset flicker)
    val messages by remember(conversationId) {
        container.db.observeMessages(conversationId, limit = 0)
    }.collectAsState(initial = emptyList())
    val pinnedMessage by container.db.observePinnedMessage(conversationId).collectAsState(initial = null)
    val conversations by container.db.observeConversations().collectAsState(initial = emptyList())
    val presenceMap by container.chatEngine.presenceMap.collectAsState()
    val typingMap by container.chatEngine.typingMap.collectAsState()
    val restrictionsMap by container.chatEngine.chatRestrictions.collectAsState()
    val blockedIds by container.socialRepo.blockedIds.collectAsState()
    val friendIds by container.socialRepo.friendIds.collectAsState()
    val incomingRequests by container.socialRepo.incomingRequests.collectAsState()
    val outgoingRequests by container.socialRepo.outgoingRequests.collectAsState()
    val changedIdentityUserIds by container.chatEngine.identityChangedUserIds.collectAsState()
    val peerIdentityChanged = !isGroup && peerUserId != null && peerUserId in changedIdentityUserIds
    var showIdentityChangeDialog by remember { mutableStateOf(false) }

    val isPeerBlocked = !isGroup && peerUserId != null && peerUserId in blockedIds
    val activeRestriction = restrictionsMap[conversationId]
    val isFriend = peerUserId != null && peerUserId in friendIds
    val incomingFriendReq = remember(incomingRequests, peerUserId) {
        if (peerUserId == null) null else incomingRequests.firstOrNull { it.userId == peerUserId }
    }
    val hasOutgoingFriendReq = remember(outgoingRequests, peerUserId) {
        peerUserId != null && outgoingRequests.any { it.userId == peerUserId }
    }
    var groupMembers by remember(groupId) { mutableStateOf<List<GroupMember>>(emptyList()) }
    var groupEditInfoPolicy by remember(groupId) { mutableStateOf("admins") }
    var memberAvatars by remember(groupId) { mutableStateOf<Map<String, String?>>(emptyMap()) }
    var socialActionBusy by remember { mutableStateOf(false) }

    // Clear friends-only restriction automatically as soon as they become friends
    LaunchedEffect(isFriend, activeRestriction) {
        if (isFriend && activeRestriction == ChatRestriction.FRIENDS_ONLY) {
            container.chatEngine.clearRestriction(conversationId)
        }
    }

    // Build sender lookup map (displayName, avatarUrl) for group chat bubbles
    val senderProfiles = remember(groupMembers, memberAvatars) {
        val map = HashMap<String, Pair<String, String?>>()
        groupMembers.forEach { m ->
            val avatar = m.avatarUrl?.takeIf { it.isNotBlank() } ?: memberAvatars[m.userId]
            map[m.userId] = m.bestName to avatar
        }
        map
    }

    val otherUnreadCount = remember(conversations, conversationId) {
        conversations.sumOf { if (it.conversationId != conversationId) it.unreadCount else 0 }
    }
    val liveConv = remember(conversations, conversationId) {
        conversations.firstOrNull { it.conversationId == conversationId }
    }
    val currentAvatarUrl = liveConv?.avatarUrl
    val liveTitle = liveConv?.title?.takeIf { it.isNotBlank() } ?: title

    // Keep crisp white status bar icons on our dark #161717 chat header
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = false
        onDispose { }
    }

    var inputText by remember { mutableStateOf("") }
    var isTypingSent by remember { mutableStateOf(false) }
    var typingJob by remember { mutableStateOf<Job?>(null) }
    var sendingMedia by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var emojiOpenedAtMs by remember { mutableLongStateOf(0L) }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var replyingToMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var forwardingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedActionMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var pendingDeleteMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var messageInfoTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var reactionsDetailTarget by remember { mutableStateOf<Pair<String, String?>?>(null) }
    var quickReactTarget by remember(conversationId) { mutableStateOf<Pair<ChatMessage, Int>?>(null) }
    var fullEmojiReactTarget by remember(conversationId) { mutableStateOf<ChatMessage?>(null) }
    var highlightedMessageId by remember(conversationId) { mutableStateOf<String?>(null) }
    var highlightPulseSeq by remember(conversationId) { mutableIntStateOf(0) }
    var highlightJob by remember(conversationId) { mutableStateOf<Job?>(null) }
    var peerUsername by remember(peerUserId) { mutableStateOf<String?>(null) }
    var previewPhoto by remember { mutableStateOf<Pair<File, ChatMessage>?>(null) }
    val currentUserId = container.vault.currentUser?.id
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val inputFocusRequester = remember { FocusRequester() }
    val inputInteractionSource = remember { MutableInteractionSource() }
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current

    fun dismissKeyboard() {
        showEmojiPicker = false
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        runCatching {
            val imm = context.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
            imm?.hideSoftInputFromWindow(view.windowToken, 0)
        }
    }

    // Close emoji keyboard cleanly whenever user taps the text field or system IME opens
    LaunchedEffect(inputInteractionSource) {
        inputInteractionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Press || interaction is PressInteraction.Release) {
                if (showEmojiPicker) {
                    showEmojiPicker = false
                    keyboardController?.show()
                }
            }
        }
    }

    BackHandler(enabled = showEmojiPicker) {
        showEmojiPicker = false
    }

    // Camera capture temp URI
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    // Voice note recorder & preview state (WhatsApp hold / slide-to-cancel / slide-to-lock / preview / send)
    var voiceMode by remember { mutableStateOf(VoiceRecMode.IDLE) }
    var recordElapsedMs by remember { mutableLongStateOf(0L) }
    var recordStartedAtMs by remember { mutableLongStateOf(0L) }
    var recorderRef by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordFileRef by remember { mutableStateOf<File?>(null) }
    val recordedAmplitudes = remember { mutableStateListOf<Float>() }
    var holdDragX by remember { mutableFloatStateOf(0f) }
    var holdDragY by remember { mutableFloatStateOf(0f) }
    var liveMicLevel by remember { mutableFloatStateOf(0f) }

    // Voice note preview player (for listening before sending)
    var isPreviewPlaying by remember { mutableStateOf(false) }
    var previewProgress by remember { mutableFloatStateOf(0f) }
    var previewElapsedSec by remember { mutableIntStateOf(0) }
    var previewPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }

    // Global app-wide voice player state (keeps playing when leaving chat & supports scrubbing anywhere)
    val voiceState by container.voicePlayer.state.collectAsState()
    val jamState by container.jamEngine.state.collectAsState()
    val pokerTables by container.gameEngine.pokerTables.collectAsState()
    val chessGames by container.gameEngine.chessGames.collectAsState()
    val ludoGames by container.gameEngine.ludoGames.collectAsState()

    var showActivitiesSheet by remember { mutableStateOf(false) }
    var showMusicJamSheet by remember { mutableStateOf(false) }
    var activeGameDialog by remember { mutableStateOf<ActiveGameKind?>(null) }
    var pendingGameVoiceAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    // Drop keyboard whenever any game, music jam, or activities sheet opens
    LaunchedEffect(activeGameDialog, showActivitiesSheet, showMusicJamSheet) {
        if (activeGameDialog != null || showActivitiesSheet || showMusicJamSheet) {
            dismissKeyboard()
        }
    }

    val gameVoiceMicLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) pendingGameVoiceAction?.invoke()
        else onShowMessage("Microphone permission is required for drop-in voice chat")
        pendingGameVoiceAction = null
    }

    fun ensureGameMicPermission(onGranted: () -> Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            onGranted()
        } else {
            pendingGameVoiceAction = onGranted
            gameVoiceMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val density = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    var prevImeBottomPx by remember { mutableIntStateOf(0) }
    LaunchedEffect(imeBottomPx) {
        if (imeBottomPx > prevImeBottomPx &&
            imeBottomPx > 0 &&
            showEmojiPicker &&
            System.currentTimeMillis() - emojiOpenedAtMs > 250L
        ) {
            showEmojiPicker = false
        }
        prevImeBottomPx = imeBottomPx
    }
    val cancelThresholdPx = remember(density) { with(density) { 96.dp.toPx() } }
    val lockThresholdPx = remember(density) { with(density) { 54.dp.toPx() } }

    LaunchedEffect(isPreviewPlaying) {
        if (!isPreviewPlaying) return@LaunchedEffect
        while (isPreviewPlaying) {
            val mp = previewPlayerRef
            if (mp != null) {
                runCatching {
                    val dur = mp.duration.coerceAtLeast(1)
                    val pos = mp.currentPosition.coerceIn(0, dur)
                    previewProgress = pos.toFloat() / dur.toFloat()
                    previewElapsedSec = pos / 1000
                }
            }
            delay(65L)
        }
    }

    suspend fun refreshGroupState(gId: String) {
        val result = runCatching { container.groupRepo.fetchGroupDetail(gId) }
        val detail = result.getOrElse { err ->
            val apiErr = err as? com.piccio.app.core.network.PiccioApiException
            if (apiErr?.statusCode == 403 ||
                apiErr?.code == "forbidden" ||
                apiErr?.code == "not_group_member"
            ) {
                container.chatEngine.setRestriction(conversationId, ChatRestriction.NOT_GROUP_MEMBER)
            }
            return
        }
        groupMembers = detail.members
        groupEditInfoPolicy = detail.group.editInfoPolicy
        memberAvatars = detail.members.associate { m ->
            m.userId to (m.avatarUrl?.takeIf { it.isNotBlank() }
                ?: runCatching { container.db.getContact(m.userId)?.avatarUrl }.getOrNull())
        }
        val myId = container.vault.currentUser?.id
        val isStillMember = myId.isNullOrBlank() || detail.members.any { it.userId == myId }
        if (!isStillMember) {
            container.chatEngine.setRestriction(conversationId, ChatRestriction.NOT_GROUP_MEMBER)
            return
        } else if (container.chatEngine.chatRestrictions.value[conversationId] == ChatRestriction.NOT_GROUP_MEMBER) {
            container.chatEngine.clearRestriction(conversationId)
        }
        val amAdmin = detail.members.any { it.userId == myId && it.isAdmin }
        if (detail.group.sendMessagePolicy.equals("admins", ignoreCase = true) && !amAdmin) {
            container.chatEngine.setRestriction(conversationId, ChatRestriction.GROUP_ADMINS_ONLY)
        } else if (container.chatEngine.chatRestrictions.value[conversationId] == ChatRestriction.GROUP_ADMINS_ONLY) {
            container.chatEngine.clearRestriction(conversationId)
        }
    }

    LaunchedEffect(conversationId) {
        container.chatEngine.activeConversationId = conversationId
        container.chatEngine.markConversationRead(conversationId)
        container.notifications.cancelMessageNotification(conversationId)
        container.jamEngine.requestSync(peerUserId, groupId)
        if (isGroup && groupId != null) container.gameEngine.pokerSync(groupId)
        container.gameEngine.chessSync(peerUserId, groupId)
        container.gameEngine.ludoSync(peerUserId, groupId)
        if (!isGroup && peerUserId != null) {
            container.chatEngine.fetchAndSubscribePresence(peerUserId)
            launch {
                runCatching { container.authRepo.refreshContactProfile(peerUserId, force = true) }
                peerUsername = runCatching { container.db.getContact(peerUserId)?.username }.getOrNull()
            }
            // Instant pre-chat eligibility check so keyboard is locked BEFORE user types
            launch {
                val rel = runCatching { container.socialRepo.fetchRelationship(peerUserId) }.getOrNull()
                if (rel != null) {
                    when {
                        rel.isBlockedByThem || rel.reason == "blocked_by_user" ->
                            container.chatEngine.setRestriction(conversationId, ChatRestriction.BLOCKED_BY_PEER)
                        rel.reason == "user_logged_out" || !rel.peerHasActiveDevice ->
                            container.chatEngine.setRestriction(conversationId, ChatRestriction.USER_LOGGED_OUT)
                        rel.reason == "friends_only" ->
                            container.chatEngine.setRestriction(conversationId, ChatRestriction.FRIENDS_ONLY)
                        rel.canMessage ->
                            container.chatEngine.clearRestriction(conversationId)
                    }
                }
            }
        } else if (isGroup && groupId != null) {
            val cached = runCatching { container.db.getGroupMembers(groupId) }.getOrDefault(emptyList())
            groupMembers = cached
            memberAvatars = cached.associate { m ->
                m.userId to (m.avatarUrl?.takeIf { it.isNotBlank() }
                    ?: runCatching { container.db.getContact(m.userId)?.avatarUrl }.getOrNull())
            }
            refreshGroupState(groupId)
        }
    }

    // Live refresh when any admin edits group name, avatar, permissions, or member roles
    LaunchedEffect(groupId) {
        if (!isGroup || groupId == null) return@LaunchedEffect
        container.groupRepo.groupUpdated.collect { updatedId ->
            if (updatedId == groupId) {
                refreshGroupState(groupId)
            }
        }
    }

    LaunchedEffect(voiceMode) {
        if (voiceMode == VoiceRecMode.HOLD_RECORDING || voiceMode == VoiceRecMode.LOCKED_REC) {
            while (voiceMode == VoiceRecMode.HOLD_RECORDING || voiceMode == VoiceRecMode.LOCKED_REC) {
                recordElapsedMs = (System.currentTimeMillis() - recordStartedAtMs).coerceAtLeast(0L)
                val amp = runCatching { recorderRef?.maxAmplitude ?: 0 }.getOrDefault(0)
                // Smooth perceptual curve for microphone loudness (0..32767 -> 0.14f..1.0f)
                val norm = ((kotlin.math.sqrt(amp.coerceIn(0, 32767) / 32767.0)).toFloat() * 1.15f)
                    .coerceIn(0.14f, 1.0f)
                liveMicLevel = norm
                recordedAmplitudes.add(norm)
                if (recordedAmplitudes.size > 400) {
                    // Compact older samples cleanly if recording runs long
                    val compacted = buildList(200) {
                        for (i in 0 until recordedAmplitudes.size step 2) {
                            add(recordedAmplitudes[i])
                        }
                    }
                    recordedAmplitudes.clear()
                    recordedAmplitudes.addAll(compacted)
                }
                delay(65L)
            }
        } else {
            liveMicLevel = 0f
        }
    }

    DisposableEffect(conversationId) {
        onDispose {
            if (container.chatEngine.activeConversationId == conversationId) {
                container.chatEngine.activeConversationId = null
            }
            if (isTypingSent) {
                container.chatEngine.sendTyping(peerUserId, groupId, false)
            }
            runCatching { recorderRef?.stop() }
            runCatching { recorderRef?.release() }
            runCatching { previewPlayerRef?.release() }
            if (voiceMode != VoiceRecMode.IDLE) {
                runCatching { recordFileRef?.delete() }
            }
        }
    }

    fun readUriFile(uri: Uri): Pair<ByteArray, String>? {
        val resolver = context.contentResolver
        var fileName = "attachment"
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) fileName = c.getString(0) ?: fileName
        }
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        return bytes to fileName
    }

    fun uploadAndSendMedia(uri: Uri, kind: MessageKind, fallbackMime: String) {
        scope.launch {
            sendingMedia = true
            runCatching {
                val (bytes, name) = withContext(Dispatchers.IO) { readUriFile(uri) }
                    ?: error("Could not read selected file")
                val mime = context.contentResolver.getType(uri) ?: fallbackMime
                container.chatEngine.sendMediaMessage(
                    recipientUserId = peerUserId,
                    groupId = groupId,
                    rawBytes = bytes,
                    kind = kind,
                    mimeType = mime,
                    fileName = name,
                )
            }.onFailure { onShowMessage("Media upload failed: ${it.message}") }
            sendingMedia = false
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) uploadAndSendMedia(uri, MessageKind.IMAGE, "image/jpeg")
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) uploadAndSendMedia(uri, MessageKind.FILE, "application/octet-stream")
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val captured = pendingCameraFile
        pendingCameraFile = null
        if (ok && captured != null && captured.exists()) {
            scope.launch {
                sendingMedia = true
                runCatching {
                    val bytes = withContext(Dispatchers.IO) { captured.readBytes() }
                    container.chatEngine.sendMediaMessage(
                        recipientUserId = peerUserId,
                        groupId = groupId,
                        rawBytes = bytes,
                        kind = MessageKind.IMAGE,
                        mimeType = "image/jpeg",
                        fileName = captured.name,
                    )
                }.onFailure { onShowMessage("Photo send failed: ${it.message}") }
                runCatching { captured.delete() }
                sendingMedia = false
            }
        } else {
            runCatching { captured?.delete() }
        }
    }

    fun launchCameraCapture() {
        runCatching {
            val file = File(context.cacheDir, "photo_${System.currentTimeMillis()}.jpg")
            pendingCameraFile = file
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            cameraLauncher.launch(uri)
        }.onFailure {
            imagePicker.launch("image/*")
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) launchCameraCapture() else imagePicker.launch("image/*")
    }

    fun stopPreviewPlayback() {
        runCatching {
            previewPlayerRef?.stop()
            previewPlayerRef?.release()
        }
        previewPlayerRef = null
        isPreviewPlaying = false
        previewProgress = 0f
        previewElapsedSec = 0
    }

    fun startVoiceRecording(mode: VoiceRecMode): Boolean {
        showEmojiPicker = false
        // Stop any active global or preview audio playback so mic records cleanly
        container.voicePlayer.stop()
        stopPreviewPlayback()
        runCatching { recorderRef?.release() }
        recorderRef = null
        runCatching { recordFileRef?.delete() }
        recordFileRef = null

        return runCatching {
            val outFile = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setAudioEncodingBitRate(64_000)
            rec.setAudioSamplingRate(44_100)
            rec.setOutputFile(outFile.absolutePath)
            rec.prepare()
            rec.start()
            recorderRef = rec
            recordFileRef = outFile
            recordStartedAtMs = System.currentTimeMillis()
            recordElapsedMs = 0L
            recordedAmplitudes.clear()
            holdDragX = 0f
            holdDragY = 0f
            voiceMode = mode
            true
        }.onFailure {
            onShowMessage("Mic error: ${it.message}")
            voiceMode = VoiceRecMode.IDLE
        }.getOrDefault(false)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startVoiceRecording(VoiceRecMode.LOCKED_REC)
        } else {
            onShowMessage("Microphone permission is required for voice messages")
        }
    }

    fun cancelVoiceRecording() {
        stopPreviewPlayback()
        runCatching { recorderRef?.stop() }
        runCatching { recorderRef?.release() }
        recorderRef = null
        runCatching { recordFileRef?.delete() }
        recordFileRef = null
        recordedAmplitudes.clear()
        recordElapsedMs = 0L
        holdDragX = 0f
        holdDragY = 0f
        voiceMode = VoiceRecMode.IDLE
    }

    fun pauseToPreviewVoiceRecording() {
        if (voiceMode != VoiceRecMode.LOCKED_REC && voiceMode != VoiceRecMode.HOLD_RECORDING) return
        val elapsedMs = (System.currentTimeMillis() - recordStartedAtMs).coerceAtLeast(recordElapsedMs)
        var stopOk = true
        runCatching { recorderRef?.stop() }.onFailure { stopOk = false }
        runCatching { recorderRef?.release() }
        recorderRef = null
        recordElapsedMs = elapsedMs

        val file = recordFileRef
        if (stopOk && elapsedMs >= 350L && file != null && file.exists() && file.length() > 0L) {
            previewProgress = 0f
            previewElapsedSec = 0
            voiceMode = VoiceRecMode.PREVIEW
        } else {
            runCatching { file?.delete() }
            recordFileRef = null
            recordedAmplitudes.clear()
            voiceMode = VoiceRecMode.IDLE
            onShowMessage("Recording too short")
        }
    }

    fun togglePreviewPlayback() {
        val file = recordFileRef ?: return
        if (!file.exists()) return
        val existing = previewPlayerRef
        if (existing != null) {
            runCatching {
                if (existing.isPlaying) {
                    existing.pause()
                    isPreviewPlaying = false
                } else {
                    existing.start()
                    isPreviewPlaying = true
                }
            }
            return
        }
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    isPreviewPlaying = false
                    previewProgress = 0f
                    previewElapsedSec = 0
                    runCatching { it.seekTo(0) }
                }
                prepare()
                start()
            }
            previewPlayerRef = mp
            isPreviewPlaying = true
        }.onFailure {
            onShowMessage("Preview failed: ${it.message}")
        }
    }

    fun seekPreviewTo(fraction: Float) {
        val mp = previewPlayerRef
        val clamped = fraction.coerceIn(0f, 1f)
        previewProgress = clamped
        if (mp != null) {
            runCatching {
                val targetMs = (mp.duration * clamped).toInt()
                mp.seekTo(targetMs)
                previewElapsedSec = targetMs / 1000
            }
        } else {
            previewElapsedSec = ((recordElapsedMs * clamped) / 1000f).toInt()
        }
    }

    fun sendVoiceRecording() {
        stopPreviewPlayback()
        var stopSucceeded = true
        val elapsedMs = if (voiceMode == VoiceRecMode.PREVIEW) {
            recordElapsedMs
        } else {
            (System.currentTimeMillis() - recordStartedAtMs).coerceAtLeast(recordElapsedMs)
        }
        if (recorderRef != null) {
            runCatching { recorderRef?.stop() }.onFailure { stopSucceeded = false }
            runCatching { recorderRef?.release() }
            recorderRef = null
        }

        val file = recordFileRef
        recordFileRef = null
        recordedAmplitudes.clear()
        holdDragX = 0f
        holdDragY = 0f
        voiceMode = VoiceRecMode.IDLE

        if (stopSucceeded && elapsedMs >= 450L && file != null && file.exists() && file.length() > 0L) {
            scope.launch {
                sendingMedia = true
                runCatching {
                    val bytes = withContext(Dispatchers.IO) { file.readBytes() }
                    container.chatEngine.sendMediaMessage(
                        recipientUserId = peerUserId,
                        groupId = groupId,
                        rawBytes = bytes,
                        kind = MessageKind.AUDIO,
                        mimeType = "audio/mp4",
                        fileName = file.name,
                        durationMs = elapsedMs,
                    )
                }.onFailure { onShowMessage("Voice note failed: ${it.message}") }
                runCatching { file.delete() }
                sendingMedia = false
            }
        } else {
            if (elapsedMs < 450L) {
                onShowMessage("Hold or record at least 1 second for a voice note")
            }
            runCatching { file?.delete() }
        }
    }

    fun requestLockedRecording() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            startVoiceRecording(VoiceRecMode.LOCKED_REC)
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun togglePlayVoice(msg: ChatMessage) {
        val senderLabel = if (msg.isOutgoing) "You" else title
        container.voicePlayer.togglePlay(msg, senderLabel, onError = onShowMessage)
    }

    fun playVoiceFrom(msg: ChatMessage, fraction: Float) {
        val senderLabel = if (msg.isOutgoing) "You" else title
        container.voicePlayer.playFrom(msg, senderLabel, fraction, onError = onShowMessage)
    }

    fun openMedia(msg: ChatMessage) {
        val media = msg.media ?: return
        scope.launch {
            runCatching {
                val file = container.mediaRepo.downloadAndDecrypt(msg.id, media)
                if (msg.kind == MessageKind.IMAGE) {
                    previewPhoto = file to msg
                } else {
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file,
                    )
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, media.mimeType)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(intent)
                }
            }.onFailure { onShowMessage("Could not decrypt/open file: ${it.message}") }
        }
    }

    val presence = peerUserId?.let { presenceMap[it] }
    val typingUsers = typingMap[conversationId].orEmpty()
    val subtitle = when {
        typingUsers.isNotEmpty() -> if (isGroup) "someone is typing..." else "typing..."
        isGroup -> "tap here for group info"
        presence?.isOnline == true -> "online"
        presence?.lastSeenAt != null -> {
            val formatted = runCatching {
                val dt = Date(Instant.parse(presence.lastSeenAt).toEpochMilli())
                SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(dt)
            }.getOrDefault(presence.lastSeenAt)
            "last seen $formatted"
        }

        else -> "tap here for contact info"
    }

    // Build chronological items with floating "Today" / "Yesterday" / date pills, then reverse for reverseLayout
    val listItems = remember(messages) {
        if (messages.isEmpty()) return@remember emptyList<ChatListItem>()
        val chronological = ArrayList<ChatListItem>(messages.size + 4)
        var lastDayKey: String? = null
        val dayKeyFmt = DAY_KEY_FMT.get()!!

        for (i in messages.indices) {
            val msg = messages[i]
            val dayKey = dayKeyFmt.format(Date(msg.createdAtMs))
            if (dayKey != lastDayKey) {
                chronological.add(
                    ChatListItem.DateHeader(
                        label = formatDatePill(msg.createdAtMs),
                        key = "date_$dayKey",
                    ),
                )
                lastDayKey = dayKey
            }
            val next = messages.getOrNull(i + 1)
            val isLastInSenderCluster = next == null ||
                next.isOutgoing != msg.isOutgoing ||
                next.senderUserId != msg.senderUserId ||
                dayKeyFmt.format(Date(next.createdAtMs)) != dayKey
            chronological.add(
                ChatListItem.MsgItem(
                    message = msg,
                    showTail = isLastInSenderCluster,
                ),
            )
        }
        chronological.asReversed()
    }

    val listState = rememberLazyListState()
    val chatDensity = LocalDensity.current
    var initialScrollDone by remember(conversationId) { mutableStateOf(false) }
    BackHandler(enabled = quickReactTarget != null) {
        quickReactTarget = null
    }
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && quickReactTarget != null) {
            quickReactTarget = null
        }
    }
    val newestKey = listItems.firstOrNull()?.key
    val showScrollToBottom by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex >= 2 ||
                (listState.firstVisibleItemIndex == 1 && listState.firstVisibleItemScrollOffset > 220)
        }
    }
    var unreadBelowCount by remember(conversationId) { mutableIntStateOf(0) }
    var seenMessageCount by remember(conversationId) { mutableIntStateOf(0) }
    LaunchedEffect(showScrollToBottom) {
        if (!showScrollToBottom) unreadBelowCount = 0
    }
    LaunchedEffect(conversationId, newestKey, messages.size) {
        if (listItems.isEmpty()) return@LaunchedEffect
        val prevCount = seenMessageCount
        seenMessageCount = messages.size
        if (!initialScrollDone) {
            initialScrollDone = true
            listState.scrollToItem(0)
        } else if (listState.firstVisibleItemIndex <= 2) {
            listState.animateScrollToItem(0)
        } else if (prevCount > 0 && messages.size > prevCount) {
            val delta = messages.size - prevCount
            val lastIncoming = messages.lastOrNull()?.isOutgoing == false
            if (lastIncoming) {
                unreadBelowCount += delta
            }
        }
    }

    fun jumpAndHighlightMessage(
        refId: String,
        fallbackSenderId: String? = null,
        fallbackPreview: String? = null,
        beforeTimestampMs: Long? = null,
        excludeMsgId: String? = null,
    ) {
        var idx = listItems.indexOfFirst {
            it is ChatListItem.MsgItem &&
                it.message.id != excludeMsgId &&
                (it.message.id == refId || it.message.clientMsgId == refId)
        }
        if (idx < 0 && !fallbackSenderId.isNullOrBlank()) {
            val norm = fallbackPreview.orEmpty().trim()
            idx = listItems.indexOfFirst { item ->
                item is ChatListItem.MsgItem &&
                    item.message.id != excludeMsgId &&
                    item.message.senderUserId == fallbackSenderId &&
                    (beforeTimestampMs == null || item.message.createdAtMs <= beforeTimestampMs) &&
                    (norm.isEmpty() ||
                        item.message.previewText.trim().equals(norm, ignoreCase = true) ||
                        item.message.previewText.trim().startsWith(norm, ignoreCase = true) ||
                        norm.startsWith(item.message.previewText.trim(), ignoreCase = true))
            }
        }
        if (idx < 0) {
            onShowMessage("Original message not found")
            return
        }
        val targetMsgId = (listItems[idx] as ChatListItem.MsgItem).message.id
        highlightJob?.cancel()
        highlightJob = scope.launch {
            val layoutInfo = listState.layoutInfo
            val viewportH = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).coerceAtLeast(300)
            val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == idx }
            val fullyOnScreen = visibleItem != null &&
                visibleItem.offset >= 20 &&
                (visibleItem.offset + visibleItem.size) <= (viewportH - 20)
            if (!fullyOnScreen) {
                val centerOffset = -(viewportH / 3)
                runCatching { listState.animateScrollToItem(idx, scrollOffset = centerOffset) }
                    .onFailure { listState.animateScrollToItem(idx) }
            }
            highlightedMessageId = targetMsgId
            highlightPulseSeq += 1
            delay(1550L)
            if (highlightedMessageId == targetMsgId) {
                highlightedMessageId = null
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ChatUiPalette.WallpaperBg),
    ) {
        // 1. iOS WhatsApp Light Header Bar
        Surface(
            color = ChatUiPalette.HeaderBg,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(54.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Back chevron + unread count ("< 12")
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onBack)
                            .padding(start = 2.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Back",
                            tint = ChatUiPalette.HeaderActionIcon,
                            modifier = Modifier.size(30.dp),
                        )
                        if (otherUnreadCount > 0) {
                            Text(
                                text = if (otherUnreadCount > 99) "99+" else "$otherUnreadCount",
                                color = ChatUiPalette.HeaderActionIcon,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Normal,
                            )
                        }
                    }

                    // Contact avatar + Name + Subtitle
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                if (isGroup && groupId != null) onOpenGroupInfo(groupId)
                                else if (peerUserId != null) onOpenSafetyNumber(peerUserId)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(ChatUiPalette.AvatarTint),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!currentAvatarUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = currentAvatarUrl,
                                    contentDescription = title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else if (isGroup) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(groupAvatarBrush(groupId ?: liveTitle)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = groupInitials(liveTitle),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                    )
                                }
                            } else {
                                Text(
                                    text = title.firstOrNull()?.uppercase() ?: "?",
                                    color = Color.White.copy(alpha = 0.88f),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.5.sp,
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = liveTitle,
                                color = Color.White,
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = subtitle,
                                color = ChatUiPalette.SecondaryText,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Play & Music Jam Hub + Video & Voice call icons (refined minimal iOS soft white)
                    val isNotGroupMember = isGroup && activeRestriction == ChatRestriction.NOT_GROUP_MEMBER
                    val isPeerLoggedOut = !isGroup && activeRestriction == ChatRestriction.USER_LOGGED_OUT
                    val callsDisabled = isPeerBlocked ||
                        activeRestriction == ChatRestriction.BLOCKED_BY_PEER ||
                        isPeerLoggedOut ||
                        isNotGroupMember
                    IconButton(
                        onClick = {
                            dismissKeyboard()
                            if (isNotGroupMember) {
                                onShowMessage("You are no longer a member of this group")
                            } else if (isPeerLoggedOut) {
                                onShowMessage("This person is not on Piccio right now until they log back in")
                            } else {
                                showActivitiesSheet = true
                            }
                        },
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SportsEsports,
                            contentDescription = "Music & Games",
                            tint = if (isNotGroupMember || isPeerLoggedOut) ChatUiPalette.SecondaryText else ChatUiPalette.HeaderActionIcon,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    IconButton(onClick = {
                        dismissKeyboard()
                        when {
                            isNotGroupMember -> onShowMessage("You are no longer a member of this group")
                            isPeerLoggedOut -> onShowMessage("This person is not on Piccio right now until they log back in")
                            isPeerBlocked -> onShowMessage("Unblock $title to place a video call")
                            activeRestriction == ChatRestriction.BLOCKED_BY_PEER ->
                                onShowMessage("$title has blocked you. You can't call.")
                            else -> onRequestCall(CallType.VIDEO)
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Outlined.Videocam,
                            contentDescription = "Video Call",
                            tint = if (callsDisabled) ChatUiPalette.SecondaryText else ChatUiPalette.HeaderActionIcon,
                            modifier = Modifier.size(25.dp),
                        )
                    }
                    IconButton(onClick = {
                        dismissKeyboard()
                        when {
                            isNotGroupMember -> onShowMessage("You are no longer a member of this group")
                            isPeerLoggedOut -> onShowMessage("This person is not on Piccio right now until they log back in")
                            isPeerBlocked -> onShowMessage("Unblock $title to place a voice call")
                            activeRestriction == ChatRestriction.BLOCKED_BY_PEER ->
                                onShowMessage("$title has blocked you. You can't call.")
                            else -> onRequestCall(CallType.AUDIO)
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Outlined.Call,
                            contentDescription = "Voice Call",
                            tint = if (callsDisabled) ChatUiPalette.SecondaryText else ChatUiPalette.HeaderActionIcon,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                HorizontalDivider(thickness = 0.6.dp, color = ChatUiPalette.HeaderDivider)
            }
        }

        if (sendingMedia) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = ChatUiPalette.IosBlue,
                trackColor = ChatUiPalette.HeaderBg,
            )
        }

        // Active Music Jam Banner for this chat
        if (jamState.active && jamState.conversationId == conversationId && jamState.track != null) {
            ChatJamBanner(
                jamState = jamState,
                onTogglePlay = {
                    val act = if (jamState.isPlaying) "pause" else "play"
                    container.jamEngine.sendControl(peerUserId, groupId, act, positionMs = jamState.positionMs)
                },
                onNext = {
                    container.jamEngine.sendControl(peerUserId, groupId, "next")
                },
                onStop = {
                    container.jamEngine.sendControl(peerUserId, groupId, "stop")
                    onShowMessage("Music jam stopped")
                },
                onOpenSheet = { showMusicJamSheet = true },
            )
        }

        // Safety Number Changed Warning Banner (when a peer's Signal identity key changed)
        if (peerIdentityChanged && peerUserId != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF332018))
                    .clickable { showIdentityChangeDialog = true }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = "Safety number changed",
                    tint = Color(0xFFFFB74D),
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "$liveTitle's safety number changed. Tap to verify.",
                    color = Color(0xFFFFE0B2),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "Verify",
                    color = Color(0xFFFFB74D),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        // Active Multiplayer Game Banner for this chat
        val livePoker = if (isGroup && groupId != null) pokerTables[groupId]?.takeIf { it.players.isNotEmpty() } else null
        val liveChess = chessGames[conversationId]?.takeIf { it.status == "waiting" || it.status == "active" }
        val liveLudo = ludoGames[conversationId]?.takeIf { it.phase == "waiting" || it.phase == "playing" }
        val activeBannerGame: Pair<ActiveGameKind, String>? = when {
            livePoker != null -> ActiveGameKind.POKER to "Texas Hold'em Poker (${livePoker.players.size} seated • Pot ${livePoker.pot})"
            liveChess != null -> ActiveGameKind.CHESS to "1v1 Chess (${liveChess.status})"
            liveLudo != null -> ActiveGameKind.LUDO to "Ludo (${liveLudo.players.size} players)"
            else -> null
        }
        activeBannerGame?.let { (kind, label) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF101920))
                    .clickable {
                        dismissKeyboard()
                        activeGameDialog = kind
                    }
                    .padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.SportsEsports, null, tint = Color(0xFF30D158), modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "Open",
                    color = ChatUiPalette.IosBlue,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
                IconButton(
                    onClick = {
                        when (kind) {
                            ActiveGameKind.POKER -> if (groupId != null) {
                                container.gameEngine.leaveOrClosePoker(groupId, currentUserId)
                            }
                            ActiveGameKind.CHESS -> container.gameEngine.closeChess(conversationId, peerUserId, groupId)
                            ActiveGameKind.LUDO -> container.gameEngine.closeLudo(conversationId, peerUserId, groupId)
                        }
                        onShowMessage("Closed ${kind.label}")
                    },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Leave / Close Game",
                        tint = ChatUiPalette.SecondaryText,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = ChatUiPalette.HeaderDivider)
        }

        val myIdForPin = container.vault.currentUser?.id
        val amGroupAdmin = isGroup && groupMembers.any { it.userId == myIdForPin && it.isAdmin }
        val canPinInChat = !isGroup || amGroupAdmin || groupEditInfoPolicy.equals("all", ignoreCase = true)

        // Pinned Message Banner (WhatsApp / Telegram style)
        pinnedMessage?.let { pin ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF131720))
                    .clickable {
                        jumpAndHighlightMessage(
                            refId = pin.messageId,
                            fallbackPreview = pin.preview,
                        )
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(30.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(ChatUiPalette.IosBlue),
                )
                Spacer(Modifier.width(10.dp))
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = "Pinned",
                    tint = ChatUiPalette.IosBlue,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pinned message",
                        color = ChatUiPalette.IosBlue,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = pin.preview,
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (canPinInChat) {
                    IconButton(
                        onClick = {
                            scope.launch {
                                val target = messages.firstOrNull {
                                    it.id == pin.messageId || it.clientMsgId == pin.messageId
                                }
                                if (target != null) {
                                    runCatching { container.chatEngine.pinMessage(target, pin = false) }
                                } else {
                                    container.db.clearPinnedMessage(conversationId)
                                }
                            }
                        },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Unpin",
                            tint = ChatUiPalette.SecondaryText,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = ChatUiPalette.HeaderDivider)
        }

        // 2. Doodle Wallpaper + Messages List
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            WhatsAppDoodleWallpaper(modifier = Modifier.fillMaxSize())

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                reverseLayout = true,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                items(
                    items = listItems,
                    key = { it.key },
                    contentType = { item ->
                        when (item) {
                            is ChatListItem.DateHeader -> 0
                            is ChatListItem.MsgItem -> when {
                                item.message.isDeleted -> 1
                                item.message.kind == MessageKind.CALL -> 2
                                item.message.kind == MessageKind.IMAGE -> 3
                                item.message.kind == MessageKind.AUDIO -> 4
                                item.message.isOutgoing -> 5
                                else -> 6
                            }
                        }
                    },
                ) { item ->
                    when (item) {
                        is ChatListItem.DateHeader -> DateSeparatorPill(item.label)
                        is ChatListItem.MsgItem -> {
                            val msg = item.message
                            if (msg.kind == MessageKind.CALL) {
                                LightCallEventBubble(
                                    msg = msg,
                                    showTail = item.showTail,
                                    onCallBack = { type -> onRequestCall(type) },
                                )
                            } else {
                                val isCurrentVoice = voiceState.messageId == msg.id
                                val senderInfo = if (isGroup && !msg.isOutgoing) senderProfiles[msg.senderUserId] else null
                                LightMessageBubble(
                                    msg = msg,
                                    currentUserId = currentUserId,
                                    isGroup = isGroup,
                                    senderName = senderInfo?.first,
                                    senderAvatarUrl = senderInfo?.second,
                                    showTail = item.showTail,
                                    isVoiceActive = isCurrentVoice,
                                    isPlaying = isCurrentVoice && voiceState.isPlaying,
                                    playProgress = if (isCurrentVoice) voiceState.progress else 0f,
                                    playElapsedSec = if (isCurrentVoice) voiceState.elapsedSec else 0,
                                    playbackSpeed = voiceState.speed,
                                    onCycleSpeed = { container.voicePlayer.cycleSpeed() },
                                    onRetry = {
                                        scope.launch {
                                            runCatching { container.chatEngine.retryMessage(msg) }
                                                .onFailure { onShowMessage("Retry failed: ${it.message}") }
                                        }
                                    },
                                    onToggleVoice = { togglePlayVoice(msg) },
                                    onSeekVoice = { frac -> playVoiceFrom(msg, frac) },
                                    onOpenMedia = { openMedia(msg) },
                                    onOpenUrl = { url ->
                                        runCatching {
                                            val normalized = if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
                                                url
                                            } else {
                                                "https://$url"
                                            }
                                            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            context.startActivity(viewIntent)
                                        }.onFailure {
                                            onShowMessage("Could not open link")
                                        }
                                    },
                                    onSwipeReply = {
                                        if (!msg.isDeleted &&
                                            activeRestriction != ChatRestriction.NOT_GROUP_MEMBER &&
                                            activeRestriction != ChatRestriction.USER_LOGGED_OUT
                                        ) {
                                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                            editingMessage = null
                                            replyingToMessage = msg
                                            showEmojiPicker = false
                                            runCatching { inputFocusRequester.requestFocus() }
                                            keyboardController?.show()
                                        }
                                    },
                                    onSwipeInfo = {
                                        if (msg.isOutgoing && !msg.isDeleted) {
                                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                            keyboardController?.hide()
                                            showEmojiPicker = false
                                            messageInfoTarget = msg
                                        }
                                    },
                                    onLongPress = {
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        keyboardController?.hide()
                                        showEmojiPicker = false
                                        quickReactTarget = null
                                        selectedActionMessage = msg
                                    },
                                    onDoubleTap = {
                                        if (!msg.isDeleted &&
                                            activeRestriction != ChatRestriction.NOT_GROUP_MEMBER &&
                                            activeRestriction != ChatRestriction.USER_LOGGED_OUT
                                        ) {
                                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                            val layoutInfo = listState.layoutInfo
                                            val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == msg.id }
                                            val pillH = with(chatDensity) { 48.dp.roundToPx() }
                                            val gap = with(chatDensity) { 6.dp.roundToPx() }
                                            val minY = with(chatDensity) { 10.dp.roundToPx() }
                                            val boxH = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset)
                                                .coerceAtLeast(pillH + minY * 2)
                                            val computedY = if (itemInfo != null) {
                                                val itemTopFromBoxTop =
                                                    layoutInfo.viewportEndOffset - (itemInfo.offset + itemInfo.size)
                                                (itemTopFromBoxTop - pillH - gap)
                                                    .coerceIn(minY, (boxH - pillH - minY).coerceAtLeast(minY))
                                            } else {
                                                minY
                                            }
                                            quickReactTarget = msg to computedY
                                        }
                                    },
                                    onOpenReactionsSheet = { tappedEmoji ->
                                        reactionsDetailTarget = msg.id to tappedEmoji
                                    },
                                    resolveReplySender = { senderId ->
                                        when {
                                            senderId == currentUserId -> "You"
                                            isGroup -> senderProfiles[senderId]?.first ?: "Member"
                                            else -> liveTitle
                                        }
                                    },
                                    isHighlighted = highlightedMessageId == msg.id,
                                    highlightPulseKey = if (highlightedMessageId == msg.id) highlightPulseSeq else 0,
                                    onTapReplyQuote = { refId ->
                                        jumpAndHighlightMessage(
                                            refId = refId,
                                            fallbackSenderId = msg.replyTo?.senderUserId,
                                            fallbackPreview = msg.replyTo?.preview,
                                            beforeTimestampMs = msg.createdAtMs,
                                            excludeMsgId = msg.id,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }

                if (listItems.isNotEmpty()) {
                    item(key = "e2ee_banner") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            modifier = Modifier
                                .shadow(0.5.dp, RoundedCornerShape(8.dp))
                                .clip(RoundedCornerShape(8.dp))
                                .background(ChatUiPalette.E2eePillBg)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = ChatUiPalette.E2eeLockTint,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                "Messages and calls are end-to-end encrypted.",
                                fontSize = 11.5.sp,
                                color = ChatUiPalette.SecondaryText,
                            )
                        }
                    }
                }
                }
            }

            // Double-tap floating emoji reaction snackbar pill (on top of tapped message)
            var cachedQuickReact by remember { mutableStateOf<Pair<ChatMessage, Int>?>(null) }
            if (quickReactTarget != null) {
                cachedQuickReact = quickReactTarget
            }
            if (quickReactTarget != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = { quickReactTarget = null },
                        ),
                )
            }
            val activeQuick = cachedQuickReact
            if (activeQuick != null) {
                val (targetMsg, anchorY) = activeQuick
                val liveTarget = messages.firstOrNull { it.id == targetMsg.id } ?: targetMsg
                androidx.compose.animation.AnimatedVisibility(
                    visible = quickReactTarget != null,
                    enter = fadeIn(tween(120)) + scaleIn(tween(140), initialScale = 0.86f),
                    exit = fadeOut(tween(90)) + scaleOut(tween(90), targetScale = 0.90f),
                    modifier = Modifier
                        .align(if (liveTarget.isOutgoing) Alignment.TopEnd else Alignment.TopStart)
                        .padding(horizontal = 12.dp)
                        .offset { IntOffset(0, anchorY) },
                ) {
                    val quickEmojis = remember { listOf("❤️", "😂", "😮", "😢", "🙏", "👍") }
                    Row(
                        modifier = Modifier
                            .shadow(10.dp, RoundedCornerShape(24.dp))
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xF5191D26))
                            .border(0.6.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(24.dp))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        quickEmojis.forEach { emoji ->
                            val reactedByMe = currentUserId != null &&
                                liveTarget.reactions[emoji]?.contains(currentUserId) == true
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (reactedByMe) Color(0xFF283142) else Color.Transparent)
                                    .clickable {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        quickReactTarget = null
                                        scope.launch {
                                            runCatching { container.chatEngine.toggleReaction(liveTarget, emoji) }
                                                .onFailure { onShowMessage("Reaction failed: ${it.message}") }
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(text = emoji, fontSize = 20.sp)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .padding(start = 2.dp)
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.09f))
                                .clickable {
                                    quickReactTarget = null
                                    fullEmojiReactTarget = liveTarget
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "More emojis",
                                tint = Color(0xFFD6DBE4),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // WhatsApp-style floating Back-to-Bottom button (bottom-right)
            androidx.compose.animation.AnimatedVisibility(
                visible = showScrollToBottom && voiceMode != VoiceRecMode.HOLD_RECORDING,
                enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.85f),
                exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.85f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 14.dp, bottom = 14.dp),
            ) {
                Box(contentAlignment = Alignment.TopCenter) {
                    Box(
                        modifier = Modifier
                            .padding(top = if (unreadBelowCount > 0) 8.dp else 0.dp)
                            .size(38.dp)
                            .shadow(4.dp, CircleShape)
                            .clip(CircleShape)
                            .background(Color(0xEB1A1E26))
                            .border(0.6.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                            .clickable {
                                unreadBelowCount = 0
                                scope.launch {
                                    if (listState.firstVisibleItemIndex > 25) {
                                        listState.scrollToItem(18)
                                    }
                                    listState.animateScrollToItem(0)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Scroll to bottom",
                            tint = Color(0xFFECEFF4),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    if (unreadBelowCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF1E4F5E))
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (unreadBelowCount > 99) "99+" else unreadBelowCount.toString(),
                                color = Color(0xFF5EEAD4),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            // WhatsApp floating slide-up Lock pill while holding the mic button
            if (voiceMode == VoiceRecMode.HOLD_RECORDING) {
                val lockProgress = (-holdDragY / lockThresholdPx).coerceIn(0f, 1f)
                FloatingVoiceLockPill(
                    lockProgress = lockProgress,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 8.dp, bottom = 12.dp),
                )
            }
        }

        // 3. Bottom Composer Bar (or Blocked Contact Banner when peer is blocked)
        Surface(
            color = ChatUiPalette.ComposerBg,
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    if (showEmojiPicker) WindowInsets.navigationBars
                    else WindowInsets.ime.union(WindowInsets.navigationBars),
                ),
        ) {
            Column {
                HorizontalDivider(thickness = 0.6.dp, color = ChatUiPalette.HeaderDivider)
                val activeEdit = editingMessage
                val activeReply = replyingToMessage
                if (activeEdit != null && voiceMode == VoiceRecMode.IDLE) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF141820))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(32.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(ChatUiPalette.IosBlue),
                        )
                        Spacer(Modifier.width(10.dp))
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = ChatUiPalette.IosBlue,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Editing message",
                                color = ChatUiPalette.IosBlue,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = activeEdit.text,
                                color = ChatUiPalette.SecondaryText,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = {
                                editingMessage = null
                                inputText = ""
                            },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cancel Edit",
                                tint = ChatUiPalette.SecondaryText,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = ChatUiPalette.HeaderDivider)
                } else if (activeReply != null && voiceMode == VoiceRecMode.IDLE) {
                    val replyAuthor = when {
                        activeReply.isOutgoing -> "You"
                        isGroup -> senderProfiles[activeReply.senderUserId]?.first ?: "Member"
                        else -> liveTitle
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF141820))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(2.5.dp)
                                .height(24.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color(0xFF7CEEFF)),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Replying to $replyAuthor",
                                color = Color(0xFF7CEEFF),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = activeReply.previewText.ifBlank { "Message" },
                                color = ChatUiPalette.SecondaryText,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { replyingToMessage = null },
                            modifier = Modifier.size(26.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cancel Reply",
                                tint = ChatUiPalette.SecondaryText,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = ChatUiPalette.HeaderDivider)
                }
                if (isPeerBlocked && peerUserId != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "You blocked $title. Unblock to message or call.",
                            color = ChatUiPalette.SecondaryText,
                            fontSize = 13.5.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(12.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(ChatUiPalette.IosBlue)
                                .clickable(enabled = !socialActionBusy) {
                                    scope.launch {
                                        socialActionBusy = true
                                        runCatching { container.socialRepo.unblockUser(peerUserId) }
                                            .onSuccess { onShowMessage("Unblocked $title") }
                                            .onFailure { onShowMessage("Unblock failed: ${it.message}") }
                                        socialActionBusy = false
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = "Unblock",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                } else if (activeRestriction == ChatRestriction.USER_LOGGED_OUT && !isGroup) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 15.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "This person is not on Piccio right now until they log back in",
                            color = ChatUiPalette.SecondaryText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            lineHeight = 18.sp,
                        )
                    }
                } else if (activeRestriction == ChatRestriction.BLOCKED_BY_PEER) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "This user has blocked you. You can't send messages.",
                            color = ChatUiPalette.Danger.copy(alpha = 0.92f),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                } else if (activeRestriction == ChatRestriction.FRIENDS_ONLY && !isGroup && peerUserId != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "$title only allows messages from friends. Add as friend first.",
                            color = ChatUiPalette.SecondaryText,
                            fontSize = 13.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(10.dp))
                        when {
                            incomingFriendReq != null -> Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(ChatUiPalette.IosBlue)
                                    .clickable(enabled = !socialActionBusy) {
                                        scope.launch {
                                            socialActionBusy = true
                                            runCatching {
                                                container.socialRepo.acceptFriendRequest(incomingFriendReq.requestId)
                                            }.onSuccess {
                                                container.chatEngine.clearRestriction(conversationId)
                                                onShowMessage("You are now friends with $title")
                                            }.onFailure { onShowMessage("Failed: ${it.message}") }
                                            socialActionBusy = false
                                        }
                                    }
                                    .padding(horizontal = 13.dp, vertical = 7.dp),
                            ) {
                                Text("Accept", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }

                            hasOutgoingFriendReq -> Text(
                                text = "Request Sent",
                                color = ChatUiPalette.IosBlue,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )

                            else -> Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(ChatUiPalette.IosBlue)
                                    .clickable(enabled = !socialActionBusy) {
                                        scope.launch {
                                            socialActionBusy = true
                                            runCatching { container.socialRepo.sendFriendRequest(peerUserId) }
                                                .onSuccess { onShowMessage("Friend request sent to $title") }
                                                .onFailure { onShowMessage("Request failed: ${it.message}") }
                                            socialActionBusy = false
                                        }
                                    }
                                    .padding(horizontal = 13.dp, vertical = 7.dp),
                            ) {
                                Text(
                                    text = if (socialActionBusy) "..." else "Add Friend",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                } else if (activeRestriction == ChatRestriction.NOT_GROUP_MEMBER && isGroup) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Block,
                            contentDescription = null,
                            tint = ChatUiPalette.SecondaryText,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "You are no longer a member of this group",
                            color = ChatUiPalette.SecondaryText,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                } else if (activeRestriction == ChatRestriction.GROUP_ADMINS_ONLY) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Only group admins can send messages in this group.",
                            color = ChatUiPalette.SecondaryText,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                } else when (voiceMode) {
                    VoiceRecMode.LOCKED_REC -> {
                        val recSeconds = (recordElapsedMs / 1000L).toInt()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            // Row 1: Pulsing red dot + live timer + real-time scrolling microphone waveform
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PulsingRedDot()
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = formatCompactDuration(recSeconds),
                                    color = ChatUiPalette.PrimaryText,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.widthIn(min = 38.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                LiveRecordingWaveform(
                                    amplitudes = recordedAmplitudes,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(30.dp),
                                )
                            }

                            // Row 2: WhatsApp 3-action dock — Delete | Pause & Preview | Send
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                IconButton(
                                    onClick = { cancelVoiceRecording() },
                                    modifier = Modifier.size(42.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete Voice Note",
                                        tint = ChatUiPalette.SecondaryText,
                                        modifier = Modifier.size(26.dp),
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(ChatUiPalette.Danger.copy(alpha = 0.14f))
                                        .border(1.5.dp, ChatUiPalette.Danger.copy(alpha = 0.85f), CircleShape)
                                        .clickable { pauseToPreviewVoiceRecording() },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Pause,
                                        contentDescription = "Pause and Preview",
                                        tint = ChatUiPalette.Danger,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(ChatUiPalette.SendButtonBg)
                                        .clickable { sendVoiceRecording() },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "Send Voice Note",
                                        tint = ChatUiPalette.PrimaryText,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }

                    VoiceRecMode.PREVIEW -> {
                        val totalSec = (recordElapsedMs / 1000L).toInt().coerceAtLeast(1)
                        val shownSec = if (isPreviewPlaying || previewProgress > 0.01f) previewElapsedSec else totalSec
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            // Row 1: WhatsApp Voice Preview Player Pill
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(Color(0xFF262629))
                                    .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.12f))
                                        .clickable { togglePreviewPlayback() },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (isPreviewPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isPreviewPlaying) "Pause Preview" else "Play Preview",
                                        tint = Color.White,
                                        modifier = Modifier.size(21.dp),
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                PreviewRecordingWaveform(
                                    amplitudes = recordedAmplitudes,
                                    progress = previewProgress,
                                    onSeek = ::seekPreviewTo,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(28.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = formatCompactDuration(shownSec),
                                    color = ChatUiPalette.DatePillText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }

                            // Row 2: Delete | Record Again | Send
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                IconButton(
                                    onClick = { cancelVoiceRecording() },
                                    modifier = Modifier.size(42.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete Voice Note",
                                        tint = ChatUiPalette.SecondaryText,
                                        modifier = Modifier.size(26.dp),
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(ChatUiPalette.Danger.copy(alpha = 0.14f))
                                        .border(1.2.dp, ChatUiPalette.Danger.copy(alpha = 0.65f), CircleShape)
                                        .clickable { startVoiceRecording(VoiceRecMode.LOCKED_REC) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Mic,
                                        contentDescription = "Record Again",
                                        tint = ChatUiPalette.Danger,
                                        modifier = Modifier.size(21.dp),
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(ChatUiPalette.SendButtonBg)
                                        .clickable { sendVoiceRecording() },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "Send Voice Note",
                                        tint = ChatUiPalette.PrimaryText,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }

                    VoiceRecMode.IDLE, VoiceRecMode.HOLD_RECORDING -> {
                        val isHolding = voiceMode == VoiceRecMode.HOLD_RECORDING
                        val hasText = inputText.isNotBlank() && !isHolding
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            if (isHolding) {
                                // WhatsApp hold-to-record bar: pulsing mic + timer + "< Slide to cancel"
                                val recSec = (recordElapsedMs / 1000L).toInt()
                                val cancelFade = (1f - (-holdDragX / cancelThresholdPx)).coerceIn(0.18f, 1f)
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                        .padding(start = 8.dp, end = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    PulsingRedDot()
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = formatCompactDuration(recSec),
                                        color = ChatUiPalette.PrimaryText,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Spacer(Modifier.weight(1f))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.graphicsLayer {
                                            translationX = holdDragX * 0.55f
                                            alpha = cancelFade
                                        },
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                            contentDescription = null,
                                            tint = ChatUiPalette.SecondaryText,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = "Slide to cancel",
                                            color = ChatUiPalette.SecondaryText,
                                            fontSize = 14.sp,
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                }
                            } else {
                                // Left '+' Attach button
                                IconButton(
                                    onClick = {
                                        showEmojiPicker = false
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        showAttachSheet = true
                                    },
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Attach",
                                        tint = ChatUiPalette.HeaderActionIcon,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }

                                // Dark pill text input (matching WhatsApp iOS Dark Mode)
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 36.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(ChatUiPalette.InputFill)
                                        .border(0.8.dp, ChatUiPalette.InputBorder, RoundedCornerShape(18.dp))
                                        .padding(start = 13.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    BasicTextField(
                                        value = inputText,
                                        onValueChange = { next ->
                                            inputText = next
                                            if (next.isNotBlank() && !isTypingSent) {
                                                isTypingSent = true
                                                container.chatEngine.sendTyping(peerUserId, groupId, true)
                                            }
                                            typingJob?.cancel()
                                            typingJob = scope.launch {
                                                delay(AppConfig.TYPING_STOP_DEBOUNCE_MS)
                                                if (isTypingSent) {
                                                    isTypingSent = false
                                                    container.chatEngine.sendTyping(peerUserId, groupId, false)
                                                }
                                            }
                                        },
                                        interactionSource = inputInteractionSource,
                                        textStyle = TextStyle(
                                            color = ChatUiPalette.PrimaryText,
                                            fontSize = 15.5.sp,
                                            lineHeight = 20.sp,
                                        ),
                                        cursorBrush = SolidColor(ChatUiPalette.HeaderActionIcon),
                                        maxLines = 5,
                                        decorationBox = { innerTextField ->
                                            Box(
                                                modifier = Modifier.fillMaxWidth(),
                                                contentAlignment = Alignment.CenterStart,
                                            ) {
                                                if (inputText.isEmpty()) {
                                                    Text(
                                                        text = "Message",
                                                        color = ChatUiPalette.SecondaryText,
                                                        fontSize = 15.5.sp,
                                                    )
                                                }
                                                innerTextField()
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .focusRequester(inputFocusRequester)
                                            .onFocusChanged { st ->
                                                if (st.isFocused && showEmojiPicker) {
                                                    showEmojiPicker = false
                                                }
                                            },
                                    )
                                    Icon(
                                        imageVector = if (showEmojiPicker) Icons.Outlined.Keyboard else Icons.Outlined.SentimentSatisfied,
                                        contentDescription = if (showEmojiPicker) "Keyboard" else "Emoji Picker",
                                        tint = ChatUiPalette.HeaderActionIcon,
                                        modifier = Modifier
                                            .size(23.dp)
                                            .clickable {
                                                if (showEmojiPicker) {
                                                    showEmojiPicker = false
                                                    runCatching { inputFocusRequester.requestFocus() }
                                                    keyboardController?.show()
                                                } else {
                                                    emojiOpenedAtMs = System.currentTimeMillis()
                                                    focusManager.clearFocus(force = true)
                                                    keyboardController?.hide()
                                                    showEmojiPicker = true
                                                }
                                            },
                                    )
                                }

                                Spacer(Modifier.width(4.dp))
                            }

                            if (hasText) {
                                val isEditingNow = editingMessage != null
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(ChatUiPalette.SendButtonBg)
                                        .clickable {
                                            val textToSend = inputText.trim()
                                            val editTarget = editingMessage
                                            val replyTarget = replyingToMessage
                                            inputText = ""
                                            editingMessage = null
                                            replyingToMessage = null
                                            if (isTypingSent) {
                                                isTypingSent = false
                                                container.chatEngine.sendTyping(peerUserId, groupId, false)
                                            }
                                            scope.launch {
                                                if (editTarget != null) {
                                                    runCatching {
                                                        container.chatEngine.editMessage(editTarget, textToSend)
                                                    }.onFailure { onShowMessage("Edit failed: ${it.message}") }
                                                } else {
                                                    val ref = replyTarget?.let { r ->
                                                        ReplyReference(
                                                            messageId = r.clientMsgId.ifBlank { r.id },
                                                            senderUserId = r.senderUserId,
                                                            preview = r.previewText.take(100),
                                                        )
                                                    }
                                                    runCatching {
                                                        container.chatEngine.sendTextMessage(
                                                            recipientUserId = peerUserId,
                                                            groupId = groupId,
                                                            text = textToSend,
                                                            replyTo = ref,
                                                        )
                                                    }.onFailure { onShowMessage("Send failed: ${it.message}") }
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (isEditingNow) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = if (isEditingNow) "Save Edit" else "Send",
                                        tint = ChatUiPalette.PrimaryText,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            } else {
                                if (!isHolding) {
                                    IconButton(
                                        onClick = {
                                            if (ContextCompat.checkSelfPermission(
                                                    context,
                                                    Manifest.permission.CAMERA,
                                                ) == PackageManager.PERMISSION_GRANTED
                                            ) {
                                                launchCameraCapture()
                                            } else {
                                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                            }
                                        },
                                        modifier = Modifier.size(36.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.PhotoCamera,
                                            contentDescription = "Camera",
                                            tint = ChatUiPalette.HeaderActionIcon,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                }

                                // Persistent Mic Touch Target: stays mounted across IDLE <-> HOLD_RECORDING
                                // Supports BOTH Hold-to-Record (slide left=cancel, slide up=lock, release=send)
                                // AND Quick Tap (locks into full WhatsApp recording panel with Send button!)
                                val micScale = if (isHolding) 1.24f + (liveMicLevel * 0.16f) else 1f
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .graphicsLayer {
                                            scaleX = micScale
                                            scaleY = micScale
                                        }
                                        .clip(CircleShape)
                                        .background(if (isHolding) ChatUiPalette.SendButtonBg else Color.Transparent)
                                        .pointerInput(Unit) {
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                val hasPerm = ContextCompat.checkSelfPermission(
                                                    context,
                                                    Manifest.permission.RECORD_AUDIO,
                                                ) == PackageManager.PERMISSION_GRANTED
                                                if (!hasPerm) {
                                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                    return@awaitEachGesture
                                                }
                                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                                val started = startVoiceRecording(VoiceRecMode.HOLD_RECORDING)
                                                if (!started) return@awaitEachGesture

                                                val startPos = down.position
                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val change = event.changes.firstOrNull { it.id == down.id }
                                                        ?: break

                                                    if (!change.pressed) {
                                                        if (voiceMode == VoiceRecMode.HOLD_RECORDING) {
                                                            val heldMs = System.currentTimeMillis() - recordStartedAtMs
                                                            if (heldMs < 650L) {
                                                                // Quick tap -> open full WhatsApp locked panel with Send option
                                                                holdDragX = 0f
                                                                holdDragY = 0f
                                                                voiceMode = VoiceRecMode.LOCKED_REC
                                                            } else {
                                                                // Released after holding -> send immediately
                                                                sendVoiceRecording()
                                                            }
                                                        }
                                                        break
                                                    }

                                                    if (voiceMode != VoiceRecMode.HOLD_RECORDING) break

                                                    val dx = (change.position.x - startPos.x).coerceAtMost(0f)
                                                    val dy = (change.position.y - startPos.y).coerceAtMost(0f)
                                                    holdDragX = dx
                                                    holdDragY = dy
                                                    change.consume()

                                                    if (dx <= -cancelThresholdPx) {
                                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                                        cancelVoiceRecording()
                                                        break
                                                    }
                                                    if (dy <= -lockThresholdPx) {
                                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                                        holdDragX = 0f
                                                        holdDragY = 0f
                                                        voiceMode = VoiceRecMode.LOCKED_REC
                                                        break
                                                    }
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (isHolding) Icons.Rounded.Mic else Icons.Outlined.Mic,
                                        contentDescription = "Record Voice Message",
                                        tint = if (isHolding) ChatUiPalette.PrimaryText else ChatUiPalette.HeaderActionIcon,
                                        modifier = Modifier.size(if (isHolding) 21.dp else 24.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                if (showEmojiPicker &&
                    voiceMode == VoiceRecMode.IDLE &&
                    !isPeerBlocked &&
                    activeRestriction == null
                ) {
                    HorizontalDivider(thickness = 0.6.dp, color = ChatUiPalette.HeaderDivider)
                    PiccioEmojiPickerView(
                        onEmojiSelected = { emoji ->
                            inputText += emoji
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp),
                    )
                }
            }
        }
    }

    // Native iOS WhatsApp-style Message Info sliding smoothly from the right edge (zero dialog lag)
    MessageInfoSidePanel(
        container = container,
        isGroup = isGroup,
        groupId = groupId,
        message = messageInfoTarget,
        onDismiss = { messageInfoTarget = null },
    )
    }

    if (showIdentityChangeDialog && peerUserId != null) {
        androidx.compose.material3.AlertDialog(
            containerColor = Color(0xFF161A22),
            onDismissRequest = { showIdentityChangeDialog = false },
            title = {
                Text(
                    "Safety Number Changed",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    "$liveTitle's encryption identity key changed (for example after reinstalling Piccio or switching devices). " +
                        "Verify their 60-digit safety number before continuing to ensure no man-in-the-middle attack.",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        showIdentityChangeDialog = false
                        container.chatEngine.trustNewIdentityKey(peerUserId)
                        onShowMessage("Trusted new identity key for $liveTitle")
                    },
                ) {
                    Text("Trust New Key", color = ChatUiPalette.IosBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        showIdentityChangeDialog = false
                        onOpenSafetyNumber(peerUserId)
                    },
                ) {
                    Text("Verify Number", color = Color(0xFFFFB74D))
                }
            },
        )
    }

    selectedActionMessage?.let { targetMsg ->
        val isCurrentlyPinned = pinnedMessage?.let {
            it.messageId == targetMsg.id || it.messageId == targetMsg.clientMsgId
        } == true
        val myIdPin = container.vault.currentUser?.id
        val amAdminPin = isGroup && groupMembers.any { it.userId == myIdPin && it.isAdmin }
        val allowPin = !isGroup || amAdminPin || groupEditInfoPolicy.equals("all", ignoreCase = true)
        MessageActionsSheet(
            message = targetMsg,
            currentUserId = currentUserId,
            showMessageInfo = targetMsg.isOutgoing && !targetMsg.isDeleted,
            canPin = allowPin,
            isPinned = isCurrentlyPinned,
            onDismiss = { selectedActionMessage = null },
            onReact = { emoji ->
                scope.launch {
                    runCatching { container.chatEngine.toggleReaction(targetMsg, emoji) }
                        .onFailure { onShowMessage("Reaction failed: ${it.message}") }
                }
            },
            onReply = {
                editingMessage = null
                replyingToMessage = targetMsg
                showEmojiPicker = false
                runCatching { inputFocusRequester.requestFocus() }
                keyboardController?.show()
            },
            onForward = {
                forwardingMessage = targetMsg
            },
            onTogglePin = {
                scope.launch {
                    runCatching { container.chatEngine.pinMessage(targetMsg, pin = !isCurrentlyPinned) }
                        .onSuccess {
                            onShowMessage(if (isCurrentlyPinned) "Message unpinned" else "Message pinned")
                        }
                        .onFailure { onShowMessage("Pin failed: ${it.message}") }
                }
            },
            onToggleStar = {
                scope.launch {
                    container.chatEngine.toggleStarMessage(targetMsg)
                    onShowMessage(if (targetMsg.isStarred) "Removed from Starred" else "Message starred")
                }
            },
            onCopy = {
                clipboardManager.setText(AnnotatedString(targetMsg.text))
                onShowMessage("Copied to clipboard")
            },
            onEdit = {
                replyingToMessage = null
                editingMessage = targetMsg
                inputText = targetMsg.text
                showEmojiPicker = false
                runCatching { inputFocusRequester.requestFocus() }
                keyboardController?.show()
            },
            onDeleteForMe = {
                if (editingMessage?.id == targetMsg.id) {
                    editingMessage = null
                    inputText = ""
                }
                if (replyingToMessage?.id == targetMsg.id) {
                    replyingToMessage = null
                }
                scope.launch {
                    runCatching { container.chatEngine.deleteMessageForMe(targetMsg) }
                        .onFailure { onShowMessage("Delete failed: ${it.message}") }
                }
            },
            onRequestDelete = {
                pendingDeleteMessage = targetMsg
            },
            onOpenMessageInfo = {
                messageInfoTarget = targetMsg
            },
        )
    }

    forwardingMessage?.let { srcMsg ->
        ForwardMessageSheet(
            conversations = conversations,
            onSelectConversation = { dest ->
                forwardingMessage = null
                scope.launch {
                    runCatching {
                        container.chatEngine.forwardMessage(
                            source = srcMsg,
                            recipientUserId = if (dest.isGroup) null else dest.peerUserId,
                            groupId = if (dest.isGroup) dest.groupId else null,
                        )
                    }.onSuccess {
                        onShowMessage("Forwarded to ${dest.title}")
                    }.onFailure {
                        onShowMessage("Forward failed: ${it.message}")
                    }
                }
            },
            onDismiss = { forwardingMessage = null },
        )
    }

    fullEmojiReactTarget?.let { targetMsg ->
        ModalBottomSheet(
            onDismissRequest = { fullEmojiReactTarget = null },
            containerColor = Color(0xFA14161B),
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp, bottom = 6.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f)),
                )
            },
        ) {
            PiccioEmojiPickerView(
                onEmojiSelected = { emoji ->
                    fullEmojiReactTarget = null
                    scope.launch {
                        runCatching { container.chatEngine.toggleReaction(targetMsg, emoji) }
                            .onFailure { onShowMessage("Reaction failed: ${it.message}") }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(310.dp),
            )
        }
    }

    reactionsDetailTarget?.let { (targetMsgId, initialEmoji) ->
        val liveMsg = messages.firstOrNull { it.id == targetMsgId }
        if (liveMsg == null || liveMsg.isDeleted || liveMsg.reactions.isEmpty()) {
            reactionsDetailTarget = null
        } else {
            MessageReactionsDetailSheet(
                message = liveMsg,
                initialFilterEmoji = initialEmoji,
                currentUserId = currentUserId,
                resolveProfile = { uid ->
                    when {
                        uid == currentUserId -> {
                            val me = container.vault.currentUser
                            ReactorProfile(
                                userId = uid,
                                displayName = me?.bestName ?: "You",
                                username = me?.username,
                                avatarUrl = me?.avatarUrl,
                            )
                        }

                        isGroup -> {
                            val m = groupMembers.firstOrNull { it.userId == uid }
                            val fallback = senderProfiles[uid]
                            ReactorProfile(
                                userId = uid,
                                displayName = m?.bestName ?: fallback?.first ?: "Member ${uid.take(6)}",
                                username = m?.username,
                                avatarUrl = m?.avatarUrl?.takeIf { it.isNotBlank() } ?: fallback?.second,
                            )
                        }

                        else -> ReactorProfile(
                            userId = uid,
                            displayName = liveTitle,
                            username = peerUsername,
                            avatarUrl = currentAvatarUrl,
                        )
                    }
                },
                onRemoveOwnReaction = { emoji ->
                    scope.launch {
                        runCatching { container.chatEngine.toggleReaction(liveMsg, emoji) }
                            .onFailure { onShowMessage("Failed: ${it.message}") }
                    }
                },
                onDismiss = { reactionsDetailTarget = null },
            )
        }
    }

    pendingDeleteMessage?.let { delMsg ->
        DeleteMessageConfirmDialog(
            onConfirm = {
                pendingDeleteMessage = null
                if (editingMessage?.id == delMsg.id) {
                    editingMessage = null
                    inputText = ""
                }
                scope.launch {
                    runCatching { container.chatEngine.deleteMessageForEveryone(delMsg) }
                        .onFailure { onShowMessage("Delete failed: ${it.message}") }
                }
            },
            onDismiss = { pendingDeleteMessage = null },
        )
    }

    if (showAttachSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachSheet = false },
            containerColor = Color(0xF0151A20),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    AttachOption(
                        icon = Icons.Rounded.Image,
                        label = "Photos",
                        bg = Color(0xFF0A84FF).copy(alpha = 0.22f),
                        tint = Color(0xFF4DA6FF),
                        onClick = {
                            showAttachSheet = false
                            imagePicker.launch("image/*")
                        },
                    )
                    AttachOption(
                        icon = Icons.Outlined.PhotoCamera,
                        label = "Camera",
                        bg = Color.White.copy(alpha = 0.12f),
                        tint = Color.White,
                        onClick = {
                            showAttachSheet = false
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                PackageManager.PERMISSION_GRANTED
                            ) {
                                launchCameraCapture()
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                    )
                    AttachOption(
                        icon = Icons.AutoMirrored.Rounded.InsertDriveFile,
                        label = "Document",
                        bg = Color(0xFF29B6F6).copy(alpha = 0.22f),
                        tint = Color(0xFF4FC3F7),
                        onClick = {
                            showAttachSheet = false
                            filePicker.launch("*/*")
                        },
                    )
                    AttachOption(
                        icon = Icons.Outlined.Mic,
                        label = "Voice",
                        bg = PiccioColors.PrimaryLight.copy(alpha = 0.22f),
                        tint = PiccioColors.PrimaryLight,
                        onClick = {
                            showAttachSheet = false
                            requestLockedRecording()
                        },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    AttachOption(
                        icon = Icons.Rounded.MusicNote,
                        label = "Music Jam",
                        bg = Color(0xFF0A84FF).copy(alpha = 0.22f),
                        tint = Color(0xFF4DA6FF),
                        onClick = {
                            showAttachSheet = false
                            showMusicJamSheet = true
                        },
                    )
                    AttachOption(
                        icon = Icons.Rounded.SportsEsports,
                        label = "Games",
                        bg = Color(0xFF30D158).copy(alpha = 0.20f),
                        tint = Color(0xFF30D158),
                        onClick = {
                            showAttachSheet = false
                            showActivitiesSheet = true
                        },
                    )
                }
            }
            Spacer(Modifier.height(22.dp))
        }
    }

    if (showActivitiesSheet) {
        ActivitiesLauncherSheet(
            isGroup = isGroup,
            onOpenMusicJam = { showMusicJamSheet = true },
            onOpenGame = { kind -> activeGameDialog = kind },
            onDismiss = { showActivitiesSheet = false },
        )
    }

    if (showMusicJamSheet) {
        MusicJamSheet(
            container = container,
            peerUserId = peerUserId,
            groupId = groupId,
            onDismiss = { showMusicJamSheet = false },
            onShowMessage = onShowMessage,
        )
    }

    when (activeGameDialog) {
        ActiveGameKind.POKER -> if (isGroup && groupId != null) {
            PokerGameDialog(
                container = container,
                groupId = groupId,
                groupMembers = groupMembers,
                onEnsureMicPermission = ::ensureGameMicPermission,
                onShowMessage = onShowMessage,
                onDismiss = { activeGameDialog = null },
            )
        }

        ActiveGameKind.CHESS -> ChessGameDialog(
            container = container,
            conversationId = conversationId,
            peerUserId = peerUserId,
            groupId = groupId,
            onEnsureMicPermission = ::ensureGameMicPermission,
            onDismiss = { activeGameDialog = null },
        )

        ActiveGameKind.LUDO -> LudoGameDialog(
            container = container,
            conversationId = conversationId,
            peerUserId = peerUserId,
            groupId = groupId,
            onEnsureMicPermission = ::ensureGameMicPermission,
            onDismiss = { activeGameDialog = null },
        )

        null -> Unit
    }

    previewPhoto?.let { (file, msg) ->
        val senderLabel = if (msg.isOutgoing) "You" else title
        val dateTimeLabel = "${formatDatePill(msg.createdAtMs)}, ${formatBubbleTime(msg.createdAtMs)}"
        FullScreenPhotoViewer(
            imageFile = file,
            title = senderLabel,
            subtitle = dateTimeLabel,
            caption = msg.text.takeIf { it.isNotBlank() },
            mimeType = msg.media?.mimeType ?: "image/jpeg",
            onDismiss = { previewPhoto = null },
        )
    }
}

@Composable
private fun AttachOption(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    bg: Color,
    tint: Color,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .glassSurface(shape = CircleShape, fillColor = bg, borderWidth = 0.9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(7.dp))
        Text(label, fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.88f))
    }
}

@Composable
private fun DateSeparatorPill(label: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .shadow(1.dp, RoundedCornerShape(10.dp))
                .glassSurface(
                    shape = RoundedCornerShape(10.dp),
                    fillColor = ChatUiPalette.DatePillBg.copy(alpha = 0.88f),
                    borderWidth = 0.7.dp,
                )
                .padding(horizontal = 14.dp, vertical = 4.dp),
        ) {
            Text(
                text = label,
                color = ChatUiPalette.DatePillText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/**
 * Lightweight tiled WhatsApp-style doodle wallpaper drawn on Canvas (0 bitmap RAM).
 */
@Composable
private fun WhatsAppDoodleWallpaper(modifier: Modifier = Modifier) {
    // Cache static vector doodles in a single GPU layer so LazyColumn scrolls at silky 60fps
    Canvas(modifier = modifier.graphicsLayer().background(ChatUiPalette.WallpaperBg)) {
        val tile = 132.dp.toPx()
        val stroke = Stroke(width = 1.4.dp.toPx())
        val doodleColor = ChatUiPalette.WallpaperDoodle.copy(alpha = 0.65f)
        val cols = (size.width / tile).toInt() + 2
        val rows = (size.height / tile).toInt() + 2

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val ox = c * tile + if (r % 2 == 1) tile * 0.45f else 0f
                val oy = r * tile

                // 1. Speech bubble doodle
                drawRoundRect(
                    color = doodleColor,
                    topLeft = Offset(ox + 14f, oy + 18f),
                    size = Size(34f, 24f),
                    cornerRadius = CornerRadius(8f, 8f),
                    style = stroke,
                )
                drawLine(
                    color = doodleColor,
                    start = Offset(ox + 22f, oy + 27f),
                    end = Offset(ox + 40f, oy + 27f),
                    strokeWidth = stroke.width,
                )
                drawLine(
                    color = doodleColor,
                    start = Offset(ox + 22f, oy + 34f),
                    end = Offset(ox + 34f, oy + 34f),
                    strokeWidth = stroke.width,
                )

                // 2. Smiley face doodle
                val scx = ox + tile * 0.68f
                val scy = oy + tile * 0.25f
                drawCircle(color = doodleColor, radius = 13f, center = Offset(scx, scy), style = stroke)
                drawCircle(color = doodleColor, radius = 1.8f, center = Offset(scx - 4.5f, scy - 3f))
                drawCircle(color = doodleColor, radius = 1.8f, center = Offset(scx + 4.5f, scy - 3f))
                drawArc(
                    color = doodleColor,
                    startAngle = 20f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(scx - 6.5f, scy - 3f),
                    size = Size(13f, 10f),
                    style = stroke,
                )

                // 3. Camera doodle
                val camX = ox + tile * 0.22f
                val camY = oy + tile * 0.65f
                drawRoundRect(
                    color = doodleColor,
                    topLeft = Offset(camX, camY),
                    size = Size(32f, 22f),
                    cornerRadius = CornerRadius(5f, 5f),
                    style = stroke,
                )
                drawCircle(
                    color = doodleColor,
                    radius = 6f,
                    center = Offset(camX + 16f, camY + 11f),
                    style = stroke,
                )

                // 4. Tiny star / sparkle
                val sx = ox + tile * 0.72f
                val sy = oy + tile * 0.70f
                drawLine(doodleColor, Offset(sx - 8f, sy), Offset(sx + 8f, sy), stroke.width)
                drawLine(doodleColor, Offset(sx, sy - 8f), Offset(sx, sy + 8f), stroke.width)
                drawLine(doodleColor, Offset(sx - 5f, sy - 5f), Offset(sx + 5f, sy + 5f), stroke.width)
                drawLine(doodleColor, Offset(sx + 5f, sy - 5f), Offset(sx - 5f, sy + 5f), stroke.width)

                // 5. Music note / circle accent
                val mx = ox + tile * 0.48f
                val my = oy + tile * 0.48f
                drawCircle(color = doodleColor, radius = 4.5f, center = Offset(mx, my + 8f), style = stroke)
                drawLine(doodleColor, Offset(mx + 4.5f, my + 8f), Offset(mx + 4.5f, my - 10f), stroke.width)
                drawLine(doodleColor, Offset(mx + 4.5f, my - 10f), Offset(mx + 14f, my - 7f), stroke.width)
            }
        }
    }
}

@Composable
private fun LightCallEventBubble(
    msg: ChatMessage,
    showTail: Boolean,
    onCallBack: (CallType) -> Unit,
) {
    var outcome = CallOutcome.OUTGOING
    var callType = CallType.AUDIO
    var durationSec = 0
    runCatching {
        val obj = PiccioJson.parseToJsonElement(msg.text) as? JsonObject
        outcome = CallOutcome.fromString(obj?.get("outcome")?.jsonPrimitive?.content)
        callType = CallType.fromString(obj?.get("call_type")?.jsonPrimitive?.content)
        durationSec = obj?.get("duration_seconds")?.jsonPrimitive?.intOrNull ?: 0
    }

    val isVideo = callType == CallType.VIDEO
    val isMissedOrRejected = outcome == CallOutcome.MISSED || outcome == CallOutcome.REJECTED
    val iconTint = when {
        isMissedOrRejected && msg.isOutgoing -> Color(0xFFFFD1CE)
        isMissedOrRejected -> ChatUiPalette.Danger
        else -> Color.White
    }
    val subTint = when {
        isMissedOrRejected && msg.isOutgoing -> Color(0xFFFFD1CE)
        isMissedOrRejected -> ChatUiPalette.Danger.copy(alpha = 0.92f)
        else -> if (msg.isOutgoing) ChatUiPalette.OutgoingTimeText else ChatUiPalette.TimeText
    }
    val timeStr = formatBubbleTime(msg.createdAtMs)
    val timeColor = if (msg.isOutgoing) ChatUiPalette.OutgoingTimeText else ChatUiPalette.TimeText
    val bubbleShape = remember(msg.isOutgoing, showTail) {
        WhatsAppBubbleShape(isOutgoing = msg.isOutgoing, showTail = showTail)
    }

    val title = when (outcome) {
        CallOutcome.MISSED -> if (isVideo) "Missed video call" else "Missed voice call"
        CallOutcome.REJECTED -> if (isVideo) "Declined video call" else "Declined voice call"
        CallOutcome.INCOMING -> if (isVideo) "Video call" else "Voice call"
        CallOutcome.OUTGOING -> if (isVideo) "Video call" else "Voice call"
    }
    val sub = when {
        durationSec > 0 -> if (durationSec < 60) "$durationSec sec" else ChatMessage.formatDuration(durationSec)
        outcome == CallOutcome.OUTGOING -> "No answer"
        else -> "Tap to call back"
    }
    val outcomeIcon = when (outcome) {
        CallOutcome.INCOMING -> Icons.AutoMirrored.Rounded.CallReceived
        CallOutcome.OUTGOING -> Icons.AutoMirrored.Rounded.CallMade
        CallOutcome.MISSED -> Icons.AutoMirrored.Rounded.CallMissed
        CallOutcome.REJECTED -> Icons.Rounded.CallEnd
    }

    // Sleek minimal iOS call pill (compact single-layer bubble, no bulky nested card)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
        contentAlignment = if (msg.isOutgoing) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier
                .widthIn(min = 176.dp, max = 232.dp)
                .clip(bubbleShape)
                .background(if (msg.isOutgoing) ChatUiPalette.OutgoingBubble else ChatUiPalette.IncomingBubble)
                .clickable { onCallBack(callType) }
                .padding(
                    start = if (!msg.isOutgoing && showTail) 16.dp else 10.dp,
                    end = if (msg.isOutgoing && showTail) 16.dp else 10.dp,
                    top = 7.dp,
                    bottom = 7.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isMissedOrRejected && !msg.isOutgoing -> ChatUiPalette.Danger.copy(alpha = 0.18f)
                            isMissedOrRejected && msg.isOutgoing -> Color.Black.copy(alpha = 0.22f)
                            else -> Color.White.copy(alpha = 0.14f)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (isVideo) Icons.Rounded.Videocam else outcomeIcon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(16.dp),
                )
            }
            Spacer(Modifier.width(9.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp,
                    lineHeight = 16.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(1.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = sub,
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp,
                        color = subTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = timeStr,
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        color = timeColor,
                    )
                }
            }
        }
    }
}

private val GROUP_SENDER_COLORS = listOf(
    Color(0xFF5AC8FA),
    Color(0xFF64D2FF),
    Color(0xFF30D158),
    Color(0xFFFF9F0A),
    Color(0xFFBF5AF2),
    Color(0xFFFF6482),
    Color(0xFF7CEEFF),
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LightMessageBubble(
    msg: ChatMessage,
    currentUserId: String?,
    isGroup: Boolean,
    senderName: String? = null,
    senderAvatarUrl: String? = null,
    showTail: Boolean,
    isVoiceActive: Boolean,
    isPlaying: Boolean,
    playProgress: Float,
    playElapsedSec: Int,
    playbackSpeed: Float,
    onCycleSpeed: () -> Unit,
    onRetry: () -> Unit,
    onToggleVoice: () -> Unit,
    onSeekVoice: (Float) -> Unit,
    onOpenMedia: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onSwipeReply: () -> Unit = {},
    onSwipeInfo: () -> Unit = {},
    onLongPress: () -> Unit,
    onDoubleTap: () -> Unit = {},
    onOpenReactionsSheet: (String?) -> Unit,
    resolveReplySender: (String) -> String = { "Message" },
    isHighlighted: Boolean = false,
    highlightPulseKey: Int = 0,
    onTapReplyQuote: (String) -> Unit = {},
) {
    val isOut = msg.isOutgoing
    val canRetry = isOut && !msg.isDeleted && (msg.status == MessageStatus.FAILED || msg.status == MessageStatus.PENDING)
    val timeStr = remember(msg.id, msg.createdAtMs) { formatBubbleTime(msg.createdAtMs) }
    val timeColor = if (isOut) ChatUiPalette.OutgoingTimeText else ChatUiPalette.TimeText
    val bubbleShape = remember(isOut, showTail) {
        WhatsAppBubbleShape(isOutgoing = isOut, showTail = showTail)
    }

    val isImageMsg = !msg.isDeleted && msg.kind == MessageKind.IMAGE && msg.media != null
    val isImageOnly = isImageMsg && msg.text.isBlank()
    val resolvedSenderName = remember(senderName, msg.senderUserId) {
        senderName?.takeIf { it.isNotBlank() } ?: "Member ${msg.senderUserId.take(6)}"
    }
    val senderTint = remember(msg.senderUserId) {
        GROUP_SENDER_COLORS[(msg.senderUserId.hashCode() and 0x7fffffff) % GROUP_SENDER_COLORS.size]
    }

    val density = LocalDensity.current
    val swipeTriggerPx = remember(density) { with(density) { 54.dp.toPx() } }
    val swipeMaxPx = remember(density) { with(density) { 74.dp.toPx() } }
    val canSwipeInfo = isOut && !msg.isDeleted
    val minSwipePx = if (canSwipeInfo) -swipeMaxPx else 0f
    // Zero-recomposition GPU-only drag via Animatable + graphicsLayer
    val swipeAnim = remember(msg.id) { Animatable(0f) }
    val swipeScope = rememberCoroutineScope()

    val highlightAlpha = remember(msg.id) { Animatable(0f) }
    LaunchedEffect(isHighlighted, highlightPulseKey) {
        if (isHighlighted && highlightPulseKey > 0) {
            highlightAlpha.snapTo(0f)
            highlightAlpha.animateTo(1f, animationSpec = tween(160))
            delay(320L)
            highlightAlpha.animateTo(0.42f, animationSpec = tween(180))
            highlightAlpha.animateTo(0.95f, animationSpec = tween(160))
            delay(280L)
            highlightAlpha.animateTo(0f, animationSpec = tween(380))
        } else if (!isHighlighted && highlightAlpha.value > 0f) {
            highlightAlpha.animateTo(0f, animationSpec = tween(220))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawWithContent {
                val a = highlightAlpha.value
                if (a > 0.005f) {
                    drawRoundRect(
                        color = Color(0xFF5EEAD4).copy(alpha = 0.22f * a),
                        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                    )
                }
                drawContent()
                if (a > 0.005f) {
                    drawRoundRect(
                        color = Color(0xFF5EEAD4).copy(alpha = 0.14f * a),
                        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                    )
                }
            }
            .let { mod ->
                if (!msg.isDeleted) {
                    mod.pointerInput(msg.id, canSwipeInfo) {
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { change, dragAmount ->
                                val current = swipeAnim.value
                                val next = (current + dragAmount).coerceIn(minSwipePx, swipeMaxPx)
                                if (next != 0f || current != 0f) {
                                    change.consume()
                                    swipeScope.launch { swipeAnim.snapTo(next) }
                                }
                            },
                            onDragEnd = {
                                val finalOffset = swipeAnim.value
                                val fireReply = finalOffset >= swipeTriggerPx
                                val fireInfo = canSwipeInfo && finalOffset <= -swipeTriggerPx
                                swipeScope.launch {
                                    swipeAnim.animateTo(
                                        0f,
                                        spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
                                    )
                                }
                                if (fireReply) {
                                    onSwipeReply()
                                } else if (fireInfo) {
                                    onSwipeInfo()
                                }
                            },
                            onDragCancel = {
                                swipeScope.launch {
                                    swipeAnim.animateTo(
                                        0f,
                                        spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
                                    )
                                }
                            },
                        )
                    }
                } else {
                    mod
                }
            },
    ) {
        // Peeking circular Reply indicator on left edge (GPU-only, zero recomposition)
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 6.dp)
                .size(30.dp)
                .graphicsLayer {
                    val f = (swipeAnim.value / swipeTriggerPx).coerceIn(0f, 1f)
                    alpha = if (f > 0.08f) f else 0f
                    val s = 0.65f + 0.35f * f
                    scaleX = s
                    scaleY = s
                }
                .clip(CircleShape)
                .background(Color(0xFF1E4F5E)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Reply,
                contentDescription = "Reply",
                tint = Color.White,
                modifier = Modifier.size(17.dp),
            )
        }

        // Peeking circular Info indicator on right edge during swipe-left (GPU-only, zero recomposition)
        if (canSwipeInfo) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 6.dp)
                    .size(30.dp)
                    .graphicsLayer {
                        val f = (-swipeAnim.value / swipeTriggerPx).coerceIn(0f, 1f)
                        alpha = if (f > 0.08f) f else 0f
                        val s = 0.65f + 0.35f * f
                        scaleX = s
                        scaleY = s
                    }
                    .clip(CircleShape)
                    .background(Color(0xFF1E4F5E)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = "Message Info",
                    tint = Color.White,
                    modifier = Modifier.size(17.dp),
                )
            }
        }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = swipeAnim.value }
            .padding(vertical = 1.dp),
        horizontalArrangement = if (isOut) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (isGroup && !isOut) {
            if (showTail) {
                Box(
                    modifier = Modifier
                        .padding(end = 6.dp, bottom = 2.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(ChatUiPalette.AvatarTint),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!senderAvatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = senderAvatarUrl,
                            contentDescription = resolvedSenderName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Text(
                            text = resolvedSenderName.firstOrNull()?.uppercase() ?: "?",
                            color = senderTint,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            } else {
                Spacer(Modifier.width(34.dp))
            }
        }
        Column(
            horizontalAlignment = if (isOut) Alignment.End else Alignment.Start,
            modifier = Modifier.widthIn(max = if (isGroup && !isOut) 275.dp else 305.dp),
        ) {
        Column(
            modifier = Modifier
                .let { if (msg.replyTo != null) it.width(IntrinsicSize.Max) else it }
                .clip(bubbleShape)
                .background(if (isOut) ChatUiPalette.OutgoingBubble else ChatUiPalette.IncomingBubble)
                .combinedClickable(
                    onClick = { if (canRetry) onRetry() },
                    onLongClick = onLongPress,
                    onDoubleClick = if (!msg.isDeleted) onDoubleTap else null,
                )
                .padding(
                    start = when {
                        isImageMsg && !isOut && showTail -> 10.dp
                        isImageMsg -> 3.dp
                        !isOut && showTail -> 17.dp
                        else -> 11.dp
                    },
                    end = when {
                        isImageMsg && isOut && showTail -> 10.dp
                        isImageMsg -> 3.dp
                        isOut && showTail -> 17.dp
                        else -> 11.dp
                    },
                    top = if (isImageMsg) 3.dp else 7.dp,
                    bottom = if (isImageOnly) 3.dp else 6.dp,
                ),
        ) {
            if (isGroup && !isOut) {
                Text(
                    text = resolvedSenderName,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = senderTint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (isImageMsg) Modifier.padding(horizontal = 8.dp, vertical = 3.dp) else Modifier,
                )
                if (!isImageMsg) Spacer(Modifier.height(2.dp))
            }

            if (msg.isDeleted) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 1.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Block,
                        contentDescription = null,
                        tint = timeColor.copy(alpha = 0.85f),
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "This message was deleted",
                        color = timeColor.copy(alpha = 0.90f),
                        fontSize = 14.5.sp,
                        fontStyle = FontStyle.Italic,
                        lineHeight = 19.sp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = timeStr,
                        fontSize = 10.5.sp,
                        lineHeight = 13.sp,
                        color = timeColor,
                    )
                    if (isOut) {
                        Spacer(Modifier.width(3.dp))
                        LightStatusTickIcon(status = msg.status, mutedTint = timeColor)
                    }
                }
            } else {
            if (msg.isForwarded) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(
                        start = if (isImageMsg) 8.dp else 0.dp,
                        bottom = 3.dp,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Forward,
                        contentDescription = null,
                        tint = timeColor.copy(alpha = 0.9f),
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Forwarded",
                        fontSize = 11.5.sp,
                        fontStyle = FontStyle.Italic,
                        color = timeColor.copy(alpha = 0.9f),
                    )
                }
            }
            msg.replyTo?.let { reply ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (isImageMsg) 5.dp else 0.dp,
                            end = if (isImageMsg) 5.dp else 0.dp,
                            bottom = 4.dp,
                        )
                        .height(IntrinsicSize.Min)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isOut) Color.Black.copy(alpha = 0.24f)
                            else Color.White.copy(alpha = 0.07f),
                        )
                        .clickable { onTapReplyQuote(reply.messageId) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .background(if (isOut) ChatUiPalette.ReadBlueTick else Color(0xFF7FA6C4)),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = resolveReplySender(reply.senderUserId),
                            color = if (isOut) ChatUiPalette.ReadBlueTick else Color(0xFF8FB8D8),
                            fontSize = 11.5.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = reply.preview,
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            val imageMedia = msg.media
            if (msg.kind == MessageKind.IMAGE && imageMedia != null) {
                val localFile = imageMedia.localPath?.let { File(it) }?.takeIf { it.exists() }
                Box(
                    modifier = Modifier
                        .widthIn(min = 200.dp, max = 264.dp)
                        .heightIn(min = 150.dp, max = 310.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF14171E))
                        .combinedClickable(
                            onClick = onOpenMedia,
                            onLongClick = onLongPress,
                            onDoubleClick = if (!msg.isDeleted) onDoubleTap else null,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (localFile != null) {
                        AsyncImage(
                            model = localFile,
                            contentDescription = "Photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 170.dp, max = 310.dp),
                        )
                    } else {
                        Column(
                            modifier = Modifier.padding(vertical = 36.dp, horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                Icons.Rounded.DownloadForOffline,
                                contentDescription = null,
                                tint = ChatUiPalette.IosBlue,
                                modifier = Modifier.size(38.dp),
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Tap to decrypt photo",
                                fontSize = 12.5.sp,
                                color = ChatUiPalette.PrimaryText,
                            )
                        }
                    }

                    // Sleek WhatsApp-style floating translucent timestamp pill inside the photo corner
                    if (isImageOnly) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xA6000000))
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = timeStr,
                                fontSize = 10.5.sp,
                                lineHeight = 13.sp,
                                color = Color.White.copy(alpha = 0.92f),
                            )
                            if (isOut) {
                                Spacer(Modifier.width(3.dp))
                                LightStatusTickIcon(
                                    status = msg.status,
                                    mutedTint = Color.White.copy(alpha = 0.85f),
                                )
                            }
                        }
                    }
                }
            }

            val isVoiceOnly = msg.kind == MessageKind.AUDIO && msg.media != null && msg.text.isBlank()
            if (msg.kind == MessageKind.AUDIO && msg.media != null) {
                val isPlayed = msg.status == MessageStatus.READ
                val totalSec = msg.media.durationMs?.let { (it / 1000L).toInt().coerceAtLeast(1) } ?: 1
                val displayDur = if (isVoiceActive) {
                    ChatMessage.formatDuration(playElapsedSec)
                } else {
                    ChatMessage.formatDuration(totalSec)
                }
                val barAmps = remember(msg.id) {
                    val base = listOf(
                        0.22f, 0.45f, 0.72f, 0.38f, 0.62f, 0.90f, 0.54f, 0.30f,
                        0.82f, 0.60f, 0.42f, 0.96f, 0.68f, 0.34f, 0.78f, 0.52f,
                        0.38f, 0.88f, 0.64f, 0.32f, 0.58f, 0.44f, 0.74f, 0.48f,
                        0.84f, 0.36f, 0.62f, 0.50f, 0.28f, 0.46f, 0.70f, 0.36f,
                        0.52f, 0.26f,
                    )
                    val shift = (msg.id.hashCode() and 0x7fff) % base.size
                    List(base.size) { i -> base[(i + shift) % base.size] }
                }
                val filledBars = if (isVoiceActive) {
                    (playProgress * barAmps.size).toInt().coerceIn(0, barAmps.size)
                } else {
                    0
                }

                // Minimal iMessage / iOS voice note bubble:
                // Crisp white circular play button, fine rounded waveform bars, tap/drag to scrub
                Row(
                    modifier = Modifier
                        .width(224.dp)
                        .padding(vertical = 1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(
                                if (isOut) Color.White.copy(alpha = 0.16f)
                                else Color.White.copy(alpha = 0.12f),
                            )
                            .clickable(onClick = onToggleVoice),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = ChatUiPalette.PrimaryText,
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    Spacer(Modifier.width(9.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(21.dp)
                                    .pointerInput(msg.id) {
                                        detectTapGestures { offset ->
                                            if (size.width > 0) {
                                                onSeekVoice((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                                            }
                                        }
                                    }
                                    .pointerInput(msg.id) {
                                        detectHorizontalDragGestures { change, _ ->
                                            change.consume()
                                            if (size.width > 0) {
                                                onSeekVoice((change.position.x / size.width.toFloat()).coerceIn(0f, 1f))
                                            }
                                        }
                                    },
                            ) {
                                val count = barAmps.size
                                val barW = 1.8.dp.toPx()
                                val gap = ((size.width - count * barW) / (count - 1).coerceAtLeast(1)).coerceAtLeast(1.2f)
                                val cy = size.height / 2f
                                val activeColor = ChatUiPalette.ReadBlueTick
                                val idleColor = if (isOut) {
                                    Color.White.copy(alpha = 0.34f)
                                } else {
                                    Color.White.copy(alpha = 0.28f)
                                }
                                for (i in 0 until count) {
                                    val x = i * (barW + gap) + barW / 2f
                                    val h = (size.height * 0.86f * barAmps[i]).coerceIn(2.6.dp.toPx(), size.height * 0.86f)
                                    drawLine(
                                        color = if (isVoiceActive && i <= filledBars) activeColor else idleColor,
                                        start = Offset(x, cy - h / 2f),
                                        end = Offset(x, cy + h / 2f),
                                        strokeWidth = barW,
                                        cap = StrokeCap.Round,
                                    )
                                }
                                if (isVoiceActive) {
                                    val thumbX = (playProgress.coerceIn(0f, 1f) * size.width)
                                        .coerceIn(3.5.dp.toPx(), size.width - 3.5.dp.toPx())
                                    drawCircle(
                                        color = ChatUiPalette.PrimaryText,
                                        radius = 3.4.dp.toPx(),
                                        center = Offset(thumbX, cy),
                                    )
                                }
                            }

                            if (isVoiceActive) {
                                Spacer(Modifier.width(7.dp))
                                val speedLabel = when {
                                    playbackSpeed >= 1.9f -> "2x"
                                    playbackSpeed >= 1.4f -> "1.5x"
                                    else -> "1x"
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.White.copy(alpha = 0.16f))
                                        .clickable(onClick = onCycleSpeed)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = speedLabel,
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        lineHeight = 12.sp,
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(2.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!isOut && !isPlayed && !isVoiceActive) {
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(ChatUiPalette.ReadBlueTick),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text(
                                    text = displayDur,
                                    fontSize = 10.5.sp,
                                    lineHeight = 12.sp,
                                    color = timeColor,
                                )
                            }
                            if (isVoiceOnly) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = timeStr,
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        color = timeColor,
                                    )
                                    if (isOut) {
                                        Spacer(Modifier.width(3.dp))
                                        LightStatusTickIcon(status = msg.status, mutedTint = timeColor)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (msg.kind == MessageKind.FILE && msg.media != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.22f))
                        .combinedClickable(
                            onClick = onOpenMedia,
                            onLongClick = onLongPress,
                            onDoubleClick = if (!msg.isDeleted) onDoubleTap else null,
                        )
                        .padding(9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.InsertDriveFile,
                        contentDescription = null,
                        tint = ChatUiPalette.HeaderActionIcon,
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            msg.media.fileName,
                            color = ChatUiPalette.PrimaryText,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (msg.media.localPath != null) "Tap to open"
                            else "Encrypted • Tap to download",
                            fontSize = 11.sp,
                            color = timeColor,
                        )
                    }
                }
            }

            val isCompactShortText = msg.media == null &&
                !msg.isForwarded &&
                msg.text.isNotBlank() &&
                msg.text.length <= (if (msg.isEdited || msg.isStarred) 16 else 24) &&
                !msg.text.contains('\n')

            if (!isVoiceOnly && !isImageOnly) {
                if (isCompactShortText) {
                    val annotated = remember(msg.text, isOut) { buildLinkifiedText(msg.text, isOut) }
                    Row(
                        modifier = if (msg.replyTo != null) Modifier.fillMaxWidth() else Modifier,
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = if (msg.replyTo != null) Arrangement.SpaceBetween else Arrangement.Start,
                    ) {
                        LinkableMessageText(
                            annotated = annotated,
                            modifier = Modifier.padding(bottom = 1.dp),
                            onOpenUrl = onOpenUrl,
                            onTapNonUrl = { if (canRetry) onRetry() },
                            onLongPress = onLongPress,
                            onDoubleTap = onDoubleTap,
                        )
                        Spacer(Modifier.width(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (msg.isStarred) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = "Starred",
                                    tint = Color(0xFFFFD60A),
                                    modifier = Modifier.size(11.dp),
                                )
                                Spacer(Modifier.width(3.dp))
                            }
                            if (msg.isEdited) {
                                Text(
                                    text = "Edited",
                                    fontSize = 10.sp,
                                    fontStyle = FontStyle.Italic,
                                    lineHeight = 13.sp,
                                    color = timeColor,
                                )
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(
                                text = timeStr,
                                fontSize = 10.5.sp,
                                lineHeight = 13.sp,
                                color = timeColor,
                            )
                            if (isOut) {
                                Spacer(Modifier.width(3.dp))
                                LightStatusTickIcon(status = msg.status, mutedTint = timeColor)
                            }
                        }
                    }
                } else {
                    if (msg.text.isNotBlank()) {
                        if (msg.media != null) Spacer(Modifier.height(5.dp))
                        val annotated = remember(msg.text, isOut) { buildLinkifiedText(msg.text, isOut) }
                        LinkableMessageText(
                            annotated = annotated,
                            modifier = if (isImageMsg) Modifier.padding(horizontal = 8.dp) else Modifier,
                            onOpenUrl = onOpenUrl,
                            onTapNonUrl = { if (canRetry) onRetry() },
                            onLongPress = onLongPress,
                            onDoubleTap = onDoubleTap,
                        )
                    }

                    Spacer(Modifier.height(2.dp))
                    Row(
                        modifier = Modifier
                            .align(Alignment.End)
                            .let { if (isImageMsg) it.padding(end = 8.dp) else it },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (msg.isStarred) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = "Starred",
                                tint = Color(0xFFFFD60A),
                                modifier = Modifier.size(11.dp),
                            )
                            Spacer(Modifier.width(3.dp))
                        }
                        if (msg.isEdited) {
                            Text(
                                text = "Edited",
                                fontSize = 10.sp,
                                fontStyle = FontStyle.Italic,
                                lineHeight = 13.sp,
                                color = timeColor,
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            text = timeStr,
                            fontSize = 10.5.sp,
                            lineHeight = 13.sp,
                            color = timeColor,
                        )
                        if (isOut) {
                            Spacer(Modifier.width(3.dp))
                            LightStatusTickIcon(status = msg.status, mutedTint = timeColor)
                        }
                    }
                }
            }
            if (isOut && msg.status == MessageStatus.FAILED) {
                Text(
                    text = "Not delivered • Tap to retry",
                    fontSize = 10.5.sp,
                    color = ChatUiPalette.Danger,
                )
            }
            }
        }
        if (!msg.isDeleted && msg.reactions.isNotEmpty()) {
            MessageReactionChipsRow(
                reactions = msg.reactions,
                currentUserId = currentUserId,
                isOutgoing = isOut,
                onOpenReactionsSheet = onOpenReactionsSheet,
                modifier = Modifier.padding(
                    start = if (!isOut && showTail) 8.dp else 2.dp,
                    end = if (isOut && showTail) 8.dp else 2.dp,
                ),
            )
        }
        }
    }
    }
}

@Composable
private fun LinkableMessageText(
    annotated: AnnotatedString,
    modifier: Modifier = Modifier,
    onOpenUrl: (String) -> Unit,
    onTapNonUrl: () -> Unit,
    onLongPress: () -> Unit,
    onDoubleTap: () -> Unit = {},
) {
    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = annotated,
        style = TextStyle(
            color = ChatUiPalette.PrimaryText,
            fontSize = 15.5.sp,
            lineHeight = 20.sp,
        ),
        onTextLayout = { layoutResult = it },
        modifier = modifier.pointerInput(annotated, onLongPress, onDoubleTap) {
            detectTapGestures(
                onTap = { pos ->
                    val offset = layoutResult?.getOffsetForPosition(pos)
                    val url = offset?.let {
                        annotated.getStringAnnotations(tag = "URL", start = it, end = it)
                            .firstOrNull()?.item
                    }
                    if (url != null) onOpenUrl(url) else onTapNonUrl()
                },
                onDoubleTap = { onDoubleTap() },
                onLongPress = { onLongPress() },
            )
        },
    )
}

@Composable
private fun LightStatusTickIcon(status: MessageStatus, mutedTint: Color) {
    when (status) {
        MessageStatus.PENDING -> Icon(
            Icons.Rounded.AccessTime,
            contentDescription = "Sending",
            tint = mutedTint,
            modifier = Modifier.size(13.dp),
        )

        MessageStatus.SENT -> Icon(
            Icons.Rounded.Done,
            contentDescription = "Sent",
            tint = mutedTint,
            modifier = Modifier.size(15.dp),
        )

        MessageStatus.DELIVERED -> Icon(
            Icons.Rounded.DoneAll,
            contentDescription = "Delivered",
            tint = mutedTint,
            modifier = Modifier.size(15.dp),
        )

        MessageStatus.READ -> Icon(
            Icons.Rounded.DoneAll,
            contentDescription = "Read",
            tint = ChatUiPalette.ReadBlueTick,
            modifier = Modifier.size(16.dp),
        )

        MessageStatus.FAILED -> Icon(
            Icons.Rounded.ErrorOutline,
            contentDescription = "Failed",
            tint = ChatUiPalette.Danger,
            modifier = Modifier.size(14.dp),
        )
    }
}

private fun buildLinkifiedText(raw: String, isOutgoing: Boolean = false): AnnotatedString {
    // Fast-path: 95%+ of chat messages contain no URL -> skip regex completely for 60fps scrolling
    if (!raw.contains('.') && !raw.contains("://")) return AnnotatedString(raw)
    return buildAnnotatedString {
        val matcher = Patterns.WEB_URL.matcher(raw)
        var lastIndex = 0
        val linkColor = if (isOutgoing) Color(0xFF9DF3FF) else ChatUiPalette.LinkBlue
        while (matcher.find()) {
            val start = matcher.start()
            var end = matcher.end()
            if (start < lastIndex) continue
            // Strip trailing punctuation like ".", ",", ")", "!", "?" from matched URLs
            while (end > start && raw[end - 1] in charArrayOf('.', ',', '!', '?', ';', ':', ')', ']', '}', '\'', '"')) {
                end--
            }
            if (end <= start) continue
            val displayUrl = raw.substring(start, end)
            // Skip false positives like "1.2" or pure version numbers without letters
            if (!displayUrl.any { it.isLetter() }) continue

            if (start > lastIndex) {
                append(raw.substring(lastIndex, start))
            }
            val launchUrl = if (displayUrl.startsWith("http://", ignoreCase = true) ||
                displayUrl.startsWith("https://", ignoreCase = true)
            ) {
                displayUrl
            } else {
                "https://$displayUrl"
            }
            pushStringAnnotation(tag = "URL", annotation = launchUrl)
            withStyle(
                SpanStyle(
                    color = linkColor,
                    textDecoration = TextDecoration.Underline,
                ),
            ) {
                append(displayUrl)
            }
            pop()
            lastIndex = end
        }
        if (lastIndex < raw.length) {
            append(raw.substring(lastIndex))
        }
    }
}

private fun formatCompactDuration(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "$mins:${secs.toString().padStart(2, '0')}"
}

@Composable
private fun PulsingRedDot() {
    val transition = rememberInfiniteTransition(label = "rec_pulse")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 550),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "rec_dot_alpha",
    )
    Box(
        modifier = Modifier
            .size(9.dp)
            .graphicsLayer { this.alpha = alpha }
            .clip(CircleShape)
            .background(ChatUiPalette.Danger),
    )
}

@Composable
private fun FloatingVoiceLockPill(
    lockProgress: Float,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .graphicsLayer {
                translationY = -lockProgress * 18f
            }
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xE8222428))
            .border(
                width = 0.8.dp,
                color = if (lockProgress > 0.65f) ChatUiPalette.IosBlue.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(22.dp),
            )
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            imageVector = if (lockProgress > 0.7f) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
            contentDescription = "Slide up to lock",
            tint = if (lockProgress > 0.7f) ChatUiPalette.IosBlue else Color.White,
            modifier = Modifier.size(19.dp),
        )
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowUp,
            contentDescription = null,
            tint = ChatUiPalette.SecondaryText,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun LiveRecordingWaveform(
    amplitudes: List<Float>,
    modifier: Modifier = Modifier,
) {
    val barCount = 38
    val visible = if (amplitudes.size >= barCount) {
        amplitudes.subList(amplitudes.size - barCount, amplitudes.size)
    } else {
        amplitudes
    }
    Canvas(modifier = modifier) {
        val barWidth = 2.6.dp.toPx()
        val gap = ((size.width - barCount * barWidth) / (barCount - 1).coerceAtLeast(1)).coerceAtLeast(2f)
        val centerY = size.height / 2f
        val startOffset = barCount - visible.size

        for (i in 0 until barCount) {
            val x = i * (barWidth + gap) + barWidth / 2f
            val amp = if (i >= startOffset) visible[i - startOffset] else 0.12f
            val h = (size.height * amp).coerceIn(3.5.dp.toPx(), size.height * 0.92f)
            val color = if (i >= startOffset) {
                Color.White.copy(alpha = 0.9f)
            } else {
                Color.White.copy(alpha = 0.22f)
            }
            drawLine(
                color = color,
                start = Offset(x, centerY - h / 2f),
                end = Offset(x, centerY + h / 2f),
                strokeWidth = barWidth,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun PreviewRecordingWaveform(
    amplitudes: List<Float>,
    progress: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val barCount = 36
    val bars = remember(amplitudes.size) {
        if (amplitudes.isEmpty()) {
            List(barCount) { idx -> 0.28f + ((idx * 17) % 10) * 0.06f }
        } else {
            List(barCount) { i ->
                val srcIdx = ((i.toFloat() / barCount) * amplitudes.size).toInt().coerceIn(0, amplitudes.lastIndex)
                amplitudes[srcIdx].coerceIn(0.16f, 1.0f)
            }
        }
    }

    Canvas(
        modifier = modifier.pointerInput(Unit) {
            detectTapGestures { offset ->
                if (size.width > 0) {
                    onSeek((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                }
            }
        },
    ) {
        val barWidth = 2.6.dp.toPx()
        val gap = ((size.width - barCount * barWidth) / (barCount - 1).coerceAtLeast(1)).coerceAtLeast(2f)
        val centerY = size.height / 2f
        val playedBars = (progress.coerceIn(0f, 1f) * barCount).toInt()

        for (i in 0 until barCount) {
            val x = i * (barWidth + gap) + barWidth / 2f
            val h = (size.height * bars[i]).coerceIn(3.5.dp.toPx(), size.height * 0.92f)
            val color = if (i < playedBars) ChatUiPalette.IosBlue else Color.White.copy(alpha = 0.42f)
            drawLine(
                color = color,
                start = Offset(x, centerY - h / 2f),
                end = Offset(x, centerY + h / 2f),
                strokeWidth = barWidth,
                cap = StrokeCap.Round,
            )
        }
    }
}

private val DAY_KEY_FMT = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
private val BUBBLE_TIME_FMT = ThreadLocal.withInitial { SimpleDateFormat("h:mm a", Locale.getDefault()) }
private val DATE_PILL_SAME_YEAR_FMT = ThreadLocal.withInitial { SimpleDateFormat("EEE, MMM d", Locale.getDefault()) }
private val DATE_PILL_OTHER_YEAR_FMT = ThreadLocal.withInitial { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }

private fun formatBubbleTime(epochMs: Long): String {
    return BUBBLE_TIME_FMT.get()!!.format(Date(epochMs))
}

private fun formatDatePill(epochMs: Long): String {
    val msgCal = Calendar.getInstance().apply { timeInMillis = epochMs }
    val today = Calendar.getInstance()
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    return when {
        msgCal.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
            msgCal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) -> "Today"

        msgCal.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
            msgCal.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR) -> "Yesterday"

        msgCal.get(Calendar.YEAR) == today.get(Calendar.YEAR) ->
            DATE_PILL_SAME_YEAR_FMT.get()!!.format(Date(epochMs))

        else -> DATE_PILL_OTHER_YEAR_FMT.get()!!.format(Date(epochMs))
    }
}
