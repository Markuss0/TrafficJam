package com.example.trafficjam.service.simulation

import com.example.trafficjam.model.GeoPosition
import com.example.trafficjam.model.NearbyDriver

interface NearbyDriverSimulator {
    fun createNearbyDrivers(origin: GeoPosition): List<NearbyDriver>
}
