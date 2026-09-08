package com.example.trafficjam.service.simulation

import com.example.trafficjam.model.GeoPosition
import com.example.trafficjam.model.NearbyDriver
import kotlin.math.cos

class DefaultNearbyDriverSimulator : NearbyDriverSimulator {
    override fun createNearbyDrivers(origin: GeoPosition): List<NearbyDriver> {
        val drivers = listOf(
            SimulatedDriver("driver-1", "Lena", northMeters = 120.0, eastMeters = 45.0),
            SimulatedDriver("driver-2", "Amir", northMeters = -85.0, eastMeters = 170.0),
            SimulatedDriver("driver-3", "Sophie", northMeters = 230.0, eastMeters = -90.0),
            SimulatedDriver("driver-4", "David", northMeters = -210.0, eastMeters = -160.0),
            SimulatedDriver("driver-5", "Mia", northMeters = 60.0, eastMeters = -310.0)
        )

        return drivers.map { driver ->
            NearbyDriver(
                id = driver.id,
                username = driver.username,
                position = origin.offsetByMeters(driver.northMeters, driver.eastMeters)
            )
        }
    }
}

private data class SimulatedDriver(
    val id: String,
    val username: String,
    val northMeters: Double,
    val eastMeters: Double
)

private fun GeoPosition.offsetByMeters(northMeters: Double, eastMeters: Double): GeoPosition {
    val metersPerDegree = 111_320.0
    val latitudeOffset = northMeters / metersPerDegree
    val longitudeScale = cos(Math.toRadians(latitude)).coerceAtLeast(0.01)
    val longitudeOffset = eastMeters / (metersPerDegree * longitudeScale)

    return GeoPosition(
        latitude = latitude + latitudeOffset,
        longitude = longitude + longitudeOffset
    )
}
