package com.example.trafficjam.service.radio

import android.content.Context
import android.media.MediaPlayer
import com.example.trafficjam.model.radio.RadioTransmission
import com.example.trafficjam.service.voice.VoicePlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Plays incoming radio messages one after another, like a CB radio. Audio is written to a
 * temporary file only for playing and deleted right after. Muted drivers and muted group
 * channels are stored on the phone only.
 */
object RadioPlayer {
    private const val PREFERENCES = "radio"
    private const val MAX_QUEUE = 10

    private val queue = ArrayDeque<RadioTransmission>()
    private var player: MediaPlayer? = null
    private var file: File? = null
    private var cacheDir: File? = null
    private var preferences: android.content.SharedPreferences? = null

    private val mutableNowPlaying = MutableStateFlow<RadioTransmission?>(null)
    val nowPlaying: StateFlow<RadioTransmission?> = mutableNowPlaying.asStateFlow()
    private val mutableMutedUsers = MutableStateFlow<Set<String>>(emptySet())
    val mutedUsers: StateFlow<Set<String>> = mutableMutedUsers.asStateFlow()
    private val mutableMutedGroups = MutableStateFlow<Set<String>>(emptySet())
    val mutedGroups: StateFlow<Set<String>> = mutableMutedGroups.asStateFlow()

    fun init(context: Context) {
        if (preferences != null) return
        cacheDir = context.cacheDir
        preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).also {
            mutableMutedUsers.value = it.getStringSet("mutedUsers", emptySet()).orEmpty()
            mutableMutedGroups.value = it.getStringSet("mutedGroups", emptySet()).orEmpty()
        }
    }

    @Synchronized
    fun enqueue(transmission: RadioTransmission) {
        if (transmission.senderUserId in mutableMutedUsers.value) return
        if (transmission.groupId != null && transmission.groupId in mutableMutedGroups.value) return
        if (queue.size >= MAX_QUEUE) return
        queue.addLast(transmission)
        if (player == null) playNext()
    }

    fun setUserMuted(userId: String, muted: Boolean) {
        mutableMutedUsers.value = if (muted) mutableMutedUsers.value + userId else mutableMutedUsers.value - userId
        preferences?.edit()?.putStringSet("mutedUsers", mutableMutedUsers.value)?.apply()
        if (muted) skipFrom { it.senderUserId == userId }
    }

    fun setGroupMuted(groupId: String, muted: Boolean) {
        mutableMutedGroups.value = if (muted) mutableMutedGroups.value + groupId else mutableMutedGroups.value - groupId
        preferences?.edit()?.putStringSet("mutedGroups", mutableMutedGroups.value)?.apply()
        if (muted) skipFrom { it.groupId == groupId }
    }

    /** Stops and forgets everything waiting, e.g. when the radio is switched off. */
    @Synchronized
    fun clearChannelMessages() {
        queue.removeAll { it.groupId == null }
        if (mutableNowPlaying.value?.groupId == null) stopCurrent()
    }

    @Synchronized
    private fun skipFrom(predicate: (RadioTransmission) -> Boolean) {
        queue.removeAll(predicate)
        if (mutableNowPlaying.value?.let(predicate) == true) stopCurrent()
    }

    @Synchronized
    private fun stopCurrent() {
        releasePlayer()
        playNext()
    }

    @Synchronized
    private fun playNext() {
        releasePlayer()
        val next = queue.removeFirstOrNull() ?: return
        val directory = cacheDir ?: return
        // A radio message interrupts a chat voice message, like a real radio would.
        VoicePlayer.stop()
        val output = File(directory, "radio-${next.id}.m4a")
        val newPlayer = MediaPlayer()
        try {
            output.writeBytes(next.audio)
            newPlayer.setDataSource(output.absolutePath)
            newPlayer.setOnCompletionListener { synchronized(this) { playNext() } }
            newPlayer.setOnErrorListener { _, _, _ -> synchronized(this) { playNext() }; true }
            newPlayer.prepare()
            newPlayer.start()
            player = newPlayer
            file = output
            mutableNowPlaying.value = next
        } catch (_: Exception) {
            newPlayer.release()
            output.delete()
            playNext()
        }
    }

    private fun releasePlayer() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        file?.delete()
        file = null
        mutableNowPlaying.value = null
    }
}
