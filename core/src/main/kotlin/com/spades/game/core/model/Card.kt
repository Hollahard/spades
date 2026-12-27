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
    ACE(14, "A"),
    LITTLE_JOKER(15, "LJ"),
    BIG_JOKER(16, "BJ");

    val isJoker: Boolean get() = this == LITTLE_JOKER || this == BIG_JOKER

    override fun toString(): String = shortName
}

enum class JokerMode(val displayName: String, val shortLabel: String, val description: String) {
    NONE(
        displayName = "Standard 52",
        shortLabel = "No Jokers",
        description = "Classic 52-card deck (A♠ is highest trump)."
    ),
    TWO_JOKERS(
        displayName = "Big & Little Jokers",
        shortLabel = "2 Jokers",
        description = "Big Joker > Little Joker > A♠…; swaps out 2♣ and 2♥."
    ),
    THREE_JOKERS_DEUCE(
        displayName = "3 Jokers (Big, Lil', Deuce)",
        shortLabel = "3 Jokers",
        description = "Big Joker > Little Joker > 2♠ > A♠…; swaps out 2♣ and 2♥."
    )
}

data class Card(
    val suit: Suit,
    val rank: Rank
) : Comparable<Card> {
    val isSpade: Boolean get() = suit.isSpade
    val isJoker: Boolean get() = rank.isJoker

    /**
     * Effective trick-taking strength under [jokerMode]:
     * - Big Joker = 17, Little Joker = 16
     * - 2♠ = 15 when [JokerMode.THREE_JOKERS_DEUCE] is active
     * - Otherwise standard face/number rank value (2..14)
     */
    fun trumpStrength(jokerMode: JokerMode = JokerMode.NONE): Int {
        if (!isSpade) return rank.value
        return when (rank) {
            Rank.BIG_JOKER -> 17
            Rank.LITTLE_JOKER -> 16
            Rank.TWO -> if (jokerMode == JokerMode.THREE_JOKERS_DEUCE) 15 else rank.value
            else -> rank.value
        }
    }

    override fun compareTo(other: Card): Int {
        val suitComp = this.suit.ordinal.compareTo(other.suit.ordinal)
        return if (suitComp != 0) suitComp else this.rank.value.compareTo(other.rank.value)
    }

    override fun toString(): String = when (rank) {
        Rank.BIG_JOKER -> "BJ★"
        Rank.LITTLE_JOKER -> "LJ★"
        else -> "${rank.shortName}${suit.symbol}"
    }
}

/**
 * Sorts a collection of cards with alternating suit colors (Black, Red, Black, Red)
 * and ascending ranks within each suit to maximize visual clarity for players.
 */
fun List<Card>.sortedWithAlternatingColors(jokerMode: JokerMode = JokerMode.NONE): List<Card> {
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
            .thenBy { it.trumpStrength(jokerMode) }
    )
}
