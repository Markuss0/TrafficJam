package com.example.trafficjam.service.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID

/**
 * Reads short confirmations and questions out loud in the phone's language, so a voice report
 * needs no look at the screen. Without a working text-to-speech engine `onDone` still runs.
 */
class SpokenFeedback(context: Context) {
    private var ready = false
    private val pending = HashMap<String, () -> Unit>()
    private val engine: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
    }

    init {
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = finish(utteranceId)
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = finish(utteranceId)
        })
    }

    fun speak(text: String, language: String? = null, onDone: () -> Unit = {}) {
        if (!ready) {
            onDone()
            return
        }
        val locale = language?.let(Locale::forLanguageTag) ?: Locale.getDefault()
        if (engine.isLanguageAvailable(locale) >= TextToSpeech.LANG_AVAILABLE) engine.language = locale
        val id = UUID.randomUUID().toString()
        synchronized(pending) { pending[id] = onDone }
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
    }

    fun shutdown() {
        engine.stop()
        engine.shutdown()
    }

    private fun finish(utteranceId: String?) {
        val callback = synchronized(pending) { pending.remove(utteranceId) } ?: return
        android.os.Handler(android.os.Looper.getMainLooper()).post(callback)
    }
}
