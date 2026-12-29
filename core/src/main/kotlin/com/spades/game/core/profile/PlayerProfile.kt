package com.spades.game.core.profile

import com.spades.game.core.model.GameMode
import kotlinx.serialization.Serializable

/**
 * Authentication method backing a player profile or friends-only table seat.
 */
enum class AuthProvider {
    LOCAL_PIN,
    FRIEND_BOOTH
}

/**
 * Career performance metrics tracked for a signed-in player profile.
 */
data class ProfileStats(
    val gamesPlayed: Int = 0,
    val gamesWon: Int = 0,
    val gamesLost: Int = 0,
    val currentWinStreak: Int = 0,
    val bestWinStreak: Int = 0,
    val roundsPlayed: Int = 0,
    val highestMatchScore: Int = 0,
    val cumulativePointsScored: Long = 0L,
    val nilBidsAttempted: Int = 0,
    val nilBidsMade: Int = 0,
    val moonShotsMade: Int = 0,
    val tramClaims: Int = 0,
    val totalBags: Int = 0
) {
    val winRatePercent: Int
        get() = if (gamesPlayed == 0) 0 else (gamesWon * 100) / gamesPlayed

    fun withMatchResult(record: MatchResultRecord): ProfileStats {
        val newGamesPlayed = gamesPlayed + 1
        val newGamesWon = if (record.won) gamesWon + 1 else gamesWon
        val newGamesLost = if (record.won) gamesLost else gamesLost + 1
        val newStreak = if (record.won) currentWinStreak + 1 else 0
        val newBestStreak = maxOf(bestWinStreak, newStreak)

        return copy(
            gamesPlayed = newGamesPlayed,
            gamesWon = newGamesWon,
            gamesLost = newGamesLost,
            currentWinStreak = newStreak,
            bestWinStreak = newBestStreak,
            roundsPlayed = roundsPlayed + record.roundsPlayed,
            highestMatchScore = maxOf(highestMatchScore, record.teamScore),
            cumulativePointsScored = cumulativePointsScored + record.teamScore,
            nilBidsAttempted = nilBidsAttempted + record.nilAttempted,
            nilBidsMade = nilBidsMade + record.nilMade,
            moonShotsMade = moonShotsMade + record.moonShotsMade,
            tramClaims = tramClaims + record.tramClaims,
            totalBags = totalBags + record.bagsAccumulated
        )
    }
}

/**
 * Completed match metrics recorded at GAME_OVER for signed-in profiles.
 */
data class MatchResultRecord(
    val won: Boolean,
    val teamScore: Int,
    val roundsPlayed: Int,
    val nilAttempted: Int = 0,
    val nilMade: Int = 0,
    val moonShotsMade: Int = 0,
    val tramClaims: Int = 0,
    val bagsAccumulated: Int = 0,
    val mode: GameMode = GameMode.STANDARD
)

/**
 * Observation captured for the human player (South) at the end of each completed round
 * so their AI partner (North) and opponents (East/West) adapt to their bidding, leading,
 * cutting, and discard habits.
 */
data class PartnerRoundObservation(
    val regularBid: Int? = null,
    val tricksWon: Int = 0,
    val bidNil: Boolean = false,
    val nilFailed: Boolean = false,
    val totalLeads: Int = 0,
    val aggressiveLeads: Int = 0,
    val spadeLeads: Int = 0,
    val cutOpportunities: Int = 0,
    val spadeCuts: Int = 0,
    val discardOpportunities: Int = 0,
    val highDiscards: Int = 0
)

/**
 * Per-profile, per-mode adaptive playstyle model stored using fixed-size rolling EMAs
 * (~200 bytes per mode — constant O(1) memory with no raw history accumulation).
 *
 * Collects observations starting Match 1, activates after [WARMUP_MATCHES] (3) completed
 * matches in that mode, and continues refining up to [MAX_LEARNING_MATCHES] (200) matches.
 */
