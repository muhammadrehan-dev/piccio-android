package com.piccio.app.data.repository

import android.content.Context
import android.util.Log
import com.piccio.app.core.config.AppConfig
import com.piccio.app.core.network.ApiClient
import com.piccio.app.core.network.WebSocketClient
import com.piccio.app.core.notifications.CallAudioController
import com.piccio.app.core.notifications.CallForegroundService
import com.piccio.app.core.notifications.CallNotificationManager
import com.piccio.app.core.storage.KeystoreVault
import com.piccio.app.core.storage.PiccioDatabase
import com.piccio.app.data.model.ActiveCallState
import com.piccio.app.data.model.CallLogEntry
import com.piccio.app.data.model.CallMode
import com.piccio.app.data.model.CallOutcome
import com.piccio.app.data.model.CallPhase
import com.piccio.app.data.model.CallType
import com.piccio.app.data.model.ChatMessage
import com.piccio.app.data.model.GroupCallToken
import com.piccio.app.data.model.IceServerConfig
import com.piccio.app.data.model.MessageKind
import com.piccio.app.data.model.MessageStatus
import com.piccio.app.data.model.PiccioJson
import io.livekit.android.AudioOptions
import io.livekit.android.LiveKit
import io.livekit.android.LiveKitOverrides
import io.livekit.android.RoomOptions
import io.livekit.android.audio.NoAudioHandler
import io.livekit.android.e2ee.BaseKeyProvider
import io.livekit.android.e2ee.E2EEOptions
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import io.livekit.android.room.Room
import io.livekit.android.room.track.CameraPosition
import io.livekit.android.room.track.LocalVideoTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import livekit.org.webrtc.AudioSource
import livekit.org.webrtc.AudioTrack
import livekit.org.webrtc.Camera2Enumerator
import livekit.org.webrtc.CameraVideoCapturer
import livekit.org.webrtc.DataChannel
import livekit.org.webrtc.DefaultVideoDecoderFactory
import livekit.org.webrtc.DefaultVideoEncoderFactory
import livekit.org.webrtc.EglBase
import livekit.org.webrtc.IceCandidate
import livekit.org.webrtc.MediaConstraints
import livekit.org.webrtc.MediaStream
import livekit.org.webrtc.PeerConnection
import livekit.org.webrtc.PeerConnectionFactory
import livekit.org.webrtc.RtpReceiver
import livekit.org.webrtc.RtpTransceiver
import livekit.org.webrtc.SdpObserver
import livekit.org.webrtc.SessionDescription
import livekit.org.webrtc.SurfaceTextureHelper
import livekit.org.webrtc.VideoSource
import livekit.org.webrtc.VideoTrack
import livekit.org.webrtc.audio.JavaAudioDeviceModule
import java.nio.ByteBuffer
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Serializable
private data class IceServersResponse(
    @SerialName("ice_servers") val iceServers: List<IceServerConfig> = emptyList(),
)

@Serializable
private data class GroupTokenRequest(
    @SerialName("group_id") val groupId: String,
    @SerialName("call_type") val callType: String,
)

/**
 * Lazy-initialized Native Call Engine:
 * - Zero WebRTC/LiveKit cold-start overhead (native libraries load only when a call begins)
 * - 1:1 P2P WebRTC using LiveKit's bundled `livekit.org.webrtc.*` (zero duplicate AAR classes!)
 * - Multi-party Group Calls using LiveKit Android SDK with SFrame E2EE enabled
 * - Native Android 12+ dual-speaker routing, remote track volume boost (2.8x),
 *   keep-screen-on state for video calls, SDP offer replay on `call.ringing`,
 *   and persistent call history + in-chat call event bubbles
 */
