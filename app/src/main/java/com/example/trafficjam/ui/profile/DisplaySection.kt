package com.example.trafficjam.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.trafficjam.R
import com.example.trafficjam.ui.theme.ThemeMode
import com.example.trafficjam.ui.theme.ThemeSetting
import com.example.trafficjam.ui.theme.TrafficJamTheme

/** "Darstellung": automatic (default), always day or always night; applies to app colours and map. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DisplaySection() {
    val colors = TrafficJamTheme.colors
    val context = LocalContext.current.applicationContext
    val mode by ThemeSetting.mode(context).collectAsState()

    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.display_title), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                ThemeMode.AUTO to R.string.display_auto,
                ThemeMode.DAY to R.string.display_day,
                ThemeMode.NIGHT to R.string.display_night
            ).forEach { (option, label) ->
                FilterChip(
                    selected = (mode ?: ThemeMode.AUTO) == option,
                    onClick = { ThemeSetting.set(context, option) },
                    label = { Text(stringResource(label)) }
                )
            }
        }
        Text(stringResource(R.string.display_auto_hint), color = colors.muted, style = MaterialTheme.typography.bodySmall)
    }
}
