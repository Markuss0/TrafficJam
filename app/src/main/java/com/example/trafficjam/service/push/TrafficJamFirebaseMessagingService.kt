package com.example.trafficjam.service.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.trafficjam.MainActivity
import com.example.trafficjam.R
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

@Suppress("OVERRIDE_DEPRECATION")
class TrafficJamFirebaseMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        PushTokenManager.registerToken(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        createNotificationChannel()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        val title = message.notification?.title ?: when (message.data["type"]) {
            "new_message" -> message.data["senderUsername"] ?: "Neue Nachricht"
            "message_request_accepted" -> "Anfrage angenommen"
            "game_invite" -> "Spieleinladung"
            else -> "Neue Nachrichtenanfrage"
        }
        val body = message.notification?.body ?: "Öffne Traffic Jam, um sie anzusehen."
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("notification_type", message.data["type"])
            putExtra("request_id", message.data["requestId"])
            putExtra("conversation_id", message.data["conversationId"])
            putExtra("group_id", message.data["groupId"])
        }
        val notificationId = message.messageId?.hashCode() ?: System.currentTimeMillis().toInt()
        val pendingIntent = PendingIntent.getActivity(
            this, notificationId, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        NotificationManagerCompat.from(this).notify(notificationId, notification)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID, "Nachrichten", NotificationManager.IMPORTANCE_HIGH
        ).apply { description = "Nachrichtenanfragen und neue Nachrichten" }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private companion object { const val CHANNEL_ID = "messages" }
}
