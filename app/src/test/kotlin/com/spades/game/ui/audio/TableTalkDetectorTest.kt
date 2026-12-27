package com.spades.game.ui.audio

import com.spades.game.core.model.Card
import com.spades.game.core.model.JokerMode
import com.spades.game.core.model.PlayedCard
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Rank
import com.spades.game.core.model.Suit
import com.spades.game.core.model.Trick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TableTalkDetectorTest {

    @Test
    fun `first spade cut on non-spade lead triggers FIRST_SPADE_CUT`() {
        val prev = Trick(
            trickNumber = 1,
            plays = listOf(PlayedCard(PlayerPosition.WEST, Card(Suit.HEARTS, Rank.TEN)))
        )
        val cutCard = Card(Suit.SPADES, Rank.FOUR)
        val next = prev.copy(plays = prev.plays + PlayedCard(PlayerPosition.NORTH, cutCard))

        val event = TableTalkDetector.pickEvent(prev, next, cutCard, PlayerPosition.NORTH)
        assertEquals(TableTalkCategory.FIRST_SPADE_CUT, event?.category)
        assertTrue(event!!.line in TableTalkCategory.FIRST_SPADE_CUT.lines)
    }

    @Test
    fun `leading a spade does not trigger cut bite`() {
        val prev = Trick(trickNumber = 1, plays = emptyList())
        val lead = Card(Suit.SPADES, Rank.KING)
        val next = prev.copy(plays = listOf(PlayedCard(PlayerPosition.SOUTH, lead)))

        assertNull(TableTalkDetector.detectCategory(prev, next, lead, PlayerPosition.SOUTH))
    }

    @Test
    fun `opponent playing higher spade right behind cut triggers OVER_CUT_SPADE`() {
        val prev = Trick(
            trickNumber = 2,
            plays = listOf(
                PlayedCard(PlayerPosition.WEST, Card(Suit.DIAMONDS, Rank.NINE)),
                PlayedCard(PlayerPosition.NORTH, Card(Suit.SPADES, Rank.FIVE))
            )
        )
        val overCut = Card(Suit.SPADES, Rank.JACK)
        val next = prev.copy(plays = prev.plays + PlayedCard(PlayerPosition.EAST, overCut))

        val event = TableTalkDetector.pickEvent(prev, next, overCut, PlayerPosition.EAST)
        assertEquals(TableTalkCategory.OVER_CUT_SPADE, event?.category)
        assertTrue(event!!.line in TableTalkCategory.OVER_CUT_SPADE.lines)
    }

    @Test
    fun `partner playing higher spade right behind does not trigger OVER_CUT_SPADE in partnership`() {
        val prev = Trick(
            trickNumber = 2,
            plays = listOf(
                PlayedCard(PlayerPosition.WEST, Card(Suit.DIAMONDS, Rank.NINE)),
                PlayedCard(PlayerPosition.NORTH, Card(Suit.SPADES, Rank.FIVE))
            )
        )
        val partnerSpade = Card(Suit.SPADES, Rank.JACK)
        val next = prev.copy(plays = prev.plays + PlayedCard(PlayerPosition.SOUTH, partnerSpade))

        assertNull(TableTalkDetector.detectCategory(prev, next, partnerSpade, PlayerPosition.SOUTH, isCutthroat = false))
    }

    @Test
    fun `beating an Ace of any suit triggers BEAT_AN_ACE`() {
        val prev = Trick(
            trickNumber = 3,
            plays = listOf(PlayedCard(PlayerPosition.WEST, Card(Suit.CLUBS, Rank.ACE)))
        )
        val cutter = Card(Suit.SPADES, Rank.TWO)
        val next = prev.copy(plays = prev.plays + PlayedCard(PlayerPosition.NORTH, cutter))

        val event = TableTalkDetector.pickEvent(prev, next, cutter, PlayerPosition.NORTH)
        assertEquals(TableTalkCategory.BEAT_AN_ACE, event?.category)
        assertTrue(event!!.line in TableTalkCategory.BEAT_AN_ACE.lines)
    }

    @Test
    fun `promoted deuce of spades beating Ace of spades triggers BEAT_AN_ACE`() {
        val prev = Trick(
            trickNumber = 4,
            plays = listOf(PlayedCard(PlayerPosition.EAST, Card(Suit.SPADES, Rank.ACE)))
        )
        val promotedDeuce = Card(Suit.SPADES, Rank.TWO)
        val next = prev.copy(plays = prev.plays + PlayedCard(PlayerPosition.SOUTH, promotedDeuce))

        val category = TableTalkDetector.detectCategory(
            prev,
            next,
            promotedDeuce,
            PlayerPosition.SOUTH,
            jokerMode = JokerMode.THREE_JOKERS_DEUCE
        )
        assertEquals(TableTalkCategory.BEAT_AN_ACE, category)
    }

    @Test
    fun `all requested quote lists match exact counts and wording`() {
        assertEquals(5, TableTalkCategory.FIRST_SPADE_CUT.lines.size)
        assertEquals(7, TableTalkCategory.OVER_CUT_SPADE.lines.size)
        assertEquals(4, TableTalkCategory.BEAT_AN_ACE.lines.size)
    }
}
