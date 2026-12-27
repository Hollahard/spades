package com.spades.server

import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.profile.AuthProvider
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

@Serializable
data class AccessTokenClaims(
    val sub: String,
    val name: String,
    val provider: AuthProvider = AuthProvider.FRIEND_BOOTH,
    val exp: Long
)

@Serializable
data class ReconnectClaims(
    val roomCode: String,
    val userId: String,
    val seat: PlayerPosition,
    val exp: Long
)

data class IssuedTokenBundle(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochMs: Long
)

/**
 * HMAC-SHA256 stateless access/seat-reconnect token signer + rotating opaque refresh token store.
 */
class TokenService(
    private val hmacKey: ByteArray,
    private val accessTtlMs: Long = 2 * 60 * 60 * 1000L,
    private val refreshTtlMs: Long = 7L * 24 * 60 * 60 * 1000L
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()
    private val secureRandom = SecureRandom()

    private data class RefreshRecord(
        val userId: String,
        val displayName: String,
        val provider: AuthProvider,
        val expiresAtMs: Long
    )

    private val refreshTokens = ConcurrentHashMap<String, RefreshRecord>()

    fun issueTokens(
        userId: String,
        displayName: String,
        provider: AuthProvider = AuthProvider.FRIEND_BOOTH
    ): IssuedTokenBundle {
        val now = System.currentTimeMillis()
        val exp = now + accessTtlMs
        val access = signPayload(json.encodeToString(AccessTokenClaims(userId, displayName, provider, exp)))
        val refresh = generateOpaqueToken()
        refreshTokens[refresh] = RefreshRecord(userId, displayName, provider, now + refreshTtlMs)
        return IssuedTokenBundle(accessToken = access, refreshToken = refresh, expiresAtEpochMs = exp)
    }

    fun rotateRefreshToken(refreshToken: String): Pair<RefreshRecordData, IssuedTokenBundle>? {
        val existing = refreshTokens.remove(refreshToken) ?: return null
        if (System.currentTimeMillis() > existing.expiresAtMs) return null
        val bundle = issueTokens(existing.userId, existing.displayName, existing.provider)
        return RefreshRecordData(existing.userId, existing.displayName, existing.provider) to bundle
    }

    data class RefreshRecordData(
        val userId: String,
        val displayName: String,
        val provider: AuthProvider
    )

    fun verifyAccessToken(token: String): AccessTokenClaims? {
        val payload = verifyAndDecodePayload(token) ?: return null
        val claims = runCatching { json.decodeFromString<AccessTokenClaims>(payload) }.getOrNull() ?: return null
        if (System.currentTimeMillis() > claims.exp) return null
        return claims
    }

    fun issueReconnectToken(roomCode: String, userId: String, seat: PlayerPosition): String {
        val exp = System.currentTimeMillis() + 6 * 60 * 60 * 1000L
        return signPayload(json.encodeToString(ReconnectClaims(roomCode, userId, seat, exp)))
    }

    fun verifyReconnectToken(token: String): ReconnectClaims? {
        val payload = verifyAndDecodePayload(token) ?: return null
        val claims = runCatching { json.decodeFromString<ReconnectClaims>(payload) }.getOrNull() ?: return null
        if (System.currentTimeMillis() > claims.exp) return null
        return claims
    }

    private fun signPayload(payloadJson: String): String {
        val header = encoder.encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray(Charsets.UTF_8))
        val body = encoder.encodeToString(payloadJson.toByteArray(Charsets.UTF_8))
        val signingInput = "$header.$body"
        val sig = encoder.encodeToString(computeHmac(signingInput))
        return "$signingInput.$sig"
    }

    private fun verifyAndDecodePayload(token: String): String? {
        val parts = token.split('.')
        if (parts.size != 3) return null
        val signingInput = "${parts[0]}.${parts[1]}"
        val expectedSig = computeHmac(signingInput)
        val actualSig = runCatching { decoder.decode(parts[2]) }.getOrNull() ?: return null
        if (!MessageDigest.isEqual(expectedSig, actualSig)) return null
        return runCatching { String(decoder.decode(parts[1]), Charsets.UTF_8) }.getOrNull()
    }

    private fun computeHmac(input: String): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(hmacKey, "HmacSHA256"))
        return mac.doFinal(input.toByteArray(Charsets.UTF_8))
    }

    private fun generateOpaqueToken(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return encoder.encodeToString(bytes)
    }
}
