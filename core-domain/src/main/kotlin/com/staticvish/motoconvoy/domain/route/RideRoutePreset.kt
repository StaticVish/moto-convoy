package com.staticvish.motoconvoy.domain.route

data class RouteWaypoint(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val isMeetup: Boolean = false,
    val isRegroup: Boolean = false
)

data class RideRoutePreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val startLocationName: String,
    val endLocationName: String,
    val startLat: Double,
    val startLng: Double,
    val endLat: Double,
    val endLng: Double,
    val initialHeading: Double,
    val description: String,
    val waypoints: List<RouteWaypoint> = emptyList()
) {
    companion object {
        val MALAYSIAN_TWISTIES = listOf(
            RideRoutePreset(
                id = "karak",
                name = "Karak & Genting Sempah",
                subtitle = "Route 68 / E8",
                startLocationName = "BHPetrol Karak Highway (Gombak)",
                endLocationName = "Lemang Tok Ki (Bentong)",
                startLat = 3.2505,
                startLng = 101.7330,
                endLat = 3.5220,
                endLng = 101.9080,
                initialHeading = 55.0,
                description = "High-speed sweeping highway twisties climbing to Genting Sempah (elevation ~800m) and dropping to Bentong",
                waypoints = listOf(
                    RouteWaypoint("BHPetrol Gombak (Meetup)", 3.2505, 101.7330, isMeetup = true),
                    RouteWaypoint("Genting Sempah Flyover", 3.3516, 101.7894),
                    RouteWaypoint("Bukit Tinggi Corner", 3.3485, 101.8210),
                    RouteWaypoint("Lemang Tok Ki (Regroup)", 3.5220, 101.9080, isRegroup = true)
                )
            ),
            RideRoutePreset(
                id = "kkic",
                name = "Kuala Klawang (KKIC)",
                subtitle = "Route 86 (Jelebu Pass)",
                startLocationName = "Petronas Pekan Hulu Langat",
                endLocationName = "Titi Town / Kuala Klawang",
                startLat = 3.1250,
                startLng = 101.8150,
                endLat = 2.9980,
                endLng = 102.0780,
                initialHeading = 110.0,
                description = "Legendary technical mountain hairpins connecting Hulu Langat to Titi & Kuala Klawang",
                waypoints = listOf(
                    RouteWaypoint("Petronas Hulu Langat (Meetup)", 3.1250, 101.8150, isMeetup = true),
                    RouteWaypoint("Genting Peres Summit (Negeri Border)", 3.1812, 101.8950),
                    RouteWaypoint("Route 86 Jelebu Technical Pass", 3.0645, 101.9542),
                    RouteWaypoint("Titi Town Coffee / Kuala Klawang (Regroup)", 2.9980, 102.0780, isRegroup = true)
                )
            ),
            RideRoutePreset(
                id = "frasers",
                name = "Fraser's Hill Gap Loop",
                subtitle = "Route 55 & The Gap",
                startLocationName = "Kuala Kubu Bharu (KKB)",
                endLocationName = "Fraser's Hill Clock Tower",
                startLat = 3.5640,
                startLng = 101.6580,
                endLat = 3.7125,
                endLng = 101.7370,
                initialHeading = 45.0,
                description = "High-altitude misty jungle hairpins from Kuala Kubu Bharu up to The Gap and the colonial hill station",
                waypoints = listOf(
                    RouteWaypoint("Kuala Kubu Bharu Clock Tower (Meetup)", 3.5640, 101.6580, isMeetup = true),
                    RouteWaypoint("Selangor Dam Viewpoint", 3.5820, 101.7050),
                    RouteWaypoint("The Gap Historic Rest House", 3.6928, 101.7481),
                    RouteWaypoint("Fraser's Hill Clock Tower (Regroup)", 3.7125, 101.7370, isRegroup = true)
                )
            ),
            RideRoutePreset(
                id = "uluyam",
                name = "Ulu Yam - Batang Kali",
                subtitle = "Route B57",
                startLocationName = "Batu Caves / Selayang",
                endLocationName = "Batang Kali Town",
                startLat = 3.2380,
                startLng = 101.6710,
                endLat = 3.4680,
                endLng = 101.6380,
                initialHeading = 15.0,
                description = "Lakeside winding curves through Sungai Tua reservoir to Genting foothills and Batang Kali",
                waypoints = listOf(
                    RouteWaypoint("Selayang / Batu Caves (Meetup)", 3.2380, 101.6710, isMeetup = true),
                    RouteWaypoint("Sungai Tua Reservoir", 3.3120, 101.6925),
                    RouteWaypoint("Genting Skyway Foothills", 3.4020, 101.6880),
                    RouteWaypoint("Batang Kali Town (Regroup)", 3.4680, 101.6380, isRegroup = true)
                )
            )
        )

        fun createCustomRoute(
            name: String,
            startName: String,
            startLat: Double,
            startLng: Double,
            endName: String? = null,
            endLat: Double? = null,
            endLng: Double? = null
        ): RideRoutePreset {
            val waypoints = mutableListOf(
                RouteWaypoint(startName, startLat, startLng, isMeetup = true)
            )
            if (endName != null && endLat != null && endLng != null) {
                waypoints.add(RouteWaypoint(endName, endLat, endLng, isRegroup = true))
            }

            return RideRoutePreset(
                id = "custom-${System.currentTimeMillis()}",
                name = name,
                subtitle = "Custom Planned Ride",
                startLocationName = startName,
                endLocationName = endName ?: startName,
                startLat = startLat,
                startLng = startLng,
                endLat = endLat ?: startLat,
                endLng = endLng ?: startLng,
                initialHeading = 0.0,
                description = "Custom rider route starting at $startName",
                waypoints = waypoints
            )
        }
    }
}
