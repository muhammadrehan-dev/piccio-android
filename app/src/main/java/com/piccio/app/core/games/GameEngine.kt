package com.piccio.app.core.games

import android.content.Context
import android.util.Log
import com.piccio.app.core.config.AppConfig
import com.piccio.app.core.network.ApiClient
import com.piccio.app.core.network.WebSocketClient
import com.piccio.app.core.notifications.CallAudioController
import com.piccio.app.core.storage.KeystoreVault
import com.piccio.app.data.model.ChatMessage
import com.piccio.app.data.model.GroupCallToken
import com.piccio.app.data.model.PiccioJson
import io.livekit.android.AudioOptions
import io.livekit.android.LiveKit
import io.livekit.android.LiveKitOverrides
import io.livekit.android.RoomOptions
import io.livekit.android.audio.NoAudioHandler
import io.livekit.android.events.RoomEvent
import io.livekit.android.events.collect
import io.livekit.android.room.Room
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
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

@Serializable
data class PokerPlayerDto(
    @SerialName("user_id") val userId: String = "",
    val username: String = "",
    val chips: Long = 0L,
    val bet: Long = 0L,
    val folded: Boolean = false,
    @SerialName("all_in") val allIn: Boolean = false,
    @SerialName("hole_cards") val holeCards: List<String>? = null,
)

data class PokerTableState(
    val groupId: String,
    val phase: String = "waiting",
    val pot: Long = 0L,
    val currentBet: Long = 0L,
    val turnUserId: String? = null,
    val turnDeadlineMs: Long? = null,
    val community: List<String> = emptyList(),
    val players: List<PokerPlayerDto> = emptyList(),
    val winners: List<String> = emptyList(),
    val winningHand: String? = null,
)

data class PendingPokerTransfer(
    val groupId: String,
    val toUserId: String,
    val recipientName: String,
    val amount: Long,
)

data class ChessRoomState(
    val conversationId: String,
    val whiteUserId: String? = null,
    val blackUserId: String? = null,
    val invitedUserId: String? = null,
    val fen: String = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
    val status: String = "waiting",
    val turn: String = "white",
    val winnerUserId: String? = null,
    val lastMove: String? = null,
    val moves: List<String> = emptyList(),
)

@Serializable
data class LudoPlayerDto(
    @SerialName("user_id") val userId: String = "",
    val username: String = "",
    val color: String = "red",
    @SerialName("start_offset") val startOffset: Int = 0,
    val tokens: List<Int> = listOf(-1, -1, -1, -1),
    val ready: Boolean = false,
)

data class LudoRoomState(
    val conversationId: String,
    val phase: String = "waiting",
    val turnUserId: String? = null,
    val turnDeadlineMs: Long? = null,
    val players: List<LudoPlayerDto> = emptyList(),
    val lastDice: Int? = null,
    val awaitingMove: Boolean = false,
    val winnerUserId: String? = null,
)

@Serializable
data class VoiceParticipantDto(
    @SerialName("user_id") val userId: String = "",
    val username: String = "",
)

data class GameChatMessage(
    val fromUserId: String,
    val fromUsername: String,
    val game: String,
    val text: String,
    val at: String,
)

/**
 * Coordinates real-time Multiplayer Games (Texas Hold'em Poker, FIDE Chess, 4-Player Ludo),
 * In-Game Drop-In Voice Chat (LiveKit audio room), and Simple In-Game Chat over Piccio /ws.
 */
