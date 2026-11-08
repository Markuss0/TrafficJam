package com.example.trafficjam.ui.moderation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.trafficjam.model.rating.RatingForReview
import com.example.trafficjam.model.rating.RatingSummary
import com.example.trafficjam.model.rating.ReceivedDownRating
import com.example.trafficjam.service.auth.AuthRepository
import com.example.trafficjam.ui.components.RATING_REASON_LABELS
import com.example.trafficjam.ui.components.TrustLine
import com.example.trafficjam.ui.theme.TrafficJamTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val FLAG_LABELS = mapOf(
    "revenge" to R.string.rating_flag_revenge,
    "serial" to R.string.rating_flag_serial,
    "little_contact" to R.string.rating_flag_little_contact,
    "new_accounts" to R.string.rating_flag_new_accounts,
    "pointless_comment" to R.string.rating_flag_pointless
)

private fun formatDateTime(iso: String): String = runCatching {
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).format(Instant.parse(iso).atZone(ZoneId.systemDefault()))
}.getOrDefault(iso)

/** Profile: own thumbs and the thumbs down received (without who gave them), each can be disputed. */
@Composable
fun OwnRatingSection(authRepository: AuthRepository) {
    val colors = TrafficJamTheme.colors
    val scope = rememberCoroutineScope()
    val resources = LocalContext.current.resources
    var summary by remember { mutableStateOf<RatingSummary?>(null) }
    var downs by remember { mutableStateOf<List<ReceivedDownRating>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(reloadKey) {
        runCatching { authRepository.getRating() }.onSuccess { summary = it }
        runCatching { authRepository.getReceivedDowns() }.onSuccess { downs = it }
    }
    Text(stringResource(R.string.rating_own_title), style = MaterialTheme.typography.titleMedium)
    summary?.let { TrustLine(it, Modifier.fillMaxWidth().padding(top = 6.dp)) }
    downs.forEach { rating ->
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text("👎 " + formatDateTime(rating.createdAt), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            if (rating.disputed) {
                Text(stringResource(R.string.rating_disputed), color = colors.muted, style = MaterialTheme.typography.labelMedium)
            } else {
                TextButton(onClick = {
                    scope.launch {
                        message = try {
                            authRepository.disputeRating(rating.id)
                            reloadKey++
                            resources.getString(R.string.rating_dispute_sent)
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                            resources.getString(R.string.rating_failed)
                        }
                    }
                }) { Text(stringResource(R.string.rating_dispute)) }
            }
        }
    }
    message?.let { Text(it, color = colors.muted, style = MaterialTheme.typography.bodySmall) }
}

/** Admin: disputed and suspicious ratings with the facts about the contact; never chat content. */
@Composable
fun RatingReviewList(authRepository: AuthRepository, onMessage: (String) -> Unit) {
    val colors = TrafficJamTheme.colors
    val scope = rememberCoroutineScope()
    val resources = LocalContext.current.resources
    var ratings by remember { mutableStateOf<List<RatingForReview>?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(reloadKey) {
        ratings = try {
            authRepository.getRatingsForReview()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            onMessage(resources.getString(R.string.admin_load_failed))
            emptyList()
        }
    }
    fun resolve(rating: RatingForReview, keep: Boolean) {
        scope.launch {
            onMessage(
                try {
                    authRepository.resolveRatingReview(rating.id, keep)
                    reloadKey++
                    resources.getString(if (keep) R.string.rating_review_kept else R.string.rating_review_deleted)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    resources.getString(R.string.admin_failed)
                }
            )
        }
    }
    val loaded = ratings ?: return
    if (loaded.isEmpty()) {
        Text(stringResource(R.string.rating_review_none), color = colors.muted, modifier = Modifier.padding(16.dp))
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        items(loaded, key = { it.id }) { rating ->
            Surface(shape = RoundedCornerShape(16.dp), color = colors.panel, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        "${if (rating.value == 1) "👍" else "👎"} ${rating.raterName} → ${rating.ratedName}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(formatDateTime(rating.createdAt), color = colors.muted, style = MaterialTheme.typography.bodySmall)
                    if (rating.disputed) {
                        Text(stringResource(R.string.rating_review_disputed), color = colors.danger, style = MaterialTheme.typography.labelLarge)
                    }
                    rating.reason?.let { RATING_REASON_LABELS[it] }?.let {
                        Text(stringResource(R.string.rating_review_reason, stringResource(it)), style = MaterialTheme.typography.bodyMedium)
                    }
                    Text("„${rating.comment}“", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                    Text(
                        stringResource(R.string.rating_review_contact, rating.messages, rating.games, rating.sharedGroups),
                        color = colors.muted,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    rating.flags.mapNotNull { FLAG_LABELS[it] }.forEach {
                        Text("⚠ " + stringResource(it), color = colors.danger, style = MaterialTheme.typography.bodySmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        OutlinedButton(onClick = { resolve(rating, true) }, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.rating_review_keep))
                        }
                        Button(
                            onClick = { resolve(rating, false) },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.danger),
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.rating_review_delete)) }
                    }
                }
            }
        }
    }
}
