package com.spades.game.ui.audio

import com.spades.game.core.model.Card
import com.spades.game.core.model.JokerMode
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Rank
import com.spades.game.core.model.Trick
import com.spades.game.core.rules.TrickResolver
import kotlin.random.Random

enum class TableTalkCategory(val lines: List<String>) {
    FIRST_SPADE_CUT(
        listOf(
            "Hmmm!",
            "what you thought!",
            "Don't worry about it.",
            "Did you see that coming?!",
            "Yeah, boy!"
        )
    ),
    OVER_CUT_SPADE(
        listOf(
            "Not this time!",
            "Ha! And you just lost one!",
            "Not today!",
            "How Bart Simpson say it?  'Eat my shorts!'",
            "Yo, calm down, homie.",
            "Sit yo ass down somewhere.",
            "I got you partner!"
        )
    ),
    BEAT_AN_ACE(
        listOf(
            "I hope you didn't count that.",
            "You got another book?",
            "Hope many ya'll bidded for again?",
            "Please tell me ya'll got a plan?"
        )
    )
}

data class TableTalkEvent(
    val category: TableTalkCategory,
    val speaker: PlayerPosition,
    val line: String
)

/**
 * Detects dramatic trick events (first spade cut, opponent over-cut, beating an Ace)
 * and selects a matching random voice sound bite.
 */
object TableTalkDetector {

    fun detectCategory(
        previousTrick: Trick,
        newTrick: Trick,
        playedCard: Card,
        player: PlayerPosition,
        jokerMode: JokerMode = JokerMode.NONE,
        isCutthroat: Boolean = false
    ): TableTalkCategory? {
        if (previousTrick.plays.isEmpty() || newTrick.plays.isEmpty()) return null
        val leadCard = previousTrick.plays.first().card
        val prevWinner = TrickResolver.resolveCurrentWinner(previousTrick, jokerMode)
        val newWinner = TrickResolver.resolveCurrentWinner(newTrick, jokerMode)

        // 1) Opponent plays right behind a previously played spade with a higher spade and takes the book lead
        val prevPlay = previousTrick.plays.last()
        val isOpponentPlay = if (isCutthroat) {
            prevPlay.player != player
        } else {
            prevPlay.player.team != player.team
        }
        if (!leadCard.isSpade &&
            prevPlay.card.isSpade &&
            playedCard.isSpade &&
            isOpponentPlay &&
            newWinner.player == player &&
            playedCard.trumpStrength(jokerMode) > prevPlay.card.trumpStrength(jokerMode)
        ) {
            return TableTalkCategory.OVER_CUT_SPADE
        }

        // 2) Beating an Ace (of any suit) that was already winning on the table
        if (prevWinner.card.rank == Rank.ACE && newWinner.player == player) {
            return TableTalkCategory.BEAT_AN_ACE
        }

        // 3) First player in the trick to cut a non-spade lead with a spade
        if (!leadCard.isSpade &&
            previousTrick.plays.none { it.card.isSpade } &&
            playedCard.isSpade
        ) {
            return TableTalkCategory.FIRST_SPADE_CUT
        }

        return null
    }

    fun pickEvent(
        previousTrick: Trick,
        newTrick: Trick,
        playedCard: Card,
        player: PlayerPosition,
        jokerMode: JokerMode = JokerMode.NONE,
        isCutthroat: Boolean = false,
        random: Random = Random.Default
    ): TableTalkEvent? {
        val category = detectCategory(
            previousTrick = previousTrick,
            newTrick = newTrick,
            playedCard = playedCard,
            player = player,
            jokerMode = jokerMode,
            isCutthroat = isCutthroat
        ) ?: return null
        val line = category.lines[random.nextInt(category.lines.size)]
        return TableTalkEvent(category = category, speaker = player, line = line)
    }
}
