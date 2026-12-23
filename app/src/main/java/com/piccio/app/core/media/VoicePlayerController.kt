package com.piccio.app.core.media

import android.media.MediaPlayer
import android.os.Build
import com.piccio.app.data.model.ChatMessage
import com.piccio.app.data.repository.ChatEngine
import com.piccio.app.data.repository.MediaRepository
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

data class VoicePlaybackState(
    val messageId: String? = null,
    val conversationId: String? = null,
    val senderTitle: String = "",
    val isPlaying: Boolean = false,
    val progress: Float = 0f,
    val elapsedSec: Int = 0,
    val totalSec: Int = 1,
    val speed: Float = 1.0f,
)

/**
 * App-wide voice message player so voice notes:
 * 1. Can be scrubbed / started from ANY point on the waveform (`playFrom`).
 * 2. Continue playing smoothly even if the user leaves the chat and navigates anywhere in Piccio.
 */
class VoicePlayerController(
    private val mediaRepo: MediaRepository,
    private val chatEngine: ChatEngine,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(VoicePlaybackState())
    val state: StateFlow<VoicePlaybackState> = _state.asStateFlow()

    private var player: MediaPlayer? = null
    private var progressJob: Job? = null

    fun togglePlay(
        msg: ChatMessage,
        senderTitle: String,
        onError: (String) -> Unit = {},
    ) {
        val current = _state.value
        val existing = player
        if (current.messageId == msg.id && existing != null) {
            runCatching {
                if (existing.isPlaying) {
                    existing.pause()
                    _state.value = current.copy(isPlaying = false)
                    progressJob?.cancel()
                } else {
                    applySpeed(existing, current.speed)
                    existing.start()
                    _state.value = current.copy(isPlaying = true)
                    startProgressLoop()
                }
            }.onFailure {
                stop()
                onError("Voice playback failed: ${it.message}")
            }
            return
        }
        playFrom(msg = msg, senderTitle = senderTitle, fraction = 0f, onError = onError)
    }

    /**
     * Seek to [fraction] (0f..1f) and start playing from that exact point — even if
     * the message wasn't loaded yet!
     */
    fun playFrom(
        msg: ChatMessage,
        senderTitle: String,
        fraction: Float,
        onError: (String) -> Unit = {},
    ) {
        val media = msg.media ?: return
        val clamped = fraction.coerceIn(0f, 0.99f)
        val current = _state.value
        val existing = player

        if (current.messageId == msg.id && existing != null) {
            runCatching {
                val dur = existing.duration.coerceAtLeast(1)
                val targetMs = (dur * clamped).toInt().coerceIn(0, dur)
                existing.seekTo(targetMs)
                if (!existing.isPlaying) {
                    applySpeed(existing, current.speed)
                    existing.start()
                }
                _state.value = current.copy(
                    isPlaying = true,
                    progress = clamped,
                    elapsedSec = targetMs / 1000,
                    totalSec = (dur / 1000).coerceAtLeast(1),
                )
                startProgressLoop()
            }.onFailure {
                stop()
                onError("Seek failed: ${it.message}")
            }
            return
        }

        scope.launch {
            runCatching {
                val file = withContext(Dispatchers.IO) {
                    mediaRepo.downloadAndDecrypt(msg.id, media)
                }
                if (!msg.isOutgoing) {
                    launch(Dispatchers.IO) { runCatching { chatEngine.markVoiceNotePlayed(msg) } }
                }

                releasePlayerOnly()
                val speed = _state.value.speed
                val mp = MediaPlayer().apply {
                    setDataSource(file.absolutePath)
                    setOnCompletionListener {
                        progressJob?.cancel()
                        releasePlayerOnly()
                        _state.value = VoicePlaybackState(speed = _state.value.speed)
                    }
                    prepare()
                }
                val dur = mp.duration.coerceAtLeast(1)
                val targetMs = (dur * clamped).toInt().coerceIn(0, dur)
                if (targetMs > 0) {
                    mp.seekTo(targetMs)
                }
                applySpeed(mp, speed)
                mp.start()
                player = mp
                _state.value = VoicePlaybackState(
                    messageId = msg.id,
                    conversationId = msg.conversationId,
                    senderTitle = senderTitle,
                    isPlaying = true,
                    progress = clamped,
                    elapsedSec = targetMs / 1000,
                    totalSec = (dur / 1000).coerceAtLeast(1),
                    speed = speed,
                )
                startProgressLoop()
            }.onFailure {
                stop()
                onError("Voice playback failed: ${it.message}")
            }
        }
    }

    fun toggleCurrentPlayPause() {
        val current = _state.value
        val existing = player ?: return
        runCatching {
            if (existing.isPlaying) {
                existing.pause()
                _state.value = current.copy(isPlaying = false)
                progressJob?.cancel()
            } else {
                applySpeed(existing, current.speed)
                existing.start()
                _state.value = current.copy(isPlaying = true)
                startProgressLoop()
            }
        }
    }

    fun seekCurrentTo(fraction: Float) {
        val current = _state.value
        val existing = player ?: return
        val clamped = fraction.coerceIn(0f, 0.99f)
        runCatching {
            val dur = existing.duration.coerceAtLeast(1)
            val targetMs = (dur * clamped).toInt().coerceIn(0, dur)
            existing.seekTo(targetMs)
            _state.value = current.copy(
                progress = clamped,
                elapsedSec = targetMs / 1000,
                totalSec = (dur / 1000).coerceAtLeast(1),
            )
        }
    }

    fun cycleSpeed() {
        val current = _state.value
        val next = when {
            current.speed < 1.25f -> 1.5f
            current.speed < 1.75f -> 2.0f
            else -> 1.0f
        }
        _state.value = current.copy(speed = next)
        player?.let { mp ->
            if (runCatching { mp.isPlaying }.getOrDefault(false)) {
                applySpeed(mp, next)
            }
        }
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        releasePlayerOnly()
        _state.value = VoicePlaybackState(speed = _state.value.speed)
    }

    private fun releasePlayerOnly() {
        runCatching {
            player?.stop()
        }
        runCatching {
            player?.release()
        }
        player = null
    }

    private fun applySpeed(mp: MediaPlayer, speed: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                mp.playbackParams = mp.playbackParams.setSpeed(speed)
            }
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (_state.value.isPlaying) {
                val mp = player
                if (mp != null) {
                    runCatching {
                        val dur = mp.duration.coerceAtLeast(1)
                        val pos = mp.currentPosition.coerceIn(0, dur)
                        _state.value = _state.value.copy(
                            progress = pos.toFloat() / dur.toFloat(),
                            elapsedSec = pos / 1000,
                            totalSec = (dur / 1000).coerceAtLeast(1),
                        )
                    }
                }
                delay(65L)
            }
        }
    }
}
