package com.piccio.app.core.notifications

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Native Android VoIP audio router & call tone engine:
 * - Plays system incoming ringtone + repeating vibration on incoming calls (respects Silent/Vibrate)
 * - Plays telephony ringback tone ("Ringing...") when the remote phone is ringing
 * - Switches AudioManager to MODE_IN_COMMUNICATION for low-latency VoIP audio + hardware AEC
 * - Uses Android 12+ `setCommunicationDevice(TYPE_BUILTIN_SPEAKER)` so loudspeaker engages
 *   full dual/external speakers instead of getting stuck on the earpiece
 * - Cleanly stops tones, restores normal audio mode & abandons focus on call end
 */
class CallAudioController(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val powerManager =
        appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
    private var focusRequest: AudioFocusRequest? = null

    private val proximityLock = Any()
    private var proximityWakeLock: PowerManager.WakeLock? = null

    @Volatile
    private var preferredSpeakerOn = false

    @Volatile
    private var inCallRoutingActive = false

    @Volatile
    private var bluetoothScoStarted = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private var audioDeviceCallback: AudioDeviceCallback? = null

    private val toneLock = Any()
    private var incomingRingPlayer: MediaPlayer? = null
    private var outgoingRingbackGen: ToneGenerator? = null

    @Suppress("DEPRECATION")
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    @Suppress("DEPRECATION")
    fun startIncomingRingtone() {
        synchronized(toneLock) {
            stopOutgoingRingbackLocked()
            if (incomingRingPlayer != null) return

            val ringerMode = audioManager.ringerMode
            if (ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                runCatching {
                    val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    if (uri != null) {
                        val mp = MediaPlayer().apply {
                            setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                    .build(),
                            )
                            setDataSource(appContext, uri)
                            isLooping = true
                            prepare()
                            start()
                        }
                        incomingRingPlayer = mp
                    }
                }
            }

            if (ringerMode == AudioManager.RINGER_MODE_NORMAL ||
                ringerMode == AudioManager.RINGER_MODE_VIBRATE
            ) {
                runCatching {
                    val pattern = longArrayOf(0L, 600L, 1000L)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
                    } else {
                        vibrator?.vibrate(pattern, 0)
                    }
                }
            }
        }
    }

    fun startOutgoingRingback() {
        synchronized(toneLock) {
            stopIncomingRingtoneLocked()
            if (outgoingRingbackGen != null) return
            runCatching {
                val gen = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 75)
                gen.startTone(ToneGenerator.TONE_SUP_RINGTONE)
                outgoingRingbackGen = gen
            }
        }
    }

    fun stopTones() {
        synchronized(toneLock) {
            stopIncomingRingtoneLocked()
            stopOutgoingRingbackLocked()
        }
    }

    private fun stopIncomingRingtoneLocked() {
        runCatching {
            incomingRingPlayer?.stop()
        }
        runCatching {
            incomingRingPlayer?.release()
        }
        incomingRingPlayer = null
        runCatching { vibrator?.cancel() }
    }

    private fun stopOutgoingRingbackLocked() {
        runCatching {
            outgoingRingbackGen?.stopTone()
        }
        runCatching {
            outgoingRingbackGen?.release()
        }
        outgoingRingbackGen = null
    }

    @Suppress("DEPRECATION")
    fun configureForCall(speakerOn: Boolean) {
        stopTones()
        requestAudioFocus()
        inCallRoutingActive = true
        preferredSpeakerOn = speakerOn
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        registerDeviceCallbackOnce()
        applyAudioRoute(speakerOn = speakerOn, preferExternal = true)
    }

    @Suppress("DEPRECATION")
    fun setSpeakerphone(enabled: Boolean) {
        preferredSpeakerOn = enabled
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        applyAudioRoute(speakerOn = enabled, preferExternal = false)
    }

    @Suppress("DEPRECATION")
    private fun findConnectedBluetoothOrWiredDevice(): AudioDeviceInfo? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val devices = audioManager.availableCommunicationDevices
            return devices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
            } ?: devices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET
            }
        }
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        return outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
        } ?: outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }
    }

    @Suppress("DEPRECATION")
    fun hasExternalHeadsetConnected(): Boolean = findConnectedBluetoothOrWiredDevice() != null

    @Suppress("DEPRECATION")
    private fun applyAudioRoute(speakerOn: Boolean, preferExternal: Boolean) {
        val external = findConnectedBluetoothOrWiredDevice()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val devices = audioManager.availableCommunicationDevices
            val target = when {
                // When starting a call/voice chat, ALWAYS prefer Bluetooth or wired headset if connected
                preferExternal && external != null -> external
                // When user explicitly toggles speaker ON, route to built-in speaker
                speakerOn -> devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                // Otherwise prefer external headset over built-in earpiece
                external != null -> external
                else -> devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
            }
            if (target != null) {
                runCatching { audioManager.setCommunicationDevice(target) }
                audioManager.isSpeakerphoneOn = (target.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
            } else {
                runCatching { audioManager.clearCommunicationDevice() }
                audioManager.isSpeakerphoneOn = speakerOn && external == null
            }
        } else {
            // Android 7-11 legacy routing: Bluetooth SCO > Wired headset > Speaker > Earpiece
            val isBt = external != null && (
                external.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    external.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                )
            val isWired = external != null && !isBt
            if ((preferExternal || !speakerOn) && isBt) {
                audioManager.isSpeakerphoneOn = false
                runCatching {
                    audioManager.startBluetoothSco()
                    audioManager.isBluetoothScoOn = true
                    bluetoothScoStarted = true
                }
            } else if ((preferExternal || !speakerOn) && isWired) {
                stopBluetoothScoIfNeeded()
                audioManager.isSpeakerphoneOn = false
            } else {
                stopBluetoothScoIfNeeded()
                audioManager.isSpeakerphoneOn = speakerOn
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun stopBluetoothScoIfNeeded() {
        if (bluetoothScoStarted || audioManager.isBluetoothScoOn) {
            runCatching {
                audioManager.isBluetoothScoOn = false
                audioManager.stopBluetoothSco()
            }
            bluetoothScoStarted = false
        }
    }

    private fun registerDeviceCallbackOnce() {
        if (audioDeviceCallback != null) return
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                if (!inCallRoutingActive) return
                val hasNewHeadset = addedDevices?.any { d ->
                    d.isSink && (
                        d.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            d.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                            d.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                            d.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                            d.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                            d.type == AudioDeviceInfo.TYPE_USB_HEADSET
                        )
                } == true
                if (hasNewHeadset) {
                    applyAudioRoute(speakerOn = false, preferExternal = true)
                }
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                if (!inCallRoutingActive) return
                if (!hasExternalHeadsetConnected()) {
                    applyAudioRoute(speakerOn = preferredSpeakerOn, preferExternal = false)
                }
            }
        }
        audioDeviceCallback = cb
        runCatching { audioManager.registerAudioDeviceCallback(cb, mainHandler) }
    }

    private fun unregisterDeviceCallback() {
        audioDeviceCallback?.let { cb ->
            runCatching { audioManager.unregisterAudioDeviceCallback(cb) }
        }
        audioDeviceCallback = null
    }

    /**
     * Native proximity screen-off during earpiece voice calls (just like system Phone/WhatsApp):
     * turns screen OFF & blocks accidental cheek touches when the phone is held near the ear,
     * and wakes back up when moved away. Always released on speakerphone, video, or call end.
     */
    fun updateProximityScreenOff(enabled: Boolean) {
        synchronized(proximityLock) {
            if (enabled) {
                if (proximityWakeLock?.isHeld == true) return
                runCatching {
                    if (powerManager.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
                        val wl = powerManager.newWakeLock(
                            PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK,
                            "piccio:call_proximity",
                        )
                        wl.setReferenceCounted(false)
                        wl.acquire(4 * 60 * 60 * 1000L) // safety timeout 4h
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

    @Suppress("DEPRECATION")
    fun resetAudio() {
        inCallRoutingActive = false
        unregisterDeviceCallback()
        updateProximityScreenOff(false)
        stopTones()
        stopBluetoothScoIfNeeded()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { audioManager.clearCommunicationDevice() }
        }
        audioManager.isSpeakerphoneOn = false
        audioManager.mode = AudioManager.MODE_NORMAL
        abandonAudioFocus()
    }

    @Suppress("DEPRECATION")
    private fun requestAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attrs)
                .setAcceptsDelayedFocusGain(false)
                .build()
            focusRequest = req
            audioManager.requestAudioFocus(req)
        } else {
            audioManager.requestAudioFocus(
                null,
                AudioManager.STREAM_VOICE_CALL,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT,
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            focusRequest = null
        } else {
            audioManager.abandonAudioFocus(null)
        }
    }
}
