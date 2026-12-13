package com.staticvish.motoconvoy.domain.route

enum class PlanningPinType {
    START,
    WAYPOINT,
    FINISH
}

data class RouteWaypoint(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val isMeetup: Boolean = false,
    val isRegroup: Boolean = false
)

data class RideRoute(
    val id: String,
    val name: String,
    val subtitle: String = "",
    val startLocationName: String,
    val endLocationName: String = "",
    val startLat: Double,
    val startLng: Double,
    val endLat: Double = startLat,
    val endLng: Double = startLng,
    val initialHeading: Double = 0.0,
    val description: String = "",
    val waypoints: List<RouteWaypoint> = emptyList(),
    val createdAtMs: Long = System.currentTimeMillis()
) {
    companion object {
        fun createRoute(
            name: String,
            startName: String,
            startLat: Double,
            startLng: Double,
            endName: String = "",
            endLat: Double = startLat,
            endLng: Double = startLng,
            waypoints: List<RouteWaypoint> = emptyList(),
            id: String = "route-${System.currentTimeMillis()}"
        ): RideRoute {
            val allWaypoints = if (waypoints.isEmpty()) {
                val list = mutableListOf(RouteWaypoint(startName, startLat, startLng, isMeetup = true))
                if (endName.isNotBlank() && (endLat != startLat || endLng != startLng)) {
                    list.add(RouteWaypoint(endName, endLat, endLng, isRegroup = true))
                }
                list
            } else {
                waypoints
            }

            return RideRoute(
                id = id,
                name = name,
                subtitle = "User Planned Route",
                startLocationName = startName,
                endLocationName = endName.ifBlank { startName },
                startLat = startLat,
                startLng = startLng,
                endLat = endLat,
                endLng = endLng,
                initialHeading = 0.0,
                description = "Route starting from $startName",
                waypoints = allWaypoints
            )
        }
    }
}

typealias RideRoutePreset = RideRoute
