package com.example.trafficjam.service.location

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

enum class DriverMotionState { STATIONARY, DRIVING }

data class DriverLocationSample(
    val latitude: Double,
    val longitude: Double,
    val timestampMillis: Long,
    val accuracyMeters: Float,
    val speedMetersPerSecond: Float? = null,
    val bearingDegrees: Float? = null
)

data class DriverLocationDecision(
    val accepted: Boolean,
    val motionState: DriverMotionState,
    val shouldUpload: Boolean,
    val stabilizedBearingDegrees: Float? = null
)

class DriverLocationPolicy {
    private var motionState = DriverMotionState.STATIONARY
    private var previousAccepted: DriverLocationSample? = null
    private var lastUploaded: DriverLocationSample? = null
    private var lowSpeedSinceMillis: Long? = null
    /** First fast, accurate sample while standing; driving starts only with a second one. */
    private var startCandidate: DriverLocationSample? = null
    private val bearingEstimator = StableBearingEstimator()

    fun evaluate(sample: DriverLocationSample, appVisible: Boolean, visibilityEnabled: Boolean): DriverLocationDecision {
        if (sample.accuracyMeters > MAX_ACCURACY_METERS || sample.accuracyMeters < 0f) {
            return DriverLocationDecision(false, motionState, false)
        }
        val previousState = motionState
        val speed = reliableSpeed(sample, previousAccepted)
        motionState = when (motionState) {
            DriverMotionState.STATIONARY -> startDrivingState(sample, speed)
            DriverMotionState.DRIVING -> updateDrivingState(sample, speed)
        }
        previousAccepted = sample
        val stableBearing = if (
            motionState == DriverMotionState.DRIVING &&
            sample.accuracyMeters <= MAX_BEARING_ACCURACY_METERS
        ) {
            bearingEstimator.add(sample)
        } else {
            bearingEstimator.reset()
            null
        }
        val uploadSample = sample.copy(bearingDegrees = stableBearing)
        if (!appVisible || !visibilityEnabled) {
            return DriverLocationDecision(true, motionState, false, stableBearing)
        }

        val upload = lastUploaded?.let { previousUpload ->
            val elapsed = sample.timestampMillis - previousUpload.timestampMillis
            val moved = distanceMeters(previousUpload, sample)
            val directionChanged = bearingDifference(previousUpload.bearingDegrees, stableBearing) >= 20f
            previousState != motionState || when (motionState) {
                DriverMotionState.DRIVING -> elapsed >= 10_000L || moved >= 25.0 || directionChanged
                DriverMotionState.STATIONARY -> elapsed >= STATIONARY_UPLOAD_MILLIS
            }
        } ?: true
        if (upload) lastUploaded = uploadSample
        return DriverLocationDecision(true, motionState, upload, stableBearing)
    }

    /**
     * Driving starts only after two accurate samples of at least 15 km/h within 30 seconds, so a
     * position jumping around while standing (e.g. indoors) does not switch on the driving view.
     */
    private fun startDrivingState(sample: DriverLocationSample, speed: Double): DriverMotionState {
        val fast = speed >= START_DRIVING_METERS_PER_SECOND && sample.accuracyMeters <= MAX_START_ACCURACY_METERS
        if (!fast) {
            startCandidate = null
            return DriverMotionState.STATIONARY
        }
        val candidate = startCandidate
        if (candidate != null && sample.timestampMillis - candidate.timestampMillis in 1..START_WINDOW_MILLIS) {
            startCandidate = null
            // The first fast sample also counts for the driving direction.
            if (candidate.accuracyMeters <= MAX_BEARING_ACCURACY_METERS) bearingEstimator.add(candidate)
            return DriverMotionState.DRIVING
        }
        startCandidate = sample
        return DriverMotionState.STATIONARY
    }

    private fun updateDrivingState(sample: DriverLocationSample, speed: Double): DriverMotionState {
        if (speed >= 1.0) {
            lowSpeedSinceMillis = null
            return DriverMotionState.DRIVING
        }
        val since = lowSpeedSinceMillis ?: sample.timestampMillis.also { lowSpeedSinceMillis = it }
        return if (sample.timestampMillis - since >= 30_000L) {
            lowSpeedSinceMillis = null
            DriverMotionState.STATIONARY
        } else DriverMotionState.DRIVING
    }

