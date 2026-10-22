package com.example.trafficjam.service.push

import android.content.Intent

/** Screen to open when the user taps a push notification. */
sealed interface NotificationTarget {
    data object Requests : NotificationTarget
    data class Conversation(val conversationId: String) : NotificationTarget

    companion object {
        fun from(type: String?, conversationId: String?): NotificationTarget? = when (type) {
            "message_request" -> Requests
            "new_message", "message_request_accepted", "game_invite" ->
                conversationId?.takeIf { it.isNotBlank() }?.let(::Conversation)
            else -> null
        }

        /**
         * Reads our own extras (notification built while the app is open) and the raw FCM data
         * keys (system notification shown while the app is in the background).
         */
        fun fromIntent(intent: Intent?): NotificationTarget? {
            if (intent == null) return null
            return from(
                type = intent.getStringExtra("notification_type") ?: intent.getStringExtra("type"),
                conversationId = intent.getStringExtra("conversation_id")
                    ?: intent.getStringExtra("conversationId")
            )
        }
    }
}
