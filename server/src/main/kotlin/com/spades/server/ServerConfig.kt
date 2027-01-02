package com.spades.server

import org.slf4j.LoggerFactory
import java.security.SecureRandom

data class ServerConfig(
    val port: Int,
    val jwtSecretBytes: ByteArray,
    val botStepDelayMs: Long = 550L,
    val trickDwellMs: Long = 700L,
    val turnTimeoutSeconds: Int = 18,
    val biddingTimeoutSeconds: Int = 33
) {
    companion object {
        private val logger = LoggerFactory.getLogger(ServerConfig::class.java)

        fun fromEnvironment(
            botStepDelayMs: Long = 550L,
            trickDwellMs: Long = 700L,
            turnTimeoutSeconds: Int = 18,
            biddingTimeoutSeconds: Int = 33
        ): ServerConfig {
            val envSecret = System.getenv("JWT_HMAC_SECRET")?.takeIf { it.length >= 32 }
            val secretBytes = if (envSecret != null) {
                envSecret.toByteArray(Charsets.UTF_8)
            } else {
                logger.warn("JWT_HMAC_SECRET not set (or <32 chars); using ephemeral SecureRandom HMAC key for this process.")
                ByteArray(32).also { SecureRandom().nextBytes(it) }
            }

            return ServerConfig(
                port = System.getenv("PORT")?.toIntOrNull() ?: 8080,
                jwtSecretBytes = secretBytes,
                botStepDelayMs = botStepDelayMs,
                trickDwellMs = trickDwellMs,
                turnTimeoutSeconds = turnTimeoutSeconds,
                biddingTimeoutSeconds = biddingTimeoutSeconds
            )
        }
    }
}
