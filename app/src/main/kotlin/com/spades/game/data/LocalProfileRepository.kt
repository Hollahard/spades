package com.spades.game.data

import android.content.Context
import android.content.SharedPreferences
import com.spades.game.core.profile.ActiveSession
import com.spades.game.core.profile.AuthProvider
import com.spades.game.core.profile.AuthResult
import com.spades.game.core.profile.MatchResultRecord
import com.spades.game.core.profile.PartnerPlaystyleModel
import com.spades.game.core.profile.PartnerRoundObservation
import com.spades.game.core.profile.PinHasher
import com.spades.game.core.profile.PlayerProfile
import com.spades.game.core.profile.ProfileRepository
import com.spades.game.core.profile.ProfileStats
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * SharedPreferences + JSON backed [ProfileRepository] storing offline local profiles,
 * salted 4-digit PIN hashes, and career stats across app restarts.
 */
class LocalProfileRepository(context: Context) : ProfileRepository {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val profiles = mutableListOf<PlayerProfile>()
    private var activeSession: ActiveSession = ActiveSession.Guest("Guest")

    init {
        loadFromDisk()
    }

    @Synchronized
    override fun listProfiles(): List<PlayerProfile> =
        profiles.sortedByDescending { it.lastPlayedEpochMs }

    @Synchronized
    override fun getActiveSession(): ActiveSession = activeSession

