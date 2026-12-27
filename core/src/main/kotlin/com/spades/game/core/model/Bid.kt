package com.spades.game.core.model

sealed interface Bid {
    val tricks: Int

    data class Regular(override val tricks: Int) : Bid {
        init {
            require(tricks in 1..13) { "Regular bid must be between 1 and 13 tricks" }
        }
    }

    data object Nil : Bid {
        override val tricks: Int = 0
    }

    data object BlindNil : Bid {
        override val tricks: Int = 0
    }
}
