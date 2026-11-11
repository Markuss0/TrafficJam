package com.example.trafficjam.service.auth

import com.example.trafficjam.model.GeoPosition
import com.example.trafficjam.model.auth.AuthResponse
import com.example.trafficjam.model.auth.LoginRequest
import com.example.trafficjam.model.auth.ProfileResponse
import com.example.trafficjam.model.auth.RegisterRequest
import com.example.trafficjam.model.auth.StoredSession
import com.example.trafficjam.model.auth.UpdateProfileRequest
import com.example.trafficjam.model.location.DriverLocationRequest
import com.example.trafficjam.model.NearbyDriver
import com.example.trafficjam.model.message.MessageRequestDto
import com.example.trafficjam.model.chat.ChatMessage
import com.example.trafficjam.model.chat.ChatUser
import com.example.trafficjam.model.chat.Game
import com.example.trafficjam.model.chat.GameType
import com.example.trafficjam.model.chat.ConversationSummary
import com.example.trafficjam.model.chat.MessagePage
import com.example.trafficjam.model.chat.MessageRequestAnswer
import com.example.trafficjam.model.chat.MessageRequestLists
import com.example.trafficjam.model.chat.ReportReason
import com.example.trafficjam.model.jam.JamGroup
import com.example.trafficjam.model.jam.JamMessage
import com.example.trafficjam.model.jam.JamMessagePage
import com.example.trafficjam.model.report.TrafficReport
import com.example.trafficjam.model.report.TrafficReportType
import com.example.trafficjam.model.privacy.PrivacyConsent
import com.example.trafficjam.service.api.AuthRemoteDataSource
import kotlinx.coroutines.flow.Flow
import retrofit2.HttpException

class NotAuthenticatedException : IllegalStateException("No local authentication session")

