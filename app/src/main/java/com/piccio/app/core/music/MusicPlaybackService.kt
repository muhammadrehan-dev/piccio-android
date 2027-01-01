package com.piccio.app.core.music

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.piccio.app.MainActivity
import com.piccio.app.PiccioApplication
import com.piccio.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Foreground MediaPlayback Service & Native Android MediaStyle Notification Control Panel.
 *
 * - Keeps ExoPlayer audio playing smoothly in the background and with the screen locked
 * - Displays album artwork, track title, artist, Jam status, interactive seekbar (Android 10+),
 *   and Previous / Play-Pause / Next / Close buttons in the notification shade & lock screen
 * - Supports Bluetooth / wired headset media controls via Android MediaSession
 */
class MusicPlaybackService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null
    private var artworkJob: Job? = null
    private var mediaSession: MediaSession? = null
    private var isForegroundStarted: Boolean = false

    private var lastNotifSignature: String? = null
    private var lastArtworkTrackId: String? = null
    private var currentArtwork: Bitmap? = null
    private var lastPlaybackStatePushMs: Long = 0L

    private val artHttp = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val artCache = ConcurrentHashMap<String, Bitmap>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        initMediaSession()
        startObservingJamEngine()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val engine = (application as? PiccioApplication)?.container?.jamEngine
        if (engine == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        when (intent?.action) {
            ACTION_LIKE -> {
                engine.state.value.track?.let { tr -> engine.toggleLike(tr) }
                updateFromState(engine.state.value, forceNotif = true)
                return START_NOT_STICKY
            }

            ACTION_PLAY_PAUSE -> {
                engine.togglePlayPause()
                updateFromState(engine.state.value, forceNotif = true)
                return START_NOT_STICKY
            }

            ACTION_NEXT -> {
                engine.skipNext()
                updateFromState(engine.state.value, forceNotif = true)
                return START_NOT_STICKY
            }

            ACTION_PREV -> {
                engine.skipPrevious()
                updateFromState(engine.state.value, forceNotif = true)
                return START_NOT_STICKY
            }

            ACTION_STOP -> {
                stopPlaybackAndService(engine)
                return START_NOT_STICKY
            }
        }

        val st = engine.state.value
        if (!st.active || st.track == null) {
            // Satisfy Android 8+ startForegroundService contract before stopping cleanly
            val placeholder = buildPlaceholderNotification()
            promoteToForeground(placeholder)
            stopSelfSafely()
            return START_NOT_STICKY
        }

        updateFromState(st, forceNotif = true)
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep music playing if user swipes app from Recents while music is actively playing;
        // stop cleanly if paused.
        val engine = (application as? PiccioApplication)?.container?.jamEngine
        if (engine == null || !engine.state.value.isPlaying) {
            stopSelfSafely()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        observerJob?.cancel()
        artworkJob?.cancel()
        serviceScope.cancel()
        runCatching {
            mediaSession?.isActive = false
            mediaSession?.release()
        }
        mediaSession = null
        super.onDestroy()
    }

    private fun initMediaSession() {
        val session = MediaSession(this, "PiccioMusicSession")
        session.setCallback(
            object : MediaSession.Callback() {
                private fun engine(): JamEngine? =
                    (application as? PiccioApplication)?.container?.jamEngine

                override fun onPlay() {
                    val eng = engine() ?: return
                    if (!eng.state.value.isPlaying) eng.togglePlayPause()
                }

                override fun onPause() {
                    val eng = engine() ?: return
                    if (eng.state.value.isPlaying) eng.togglePlayPause()
                }

                override fun onSkipToNext() {
                    engine()?.skipNext()
                }

                override fun onSkipToPrevious() {
                    engine()?.skipPrevious()
                }

                override fun onSeekTo(pos: Long) {
                    engine()?.seekTo(pos)
                }

                override fun onStop() {
                    val eng = engine() ?: return
                    stopPlaybackAndService(eng)
                }
            },
        )
        session.isActive = true
        mediaSession = session
    }

    private fun stopPlaybackAndService(engine: JamEngine) {
        val st = engine.state.value
        if (st.isJamSynced) {
            engine.sendControl(st.peerUserId, st.groupId, "stop")
        } else {
            engine.stopLocalPlayback()
        }
        stopSelfSafely()
    }

    private fun startObservingJamEngine() {
        val engine = (application as? PiccioApplication)?.container?.jamEngine ?: return
        observerJob?.cancel()
        observerJob = serviceScope.launch {
            engine.state.collectLatest { st ->
                if (!st.active || st.track == null) {
                    stopSelfSafely()
                } else {
                    updateFromState(st, forceNotif = false)
                }
            }
        }
    }

    private fun updateFromState(state: JamSessionState, forceNotif: Boolean) {
        val track = state.track ?: return

        // Load artwork asynchronously once per trackId
        if (lastArtworkTrackId != track.trackId) {
            lastArtworkTrackId = track.trackId
            currentArtwork = artCache[track.trackId]
            if (currentArtwork == null && !track.artworkUrl.isNullOrBlank()) {
                fetchArtworkAsync(track.trackId, track.artworkUrl)
            }
        }

        val engine = (application as? PiccioApplication)?.container?.jamEngine
        val isLiked = engine?.isLiked(track.trackId) == true
        val now = System.currentTimeMillis()
        val sig = "${track.trackId}|${state.isPlaying}|${state.isBuffering}|${state.isJamSynced}|$isLiked|${currentArtwork != null}"
        val metadataChanged = sig != lastNotifSignature

        if (metadataChanged || forceNotif || (now - lastPlaybackStatePushMs >= 1_500L)) {
            pushMediaSessionState(state, track, pushMetadata = metadataChanged || forceNotif)
            lastPlaybackStatePushMs = now
        }

        if (metadataChanged || forceNotif) {
            lastNotifSignature = sig
            val notif = buildMediaNotification(state, track)
            if (state.isPlaying || state.isBuffering || !isForegroundStarted) {
                promoteToForeground(notif)
            } else {
                // Keep visible in shade when paused, but allow user to swipe it away cleanly
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    runCatching { stopForeground(STOP_FOREGROUND_DETACH) }
                } else {
                    @Suppress("DEPRECATION")
                    runCatching { stopForeground(false) }
                }
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(NOTIF_ID, notif)
            }
        }
    }

    private fun pushMediaSessionState(state: JamSessionState, track: JamTrack, pushMetadata: Boolean) {
        val session = mediaSession ?: return
        if (pushMetadata) {
            val metaBuilder = MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, track.trackId)
                .putString(MediaMetadata.METADATA_KEY_TITLE, track.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, track.artist)
                .putString(
                    MediaMetadata.METADATA_KEY_ALBUM,
                    if (state.isJamSynced) "Piccio Haze • Jam Live" else "Piccio Haze",
                )
                .putLong(
                    MediaMetadata.METADATA_KEY_DURATION,
                    state.durationMs.takeIf { it > 0L } ?: track.durationMs,
                )
            currentArtwork?.let { bmp ->
                metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, bmp)
                metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ART, bmp)
            }
            session.setMetadata(metaBuilder.build())
        }

        val pbState = when {
            state.isBuffering -> PlaybackState.STATE_BUFFERING
            state.isPlaying -> PlaybackState.STATE_PLAYING
            else -> PlaybackState.STATE_PAUSED
        }
        val speed = if (state.isPlaying) 1.0f else 0.0f
        val actions = PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_SKIP_TO_PREVIOUS or
            PlaybackState.ACTION_SKIP_TO_NEXT or
            PlaybackState.ACTION_SEEK_TO or
            PlaybackState.ACTION_STOP

        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .setState(pbState, state.positionMs.coerceAtLeast(0L), speed)
                .build(),
        )
    }

    @Suppress("DEPRECATION")
    private fun buildMediaNotification(state: JamSessionState, track: JamTrack): Notification {
        val engine = (application as? PiccioApplication)?.container?.jamEngine
        val isLiked = engine?.isLiked(track.trackId) == true

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_MUSIC, true)
        }
        val openPi = PendingIntent.getActivity(
            this,
            NOTIF_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val likePi = actionPendingIntent(ACTION_LIKE, 100)
        val prevPi = actionPendingIntent(ACTION_PREV, 101)
        val playPausePi = actionPendingIntent(ACTION_PLAY_PAUSE, 102)
        val nextPi = actionPendingIntent(ACTION_NEXT, 103)
        val stopPi = actionPendingIntent(ACTION_STOP, 104)

        val isPlayingOrLoading = state.isPlaying || state.isBuffering
        val playPauseIconRes = if (isPlayingOrLoading) {
            R.drawable.ic_media_pause_clean
        } else {
            R.drawable.ic_media_play_clean
        }
        val playPauseLabel = if (isPlayingOrLoading) "Pause" else "Play"
        val likeIconRes = if (isLiked) R.drawable.ic_media_heart_filled else R.drawable.ic_media_heart_outline

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_MUSIC_PLAYBACK).apply {
                // On Android 11+ system Media Carousel renders sleek dark blur automatically;
                // on Android 8-10 avoid muddy beige/olive palette extraction from light album covers
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    setColorized(true)
                } else {
                    setColorized(false)
                }
            }
        } else {
            Notification.Builder(this)
        }

        // Compact view shows Previous (1), Play/Pause (2), Next (3); Expanded view adds Like (0) & Close (4)
        val mediaStyle = Notification.MediaStyle()
            .setShowActionsInCompactView(1, 2, 3)
        mediaSession?.sessionToken?.let { token ->
            mediaStyle.setMediaSession(token)
        }

        val subtitle = when {
            state.isBuffering -> "Buffering • ${track.artist}"
            state.isJamSynced -> "${track.artist} • Jam Live"
            else -> track.artist
        }

        builder
            .setSmallIcon(R.drawable.ic_piccio_notification)
            .setColor(0xFFEBEBF5.toInt())
            .setContentTitle(track.title)
            .setContentText(subtitle)
            .setSubText(if (state.isJamSynced) "Jam Live" else "Piccio Haze")
            .setContentIntent(openPi)
            .setDeleteIntent(stopPi)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(isPlayingOrLoading)
            .setStyle(mediaStyle)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, likeIconRes),
                    if (isLiked) "Unlike" else "Like",
                    likePi,
                ).build(),
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_media_prev_clean),
                    "Previous",
                    prevPi,
                ).build(),
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, playPauseIconRes),
                    playPauseLabel,
                    playPausePi,
                ).build(),
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_media_next_clean),
                    "Next",
                    nextPi,
                ).build(),
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_media_close_clean),
                    "Close",
                    stopPi,
                ).build(),
            )

        currentArtwork?.let { builder.setLargeIcon(it) }
        return builder.build()
    }

    @Suppress("DEPRECATION")
    private fun buildPlaceholderNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_MUSIC_PLAYBACK)
        } else {
            Notification.Builder(this)
        }
        return builder
            .setSmallIcon(R.drawable.ic_piccio_notification)
            .setColor(0xFFEBEBF5.toInt())
            .setContentTitle("Piccio Haze")
            .setContentText("Preparing playback...")
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun actionPendingIntent(action: String, reqCode: Int): PendingIntent {
        val intent = Intent(this, MusicPlaybackService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun promoteToForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                startForeground(
                    NOTIF_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
            }.onFailure {
                runCatching { startForeground(NOTIF_ID, notification) }
            }
        } else {
            runCatching { startForeground(NOTIF_ID, notification) }
        }
        isForegroundStarted = true
    }

    private fun stopSelfSafely() {
        isForegroundStarted = false
        lastNotifSignature = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        } else {
            @Suppress("DEPRECATION")
            runCatching { stopForeground(true) }
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIF_ID)
        stopSelf()
    }

    private fun fetchArtworkAsync(trackId: String, url: String) {
        artworkJob?.cancel()
        artworkJob = serviceScope.launch(Dispatchers.IO) {
            val bmp = runCatching {
                val req = Request.Builder().url(url).get().build()
                artHttp.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val bytes = resp.body.bytes()
                    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@use null
                    if (decoded.width > 384 || decoded.height > 384) {
                        val scale = 384f / maxOf(decoded.width, decoded.height).toFloat()
                        val w = (decoded.width * scale).toInt().coerceAtLeast(1)
                        val h = (decoded.height * scale).toInt().coerceAtLeast(1)
                        Bitmap.createScaledBitmap(decoded, w, h, true).also {
                            if (it !== decoded) decoded.recycle()
                        }
                    } else {
                        decoded
                    }
                }
            }.getOrNull() ?: return@launch

            if (artCache.size > 24) artCache.clear()
            artCache[trackId] = bmp

            serviceScope.launch(Dispatchers.Main.immediate) {
                if (lastArtworkTrackId == trackId) {
                    currentArtwork = bmp
                    val engine = (application as? PiccioApplication)?.container?.jamEngine ?: return@launch
                    val st = engine.state.value
                    if (st.active && st.track?.trackId == trackId) {
                        updateFromState(st, forceNotif = true)
                    }
                }
            }
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val existing = nm.getNotificationChannel(CHANNEL_MUSIC_PLAYBACK)
        if (existing != null) return
        val ch = NotificationChannel(
            CHANNEL_MUSIC_PLAYBACK,
            "Music Playback",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Background playback & lock-screen controls for Piccio Haze"
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(ch)
    }

    companion object {
        const val CHANNEL_MUSIC_PLAYBACK = "piccio_music_playback"
        const val EXTRA_OPEN_MUSIC = "piccio_open_music"
        private const val NOTIF_ID = 9050

        private const val ACTION_LIKE = "com.piccio.app.music.ACTION_LIKE"
        private const val ACTION_PREV = "com.piccio.app.music.ACTION_PREV"
        private const val ACTION_PLAY_PAUSE = "com.piccio.app.music.ACTION_PLAY_PAUSE"
        private const val ACTION_NEXT = "com.piccio.app.music.ACTION_NEXT"
        private const val ACTION_STOP = "com.piccio.app.music.ACTION_STOP"

        fun start(context: Context) {
            val intent = Intent(context.applicationContext, MusicPlaybackService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.applicationContext.startForegroundService(intent)
                } else {
                    context.applicationContext.startService(intent)
                }
            }.onFailure { err ->
                Log.w("PiccioMusicSvc", "Failed to start MusicPlaybackService: ${err.message}")
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.applicationContext.stopService(
                    Intent(context.applicationContext, MusicPlaybackService::class.java),
                )
            }
        }
    }
}
