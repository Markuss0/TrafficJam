package com.example.trafficjam.service.realtime

import io.socket.client.IO
import io.socket.client.Socket
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import org.json.JSONObject

data class IncomingMessageRequest(
    val id: String,
    val senderUserId: String,
    val senderUsername: String,
    val createdAt: String
)

class TrafficJamRealtimeClient(private val serverUrl: String) {
    private val mutableIncomingMessageRequests = MutableSharedFlow<IncomingMessageRequest>(
        extraBufferCapacity = 16
    )
    val incomingMessageRequests: SharedFlow<IncomingMessageRequest> = mutableIncomingMessageRequests

    private var socket: Socket? = null

    @Synchronized
    fun connect(accessToken: String) {
        if (socket?.connected() == true) return
        disconnect()

        val options = IO.Options.builder()
            .setAuth(mapOf("token" to accessToken))
            .setReconnection(true)
            .build()
        socket = IO.socket(serverUrl, options).also { newSocket ->
            newSocket.on("message-request:created") { arguments ->
                val payload = arguments.firstOrNull() as? JSONObject ?: return@on
                val id = payload.optString("id")
                val senderUserId = payload.optString("senderUserId")
                val senderUsername = payload.optString("senderUsername")
                val createdAt = payload.optString("createdAt")
                if (id.isNotBlank() && senderUserId.isNotBlank() && senderUsername.isNotBlank()) {
                    mutableIncomingMessageRequests.tryEmit(
                        IncomingMessageRequest(id, senderUserId, senderUsername, createdAt)
                    )
                }
            }
            newSocket.connect()
        }
    }

    @Synchronized
    fun disconnect() {
        socket?.off()
        socket?.disconnect()
        socket = null
    }
}
