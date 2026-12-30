package com.piccio.app.ui.calls

import android.content.Context
import android.graphics.Bitmap
import android.view.HapticFeedbackConstants
import android.view.inputmethod.InputMethodManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size as CoilSize
import coil.transform.Transformation
import com.piccio.app.core.di.AppContainer
import com.piccio.app.data.model.ActiveCallState
import com.piccio.app.data.model.CallMode
import com.piccio.app.data.model.CallPhase
import com.piccio.app.data.model.CallType
import com.piccio.app.data.model.ChatMessage
import com.piccio.app.ui.music.MusicJamSheet
import com.piccio.app.ui.theme.PiccioColors
import com.piccio.app.ui.theme.bouncyClick
import com.piccio.app.ui.theme.glassSurface
import io.livekit.android.renderer.TextureViewRenderer
import io.livekit.android.room.Room
import io.livekit.android.room.participant.Participant
import io.livekit.android.room.track.VideoTrack as LkVideoTrack
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import livekit.org.webrtc.EglBase
import livekit.org.webrtc.RendererCommon
import livekit.org.webrtc.SurfaceViewRenderer
import livekit.org.webrtc.VideoTrack

private val IosCallRed = Color(0xFFFF3B30)
private val IosCallGreen = Color(0xFF30D158)
private val GoogleDeclineCoral = Color(0xFFF28B82)
private val GoogleAnswerMint = Color(0xFF81C995)
private val GoogleAnswerGreenIcon = Color(0xFF4CAF6A)
private val GoogleCallBg = Color(0xFF131512)
private val GoogleCallPillBg = Color(0xFF232521)
private val GoogleVoiceSheetBg = Color(0xFF161920)
private val GoogleVoiceActionOffBg = Color(0xFF242934)
private val GoogleVoiceEndRed = Color(0xFFDC2626)

