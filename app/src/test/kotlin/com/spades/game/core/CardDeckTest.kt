package com.spades.game.core

import com.spades.game.core.model.Card
import com.spades.game.core.model.Deck
import com.spades.game.core.model.JokerMode
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Rank
import com.spades.game.core.model.Suit
import com.spades.game.core.model.sortedWithAlternatingColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CardDeckTest {

    @Test
    fun standardDeck_contains52UniqueCards() {
        val deck = Deck.standard52()
        assertEquals(52, deck.size)
        assertEquals(52, deck.toSet().size)

        for (suit in Suit.entries) {
            val suitCards = deck.filter { it.suit == suit }
            assertEquals(13, suitCards.size)
            assertEquals(13, suitCards.map { it.rank }.toSet().size)
        }
    }

    @Test
    fun deal_distributes13CardsToEachOf4Players() {
        val deck = Deck()
        val hands = deck.deal()

        assertEquals(4, hands.size)
        val allDealtCards = mutableListOf<Card>()

        for (position in PlayerPosition.entries) {
            val hand = hands[position]
            assertTrue("Hand for $position should exist", hand != null)
            assertEquals(13, hand!!.size)
            allDealtCards.addAll(hand)
        }

        // All 52 cards must be unique across all 4 hands
        assertEquals(52, allDealtCards.size)
        assertEquals(52, allDealtCards.toSet().size)
    }

    @Test
    fun cards_areSortedBySuitThenRank() {
        val twoSpades = Card(Suit.SPADES, Rank.TWO)
        val aceSpades = Card(Suit.SPADES, Rank.ACE)
        val aceHearts = Card(Suit.HEARTS, Rank.ACE)
        val kingHearts = Card(Suit.HEARTS, Rank.KING)

        assertTrue(twoSpades < aceSpades)
        assertTrue(kingHearts < aceHearts)
        assertTrue(aceHearts < twoSpades) // Hearts ordinal < Spades ordinal
    }

    @Test
    fun sortedWithAlternatingColors_alternatesBlackAndRedSuits() {
        val mixedHand = listOf(
            Card(Suit.DIAMONDS, Rank.ACE),
            Card(Suit.HEARTS, Rank.KING),
            Card(Suit.SPADES, Rank.ACE),
            Card(Suit.CLUBS, Rank.TEN),
            Card(Suit.DIAMONDS, Rank.TWO),
            Card(Suit.SPADES, Rank.TWO)
        )

        val sorted = mixedHand.sortedWithAlternatingColors()
        val suitSequence = sorted.map { it.suit }.distinct()
        assertEquals(listOf(Suit.SPADES, Suit.HEARTS, Suit.CLUBS, Suit.DIAMONDS), suitSequence)

        val spadeRanks = sorted.filter { it.suit == Suit.SPADES }.map { it.rank.value }
        assertEquals(listOf(Rank.TWO.value, Rank.ACE.value), spadeRanks)
    }

    @Test
    fun jokerDecks_swapTwoOfClubsAndHeartsForBigAndLittleJokers_keeping52Cards() {
        listOf(JokerMode.TWO_JOKERS, JokerMode.THREE_JOKERS_DEUCE).forEach { jm ->
            val deck = Deck.buildDeck(jm)
            assertEquals(52, deck.size)
            assertEquals(52, deck.toSet().size)
            assertFalse(deck.contains(Card(Suit.CLUBS, Rank.TWO)))
            assertFalse(deck.contains(Card(Suit.HEARTS, Rank.TWO)))
            assertTrue(deck.contains(Card(Suit.SPADES, Rank.BIG_JOKER)))
            assertTrue(deck.contains(Card(Suit.SPADES, Rank.LITTLE_JOKER)))
            assertTrue(deck.contains(Card(Suit.SPADES, Rank.TWO)))

            val hands = Deck().deal(jm)
            assertEquals(13, hands[PlayerPosition.SOUTH]?.size)
            assertEquals(52, hands.values.flatten().toSet().size)
        }
    }

    @Test
    fun sortedWithAlternatingColors_threeJokerDeuce_ordersSpadesThroughBigJoker() {
        val spades = listOf(
            Card(Suit.SPADES, Rank.BIG_JOKER),
            Card(Suit.SPADES, Rank.TWO),
            Card(Suit.SPADES, Rank.ACE),
            Card(Suit.SPADES, Rank.LITTLE_JOKER),
            Card(Suit.SPADES, Rank.KING)
        )
        val sorted = spades.sortedWithAlternatingColors(JokerMode.THREE_JOKERS_DEUCE)
        assertEquals(
            listOf(Rank.KING, Rank.ACE, Rank.TWO, Rank.LITTLE_JOKER, Rank.BIG_JOKER),
            sorted.map { it.rank }
        )
    }
}
