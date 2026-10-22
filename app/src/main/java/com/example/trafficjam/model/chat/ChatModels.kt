package com.example.trafficjam.model.chat

data class ChatUser(
    val id: String,
    val username: String
)

data class MessageRequestSummary(
    val id: String,
    val otherUser: ChatUser,
    val status: String,
    val createdAt: String
)

data class MessageRequestLists(
    val incoming: List<MessageRequestSummary> = emptyList(),
    val outgoing: List<MessageRequestSummary> = emptyList()
)

data class ChatMessage(
    val id: String,
    val conversationId: String,
    val senderUserId: String,
    val body: String,
    val createdAt: String
)

data class ConversationSummary(
    val id: String,
    val otherUser: ChatUser,
    val createdAt: String,
    val lastMessage: ChatMessage?
)

data class MessageRequestAnswer(
    val request: MessageRequestSummary,
    val conversation: ConversationSummary?
)

data class ConversationsResponse(val conversations: List<ConversationSummary>)

data class MessagePage(
    val messages: List<ChatMessage>,
    val nextBefore: String?
)

data class SendChatMessageRequest(val body: String)

data class ChatMessageResponse(val message: ChatMessage)

data class BlockUserRequest(val userId: String)

enum class ReportReason(val apiValue: String, val label: String) {
    SPAM("spam", "Spam oder Werbung"),
    HARASSMENT("harassment", "Belästigung"),
    INAPPROPRIATE("inappropriate", "Unangemessene Inhalte"),
    OTHER("other", "Sonstiges")
}

data class ReportUserRequest(
    val userId: String,
    val reason: String,
    val conversationId: String? = null
)
