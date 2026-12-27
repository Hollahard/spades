package com.spades.game.core.rules

import com.spades.game.core.model.Bid
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Team

data class TeamRoundScore(
    val team: Team,
    val contractBid: Int,
    val regularTricksWon: Int,
    val nilMade: Boolean?,
    val nilBonusOrPenalty: Int,
    val contractPoints: Int,
    val bagPoints: Int,
    val bagPenalty: Int,
    val roundTotal: Int,
    val newTotalScore: Int,
    val newCumulativeBags: Int
)

data class PlayerRoundScore(
    val player: PlayerPosition,
    val contractBid: Int,
    val tricksWon: Int,
    val nilMade: Boolean?,
    val nilBonusOrPenalty: Int,
    val contractPoints: Int,
    val bagPoints: Int,
    val bagPenalty: Int,
    val roundTotal: Int,
    val newTotalScore: Int,
    val newCumulativeBags: Int
)

object ScoreCalculator {

    const val WINNING_SCORE = 500
    val TARGET_SCORE_OPTIONS = listOf(200, 300, 500)
    const val BAG_PENALTY_THRESHOLD = 10
    const val BAG_PENALTY_POINTS = 100
    const val NIL_BONUS_POINTS = 100
    const val NIL_PENALTY_POINTS = 100
    const val BLIND_NIL_BONUS_POINTS = 200
    const val BLIND_NIL_PENALTY_POINTS = 200
    const val MOON_SHOT_POINTS = 200
    const val BLIND_NIL_DEFICIT_THRESHOLD = 100

    /**
     * Calculates the round scores and updated cumulative standings for both teams.
     *
     * @param bids Map of player positions to their respective [Bid].
     * @param tricksWon Map of player positions to the count of tricks they won in this round (summing to 13).
     * @param currentTotalScores Map of teams to their current score prior to this round.
     * @param currentCumulativeBags Map of teams to their current bag count (0-9) prior to this round.
     */
    fun calculateRoundScores(
        bids: Map<PlayerPosition, Bid>,
        tricksWon: Map<PlayerPosition, Int>,
        currentTotalScores: Map<Team, Int>,
        currentCumulativeBags: Map<Team, Int>,
        bagPenaltyEnabled: Boolean = true
    ): Map<Team, TeamRoundScore> {
        return Team.entries.associateWith { team ->
            calculateTeamScore(
                team = team,
                bids = bids,
                tricksWon = tricksWon,
                currentScore = currentTotalScores[team] ?: 0,
                currentBags = currentCumulativeBags[team] ?: 0,
                bagPenaltyEnabled = bagPenaltyEnabled
            )
        }
    }

