package com.staticvish.motoconvoy.domain.route

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class RideRoutePresetTest {

    @Test
    fun `createRoute generates valid route with dynamic coordinates and waypoints`() {
        val route = RideRoute.createRoute(
            name = "Weekend Convoy Ride",
            startName = "Device Meetup Location",
            startLat = 3.1082,
            startLng = 101.6772,
            endName = "Regroup Destination",
            endLat = 3.4500,
            endLng = 101.8500
        )

        assertThat(route.name).isEqualTo("Weekend Convoy Ride")
        assertThat(route.startLat).isEqualTo(3.1082)
        assertThat(route.startLng).isEqualTo(101.6772)
        assertThat(route.endLat).isEqualTo(3.4500)
        assertThat(route.endLng).isEqualTo(101.8500)
        assertThat(route.waypoints).hasSize(2)
        assertThat(route.waypoints[0].isMeetup).isTrue()
        assertThat(route.waypoints[1].isRegroup).isTrue()
    }
}