class CallEngine(
    private val context: Context,
    private val apiClient: ApiClient,
    private val ws: WebSocketClient,
    private val db: PiccioDatabase,
    private val vault: KeystoreVault,
    private val audioController: CallAudioController,
    private val notificationManager: CallNotificationManager,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(ActiveCallState())
    val state: StateFlow<ActiveCallState> = _state.asStateFlow()

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<VideoTrack?> = _remoteVideoTrack.asStateFlow()

    private val _liveKitUpdates = MutableSharedFlow<Unit>(extraBufferCapacity = 32)
    val liveKitUpdates: SharedFlow<Unit> = _liveKitUpdates.asSharedFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val errors: SharedFlow<String> = _errors.asSharedFlow()

    private val _keepScreenOn = MutableStateFlow(false)
    val keepScreenOn: StateFlow<Boolean> = _keepScreenOn.asStateFlow()

    @Volatile
    var isAppInForeground: Boolean = true

    private var wsCollectJob: Job? = null
    private var liveKitEventsJob: Job? = null

    // Lazy WebRTC core (allocated only on first P2P call)
    private var eglBaseInstance: EglBase? = null
    private var pcFactory: PeerConnectionFactory? = null

    val eglContext: EglBase.Context
        get() = ensureEglBase().eglBaseContext

    private var peerConnection: PeerConnection? = null
    private var controlDataChannel: DataChannel? = null
    private var localAudioSource: AudioSource? = null
    private val cleanupLock = Any()
    private var localAudioTrack: AudioTrack? = null
    private var remoteAudioTrack: AudioTrack? = null
    private var localVideoSource: VideoSource? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    // Multi-party LiveKit room
    @Volatile
    var liveKitRoom: Room? = null
        private set

    @Volatile
    private var liveKitKeyProvider: BaseKeyProvider? = null

    fun applyRotatedGroupSFrameKey(groupId: String, newKeyB64: String) {
        if (_state.value.mode == CallMode.GROUP && _state.value.groupId == groupId) {
            runCatching { liveKitKeyProvider?.setSharedKey(newKeyB64) }
        }
    }

    // Signaling state
    @Volatile
    private var isCurrentCallIncoming = false

    @Volatile
    private var lastLoggedCallId: String? = null

    @Volatile
    private var outgoingOfferSdp: String? = null

    @Volatile
    private var replayedOfferOnRinging = false

    @Volatile
    private var canSendLocalIce = false

    private val pendingLocalIceFrames = mutableListOf<String>()
    private val sentLocalIceFrames = mutableListOf<String>()
    private val pendingRemoteCandidates = ConcurrentHashMap<String, MutableList<IceCandidate>>()

    fun startListening() {
        wsCollectJob?.cancel()
        wsCollectJob = scope.launch {
            ws.frames.collect { frame ->
                val type = frame["type"]?.jsonPrimitive?.content ?: return@collect
                if (type.startsWith("call.")) {
                    runCatching { handleWsCallFrame(type, frame) }
                        .onFailure { Log.e(TAG, "WS call frame error", it) }
                }
            }
        }
    }

    fun stopListening() {
        wsCollectJob?.cancel()
        wsCollectJob = null
    }

    private fun ensureEglBase(): EglBase {
        eglBaseInstance?.let { return it }
        return EglBase.create().also { eglBaseInstance = it }
    }

    private fun ensurePeerConnectionFactory(): PeerConnectionFactory {
        pcFactory?.let { return it }
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                .createInitializationOptions(),
        )
        val egl = ensureEglBase()
        val adm = JavaAudioDeviceModule.builder(context.applicationContext)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule()
        return PeerConnectionFactory.builder()
            .setAudioDeviceModule(adm)
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
            .createPeerConnectionFactory()
            .also { pcFactory = it }
    }

    // -------------------------------------------------------------------------
    // REST Helpers
    // -------------------------------------------------------------------------

    private suspend fun fetchIceServers(): List<PeerConnection.IceServer> {
        return runCatching {
            val raw = apiClient.getString("/calls/ice-servers")
            val parsed = PiccioJson.decodeFromString(IceServersResponse.serializer(), raw)
            parsed.iceServers.mapNotNull { cfg ->
                if (cfg.urls.isEmpty()) return@mapNotNull null
                val builder = PeerConnection.IceServer.builder(cfg.urls)
                if (!cfg.username.isNullOrBlank()) builder.setUsername(cfg.username)
                if (!cfg.credential.isNullOrBlank()) builder.setPassword(cfg.credential)
                builder.createIceServer()
            }
        }.getOrElse {
            listOf(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer())
        }
    }

    private suspend fun fetchGroupCallToken(groupId: String, callType: CallType): GroupCallToken {
        val body = PiccioJson.encodeToString(
            GroupTokenRequest.serializer(),
            GroupTokenRequest(groupId, callType.wireName),
        )
        val raw = apiClient.postJson("/calls/group-token", body)
        return PiccioJson.decodeFromString(GroupCallToken.serializer(), raw)
    }

    // -------------------------------------------------------------------------
    // 1:1 P2P WebRTC Calls
    // -------------------------------------------------------------------------

    fun startP2PCall(peerUserId: String, peerName: String, callType: CallType) {
        if (_state.value.isActive) return
        scope.launch {
            if (!ws.isConnected) ws.connect()

            val callId = UUID.randomUUID().toString()
            isCurrentCallIncoming = false
            canSendLocalIce = false
            pendingLocalIceFrames.clear()
            sentLocalIceFrames.clear()
            outgoingOfferSdp = null
            replayedOfferOnRinging = false

            val isVideo = callType == CallType.VIDEO
            _keepScreenOn.value = isVideo
            _state.value = ActiveCallState(
                callId = callId,
                mode = CallMode.P2P,
                callType = callType,
                phase = CallPhase.OUTGOING_RINGING,
                peerUserId = peerUserId,
                peerName = peerName,
                isVideoEnabled = isVideo,
                isSpeakerOn = isVideo,
                e2eeEnabled = true,
                statusMessage = "Calling…",
            )
            CallForegroundService.start(context, peerName, isVideo)

            try {
                setupPeerConnection(callId, peerUserId, callType)
                // Create encrypted P2P DataChannel before offer so mute/hold/video-switch control works zero-knowledge
                peerConnection?.let { pc ->
                    val dcInit = DataChannel.Init().apply { ordered = true }
                    pc.createDataChannel("piccio_ctrl", dcInit)?.let { attachControlChannel(it) }
                }
                val offer = createSdpOffer(isVideo)
                setLocalDescription(offer)
                outgoingOfferSdp = offer.description

                ws.sendJson(
                    buildJsonObject {
                        put("type", "call.invite")
                        put("call_id", callId)
                        put("target_user_id", peerUserId)
                        put("group_id", JsonNull)
                        put("call_type", callType.wireName)
                        put("sdp_offer", offer.description)
                    }.toString(),
                )
                flushLocalIce()
            } catch (e: Exception) {
                cleanupCall("Failed to start call: ${e.message}")
            }
        }
    }

    private suspend fun setupPeerConnection(
        callId: String,
        targetUserId: String,
        callType: CallType,
    ) {
        val isVideo = callType == CallType.VIDEO
        audioController.configureForCall(speakerOn = isVideo)
        syncProximitySensor()

        val factory = ensurePeerConnectionFactory()
        val iceServers = fetchIceServers()
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            iceCandidatePoolSize = 4
        }

        val pc = factory.createPeerConnection(
            rtcConfig,
            object : PeerConnection.Observer {
                override fun onIceCandidate(candidate: IceCandidate) {
                    val frame = buildJsonObject {
                        put("type", "call.ice")
                        put("call_id", callId)
                        put("target_user_id", targetUserId)
                        put(
                            "candidate",
                            buildJsonObject {
                                put("candidate", candidate.sdp)
                                put("sdpMid", candidate.sdpMid)
                                put("sdpMLineIndex", candidate.sdpMLineIndex)
                            },
                        )
                    }.toString()
                    synchronized(pendingLocalIceFrames) {
                        if (canSendLocalIce) {
                            sentLocalIceFrames.add(frame)
                            ws.sendJson(frame)
                        } else {
                            pendingLocalIceFrames.add(frame)
                        }
                    }
                }

                override fun onTrack(transceiver: RtpTransceiver?) {
                    val track = transceiver?.receiver?.track() ?: return
                    when (track) {
                        is AudioTrack -> {
                            remoteAudioTrack = track
                            track.setEnabled(!_state.value.isOnHold)
                            // Boost WebRTC Android voice track loudness cleanly
                            runCatching { track.setVolume(2.8) }
                            audioController.setSpeakerphone(_state.value.isSpeakerOn)
                        }

                        is VideoTrack -> {
                            track.setEnabled(true)
                            _remoteVideoTrack.value = track
                        }
                    }
                    markConnected()
                }

                override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                    val track = receiver?.track() ?: return
                    if (track is AudioTrack) {
                        remoteAudioTrack = track
                        track.setEnabled(!_state.value.isOnHold)
                        runCatching { track.setVolume(2.8) }
                    } else if (track is VideoTrack) {
                        track.setEnabled(true)
                        _remoteVideoTrack.value = track
                    }
                }

                override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                    when (newState) {
                        PeerConnection.IceConnectionState.CONNECTED,
                        PeerConnection.IceConnectionState.COMPLETED,
                        -> markConnected()

                        PeerConnection.IceConnectionState.FAILED ->
                            scope.launch { cleanupCall("Call connection failed (ICE)") }

                        else -> Unit
                    }
                }

                override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                    when (newState) {
                        PeerConnection.PeerConnectionState.CONNECTED -> markConnected()
                        PeerConnection.PeerConnectionState.FAILED ->
                            scope.launch { cleanupCall("Call disconnected") }

                        else -> Unit
                    }
                }

                override fun onSignalingChange(p0: PeerConnection.SignalingState?) = Unit
                override fun onIceConnectionReceivingChange(p0: Boolean) = Unit
                override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) = Unit
                override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) = Unit
                override fun onAddStream(p0: MediaStream?) = Unit
                override fun onRemoveStream(p0: MediaStream?) = Unit
                override fun onDataChannel(dc: DataChannel?) {
                    if (dc != null && dc.label() == "piccio_ctrl") {
                        attachControlChannel(dc)
                    }
                }
                override fun onRenegotiationNeeded() = Unit
            },
        ) ?: error("Could not create RTCPeerConnection")

        peerConnection = pc

        val audioConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
        }
        val aSource = factory.createAudioSource(audioConstraints)
        val aTrack = factory.createAudioTrack("piccio_audio_$callId", aSource).apply {
            setEnabled(true)
        }
        localAudioSource = aSource
        localAudioTrack = aTrack
        pc.addTrack(aTrack, listOf("piccio_stream_$callId"))

        if (isVideo) {
            startLocalVideoCapturer(factory, pc, callId)
        }

        // Re-apply audio routing after capture starts (Android resets audio route on open)
        audioController.setSpeakerphone(_state.value.isSpeakerOn)
        scope.launch {
            delay(300L)
            if (_state.value.isActive) {
                audioController.setSpeakerphone(_state.value.isSpeakerOn)
            }
        }
    }

    private fun startLocalVideoCapturer(
        factory: PeerConnectionFactory,
        pc: PeerConnection,
        callId: String,
    ) {
        val enumerator = Camera2Enumerator(context.applicationContext)
        val deviceName = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            ?: enumerator.deviceNames.firstOrNull()
            ?: return
        val capturer = enumerator.createCapturer(deviceName, null) ?: return
        val texHelper = SurfaceTextureHelper.create("PiccioCapture", ensureEglBase().eglBaseContext)
        val vSource = factory.createVideoSource(capturer.isScreencast)
        capturer.initialize(texHelper, context.applicationContext, vSource.capturerObserver)
        capturer.startCapture(640, 480, 24)

        val vTrack = factory.createVideoTrack("piccio_video_$callId", vSource).apply {
            setEnabled(true)
        }
        videoCapturer = capturer
        surfaceTextureHelper = texHelper
        localVideoSource = vSource
        _localVideoTrack.value = vTrack
        pc.addTrack(vTrack, listOf("piccio_stream_$callId"))
    }

    private fun syncProximitySensor(s: ActiveCallState = _state.value) {
        val useProximity = s.isActive &&
            (s.phase == CallPhase.OUTGOING_RINGING ||
                s.phase == CallPhase.CONNECTING ||
                s.phase == CallPhase.CONNECTED) &&
            s.callType == CallType.AUDIO &&
            !s.isVideoEnabled &&
            !s.isSpeakerOn &&
            !audioController.hasExternalHeadsetConnected()
        audioController.updateProximityScreenOff(useProximity)
    }

    private fun markConnected() {
        val cur = _state.value
        if (!cur.isActive) return
        audioController.stopTones()
        val updated = cur.copy(
            phase = CallPhase.CONNECTED,
            startedAtMs = cur.startedAtMs ?: System.currentTimeMillis(),
            statusMessage = "Connected (DTLS-SRTP)",
        )
        _state.value = updated
        syncProximitySensor(updated)
    }

    private fun flushLocalIce() {
        synchronized(pendingLocalIceFrames) {
            canSendLocalIce = true
            for (frame in pendingLocalIceFrames) {
                sentLocalIceFrames.add(frame)
                ws.sendJson(frame)
            }
            pendingLocalIceFrames.clear()
        }
    }

    // -------------------------------------------------------------------------
    // Multi-Party Group Calls (LiveKit SFU + SFrame E2EE)
    // -------------------------------------------------------------------------

    fun startOrJoinGroupCall(
        groupId: String,
        groupName: String,
        callType: CallType,
        sendInvite: Boolean = true,
        existingCallId: String? = null,
    ) {
        if (_state.value.isActive && _state.value.phase != CallPhase.INCOMING_RINGING) return
        scope.launch {
            if (!ws.isConnected) ws.connect()
            val callId = existingCallId ?: UUID.randomUUID().toString()
            if (sendInvite) isCurrentCallIncoming = false

            val isVideo = callType == CallType.VIDEO
            _keepScreenOn.value = isVideo
            audioController.configureForCall(speakerOn = isVideo)
        syncProximitySensor()

            _state.value = ActiveCallState(
                callId = callId,
                mode = CallMode.GROUP,
                callType = callType,
                phase = CallPhase.CONNECTING,
                groupId = groupId,
                groupName = groupName,
                isVideoEnabled = isVideo,
                isSpeakerOn = isVideo,
                e2eeEnabled = true,
                statusMessage = "Connecting to encrypted room…",
            )
            CallForegroundService.start(context, groupName, isVideo)

            try {
                val tokenInfo = fetchGroupCallToken(groupId, callType)
                val sframeKey = db.getOrCreateGroupSFrameKey(groupId)
                val keyProvider = BaseKeyProvider(enableSharedKey = true).apply {
                    setSharedKey(sframeKey)
                }
                liveKitKeyProvider = keyProvider
                val room = LiveKit.create(
                    appContext = context.applicationContext,
                    options = RoomOptions(
                        adaptiveStream = true,
                        dynacast = true,
                        e2eeOptions = E2EEOptions(keyProvider = keyProvider),
                    ),
                    overrides = LiveKitOverrides(
                        audioOptions = AudioOptions(
                            audioHandler = NoAudioHandler(),
                        ),
                    ),
                )
                liveKitRoom = room

                liveKitEventsJob?.cancel()
                liveKitEventsJob = scope.launch {
                    room.events.collect { event ->
                        _liveKitUpdates.tryEmit(Unit)
                        if (event is RoomEvent.Disconnected) {
                            cleanupCall()
                        }
                    }
                }

                val targetUrl = normalizeLiveKitUrl(tokenInfo.livekitUrl)
                audioController.configureForCall(speakerOn = isVideo)
                room.connect(targetUrl, tokenInfo.token)
                room.localParticipant.setMicrophoneEnabled(true)
                room.localParticipant.setCameraEnabled(isVideo)
                audioController.setSpeakerphone(_state.value.isSpeakerOn && !audioController.hasExternalHeadsetConnected())
                scope.launch {
                    delay(350L)
                    if (_state.value.isActive && !audioController.hasExternalHeadsetConnected()) {
                        audioController.setSpeakerphone(_state.value.isSpeakerOn)
                    }
                }

                if (sendInvite) {
                    ws.sendJson(
                        buildJsonObject {
                            put("type", "call.invite")
                            put("call_id", callId)
                            put("target_user_id", JsonNull)
                            put("group_id", groupId)
                            put("call_type", callType.wireName)
                            put("sdp_offer", JsonNull)
                        }.toString(),
                    )
                }

                val connected = _state.value.copy(
                    phase = CallPhase.CONNECTED,
                    startedAtMs = System.currentTimeMillis(),
                    statusMessage = "Group E2EE (SFrame) active",
                )
                _state.value = connected
                syncProximitySensor(connected)
                _liveKitUpdates.tryEmit(Unit)
            } catch (e: Exception) {
                cleanupCall("Group call failed: ${e.message}")
            }
        }
    }

    private fun normalizeLiveKitUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() ||
            trimmed.startsWith("ws://127.0.0.1") ||
            trimmed.startsWith("ws://localhost")
        ) {
            return AppConfig.DEFAULT_LIVEKIT_URL
        }
        return trimmed
    }

    // -------------------------------------------------------------------------
    // Incoming Call Accept / Reject / End
    // -------------------------------------------------------------------------

    suspend fun registerIncomingCallFromPush(
        callId: String,
        callerUserId: String,
        callType: CallType,
        groupId: String?,
        callerName: String? = null,
    ) {
        if (_state.value.isActive && _state.value.callId == callId) return
        if (!ws.isConnected) ws.connect()

        val isGroup = !groupId.isNullOrBlank()
        isCurrentCallIncoming = true
        val contact = db.getContact(callerUserId)
        val group = if (isGroup) db.getGroup(groupId!!) else null

        _state.value = ActiveCallState(
            callId = callId,
            mode = if (isGroup) CallMode.GROUP else CallMode.P2P,
            callType = callType,
            phase = CallPhase.INCOMING_RINGING,
            peerUserId = callerUserId,
            peerName = callerName ?: contact?.bestName ?: "Incoming Call",
            groupId = groupId,
            groupName = group?.name ?: "Group Call",
            isVideoEnabled = callType == CallType.VIDEO,
            isSpeakerOn = callType == CallType.VIDEO,
            statusMessage = "Incoming ${callType.wireName} call…",
        )
        notificationManager.dismissIncomingCallNotification()
        audioController.startIncomingRingtone()

        ws.sendJson(
            buildJsonObject {
                put("type", "call.ringing")
                put("call_id", callId)
                put("target_user_id", callerUserId)
            }.toString(),
        )
    }

    fun acceptIncomingCall() {
        val cur = _state.value
        if (cur.phase != CallPhase.INCOMING_RINGING) return
        audioController.stopTones()
        notificationManager.dismissIncomingCallNotification()

        if (cur.mode == CallMode.GROUP && cur.groupId != null) {
            startOrJoinGroupCall(
                groupId = cur.groupId,
                groupName = cur.groupName ?: "Group Call",
                callType = cur.callType,
                sendInvite = false,
                existingCallId = cur.callId,
            )
            return
        }

        val callId = cur.callId ?: return
        val peerId = cur.peerUserId ?: return
        val offerSdp = cur.pendingOfferSdp

        scope.launch {
            if (!ws.isConnected) ws.connect()
            canSendLocalIce = false
            pendingLocalIceFrames.clear()
            sentLocalIceFrames.clear()

            val isVideo = cur.callType == CallType.VIDEO
            _keepScreenOn.value = isVideo
            _state.value = cur.copy(phase = CallPhase.CONNECTING, statusMessage = "Connecting…")
            CallForegroundService.start(context, cur.displayTitle, isVideo)

            try {
                setupPeerConnection(callId, peerId, cur.callType)
                if (!offerSdp.isNullOrBlank()) {
                    completeP2PAnswer(callId, peerId, offerSdp)
                } else {
                    // Request SDP offer replay from caller after FCM cold wake-up
                    ws.sendJson(
                        buildJsonObject {
                            put("type", "call.ringing")
                            put("call_id", callId)
                            put("target_user_id", peerId)
                        }.toString(),
                    )
                }
            } catch (e: Exception) {
                cleanupCall("Could not accept call: ${e.message}")
            }
        }
    }

    private suspend fun completeP2PAnswer(callId: String, peerId: String, offerSdp: String) {
        val pc = peerConnection ?: return
        setRemoteDescription(SessionDescription(SessionDescription.Type.OFFER, offerSdp))

        pendingRemoteCandidates.remove(callId)?.forEach { cand ->
            runCatching { pc.addIceCandidate(cand) }
        }

        val answer = createSdpAnswer(_state.value.callType == CallType.VIDEO)
        setLocalDescription(answer)

        ws.sendJson(
            buildJsonObject {
                put("type", "call.accept")
                put("call_id", callId)
                put("target_user_id", peerId)
                put("sdp_answer", answer.description)
            }.toString(),
        )
        flushLocalIce()
    }

    suspend fun rejectIncomingCall(reason: String = "declined") {
        val cur = _state.value
        audioController.stopTones()
        notificationManager.dismissIncomingCallNotification()
        recordCallHistory(CallOutcome.REJECTED)
        if (cur.callId != null && cur.peerUserId != null) {
            ws.sendJson(
                buildJsonObject {
                    put("type", "call.reject")
                    put("call_id", cur.callId)
                    put("target_user_id", cur.peerUserId)
                    put("reason", reason)
                }.toString(),
            )
        }
        cleanupCall()
    }

    fun endCall() {
        scope.launch {
            val cur = _state.value
            notificationManager.dismissIncomingCallNotification()
            if (cur.callId != null) {
                val outcome = when {
                    isCurrentCallIncoming && cur.startedAtMs != null -> CallOutcome.INCOMING
                    isCurrentCallIncoming -> CallOutcome.MISSED
                    else -> CallOutcome.OUTGOING
                }
                recordCallHistory(outcome)
                ws.sendJson(
                    buildJsonObject {
                        put("type", "call.end")
                        put("call_id", cur.callId)
                        if (cur.peerUserId != null) put("target_user_id", cur.peerUserId)
                        else put("target_user_id", JsonNull)
                        if (cur.groupId != null) put("group_id", cur.groupId)
                        else put("group_id", JsonNull)
                    }.toString(),
                )
            }
            cleanupCall()
        }
    }

    // -------------------------------------------------------------------------
    // In-Call Controls
    // -------------------------------------------------------------------------

    private fun attachControlChannel(dc: DataChannel) {
        controlDataChannel = dc
        dc.registerObserver(
            object : DataChannel.Observer {
                override fun onBufferedAmountChange(previousAmount: Long) = Unit

                override fun onStateChange() {
                    if (dc.state() == DataChannel.State.OPEN) {
                        val cur = _state.value
                        if (cur.isMuted) sendControlJson("""{"ctrl":"mute","muted":true}""")
                        if (cur.isOnHold) sendControlJson("""{"ctrl":"hold","held":true}""")
                    }
                }

                override fun onMessage(buffer: DataChannel.Buffer) {
                    val data = buffer.data ?: return
                    val bytes = ByteArray(data.remaining())
                    data.get(bytes)
                    val text = bytes.toString(Charsets.UTF_8)
                    scope.launch { handleControlMessage(text) }
                }
            },
        )
    }

    private fun sendControlJson(json: String): Boolean {
        val dc = controlDataChannel ?: return false
        if (dc.state() != DataChannel.State.OPEN) return false
        return runCatching {
            val buf = DataChannel.Buffer(ByteBuffer.wrap(json.toByteArray(Charsets.UTF_8)), false)
            dc.send(buf)
        }.getOrDefault(false)
    }

    private fun handleControlMessage(raw: String) {
        val obj = runCatching { PiccioJson.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return
        val ctrl = obj["ctrl"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: return
        val cur = _state.value
        if (!cur.isActive) return

        when (ctrl) {
            "mute" -> {
                val muted = obj["muted"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false
                _state.value = cur.copy(isPeerMuted = muted)
            }

            "hold" -> {
                val held = obj["held"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false
                _state.value = cur.copy(isPeerOnHold = held)
            }

            "video.request" -> {
                if (cur.callType == CallType.AUDIO) {
                    _state.value = cur.copy(incomingVideoRequest = true)
                }
            }

            "video.accept" -> {
                if (cur.outgoingVideoRequestPending || cur.callType == CallType.AUDIO) {
                    _state.value = cur.copy(outgoingVideoRequestPending = false)
                    performP2PVideoUpgradeOffer()
                }
            }

            "video.decline" -> {
                _state.value = cur.copy(outgoingVideoRequestPending = false)
                _errors.tryEmit("${cur.displayTitle} declined switching to video")
            }
        }
    }

    fun toggleMute() {
        val cur = _state.value
        val next = !cur.isMuted
        val micAllowed = !next && !cur.isOnHold
        if (cur.mode == CallMode.GROUP) {
            scope.launch { liveKitRoom?.localParticipant?.setMicrophoneEnabled(micAllowed) }
        } else {
            localAudioTrack?.setEnabled(micAllowed)
            sendControlJson("""{"ctrl":"mute","muted":$next}""")
        }
        _state.value = cur.copy(isMuted = next)
    }

    fun toggleHold() {
        val cur = _state.value
        if (!cur.isActive) return
        val nextHold = !cur.isOnHold
        val micAllowed = !cur.isMuted && !nextHold
        if (cur.mode == CallMode.GROUP) {
            scope.launch { liveKitRoom?.localParticipant?.setMicrophoneEnabled(micAllowed) }
        } else {
            localAudioTrack?.setEnabled(micAllowed)
            remoteAudioTrack?.setEnabled(!nextHold)
            sendControlJson("""{"ctrl":"hold","held":$nextHold}""")
        }
        _state.value = cur.copy(isOnHold = nextHold)
    }

    /**
     * Requests permission from the 2nd user over encrypted P2P DataChannel before
     * upgrading a live 1:1 voice call to video.
     */
    fun requestSwitchToVideo() {
        val cur = _state.value
        if (!cur.isActive || cur.callType == CallType.VIDEO) return
        if (cur.mode == CallMode.GROUP) {
            scope.launch {
                _keepScreenOn.value = true
                audioController.updateProximityScreenOff(false)
                audioController.setSpeakerphone(true)
                runCatching { liveKitRoom?.localParticipant?.setCameraEnabled(true) }
                _state.value = cur.copy(
                    callType = CallType.VIDEO,
                    isVideoEnabled = true,
                    isSpeakerOn = true,
                )
            }
            return
        }
        if (cur.phase != CallPhase.CONNECTED) {
            _errors.tryEmit("Wait for call to connect before switching to video")
            return
        }
        if (cur.outgoingVideoRequestPending) return

        val sent = sendControlJson("""{"ctrl":"video.request"}""")
        if (sent) {
            _state.value = cur.copy(outgoingVideoRequestPending = true)
        } else {
            // Fallback if peer is on an older client without DataChannel
            performP2PVideoUpgradeOffer()
        }
    }

    fun respondToVideoRequest(accept: Boolean) {
        val cur = _state.value
        if (!cur.isActive || !cur.incomingVideoRequest) return
        if (!accept) {
            _state.value = cur.copy(incomingVideoRequest = false)
            sendControlJson("""{"ctrl":"video.decline"}""")
            return
        }
        scope.launch {
            _keepScreenOn.value = true
            audioController.updateProximityScreenOff(false)
            audioController.setSpeakerphone(true)
            _state.value = cur.copy(
                incomingVideoRequest = false,
                callType = CallType.VIDEO,
                isVideoEnabled = true,
                isSpeakerOn = true,
            )
            val pc = peerConnection
            val callId = cur.callId
            if (pc != null && callId != null && videoCapturer == null) {
                runCatching {
                    val factory = ensurePeerConnectionFactory()
                    startLocalVideoCapturer(factory, pc, callId)
                }
            }
            sendControlJson("""{"ctrl":"video.accept"}""")
        }
    }

    private fun performP2PVideoUpgradeOffer() {
        val cur = _state.value
        if (!cur.isActive) return
        scope.launch {
            val pc = peerConnection ?: return@launch
            val callId = cur.callId ?: return@launch
            val peerId = cur.peerUserId ?: return@launch
            _keepScreenOn.value = true
            audioController.setSpeakerphone(true)
            _state.value = cur.copy(
                callType = CallType.VIDEO,
                isVideoEnabled = true,
                isSpeakerOn = true,
                outgoingVideoRequestPending = false,
            )
            runCatching {
                val factory = ensurePeerConnectionFactory()
                if (videoCapturer == null) {
                    startLocalVideoCapturer(factory, pc, callId)
                } else {
                    _localVideoTrack.value?.setEnabled(true)
                }
                val offer = createSdpOffer(isVideo = true)
                setLocalDescription(offer)
                outgoingOfferSdp = offer.description
                ws.sendJson(
                    buildJsonObject {
                        put("type", "call.invite")
                        put("call_id", callId)
                        put("target_user_id", peerId)
                        put("group_id", JsonNull)
                        put("call_type", CallType.VIDEO.wireName)
                        put("sdp_offer", offer.description)
                    }.toString(),
                )
            }.onFailure { err ->
                _errors.tryEmit("Could not switch to video: ${err.message}")
            }
        }
    }

    fun toggleSpeaker() {
        val next = !_state.value.isSpeakerOn
        audioController.setSpeakerphone(next)
        val updated = _state.value.copy(isSpeakerOn = next)
        _state.value = updated
        syncProximitySensor(updated)
    }

    fun toggleVideo() {
        val next = !_state.value.isVideoEnabled
        if (_state.value.mode == CallMode.GROUP) {
            scope.launch { liveKitRoom?.localParticipant?.setCameraEnabled(next) }
        } else {
            _localVideoTrack.value?.setEnabled(next)
        }
        _keepScreenOn.value = next
        val updated = _state.value.copy(isVideoEnabled = next)
        _state.value = updated
        syncProximitySensor(updated)
    }

    fun switchCamera() {
        val nextFront = !_state.value.isFrontCamera
        if (_state.value.mode == CallMode.GROUP) {
            val track = liveKitRoom?.localParticipant?.videoTrackPublications
                ?.firstOrNull()?.second as? LocalVideoTrack
            track?.switchCamera(position = if (nextFront) CameraPosition.FRONT else CameraPosition.BACK)
        } else {
            videoCapturer?.switchCamera(null)
        }
        _state.value = _state.value.copy(isFrontCamera = nextFront)
    }

    // -------------------------------------------------------------------------
    // WS Signaling Handler
    // -------------------------------------------------------------------------

    private suspend fun handleWsCallFrame(type: String, frame: JsonObject) {
        val callId = frame["call_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
        when (type) {
            "call.screenshare" -> {
                val cur = _state.value
                if (cur.isActive && (callId == null || cur.callId == callId)) {
                    val active = frame["active"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content?.toBooleanStrictOrNull() == true
                    _state.value = cur.copy(
                        isPeerScreenSharing = active,
                        statusMessage = if (active) "Screen sharing active" else cur.statusMessage,
                    )
                }
            }

            "call.invite" -> {
                val fromUserId = frame["from_user_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
                    ?: frame["caller_user_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
                    ?: frame["sender_user_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
                    ?: frame["user_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
                    ?: ""
                val groupId = frame["group_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
                val callType = CallType.fromString(
                    frame["call_type"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content,
                )
                val sdpOffer = frame["sdp_offer"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content

                val cur = _state.value
                // In-call renegotiation (e.g. peer upgraded live 1:1 audio call to video)
                if (cur.isActive && cur.callId == callId && cur.phase == CallPhase.CONNECTED &&
                    !sdpOffer.isNullOrBlank() && callId != null && fromUserId.isNotBlank()
                ) {
                    if (callType == CallType.VIDEO) {
                        _keepScreenOn.value = true
                        audioController.updateProximityScreenOff(false)
                        audioController.setSpeakerphone(true)
                        _state.value = cur.copy(
                            callType = CallType.VIDEO,
                            isSpeakerOn = true,
                            pendingOfferSdp = sdpOffer,
                        )
                    }
                    runCatching { completeP2PAnswer(callId, fromUserId, sdpOffer) }
                    return
                }
                if (cur.isActive && cur.callId == callId && cur.phase == CallPhase.CONNECTING &&
                    !sdpOffer.isNullOrBlank() && callId != null && fromUserId.isNotBlank()
                ) {
                    _state.value = cur.copy(pendingOfferSdp = sdpOffer)
                    completeP2PAnswer(callId, fromUserId, sdpOffer)
                    return
                }
                if (cur.isActive && cur.callId == callId && cur.phase == CallPhase.INCOMING_RINGING &&
                    !sdpOffer.isNullOrBlank()
                ) {
                    _state.value = cur.copy(pendingOfferSdp = sdpOffer)
                    return
                }
                if (cur.isActive && cur.callId != callId) {
                    if (callId != null && fromUserId.isNotBlank()) {
                        ws.sendJson(
                            buildJsonObject {
                                put("type", "call.reject")
                                put("call_id", callId)
                                put("target_user_id", fromUserId)
                                put("reason", "busy")
                            }.toString(),
                        )
                    }
                    return
                }

                val isGroup = !groupId.isNullOrBlank()
                isCurrentCallIncoming = true
                val contact = db.getContact(fromUserId)
                val group = if (isGroup) db.getGroup(groupId!!) else null
                val title = group?.name ?: contact?.bestName ?: "Incoming Call"

                _state.value = ActiveCallState(
                    callId = callId,
                    mode = if (isGroup) CallMode.GROUP else CallMode.P2P,
                    callType = callType,
                    phase = CallPhase.INCOMING_RINGING,
                    peerUserId = fromUserId,
                    peerName = contact?.bestName ?: "Incoming Call",
                    groupId = groupId,
                    groupName = group?.name ?: "Group Call",
                    isVideoEnabled = callType == CallType.VIDEO,
                    isSpeakerOn = callType == CallType.VIDEO,
                    pendingOfferSdp = sdpOffer,
                    statusMessage = "Incoming ${callType.wireName} call…",
                )
                if (isAppInForeground) {
                    audioController.startIncomingRingtone()
                } else if (callId != null) {
                    notificationManager.showIncomingCallNotification(
                        callId = callId,
                        callerName = title,
                        callerUserId = fromUserId,
                        callType = callType,
                        groupId = groupId,
                    )
                }

                if (callId != null && fromUserId.isNotBlank()) {
                    ws.sendJson(
                        buildJsonObject {
                            put("type", "call.ringing")
                            put("call_id", callId)
                            put("target_user_id", fromUserId)
                        }.toString(),
                    )
                }
            }

            "call.ringing" -> {
                val cur = _state.value
                if (cur.callId == callId && cur.phase == CallPhase.OUTGOING_RINGING) {
                    _state.value = cur.copy(statusMessage = "Ringing…")
                    audioController.startOutgoingRingback()
                    if (!replayedOfferOnRinging &&
                        cur.mode == CallMode.P2P &&
                        !outgoingOfferSdp.isNullOrBlank() &&
                        cur.peerUserId != null
                    ) {
                        replayedOfferOnRinging = true
                        ws.sendJson(
                            buildJsonObject {
                                put("type", "call.invite")
                                put("call_id", callId)
                                put("target_user_id", cur.peerUserId)
                                put("group_id", JsonNull)
                                put("call_type", cur.callType.wireName)
                                put("sdp_offer", outgoingOfferSdp)
                            }.toString(),
                        )
                        synchronized(pendingLocalIceFrames) {
                            sentLocalIceFrames.forEach { ws.sendJson(it) }
                        }
                    }
                }
            }

            "call.accept" -> {
                val pc = peerConnection
                if (_state.value.callId == callId && pc != null) {
                    val sdpAnswer = frame["sdp_answer"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
                    if (!sdpAnswer.isNullOrBlank()) {
                        setRemoteDescription(SessionDescription(SessionDescription.Type.ANSWER, sdpAnswer))
                        pendingRemoteCandidates.remove(callId)?.forEach { cand ->
                            runCatching { pc.addIceCandidate(cand) }
                        }
                        markConnected()
                    }
                }
            }

            "call.ice" -> {
                if (callId == null) return
                val candObj = frame["candidate"]?.takeIf { it is JsonObject }?.jsonObject ?: return
                val sdp = candObj["candidate"]?.jsonPrimitive?.content ?: return
                val sdpMid = candObj["sdpMid"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: ""
                val sdpMLineIndex = candObj["sdpMLineIndex"]?.jsonPrimitive?.intOrNull ?: 0
                val ice = IceCandidate(sdpMid, sdpMLineIndex, sdp)
                val pc = peerConnection
                if (_state.value.callId == callId && pc != null && pc.remoteDescription != null) {
                    runCatching { pc.addIceCandidate(ice) }
                } else {
                    pendingRemoteCandidates.getOrPut(callId) { mutableListOf() }.add(ice)
                }
            }

            "call.reject" -> {
                if (_state.value.callId == callId) {
                    val reason = frame["reason"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: "declined"
                    recordCallHistory(CallOutcome.REJECTED)
                    cleanupCall("Call $reason")
                }
            }

            "call.end" -> {
                if (_state.value.callId == callId) {
                    val cur = _state.value
                    val outcome = when {
                        isCurrentCallIncoming && cur.startedAtMs != null -> CallOutcome.INCOMING
                        isCurrentCallIncoming -> CallOutcome.MISSED
                        else -> CallOutcome.OUTGOING
                    }
                    recordCallHistory(outcome)
                    cleanupCall("Call ended")
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Call History & Cleanup
    // -------------------------------------------------------------------------

    private suspend fun recordCallHistory(outcome: CallOutcome) {
        runCatching {
            val cur = _state.value
            val callId = cur.callId ?: return
            if (lastLoggedCallId == callId) return
            lastLoggedCallId = callId

            val isGroup = cur.mode == CallMode.GROUP && cur.groupId != null
            val convId = when {
                isGroup -> ChatMessage.groupConversationId(cur.groupId!!)
                !cur.peerUserId.isNullOrBlank() -> ChatMessage.dmConversationId(cur.peerUserId)
                else -> return
            }

            val durationSec = cur.startedAtMs?.let {
                ((System.currentTimeMillis() - it) / 1000L).toInt().coerceIn(0, 86400)
            } ?: 0
            val nowMs = System.currentTimeMillis()

            db.saveCallLog(
                CallLogEntry(
                    id = callId,
                    conversationId = convId,
                    isGroup = isGroup,
                    peerUserId = cur.peerUserId,
                    groupId = cur.groupId,
                    title = cur.displayTitle,
                    callType = cur.callType,
                    outcome = outcome,
                    durationSeconds = durationSec,
                    createdAtMs = nowMs,
                ),
            )

            val me = vault.currentUser
            val isOutgoing = !isCurrentCallIncoming
            val latestTs = db.getLatestMessageTimestampMs(convId)
            val safeTs = if (latestTs != null && nowMs <= latestTs) latestTs + 1L else nowMs

            val callJson = buildJsonObject {
                put("call_id", callId)
                put("outcome", outcome.wireName)
                put("call_type", cur.callType.wireName)
                put("duration_seconds", durationSec)
            }.toString()

            db.saveMessage(
                ChatMessage(
                    id = "call:$callId",
                    clientMsgId = "call:$callId",
                    conversationId = convId,
                    senderUserId = if (isOutgoing) (me?.id ?: "me") else (cur.peerUserId ?: "peer"),
                    recipientUserId = if (isOutgoing) cur.peerUserId else (me?.id ?: "me"),
                    groupId = cur.groupId,
                    kind = MessageKind.CALL,
                    text = callJson,
                    status = MessageStatus.READ,
                    isOutgoing = isOutgoing,
                    createdAtMs = safeTs,
                ),
                incrementUnread = outcome == CallOutcome.MISSED,
                fallbackTitle = cur.displayTitle,
            )
        }.onFailure {
            Log.e(TAG, "Failed to record call history", it)
        }
    }

    private fun cleanupCall(error: String? = null) {
        val pcToDispose: PeerConnection?
        val dcToClose: DataChannel?
        val capToDispose: CameraVideoCapturer?
        val texToDispose: SurfaceTextureHelper?
        val vSourceToDispose: VideoSource?
        val aSourceToDispose: AudioSource?
        val aTrackToDispose: AudioTrack?
        val lkRoomToDispose: Room?
        val lkJobToCancel: Job?

        synchronized(cleanupLock) {
            _state.value.callId?.let { pendingRemoteCandidates.remove(it) }
            synchronized(pendingLocalIceFrames) {
                canSendLocalIce = false
                pendingLocalIceFrames.clear()
                sentLocalIceFrames.clear()
            }
            outgoingOfferSdp = null
            replayedOfferOnRinging = false

            lkJobToCancel = liveKitEventsJob
            liveKitEventsJob = null
            lkRoomToDispose = liveKitRoom
            liveKitRoom = null
            liveKitKeyProvider = null

            capToDispose = videoCapturer
            videoCapturer = null
            texToDispose = surfaceTextureHelper
            surfaceTextureHelper = null
            vSourceToDispose = localVideoSource
            localVideoSource = null
            aSourceToDispose = localAudioSource
            localAudioSource = null
            aTrackToDispose = localAudioTrack
            localAudioTrack = null
            remoteAudioTrack = null
            dcToClose = controlDataChannel
            controlDataChannel = null
            pcToDispose = peerConnection
            peerConnection = null

            // Clear UI state FIRST so Compose unmounts ActiveCallScreen & detaches video sinks cleanly
            _localVideoTrack.value = null
            _remoteVideoTrack.value = null
            _keepScreenOn.value = false
            _state.value = ActiveCallState(phase = CallPhase.IDLE, statusMessage = error)
        }

        audioController.updateProximityScreenOff(false)
        audioController.stopTones()
        notificationManager.dismissIncomingCallNotification()
        CallForegroundService.stop(context)
        lkJobToCancel?.cancel()

        if (!error.isNullOrBlank()) {
            _errors.tryEmit(error)
        }

        // Dispose native WebRTC/LiveKit handles once on IO thread in strict safe order
        // (prevents C++ double-free and use-after-free SIGABRT when ending/declining a call)
        scope.launch {
            runCatching { lkRoomToDispose?.disconnect() }
            runCatching { lkRoomToDispose?.release() }

            // Brief grace window so Compose DisposableEffect removes SurfaceViewRenderer sinks first
            if (capToDispose != null || pcToDispose != null) {
                delay(120L)
            }

            runCatching { capToDispose?.stopCapture() }
            runCatching { capToDispose?.dispose() }

            // Close DataChannel cleanly BEFORE closing PeerConnection
            runCatching { dcToClose?.unregisterObserver() }
            runCatching { dcToClose?.close() }

            // Close & dispose PeerConnection BEFORE disposing its attached tracks/sources
            runCatching { pcToDispose?.close() }
            runCatching { pcToDispose?.dispose() }

            runCatching { aTrackToDispose?.setEnabled(false) }
            runCatching { vSourceToDispose?.dispose() }
            runCatching { aSourceToDispose?.dispose() }
            runCatching { texToDispose?.dispose() }

            runCatching { audioController.resetAudio() }
            if (!isAppInForeground) {
                ws.disconnect()
            }
        }
    }

    // -------------------------------------------------------------------------
    // Coroutine SDP Wrappers
    // -------------------------------------------------------------------------

    private suspend fun createSdpOffer(isVideo: Boolean): SessionDescription =
        suspendCancellableCoroutine { cont ->
            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                mandatory.add(
                    MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideo) "true" else "false"),
                )
            }
            peerConnection!!.createOffer(
                object : SimpleSdpObserver() {
                    override fun onCreateSuccess(sdp: SessionDescription) = cont.resume(sdp)
                    override fun onCreateFailure(err: String?) =
                        cont.resumeWithException(RuntimeException(err ?: "createOffer failed"))
                },
                constraints,
            )
        }

    private suspend fun createSdpAnswer(isVideo: Boolean): SessionDescription =
        suspendCancellableCoroutine { cont ->
            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                mandatory.add(
                    MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideo) "true" else "false"),
                )
            }
            peerConnection!!.createAnswer(
                object : SimpleSdpObserver() {
                    override fun onCreateSuccess(sdp: SessionDescription) = cont.resume(sdp)
                    override fun onCreateFailure(err: String?) =
                        cont.resumeWithException(RuntimeException(err ?: "createAnswer failed"))
                },
                constraints,
            )
        }

    private suspend fun setLocalDescription(sdp: SessionDescription) =
        suspendCancellableCoroutine { cont ->
            peerConnection!!.setLocalDescription(
                object : SimpleSdpObserver() {
                    override fun onSetSuccess() = cont.resume(Unit)
                    override fun onSetFailure(err: String?) =
                        cont.resumeWithException(RuntimeException(err ?: "setLocalDescription failed"))
                },
                sdp,
            )
        }

    private suspend fun setRemoteDescription(sdp: SessionDescription) =
        suspendCancellableCoroutine { cont ->
            peerConnection!!.setRemoteDescription(
                object : SimpleSdpObserver() {
                    override fun onSetSuccess() = cont.resume(Unit)
                    override fun onSetFailure(err: String?) =
                        cont.resumeWithException(RuntimeException(err ?: "setRemoteDescription failed"))
                },
                sdp,
            )
        }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) = Unit
        override fun onSetFailure(error: String?) = Unit
    }

    companion object {
        private const val TAG = "PiccioCall"
    }
}
