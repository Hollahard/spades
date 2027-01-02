package com.spades.game.core

import com.spades.game.core.model.Bid
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.state.GamePhase
import com.spades.game.core.state.MatchPlayMode
import com.spades.game.core.state.SpadesEngine
import com.spades.game.core.state.SpadesGameState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnTimerRuleTest {

    @Test
    fun defaultTimer_is18SecondsPlay_33SecondsBid_andOptionalInSolo() {
        val state = SpadesGameState()
        assertEquals(MatchPlayMode.SOLO_AI, state.matchPlayMode)
        assertEquals(18, state.turnTimerDurationSeconds)
        assertEquals(33, state.biddingTimerDurationSeconds)
        assertEquals(18, state.copy(phase = GamePhase.PLAYING).activeTurnTimerSeconds)
        assertEquals(33, state.copy(phase = GamePhase.BIDDING).activeTurnTimerSeconds)
        assertFalse(state.turnTimerEnabledInSolo)
        assertFalse(state.isTurnTimerEffective)

        val soloEnabled = state.copy(turnTimerEnabledInSolo = true)
        assertTrue(soloEnabled.isTurnTimerEffective)
    }

    @Test
    fun multiplayerModes_automaticallyEnableTurnTimerEvenWhenSoloToggleIsOff() {
        val localMultiplayer = SpadesGameState(
            matchPlayMode = MatchPlayMode.LOCAL_MULTIPLAYER,
            turnTimerEnabledInSolo = false
        )
        assertTrue(localMultiplayer.matchPlayMode.isMultiplayer)
        assertTrue(localMultiplayer.isTurnTimerEffective)

        val onlineMultiplayer = SpadesGameState(
            matchPlayMode = MatchPlayMode.ONLINE_MULTIPLAYER,
            turnTimerEnabledInSolo = false
        )
        assertTrue(onlineMultiplayer.matchPlayMode.isMultiplayer)
        assertTrue(onlineMultiplayer.isTurnTimerEffective)
    }

    @Test
    fun dealingBiddingAndFirstLead_rotateClockwiseAcrossAllFourRounds() {
        val engine = SpadesEngine()
        engine.startNewGame()
        val expectedDealers = listOf(
            PlayerPosition.WEST,
            PlayerPosition.NORTH,
            PlayerPosition.EAST,
            PlayerPosition.SOUTH
        )
        for ((idx, expectedDealer) in expectedDealers.withIndex()) {
            if (idx > 0) engine.startNewRound()
            val gs = engine.state
            assertEquals("Round ${idx + 1} dealer", expectedDealer, gs.dealer)
            val expectedFirst = expectedDealer.next
            val expectedOrder = listOf(
                expectedFirst,
                expectedFirst.partner,
                expectedFirst.next,
                expectedFirst.next.partner
            )
            val actualBidOrder = mutableListOf<PlayerPosition>()
            repeat(4) {
                val turn = engine.state.currentTurn
                actualBidOrder.add(turn)
                engine.submitBid(turn, Bid.Regular(3))
            }
            assertEquals("Round ${idx + 1} team-by-team bid order", expectedOrder, actualBidOrder)
            assertEquals(GamePhase.PLAYING, engine.state.phase)
            assertEquals("Round ${idx + 1} first lead must be dealer.next", expectedFirst, engine.state.currentTurn)
        }
    }
}
