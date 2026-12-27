package com.spades.game.core.rules

import com.spades.game.core.model.Bid
import com.spades.game.core.model.Card
import com.spades.game.core.model.GameMode
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Team

object BiddingRulesValidator {

    /**
     * Returns the valid bids for [player] given their [hand], [gameMode], and already placed [existingBids].
     */
    fun getLegalBids(
        hand: List<Card>,
        player: PlayerPosition,
        existingBids: Map<PlayerPosition, Bid>,
        gameMode: GameMode,
        teamScores: Map<Team, Int> = emptyMap(),
        roundNumber: Int = 2,
        allowNil: Boolean = true,
        allowBlindNil: Boolean = true,
        playerScores: Map<PlayerPosition, Int> = emptyMap()
    ): List<Bid> {
        val spadesCount = hand.count { it.isSpade }

        return when (gameMode) {
            GameMode.STANDARD -> {
                val bids = mutableListOf<Bid>()
                if (allowNil) {
                    bids.add(Bid.Nil)
                }
                if (allowBlindNil && ScoreCalculator.isBlindNilAllowed(teamScores, player.team, roundNumber)) {
                    bids.add(Bid.BlindNil)
                }
                for (i in 1..13) {
                    bids.add(Bid.Regular(i))
                }
                bids
            }
            GameMode.CUTTHROAT -> {
                val bids = mutableListOf<Bid>()
                if (allowNil) {
                    bids.add(Bid.Nil)
                }
                if (allowBlindNil && ScoreCalculator.isCutthroatBlindNilAllowed(playerScores, player, roundNumber)) {
                    bids.add(Bid.BlindNil)
                }
                for (i in 1..13) {
                    bids.add(Bid.Regular(i))
                }
                bids
            }
            GameMode.MIRROR -> {
                // Bid is locked to the exact count of Spades in hand
                if (spadesCount == 0) {
                    listOf(Bid.Nil)
                } else {
                    listOf(Bid.Regular(spadesCount))
                }
            }
            GameMode.SUICIDE -> {
                val partnerBid = existingBids[player.partner]
                when (partnerBid) {
                    is Bid.Nil, is Bid.BlindNil -> {
                        // Partner bid Nil -> player MUST bid a standard contract (1..13)
                        (1..13).map { Bid.Regular(it) }
                    }
                    is Bid.Regular -> {
                        // Partner placed regular bid -> player MUST bid Nil
                        listOf(Bid.Nil)
                    }
                    null -> {
                        // Partner has not bid yet -> player can choose Nil or standard (1..13)
                        listOf(Bid.Nil) + (1..13).map { Bid.Regular(it) }
                    }
                }
            }
            GameMode.WHIZ -> {
                // Player must bid either exact count of Spades OR Nil
                if (spadesCount == 0) {
                    listOf(Bid.Nil)
                } else {
                    listOf(Bid.Nil, Bid.Regular(spadesCount))
                }
            }
        }
    }

    /**
     * Validates whether [bid] is legal according to [gameMode] and rules.
     */
    fun isBidLegal(
        bid: Bid,
        hand: List<Card>,
        player: PlayerPosition,
        existingBids: Map<PlayerPosition, Bid>,
        gameMode: GameMode,
        teamScores: Map<Team, Int> = emptyMap(),
        roundNumber: Int = 2,
        allowNil: Boolean = true,
        allowBlindNil: Boolean = true,
        playerScores: Map<PlayerPosition, Int> = emptyMap()
    ): Boolean {
        return bid in getLegalBids(
            hand = hand,
            player = player,
            existingBids = existingBids,
            gameMode = gameMode,
            teamScores = teamScores,
            roundNumber = roundNumber,
            allowNil = allowNil,
            allowBlindNil = allowBlindNil,
            playerScores = playerScores
        )
    }
}
