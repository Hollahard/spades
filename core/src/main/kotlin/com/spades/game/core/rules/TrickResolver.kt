package com.spades.game.core.rules

import com.spades.game.core.model.JokerMode
import com.spades.game.core.model.PlayedCard
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Trick

object TrickResolver {

    /**
     * Resolves the current winning play among all cards played so far in [trick].
     * Works for both incomplete tricks (1-3 cards) and complete tricks (4 cards).
     *
     * @param trick A trick containing at least 1 played card.
     * @param jokerMode Active Joker ranking variant (controls Big Joker, Little Joker, and 2♠ trump elevation).
     * @return The [PlayedCard] that is currently winning.
     */
    fun resolveCurrentWinner(
        trick: Trick,
        jokerMode: JokerMode = JokerMode.NONE
    ): PlayedCard {
        require(trick.plays.isNotEmpty()) { "Cannot resolve winner of empty trick" }

        val leadSuit = trick.leadSuit ?: error("Trick has no lead card")
        val spades = trick.plays.filter { it.card.isSpade }

        return if (spades.isNotEmpty()) {
            // Highest spade (or Joker / promoted 2♠) wins
            spades.maxBy { it.card.trumpStrength(jokerMode) }
        } else {
            // Highest card of led suit wins
            trick.plays
                .filter { it.card.suit == leadSuit }
                .maxBy { it.card.rank.value }
        }
    }

    /**
     * Resolves the winner of a completed [trick].
     *
     * @param trick A complete trick with exactly 4 played cards.
     * @return The [PlayedCard] that won the trick.
     */
    fun resolveWinner(
        trick: Trick,
        jokerMode: JokerMode = JokerMode.NONE
    ): PlayedCard {
        require(trick.isComplete) { "Cannot resolve winner of incomplete trick (contains ${trick.plays.size} cards)" }
        return resolveCurrentWinner(trick, jokerMode)
    }

    /**
     * Convenience method returning the [PlayerPosition] of the trick winner.
     */
    fun resolveWinningPlayer(
        trick: Trick,
        jokerMode: JokerMode = JokerMode.NONE
    ): PlayerPosition = resolveWinner(trick, jokerMode).player
}
