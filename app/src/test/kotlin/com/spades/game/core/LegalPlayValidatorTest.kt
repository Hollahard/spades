package com.spades.game.core

import com.spades.game.core.model.Card
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Rank
import com.spades.game.core.model.Suit
import com.spades.game.core.model.Trick
import com.spades.game.core.rules.LegalPlayValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegalPlayValidatorTest {

    private val aceSpades = Card(Suit.SPADES, Rank.ACE)
    private val tenSpades = Card(Suit.SPADES, Rank.TEN)
    private val kingHearts = Card(Suit.HEARTS, Rank.KING)
    private val twoHearts = Card(Suit.HEARTS, Rank.TWO)
    private val queenClubs = Card(Suit.CLUBS, Rank.QUEEN)
    private val jackDiamonds = Card(Suit.DIAMONDS, Rank.JACK)

    @Test
    fun leading_nonSpade_alwaysLegal() {
        val hand = listOf(aceSpades, kingHearts, queenClubs)
        val trick = Trick(trickNumber = 1)

        assertTrue(LegalPlayValidator.isLegal(hand, kingHearts, trick, spadesBroken = false))
        assertTrue(LegalPlayValidator.isLegal(hand, queenClubs, trick, spadesBroken = false))
    }

    @Test
    fun leading_spade_whenUnbrokenAndHasOtherSuits_isIllegal() {
        val hand = listOf(aceSpades, kingHearts, queenClubs)
        val trick = Trick(trickNumber = 1)

        // Spades unbroken and player has hearts/clubs -> cannot lead Spade
        assertFalse(LegalPlayValidator.isLegal(hand, aceSpades, trick, spadesBroken = false))
    }

    @Test
    fun leading_spade_whenSpadesBroken_isLegal() {
        val hand = listOf(aceSpades, kingHearts, queenClubs)
        val trick = Trick(trickNumber = 3)

        // Spades broken -> leading spade is legal
        assertTrue(LegalPlayValidator.isLegal(hand, aceSpades, trick, spadesBroken = true))
    }

    @Test
    fun leading_spade_whenPlayerHoldsOnlySpades_isLegalEvenIfUnbroken() {
        val hand = listOf(aceSpades, tenSpades) // ONLY spades
        val trick = Trick(trickNumber = 1)

        // Bicycle exception: player holding ONLY spades can lead spades
        assertTrue(LegalPlayValidator.isLegal(hand, aceSpades, trick, spadesBroken = false))
        assertTrue(LegalPlayValidator.isLegal(hand, tenSpades, trick, spadesBroken = false))
    }

    @Test
    fun following_mustFollowLedSuitIfAble() {
        val hand = listOf(kingHearts, twoHearts, queenClubs, aceSpades)
        val trick = Trick(trickNumber = 1).withPlay(PlayerPosition.WEST, Card(Suit.HEARTS, Rank.FIVE))

        // Must play hearts
        assertTrue(LegalPlayValidator.isLegal(hand, kingHearts, trick, spadesBroken = false))
        assertTrue(LegalPlayValidator.isLegal(hand, twoHearts, trick, spadesBroken = false))

        // Playing clubs or spades while holding hearts is illegal (reneging)
        assertFalse(LegalPlayValidator.isLegal(hand, queenClubs, trick, spadesBroken = false))
        assertFalse(LegalPlayValidator.isLegal(hand, aceSpades, trick, spadesBroken = false))
    }

    @Test
    fun following_whenVoidInLedSuit_canTrumpOrDiscardAnyCard() {
        val hand = listOf(queenClubs, jackDiamonds, aceSpades) // Void in Hearts
        val trick = Trick(trickNumber = 1).withPlay(PlayerPosition.WEST, Card(Suit.HEARTS, Rank.FIVE))

        // Player has no hearts, so can play Spade (trump) or Diamonds/Clubs (discard)
        assertTrue(LegalPlayValidator.isLegal(hand, aceSpades, trick, spadesBroken = false))
        assertTrue(LegalPlayValidator.isLegal(hand, queenClubs, trick, spadesBroken = false))
        assertTrue(LegalPlayValidator.isLegal(hand, jackDiamonds, trick, spadesBroken = false))
    }

    @Test
    fun getLegalCards_returnsOnlyValidCards() {
        val hand = listOf(kingHearts, queenClubs, aceSpades)
        val trick = Trick(trickNumber = 1).withPlay(PlayerPosition.WEST, Card(Suit.HEARTS, Rank.FIVE))

        val legal = LegalPlayValidator.getLegalCards(hand, trick, spadesBroken = false)
        assertEquals(listOf(kingHearts), legal)
    }

    @Test
    fun doesPlayBreakSpades_whenSpadePlayedOnNonSpadeTrick() {
        val trick = Trick(trickNumber = 1).withPlay(PlayerPosition.WEST, Card(Suit.HEARTS, Rank.FIVE))

        assertTrue(LegalPlayValidator.doesPlayBreakSpades(aceSpades, trick, alreadyBroken = false))
        assertFalse(LegalPlayValidator.doesPlayBreakSpades(queenClubs, trick, alreadyBroken = false))
    }

    @Test
    fun cardNotInHand_isNeverLegal() {
        val hand = listOf(kingHearts, twoHearts)
        val trick = Trick(trickNumber = 1)

        assertFalse(LegalPlayValidator.isLegal(hand, aceSpades, trick, spadesBroken = true))
    }
}
