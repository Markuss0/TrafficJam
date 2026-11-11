package com.example.trafficjam.model.location

import com.example.trafficjam.model.GeoPosition
import com.example.trafficjam.model.NearbyDriver

data class NearbyDriversResponse(
    val drivers: List<NearbyDriverDto>
)

data class NearbyDriverDto(
    val id: String,
    val username: String,
    val latitude: Double,
    val longitude: Double,
    val approximateDistanceMeters: Int,
    val bearingDegrees: Double?,
    val motionState: String,
    val online: Boolean? = null,
    val chatRequestsEnabled: Boolean? = null,
    val car: String? = null,
    val plateDistrict: String? = null,
    val statusText: String? = null,
    val spokenLanguages: List<String>? = null,
    val ratingBadge: String? = null,
    val vehicleType: String? = null,
    val updatedAt: String
) {
    fun toNearbyDriver(): NearbyDriver = NearbyDriver(
        id = id,
        username = username,
        position = GeoPosition(latitude, longitude),
        approximateDistanceMeters = approximateDistanceMeters,
        online = online ?: true,
        stationary = motionState == "stationary",
        bearingDegrees = bearingDegrees,
        chatRequestsEnabled = chatRequestsEnabled ?: true,
        car = car,
        plateDistrict = plateDistrict,
        statusText = statusText,
        spokenLanguages = spokenLanguages.orEmpty(),
        ratingBadge = ratingBadge,
        vehicleType = vehicleType ?: "car"
    )
}