class GameEngine(
    private val context: Context,
    private val api: ApiClient,
    private val ws: WebSocketClient,
    private val audioController: CallAudioController,
    private val vault: KeystoreVault,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var wsJob: Job? = null
    private var voiceRoom: Room? = null
    private var voiceRoomEventsJob: Job? = null
    private var voiceConnectJob: Job? = null
    @Volatile
    private var voiceGeneration: Long = 0L

    private val _pokerTables = MutableStateFlow<Map<String, PokerTableState>>(emptyMap())
    val pokerTables: StateFlow<Map<String, PokerTableState>> = _pokerTables.asStateFlow()

    private val _pendingPokerTransfers = MutableStateFlow<Map<String, List<PendingPokerTransfer>>>(emptyMap())
    val pendingPokerTransfers: StateFlow<Map<String, List<PendingPokerTransfer>>> = _pendingPokerTransfers.asStateFlow()

    private val _pokerHands = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val pokerHands: StateFlow<Map<String, List<String>>> = _pokerHands.asStateFlow()

    private val _chessGames = MutableStateFlow<Map<String, ChessRoomState>>(emptyMap())
    val chessGames: StateFlow<Map<String, ChessRoomState>> = _chessGames.asStateFlow()

    private val _ludoGames = MutableStateFlow<Map<String, LudoRoomState>>(emptyMap())
    val ludoGames: StateFlow<Map<String, LudoRoomState>> = _ludoGames.asStateFlow()

    private val _voiceParticipants = MutableStateFlow<Map<String, List<VoiceParticipantDto>>>(emptyMap())
    val voiceParticipants: StateFlow<Map<String, List<VoiceParticipantDto>>> = _voiceParticipants.asStateFlow()

    private val _activeVoiceConvId = MutableStateFlow<String?>(null)
    val activeVoiceConvId: StateFlow<String?> = _activeVoiceConvId.asStateFlow()

    private val _isVoiceConnecting = MutableStateFlow(false)
    val isVoiceConnecting: StateFlow<Boolean> = _isVoiceConnecting.asStateFlow()

    private val _isVoiceMuted = MutableStateFlow(false)
    val isVoiceMuted: StateFlow<Boolean> = _isVoiceMuted.asStateFlow()

    private val _gameChats = MutableStateFlow<Map<String, List<GameChatMessage>>>(emptyMap())
    val gameChats: StateFlow<Map<String, List<GameChatMessage>>> = _gameChats.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 24)
    val events: SharedFlow<String> = _events.asSharedFlow()

    fun startListening() {
        if (wsJob?.isActive == true) return
        wsJob = scope.launch {
            ws.frames.collect { frame ->
                val type = frame["type"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: return@collect
                runCatching {
                    when (type) {
                        "poker.state" -> handlePokerState(frame)
                        "poker.hand" -> handlePokerHand(frame)
                        "poker.transferred" -> handlePokerTransferred(frame)
                        "chess.state" -> handleChessState(frame)
                        "ludo.state" -> handleLudoState(frame)
                        "voice.state" -> handleVoiceState(frame)
                        "game.chat" -> handleGameChat(frame)
                    }
                }.onFailure { Log.w("PiccioGames", "Frame $type parse error: ${it.message}") }
            }
        }
    }

    fun stopListening() {
        wsJob?.cancel()
        wsJob = null
        leaveVoiceChat(null, null)
        clearMemoryState()
    }

    fun clearMemoryState() {
        _pokerTables.value = emptyMap()
        _pokerHands.value = emptyMap()
        _pendingPokerTransfers.value = emptyMap()
        _chessGames.value = emptyMap()
        _ludoGames.value = emptyMap()
        _voiceParticipants.value = emptyMap()
        _gameChats.value = emptyMap()
    }

    // -------------------------------------------------------------------------
    // Poker Actions (Group Only)
    // -------------------------------------------------------------------------

    fun pokerCreate(groupId: String) = sendGroupAction("poker.create", groupId)
    fun pokerJoin(groupId: String) = sendGroupAction("poker.join", groupId)
    fun pokerStart(groupId: String) = sendGroupAction("poker.start", groupId)
    fun pokerLeave(groupId: String) = sendGroupAction("poker.leave", groupId)
    fun pokerSync(groupId: String) = sendGroupAction("poker.sync", groupId)

    fun leaveOrClosePoker(groupId: String, myUserId: String?) {
        sendGroupAction("poker.leave", groupId)
        val cur = _pokerTables.value[groupId]
        val remaining = cur?.players?.filterNot { it.userId == myUserId }.orEmpty()
        if (remaining.isEmpty()) {
            _pokerTables.value = _pokerTables.value - groupId
            _pokerHands.value = _pokerHands.value - groupId
        }
    }

    fun pokerAction(groupId: String, action: String, amount: Long? = null) {
        ws.sendJson(
            buildJsonObject {
                put("type", "poker.action")
                put("group_id", groupId)
                put("action", action)
                if (amount != null) put("amount", amount)
            }.toString(),
        )
    }

    fun queuePokerTransferAfterHand(groupId: String, toUserId: String, recipientName: String, amount: Long) {
        val current = _pendingPokerTransfers.value[groupId].orEmpty()
        val item = PendingPokerTransfer(groupId, toUserId, recipientName, amount)
        _pendingPokerTransfers.value = _pendingPokerTransfers.value + (groupId to (current + item))
        _events.tryEmit("Queued $amount chips to $recipientName (sends after this hand)")
    }

    private fun flushPendingPokerTransfersIfReady(groupId: String, phase: String) {
        if (phase != "waiting" && phase != "showdown") return
        val queued = _pendingPokerTransfers.value[groupId].orEmpty()
        if (queued.isEmpty()) return
        _pendingPokerTransfers.value = _pendingPokerTransfers.value - groupId
        scope.launch {
            for (t in queued) {
                runCatching { transferPokerChips(t.groupId, t.toUserId, t.amount) }
                    .onSuccess { (fromBal, _) ->
                        _events.tryEmit("Sent queued ${t.amount} chips to ${t.recipientName} (Balance: $fromBal)")
                    }
                    .onFailure {
                        _events.tryEmit("Queued transfer to ${t.recipientName} failed: ${it.message}")
                    }
            }
        }
    }

    suspend fun transferPokerChips(groupId: String, toUserId: String, amount: Long): Pair<Long, Long> {
        val body = buildJsonObject {
            put("to_user_id", toUserId)
            put("amount", amount)
        }.toString()
        val raw = api.postJson("/groups/$groupId/poker/transfer", body)
        val obj = PiccioJson.parseToJsonElement(raw) as? JsonObject
        val fromBal = obj?.get("from_balance")?.jsonPrimitive?.longOrNull ?: 0L
        val toBal = obj?.get("to_balance")?.jsonPrimitive?.longOrNull ?: 0L
        pokerSync(groupId)
        return fromBal to toBal
    }

    // -------------------------------------------------------------------------
    // Chess Actions (DM or Group)
    // -------------------------------------------------------------------------

    fun chessCreate(peerUserId: String?, groupId: String?, invitedUserId: String? = null) {
        ws.sendJson(
            buildJsonObject {
                put("type", "chess.create")
                putRoomTarget(peerUserId, groupId)
                if (!invitedUserId.isNullOrBlank()) put("invited_user_id", invitedUserId)
            }.toString(),
        )
    }
    fun chessJoin(peerUserId: String?, groupId: String?) = sendRoomAction("chess.join", peerUserId, groupId)
    fun chessResign(peerUserId: String?, groupId: String?) = sendRoomAction("chess.resign", peerUserId, groupId)
    fun chessSync(peerUserId: String?, groupId: String?) = sendRoomAction("chess.sync", peerUserId, groupId)

    fun closeChess(conversationId: String, peerUserId: String?, groupId: String?) {
        sendRoomAction("chess.resign", peerUserId, groupId)
        _chessGames.value = _chessGames.value - conversationId
    }

    fun chessMove(peerUserId: String?, groupId: String?, uci: String) {
        ws.sendJson(
            buildJsonObject {
                put("type", "chess.move")
                putRoomTarget(peerUserId, groupId)
                put("uci", uci)
            }.toString(),
        )
    }

    // -------------------------------------------------------------------------
    // Ludo Actions (DM or Group)
    // -------------------------------------------------------------------------

    fun ludoCreate(peerUserId: String?, groupId: String?, color: String? = null) {
        ws.sendJson(
            buildJsonObject {
                put("type", "ludo.create")
                putRoomTarget(peerUserId, groupId)
                if (!color.isNullOrBlank()) put("color", color.lowercase())
            }.toString(),
        )
    }

    fun ludoJoin(peerUserId: String?, groupId: String?, color: String? = null) {
        ws.sendJson(
            buildJsonObject {
                put("type", "ludo.join")
                putRoomTarget(peerUserId, groupId)
                if (!color.isNullOrBlank()) put("color", color.lowercase())
            }.toString(),
        )
    }

    fun ludoReady(peerUserId: String?, groupId: String?, ready: Boolean) {
        ws.sendJson(
            buildJsonObject {
                put("type", "ludo.ready")
                putRoomTarget(peerUserId, groupId)
                put("ready", ready)
            }.toString(),
        )
    }

    fun ludoStart(peerUserId: String?, groupId: String?) = sendRoomAction("ludo.start", peerUserId, groupId)
    fun ludoRoll(peerUserId: String?, groupId: String?) = sendRoomAction("ludo.roll", peerUserId, groupId)
    fun ludoSync(peerUserId: String?, groupId: String?) = sendRoomAction("ludo.sync", peerUserId, groupId)

    fun closeLudo(conversationId: String, peerUserId: String?, groupId: String?) {
        sendRoomAction("ludo.leave", peerUserId, groupId)
        _ludoGames.value = _ludoGames.value - conversationId
    }

    fun ludoMove(peerUserId: String?, groupId: String?, tokenIndex: Int) {
        ws.sendJson(
            buildJsonObject {
                put("type", "ludo.move")
                putRoomTarget(peerUserId, groupId)
                put("token_index", tokenIndex)
            }.toString(),
        )
    }

    // -------------------------------------------------------------------------
    // Drop-In In-Game Voice Chat (WS Presence + Audio-Only LiveKit) & Game Chat
    // -------------------------------------------------------------------------

    fun syncVoice(peerUserId: String?, groupId: String?) = sendRoomAction("voice.sync", peerUserId, groupId)

    fun joinVoiceChat(peerUserId: String?, groupId: String?) {
        val convId = convIdFor(peerUserId, groupId) ?: return
        val gen = ++voiceGeneration
        leaveVoiceRoomInternal(resetConnecting = false)
        _activeVoiceConvId.value = convId
        _isVoiceConnecting.value = true
        _isVoiceMuted.value = false

        voiceConnectJob = scope.launch {
            try {
                sendRoomAction("voice.join", peerUserId, groupId)
                val body = buildJsonObject {
                    if (!groupId.isNullOrBlank()) put("group_id", groupId)
                    else if (!peerUserId.isNullOrBlank()) put("peer_user_id", peerUserId)
                    put("call_type", "audio")
                }.toString()
                val raw = api.postJson("/calls/group-token", body)
                if (gen != voiceGeneration) return@launch

                val tokenInfo = PiccioJson.decodeFromString(GroupCallToken.serializer(), raw)
                val lkUrl = tokenInfo.livekitUrl.trim().let {
                    if (it.isEmpty() || it.startsWith("ws://127.0.0.1") || it.startsWith("ws://localhost")) {
                        AppConfig.DEFAULT_LIVEKIT_URL
                    } else it
                }
                audioController.configureForCall(speakerOn = !audioController.hasExternalHeadsetConnected())
                val room = LiveKit.create(
                    appContext = context.applicationContext,
                    options = RoomOptions(adaptiveStream = false, dynacast = true),
                    overrides = LiveKitOverrides(
                        audioOptions = AudioOptions(
                            audioHandler = NoAudioHandler(),
                        ),
                    ),
                )
                if (gen != voiceGeneration) {
                    runCatching { room.disconnect() }
                    runCatching { room.release() }
                    return@launch
                }
                voiceRoom = room
                voiceRoomEventsJob = scope.launch {
                    room.events.collect { ev ->
                        if (ev is RoomEvent.Disconnected && gen == voiceGeneration) {
                            _activeVoiceConvId.value = null
                            _isVoiceConnecting.value = false
                            _isVoiceMuted.value = false
                        }
                    }
                }
                room.connect(lkUrl, tokenInfo.token)
                if (gen != voiceGeneration) {
                    runCatching { room.disconnect() }
                    runCatching { room.release() }
                    return@launch
                }
                room.localParticipant.setMicrophoneEnabled(true)
                // Only force loudspeaker when no Bluetooth/wired headset is attached
                if (!audioController.hasExternalHeadsetConnected()) {
                    audioController.setSpeakerphone(true)
                    scope.launch {
                        delay(350L)
                        if (gen == voiceGeneration && _activeVoiceConvId.value == convId && !audioController.hasExternalHeadsetConnected()) {
                            audioController.setSpeakerphone(true)
                        }
                    }
                }
                _isVoiceConnecting.value = false
                _isVoiceMuted.value = false
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (err: Exception) {
                if (gen == voiceGeneration) {
                    Log.e("PiccioGames", "Drop-in voice join failed: ${err.message}", err)
                    _events.tryEmit("Voice join failed: ${err.message}")
                    leaveVoiceRoomInternal()
                }
            }
        }
    }

    fun leaveVoiceChat(peerUserId: String?, groupId: String?) {
        ++voiceGeneration
        if (!peerUserId.isNullOrBlank() || !groupId.isNullOrBlank()) {
            sendRoomAction("voice.leave", peerUserId, groupId)
        }
        leaveVoiceRoomInternal()
    }

    fun toggleVoiceMute() {
        val next = !_isVoiceMuted.value
        _isVoiceMuted.value = next
        scope.launch {
            runCatching { voiceRoom?.localParticipant?.setMicrophoneEnabled(!next) }
        }
    }

    private fun leaveVoiceRoomInternal(resetConnecting: Boolean = true) {
        val hadActiveOrConnecting = _activeVoiceConvId.value != null || _isVoiceConnecting.value || voiceRoom != null
        voiceConnectJob?.cancel()
        voiceConnectJob = null
        voiceRoomEventsJob?.cancel()
        voiceRoomEventsJob = null
        val roomToClose = voiceRoom
        voiceRoom = null
        if (roomToClose != null) {
            scope.launch {
                runCatching { roomToClose.disconnect() }
                runCatching { roomToClose.release() }
            }
        }
        if (hadActiveOrConnecting) {
            runCatching { audioController.resetAudio() }
        }
        if (resetConnecting) {
            _activeVoiceConvId.value = null
            _isVoiceConnecting.value = false
            _isVoiceMuted.value = false
        }
    }

    fun sendGameChat(peerUserId: String?, groupId: String?, game: String, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        ws.sendJson(
            buildJsonObject {
                put("type", "game.chat")
                putRoomTarget(peerUserId, groupId)
                put("game", game)
                put("text", trimmed)
            }.toString(),
        )
    }

    // -------------------------------------------------------------------------
    // Incoming Frame Parsers
    // -------------------------------------------------------------------------

    private fun handlePokerState(frame: JsonObject) {
        val groupId = frame["group_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: return
        val phase = frame["phase"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: "waiting"
        val pot = frame["pot"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.longOrNull ?: 0L
        val currentBet = frame["current_bet"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.longOrNull ?: 0L
        val turnUserId = frame["turn_user_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
        val turnDeadlineMs = frame["turn_deadline_ms"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.longOrNull
        val community = (frame["community"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.content } ?: emptyList()
        val players = (frame["players"] as? JsonArray)?.let {
            runCatching { PiccioJson.decodeFromJsonElement(ListSerializer(PokerPlayerDto.serializer()), it) }
                .getOrDefault(emptyList())
        } ?: emptyList()
        val winners = (frame["winners"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.content } ?: emptyList()
        val winningHand = frame["winning_hand"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content

        if (players.isEmpty() || phase == "closed") {
            _pokerTables.value = _pokerTables.value - groupId
            _pokerHands.value = _pokerHands.value - groupId
            return
        }

        val state = PokerTableState(
            groupId = groupId,
            phase = phase,
            pot = pot,
            currentBet = currentBet,
            turnUserId = turnUserId,
            turnDeadlineMs = turnDeadlineMs,
            community = community,
            players = players,
            winners = winners,
            winningHand = winningHand,
        )
        _pokerTables.value = _pokerTables.value + (groupId to state)
        flushPendingPokerTransfersIfReady(groupId, phase)
    }

    private fun handlePokerHand(frame: JsonObject) {
        val groupId = frame["group_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: return
        val cards = (frame["cards"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.content } ?: emptyList()
        _pokerHands.value = _pokerHands.value + (groupId to cards)
    }

    private fun handlePokerTransferred(frame: JsonObject) {
        val amount = frame["amount"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.longOrNull ?: return
        _events.tryEmit("Poker transfer: $amount chips sent")
    }

    private fun handleChessState(frame: JsonObject) {
        val groupId = frame["group_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
        val rawPeerId = frame["peer_user_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
        val g = frame["game"]?.takeIf { it is JsonObject }?.jsonObject ?: return
        val whiteId = g["white_user_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
        val blackId = g["black_user_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
        val myId = vault.currentUser?.id
        val resolvedPeerId = when {
            !groupId.isNullOrBlank() -> null
            !rawPeerId.isNullOrBlank() && rawPeerId != myId -> rawPeerId
            else -> listOfNotNull(whiteId, blackId).firstOrNull { it != myId } ?: rawPeerId
        }
        val convId = convIdFor(resolvedPeerId, groupId) ?: return

        val statusVal = g["status"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: "waiting"
        if (statusVal == "closed" || statusVal == "cancelled") {
            _chessGames.value = _chessGames.value - convId
            return
        }

        val state = ChessRoomState(
            conversationId = convId,
            whiteUserId = whiteId,
            blackUserId = blackId,
            invitedUserId = g["invited_user_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content,
            fen = g["fen"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
                ?: "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
            status = statusVal,
            turn = g["turn"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: "white",
            winnerUserId = g["winner_user_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content,
            lastMove = g["last_move"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content,
            moves = (g["moves"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.content } ?: emptyList(),
        )
        _chessGames.value = _chessGames.value + (convId to state)
    }

    private fun handleLudoState(frame: JsonObject) {
        val groupId = frame["group_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
        val rawPeerId = frame["peer_user_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
        val g = frame["game"]?.takeIf { it is JsonObject }?.jsonObject ?: return

        val players = (g["players"] as? JsonArray)?.let {
            runCatching { PiccioJson.decodeFromJsonElement(ListSerializer(LudoPlayerDto.serializer()), it) }
                .getOrDefault(emptyList())
        } ?: emptyList()

        // In 1:1 DM broadcasts (especially server timer expirations), ensure peer_user_id resolves to the OTHER player
        val myId = vault.currentUser?.id
        val resolvedPeerId = when {
            !groupId.isNullOrBlank() -> null
            !rawPeerId.isNullOrBlank() && rawPeerId != myId -> rawPeerId
            else -> players.firstOrNull { it.userId.isNotBlank() && it.userId != myId }?.userId ?: rawPeerId
        }
        val convId = convIdFor(resolvedPeerId, groupId) ?: return

        val phaseVal = g["phase"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: "waiting"
        if (players.isEmpty() || phaseVal == "closed") {
            _ludoGames.value = _ludoGames.value - convId
            return
        }

        val turnIndexFallback = g["turn_index"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.intOrNull
            ?.let { idx -> players.getOrNull(idx)?.userId }
        val turnUserId = frame["turn_user_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
            ?: g["turn_user_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
            ?: turnIndexFallback

        val state = LudoRoomState(
            conversationId = convId,
            phase = phaseVal,
            turnUserId = turnUserId,
            turnDeadlineMs = g["turn_deadline_ms"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.longOrNull
                ?: frame["turn_deadline_ms"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.longOrNull,
            players = players,
            lastDice = g["last_dice"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.intOrNull,
            awaitingMove = g["awaiting_move"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.booleanOrNull == true,
            winnerUserId = g["winner_user_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content,
        )
        _ludoGames.value = _ludoGames.value + (convId to state)
    }

    private fun handleVoiceState(frame: JsonObject) {
        val groupId = frame["group_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
        val peerUserId = frame["peer_user_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
        val convId = convIdFor(peerUserId, groupId) ?: return
        val list = (frame["participants"] as? JsonArray)?.let {
            runCatching { PiccioJson.decodeFromJsonElement(ListSerializer(VoiceParticipantDto.serializer()), it) }
                .getOrDefault(emptyList())
        } ?: emptyList()
        _voiceParticipants.value = _voiceParticipants.value + (convId to list)
    }

    private fun handleGameChat(frame: JsonObject) {
        val groupId = frame["group_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
        val peerUserId = frame["peer_user_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
        val convId = convIdFor(peerUserId, groupId) ?: return
        val game = frame["game"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: "game"
        val msg = GameChatMessage(
            fromUserId = frame["from_user_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: "",
            fromUsername = frame["from_username"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: "Player",
            game = game,
            text = frame["text"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: "",
            at = frame["at"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: "",
        )
        if (msg.text.isBlank()) return
        val key = "$convId::$game"
        val prev = _gameChats.value[key].orEmpty()
        _gameChats.value = _gameChats.value + (key to (prev + msg).takeLast(60))
    }

    private fun sendGroupAction(type: String, groupId: String) {
        ws.sendJson(
            buildJsonObject {
                put("type", type)
                put("group_id", groupId)
            }.toString(),
        )
    }

    private fun sendRoomAction(type: String, peerUserId: String?, groupId: String?) {
        ws.sendJson(
            buildJsonObject {
                put("type", type)
                putRoomTarget(peerUserId, groupId)
            }.toString(),
        )
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putRoomTarget(
        peerUserId: String?,
        groupId: String?,
    ) {
        if (!peerUserId.isNullOrBlank()) put("recipient_user_id", peerUserId)
        else put("recipient_user_id", JsonNull)
        if (!groupId.isNullOrBlank()) put("group_id", groupId)
        else put("group_id", JsonNull)
    }

    private fun convIdFor(peerUserId: String?, groupId: String?): String? = when {
        !groupId.isNullOrBlank() -> ChatMessage.groupConversationId(groupId)
        !peerUserId.isNullOrBlank() -> ChatMessage.dmConversationId(peerUserId)
        else -> null
    }
}
