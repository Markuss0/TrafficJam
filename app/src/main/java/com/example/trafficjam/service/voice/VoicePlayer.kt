package com.example.trafficjam.service.voice

import android.media.MediaPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/** Plays one voice message at a time; starting another one stops the current. */
object VoicePlayer {
    private var player: MediaPlayer? = null
    private val mutablePlayingId = MutableStateFlow<String?>(null)
    val playingId = mutablePlayingId.asStateFlow()

    fun play(messageId: String, file: File) {
        stop()
        val newPlayer = MediaPlayer()
        try {
            newPlayer.setDataSource(file.absolutePath)
            newPlayer.setOnCompletionListener { stop() }
            newPlayer.prepare()
            newPlayer.start()
            player = newPlayer
            mutablePlayingId.value = messageId
        } catch (_: Exception) {
            newPlayer.release()
        }
    }

    fun stop() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        mutablePlayingId.value = null
    }

    fun positionMs(): Int = runCatching { player?.currentPosition ?: 0 }.getOrDefault(0)
}

/** "0:07", "1:00" */
fun formatVoiceDuration(milliseconds: Int): String {
    val seconds = (milliseconds + 500) / 1_000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}
