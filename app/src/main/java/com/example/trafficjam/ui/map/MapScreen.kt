package com.example.trafficjam.ui.map

import android.Manifest
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.provider.Settings
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.example.trafficjam.R
import com.example.trafficjam.BuildConfig
import com.example.trafficjam.model.GeoPosition
import com.example.trafficjam.model.NearbyDriver
import com.example.trafficjam.model.location.DriverLocationRequest
import com.example.trafficjam.service.location.DriverLocationPolicy
import com.example.trafficjam.service.location.DriverLocationSample
import com.example.trafficjam.service.location.DriverMotionState
import com.example.trafficjam.service.location.DrivingModeController
import com.example.trafficjam.model.chat.ReportReason
import com.example.trafficjam.ui.chat.ConfirmBlockDialog
import com.example.trafficjam.ui.chat.ReportUserDialog
import com.example.trafficjam.service.location.DebugLocationSimulator
import com.example.trafficjam.service.location.SimulatedPosition
import com.example.trafficjam.service.simulation.DefaultNearbyDriverSimulator
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.MapsInitializer
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.time.Instant
import kotlin.math.roundToInt

@Composable
fun MapScreen(
    modifier: Modifier = Modifier,
    visibilityEnabled: Boolean = false,
    onLocationUpload: (suspend (DriverLocationRequest) -> Unit)? = null,
    onNearbyDriversLoad: (suspend () -> List<NearbyDriver>)? = null,
    onMessageRequestSend: (suspend (String) -> Unit)? = null,
    drivingModeActive: Boolean = false,
    onStartDriving: (() -> Unit)? = null,
    onStopDriving: (() -> Unit)? = null,
    onBlockUser: (suspend (String) -> Unit)? = null,
    onReportUser: (suspend (String, ReportReason) -> Unit)? = null
) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val lifecycleOwner = activity as? LifecycleOwner
    var hasLocationPermission by remember {
        mutableStateOf(context.hasLocationPermission())
    }
    var permissionRequested by rememberSaveable { mutableStateOf(false) }
    var currentLocation by remember { mutableStateOf<Location?>(null) }
    var cameraCentered by remember { mutableStateOf(false) }
    var selectedDriverId by rememberSaveable { mutableStateOf<String?>(null) }
    var isAppVisible by remember { mutableStateOf(lifecycleOwner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED) == true) }
    var uploadInProgress by remember { mutableStateOf(false) }
    var uploadErrorShown by remember { mutableStateOf(false) }
    var messageRequestInProgress by remember { mutableStateOf(false) }
    var blockCandidate by remember { mutableStateOf<NearbyDriver?>(null) }
    var reportCandidate by remember { mutableStateOf<NearbyDriver?>(null) }
    var nearbyDrivers by remember { mutableStateOf<List<NearbyDriver>>(emptyList()) }
    var nearbyErrorShown by remember { mutableStateOf(false) }
    var nearbyConnectionLost by remember { mutableStateOf(false) }
    var lastNearbySuccessAtMillis by remember { mutableStateOf<Long?>(null) }
    var nearbyPausedForAccuracy by remember { mutableStateOf(false) }
    var debugModeEnabled by rememberSaveable { mutableStateOf(false) }
    var debugRunning by rememberSaveable { mutableStateOf(false) }
    var debugStartLatitude by rememberSaveable { mutableStateOf<Double?>(null) }
    var debugStartLongitude by rememberSaveable { mutableStateOf<Double?>(null) }
    var debugBearing by rememberSaveable { mutableFloatStateOf(90f) }
    var debugSpeed by rememberSaveable { mutableFloatStateOf(8.33f) }
    var debugAccuracy by rememberSaveable { mutableFloatStateOf(5f) }
    val locationPolicy = remember { DriverLocationPolicy() }
    val latestVisibilityEnabled by rememberUpdatedState(visibilityEnabled)
    val latestAppVisible by rememberUpdatedState(isAppVisible)
    val latestUploadCallback by rememberUpdatedState(onLocationUpload)
    val latestNearbyCallback by rememberUpdatedState(onNearbyDriversLoad)
    val latestDebugModeEnabled by rememberUpdatedState(debugModeEnabled)
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val accuracyUnusable = (currentLocation?.accuracy ?: 0f) > 100f

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        permissionRequested = true
        hasLocationPermission = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onStartDriving?.invoke()
    }

    LaunchedEffect(Unit) {
        if (!hasLocationPermission) {
            permissionRequested = true
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasLocationPermission = context.hasLocationPermission()
            }
            if (event == Lifecycle.Event.ON_START) isAppVisible = true
            if (event == Lifecycle.Event.ON_STOP) isAppVisible = false
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }

    DisposableEffect(hasLocationPermission) {
        if (!hasLocationPermission) {
            return@DisposableEffect onDispose { }
        }

        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val listener = LocationListener { location ->
            if (latestDebugModeEnabled) return@LocationListener
            currentLocation = location
            val callback = latestUploadCallback
            val sample = DriverLocationSample(
                latitude = location.latitude,
                longitude = location.longitude,
                timestampMillis = location.time.takeIf { it > 0 } ?: System.currentTimeMillis(),
                accuracyMeters = location.accuracy,
                speedMetersPerSecond = location.speed.takeIf { location.hasSpeed() },
                bearingDegrees = location.bearing.takeIf { location.hasBearing() }
            )
            val decision = locationPolicy.evaluate(
                sample = sample,
                appVisible = latestAppVisible,
                visibilityEnabled = latestVisibilityEnabled
            )
            if (decision.accepted) DrivingModeController.reportMotion(decision.motionState)
            if (decision.shouldUpload && callback != null && !uploadInProgress) {
                uploadInProgress = true
                coroutineScope.launch {
                    try {
                        callback(
                            DriverLocationRequest(
                                latitude = sample.latitude,
                                longitude = sample.longitude,
                                accuracyMeters = sample.accuracyMeters,
                                speedMetersPerSecond = sample.speedMetersPerSecond,
                                bearingDegrees = decision.stabilizedBearingDegrees,
                                motionState = if (decision.motionState == DriverMotionState.DRIVING) "driving" else "stationary",
                                measuredAt = Instant.ofEpochMilli(sample.timestampMillis).toString()
                            )
                        )
                        uploadErrorShown = false
                    } catch (_: Exception) {
                        if (!uploadErrorShown) {
                            uploadErrorShown = true
                            snackbarHostState.showSnackbar("Standort konnte nicht an den Server gesendet werden.")
                        }
                    } finally {
                        uploadInProgress = false
                    }
                }
            }
        }
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)

        try {
            providers
                .filter(locationManager::isProviderEnabled)
                .forEach { provider ->
                    locationManager.getLastKnownLocation(provider)?.let { lastLocation ->
                        if (currentLocation == null ||
                            lastLocation.time > (currentLocation?.time ?: Long.MIN_VALUE)
                        ) {
                            currentLocation = lastLocation
                        }
                    }
                    locationManager.requestLocationUpdates(provider, 5_000L, 10f, listener)
                }
        } catch (_: SecurityException) {
            hasLocationPermission = false
        }

        onDispose { locationManager.removeUpdates(listener) }
    }

    LaunchedEffect(accuracyUnusable) {
        if (!accuracyUnusable) {
            nearbyPausedForAccuracy = false
            return@LaunchedEffect
        }
        delay(NEARBY_STALE_AFTER_MILLIS)
        nearbyPausedForAccuracy = true
        nearbyDrivers = emptyList()
        selectedDriverId = null
    }

    LaunchedEffect(drivingModeActive) {
        if (drivingModeActive) {
            debugRunning = false
            debugModeEnabled = false
        }
    }

    LaunchedEffect(
        debugRunning,
        debugStartLatitude,
        debugStartLongitude,
        debugBearing,
        debugSpeed,
        debugAccuracy
    ) {
        val latitude = debugStartLatitude ?: return@LaunchedEffect
        val longitude = debugStartLongitude ?: return@LaunchedEffect
        if (!debugRunning || !BuildConfig.DEBUG) return@LaunchedEffect
        val simulator = DebugLocationSimulator(
            start = SimulatedPosition(latitude, longitude),
            bearingDegrees = debugBearing,
            speedMetersPerSecond = debugSpeed
        )
        val startedAt = System.currentTimeMillis()
        while (isActive) {
            val now = System.currentTimeMillis()
            val position = simulator.positionAfter(now - startedAt)
            val location = Location("trafficjam-debug").apply {
                this.latitude = position.latitude
                this.longitude = position.longitude
                accuracy = debugAccuracy
                speed = debugSpeed
                bearing = debugBearing
                time = now
            }
            currentLocation = location
            val sample = DriverLocationSample(
                latitude = position.latitude,
                longitude = position.longitude,
                timestampMillis = now,
                accuracyMeters = debugAccuracy,
                speedMetersPerSecond = debugSpeed,
                bearingDegrees = debugBearing
            )
            val decision = locationPolicy.evaluate(
                sample = sample,
                appVisible = latestAppVisible,
                visibilityEnabled = latestVisibilityEnabled
            )
            if (decision.accepted) DrivingModeController.reportMotion(decision.motionState)
            val callback = latestUploadCallback
            if (decision.shouldUpload && callback != null && !uploadInProgress) {
                uploadInProgress = true
                try {
                    callback(
                        DriverLocationRequest(
                            latitude = sample.latitude,
                            longitude = sample.longitude,
                            accuracyMeters = sample.accuracyMeters,
                            speedMetersPerSecond = sample.speedMetersPerSecond,
                            bearingDegrees = decision.stabilizedBearingDegrees,
                            motionState = if (decision.motionState == DriverMotionState.DRIVING) "driving" else "stationary",
                            measuredAt = Instant.ofEpochMilli(now).toString()
                        )
                    )
                    uploadErrorShown = false
                } catch (_: Exception) {
                    if (!uploadErrorShown) {
                        uploadErrorShown = true
                        snackbarHostState.showSnackbar("Teststandort konnte nicht gesendet werden.")
                    }
                } finally {
                    uploadInProgress = false
                }
            }
            delay(5_000L)
        }
    }

    val cameraPositionState = rememberCameraPositionState()
    val simulatedDrivers = remember(currentLocation?.latitude, currentLocation?.longitude) {
        currentLocation
            ?.let { location -> GeoPosition(location.latitude, location.longitude) }
            ?.let(DefaultNearbyDriverSimulator()::createNearbyDrivers)
            .orEmpty()
    }
    val displayedDrivers = if (onNearbyDriversLoad == null) simulatedDrivers else nearbyDrivers
    val carMarkerIcons = remember(context) { createCarMarkerIcons(context) }
    val selectedDriver = displayedDrivers.firstOrNull { it.id == selectedDriverId }

    LaunchedEffect(isAppVisible, visibilityEnabled, onNearbyDriversLoad, nearbyPausedForAccuracy) {
        if (!isAppVisible || !visibilityEnabled || onNearbyDriversLoad == null || nearbyPausedForAccuracy) {
            if (!visibilityEnabled) nearbyDrivers = emptyList()
            if (nearbyPausedForAccuracy) {
                nearbyDrivers = emptyList()
                selectedDriverId = null
            }
            nearbyConnectionLost = false
            lastNearbySuccessAtMillis = null
            return@LaunchedEffect
        }
        while (isActive) {
            try {
                nearbyDrivers = latestNearbyCallback?.invoke().orEmpty()
                lastNearbySuccessAtMillis = SystemClock.elapsedRealtime()
                nearbyConnectionLost = false
                nearbyErrorShown = false
            } catch (_: Exception) {
                nearbyConnectionLost = true
                val lastSuccess = lastNearbySuccessAtMillis
                if (lastSuccess == null ||
                    SystemClock.elapsedRealtime() - lastSuccess >= NEARBY_STALE_AFTER_MILLIS
                ) {
                    nearbyDrivers = emptyList()
                    selectedDriverId = null
                }
                if (!nearbyErrorShown) {
                    nearbyErrorShown = true
                    snackbarHostState.showSnackbar("Fahrer in der Nähe konnten nicht geladen werden.")
                }
            }
            delay(10_000L)
        }
    }

    LaunchedEffect(currentLocation, cameraCentered) {
        val location = currentLocation ?: return@LaunchedEffect
        if (!cameraCentered) {
            cameraPositionState.animate(
                CameraUpdateFactory.newLatLngZoom(
                    LatLng(location.latitude, location.longitude),
                    16f
                )
            )
            cameraCentered = true
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            properties = MapProperties(isMyLocationEnabled = hasLocationPermission && !debugModeEnabled),
            uiSettings = MapUiSettings(myLocationButtonEnabled = hasLocationPermission && !debugModeEnabled),
            onMapClick = { position ->
                if (BuildConfig.DEBUG && debugModeEnabled && !debugRunning) {
                    debugStartLatitude = position.latitude
                    debugStartLongitude = position.longitude
                    currentLocation = Location("trafficjam-debug-start").apply {
                        latitude = position.latitude
                        longitude = position.longitude
                        accuracy = 5f
                        time = System.currentTimeMillis()
                    }
                }
            }
        ) {
            if (BuildConfig.DEBUG && debugModeEnabled) {
                currentLocation?.let { location ->
                    Marker(
                        state = rememberUpdatedMarkerState(LatLng(location.latitude, location.longitude)),
                        title = "Mein Teststandort",
                        icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)
                    )
                }
            }
            displayedDrivers.forEachIndexed { index, driver ->
                Marker(
                    state = rememberUpdatedMarkerState(
                        position = LatLng(driver.position.latitude, driver.position.longitude)
                    ),
                    icon = carMarkerIcons[index % carMarkerIcons.size],
                    anchor = Offset(0.5f, 0.5f),
                    title = driver.username,
                    snippet = if (onNearbyDriversLoad == null) "Simulierter Fahrer" else "Aktiver Fahrer",
                    onClick = {
                        selectedDriverId = driver.id
                        coroutineScope.launch {
                            cameraPositionState.animate(
                                CameraUpdateFactory.newLatLng(
                                    LatLng(driver.position.latitude, driver.position.longitude)
                                )
                            )
                        }
                        true
                    }
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        if (hasLocationPermission && (currentLocation?.accuracy ?: 0f) > 50f) {
            Card(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 12.dp, end = 12.dp, top = 104.dp)
            ) {
                Text(
                    text = if ((currentLocation?.accuracy ?: 0f) > 100f) {
                        "Standort zu ungenau – Nearby wird vorübergehend pausiert."
                    } else {
                        "Standort derzeit ungenau – Fahrer werden nur grob angezeigt."
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        if (nearbyConnectionLost) {
            Card(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(
                        start = 12.dp,
                        end = 12.dp,
                        top = if ((currentLocation?.accuracy ?: 0f) > 50f) 164.dp else 104.dp
                    )
            ) {
                Text(
                    text = "Keine Verbindung – angezeigte Fahrer können veraltet sein.",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        if (onStartDriving != null && onStopDriving != null || BuildConfig.DEBUG) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.align(Alignment.BottomStart).padding(12.dp)
            ) {
                if (onStartDriving != null && onStopDriving != null) {
                    FilledTonalButton(
                        onClick = {
                            if (drivingModeActive) {
                                onStopDriving()
                            } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) == PackageManager.PERMISSION_GRANTED
                            ) {
                                onStartDriving()
                            } else {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        enabled = drivingModeActive || (visibilityEnabled && hasLocationPermission)
                    ) {
                        Text(if (drivingModeActive) "Fahrt beenden" else "Fahrt starten")
                    }
                }
                if (BuildConfig.DEBUG) {
                    DebugLocationControls(
                        enabled = debugModeEnabled,
                        running = debugRunning,
                        hasStart = debugStartLatitude != null && debugStartLongitude != null,
                        bearing = debugBearing,
                        speed = debugSpeed,
                        accuracy = debugAccuracy,
                        onToggleEnabled = {
                            debugModeEnabled = !debugModeEnabled
                            debugRunning = false
                            if (debugModeEnabled && debugStartLatitude == null) {
                                currentLocation?.let {
                                    debugStartLatitude = it.latitude
                                    debugStartLongitude = it.longitude
                                }
                            }
                        },
                        onBearingChanged = { debugBearing = it },
                        onSpeedChanged = { debugSpeed = it },
                        onAccuracyChanged = { debugAccuracy = it },
                        onToggleRunning = {
                            if (debugRunning) {
                                currentLocation?.let { lastPosition ->
                                    debugStartLatitude = lastPosition.latitude
                                    debugStartLongitude = lastPosition.longitude
                                }
                            }
                            debugRunning = !debugRunning
                        }
                    )
                }
            }
        }

        if (!hasLocationPermission) {
            val permissionPermanentlyDenied = permissionRequested && activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(
                    activity,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) &&
                !ActivityCompat.shouldShowRequestPermissionRationale(
                    activity,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )

            Card(
                modifier = Modifier.padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 104.dp
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        if (permissionPermanentlyDenied) {
                            "Der Standortzugriff ist deaktiviert. Du kannst ihn in den App-Einstellungen erlauben."
                        } else {
                            "Standortzugriff wird benötigt, um deine Position auf der Karte anzuzeigen."
                        }
                    )
                    Button(
                        modifier = Modifier.padding(top = 8.dp),
                        onClick = {
                            if (permissionPermanentlyDenied) {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", context.packageName, null)
                                    )
                                )
                            } else {
                                permissionRequested = true
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        }
                    ) {
                        Text(if (permissionPermanentlyDenied) "App-Einstellungen öffnen" else "Standort erlauben")
                    }
                }
            }
        }
    }

    val locationForProfile = currentLocation
    if (selectedDriver != null && locationForProfile != null) {
        DriverProfileBottomSheet(
            driver = selectedDriver,
            distanceLabel = selectedDriver.approximateDistanceMeters?.let(::distanceLabel)
                ?: approximateDistanceLabel(locationForProfile, selectedDriver),
            onDismiss = { selectedDriverId = null },
            onWave = {
                selectedDriverId = null
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Du hast ${selectedDriver.username} zugewinkt.")
                }
            },
            onMessageRequest = {
                val callback = onMessageRequestSend ?: return@DriverProfileBottomSheet
                if (messageRequestInProgress) return@DriverProfileBottomSheet
                messageRequestInProgress = true
                coroutineScope.launch {
                    try {
                        callback(selectedDriver.id)
                        selectedDriverId = null
                        snackbarHostState.showSnackbar(
                            "Nachrichtenanfrage an ${selectedDriver.username} wurde gesendet."
                        )
                    } catch (_: Exception) {
                        snackbarHostState.showSnackbar(
                            "Nachrichtenanfrage konnte nicht gesendet werden. Möglicherweise besteht bereits eine Anfrage."
                        )
                    } finally {
                        messageRequestInProgress = false
                    }
                }
            },
            messageRequestInProgress = messageRequestInProgress,
            onBlock = onBlockUser?.let { { blockCandidate = selectedDriver } },
            onReport = onReportUser?.let { { reportCandidate = selectedDriver } }
        )
    }

    blockCandidate?.let { driver ->
        ConfirmBlockDialog(
            username = driver.username,
            onDismiss = { blockCandidate = null },
            onConfirm = {
                blockCandidate = null
                val callback = onBlockUser ?: return@ConfirmBlockDialog
                coroutineScope.launch {
                    try {
                        callback(driver.id)
                        selectedDriverId = null
                        nearbyDrivers = nearbyDrivers.filterNot { it.id == driver.id }
                        snackbarHostState.showSnackbar("${driver.username} wurde blockiert.")
                    } catch (_: Exception) {
                        snackbarHostState.showSnackbar("Blockieren hat nicht funktioniert.")
                    }
                }
            }
        )
    }

    reportCandidate?.let { driver ->
        ReportUserDialog(
            username = driver.username,
            onDismiss = { reportCandidate = null },
            onReport = { reason ->
                reportCandidate = null
                val callback = onReportUser ?: return@ReportUserDialog
                coroutineScope.launch {
                    val message = try {
                        callback(driver.id, reason)
                        "Danke, deine Meldung wurde übermittelt."
                    } catch (_: Exception) {
                        "Meldung konnte nicht gesendet werden."
                    }
                    snackbarHostState.showSnackbar(message)
                }
            }
        )
    }
}

@Composable
private fun DebugLocationControls(
    enabled: Boolean,
    running: Boolean,
    hasStart: Boolean,
    bearing: Float,
    speed: Float,
    accuracy: Float,
    onToggleEnabled: () -> Unit,
    onBearingChanged: (Float) -> Unit,
    onSpeedChanged: (Float) -> Unit,
    onAccuracyChanged: (Float) -> Unit,
    onToggleRunning: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(modifier = modifier, shape = MaterialTheme.shapes.medium, tonalElevation = 8.dp) {
        Column(modifier = Modifier.padding(10.dp)) {
            OutlinedButton(onClick = onToggleEnabled) {
                Text(if (enabled) "GPS-Test schließen" else "GPS-Test")
            }
            if (enabled) {
                Text(
                    if (hasStart) "Startpunkt gesetzt – zum Ändern Karte antippen"
                    else "Startpunkt auf der Karte antippen",
                    style = MaterialTheme.typography.labelSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("N" to 0f, "O" to 90f, "S" to 180f, "W" to 270f).forEach { (label, value) ->
                        OutlinedButton(
                            onClick = { onBearingChanged(value) },
                            enabled = !running
                        ) { Text(if (bearing == value) "[$label]" else label) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(onClick = { onSpeedChanged(0f) }, enabled = !running) {
                        Text(if (speed == 0f) "[Stillstand]" else "Stillstand")
                    }
                    OutlinedButton(onClick = { onSpeedChanged(8.33f) }, enabled = !running) {
                        Text(if (speed > 0f) "[30 km/h]" else "30 km/h")
                    }
                }
                Text("GPS-Genauigkeit", style = MaterialTheme.typography.labelSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(5f to "5 m", 80f to "80 m", 120f to "120 m").forEach { (value, label) ->
                        OutlinedButton(
                            onClick = { onAccuracyChanged(value) },
                            enabled = !running
                        ) {
                            Text(if (accuracy == value) "[$label]" else label)
                        }
                    }
                }
                Button(onClick = onToggleRunning, enabled = hasStart) {
                    Text(if (running) "Simulation stoppen" else "Simulation starten")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DriverProfileBottomSheet(
    driver: NearbyDriver,
    distanceLabel: String,
    onDismiss: () -> Unit,
    onWave: () -> Unit,
    onMessageRequest: () -> Unit,
    messageRequestInProgress: Boolean,
    onBlock: (() -> Unit)?,
    onReport: (() -> Unit)?
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp)
        ) {
            Text(
                text = driver.username,
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "Ungefähr $distanceLabel entfernt",
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "Bitte nur im Stillstand bedienen.",
                modifier = Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.labelMedium
            )
            Button(
                onClick = onWave,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp)
            ) {
                Text("Winken")
            }
            OutlinedButton(
                onClick = onMessageRequest,
                enabled = !messageRequestInProgress,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = if (onBlock == null && onReport == null) 24.dp else 0.dp)
            ) {
                Text(if (messageRequestInProgress) "Wird gesendet …" else "Nachrichtenanfrage")
            }
            if (onBlock != null || onReport != null) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 16.dp)
                ) {
                    if (onReport != null) TextButton(onClick = onReport) { Text("Melden") }
                    if (onBlock != null) TextButton(onClick = onBlock) { Text("Blockieren") }
                }
            }
        }
    }
}

