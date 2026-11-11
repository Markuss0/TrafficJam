package com.example.trafficjam.model.jam

import com.example.trafficjam.model.chat.ChatUser

/** Automatically detected traffic jam with its group chat. Positions are coarse (about 100 m). */
data class JamGroup(
    val id: String,
    val name: String,
    val centerLatitude: Double,
    val centerLongitude: Double,
    val path: List<List<Double>> = emptyList(),
    val memberCount: Int,
    val lengthMeters: Int,
    val averageSpeedKmh: Int,
    /** Server estimates (always shown with "ca."): lanes, all cars, minutes to the end, trend. */
    val lanes: Int = 2,
    /** From OpenStreetMap on the server: road number or name ("A2") and nearest town; null while unknown. */
    val road: String? = null,
    val placeName: String? = null,
    val estimatedCars: Int = 0,
    val minutesToEnd: Int = 0,
    /** "growing", "shrinking" or "steady". */
    val trend: String? = null,
    val startedAt: String,
    /** Set once the jam is over: the group closes (and is deleted) at this time. */
    val closesAt: String? = null,
    val distanceMeters: Int?,
    /** "member", "left" or "none". */
    val membership: String?,
    /** The driver is in this jam and has an open invitation to the group. */
    val invited: Boolean = false,
    /** Direction the jam is heading, null when unknown. */
    val bearingDegrees: Double? = null,
    /** "Stau löst sich auf": a member said so or drivers are getting faster. */
    val clearing: Boolean = false,
    val unreadCount: Int = 0,
    val members: List<ChatUser>? = emptyList()
) {
    val isMember: Boolean get() = membership == "member"
    val isOver: Boolean get() = closesAt != null
    val memberIds: Set<String> get() = members.orEmpty().map { it.id }.toSet()
}

data class JamMessage(
    val id: String,
    val groupId: String,
    val senderUserId: String,
    val senderUsername: String,
    val body: String,
    val kind: String?,
    val createdAt: String,
    val senderDistanceMeters: Int? = null,
    val voiceDurationMs: Int? = null,
    /** System messages: code and arguments for the text in the app language. */
    val systemCode: String? = null,
    val systemArgs: Map<String, String>? = null
) {
    val isSystem: Boolean get() = kind == "system"
    val isVoice: Boolean get() = kind == "voice"
}

data class JamGroupsResponse(val groups: List<JamGroup>)

data class JamGroupResponse(val group: JamGroup)

data class JamMessagePage(val messages: List<JamMessage>, val nextBefore: String?)

data class JamMessageResponse(val message: JamMessage)

/** Stau-Tipp: one guess per member, `open` is false once the jam is over. */
data class JamBet(val username: String, val minutes: Int)

data class JamBets(val open: Boolean, val ownMinutes: Int?, val bets: List<JamBet>)

data class PlaceJamBetRequest(val minutes: Int)

/** Stadt-Land-Fluss: `results` stays empty until the round is over. */
data class SlfResult(val username: String, val city: String?, val country: String?, val river: String?, val points: Int)

data class SlfRound(
    val id: String,
    val letter: String,
    val open: Boolean,
    val secondsLeft: Int,
    val answered: Boolean,
    val answeredCount: Int,
    val memberCount: Int,
    val results: List<SlfResult>
)

data class SlfRoundResponse(val round: SlfRound?)

data class SlfAnswersRequest(val city: String, val country: String, val river: String)

/** "✨ Was ist los?": summary is null when the group has no recent text messages. */
data class JamSummary(val summary: String? = null, val messageCount: Int = 0, val generatedAt: String? = null)
