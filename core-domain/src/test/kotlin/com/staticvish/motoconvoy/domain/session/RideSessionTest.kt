package com.staticvish.motoconvoy.domain.session

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class RideSessionTest {

    @Test
    fun `generates valid session code with custom prefix`() {
        val code = RideSession.generateSessionCode(prefix = "KL")
        assertThat(code).startsWith("KL-")
        assertThat(code).hasSize(7) // "KL-" + 4 alphanum
    }

    @Test
    fun `formats invite link and message correctly`() {
        val session = RideSession(
            sessionCode = "KL-8924",
            sessionName = "Karak Sunday Twisties",
            hostRiderId = "vish"
        )

        val inviteUrl = session.generateInviteUrl()
        assertThat(inviteUrl).isEqualTo("https://staticvish.github.io/moto-convoy/join?code=KL-8924")

        val message = session.generateInviteMessage()
        assertThat(message).contains("Karak Sunday Twisties")
        assertThat(message).contains("KL-8924")
        assertThat(message).contains(inviteUrl)
    }
}