    private fun reliableSpeed(current: DriverLocationSample, previous: DriverLocationSample?): Double {
        current.speedMetersPerSecond?.takeIf { it >= 0f }?.let { return it.toDouble() }
        if (previous == null) return 0.0
        val seconds = (current.timestampMillis - previous.timestampMillis) / 1_000.0
        val distance = distanceMeters(previous, current)
        // A jump smaller than both positions' uncertainty is GPS noise, not movement.
        if (distance <= current.accuracyMeters + previous.accuracyMeters) return 0.0
        return if (seconds > 0) distance / seconds else 0.0
    }

    companion object {
        const val MAX_ACCURACY_METERS = 100f
        const val MAX_BEARING_ACCURACY_METERS = 25f
        /** About 15 km/h, measured twice within [START_WINDOW_MILLIS] with good accuracy. */
        const val START_DRIVING_METERS_PER_SECOND = 4.2
        const val MAX_START_ACCURACY_METERS = 30f
        const val START_WINDOW_MILLIS = 30_000L
        /**
         * "Online" means: the app is open, or "Online gehen" runs in the background. The server shows
         * a driver as online while the last position is younger than [SERVER_ONLINE_WINDOW_MILLIS]
         * (backend/src/auth/service.ts), so a standing driver must still send within that time.
         */
        const val STATIONARY_UPLOAD_MILLIS = 60_000L
        const val SERVER_ONLINE_WINDOW_MILLIS = 90_000L
        /** No minimum distance: positions keep arriving while standing still, so the driver stays online. */
        const val LOCATION_REQUEST_INTERVAL_MILLIS = 5_000L
        const val LOCATION_REQUEST_MIN_DISTANCE_METERS = 0f
    }
}

internal class StableBearingEstimator(
    private val maximumSamples: Int = 5,
    private val maximumAgeMillis: Long = 30_000L
) {
    private val samples = ArrayDeque<DriverLocationSample>()
    private var lastStableBearing: Float? = null

    fun add(sample: DriverLocationSample): Float? {
        samples.addLast(sample)
        while (samples.size > maximumSamples ||
            sample.timestampMillis - samples.first().timestampMillis > maximumAgeMillis
        ) {
            samples.removeFirst()
        }

        var x = 0.0
        var y = 0.0
        var totalWeight = 0.0
        samples.zipWithNext().forEach { (first, second) ->
            val distance = distanceMeters(first, second)
            val minimumReliableMovement = max(
                MINIMUM_MOVEMENT_METERS,
                (first.accuracyMeters + second.accuracyMeters) / 2.0
            )
            if (distance >= minimumReliableMovement) {
                val radians = Math.toRadians(initialBearingDegrees(first, second))
                x += sin(radians) * distance
                y += cos(radians) * distance
                totalWeight += distance
            }
        }

        if (totalWeight > 0.0) {
            lastStableBearing = ((Math.toDegrees(atan2(x, y)) + 360.0) % 360.0).toFloat()
        }
        return lastStableBearing
    }

    fun reset() {
        samples.clear()
        lastStableBearing = null
    }

    companion object {
        private const val MINIMUM_MOVEMENT_METERS = 8.0
    }
}

private fun distanceMeters(first: DriverLocationSample, second: DriverLocationSample): Double {
    val radius = 6_371_000.0
    val latitudeDelta = Math.toRadians(second.latitude - first.latitude)
    val longitudeDelta = Math.toRadians(second.longitude - first.longitude)
    val firstLatitude = Math.toRadians(first.latitude)
    val secondLatitude = Math.toRadians(second.latitude)
    val a = sin(latitudeDelta / 2) * sin(latitudeDelta / 2) +
        cos(firstLatitude) * cos(secondLatitude) * sin(longitudeDelta / 2) * sin(longitudeDelta / 2)
    return radius * 2 * atan2(sqrt(a), sqrt(1 - a))
}

private fun bearingDifference(first: Float?, second: Float?): Float {
    if (first == null || second == null) return 0f
    val difference = kotlin.math.abs(first - second) % 360f
    return minOf(difference, 360f - difference)
}

private fun initialBearingDegrees(first: DriverLocationSample, second: DriverLocationSample): Double {
    val firstLatitude = Math.toRadians(first.latitude)
    val secondLatitude = Math.toRadians(second.latitude)
    val longitudeDelta = Math.toRadians(second.longitude - first.longitude)
    val x = sin(longitudeDelta) * cos(secondLatitude)
    val y = cos(firstLatitude) * sin(secondLatitude) -
        sin(firstLatitude) * cos(secondLatitude) * cos(longitudeDelta)
    return (Math.toDegrees(atan2(x, y)) + 360.0) % 360.0
}
