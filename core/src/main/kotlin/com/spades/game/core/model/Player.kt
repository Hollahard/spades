package com.spades.game.core.model

enum class Team(val displayName: String) {
    NORTH_SOUTH("Top / Bottom"),
    EAST_WEST("Left / Right");

    val opponent: Team
        get() = when (this) {
            NORTH_SOUTH -> EAST_WEST
            EAST_WEST -> NORTH_SOUTH
        }

    val members: List<PlayerPosition>
        get() = when (this) {
            NORTH_SOUTH -> listOf(PlayerPosition.SOUTH, PlayerPosition.NORTH)
            EAST_WEST -> listOf(PlayerPosition.EAST, PlayerPosition.WEST)
        }
}

enum class PlayerPosition(val displayName: String, val isHuman: Boolean = false) {
    SOUTH("You", isHuman = true),
    WEST("Left (Bot)"),
    NORTH("Partner (Top)"),
    EAST("Right (Bot)");

    val team: Team
        get() = when (this) {
            SOUTH, NORTH -> Team.NORTH_SOUTH
            EAST, WEST -> Team.EAST_WEST
        }

    val partner: PlayerPosition
        get() = when (this) {
            SOUTH -> NORTH
            NORTH -> SOUTH
            EAST -> WEST
            WEST -> EAST
        }

    val next: PlayerPosition
        get() = when (this) {
            SOUTH -> WEST
            WEST -> NORTH
            NORTH -> EAST
            EAST -> SOUTH
        }

    val previous: PlayerPosition
        get() = when (this) {
            SOUTH -> EAST
            EAST -> NORTH
            NORTH -> WEST
            WEST -> SOUTH
        }
}
