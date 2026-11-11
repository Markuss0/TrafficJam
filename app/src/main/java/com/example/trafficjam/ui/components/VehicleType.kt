package com.example.trafficjam.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.trafficjam.R
import com.example.trafficjam.ui.theme.TrafficJamTheme

/** PKW, LKW or Motorrad, as the server stores them. */
enum class VehicleType(val apiValue: String, val emoji: String, val labelRes: Int) {
    CAR("car", "🚗", R.string.vehicle_car),
    TRUCK("truck", "🚚", R.string.vehicle_truck),
    MOTORCYCLE("motorcycle", "🏍", R.string.vehicle_motorcycle);

    companion object {
        /** Unknown or missing values count as a car. */
        fun from(value: String?): VehicleType = entries.firstOrNull { it.apiValue == value } ?: CAR
    }
}

/** Three large choices with symbols, used at registration and in the profile. */
@Composable
fun VehicleTypePicker(selected: VehicleType, onSelect: (VehicleType) -> Unit, modifier: Modifier = Modifier) {
    val colors = TrafficJamTheme.colors
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier.fillMaxWidth()) {
        VehicleType.entries.forEach { type ->
            val chosen = type == selected
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (chosen) colors.accent.copy(alpha = 0.14f) else colors.panel,
                border = BorderStroke(if (chosen) 2.dp else 1.dp, if (chosen) colors.accent else colors.muted.copy(alpha = 0.4f)),
                onClick = { onSelect(type) },
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(vertical = 12.dp)
                ) {
                    Text(type.emoji, fontSize = 30.sp)
                    Text(
                        stringResource(type.labelRes),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (chosen) colors.accent else colors.text
                    )
                }
            }
        }
    }
}
