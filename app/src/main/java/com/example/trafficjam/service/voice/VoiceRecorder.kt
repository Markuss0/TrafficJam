package com.example.trafficjam.service.voice

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import java.io.File

data class VoiceRecording(val audio: ByteArray, val durationMs: Int)

/** Records AAC in an M4A container, mono, small bitrate. One recording at a time. */
class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L

    val isRecording: Boolean get() = recorder != null

    private var maxDurationMs = MAX_DURATION_MS

    fun start(maxDurationMs: Int = MAX_DURATION_MS): Boolean {
        if (recorder != null) return false
        val output = File(context.cacheDir, "voice-recording.m4a")
        @Suppress("DEPRECATION")
        val newRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
        return try {
            newRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            newRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            newRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            newRecorder.setAudioChannels(1)
            newRecorder.setAudioSamplingRate(22_050)
            newRecorder.setAudioEncodingBitRate(32_000)
            newRecorder.setMaxDuration(maxDurationMs)
            newRecorder.setOutputFile(output.absolutePath)
            newRecorder.prepare()
            newRecorder.start()
            recorder = newRecorder
            file = output
            startedAt = SystemClock.elapsedRealtime()
            this.maxDurationMs = maxDurationMs
            true
        } catch (_: Exception) {
            newRecorder.release()
            false
        }
    }

    /** Stops and returns the recording, or null when it was too short or failed. */
    fun stop(): VoiceRecording? {
        val active = recorder ?: return null
        val durationMs = (SystemClock.elapsedRealtime() - startedAt).toInt().coerceAtMost(maxDurationMs)
        recorder = null
        val stopped = runCatching { active.stop() }.isSuccess
        active.release()
        val output = file ?: return null
        file = null
        if (!stopped || durationMs < MIN_DURATION_MS) {
            output.delete()
            return null
        }
        return VoiceRecording(output.readBytes(), durationMs).also { output.delete() }
    }

    fun cancel() {
        recorder?.let { runCatching { it.stop() }; it.release() }
        recorder = null
        file?.delete()
        file = null
    }

    companion object {
        const val MAX_DURATION_MS = 60_000
        const val MIN_DURATION_MS = 700
    }
}
