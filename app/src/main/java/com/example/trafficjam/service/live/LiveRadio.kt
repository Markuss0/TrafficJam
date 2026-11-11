package com.example.trafficjam.service.live

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.trafficjam.model.live.LiveAccess
import io.livekit.android.LiveKit
import io.livekit.android.room.Room
import io.livekit.android.room.participant.Participant
import io.livekit.android.room.track.RemoteTrackPublication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** One person in the live room. */
data class LivePeer(val id: String, val name: String, val speaking: Boolean, val mutedByMe: Boolean, val isSelf: Boolean)

/** What the live radio is doing; `key` says which group or channel ("group:<id>" / "channel:<name>"). */
data class LiveState(
    val key: String? = null,
    val label: String = "",
    val connecting: Boolean = false,
    val connected: Boolean = false,
    val canSpeak: Boolean = false,
    val micOn: Boolean = false,
    val peers: List<LivePeer> = emptyList(),
    val failed: Boolean = false
)

/**
 * Live radio like a phone call: after joining the microphone stays open (no holding), everybody in
 * the room hears everybody. Audio goes through the LiveKit server (WebRTC, Opus, echo cancellation
 * and noise suppression on the phone); nothing is recorded. A foreground service keeps it running
 * while driving and in the background.
 */
object LiveRadio {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(LiveState())
    val state: StateFlow<LiveState> = _state.asStateFlow()

    private var room: Room? = null
    private var pollJob: Job? = null
    /** Peers muted on this phone only (by identity). */
    private val mutedPeers = mutableSetOf<String>()

    fun join(context: Context, key: String, label: String, access: LiveAccess) {
        leave(context)
        val appContext = context.applicationContext
        _state.value = LiveState(key = key, label = label, connecting = true, canSpeak = access.canSpeak)
        ContextCompat.startForegroundService(appContext, Intent(appContext, LiveRadioService::class.java).putExtra(LiveRadioService.EXTRA_LABEL, label))
        val newRoom = LiveKit.create(appContext)
        room = newRoom
        scope.launch {
            try {
                newRoom.connect(access.url, access.token)
                if (access.canSpeak) newRoom.localParticipant.setMicrophoneEnabled(true)
                _state.value = _state.value.copy(connecting = false, connected = true, micOn = access.canSpeak)
                startPolling(newRoom)
            } catch (error: Exception) {
                if (room === newRoom) {
                    stop(appContext)
                    _state.value = LiveState(key = key, label = label, failed = true)
                }
            }
        }
    }

    fun toggleMic() {
        val current = room ?: return
        val state = _state.value
        if (!state.connected || !state.canSpeak) return
        val enable = !state.micOn
        scope.launch {
            runCatching { current.localParticipant.setMicrophoneEnabled(enable) }
                .onSuccess { _state.value = _state.value.copy(micOn = enable) }
        }
    }

    /** Only on this phone: the other person is not told. */
    fun setPeerMuted(id: String, muted: Boolean) {
        if (muted) mutedPeers += id else mutedPeers -= id
        room?.let(::applyPeerMutes)
        refresh()
    }

    fun leave(context: Context) {
        if (room == null && _state.value.key == null) return
        stop(context.applicationContext)
        _state.value = LiveState()
    }

    private fun stop(appContext: Context) {
        pollJob?.cancel()
        pollJob = null
        room?.let {
            runCatching { it.disconnect() }
            runCatching { it.release() }
        }
        room = null
        mutedPeers.clear()
        appContext.stopService(Intent(appContext, LiveRadioService::class.java))
    }

    private fun startPolling(current: Room) {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive && room === current) {
                if (current.state == Room.State.DISCONNECTED) {
                    _state.value = _state.value.copy(connected = false, failed = true)
                    break
                }
                applyPeerMutes(current)
                refresh()
                delay(300)
            }
        }
    }

    private fun applyPeerMutes(current: Room) {
        current.remoteParticipants.values.forEach { participant ->
            val muted = participant.identityValue() in mutedPeers
            participant.audioTrackPublications.forEach { (publication, _) ->
                (publication as? RemoteTrackPublication)?.setSubscribed(!muted)
            }
        }
    }

    private fun refresh() {
        val current = room ?: return
        val self = current.localParticipant
        val peers = buildList {
            add(LivePeer(self.identityValue(), self.name.orEmpty(), self.isSpeaking, false, true))
            current.remoteParticipants.values.forEach { participant ->
                val id = participant.identityValue()
                add(LivePeer(id, participant.name ?: id, participant.isSpeaking, id in mutedPeers, false))
            }
        }
        _state.value = _state.value.copy(peers = peers)
    }

    private fun Participant.identityValue(): String = identity?.value.orEmpty()
}
