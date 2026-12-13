package com.staticvish.motoconvoy.domain.route

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class RideRoutePresetTest {

    @Test
    fun `malaysian twisties presets contain all four core ride routes with waypoints`() {
        val routes = RideRoutePreset.MALAYSIAN_TWISTIES
        assertThat(routes).hasSize(4)

        val ids = routes.map { it.id }
        assertThat(ids).containsExactly("karak", "kkic", "frasers", "uluyam")

        val kkic = routes.first { it.id == "kkic" }
        assertThat(kkic.name).contains("Kuala Klawang")
        assertThat(kkic.startLat).isEqualTo(3.1250)
        assertThat(kkic.startLng).isEqualTo(101.8150)
        assertThat(kkic.waypoints).isNotEmpty
        assertThat(kkic.waypoints.first().isMeetup).isTrue()
        assertThat(kkic.waypoints.last().isRegroup).isTrue()
    }

    @Test
    fun `createCustomRoute generates valid preset with custom start and destination`() {
        val custom = RideRoutePreset.createCustomRoute(
            name = "KL Sunday Breakfast Run",
            startName = "Petronas Solaris Besraya",
            startLat = 3.1082,
            startLng = 101.6772,
            endName = "Lemang Tok Ki Bentong",
            endLat = 3.5220,
            endLng = 101.9080
        )

        assertThat(custom.name).isEqualTo("KL Sunday Breakfast Run")
        assertThat(custom.startLat).isEqualTo(3.1082)
        assertThat(custom.startLng).isEqualTo(101.6772)
        assertThat(custom.waypoints).hasSize(2)
        assertThat(custom.waypoints[0].name).isEqualTo("Petronas Solaris Besraya")
        assertThat(custom.waypoints[0].isMeetup).isTrue()
        assertThat(custom.waypoints[1].name).isEqualTo("Lemang Tok Ki Bentong")
        assertThat(custom.waypoints[1].isRegroup).isTrue()
    }
}
