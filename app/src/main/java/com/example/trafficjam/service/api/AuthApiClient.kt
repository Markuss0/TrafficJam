package com.example.trafficjam.service.api

import com.example.trafficjam.model.auth.AuthResponse
import com.example.trafficjam.model.auth.LoginRequest
import com.example.trafficjam.model.auth.ProfileResponse
import com.example.trafficjam.model.auth.RegisterRequest
import com.example.trafficjam.model.auth.UpdateProfileRequest
import com.example.trafficjam.model.location.DriverLocationRequest
import com.example.trafficjam.model.NearbyDriver
import com.example.trafficjam.model.message.MessageRequestDto
import com.example.trafficjam.model.message.SendMessageRequest
import com.example.trafficjam.model.message.PushTokenRequest
import com.example.trafficjam.model.chat.BlockUserRequest
import com.example.trafficjam.model.chat.ChatMessage
import com.example.trafficjam.model.chat.ChatUser
import com.example.trafficjam.model.chat.Game
import com.example.trafficjam.model.chat.GameInviteRequest
import com.example.trafficjam.model.chat.GameMoveRequest
import com.example.trafficjam.model.chat.GameResponse
import com.example.trafficjam.model.chat.GameType
import com.example.trafficjam.model.chat.ConversationSummary
import com.example.trafficjam.model.chat.MessagePage
import com.example.trafficjam.model.chat.MessageRequestAnswer
import com.example.trafficjam.model.chat.MessageRequestLists
import com.example.trafficjam.model.chat.ReportReason
import com.example.trafficjam.model.chat.ReportUserRequest
import com.example.trafficjam.model.chat.SendChatMessageRequest
import com.example.trafficjam.model.jam.JamGroup
import com.example.trafficjam.model.jam.JamMessage
import com.example.trafficjam.model.jam.JamMessagePage
import com.example.trafficjam.model.jam.JamMessageResponse
import com.example.trafficjam.model.chat.ChatMessageResponse
import com.example.trafficjam.model.GeoPosition
import com.example.trafficjam.model.report.CreateTrafficReportRequest
import com.example.trafficjam.model.report.TrafficReport
import com.example.trafficjam.model.report.TrafficReportAbuseRequest
import com.example.trafficjam.model.report.TrafficReportResponse
import com.example.trafficjam.model.report.TrafficReportType
import com.example.trafficjam.model.report.TrafficReportVoteRequest
import com.example.trafficjam.model.privacy.DeleteAccountRequest
import com.example.trafficjam.model.privacy.PrivacyConsent
import com.example.trafficjam.model.privacy.PrivacyConsentRequest
import com.google.gson.Gson
import okhttp3.OkHttpClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

