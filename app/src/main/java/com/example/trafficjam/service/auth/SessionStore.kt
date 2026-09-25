package com.example.trafficjam.service.auth

import com.example.trafficjam.model.auth.StoredSession
import kotlinx.coroutines.flow.Flow

interface SessionStore {
    val session: Flow<StoredSession?>

    suspend fun getSession(): StoredSession?
    suspend fun saveSession(session: StoredSession)
    suspend fun clearSession()
}
