package com.spades.game.data

import android.content.Context
import android.content.SharedPreferences
import com.spades.game.core.model.GameMode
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
        saveToDisk()
        return updated
    }

    @Synchronized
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

    private fun serializeStats(s: ProfileStats): JSONObject = JSONObject().apply {
        put("gamesPlayed", s.gamesPlayed)
        put("gamesWon", s.gamesWon)
        put("gamesLost", s.gamesLost)
        put("currentWinStreak", s.currentWinStreak)
        put("bestWinStreak", s.bestWinStreak)
        put("roundsPlayed", s.roundsPlayed)
        put("highestMatchScore", s.highestMatchScore)
        put("cumulativePointsScored", s.cumulativePointsScored)
        put("nilBidsAttempted", s.nilBidsAttempted)
        put("nilBidsMade", s.nilBidsMade)
        put("moonShotsMade", s.moonShotsMade)
        put("tramClaims", s.tramClaims)
        put("totalBags", s.totalBags)
    }

    private fun parseStats(statsObj: JSONObject): ProfileStats = ProfileStats(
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

    private fun serializePartnerModel(pm: PartnerPlaystyleModel): JSONObject = JSONObject().apply {
        put("roundsObserved", pm.roundsObserved)
        put("matchesObserved", pm.matchesObserved)
        put("trickDeltaEma", pm.trickDeltaEma)
        put("aggressiveLeadEma", pm.aggressiveLeadEma)
        put("nilRiskEma", pm.nilRiskEma)
        put("spadeControlEma", pm.spadeControlEma)
        put("cutRateEma", pm.cutRateEma)
        put("highDiscardRateEma", pm.highDiscardRateEma)
    }

    private fun parsePartnerModel(partnerObj: JSONObject): PartnerPlaystyleModel = PartnerPlaystyleModel(
        roundsObserved = partnerObj.optInt("roundsObserved", 0),
        matchesObserved = partnerObj.optInt("matchesObserved", 0),
        trickDeltaEma = partnerObj.optDouble("trickDeltaEma", 0.0),
        aggressiveLeadEma = partnerObj.optDouble("aggressiveLeadEma", 0.5),
        nilRiskEma = partnerObj.optDouble("nilRiskEma", 0.35),
        spadeControlEma = partnerObj.optDouble("spadeControlEma", 0.35),
        cutRateEma = partnerObj.optDouble("cutRateEma", 0.25),
        highDiscardRateEma = partnerObj.optDouble("highDiscardRateEma", 0.30)
    )

    private fun serializeProfile(p: PlayerProfile): JSONObject {
        val statsByModeObj = JSONObject().apply {
            p.statsByMode.forEach { (mode, modeStats) ->
                put(mode.name, serializeStats(modeStats))
            }
        }
        val modelsByModeObj = JSONObject().apply {
            p.partnerModelsByMode.forEach { (mode, modeModel) ->
                put(mode.name, serializePartnerModel(modeModel))
            }
        }

        return JSONObject().apply {
            put("id", p.id)
            put("username", p.username)
            put("authProvider", p.authProvider.name)
            put("pinHash", p.pinHash ?: "")
            put("pinSalt", p.pinSalt ?: "")
            put("createdAtEpochMs", p.createdAtEpochMs)
            put("lastPlayedEpochMs", p.lastPlayedEpochMs)
            put("stats", serializeStats(p.stats))
            put("statsByMode", statsByModeObj)
            put("partnerModel", serializePartnerModel(p.partnerModel))
            put("partnerModelsByMode", modelsByModeObj)
        }
    }

    private fun parseProfile(obj: JSONObject): PlayerProfile {
        val stats = parseStats(obj.optJSONObject("stats") ?: JSONObject())
        val statsByMode = mutableMapOf<GameMode, ProfileStats>()
        val statsByModeObj = obj.optJSONObject("statsByMode")
        if (statsByModeObj != null) {
            val keys = statsByModeObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val mode = runCatching { GameMode.valueOf(key) }.getOrNull() ?: continue
                val sub = statsByModeObj.optJSONObject(key) ?: continue
                statsByMode[mode] = parseStats(sub)
            }
        }

        val partnerModel = parsePartnerModel(obj.optJSONObject("partnerModel") ?: JSONObject())
        val partnerModelsByMode = mutableMapOf<GameMode, PartnerPlaystyleModel>()
        val modelsByModeObj = obj.optJSONObject("partnerModelsByMode")
        if (modelsByModeObj != null) {
            val keys = modelsByModeObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val mode = runCatching { GameMode.valueOf(key) }.getOrNull() ?: continue
                val sub = modelsByModeObj.optJSONObject(key) ?: continue
                partnerModelsByMode[mode] = parsePartnerModel(sub)
            }
        }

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
            statsByMode = statsByMode,
            partnerModel = partnerModel,
            partnerModelsByMode = partnerModelsByMode
        )
    }

    companion object {
        private const val PREFS_NAME = "spades_profiles_prefs"
        private const val KEY_PROFILES_JSON = "profiles_json"
        private const val KEY_ACTIVE_PROFILE_ID = "active_profile_id"
        private const val KEY_LAST_GUEST_NAME = "last_guest_name"
    }
}
