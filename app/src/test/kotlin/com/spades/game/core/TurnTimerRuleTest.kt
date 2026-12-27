package com.spades.game.core

import com.spades.game.core.state.MatchPlayMode
import com.spades.game.core.state.SpadesGameState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnTimerRuleTest {

    @Test
    fun defaultTimer_is15SecondsAndOptionalInSolo() {
        val state = SpadesGameState()
        assertEquals(MatchPlayMode.SOLO_AI, state.matchPlayMode)
        assertEquals(15, state.turnTimerDurationSeconds)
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
}
