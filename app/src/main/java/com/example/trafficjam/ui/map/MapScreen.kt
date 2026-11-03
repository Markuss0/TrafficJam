package com.example.trafficjam.ui.map

import com.example.trafficjam.ui.report.reportErrorMessage
import com.example.trafficjam.model.radio.radioChannelLabel
import androidx.compose.ui.res.stringResource
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.SnackbarResult
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.example.trafficjam.BuildConfig
import com.example.trafficjam.R
import com.example.trafficjam.model.auth.displayName
import com.example.trafficjam.model.GeoPosition
import com.example.trafficjam.model.NearbyDriver
import com.example.trafficjam.model.auth.UserProfile
import com.example.trafficjam.model.chat.ConversationSummary
import com.example.trafficjam.model.chat.MessageRequestSummary
import com.example.trafficjam.model.chat.ReportReason
import com.example.trafficjam.model.location.DriverLocationRequest
import com.example.trafficjam.model.report.TrafficReport
import com.example.trafficjam.model.report.TrafficReportType
import com.example.trafficjam.service.location.ChatInputPolicy
import com.example.trafficjam.ui.report.CreateReportSheet
import com.example.trafficjam.ui.report.MAX_REPORT_PLACEMENT_METERS
import com.example.trafficjam.ui.report.ReportDetailSheet
import com.example.trafficjam.ui.report.ReportPlacementPanel
import com.example.trafficjam.ui.report.chosenReportPlace
import com.example.trafficjam.ui.report.isPlacementAllowed
import com.example.trafficjam.ui.report.placementDistanceMeters
import androidx.compose.material3.AlertDialog
import com.example.trafficjam.service.location.DebugLocationSimulator
import com.example.trafficjam.service.location.DriverLocationPolicy
import com.example.trafficjam.service.location.DriverLocationSample
import com.example.trafficjam.service.location.DriverMotionState
import com.example.trafficjam.service.location.DrivingModeController
import com.example.trafficjam.service.location.SimulatedPosition
import com.example.trafficjam.service.simulation.DefaultNearbyDriverSimulator
import com.example.trafficjam.ui.chat.ChatOverview
import com.example.trafficjam.ui.chat.ConfirmBlockDialog
import com.example.trafficjam.ui.chat.ReportUserDialog
import com.example.trafficjam.model.jam.JamGroup
import com.example.trafficjam.ui.components.formatDistance
import com.example.trafficjam.ui.jam.JamSheet
import com.example.trafficjam.ui.jam.jamEstimate
import com.example.trafficjam.ui.jam.jamStats
import com.example.trafficjam.ui.jam.rememberJamPlace
import com.example.trafficjam.ui.jam.rememberJamName
import androidx.compose.foundation.shape.RoundedCornerShape
import com.google.android.gms.maps.model.JointType
import com.google.android.gms.maps.model.RoundCap
import com.google.maps.android.compose.Polyline
import com.example.trafficjam.ui.theme.TrafficJamTheme
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.Dash
import com.google.android.gms.maps.model.Gap
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun MapScreen(
    profile: UserProfile,
    modifier: Modifier = Modifier,
    overview: ChatOverview = ChatOverview(),
    contentPadding: PaddingValues = PaddingValues(),
    visibilityEnabled: Boolean = profile.visibilityEnabled,
    onLocationUpload: (suspend (DriverLocationRequest) -> Unit)? = null,
    onNearbyDriversLoad: (suspend () -> List<NearbyDriver>)? = null,
    onNearbyDriversChanged: (List<NearbyDriver>) -> Unit = {},
    onMessageRequestSend: (suspend (String) -> Unit)? = null,
    onAcceptRequest: (MessageRequestSummary) -> Unit = {},
    onRadiusChange: (Int) -> Unit = {},
    onOpenChat: (ConversationSummary) -> Unit = {},
    onStartGame: (ConversationSummary) -> Unit = {},
    onOpenProfile: () -> Unit = {},
    jamGroups: List<JamGroup> = emptyList(),
    onOpenJam: (JamGroup) -> Unit = {},
    onJoinJam: (JamGroup) -> Unit = {},
    drivingModeActive: Boolean = false,
    onStartDriving: (() -> Unit)? = null,
    onStopDriving: (() -> Unit)? = null,
    onBlockUser: (suspend (String) -> Unit)? = null,
    onReportUser: (suspend (String, ReportReason) -> Unit)? = null,
    trafficReports: List<TrafficReport> = emptyList(),
    pois: List<com.example.trafficjam.model.poi.Poi> = emptyList(),
    onCreateReport: (suspend (TrafficReportType, String?, GeoPosition?) -> TrafficReport)? = null,
    onOpenRadio: (() -> Unit)? = null,
    radioOn: Boolean = false,
    /** Own radio channel and sending, for the big talk button in the driving view. */
    radioChannel: String? = null,
    radioSending: Boolean = false,
    onTransmitRadio: ((com.example.trafficjam.service.voice.VoiceRecording) -> Unit)? = null,
    onUploadReportPhoto: (suspend (String, ByteArray) -> Unit)? = null,
    onLoadReportPhoto: (suspend (String) -> ByteArray)? = null,
    onVoteReport: (suspend (String, Boolean) -> Unit)? = null,
    onDeleteReport: (suspend (String) -> Unit)? = null,
    onReportAbuse: (suspend (String, ReportReason) -> Unit)? = null
) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val lifecycleOwner = activity as? LifecycleOwner
    val colors = TrafficJamTheme.colors
    var hasLocationPermission by remember {
        mutableStateOf(context.hasLocationPermission())
    }
    var permissionRequested by rememberSaveable { mutableStateOf(false) }
    var currentLocation by remember { mutableStateOf<Location?>(null) }
    // Location switched off in the phone settings: checked again whenever the app comes back.
    var locationEnabled by remember { mutableStateOf(context.isLocationEnabled()) }
    var cameraCentered by remember { mutableStateOf(false) }
    var mapLoaded by remember { mutableStateOf(false) }
    var selectedDriverId by rememberSaveable { mutableStateOf<String?>(null) }
    var isAppVisible by remember { mutableStateOf(lifecycleOwner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED) == true) }
    var uploadInProgress by remember { mutableStateOf(false) }
    var uploadErrorShown by remember { mutableStateOf(false) }
    var messageRequestTargetId by remember { mutableStateOf<String?>(null) }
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
    var onlyOnline by rememberSaveable { mutableStateOf(true) }
    var onlyStationary by rememberSaveable { mutableStateOf(false) }
    var onlyChats by rememberSaveable { mutableStateOf(false) }
    var selectedJamId by rememberSaveable { mutableStateOf<String?>(null) }
    var showReports by rememberSaveable { mutableStateOf(true) }
    var showFilters by remember { mutableStateOf(false) }
    var creatingReport by rememberSaveable { mutableStateOf(false) }
    // Choosing the report's place: the map moves under a fixed pin in the middle.
    var placingReport by rememberSaveable { mutableStateOf(false) }
    var reportPlace by remember { mutableStateOf<GeoPosition?>(null) }
    var selectedReportId by rememberSaveable { mutableStateOf<String?>(null) }
    // Places from OpenStreetMap: rest areas and truck parking shown by default, fuel stations on request.
    var showRestAreas by rememberSaveable { mutableStateOf(true) }
    var showTruckParking by rememberSaveable { mutableStateOf(true) }
    var showFuel by rememberSaveable { mutableStateOf(false) }
    // Google's traffic layer on the Google map (default off); the choice is kept on the phone.
    val mapPrefs = remember(context) { context.getSharedPreferences("trafficjam_map", Context.MODE_PRIVATE) }
    var showTraffic by remember { mutableStateOf(mapPrefs.getBoolean("traffic", false)) }
    var selectedPoiId by rememberSaveable { mutableStateOf<String?>(null) }
    var drivingLockShown by remember { mutableStateOf(false) }
    var abuseCandidate by remember { mutableStateOf<TrafficReport?>(null) }
    val lastDrivingAtMillis by DrivingModeController.lastDrivingAtMillis.collectAsState()
    val passengerMode by DrivingModeController.passengerMode.collectAsState()
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lastDrivingAtMillis) {
        while (isActive) {
            nowMillis = System.currentTimeMillis()
            delay(5_000L)
        }
    }
    // Reporting and voting follow the same rule as typing in chats.
    val canInteract = ChatInputPolicy.canType(passengerMode, lastDrivingAtMillis, nowMillis)
    // Driving view while the phone detects driving (not as a passenger): only big buttons.
    val drivingView = !canInteract
    var quickReporting by remember { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) onStartDriving?.invoke() }
    val toggleOnline: (() -> Unit)? = if (onStartDriving != null && onStopDriving != null) {
        {
            if (DrivingModeController.active.value) {
                onStopDriving()
            } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                onStartDriving()
            } else {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    } else null
    var radiusKm by remember(profile.nearbyRadiusMeters) {
        mutableFloatStateOf((profile.nearbyRadiusMeters / 1_000f).roundToInt().coerceIn(1, 50).toFloat())
    }
    val locationPolicy = remember { DriverLocationPolicy() }
    val latestVisibilityEnabled by rememberUpdatedState(visibilityEnabled)
    val latestAppVisible by rememberUpdatedState(isAppVisible)
    val latestUploadCallback by rememberUpdatedState(onLocationUpload)
    val latestNearbyCallback by rememberUpdatedState(onNearbyDriversLoad)
    val latestDebugModeEnabled by rememberUpdatedState(debugModeEnabled)
    val latestNearbyChanged by rememberUpdatedState(onNearbyDriversChanged)
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalContext.current.resources
    val coroutineScope = rememberCoroutineScope()
    val accuracyUnusable = (currentLocation?.accuracy ?: 0f) > 100f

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
                locationEnabled = context.isLocationEnabled()
            }
            if (event == Lifecycle.Event.ON_START) isAppVisible = true
            if (event == Lifecycle.Event.ON_STOP) isAppVisible = false
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose { lifecycleOwner?.lifecycle?.removeObserver(observer) }
    }

    DisposableEffect(hasLocationPermission, locationEnabled) {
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
                            snackbarHostState.showSnackbar(resources.getString(R.string.map_location_send_failed))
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
                    locationManager.requestLocationUpdates(
                        provider,
                        DriverLocationPolicy.LOCATION_REQUEST_INTERVAL_MILLIS,
                        DriverLocationPolicy.LOCATION_REQUEST_MIN_DISTANCE_METERS,
                        listener
                    )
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
    val allDrivers = if (onNearbyDriversLoad == null) simulatedDrivers else nearbyDrivers
    val jamMemberIds = jamGroups.flatMap { it.memberIds }.toSet()
    val displayedDrivers = allDrivers.filter { driver ->
        (!onlyOnline || driver.online) &&
            (!onlyStationary || driver.stationary || driver.id in jamMemberIds) &&
            (!onlyChats || overview.conversationWith(driver.id) != null)
    }
    val markerFactory = remember(context) { MapMarkerFactory(context) }
    val selectedDriver = allDrivers.firstOrNull { it.id == selectedDriverId }
    LaunchedEffect(allDrivers) { latestNearbyChanged(allDrivers) }

    LaunchedEffect(
        isAppVisible, visibilityEnabled, onNearbyDriversLoad, nearbyPausedForAccuracy, profile.nearbyRadiusMeters
    ) {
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
                    snackbarHostState.showSnackbar(resources.getString(R.string.map_nearby_load_failed))
                }
            }
            delay(10_000L)
        }
    }

    val density = LocalDensity.current
    fun fitRadius(location: Location, animated: Boolean = true) {
        val radiusMeters = radiusKm * 1_000.0
        val latitudeDelta = radiusMeters / METERS_PER_DEGREE
        val longitudeDelta = radiusMeters / (METERS_PER_DEGREE * cos(location.latitude * PI / 180))
        val bounds = LatLngBounds(
            LatLng(location.latitude - latitudeDelta, location.longitude - longitudeDelta),
            LatLng(location.latitude + latitudeDelta, location.longitude + longitudeDelta)
        )
        val update = CameraUpdateFactory.newLatLngBounds(bounds, with(density) { 48.dp.roundToPx() })
        // The first centering jumps directly: an animation can be cancelled by the map loading.
        if (!animated) {
            runCatching { cameraPositionState.move(update) }.onFailure {
                cameraPositionState.move(CameraUpdateFactory.newLatLngZoom(LatLng(location.latitude, location.longitude), 13f))
            }
            return
        }
        coroutineScope.launch { runCatching { cameraPositionState.animate(update) } }
    }

    fun startReportPlacement() {
        val location = currentLocation
        reportPlace = null
        if (location == null) {
            // Without a position the server answers "location required"; the sheet shows that.
            creatingReport = true
            return
        }
        placingReport = true
        coroutineScope.launch {
            runCatching {
                cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(LatLng(location.latitude, location.longitude), 15f))
            }
        }
    }

    LaunchedEffect(currentLocation, cameraCentered, mapLoaded) {
        val location = currentLocation ?: return@LaunchedEffect
        if (!cameraCentered && mapLoaded) {
            fitRadius(location, animated = false)
            cameraCentered = true
        }
    }

    val ownLatLng = currentLocation?.let { LatLng(it.latitude, it.longitude) }
    val pulse by rememberInfiniteTransition(label = "halo").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1_800, easing = LinearEasing), RepeatMode.Restart),
        label = "halo"
    )
    val darkMap = colors.isDark
    val mapStyle = remember(darkMap) {
        if (darkMap) MapStyleOptions.loadRawResourceStyle(context, R.raw.map_style_dark) else null
    }

    Box(modifier = modifier.fillMaxSize()) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            properties = MapProperties(isMyLocationEnabled = false, mapStyleOptions = mapStyle, isTrafficEnabled = showTraffic),
            uiSettings = MapUiSettings(
                myLocationButtonEnabled = false,
                zoomControlsEnabled = false,
                mapToolbarEnabled = false,
                compassEnabled = false
            ),
            onMapLoaded = { mapLoaded = true },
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
            if (ownLatLng != null) {
                if (placingReport) {
                    Circle(
                        center = ownLatLng,
                        radius = MAX_REPORT_PLACEMENT_METERS,
                        strokeColor = colors.warning,
                        strokeWidth = with(density) { 2.dp.toPx() },
                        fillColor = colors.warning.copy(alpha = 0.08f)
                    )
                }
                if (visibilityEnabled) {
                    val radiusMeters = radiusKm * 1_000.0
                    Circle(
                        center = ownLatLng,
                        radius = radiusMeters,
                        strokeColor = colors.accent,
                        strokeWidth = with(density) { 2.dp.toPx() },
                        strokePattern = listOf(Dash(30f), Gap(20f)),
                        fillColor = colors.accent.copy(alpha = 0.06f)
                    )
                    Marker(
                        state = rememberUpdatedMarkerState(
                            LatLng(ownLatLng.latitude + radiusMeters / METERS_PER_DEGREE, ownLatLng.longitude)
                        ),
                        icon = remember(radiusKm.toInt(), colors) {
                            markerFactory.label("${radiusKm.toInt()} km", colors.accent, colors.panel)
                        },
                        anchor = Offset(0.5f, 0.5f),
                        zIndex = 1f
                    )
                }
                val metersPerDp = 156_543.03 * cos(ownLatLng.latitude * PI / 180) /
                    2.0.pow(cameraPositionState.position.zoom.toDouble())
                Circle(
                    center = ownLatLng,
                    radius = metersPerDp * (10 + 22 * pulse),
                    strokeWidth = 0f,
                    fillColor = colors.accent.copy(alpha = 0.28f * (1f - pulse))
                )
                Marker(
                    state = rememberUpdatedMarkerState(ownLatLng),
                    icon = remember(colors) { markerFactory.ownPosition(colors.accent) },
                    anchor = Offset(0.5f, 0.5f),
                    zIndex = 3f,
                    title = resources.getString(R.string.common_you)
                )
            }
            jamGroups.forEach { group ->
                val points = group.path.mapNotNull { point ->
                    if (point.size == 2) LatLng(point[0], point[1]) else null
                }
                // Soft orange area around the jam, like a construction-site sign.
                val center = LatLng(group.centerLatitude, group.centerLongitude)
                Circle(
                    center = center,
                    radius = (group.lengthMeters / 2.0).coerceAtLeast(200.0),
                    strokeWidth = 0f,
                    fillColor = colors.warning.copy(alpha = 0.14f)
                )
                if (points.size >= 2) {
                    Polyline(
                        points = points,
                        color = colors.warning.copy(alpha = 0.6f),
                        width = with(density) { 8.dp.toPx() },
                        jointType = JointType.ROUND,
                        startCap = RoundCap(),
                        endCap = RoundCap()
                    )
                }
                Marker(
                    state = rememberUpdatedMarkerState(center),
                    icon = remember(group.memberCount, group.unreadCount, colors) {
                        val unread = if (group.unreadCount > 0) resources.getString(R.string.map_marker_new, group.unreadCount) else ""
                        markerFactory.label(
                            resources.getString(R.string.map_marker_jam, group.memberCount) + unread,
                            androidx.compose.ui.graphics.Color.White,
                            colors.warning
                        )
                    },
                    anchor = Offset(0.5f, 1.4f),
                    // Below drivers and reports so a tap on an overlapping marker opens that marker.
                    zIndex = 0.5f,
                    onClick = {
                        selectedJamId = group.id
                        true
                    }
                )
            }
            pois.forEach { poi ->
                val type = poi.type
                val visible = when (type) {
                    com.example.trafficjam.model.poi.PoiType.REST_AREA, com.example.trafficjam.model.poi.PoiType.SERVICES -> showRestAreas
                    com.example.trafficjam.model.poi.PoiType.TRUCK_PARKING -> showTruckParking
                    com.example.trafficjam.model.poi.PoiType.FUEL -> showFuel
                }
                if (visible) {
                    Marker(
                        state = rememberUpdatedMarkerState(LatLng(poi.latitude, poi.longitude)),
                        icon = remember(type, colors) { markerFactory.place(type.emoji, colors.panel, colors.line) },
                        anchor = Offset(0.5f, 0.5f),
                        // Below drivers, jams and reports.
                        zIndex = 0.3f,
                        onClick = {
                            selectedPoiId = poi.id
                            true
                        }
                    )
                }
            }
            if (showReports) {
                trafficReports.forEach { report ->
                    val type = report.reportType
                    Marker(
                        state = rememberUpdatedMarkerState(LatLng(report.latitude, report.longitude)),
                        icon = markerFactory.report(type.emoji, type.color, faded = !report.sameDirection),
                        anchor = Offset(0.5f, 1f),
                        zIndex = 3.5f,
                        onClick = {
                            selectedReportId = report.id
                            true
                        }
                    )
                }
            }
            displayedDrivers.forEach { driver ->
                val conversation = overview.conversationWith(driver.id)
                Marker(
                    state = rememberUpdatedMarkerState(
                        position = LatLng(driver.position.latitude, driver.position.longitude)
                    ),
                    // A small car pointing in the driving direction; red outline in a jam.
                    icon = markerFactory.car(
                        CarMarkerStyle(
                            online = driver.online,
                            inJam = driver.id in jamMemberIds,
                            hasChat = conversation != null,
                            unread = conversation?.unreadCount ?: 0,
                            body = colors.accent,
                            offline = colors.offline,
                            jam = colors.danger
                        )
                    ),
                    rotation = driver.bearingDegrees?.toFloat() ?: 0f,
                    flat = driver.bearingDegrees != null,
                    anchor = Offset(0.5f, 0.5f),
                    zIndex = if (driver.online) 2f else 1f,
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

        val onlineCount = allDrivers.count { it.online }
        if (!drivingView) Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            MapTopBar(
                title = "Traffic Jam",
                subtitle = if (!visibilityEnabled) stringResource(R.string.map_invisible)
                else stringResource(R.string.map_online_nearby, onlineCount),
                filterLabel = stringResource(R.string.map_filter_chip, radiusKm.toInt()),
                onFilterClick = { showFilters = true },
                ownUserId = profile.id,
                ownName = profile.displayName,
                ownVisible = visibilityEnabled,
                onAvatarClick = onOpenProfile
            )
            val accuracy = currentLocation?.accuracy ?: 0f
            val ownJam = jamGroups.firstOrNull { it.isMember }
            val nextJam = jamGroups.filter { !it.isMember }.minByOrNull { it.distanceMeters ?: Int.MAX_VALUE }
            when {
                !hasLocationPermission -> {
                    val permissionPermanentlyDenied = permissionRequested && activity != null &&
                        !ActivityCompat.shouldShowRequestPermissionRationale(
                            activity,
                            Manifest.permission.ACCESS_FINE_LOCATION
                        ) &&
                        !ActivityCompat.shouldShowRequestPermissionRationale(
                            activity,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    MapBanner(
                        title = stringResource(R.string.map_location_needed),
                        text = if (permissionPermanentlyDenied) stringResource(R.string.map_location_denied) else stringResource(R.string.map_location_missing),
                        tone = BannerTone.WARNING,
                        action = {
                            TextButton(onClick = {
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
                            }) { Text(stringResource(if (permissionPermanentlyDenied) R.string.map_settings else R.string.map_allow)) }
                        }
                    )
                }
                ownJam != null -> MapBanner(
                    title = stringResource(R.string.map_in_jam),
                    text = (rememberJamPlace(ownJam).let { place -> if (place.isEmpty()) jamStats(ownJam) else "$place\n${jamStats(ownJam)}" }) +
                        (jamEstimate(ownJam)?.let { "\n$it" } ?: ""),
                    tone = BannerTone.JAM,
                    action = {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = androidx.compose.ui.graphics.Color.White,
                            contentColor = colors.warning,
                            onClick = { onOpenJam(ownJam) }
                        ) {
                            Text(
                                stringResource(R.string.map_group_button),
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                )
                nearbyConnectionLost -> MapBanner(
                    title = stringResource(R.string.map_no_connection),
                    text = stringResource(R.string.map_no_connection_text),
                    tone = BannerTone.WARNING
                )
                accuracy > 100f -> MapBanner(
                    title = stringResource(R.string.map_location_too_inaccurate),
                    text = stringResource(R.string.map_location_too_inaccurate_text),
                    tone = BannerTone.WARNING
                )
                accuracy > 50f -> MapBanner(
                    title = stringResource(R.string.map_location_inaccurate),
                    text = stringResource(R.string.map_location_inaccurate_text),
                    tone = BannerTone.WARNING
                )
                // Only a jam nearby is worth a banner; a clear road keeps the map free.
                nextJam != null -> JamPill(
                    text = stringResource(R.string.map_jam_pill, rememberJamName(nextJam), nextJam.memberCount) +
                        (nextJam.distanceMeters?.let { stringResource(R.string.map_next_jam_distance, formatDistance(it)) } ?: ""),
                    onClick = { selectedJamId = nextJam.id }
                )
                else -> Unit
            }
        }

        if (placingReport) {
            val own = currentLocation?.let { GeoPosition(it.latitude, it.longitude) }
            val target = cameraPositionState.position.target
            val pin = GeoPosition(target.latitude, target.longitude)
            val allowed = own == null || isPlacementAllowed(own, pin)
            // The pin's tip marks the map center.
            Text("📍", fontSize = 44.sp, modifier = Modifier.align(Alignment.Center).offset(y = (-24).dp))
            ReportPlacementPanel(
                distanceMeters = own?.let { placementDistanceMeters(it, pin) },
                allowed = allowed,
                onCancel = { placingReport = false },
                onConfirm = {
                    reportPlace = own?.let { chosenReportPlace(it, pin) }
                    placingReport = false
                    if (canInteract) creatingReport = true else drivingLockShown = true
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(contentPadding)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }

        if (!placingReport && !drivingView) Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(contentPadding)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            SnackbarHost(hostState = snackbarHostState)
            Row(verticalAlignment = Alignment.Bottom) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                Spacer(Modifier.weight(1f))
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (onCreateReport != null) {
                        RoundMapButton(
                            icon = R.drawable.ic_report,
                            background = colors.warning,
                            tint = androidx.compose.ui.graphics.Color.White,
                            size = 56.dp,
                            contentDescription = stringResource(R.string.map_report_cd),
                            onClick = {
                                showReports = true
                                if (canInteract) startReportPlacement() else drivingLockShown = true
                            }
                        )
                    }
                    RoundMapButton(
                        icon = R.drawable.ic_my_location,
                        onClick = {
                            val location = currentLocation
                            when {
                                location != null -> fitRadius(location)
                                !locationEnabled -> coroutineScope.launch {
                                    val result = snackbarHostState.showSnackbar(
                                        resources.getString(R.string.map_location_off),
                                        actionLabel = resources.getString(R.string.map_location_turn_on)
                                    )
                                    if (result == SnackbarResult.ActionPerformed) {
                                        runCatching {
                                            context.startActivity(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                                        }
                                    }
                                }
                                else -> coroutineScope.launch {
                                    snackbarHostState.showSnackbar(resources.getString(R.string.map_location_searching))
                                }
                            }
                        }
                    )
                }
            }
            // Radio and "Online gehen" in one pill at the bottom; filters and radius sit in the top bar.
            MapBottomPill(
                radioOn = radioOn,
                onOpenRadio = onOpenRadio,
                online = drivingModeActive,
                onlineEnabled = drivingModeActive || (visibilityEnabled && hasLocationPermission),
                onToggleOnline = toggleOnline
            )
        }

        if (drivingView && !placingReport) {
            val aheadJam = jamGroups.firstOrNull { it.isMember }
                ?: jamGroups.minByOrNull { it.distanceMeters ?: Int.MAX_VALUE }
            DrivingTopCard(
                ahead = aheadJam?.let { stringResource(R.string.map_jam_pill, rememberJamName(it), it.memberCount) }
                    ?: stringResource(R.string.map_free_ride),
                aheadDistance = aheadJam?.let { jam ->
                    if (jam.isMember) stringResource(R.string.map_in_jam)
                    else jam.distanceMeters?.let { stringResource(R.string.driving_ahead_in, formatDistance(it)) }
                },
                radioLabel = radioChannel?.let { radioChannelLabel(resources, it) },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(contentPadding)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                SnackbarHost(hostState = snackbarHostState)
                // Test builds: the simulated drive can be stopped here (its controls are hidden).
                if (BuildConfig.DEBUG && debugModeEnabled) {
                    SmallMapButton(label = "GPS-Test aus", onClick = {
                        debugRunning = false
                        debugModeEnabled = false
                    })
                }
                DrivingControls(
                    radioOn = radioOn,
                    radioSending = radioSending,
                    onTransmit = onTransmitRadio,
                    onOpenRadio = onOpenRadio,
                    onReport = if (onCreateReport != null) ({ quickReporting = true }) else null,
                    online = drivingModeActive,
                    onToggleOnline = toggleOnline
                )
            }
        }
    }

    if (quickReporting && onCreateReport != null) {
        QuickReportSheet(
            onSend = { type ->
                quickReporting = false
                coroutineScope.launch {
                    val message = try {
                        onCreateReport(type, null, null)
                        resources.getString(R.string.report_sent, resources.getString(type.labelRes))
                    } catch (error: kotlinx.coroutines.CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        resources.getString(reportErrorMessage(error))
                    }
                    snackbarHostState.showSnackbar(message)
                }
            },
            onDismiss = { quickReporting = false }
        )
    }

    pois.firstOrNull { it.id == selectedPoiId }?.let { poi ->
        PoiSheet(poi = poi, onDismiss = { selectedPoiId = null })
    }

    if (showFilters) {
        FilterSheet(
            onlyOnline = onlyOnline,
            onlyStationary = onlyStationary,
            onlyChats = onlyChats,
            showReports = showReports,
            onToggleOnline = { onlyOnline = !onlyOnline },
            onToggleStationary = { onlyStationary = !onlyStationary },
            onToggleChats = { onlyChats = !onlyChats },
            onToggleReports = { showReports = !showReports },
            showRestAreas = showRestAreas,
            showTruckParking = showTruckParking,
            showFuel = showFuel,
            onToggleRestAreas = { showRestAreas = !showRestAreas },
            onToggleTruckParking = { showTruckParking = !showTruckParking },
            onToggleFuel = { showFuel = !showFuel },
            showTraffic = showTraffic,
            onToggleTraffic = {
                showTraffic = !showTraffic
                mapPrefs.edit().putBoolean("traffic", showTraffic).apply()
            },
            radiusKm = radiusKm,
            onlineCount = allDrivers.count { it.online },
            offlineCount = allDrivers.count { !it.online },
            onRadiusChange = { radiusKm = it.roundToInt().toFloat() },
            onRadiusChangeFinished = {
                onRadiusChange(radiusKm.toInt() * 1_000)
                currentLocation?.let(::fitRadius)
            },
            onDismiss = { showFilters = false }
        )
    }

    jamGroups.firstOrNull { it.id == selectedJamId }?.let { group ->
        JamSheet(
            group = group,
            onJoin = { selectedJamId = null; onJoinJam(group) },
            onOpen = { selectedJamId = null; onOpenJam(group) },
            onDismiss = { selectedJamId = null }
        )
    }

    if (creatingReport && onCreateReport != null) {
        val place = reportPlace
        val ownPosition = currentLocation?.let { GeoPosition(it.latitude, it.longitude) }
        CreateReportSheet(
            placeNote = if (place == null || ownPosition == null) {
                stringResource(R.string.report_place_own)
            } else {
                stringResource(R.string.report_place_chosen, formatDistance(placementDistanceMeters(ownPosition, place).toInt()))
            },
            onSend = { type, text, photo ->
                val report = onCreateReport(type, text, place)
                val upload = onUploadReportPhoto
                val photoFailed = photo != null && upload != null && runCatching { upload(report.id, photo) }.isFailure
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(
                        if (photoFailed) resources.getString(R.string.report_sent_photo_failed)
                        else resources.getString(R.string.report_sent, resources.getString(type.labelRes))
                    )
                }
            },
            onDismiss = {
                creatingReport = false
                reportPlace = null
            }
        )
    }

    trafficReports.firstOrNull { it.id == selectedReportId }?.let { report ->
        ReportDetailSheet(
            report = report,
            canInteract = canInteract,
            onLoadPhoto = onLoadReportPhoto,
            onVote = { stillThere ->
                val callback = onVoteReport ?: return@ReportDetailSheet
                coroutineScope.launch {
                    val message = try {
                        callback(report.id, stillThere)
                        resources.getString(if (stillThere) R.string.report_vote_still else R.string.report_vote_thanks)
                    } catch (error: kotlinx.coroutines.CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        resources.getString(R.string.report_vote_failed)
                    }
                    selectedReportId = null
                    snackbarHostState.showSnackbar(message)
                }
            },
            onDelete = {
                val callback = onDeleteReport ?: return@ReportDetailSheet
                coroutineScope.launch {
                    val message = try {
                        callback(report.id)
                        selectedReportId = null
                        resources.getString(R.string.report_deleted)
                    } catch (error: kotlinx.coroutines.CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        resources.getString(R.string.report_delete_failed)
                    }
                    snackbarHostState.showSnackbar(message)
                }
            },
            onReportAbuse = { abuseCandidate = report },
            onPassenger = { DrivingModeController.setPassengerMode(true) },
            onDismiss = { selectedReportId = null }
        )
    }

    if (drivingLockShown) {
        AlertDialog(
            onDismissRequest = { drivingLockShown = false },
            title = { Text(stringResource(R.string.driving_lock_title)) },
            text = { Text(stringResource(R.string.driving_lock_report_text)) },
            confirmButton = { TextButton(onClick = { drivingLockShown = false }) { Text(stringResource(R.string.common_ok)) } },
            dismissButton = {
                TextButton(onClick = {
                    drivingLockShown = false
                    DrivingModeController.setPassengerMode(true)
                    // A place chosen before stays; otherwise the pin starts at the own position.
                    if (reportPlace != null) creatingReport = true else startReportPlacement()
                }) { Text(stringResource(R.string.passenger_button)) }
            }
        )
    }

    abuseCandidate?.let { report ->
        ReportUserDialog(
            username = stringResource(R.string.report_abuse_title, report.reporterUsername),
            onDismiss = { abuseCandidate = null },
            onReport = { reason ->
                abuseCandidate = null
                val callback = onReportAbuse ?: return@ReportUserDialog
                coroutineScope.launch {
                    val message = try {
                        callback(report.id, reason)
                        selectedReportId = null
                        resources.getString(R.string.report_abuse_thanks)
                    } catch (error: kotlinx.coroutines.CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        resources.getString(R.string.common_send_failed)
                    }
                    snackbarHostState.showSnackbar(message)
                }
            }
        )
    }

    val driver = selectedDriver
    if (driver != null) {
        val conversation = overview.conversationWith(driver.id)
        val incoming = overview.incomingRequestFrom(driver.id)
        val contact = when {
            conversation != null -> DriverContact.ChatOpen(conversation.id)
            messageRequestTargetId == driver.id -> DriverContact.Sending
            overview.outgoingRequestTo(driver.id) != null -> DriverContact.RequestPending
            incoming != null -> DriverContact.RequestReceived(incoming.id)
            else -> DriverContact.None
        }
        DriverSheet(
            driver = driver,
            distanceMeters = driver.approximateDistanceMeters
                ?: currentLocation?.let { approximateDistanceMeters(it, driver) },
            contact = contact,
            onDismiss = { selectedDriverId = null },
            onSendRequest = {
                val callback = onMessageRequestSend ?: return@DriverSheet
                if (messageRequestTargetId != null) return@DriverSheet
                messageRequestTargetId = driver.id
                coroutineScope.launch {
                    try {
                        callback(driver.id)
                    } catch (_: Exception) {
                        snackbarHostState.showSnackbar(
                            resources.getString(R.string.chat_request_failed)
                        )
                    } finally {
                        messageRequestTargetId = null
                    }
                }
            },
            onAcceptRequest = { incoming?.let(onAcceptRequest); selectedDriverId = null },
            onOpenChat = { conversation?.let(onOpenChat); selectedDriverId = null },
            onStartGame = { conversation?.let(onStartGame); selectedDriverId = null },
            onBlock = onBlockUser?.let { { blockCandidate = driver } },
            onReport = onReportUser?.let { { reportCandidate = driver } }
        )
    }

    blockCandidate?.let { candidate ->
        ConfirmBlockDialog(
            username = candidate.username,
            onDismiss = { blockCandidate = null },
            onConfirm = {
                blockCandidate = null
                val callback = onBlockUser ?: return@ConfirmBlockDialog
                coroutineScope.launch {
                    try {
                        callback(candidate.id)
                        selectedDriverId = null
                        nearbyDrivers = nearbyDrivers.filterNot { it.id == candidate.id }
                        snackbarHostState.showSnackbar(resources.getString(R.string.user_blocked, candidate.username))
                    } catch (_: Exception) {
                        snackbarHostState.showSnackbar(resources.getString(R.string.block_failed))
                    }
                }
            }
        )
    }

    reportCandidate?.let { candidate ->
        ReportUserDialog(
            username = candidate.username,
            onDismiss = { reportCandidate = null },
            onReport = { reason ->
                reportCandidate = null
                val callback = onReportUser ?: return@ReportUserDialog
                coroutineScope.launch {
                    val message = try {
                        callback(candidate.id, reason)
                        resources.getString(R.string.report_user_thanks)
                    } catch (_: Exception) {
                        resources.getString(R.string.report_user_failed)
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

private fun approximateDistanceMeters(location: Location, driver: NearbyDriver): Int {
    val result = FloatArray(1)
    Location.distanceBetween(
        location.latitude,
        location.longitude,
        driver.position.latitude,
        driver.position.longitude,
        result
    )
    val meters = result[0].coerceAtLeast(0f)
    return if (meters < 1_000f) ((meters / 50f).roundToInt() * 50).coerceAtLeast(50)
    else (meters / 100f).roundToInt() * 100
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

private const val NEARBY_STALE_AFTER_MILLIS = 90_000L
private const val METERS_PER_DEGREE = 111_320.0

private fun Context.isLocationEnabled(): Boolean =
    runCatching {
        androidx.core.location.LocationManagerCompat.isLocationEnabled(getSystemService(LocationManager::class.java))
    }.getOrDefault(true)
