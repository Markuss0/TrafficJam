package com.example.trafficjam.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.trafficjam.R
import com.example.trafficjam.model.report.DriverStats
import com.example.trafficjam.ui.theme.TrafficJamTheme

private val BADGE_LABELS = mapOf(
    "first_report" to ("🥉" to R.string.badge_first_report),
    "ten_reports" to ("🥈" to R.string.badge_ten_reports),
    "jam_pro" to ("🏆" to R.string.badge_jam_pro)
)

/** Points and badges of a driver; badges the app does not know yet are left out. */
@Composable
fun DriverBadges(stats: DriverStats, modifier: Modifier = Modifier) {
    val colors = TrafficJamTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier) {
        Text(stringResource(R.string.badges_points, stats.points), style = MaterialTheme.typography.titleSmall)
        stats.badges.mapNotNull(BADGE_LABELS::get).forEach { (symbol, label) ->
            Surface(color = colors.panel2, shape = RoundedCornerShape(12.dp)) {
                Text(
                    "$symbol  ${stringResource(label)}",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}
