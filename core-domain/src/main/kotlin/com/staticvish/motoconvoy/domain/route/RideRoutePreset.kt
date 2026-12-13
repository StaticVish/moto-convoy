package com.staticvish.motoconvoy.domain.route

data class RideRoutePreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val startLat: Double,
    val startLng: Double,
    val initialHeading: Double,
    val description: String
) {
    companion object {
        val MALAYSIAN_TWISTIES = listOf(
            RideRoutePreset(
                id = "karak",
                name = "Karak & Genting Sempah",
                subtitle = "Route 68 / E8",
                startLat = 3.3516,
                startLng = 101.7894,
                initialHeading = 215.0,
                description = "High-speed sweeping highway twisties climbing to Genting Sempah (elevation ~800m)"
            ),
            RideRoutePreset(
                id = "kkic",
                name = "Kuala Klawang (KKIC)",
                subtitle = "Route 86 (Jelebu Pass)",
                startLat = 3.0645,
                startLng = 101.9542,
                initialHeading = 135.0,
                description = "Legendary technical mountain hairpins connecting Hulu Langat to Titi & Kuala Klawang"
            ),
            RideRoutePreset(
                id = "frasers",
                name = "Fraser's Hill Gap Loop",
                subtitle = "Route 55 & The Gap",
                startLat = 3.6928,
                startLng = 101.7481,
                initialHeading = 340.0,
                description = "High-altitude misty jungle hairpins from Kuala Kubu Bharu to The Gap"
            ),
            RideRoutePreset(
                id = "uluyam",
                name = "Ulu Yam - Batang Kali",
                subtitle = "Route B57",
                startLat = 3.3120,
                startLng = 101.6925,
                initialHeading = 15.0,
                description = "Lakeside winding curves through Sungai Tua reservoir to Genting foothills"
            )
        )
    }
}
