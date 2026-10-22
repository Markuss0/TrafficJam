package com.example.trafficjam.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.trafficjam.model.chat.ReportReason

@Composable
fun ConfirmBlockDialog(
    username: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$username blockieren?") },
        text = {
            Text(
                "Ihr seht euch nicht mehr auf der Karte und könnt euch keine Anfragen oder " +
                    "Nachrichten mehr senden. Bestehende Chats werden ausgeblendet."
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Blockieren") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}

@Composable
fun ReportUserDialog(
    username: String,
    onReport: (ReportReason) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedReason by rememberSaveable { mutableStateOf<ReportReason?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$username melden") },
        text = {
            Column(Modifier.selectableGroup()) {
                Text("Warum möchtest du diese Person melden?", style = MaterialTheme.typography.bodyMedium)
                ReportReason.entries.forEach { reason ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = selectedReason == reason,
                                onClick = { selectedReason = reason },
                                role = Role.RadioButton
                            )
                    ) {
                        RadioButton(selected = selectedReason == reason, onClick = null)
                        Text(reason.label, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { selectedReason?.let(onReport) },
                enabled = selectedReason != null
            ) { Text("Melden") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}

