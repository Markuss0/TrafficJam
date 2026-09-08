package com.example.trafficjam.service.simulation

import com.example.trafficjam.model.GeoPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultNearbyDriverSimulatorTest {
    private val simulator = DefaultNearbyDriverSimulator()

    @Test
    fun createsFiveDistinctDriversAroundOrigin() {
        val origin = GeoPosition(latitude = 48.2082, longitude = 16.3738)

        val drivers = simulator.createNearbyDrivers(origin)

        assertEquals(5, drivers.size)
        assertEquals(5, drivers.map { it.id }.distinct().size)
        assertTrue(drivers.all { it.position != origin })
        assertTrue(drivers.all { kotlin.math.abs(it.position.latitude - origin.latitude) < 0.01 })
        assertTrue(drivers.all { kotlin.math.abs(it.position.longitude - origin.longitude) < 0.01 })
    }
}
