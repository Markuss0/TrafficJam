package com.example.trafficjam.service.api

import com.example.trafficjam.model.auth.AuthResponse
import com.example.trafficjam.model.auth.LoginRequest
import com.example.trafficjam.model.auth.ProfileResponse
import com.example.trafficjam.model.auth.RegisterRequest
import com.example.trafficjam.model.auth.UpdateProfileRequest
import com.example.trafficjam.model.location.DriverLocationRequest
import com.example.trafficjam.model.location.NearbyDriversResponse
import com.example.trafficjam.model.message.MessageRequestResponse
import com.example.trafficjam.model.message.SendMessageRequest
import com.example.trafficjam.model.message.PushTokenRequest
import com.example.trafficjam.model.chat.BlockUserRequest
import com.example.trafficjam.model.chat.BlockedUsersResponse
import com.example.trafficjam.model.chat.GameInviteRequest
import com.example.trafficjam.model.chat.GameMoveRequest
import com.example.trafficjam.model.chat.GameResponse
import com.example.trafficjam.model.chat.ChatMessageResponse
import com.example.trafficjam.model.chat.ConversationsResponse
import com.example.trafficjam.model.chat.MessagePage
import com.example.trafficjam.model.chat.MessageRequestAnswer
import com.example.trafficjam.model.chat.MessageRequestLists
import com.example.trafficjam.model.chat.ReportUserRequest
import com.example.trafficjam.model.chat.SendChatMessageRequest
import retrofit2.http.HTTP
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.DELETE
import com.example.trafficjam.model.jam.JamGroupResponse
import com.example.trafficjam.model.jam.JamGroupsResponse
import com.example.trafficjam.model.jam.JamMessagePage
import com.example.trafficjam.model.jam.JamMessageResponse
import com.example.trafficjam.model.report.CreateTrafficReportRequest
import com.example.trafficjam.model.report.TrafficReportAbuseRequest
import com.example.trafficjam.model.report.TrafficReportResponse
import com.example.trafficjam.model.report.TrafficReportVoteRequest
import com.example.trafficjam.model.report.TrafficReportsResponse
import com.example.trafficjam.model.privacy.DeleteAccountRequest
import com.example.trafficjam.model.privacy.PrivacyConsentRequest
import com.example.trafficjam.model.privacy.PrivacyConsentResponse
import okhttp3.RequestBody
import okhttp3.ResponseBody

internal interface TrafficJamApi {
    @POST("auth/register")
    suspend fun register(@Body request: RegisterRequest): AuthResponse

    @POST("auth/password-reset")
    suspend fun requestPasswordReset(@Body request: com.example.trafficjam.model.auth.PasswordResetRequest): retrofit2.Response<okhttp3.ResponseBody>

