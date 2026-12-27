package com.spades.game.core.model

import java.security.SecureRandom
import java.util.Random

class Deck(
    private val random: Random = SecureRandom()
) {
    companion object {
        fun standard52(): List<Card> =
            Suit.entries.flatMap { suit ->
                Rank.entries.map { rank -> Card(suit, rank) }
            }
    }

    fun deal(): Map<PlayerPosition, List<Card>> {
        val cards = standard52().shuffled(random)
        require(cards.size == 52) { "Deck must have 52 cards before dealing" }

        return mapOf(
            PlayerPosition.SOUTH to cards.subList(0, 13).sorted(),
            PlayerPosition.WEST to cards.subList(13, 26).sorted(),
            PlayerPosition.NORTH to cards.subList(26, 39).sorted(),
            PlayerPosition.EAST to cards.subList(39, 52).sorted()
        )
    }
}