class AuthRepository(
    private val remote: AuthRemoteDataSource,
    private val sessionStore: SessionStore
) {
    val session: Flow<StoredSession?> = sessionStore.session

    suspend fun register(request: RegisterRequest): AuthResponse {
        val response = remote.register(request)
        saveSession(response)
        return response
    }

    suspend fun requestPasswordReset(email: String) = remote.requestPasswordReset(email)

    suspend fun confirmPasswordReset(email: String, code: String, password: String) =
        remote.confirmPasswordReset(email, code, password)

    suspend fun login(request: LoginRequest): AuthResponse {
        val response = remote.login(request)
        saveSession(response)
        return response
    }

    suspend fun getProfile(): ProfileResponse = withStoredToken(remote::getProfile)

    suspend fun updateProfile(request: UpdateProfileRequest): ProfileResponse =
        withStoredToken { token -> remote.updateProfile(token, request) }

    suspend fun getProfileImage(): ByteArray? = withStoredToken(remote::getProfileImage)

    suspend fun updateProfileImage(image: ByteArray) =
        withStoredToken { token -> remote.updateProfileImage(token, image) }

    suspend fun deleteProfileImage() = withStoredToken(remote::deleteProfileImage)

    suspend fun updateLocation(request: DriverLocationRequest) =
        withStoredToken { token -> remote.updateLocation(token, request) }

    suspend fun deleteLocation() = withStoredToken(remote::deleteLocation)

    suspend fun getNearbyDrivers(): List<NearbyDriver> = withStoredToken(remote::getNearbyDrivers)

    suspend fun sendMessageRequest(recipientUserId: String): MessageRequestDto =
        withStoredToken { token -> remote.sendMessageRequest(token, recipientUserId) }

    suspend fun getMessageRequests(): MessageRequestLists = withStoredToken(remote::getMessageRequests)

    suspend fun answerMessageRequest(requestId: String, accept: Boolean): MessageRequestAnswer =
        withStoredToken { token -> remote.answerMessageRequest(token, requestId, accept) }

    suspend fun getConversations(): List<ConversationSummary> = withStoredToken(remote::getConversations)

    suspend fun getMessages(conversationId: String, before: String? = null): MessagePage =
        withStoredToken { token -> remote.getMessages(token, conversationId, before) }

    suspend fun sendChatMessage(conversationId: String, body: String): ChatMessage =
        withStoredToken { token -> remote.sendChatMessage(token, conversationId, body) }

    suspend fun getJamGroups(): List<JamGroup> = withStoredToken(remote::getJamGroups)

    suspend fun joinJamGroup(groupId: String): JamGroup =
        withStoredToken { token -> remote.joinJamGroup(token, groupId) }

    suspend fun sendVoiceMessage(conversationId: String, audio: ByteArray, durationMs: Int): ChatMessage =
        withStoredToken { token -> remote.sendVoiceMessage(token, conversationId, audio, durationMs) }

    suspend fun sendJamVoiceMessage(groupId: String, audio: ByteArray, durationMs: Int): JamMessage =
        withStoredToken { token -> remote.sendJamVoiceMessage(token, groupId, audio, durationMs) }

    suspend fun getVoiceAudio(messageId: String): ByteArray =
        withStoredToken { token -> remote.getVoiceAudio(token, messageId) }

    suspend fun markJamGroupRead(groupId: String) =
        withStoredToken { token -> remote.markJamGroupRead(token, groupId) }

    suspend fun leaveJamGroup(groupId: String) =
        withStoredToken { token -> remote.leaveJamGroup(token, groupId) }

    suspend fun reportJamClearing(groupId: String) =
        withStoredToken { token -> remote.reportJamClearing(token, groupId) }

    suspend fun declineJamInvite(groupId: String) =
        withStoredToken { token -> remote.declineJamInvite(token, groupId) }

    /** Null means the own points and badges. */
    suspend fun getDriverStats(userId: String? = null) =
        withStoredToken { token -> remote.getDriverStats(token, userId) }

    /** Null means the own thumbs. */
    suspend fun getRating(userId: String? = null) = withStoredToken { token -> remote.getRating(token, userId) }

    suspend fun rateDriver(userId: String, value: Int, reason: String?, comment: String) =
        withStoredToken { token -> remote.rateDriver(token, userId, com.example.trafficjam.model.rating.RateRequest(value, reason, comment)) }

    suspend fun removeRating(userId: String) = withStoredToken { token -> remote.removeRating(token, userId) }

    suspend fun getReceivedDowns() = withStoredToken { token -> remote.getReceivedDowns(token) }

    suspend fun disputeRating(ratingId: String) = withStoredToken { token -> remote.disputeRating(token, ratingId) }

    suspend fun getRatingsForReview() = withStoredToken { token -> remote.getRatingsForReview(token) }

    suspend fun resolveRatingReview(ratingId: String, keep: Boolean) =
        withStoredToken { token -> remote.resolveRatingReview(token, ratingId, keep) }

    suspend fun getRoutes() = withStoredToken { token -> remote.getRoutes(token) }

    suspend fun createRoute(route: com.example.trafficjam.model.route.RouteInput) =
        withStoredToken { token -> remote.createRoute(token, route) }

    suspend fun deleteRoute(routeId: String) = withStoredToken { token -> remote.deleteRoute(token, routeId) }

    /** Live radio: access to the LiveKit room of a jam group or a radio channel. */
    suspend fun getLiveAccess(groupId: String? = null, channel: String? = null) =
        withStoredToken { token -> remote.getLiveAccess(token, com.example.trafficjam.model.live.LiveTokenRequest(groupId, channel)) }

    /** "✨ Was ist los?": AI summary of the group chat in the app language. */
    suspend fun getJamSummary(groupId: String, lang: String) =
        withStoredToken { token -> remote.getJamSummary(token, groupId, lang) }

    suspend fun getJamBets(groupId: String) =
        withStoredToken { token -> remote.getJamBets(token, groupId) }

    suspend fun placeJamBet(groupId: String, minutes: Int) =
        withStoredToken { token -> remote.placeJamBet(token, groupId, minutes) }

    suspend fun getSlfRound(groupId: String) =
        withStoredToken { token -> remote.getSlfRound(token, groupId) }

    suspend fun startSlfRound(groupId: String) =
        withStoredToken { token -> remote.startSlfRound(token, groupId) }

    suspend fun answerSlfRound(groupId: String, answers: com.example.trafficjam.model.jam.SlfAnswersRequest) =
        withStoredToken { token -> remote.answerSlfRound(token, groupId, answers) }

    suspend fun getJamMessages(groupId: String, before: String? = null): JamMessagePage =
        withStoredToken { token -> remote.getJamMessages(token, groupId, before) }

    suspend fun sendJamMessage(groupId: String, body: String): JamMessage =
        withStoredToken { token -> remote.sendJamMessage(token, groupId, body) }

    suspend fun markConversationRead(conversationId: String) =
        withStoredToken { token -> remote.markConversationRead(token, conversationId) }

    suspend fun blockUser(userId: String) =
        withStoredToken { token -> remote.blockUser(token, userId) }

    suspend fun reportUser(userId: String, reason: ReportReason, conversationId: String? = null, context: String? = null) =
        withStoredToken { token -> remote.reportUser(token, userId, reason, conversationId, context) }

    suspend fun getReportedCases() = withStoredToken { token -> remote.getReportedCases(token) }

    suspend fun resolveCase(userId: String, resolution: String) =
        withStoredToken { token -> remote.resolveCase(token, userId, resolution) }

    suspend fun unbanUser(userId: String) = withStoredToken { token -> remote.unbanUser(token, userId) }

    suspend fun previewTestData() = withStoredToken { token -> remote.previewTestData(token) }

    suspend fun removeTestData() = withStoredToken { token -> remote.removeTestData(token) }

    suspend fun getBlockedUsers(): List<ChatUser> = withStoredToken(remote::getBlockedUsers)

    suspend fun unblockUser(userId: String) =
        withStoredToken { token -> remote.unblockUser(token, userId) }

    suspend fun getCurrentGame(conversationId: String): Game? =
        withStoredToken { token -> remote.getCurrentGame(token, conversationId) }

    suspend fun inviteToGame(conversationId: String, type: GameType, word: String? = null): Game =
        withStoredToken { token -> remote.inviteToGame(token, conversationId, type, word) }

    suspend fun answerGameInvite(gameId: String, accept: Boolean): Game =
        withStoredToken { token -> remote.answerGameInvite(token, gameId, accept) }

    suspend fun makeGameMove(gameId: String, move: Int): Game =
        withStoredToken { token -> remote.makeGameMove(token, gameId, move) }

    suspend fun playGameWord(gameId: String, word: String): Game =
        withStoredToken { token -> remote.playGameWord(token, gameId, word) }

    suspend fun claimGameTimeout(gameId: String): Game =
        withStoredToken { token -> remote.claimGameTimeout(token, gameId) }

    suspend fun getGameWord(gameId: String): String? =
        withStoredToken { token -> remote.getGameWord(token, gameId) }

    suspend fun getGameShips(gameId: String): List<Int> =
        withStoredToken { token -> remote.getGameShips(token, gameId) }

    suspend fun endGame(gameId: String): Game =
        withStoredToken { token -> remote.endGame(token, gameId) }

    suspend fun getTrafficReports(): List<TrafficReport> = withStoredToken(remote::getTrafficReports)

    suspend fun getPois(): List<com.example.trafficjam.model.poi.Poi> = withStoredToken(remote::getPois)

    suspend fun getOwnRoad(): String? = withStoredToken(remote::getOwnRoad)

    suspend fun createTrafficReport(type: TrafficReportType, text: String?, place: GeoPosition? = null): TrafficReport =
        withStoredToken { token -> remote.createTrafficReport(token, type, text, place) }

    suspend fun getRadioStatus() = withStoredToken { token -> remote.getRadioStatus(token) }

    suspend fun setRadioChannel(channel: String?, rangeKm: Int? = null) =
        withStoredToken { token -> remote.setRadioChannel(token, channel, rangeKm) }

    suspend fun sendRadioTranscript(transcript: String) =
        withStoredToken { token -> remote.sendRadioTranscript(token, transcript) }

    suspend fun getActiveRadioChannels() = withStoredToken { token -> remote.getActiveRadioChannels(token) }

    suspend fun sendRadio(channel: String?, groupId: String?, audio: ByteArray, durationMs: Int) =
        withStoredToken { token -> remote.sendRadio(token, channel, groupId, audio, durationMs) }

    suspend fun createVoiceReport(turns: List<String>) =
        withStoredToken { token -> remote.createVoiceReport(token, turns) }

    suspend fun uploadTrafficReportPhoto(reportId: String, jpeg: ByteArray): TrafficReport =
        withStoredToken { token -> remote.uploadTrafficReportPhoto(token, reportId, jpeg) }

    suspend fun getTrafficReportPhoto(reportId: String): ByteArray =
        withStoredToken { token -> remote.getTrafficReportPhoto(token, reportId) }

    suspend fun voteTrafficReport(reportId: String, stillThere: Boolean): TrafficReport? =
        withStoredToken { token -> remote.voteTrafficReport(token, reportId, stillThere) }

    suspend fun deleteTrafficReport(reportId: String) =
        withStoredToken { token -> remote.deleteTrafficReport(token, reportId) }

    suspend fun reportTrafficReport(reportId: String, reason: ReportReason) =
        withStoredToken { token -> remote.reportTrafficReport(token, reportId, reason) }

    suspend fun getStoredAccessToken(): String? = sessionStore.getSession()?.accessToken

    suspend fun registerPushToken(token: String) =
        withStoredToken { accessToken -> remote.registerPushToken(accessToken, token) }

    suspend fun deletePushToken(token: String) =
        withStoredToken { accessToken -> remote.deletePushToken(accessToken, token) }

    /**
     * Logs out on this phone in every case. Revoking the token on the server is best effort: without a
     * connection the app used to crash here (the session expires on the server by itself).
     */
    suspend fun logout() {
        val accessToken = sessionStore.getSession()?.accessToken
        try {
            if (accessToken != null) remote.logout(accessToken)
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (_: Exception) {
            // Server not reachable or token already invalid: the local logout below is what matters.
        } finally {
            sessionStore.clearSession()
        }
    }

    suspend fun getPrivacyConsent(): PrivacyConsent = withStoredToken(remote::getPrivacyConsent)

    suspend fun acceptPrivacy(version: Int): PrivacyConsent =
        withStoredToken { token -> remote.acceptPrivacy(token, version) }

    /** All data the server stores about the user, as JSON. */
    suspend fun exportMyData(): ByteArray = withStoredToken(remote::exportMyData)

    /** Deletes the account on the server; the local session is removed afterwards. */
    suspend fun deleteAccount(password: String) {
        withStoredToken { token -> remote.deleteAccount(token, password) }
        sessionStore.clearSession()
    }

    private suspend fun saveSession(response: AuthResponse) {
        sessionStore.saveSession(
            StoredSession(
                accessToken = response.accessToken,
                expiresAt = response.expiresAt
            )
        )
    }

    private suspend fun <T> withStoredToken(block: suspend (String) -> T): T {
        val accessToken = sessionStore.getSession()?.accessToken
            ?: throw NotAuthenticatedException()
        return try {
            block(accessToken)
        } catch (error: HttpException) {
            if (error.code() == 401) sessionStore.clearSession()
            throw error
        }
    }
}
