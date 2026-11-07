package com.example.trafficjam.service.realtime

import com.example.trafficjam.model.chat.ChatMessage
import com.example.trafficjam.model.chat.Game
import com.example.trafficjam.model.chat.GameScores
import com.example.trafficjam.model.chat.HangmanState
import com.example.trafficjam.model.chat.QuizQuestion
import com.example.trafficjam.model.chat.WordChainState
import com.example.trafficjam.model.jam.JamMessage
import io.socket.client.IO
import io.socket.client.Socket
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import org.json.JSONObject

data class IncomingMessageRequest(
    val id: String,
    val senderUserId: String,
    val senderUsername: String,
    val createdAt: String
)

data class AnsweredMessageRequest(
    val id: String,
    val recipientUsername: String,
    val accepted: Boolean,
    val conversationId: String?
)

data class JamInvited(val groupId: String, val groupName: String)

data class RouteJamNotice(val routeName: String, val groupId: String)

class TrafficJamRealtimeClient(private val serverUrl: String) {
    private val mutableIncomingMessageRequests = MutableSharedFlow<IncomingMessageRequest>(
        extraBufferCapacity = 16
    )
    val incomingMessageRequests: SharedFlow<IncomingMessageRequest> = mutableIncomingMessageRequests
    private val mutableAnsweredMessageRequests = MutableSharedFlow<AnsweredMessageRequest>(
        extraBufferCapacity = 16
    )
    val answeredMessageRequests: SharedFlow<AnsweredMessageRequest> = mutableAnsweredMessageRequests
    private val mutableChatMessages = MutableSharedFlow<ChatMessage>(extraBufferCapacity = 64)
    val chatMessages: SharedFlow<ChatMessage> = mutableChatMessages
    private val mutableGameUpdates = MutableSharedFlow<Game>(extraBufferCapacity = 32)
    val gameUpdates: SharedFlow<Game> = mutableGameUpdates
    private val mutableJamMessages = MutableSharedFlow<JamMessage>(extraBufferCapacity = 64)
    val jamMessages: SharedFlow<JamMessage> = mutableJamMessages
    private val mutableRouteJams = MutableSharedFlow<RouteJamNotice>(extraBufferCapacity = 8)
    /** A jam on a route saved under "Meine Strecken". */
    val routeJams: SharedFlow<RouteJamNotice> = mutableRouteJams
    private val mutableJamInvited = MutableSharedFlow<JamInvited>(extraBufferCapacity = 8)
    /** The server found this user in a jam and invites them to its group. */
    val jamInvited: SharedFlow<JamInvited> = mutableJamInvited
    private val mutableRadioTransmissions =
        MutableSharedFlow<com.example.trafficjam.model.radio.RadioTransmission>(extraBufferCapacity = 16)
    val radioTransmissions: SharedFlow<com.example.trafficjam.model.radio.RadioTransmission> = mutableRadioTransmissions
    private val mutableModerationNotices = MutableSharedFlow<com.example.trafficjam.model.moderation.ModerationNotice>(extraBufferCapacity = 4)
    val moderationNotices: SharedFlow<com.example.trafficjam.model.moderation.ModerationNotice> = mutableModerationNotices
    private val mutableTrafficReportChanges = MutableSharedFlow<String>(extraBufferCapacity = 16)
    /** Id of a nearby traffic report that was created, changed or removed; reload the reports. */
    val trafficReportChanges: SharedFlow<String> = mutableTrafficReportChanges

    private var socket: Socket? = null

