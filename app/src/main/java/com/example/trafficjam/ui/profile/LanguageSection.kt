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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.trafficjam.R
import com.example.trafficjam.service.language.AppLanguage
import com.example.trafficjam.ui.theme.TrafficJamTheme

/** App language (per-app language on Android 13+) and the "Ich spreche" choice (up to 6). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LanguageSection(spokenLanguages: List<String>, onSpokenLanguagesChange: (List<String>) -> Unit) {
    val colors = TrafficJamTheme.colors
    val context = LocalContext.current
    var appLanguage by remember { mutableStateOf(AppLanguage.current(context)) }

    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.language_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.language_app), style = MaterialTheme.typography.labelLarge)
        if (AppLanguage.canChoose) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = appLanguage == null,
                    onClick = { appLanguage = null; AppLanguage.set(context, null) },
                    label = { Text(stringResource(R.string.language_device)) }
                )
                AppLanguage.SUPPORTED.forEach { code ->
                    FilterChip(
                        selected = appLanguage == code,
                        onClick = { appLanguage = code; AppLanguage.set(context, code) },
                        label = { Text(AppLanguage.nativeName(code)) }
                    )
                }
            }
        } else {
            Text(stringResource(R.string.language_follows_system), color = colors.muted, style = MaterialTheme.typography.bodySmall)
        }

        Text(stringResource(R.string.spoken_title), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
        Text(stringResource(R.string.spoken_hint), color = colors.muted, style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppLanguage.SPOKEN_CHOICES.forEach { code ->
                val selected = code in spokenLanguages
                FilterChip(
                    selected = selected,
                    enabled = selected || spokenLanguages.size < 6,
                    onClick = {
                        onSpokenLanguagesChange(if (selected) spokenLanguages - code else spokenLanguages + code)
                    },
                    label = { Text("${code.uppercase()} · ${AppLanguage.nativeName(code)}") }
                )
            }
        }
    }
}
