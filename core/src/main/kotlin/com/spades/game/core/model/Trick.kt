package com.spades.game.core.model

data class PlayedCard(
    val player: PlayerPosition,
    val card: Card
)

data class Trick(
    val trickNumber: Int,
    val plays: List<PlayedCard> = emptyList()
) {
    init {
        require(trickNumber in 1..13) { "Trick number must be between 1 and 13" }
        require(plays.size <= 4) { "A trick cannot contain more than 4 cards" }
    }

    val leadPlay: PlayedCard? get() = plays.firstOrNull()
    val leadSuit: Suit? get() = leadPlay?.card?.suit
    val isComplete: Boolean get() = plays.size == 4
    val isEmpty: Boolean get() = plays.isEmpty()

    fun withPlay(player: PlayerPosition, card: Card): Trick {
        require(!isComplete) { "Cannot add play to already completed trick #$trickNumber" }
        return copy(plays = plays + PlayedCard(player, card))
    }
}