    private fun calculateTeamScore(
        team: Team,
        bids: Map<PlayerPosition, Bid>,
        tricksWon: Map<PlayerPosition, Int>,
        currentScore: Int,
        currentBags: Int,
        bagPenaltyEnabled: Boolean = true
    ): TeamRoundScore {
        val players = PlayerPosition.entries.filter { it.team == team }
        var contractBid = 0
        var nilBonusOrPenalty = 0
        var nilMadeResult: Boolean? = null
        var totalTricksForContract = 0

        for (player in players) {
            val bid = bids[player] ?: Bid.Regular(1)
            val won = tricksWon[player] ?: 0

            when (bid) {
                is Bid.Nil -> {
                    val made = won == 0
                    nilMadeResult = if (nilMadeResult == null) made else (nilMadeResult && made)
                    if (made) {
                        nilBonusOrPenalty += NIL_BONUS_POINTS
                    } else {
                        nilBonusOrPenalty -= NIL_PENALTY_POINTS
                        // Under Bicycle rules, tricks taken by failed nil bidder count toward team contract
                        totalTricksForContract += won
                    }
                }
                is Bid.BlindNil -> {
                    val made = won == 0
                    nilMadeResult = if (nilMadeResult == null) made else (nilMadeResult && made)
                    if (made) {
                        nilBonusOrPenalty += BLIND_NIL_BONUS_POINTS
                    } else {
                        nilBonusOrPenalty -= BLIND_NIL_PENALTY_POINTS
                        // Under Bicycle rules, tricks taken by failed nil bidder count toward team contract
                        totalTricksForContract += won
                    }
                }
                is Bid.Regular -> {
                    contractBid += bid.tricks
                    totalTricksForContract += won
                }
            }
        }

        val contractPoints: Int
        val bagPoints: Int
        val roundBags: Int

        if (contractBid == 13) {
            // Hardwood Spades / Bicycle "Shooting the Moon" rule:
            // Taking all 13 tricks awards +200 bonus. Failing awards -200 penalty.
            if (totalTricksForContract == 13) {
                contractPoints = MOON_SHOT_POINTS
            } else {
                contractPoints = -MOON_SHOT_POINTS
            }
            bagPoints = 0
            roundBags = 0
        } else if (contractBid == 0 && nilMadeResult != null) {
            // Both players bid Nil or single nil with 0 team contract
            contractPoints = 0
            bagPoints = totalTricksForContract
            roundBags = totalTricksForContract
        } else if (totalTricksForContract >= contractBid) {
            // Made contract
            contractPoints = contractBid * 10
            roundBags = totalTricksForContract - contractBid
            bagPoints = roundBags
        } else {
            // Set (failed contract)
            contractPoints = -contractBid * 10
            bagPoints = 0
            roundBags = 0
        }

        // Cumulative bags & penalty calculation
        val totalBagsAccumulated = currentBags + roundBags
        val bagPenalty: Int
        val newBags: Int

        if (bagPenaltyEnabled && totalBagsAccumulated >= BAG_PENALTY_THRESHOLD) {
            val penaltyOccurrences = totalBagsAccumulated / BAG_PENALTY_THRESHOLD
            bagPenalty = -penaltyOccurrences * BAG_PENALTY_POINTS
            newBags = totalBagsAccumulated % BAG_PENALTY_THRESHOLD
        } else {
            bagPenalty = 0
            newBags = totalBagsAccumulated
        }

        val roundTotal = nilBonusOrPenalty + contractPoints + bagPoints + bagPenalty
        val newTotalScore = currentScore + roundTotal

        return TeamRoundScore(
            team = team,
            contractBid = contractBid,
            regularTricksWon = totalTricksForContract,
            nilMade = nilMadeResult,
            nilBonusOrPenalty = nilBonusOrPenalty,
            contractPoints = contractPoints,
            bagPoints = bagPoints,
            bagPenalty = bagPenalty,
            roundTotal = roundTotal,
            newTotalScore = newTotalScore,
            newCumulativeBags = newBags
        )
    }

    fun isGameOver(scores: Map<Team, Int>, winningScore: Int = WINNING_SCORE): Boolean {
        return scores.values.any { it >= winningScore || it <= -winningScore }
    }

    /**
     * Standard tournament Blind Nil eligibility: disallowed on the very first hand of a game
     * ([roundNumber] <= 1), and permitted in Round 2+ when the team's score is
     * zero or negative (`<= 0`) or trailing by at least [BLIND_NIL_DEFICIT_THRESHOLD] points.
     */
    fun isBlindNilAllowed(
        teamScores: Map<Team, Int>,
        team: Team,
        roundNumber: Int = 2
    ): Boolean {
        if (roundNumber <= 1) return false
        val myScore = teamScores[team] ?: 0
        val opponentScore = teamScores[team.opponent] ?: 0
        return myScore <= 0 || (opponentScore - myScore) >= BLIND_NIL_DEFICIT_THRESHOLD
    }

    fun getWinningTeam(scores: Map<Team, Int>, winningScore: Int = WINNING_SCORE): Team? {
        if (!isGameOver(scores, winningScore)) return null
        val ns = scores[Team.NORTH_SOUTH] ?: 0
        val ew = scores[Team.EAST_WEST] ?: 0
        return when {
            ns > ew -> Team.NORTH_SOUTH
            ew > ns -> Team.EAST_WEST
            else -> null // Tie at or above target score (play continues in standard rules)
        }
    }

