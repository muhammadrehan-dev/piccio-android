package com.piccio.app.core.notifications

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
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
    private var focusRequest: AudioFocusRequest? = null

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
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        setSpeakerphone(speakerOn)
    }

    @Suppress("DEPRECATION")
    fun setSpeakerphone(enabled: Boolean) {
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val devices = audioManager.availableCommunicationDevices
            if (enabled) {
                val speaker = devices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                }
                if (speaker != null) {
                    audioManager.setCommunicationDevice(speaker)
                }
            } else {
                val preferred = devices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                        it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                } ?: devices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                }
                if (preferred != null) {
                    audioManager.setCommunicationDevice(preferred)
                } else {
                    audioManager.clearCommunicationDevice()
                }
            }
        }
        audioManager.isSpeakerphoneOn = enabled
    }

    @Suppress("DEPRECATION")
    fun resetAudio() {
        stopTones()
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
