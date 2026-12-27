package com.spades.game.core.model

import java.security.SecureRandom
import java.util.Random

class Deck(
    private val random: Random = SecureRandom()
) {
    companion object {
        private val STANDARD_RANKS = Rank.entries.filterNot { it.isJoker }

        fun standard52(): List<Card> =
            Suit.entries.flatMap { suit ->
                STANDARD_RANKS.map { rank -> Card(suit, rank) }
            }

        fun buildDeck(jokerMode: JokerMode = JokerMode.NONE): List<Card> {
            return when (jokerMode) {
                JokerMode.NONE -> standard52()
                JokerMode.TWO_JOKERS, JokerMode.THREE_JOKERS_DEUCE -> {
                    val base = standard52().filterNot { card ->
                        (card.suit == Suit.CLUBS && card.rank == Rank.TWO) ||
                            (card.suit == Suit.HEARTS && card.rank == Rank.TWO)
                    }
                    base + listOf(
                        Card(Suit.SPADES, Rank.LITTLE_JOKER),
                        Card(Suit.SPADES, Rank.BIG_JOKER)
                    )
                }
            }
        }
    }

    fun deal(jokerMode: JokerMode = JokerMode.NONE): Map<PlayerPosition, List<Card>> {
        val cards = buildDeck(jokerMode).shuffled(random)
        require(cards.size == 52) { "Deck must have 52 cards before dealing" }

        val cardComparator = compareBy<Card> { it.suit.ordinal }.thenBy { it.trumpStrength(jokerMode) }
        return mapOf(
            PlayerPosition.SOUTH to cards.subList(0, 13).sortedWith(cardComparator),
            PlayerPosition.WEST to cards.subList(13, 26).sortedWith(cardComparator),
            PlayerPosition.NORTH to cards.subList(26, 39).sortedWith(cardComparator),
            PlayerPosition.EAST to cards.subList(39, 52).sortedWith(cardComparator)
        )
    }
}
