package com.example.trafficjam.service.radio

import android.content.Context
import com.example.trafficjam.service.auth.AuthRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Checks an own radio message after it was sent: transcribed on the phone, only the text goes to
 * the server's filter. A hit counts as a strike there (the notice arrives via Socket.IO).
 */
object RadioModeration {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun checkAfterSending(context: Context, authRepository: AuthRepository, audio: ByteArray) {
        val appContext = context.applicationContext
        scope.launch {
            val text = runCatching { RadioTranscriber.transcribe(appContext, audio) }.getOrNull()
            if (!text.isNullOrBlank()) runCatching { authRepository.sendRadioTranscript(text) }
        }
    }
}
