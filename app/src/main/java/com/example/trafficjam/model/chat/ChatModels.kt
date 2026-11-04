package com.example.trafficjam.model.chat

import androidx.annotation.StringRes
import com.example.trafficjam.R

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
    val voiceDurationMs: Int? = null,
    /** System messages: code and arguments for the text in the app language. */
    val systemCode: String? = null,
    val systemArgs: Map<String, String>? = null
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

enum class ReportReason(val apiValue: String, @StringRes val labelRes: Int) {
    SPAM("spam", R.string.report_reason_spam),
    HARASSMENT("harassment", R.string.report_reason_harassment),
    INAPPROPRIATE("inappropriate", R.string.report_reason_inappropriate),
    OTHER("other", R.string.report_reason_other)
}

data class ReportUserRequest(
    val userId: String,
    val reason: String,
    val conversationId: String? = null,
    /** "chat", "map", "radio" or "jam". */
    val context: String? = null
)

data class BlockedUsersResponse(val users: List<ChatUser>)

enum class GameType(val apiValue: String, @StringRes val labelRes: Int, @StringRes val taglineRes: Int) {
    TIC_TAC_TOE("tic_tac_toe", R.string.game_tic_tac_toe, R.string.game_tic_tac_toe_tagline),
    CONNECT_FOUR("connect_four", R.string.game_connect_four, R.string.game_connect_four_tagline),
    ROCK_PAPER_SCISSORS("rock_paper_scissors", R.string.game_rps, R.string.game_rps_tagline),
    PLATE_DUEL("plate_duel", R.string.game_plate_duel, R.string.game_plate_duel_tagline),
    JAM_QUIZ("jam_quiz", R.string.game_jam_quiz, R.string.game_jam_quiz_tagline),
    BATTLESHIP("battleship", R.string.game_battleship, R.string.game_battleship_tagline),
    HANGMAN("hangman", R.string.game_hangman, R.string.game_hangman_tagline),
    WORD_CHAIN("word_chain", R.string.game_word_chain, R.string.game_word_chain_tagline);

    /** Both players pick at the same time each round instead of taking turns. */
    val simultaneous: Boolean get() = this == ROCK_PAPER_SCISSORS || this == PLATE_DUEL || this == JAM_QUIZ

    companion object {
        fun fromApiValue(value: String): GameType? = entries.firstOrNull { it.apiValue == value }
    }
}

data class GameScores(val inviter: Int, val invitee: Int)

/**
 * Plate duel (`code`, `country`) or Stau-Quiz (`kind` "brand"/"capital"/"sign" and `prompt`).
 * `answer` stays null until both players answered the question.
 */
data class QuizQuestion(
    val code: String? = null,
    val options: List<String>,
    val answer: Int?,
    val country: String? = "A",
    val kind: String? = null,
    val prompt: String? = null
) {
    /** True when the question asks for the country of an international code such as "SK". */
    val asksForCountry: Boolean get() = country == "INT"
}

/** Galgenmännchen: uncovered word ("_" for open letters); `word` stays null until the game is finished. */
data class HangmanState(val masked: String, val maxWrong: Int, val word: String? = null)

/** Wörter-Kette: all words so far; `requiredLetter` is null for the first word. */
data class WordChainState(
    val words: List<String>,
    val requiredLetter: String?,
    val secondsPerMove: Int,
    val secondsLeft: Int?
)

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
    val quiz: List<QuizQuestion>? = null,
    val hangman: HangmanState? = null,
    val wordChain: WordChainState? = null
) {
    val gameType: GameType? get() = GameType.fromApiValue(type)
}

data class GameResponse(val game: Game?)

/** `word` is only sent for Galgenmännchen. */
data class GameInviteRequest(val type: String, val word: String? = null)

data class GameWordResponse(val word: String?)

/** Battleship: cells of the own ships (the other fleet stays on the server). */
data class GameShipsResponse(val cells: List<Int>)

data class GameMoveRequest(val move: Int)

data class GameWordRequest(val word: String)
