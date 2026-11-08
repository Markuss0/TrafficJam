package com.example.trafficjam.ui.moderation

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.trafficjam.R
import com.example.trafficjam.model.moderation.ReportedCase
import com.example.trafficjam.service.auth.AuthRepository
import com.example.trafficjam.ui.components.TjIcon
import com.example.trafficjam.ui.theme.TrafficJamTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val REASON_LABELS = mapOf(
    "spam" to R.string.report_reason_spam,
    "harassment" to R.string.report_reason_harassment,
    "inappropriate" to R.string.report_reason_inappropriate,
    "other" to R.string.report_reason_other
)
private val CONTEXT_LABELS = mapOf(
    "chat" to R.string.admin_context_chat,
    "map" to R.string.admin_context_map,
    "radio" to R.string.admin_context_radio,
    "jam" to R.string.admin_context_jam,
    "traffic_report" to R.string.admin_context_traffic_report
)

/**
 * Admin review of reported drivers: each case lists the open reports. "Verwerfen" closes them,
 * "Verwarnen/Stummschalten" adds a strike (warning → 1 h → 24 h), "Sperren" locks the account.
 */
@Composable
fun AdminReportsScreen(authRepository: AuthRepository, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val colors = TrafficJamTheme.colors
    val scope = rememberCoroutineScope()
    var cases by remember { mutableStateOf<List<ReportedCase>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var showRatings by remember { mutableStateOf(false) }
    val resources = LocalContext.current.resources

    LaunchedEffect(reloadKey) {
        cases = try {
            authRepository.getReportedCases()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            message = resources.getString(R.string.admin_load_failed)
            emptyList()
        }
    }

    fun act(case: ReportedCase, label: Int, block: suspend () -> Unit) {
        scope.launch {
            message = try {
                block()
                reloadKey++
                resources.getString(label, case.username)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                resources.getString(R.string.admin_failed)
            }
        }
    }

    Surface(color = colors.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
                Surface(shape = CircleShape, color = Color.Transparent, onClick = onBack) {
                    TjIcon(R.drawable.ic_back, colors.text, modifier = Modifier.padding(10.dp))
                }
                Text(stringResource(R.string.admin_title), style = MaterialTheme.typography.titleLarge)
            }
            message?.let { Text(it, color = colors.muted, modifier = Modifier.padding(horizontal = 16.dp)) }
            TestDataCard(authRepository, onMessage = { message = it })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                listOf(false to R.string.admin_tab_reports, true to R.string.admin_tab_ratings).forEach { (ratings, label) ->
                    if (showRatings == ratings) {
                        Button(onClick = {}) { Text(stringResource(label)) }
                    } else {
                        OutlinedButton(onClick = { showRatings = ratings }) { Text(stringResource(label)) }
                    }
                }
            }
            val loaded = cases
            when {
                showRatings -> RatingReviewList(authRepository, onMessage = { message = it })
                loaded == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                loaded.isEmpty() -> Text(
                    stringResource(R.string.admin_none),
                    color = colors.muted,
                    modifier = Modifier.padding(16.dp)
                )
                else -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)
                ) {
                    items(loaded, key = { it.userId }) { case ->
                        CaseCard(
                            case = case,
                            onDismiss = { act(case, R.string.admin_done_dismissed) { authRepository.resolveCase(case.userId, "dismissed") } },
                            onStrike = { act(case, R.string.admin_done_strike) { authRepository.resolveCase(case.userId, "strike") } },
                            onBan = { act(case, R.string.admin_done_banned) { authRepository.resolveCase(case.userId, "ban") } },
                            onUnban = { act(case, R.string.admin_done_unbanned) { authRepository.unbanUser(case.userId) } }
                        )
                    }
                }
            }
        }
    }
}