interface AuthRemoteDataSource {
    suspend fun requestPasswordReset(email: String)
    suspend fun confirmPasswordReset(email: String, code: String, password: String)
    suspend fun register(request: RegisterRequest): AuthResponse
    suspend fun login(request: LoginRequest): AuthResponse
    suspend fun getProfile(accessToken: String): ProfileResponse
    suspend fun updateProfile(accessToken: String, request: UpdateProfileRequest): ProfileResponse
    suspend fun getProfileImage(accessToken: String): ByteArray?
    suspend fun updateProfileImage(accessToken: String, image: ByteArray)
    suspend fun deleteProfileImage(accessToken: String)
    suspend fun updateLocation(accessToken: String, request: DriverLocationRequest)
    suspend fun deleteLocation(accessToken: String)
    suspend fun getNearbyDrivers(accessToken: String): List<NearbyDriver>
    suspend fun sendMessageRequest(accessToken: String, recipientUserId: String): MessageRequestDto
    suspend fun getMessageRequests(accessToken: String): MessageRequestLists
    suspend fun answerMessageRequest(accessToken: String, requestId: String, accept: Boolean): MessageRequestAnswer
    suspend fun getConversations(accessToken: String): List<ConversationSummary>
    suspend fun getMessages(accessToken: String, conversationId: String, before: String?): MessagePage
    suspend fun sendChatMessage(accessToken: String, conversationId: String, body: String): ChatMessage
    suspend fun blockUser(accessToken: String, userId: String)
    suspend fun reportUser(
        accessToken: String,
        userId: String,
        reason: ReportReason,
        conversationId: String?,
        context: String? = null
    )
    suspend fun getReportedCases(accessToken: String): List<com.example.trafficjam.model.moderation.ReportedCase>
    suspend fun resolveCase(accessToken: String, userId: String, resolution: String)
    suspend fun unbanUser(accessToken: String, userId: String)
    suspend fun previewTestData(accessToken: String): com.example.trafficjam.model.moderation.TestDataSummary
    suspend fun removeTestData(accessToken: String): com.example.trafficjam.model.moderation.TestDataSummary
    suspend fun getBlockedUsers(accessToken: String): List<ChatUser>
    suspend fun unblockUser(accessToken: String, userId: String)
    suspend fun markConversationRead(accessToken: String, conversationId: String)
    suspend fun getJamGroups(accessToken: String): List<JamGroup>
    suspend fun joinJamGroup(accessToken: String, groupId: String): JamGroup
    suspend fun leaveJamGroup(accessToken: String, groupId: String)
    suspend fun declineJamInvite(accessToken: String, groupId: String)
    suspend fun reportJamClearing(accessToken: String, groupId: String)
    suspend fun markJamGroupRead(accessToken: String, groupId: String)
    suspend fun sendVoiceMessage(accessToken: String, conversationId: String, audio: ByteArray, durationMs: Int): ChatMessage
    suspend fun sendJamVoiceMessage(accessToken: String, groupId: String, audio: ByteArray, durationMs: Int): JamMessage
    suspend fun getRadioStatus(accessToken: String): com.example.trafficjam.model.radio.RadioStatus
    suspend fun setRadioChannel(accessToken: String, channel: String?, rangeKm: Int?): com.example.trafficjam.model.radio.RadioStatus
    suspend fun getActiveRadioChannels(accessToken: String): List<com.example.trafficjam.model.radio.ActiveRadioChannel>
    suspend fun sendRadioTranscript(accessToken: String, transcript: String)
    suspend fun sendRadio(
        accessToken: String,
        channel: String?,
        groupId: String?,
        audio: ByteArray,
        durationMs: Int
    ): com.example.trafficjam.model.radio.RadioSendResult
    suspend fun getVoiceAudio(accessToken: String, messageId: String): ByteArray
    suspend fun getDriverStats(accessToken: String, userId: String?): com.example.trafficjam.model.report.DriverStats
    suspend fun getRating(accessToken: String, userId: String?): com.example.trafficjam.model.rating.RatingSummary
    suspend fun rateDriver(accessToken: String, userId: String, request: com.example.trafficjam.model.rating.RateRequest): com.example.trafficjam.model.rating.RatingSummary
    suspend fun removeRating(accessToken: String, userId: String): com.example.trafficjam.model.rating.RatingSummary
    suspend fun getReceivedDowns(accessToken: String): List<com.example.trafficjam.model.rating.ReceivedDownRating>
    suspend fun disputeRating(accessToken: String, ratingId: String)
    suspend fun getRatingsForReview(accessToken: String): List<com.example.trafficjam.model.rating.RatingForReview>
    suspend fun resolveRatingReview(accessToken: String, ratingId: String, keep: Boolean)
    suspend fun getRoutes(accessToken: String): List<com.example.trafficjam.model.route.SavedRoute>
    suspend fun createRoute(accessToken: String, route: com.example.trafficjam.model.route.RouteInput): List<com.example.trafficjam.model.route.SavedRoute>
    suspend fun deleteRoute(accessToken: String, routeId: String)
    suspend fun getJamBets(accessToken: String, groupId: String): com.example.trafficjam.model.jam.JamBets
    suspend fun getJamSummary(accessToken: String, groupId: String, lang: String): com.example.trafficjam.model.jam.JamSummary
    suspend fun getLiveAccess(accessToken: String, request: com.example.trafficjam.model.live.LiveTokenRequest): com.example.trafficjam.model.live.LiveAccess
    suspend fun placeJamBet(accessToken: String, groupId: String, minutes: Int): com.example.trafficjam.model.jam.JamBets
    suspend fun getSlfRound(accessToken: String, groupId: String): com.example.trafficjam.model.jam.SlfRound?
    suspend fun startSlfRound(accessToken: String, groupId: String): com.example.trafficjam.model.jam.SlfRound?
    suspend fun answerSlfRound(accessToken: String, groupId: String, answers: com.example.trafficjam.model.jam.SlfAnswersRequest): com.example.trafficjam.model.jam.SlfRound?
    suspend fun getJamMessages(accessToken: String, groupId: String, before: String?): JamMessagePage
    suspend fun sendJamMessage(accessToken: String, groupId: String, body: String): JamMessage
    suspend fun getCurrentGame(accessToken: String, conversationId: String): Game?
    suspend fun inviteToGame(accessToken: String, conversationId: String, type: GameType, word: String? = null): Game
    suspend fun answerGameInvite(accessToken: String, gameId: String, accept: Boolean): Game
    suspend fun makeGameMove(accessToken: String, gameId: String, move: Int): Game
    suspend fun endGame(accessToken: String, gameId: String): Game
    suspend fun getGameShips(accessToken: String, gameId: String): List<Int>
    suspend fun getGameWord(accessToken: String, gameId: String): String?
    suspend fun playGameWord(accessToken: String, gameId: String, word: String): Game
    suspend fun claimGameTimeout(accessToken: String, gameId: String): Game
    suspend fun getTrafficReports(accessToken: String): List<TrafficReport>
    suspend fun getPois(accessToken: String): List<com.example.trafficjam.model.poi.Poi>
    suspend fun getOwnRoad(accessToken: String): String?
    suspend fun createTrafficReport(
        accessToken: String,
        type: TrafficReportType,
        text: String?,
        place: GeoPosition? = null
    ): TrafficReport
    suspend fun uploadTrafficReportPhoto(accessToken: String, reportId: String, jpeg: ByteArray): TrafficReport
    suspend fun createVoiceReport(
        accessToken: String,
        turns: List<String>
    ): com.example.trafficjam.model.report.VoiceReportResponse
    suspend fun getTrafficReportPhoto(accessToken: String, reportId: String): ByteArray
    /** Returns null when the report disappeared because of "Weg" votes. */
    suspend fun voteTrafficReport(accessToken: String, reportId: String, stillThere: Boolean): TrafficReport?
    suspend fun deleteTrafficReport(accessToken: String, reportId: String)
    suspend fun reportTrafficReport(accessToken: String, reportId: String, reason: ReportReason)
    suspend fun registerPushToken(accessToken: String, token: String)
    suspend fun deletePushToken(accessToken: String, token: String)
    suspend fun logout(accessToken: String)
    suspend fun getPrivacyConsent(accessToken: String): PrivacyConsent
    suspend fun acceptPrivacy(accessToken: String, version: Int): PrivacyConsent
    suspend fun exportMyData(accessToken: String): ByteArray
    suspend fun deleteAccount(accessToken: String, password: String)
}

