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
import okhttp3.OkHttpClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

interface AuthRemoteDataSource {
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
    suspend fun registerPushToken(accessToken: String, token: String)
    suspend fun deletePushToken(accessToken: String, token: String)
    suspend fun logout(accessToken: String)
}

class AuthApiClient private constructor(
    private val api: TrafficJamApi
) : AuthRemoteDataSource {
    override suspend fun register(request: RegisterRequest): AuthResponse = api.register(request)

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

    override suspend fun registerPushToken(accessToken: String, token: String) {
        api.registerPushToken(authorizationHeader(accessToken), PushTokenRequest(token))
    }

    override suspend fun deletePushToken(accessToken: String, token: String) {
        api.deletePushToken(authorizationHeader(accessToken), PushTokenRequest(token))
    }

    override suspend fun logout(accessToken: String) {
        api.logout(authorizationHeader(accessToken))
    }

    companion object {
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

private fun String.withTrailingSlash(): String = if (endsWith('/')) this else "$this/"
