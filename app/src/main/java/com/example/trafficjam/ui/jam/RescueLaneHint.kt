package com.example.trafficjam.ui.jam

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.trafficjam.R
import com.example.trafficjam.ui.theme.TrafficJamTheme
import kotlinx.coroutines.delay

private const val VISIBLE_MILLIS = 12_000L

/** Short, large reminder when a jam starts for the driver. Closes by itself, one button at most. */
@Composable
fun RescueLaneHint(onClose: () -> Unit, modifier: Modifier = Modifier) {
    val colors = TrafficJamTheme.colors
    LaunchedEffect(Unit) {
        delay(VISIBLE_MILLIS)
        onClose()
    }
    Surface(color = colors.panel, shape = RoundedCornerShape(20.dp), shadowElevation = 8.dp, modifier = modifier.fillMaxWidth()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(18.dp)) {
            Text(
                stringResource(R.string.rescue_lane_title),
                fontWeight = FontWeight.Bold,
                fontSize = 26.sp,
                textAlign = TextAlign.Center
            )
            RescueLaneGraphic(Modifier.fillMaxWidth().height(150.dp).padding(vertical = 10.dp))
            Text(
                stringResource(R.string.rescue_lane_text),
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onClose,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(52.dp)
            ) { Text(stringResource(R.string.common_close)) }
        }
    }
}

/** Road seen from above, driving upwards: left lane far left, the others far right, free lane between. */
@Composable
private fun RescueLaneGraphic(modifier: Modifier = Modifier) {
    val colors = TrafficJamTheme.colors
    val road = colors.panel2
    val car = colors.muted
    val lane = colors.warning
    Canvas(modifier) {
        val roadWidth = size.width * 0.62f
        val left = (size.width - roadWidth) / 2
        drawRoundRect(road, Offset(left, 0f), Size(roadWidth, size.height), CornerRadius(12f, 12f))
        val carWidth = roadWidth * 0.17f
        val carHeight = size.height * 0.24f
        val columns = listOf(left + roadWidth * 0.04f, left + roadWidth * 0.60f, left + roadWidth * 0.79f)
        for (column in columns) {
            for (row in 0..2) {
                drawRoundRect(
                    car,
                    Offset(column, size.height * (0.05f + row * 0.32f)),
                    Size(carWidth, carHeight),
                    CornerRadius(8f, 8f)
                )
            }
        }
        // The free lane with an arrow: emergency vehicles pass here.
        val center = left + roadWidth * 0.40f
        drawLine(
            lane,
            Offset(center, size.height * 0.92f),
            Offset(center, size.height * 0.16f),
            strokeWidth = 7f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f))
        )
        val tip = Offset(center, size.height * 0.05f)
        drawLine(lane, tip, Offset(center - 16f, tip.y + 22f), strokeWidth = 7f)
        drawLine(lane, tip, Offset(center + 16f, tip.y + 22f), strokeWidth = 7f)
    }
}
