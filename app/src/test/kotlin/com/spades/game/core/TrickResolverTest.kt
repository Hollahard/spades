package com.spades.game.core

import com.spades.game.core.model.Card
import com.spades.game.core.model.JokerMode
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Rank
import com.spades.game.core.model.Suit
import com.spades.game.core.model.Trick
import com.spades.game.core.rules.TrickResolver
import org.junit.Assert.assertEquals
import org.junit.Test

class TrickResolverTest {

    @Test
    fun noTrumpsPlayed_highestCardOfLedSuitWins() {
        // West leads Queen of Hearts
        // North plays King of Hearts
        // East plays Two of Hearts
        // South plays Ace of Hearts
        val trick = Trick(trickNumber = 1)
            .withPlay(PlayerPosition.WEST, Card(Suit.HEARTS, Rank.QUEEN))
            .withPlay(PlayerPosition.NORTH, Card(Suit.HEARTS, Rank.KING))
            .withPlay(PlayerPosition.EAST, Card(Suit.HEARTS, Rank.TWO))
            .withPlay(PlayerPosition.SOUTH, Card(Suit.HEARTS, Rank.ACE))

        val winner = TrickResolver.resolveWinner(trick)
        assertEquals(PlayerPosition.SOUTH, winner.player)
        assertEquals(Card(Suit.HEARTS, Rank.ACE), winner.card)
    }

    @Test
    fun noTrumpsPlayed_offSuitDiscardsCannotWinEvenIfHigherRank() {
        // West leads Five of Clubs
        // North plays Ten of Clubs
        // East plays Ace of Diamonds (discarded, void in clubs)
        // South plays Two of Clubs
        val trick = Trick(trickNumber = 2)
            .withPlay(PlayerPosition.WEST, Card(Suit.CLUBS, Rank.FIVE))
            .withPlay(PlayerPosition.NORTH, Card(Suit.CLUBS, Rank.TEN))
            .withPlay(PlayerPosition.EAST, Card(Suit.DIAMONDS, Rank.ACE))
            .withPlay(PlayerPosition.SOUTH, Card(Suit.CLUBS, Rank.TWO))

        val winner = TrickResolver.resolveWinner(trick)
        assertEquals(PlayerPosition.NORTH, winner.player)
        assertEquals(Card(Suit.CLUBS, Rank.TEN), winner.card)
    }

    @Test
    fun trumpPlayed_lowestSpadeBeatsHighestLedSuit() {
        // West leads Ace of Hearts
        // North plays King of Hearts
        // East trumps with Two of Spades (void in hearts)
        // South plays Three of Hearts
        val trick = Trick(trickNumber = 3)
            .withPlay(PlayerPosition.WEST, Card(Suit.HEARTS, Rank.ACE))
            .withPlay(PlayerPosition.NORTH, Card(Suit.HEARTS, Rank.KING))
            .withPlay(PlayerPosition.EAST, Card(Suit.SPADES, Rank.TWO))
            .withPlay(PlayerPosition.SOUTH, Card(Suit.HEARTS, Rank.THREE))

        val winner = TrickResolver.resolveWinner(trick)
        assertEquals(PlayerPosition.EAST, winner.player)
        assertEquals(Card(Suit.SPADES, Rank.TWO), winner.card)
    }

    @Test
    fun multipleTrumpsPlayed_highestSpadeWins() {
        // West leads Ace of Diamonds
        // North plays Five of Spades (trumps)
        // East plays Jack of Spades (overtrumps)
        // South plays King of Spades (highest trump)
        val trick = Trick(trickNumber = 4)
            .withPlay(PlayerPosition.WEST, Card(Suit.DIAMONDS, Rank.ACE))
            .withPlay(PlayerPosition.NORTH, Card(Suit.SPADES, Rank.FIVE))
            .withPlay(PlayerPosition.EAST, Card(Suit.SPADES, Rank.JACK))
            .withPlay(PlayerPosition.SOUTH, Card(Suit.SPADES, Rank.KING))

        val winner = TrickResolver.resolveWinner(trick)
        assertEquals(PlayerPosition.SOUTH, winner.player)
        assertEquals(Card(Suit.SPADES, Rank.KING), winner.card)
    }

    @Test
    fun spadeLedTrick_highestSpadeWins() {
        val trick = Trick(trickNumber = 5)
            .withPlay(PlayerPosition.NORTH, Card(Suit.SPADES, Rank.JACK))
            .withPlay(PlayerPosition.EAST, Card(Suit.SPADES, Rank.TWO))
            .withPlay(PlayerPosition.SOUTH, Card(Suit.SPADES, Rank.ACE))
            .withPlay(PlayerPosition.WEST, Card(Suit.SPADES, Rank.KING))

        val winner = TrickResolver.resolveWinner(trick)
        assertEquals(PlayerPosition.SOUTH, winner.player)
        assertEquals(Card(Suit.SPADES, Rank.ACE), winner.card)
    }

    @Test
    fun twoJokersMode_bigJokerBeatsLittleJokerAndAceOfSpades() {
        val trick = Trick(trickNumber = 6)
            .withPlay(PlayerPosition.WEST, Card(Suit.SPADES, Rank.ACE))
            .withPlay(PlayerPosition.NORTH, Card(Suit.SPADES, Rank.LITTLE_JOKER))
            .withPlay(PlayerPosition.EAST, Card(Suit.SPADES, Rank.BIG_JOKER))
            .withPlay(PlayerPosition.SOUTH, Card(Suit.SPADES, Rank.TWO))

        val winner = TrickResolver.resolveWinner(trick, JokerMode.TWO_JOKERS)
        assertEquals(PlayerPosition.EAST, winner.player)
        assertEquals(Card(Suit.SPADES, Rank.BIG_JOKER), winner.card)
    }

    @Test
    fun threeJokersDeuceMode_twoOfSpadesBeatsAceOfSpadesAndLosesToLittleJoker() {
        // Without Little/Big Joker present: 2♠ beats A♠ in THREE_JOKERS_DEUCE
        val deuceVsAce = Trick(trickNumber = 7)
            .withPlay(PlayerPosition.WEST, Card(Suit.SPADES, Rank.ACE))
            .withPlay(PlayerPosition.NORTH, Card(Suit.SPADES, Rank.TWO))
            .withPlay(PlayerPosition.EAST, Card(Suit.SPADES, Rank.KING))
            .withPlay(PlayerPosition.SOUTH, Card(Suit.HEARTS, Rank.ACE))

        assertEquals(PlayerPosition.NORTH, TrickResolver.resolveWinner(deuceVsAce, JokerMode.THREE_JOKERS_DEUCE).player)
        // Whereas in TWO_JOKERS, A♠ still beats 2♠
        assertEquals(PlayerPosition.WEST, TrickResolver.resolveWinner(deuceVsAce, JokerMode.TWO_JOKERS).player)

        // With Little Joker present: Little Joker > 2♠ > A♠
        val littleBeatsDeuce = Trick(trickNumber = 8)
            .withPlay(PlayerPosition.WEST, Card(Suit.SPADES, Rank.ACE))
            .withPlay(PlayerPosition.NORTH, Card(Suit.SPADES, Rank.TWO))
            .withPlay(PlayerPosition.EAST, Card(Suit.SPADES, Rank.LITTLE_JOKER))
            .withPlay(PlayerPosition.SOUTH, Card(Suit.SPADES, Rank.QUEEN))

        assertEquals(PlayerPosition.EAST, TrickResolver.resolveWinner(littleBeatsDeuce, JokerMode.THREE_JOKERS_DEUCE).player)
    }
}
