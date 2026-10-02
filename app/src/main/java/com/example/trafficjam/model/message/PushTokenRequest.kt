package com.example.trafficjam.model.message

data class PushTokenRequest(
    val token: String,
    val platform: String = "android"
)
