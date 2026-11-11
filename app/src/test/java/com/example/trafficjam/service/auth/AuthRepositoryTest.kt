package com.example.trafficjam.service.auth

import com.example.trafficjam.model.auth.AuthResponse
import com.example.trafficjam.model.auth.LoginRequest
import com.example.trafficjam.model.auth.ProfileResponse
import com.example.trafficjam.model.auth.RegisterRequest
import com.example.trafficjam.model.auth.StoredSession
import com.example.trafficjam.model.auth.UpdateProfileRequest
import com.example.trafficjam.model.auth.UserProfile
import com.example.trafficjam.model.location.DriverLocationRequest
import com.example.trafficjam.model.privacy.PrivacyConsent
import com.example.trafficjam.service.api.AuthRemoteDataSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class AuthRepositoryTest {
    private val response = AuthResponse(
        user = UserProfile("user-1", "driver@example.com", "Driver", true),
        accessToken = "token-123",
        expiresAt = "2030-01-01T00:00:00.000Z"
    )

    @Test
    fun loginStoresReturnedSession() = runBlocking {
        val store = FakeSessionStore()
        val repository = AuthRepository(FakeRemote(response), store)

        repository.login(LoginRequest("driver@example.com", "secure password"))

        assertEquals(StoredSession("token-123", response.expiresAt), store.getSession())
    }

    @Test
    fun logoutRevokesRemoteTokenAndClearsLocalSession() = runBlocking {
        val store = FakeSessionStore(StoredSession("token-123", response.expiresAt))
        val remote = FakeRemote(response)
        val repository = AuthRepository(remote, store)

        repository.logout()

        assertEquals("token-123", remote.loggedOutToken)
        assertNull(store.getSession())
    }

    @Test
    fun logoutWithoutServerConnectionStillLogsOutAndDoesNotCrash() = runBlocking {
        val store = FakeSessionStore(StoredSession("token-123", response.expiresAt))
        val remote = FakeRemote(response).apply { logoutError = java.net.ConnectException("Failed to connect") }
        val repository = AuthRepository(remote, store)

        repository.logout()

        assertNull(store.getSession())
    }

    @Test
    fun deleteAccountClearsLocalSessionOnlyAfterSuccess() = runBlocking {
        val session = StoredSession("token-123", response.expiresAt)
        val store = FakeSessionStore(session)
        val remote = FakeRemote(response)
        val repository = AuthRepository(remote, store)

        assertThrows(HttpException::class.java) { runBlocking { repository.deleteAccount("wrong") } }
        assertEquals(session, store.getSession())

        repository.deleteAccount("correct password")
        assertEquals("correct password", remote.deletedWithPassword)
        assertNull(store.getSession())
    }

    @Test
    fun consentIsCurrentOnlyForTheCurrentVersion() {
        assertFalse(PrivacyConsent(null, null, 1).isCurrent)
        assertFalse(PrivacyConsent(1, "2030-01-01T00:00:00.000Z", 2).isCurrent)
        assertTrue(PrivacyConsent(2, "2030-01-01T00:00:00.000Z", 2).isCurrent)
    }
}

private class FakeSessionStore(initial: StoredSession? = null) : SessionStore {
    private val state = MutableStateFlow(initial)
    override val session: Flow<StoredSession?> = state
    override suspend fun getSession(): StoredSession? = state.value
    override suspend fun saveSession(session: StoredSession) { state.value = session }
    override suspend fun clearSession() { state.value = null }
}

