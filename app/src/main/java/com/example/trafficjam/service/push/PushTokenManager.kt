package com.example.trafficjam.service.push

import com.example.trafficjam.service.auth.AuthRepository
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object PushTokenManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var repository: AuthRepository? = null
    @Volatile private var enabled = false
    @Volatile private var currentToken: String? = null

    fun initialize(authRepository: AuthRepository, firebaseEnabled: Boolean) {
        repository = authRepository
        enabled = firebaseEnabled
    }

    fun registerCurrentDevice() {
        if (!enabled) return
        FirebaseMessaging.getInstance().getToken().addOnSuccessListener(::registerToken)
    }

    fun registerToken(token: String) {
        if (!enabled || token.isBlank()) return
        currentToken = token
        scope.launch { runCatching { repository?.registerPushToken(token) } }
    }

    suspend fun unregisterCurrentDevice() {
        val token = currentToken ?: return
        runCatching { repository?.deletePushToken(token) }
        currentToken = null
    }
}
