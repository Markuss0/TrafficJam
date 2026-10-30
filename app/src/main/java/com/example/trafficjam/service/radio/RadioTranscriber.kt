package com.example.trafficjam.service.radio

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Turns a recorded radio message into text **on the phone** (Android's on-device recognizer, no
 * cloud, the audio never leaves the device for this). Used only for moderation: the text goes to
 * the server's filter and is not stored when nothing is found.
 *
 * Works on Android 13+ with an on-device recognizer (e.g. Google "Android System Intelligence");
 * otherwise [transcribe] returns null and the radio message simply stays unchecked.
 */
object RadioTranscriber {
    private const val TIMEOUT_MS = 40_000L
    private const val TARGET_RATE = 16_000
    private var downloadRequested = false

    fun isAvailable(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    suspend fun transcribe(context: Context, audio: ByteArray, locale: Locale = Locale.getDefault()): String? {
        if (!isAvailable(context)) return null
        val pcm = withContext(Dispatchers.IO) { runCatching { decodeToPcm(context, audio) }.getOrNull() } ?: return null
        return withTimeoutOrNull(TIMEOUT_MS) { recognize(context, pcm, locale) }
    }

    private class Pcm(val bytes: ByteArray, val sampleRate: Int, val channels: Int)

    /** Decodes the AAC/M4A recording to 16-bit PCM. */
    private fun decodeToPcm(context: Context, audio: ByteArray): Pcm? {
        val file = File(context.cacheDir, "radio-transcribe.m4a")
        file.writeBytes(audio)
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, null, null, 0)
            codec.start()
            val output = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var inputDone = false
            var outputDone = false
            while (!outputDone) {
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val buffer = codec.getInputBuffer(inIndex)!!
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIndex = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    outIndex >= 0 -> {
                        val buffer = codec.getOutputBuffer(outIndex)!!
                        val chunk = ByteArray(info.size)
                        buffer.position(info.offset)
                        buffer.get(chunk, 0, info.size)
                        output.write(chunk)
                        codec.releaseOutputBuffer(outIndex, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        sampleRate = codec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                }
            }
            codec.stop()
            codec.release()
            return toMono16k(output.toByteArray(), sampleRate, channels)
        } finally {
            extractor.release()
            file.delete()
        }
    }

    /** The on-device recognizer expects 16 kHz mono 16-bit PCM. */
    private fun toMono16k(bytes: ByteArray, sampleRate: Int, channels: Int): Pcm {
        val input = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val frames = input.remaining() / channels
        val mono = ShortArray(frames) { frame ->
            var sum = 0
            for (channel in 0 until channels) sum += input.get(frame * channels + channel)
            (sum / channels).toShort()
        }
        val targetFrames = (frames.toLong() * TARGET_RATE / sampleRate).toInt()
        val out = java.nio.ByteBuffer.allocate(targetFrames * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        for (index in 0 until targetFrames) {
            val position = index.toDouble() * sampleRate / TARGET_RATE
            val left = position.toInt().coerceAtMost(frames - 1)
            val right = (left + 1).coerceAtMost(frames - 1)
            val fraction = position - left
            out.putShort((mono[left] * (1 - fraction) + mono[right] * fraction).toInt().toShort())
        }
        return Pcm(out.array(), TARGET_RATE, 1)
    }

    private suspend fun recognize(context: Context, pcm: Pcm, locale: Locale): String? = withContext(Dispatchers.Main) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@withContext null
        val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        val pipe = ParcelFileDescriptor.createPipe()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag())
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe[0])
            .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, pcm.sampleRate)
            .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, pcm.channels)
            // Audio from a pipe is reported in segments until the pipe is closed.
            .putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        try {
            suspendCancellableCoroutine { continuation ->
                val segments = mutableListOf<String>()
                var partial: String? = null
                fun finish() {
                    val text = segments.joinToString(" ").ifBlank { partial.orEmpty() }.trim()
                    android.util.Log.i("RadioTranscriber", "finished, empty=${text.isEmpty()}")
                    if (continuation.isActive) continuation.resume(text.ifEmpty { null })
                }
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onSegmentResults(segmentResults: Bundle) {
                        segmentResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                            ?.takeIf { it.isNotBlank() }?.let(segments::add)
                    }

                    override fun onEndOfSegmentedSession() = finish()

                    override fun onResults(results: Bundle?) {
                        results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                            ?.takeIf { it.isNotBlank() }?.let(segments::add)
                        // In a segmented session the end comes with onEndOfSegmentedSession.
                    }

                    override fun onError(error: Int) {
                        android.util.Log.w("RadioTranscriber", "recognition error $error (${pcm.sampleRate} Hz, ${pcm.channels} ch, ${pcm.bytes.size} bytes)")
                        // The offline model for this language may be missing: ask once to download it.
                        if ((error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                                error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED) && !downloadRequested
                        ) {
                            downloadRequested = true
                            runCatching { recognizer.triggerModelDownload(intent) }
                        }
                        if (continuation.isActive) continuation.resume(null)
                    }

                    override fun onReadyForSpeech(params: Bundle?) = Unit
                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() = Unit
                    override fun onPartialResults(partialResults: Bundle?) {
                        partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                            ?.takeIf { it.isNotBlank() }?.let { partial = it }
                    }
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
                recognizer.startListening(intent)
                // Feed the recording, then close the pipe so the recognizer knows the audio ended.
                kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                    runCatching {
                        // Fed at about speaking speed; much faster input ends the session after the first pause.
                        ParcelFileDescriptor.AutoCloseOutputStream(pipe[1]).use { stream ->
                            val chunk = pcm.sampleRate * pcm.channels * 2 / 10
                            var offset = 0
                            while (offset < pcm.bytes.size) {
                                val size = minOf(chunk, pcm.bytes.size - offset)
                                stream.write(pcm.bytes, offset, size)
                                offset += size
                                kotlinx.coroutines.delay(100)
                            }
                        }
                    }
                }
                continuation.invokeOnCancellation { recognizer.cancel() }
            }
        } finally {
            recognizer.destroy()
            runCatching { pipe[0].close() }
        }
    }
}
