package com.example.trafficjam.service.location

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class SimulatedPosition(val latitude: Double, val longitude: Double)

class DebugLocationSimulator(
    private val start: SimulatedPosition,
    private val bearingDegrees: Float,
    private val speedMetersPerSecond: Float
) {
    fun positionAfter(elapsedMillis: Long): SimulatedPosition {
        if (speedMetersPerSecond <= 0f || elapsedMillis <= 0L) return start
        val angularDistance = speedMetersPerSecond * (elapsedMillis / 1_000.0) / EARTH_RADIUS_METERS
        val bearing = Math.toRadians(bearingDegrees.toDouble())
        val latitude = Math.toRadians(start.latitude)
        val longitude = Math.toRadians(start.longitude)
        val nextLatitude = asin(
            sin(latitude) * cos(angularDistance) +
                cos(latitude) * sin(angularDistance) * cos(bearing)
        )
        val nextLongitude = longitude + atan2(
            sin(bearing) * sin(angularDistance) * cos(latitude),
            cos(angularDistance) - sin(latitude) * sin(nextLatitude)
        )
        return SimulatedPosition(
            latitude = Math.toDegrees(nextLatitude),
            longitude = ((Math.toDegrees(nextLongitude) + 540.0) % 360.0) - 180.0
        )
    }

    companion object {
        private const val EARTH_RADIUS_METERS = 6_371_000.0
    }
}
