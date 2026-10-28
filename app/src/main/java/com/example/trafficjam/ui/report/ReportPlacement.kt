package com.example.trafficjam.ui.report

import com.example.trafficjam.model.GeoPosition
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Same limit as the server: a report pin may be at most this far from the reporter. */
const val MAX_REPORT_PLACEMENT_METERS = 2_000.0

/** Closer than this, the report simply uses the reporter's own position. */
private const val OWN_POSITION_TOLERANCE_METERS = 50.0

fun placementDistanceMeters(a: GeoPosition, b: GeoPosition): Double {
    val radians = Math.PI / 180
    val dLat = (b.latitude - a.latitude) * radians
    val dLng = (b.longitude - a.longitude) * radians
    val h = sin(dLat / 2).pow(2) +
        cos(a.latitude * radians) * cos(b.latitude * radians) * sin(dLng / 2).pow(2)
    return 2 * 6_371_000 * asin(sqrt(h))
}

fun isPlacementAllowed(own: GeoPosition, pin: GeoPosition): Boolean =
    placementDistanceMeters(own, pin) <= MAX_REPORT_PLACEMENT_METERS

/** The place to send with the report, or null to use the own position. */
fun chosenReportPlace(own: GeoPosition, pin: GeoPosition): GeoPosition? =
    if (placementDistanceMeters(own, pin) < OWN_POSITION_TOLERANCE_METERS) null else pin
