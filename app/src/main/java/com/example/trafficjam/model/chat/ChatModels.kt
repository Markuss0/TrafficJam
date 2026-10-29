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
    val createdAt: String,
    /** "system" for server messages such as game results, "voice" for voice messages. */
    val kind: String? = "text",
    val voiceDurationMs: Int? = null
) {
    val isSystem: Boolean get() = kind == "system"
    val isVoice: Boolean get() = kind == "voice"
}

data class ConversationSummary(
    val id: String,
    val otherUser: ChatUser,
    val createdAt: String,
    val lastMessage: ChatMessage?,
    val unreadCount: Int = 0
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
    val conversationId: String? = null,
    /** "chat", "map", "radio" or "jam". */
    val context: String? = null
)

data class BlockedUsersResponse(val users: List<ChatUser>)

enum class GameType(val apiValue: String, val label: String, val tagline: String) {
    TIC_TAC_TOE("tic_tac_toe", "Tic-Tac-Toe", "Drei in einer Reihe"),
    CONNECT_FOUR("connect_four", "Vier gewinnt", "Vier in einer Reihe"),
    ROCK_PAPER_SCISSORS("rock_paper_scissors", "Schere, Stein, Papier", "Best of 5 – wer zuerst 3 hat"),
    PLATE_DUEL("plate_duel", "Kennzeichen-Duell", "Wer kennt mehr Bezirke?");

    /** Both players pick at the same time each round instead of taking turns. */
    val simultaneous: Boolean get() = this == ROCK_PAPER_SCISSORS || this == PLATE_DUEL

    companion object {
        fun fromApiValue(value: String): GameType? = entries.firstOrNull { it.apiValue == value }
    }
}

data class GameScores(val inviter: Int, val invitee: Int)

/** `answer` stays null until both players answered the question. */
data class QuizQuestion(val code: String, val options: List<String>, val answer: Int?, val country: String? = "A") {
    /** True when the question asks for the country of an international code such as "SK". */
    val asksForCountry: Boolean get() = country == "INT"
}

/**
 * Mirrors the backend game. Turn games: `board` is row by row, "." empty, "1" inviter,
 * "2" invitee. Round games: two pick slots ("." open, "x" picked) followed by revealed rounds.
 */
data class Game(
    val id: String,
    val conversationId: String,
    val type: String,
    val status: String,
    val inviterUserId: String,
    val inviteeUserId: String,
    val board: String,
    val currentTurnUserId: String?,
    val winnerUserId: String?,
    val result: String?,
    val moveCount: Int,
    val createdAt: String,
    val updatedAt: String,
    val scores: GameScores? = null,
    val quiz: List<QuizQuestion>? = null
) {
    val gameType: GameType? get() = GameType.fromApiValue(type)
}

data class GameResponse(val game: Game?)

data class GameInviteRequest(val type: String)

data class GameMoveRequest(val move: Int)