private fun approximateDistanceLabel(location: Location, driver: NearbyDriver): String {
    val result = FloatArray(1)
    Location.distanceBetween(
        location.latitude,
        location.longitude,
        driver.position.latitude,
        driver.position.longitude,
        result
    )
    val meters = result[0].coerceAtLeast(0f)

    return if (meters < 1_000f) {
        val roundedMeters = ((meters / 50f).roundToInt() * 50).coerceAtLeast(50)
        "$roundedMeters m"
    } else {
        val roundedKilometers = (meters / 100f).roundToInt() / 10.0
        "$roundedKilometers km"
    }
}

private fun distanceLabel(meters: Int): String = if (meters < 1_000) {
    "$meters m"
} else {
    "${(meters / 100.0).roundToInt() / 10.0} km"
}

private fun Context.hasLocationPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun createCarMarkerIcons(context: Context): List<BitmapDescriptor> {
    MapsInitializer.initialize(context.applicationContext)
    val source = BitmapFactory.decodeResource(context.resources, R.drawable.nearby_driver_car)
    val markerSize = (56 * context.resources.displayMetrics.density).toInt()
    val scaled = Bitmap.createScaledBitmap(source, markerSize, markerSize, true)
    if (scaled !== source) source.recycle()

    val bodyHues = listOf(195f, 5f, 115f, 285f, 40f)
    return bodyHues.map { hue ->
        BitmapDescriptorFactory.fromBitmap(scaled.recolorBlueBody(hue))
    }.also {
        scaled.recycle()
    }
}

private fun Bitmap.recolorBlueBody(targetHue: Float): Bitmap {
    val colored = copy(Bitmap.Config.ARGB_8888, true)
    val pixels = IntArray(width * height)
    colored.getPixels(pixels, 0, width, 0, 0, width, height)
    val hsv = FloatArray(3)

    pixels.indices.forEach { index ->
        val pixel = pixels[index]
        if (Color.alpha(pixel) == 0) return@forEach

        Color.colorToHSV(pixel, hsv)
        val isBlueBody = hsv[0] in 175f..235f && hsv[1] > 0.35f
        if (isBlueBody) {
            hsv[0] = targetHue
            pixels[index] = Color.HSVToColor(Color.alpha(pixel), hsv)
        }
    }

    colored.setPixels(pixels, 0, width, 0, 0, width, height)
    return colored
}

private const val NEARBY_STALE_AFTER_MILLIS = 90_000L
