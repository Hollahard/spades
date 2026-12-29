package com.spades.game.core.profile

import com.spades.game.core.model.GameMode
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

/**
 * Helper for validating and hashing 4-digit local profile PINs using salted SHA-256.
 */
object PinHasher {
    private val pinRegex = Regex("^\\d{4}$")
    private val random = SecureRandom()

    fun isValidPin(pin: String): Boolean = pinRegex.matches(pin)

    fun generateSalt(): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hashPin(pin: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("$salt:$pin".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun verifyPin(pin: String, salt: String?, expectedHash: String?): Boolean {
        if (salt.isNullOrBlank() || expectedHash.isNullOrBlank()) return false
        if (!isValidPin(pin)) return false
        return hashPin(pin, salt) == expectedHash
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
    fun createLocalProfile(username: String, pin: String): AuthResult
    fun signInLocal(profileId: String, pin: String): AuthResult
    fun playAsGuest(displayName: String): ActiveSession.Guest
    fun signOutToGuest(): ActiveSession.Guest
    fun recordMatchResult(record: MatchResultRecord): PlayerProfile?
    fun updatePartnerModel(observation: PartnerRoundObservation, mode: GameMode = GameMode.STANDARD): PlayerProfile?
    fun deleteProfile(profileId: String, pin: String): Boolean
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
        if (!PinHasher.isValidPin(pin)) {
            return AuthResult.Failure("PIN must be exactly 4 digits.")
        }
        if (profiles.any { it.username.equals(cleanName, ignoreCase = true) }) {
            return AuthResult.Failure("A profile named \"$cleanName\" already exists.")
        }

        val now = System.currentTimeMillis()
        val salt = PinHasher.generateSalt()
        val profile = PlayerProfile(
            id = UUID.randomUUID().toString(),
            username = cleanName,
            authProvider = AuthProvider.LOCAL_PIN,
            pinHash = PinHasher.hashPin(pin, salt),
            pinSalt = salt,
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
        if (!PinHasher.verifyPin(pin, profile.pinSalt, profile.pinHash)) {
            return AuthResult.Failure("Incorrect 4-digit PIN.")
        }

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
        val profile = profiles.firstOrNull { it.id == profileId } ?: return false
        if (!PinHasher.verifyPin(pin, profile.pinSalt, profile.pinHash)) return false
        profiles.removeAll { it.id == profileId }
        val signedIn = activeSession as? ActiveSession.SignedIn
        if (signedIn?.profile?.id == profileId) {
            activeSession = ActiveSession.Guest("Guest")
        }
        return true
    }
}
