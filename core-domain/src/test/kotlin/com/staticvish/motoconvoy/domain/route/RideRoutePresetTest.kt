package com.staticvish.motoconvoy.domain.route

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class RideRoutePresetTest {

    @Test
    fun `malaysian twisties presets contain all four core ride routes`() {
        val routes = RideRoutePreset.MALAYSIAN_TWISTIES
        assertThat(routes).hasSize(4)

        val ids = routes.map { it.id }
        assertThat(ids).containsExactly("karak", "kkic", "frasers", "uluyam")

        val kkic = routes.first { it.id == "kkic" }
        assertThat(kkic.name).contains("Kuala Klawang")
        assertThat(kkic.startLat).isEqualTo(3.0645)
        assertThat(kkic.startLng).isEqualTo(101.9542)
    }
}
