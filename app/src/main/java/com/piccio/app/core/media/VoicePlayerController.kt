package com.piccio.app.core.media

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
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
    val isEarpieceMode: Boolean = false,
)

/**
 * App-wide voice message player so voice notes:
 * 1. Can be scrubbed / started from ANY point on the waveform (`playFrom`).
 * 2. Continue playing smoothly even if the user leaves the chat and navigates anywhere in Piccio.
 * 3. Automatically switch to the front earpiece speaker & turn the screen off when held near the ear
 *    (unless wired/Bluetooth earphones are connected), then seamlessly return to the main speaker
 *    and wake the screen when moved away.
 */
class VoicePlayerController(
    private val context: Context,
    private val mediaRepo: MediaRepository,
    private val chatEngine: ChatEngine,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val proximitySensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(VoicePlaybackState())
    val state: StateFlow<VoicePlaybackState> = _state.asStateFlow()

    private var player: MediaPlayer? = null
    private var currentFilePath: String? = null
    private var progressJob: Job? = null

    private var proximityRegistered = false
    private var isNearEar = false
    private var proximityWakeLock: PowerManager.WakeLock? = null
    private val proximityLock = Any()
    private var audioDeviceCallback: AudioDeviceCallback? = null

    private val proximityListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            if (event == null || event.sensor.type != Sensor.TYPE_PROXIMITY) return
            if (!_state.value.isPlaying) return
            if (hasExternalHeadsetConnected()) {
                if (isNearEar) {
                    isNearEar = false
                    updateProximityScreenOff(false)
                    switchAudioOutput(earpiece = false)
                }
                return
            }
            val maxRange = proximitySensor?.maximumRange ?: 5f
            val near = event.values[0] < minOf(maxRange, 5f)
            if (near == isNearEar) return
            isNearEar = near
            updateProximityScreenOff(near)
            switchAudioOutput(earpiece = near)
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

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
                    stopProximityAndRestoreAudio()
                } else {
                    applySpeed(existing, current.speed)
                    existing.start()
                    _state.value = current.copy(isPlaying = true)
                    startProximityMonitoring()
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
                    startProximityMonitoring()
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
                stopProximityAndRestoreAudio()
                currentFilePath = file.absolutePath
                val speed = _state.value.speed
                val mp = buildMediaPlayer(file.absolutePath, earpiece = false)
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
                    isEarpieceMode = false,
                )
                startProximityMonitoring()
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
                stopProximityAndRestoreAudio()
            } else {
                applySpeed(existing, current.speed)
                existing.start()
                _state.value = current.copy(isPlaying = true)
                startProximityMonitoring()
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
        currentFilePath = null
        stopProximityAndRestoreAudio()
        _state.value = VoicePlaybackState(speed = _state.value.speed)
    }

    private fun buildMediaPlayer(filePath: String, earpiece: Boolean): MediaPlayer {
        val attrs = AudioAttributes.Builder()
            .setUsage(
                if (earpiece) AudioAttributes.USAGE_VOICE_COMMUNICATION
                else AudioAttributes.USAGE_MEDIA,
            )
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        return MediaPlayer().apply {
            setAudioAttributes(attrs)
            setDataSource(filePath)
            setOnCompletionListener {
                progressJob?.cancel()
                releasePlayerOnly()
                currentFilePath = null
                stopProximityAndRestoreAudio()
                _state.value = VoicePlaybackState(speed = _state.value.speed)
            }
            prepare()
        }
    }

    /**
     * Seamlessly re-routes MediaPlayer between main loudspeaker (USAGE_MEDIA) and
     * front ear speaker (USAGE_VOICE_COMMUNICATION + MODE_IN_COMMUNICATION).
     */
    @Suppress("DEPRECATION")
    private fun switchAudioOutput(earpiece: Boolean) {
        val path = currentFilePath ?: return
        val oldPlayer = player ?: return
        val current = _state.value
        if (!current.isPlaying) return

        runCatching {
            val savedPos = runCatching { oldPlayer.currentPosition }.getOrDefault(0)
            // Rewind 200ms when raising to ear so the listener never misses a syllable
            val resumePos = if (earpiece) (savedPos - 200).coerceAtLeast(0) else savedPos

            releasePlayerOnly()

            if (earpiece) {
                audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val earpieceDev = audioManager.availableCommunicationDevices
                        .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                    if (earpieceDev != null) {
                        runCatching { audioManager.setCommunicationDevice(earpieceDev) }
                    }
                } else {
                    audioManager.isSpeakerphoneOn = false
                }
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching { audioManager.clearCommunicationDevice() }
                }
                audioManager.isSpeakerphoneOn = false
                audioManager.mode = AudioManager.MODE_NORMAL
            }

            val nextPlayer = buildMediaPlayer(path, earpiece = earpiece)
            val dur = nextPlayer.duration.coerceAtLeast(1)
            val targetMs = resumePos.coerceIn(0, (dur - 50).coerceAtLeast(0))
            if (targetMs > 0) {
                nextPlayer.seekTo(targetMs)
            }
            applySpeed(nextPlayer, current.speed)
            nextPlayer.start()
            player = nextPlayer
            _state.value = _state.value.copy(isEarpieceMode = earpiece)
        }.onFailure { err ->
            Log.w("PiccioVoice", "Audio route switch failed: ${err.message}")
        }
    }

    private fun startProximityMonitoring() {
        registerHeadsetCallbackOnce()
        val sensor = proximitySensor ?: return
        if (proximityRegistered) return
        runCatching {
            sensorManager?.registerListener(proximityListener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
            proximityRegistered = true
        }
    }

    private fun registerHeadsetCallbackOnce() {
        if (audioDeviceCallback != null) return
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                if (!_state.value.isPlaying) return
                val addedExternal = addedDevices?.any { d ->
                    d.isSink && (
                        d.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                            d.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                            d.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                            d.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                            d.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            d.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                        )
                } == true
                if (addedExternal && (isNearEar || _state.value.isEarpieceMode)) {
                    // Earphones/Bluetooth connected mid-playback: exit earpiece mode & send audio straight to headset
                    isNearEar = false
                    updateProximityScreenOff(false)
                    switchAudioOutput(earpiece = false)
                }
            }
        }
        audioDeviceCallback = cb
        runCatching { audioManager.registerAudioDeviceCallback(cb, mainHandler) }
    }

    private fun unregisterHeadsetCallback() {
        audioDeviceCallback?.let { cb ->
            runCatching { audioManager.unregisterAudioDeviceCallback(cb) }
        }
        audioDeviceCallback = null
    }

    @Suppress("DEPRECATION")
    private fun stopProximityAndRestoreAudio() {
        unregisterHeadsetCallback()
        if (proximityRegistered) {
            runCatching { sensorManager?.unregisterListener(proximityListener) }
            proximityRegistered = false
        }
        val wasEarpiece = isNearEar || _state.value.isEarpieceMode
        isNearEar = false
        updateProximityScreenOff(false)
        if (wasEarpiece) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching { audioManager.clearCommunicationDevice() }
            }
            runCatching {
                audioManager.isSpeakerphoneOn = false
                audioManager.mode = AudioManager.MODE_NORMAL
            }
        }
    }

    private fun updateProximityScreenOff(enabled: Boolean) {
        synchronized(proximityLock) {
            if (enabled) {
                if (proximityWakeLock?.isHeld == true) return
                runCatching {
                    if (powerManager.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
                        val wl = powerManager.newWakeLock(
                            PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK,
                            "piccio:voice_proximity",
                        )
                        wl.setReferenceCounted(false)
                        wl.acquire(30 * 60 * 1000L) // safety timeout 30 min
                        proximityWakeLock = wl
                    }
                }
            } else {
                val wl = proximityWakeLock
                proximityWakeLock = null
                if (wl != null && wl.isHeld) {
                    runCatching {
                        wl.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY)
                    }.onFailure {
                        runCatching { wl.release() }
                    }
                }
            }
        }
    }

    private fun hasExternalHeadsetConnected(): Boolean {
        return runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { d ->
                d.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    d.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    d.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    d.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    d.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    d.type == AudioDeviceInfo.TYPE_BLE_HEADSET
            }
        }.getOrDefault(false)
    }

    private fun releasePlayerOnly() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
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
