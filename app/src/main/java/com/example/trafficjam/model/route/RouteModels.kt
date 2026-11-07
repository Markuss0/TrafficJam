package com.example.trafficjam.model.route

data class RoutePoint(val latitude: Double, val longitude: Double)

/** Days are a bit mask, Monday = 1 ... Sunday = 64; null means every day. Minutes count from midnight. */
data class RouteInput(
    val name: String,
    val start: RoutePoint,
    val end: RoutePoint,
    val days: Int?,
    val fromMinute: Int?,
    val toMinute: Int?,
    val timeZone: String
)

data class RouteJam(val groupId: String, val road: String?, val placeName: String?)

data class SavedRoute(val id: String, val name: String, val jams: List<RouteJam> = emptyList())

data class RoutesResponse(val routes: List<SavedRoute>)
