package com.example.trafficjam.ui.components

import kotlin.math.abs
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.window.Popup
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import com.example.trafficjam.R
import androidx.compose.ui.res.stringResource
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.trafficjam.service.voice.VoicePlayer
import com.example.trafficjam.service.voice.VoiceRecorder
import com.example.trafficjam.service.voice.VoiceRecording
import com.example.trafficjam.service.voice.formatVoiceDuration
import com.example.trafficjam.ui.theme.OverpassMono
import com.example.trafficjam.ui.theme.TrafficJamTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private val CANCEL_SWIPE_DISTANCE = 96.dp
private const val HINT_VISIBLE_MILLIS = 2_500L

/**
 * Hold to record, release to send, swipe sideways to throw it away. Asks for the microphone permission
 * on the first press and stops automatically after 60 seconds.
 */
@Composable
fun HoldToTalkButton(
    onRecorded: (VoiceRecording) -> Unit,
    large: Boolean,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    maxDurationMs: Int = VoiceRecorder.MAX_DURATION_MS,
    idleLabel: String = stringResource(R.string.voice_hold_to_talk),
    smallIcon: String = "🎤",
    @androidx.annotation.DrawableRes smallIconRes: Int? = null,
    /** Idle colour of the large button (orange by default, green for the radio in the driving view). */
    idleColor: androidx.compose.ui.graphics.Color? = null
) {
    val context = LocalContext.current
    val colors = TrafficJamTheme.colors
    val recorder = remember(context) { VoiceRecorder(context.applicationContext) }
    var recording by remember { mutableStateOf(false) }
    var elapsedMs by remember { mutableIntStateOf(0) }
    var hint by remember { mutableStateOf<String?>(null) }
    val latestOnRecorded by rememberUpdatedState(onRecorded)
    val resources = context.resources
    val haptics = LocalHapticFeedback.current
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hint = resources.getString(if (granted) R.string.voice_permission_granted else R.string.voice_permission_denied)
    }
    DisposableEffect(recorder) { onDispose { recorder.cancel() } }

    fun finish() {
        recording = false
        val result = recorder.stop()
        if (result != null) latestOnRecorded(result) else if (elapsedMs < VoiceRecorder.MIN_DURATION_MS) {
            hint = resources.getString(R.string.voice_too_short)
        }
    }

    LaunchedEffect(recording) {
        if (!recording) return@LaunchedEffect
        elapsedMs = 0
        while (recording) {
            delay(200)
            elapsedMs += 200
            if (elapsedMs >= maxDurationMs) finish()
        }
    }

    val pressModifier = Modifier.pointerInput(enabled) {
        if (!enabled) return@pointerInput
        val cancelDistance = CANCEL_SWIPE_DISTANCE.toPx()
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                return@awaitEachGesture
            }
            hint = null
            if (!recorder.start(maxDurationMs)) {
                hint = resources.getString(R.string.voice_record_failed)
                return@awaitEachGesture
            }
            recording = true
            // Felt without looking: the recording has started.
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            var cancelled = false
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                change.consume()
                // Sideways, not only left: the group radio button sits at the left screen edge.
                if (abs(down.position.x - change.position.x) > cancelDistance) {
                    cancelled = true
                    break
                }
            }
            if (cancelled && recording) {
                recording = false
                recorder.cancel()
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                hint = resources.getString(R.string.voice_cancelled)
            } else if (recording) finish()
        }
    }

    val color = if (recording) colors.danger else idleColor ?: colors.warning
    if (large) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(if (enabled) color else colors.panel2)
                    .then(pressModifier)
            ) {
                Text(
                    if (recording) stringResource(R.string.voice_recording, formatVoiceDuration(elapsedMs))
                    else idleLabel,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                if (recording) RecordingTimeBubble(elapsedMs)
            }
            hint?.let {
                Text(it, color = colors.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            }
        }
    } else {
        Box(contentAlignment = Alignment.Center, modifier = modifier) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (recording) colors.danger else colors.panel2)
                    .then(pressModifier)
            ) {
                if (smallIconRes != null) {
                    TjIcon(smallIconRes, if (recording) Color.White else colors.muted, size = 22.dp)
                } else Text(smallIcon, color = if (recording) Color.White else colors.text, fontSize = 20.sp)
                if (recording) RecordingTimeBubble(elapsedMs)
                // No room for text next to the small button: a short note above it.
                hint?.let { text ->
                    LaunchedEffect(text) {
                        delay(HINT_VISIBLE_MILLIS)
                        hint = null
                    }
                    val raiseBy = with(LocalDensity.current) { 64.dp.roundToPx() }
                    Popup(alignment = Alignment.TopCenter, offset = IntOffset(0, -raiseBy)) {
                        Surface(color = colors.text, contentColor = colors.panel, shape = RoundedCornerShape(12.dp), shadowElevation = 4.dp) {
                            Text(text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                        }
                    }
                }
            }
        }
    }
}

