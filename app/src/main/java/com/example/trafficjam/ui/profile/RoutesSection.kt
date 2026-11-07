package com.example.trafficjam.ui.profile

import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.trafficjam.R
import com.example.trafficjam.model.route.RouteInput
import com.example.trafficjam.model.route.RoutePoint
import com.example.trafficjam.model.route.SavedRoute
import com.example.trafficjam.service.auth.AuthRepository
import com.example.trafficjam.ui.theme.TrafficJamTheme
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

private val AUSTRIA = LatLng(47.5, 14.5)
private const val MAX_NAME_LENGTH = 40

/** "Meine Strecken": saved routes, with a note when there is a jam on one of them. */
@Composable
fun RoutesSection(authRepository: AuthRepository) {
    val colors = TrafficJamTheme.colors
    val scope = rememberCoroutineScope()
    var routes by remember { mutableStateOf<List<SavedRoute>?>(null) }
    var editing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) { runCatching { authRepository.getRoutes() }.onSuccess { routes = it } }

    Text(stringResource(R.string.routes_title), style = MaterialTheme.typography.titleMedium)
    Text(
        stringResource(R.string.routes_hint),
        color = colors.muted,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
    )
    routes.orEmpty().forEach { route ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Column(Modifier.weight(1f)) {
                Text(route.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(if (route.jams.isEmpty()) R.string.routes_no_jam else R.string.routes_jam),
                    color = if (route.jams.isEmpty()) colors.muted else colors.danger,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            TextButton(onClick = {
                scope.launch {
                    runCatching { authRepository.deleteRoute(route.id) }
                        .onSuccess { routes = routes?.filter { it.id != route.id } }
                        .onFailure { error = R.string.routes_failed }
                }
            }) { Text(stringResource(R.string.routes_delete), color = colors.danger) }
        }
    }
    error?.let { Text(stringResource(it), color = colors.danger, style = MaterialTheme.typography.bodySmall) }
    OutlinedButton(
        onClick = {
            error = null
            editing = true
        },
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
    ) { Text(stringResource(R.string.routes_add)) }

    if (editing) {
        RouteEditor(
            onDismiss = { editing = false },
            onSave = { input ->
                editing = false
                scope.launch {
                    runCatching { authRepository.createRoute(input) }
                        .onSuccess { routes = it }
                        .onFailure { failure ->
                            error = if (failure is HttpException && failure.code() == 409) R.string.routes_limit else R.string.routes_failed
                        }
                }
            }
        )
    }
}

private fun formatMinute(minute: Int): String = "%02d:%02d".format(minute / 60, minute % 60)

/** Name, then tap start and destination on the map; days and time are optional. */
@Composable
private fun RouteEditor(onDismiss: () -> Unit, onSave: (RouteInput) -> Unit) {
    val colors = TrafficJamTheme.colors
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var start by remember { mutableStateOf<LatLng?>(null) }
    var end by remember { mutableStateOf<LatLng?>(null) }
    var days by remember { mutableStateOf(0) }
    var fromMinute by remember { mutableStateOf<Int?>(null) }
    var toMinute by remember { mutableStateOf<Int?>(null) }
    val camera = rememberCameraPositionState { position = CameraPosition.fromLatLngZoom(AUSTRIA, 6f) }

    fun pickTime(current: Int?, onPicked: (Int) -> Unit) {
        val initial = current ?: (7 * 60)
        TimePickerDialog(context, { _, hour, minute -> onPicked(hour * 60 + minute) }, initial / 60, initial % 60, true).show()
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = colors.background, modifier = Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Text(stringResource(R.string.routes_add), style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(MAX_NAME_LENGTH) },
                    label = { Text(stringResource(R.string.routes_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                Text(
                    stringResource(
                        when {
                            start == null -> R.string.routes_tap_start
                            end == null -> R.string.routes_tap_end
                            else -> R.string.routes_points_set
                        }
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 12.dp, bottom = 6.dp)
                )
                Box(Modifier.fillMaxWidth().height(320.dp)) {
                    GoogleMap(
                        modifier = Modifier.fillMaxSize(),
                        cameraPositionState = camera,
                        onMapClick = { point ->
                            when {
                                start == null -> start = point
                                end == null -> end = point
                            }
                        }
                    ) {
                        start?.let { Marker(state = MarkerState(it), title = stringResource(R.string.routes_start)) }
                        end?.let { Marker(state = MarkerState(it), title = stringResource(R.string.routes_end)) }
                        val first = start
                        val second = end
                        if (first != null && second != null) Polyline(points = listOf(first, second), color = colors.accent)
                    }
                }
                TextButton(onClick = {
                    start = null
                    end = null
                }) { Text(stringResource(R.string.routes_reset)) }

                Text(stringResource(R.string.routes_days), style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    DayOfWeek.entries.forEachIndexed { index, day ->
                        val bit = 1 shl index
                        val selected = days and bit != 0
                        Surface(
                            color = if (selected) colors.accent else colors.panel2,
                            contentColor = if (selected) androidx.compose.ui.graphics.Color.White else colors.text,
                            shape = RoundedCornerShape(10.dp),
                            onClick = { days = days xor bit },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                day.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    OutlinedButton(onClick = { pickTime(fromMinute) { fromMinute = it } }, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.routes_from, fromMinute?.let(::formatMinute) ?: "–"))
                    }
                    OutlinedButton(onClick = { pickTime(toMinute) { toMinute = it } }, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.routes_to, toMinute?.let(::formatMinute) ?: "–"))
                    }
                }
                Text(
                    stringResource(R.string.routes_time_hint),
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp)
                )

                val first = start
                val second = end
                val from = fromMinute
                val to = toMinute
                Button(
                    onClick = {
                        if (first == null || second == null) return@Button
                        onSave(
                            RouteInput(
                                name = name.trim(),
                                start = RoutePoint(first.latitude, first.longitude),
                                end = RoutePoint(second.latitude, second.longitude),
                                days = days.takeIf { it != 0 },
                                // Only a complete window counts.
                                fromMinute = from.takeIf { to != null },
                                toMinute = to.takeIf { from != null },
                                timeZone = ZoneId.systemDefault().id
                            )
                        )
                    },
                    enabled = name.isNotBlank() && first != null && second != null,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(52.dp)
                ) { Text(stringResource(R.string.routes_save)) }
                TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.common_cancel)) }
            }
        }
    }
}