private class FakeRemote(private val response: AuthResponse) : AuthRemoteDataSource {
    var loggedOutToken: String? = null
    var logoutError: Exception? = null
    override suspend fun register(request: RegisterRequest): AuthResponse = response
    override suspend fun requestPasswordReset(email: String) = Unit
    override suspend fun confirmPasswordReset(email: String, code: String, password: String) = Unit
    override suspend fun login(request: LoginRequest): AuthResponse = response
    override suspend fun getProfile(accessToken: String): ProfileResponse = ProfileResponse(response.user)
    override suspend fun updateProfile(accessToken: String, request: UpdateProfileRequest): ProfileResponse =
        ProfileResponse(response.user)
    override suspend fun getProfileImage(accessToken: String): ByteArray? = null
    override suspend fun updateProfileImage(accessToken: String, image: ByteArray) = Unit
    override suspend fun deleteProfileImage(accessToken: String) = Unit
    override suspend fun updateLocation(accessToken: String, request: DriverLocationRequest) = Unit
    override suspend fun deleteLocation(accessToken: String) = Unit
    override suspend fun getNearbyDrivers(accessToken: String) = emptyList<com.example.trafficjam.model.NearbyDriver>()
    override suspend fun sendMessageRequest(accessToken: String, recipientUserId: String) =
        com.example.trafficjam.model.message.MessageRequestDto(
            id = "request-1",
            recipientUserId = recipientUserId,
            status = "pending",
            createdAt = "2030-01-01T00:00:00.000Z"
        )
    override suspend fun getMessageRequests(accessToken: String) =
        com.example.trafficjam.model.chat.MessageRequestLists()
    override suspend fun answerMessageRequest(accessToken: String, requestId: String, accept: Boolean) =
        throw UnsupportedOperationException()
    override suspend fun getConversations(accessToken: String) =
        emptyList<com.example.trafficjam.model.chat.ConversationSummary>()
    override suspend fun getMessages(accessToken: String, conversationId: String, before: String?) =
        com.example.trafficjam.model.chat.MessagePage(emptyList(), null)
    override suspend fun sendChatMessage(accessToken: String, conversationId: String, body: String) =
        throw UnsupportedOperationException()
    override suspend fun blockUser(accessToken: String, userId: String) = Unit
    override suspend fun reportUser(
        accessToken: String,
        userId: String,
        reason: com.example.trafficjam.model.chat.ReportReason,
        conversationId: String?,
        context: String?
    ) = Unit
    override suspend fun getReportedCases(accessToken: String) = throw UnsupportedOperationException()
    override suspend fun resolveCase(accessToken: String, userId: String, resolution: String) =
        throw UnsupportedOperationException()
    override suspend fun unbanUser(accessToken: String, userId: String) = throw UnsupportedOperationException()
    override suspend fun previewTestData(accessToken: String) = throw UnsupportedOperationException()
    override suspend fun removeTestData(accessToken: String) = throw UnsupportedOperationException()
    override suspend fun getBlockedUsers(accessToken: String) =
        emptyList<com.example.trafficjam.model.chat.ChatUser>()
    override suspend fun unblockUser(accessToken: String, userId: String) = Unit
    override suspend fun markConversationRead(accessToken: String, conversationId: String) = Unit
    override suspend fun getJamGroups(accessToken: String) = emptyList<com.example.trafficjam.model.jam.JamGroup>()
    override suspend fun joinJamGroup(accessToken: String, groupId: String) = error("unused")
    override suspend fun leaveJamGroup(accessToken: String, groupId: String) = Unit
    override suspend fun declineJamInvite(accessToken: String, groupId: String) = Unit
    override suspend fun reportJamClearing(accessToken: String, groupId: String) = Unit
    override suspend fun getDriverStats(accessToken: String, userId: String?) = error("unused")
    override suspend fun getRating(accessToken: String, userId: String?) = error("unused")
    override suspend fun rateDriver(accessToken: String, userId: String, request: com.example.trafficjam.model.rating.RateRequest) = error("unused")
    override suspend fun removeRating(accessToken: String, userId: String) = error("unused")
    override suspend fun getReceivedDowns(accessToken: String) = error("unused")
    override suspend fun disputeRating(accessToken: String, ratingId: String) = Unit
    override suspend fun getRatingsForReview(accessToken: String) = error("unused")
    override suspend fun resolveRatingReview(accessToken: String, ratingId: String, keep: Boolean) = Unit
    override suspend fun getRoutes(accessToken: String) = error("unused")
    override suspend fun createRoute(accessToken: String, route: com.example.trafficjam.model.route.RouteInput) = error("unused")
    override suspend fun deleteRoute(accessToken: String, routeId: String) = error("unused")
    override suspend fun getJamBets(accessToken: String, groupId: String) = error("unused")
    override suspend fun getJamSummary(accessToken: String, groupId: String, lang: String) = error("unused")
    override suspend fun getLiveAccess(accessToken: String, request: com.example.trafficjam.model.live.LiveTokenRequest) = error("unused")
    override suspend fun getSlfRound(accessToken: String, groupId: String) = error("unused")
    override suspend fun startSlfRound(accessToken: String, groupId: String) = error("unused")
    override suspend fun answerSlfRound(accessToken: String, groupId: String, answers: com.example.trafficjam.model.jam.SlfAnswersRequest) = error("unused")
    override suspend fun placeJamBet(accessToken: String, groupId: String, minutes: Int) = error("unused")
    override suspend fun markJamGroupRead(accessToken: String, groupId: String) = Unit
    override suspend fun sendVoiceMessage(accessToken: String, conversationId: String, audio: ByteArray, durationMs: Int) =
        error("unused")
    override suspend fun sendJamVoiceMessage(accessToken: String, groupId: String, audio: ByteArray, durationMs: Int) =
        error("unused")
    override suspend fun getVoiceAudio(accessToken: String, messageId: String) = ByteArray(0)
    override suspend fun getJamMessages(accessToken: String, groupId: String, before: String?) =
        com.example.trafficjam.model.jam.JamMessagePage(emptyList(), null)
    override suspend fun sendJamMessage(accessToken: String, groupId: String, body: String) = error("unused")
    override suspend fun getCurrentGame(accessToken: String, conversationId: String) = null
    override suspend fun inviteToGame(
        accessToken: String,
        conversationId: String,
        type: com.example.trafficjam.model.chat.GameType,
        word: String?
    ) = throw UnsupportedOperationException()
    override suspend fun answerGameInvite(accessToken: String, gameId: String, accept: Boolean) =
        throw UnsupportedOperationException()
    override suspend fun makeGameMove(accessToken: String, gameId: String, move: Int) =
        throw UnsupportedOperationException()
    override suspend fun getGameShips(accessToken: String, gameId: String): List<Int> = throw UnsupportedOperationException()
    override suspend fun getGameWord(accessToken: String, gameId: String): String? = throw UnsupportedOperationException()
    override suspend fun playGameWord(accessToken: String, gameId: String, word: String) = throw UnsupportedOperationException()
    override suspend fun claimGameTimeout(accessToken: String, gameId: String) = throw UnsupportedOperationException()
    override suspend fun endGame(accessToken: String, gameId: String) =
        throw UnsupportedOperationException()
    override suspend fun getPois(accessToken: String) = throw UnsupportedOperationException()
    override suspend fun getOwnRoad(accessToken: String): String? = throw UnsupportedOperationException()
    override suspend fun getTrafficReports(accessToken: String) =
        emptyList<com.example.trafficjam.model.report.TrafficReport>()
    override suspend fun createTrafficReport(
        accessToken: String,
        type: com.example.trafficjam.model.report.TrafficReportType,
        text: String?,
        place: com.example.trafficjam.model.GeoPosition?
    ) = throw UnsupportedOperationException()
    override suspend fun uploadTrafficReportPhoto(accessToken: String, reportId: String, jpeg: ByteArray) =
        throw UnsupportedOperationException()
    override suspend fun createVoiceReport(accessToken: String, turns: List<String>) =
        throw UnsupportedOperationException()
    override suspend fun getRadioStatus(accessToken: String) = throw UnsupportedOperationException()
    override suspend fun setRadioChannel(accessToken: String, channel: String?, rangeKm: Int?) =
        throw UnsupportedOperationException()
    override suspend fun getActiveRadioChannels(accessToken: String) = throw UnsupportedOperationException()
    override suspend fun sendRadioTranscript(accessToken: String, transcript: String) = throw UnsupportedOperationException()
    override suspend fun sendRadio(accessToken: String, channel: String?, groupId: String?, audio: ByteArray, durationMs: Int) =
        throw UnsupportedOperationException()
    override suspend fun getTrafficReportPhoto(accessToken: String, reportId: String) = ByteArray(0)
    override suspend fun voteTrafficReport(accessToken: String, reportId: String, stillThere: Boolean) = null
    override suspend fun deleteTrafficReport(accessToken: String, reportId: String) = Unit
    override suspend fun reportTrafficReport(
        accessToken: String,
        reportId: String,
        reason: com.example.trafficjam.model.chat.ReportReason
    ) = Unit
    override suspend fun registerPushToken(accessToken: String, token: String) = Unit
    override suspend fun deletePushToken(accessToken: String, token: String) = Unit
    override suspend fun logout(accessToken: String) {
        logoutError?.let { throw it }
        loggedOutToken = accessToken
    }
    var deletedWithPassword: String? = null
    override suspend fun getPrivacyConsent(accessToken: String) = PrivacyConsent(null, null, 1)
    override suspend fun acceptPrivacy(accessToken: String, version: Int) =
        PrivacyConsent(version, "2030-01-01T00:00:00.000Z", 1)
    override suspend fun exportMyData(accessToken: String) = "{}".toByteArray()
    override suspend fun deleteAccount(accessToken: String, password: String) {
        if (password != "correct password") throw HttpException(
            Response.error<Unit>(403, "{}".toResponseBody("application/json".toMediaType()))
        )
        deletedWithPassword = password
    }
}
