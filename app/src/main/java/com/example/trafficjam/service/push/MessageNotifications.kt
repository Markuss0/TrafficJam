package com.example.trafficjam.service.push

import com.example.trafficjam.ui.components.formatDistance
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.example.trafficjam.MainActivity
import com.example.trafficjam.R

/**
 * Builds the notifications for pushes. Chat and jam group messages use MessagingStyle with
 * "Antworten" (voice reply in Android Auto) and "Als gelesen markieren", both without opening
 * the app, as Android Auto requires.
 */
object MessageNotifications {
    private const val MESSAGES_CHANNEL = "messages"
    private const val NOTICES_CHANNEL = "notices"
    private const val JAM_WARNING_CHANNEL = "jam_warnings"
    private const val JAM_WARNING_ID = 4711
    private val self = Person.Builder().setName("Du").setKey("self").build()

    fun show(context: Context, payload: PushPayload) {
        if (!canNotify(context)) return
        createChannels(context)
        when (payload) {
            is PushPayload.Message -> showMessage(context, payload)
            is PushPayload.Notice ->
                when (payload.type) {
                    "jam_invited" -> showJamInvite(context, payload)
                    "route_jam" -> showNotice(
                        context,
                        payload.copy(
                            title = context.getString(R.string.route_jam_title),
                            body = payload.data["routeName"].orEmpty() +
                                (jamWhere(context, payload)?.let { " · $it" } ?: "")
                        )
                    )
                    else -> showNotice(context, payload)
                }
        }
    }

    /** Adds the user's own reply so the car and the phone show the answered conversation. */
    fun appendOwnReply(context: Context, key: ConversationKey, text: String) {
        if (!canNotify(context)) return
        val style = activeStyle(context, key) ?: return
        style.addMessage(text, System.currentTimeMillis(), null as Person?)
        notify(context, key, buildMessageNotification(context, key, style))
    }

    /**
     * A typed reply was refused because the user is driving. The notification has to be updated
     * anyway (otherwise the reply field keeps spinning), so the hint is added to the conversation.
     */
    fun showReplyBlocked(context: Context, key: ConversationKey) {
        if (!canNotify(context)) return
        val style = activeStyle(context, key) ?: NotificationCompat.MessagingStyle(self)
        style.addMessage(REPLY_BLOCKED_HINT, System.currentTimeMillis(), appPerson)
        notify(context, key, buildMessageNotification(context, key, style))
    }

    const val REPLY_BLOCKED_HINT = "Nicht gesendet: Während der Fahrt nur im Stand oder per Sprache im Auto antworten."
    private val appPerson = Person.Builder().setName("Traffic Jam").setKey("traffic-jam").build()

    fun cancel(context: Context, key: ConversationKey) {
        NotificationManagerCompat.from(context).cancel(key.notificationId)
    }

    private fun showMessage(context: Context, message: PushPayload.Message) {
        val key = message.conversation
        val style = activeStyle(context, key) ?: NotificationCompat.MessagingStyle(self)
        style.conversationTitle = message.groupName
        style.isGroupConversation = key.kind == ConversationKind.JAM
        val sender = Person.Builder()
            .setName(message.senderName)
            .setKey(message.senderUserId.ifBlank { message.senderName })
            .build()
        style.addMessage(message.text, message.sentAtMillis, sender)
        notify(context, key, buildMessageNotification(context, key, style))
    }

