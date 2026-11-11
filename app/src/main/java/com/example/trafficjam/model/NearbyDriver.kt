package com.example.trafficjam.model

data class NearbyDriver(
    val id: String,
    val username: String,
    val position: GeoPosition,
    val approximateDistanceMeters: Int? = null,
    /** False when the driver was last seen more than 90 seconds ago. */
    val online: Boolean = true,
    /** True while the driver stands still (e.g. in a traffic jam). */
    val stationary: Boolean = false,
    /** Driving direction (0 = north), null while unknown or standing. */
    val bearingDegrees: Double? = null,
    val chatRequestsEnabled: Boolean = true,
    val car: String? = null,
    val plateDistrict: String? = null,
    val statusText: String? = null,
    /** "Ich spreche": ISO 639-1 codes. */
    val spokenLanguages: List<String> = emptyList(),
    /** "trusted", "warning" or null; from ten ratings on. */
    val ratingBadge: String? = null,
    /** "car", "truck" or "motorcycle". */
    val vehicleType: String = "car"
)