class AuthApiClient private constructor(
    private val api: TrafficJamApi
) : AuthRemoteDataSource {
    override suspend fun register(request: RegisterRequest): AuthResponse = api.register(request)

    override suspend fun requestPasswordReset(email: String) {
        api.requestPasswordReset(com.example.trafficjam.model.auth.PasswordResetRequest(email)).let { if (!it.isSuccessful) throw retrofit2.HttpException(it) }
    }

    override suspend fun confirmPasswordReset(email: String, code: String, password: String) {
        api.confirmPasswordReset(com.example.trafficjam.model.auth.PasswordResetConfirmRequest(email, code, password)).let { if (!it.isSuccessful) throw retrofit2.HttpException(it) }
    }

    override suspend fun login(request: LoginRequest): AuthResponse = api.login(request)

    override suspend fun getProfile(accessToken: String): ProfileResponse =
        api.getProfile(authorizationHeader(accessToken))

    override suspend fun updateProfile(
        accessToken: String,
        request: UpdateProfileRequest
    ): ProfileResponse = api.updateProfile(authorizationHeader(accessToken), request)

    override suspend fun getProfileImage(accessToken: String): ByteArray? = try {
        api.getProfileImage(authorizationHeader(accessToken)).bytes()
    } catch (error: retrofit2.HttpException) {
        if (error.code() == 404) null else throw error
    }

    override suspend fun updateProfileImage(accessToken: String, image: ByteArray) {
        api.updateProfileImage(
            authorizationHeader(accessToken),
            "image/jpeg",
            image.toRequestBody("image/jpeg".toMediaType())
        )
    }

    override suspend fun deleteProfileImage(accessToken: String) {
        api.deleteProfileImage(authorizationHeader(accessToken))
    }

    override suspend fun updateLocation(accessToken: String, request: DriverLocationRequest) {
        api.updateLocation(authorizationHeader(accessToken), request)
    }

    override suspend fun deleteLocation(accessToken: String) {
        api.deleteLocation(authorizationHeader(accessToken))
    }

    override suspend fun getNearbyDrivers(accessToken: String): List<NearbyDriver> =
        api.getNearbyDrivers(authorizationHeader(accessToken)).drivers.map { it.toNearbyDriver() }

    override suspend fun sendMessageRequest(
        accessToken: String,
        recipientUserId: String
    ): MessageRequestDto = api.sendMessageRequest(
        authorizationHeader(accessToken),
        SendMessageRequest(recipientUserId)
    ).request

    override suspend fun getMessageRequests(accessToken: String): MessageRequestLists =
        api.getMessageRequests(authorizationHeader(accessToken))

    override suspend fun answerMessageRequest(
        accessToken: String,
        requestId: String,
        accept: Boolean
    ): MessageRequestAnswer = api.answerMessageRequest(
        authorizationHeader(accessToken),
        requestId,
        if (accept) "accept" else "reject"
    )

    override suspend fun getConversations(accessToken: String): List<ConversationSummary> =
        api.getConversations(authorizationHeader(accessToken)).conversations

    override suspend fun getMessages(
        accessToken: String,
        conversationId: String,
        before: String?
    ): MessagePage = api.getMessages(authorizationHeader(accessToken), conversationId, before, MESSAGE_PAGE_SIZE)

    override suspend fun sendChatMessage(
        accessToken: String,
        conversationId: String,
        body: String
    ): ChatMessage = api.sendChatMessage(
        authorizationHeader(accessToken),
        conversationId,
        SendChatMessageRequest(body)
    ).message

    override suspend fun blockUser(accessToken: String, userId: String) {
        api.blockUser(authorizationHeader(accessToken), BlockUserRequest(userId))
    }

    override suspend fun reportUser(
        accessToken: String,
        userId: String,
        reason: ReportReason,
        conversationId: String?,
        context: String?
    ) {
        api.reportUser(
            authorizationHeader(accessToken),
            ReportUserRequest(userId, reason.apiValue, conversationId, context)
        ).close()
    }

    override suspend fun getReportedCases(accessToken: String) =
        api.getReportedCases(authorizationHeader(accessToken)).cases

    override suspend fun resolveCase(accessToken: String, userId: String, resolution: String) {
        api.resolveCase(authorizationHeader(accessToken), userId, com.example.trafficjam.model.moderation.ResolveCaseRequest(resolution)).close()
    }

    override suspend fun previewTestData(accessToken: String) =
        api.previewTestData(authorizationHeader(accessToken)).summary

    override suspend fun removeTestData(accessToken: String) =
        api.removeTestData(authorizationHeader(accessToken)).summary

    override suspend fun unbanUser(accessToken: String, userId: String) {
        api.unbanUser(authorizationHeader(accessToken), userId).close()
    }

    override suspend fun getBlockedUsers(accessToken: String): List<ChatUser> =
        api.getBlockedUsers(authorizationHeader(accessToken)).users

    override suspend fun getJamGroups(accessToken: String): List<JamGroup> =
        api.getJamGroups(authorizationHeader(accessToken)).groups

    override suspend fun joinJamGroup(accessToken: String, groupId: String): JamGroup =
        api.joinJamGroup(authorizationHeader(accessToken), groupId).group

    override suspend fun sendVoiceMessage(
        accessToken: String,
        conversationId: String,
        audio: ByteArray,
        durationMs: Int
    ): ChatMessage {
        val body = api.sendVoice(authorizationHeader(accessToken), "conversations", conversationId, durationMs, audio.toAudioBody())
        return gson.fromJson(body.string(), ChatMessageResponse::class.java).message
    }

    override suspend fun sendJamVoiceMessage(
        accessToken: String,
        groupId: String,
        audio: ByteArray,
        durationMs: Int
    ): JamMessage {
        val body = api.sendVoice(authorizationHeader(accessToken), "jam-groups", groupId, durationMs, audio.toAudioBody())
        return gson.fromJson(body.string(), JamMessageResponse::class.java).message
    }

    override suspend fun getRadioStatus(accessToken: String) = api.getRadioStatus(authorizationHeader(accessToken))

    override suspend fun sendRadioTranscript(accessToken: String, transcript: String) {
        api.sendRadioTranscript(
            authorizationHeader(accessToken),
            com.example.trafficjam.model.radio.RadioTranscriptRequest(transcript)
        ).close()
    }

    override suspend fun getActiveRadioChannels(accessToken: String) =
        api.getActiveRadioChannels(authorizationHeader(accessToken)).channels

    override suspend fun setRadioChannel(accessToken: String, channel: String?, rangeKm: Int?) =
        api.setRadioChannel(
            authorizationHeader(accessToken),
            com.example.trafficjam.model.radio.RadioChannelRequest(channel, rangeKm)
        )

    override suspend fun sendRadio(accessToken: String, channel: String?, groupId: String?, audio: ByteArray, durationMs: Int) =
        api.sendRadio(authorizationHeader(accessToken), channel, groupId, durationMs, audio.toAudioBody())

    override suspend fun getVoiceAudio(accessToken: String, messageId: String): ByteArray =
        api.getVoice(authorizationHeader(accessToken), messageId).bytes()

    private fun ByteArray.toAudioBody() = toRequestBody("audio/mp4".toMediaType())

    private val gson = Gson()

    override suspend fun markJamGroupRead(accessToken: String, groupId: String) {
        api.markJamGroupRead(authorizationHeader(accessToken), groupId)
    }

    override suspend fun leaveJamGroup(accessToken: String, groupId: String) {
        api.leaveJamGroup(authorizationHeader(accessToken), groupId)
    }

    override suspend fun reportJamClearing(accessToken: String, groupId: String) {
        api.reportJamClearing(authorizationHeader(accessToken), groupId)
    }

    override suspend fun declineJamInvite(accessToken: String, groupId: String) {
        api.declineJamInvite(authorizationHeader(accessToken), groupId)
    }

    override suspend fun getDriverStats(accessToken: String, userId: String?) =
        api.getDriverStats(authorizationHeader(accessToken), userId ?: "me")

    override suspend fun getRating(accessToken: String, userId: String?) =
        api.getRating(authorizationHeader(accessToken), userId ?: "me").rating

    override suspend fun rateDriver(accessToken: String, userId: String, request: com.example.trafficjam.model.rating.RateRequest) =
        api.rateDriver(authorizationHeader(accessToken), userId, request).rating

    override suspend fun removeRating(accessToken: String, userId: String) =
        api.removeRating(authorizationHeader(accessToken), userId).rating

    override suspend fun getReceivedDowns(accessToken: String) =
        api.getReceivedDowns(authorizationHeader(accessToken)).ratings

    override suspend fun disputeRating(accessToken: String, ratingId: String) {
        api.disputeRating(authorizationHeader(accessToken), ratingId).close()
    }

    override suspend fun getRatingsForReview(accessToken: String) =
        api.getRatingsForReview(authorizationHeader(accessToken)).ratings

    override suspend fun resolveRatingReview(accessToken: String, ratingId: String, keep: Boolean) {
        api.resolveRatingReview(authorizationHeader(accessToken), ratingId, if (keep) "keep" else "delete").close()
    }

    override suspend fun getRoutes(accessToken: String) = api.getRoutes(authorizationHeader(accessToken)).routes

    override suspend fun createRoute(accessToken: String, route: com.example.trafficjam.model.route.RouteInput) =
        api.createRoute(authorizationHeader(accessToken), route).routes

    override suspend fun deleteRoute(accessToken: String, routeId: String) {
        api.deleteRoute(authorizationHeader(accessToken), routeId)
    }

    override suspend fun getJamBets(accessToken: String, groupId: String) =
        api.getJamBets(authorizationHeader(accessToken), groupId)

    override suspend fun getJamSummary(accessToken: String, groupId: String, lang: String) =
        api.getJamSummary(authorizationHeader(accessToken), groupId, lang)

    override suspend fun getLiveAccess(accessToken: String, request: com.example.trafficjam.model.live.LiveTokenRequest) =
        api.getLiveAccess(authorizationHeader(accessToken), request)

    override suspend fun placeJamBet(accessToken: String, groupId: String, minutes: Int) =
        api.placeJamBet(authorizationHeader(accessToken), groupId, com.example.trafficjam.model.jam.PlaceJamBetRequest(minutes))

    override suspend fun getSlfRound(accessToken: String, groupId: String) =
        api.getSlfRound(authorizationHeader(accessToken), groupId).round

    override suspend fun startSlfRound(accessToken: String, groupId: String) =
        api.startSlfRound(authorizationHeader(accessToken), groupId).round

    override suspend fun answerSlfRound(accessToken: String, groupId: String, answers: com.example.trafficjam.model.jam.SlfAnswersRequest) =
        api.answerSlfRound(authorizationHeader(accessToken), groupId, answers).round

    override suspend fun getJamMessages(accessToken: String, groupId: String, before: String?): JamMessagePage =
        api.getJamMessages(authorizationHeader(accessToken), groupId, before, MESSAGE_PAGE_SIZE)

    override suspend fun sendJamMessage(accessToken: String, groupId: String, body: String): JamMessage =
        api.sendJamMessage(authorizationHeader(accessToken), groupId, SendChatMessageRequest(body)).message

    override suspend fun markConversationRead(accessToken: String, conversationId: String) {
        api.markConversationRead(authorizationHeader(accessToken), conversationId)
    }

    override suspend fun unblockUser(accessToken: String, userId: String) {
        api.unblockUser(authorizationHeader(accessToken), userId)
    }

    override suspend fun getCurrentGame(accessToken: String, conversationId: String): Game? =
        api.getCurrentGame(authorizationHeader(accessToken), conversationId).game

    override suspend fun inviteToGame(accessToken: String, conversationId: String, type: GameType, word: String?): Game =
        api.inviteToGame(authorizationHeader(accessToken), conversationId, GameInviteRequest(type.apiValue, word))
            .requireGame()

    override suspend fun answerGameInvite(accessToken: String, gameId: String, accept: Boolean): Game =
        api.gameAction(authorizationHeader(accessToken), gameId, if (accept) "accept" else "decline")
            .requireGame()

    override suspend fun makeGameMove(accessToken: String, gameId: String, move: Int): Game =
        api.makeGameMove(authorizationHeader(accessToken), gameId, GameMoveRequest(move)).requireGame()

    override suspend fun playGameWord(accessToken: String, gameId: String, word: String): Game =
        api.playGameWord(authorizationHeader(accessToken), gameId, com.example.trafficjam.model.chat.GameWordRequest(word)).requireGame()

    override suspend fun claimGameTimeout(accessToken: String, gameId: String): Game =
        api.claimGameTimeout(authorizationHeader(accessToken), gameId).requireGame()

    override suspend fun getGameWord(accessToken: String, gameId: String): String? =
        api.getGameWord(authorizationHeader(accessToken), gameId).word

    override suspend fun getGameShips(accessToken: String, gameId: String): List<Int> =
        api.getGameShips(authorizationHeader(accessToken), gameId).cells

    override suspend fun endGame(accessToken: String, gameId: String): Game =
        api.gameAction(authorizationHeader(accessToken), gameId, "end").requireGame()

    override suspend fun getPois(accessToken: String) = api.getPois(authorizationHeader(accessToken)).pois

    override suspend fun getOwnRoad(accessToken: String) = api.getOwnRoad(authorizationHeader(accessToken)).road

    override suspend fun getTrafficReports(accessToken: String): List<TrafficReport> =
        api.getTrafficReports(authorizationHeader(accessToken)).reports

    override suspend fun createTrafficReport(
        accessToken: String,
        type: TrafficReportType,
        text: String?,
        place: GeoPosition?
    ): TrafficReport =
        api.createTrafficReport(
            authorizationHeader(accessToken),
            CreateTrafficReportRequest(type.apiValue, text, place?.latitude, place?.longitude)
        )
            .requireReport()

    override suspend fun createVoiceReport(accessToken: String, turns: List<String>) =
        api.createVoiceReport(
            authorizationHeader(accessToken),
            com.example.trafficjam.model.report.VoiceReportRequest(turns)
        )

    override suspend fun uploadTrafficReportPhoto(accessToken: String, reportId: String, jpeg: ByteArray): TrafficReport =
        api.uploadTrafficReportPhoto(
            authorizationHeader(accessToken),
            reportId,
            jpeg.toRequestBody("image/jpeg".toMediaType())
        ).requireReport()

    override suspend fun getTrafficReportPhoto(accessToken: String, reportId: String): ByteArray =
        api.getTrafficReportPhoto(authorizationHeader(accessToken), reportId).bytes()

    override suspend fun voteTrafficReport(accessToken: String, reportId: String, stillThere: Boolean): TrafficReport? =
        api.voteTrafficReport(
            authorizationHeader(accessToken),
            reportId,
            TrafficReportVoteRequest(if (stillThere) "still_there" else "gone")
        ).report

    override suspend fun deleteTrafficReport(accessToken: String, reportId: String) {
        api.deleteTrafficReport(authorizationHeader(accessToken), reportId)
    }

    override suspend fun reportTrafficReport(accessToken: String, reportId: String, reason: ReportReason) {
        api.reportTrafficReport(authorizationHeader(accessToken), reportId, TrafficReportAbuseRequest(reason.apiValue))
            .close()
    }

    override suspend fun registerPushToken(accessToken: String, token: String) {
        api.registerPushToken(authorizationHeader(accessToken), PushTokenRequest(token))
    }

    override suspend fun deletePushToken(accessToken: String, token: String) {
        api.deletePushToken(authorizationHeader(accessToken), PushTokenRequest(token))
    }

    override suspend fun logout(accessToken: String) {
        api.logout(authorizationHeader(accessToken))
    }

    override suspend fun getPrivacyConsent(accessToken: String): PrivacyConsent =
        api.getPrivacyConsent(authorizationHeader(accessToken)).consent

    override suspend fun acceptPrivacy(accessToken: String, version: Int): PrivacyConsent =
        api.acceptPrivacy(authorizationHeader(accessToken), PrivacyConsentRequest(version)).consent

    override suspend fun exportMyData(accessToken: String): ByteArray =
        api.exportMyData(authorizationHeader(accessToken)).use { it.bytes() }

    override suspend fun deleteAccount(accessToken: String, password: String) {
        api.deleteAccount(authorizationHeader(accessToken), DeleteAccountRequest(password))
    }

    companion object {
        private const val MESSAGE_PAGE_SIZE = 30

        fun create(baseUrl: String): AuthApiClient {
            val httpClient = OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .build()
            val retrofit = Retrofit.Builder()
                .baseUrl(baseUrl.withTrailingSlash())
                .client(httpClient)
                .addConverterFactory(GsonConverterFactory.create())
                .build()

            return AuthApiClient(retrofit.create(TrafficJamApi::class.java))
        }
    }
}

internal fun authorizationHeader(accessToken: String): String {
    require(accessToken.isNotBlank()) { "Access token must not be blank" }
    return "Bearer $accessToken"
}

private fun GameResponse.requireGame(): Game =
    game ?: throw IllegalStateException("Server response did not contain a game")

private fun TrafficReportResponse.requireReport(): TrafficReport =
    report ?: throw IllegalStateException("Server response did not contain a report")

private fun String.withTrailingSlash(): String = if (endsWith('/')) this else "$this/"
