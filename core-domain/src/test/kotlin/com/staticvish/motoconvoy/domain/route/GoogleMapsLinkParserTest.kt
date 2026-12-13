package com.staticvish.motoconvoy.domain.route

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

class GoogleMapsLinkParserTest {

    @Test
    fun `parseUrl with direct coordinates directions url extracts all waypoints`() {
        val url = "https://www.google.com/maps/dir/3.1390,101.6869/3.2500,101.7200/3.4219,101.7932/"
        val result = GoogleMapsLinkParser.parseUrl(url)

        assertThat(result).isNotNull
        assertThat(result!!.waypoints).hasSize(3)
        assertThat(result.startLat).isCloseTo(3.1390, within(0.0001))
        assertThat(result.startLng).isCloseTo(101.6869, within(0.0001))
        assertThat(result.finishLat).isCloseTo(3.4219, within(0.0001))
        assertThat(result.finishLng).isCloseTo(101.7932, within(0.0001))
        assertThat(result.waypoints.first().isMeetup).isTrue
        assertThat(result.waypoints.last().isRegroup).isTrue
    }

    @Test
    fun `parseUrl with query parameters extracts origin, waypoints, and destination`() {
        val url = "https://www.google.com/maps/dir/?api=1&origin=3.1390,101.6869&destination=3.4219,101.7932&waypoints=3.2500,101.7200"
        val result = GoogleMapsLinkParser.parseUrl(url)

        assertThat(result).isNotNull
        assertThat(result!!.waypoints).hasSize(3)
        assertThat(result.startLat).isCloseTo(3.1390, within(0.0001))
        assertThat(result.startLng).isCloseTo(101.6869, within(0.0001))
        assertThat(result.finishLat).isCloseTo(3.4219, within(0.0001))
        assertThat(result.finishLng).isCloseTo(101.7932, within(0.0001))
        assertThat(result.waypoints[1].name).isEqualTo("Waypoint 1")
    }

    @Test
    fun `parseUrl with data parameters coordinates extracts coordinate array`() {
        val url = "https://www.google.com/maps/dir/Kuala+Lumpur/Genting+Highlands/@3.25,101.75,11z/data=!4m14!4m13!1m5!1m1!1s0x31f893e15b!2m2!1d101.6869!2d3.1390!1m5!1m1!1s0x31f893e15c!2m2!1d101.7932!2d3.4219"
        val result = GoogleMapsLinkParser.parseUrl(url)

        assertThat(result).isNotNull
        assertThat(result!!.waypoints).hasSize(2)
        assertThat(result.startLat).isCloseTo(3.1390, within(0.0001))
        assertThat(result.startLng).isCloseTo(101.6869, within(0.0001))
        assertThat(result.finishLat).isCloseTo(3.4219, within(0.0001))
        assertThat(result.finishLng).isCloseTo(101.7932, within(0.0001))
    }

    @Test
    fun `parseUrl with single place location extracts destination point`() {
        val url = "https://www.google.com/maps/place/Genting+Highlands/@3.4236,101.7934,14z/"
        val result = GoogleMapsLinkParser.parseUrl(url)

        assertThat(result).isNotNull
        assertThat(result!!.finishName).isEqualTo("Genting Highlands")
        assertThat(result.finishLat).isCloseTo(3.4236, within(0.0001))
        assertThat(result.finishLng).isCloseTo(101.7934, within(0.0001))
        assertThat(result.startLat).isNull()
    }

    @Test
    fun `parseUrl with query coordinates extracts target point`() {
        val url = "https://maps.google.com/?q=3.4236,101.7934"
        val result = GoogleMapsLinkParser.parseUrl(url)

        assertThat(result).isNotNull
        assertThat(result!!.finishLat).isCloseTo(3.4236, within(0.0001))
        assertThat(result.finishLng).isCloseTo(101.7934, within(0.0001))
    }

    @Test
    fun `parseUrl with pasted text containing url extracts cleanly`() {
        val text = "Hey check this route: https://www.google.com/maps/dir/3.1390,101.6869/3.4219,101.7932/ meet there at 8am"
        val result = GoogleMapsLinkParser.parseUrl(text)

        assertThat(result).isNotNull
        assertThat(result!!.waypoints).hasSize(2)
        assertThat(result.startLat).isCloseTo(3.1390, within(0.0001))
        assertThat(result.finishLat).isCloseTo(3.4219, within(0.0001))
    }

    @Test
    fun `parseUrl with expanded multi-waypoint loop url extracts all 7 waypoints with custom place names`() {
        val url = "https://www.google.com/maps/dir/Tria+Seputeh+Residences,+26,+Jalan+Telok,+Off,+Old+Klang+Rd,+Datok,+58000+Kuala+Lumpur/Andorra+Women+and+Children+Hospital/Haycafe/Batang+Kali/Genting+Highlands/R+%26+R+Genting+Sempah/Tria+Seputeh+Residences/@3.42,101.31,10z/data=!3m1!1e3!4m44!4m43!1m5!1m1!1s0x1!2m2!1d101.6772!2d3.1084!1m5!1m1!1s0x2!2m2!1d101.6788!2d2.9738!1m5!1m1!1s0x3!2m2!1d101.1376!2d3.5267!1m5!1m1!1s0x4!2m2!1d101.6552!2d3.4625!1m5!1m1!1s0x5!2m2!1d101.7932!2d3.4239!1m5!1m1!1s0x6!2m2!1d101.7914!2d3.3515!1m5!1m1!1s0x7!2m2!1d101.6772!2d3.1084"
        val result = GoogleMapsLinkParser.parseUrl(url)

        assertThat(result).isNotNull
        assertThat(result!!.routeName).isEqualTo("Tria Seputeh Residences Loop")
        assertThat(result.waypoints).hasSize(7)
        assertThat(result.waypoints[0].name).isEqualTo("Tria Seputeh Residences")
        assertThat(result.waypoints[1].name).isEqualTo("Andorra Women and Children Hospital")
        assertThat(result.waypoints[2].name).isEqualTo("Haycafe")
        assertThat(result.waypoints[3].name).isEqualTo("Batang Kali")
        assertThat(result.waypoints[4].name).isEqualTo("Genting Highlands")
        assertThat(result.waypoints[5].name).isEqualTo("R & R Genting Sempah")
        assertThat(result.waypoints[6].name).isEqualTo("Tria Seputeh Residences")
        assertThat(result.waypoints.first().isMeetup).isTrue
        assertThat(result.waypoints.last().isRegroup).isTrue
    }
}
