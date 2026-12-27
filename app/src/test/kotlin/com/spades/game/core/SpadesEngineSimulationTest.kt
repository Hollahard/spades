package com.spades.game.core

import com.spades.game.core.ai.AiDifficulty
import com.spades.game.core.ai.AiPlayContext
import com.spades.game.core.ai.SmartHeuristicAi
import com.spades.game.core.model.Bid
import com.spades.game.core.model.GameMode
import com.spades.game.core.model.JokerMode
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Team
import com.spades.game.core.rules.LegalPlayValidator
import com.spades.game.core.state.GamePhase
import com.spades.game.core.state.SpadesEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpadesEngineSimulationTest {

    @Test
    fun simulation_runs100FullRoundsAcrossAllGameModesWithoutRuleViolationsOrDeadlocks() {
        val ai = SmartHeuristicAi()
        val engine = SpadesEngine(ai = ai)
        var totalRoundsCompleted = 0
        val modes = GameMode.entries // STANDARD, MIRROR, SUICIDE, WHIZ, CUTTHROAT
        val roundsPerMode = 25

        for (mode in modes) {
            var modeRounds = 0
            engine.startNewGame(
                gameMode = mode,
                aiDifficulty = AiDifficulty.HARD,
                jokerMode = JokerMode.entries[mode.ordinal % JokerMode.entries.size]
            )

            while (modeRounds < roundsPerMode) {
                when (engine.state.phase) {
                    GamePhase.DEALING -> {
                        engine.startNewRound()
                    }
                    GamePhase.BIDDING -> {
                        val current = engine.state.currentTurn
                        val hand = engine.state.hands[current]!!
                        val bid = ai.decideBid(
                            hand,
                            current,
                            engine.state.bids,
                            engine.state.gameMode,
                            jokerMode = engine.state.jokerMode
                        )
                        engine.submitBid(current, bid)
                    }
                    GamePhase.PLAYING -> {
                        val current = engine.state.currentTurn
                        val hand = engine.state.hands[current]!!
                        val legal = LegalPlayValidator.getLegalCards(hand, engine.state.currentTrick, engine.state.spadesBroken)

                        assertTrue("Player $current must have legal cards to play in ${mode.displayName}", legal.isNotEmpty())

                        val context = AiPlayContext(
                            myPosition = current,
                            bids = engine.state.bids,
                            tricksWon = engine.state.tricksWon,
                            spadesBroken = engine.state.spadesBroken,
                            completedTricks = engine.state.completedTricks,
                            gameMode = engine.state.gameMode,
                            difficulty = engine.state.aiDifficulty,
                            jokerMode = engine.state.jokerMode
                        )
                        val cardToPlay = ai.selectPlay(hand, engine.state.currentTrick, legal, context)

                        assertTrue("Card $cardToPlay must be strictly legal in ${mode.displayName}", legal.contains(cardToPlay))

                        engine.playCard(current, cardToPlay)
                    }
                    GamePhase.ROUND_ENDED -> {
                        modeRounds++
                        totalRoundsCompleted++
                        assertEquals(13, engine.state.completedTricks.size)
                        val totalTricksWon = engine.state.tricksWon.values.sum()
                        assertEquals("All 13 tricks must be accounted for", 13, totalTricksWon)

                        // Rotate joker variant across rounds and start next round
                        engine.setJokerMode(JokerMode.entries[modeRounds % JokerMode.entries.size])
                        engine.startNewRound()
                    }
                    GamePhase.GAME_OVER -> {
                        modeRounds++
                        totalRoundsCompleted++
                        // Reset for next game simulation in this mode
                        engine.startNewGame(
                            gameMode = mode,
                            aiDifficulty = AiDifficulty.HARD,
                            jokerMode = JokerMode.entries[modeRounds % JokerMode.entries.size]
                        )
                    }
                }
            }
        }

        assertEquals(modes.size * roundsPerMode, totalRoundsCompleted)
    }

    @Test
    fun biddingOrder_completesTeamByTeamAcrossAllRotationsAndShowsTeamTotal() {
        val engine = SpadesEngine(ai = SmartHeuristicAi())
        engine.startNewGame(gameMode = GameMode.STANDARD, aiDifficulty = AiDifficulty.HARD)

        // Round 1 (Dealer = WEST): North -> South (US) then East -> West (THEM)
        assertEquals(PlayerPosition.NORTH, engine.state.currentTurn)
        assertEquals("Bid: —", engine.state.teamBidSummary(Team.NORTH_SOUTH))
        engine.submitBid(PlayerPosition.NORTH, Bid.Regular(3))
        assertEquals(PlayerPosition.SOUTH, engine.state.currentTurn)
        assertEquals("Bid: 3 + ?", engine.state.teamBidSummary(Team.NORTH_SOUTH))
        engine.submitBid(PlayerPosition.SOUTH, Bid.Regular(4))
        assertEquals("Bid: 7", engine.state.teamBidSummary(Team.NORTH_SOUTH))
        assertEquals(PlayerPosition.EAST, engine.state.currentTurn)
        engine.submitBid(PlayerPosition.EAST, Bid.Nil)
        assertEquals("Bid: Nil + ?", engine.state.teamBidSummary(Team.EAST_WEST))
        assertEquals(PlayerPosition.WEST, engine.state.currentTurn)
        engine.submitBid(PlayerPosition.WEST, Bid.Regular(3))
        assertEquals("Bid: 3 + Nil", engine.state.teamBidSummary(Team.EAST_WEST))
        assertEquals(GamePhase.PLAYING, engine.state.phase)

        // Round 2 (Dealer = NORTH): East -> West (THEM) finish first before South (US) bids
        engine.startNewRound()
        assertEquals(PlayerPosition.EAST, engine.state.currentTurn)
        engine.submitBid(PlayerPosition.EAST, Bid.Regular(2))
        assertEquals(PlayerPosition.WEST, engine.state.currentTurn)
        engine.submitBid(PlayerPosition.WEST, Bid.Regular(4))
        assertEquals(PlayerPosition.SOUTH, engine.state.currentTurn)
        assertEquals("Bid: 6", engine.state.teamBidSummary(Team.EAST_WEST))
        engine.submitBid(PlayerPosition.SOUTH, Bid.Regular(3))
        assertEquals(PlayerPosition.NORTH, engine.state.currentTurn)
        engine.submitBid(PlayerPosition.NORTH, Bid.Regular(3))
        assertEquals(GamePhase.PLAYING, engine.state.phase)

        // Round 3 (Dealer = EAST): South -> North (US) then West -> East (THEM)
        engine.startNewRound()
        assertEquals(PlayerPosition.SOUTH, engine.state.currentTurn)
        engine.submitBid(PlayerPosition.SOUTH, Bid.BlindNil)
        assertEquals("Bid: B.Nil + ?", engine.state.teamBidSummary(Team.NORTH_SOUTH))
        assertEquals(PlayerPosition.NORTH, engine.state.currentTurn)
        engine.submitBid(PlayerPosition.NORTH, Bid.Nil)
        assertEquals("Bid: Nil + B.Nil", engine.state.teamBidSummary(Team.NORTH_SOUTH))
        assertEquals(PlayerPosition.WEST, engine.state.currentTurn)
        engine.submitBid(PlayerPosition.WEST, Bid.Regular(4))
        assertEquals(PlayerPosition.EAST, engine.state.currentTurn)
        engine.submitBid(PlayerPosition.EAST, Bid.Regular(4))
        assertEquals(GamePhase.PLAYING, engine.state.phase)

        // Round 4 (Dealer = SOUTH): West -> East (THEM) then North -> South (US)
        engine.startNewRound()
        assertEquals(PlayerPosition.WEST, engine.state.currentTurn)
        engine.submitBid(PlayerPosition.WEST, Bid.Nil)
        assertEquals(PlayerPosition.EAST, engine.state.currentTurn)
        engine.submitBid(PlayerPosition.EAST, Bid.Nil)
        assertEquals("Bid: 2×Nil", engine.state.teamBidSummary(Team.EAST_WEST))
        assertEquals(PlayerPosition.NORTH, engine.state.currentTurn)
        engine.submitBid(PlayerPosition.NORTH, Bid.Regular(5))
        assertEquals(PlayerPosition.SOUTH, engine.state.currentTurn)
    }
}