@Composable
fun ActiveCallScreen(
    container: AppContainer,
    onAcceptCall: (CallType) -> Unit = { container.callEngine.acceptIncomingCall() },
    onSwitchToVideo: () -> Unit = { container.callEngine.requestSwitchToVideo() },
    onAcceptVideoRequest: () -> Unit = { container.callEngine.respondToVideoRequest(true) },
    onDeclineVideoRequest: () -> Unit = { container.callEngine.respondToVideoRequest(false) },
    onDeclineAndMessage: (peerUserId: String?, groupId: String?, title: String) -> Unit = { _, _, _ -> },
    onMinimizeToChat: (peerUserId: String?, groupId: String?, title: String) -> Unit = { _, _, _ -> },
    onShowMessage: (String) -> Unit = {},
) {
    val callEngine = container.callEngine
    val callState by callEngine.state.collectAsState()
    val jamState by container.jamEngine.state.collectAsState()
    val localVideoTrack by callEngine.localVideoTrack.collectAsState()
    val remoteVideoTrack by callEngine.remoteVideoTrack.collectAsState()
    val scope = rememberCoroutineScope()
    val callView = LocalView.current
    val callFocusManager = LocalFocusManager.current
    val callKeyboardController = LocalSoftwareKeyboardController.current
    var showMidCallJamSheet by remember { mutableStateOf(false) }

    // Guarantee keyboard is dismissed whenever the call UI is visible (incoming or active)
    LaunchedEffect(callState.phase) {
        callFocusManager.clearFocus(force = true)
        callKeyboardController?.hide()
        runCatching {
            val imm = callView.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(callView.windowToken, 0)
        }
    }

    var liveKitTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        callEngine.liveKitUpdates.collect { liveKitTick++ }
    }

    var peerAvatarUrl by remember(callState.peerUserId) { mutableStateOf<String?>(null) }
    var peerUsername by remember(callState.peerUserId) { mutableStateOf<String?>(null) }
    LaunchedEffect(callState.peerUserId) {
        val peerId = callState.peerUserId
        if (!peerId.isNullOrBlank()) {
            val contact = runCatching { container.db.getContact(peerId) }.getOrNull()
            peerAvatarUrl = contact?.avatarUrl
            peerUsername = contact?.username
        } else {
            peerAvatarUrl = null
            peerUsername = null
        }
    }

    // Authentic Google Phone Material 3 Expressive Incoming Call UI (both Voice & Video)
    if (callState.phase == CallPhase.INCOMING_RINGING) {
        GoogleIncomingCallScreen(
            callState = callState,
            avatarUrl = peerAvatarUrl,
            onAnswer = { onAcceptCall(callState.callType) },
            onDecline = { scope.launch { callEngine.rejectIncomingCall() } },
            onMessage = {
                scope.launch {
                    callEngine.rejectIncomingCall()
                    onDeclineAndMessage(callState.peerUserId, callState.groupId, callState.displayTitle)
                }
            },
        )
        return
    }

    val isAudioCallLayout = callState.mode == CallMode.P2P &&
        callState.callType == CallType.AUDIO &&
        remoteVideoTrack == null

    // Classic Minimal iOS Active / Outgoing Voice Call UI (Blurred DP Backdrop + 3x2 Circular Grid)
    if (isAudioCallLayout) {
        GoogleActiveVoiceCallScreen(
            callState = callState,
            avatarUrl = peerAvatarUrl,
            isJamActive = jamState.active && jamState.isPlaying,
            onSwitchToVideo = onSwitchToVideo,
            onAcceptVideoRequest = onAcceptVideoRequest,
            onDeclineVideoRequest = onDeclineVideoRequest,
            onToggleMute = { callEngine.toggleMute() },
            onToggleSpeaker = { callEngine.toggleSpeaker() },
            onToggleHold = { callEngine.toggleHold() },
            onOpenChat = { onMinimizeToChat(callState.peerUserId, callState.groupId, callState.displayTitle) },
            onOpenMusicJam = { showMidCallJamSheet = true },
            onEndCall = { callEngine.endCall() },
        )
        if (showMidCallJamSheet) {
            MusicJamSheet(
                container = container,
                peerUserId = callState.peerUserId,
                groupId = callState.groupId,
                onDismiss = { showMidCallJamSheet = false },
                onShowMessage = onShowMessage,
            )
        }
        return
    }

    val isLiveVideoSurface = (callState.mode == CallMode.GROUP &&
        callState.phase == CallPhase.CONNECTED &&
        callEngine.liveKitRoom != null) ||
        (callState.mode == CallMode.P2P &&
            callState.callType == CallType.VIDEO &&
            callState.phase == CallPhase.CONNECTED &&
            remoteVideoTrack != null)

    val isRingingVideoPreview = callState.mode == CallMode.P2P &&
        callState.callType == CallType.VIDEO &&
        localVideoTrack != null &&
        (callState.phase == CallPhase.OUTGOING_RINGING || callState.phase == CallPhase.CONNECTING)

    var controlsVisible by remember { mutableStateOf(true) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = callState.phase != CallPhase.INCOMING_RINGING,
            ) {
                controlsVisible = !controlsVisible
            },
    ) {
        // 1. Background / Video Surface
        when {
            callState.mode == CallMode.GROUP &&
                callState.phase == CallPhase.CONNECTED &&
                callEngine.liveKitRoom != null -> {
                IosCallBackdrop(modifier = Modifier.fillMaxSize())
                LiveKitGroupGrid(
                    room = callEngine.liveKitRoom!!,
                    tick = liveKitTick,
                )
            }

            callState.mode == CallMode.P2P &&
                callState.callType == CallType.VIDEO &&
                callState.phase == CallPhase.CONNECTED &&
                remoteVideoTrack != null -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    WebRtcVideoSurface(
                        track = remoteVideoTrack!!,
                        eglContext = callEngine.eglContext,
                        mirror = false,
                        modifier = Modifier.fillMaxSize(),
                    )
                    // Subtle top & bottom gradient scrims so iOS HUD stays legible over video
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(140.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent),
                                ),
                            ),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(180.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                                ),
                            ),
                    )
                    // iOS FaceTime rounded PiP local preview
                    if (callState.isVideoEnabled && localVideoTrack != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .statusBarsPadding()
                                .padding(top = 86.dp, end = 16.dp)
                                .size(width = 104.dp, height = 152.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .border(0.8.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(18.dp)),
                        ) {
                            WebRtcVideoSurface(
                                track = localVideoTrack!!,
                                eglContext = callEngine.eglContext,
                                mirror = callState.isFrontCamera,
                                zOrderMediaOverlay = true,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }

            isRingingVideoPreview -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    WebRtcVideoSurface(
                        track = localVideoTrack!!,
                        eglContext = callEngine.eglContext,
                        mirror = callState.isFrontCamera,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                    )
                }
            }

            else -> IosCallBackdrop(modifier = Modifier.fillMaxSize())
        }

        // 2. Single Clean Top-Centered iOS Identity Header (slides up cleanly with controls over video)
        if (isLiveVideoSurface) {
            AnimatedVisibility(
                visible = controlsVisible,
                enter = slideInVertically(tween(240)) { -it } + fadeIn(tween(200)),
                exit = slideOutVertically(tween(240)) { -it } + fadeOut(tween(180)),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                // Compact centered FaceTime header over live video
                Column(
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(top = 14.dp, start = 20.dp, end = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier
                            .glassSurface(
                                shape = RoundedCornerShape(14.dp),
                                fillColor = Color.Black.copy(alpha = 0.35f),
                                borderWidth = 0.6.dp,
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(11.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (callState.mode == CallMode.GROUP) "SFrame E2EE" else "End-to-end encrypted",
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 11.sp,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = callState.displayTitle,
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    CallDurationText(startedAtMs = callState.startedAtMs, fontSize = 13.5.sp)
                    if (callState.isPeerMuted || callState.isMuted) {
                        Spacer(Modifier.height(6.dp))
                        CallStatusNoticePill(
                            icon = Icons.Rounded.MicOff,
                            text = if (callState.isPeerMuted) "${callState.displayTitle} is muted" else "You are muted",
                            accent = Color(0xFFB5BCC9),
                        )
                    }
                }
            }
        } else {
            // Classic iPhone Call screen: top E2EE caption + large centered avatar + bold 32sp name + status/timer
            IosAudioCallIdentity(
                callState = callState,
                avatarUrl = peerAvatarUrl,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 20.dp, start = 24.dp, end = 24.dp),
            )
        }

        // 3. Minimal Floating iOS Controls at Bottom (WhatsApp-style tap screen to slide under & bring back)
        AnimatedVisibility(
            visible = controlsVisible || callState.phase == CallPhase.INCOMING_RINGING,
            enter = slideInVertically(tween(240)) { it } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(240)) { it } + fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 28.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {},
            ) {
            when {
                callState.phase == CallPhase.INCOMING_RINGING -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        IosCallControlButton(
                            icon = Icons.Rounded.CallEnd,
                            label = "Decline",
                            circleColor = IosCallRed,
                            iconTint = Color.White,
                            buttonSize = 68.dp,
                            useGlass = false,
                            onClick = { scope.launch { callEngine.rejectIncomingCall() } },
                        )
                        IosCallControlButton(
                            icon = if (callState.callType == CallType.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.Call,
                            label = "Accept",
                            circleColor = IosCallGreen,
                            iconTint = Color.White,
                            buttonSize = 68.dp,
                            useGlass = false,
                            onClick = { callEngine.acceptIncomingCall() },
                        )
                    }
                }

                isLiveVideoSurface || callState.callType == CallType.VIDEO || callState.mode == CallMode.GROUP -> {
                    // Sleek compact FaceTime frosted glass pill bar over video
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassSurface(
                                shape = RoundedCornerShape(34.dp),
                                fillColor = Color(0xB818191D),
                                borderWidth = 0.75.dp,
                            )
                            .padding(vertical = 12.dp, horizontal = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IosCallControlButton(
                            icon = if (callState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            label = if (callState.isMuted) "Unmute" else "Mute",
                            isToggledOn = callState.isMuted,
                            buttonSize = 52.dp,
                            onClick = { callEngine.toggleMute() },
                        )
                        IosCallControlButton(
                            icon = if (callState.isSpeakerOn) Icons.AutoMirrored.Rounded.VolumeUp else Icons.Rounded.PhoneInTalk,
                            label = "Speaker",
                            isToggledOn = callState.isSpeakerOn,
                            buttonSize = 52.dp,
                            onClick = { callEngine.toggleSpeaker() },
                        )
                        IosCallControlButton(
                            icon = if (callState.isVideoEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                            label = "Camera",
                            isToggledOn = !callState.isVideoEnabled,
                            buttonSize = 52.dp,
                            onClick = { callEngine.toggleVideo() },
                        )
                        if (callState.isVideoEnabled) {
                            IosCallControlButton(
                                icon = Icons.Rounded.Cameraswitch,
                                label = "Flip",
                                buttonSize = 52.dp,
                                onClick = { callEngine.switchCamera() },
                            )
                        }
                        IosCallControlButton(
                            icon = Icons.Rounded.CallEnd,
                            label = "End",
                            circleColor = IosCallRed,
                            iconTint = Color.White,
                            buttonSize = 52.dp,
                            useGlass = false,
                            onClick = { callEngine.endCall() },
                        )
                    }
                }

                else -> {
                    // Authentic iPhone Audio Call 2-tier layout:
                    // Row 1: Mute | Speaker (large frosted iOS glass circles, flip white when active)
                    // Row 2: Centered iconic red End Call circle
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 36.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            IosCallControlButton(
                                icon = if (callState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                label = if (callState.isMuted) "unmute" else "mute",
                                isToggledOn = callState.isMuted,
                                buttonSize = 66.dp,
                                onClick = { callEngine.toggleMute() },
                            )
                            IosCallControlButton(
                                icon = if (callState.isSpeakerOn) Icons.AutoMirrored.Rounded.VolumeUp else Icons.Rounded.PhoneInTalk,
                                label = "speaker",
                                isToggledOn = callState.isSpeakerOn,
                                buttonSize = 66.dp,
                                onClick = { callEngine.toggleSpeaker() },
                            )
                        }
                        Spacer(Modifier.height(34.dp))
                        IosCallControlButton(
                            icon = Icons.Rounded.CallEnd,
                            label = "end",
                            circleColor = IosCallRed,
                            iconTint = Color.White,
                            buttonSize = 70.dp,
                            useGlass = false,
                            onClick = { callEngine.endCall() },
                        )
                    }
                }
            }
        }
        }
    }
}