/** Recording time above the button: the finger on the button would hide it. */
@Composable
private fun RecordingTimeBubble(elapsedMs: Int) {
    val colors = TrafficJamTheme.colors
    val raiseBy = with(LocalDensity.current) { 110.dp.roundToPx() }
    Popup(alignment = Alignment.TopCenter, offset = IntOffset(0, -raiseBy)) {
        Surface(color = colors.danger, contentColor = Color.White, shape = RoundedCornerShape(16.dp), shadowElevation = 6.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                Text(
                    "● ${formatVoiceDuration(elapsedMs)}",
                    fontFamily = OverpassMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 28.sp
                )
                Text(stringResource(R.string.voice_swipe_to_cancel), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** Replaces the text field while driving: big orange push-to-talk button. */
@Composable
fun DrivingVoiceBar(onRecorded: (VoiceRecording) -> Unit, onPassenger: () -> Unit, sending: Boolean) {
    val colors = TrafficJamTheme.colors
    Surface(
        color = colors.warning.copy(alpha = 0.10f),
        border = BorderStroke(2.dp, colors.warning),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(12.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(14.dp)) {
            Text(
                stringResource(R.string.voice_driving_bar),
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            HoldToTalkButton(onRecorded = onRecorded, large = true, enabled = !sending)
            TextButton(onClick = onPassenger) { Text(stringResource(R.string.passenger_button), color = colors.warning) }
        }
    }
}

/** Play/pause with the duration, shown inside a message bubble. */
@Composable
fun VoiceMessageContent(
    messageId: String,
    durationMs: Int,
    isOwn: Boolean,
    loadAudio: suspend (String) -> ByteArray
) {
    val context = LocalContext.current
    val colors = TrafficJamTheme.colors
    val scope = rememberCoroutineScope()
    val playingId by VoicePlayer.playingId.collectAsState()
    val playing = playingId == messageId
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var positionMs by remember { mutableIntStateOf(0) }
    LaunchedEffect(playing) {
        positionMs = 0
        while (playing) {
            positionMs = VoicePlayer.positionMs()
            delay(200)
        }
    }
    val tint = if (isOwn) Color.White else colors.accent
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = if (isOwn) Color.White.copy(alpha = 0.2f) else colors.accent.copy(alpha = 0.12f),
            onClick = {
                if (playing) {
                    VoicePlayer.stop()
                    return@Surface
                }
                if (loading) return@Surface
                scope.launch {
                    loading = true
                    failed = false
                    try {
                        val file = File(context.cacheDir, "voice-$messageId.m4a")
                        if (!file.exists()) file.writeBytes(loadAudio(messageId))
                        VoicePlayer.play(messageId, file)
                    } catch (_: Exception) {
                        failed = true
                    } finally {
                        loading = false
                    }
                }
            },
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (loading) CircularProgressIndicator(strokeWidth = 2.dp, color = tint, modifier = Modifier.size(16.dp))
                else Text(if (playing) "❚❚" else "▶", color = tint, fontSize = 14.sp)
            }
        }
        val progress = if (playing && durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
        Box(
            Modifier
                .padding(horizontal = 10.dp)
                .width(110.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(tint.copy(alpha = 0.3f))
        ) {
            Box(
                Modifier
                    .width((110 * progress).dp)
                    .height(4.dp)
                    .background(tint)
            )
        }
        Text(
            if (failed) stringResource(R.string.voice_error) else formatVoiceDuration(if (playing) positionMs else durationMs),
            fontFamily = OverpassMono,
            fontSize = 13.sp,
            color = if (isOwn) Color.White else colors.text
        )
    }
}
