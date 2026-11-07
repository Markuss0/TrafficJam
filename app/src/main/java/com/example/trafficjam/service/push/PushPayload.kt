package com.example.trafficjam.service.push

import java.time.Instant

/** Content of a data-only push from the backend (see backend/src/push/push-notification-service.ts). */
sealed interface PushPayload {
    /** Private chat or jam group message: shown as MessagingStyle, also in Android Auto. */
    data class Message(
        val conversation: ConversationKey,
        /** Group name for jam groups, null for private chats. */
        val groupName: String?,
        val senderUserId: String,
        val senderName: String,
        val messageId: String,
        val text: String,
        val sentAtMillis: Long
    ) : PushPayload

    /** Requests, accepted requests, game invites, jam invitations, traffic reports: plain notification. */
    data class Notice(
        val type: String,
        val title: String,
        val body: String,
        val data: Map<String, String>
    ) : PushPayload

    companion object {
        fun parse(data: Map<String, String>, nowMillis: Long = System.currentTimeMillis()): PushPayload? {
            val type = data["type"] ?: return null
            val conversation = when (type) {
                "new_message" -> data["conversationId"]?.let { ConversationKey(ConversationKind.CHAT, it) }
                "jam_message" -> data["groupId"]?.let { ConversationKey(ConversationKind.JAM, it) }
                else -> null
            }
            val sender = data["senderUsername"]
            if (conversation != null && sender != null) {
                return Message(
                    conversation = conversation,
                    groupName = if (conversation.kind == ConversationKind.JAM) data["groupName"] ?: data["title"] else null,
                    senderUserId = data["senderUserId"].orEmpty(),
                    senderName = sender,
                    messageId = data["messageId"].orEmpty(),
                    text = messageText(data["kind"], data["body"], sender),
                    sentAtMillis = data["sentAt"]?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
                        ?: nowMillis
                )
            }
            return Notice(
                type = type,
                title = data["title"] ?: defaultTitle(type),
                body = data["body"] ?: "Öffne Traffic Jam, um sie anzusehen.",
                data = data
            )
        }

        /** Voice messages cannot be played in the car, so they are read out as a hint. */
        internal fun messageText(kind: String?, body: String?, sender: String): String = when {
            kind == "voice" -> "🎤 Sprachnachricht von $sender – am Handy anhören"
            body.isNullOrBlank() -> "Neue Nachricht"
            else -> body
        }

        private fun defaultTitle(type: String) = when (type) {
            "message_request_accepted" -> "Anfrage angenommen"
            "game_invite" -> "Spieleinladung"
            "jam_invited" -> "Stau erkannt"
            "route_jam" -> "Stau auf deiner Strecke"
            "traffic_report" -> "⚠️ Verkehrsmeldung in deiner Nähe"
            else -> "Neue Nachrichtenanfrage"
        }
    }
}

enum class ConversationKind { CHAT, JAM }

/** One notification per private chat or jam group; the id stays stable so new messages stack. */
data class ConversationKey(val kind: ConversationKind, val id: String) {
    val notificationId: Int get() = "${kind.name}:$id".hashCode()
}
