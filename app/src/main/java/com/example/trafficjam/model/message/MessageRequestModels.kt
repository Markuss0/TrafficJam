package com.example.trafficjam.model.message

data class SendMessageRequest(val recipientUserId: String)

data class MessageRequestResponse(val request: MessageRequestDto)

data class MessageRequestDto(
    val id: String,
    val recipientUserId: String,
    val status: String,
    val createdAt: String
)
