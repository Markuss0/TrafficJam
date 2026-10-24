package com.example.trafficjam.service.location

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object DrivingModeController {
    private val mutableActive = MutableStateFlow(false)
    val active = mutableActive.asStateFlow()
    private val mutableLastDrivingAtMillis = MutableStateFlow<Long?>(null)
    /** Time of the last location sample classified as driving, or null when stationary. */
    val lastDrivingAtMillis = mutableLastDrivingAtMillis.asStateFlow()
    private val mutablePassengerMode = MutableStateFlow(false)
    /**
     * The user confirmed being a passenger, which unlocks typing while the car moves. Kept only in
     * memory so every app start begins in the safe "Ich fahre" mode.
     */
    val passengerMode = mutablePassengerMode.asStateFlow()

    fun setPassengerMode(enabled: Boolean) {
        mutablePassengerMode.value = enabled
    }

    fun start(context: Context) {
        ContextCompat.startForegroundService(
            context,
            Intent(context, DrivingLocationService::class.java)
                .setAction(DrivingLocationService.ACTION_START)
        )
    }

    fun stop(context: Context) {
        context.startService(
            Intent(context, DrivingLocationService::class.java)
                .setAction(DrivingLocationService.ACTION_STOP)
        )
    }

    internal fun setActive(active: Boolean) {
        mutableActive.value = active
    }

    fun reportMotion(motionState: DriverMotionState) {
        mutableLastDrivingAtMillis.value =
            if (motionState == DriverMotionState.DRIVING) System.currentTimeMillis() else null
    }
}
