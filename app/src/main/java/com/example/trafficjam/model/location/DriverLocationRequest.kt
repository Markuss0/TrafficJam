package com.example.trafficjam.model.location

data class DriverLocationRequest(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val speedMetersPerSecond: Float? = null,
    val bearingDegrees: Float? = null,
    val motionState: String,
    val measuredAt: String
)