/** "Remove test data": first a preview with counts, then a second tap deletes. Nothing happens without the confirmation. */
@Composable
private fun TestDataCard(authRepository: AuthRepository, onMessage: (String) -> Unit) {
    val colors = TrafficJamTheme.colors
    val scope = rememberCoroutineScope()
    val resources = LocalContext.current.resources
    var preview by remember { mutableStateOf<com.example.trafficjam.model.moderation.TestDataSummary?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun run(block: suspend () -> Unit) {
        busy = true
        scope.launch {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                onMessage(resources.getString(R.string.admin_failed))
            } finally {
                busy = false
            }
        }
    }

    Surface(shape = RoundedCornerShape(16.dp), color = colors.panel, modifier = Modifier.fillMaxWidth().padding(12.dp)) {
        Column(Modifier.padding(14.dp)) {
            val current = preview
            if (current == null) {
                OutlinedButton(onClick = { run { preview = authRepository.previewTestData() } }, enabled = !busy) {
                    Text(stringResource(R.string.admin_test_data))
                }
            } else if (current.accounts == 0) {
                Text(stringResource(R.string.admin_test_data_none), color = colors.muted)
                TextButton(onClick = { preview = null }) { Text(stringResource(R.string.common_cancel)) }
            } else {
                Text(
                    stringResource(
                        R.string.admin_test_data_preview,
                        current.accounts, current.reports, current.chats, current.groupMessages, current.groups
                    )
                )
                Text(
                    stringResource(R.string.admin_test_data_names, current.usernames.joinToString(", ")),
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    OutlinedButton(onClick = { preview = null }, enabled = !busy) { Text(stringResource(R.string.common_cancel)) }
                    Button(
                        onClick = {
                            run {
                                val removed = authRepository.removeTestData()
                                preview = null
                                onMessage(resources.getString(R.string.admin_test_data_done, removed.accounts))
                            }
                        },
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.danger)
                    ) { Text(stringResource(R.string.admin_test_data_confirm)) }
                }
            }
        }
    }
}

@Composable
private fun CaseCard(
    case: ReportedCase,
    onDismiss: () -> Unit,
    onStrike: () -> Unit,
    onBan: () -> Unit,
    onUnban: () -> Unit
) {
    val colors = TrafficJamTheme.colors
    var confirmBan by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(16.dp), color = colors.panel, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text(case.username, style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.admin_counts, case.openReports, case.strikes) +
                    (case.mutedUntil?.let { stringResource(R.string.admin_muted_until, formatTime(it)) } ?: "") +
                    (if (case.bannedAt != null) stringResource(R.string.admin_banned) else ""),
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall
            )
            case.reports.take(5).forEach { report ->
                Text(
                    stringResource(
                        R.string.admin_report_line,
                        REASON_LABELS[report.reason]?.let { stringResource(it) } ?: report.reason,
                        report.context?.let { " (${CONTEXT_LABELS[it]?.let { label -> stringResource(label) } ?: it})" } ?: "",
                        report.reporterName,
                        formatTime(report.createdAt)
                    ) + (report.details?.let { ": „$it“" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.admin_dismiss)) }
                Button(
                    onClick = onStrike,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.warning),
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.admin_strike)) }
            }
            if (case.bannedAt != null) {
                TextButton(onClick = onUnban) { Text(stringResource(R.string.admin_unban)) }
            } else if (confirmBan) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.admin_really_ban), color = colors.danger, modifier = Modifier.weight(1f))
                    TextButton(onClick = { confirmBan = false }) { Text(stringResource(R.string.common_no)) }
                    TextButton(onClick = onBan) { Text(stringResource(R.string.admin_yes_ban), color = colors.danger) }
                }
            } else {
                TextButton(onClick = { confirmBan = true }) { Text(stringResource(R.string.admin_ban_account), color = colors.danger) }
            }
        }
    }
}

private fun formatTime(iso: String): String = runCatching {
    DateTimeFormatter.ofPattern("dd.MM. HH:mm").format(Instant.parse(iso).atZone(ZoneId.systemDefault()))
}.getOrDefault(iso)

/** Text for a live strike notice. */
fun moderationNoticeText(resources: Resources, step: String, mutedUntil: String?): String {
    val until = mutedUntil?.let(::formatTime) ?: resources.getString(R.string.moderation_later)
    return when (step) {
        "warning" -> resources.getString(R.string.moderation_warning)
        "review" -> resources.getString(R.string.moderation_muted_review, until)
        else -> resources.getString(R.string.moderation_muted_until, until)
    }
}
