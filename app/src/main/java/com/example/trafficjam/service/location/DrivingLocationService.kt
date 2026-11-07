package com.example.trafficjam.service.location

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.IBinder
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import com.example.trafficjam.BuildConfig
import com.example.trafficjam.MainActivity
import com.example.trafficjam.R
import com.example.trafficjam.model.location.DriverLocationRequest
import com.example.trafficjam.service.api.AuthApiClient
import com.example.trafficjam.service.auth.AuthRepository
import com.example.trafficjam.service.auth.EncryptedSessionStore
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class DrivingLocationService : Service(), LocationListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val locationPolicy = DriverLocationPolicy()
    private val repository by lazy {
        AuthRepository(
            AuthApiClient.create(BuildConfig.API_BASE_URL),
            EncryptedSessionStore(applicationContext)
        )
    }
    private val locationManager by lazy { getSystemService(LOCATION_SERVICE) as LocationManager }
    private var lastDrivingAtMillis = 0L
    private var uploadJob: Job? = null
    private var started = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopDriving(removeServerLocation = true)
            return START_NOT_STICKY
        }
        if (!hasLocationPermission()) {
            stopDriving(removeServerLocation = false)
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID, createNotification())
        if (started) return START_NOT_STICKY
        started = true
        DrivingModeController.setActive(true)
        lastDrivingAtMillis = System.currentTimeMillis()
        requestLocationUpdates()
        startAutoStopMonitor()
        return START_NOT_STICKY
    }

    override fun onLocationChanged(location: Location) {
        JamAheadMonitor.onLocation(applicationContext, location)
        val timestamp = location.time.takeIf { it > 0 } ?: System.currentTimeMillis()
        val sample = DriverLocationSample(
            latitude = location.latitude,
            longitude = location.longitude,
            timestampMillis = timestamp,
            accuracyMeters = location.accuracy.takeIf { location.hasAccuracy() } ?: 100f,
            speedMetersPerSecond = location.speed.takeIf { location.hasSpeed() },
            bearingDegrees = location.bearing.takeIf { location.hasBearing() }
        )
        val decision = locationPolicy.evaluate(sample, appVisible = true, visibilityEnabled = true)
        if (!decision.accepted) return
        DrivingModeController.reportMotion(decision.motionState)
        if (decision.motionState == DriverMotionState.DRIVING) {
            lastDrivingAtMillis = System.currentTimeMillis()
        }
        if (!decision.shouldUpload || uploadJob?.isActive == true) return
        uploadJob = scope.launch {
            runCatching {
                repository.updateLocation(
                    DriverLocationRequest(
                        latitude = sample.latitude,
                        longitude = sample.longitude,
                        accuracyMeters = sample.accuracyMeters,
                        speedMetersPerSecond = sample.speedMetersPerSecond,
                        bearingDegrees = decision.stabilizedBearingDegrees,
                        motionState = if (decision.motionState == DriverMotionState.DRIVING) "driving" else "stationary",
                        measuredAt = Instant.ofEpochMilli(timestamp).toString()
                    )
                )
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        runCatching { locationManager.removeUpdates(this) }
        DrivingModeController.setActive(false)
        started = false
        scope.cancel()
        super.onDestroy()
    }

    private fun requestLocationUpdates() {
        runCatching {
            listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                .filter(locationManager::isProviderEnabled)
                .forEach {
                    locationManager.requestLocationUpdates(
                        it,
                        DriverLocationPolicy.LOCATION_REQUEST_INTERVAL_MILLIS,
                        DriverLocationPolicy.LOCATION_REQUEST_MIN_DISTANCE_METERS,
                        this
                    )
                }
        }.onFailure { stopDriving(removeServerLocation = false) }
    }

    private fun startAutoStopMonitor() {
        scope.launch {
            while (isActive) {
                delay(60_000L)
                if (System.currentTimeMillis() - lastDrivingAtMillis >= AUTO_STOP_AFTER_MILLIS) {
                    stopDriving(removeServerLocation = true)
                    break
                }
            }
        }
    }

    private fun stopDriving(removeServerLocation: Boolean) {
        runCatching { locationManager.removeUpdates(this) }
        DrivingModeController.setActive(false)
        if (removeServerLocation) {
            scope.launch {
                runCatching { repository.deleteLocation() }
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        } else {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.drive_channel),
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = getString(R.string.drive_channel_description) }
        )
    }

    private fun createNotification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setContentTitle(getString(R.string.drive_notification_title))
        .setContentText(getString(R.string.drive_notification_text))
        .setOngoing(true)
        .setContentIntent(
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .addAction(
            0,
            getString(R.string.map_stop_driving),
            PendingIntent.getService(
                this,
                1,
                Intent(this, DrivingLocationService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .build()

    private fun hasLocationPermission(): Boolean =
        ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val ACTION_START = "com.example.trafficjam.action.START_DRIVING"
        const val ACTION_STOP = "com.example.trafficjam.action.STOP_DRIVING"
        private const val CHANNEL_ID = "active_driving"
        private const val NOTIFICATION_ID = 1001
        private const val AUTO_STOP_AFTER_MILLIS = 20 * 60 * 1_000L
    }
}