@Serializable
data class PartnerPlaystyleModel(
    val roundsObserved: Int = 0,
    val matchesObserved: Int = 0,
    val trickDeltaEma: Double = 0.0,
    val aggressiveLeadEma: Double = 0.5,
    val nilRiskEma: Double = 0.35,
    val spadeControlEma: Double = 0.35,
    val cutRateEma: Double = 0.25,
    val highDiscardRateEma: Double = 0.30
) {
    /**
     * AI decisions only start adapting once the player completes at least [WARMUP_MATCHES] matches in this mode.
     */
    val isActive: Boolean
        get() = matchesObserved >= WARMUP_MATCHES

    val isCapped: Boolean
        get() = matchesObserved >= MAX_LEARNING_MATCHES

    val syncPercent: Int
        get() = ((matchesObserved.toDouble() / WARMUP_MATCHES) * 100.0).toInt().coerceIn(0, 100)

    val confidence: Double
        get() = if (!isActive) {
            0.0
        } else {
            ((matchesObserved - WARMUP_MATCHES + 1).toDouble() / 20.0).coerceIn(0.25, 1.0)
        }

    val learningStatusLabel: String
        get() = when {
            matchesObserved < WARMUP_MATCHES -> "Calibrating ($matchesObserved/$WARMUP_MATCHES games)"
            matchesObserved >= MAX_LEARNING_MATCHES -> "Learned ($MAX_LEARNING_MATCHES/$MAX_LEARNING_MATCHES games)"
            else -> "Active ($matchesObserved/$MAX_LEARNING_MATCHES games)"
        }

    val biddingTendencyLabel: String
        get() = when {
            roundsObserved == 0 -> "Calibrating..."
            trickDeltaEma >= 0.45 -> "Underbids (+bags)"
            trickDeltaEma <= -0.45 -> "Aggressive bidder"
            else -> "Balanced bidder"
        }

    val playStyleLabel: String
        get() = when {
            roundsObserved == 0 -> "Calibrating..."
            aggressiveLeadEma >= 0.62 -> "Leads high winners"
            spadeControlEma >= 0.45 -> "Spade-heavy control"
            else -> "Steady / patient"
        }

    val cutTendencyLabel: String
        get() = when {
            roundsObserved == 0 -> "Calibrating..."
            cutRateEma >= 0.50 -> "Frequent cutter"
            cutRateEma <= 0.20 -> "Rarely cuts"
            else -> "Balanced cuts"
        }

    val discardStyleLabel: String
        get() = when {
            roundsObserved == 0 -> "Calibrating..."
            highDiscardRateEma >= 0.50 -> "Dumps high cards"
            else -> "Saves high cards"
        }

    val nilCoverLabel: String
        get() = when {
            roundsObserved == 0 -> "Standard"
            nilRiskEma >= 0.55 -> "High Nil cover"
            else -> "Standard cover"
        }

    fun updatedWith(obs: PartnerRoundObservation): PartnerPlaystyleModel {
        if (isCapped) return this
        val alpha = when {
            matchesObserved < WARMUP_MATCHES -> 0.40
            matchesObserved < 25 -> 0.22
            else -> 0.12
        }

        val nextTrickDelta = if (obs.regularBid != null) {
            val delta = (obs.tricksWon - obs.regularBid).toDouble().coerceIn(-4.0, 4.0)
            if (roundsObserved == 0) delta else (1.0 - alpha) * trickDeltaEma + alpha * delta
        } else {
            trickDeltaEma
        }

        val nextAggressiveLead = if (obs.totalLeads > 0) {
            val rate = (obs.aggressiveLeads.toDouble() / obs.totalLeads).coerceIn(0.0, 1.0)
            (1.0 - alpha) * aggressiveLeadEma + alpha * rate
        } else {
            aggressiveLeadEma
        }

        val nextSpadeControl = if (obs.totalLeads > 0) {
            val rate = (obs.spadeLeads.toDouble() / obs.totalLeads).coerceIn(0.0, 1.0)
            (1.0 - alpha) * spadeControlEma + alpha * rate
        } else {
            spadeControlEma
        }

        val nextNilRisk = if (obs.bidNil) {
            val target = if (obs.nilFailed) 1.0 else 0.20
            (1.0 - 0.35) * nilRiskEma + 0.35 * target
        } else {
            nilRiskEma
        }

        val nextCutRate = if (obs.cutOpportunities > 0) {
            val rate = (obs.spadeCuts.toDouble() / obs.cutOpportunities).coerceIn(0.0, 1.0)
            (1.0 - alpha) * cutRateEma + alpha * rate
        } else {
            cutRateEma
        }

        val nextHighDiscard = if (obs.discardOpportunities > 0) {
            val rate = (obs.highDiscards.toDouble() / obs.discardOpportunities).coerceIn(0.0, 1.0)
            (1.0 - alpha) * highDiscardRateEma + alpha * rate
        } else {
            highDiscardRateEma
        }

        return copy(
            roundsObserved = roundsObserved + 1,
            trickDeltaEma = nextTrickDelta,
            aggressiveLeadEma = nextAggressiveLead,
            nilRiskEma = nextNilRisk,
            spadeControlEma = nextSpadeControl,
            cutRateEma = nextCutRate,
            highDiscardRateEma = nextHighDiscard
        )
    }

    fun withMatchCompleted(): PartnerPlaystyleModel =
        if (matchesObserved >= MAX_LEARNING_MATCHES) this else copy(matchesObserved = matchesObserved + 1)

    companion object {
        const val WARMUP_MATCHES = 3
        const val MAX_LEARNING_MATCHES = 200
    }
}

/**
 * Persistent player profile record with combined and per-mode stats & adaptive AI models.
 */
data class PlayerProfile(
    val id: String,
    val username: String,
    val authProvider: AuthProvider = AuthProvider.LOCAL_PIN,
    val pinHash: String? = null,
    val pinSalt: String? = null,
    val createdAtEpochMs: Long,
    val lastPlayedEpochMs: Long,
    val stats: ProfileStats = ProfileStats(),
    val statsByMode: Map<GameMode, ProfileStats> = emptyMap(),
    val partnerModel: PartnerPlaystyleModel = PartnerPlaystyleModel(),
    val partnerModelsByMode: Map<GameMode, PartnerPlaystyleModel> = emptyMap()
) {
    fun statsForMode(mode: GameMode): ProfileStats = statsByMode[mode] ?: ProfileStats()

    fun partnerModelForMode(mode: GameMode): PartnerPlaystyleModel =
        partnerModelsByMode[mode] ?: if (mode == GameMode.STANDARD) partnerModel else PartnerPlaystyleModel()
}

/**
 * Represents the active player session in the Lobby and on the Spades table.
 */
sealed class ActiveSession {
    abstract val displayName: String

    data class Guest(override val displayName: String = "Guest") : ActiveSession()
    data class SignedIn(val profile: PlayerProfile) : ActiveSession() {
        override val displayName: String get() = profile.username
    }
}
