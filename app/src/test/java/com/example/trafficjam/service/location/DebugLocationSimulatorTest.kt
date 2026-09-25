package com.example.trafficjam.service.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DebugLocationSimulatorTest {
    @Test fun `stationary simulation stays at start`() {
        val start = SimulatedPosition(48.2, 16.37)
        assertEquals(start, DebugLocationSimulator(start, 90f, 0f).positionAfter(60_000))
    }

    @Test fun `eastbound simulation moves east by configured distance`() {
        val start = SimulatedPosition(48.2, 16.37)
        val result = DebugLocationSimulator(start, 90f, 10f).positionAfter(10_000)

        assertTrue(result.longitude > start.longitude)
        assertEquals(start.latitude, result.latitude, 0.0001)
    }
}
