package com.spades.game.core.rules

import com.spades.game.core.model.Card
import com.spades.game.core.model.Suit
import com.spades.game.core.model.Trick

object LegalPlayValidator {

    /**
     * Determines whether [cardToPlay] is a legal play according to official Bicycle Cards Spades rules.
     *
     * @param hand The remaining cards held by the player.
     * @param cardToPlay The card the player intends to play.
     * @param currentTrick The active trick containing 0 to 3 already-played cards.
     * @param spadesBroken Whether Spades have already been broken this round.
     * @return True if the play is legal, false otherwise.
     */
    fun isLegal(
        hand: List<Card>,
        cardToPlay: Card,
        currentTrick: Trick,
        spadesBroken: Boolean
    ): Boolean {
        if (cardToPlay !in hand) return false

        val leadSuit = currentTrick.leadSuit

        return if (leadSuit == null) {
            // Player is leading the trick
            if (cardToPlay.isSpade) {
                // Spades can only be led if already broken, OR if the player holds ONLY spades
                spadesBroken || hand.all { it.isSpade }
            } else {
                // Any non-spade card can always be led
                true
            }
        } else {
            // Player is following suit
            val hasLeadSuit = hand.any { it.suit == leadSuit }
            if (hasLeadSuit) {
                // Strict follow-suit rule
                cardToPlay.suit == leadSuit
            } else {
                // Void in lead suit: player can trump with a Spade or discard any other suit
                true
            }
        }
    }

    /**
     * Returns the subset of [hand] that is legal to play on the [currentTrick].
     */
    fun getLegalCards(
        hand: List<Card>,
        currentTrick: Trick,
        spadesBroken: Boolean
    ): List<Card> {
        return hand.filter { isLegal(hand, it, currentTrick, spadesBroken) }
    }

    /**
     * Evaluates if a play breaks spades. Playing a Spade on an off-suit trick breaks Spades.
     */
    fun doesPlayBreakSpades(
        playedCard: Card,
        currentTrick: Trick,
        alreadyBroken: Boolean
    ): Boolean {
        if (alreadyBroken) return true
        if (!playedCard.isSpade) return false
        // Any spade played (whether cutting an off-suit lead or led under the only-spades exception) breaks spades
        return true
    }
}
