package com.example.trafficjam.model.auth

data class RegisterRequest(
    val email: String,
    val username: String,
    val password: String,
    /** "I am at least 16 years old" (required by the server for new accounts). */
    val ageConfirmed: Boolean = false,
    /** "car", "truck" or "motorcycle". */
    val vehicleType: String = "car"
)

data class PasswordResetRequest(val email: String)

data class PasswordResetConfirmRequest(val email: String, val code: String, val password: String)

data class LoginRequest(
    val email: String,
    val password: String
)

/** Null fields are not sent. An empty string clears nickname, car, plate district or status. */
data class UpdateProfileRequest(
    val username: String? = null,
    val nickname: String? = null,
    val spokenLanguages: List<String>? = null,
    val vehicleType: String? = null,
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
    val statusText: String? = null,
    /** Optional name shown to others instead of the username. */
    val nickname: String? = null,
    /** Set while muted after strikes (ISO time). */
    val mutedUntil: String? = null,
    /** Admins review reported drivers. */
    val isAdmin: Boolean = false,
    /** "Ich spreche": ISO 639-1 codes. */
    val spokenLanguages: List<String>? = null,
    /** "car", "truck" or "motorcycle"; null on old servers means car. */
    val vehicleType: String? = null
)

/** Nickname if set, otherwise the username. */
val UserProfile.displayName: String get() = nickname?.takeIf { it.isNotBlank() } ?: username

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
