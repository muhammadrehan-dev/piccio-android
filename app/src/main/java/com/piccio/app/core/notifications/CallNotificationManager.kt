package com.piccio.app.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.graphics.drawable.IconCompat
import com.piccio.app.MainActivity
import com.piccio.app.PiccioApplication
import com.piccio.app.R
import com.piccio.app.data.model.CallType
import com.piccio.app.data.model.ChatMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class NotificationMessageLine(
    val senderName: String,
    val senderId: String,
    val senderAvatarUrl: String?,
    val text: String,
    val timestampMs: Long,
)

class CallNotificationManager(private val context: Context) {

    private val nm =
        context.applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private val avatarClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private val avatarBitmapCache = ConcurrentHashMap<String, Bitmap>()

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val msgChannel = NotificationChannel(
            CHANNEL_MESSAGES,
            "Messages",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "End-to-end encrypted chat messages"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 180, 120, 180)
            enableLights(true)
            lightColor = ACCENT_COLOR
            setShowBadge(true)
        }

        val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val ringAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val callChannel = NotificationChannel(
            CHANNEL_CALLS,
            "Incoming Calls",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Full-screen alerts for encrypted voice and video calls"
            setSound(ringtoneUri, ringAttrs)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 600, 400, 600, 400)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }

        val ongoingChannel = NotificationChannel(
            CHANNEL_ONGOING_CALL,
            "Active Call",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Ongoing encrypted call service"
        }

        nm.createNotificationChannel(msgChannel)
        nm.createNotificationChannel(callChannel)
        nm.createNotificationChannel(ongoingChannel)
    }

    /**
     * WhatsApp-style Android MessagingStyle notification:
     * - Circular sender profile photo (or monogram avatar)
     * - Stacked unread conversation history per chat
     * - Direct inline "Reply" action + "Mark as read" action
     * - Deep-links directly into the chat when tapped
     */
    suspend fun showWhatsAppMessageNotification(
        conversationId: String,
        conversationTitle: String,
        isGroup: Boolean,
        peerUserId: String?,
        groupId: String?,
        messages: List<NotificationMessageLine>,
        localUserName: String = "You",
    ) = withContext(Dispatchers.IO) {
        ensureChannels()
        if (messages.isEmpty()) return@withContext

        val notifId = notifIdForConversation(conversationId)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_CONVERSATION_ID, conversationId)
            putExtra(EXTRA_IS_GROUP, isGroup)
            putExtra(EXTRA_PEER_USER_ID, peerUserId)
            putExtra(EXTRA_GROUP_ID, groupId)
            putExtra(EXTRA_CONVERSATION_TITLE, conversationTitle)
        }
        val openPi = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        // Inline Reply RemoteInput (WhatsApp-style direct reply from shade)
        val remoteInput = RemoteInput.Builder(KEY_TEXT_REPLY)
            .setLabel("Reply")
            .build()

        val replyIntent = Intent(context, MessageNotificationActionReceiver::class.java).apply {
            action = ACTION_INLINE_REPLY
            putExtra(EXTRA_CONVERSATION_ID, conversationId)
            putExtra(EXTRA_IS_GROUP, isGroup)
            putExtra(EXTRA_PEER_USER_ID, peerUserId)
            putExtra(EXTRA_GROUP_ID, groupId)
            putExtra(EXTRA_CONVERSATION_TITLE, conversationTitle)
        }
        val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyPi = PendingIntent.getBroadcast(
            context,
            (conversationId + "_reply").hashCode(),
            replyIntent,
            replyFlags,
        )
        val replyAction = NotificationCompat.Action.Builder(
            R.drawable.ic_piccio_notification,
            "Reply",
            replyPi,
        )
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(true)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .build()

        // Mark as Read action (sends blue ticks without opening the app)
        val readIntent = Intent(context, MessageNotificationActionReceiver::class.java).apply {
            action = ACTION_MARK_READ
            putExtra(EXTRA_CONVERSATION_ID, conversationId)
        }
        val readPi = PendingIntent.getBroadcast(
            context,
            (conversationId + "_read").hashCode(),
            readIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val readAction = NotificationCompat.Action.Builder(
            R.drawable.ic_piccio_notification,
            "Mark as read",
            readPi,
        )
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .setShowsUserInterface(false)
            .build()

        val mePerson = Person.Builder()
            .setKey("me")
            .setName(localUserName)
            .build()

        val style = NotificationCompat.MessagingStyle(mePerson)
            .setGroupConversation(isGroup)
        if (isGroup) {
            style.setConversationTitle(conversationTitle)
        }

        // Cache sender Person objects with circular avatar bitmaps
        val personBySender = mutableMapOf<String, Person>()
        var latestSenderBitmap: Bitmap? = null

        for (line in messages.takeLast(8)) {
            val senderPerson = personBySender.getOrPut(line.senderId) {
                val bmp = loadCircularAvatarBitmap(line.senderAvatarUrl, line.senderName)
                latestSenderBitmap = bmp
                Person.Builder()
                    .setKey(line.senderId)
                    .setName(line.senderName)
                    .setIcon(IconCompat.createWithBitmap(bmp))
                    .build()
            }
            style.addMessage(line.text, line.timestampMs, senderPerson)
        }

        val lastLine = messages.last()
        val builder = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_piccio_notification)
            .setColor(ACCENT_COLOR)
            .setStyle(style)
            .setContentTitle(conversationTitle)
            .setContentText(lastLine.text)
            .setWhen(lastLine.timestampMs)
            .setShowWhen(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setGroup(GROUP_KEY_MESSAGES)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setContentIntent(openPi)
            .addAction(replyAction)
            .addAction(readAction)

        latestSenderBitmap?.let { builder.setLargeIcon(it) }

        nm.notify(notifId, builder.build())
    }

    /** Fallback simple notification when only an FCM hint exists without a decrypted body. */
    fun showMessageNotification(
        title: String,
        body: String,
        conversationId: String?,
    ) {
        ensureChannels()
        val notifId = notifIdForConversation(conversationId ?: title)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (conversationId != null) putExtra(EXTRA_CONVERSATION_ID, conversationId)
        }
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val avatar = createMonogramBitmap(title)
        val notif = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_piccio_notification)
            .setColor(ACCENT_COLOR)
            .setLargeIcon(avatar)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setGroup(GROUP_KEY_MESSAGES)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        nm.notify(notifId, notif)
    }

    fun cancelMessageNotification(conversationId: String) {
        nm.cancel(notifIdForConversation(conversationId))
    }

    private fun notifIdForConversation(conversationId: String): Int =
        (conversationId.hashCode() and 0x7fffffff).coerceAtLeast(100)

    private fun loadCircularAvatarBitmap(avatarUrl: String?, fallbackName: String): Bitmap {
        if (!avatarUrl.isNullOrBlank()) {
            avatarBitmapCache[avatarUrl]?.let { return it }
            val downloaded = runCatching {
                val req = Request.Builder().url(avatarUrl).get().build()
                avatarClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val bytes = resp.body.bytes()
                    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@use null
                    toCircularBitmap(decoded, 128).also { decoded.recycle() }
                }
            }.getOrNull()
            if (downloaded != null) {
                avatarBitmapCache[avatarUrl] = downloaded
                return downloaded
            }
        }
        return createMonogramBitmap(fallbackName)
    }

    private fun toCircularBitmap(src: Bitmap, sizePx: Int): Bitmap {
        val side = minOf(src.width, src.height)
        val x = (src.width - side) / 2
        val y = (src.height - side) / 2
        val square = Bitmap.createBitmap(src, x, y, side, side)
        val scaled = Bitmap.createScaledBitmap(square, sizePx, sizePx, true)
        if (square != src) square.recycle()

        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = Rect(0, 0, sizePx, sizePx)
        canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(scaled, rect, rect, paint)
        scaled.recycle()
        return out
    }

    private fun createMonogramBitmap(name: String, sizePx: Int = 128): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF233242.toInt()
        }
        canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f, bgPaint)

        val letter = name.trim().firstOrNull()?.uppercase() ?: "P"
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = sizePx * 0.44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val fm = textPaint.fontMetrics
        val baseline = sizePx / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(letter, sizePx / 2f, baseline, textPaint)
        return out
    }

    fun showIncomingCallNotification(
        callId: String,
        callerName: String,
        callerUserId: String,
        callType: CallType,
        groupId: String?,
    ) {
        ensureChannels()

        val fullScreenIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CALL_ID, callId)
            putExtra(EXTRA_CALLER_USER_ID, callerUserId)
            putExtra(EXTRA_CALL_TYPE, callType.wireName)
            putExtra(EXTRA_GROUP_ID, groupId)
            putExtra(EXTRA_CALLER_NAME, callerName)
        }
        val fullScreenPi = PendingIntent.getActivity(
            context,
            callId.hashCode(),
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val acceptIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_ACCEPT_CALL
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CALL_ID, callId)
            putExtra(EXTRA_CALLER_USER_ID, callerUserId)
            putExtra(EXTRA_CALL_TYPE, callType.wireName)
            putExtra(EXTRA_GROUP_ID, groupId)
            putExtra(EXTRA_CALLER_NAME, callerName)
            putExtra(EXTRA_AUTO_ACCEPT, true)
        }
        val acceptPi = PendingIntent.getActivity(
            context,
            (callId + "_accept").hashCode(),
            acceptIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val declineIntent = Intent(context, CallActionReceiver::class.java).apply {
            action = ACTION_DECLINE_CALL
            putExtra(EXTRA_CALL_ID, callId)
            putExtra(EXTRA_CALLER_USER_ID, callerUserId)
        }
        val declinePi = PendingIntent.getBroadcast(
            context,
            (callId + "_decline").hashCode(),
            declineIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val callerPerson = Person.Builder()
            .setName(callerName)
            .setImportant(true)
            .build()

        val callStyle = NotificationCompat.CallStyle.forIncomingCall(
            callerPerson,
            declinePi,
            acceptPi,
        ).setIsVideo(callType == CallType.VIDEO)

        val notif = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.drawable.ic_piccio_notification)
            .setColor(ACCENT_COLOR)
            .setContentTitle(callerName)
            .setContentText(
                if (callType == CallType.VIDEO) "Incoming E2EE video call"
                else "Incoming E2EE voice call",
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenPi, true)
            .setContentIntent(fullScreenPi)
            .setStyle(callStyle)
            .setTimeoutAfter(45_000L)
            .build()

        nm.notify(INCOMING_CALL_NOTIF_ID, notif)
    }

    fun dismissIncomingCallNotification() {
        nm.cancel(INCOMING_CALL_NOTIF_ID)
    }

    suspend fun showFriendNotification(
        title: String,
        body: String,
        avatarUrl: String? = null,
        userId: String? = null,
    ) = withContext(Dispatchers.IO) {
        ensureChannels()
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_FRIENDS, true)
        }
        val notifId = 8500 + ((userId ?: title).hashCode() and 0x3ff)
        val openPi = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val avatarBmp = loadCircularAvatarBitmap(avatarUrl, title)
        val builder = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_piccio_notification)
            .setLargeIcon(avatarBmp)
            .setColor(ACCENT_COLOR)
            .setColorized(false)
            .setContentTitle(title)
            .setContentText(body)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPi)
        runCatching { nm.notify(notifId, builder.build()) }
    }

    companion object {
        const val CHANNEL_MESSAGES = "piccio_messages_v2"
        const val CHANNEL_CALLS = "piccio_calls"
        const val CHANNEL_ONGOING_CALL = "piccio_ongoing_call"
        const val GROUP_KEY_MESSAGES = "com.piccio.app.MESSAGES"
        const val INCOMING_CALL_NOTIF_ID = 9001
        private const val ACCENT_COLOR = 0xFF0A84FF.toInt()

        const val KEY_TEXT_REPLY = "piccio_inline_reply"
        const val ACTION_INLINE_REPLY = "com.piccio.app.ACTION_INLINE_REPLY"
        const val ACTION_MARK_READ = "com.piccio.app.ACTION_MARK_READ"

        const val ACTION_ACCEPT_CALL = "com.piccio.app.ACTION_ACCEPT_CALL"
        const val ACTION_DECLINE_CALL = "com.piccio.app.ACTION_DECLINE_CALL"

        const val EXTRA_CONVERSATION_ID = "conversation_id"
        const val EXTRA_IS_GROUP = "is_group"
        const val EXTRA_PEER_USER_ID = "peer_user_id"
        const val EXTRA_CONVERSATION_TITLE = "conversation_title"
        const val EXTRA_CALL_ID = "call_id"
        const val EXTRA_CALLER_USER_ID = "caller_user_id"
        const val EXTRA_CALLER_NAME = "caller_name"
        const val EXTRA_CALL_TYPE = "call_type"
        const val EXTRA_GROUP_ID = "group_id"
        const val EXTRA_AUTO_ACCEPT = "auto_accept"
        const val EXTRA_OPEN_FRIENDS = "open_friends"
    }
}

