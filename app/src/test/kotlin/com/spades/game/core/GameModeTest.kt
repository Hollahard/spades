package com.spades.game.core

import com.spades.game.core.model.Bid
import com.spades.game.core.model.Card
import com.spades.game.core.model.GameMode
import com.spades.game.core.model.JokerMode
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Rank
import com.spades.game.core.model.Suit
import com.spades.game.core.model.Team
import com.spades.game.core.rules.BiddingRulesValidator
import com.spades.game.core.rules.LegalPlayValidator
import com.spades.game.core.rules.ScoreCalculator
import com.spades.game.core.state.GamePhase
import com.spades.game.core.state.SpadesEngine
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameModeTest {

    private val sampleHandWith3Spades = listOf(
        Card(Suit.SPADES, Rank.ACE),
        Card(Suit.SPADES, Rank.KING),
        Card(Suit.SPADES, Rank.TWO),
        Card(Suit.HEARTS, Rank.FOUR),
        Card(Suit.HEARTS, Rank.FIVE),
        Card(Suit.HEARTS, Rank.SIX),
        Card(Suit.DIAMONDS, Rank.SEVEN),
        Card(Suit.DIAMONDS, Rank.EIGHT),
        Card(Suit.DIAMONDS, Rank.NINE),
        Card(Suit.CLUBS, Rank.TEN),
        Card(Suit.CLUBS, Rank.JACK),
        Card(Suit.CLUBS, Rank.QUEEN),
        Card(Suit.CLUBS, Rank.KING)
    )

    private val sampleHandWith0Spades = listOf(
        Card(Suit.HEARTS, Rank.TWO),
        Card(Suit.HEARTS, Rank.THREE),
        Card(Suit.HEARTS, Rank.FOUR),
        Card(Suit.HEARTS, Rank.FIVE),
        Card(Suit.DIAMONDS, Rank.TWO),
        Card(Suit.DIAMONDS, Rank.THREE),
        Card(Suit.DIAMONDS, Rank.FOUR),
        Card(Suit.DIAMONDS, Rank.FIVE),
        Card(Suit.CLUBS, Rank.TWO),
        Card(Suit.CLUBS, Rank.THREE),
        Card(Suit.CLUBS, Rank.FOUR),
        Card(Suit.CLUBS, Rank.FIVE),
        Card(Suit.CLUBS, Rank.SIX)
    )

    @Test
    fun mirrorMode_locksBidToExactSpadesCount() {
        val legalBids3 = BiddingRulesValidator.getLegalBids(
            hand = sampleHandWith3Spades,
            player = PlayerPosition.SOUTH,
            existingBids = emptyMap(),
            gameMode = GameMode.MIRROR
        )
        assertEquals(listOf(Bid.Regular(3)), legalBids3)

        val legalBids0 = BiddingRulesValidator.getLegalBids(
            hand = sampleHandWith0Spades,
            player = PlayerPosition.SOUTH,
            existingBids = emptyMap(),
            gameMode = GameMode.MIRROR
        )
        assertEquals(listOf(Bid.Nil), legalBids0)
    }

    @Test
    fun suicideMode_enforcesOneNilAndOneStandardBidPerPartnership() {
        // Case 1: Partner (North) has not yet bid
        val initialBids = BiddingRulesValidator.getLegalBids(
            hand = sampleHandWith3Spades,
            player = PlayerPosition.SOUTH,
            existingBids = emptyMap(),
            gameMode = GameMode.SUICIDE
        )
        assertTrue("Initial player can choose Nil", initialBids.contains(Bid.Nil))
        assertTrue("Initial player can choose Regular", initialBids.contains(Bid.Regular(4)))

        // Case 2: Partner (North) already bid Nil -> South must bid regular (1..13)
        val northBidNil = mapOf(PlayerPosition.NORTH to Bid.Nil)
        val southLegalWhenPartnerNil = BiddingRulesValidator.getLegalBids(
            hand = sampleHandWith3Spades,
            player = PlayerPosition.SOUTH,
            existingBids = northBidNil,
            gameMode = GameMode.SUICIDE
        )
        assertFalse("South cannot bid Nil when North bid Nil", southLegalWhenPartnerNil.contains(Bid.Nil))
        assertEquals(13, southLegalWhenPartnerNil.size)

        // Case 3: Partner (North) already placed a regular bid -> South MUST bid Nil
        val northBidRegular = mapOf(PlayerPosition.NORTH to Bid.Regular(4))
        val southLegalWhenPartnerRegular = BiddingRulesValidator.getLegalBids(
            hand = sampleHandWith3Spades,
            player = PlayerPosition.SOUTH,
            existingBids = northBidRegular,
            gameMode = GameMode.SUICIDE
        )
        assertEquals(listOf(Bid.Nil), southLegalWhenPartnerRegular)
    }

    @Test
    fun whizMode_allowsOnlyNilOrSpadesCount() {
        val legal = BiddingRulesValidator.getLegalBids(
            hand = sampleHandWith3Spades,
            player = PlayerPosition.SOUTH,
            existingBids = emptyMap(),
            gameMode = GameMode.WHIZ
        )
        assertEquals(listOf(Bid.Nil, Bid.Regular(3)), legal)
    }

    @Test
    fun shootingTheMoon_bid13_awards200PointsOnSuccess() {
        val bids = mapOf(
            PlayerPosition.SOUTH to Bid.Regular(7),
            PlayerPosition.NORTH to Bid.Regular(6), // Team bid = 13 (Moon Shot)
            PlayerPosition.EAST to Bid.Nil,
            PlayerPosition.WEST to Bid.Nil
        )
        val tricksWon = mapOf(
            PlayerPosition.SOUTH to 7,
            PlayerPosition.NORTH to 6, // Team won 13
            PlayerPosition.EAST to 0,
            PlayerPosition.WEST to 0
        )
        val scores = ScoreCalculator.calculateRoundScores(
            bids = bids,
            tricksWon = tricksWon,
            currentTotalScores = mapOf(Team.NORTH_SOUTH to 0, Team.EAST_WEST to 0),
            currentCumulativeBags = mapOf(Team.NORTH_SOUTH to 0, Team.EAST_WEST to 0)
        )

        val ns = scores[Team.NORTH_SOUTH]!!
        assertEquals(200, ns.contractPoints)
        assertEquals(0, ns.bagPoints)
        assertEquals(200, ns.roundTotal)
    }

    @Test
    fun shootingTheMoon_bid13_penalizes200PointsOnFailure() {
        val bids = mapOf(
            PlayerPosition.SOUTH to Bid.Regular(7),
            PlayerPosition.NORTH to Bid.Regular(6), // Team bid = 13
            PlayerPosition.EAST to Bid.Regular(1),
            PlayerPosition.WEST to Bid.Regular(1)
        )
        val tricksWon = mapOf(
            PlayerPosition.SOUTH to 6,
            PlayerPosition.NORTH to 6, // Took 12, missed 13!
            PlayerPosition.EAST to 1,
            PlayerPosition.WEST to 0
        )
        val scores = ScoreCalculator.calculateRoundScores(
            bids = bids,
            tricksWon = tricksWon,
            currentTotalScores = mapOf(Team.NORTH_SOUTH to 100, Team.EAST_WEST to 0),
            currentCumulativeBags = mapOf(Team.NORTH_SOUTH to 0, Team.EAST_WEST to 0)
        )

        val ns = scores[Team.NORTH_SOUTH]!!
        assertEquals(-200, ns.contractPoints)
        assertEquals(0, ns.bagPoints)
        assertEquals(-200, ns.roundTotal)
        assertEquals(-100, ns.newTotalScore) // 100 - 200 = -100
    }

    @Test
    fun blindNilEligibility_disallowedOnFirstRound_andAllowsRound2AtZeroNegativeOrTrailing100() {
        val scoresZero = mapOf(Team.NORTH_SOUTH to 0, Team.EAST_WEST to 0)
        // Very first hand of the game (round 1) -> Never allowed even at 0 - 0
        assertFalse(ScoreCalculator.isBlindNilAllowed(scoresZero, Team.NORTH_SOUTH, roundNumber = 1))

        // Round 2+ at 0 - 0 -> Allowed
        assertTrue(ScoreCalculator.isBlindNilAllowed(scoresZero, Team.NORTH_SOUTH, roundNumber = 2))

        // Round 2+ in the hole (-100 vs 50) -> Allowed
        val scoresNegative = mapOf(Team.NORTH_SOUTH to -100, Team.EAST_WEST to 50)
        assertTrue(ScoreCalculator.isBlindNilAllowed(scoresNegative, Team.NORTH_SOUTH, roundNumber = 2))

        // Positive and trailing by 90 points -> Not allowed
        val scores90 = mapOf(Team.NORTH_SOUTH to 100, Team.EAST_WEST to 190)
        assertFalse(ScoreCalculator.isBlindNilAllowed(scores90, Team.NORTH_SOUTH, roundNumber = 2))

        // Trailing by exactly 100 points -> Allowed
        val scores100 = mapOf(Team.NORTH_SOUTH to 100, Team.EAST_WEST to 200)
        assertTrue(ScoreCalculator.isBlindNilAllowed(scores100, Team.NORTH_SOUTH, roundNumber = 2))

        // Leading by 50 points -> Not allowed
        val scoresLeading = mapOf(Team.NORTH_SOUTH to 350, Team.EAST_WEST to 300)
        assertFalse(ScoreCalculator.isBlindNilAllowed(scoresLeading, Team.NORTH_SOUTH, roundNumber = 2))
    }

    @Test
    fun cutthroatScoring_computesIndividualBidsNilAndConfigurableBagPenalty() {
        val bids = mapOf(
            PlayerPosition.SOUTH to Bid.Regular(3),
            PlayerPosition.WEST to Bid.Nil,
            PlayerPosition.NORTH to Bid.Regular(4),
            PlayerPosition.EAST to Bid.Regular(3)
        )
        val tricksWon = mapOf(
            PlayerPosition.SOUTH to 5, // +30 + 2 bags = 32
            PlayerPosition.WEST to 0,  // +100 Nil
            PlayerPosition.NORTH to 3, // -40 set
            PlayerPosition.EAST to 5   // +30 + 2 bags -> with 3 prior bags = 5 -> -100 under 5-bag limit
        )
        val scores = ScoreCalculator.calculateCutthroatRoundScores(
            bids = bids,
            tricksWon = tricksWon,
            currentPlayerScores = mapOf(
                PlayerPosition.SOUTH to 100,
                PlayerPosition.WEST to 0,
                PlayerPosition.NORTH to 80,
                PlayerPosition.EAST to 120
            ),
            currentPlayerBags = mapOf(
                PlayerPosition.SOUTH to 1,
                PlayerPosition.WEST to 0,
                PlayerPosition.NORTH to 2,
                PlayerPosition.EAST to 3
            ),
            bagPenaltyEnabled = true,
            bagPenaltyThreshold = 5
        )

        assertEquals(132, scores[PlayerPosition.SOUTH]?.newTotalScore)
        assertEquals(3, scores[PlayerPosition.SOUTH]?.newCumulativeBags)
        assertEquals(100, scores[PlayerPosition.WEST]?.newTotalScore)
        assertEquals(40, scores[PlayerPosition.NORTH]?.newTotalScore)
        assertEquals(-100, scores[PlayerPosition.EAST]?.bagPenalty)
        assertEquals(52, scores[PlayerPosition.EAST]?.newTotalScore)
        assertEquals(0, scores[PlayerPosition.EAST]?.newCumulativeBags)
    }

    @Test
    fun cutthroatWithThreeJokers_completesFullRoundWithClockwiseBiddingAndBotPlay() {
        val engine = SpadesEngine()
        engine.setJokerMode(JokerMode.THREE_JOKERS_DEUCE)
        engine.setCutthroatBagLimit(5)
        engine.startNewGame(
            gameMode = GameMode.CUTTHROAT,
            jokerMode = JokerMode.THREE_JOKERS_DEUCE,
            random = Random(42)
        )

        // Clockwise solo bidding starting left of dealer (WEST -> NORTH)
        assertEquals(PlayerPosition.NORTH, engine.state.currentTurn)
        engine.submitBid(PlayerPosition.NORTH, Bid.Regular(3))
        assertEquals(PlayerPosition.EAST, engine.state.currentTurn)
        engine.submitBid(PlayerPosition.EAST, Bid.Regular(3))
        assertEquals(PlayerPosition.SOUTH, engine.state.currentTurn)
        engine.submitBid(PlayerPosition.SOUTH, Bid.Regular(3))
        assertEquals(PlayerPosition.WEST, engine.state.currentTurn)
        engine.submitBid(PlayerPosition.WEST, Bid.Regular(3))

        assertEquals(GamePhase.PLAYING, engine.state.phase)
        assertEquals(PlayerPosition.NORTH, engine.state.currentTurn)

        // Play all 13 tricks (legal card for South, AI for bots)
        var guard = 0
        while (engine.state.phase == GamePhase.PLAYING && guard++ < 100) {
            if (engine.state.currentTurn == PlayerPosition.SOUTH) {
                val legal = LegalPlayValidator.getLegalCards(
                    engine.state.humanHand,
                    engine.state.currentTrick,
                    engine.state.spadesBroken
                )
                engine.playCard(PlayerPosition.SOUTH, legal.first(), autoResolveTrick = true)
            } else {
                engine.playBotTurn(autoResolveTrick = true)
            }
        }

        assertTrue(engine.state.phase == GamePhase.ROUND_ENDED || engine.state.phase == GamePhase.GAME_OVER)
        assertEquals(13, engine.state.tricksWon.values.sum())
        assertTrue(engine.state.cutthroatRoundSummary?.size == 4)
    }
}
