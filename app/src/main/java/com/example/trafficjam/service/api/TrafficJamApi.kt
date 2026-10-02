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
import retrofit2.http.HTTP
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.DELETE
import okhttp3.RequestBody
import okhttp3.ResponseBody

internal interface TrafficJamApi {
    @POST("auth/register")
    suspend fun register(@Body request: RegisterRequest): AuthResponse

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
}
