package com.example.trafficjam.service.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class DriverLocationPolicyTest {
    @Test fun `starts driving after two accurate samples of fifteen km per hour`() {
        val policy = DriverLocationPolicy()
        assertEquals(DriverMotionState.STATIONARY, policy.evaluate(sample(0, 5f), true, true).motionState)
        val decision = policy.evaluate(sample(5_000, 5f), true, true)
        assertEquals(DriverMotionState.DRIVING, decision.motionState)
        assertTrue(decision.shouldUpload)
    }

    @Test fun `walking speed or a single fast sample does not start driving`() {
        val walking = DriverLocationPolicy()
        walking.evaluate(sample(0, 2f), true, true)
        assertEquals(DriverMotionState.STATIONARY, walking.evaluate(sample(5_000, 2f), true, true).motionState)
        val single = DriverLocationPolicy()
        single.evaluate(sample(0, 6f), true, true)
        assertEquals(DriverMotionState.STATIONARY, single.evaluate(sample(5_000, 0f), true, true).motionState)
        assertEquals(DriverMotionState.STATIONARY, single.evaluate(sample(10_000, 6f), true, true).motionState)
    }

    @Test fun `a position jumping around while standing does not start driving`() {
        // Network positions without speed, 60 m accuracy, jumping 80 m every 5 seconds (16 m/s on paper).
        val policy = DriverLocationPolicy()
        val states = (0..5).map { index ->
            policy.evaluate(
                DriverLocationSample(48.2, if (index % 2 == 0) 16.37 else 16.3711, index * 5_000L, 60f, null),
                true,
                true
            ).motionState
        }
        assertTrue(states.all { it == DriverMotionState.STATIONARY })
        // Small jitter with good accuracy is ignored too.
        val jitter = DriverLocationPolicy()
        val jitterStates = (0..5).map { index ->
            jitter.evaluate(
                DriverLocationSample(48.2, if (index % 2 == 0) 16.37 else 16.3003 + 0.0697, index * 5_000L, 15f, null),
                true,
                true
            ).motionState
        }
        assertTrue(jitterStates.all { it == DriverMotionState.STATIONARY })
    }

    @Test fun `requires thirty seconds below one meter per second before stopping`() {
        val policy = DriverLocationPolicy()
        policy.evaluate(sample(-5_000, 5f), true, true)
        policy.evaluate(sample(0, 5f), true, true)
        assertEquals(DriverMotionState.DRIVING, policy.evaluate(sample(10_000, 0f), true, true).motionState)
        assertEquals(DriverMotionState.DRIVING, policy.evaluate(sample(39_000, 0f), true, true).motionState)
        assertEquals(DriverMotionState.STATIONARY, policy.evaluate(sample(40_000, 0f), true, true).motionState)
    }

    @Test fun `uses ten seconds while driving and sixty while stationary`() {
        val driving = DriverLocationPolicy()
        driving.evaluate(sample(-5_000, 5f), true, true)
        assertTrue(driving.evaluate(sample(0, 5f), true, true).shouldUpload)
        assertFalse(driving.evaluate(sample(9_000, 5f), true, true).shouldUpload)
        assertTrue(driving.evaluate(sample(10_000, 5f), true, true).shouldUpload)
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