/**
 * Handles WhatsApp-style inline "Reply" and "Mark as read" actions directly from the notification shade.
 */
class MessageNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? PiccioApplication ?: return
        val convId = intent.getStringExtra(CallNotificationManager.EXTRA_CONVERSATION_ID) ?: return
        val pending = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    CallNotificationManager.ACTION_MARK_READ -> {
                        app.container.chatEngine.markConversationRead(convId)
                        app.container.notifications.cancelMessageNotification(convId)
                    }

                    CallNotificationManager.ACTION_INLINE_REPLY -> {
                        val replyText = RemoteInput.getResultsFromIntent(intent)
                            ?.getCharSequence(CallNotificationManager.KEY_TEXT_REPLY)
                            ?.toString()
                            ?.trim()
                        if (!replyText.isNullOrEmpty()) {
                            val isGroup = intent.getBooleanExtra(CallNotificationManager.EXTRA_IS_GROUP, false)
                            val peerId = intent.getStringExtra(CallNotificationManager.EXTRA_PEER_USER_ID)
                            val groupId = intent.getStringExtra(CallNotificationManager.EXTRA_GROUP_ID)
                            app.container.chatEngine.markConversationRead(convId)
                            runCatching {
                                app.container.chatEngine.sendTextMessage(
                                    recipientUserId = if (isGroup) null else peerId,
                                    groupId = if (isGroup) groupId else null,
                                    text = replyText,
                                )
                            }.onFailure {
                                Log.w("PiccioNotif", "Inline reply send failed: ${it.message}")
                            }
                            app.container.notifications.cancelMessageNotification(convId)
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
