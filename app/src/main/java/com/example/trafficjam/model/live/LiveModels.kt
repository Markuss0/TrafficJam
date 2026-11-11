package com.example.trafficjam.model.live

/** Either a jam group or a radio channel. */
data class LiveTokenRequest(val groupId: String? = null, val channel: String? = null)

/** Short-lived access to one LiveKit room; muted drivers get `canSpeak = false` (listen only). */
data class LiveAccess(
    val url: String,
    val token: String,
    val room: String,
    val canSpeak: Boolean,
    val expiresAt: String
)