    private fun buildMessageNotification(
        context: Context,
        key: ConversationKey,
        style: NotificationCompat.MessagingStyle
    ) = NotificationCompat.Builder(context, MESSAGES_CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setStyle(style)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setContentIntent(openAppIntent(context, key))
        .addAction(replyAction(context, key))
        .addInvisibleAction(markReadAction(context, key))
        .build()

    private fun replyAction(context: Context, key: ConversationKey): NotificationCompat.Action {
        val remoteInput = RemoteInput.Builder(MessageActionReceiver.EXTRA_REPLY_TEXT)
            .setLabel("Antworten")
            .build()
        // Must be mutable so the system can add the spoken/typed reply.
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val intent = PendingIntent.getBroadcast(
            context, key.notificationId, MessageActionReceiver.intent(context, MessageActionReceiver.ACTION_REPLY, key), flags
        )
        return NotificationCompat.Action.Builder(R.drawable.ic_send, "Antworten", intent)
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(true)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setShowsUserInterface(false)
            .build()
    }

    private fun markReadAction(context: Context, key: ConversationKey): NotificationCompat.Action {
        val intent = PendingIntent.getBroadcast(
            context, key.notificationId + 1,
            MessageActionReceiver.intent(context, MessageActionReceiver.ACTION_MARK_READ, key),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Action.Builder(R.drawable.ic_close, "Als gelesen markieren", intent)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .setShowsUserInterface(false)
            .build()
    }

    /** Warning about a jam ahead while the app is not open; sound comes from the channel. */
    fun showJamAhead(context: Context, distanceMeters: Int) {
        if (!canNotify(context)) return
        createChannels(context)
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val notification = NotificationCompat.Builder(context, JAM_WARNING_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.jam_ahead_warning, formatDistance(distanceMeters)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setTimeoutAfter(JAM_WARNING_VISIBLE_MILLIS)
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(context, JAM_WARNING_ID, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            )
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(JAM_WARNING_ID, notification)
    }

    private const val JAM_WARNING_VISIBLE_MILLIS = 120_000L

    /** "auf A2 bei Graz" from a push about a jam, null while the server knows neither. */
    private fun jamWhere(context: Context, notice: PushPayload.Notice): String? {
        val road = notice.data["road"]?.takeIf { it.isNotBlank() }
        val place = notice.data["placeName"]?.takeIf { it.isNotBlank() }
        return when {
            road != null && place != null -> context.getString(R.string.jam_place_road_place, road, place)
            road != null -> context.getString(R.string.jam_place_road, road)
            place != null -> context.getString(R.string.jam_place_place, place)
            else -> null
        }
    }

    /** Stau-Gruppe invitation in the app language, with "Beitreten" and "Nein danke". */
    private fun showJamInvite(context: Context, notice: PushPayload.Notice) {
        val groupId = notice.data["groupId"]?.takeIf { it.isNotBlank() } ?: return
        val where = jamWhere(context, notice)
        val key = ConversationKey(ConversationKind.JAM, groupId)
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val id = jamInviteId(groupId)
        fun action(label: Int, action: String, requestOffset: Int) = NotificationCompat.Action.Builder(
            R.drawable.ic_notification,
            context.getString(label),
            PendingIntent.getBroadcast(
                context, id + requestOffset,
                MessageActionReceiver.intent(context, action, key),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        ).setShowsUserInterface(false).build()
        val notification = NotificationCompat.Builder(context, NOTICES_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.jam_invite_title))
            .setContentText(
                if (where != null) context.getString(R.string.jam_invite_question, where)
                else context.getString(R.string.jam_invite_question_generic)
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            )
            .addAction(action(R.string.jam_invite_join, MessageActionReceiver.ACTION_JAM_JOIN, 1))
            .addAction(action(R.string.jam_invite_decline, MessageActionReceiver.ACTION_JAM_DECLINE, 2))
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    fun cancelJamInvite(context: Context, groupId: String) {
        NotificationManagerCompat.from(context).cancel(jamInviteId(groupId))
    }

    private fun jamInviteId(groupId: String): Int = "jam_invited:$groupId".hashCode()

    private fun showNotice(context: Context, notice: PushPayload.Notice) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("notification_type", notice.type)
            putExtra("request_id", notice.data["requestId"])
            putExtra("conversation_id", notice.data["conversationId"])
            putExtra("group_id", notice.data["groupId"])
        }
        val id = (notice.type + notice.data.values.joinToString()).hashCode()
        val notification = NotificationCompat.Builder(context, NOTICES_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(notice.title)
            .setContentText(notice.body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            )
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    private fun openAppIntent(context: Context, key: ConversationKey): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            when (key.kind) {
                ConversationKind.CHAT -> {
                    putExtra("notification_type", "new_message")
                    putExtra("conversation_id", key.id)
                }
                ConversationKind.JAM -> {
                    putExtra("notification_type", "jam_joined")
                    putExtra("group_id", key.id)
                }
            }
        }
        return PendingIntent.getActivity(
            context, key.notificationId, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun activeStyle(context: Context, key: ConversationKey): NotificationCompat.MessagingStyle? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return null
        val active = context.getSystemService(NotificationManager::class.java).activeNotifications
            .firstOrNull { it.id == key.notificationId } ?: return null
        return NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(active.notification)
    }

    @Suppress("MissingPermission")
    private fun notify(context: Context, key: ConversationKey, notification: android.app.Notification) {
        NotificationManagerCompat.from(context).notify(key.notificationId, notification)
    }

    private fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(MESSAGES_CHANNEL, "Nachrichten", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "Chats und Stau-Gruppen, auch in Android Auto" }
        )
        manager.createNotificationChannel(
            NotificationChannel(JAM_WARNING_CHANNEL, context.getString(R.string.jam_ahead_channel), NotificationManager.IMPORTANCE_HIGH)
        )
        manager.createNotificationChannel(
            NotificationChannel(NOTICES_CHANNEL, "Hinweise", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Anfragen, Spieleinladungen und Verkehrsmeldungen in der Nähe" }
        )
    }
}
