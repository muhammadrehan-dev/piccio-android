package com.piccio.app.core.notifications

import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.piccio.app.MainActivity
import com.piccio.app.PiccioApplication
import com.piccio.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class CallForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "Piccio Call"
        val isVideo = intent?.getBooleanExtra(EXTRA_IS_VIDEO, false) ?: false

        val openPi = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                this.flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notif = NotificationCompat.Builder(this, CallNotificationManager.CHANNEL_ONGOING_CALL)
            .setSmallIcon(R.drawable.ic_piccio_notification)
            .setColor(0xFF0A84FF.toInt())
            .setContentTitle(title)
            .setContentText(
                if (isVideo) "End-to-end encrypted video call"
                else "End-to-end encrypted voice call",
            )
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setContentIntent(openPi)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val fgsType = if (isVideo) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            runCatching { startForeground(NOTIF_ID, notif, fgsType) }
                .onFailure { startForeground(NOTIF_ID, notif) }
        } else {
            startForeground(NOTIF_ID, notif)
        }
        return START_NOT_STICKY
    }

    companion object {
        private const val NOTIF_ID = 9002
        const val EXTRA_TITLE = "title"
        const val EXTRA_IS_VIDEO = "is_video"

        fun start(context: Context, title: String, isVideo: Boolean) {
            val intent = Intent(context, CallForegroundService::class.java).apply {
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_IS_VIDEO, isVideo)
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, CallForegroundService::class.java)) }
        }
    }
}

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == CallNotificationManager.ACTION_DECLINE_CALL) {
            val app = context.applicationContext as? PiccioApplication ?: return
            app.container.notifications.dismissIncomingCallNotification()
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    app.container.callEngine.rejectIncomingCall("declined")
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