/**
 * Authentic Google Phone Material 3 Expressive Incoming Call Screen (Voice & Video):
 * - Full-bleed dark Calling Card backdrop (caller photo with dark scrim if available)
 * - Clean top-centered "Incoming voice/video call" caption + large expressive caller name
 * - Compact "Message" pill above the bottom swipe bar
 * - Iconic horizontal Swipe Pill: Decline (left) <- White Draggable Thumb -> Answer (right)
 */
@Composable
private fun GoogleIncomingCallScreen(
    callState: ActiveCallState,
    avatarUrl: String?,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    onMessage: () -> Unit,
) {
    val isVideo = callState.callType == CallType.VIDEO

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(GoogleCallBg),
    ) {
        // 1. Google Calling Card Full-Bleed Backdrop
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = callState.displayTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0.42f },
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xD6111310),
                                Color(0x88121411),
                                Color(0xCC111310),
                                Color(0xF50E100E),
                            ),
                        ),
                    ),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val grad = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF181B17),
                                Color(0xFF131512),
                                Color(0xFF0E100E),
                            ),
                        )
                        val softGlow = Brush.radialGradient(
                            colors = listOf(Color(0x160A84FF), Color.Transparent),
                            center = Offset(size.width * 0.5f, size.height * 0.25f),
                            radius = size.width * 0.78f,
                        )
                        onDrawBehind {
                            drawRect(grad)
                            drawRect(softGlow)
                        }
                    },
            )
        }

        // 2. Top-Centered Google Phone Expressive Caller Header
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 54.dp, start = 28.dp, end = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = Color(0xFFC2C6BC),
                    modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (isVideo) "Incoming video call" else "Incoming call",
                    color = Color(0xFFC2C6BC),
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Normal,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = callState.displayTitle,
                color = Color(0xFFECEEE8),
                fontSize = 38.sp,
                lineHeight = 44.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (callState.mode == CallMode.GROUP) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Piccio Group Call",
                    color = Color(0xFF9EA39A),
                    fontSize = 14.sp,
                )
            }
        }

        // 3. Bottom Google Phone Message Pill + Horizontal Swipe-to-Answer / Decline Pill
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Compact "Message" pill just above the slider (exact Google Phone layout)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(GoogleCallPillBg.copy(alpha = 0.92f))
                    .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(24.dp))
                    .clickable(onClick = onMessage)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.ChatBubbleOutline,
                    contentDescription = "Message",
                    tint = Color(0xFFDFE3D8),
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Message",
                    color = Color(0xFFDFE3D8),
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            Spacer(Modifier.height(34.dp))

            GoogleIncomingCallSlider(
                isVideo = isVideo,
                onAnswer = onAnswer,
                onDecline = onDecline,
            )
        }
    }
}

