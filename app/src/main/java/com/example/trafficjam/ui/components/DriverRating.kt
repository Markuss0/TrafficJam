package com.example.trafficjam.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.trafficjam.R
import com.example.trafficjam.model.rating.MAX_RATING_COMMENT
import com.example.trafficjam.model.rating.MIN_RATING_COMMENT
import com.example.trafficjam.model.rating.RATING_REASONS
import com.example.trafficjam.model.rating.RatingSummary
import com.example.trafficjam.service.auth.AuthRepository
import com.example.trafficjam.ui.theme.TrafficJamTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

val RATING_REASON_LABELS = mapOf(
    "unfriendly" to R.string.rating_reason_unfriendly,
    "spam" to R.string.rating_reason_spam,
    "false_reports" to R.string.rating_reason_false_reports,
    "harassment" to R.string.rating_reason_harassment,
    "other" to R.string.rating_reason_other
)

/** What the rating UI needs from the server; kept small so screens without a repository can pass lambdas. */
class RatingActions(
    val load: suspend (String) -> RatingSummary,
    val rate: suspend (userId: String, value: Int, reason: String?, comment: String) -> RatingSummary,
    val remove: suspend (String) -> RatingSummary
)

fun AuthRepository.ratingActions() = RatingActions(
    load = { getRating(it) },
    rate = { userId, value, reason, comment -> rateDriver(userId, value, reason, comment) },
    remove = { removeRating(it) }
)

/** Same as the server: trimmed, single spaces, 10 to 200 characters. */
fun isValidRatingComment(text: String): Boolean =
    text.trim().replace(Regex("\\s+"), " ").codePointCount() in MIN_RATING_COMMENT..MAX_RATING_COMMENT

private fun String.codePointCount(): Int = codePointCount(0, length)

fun formatMonth(iso: String): String = runCatching {
    DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault()).format(Instant.parse(iso).atZone(ZoneId.systemDefault()))
}.getOrDefault("")

/** "👍 23 · 👎 2 · 92 % positiv · dabei seit Okt 2026", with the badge below. */
@Composable
fun TrustLine(summary: RatingSummary, modifier: Modifier = Modifier) {
    val colors = TrafficJamTheme.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        val parts = buildList {
            add("👍 ${summary.up} · 👎 ${summary.down}")
            summary.percent?.let { add(stringResource(R.string.rating_positive, "$it %")) }
            add(stringResource(R.string.rating_since, formatMonth(summary.memberSince)))
        }
        Text(parts.joinToString(" · "), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        when {
            summary.badge == "trusted" -> Text(stringResource(R.string.rating_trusted), color = colors.online, style = MaterialTheme.typography.labelLarge)
            summary.badge == "warning" -> Text(stringResource(R.string.rating_warning), color = colors.danger, style = MaterialTheme.typography.labelLarge)
            summary.percent == null -> Text(stringResource(R.string.rating_few), color = colors.muted, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/**
 * Trust line plus 👍/👎 for a driver. Rating needs a chat, a game or a shared jam group; while
 * driving it is locked like typing (except as a passenger).
 */
@Composable
fun DriverRatingSection(userId: String, actions: RatingActions, canType: Boolean, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val resources = LocalContext.current.resources
    val colors = TrafficJamTheme.colors
    var summary by remember(userId) { mutableStateOf<RatingSummary?>(null) }
    var message by remember(userId) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(userId) { runCatching { actions.load(userId) }.onSuccess { summary = it } }

    fun run(done: Int?, block: suspend () -> RatingSummary) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                summary = block()
                message = done?.let(resources::getString)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                message = resources.getString(ratingErrorText(error))
            } finally {
                busy = false
            }
        }
    }

    val current = summary ?: return
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier.fillMaxWidth()) {
        TrustLine(current)
        when {
            !current.canRate -> Text(
                stringResource(R.string.rating_needs_contact),
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp)
            )
            !canType -> Text(
                stringResource(R.string.rating_driving_locked),
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp)
            )
            else -> RatingButtons(
                summary = current,
                onRate = { value, reason, comment -> run(R.string.rating_saved) { actions.rate(userId, value, reason, comment) } },
                onRemove = { run(R.string.rating_removed) { actions.remove(userId) } },
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        message?.let {
            Text(it, color = colors.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

private fun ratingErrorText(error: Exception): Int = when ((error as? HttpException)?.code()) {
    429 -> R.string.rating_limit
    422 -> R.string.rating_comment_blocked
    400 -> R.string.rating_comment_length
    403 -> R.string.rating_not_allowed
    else -> R.string.rating_failed
}

/** 👍 and 👎; both ask for a short comment, 👎 also for a reason. Tapping the chosen one again takes it back. */
@Composable
fun RatingButtons(summary: RatingSummary, onRate: (Int, String?, String) -> Unit, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    var dialogValue by remember { mutableStateOf<Int?>(null) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(1 to R.string.rating_up, -1 to R.string.rating_down).forEach { (value, label) ->
                val chosen = summary.myRating == value
                val onClick = { if (chosen) onRemove() else dialogValue = value }
                if (chosen) {
                    Button(onClick = onClick, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f)) { Text(stringResource(label)) }
                } else {
                    OutlinedButton(onClick = onClick, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f)) { Text(stringResource(label)) }
                }
            }
        }
        if (summary.myRating != null) {
            Text(
                stringResource(R.string.rating_tap_again),
                color = TrafficJamTheme.colors.muted,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
    dialogValue?.let { value ->
        RateDialog(
            value = value,
            onSend = { reason, comment ->
                dialogValue = null
                onRate(value, reason, comment)
            },
            onDismiss = { dialogValue = null }
        )
    }
}

@Composable
fun RateDialog(value: Int, onSend: (String?, String) -> Unit, onDismiss: () -> Unit) {
    var reason by remember { mutableStateOf<String?>(null) }
    var comment by remember { mutableStateOf("") }
    val ready = isValidRatingComment(comment) && (value == 1 || reason != null)
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = KeyboardDialogProperties,
        modifier = Modifier.keyboardAwareDialog(),
        title = { Text(stringResource(if (value == 1) R.string.rating_up_title else R.string.rating_reason_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (value == -1) {
                    RATING_REASONS.forEach { option ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().selectable(selected = reason == option, onClick = { reason = option })
                        ) {
                            RadioButton(selected = reason == option, onClick = { reason = option })
                            Text(stringResource(RATING_REASON_LABELS.getValue(option)))
                        }
                    }
                }
                OutlinedTextField(
                    value = comment,
                    onValueChange = { if (it.length <= MAX_RATING_COMMENT) comment = it },
                    label = { Text(stringResource(R.string.rating_comment_label)) },
                    supportingText = { Text("${comment.trim().length} / $MAX_RATING_COMMENT · " + stringResource(R.string.rating_comment_min, MIN_RATING_COMMENT)) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                Text(
                    stringResource(R.string.rating_comment_private),
                    color = TrafficJamTheme.colors.muted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSend(reason, comment.trim()) }, enabled = ready) {
                Text(stringResource(if (value == 1) R.string.rating_up else R.string.rating_down))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } }
    )
}

/** For the chat menu: the same section in a dialog. */
@Composable
fun RateDriverDialog(userId: String, name: String, actions: RatingActions, canType: Boolean, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rating_dialog_title, name)) },
        text = { DriverRatingSection(userId, actions, canType) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.rating_close)) } }
    )
}
