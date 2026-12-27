package com.spades.game.core.profile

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
    val bagsAccumulated: Int = 0
)

/**
 * Observation captured for the human player (South) at the end of each completed round
 * so their AI partner (North) adapts to their bidding and trick-play habits.
 */
data class PartnerRoundObservation(
    val regularBid: Int? = null,
    val tricksWon: Int = 0,
    val bidNil: Boolean = false,
    val nilFailed: Boolean = false,
    val totalLeads: Int = 0,
    val aggressiveLeads: Int = 0,
    val spadeLeads: Int = 0
)

/**
 * Per-profile adaptive partner model persisted locally for signed-in accounts.
 */
@Serializable
data class PartnerPlaystyleModel(
    val roundsObserved: Int = 0,
    val trickDeltaEma: Double = 0.0,
    val aggressiveLeadEma: Double = 0.5,
    val nilRiskEma: Double = 0.35,
    val spadeControlEma: Double = 0.35
) {
    val syncPercent: Int
        get() = (roundsObserved * 10).coerceIn(0, 100)

    val confidence: Double
        get() = syncPercent / 100.0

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

    val nilCoverLabel: String
        get() = when {
            roundsObserved == 0 -> "Standard"
            nilRiskEma >= 0.55 -> "High Nil cover"
            else -> "Standard cover"
        }

    fun updatedWith(obs: PartnerRoundObservation): PartnerPlaystyleModel {
        val alpha = if (roundsObserved < 2) 0.45 else 0.25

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

        return PartnerPlaystyleModel(
            roundsObserved = roundsObserved + 1,
            trickDeltaEma = nextTrickDelta,
            aggressiveLeadEma = nextAggressiveLead,
            nilRiskEma = nextNilRisk,
            spadeControlEma = nextSpadeControl
        )
    }
}

/**
 * Persistent player profile record.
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
    val partnerModel: PartnerPlaystyleModel = PartnerPlaystyleModel()
)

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
