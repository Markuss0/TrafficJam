package com.example.trafficjam.service.location

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object DrivingModeController {
    private val mutableActive = MutableStateFlow(false)
    val active = mutableActive.asStateFlow()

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
}
