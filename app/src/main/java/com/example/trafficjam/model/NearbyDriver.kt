package com.example.trafficjam.model

data class NearbyDriver(
    val id: String,
    val username: String,
    val position: GeoPosition,
    val approximateDistanceMeters: Int? = null
)
