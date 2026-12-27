package com.spades.game.core.model

enum class GameMode(val displayName: String, val description: String) {
    STANDARD(
        displayName = "Standard",
        description = "Classic partnership Spades. Bid 1–13 or Nil."
    ),
    MIRROR(
        displayName = "Mirror",
        description = "Your bid is locked to the exact count of Spades in your hand."
    ),
    SUICIDE(
        displayName = "Suicide",
        description = "One partner must bid Nil; the other partner must bid 1–13."
    ),
    WHIZ(
        displayName = "Whiz",
        description = "Each player must bid either their count of Spades or Nil."
    ),
    CUTTHROAT(
        displayName = "Cutthroat",
        description = "Solo free-for-all (4 players). Everyone bids and scores individually—no teams!"
    );

    val isCutthroat: Boolean get() = this == CUTTHROAT
}
