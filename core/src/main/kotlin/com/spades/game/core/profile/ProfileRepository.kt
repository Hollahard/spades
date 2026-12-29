package com.spades.game.core.profile

import com.spades.game.core.model.GameMode
import kotlin.random.Random

private fun generateLocalId(): String {
    val hex = "0123456789abcdef"
    val bytes = ByteArray(16)
    Random.nextBytes(bytes)
    bytes[6] = ((bytes[6].toInt() and 0x0f) or 0x40).toByte()
    bytes[8] = ((bytes[8].toInt() and 0x3f) or 0x80).toByte()
    return buildString(36) {
        bytes.forEachIndexed { idx, b ->
            if (idx == 4 || idx == 6 || idx == 8 || idx == 10) append('-')
            val v = b.toInt() and 0xff
            append(hex[v ushr 4])
            append(hex[v and 0x0f])
        }
    }
}

sealed class AuthResult {
    data class Success(val profile: PlayerProfile) : AuthResult()
    data class Failure(val reason: String) : AuthResult()
}

/**
 * Abstraction for local and future online profile storage & session management.
 */
interface ProfileRepository {
    fun listProfiles(): List<PlayerProfile>
    fun getActiveSession(): ActiveSession
    fun createLocalProfile(username: String, pin: String = ""): AuthResult
    fun signInLocal(profileId: String, pin: String = ""): AuthResult
    fun playAsGuest(displayName: String): ActiveSession.Guest
    fun signOutToGuest(): ActiveSession.Guest
    fun recordMatchResult(record: MatchResultRecord): PlayerProfile?
    fun updatePartnerModel(observation: PartnerRoundObservation, mode: GameMode = GameMode.STANDARD): PlayerProfile?
    fun deleteProfile(profileId: String, pin: String = ""): Boolean
}

/**
 * Pure Kotlin in-memory implementation of [ProfileRepository] for unit tests and previews.
 */
class InMemoryProfileRepository(
    initialSession: ActiveSession = ActiveSession.Guest("You")
) : ProfileRepository {

    private val profiles = mutableListOf<PlayerProfile>()
    private var activeSession: ActiveSession = initialSession

    override fun listProfiles(): List<PlayerProfile> =
        profiles.sortedByDescending { it.lastPlayedEpochMs }

    override fun getActiveSession(): ActiveSession = activeSession

    override fun createLocalProfile(username: String, pin: String): AuthResult {
        val cleanName = username.trim()
        if (cleanName.length !in 2..16) {
            return AuthResult.Failure("Username must be 2–16 characters.")
        }
        if (profiles.any { it.username.equals(cleanName, ignoreCase = true) }) {
            return AuthResult.Failure("A profile named \"$cleanName\" already exists.")
        }

        val now = System.currentTimeMillis()
        val profile = PlayerProfile(
            id = generateLocalId(),
            username = cleanName,
            authProvider = AuthProvider.LOCAL_PIN,
            pinHash = null,
            pinSalt = null,
            createdAtEpochMs = now,
            lastPlayedEpochMs = now
        )
        profiles.add(profile)
        activeSession = ActiveSession.SignedIn(profile)
        return AuthResult.Success(profile)
    }

    override fun signInLocal(profileId: String, pin: String): AuthResult {
        val index = profiles.indexOfFirst { it.id == profileId }
        if (index < 0) return AuthResult.Failure("Profile not found.")
        val profile = profiles[index]

        val updated = profile.copy(lastPlayedEpochMs = System.currentTimeMillis())
        profiles[index] = updated
        activeSession = ActiveSession.SignedIn(updated)
        return AuthResult.Success(updated)
    }

    override fun playAsGuest(displayName: String): ActiveSession.Guest {
        val clean = displayName.trim().take(16).ifBlank { "Guest" }
        val guest = ActiveSession.Guest(clean)
        activeSession = guest
        return guest
    }

    override fun signOutToGuest(): ActiveSession.Guest {
        val currentName = (activeSession as? ActiveSession.Guest)?.displayName ?: "Guest"
        val guest = ActiveSession.Guest(currentName)
        activeSession = guest
        return guest
    }

    override fun recordMatchResult(record: MatchResultRecord): PlayerProfile? {
        val signedIn = activeSession as? ActiveSession.SignedIn ?: return null
        val index = profiles.indexOfFirst { it.id == signedIn.profile.id }
        if (index < 0) return null

        val current = profiles[index]
        val nextModeStats = current.statsByMode.toMutableMap().apply {
            val prev = this[record.mode] ?: ProfileStats()
            this[record.mode] = prev.withMatchResult(record)
        }
        val nextModeModels = current.partnerModelsByMode.toMutableMap().apply {
            val prev = current.partnerModelForMode(record.mode)
            this[record.mode] = prev.withMatchCompleted()
        }
        val updated = current.copy(
            lastPlayedEpochMs = System.currentTimeMillis(),
            stats = current.stats.withMatchResult(record),
            statsByMode = nextModeStats,
            partnerModel = if (record.mode == GameMode.STANDARD) nextModeModels[GameMode.STANDARD] ?: current.partnerModel else current.partnerModel,
            partnerModelsByMode = nextModeModels
        )
        profiles[index] = updated
        activeSession = ActiveSession.SignedIn(updated)
        return updated
    }

    override fun updatePartnerModel(observation: PartnerRoundObservation, mode: GameMode): PlayerProfile? {
        val signedIn = activeSession as? ActiveSession.SignedIn ?: return null
        val index = profiles.indexOfFirst { it.id == signedIn.profile.id }
        if (index < 0) return null

        val current = profiles[index]
        val nextModel = current.partnerModelForMode(mode).updatedWith(observation)
        val nextModeModels = current.partnerModelsByMode.toMutableMap().apply {
            this[mode] = nextModel
        }
        val updated = current.copy(
            lastPlayedEpochMs = System.currentTimeMillis(),
            partnerModel = if (mode == GameMode.STANDARD) nextModel else current.partnerModel,
            partnerModelsByMode = nextModeModels
        )
        profiles[index] = updated
        activeSession = ActiveSession.SignedIn(updated)
        return updated
    }

    override fun deleteProfile(profileId: String, pin: String): Boolean {
        if (profiles.none { it.id == profileId }) return false
        profiles.removeAll { it.id == profileId }
        val signedIn = activeSession as? ActiveSession.SignedIn
        if (signedIn?.profile?.id == profileId) {
            activeSession = ActiveSession.Guest("Guest")
        }
        return true
    }
}
