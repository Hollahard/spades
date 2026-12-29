package com.spades.game.core

import com.spades.game.core.ai.AiDifficulty
import com.spades.game.core.ai.AiPlayContext
import com.spades.game.core.ai.SmartHeuristicAi
import com.spades.game.core.model.Bid
import com.spades.game.core.model.Card
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Rank
import com.spades.game.core.model.Suit
import com.spades.game.core.model.Trick
import com.spades.game.core.profile.PartnerPlaystyleModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartHeuristicAiTest {

    private val ai = SmartHeuristicAi()

    @Test
    fun strongHand_bidsMultipleTricks() {
        val strongHand = listOf(
            Card(Suit.SPADES, Rank.ACE),
            Card(Suit.SPADES, Rank.KING),
            Card(Suit.SPADES, Rank.QUEEN),
            Card(Suit.SPADES, Rank.JACK),
            Card(Suit.HEARTS, Rank.ACE),
            Card(Suit.HEARTS, Rank.KING),
            Card(Suit.DIAMONDS, Rank.ACE),
            Card(Suit.DIAMONDS, Rank.TWO),
            Card(Suit.CLUBS, Rank.THREE),
            Card(Suit.CLUBS, Rank.FOUR),
            Card(Suit.CLUBS, Rank.FIVE),
            Card(Suit.CLUBS, Rank.SIX),
            Card(Suit.CLUBS, Rank.SEVEN)
        )

        val bid = ai.decideBid(strongHand, PlayerPosition.NORTH, emptyMap())
        assertTrue("Bid should be regular and >= 5", bid is Bid.Regular && bid.tricks >= 5)
    }

    @Test
    fun weakHand_withLowCardsAndShortSpades_bidsNil() {
        val weakHand = listOf(
            Card(Suit.SPADES, Rank.TWO),
            Card(Suit.SPADES, Rank.FOUR),
            Card(Suit.HEARTS, Rank.TWO),
            Card(Suit.HEARTS, Rank.THREE),
            Card(Suit.HEARTS, Rank.FOUR),
            Card(Suit.HEARTS, Rank.FIVE),
            Card(Suit.DIAMONDS, Rank.TWO),
            Card(Suit.DIAMONDS, Rank.THREE),
            Card(Suit.DIAMONDS, Rank.FOUR),
            Card(Suit.CLUBS, Rank.TWO),
            Card(Suit.CLUBS, Rank.THREE),
            Card(Suit.CLUBS, Rank.FOUR),
            Card(Suit.CLUBS, Rank.FIVE)
        )

        val bid = ai.decideBid(weakHand, PlayerPosition.NORTH, emptyMap())
        assertEquals(Bid.Nil, bid)
    }

    @Test
    fun partnerNilCoverage_aiOvertakesPartnerToPreventThemWinningTrick() {
        // Human South bid Nil. South is currently winning with a 9 of Hearts.
        // North (AI partner) has Jack of Hearts and King of Hearts.
        // North MUST play Jack/King of Hearts to overtake South and protect South's Nil!
        val northHand = listOf(
            Card(Suit.HEARTS, Rank.JACK),
            Card(Suit.HEARTS, Rank.KING),
            Card(Suit.CLUBS, Rank.TWO)
        )
        val trick = Trick(1)
            .withPlay(PlayerPosition.WEST, Card(Suit.HEARTS, Rank.FOUR))
            .withPlay(PlayerPosition.NORTH.partner, Card(Suit.HEARTS, Rank.NINE)) // South (Nil) played 9♥
            .withPlay(PlayerPosition.EAST, Card(Suit.HEARTS, Rank.FIVE))

        val legal = listOf(Card(Suit.HEARTS, Rank.JACK), Card(Suit.HEARTS, Rank.KING))
        val context = AiPlayContext(
            myPosition = PlayerPosition.NORTH,
            bids = mapOf(PlayerPosition.SOUTH to Bid.Nil, PlayerPosition.NORTH to Bid.Regular(4)),
            tricksWon = mapOf(PlayerPosition.SOUTH to 0, PlayerPosition.NORTH to 0),
            spadesBroken = false
        )

        val play = ai.selectPlay(northHand, trick, legal, context)
        // AI should play the lowest card that still overtakes South (Jack of Hearts)
        assertEquals(Card(Suit.HEARTS, Rank.JACK), play)
    }

    @Test
    fun contractMet_aiDucksToAvoidSandbags() {
        // Team contract is already met. Opponent West leads 10 of Clubs.
        // North has King of Clubs and Three of Clubs.
        // North should play Three of Clubs (duck) to avoid unnecessary bags!
        val northHand = listOf(Card(Suit.CLUBS, Rank.THREE), Card(Suit.CLUBS, Rank.KING))
        val trick = Trick(1).withPlay(PlayerPosition.WEST, Card(Suit.CLUBS, Rank.TEN))
        val legal = listOf(Card(Suit.CLUBS, Rank.THREE), Card(Suit.CLUBS, Rank.KING))

        val context = AiPlayContext(
            myPosition = PlayerPosition.NORTH,
            bids = mapOf(PlayerPosition.SOUTH to Bid.Regular(2), PlayerPosition.NORTH to Bid.Regular(2)),
            tricksWon = mapOf(PlayerPosition.SOUTH to 2, PlayerPosition.NORTH to 2), // 4 tricks won (contract was 4)
            spadesBroken = false
        )

        val play = ai.selectPlay(northHand, trick, legal, context)
        assertEquals(Card(Suit.CLUBS, Rank.THREE), play)
    }

    @Test
    fun selfNil_whenFollowingSuit_shedsHighestCardStillUnderWinner() {
        // West (Nil) holds J♥ and 2♥; North led Q♥.
        // West must NOT try to beat Q♥, and should shed J♥ underneath Q♥ while saving 2♥.
        val westHand = listOf(
            Card(Suit.HEARTS, Rank.TWO),
            Card(Suit.HEARTS, Rank.JACK),
            Card(Suit.CLUBS, Rank.ACE)
        )
        val trick = Trick(1).withPlay(PlayerPosition.NORTH, Card(Suit.HEARTS, Rank.QUEEN))
        val legal = listOf(Card(Suit.HEARTS, Rank.TWO), Card(Suit.HEARTS, Rank.JACK))

        val context = AiPlayContext(
            myPosition = PlayerPosition.WEST,
            bids = mapOf(
                PlayerPosition.WEST to Bid.Nil,
                PlayerPosition.EAST to Bid.Regular(4)
            ),
            tricksWon = mapOf(PlayerPosition.WEST to 0, PlayerPosition.EAST to 0),
            spadesBroken = false,
            difficulty = AiDifficulty.EASY
        )

        val play = ai.selectPlay(westHand, trick, legal, context)
        assertEquals(Card(Suit.HEARTS, Rank.JACK), play)
    }

    @Test
    fun selfNil_whenVoidInLeadSuit_ducksAndDumpsHighOffSuitCardInsteadOfTrumping() {
        // East (Nil) is void in Diamonds; South led 8♦.
        // East holds A♣, 4♣, and 5♠. East MUST duck with A♣ (never trump with 5♠!).
        val eastHand = listOf(
            Card(Suit.CLUBS, Rank.ACE),
            Card(Suit.CLUBS, Rank.FOUR),
            Card(Suit.SPADES, Rank.FIVE)
        )
        val trick = Trick(2).withPlay(PlayerPosition.SOUTH, Card(Suit.DIAMONDS, Rank.EIGHT))
        val legal = eastHand

        val context = AiPlayContext(
            myPosition = PlayerPosition.EAST,
            bids = mapOf(
                PlayerPosition.EAST to Bid.Nil,
                PlayerPosition.WEST to Bid.Regular(4)
            ),
            tricksWon = mapOf(PlayerPosition.EAST to 0, PlayerPosition.WEST to 0),
            spadesBroken = true,
            difficulty = AiDifficulty.HARD
        )

        val play = ai.selectPlay(eastHand, trick, legal, context)
        assertEquals(Card(Suit.CLUBS, Rank.ACE), play)
    }

    @Test
    fun selfNil_whenLeading_neverLeadsSideAceAndLeadsLowestNonSpade() {
        // West (Nil) is forced to lead and holds A♣, 3♥, and 6♠.
        // West MUST NOT lead A♣ to win a trick; West must lead 3♥.
        val westHand = listOf(
            Card(Suit.CLUBS, Rank.ACE),
            Card(Suit.HEARTS, Rank.THREE),
            Card(Suit.SPADES, Rank.SIX)
        )
        val trick = Trick(3)
        val legal = listOf(Card(Suit.CLUBS, Rank.ACE), Card(Suit.HEARTS, Rank.THREE))

        val context = AiPlayContext(
            myPosition = PlayerPosition.WEST,
            bids = mapOf(
                PlayerPosition.WEST to Bid.Nil,
                PlayerPosition.EAST to Bid.Regular(5)
            ),
            tricksWon = mapOf(PlayerPosition.WEST to 0, PlayerPosition.EAST to 0),
            spadesBroken = false
        )

        val play = ai.selectPlay(westHand, trick, legal, context)
        assertEquals(Card(Suit.HEARTS, Rank.THREE), play)
    }

    @Test
    fun adaptivePartner_coversHighRiskNilWithHighestWinnerAndAdjustsBid() {
        val heavyNilModel = PartnerPlaystyleModel(
            roundsObserved = 8,
            matchesObserved = 3,
            trickDeltaEma = 1.6,
            aggressiveLeadEma = 0.70,
            nilRiskEma = 0.80,
            spadeControlEma = 0.40
        )

        // North following when South bid Nil and East led 7♥: heavy Nil cover uses K♥ instead of 10♥
        val northHand = listOf(
            Card(Suit.HEARTS, Rank.TEN),
            Card(Suit.HEARTS, Rank.KING),
            Card(Suit.CLUBS, Rank.TWO)
        )
        val trick = Trick(1)
            .withPlay(PlayerPosition.SOUTH, Card(Suit.HEARTS, Rank.EIGHT))
            .withPlay(PlayerPosition.WEST, Card(Suit.HEARTS, Rank.NINE))
        val legal = listOf(Card(Suit.HEARTS, Rank.TEN), Card(Suit.HEARTS, Rank.KING))
        val context = AiPlayContext(
            myPosition = PlayerPosition.NORTH,
            bids = mapOf(PlayerPosition.SOUTH to Bid.Nil, PlayerPosition.NORTH to Bid.Regular(4)),
            tricksWon = mapOf(PlayerPosition.SOUTH to 0, PlayerPosition.NORTH to 1),
            spadesBroken = false,
            partnerModel = heavyNilModel
        )

        val play = ai.selectPlay(northHand, trick, legal, context)
        assertEquals(Card(Suit.HEARTS, Rank.KING), play)
    }

    @Test
    fun adaptiveOpponent_neverRescuesWinningSouthNilAndDucksLowToSet() {
        val opponentModel = PartnerPlaystyleModel(
            roundsObserved = 5,
            matchesObserved = 3,
            trickDeltaEma = 0.5,
            aggressiveLeadEma = 0.4,
            nilRiskEma = 0.5,
            spadeControlEma = 0.4
        )

        // South bid Nil and is currently winning with Q♦!
        // Opponent East has K♦ and 3♦: East MUST duck with 3♦ so South keeps the trick and gets set!
        val eastHand = listOf(Card(Suit.DIAMONDS, Rank.KING), Card(Suit.DIAMONDS, Rank.THREE))
        val trick = Trick(1)
            .withPlay(PlayerPosition.SOUTH, Card(Suit.DIAMONDS, Rank.QUEEN))
            .withPlay(PlayerPosition.WEST, Card(Suit.DIAMONDS, Rank.FOUR))
            .withPlay(PlayerPosition.NORTH, Card(Suit.DIAMONDS, Rank.FIVE))
        val context = AiPlayContext(
            myPosition = PlayerPosition.EAST,
            bids = mapOf(
                PlayerPosition.SOUTH to Bid.Nil,
                PlayerPosition.NORTH to Bid.Regular(4),
                PlayerPosition.EAST to Bid.Regular(3),
                PlayerPosition.WEST to Bid.Regular(3)
            ),
            tricksWon = mapOf(PlayerPosition.EAST to 0, PlayerPosition.WEST to 0),
            spadesBroken = false,
            partnerModel = opponentModel
        )

        val play = ai.selectPlay(eastHand, trick, eastHand, context)
        assertEquals(Card(Suit.DIAMONDS, Rank.THREE), play)
    }

    @Test
    fun difficultyTiers_haveExpectedOptimalPlayProbabilities() {
        assertEquals(0.45, AiDifficulty.EASY.optimalPlayProbability, 0.0001)
        assertEquals(0.75, AiDifficulty.MEDIUM.optimalPlayProbability, 0.0001)
        assertEquals(1.00, AiDifficulty.HARD.optimalPlayProbability, 0.0001)
    }
}
