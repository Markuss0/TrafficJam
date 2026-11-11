package com.example.trafficjam.ui.jam

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.trafficjam.R
import com.example.trafficjam.model.jam.JamSummary
import com.example.trafficjam.ui.theme.TrafficJamTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import retrofit2.HttpException

/**
 * "✨ Was ist los?": one tap, then a short AI summary of the group chat in large letters, readable
 * while driving. Nothing to type.
 */
@Composable
fun JamSummaryBar(groupId: String, load: suspend () -> JamSummary, modifier: Modifier = Modifier) {
    val colors = TrafficJamTheme.colors
    val scope = rememberCoroutineScope()
    val resources = LocalContext.current.resources
    var loading by remember(groupId) { mutableStateOf(false) }
    var text by remember(groupId) { mutableStateOf<String?>(null) }

    fun ask() {
        if (loading) return
        loading = true
        scope.launch {
            text = try {
                load().summary ?: resources.getString(R.string.jam_summary_empty)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                resources.getString(
                    when ((error as? HttpException)?.code()) {
                        503 -> R.string.jam_summary_unavailable
                        429 -> R.string.jam_summary_wait
                        else -> R.string.jam_summary_failed
                    }
                )
            } finally {
                loading = false
            }
        }
    }

    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.accent.copy(alpha = 0.12f),
            contentColor = colors.accent,
            onClick = ::ask,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(stringResource(R.string.jam_summary_button), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (loading) CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            }
        }
        text?.let { summary ->
            Surface(shape = RoundedCornerShape(16.dp), color = colors.panel, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text(summary, style = MaterialTheme.typography.titleLarge)
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        Text(stringResource(R.string.jam_summary_ai_hint), color = colors.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = { text = null }) { Text(stringResource(R.string.rating_close)) }
                    }
                }
            }
        }
    }
}
