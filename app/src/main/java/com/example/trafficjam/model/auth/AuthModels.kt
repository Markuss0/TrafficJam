package com.example.trafficjam.model.auth

data class RegisterRequest(
    val email: String,
    val username: String,
    val password: String
)

data class LoginRequest(
    val email: String,
    val password: String
)

/** Null fields are not sent. An empty string clears car, plate district or status. */
data class UpdateProfileRequest(
    val username: String? = null,
    val visibilityEnabled: Boolean? = null,
    val nearbyRadiusMeters: Int? = null,
    val chatRequestsEnabled: Boolean? = null,
    val car: String? = null,
    val plateDistrict: String? = null,
    val statusText: String? = null
)

data class UserProfile(
    val id: String,
    val email: String,
    val username: String,
    val visibilityEnabled: Boolean,
    val nearbyRadiusMeters: Int = 500,
    val chatRequestsEnabled: Boolean = true,
    val car: String? = null,
    val plateDistrict: String? = null,
    val statusText: String? = null
)

data class AuthResponse(
    val user: UserProfile,
    val accessToken: String,
    val expiresAt: String
)

data class ProfileResponse(
    val user: UserProfile
)

data class StoredSession(
    val accessToken: String,
    val expiresAt: String
)