    /**
     * Computes individual Cutthroat Spades round scores across all 4 independent seats.
     */
    fun calculateCutthroatRoundScores(
        bids: Map<PlayerPosition, Bid>,
        tricksWon: Map<PlayerPosition, Int>,
        currentPlayerScores: Map<PlayerPosition, Int>,
        currentPlayerBags: Map<PlayerPosition, Int>,
        bagPenaltyEnabled: Boolean = true,
        bagPenaltyThreshold: Int = BAG_PENALTY_THRESHOLD
    ): Map<PlayerPosition, PlayerRoundScore> {
        val threshold = bagPenaltyThreshold.coerceAtLeast(1)
        return PlayerPosition.entries.associateWith { pos ->
            val bid = bids[pos] ?: Bid.Regular(1)
            val won = tricksWon[pos] ?: 0
            val currentScore = currentPlayerScores[pos] ?: 0
            val currentBags = currentPlayerBags[pos] ?: 0

            var contractBid = 0
            var nilMade: Boolean? = null
            var nilBonusOrPenalty = 0
            var contractPoints = 0
            var bagPoints = 0
            var roundBags = 0

            when (bid) {
                is Bid.Nil -> {
                    val made = won == 0
                    nilMade = made
                    nilBonusOrPenalty = if (made) NIL_BONUS_POINTS else -NIL_PENALTY_POINTS
                    bagPoints = if (made) 0 else won
                    roundBags = bagPoints
                }
                is Bid.BlindNil -> {
                    val made = won == 0
                    nilMade = made
                    nilBonusOrPenalty = if (made) BLIND_NIL_BONUS_POINTS else -BLIND_NIL_PENALTY_POINTS
                    bagPoints = if (made) 0 else won
                    roundBags = bagPoints
                }
                is Bid.Regular -> {
                    contractBid = bid.tricks
                    if (contractBid == 13) {
                        contractPoints = if (won == 13) MOON_SHOT_POINTS else -MOON_SHOT_POINTS
                    } else if (won >= contractBid) {
                        contractPoints = contractBid * 10
                        roundBags = won - contractBid
                        bagPoints = roundBags
                    } else {
                        contractPoints = -contractBid * 10
                    }
                }
            }

            val totalBagsAccumulated = currentBags + roundBags
            val bagPenalty: Int
            val newBags: Int
            if (bagPenaltyEnabled && totalBagsAccumulated >= threshold) {
                val penaltyOccurrences = totalBagsAccumulated / threshold
                bagPenalty = -penaltyOccurrences * BAG_PENALTY_POINTS
                newBags = totalBagsAccumulated % threshold
            } else {
                bagPenalty = 0
                newBags = totalBagsAccumulated
            }

            val roundTotal = nilBonusOrPenalty + contractPoints + bagPoints + bagPenalty
            PlayerRoundScore(
                player = pos,
                contractBid = contractBid,
                tricksWon = won,
                nilMade = nilMade,
                nilBonusOrPenalty = nilBonusOrPenalty,
                contractPoints = contractPoints,
                bagPoints = bagPoints,
                bagPenalty = bagPenalty,
                roundTotal = roundTotal,
                newTotalScore = currentScore + roundTotal,
                newCumulativeBags = newBags
            )
        }
    }

    fun isCutthroatBlindNilAllowed(
        playerScores: Map<PlayerPosition, Int>,
        player: PlayerPosition,
        roundNumber: Int = 2
    ): Boolean {
        if (roundNumber <= 1) return false
        val myScore = playerScores[player] ?: 0
        val leaderScore = playerScores.values.maxOrNull() ?: 0
        return myScore <= 0 || (leaderScore - myScore) >= BLIND_NIL_DEFICIT_THRESHOLD
    }

    fun isCutthroatGameOver(
        playerScores: Map<PlayerPosition, Int>,
        winningScore: Int = WINNING_SCORE
    ): Boolean = playerScores.values.any { it >= winningScore || it <= -winningScore }

    fun getWinningPlayer(
        playerScores: Map<PlayerPosition, Int>,
        winningScore: Int = WINNING_SCORE
    ): PlayerPosition? {
        if (!isCutthroatGameOver(playerScores, winningScore)) return null
        val topScore = playerScores.values.maxOrNull() ?: return null
        val leaders = playerScores.entries.filter { it.value == topScore }
        return if (leaders.size == 1) leaders.first().key else null
    }
}