    @Synchronized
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
        saveToDisk()
        return AuthResult.Success(profile)
    }

    @Synchronized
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
        saveToDisk()
        return AuthResult.Success(updated)
    }

    @Synchronized
    override fun playAsGuest(displayName: String): ActiveSession.Guest {
        val clean = displayName.trim().take(16).ifBlank { "Guest" }
        val guest = ActiveSession.Guest(clean)
        activeSession = guest
        saveToDisk()
        return guest
    }

    @Synchronized
    override fun signOutToGuest(): ActiveSession.Guest {
        val lastGuest = prefs.getString(KEY_LAST_GUEST_NAME, "Guest") ?: "Guest"
        val guest = ActiveSession.Guest(lastGuest)
        activeSession = guest
        saveToDisk()
        return guest
    }

    @Synchronized
    override fun recordMatchResult(record: MatchResultRecord): PlayerProfile? {
        val signedIn = activeSession as? ActiveSession.SignedIn ?: return null
        val index = profiles.indexOfFirst { it.id == signedIn.profile.id }
        if (index < 0) return null

        val updated = profiles[index].copy(
            lastPlayedEpochMs = System.currentTimeMillis(),
            stats = profiles[index].stats.withMatchResult(record)
        )
        profiles[index] = updated
        activeSession = ActiveSession.SignedIn(updated)
        saveToDisk()
        return updated
    }

    @Synchronized
    override fun updatePartnerModel(observation: PartnerRoundObservation): PlayerProfile? {
        val signedIn = activeSession as? ActiveSession.SignedIn ?: return null
        val index = profiles.indexOfFirst { it.id == signedIn.profile.id }
        if (index < 0) return null

        val updated = profiles[index].copy(
            lastPlayedEpochMs = System.currentTimeMillis(),
            partnerModel = profiles[index].partnerModel.updatedWith(observation)
        )
        profiles[index] = updated
        activeSession = ActiveSession.SignedIn(updated)
        saveToDisk()
        return updated
    }

    @Synchronized
    override fun deleteProfile(profileId: String, pin: String): Boolean {
        val profile = profiles.firstOrNull { it.id == profileId } ?: return false
        if (!PinHasher.verifyPin(pin, profile.pinSalt, profile.pinHash)) return false

        profiles.removeAll { it.id == profileId }
        val signedIn = activeSession as? ActiveSession.SignedIn
        if (signedIn?.profile?.id == profileId) {
            activeSession = ActiveSession.Guest("Guest")
        }
        saveToDisk()
        return true
    }

    private fun loadFromDisk() {
        profiles.clear()
        val rawProfiles = prefs.getString(KEY_PROFILES_JSON, "[]") ?: "[]"
        val arr = JSONArray(rawProfiles)
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            profiles.add(parseProfile(obj))
        }

        val activeId = prefs.getString(KEY_ACTIVE_PROFILE_ID, null)
        val matched = profiles.firstOrNull { it.id == activeId }
        activeSession = if (matched != null) {
            ActiveSession.SignedIn(matched)
        } else {
            val guestName = prefs.getString(KEY_LAST_GUEST_NAME, "Guest") ?: "Guest"
            ActiveSession.Guest(guestName)
        }
    }

    private fun saveToDisk() {
        val arr = JSONArray()
        profiles.forEach { arr.put(serializeProfile(it)) }

        val editor = prefs.edit()
        editor.putString(KEY_PROFILES_JSON, arr.toString())
        when (val session = activeSession) {
            is ActiveSession.SignedIn -> editor.putString(KEY_ACTIVE_PROFILE_ID, session.profile.id)
            is ActiveSession.Guest -> {
                editor.remove(KEY_ACTIVE_PROFILE_ID)
                editor.putString(KEY_LAST_GUEST_NAME, session.displayName)
            }
        }
        editor.apply()
    }

    private fun serializeProfile(p: PlayerProfile): JSONObject {
        val statsObj = JSONObject().apply {
            put("gamesPlayed", p.stats.gamesPlayed)
            put("gamesWon", p.stats.gamesWon)
            put("gamesLost", p.stats.gamesLost)
            put("currentWinStreak", p.stats.currentWinStreak)
            put("bestWinStreak", p.stats.bestWinStreak)
            put("roundsPlayed", p.stats.roundsPlayed)
            put("highestMatchScore", p.stats.highestMatchScore)
            put("cumulativePointsScored", p.stats.cumulativePointsScored)
            put("nilBidsAttempted", p.stats.nilBidsAttempted)
            put("nilBidsMade", p.stats.nilBidsMade)
            put("moonShotsMade", p.stats.moonShotsMade)
            put("tramClaims", p.stats.tramClaims)
            put("totalBags", p.stats.totalBags)
        }

        val partnerObj = JSONObject().apply {
            put("roundsObserved", p.partnerModel.roundsObserved)
            put("trickDeltaEma", p.partnerModel.trickDeltaEma)
            put("aggressiveLeadEma", p.partnerModel.aggressiveLeadEma)
            put("nilRiskEma", p.partnerModel.nilRiskEma)
            put("spadeControlEma", p.partnerModel.spadeControlEma)
        }

        return JSONObject().apply {
            put("id", p.id)
            put("username", p.username)
            put("authProvider", p.authProvider.name)
            put("pinHash", p.pinHash ?: "")
            put("pinSalt", p.pinSalt ?: "")
            put("createdAtEpochMs", p.createdAtEpochMs)
            put("lastPlayedEpochMs", p.lastPlayedEpochMs)
            put("stats", statsObj)
            put("partnerModel", partnerObj)
        }
    }

    private fun parseProfile(obj: JSONObject): PlayerProfile {
        val statsObj = obj.optJSONObject("stats") ?: JSONObject()
        val stats = ProfileStats(
            gamesPlayed = statsObj.optInt("gamesPlayed", 0),
            gamesWon = statsObj.optInt("gamesWon", 0),
            gamesLost = statsObj.optInt("gamesLost", 0),
            currentWinStreak = statsObj.optInt("currentWinStreak", 0),
            bestWinStreak = statsObj.optInt("bestWinStreak", 0),
            roundsPlayed = statsObj.optInt("roundsPlayed", 0),
            highestMatchScore = statsObj.optInt("highestMatchScore", 0),
            cumulativePointsScored = statsObj.optLong("cumulativePointsScored", 0L),
            nilBidsAttempted = statsObj.optInt("nilBidsAttempted", 0),
            nilBidsMade = statsObj.optInt("nilBidsMade", 0),
            moonShotsMade = statsObj.optInt("moonShotsMade", 0),
            tramClaims = statsObj.optInt("tramClaims", 0),
            totalBags = statsObj.optInt("totalBags", 0)
        )

        val partnerObj = obj.optJSONObject("partnerModel") ?: JSONObject()
        val partnerModel = PartnerPlaystyleModel(
            roundsObserved = partnerObj.optInt("roundsObserved", 0),
            trickDeltaEma = partnerObj.optDouble("trickDeltaEma", 0.0),
            aggressiveLeadEma = partnerObj.optDouble("aggressiveLeadEma", 0.5),
            nilRiskEma = partnerObj.optDouble("nilRiskEma", 0.35),
            spadeControlEma = partnerObj.optDouble("spadeControlEma", 0.35)
        )

        val providerName = obj.optString("authProvider", AuthProvider.LOCAL_PIN.name)
        val provider = runCatching { AuthProvider.valueOf(providerName) }.getOrDefault(AuthProvider.LOCAL_PIN)

        return PlayerProfile(
            id = obj.getString("id"),
            username = obj.getString("username"),
            authProvider = provider,
            pinHash = obj.optString("pinHash").ifBlank { null },
            pinSalt = obj.optString("pinSalt").ifBlank { null },
            createdAtEpochMs = obj.optLong("createdAtEpochMs", 0L),
            lastPlayedEpochMs = obj.optLong("lastPlayedEpochMs", 0L),
            stats = stats,
            partnerModel = partnerModel
        )
    }

    companion object {
        private const val PREFS_NAME = "spades_profiles_prefs"
        private const val KEY_PROFILES_JSON = "profiles_json"
        private const val KEY_ACTIVE_PROFILE_ID = "active_profile_id"
        private const val KEY_LAST_GUEST_NAME = "last_guest_name"
    }
}
