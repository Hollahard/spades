package com.spades.game.core.model

enum class Suit(val symbol: String, val isSpade: Boolean = false) {
    CLUBS("♣"),
    DIAMONDS("♦"),
    HEARTS("♥"),
    SPADES("♠", isSpade = true);

    override fun toString(): String = symbol
}

enum class Rank(val value: Int, val shortName: String) {
    TWO(2, "2"),
    THREE(3, "3"),
    FOUR(4, "4"),
    FIVE(5, "5"),
    SIX(6, "6"),
    SEVEN(7, "7"),
    EIGHT(8, "8"),
    NINE(9, "9"),
    TEN(10, "10"),
    JACK(11, "J"),
    QUEEN(12, "Q"),
    KING(13, "K"),
    ACE(14, "A");

    override fun toString(): String = shortName
}

data class Card(
    val suit: Suit,
    val rank: Rank
) : Comparable<Card> {
    val isSpade: Boolean get() = suit.isSpade

    override fun compareTo(other: Card): Int {
        val suitComp = this.suit.ordinal.compareTo(other.suit.ordinal)
        return if (suitComp != 0) suitComp else this.rank.value.compareTo(other.rank.value)
    }

    override fun toString(): String = "${rank.shortName}${suit.symbol}"
}

/**
 * Sorts a collection of cards with alternating suit colors (Black, Red, Black, Red)
 * and ascending ranks within each suit to maximize visual clarity for players.
 */
fun List<Card>.sortedWithAlternatingColors(): List<Card> {
    if (size <= 1) return this

    val presentSuits = map { it.suit }.distinct()
    val blackSuits = presentSuits.filter { it == Suit.SPADES || it == Suit.CLUBS }
        .sortedByDescending { it == Suit.SPADES }
    val redSuits = presentSuits.filter { it == Suit.HEARTS || it == Suit.DIAMONDS }
        .sortedByDescending { it == Suit.HEARTS }

    val suitOrder = mutableListOf<Suit>()
    var bIdx = 0
    var rIdx = 0
    val startWithBlack = blackSuits.size >= redSuits.size
    var expectBlack = startWithBlack

    while (bIdx < blackSuits.size || rIdx < redSuits.size) {
        if (expectBlack && bIdx < blackSuits.size) {
            suitOrder.add(blackSuits[bIdx++])
            expectBlack = false
        } else if (!expectBlack && rIdx < redSuits.size) {
            suitOrder.add(redSuits[rIdx++])
            expectBlack = true
        } else if (bIdx < blackSuits.size) {
            suitOrder.add(blackSuits[bIdx++])
        } else if (rIdx < redSuits.size) {
            suitOrder.add(redSuits[rIdx++])
        }
    }

    return sortedWith(
        compareBy<Card> { suitOrder.indexOf(it.suit) }
            .thenBy { it.rank.value }
    )
}
