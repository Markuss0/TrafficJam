package com.example.trafficjam.service.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class DriverLocationPolicyTest {
    @Test fun `starts driving at two meters per second`() {
        val decision = DriverLocationPolicy().evaluate(sample(0, 2f), true, true)
        assertEquals(DriverMotionState.DRIVING, decision.motionState)
        assertTrue(decision.shouldUpload)
    }

    @Test fun `requires thirty seconds below one meter per second before stopping`() {
        val policy = DriverLocationPolicy()
        policy.evaluate(sample(0, 3f), true, true)
        assertEquals(DriverMotionState.DRIVING, policy.evaluate(sample(10_000, 0f), true, true).motionState)
        assertEquals(DriverMotionState.DRIVING, policy.evaluate(sample(39_000, 0f), true, true).motionState)
        assertEquals(DriverMotionState.STATIONARY, policy.evaluate(sample(40_000, 0f), true, true).motionState)
    }

    @Test fun `uses ten seconds while driving and sixty while stationary`() {
        val driving = DriverLocationPolicy()
        assertTrue(driving.evaluate(sample(0, 3f), true, true).shouldUpload)
        assertFalse(driving.evaluate(sample(9_000, 3f), true, true).shouldUpload)
        assertTrue(driving.evaluate(sample(10_000, 3f), true, true).shouldUpload)
        val stationary = DriverLocationPolicy()
        assertTrue(stationary.evaluate(sample(0), true, true).shouldUpload)
        assertFalse(stationary.evaluate(sample(59_000), true, true).shouldUpload)
        assertTrue(stationary.evaluate(sample(60_000), true, true).shouldUpload)
    }

    @Test fun `rejects inaccurate and suppresses hidden updates`() {
        val inaccurate = DriverLocationPolicy().evaluate(sample(0, accuracy = 101f), true, true)
        assertFalse(inaccurate.accepted)
        assertFalse(inaccurate.shouldUpload)
        assertFalse(DriverLocationPolicy().evaluate(sample(0), false, true).shouldUpload)
        assertFalse(DriverLocationPolicy().evaluate(sample(0), true, false).shouldUpload)
    }

    @Test fun `stabilizes bearing from several gps positions`() {
        val policy = DriverLocationPolicy()
        val bearings = (0..4).map { index ->
            policy.evaluate(
                movingSample(
                    time = index * 5_000L,
                    longitude = 16.37 + index * 0.0002
                ),
                appVisible = true,
                visibilityEnabled = true
            ).stabilizedBearingDegrees
        }

        assertNull(bearings.first())
        bearings.drop(1).forEach { bearing ->
            assertTrue("Expected eastbound bearing but was $bearing", bearing != null && bearing in 85f..95f)
        }
    }

    @Test fun `ignores movement smaller than gps uncertainty`() {
        val policy = DriverLocationPolicy()
        policy.evaluate(movingSample(0, 16.37, accuracy = 20f), true, true)
        val decision = policy.evaluate(movingSample(5_000, 16.37005, accuracy = 20f), true, true)

        assertNull(decision.stabilizedBearingDegrees)
    }

    @Test fun `accepts coarse position but disables its bearing`() {
        val policy = DriverLocationPolicy()
        val first = movingSample(0, 16.37)
        val second = movingSample(5_000, 16.3702)
        policy.evaluate(first, true, true)
        assertTrue(policy.evaluate(second, true, true).stabilizedBearingDegrees != null)

        val coarse = policy.evaluate(
            movingSample(10_000, 16.3704, accuracy = 35f),
            true,
            true
        )

        assertTrue(coarse.accepted)
        assertNull(coarse.stabilizedBearingDegrees)
    }

    @Test fun `accepts position up to one hundred meters without bearing`() {
        val decision = DriverLocationPolicy().evaluate(
            movingSample(0, 16.37, accuracy = 80f),
            true,
            true
        )

        assertTrue(decision.accepted)
        assertTrue(decision.shouldUpload)
        assertNull(decision.stabilizedBearingDegrees)
    }

    @Test fun `clears stabilized bearing after stopping`() {
        val policy = DriverLocationPolicy()
        policy.evaluate(movingSample(0, 16.37), true, true)
        assertTrue(
            policy.evaluate(movingSample(5_000, 16.3702), true, true)
                .stabilizedBearingDegrees != null
        )
        policy.evaluate(sample(10_000, 0f), true, true)
        policy.evaluate(sample(40_000, 0f), true, true)
        val stopped = policy.evaluate(sample(41_000, 0f), true, true)

        assertEquals(DriverMotionState.STATIONARY, stopped.motionState)
        assertNull(stopped.stabilizedBearingDegrees)
    }

    private fun sample(time: Long, speed: Float = 0f, accuracy: Float = 5f) =
        DriverLocationSample(48.2, 16.37, time, accuracy, speed)

    private fun movingSample(time: Long, longitude: Double, accuracy: Float = 5f) =
        DriverLocationSample(48.2, longitude, time, accuracy, speedMetersPerSecond = 8f)
}
