package com.example.trafficjam.service.push

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class TrafficJamFirebaseMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        PushTokenManager.registerToken(token)
    }

    /** The backend sends data-only messages, so this also runs in the background. */
    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data.toMutableMap()
        // Older backend versions still sent a notification block with title and text.
        message.notification?.title?.let { data.putIfAbsent("title", it) }
        message.notification?.body?.let { data.putIfAbsent("body", it) }
        PushPayload.parse(data)?.let { MessageNotifications.show(this, it) }
    }
}
