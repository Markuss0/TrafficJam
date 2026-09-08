package com.example.trafficjam.service.location

import com.example.trafficjam.model.GeoPosition

interface LocationService {
    suspend fun getCurrentPosition(): GeoPosition?
}
