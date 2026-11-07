package com.example.trafficjam.service.location

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** A known jam or jam report: positions along it and the direction its traffic is heading. */
data class JamAheadTarget(val id: String, val points: List<Pair<Double, Double>>, val bearingDegrees: Double?)

data class JamAheadWarning(val targetIds: Set<String>, val distanceMeters: Int)

/**
 * Warns a fast driver about the end of a jam ahead. There is no road matching: "on the same road"
 * means going the same way with the jam straight ahead, so a jam without a known direction is left
 * out rather than warning oncoming traffic.
 */
object JamAhead {
    const val MIN_SPEED_METERS_PER_SECOND = 60f / 3.6f
    private const val WARN_WITHIN_METERS = 2_000.0
    /** Closer than this the warning would come too late to help. */
    private const val MIN_DISTANCE_METERS = 150.0
    private const val MAX_DIRECTION_DIFFERENCE = 45.0
    private const val MAX_AHEAD_ANGLE = 30.0

    fun find(
        latitude: Double,
        longitude: Double,
        speedMetersPerSecond: Float,
        bearingDegrees: Double,
        targets: List<JamAheadTarget>
    ): JamAheadWarning? {
        if (speedMetersPerSecond <= MIN_SPEED_METERS_PER_SECOND) return null
        val ahead = targets.mapNotNull { target ->
            val direction = target.bearingDegrees ?: return@mapNotNull null
            if (angleDifference(direction, bearingDegrees) > MAX_DIRECTION_DIFFERENCE) return@mapNotNull null
            val nearest = target.points
                .filter { (lat, lon) -> angleDifference(bearingBetween(latitude, longitude, lat, lon), bearingDegrees) <= MAX_AHEAD_ANGLE }
                .minOfOrNull { (lat, lon) -> distanceMeters(latitude, longitude, lat, lon) }
                ?: return@mapNotNull null
            target.id to nearest
        }.filter { (_, distance) -> distance in MIN_DISTANCE_METERS..WARN_WITHIN_METERS }
        val closest = ahead.minOfOrNull { (_, distance) -> distance } ?: return null
        return JamAheadWarning(ahead.map { it.first }.toSet(), roundToHundred(closest))
    }

    private fun roundToHundred(meters: Double): Int = (meters / 100).roundToInt() * 100

    internal fun angleDifference(a: Double, b: Double): Double {
        val difference = abs(a - b) % 360
        return if (difference > 180) 360 - difference else difference
    }

    internal fun bearingBetween(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double): Double {
        val from = Math.toRadians(fromLat)
        val to = Math.toRadians(toLat)
        val delta = Math.toRadians(toLon - fromLon)
        val y = sin(delta) * cos(to)
        val x = cos(from) * sin(to) - sin(from) * cos(to) * cos(delta)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    internal fun distanceMeters(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double): Double {
        val dLat = Math.toRadians(toLat - fromLat)
        val dLon = Math.toRadians(toLon - fromLon)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(fromLat)) * cos(Math.toRadians(toLat)) * sin(dLon / 2).pow(2)
        return 2 * EARTH_RADIUS_METERS * asin(sqrt(a))
    }

    private const val EARTH_RADIUS_METERS = 6_371_000.0
}

/** Remembers what was already announced: a jam warns only once, also when it is reported several times. */
class JamAheadTracker {
    private val warned = mutableSetOf<String>()

    fun check(
        latitude: Double,
        longitude: Double,
        speedMetersPerSecond: Float,
        bearingDegrees: Double,
        targets: List<JamAheadTarget>
    ): JamAheadWarning? {
        val warning = JamAhead.find(
            latitude, longitude, speedMetersPerSecond, bearingDegrees,
            targets.filter { it.id !in warned }
        ) ?: return null
        warned += warning.targetIds
        return warning
    }
}
