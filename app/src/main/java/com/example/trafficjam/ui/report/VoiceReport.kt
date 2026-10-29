package com.example.trafficjam.ui.report

import com.example.trafficjam.R
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.trafficjam.model.report.VoiceReportResponse
import com.example.trafficjam.service.voice.SpokenFeedback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** The driver answers at most this often: the first sentence plus two follow-up answers. */
private const val MAX_TURNS = 3

/**
 * Voice report without typing: one tap starts the phone's speech recognition (in the phone's
 * language), the server finds the report type, and the answer is read out loud. When the server
 * cannot tell what is meant, its question is read out and the phone listens again.
 * Returns the function that starts a new report.
 */
@Composable
fun rememberVoiceReporter(
    onSend: suspend (List<String>) -> VoiceReportResponse,
    onMessage: (String) -> Unit
): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val feedback = remember(context) { SpokenFeedback(context) }
    DisposableEffect(feedback) { onDispose { feedback.shutdown() } }
    var turns by remember { mutableStateOf<List<String>>(emptyList()) }
    var listen: (String) -> Unit = {}

    fun send(spoken: String) {
        val all = turns + spoken
        turns = all
        scope.launch {
            try {
                val response = onSend(all)
                val report = response.report
                if (response.status == "created" && report != null) {
                    turns = emptyList()
                    val label = context.getString(report.reportType.labelRes)
                    feedback.speak(context.getString(R.string.voice_reported_spoken, label))
                    onMessage(context.getString(R.string.voice_reported, report.reportType.emoji, label))
                } else if (all.size < MAX_TURNS) {
                    val question = response.question ?: context.getString(R.string.voice_question_default)
                    onMessage(question)
                    feedback.speak(question, response.language) { listen(question) }
                } else {
                    turns = emptyList()
                    feedback.speak(context.getString(R.string.voice_not_understood_spoken))
                    onMessage(context.getString(R.string.voice_not_understood))
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                turns = emptyList()
                feedback.speak(context.getString(R.string.voice_failed_spoken))
                onMessage(context.getString(reportErrorMessage(error)))
            }
        }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.trim()
        if (result.resultCode == Activity.RESULT_OK && !spoken.isNullOrEmpty()) send(spoken) else turns = emptyList()
    }

    listen = { prompt ->
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        try {
            launcher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            turns = emptyList()
            onMessage(context.getString(R.string.voice_unavailable))
        }
    }

    return {
        turns = emptyList()
        listen(context.getString(R.string.report_what))
    }
}
