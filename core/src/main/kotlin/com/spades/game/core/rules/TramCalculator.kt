package com.spades.game.core.rules

import com.spades.game.core.model.Card
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Suit
import com.spades.game.core.model.Team
import com.spades.game.core.state.GamePhase
import com.spades.game.core.state.SpadesGameState

/**
 * Evaluates whether a partnership can claim "The Rest Are Mine!" (TRAM).
 *
 * A claim is valid if and only if the claiming team is mathematically guaranteed
 * to win every remaining trick in the round, regardless of the order of play.
 */
object TramCalculator {

    /**
     * Returns true only when [claimingTeam] is allowed to use the TRAM auto-claim
     * button (strictly single-player vs AI mode, plus mathematical guarantee).
     */
    fun canClaimTram(state: SpadesGameState, claimingTeam: Team): Boolean {
        if (state.matchPlayMode.isMultiplayer) return false
        return hasGuaranteedRest(state, claimingTeam)
    }

    /**
     * Pure mathematical check for whether [claimingTeam] is guaranteed to win every
     * remaining trick if played correctly. Used for both solo auto-claim and private
     * multiplayer advisory notices.
     */
    fun hasGuaranteedRest(state: SpadesGameState, claimingTeam: Team): Boolean {
        if (state.phase != GamePhase.PLAYING) return false
        if (!state.currentTrick.isEmpty) return false // Valid between tricks

        val claimingPlayers = claimingTeam.members
        val opposingPlayers = claimingTeam.opponent.members

        val claimingHand = claimingPlayers.flatMap { pos: PlayerPosition -> state.hands[pos] ?: emptyList() }
        val opposingHand = opposingPlayers.flatMap { pos: PlayerPosition -> state.hands[pos] ?: emptyList() }

        val remainingTricks = state.hands[claimingPlayers.first()]?.size ?: 0
        if (remainingTricks <= 0) return false
        if (claimingHand.size != remainingTricks * 2) return false

        val claimingSpades = claimingHand.filter { card: Card -> card.suit == Suit.SPADES }
        val opposingSpades = opposingHand.filter { card: Card -> card.suit == Suit.SPADES }

        // Strategy 1: Spade Dominance / Run
        // Claiming team holds at least as many Spades as remaining tricks,
        // AND holds the undisputed top Spades capable of exhausting all opponent Spades.
        if (claimingSpades.size >= remainingTricks) {
            if (opposingSpades.isEmpty()) {
                return true
            }

            val allSpades = (claimingSpades + opposingSpades).sortedByDescending { it.rank.value }
            val numOpponentSpades = opposingSpades.size

            // Claiming team must hold the top `numOpponentSpades` spades to guarantee stripping them
            val topSpadesHeldByClaiming = allSpades.take(numOpponentSpades).all { spade: Card ->
                claimingSpades.contains(spade)
            }

            if (topSpadesHeldByClaiming) {
                return true
            }
        }

        // Strategy 2: Absolute Boss Off-Suit Cards with Opponents Void in Spades
        // Opponents have 0 Spades. In every non-trump suit where opponents hold cards,
        // claiming team holds only cards strictly higher than opponents' highest card,
        // or claiming team is void and has Spades to trump.
        if (opposingSpades.isEmpty()) {
            val nonTrumpSuits = listOf(Suit.HEARTS, Suit.DIAMONDS, Suit.CLUBS)
            val allSuitsDominated = nonTrumpSuits.all { suit: Suit ->
                val oppSuitCards = opposingHand.filter { card: Card -> card.suit == suit }
                if (oppSuitCards.isEmpty()) {
                    true
                } else {
                    val maxOppRank = oppSuitCards.maxOf { card: Card -> card.rank.value }
                    val claimSuitCards = claimingHand.filter { card: Card -> card.suit == suit }
                    if (claimSuitCards.isEmpty()) {
                        claimingSpades.isNotEmpty()
                    } else {
                        val minClaimRank = claimSuitCards.minOf { card: Card -> card.rank.value }
                        minClaimRank > maxOppRank
                    }
                }
            }

            if (allSuitsDominated) {
                return true
            }
        }

        return false
    }
}