    @Synchronized
    fun connect(accessToken: String) {
        if (socket?.connected() == true) return
        disconnect()

        val options = IO.Options.builder()
            .setAuth(mapOf("token" to accessToken))
            .setReconnection(true)
            .build()
        socket = IO.socket(serverUrl, options).also { newSocket ->
            newSocket.on("message-request:created") { arguments ->
                val payload = arguments.firstOrNull() as? JSONObject ?: return@on
                val id = payload.optString("id")
                val senderUserId = payload.optString("senderUserId")
                val senderUsername = payload.optString("senderUsername")
                val createdAt = payload.optString("createdAt")
                if (id.isNotBlank() && senderUserId.isNotBlank() && senderUsername.isNotBlank()) {
                    mutableIncomingMessageRequests.tryEmit(
                        IncomingMessageRequest(id, senderUserId, senderUsername, createdAt)
                    )
                }
            }
            newSocket.on("message-request:responded") { arguments ->
                val payload = arguments.firstOrNull() as? JSONObject ?: return@on
                val id = payload.optString("id")
                val recipientUsername = payload.optString("recipientUsername")
                val conversationId = payload.optString("conversationId").takeIf {
                    it.isNotBlank() && !payload.isNull("conversationId")
                }
                if (id.isNotBlank() && recipientUsername.isNotBlank()) {
                    mutableAnsweredMessageRequests.tryEmit(
                        AnsweredMessageRequest(
                            id = id,
                            recipientUsername = recipientUsername,
                            accepted = payload.optString("status") == "accepted",
                            conversationId = conversationId
                        )
                    )
                }
            }
            newSocket.on("message:created") { arguments ->
                val payload = arguments.firstOrNull() as? JSONObject ?: return@on
                val message = ChatMessage(
                    id = payload.optString("id"),
                    conversationId = payload.optString("conversationId"),
                    senderUserId = payload.optString("senderUserId"),
                    body = payload.optString("body"),
                    createdAt = payload.optString("createdAt"),
                    kind = payload.optString("kind", "text"),
                    voiceDurationMs = if (payload.isNull("voiceDurationMs")) null else payload.optInt("voiceDurationMs"),
                    systemCode = payload.optNullableString("systemCode"),
                    systemArgs = payload.optStringMap("systemArgs")
                )
                if (message.id.isNotBlank() && message.conversationId.isNotBlank()) {
                    mutableChatMessages.tryEmit(message)
                }
            }
            newSocket.on("game:updated") { arguments ->
                val payload = arguments.firstOrNull() as? JSONObject ?: return@on
                payload.toGame()?.let(mutableGameUpdates::tryEmit)
            }
            newSocket.on("jam-message:created") { arguments ->
                val payload = arguments.firstOrNull() as? JSONObject ?: return@on
                val message = JamMessage(
                    id = payload.optString("id"),
                    groupId = payload.optString("groupId"),
                    senderUserId = payload.optString("senderUserId"),
                    senderUsername = payload.optString("senderUsername"),
                    body = payload.optString("body"),
                    kind = payload.optString("kind", "text"),
                    createdAt = payload.optString("createdAt"),
                    voiceDurationMs = if (payload.isNull("voiceDurationMs")) null else payload.optInt("voiceDurationMs"),
                    systemCode = payload.optNullableString("systemCode"),
                    systemArgs = payload.optStringMap("systemArgs")
                )
                if (message.id.isNotBlank() && message.groupId.isNotBlank()) mutableJamMessages.tryEmit(message)
            }
            newSocket.on("route:jam") { arguments ->
                val payload = arguments.firstOrNull() as? JSONObject ?: return@on
                mutableRouteJams.tryEmit(RouteJamNotice(payload.optString("routeName"), payload.optString("groupId")))
            }
            newSocket.on("jam:invited") { arguments ->
                val payload = arguments.firstOrNull() as? JSONObject ?: return@on
                val groupId = payload.optString("groupId")
                if (groupId.isNotBlank()) mutableJamInvited.tryEmit(JamInvited(groupId, payload.optString("groupName")))
            }
            newSocket.on("radio:transmission") { arguments ->
                val payload = arguments.firstOrNull() as? JSONObject ?: return@on
                val audio = runCatching { android.util.Base64.decode(payload.optString("audio"), android.util.Base64.DEFAULT) }
                    .getOrNull() ?: return@on
                val transmission = com.example.trafficjam.model.radio.RadioTransmission(
                    id = payload.optString("id"),
                    channel = payload.optNullableString("channel"),
                    groupId = payload.optNullableString("groupId"),
                    senderUserId = payload.optString("senderUserId"),
                    senderName = payload.optString("senderName"),
                    durationMs = payload.optInt("durationMs"),
                    audio = audio
                )
                if (transmission.id.isNotBlank() && audio.isNotEmpty()) mutableRadioTransmissions.tryEmit(transmission)
            }
            newSocket.on("moderation:notice") { arguments ->
                val payload = arguments.firstOrNull() as? JSONObject ?: return@on
                mutableModerationNotices.tryEmit(
                    com.example.trafficjam.model.moderation.ModerationNotice(
                        strikes = payload.optInt("strikes"),
                        step = payload.optString("step"),
                        mutedUntil = payload.optNullableString("mutedUntil")
                    )
                )
            }
            newSocket.on("traffic-report:changed") { arguments ->
                val payload = arguments.firstOrNull() as? JSONObject ?: return@on
                val reportId = payload.optString("reportId")
                if (reportId.isNotBlank()) mutableTrafficReportChanges.tryEmit(reportId)
            }
            newSocket.connect()
        }
    }

