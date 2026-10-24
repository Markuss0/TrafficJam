package com.example.trafficjam.ui.chat

import com.example.trafficjam.model.chat.ConversationSummary
import com.example.trafficjam.model.chat.MessageRequestLists
import com.example.trafficjam.model.chat.MessageRequestSummary

/** Chats and open requests, loaded once for the whole app (tab badge, map markers, Chats tab). */
data class ChatOverview(
    val conversations: List<ConversationSummary> = emptyList(),
    val requests: MessageRequestLists = MessageRequestLists(),
    val loaded: Boolean = false,
    val loadFailed: Boolean = false
) {
    /** Open requests to me plus unread messages; shown on the "Chats" tab. */
    val badgeCount: Int get() = requests.incoming.size + conversations.sumOf { it.unreadCount }

    fun conversationWith(userId: String): ConversationSummary? =
        conversations.firstOrNull { it.otherUser.id == userId }

    fun outgoingRequestTo(userId: String): MessageRequestSummary? =
        requests.outgoing.firstOrNull { it.otherUser.id == userId }

    fun incomingRequestFrom(userId: String): MessageRequestSummary? =
        requests.incoming.firstOrNull { it.otherUser.id == userId }
}
