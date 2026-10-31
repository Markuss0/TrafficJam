package com.example.trafficjam.service.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Online" = app open or "Online gehen" running; a standing driver must not drop to offline. */
class OnlineDefinitionTest {
    @Test
    fun standingDriverSendsBeforeTheServerShowsOffline() {
        assertTrue(DriverLocationPolicy.STATIONARY_UPLOAD_MILLIS < DriverLocationPolicy.SERVER_ONLINE_WINDOW_MILLIS)
        assertTrue(
            DriverLocationPolicy.STATIONARY_UPLOAD_MILLIS + DriverLocationPolicy.LOCATION_REQUEST_INTERVAL_MILLIS <
                DriverLocationPolicy.SERVER_ONLINE_WINDOW_MILLIS
        )
        // Without a minimum distance, positions keep arriving while the car stands still.
        assertEquals(0f, DriverLocationPolicy.LOCATION_REQUEST_MIN_DISTANCE_METERS)
    }

    @Test
    fun standingDriverKeepsSendingEveryMinute() {
        val policy = DriverLocationPolicy()
        assertTrue(policy.evaluate(sample(0), appVisible = true, visibilityEnabled = true).shouldUpload)
        assertFalse(policy.evaluate(sample(30_000), appVisible = true, visibilityEnabled = true).shouldUpload)
        assertTrue(policy.evaluate(sample(60_000), appVisible = true, visibilityEnabled = true).shouldUpload)
        assertTrue(policy.evaluate(sample(120_000), appVisible = true, visibilityEnabled = true).shouldUpload)
    }

    private fun sample(time: Long) = DriverLocationSample(47.0, 15.0, time, accuracyMeters = 10f, speedMetersPerSecond = 0f)
}