    @Synchronized
    fun disconnect() {
        socket?.off()
        socket?.disconnect()
        socket = null
    }
}

private fun JSONObject.optNullableString(name: String): String? =
    if (isNull(name)) null else optString(name).takeIf { it.isNotBlank() }

private fun JSONObject.optStringMap(name: String): Map<String, String>? =
    optJSONObject(name)?.let { json -> json.keys().asSequence().associateWith { json.optString(it) } }

private fun JSONObject.toGame(): Game? {
    val game = Game(
        id = optString("id"),
        conversationId = optString("conversationId"),
        type = optString("type"),
        status = optString("status"),
        inviterUserId = optString("inviterUserId"),
        inviteeUserId = optString("inviteeUserId"),
        board = optString("board"),
        currentTurnUserId = optNullableString("currentTurnUserId"),
        winnerUserId = optNullableString("winnerUserId"),
        result = optNullableString("result"),
        moveCount = optInt("moveCount"),
        createdAt = optString("createdAt"),
        updatedAt = optString("updatedAt"),
        scores = optJSONObject("scores")?.let { GameScores(it.optInt("inviter"), it.optInt("invitee")) },
        quiz = optJSONArray("quiz")?.let { questions ->
            (0 until questions.length()).mapNotNull { index ->
                val question = questions.optJSONObject(index) ?: return@mapNotNull null
                val options = question.optJSONArray("options") ?: return@mapNotNull null
                QuizQuestion(
                    code = question.optString("code"),
                    options = (0 until options.length()).map(options::optString),
                    answer = if (question.isNull("answer")) null else question.optInt("answer"),
                    country = question.optString("country", "A"),
                    kind = question.optNullableString("kind"),
                    prompt = question.optNullableString("prompt")
                )
            }
        },
        hangman = optJSONObject("hangman")?.let {
            HangmanState(it.optString("masked"), it.optInt("maxWrong"), it.optNullableString("word"))
        },
        wordChain = optJSONObject("wordChain")?.let { state ->
            val words = state.optJSONArray("words")
            WordChainState(
                words = if (words == null) emptyList() else (0 until words.length()).map(words::optString),
                requiredLetter = state.optNullableString("requiredLetter"),
                secondsPerMove = state.optInt("secondsPerMove"),
                secondsLeft = if (state.isNull("secondsLeft")) null else state.optInt("secondsLeft")
            )
        }
    )
    return game.takeIf { it.id.isNotBlank() && it.conversationId.isNotBlank() && it.board.isNotBlank() }
}
