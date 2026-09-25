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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import com.example.trafficjam.model.GeoPosition
import com.example.trafficjam.model.NearbyDriver
import com.example.trafficjam.model.location.DriverLocationRequest
import com.example.trafficjam.service.location.DriverLocationPolicy
import com.example.trafficjam.service.location.DriverLocationSample
import com.example.trafficjam.service.location.DriverMotionState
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
    onNearbyDriversLoad: (suspend () -> List<NearbyDriver>)? = null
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
    var nearbyDrivers by remember { mutableStateOf<List<NearbyDriver>>(emptyList()) }
    var nearbyErrorShown by remember { mutableStateOf(false) }
    val locationPolicy = remember { DriverLocationPolicy() }
    val latestVisibilityEnabled by rememberUpdatedState(visibilityEnabled)
    val latestAppVisible by rememberUpdatedState(isAppVisible)
    val latestUploadCallback by rememberUpdatedState(onLocationUpload)
    val latestNearbyCallback by rememberUpdatedState(onNearbyDriversLoad)
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        permissionRequested = true
        hasLocationPermission = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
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

    LaunchedEffect(isAppVisible, visibilityEnabled, onNearbyDriversLoad) {
        if (!isAppVisible || !visibilityEnabled || onNearbyDriversLoad == null) {
            if (!visibilityEnabled) nearbyDrivers = emptyList()
            return@LaunchedEffect
        }
        while (isActive) {
            try {
                nearbyDrivers = latestNearbyCallback?.invoke().orEmpty()
                nearbyErrorShown = false
            } catch (_: Exception) {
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
            properties = MapProperties(isMyLocationEnabled = hasLocationPermission),
            uiSettings = MapUiSettings(myLocationButtonEnabled = hasLocationPermission)
        ) {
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

            Card(modifier = Modifier.padding(16.dp)) {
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
                selectedDriverId = null
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(
                        "Nachrichtenanfrage an ${selectedDriver.username} wurde simuliert."
                    )
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DriverProfileBottomSheet(
    driver: NearbyDriver,
    distanceLabel: String,
    onDismiss: () -> Unit,
    onWave: () -> Unit,
    onMessageRequest: () -> Unit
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
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 24.dp)
            ) {
                Text("Nachrichtenanfrage")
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
