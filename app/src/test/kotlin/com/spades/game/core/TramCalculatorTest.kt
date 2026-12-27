package com.spades.game.core

import com.spades.game.core.model.Bid
import com.spades.game.core.model.Card
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Rank
import com.spades.game.core.model.Suit
import com.spades.game.core.model.Team
import com.spades.game.core.model.Trick
import com.spades.game.core.rules.TramCalculator
import com.spades.game.core.state.GamePhase
import com.spades.game.core.state.MatchPlayMode
import com.spades.game.core.state.SpadesEngine
import com.spades.game.core.state.SpadesGameState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TramCalculatorTest {

    private fun createBaseState(
        hands: Map<PlayerPosition, List<Card>>,
        phase: GamePhase = GamePhase.PLAYING,
        currentTrick: Trick = Trick(10)
    ): SpadesGameState {
        return SpadesGameState(
            phase = phase,
            hands = hands,
            currentTrick = currentTrick,
            tricksWon = mapOf(
                PlayerPosition.SOUTH to 5,
                PlayerPosition.NORTH to 3,
                PlayerPosition.EAST to 1,
                PlayerPosition.WEST to 0
            ),
            bids = mapOf(
                PlayerPosition.SOUTH to Bid.Regular(5),
                PlayerPosition.NORTH to Bid.Regular(3),
                PlayerPosition.EAST to Bid.Regular(3),
                PlayerPosition.WEST to Bid.Regular(2)
            ),
            spadesBroken = true
        )
    }

    @Test
    fun canClaimTram_whenClaimingTeamHoldsUndisputedTopSpades_returnsTrue() {
        val hands = mapOf(
            PlayerPosition.SOUTH to listOf(
                Card(Suit.SPADES, Rank.ACE),
                Card(Suit.SPADES, Rank.KING),
                Card(Suit.SPADES, Rank.QUEEN)
            ),
            PlayerPosition.NORTH to listOf(
                Card(Suit.HEARTS, Rank.TWO),
                Card(Suit.HEARTS, Rank.THREE),
                Card(Suit.HEARTS, Rank.FOUR)
            ),
            PlayerPosition.EAST to listOf(
                Card(Suit.SPADES, Rank.TEN),
                Card(Suit.HEARTS, Rank.FIVE),
                Card(Suit.HEARTS, Rank.SIX)
            ),
            PlayerPosition.WEST to listOf(
                Card(Suit.SPADES, Rank.NINE),
                Card(Suit.CLUBS, Rank.TWO),
                Card(Suit.CLUBS, Rank.THREE)
            )
        )

        val state = createBaseState(hands)
        val canClaim = TramCalculator.canClaimTram(state, Team.NORTH_SOUTH)
        assertTrue("Team US holds the top 2 spades against East/West and has 3 total spades for 3 tricks", canClaim)
    }

    @Test
    fun canClaimTram_whenOpponentHoldsHigherSpade_returnsFalse() {
        val hands = mapOf(
            PlayerPosition.SOUTH to listOf(
                Card(Suit.SPADES, Rank.KING),
                Card(Suit.SPADES, Rank.QUEEN),
                Card(Suit.SPADES, Rank.JACK)
            ),
            PlayerPosition.NORTH to listOf(
                Card(Suit.HEARTS, Rank.TWO),
                Card(Suit.HEARTS, Rank.THREE),
                Card(Suit.HEARTS, Rank.FOUR)
            ),
            PlayerPosition.EAST to listOf(
                Card(Suit.SPADES, Rank.ACE), // Opponent holds Ace!
                Card(Suit.HEARTS, Rank.FIVE),
                Card(Suit.HEARTS, Rank.SIX)
            ),
            PlayerPosition.WEST to listOf(
                Card(Suit.CLUBS, Rank.TWO),
                Card(Suit.CLUBS, Rank.THREE),
                Card(Suit.CLUBS, Rank.FOUR)
            )
        )

        val state = createBaseState(hands)
        val canClaim = TramCalculator.canClaimTram(state, Team.NORTH_SOUTH)
        assertFalse("East holds the Ace of Spades which can win a trick", canClaim)
    }

    @Test
    fun canClaimTram_whenOpponentsHaveNoSpadesAndUSHasBossCards_returnsTrue() {
        val hands = mapOf(
            PlayerPosition.SOUTH to listOf(
                Card(Suit.HEARTS, Rank.ACE),
                Card(Suit.HEARTS, Rank.KING)
            ),
            PlayerPosition.NORTH to listOf(
                Card(Suit.DIAMONDS, Rank.ACE),
                Card(Suit.DIAMONDS, Rank.KING)
            ),
            PlayerPosition.EAST to listOf(
                Card(Suit.HEARTS, Rank.JACK),
                Card(Suit.DIAMONDS, Rank.TEN)
            ),
            PlayerPosition.WEST to listOf(
                Card(Suit.HEARTS, Rank.TEN),
                Card(Suit.DIAMONDS, Rank.NINE)
            )
        )

        val state = createBaseState(hands)
        val canClaim = TramCalculator.canClaimTram(state, Team.NORTH_SOUTH)
        assertTrue("US holds boss cards in Hearts and Diamonds and opponents have no Spades", canClaim)
    }

    @Test
    fun canClaimTram_duringActiveTrick_returnsFalse() {
        val hands = mapOf(
            PlayerPosition.SOUTH to listOf(Card(Suit.SPADES, Rank.ACE)),
            PlayerPosition.NORTH to listOf(Card(Suit.SPADES, Rank.KING)),
            PlayerPosition.EAST to listOf(Card(Suit.HEARTS, Rank.TWO)),
            PlayerPosition.WEST to listOf(Card(Suit.HEARTS, Rank.THREE))
        )

        val activeTrick = Trick(13).withPlay(PlayerPosition.SOUTH, Card(Suit.SPADES, Rank.ACE))
        val state = createBaseState(hands, currentTrick = activeTrick)

        assertFalse("TRAM cannot be claimed while a trick is currently being played", TramCalculator.canClaimTram(state, Team.NORTH_SOUTH))
    }

    @Test
    fun spadesEngine_claimTram_awardsAllRemainingTricksAndEndsRound() {
        val hands = mapOf(
            PlayerPosition.SOUTH to listOf(
                Card(Suit.SPADES, Rank.ACE),
                Card(Suit.SPADES, Rank.KING)
            ),
            PlayerPosition.NORTH to listOf(
                Card(Suit.SPADES, Rank.QUEEN),
                Card(Suit.SPADES, Rank.JACK)
            ),
            PlayerPosition.EAST to listOf(
                Card(Suit.HEARTS, Rank.TWO),
                Card(Suit.HEARTS, Rank.THREE)
            ),
            PlayerPosition.WEST to listOf(
                Card(Suit.CLUBS, Rank.TWO),
                Card(Suit.CLUBS, Rank.THREE)
            )
        )

        val engine = SpadesEngine()
        engine.setStateForTesting(createBaseState(hands))

        val success = engine.claimTram(Team.NORTH_SOUTH)
        assertTrue(success)

        val finalState = engine.state
        assertEquals(GamePhase.ROUND_ENDED, finalState.phase)
        assertEquals(0, finalState.hands[PlayerPosition.SOUTH]?.size)
        // 5 + 3 = 8 prior tricks + 2 remaining = 10 tricks for NS
        val nsTricks = (finalState.tricksWon[PlayerPosition.SOUTH] ?: 0) + (finalState.tricksWon[PlayerPosition.NORTH] ?: 0)
        assertEquals(10, nsTricks)
    }

    @Test
    fun spadesEngine_claimTram_withNilBidder_awardsTricksToNonNilPartner() {
        val hands = mapOf(
            PlayerPosition.SOUTH to listOf(
                Card(Suit.SPADES, Rank.ACE),
                Card(Suit.SPADES, Rank.KING)
            ),
            PlayerPosition.NORTH to listOf(
                Card(Suit.SPADES, Rank.QUEEN),
                Card(Suit.SPADES, Rank.JACK)
            ),
            PlayerPosition.EAST to listOf(
                Card(Suit.HEARTS, Rank.TWO),
                Card(Suit.HEARTS, Rank.THREE)
            ),
            PlayerPosition.WEST to listOf(
                Card(Suit.CLUBS, Rank.TWO),
                Card(Suit.CLUBS, Rank.THREE)
            )
        )

        // South bid Nil, North bid Regular(8)
        val baseState = createBaseState(hands).copy(
            bids = mapOf(
                PlayerPosition.SOUTH to Bid.Nil,
                PlayerPosition.NORTH to Bid.Regular(8),
                PlayerPosition.EAST to Bid.Regular(2),
                PlayerPosition.WEST to Bid.Regular(2)
            ),
            tricksWon = mapOf(
                PlayerPosition.SOUTH to 0,
                PlayerPosition.NORTH to 8,
                PlayerPosition.EAST to 2,
                PlayerPosition.WEST to 1
            )
        )

        val engine = SpadesEngine()
        engine.setStateForTesting(baseState)

        val success = engine.claimTram(Team.NORTH_SOUTH)
        assertTrue(success)

        val finalState = engine.state
        // Tricks must be awarded to North (the non-nil partner), preserving South's Nil!
        assertEquals(0, finalState.tricksWon[PlayerPosition.SOUTH])
        assertEquals(10, finalState.tricksWon[PlayerPosition.NORTH])
        assertEquals(true, finalState.roundSummary?.get(Team.NORTH_SOUTH)?.nilMade)
    }

    @Test
    fun canClaimTram_isBlockedInLocalAndOnlineMultiplayerModes_whileAdvisoryRemainsTrue() {
        val hands = mapOf(
            PlayerPosition.SOUTH to listOf(Card(Suit.SPADES, Rank.ACE)),
            PlayerPosition.NORTH to listOf(Card(Suit.SPADES, Rank.KING)),
            PlayerPosition.EAST to listOf(Card(Suit.HEARTS, Rank.TWO)),
            PlayerPosition.WEST to listOf(Card(Suit.CLUBS, Rank.TWO))
        )

        val soloState = createBaseState(hands).copy(matchPlayMode = MatchPlayMode.SOLO_AI)
        assertTrue("TRAM should be allowed in solo vs AI mode", TramCalculator.canClaimTram(soloState, Team.NORTH_SOUTH))
        assertTrue(TramCalculator.hasGuaranteedRest(soloState, Team.NORTH_SOUTH))

        val localMulti = soloState.copy(matchPlayMode = MatchPlayMode.LOCAL_MULTIPLAYER)
        assertTrue("Advisory notification remains valid in local multiplayer", TramCalculator.hasGuaranteedRest(localMulti, Team.NORTH_SOUTH))
        assertFalse("TRAM auto-claim must be disabled in local multiplayer", TramCalculator.canClaimTram(localMulti, Team.NORTH_SOUTH))

        val onlineMulti = soloState.copy(matchPlayMode = MatchPlayMode.ONLINE_MULTIPLAYER)
        assertTrue("Advisory notification remains valid in online multiplayer", TramCalculator.hasGuaranteedRest(onlineMulti, Team.NORTH_SOUTH))
        assertFalse("TRAM auto-claim must be disabled in online multiplayer", TramCalculator.canClaimTram(onlineMulti, Team.NORTH_SOUTH))

        val engine = SpadesEngine()
        engine.setStateForTesting(onlineMulti)
        assertFalse("Engine must reject TRAM claim in multiplayer so players must play out the hand", engine.claimTram(Team.NORTH_SOUTH))
    }
}