/**
 * Authentic Google Phone horizontal swipe pill:
 * - Drag center white squircle right -> Answer
 * - Drag center white squircle left -> Decline
 * - Tap directly on "Answer" or "Decline" also works for effortless one-handed use
 */
@Composable
private fun GoogleIncomingCallSlider(
    isVideo: Boolean,
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val thumbWidthDp = 78.dp
    val thumbHeightDp = 62.dp
    val horizontalInsetPx = remember(density) { with(density) { 8.dp.toPx() } }
    val thumbWidthPx = remember(density) { with(density) { thumbWidthDp.toPx() } }

    var trackWidthPx by remember { mutableFloatStateOf(0f) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var actionTriggered by remember { mutableStateOf(false) }

    val maxTravelPx = ((trackWidthPx - thumbWidthPx) / 2f - horizontalInsetPx).coerceAtLeast(1f)
    val animatedOffsetPx by animateFloatAsState(
        targetValue = dragOffsetPx,
        animationSpec = if (isDragging) {
            spring(stiffness = Spring.StiffnessHigh)
        } else {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        },
        label = "googleCallThumbOffset",
    )

    // Subtle idle horizontal nudge on the white thumb so users immediately recognize it slides
    val nudgeTransition = rememberInfiniteTransition(label = "thumbNudge")
    val idleNudgePx by nudgeTransition.animateFloat(
        initialValue = -3.5f,
        targetValue = 3.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "idleNudge",
    )

    val effectiveOffset = if (isDragging) dragOffsetPx else animatedOffsetPx + if (!actionTriggered) idleNudgePx else 0f
    val progress = (effectiveOffset / maxTravelPx).coerceIn(-1f, 1f)

    // Subtle live color tint on the pill track as you drag left (coral) or right (mint)
    val trackTint = when {
        progress < -0.15f -> GoogleDeclineCoral.copy(alpha = (-progress * 0.24f).coerceAtMost(0.24f))
        progress > 0.15f -> GoogleAnswerMint.copy(alpha = (progress * 0.24f).coerceAtMost(0.24f))
        else -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(78.dp)
            .onSizeChanged { trackWidthPx = it.width.toFloat() }
            .clip(RoundedCornerShape(39.dp))
            .background(GoogleCallPillBg.copy(alpha = 0.94f))
            .background(trackTint)
            .border(0.7.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(39.dp)),
        contentAlignment = Alignment.Center,
    ) {
        // Left "Decline" & Right "Answer" labels (tappable as fallback)
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 26.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(enabled = !actionTriggered) {
                        actionTriggered = true
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        onDecline()
                    }
                    .padding(horizontal = 10.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Decline",
                    color = GoogleDeclineCoral.copy(alpha = (1f - progress.coerceAtLeast(0f) * 0.65f)),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(enabled = !actionTriggered) {
                        actionTriggered = true
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        onAnswer()
                    }
                    .padding(horizontal = 10.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Answer",
                    color = GoogleAnswerMint.copy(alpha = (1f - (-progress).coerceAtLeast(0f) * 0.65f)),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        // Center draggable white Google Phone squircle thumb
        val swipingDecline = progress < -0.22f
        Box(
            modifier = Modifier
                .graphicsLayer {
                    translationX = effectiveOffset
                    val scale = if (isDragging) 1.05f else 1f
                    scaleX = scale
                    scaleY = scale
                }
                .size(width = thumbWidthDp, height = thumbHeightDp)
                .clip(RoundedCornerShape(31.dp))
                .background(Color.White)
                .pointerInput(maxTravelPx) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            if (!actionTriggered) {
                                isDragging = true
                                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                            }
                        },
                        onDragEnd = {
                            if (!actionTriggered) {
                                val ratio = dragOffsetPx / maxTravelPx
                                when {
                                    ratio >= 0.62f -> {
                                        actionTriggered = true
                                        dragOffsetPx = maxTravelPx
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        onAnswer()
                                    }
                                    ratio <= -0.62f -> {
                                        actionTriggered = true
                                        dragOffsetPx = -maxTravelPx
                                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                        onDecline()
                                    }
                                    else -> {
                                        dragOffsetPx = 0f
                                    }
                                }
                            }
                            isDragging = false
                        },
                        onDragCancel = {
                            isDragging = false
                            if (!actionTriggered) dragOffsetPx = 0f
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            if (!actionTriggered) {
                                change.consume()
                                dragOffsetPx = (dragOffsetPx + dragAmount).coerceIn(-maxTravelPx, maxTravelPx)
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = when {
                    swipingDecline -> Icons.Rounded.CallEnd
                    isVideo -> Icons.Rounded.Videocam
                    else -> Icons.Rounded.Call
                },
                contentDescription = if (isVideo) "Swipe to answer video call" else "Swipe to answer call",
                tint = if (swipingDecline) Color(0xFFD93025) else GoogleAnswerGreenIcon,
                modifier = Modifier.size(27.dp),
            )
        }
    }
}

/**
 * Classic Minimal iOS Active / Outgoing Voice Call Screen:
 * - Full-screen soft blurred Contact DP backdrop (works identically on Android 9 through Android 16, zero circular DP!)
 * - Top centered caller Name + live status ("calling…", "ringing…", "on hold", or 00:21)
 * - Authentic 3×2 frosted circular iOS button grid:
 *     Row 1: mute | hold | speaker
 *     Row 2: chat | video | jam
 * - Centered iconic iOS Red End Call circle at bottom
 * - Tap anywhere on screen to smoothly slide controls down/up like WhatsApp
 */
@Composable
private fun GoogleActiveVoiceCallScreen(
    callState: ActiveCallState,
    avatarUrl: String?,
    isJamActive: Boolean,
    onSwitchToVideo: () -> Unit,
    onAcceptVideoRequest: () -> Unit,
    onDeclineVideoRequest: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleHold: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenMusicJam: () -> Unit,
    onEndCall: () -> Unit,
) {
    val context = LocalContext.current
    val anyHold = callState.isOnHold || callState.isPeerOnHold
    var controlsVisible by remember { mutableStateOf(true) }

    val blurredRequest = remember(avatarUrl, context) {
        if (!avatarUrl.isNullOrBlank()) {
            ImageRequest.Builder(context)
                .data(avatarUrl)
                .transformations(IosBlurBackdropTransformation())
                .crossfade(true)
                .build()
        } else null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF201E1C), Color(0xFF151413), Color(0xFF0D0C0C)),
                ),
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                controlsVisible = !controlsVisible
            },
    ) {
        // Full-screen blurred contact DP backdrop (exact iOS Contact Poster blur aesthetic, NO circular DP)
        if (blurredRequest != null) {
            AsyncImage(
                model = blurredRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.50f),
                                Color.Black.copy(alpha = 0.58f),
                                Color.Black.copy(alpha = 0.74f),
                            ),
                        ),
                    ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(54.dp))

            // Classic iOS Centered Name + Calling Status
            Text(
                text = callState.displayTitle,
                fontSize = 35.sp,
                lineHeight = 40.sp,
                fontWeight = FontWeight.Normal,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(6.dp))

            if (anyHold) {
                Text(
                    text = if (callState.isOnHold) "on hold" else "${callState.displayTitle} placed call on hold",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color.White.copy(alpha = 0.70f),
                )
            } else if (callState.phase == CallPhase.CONNECTED) {
                CallDurationText(startedAtMs = callState.startedAtMs, fontSize = 16.5.sp)
            } else {
                val statusLabel = when (callState.phase) {
                    CallPhase.OUTGOING_RINGING ->
                        callState.statusMessage?.lowercase()?.takeIf { it.isNotBlank() } ?: "calling…"
                    CallPhase.CONNECTING -> "connecting…"
                    else -> callState.statusMessage?.lowercase() ?: "calling…"
                }
                Text(
                    text = statusLabel,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color.White.copy(alpha = 0.62f),
                )
            }

            // Compact live notices only when muted or waiting for video permission
            Spacer(Modifier.height(14.dp))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (callState.isPeerMuted) {
                    CallStatusNoticePill(
                        icon = Icons.Rounded.MicOff,
                        text = "${callState.displayTitle} is muted",
                        accent = Color(0xFFD0D6E2),
                    )
                }
                if (callState.isMuted) {
                    CallStatusNoticePill(
                        icon = Icons.Rounded.MicOff,
                        text = "You are muted",
                        accent = Color(0xFFD0D6E2),
                    )
                }
                if (callState.outgoingVideoRequestPending) {
                    CallStatusNoticePill(
                        icon = Icons.Rounded.Videocam,
                        text = "Waiting for ${callState.displayTitle} to accept video…",
                        accent = PiccioColors.IosBlue,
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            // Permission Banner when 2nd user requests Switch to Video
            if (callState.incomingVideoRequest) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 18.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xE6222428))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Videocam, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Switch to video?", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${callState.displayTitle} wants to turn on video",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable(onClick = onDeclineVideoRequest)
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                    ) {
                        Text("Decline", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(PiccioColors.IosBlue)
                            .clickable(onClick = onAcceptVideoRequest)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text("Switch", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Iconic Classic iPhone 3×2 Circular Grid (mute | hold | speaker / chat | video | jam) + Red End Circle
            AnimatedVisibility(
                visible = controlsVisible,
                enter = slideInVertically(tween(240)) { it } + fadeIn(tween(200)),
                exit = slideOutVertically(tween(240)) { it } + fadeOut(tween(180)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 42.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {},
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        IosClassicVoiceButton(
                            icon = if (callState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            label = "mute",
                            isActive = callState.isMuted,
                            onClick = onToggleMute,
                        )
                        IosClassicVoiceButton(
                            icon = Icons.Rounded.Pause,
                            label = "hold",
                            isActive = callState.isOnHold,
                            onClick = onToggleHold,
                        )
                        IosClassicVoiceButton(
                            icon = if (callState.isSpeakerOn) Icons.AutoMirrored.Rounded.VolumeUp else Icons.Rounded.PhoneInTalk,
                            label = "speaker",
                            isActive = callState.isSpeakerOn,
                            onClick = onToggleSpeaker,
                        )
                    }

                    Spacer(Modifier.height(24.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        IosClassicVoiceButton(
                            icon = Icons.AutoMirrored.Rounded.Chat,
                            label = "chat",
                            isActive = false,
                            onClick = onOpenChat,
                        )
                        IosClassicVoiceButton(
                            icon = Icons.Rounded.Videocam,
                            label = if (callState.outgoingVideoRequestPending) "waiting" else "video",
                            isActive = callState.outgoingVideoRequestPending,
                            onClick = onSwitchToVideo,
                        )
                        IosClassicVoiceButton(
                            icon = Icons.Rounded.MusicNote,
                            label = "jam",
                            isActive = isJamActive,
                            onClick = onOpenMusicJam,
                        )
                    }

                    Spacer(Modifier.height(46.dp))

                    // Iconic Classic iOS Red End Call Circle
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .bouncyClick(onClick = onEndCall)
                            .clip(CircleShape)
                            .background(Color(0xFFEB4D3D)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = "End Call",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IosClassicVoiceButton(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(86.dp),
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .bouncyClick(onClick = onClick)
                .clip(CircleShape)
                .background(if (isActive) Color.White else Color.White.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isActive) Color(0xFF141416) else Color.White,
                modifier = Modifier.size(29.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.90f),
            fontSize = 13.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
        )
    }
}

/**
 * Fast, API-independent creamy iOS-style Gaussian-like blur Coil transformation (works on Android 7–16).
 * Downsamples to ~96px and runs 2 separable box-blur passes in <3ms so even Android 9 devices render
 * a silky full-screen blurred contact backdrop with zero GPU stalls.
 */
private class IosBlurBackdropTransformation(private val radius: Int = 7) : Transformation {
    override val cacheKey: String = "ios_call_blur_$radius"

    override suspend fun transform(input: Bitmap, size: CoilSize): Bitmap {
        val targetW = 96
        val targetH = ((input.height.toFloat() / input.width.coerceAtLeast(1)) * targetW).toInt().coerceIn(72, 144)
        val scaled = Bitmap.createScaledBitmap(input, targetW, targetH, true)
        val w = scaled.width
        val h = scaled.height
        val pix = IntArray(w * h)
        val tmp = IntArray(w * h)
        scaled.getPixels(pix, 0, w, 0, 0, w, h)
        scaled.recycle()

        val r = radius.coerceIn(1, 12)
        val div = r * 2 + 1

        repeat(2) {
            // Horizontal pass
            for (y in 0 until h) {
                var rSum = 0; var gSum = 0; var bSum = 0
                val rowOff = y * w
                for (i in -r..r) {
                    val p = pix[rowOff + i.coerceIn(0, w - 1)]
                    rSum += (p shr 16) and 0xFF
                    gSum += (p shr 8) and 0xFF
                    bSum += p and 0xFF
                }
                for (x in 0 until w) {
                    tmp[rowOff + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                    val outP = pix[rowOff + (x - r).coerceIn(0, w - 1)]
                    val inP = pix[rowOff + (x + r + 1).coerceIn(0, w - 1)]
                    rSum += ((inP shr 16) and 0xFF) - ((outP shr 16) and 0xFF)
                    gSum += ((inP shr 8) and 0xFF) - ((outP shr 8) and 0xFF)
                    bSum += (inP and 0xFF) - (outP and 0xFF)
                }
            }
            // Vertical pass
            for (x in 0 until w) {
                var rSum = 0; var gSum = 0; var bSum = 0
                for (i in -r..r) {
                    val p = tmp[i.coerceIn(0, h - 1) * w + x]
                    rSum += (p shr 16) and 0xFF
                    gSum += (p shr 8) and 0xFF
                    bSum += p and 0xFF
                }
                for (y in 0 until h) {
                    pix[y * w + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                    val outP = tmp[(y - r).coerceIn(0, h - 1) * w + x]
                    val inP = tmp[(y + r + 1).coerceIn(0, h - 1) * w + x]
                    rSum += ((inP shr 16) and 0xFF) - ((outP shr 16) and 0xFF)
                    gSum += ((inP shr 8) and 0xFF) - ((outP shr 8) and 0xFF)
                    bSum += (inP and 0xFF) - (outP and 0xFF)
                }
            }
        }

        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pix, 0, w, 0, 0, w, h)
        }
    }
}

@Composable
private fun CallStatusNoticePill(
    icon: ImageVector,
    text: String,
    accent: Color,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xD91A1E27))
            .border(0.7.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = text,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun GoogleVoiceControlPill(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (isActive) Color.White else GoogleVoiceActionOffBg
    val iconColor = if (isActive) Color(0xFF0E1117) else Color.White

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(74.dp),
    ) {
        Box(
            modifier = Modifier
                .size(width = 68.dp, height = 56.dp)
                .bouncyClick(onClick = onClick)
                .clip(RoundedCornerShape(28.dp))
                .background(bg)
                .border(
                    width = 0.6.dp,
                    color = if (isActive) Color.White else Color.White.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(28.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconColor,
                modifier = Modifier.size(25.dp),
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = label,
            color = if (isActive) Color.White else Color(0xFFB5BCC9),
            fontSize = 12.5.sp,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

/**
 * Refined iOS blurred-style dark slate backdrop cached once on GPU.
 */
@Composable
private fun IosCallBackdrop(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(Color(0xFF0A0B0E))
            .drawWithCache {
                val baseGrad = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1A1E26),
                        Color(0xFF101319),
                        Color(0xFF07080B),
                    ),
                )
                val centerHalo = Brush.radialGradient(
                    colors = listOf(Color(0x20FFFFFF), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.28f),
                    radius = size.width * 0.72f,
                )
                val subtleBlueTint = Brush.radialGradient(
                    colors = listOf(Color(0x180A84FF), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.14f),
                    radius = size.width * 0.65f,
                )
                onDrawBehind {
                    drawRect(baseGrad)
                    drawRect(centerHalo)
                    drawRect(subtleBlueTint)
                }
            },
    )
}

@Composable
private fun IosAudioCallIdentity(
    callState: ActiveCallState,
    avatarUrl: String?,
    modifier: Modifier = Modifier,
) {
    val isRinging = callState.phase == CallPhase.OUTGOING_RINGING ||
        callState.phase == CallPhase.INCOMING_RINGING ||
        callState.phase == CallPhase.CONNECTING

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Minimal top E2EE badge
        Row(
            modifier = Modifier
                .glassSurface(
                    shape = RoundedCornerShape(14.dp),
                    fillColor = Color.White.copy(alpha = 0.08f),
                    borderWidth = 0.6.dp,
                )
                .padding(horizontal = 11.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.Lock,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.65f),
                modifier = Modifier.size(12.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = "End-to-end encrypted",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        Spacer(Modifier.height(44.dp))

        // Large frosted iOS contact avatar with subtle GPU breathing halo while ringing
        Box(contentAlignment = Alignment.Center) {
            if (isRinging) {
                val pulseTransition = rememberInfiniteTransition(label = "ringPulse")
                val pulseScale by pulseTransition.animateFloat(
                    initialValue = 1.0f,
                    targetValue = 1.24f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1500, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Restart,
                    ),
                    label = "ringScale",
                )
                val pulseAlpha by pulseTransition.animateFloat(
                    initialValue = 0.28f,
                    targetValue = 0f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1500, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Restart,
                    ),
                    label = "ringAlpha",
                )
                Box(
                    modifier = Modifier
                        .size(112.dp)
                        .graphicsLayer {
                            scaleX = pulseScale
                            scaleY = pulseScale
                            alpha = pulseAlpha
                        }
                        .clip(CircleShape)
                        .border(1.5.dp, Color.White, CircleShape),
                )
            }

            Box(
                modifier = Modifier
                    .size(112.dp)
                    .glassSurface(
                        shape = CircleShape,
                        fillColor = Color.White.copy(alpha = 0.13f),
                        borderWidth = 1.dp,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (!avatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = avatarUrl,
                        contentDescription = callState.displayTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                    )
                } else if (callState.mode == CallMode.GROUP) {
                    Icon(
                        Icons.Rounded.Groups,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(48.dp),
                    )
                } else {
                    Text(
                        text = callState.displayTitle.firstOrNull()?.uppercase() ?: "?",
                        fontSize = 44.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                    )
                }
            }
        }

        Spacer(Modifier.height(22.dp))

        // Bold iOS Contact Name
        Text(
            text = callState.displayTitle,
            fontSize = 31.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            letterSpacing = (-0.5).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(Modifier.height(6.dp))

        // Single clean status / timer line
        if (callState.phase == CallPhase.CONNECTED) {
            CallDurationText(startedAtMs = callState.startedAtMs, fontSize = 16.sp)
        } else {
            val statusLabel = when (callState.phase) {
                CallPhase.INCOMING_RINGING ->
                    if (callState.callType == CallType.VIDEO) "Incoming video call…" else "Incoming voice call…"
                CallPhase.OUTGOING_RINGING ->
                    callState.statusMessage?.takeIf { it.isNotBlank() } ?: "Calling…"
                CallPhase.CONNECTING -> "Connecting…"
                else -> callState.statusMessage ?: "Calling…"
            }
            Text(
                text = statusLabel,
                fontSize = 16.sp,
                color = Color.White.copy(alpha = 0.68f),
            )
        }
    }
}

@Composable
private fun IosCallControlButton(
    icon: ImageVector,
    label: String,
    isToggledOn: Boolean = false,
    circleColor: Color? = null,
    iconTint: Color? = null,
    buttonSize: Dp = 64.dp,
    useGlass: Boolean = true,
    onClick: () -> Unit,
) {
    // Classic iOS call toggle: frosted translucent glass when OFF -> crisp pure White with dark icon when ON!
    val bgColor = circleColor ?: if (isToggledOn) Color.White else Color.White.copy(alpha = 0.16f)
    val fgTint = iconTint ?: if (isToggledOn) Color(0xFF111113) else Color.White

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(buttonSize)
                .bouncyClick(pressedScale = 0.90f, onClick = onClick)
                .let { mod ->
                    if (useGlass && !isToggledOn && circleColor == null) {
                        mod.glassSurface(
                            shape = CircleShape,
                            fillColor = bgColor,
                            borderWidth = 0.75.dp,
                        )
                    } else {
                        mod
                            .clip(CircleShape)
                            .background(bgColor)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fgTint,
                modifier = Modifier.size((buttonSize.value * 0.42f).dp),
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Normal,
        )
    }
}

@Composable
private fun WebRtcVideoSurface(
    track: VideoTrack,
    eglContext: EglBase.Context,
    mirror: Boolean,
    zOrderMediaOverlay: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var rendererRef by remember { mutableStateOf<SurfaceViewRenderer?>(null) }
    DisposableEffect(track) {
        onDispose {
            rendererRef?.let { r ->
                runCatching { track.removeSink(r) }
                runCatching { r.release() }
            }
            rendererRef = null
        }
    }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            SurfaceViewRenderer(ctx).apply {
                init(eglContext, null)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setMirror(mirror)
                setZOrderMediaOverlay(zOrderMediaOverlay)
                track.addSink(this)
                rendererRef = this
            }
        },
        update = { view ->
            view.setMirror(mirror)
        },
    )
}

@Composable
private fun LiveKitGroupGrid(room: Room, tick: Int) {
    val participants = remember(tick, room.remoteParticipants.size) {
        buildList<Participant> {
            add(room.localParticipant)
            addAll(room.remoteParticipants.values)
        }
    }
    val cols = when {
        participants.size <= 1 -> 1
        participants.size <= 4 -> 2
        else -> 3
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(cols),
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = 96.dp, bottom = 124.dp, start = 12.dp, end = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(participants, key = { it.sid.value.ifBlank { it.identity?.value ?: it.hashCode().toString() } }) { p ->
            val videoTrack = p.videoTrackPublications
                .firstOrNull { !it.first.muted && it.second is LkVideoTrack }
                ?.second as? LkVideoTrack
            val name = p.name?.ifBlank { null } ?: p.identity?.value ?: "Participant"
            val isLocal = p == room.localParticipant

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.8f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(PiccioColors.DarkCard)
                    .border(
                        width = if (p.isSpeaking) 2.dp else 0.7.dp,
                        color = if (p.isSpeaking) PiccioColors.IosBlue else Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(18.dp),
                    ),
            ) {
                if (videoTrack != null) {
                    var lkRenderer by remember { mutableStateOf<TextureViewRenderer?>(null) }
                    DisposableEffect(videoTrack) {
                        onDispose {
                            lkRenderer?.let { r ->
                                runCatching { videoTrack.removeRenderer(r) }
                                runCatching { r.release() }
                            }
                        }
                    }
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            TextureViewRenderer(ctx).apply {
                                room.initVideoRenderer(this)
                                videoTrack.addRenderer(this)
                                lkRenderer = this
                            }
                        },
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .glassSurface(
                                    shape = CircleShape,
                                    fillColor = PiccioColors.GlassAvatarNeutral,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                name.firstOrNull()?.uppercase() ?: "?",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (isLocal) "$name (You)" else name,
                        color = Color.White,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (!p.isMicrophoneEnabled) {
                        Icon(
                            Icons.Rounded.MicOff,
                            null,
                            tint = IosCallRed,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Isolated 1-second timer composable so WebRTC video surfaces never recompose every second. */
@Composable
private fun CallDurationText(
    startedAtMs: Long?,
    suffix: String = "",
    fontSize: TextUnit = 14.sp,
) {
    var elapsedSec by remember(startedAtMs) { mutableIntStateOf(0) }
    LaunchedEffect(startedAtMs) {
        if (startedAtMs == null) return@LaunchedEffect
        while (true) {
            elapsedSec = ((System.currentTimeMillis() - startedAtMs) / 1000L).toInt().coerceAtLeast(0)
            delay(1_000L)
        }
    }
    Text(
        text = "${ChatMessage.formatDuration(elapsedSec)}$suffix",
        color = Color.White.copy(alpha = 0.78f),
        fontSize = fontSize,
    )
}
