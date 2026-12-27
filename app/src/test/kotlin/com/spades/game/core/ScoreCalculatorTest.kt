package com.spades.game.core

import com.spades.game.core.model.Bid
import com.spades.game.core.model.Card
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Rank
import com.spades.game.core.model.Suit
import com.spades.game.core.model.Team
import com.spades.game.core.model.Trick
import com.spades.game.core.rules.ScoreCalculator
import com.spades.game.core.state.GamePhase
import com.spades.game.core.state.SpadesEngine
import com.spades.game.core.state.SpadesGameState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreCalculatorTest {

    @Test
    fun exactContractMet_scores10PointsPerBidAndZeroBags() {
        val bids = mapOf(
            PlayerPosition.SOUTH to Bid.Regular(4),
            PlayerPosition.NORTH to Bid.Regular(3),
            PlayerPosition.EAST to Bid.Regular(3),
            PlayerPosition.WEST to Bid.Regular(3)
        )
        val tricksWon = mapOf(
            PlayerPosition.SOUTH to 4,
            PlayerPosition.NORTH to 3, // NS total = 7 (bid 7)
            PlayerPosition.EAST to 3,
            PlayerPosition.WEST to 3  // EW total = 6 (bid 6)
        )
        val scores = ScoreCalculator.calculateRoundScores(
            bids = bids,
            tricksWon = tricksWon,
            currentTotalScores = mapOf(Team.NORTH_SOUTH to 0, Team.EAST_WEST to 0),
            currentCumulativeBags = mapOf(Team.NORTH_SOUTH to 0, Team.EAST_WEST to 0)
        )

        val ns = scores[Team.NORTH_SOUTH]!!
        assertEquals(7, ns.contractBid)
        assertEquals(7, ns.regularTricksWon)
        assertEquals(70, ns.contractPoints)
        assertEquals(0, ns.bagPoints)
        assertEquals(70, ns.roundTotal)
        assertEquals(70, ns.newTotalScore)
        assertEquals(0, ns.newCumulativeBags)

        val ew = scores[Team.EAST_WEST]!!
        assertEquals(6, ew.contractBid)
        assertEquals(6, ew.regularTricksWon)
        assertEquals(60, ew.contractPoints)
        assertEquals(0, ew.bagPoints)
        assertEquals(60, ew.roundTotal)
        assertEquals(60, ew.newTotalScore)
        assertEquals(0, ew.newCumulativeBags)
    }

    @Test
    fun overtricks_accumulateBagsAndAward1PointPerOvertrick() {
        val bids = mapOf(
            PlayerPosition.SOUTH to Bid.Regular(3),
            PlayerPosition.NORTH to Bid.Regular(2), // NS bid 5
            PlayerPosition.EAST to Bid.Regular(4),
            PlayerPosition.WEST to Bid.Regular(4)  // EW bid 8
        )
        val tricksWon = mapOf(
            PlayerPosition.SOUTH to 5,
            PlayerPosition.NORTH to 3, // NS won 8 (3 overtricks / bags)
            PlayerPosition.EAST to 3,
            PlayerPosition.WEST to 2  // EW won 5 (set!)
        )
        val scores = ScoreCalculator.calculateRoundScores(
            bids = bids,
            tricksWon = tricksWon,
            currentTotalScores = mapOf(Team.NORTH_SOUTH to 100, Team.EAST_WEST to 100),
            currentCumulativeBags = mapOf(Team.NORTH_SOUTH to 4, Team.EAST_WEST to 2)
        )

        val ns = scores[Team.NORTH_SOUTH]!!
        assertEquals(5, ns.contractBid)
        assertEquals(8, ns.regularTricksWon)
        assertEquals(50, ns.contractPoints)
        assertEquals(3, ns.bagPoints)
        assertEquals(53, ns.roundTotal)
        assertEquals(153, ns.newTotalScore)
        assertEquals(7, ns.newCumulativeBags) // 4 previous + 3 round bags = 7

        val ew = scores[Team.EAST_WEST]!!
        assertEquals(8, ew.contractBid)
        assertEquals(5, ew.regularTricksWon)
        assertEquals(-80, ew.contractPoints) // Set: -10 * bid
        assertEquals(0, ew.bagPoints)
        assertEquals(-80, ew.roundTotal)
        assertEquals(20, ew.newTotalScore)
        assertEquals(2, ew.newCumulativeBags) // Bags don't increase when set
    }

    @Test
    fun nilBid_awards100OnSuccess_penalizes100OnFailure() {
        // Round 1: South bids Nil and wins 0 tricks (Success!)
        val bidsSuccess = mapOf(
            PlayerPosition.SOUTH to Bid.Nil,
            PlayerPosition.NORTH to Bid.Regular(4),
            PlayerPosition.EAST to Bid.Regular(4),
            PlayerPosition.WEST to Bid.Regular(4)
        )
        val tricksSuccess = mapOf(
            PlayerPosition.SOUTH to 0,
            PlayerPosition.NORTH to 4,
            PlayerPosition.EAST to 5,
            PlayerPosition.WEST to 4
        )
        val scoresSuccess = ScoreCalculator.calculateRoundScores(
            bids = bidsSuccess,
            tricksWon = tricksSuccess,
            currentTotalScores = mapOf(Team.NORTH_SOUTH to 0, Team.EAST_WEST to 0),
            currentCumulativeBags = mapOf(Team.NORTH_SOUTH to 0, Team.EAST_WEST to 0)
        )
        val nsSuccess = scoresSuccess[Team.NORTH_SOUTH]!!
        assertEquals(true, nsSuccess.nilMade)
        assertEquals(100, nsSuccess.nilBonusOrPenalty)
        assertEquals(40, nsSuccess.contractPoints) // North bid 4, won 4
        assertEquals(140, nsSuccess.roundTotal)

        // Round 2: South bids Nil and wins 1 trick (Failure!)
        val tricksFailure = mapOf(
            PlayerPosition.SOUTH to 1, // Failed nil!
            PlayerPosition.NORTH to 4, // North won 4 -> NS regular tricks = 4 + 1 = 5
            PlayerPosition.EAST to 4,
            PlayerPosition.WEST to 4
        )
        val scoresFailure = ScoreCalculator.calculateRoundScores(
            bids = bidsSuccess,
            tricksWon = tricksFailure,
            currentTotalScores = mapOf(Team.NORTH_SOUTH to 0, Team.EAST_WEST to 0),
            currentCumulativeBags = mapOf(Team.NORTH_SOUTH to 0, Team.EAST_WEST to 0)
        )
        val nsFailure = scoresFailure[Team.NORTH_SOUTH]!!
        assertEquals(false, nsFailure.nilMade)
        assertEquals(-100, nsFailure.nilBonusOrPenalty)
        assertEquals(40, nsFailure.contractPoints) // North bid 4, total tricks 5 -> made 4 contract
        assertEquals(1, nsFailure.bagPoints)       // 1 overtrick (from the failed nil trick)
        assertEquals(-59, nsFailure.roundTotal)    // -100 + 40 + 1 = -59
    }

    @Test
    fun tenCumulativeBags_triggersMinus100PointPenalty() {
        val bids = mapOf(
            PlayerPosition.SOUTH to Bid.Regular(3),
            PlayerPosition.NORTH to Bid.Regular(2), // NS bid 5
            PlayerPosition.EAST to Bid.Regular(4),
            PlayerPosition.WEST to Bid.Regular(4)
        )
        val tricksWon = mapOf(
            PlayerPosition.SOUTH to 4,
            PlayerPosition.NORTH to 3, // NS won 7 (2 bags)
            PlayerPosition.EAST to 3,
            PlayerPosition.WEST to 3
        )
        // Team NS starts with 9 cumulative bags. 9 + 2 = 11 bags -> penalty!
        val scores = ScoreCalculator.calculateRoundScores(
            bids = bids,
            tricksWon = tricksWon,
            currentTotalScores = mapOf(Team.NORTH_SOUTH to 200, Team.EAST_WEST to 0),
            currentCumulativeBags = mapOf(Team.NORTH_SOUTH to 9, Team.EAST_WEST to 0)
        )

        val ns = scores[Team.NORTH_SOUTH]!!
        assertEquals(50, ns.contractPoints)
        assertEquals(2, ns.bagPoints)
        assertEquals(-100, ns.bagPenalty)
        assertEquals(-48, ns.roundTotal) // 50 + 2 - 100 = -48
        assertEquals(152, ns.newTotalScore)
        assertEquals(1, ns.newCumulativeBags) // 11 % 10 = 1 bag remaining
    }

    @Test
    fun gameOver_detectedAt500Points() {
        val scoresUnder = mapOf(Team.NORTH_SOUTH to 480, Team.EAST_WEST to 320)
        assertFalse(ScoreCalculator.isGameOver(scoresUnder))
        assertEquals(null, ScoreCalculator.getWinningTeam(scoresUnder))

        val scoresWon = mapOf(Team.NORTH_SOUTH to 510, Team.EAST_WEST to 420)
        assertTrue(ScoreCalculator.isGameOver(scoresWon))
        assertEquals(Team.NORTH_SOUTH, ScoreCalculator.getWinningTeam(scoresWon))
    }

    @Test
    fun blindNil_awards200OnSuccess_penalizes200OnFailure() {
        val bidsSuccess = mapOf(
            PlayerPosition.SOUTH to Bid.BlindNil,
            PlayerPosition.NORTH to Bid.Regular(4),
            PlayerPosition.EAST to Bid.Regular(4),
            PlayerPosition.WEST to Bid.Regular(4)
        )
        val tricksWonSuccess = mapOf(
            PlayerPosition.SOUTH to 0,
            PlayerPosition.NORTH to 5,
            PlayerPosition.EAST to 4,
            PlayerPosition.WEST to 4
        )
        val scoreSuccess = ScoreCalculator.calculateRoundScores(
            bids = bidsSuccess,
            tricksWon = tricksWonSuccess,
            currentTotalScores = mapOf(Team.NORTH_SOUTH to 0, Team.EAST_WEST to 0),
            currentCumulativeBags = mapOf(Team.NORTH_SOUTH to 0, Team.EAST_WEST to 0)
        )
        val nsSuccess = scoreSuccess[Team.NORTH_SOUTH]!!
        assertEquals(200, nsSuccess.nilBonusOrPenalty)
        assertEquals(true, nsSuccess.nilMade)

        val tricksWonFail = mapOf(
            PlayerPosition.SOUTH to 1,
            PlayerPosition.NORTH to 4,
            PlayerPosition.EAST to 4,
            PlayerPosition.WEST to 4
        )
        val scoreFail = ScoreCalculator.calculateRoundScores(
            bids = bidsSuccess,
            tricksWon = tricksWonFail,
            currentTotalScores = mapOf(Team.NORTH_SOUTH to 0, Team.EAST_WEST to 0),
            currentCumulativeBags = mapOf(Team.NORTH_SOUTH to 0, Team.EAST_WEST to 0)
        )
        val nsFail = scoreFail[Team.NORTH_SOUTH]!!
        assertEquals(-200, nsFail.nilBonusOrPenalty)
        assertEquals(false, nsFail.nilMade)
    }

    @Test
    fun bothPartnersBidNil_calculatesBothResults() {
        val bids = mapOf(
            PlayerPosition.SOUTH to Bid.Nil,
            PlayerPosition.NORTH to Bid.Nil,
            PlayerPosition.EAST to Bid.Regular(6),
            PlayerPosition.WEST to Bid.Regular(6)
        )
        val tricksWon = mapOf(
            PlayerPosition.SOUTH to 0,
            PlayerPosition.NORTH to 1, // South made, North failed
            PlayerPosition.EAST to 6,
            PlayerPosition.WEST to 6
        )
        val score = ScoreCalculator.calculateRoundScores(
            bids = bids,
            tricksWon = tricksWon,
            currentTotalScores = mapOf(Team.NORTH_SOUTH to 0, Team.EAST_WEST to 0),
            currentCumulativeBags = mapOf(Team.NORTH_SOUTH to 0, Team.EAST_WEST to 0)
        )
        val ns = score[Team.NORTH_SOUTH]!!
        // +100 for South, -100 for North = 0 net nil bonus/penalty
        assertEquals(0, ns.nilBonusOrPenalty)
        assertEquals(false, ns.nilMade) // false because not all nil bids succeeded
    }

    @Test
    fun customWinningScoreLimits_200_300_500_endGameAtChosenThreshold() {
        val scoresAt210 = mapOf(Team.NORTH_SOUTH to 210, Team.EAST_WEST to 140)
        assertTrue(ScoreCalculator.isGameOver(scoresAt210, winningScore = 200))
        assertEquals(Team.NORTH_SOUTH, ScoreCalculator.getWinningTeam(scoresAt210, winningScore = 200))
        assertFalse(ScoreCalculator.isGameOver(scoresAt210, winningScore = 300))

        val scoresAt320 = mapOf(Team.NORTH_SOUTH to 190, Team.EAST_WEST to 320)
        assertTrue(ScoreCalculator.isGameOver(scoresAt320, winningScore = 300))
        assertEquals(Team.EAST_WEST, ScoreCalculator.getWinningTeam(scoresAt320, winningScore = 300))
        assertFalse(ScoreCalculator.isGameOver(scoresAt320, winningScore = 500))
    }

    @Test
    fun negativeEliminationThresholds_minus200_minus300_minus500_endGameAndAwardWinToOpponent() {
        val minus200 = mapOf(Team.NORTH_SOUTH to -200, Team.EAST_WEST to 40)
        assertTrue(ScoreCalculator.isGameOver(minus200, winningScore = 200))
        assertEquals(Team.EAST_WEST, ScoreCalculator.getWinningTeam(minus200, winningScore = 200))
        assertFalse(ScoreCalculator.isGameOver(minus200, winningScore = 300))

        val minus300 = mapOf(Team.NORTH_SOUTH to -50, Team.EAST_WEST to -310)
        assertTrue(ScoreCalculator.isGameOver(minus300, winningScore = 300))
        assertEquals(Team.NORTH_SOUTH, ScoreCalculator.getWinningTeam(minus300, winningScore = 300))
        assertFalse(ScoreCalculator.isGameOver(minus300, winningScore = 500))

        val minus500 = mapOf(Team.NORTH_SOUTH to -500, Team.EAST_WEST to 120)
        assertTrue(ScoreCalculator.isGameOver(minus500, winningScore = 500))
        assertEquals(Team.EAST_WEST, ScoreCalculator.getWinningTeam(minus500, winningScore = 500))
    }

    @Test
    fun firstHandBoston_all13TricksInRound1_winsGameImmediately() {
        val hands = mapOf(
            PlayerPosition.SOUTH to listOf(Card(Suit.SPADES, Rank.ACE)),
            PlayerPosition.NORTH to listOf(Card(Suit.SPADES, Rank.KING)),
            PlayerPosition.EAST to listOf(Card(Suit.HEARTS, Rank.TWO)),
            PlayerPosition.WEST to listOf(Card(Suit.CLUBS, Rank.TWO))
        )
        val round1Boston = SpadesGameState(
            roundNumber = 1,
            phase = GamePhase.PLAYING,
            targetWinningScore = 500, // Even with 500 target, 13 tricks (130 pts) in Round 1 wins immediately!
            hands = hands,
            bids = mapOf(
                PlayerPosition.SOUTH to Bid.Regular(6),
                PlayerPosition.NORTH to Bid.Regular(7),
                PlayerPosition.EAST to Bid.Regular(1),
                PlayerPosition.WEST to Bid.Regular(1)
            ),
            tricksWon = mapOf(
                PlayerPosition.SOUTH to 6,
                PlayerPosition.NORTH to 6,
                PlayerPosition.EAST to 0,
                PlayerPosition.WEST to 0
            )
        )
        val engine = SpadesEngine()
        engine.setStateForTesting(round1Boston)
        assertTrue(engine.claimTram(Team.NORTH_SOUTH))
        assertEquals(GamePhase.GAME_OVER, engine.state.phase)
        assertEquals(Team.NORTH_SOUTH, engine.state.winningTeam)
        assertTrue(engine.state.isFirstHandBoston)

        // Round 2 winning all 13 tricks does NOT trigger first-hand Boston if under 500 target
        val round2Engine = SpadesEngine()
        round2Engine.setStateForTesting(round1Boston.copy(roundNumber = 2))
        assertTrue(round2Engine.claimTram(Team.NORTH_SOUTH))
        assertEquals(GamePhase.ROUND_ENDED, round2Engine.state.phase)
        assertFalse(round2Engine.state.isFirstHandBoston)
    }
}
