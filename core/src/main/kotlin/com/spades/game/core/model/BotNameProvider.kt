package com.spades.game.core.model

import kotlin.random.Random

/**
 * Provides randomized names for AI bot players and consistent Name + Seat formatting.
 */
object BotNameProvider {

    val BOT_NAMES: List<String> = listOf(
        "Duke",
        "Ronnie",
        "Bernard",
        "LaToya",
        "Brenda",
        "Ruth",
        "Calvin",
        "Cameron",
        "Cedric",
        "Charles",
        "Claudia",
        "Curtis",
        "Cynthia",
        "Denise",
        "Lucy",
        "E.J.",
        "Felicia",
        "Frank",
        "Garrett",
        "Gloria",
        "Greg",
        "Howard",
        "Jocelyn",
        "Kenney",
        "Lawrence",
        "Leo",
        "Nancy",
        "Malcolm",
        "Marcus",
        "Carlos",
        "Miranda",
        "Monica",
        "Nadine",
        "Nathan",
        "Randall",
        "Raymond",
        "Rhonda",
        "Russell",
        "Simone",
        "Michael",
        "Teresa",
        "Terrence",
        "Mookie",
        "Valerie",
        "Vanessa",
        "Jeremy",
        "Derrell",
        "Warren",
        "Rosa",
        "Yvonne",
        "Tyrone"
    )

    /**
     * Picks 3 distinct random bot names from [BOT_NAMES] (never matching [humanName])
     * and assigns them to NORTH, WEST, and EAST seats while assigning [humanName] to SOUTH.
     */
    fun assignTableNames(
        humanName: String = "You",
        random: Random = Random.Default
    ): Map<PlayerPosition, String> {
        val cleanHuman = humanName.trim().ifBlank { "You" }
        val available = BOT_NAMES
            .filterNot { it.equals(cleanHuman, ignoreCase = true) }
            .shuffled(random)

        return mapOf(
            PlayerPosition.SOUTH to cleanHuman,
            PlayerPosition.NORTH to available[0],
            PlayerPosition.WEST to available[1],
            PlayerPosition.EAST to available[2]
        )
    }

    /**
     * Returns the relative seat label for bot positions, or empty for the human player.
     */
    fun seatLabel(position: PlayerPosition): String = when (position) {
        PlayerPosition.NORTH -> "Top"
        PlayerPosition.WEST -> "Left"
        PlayerPosition.EAST -> "Right"
        PlayerPosition.SOUTH -> ""
    }

    /**
     * Formats badge display strings as "Name (Seat)" for bots and raw Name for human SOUTH.
     */
    fun formatBadgeName(position: PlayerPosition, rawName: String): String {
        val seat = seatLabel(position)
        return if (seat.isEmpty()) rawName else "$rawName ($seat)"
    }
}
