package com.piccio.app.core.music

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.piccio.app.core.network.WebSocketClient
import com.piccio.app.data.model.ChatMessage
import com.piccio.app.data.model.PiccioJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

enum class RepeatMode { OFF, ALL, ONE }

data class JamSessionState(
    val active: Boolean = false,
    val conversationId: String? = null,
    val groupId: String? = null,
    val peerUserId: String? = null,
    val hostUserId: String? = null,
    val track: JamTrack? = null,
    val queue: List<JamTrack> = emptyList(),
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isShuffle: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val error: String? = null,
) {
    val isJamSynced: Boolean get() = active && (!groupId.isNullOrBlank() || !peerUserId.isNullOrBlank())
}

/**
 * Unified SimpMusic-style Music & Listen Together Engine:
 * - Solo playback from the Music tab (with persisted Recently Played, Liked Songs, Shuffle, Repeat, Queue)
 * - Millisecond-synced Listen Together Jams in any 1:1 DM or Group over Piccio /ws
 * - Zero copyrighted audio on server: search & stream resolution run 100% on-device via InnerTube + Media3 ExoPlayer
 */
class JamEngine(
    private val context: Context,
    private val ws: WebSocketClient,
    val musicService: InnerTubeMusicService = InnerTubeMusicService(),
    val musicRepo: MusicRepository? = null,
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_MUSIC, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var wsJob: Job? = null
    private var tickerJob: Job? = null
    private var resolveJob: Job? = null

    @Volatile
    private var exoPlayer: ExoPlayer? = null
    private var okHttpDataSourceFactory: OkHttpDataSource.Factory? = null
    private var loadedTrackId: String? = null
    private var currentCandidates: List<ResolvedAudioStream> = emptyList()
    private var currentCandidateIndex: Int = 0
    private var currentShouldPlay: Boolean = true
    private var currentTargetPosMs: Long = 0L

    // Active playback telemetry session (feeds backend Spotify-style recommendation engine)
    private var sessionTrack: JamTrack? = null
    private var sessionSource: String = "music_tab"
    private var sessionMaxPosMs: Long = 0L
    private var sessionReported: Boolean = false

    private val _state = MutableStateFlow(JamSessionState())
    val state: StateFlow<JamSessionState> = _state.asStateFlow()

    private val _recentTracks = MutableStateFlow(loadTrackList(KEY_RECENT))
    val recentTracks: StateFlow<List<JamTrack>> = _recentTracks.asStateFlow()

    private val _localLikedTracks = MutableStateFlow(loadTrackList(KEY_LIKED))
    val likedTracks: StateFlow<List<JamTrack>>
        get() = musicRepo?.likedTracks ?: _localLikedTracks.asStateFlow()

    private val playedHistoryStack = ArrayDeque<JamTrack>()

    fun startListening() {
        if (wsJob?.isActive == true) return
        wsJob = scope.launch {
            ws.frames.collect { frame ->
                val type = frame["type"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content ?: return@collect
                if (type == "jam.state") {
                    runCatching { handleJamState(frame) }
                        .onFailure { Log.w("PiccioJam", "jam.state parse error: ${it.message}") }
                }
            }
        }
    }

    fun stopListening() {
        wsJob?.cancel()
        wsJob = null
        stopLocalPlayback()
    }

    fun clearUserState() {
        stopLocalPlayback()
        playedHistoryStack.clear()
        _recentTracks.value = emptyList()
        _localLikedTracks.value = emptyList()
        prefs.edit().remove(KEY_RECENT).remove(KEY_LIKED).apply()
        musicRepo?.clearMemoryState()
    }

    private fun startTelemetrySession(track: JamTrack, source: String) {
        if (sessionTrack?.trackId == track.trackId && !sessionReported) return
        flushTelemetrySession(forceCompleted = false)
        sessionTrack = track
        sessionSource = source
        sessionMaxPosMs = 0L
        sessionReported = false
    }

    private fun flushTelemetrySession(forceCompleted: Boolean) {
        val tr = sessionTrack ?: return
        if (sessionReported) return
        sessionReported = true
        val dur = (_state.value.durationMs.takeIf { it > 0L } ?: tr.durationMs).coerceAtLeast(0L)
        val listened = if (forceCompleted && dur > 0L) dur else sessionMaxPosMs
        // Ignore accidental instant taps under 2 seconds unless forceCompleted
        if (!forceCompleted && listened < 2_000L) return
        val completed = forceCompleted || (dur > 0L && listened >= (dur * 0.70).toLong())
        val skipped = !completed && dur > 30_000L && listened < 20_000L
        musicRepo?.reportPlayEventAsync(
            track = tr,
            listenedMs = listened,
            completed = completed,
            skipped = skipped,
            source = sessionSource,
        )
    }

    // -------------------------------------------------------------------------
    // Solo Music Tab Playback, Favorites, Queue, Shuffle & Repeat
    // -------------------------------------------------------------------------

    fun playSoloTrack(
        track: JamTrack,
        upNext: List<JamTrack> = emptyList(),
        source: String = "music_tab",
    ) {
        val current = _state.value.track
        if (current != null && current.trackId != track.trackId) {
            playedHistoryStack.addLast(current)
            if (playedHistoryStack.size > 30) playedHistoryStack.removeFirst()
        }
        val effectiveSource = if (musicRepo?.isDownloadedLocally(track.trackId) == true && source == "music_tab") {
            "offline"
        } else {
            source
        }
        startTelemetrySession(track, effectiveSource)
        recordRecent(track)
        val cleanedQueue = upNext.filter { it.trackId != track.trackId }.distinctBy { it.trackId }
        _state.value = _state.value.copy(
            active = true,
            conversationId = null,
            groupId = null,
            peerUserId = null,
            hostUserId = null,
            track = track,
            queue = cleanedQueue,
            isPlaying = true,
            isBuffering = true,
            positionMs = 0L,
            durationMs = track.durationMs,
            error = null,
        )
        syncPlayerToState(track = track, shouldPlay = true, targetPosMs = 0L)
        MusicPlaybackService.start(context)
    }

    fun togglePlayPause() {
        val st = _state.value
        if (!st.active || st.track == null) return
        if (st.isJamSynced) {
            sendControl(st.peerUserId, st.groupId, if (st.isPlaying) "pause" else "play", positionMs = st.positionMs)
            return
        }
        val nextPlay = !st.isPlaying
        _state.value = st.copy(isPlaying = nextPlay)
        scope.launch(Dispatchers.Main) {
            exoPlayer?.playWhenReady = nextPlay
        }
    }

    fun seekTo(targetMs: Long) {
        val st = _state.value
        if (!st.active || st.track == null) return
        val clamped = targetMs.coerceAtLeast(0L)
        if (st.isJamSynced) {
            sendControl(st.peerUserId, st.groupId, "seek", positionMs = clamped)
            return
        }
        _state.value = st.copy(positionMs = clamped)
        scope.launch(Dispatchers.Main) {
            exoPlayer?.seekTo(clamped)
        }
    }

    fun skipNext() {
        val st = _state.value
        if (!st.active) return
        if (st.isJamSynced) {
            sendControl(st.peerUserId, st.groupId, "next")
            return
        }
        val queue = st.queue
        if (queue.isEmpty()) {
            if (st.repeatMode != RepeatMode.OFF && st.track != null) {
                seekTo(0L)
                scope.launch(Dispatchers.Main) { exoPlayer?.playWhenReady = true }
            }
            return
        }
        val nextIdx = if (st.isShuffle && queue.size > 1) (queue.indices).random() else 0
        val nextTrack = queue[nextIdx]
        val remaining = queue.toMutableList().apply { removeAt(nextIdx) }
        if (st.repeatMode == RepeatMode.ALL && st.track != null) {
            remaining.add(st.track)
        }
        playSoloTrack(nextTrack, remaining)
    }

    fun skipPrevious() {
        val st = _state.value
        if (!st.active || st.track == null) return
        if (st.positionMs > 4_000L || playedHistoryStack.isEmpty()) {
            seekTo(0L)
            return
        }
        val prev = playedHistoryStack.removeLast()
        val newQueue = listOf(st.track) + st.queue
        playSoloTrack(prev, newQueue)
    }

    fun addToQueue(track: JamTrack) {
        val st = _state.value
        if (st.isJamSynced) {
            sendControl(st.peerUserId, st.groupId, "queue_add", track = track)
            return
        }
        if (!st.active || st.track == null) {
            playSoloTrack(track)
            return
        }
        if (st.queue.any { it.trackId == track.trackId }) return
        _state.value = st.copy(queue = st.queue + track)
    }

    fun toggleShuffle() {
        _state.value = _state.value.copy(isShuffle = !_state.value.isShuffle)
    }

    fun cycleRepeatMode() {
        val next = when (_state.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        _state.value = _state.value.copy(repeatMode = next)
    }

    fun isLiked(trackId: String): Boolean =
        musicRepo?.isLiked(trackId) ?: _localLikedTracks.value.any { it.trackId == trackId }

    fun toggleLike(track: JamTrack): Boolean {
        if (musicRepo != null) {
            return musicRepo.toggleLikeAsync(track)
        }
        val current = _localLikedTracks.value
        val exists = current.any { it.trackId == track.trackId }
        val updated = if (exists) {
            current.filterNot { it.trackId == track.trackId }
        } else {
            listOf(track) + current.filterNot { it.trackId == track.trackId }
        }
        _localLikedTracks.value = updated
        saveTrackList(KEY_LIKED, updated)
        return !exists
    }

    private fun recordRecent(track: JamTrack) {
        val updated = (listOf(track) + _recentTracks.value.filterNot { it.trackId == track.trackId }).take(24)
        _recentTracks.value = updated
        saveTrackList(KEY_RECENT, updated)
    }

    // -------------------------------------------------------------------------
    // Real-Time Synced Jamming (1:1 & Groups over /ws)
    // -------------------------------------------------------------------------

    fun requestSync(recipientUserId: String?, groupId: String?) {
        ws.sendJson(
            buildJsonObject {
                put("type", "jam.sync")
                if (!recipientUserId.isNullOrBlank()) put("recipient_user_id", recipientUserId)
                else put("recipient_user_id", JsonNull)
                if (!groupId.isNullOrBlank()) put("group_id", groupId)
                else put("group_id", JsonNull)
            }.toString(),
        )
    }

    fun startJam(
        recipientUserId: String?,
        groupId: String?,
        track: JamTrack,
        positionMs: Long = 0L,
    ) {
        startTelemetrySession(track, "jam")
        recordRecent(track)
        val convId = if (!groupId.isNullOrBlank()) {
            ChatMessage.groupConversationId(groupId)
        } else if (!recipientUserId.isNullOrBlank()) {
            ChatMessage.dmConversationId(recipientUserId)
        } else {
            null
        }
        _state.value = _state.value.copy(
            active = true,
            conversationId = convId,
            groupId = groupId,
            peerUserId = recipientUserId,
            track = track,
            isPlaying = true,
            isBuffering = true,
            positionMs = positionMs,
            durationMs = track.durationMs,
            error = null,
        )
        ws.sendJson(
            buildJsonObject {
                put("type", "jam.start")
                if (!recipientUserId.isNullOrBlank()) put("recipient_user_id", recipientUserId)
                else put("recipient_user_id", JsonNull)
                if (!groupId.isNullOrBlank()) put("group_id", groupId)
                else put("group_id", JsonNull)
                put("track", PiccioJson.encodeToJsonElement(JamTrack.serializer(), track))
                put("position_ms", positionMs)
            }.toString(),
        )
        syncPlayerToState(track = track, shouldPlay = true, targetPosMs = positionMs)
        MusicPlaybackService.start(context)
    }

    fun sendControl(
        recipientUserId: String?,
        groupId: String?,
        action: String,
        positionMs: Long? = null,
        track: JamTrack? = null,
    ) {
        ws.sendJson(
            buildJsonObject {
                put("type", "jam.control")
                if (!recipientUserId.isNullOrBlank()) put("recipient_user_id", recipientUserId)
                else put("recipient_user_id", JsonNull)
                if (!groupId.isNullOrBlank()) put("group_id", groupId)
                else put("group_id", JsonNull)
                put("action", action)
                if (positionMs != null) put("position_ms", positionMs)
                if (track != null) put("track", PiccioJson.encodeToJsonElement(JamTrack.serializer(), track))
            }.toString(),
        )
        if (action == "stop") {
            stopLocalPlayback()
        }
    }

    fun pauseForCall() {
        scope.launch(Dispatchers.Main) {
            runCatching { exoPlayer?.pause() }
        }
    }

    fun stopLocalPlayback() {
        flushTelemetrySession(forceCompleted = false)
        sessionTrack = null
        resolveJob?.cancel()
        tickerJob?.cancel()
        loadedTrackId = null
        _state.value = JamSessionState()
        MusicPlaybackService.stop(context)
        scope.launch(Dispatchers.Main) {
            runCatching {
                exoPlayer?.stop()
                exoPlayer?.clearMediaItems()
                exoPlayer?.release()
            }
            exoPlayer = null
        }
    }

    private fun handleJamState(frame: JsonObject) {
        val active = frame["active"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.booleanOrNull == true
        val groupId = frame["group_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
        val peerUserId = frame["peer_user_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
        val hostUserId = frame["host_user_id"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
        val isPlaying = frame["is_playing"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.booleanOrNull == true
        val rawPosMs = frame["position_ms"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.longOrNull ?: 0L
        val serverTimeMs = frame["server_time_ms"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.longOrNull ?: 0L

        val track = frame["track"]?.takeIf { it is JsonObject }?.let {
            runCatching { PiccioJson.decodeFromJsonElement(JamTrack.serializer(), it.jsonObject) }.getOrNull()
        }
        val queue = frame["queue"]?.takeIf { it is kotlinx.serialization.json.JsonArray }?.let {
            runCatching {
                PiccioJson.decodeFromJsonElement(ListSerializer(JamTrack.serializer()), it.jsonArray)
            }.getOrDefault(emptyList())
        } ?: emptyList()

        if (!active || track == null) {
            // Only stop local playback if we were actively listening to this Jam session (don't kill solo music!)
            val cur = _state.value
            if (cur.isJamSynced) {
                stopLocalPlayback()
            }
            return
        }

        startTelemetrySession(track, "jam")
        recordRecent(track)
        val driftCompensation = if (isPlaying && serverTimeMs > 0L) {
            (System.currentTimeMillis() - serverTimeMs).coerceIn(0L, 12_000L)
        } else {
            0L
        }
        val targetPosMs = (rawPosMs + driftCompensation).coerceAtLeast(0L)
        val convId = if (!groupId.isNullOrBlank()) {
            ChatMessage.groupConversationId(groupId)
        } else if (!peerUserId.isNullOrBlank()) {
            ChatMessage.dmConversationId(peerUserId)
        } else {
            _state.value.conversationId
        }

        _state.value = _state.value.copy(
            active = true,
            conversationId = convId,
            groupId = groupId,
            peerUserId = peerUserId,
            hostUserId = hostUserId,
            track = track,
            queue = queue,
            isPlaying = isPlaying,
            positionMs = targetPosMs,
            durationMs = if (track.durationMs > 0L) track.durationMs else _state.value.durationMs,
            error = null,
        )
        syncPlayerToState(track, isPlaying, targetPosMs)
        MusicPlaybackService.start(context)
    }

    private fun syncPlayerToState(track: JamTrack, shouldPlay: Boolean, targetPosMs: Long) {
        if (loadedTrackId == track.trackId && exoPlayer != null) {
            scope.launch(Dispatchers.Main) {
                val player = exoPlayer ?: return@launch
                val diff = kotlin.math.abs(player.currentPosition - targetPosMs)
                if (diff > 900L) {
                    player.seekTo(targetPosMs)
                }
                player.playWhenReady = shouldPlay
                if (shouldPlay && player.playbackState == Player.STATE_ENDED) {
                    player.seekTo(0L)
                }
            }
            return
        }

        resolveJob?.cancel()
        loadedTrackId = track.trackId
        currentCandidates = emptyList()
        currentCandidateIndex = 0
        currentShouldPlay = shouldPlay
        currentTargetPosMs = targetPosMs

        // Instant zero-internet playback if track is downloaded locally on this device
        val localFile = musicRepo?.getOfflineFile(track.trackId)
        if (localFile != null) {
            _state.value = _state.value.copy(isBuffering = false, error = null)
            scope.launch(Dispatchers.Main) {
                val player = ensurePlayerOnMain(NewPipeAudioExtractor.DEFAULT_USER_AGENT)
                player.setMediaItem(MediaItem.fromUri(Uri.fromFile(localFile)))
                player.prepare()
                if (targetPosMs > 500L) player.seekTo(targetPosMs)
                player.playWhenReady = shouldPlay
            }
            startPositionTicker()
            return
        }

        _state.value = _state.value.copy(isBuffering = true, error = null)
        resolveJob = scope.launch {
            try {
                val streams = musicService.resolveAudioStreams(track.trackId)
                currentCandidates = streams
                currentCandidateIndex = 0
                val first = streams.first()
                withContext(Dispatchers.Main) {
                    playStreamCandidateOnMain(first, shouldPlay, targetPosMs)
                }
                startPositionTicker()
            } catch (e: Exception) {
                Log.e("PiccioJam", "Failed to load track ${track.trackId}: ${e.message}", e)
                loadedTrackId = null
                _state.value = _state.value.copy(
                    isBuffering = false,
                    error = "Could not load audio stream: ${e.message}",
                )
            }
        }
    }

    private fun playStreamCandidateOnMain(
        stream: ResolvedAudioStream,
        shouldPlay: Boolean,
        targetPosMs: Long,
    ) {
        val player = ensurePlayerOnMain(stream.userAgent)
        okHttpDataSourceFactory?.setUserAgent(stream.userAgent)
        player.setMediaItem(MediaItem.fromUri(stream.url))
        player.prepare()
        if (targetPosMs > 500L) player.seekTo(targetPosMs)
        player.playWhenReady = shouldPlay
    }

    private fun ensurePlayerOnMain(userAgent: String): ExoPlayer {
        exoPlayer?.let { return it }
        val httpFactory = OkHttpDataSource.Factory(musicService.sharedOkHttpClient)
            .setUserAgent(userAgent)
        okHttpDataSourceFactory = httpFactory
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        return ExoPlayer.Builder(context.applicationContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .setAudioAttributes(attrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also { p ->
                p.addListener(
                    object : Player.Listener {
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            val dur = p.duration.takeIf { it > 0L } ?: _state.value.durationMs
                            _state.value = _state.value.copy(
                                isBuffering = playbackState == Player.STATE_BUFFERING,
                                durationMs = dur,
                            )
                            if (playbackState == Player.STATE_ENDED) {
                                flushTelemetrySession(forceCompleted = true)
                                val st = _state.value
                                if (!st.active) return
                                if (st.isJamSynced) {
                                    if (st.queue.isNotEmpty()) {
                                        sendControl(st.peerUserId, st.groupId, "next")
                                    }
                                } else {
                                    when {
                                        st.repeatMode == RepeatMode.ONE -> {
                                            p.seekTo(0L)
                                            p.playWhenReady = true
                                        }

                                        st.queue.isNotEmpty() -> skipNext()
                                        st.repeatMode == RepeatMode.ALL -> {
                                            p.seekTo(0L)
                                            p.playWhenReady = true
                                        }
                                    }
                                }
                            }
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            val nextIdx = currentCandidateIndex + 1
                            if (nextIdx < currentCandidates.size) {
                                Log.w(
                                    "PiccioJam",
                                    "Stream candidate #$currentCandidateIndex failed (${error.errorCodeName}) -> auto-failing over to candidate #$nextIdx",
                                )
                                currentCandidateIndex = nextIdx
                                _state.value = _state.value.copy(isBuffering = true, error = null)
                                playStreamCandidateOnMain(
                                    stream = currentCandidates[nextIdx],
                                    shouldPlay = currentShouldPlay,
                                    targetPosMs = currentTargetPosMs,
                                )
                            } else {
                                loadedTrackId?.let { musicService.invalidateStreamCache(it) }
                                _state.value = _state.value.copy(
                                    isBuffering = false,
                                    error = "Playback error: ${error.errorCodeName}",
                                )
                            }
                        }
                    },
                )
                exoPlayer = p
            }
    }

    private fun startPositionTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (_state.value.active) {
                withContext(Dispatchers.Main) {
                    val p = exoPlayer
                    if (p != null) {
                        val pos = p.currentPosition.coerceAtLeast(0L)
                        val dur = p.duration.takeIf { it > 0L } ?: _state.value.durationMs
                        if (pos > sessionMaxPosMs) {
                            sessionMaxPosMs = pos
                        }
                        _state.value = _state.value.copy(
                            positionMs = pos,
                            durationMs = dur,
                            isPlaying = p.isPlaying,
                        )
                    }
                }
                delay(450L)
            }
        }
    }

    private fun loadTrackList(key: String): List<JamTrack> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return runCatching {
            PiccioJson.decodeFromString(ListSerializer(JamTrack.serializer()), raw)
        }.getOrDefault(emptyList())
    }

    private fun saveTrackList(key: String, list: List<JamTrack>) {
        val raw = runCatching {
            PiccioJson.encodeToString(ListSerializer(JamTrack.serializer()), list)
        }.getOrNull() ?: return
        prefs.edit().putString(key, raw).apply()
    }

    companion object {
        private const val PREFS_MUSIC = "piccio_music_prefs"
        private const val KEY_RECENT = "recent_tracks_json"
        private const val KEY_LIKED = "liked_tracks_json"
    }
}