    @POST("auth/password-reset/confirm")
    suspend fun confirmPasswordReset(@Body request: com.example.trafficjam.model.auth.PasswordResetConfirmRequest): retrofit2.Response<okhttp3.ResponseBody>

    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): AuthResponse

    @GET("me")
    suspend fun getProfile(@Header("Authorization") authorization: String): ProfileResponse

    @PATCH("me")
    suspend fun updateProfile(
        @Header("Authorization") authorization: String,
        @Body request: UpdateProfileRequest
    ): ProfileResponse

    @GET("me/profile-image")
    suspend fun getProfileImage(@Header("Authorization") authorization: String): ResponseBody

    @PUT("me/profile-image")
    suspend fun updateProfileImage(
        @Header("Authorization") authorization: String,
        @Header("Content-Type") contentType: String,
        @Body image: RequestBody
    )

    @DELETE("me/profile-image")
    suspend fun deleteProfileImage(@Header("Authorization") authorization: String)

    @PUT("me/location")
    suspend fun updateLocation(
        @Header("Authorization") authorization: String,
        @Body request: DriverLocationRequest
    )

    @DELETE("me/location")
    suspend fun deleteLocation(@Header("Authorization") authorization: String)

    @GET("nearby-drivers")
    suspend fun getNearbyDrivers(@Header("Authorization") authorization: String): NearbyDriversResponse

    @POST("message-requests")
    suspend fun sendMessageRequest(
        @Header("Authorization") authorization: String,
        @Body request: SendMessageRequest
    ): MessageRequestResponse

    @GET("message-requests")
    suspend fun getMessageRequests(@Header("Authorization") authorization: String): MessageRequestLists

    @POST("message-requests/{id}/{action}")
    suspend fun answerMessageRequest(
        @Header("Authorization") authorization: String,
        @Path("id") requestId: String,
        @Path("action") action: String
    ): MessageRequestAnswer

    @GET("conversations")
    suspend fun getConversations(@Header("Authorization") authorization: String): ConversationsResponse

    @GET("conversations/{id}/messages")
    suspend fun getMessages(
        @Header("Authorization") authorization: String,
        @Path("id") conversationId: String,
        @Query("before") before: String?,
        @Query("limit") limit: Int
    ): MessagePage

    @POST("conversations/{id}/messages")
    suspend fun sendChatMessage(
        @Header("Authorization") authorization: String,
        @Path("id") conversationId: String,
        @Body request: SendChatMessageRequest
    ): ChatMessageResponse

    @POST("conversations/{id}/read")
    suspend fun markConversationRead(
        @Header("Authorization") authorization: String,
        @Path("id") conversationId: String
    )

    @POST("blocks")
    suspend fun blockUser(
        @Header("Authorization") authorization: String,
        @Body request: BlockUserRequest
    )

    @GET("blocks")
    suspend fun getBlockedUsers(@Header("Authorization") authorization: String): BlockedUsersResponse

    @DELETE("blocks/{userId}")
    suspend fun unblockUser(
        @Header("Authorization") authorization: String,
        @Path("userId") userId: String
    )

    @GET("conversations/{id}/game")
    suspend fun getCurrentGame(
        @Header("Authorization") authorization: String,
        @Path("id") conversationId: String
    ): GameResponse

    @POST("conversations/{id}/games")
    suspend fun inviteToGame(
        @Header("Authorization") authorization: String,
        @Path("id") conversationId: String,
        @Body request: GameInviteRequest
    ): GameResponse

    @POST("games/{id}/{action}")
    suspend fun gameAction(
        @Header("Authorization") authorization: String,
        @Path("id") gameId: String,
        @Path("action") action: String
    ): GameResponse

    @POST("games/{id}/moves")
    suspend fun makeGameMove(
        @Header("Authorization") authorization: String,
        @Path("id") gameId: String,
        @Body request: GameMoveRequest
    ): GameResponse

    @GET("jam-groups")
    suspend fun getJamGroups(@Header("Authorization") authorization: String): JamGroupsResponse

    @POST("jam-groups/{id}/join")
    suspend fun joinJamGroup(
        @Header("Authorization") authorization: String,
        @Path("id") groupId: String
    ): JamGroupResponse

    @POST("jam-groups/{id}/read")
    suspend fun markJamGroupRead(
        @Header("Authorization") authorization: String,
        @Path("id") groupId: String
    )

    @POST("jam-groups/{id}/clearing")
    suspend fun reportJamClearing(
        @Header("Authorization") authorization: String,
        @Path("id") groupId: String
    ): JamGroupResponse

    @POST("jam-groups/{id}/decline")
    suspend fun declineJamInvite(
        @Header("Authorization") authorization: String,
        @Path("id") groupId: String
    )

    @POST("jam-groups/{id}/leave")
    suspend fun leaveJamGroup(
        @Header("Authorization") authorization: String,
        @Path("id") groupId: String
    )

    /** `user` is a driver's id or "me". */
    @GET("traffic-reports/stats/{user}")
    suspend fun getDriverStats(
        @Header("Authorization") authorization: String,
        @Path("user") user: String
    ): com.example.trafficjam.model.report.DriverStats

    /** `user` is a driver's id or "me". */
    @GET("ratings/{user}")
    suspend fun getRating(
        @Header("Authorization") authorization: String,
        @Path("user") user: String
    ): com.example.trafficjam.model.rating.RatingResponse

    @PUT("ratings/{user}")
    suspend fun rateDriver(
        @Header("Authorization") authorization: String,
        @Path("user") userId: String,
        @Body request: com.example.trafficjam.model.rating.RateRequest
    ): com.example.trafficjam.model.rating.RatingResponse

    @DELETE("ratings/{user}")
    suspend fun removeRating(
        @Header("Authorization") authorization: String,
        @Path("user") userId: String
    ): com.example.trafficjam.model.rating.RatingResponse

    @GET("me/ratings/received")
    suspend fun getReceivedDowns(@Header("Authorization") authorization: String): com.example.trafficjam.model.rating.ReceivedDownsResponse

    @POST("me/ratings/{id}/dispute")
    suspend fun disputeRating(
        @Header("Authorization") authorization: String,
        @Path("id") ratingId: String
    ): ResponseBody

    @GET("admin/ratings")
    suspend fun getRatingsForReview(@Header("Authorization") authorization: String): com.example.trafficjam.model.rating.RatingsForReviewResponse

    /** `action` is "keep" or "delete". */
    @POST("admin/ratings/{id}/{action}")
    suspend fun resolveRatingReview(
        @Header("Authorization") authorization: String,
        @Path("id") ratingId: String,
        @Path("action") action: String
    ): ResponseBody

    @GET("me/routes")
    suspend fun getRoutes(@Header("Authorization") authorization: String): com.example.trafficjam.model.route.RoutesResponse

    @POST("me/routes")
    suspend fun createRoute(
        @Header("Authorization") authorization: String,
        @Body request: com.example.trafficjam.model.route.RouteInput
    ): com.example.trafficjam.model.route.RoutesResponse

    @retrofit2.http.DELETE("me/routes/{id}")
    suspend fun deleteRoute(@Header("Authorization") authorization: String, @Path("id") routeId: String)

    @POST("live/token")
    suspend fun getLiveAccess(
        @Header("Authorization") authorization: String,
        @Body request: com.example.trafficjam.model.live.LiveTokenRequest
    ): com.example.trafficjam.model.live.LiveAccess

    /** `lang`: two-letter code of the app language. */
    @GET("jam-groups/{id}/summary")
    suspend fun getJamSummary(
        @Header("Authorization") authorization: String,
        @Path("id") groupId: String,
        @Query("lang") lang: String
    ): com.example.trafficjam.model.jam.JamSummary

    @GET("jam-groups/{id}/bets")
    suspend fun getJamBets(
        @Header("Authorization") authorization: String,
        @Path("id") groupId: String
    ): com.example.trafficjam.model.jam.JamBets

    @POST("jam-groups/{id}/bets")
    suspend fun placeJamBet(
        @Header("Authorization") authorization: String,
        @Path("id") groupId: String,
        @Body request: com.example.trafficjam.model.jam.PlaceJamBetRequest
    ): com.example.trafficjam.model.jam.JamBets

    @GET("jam-groups/{id}/slf")
    suspend fun getSlfRound(
        @Header("Authorization") authorization: String,
        @Path("id") groupId: String
    ): com.example.trafficjam.model.jam.SlfRoundResponse

    @POST("jam-groups/{id}/slf")
    suspend fun startSlfRound(
        @Header("Authorization") authorization: String,
        @Path("id") groupId: String
    ): com.example.trafficjam.model.jam.SlfRoundResponse

    @POST("jam-groups/{id}/slf/answers")
    suspend fun answerSlfRound(
        @Header("Authorization") authorization: String,
        @Path("id") groupId: String,
        @Body request: com.example.trafficjam.model.jam.SlfAnswersRequest
    ): com.example.trafficjam.model.jam.SlfRoundResponse

    @GET("jam-groups/{id}/messages")
    suspend fun getJamMessages(
        @Header("Authorization") authorization: String,
        @Path("id") groupId: String,
        @Query("before") before: String?,
        @Query("limit") limit: Int
    ): JamMessagePage

    @POST("jam-groups/{id}/messages")
    suspend fun sendJamMessage(
        @Header("Authorization") authorization: String,
        @Path("id") groupId: String,
        @Body request: SendChatMessageRequest
    ): JamMessageResponse

    @GET("admin/reports")
    suspend fun getReportedCases(@Header("Authorization") authorization: String): com.example.trafficjam.model.moderation.ReportedCasesResponse

    @POST("admin/users/{id}/resolve")
    suspend fun resolveCase(
        @Header("Authorization") authorization: String,
        @Path("id") userId: String,
        @Body request: com.example.trafficjam.model.moderation.ResolveCaseRequest
    ): ResponseBody

    @GET("admin/test-data")
    suspend fun previewTestData(@Header("Authorization") authorization: String): com.example.trafficjam.model.moderation.TestDataResponse

    @DELETE("admin/test-data")
    suspend fun removeTestData(@Header("Authorization") authorization: String): com.example.trafficjam.model.moderation.TestDataResponse

    @POST("admin/users/{id}/unban")
    suspend fun unbanUser(@Header("Authorization") authorization: String, @Path("id") userId: String): ResponseBody

    @GET("radio/channel")
    suspend fun getRadioStatus(@Header("Authorization") authorization: String): com.example.trafficjam.model.radio.RadioStatus

    @PUT("radio/channel")
    suspend fun setRadioChannel(
        @Header("Authorization") authorization: String,
        @Body request: com.example.trafficjam.model.radio.RadioChannelRequest
    ): com.example.trafficjam.model.radio.RadioStatus

    @POST("radio/transcripts")
    suspend fun sendRadioTranscript(
        @Header("Authorization") authorization: String,
        @Body request: com.example.trafficjam.model.radio.RadioTranscriptRequest
    ): ResponseBody

    @GET("radio/channels")
    suspend fun getActiveRadioChannels(
        @Header("Authorization") authorization: String
    ): com.example.trafficjam.model.radio.ActiveRadioChannelsResponse

    /** Either `channel` or `groupId` (the jam group's own channel). */
    @POST("radio/transmissions")
    suspend fun sendRadio(
        @Header("Authorization") authorization: String,
        @retrofit2.http.Query("channel") channel: String?,
        @retrofit2.http.Query("groupId") groupId: String?,
        @Header("x-duration-ms") durationMs: Int,
        @Body audio: RequestBody
    ): com.example.trafficjam.model.radio.RadioSendResult

    /** `target` is "conversations" or "jam-groups". */
    @POST("{target}/{id}/voice")
    suspend fun sendVoice(
        @Header("Authorization") authorization: String,
        @Path("target") target: String,
        @Path("id") id: String,
        @Header("x-duration-ms") durationMs: Int,
        @Body audio: RequestBody
    ): ResponseBody

    @GET("voice/{id}")
    suspend fun getVoice(
        @Header("Authorization") authorization: String,
        @Path("id") messageId: String
    ): ResponseBody

    @POST("reports")
    suspend fun reportUser(
        @Header("Authorization") authorization: String,
        @Body request: ReportUserRequest
    ): ResponseBody

    @GET("me/road")
    suspend fun getOwnRoad(@Header("Authorization") authorization: String): com.example.trafficjam.model.poi.RoadResponse

    @GET("games/{id}/ships")
    suspend fun getGameShips(
        @Header("Authorization") authorization: String,
        @Path("id") gameId: String
    ): com.example.trafficjam.model.chat.GameShipsResponse

    @POST("games/{id}/words")
    suspend fun playGameWord(
        @Header("Authorization") authorization: String,
        @Path("id") gameId: String,
        @Body request: com.example.trafficjam.model.chat.GameWordRequest
    ): com.example.trafficjam.model.chat.GameResponse

    @POST("games/{id}/timeout")
    suspend fun claimGameTimeout(
        @Header("Authorization") authorization: String,
        @Path("id") gameId: String
    ): com.example.trafficjam.model.chat.GameResponse

    @GET("games/{id}/word")
    suspend fun getGameWord(
        @Header("Authorization") authorization: String,
        @Path("id") gameId: String
    ): com.example.trafficjam.model.chat.GameWordResponse

    @GET("pois")
    suspend fun getPois(@Header("Authorization") authorization: String): com.example.trafficjam.model.poi.PoisResponse

    @GET("traffic-reports")
    suspend fun getTrafficReports(@Header("Authorization") authorization: String): TrafficReportsResponse

    @POST("traffic-reports")
    suspend fun createTrafficReport(
        @Header("Authorization") authorization: String,
        @Body request: CreateTrafficReportRequest
    ): TrafficReportResponse

    @POST("traffic-reports/voice")
    suspend fun createVoiceReport(
        @Header("Authorization") authorization: String,
        @Body request: com.example.trafficjam.model.report.VoiceReportRequest
    ): com.example.trafficjam.model.report.VoiceReportResponse

    @PUT("traffic-reports/{id}/photo")
    suspend fun uploadTrafficReportPhoto(
        @Header("Authorization") authorization: String,
        @Path("id") reportId: String,
        @Body photo: RequestBody
    ): TrafficReportResponse

    @GET("traffic-reports/{id}/photo")
    suspend fun getTrafficReportPhoto(
        @Header("Authorization") authorization: String,
        @Path("id") reportId: String
    ): ResponseBody

    @POST("traffic-reports/{id}/votes")
    suspend fun voteTrafficReport(
        @Header("Authorization") authorization: String,
        @Path("id") reportId: String,
        @Body request: TrafficReportVoteRequest
    ): TrafficReportResponse

    @DELETE("traffic-reports/{id}")
    suspend fun deleteTrafficReport(
        @Header("Authorization") authorization: String,
        @Path("id") reportId: String
    )

    @POST("traffic-reports/{id}/report")
    suspend fun reportTrafficReport(
        @Header("Authorization") authorization: String,
        @Path("id") reportId: String,
        @Body request: TrafficReportAbuseRequest
    ): ResponseBody

    @PUT("me/push-token")
    suspend fun registerPushToken(
        @Header("Authorization") authorization: String,
        @Body request: PushTokenRequest
    )

    @HTTP(method = "DELETE", path = "me/push-token", hasBody = true)
    suspend fun deletePushToken(
        @Header("Authorization") authorization: String,
        @Body request: PushTokenRequest
    )

    @POST("auth/logout")
    suspend fun logout(@Header("Authorization") authorization: String)

    @GET("me/privacy")
    suspend fun getPrivacyConsent(@Header("Authorization") authorization: String): PrivacyConsentResponse

    @PUT("me/privacy")
    suspend fun acceptPrivacy(
        @Header("Authorization") authorization: String,
        @Body request: PrivacyConsentRequest
    ): PrivacyConsentResponse

    @GET("me/data-export")
    suspend fun exportMyData(@Header("Authorization") authorization: String): ResponseBody

    @POST("me/delete-account")
    suspend fun deleteAccount(
        @Header("Authorization") authorization: String,
        @Body request: DeleteAccountRequest
    )
}
