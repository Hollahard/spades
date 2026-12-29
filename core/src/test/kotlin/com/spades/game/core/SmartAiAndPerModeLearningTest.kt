package com.spades.game.core

import com.spades.game.core.ai.AiDifficulty
import com.spades.game.core.ai.AiPlayContext
import com.spades.game.core.ai.SmartHeuristicAi
import com.spades.game.core.model.Bid
import com.spades.game.core.model.Card
import com.spades.game.core.model.GameMode
import com.spades.game.core.model.PlayedCard
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Rank
import com.spades.game.core.model.Suit
import com.spades.game.core.model.Trick
import com.spades.game.core.profile.AuthResult
import com.spades.game.core.profile.InMemoryProfileRepository
import com.spades.game.core.profile.MatchResultRecord
import com.spades.game.core.profile.PartnerPlaystyleModel
import com.spades.game.core.profile.PartnerRoundObservation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartAiAndPerModeLearningTest {

    private val ai = SmartHeuristicAi()

    @Test
    fun partnerNorthDucksWhenSouthIsWinningClubTrick() {
        // East leads 10♣, South plays J♣ (winning), West plays 9♣ -> North should play lowest club (3♣)
        val trick = Trick(
            trickNumber = 1,
            plays = listOf(
                PlayedCard(PlayerPosition.EAST, Card(Suit.CLUBS, Rank.TEN)),
                PlayedCard(PlayerPosition.SOUTH, Card(Suit.CLUBS, Rank.JACK)),
                PlayedCard(PlayerPosition.WEST, Card(Suit.CLUBS, Rank.NINE))
            )
        )
        val northHand = listOf(
            Card(Suit.CLUBS, Rank.THREE),
            Card(Suit.CLUBS, Rank.ACE),
            Card(Suit.SPADES, Rank.KING)
        )
        val context = AiPlayContext(
            myPosition = PlayerPosition.NORTH,
            bids = mapOf(
                PlayerPosition.SOUTH to Bid.Regular(3),
                PlayerPosition.NORTH to Bid.Regular(3),
                PlayerPosition.EAST to Bid.Regular(3),
                PlayerPosition.WEST to Bid.Regular(3)
            ),
            tricksWon = emptyMap(),
            spadesBroken = false,
            gameMode = GameMode.STANDARD,
            difficulty = AiDifficulty.HARD,
            teamCumulativeBags = 0
        )

        val chosen = ai.selectPlay(northHand, trick, listOf(Card(Suit.CLUBS, Rank.THREE), Card(Suit.CLUBS, Rank.ACE)), context)
        assertEquals(Card(Suit.CLUBS, Rank.THREE), chosen)
    }

    @Test
    fun partnerVoidUnderPartnerWithLowBagsDiscardsLowestNonSpadeInsteadOfOvertrumping() {
        val trick = Trick(
            trickNumber = 3,
            plays = listOf(
                PlayedCard(PlayerPosition.EAST, Card(Suit.HEARTS, Rank.TEN)),
                PlayedCard(PlayerPosition.SOUTH, Card(Suit.HEARTS, Rank.ACE))
            )
        )
        val northHand = listOf(
            Card(Suit.SPADES, Rank.KING),
            Card(Suit.DIAMONDS, Rank.TWO),
            Card(Suit.DIAMONDS, Rank.QUEEN)
        )
        val context = AiPlayContext(
            myPosition = PlayerPosition.NORTH,
            bids = mapOf(
                PlayerPosition.SOUTH to Bid.Regular(3),
                PlayerPosition.NORTH to Bid.Regular(3)
            ),
            tricksWon = mapOf(PlayerPosition.NORTH to 1, PlayerPosition.SOUTH to 1),
            spadesBroken = true,
            teamCumulativeBags = 2
        )

        val chosen = ai.selectPlay(northHand, trick, northHand, context)
        assertEquals(Card(Suit.DIAMONDS, Rank.TWO), chosen)
    }

    @Test
    fun partnerVoidUnderPartnerWithSixPlusBagsAndStrongBidShareDiscardsHighestNonSpade() {
        val trick = Trick(
            trickNumber = 4,
            plays = listOf(
                PlayedCard(PlayerPosition.EAST, Card(Suit.CLUBS, Rank.TEN)),
                PlayedCard(PlayerPosition.SOUTH, Card(Suit.CLUBS, Rank.JACK)),
                PlayedCard(PlayerPosition.WEST, Card(Suit.CLUBS, Rank.NINE))
            )
        )
        // North is void in clubs, already has 2/2 tricks (100% bid share met!), team has 6 bags -> dump K♦ (not 2♦ or spade!)
        val northHand = listOf(
            Card(Suit.SPADES, Rank.ACE),
            Card(Suit.DIAMONDS, Rank.TWO),
            Card(Suit.DIAMONDS, Rank.KING)
        )
        val context = AiPlayContext(
            myPosition = PlayerPosition.NORTH,
            bids = mapOf(
                PlayerPosition.SOUTH to Bid.Regular(3),
                PlayerPosition.NORTH to Bid.Regular(2)
            ),
            tricksWon = mapOf(PlayerPosition.NORTH to 2, PlayerPosition.SOUTH to 2),
            spadesBroken = true,
            teamCumulativeBags = 6
        )

        val chosen = ai.selectPlay(northHand, trick, northHand, context)
        assertEquals(Card(Suit.DIAMONDS, Rank.KING), chosen)
    }

    @Test
    fun leadAvoidsSuitPreviouslyCutByOpponent() {
        val completed = listOf(
            Trick(
                trickNumber = 1,
                plays = listOf(
                    PlayedCard(PlayerPosition.NORTH, Card(Suit.HEARTS, Rank.FOUR)),
                    PlayedCard(PlayerPosition.EAST, Card(Suit.SPADES, Rank.FIVE)),
                    PlayedCard(PlayerPosition.SOUTH, Card(Suit.HEARTS, Rank.SEVEN)),
                    PlayedCard(PlayerPosition.WEST, Card(Suit.HEARTS, Rank.TWO))
                )
            )
        )
        val hand = listOf(
            Card(Suit.HEARTS, Rank.ACE),
            Card(Suit.DIAMONDS, Rank.ACE)
        )
        val context = AiPlayContext(
            myPosition = PlayerPosition.NORTH,
            bids = mapOf(PlayerPosition.NORTH to Bid.Regular(3), PlayerPosition.SOUTH to Bid.Regular(3)),
            tricksWon = emptyMap(),
            spadesBroken = true,
            completedTricks = completed
        )

        val chosen = ai.selectPlay(hand, Trick(2), hand, context)
        assertEquals(Card(Suit.DIAMONDS, Rank.ACE), chosen)
    }

    @Test
    fun perModeStatsAndThreeMatchWarmupAndTwoHundredMatchCapWorkCorrectly() {
        val repo = InMemoryProfileRepository()
        val created = repo.createLocalProfile("AcePlayer", "1234") as AuthResult.Success
        assertEquals(0, created.profile.statsForMode(GameMode.STANDARD).gamesPlayed)

        // Update observations during matches 1..2: model records but MUST remain inactive (< 3 matches)
        repeat(2) {
            repo.updatePartnerModel(
                PartnerRoundObservation(
                    regularBid = 3,
                    tricksWon = 5,
                    totalLeads = 3,
                    aggressiveLeads = 3,
                    cutOpportunities = 2,
                    spadeCuts = 2
                ),
                mode = GameMode.STANDARD
            )
            val p = repo.recordMatchResult(MatchResultRecord(won = true, teamScore = 500, roundsPlayed = 5, mode = GameMode.STANDARD))!!
            assertFalse(p.partnerModelForMode(GameMode.STANDARD).isActive)
        }

        // Match 3 completes -> Standard adaptive model activates! Mirror remains 0/3 (isolated!)
        val afterMatch3 = repo.recordMatchResult(MatchResultRecord(won = false, teamScore = 180, roundsPlayed = 4, mode = GameMode.STANDARD))!!
        assertTrue(afterMatch3.partnerModelForMode(GameMode.STANDARD).isActive)
        assertEquals(3, afterMatch3.statsForMode(GameMode.STANDARD).gamesPlayed)
        assertEquals(2, afterMatch3.statsForMode(GameMode.STANDARD).gamesWon)
        assertEquals(0, afterMatch3.statsForMode(GameMode.MIRROR).gamesPlayed)
        assertFalse(afterMatch3.partnerModelForMode(GameMode.MIRROR).isActive)

        // Record a Mirror win -> combined total is 4, Standard stays 3, Mirror becomes 1
        val afterMirror = repo.recordMatchResult(MatchResultRecord(won = true, teamScore = 300, roundsPlayed = 3, mode = GameMode.MIRROR))!!
        assertEquals(4, afterMirror.stats.gamesPlayed)
        assertEquals(3, afterMirror.statsForMode(GameMode.STANDARD).gamesPlayed)
        assertEquals(1, afterMirror.statsForMode(GameMode.MIRROR).gamesPlayed)

        // Verify 200-match cap
        var model = PartnerPlaystyleModel()
        repeat(210) {
            model = model.withMatchCompleted()
        }
        assertEquals(PartnerPlaystyleModel.MAX_LEARNING_MATCHES, model.matchesObserved)
        assertTrue(model.isCapped)
    }

    @Test
    fun partnerCutsWithSpadeToBeatSouthNilWinningCard() {
        // South bid Nil and played K♥ (currently winning!). North is void in hearts -> MUST cut with Spade!
        val trick = Trick(
            trickNumber = 2,
            plays = listOf(
                PlayedCard(PlayerPosition.EAST, Card(Suit.HEARTS, Rank.FOUR)),
                PlayedCard(PlayerPosition.SOUTH, Card(Suit.HEARTS, Rank.KING)),
                PlayedCard(PlayerPosition.WEST, Card(Suit.HEARTS, Rank.SEVEN))
            )
        )
        val northHand = listOf(
            Card(Suit.SPADES, Rank.FIVE),
            Card(Suit.CLUBS, Rank.TWO),
            Card(Suit.DIAMONDS, Rank.THREE)
        )
        val context = AiPlayContext(
            myPosition = PlayerPosition.NORTH,
            bids = mapOf(
                PlayerPosition.SOUTH to Bid.Nil,
                PlayerPosition.NORTH to Bid.Regular(4)
            ),
            tricksWon = emptyMap(),
            spadesBroken = true
        )

        val chosen = ai.selectPlay(northHand, trick, northHand, context)
        assertEquals(Card(Suit.SPADES, Rank.FIVE), chosen)
    }

    @Test
    fun partnerLeadsHighNonSpadeWhenPartnerBidBlindNil() {
        val northHand = listOf(
            Card(Suit.CLUBS, Rank.TWO),
            Card(Suit.CLUBS, Rank.KING),
            Card(Suit.DIAMONDS, Rank.FOUR)
        )
        val context = AiPlayContext(
            myPosition = PlayerPosition.NORTH,
            bids = mapOf(
                PlayerPosition.SOUTH to Bid.BlindNil,
                PlayerPosition.NORTH to Bid.Regular(4)
            ),
            tricksWon = emptyMap(),
            spadesBroken = false
        )

        val lead = ai.selectPlay(northHand, Trick(1), northHand, context)
        assertEquals(Card(Suit.CLUBS, Rank.KING), lead)
    }

    @Test
    fun blindNilNpcSloughsHighDangerousSpadeUnderHigherTrump() {
        val trick = Trick(
            trickNumber = 5,
            plays = listOf(
                PlayedCard(PlayerPosition.EAST, Card(Suit.HEARTS, Rank.THREE)),
                PlayedCard(PlayerPosition.SOUTH, Card(Suit.SPADES, Rank.KING))
            )
        )
        val northHand = listOf(
            Card(Suit.SPADES, Rank.QUEEN),
            Card(Suit.SPADES, Rank.TWO),
            Card(Suit.DIAMONDS, Rank.FOUR)
        )
        val context = AiPlayContext(
            myPosition = PlayerPosition.NORTH,
            bids = mapOf(
                PlayerPosition.NORTH to Bid.BlindNil,
                PlayerPosition.SOUTH to Bid.Regular(4)
            ),
            tricksWon = emptyMap(),
            spadesBroken = true
        )

        val chosen = ai.selectPlay(northHand, trick, northHand, context)
        assertEquals(Card(Suit.SPADES, Rank.QUEEN), chosen)
    }
}
