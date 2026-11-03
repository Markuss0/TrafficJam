package com.example.trafficjam.model.poi

import androidx.annotation.StringRes
import com.example.trafficjam.R

/** A place from OpenStreetMap near the driver: rest area, service area, truck parking or fuel station. */
data class Poi(
    val id: String,
    /** "rest_area", "services", "truck_parking" or "fuel". */
    val kind: String,
    val name: String?,
    val latitude: Double,
    val longitude: Double
) {
    val type: PoiType get() = PoiType.fromApiValue(kind)
}

data class PoisResponse(val pois: List<Poi>)

enum class PoiType(val apiValue: String, @StringRes val labelRes: Int, val emoji: String) {
    REST_AREA("rest_area", R.string.poi_rest_area, "🌳"),
    SERVICES("services", R.string.poi_services, "🍴"),
    TRUCK_PARKING("truck_parking", R.string.poi_truck_parking, "🚛"),
    FUEL("fuel", R.string.poi_fuel, "⛽");

    companion object {
        fun fromApiValue(value: String?): PoiType = entries.firstOrNull { it.apiValue == value } ?: REST_AREA
    }
}

/** Road at the own position (OpenStreetMap), null when unknown. */
data class RoadResponse(val road: String?)
