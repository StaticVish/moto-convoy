package com.staticvish.motoconvoy.domain.session

import java.security.SecureRandom

data class RideSession(
    val sessionCode: String,
    val sessionName: String,
    val hostRiderId: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val maxSpreadMeters: Double = 2000.0
) {
    fun generateInviteUrl(baseUrl: String = "https://staticvish.github.io/moto-convoy/join"): String {
        return "$baseUrl?code=$sessionCode"
    }

    fun generateInviteMessage(baseUrl: String = "https://staticvish.github.io/moto-convoy/join"): String {
        return """
            🏍️ Join our $sessionName Convoy!
            We're tracking the formation live on MotoConvoy Radar.
            🔑 Ride Code: $sessionCode
            🔗 One-Tap Join: ${generateInviteUrl(baseUrl)}
        """.trimIndent()
    }

    companion object {
        private const val ALPHANUM = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private val random = SecureRandom()

        fun generateSessionCode(prefix: String = "KL"): String {
            val sb = StringBuilder(prefix).append("-")
            for (i in 0 until 4) {
                sb.append(ALPHANUM[random.nextInt(ALPHANUM.length)])
            }
            return sb.toString()
        }
    }
}
