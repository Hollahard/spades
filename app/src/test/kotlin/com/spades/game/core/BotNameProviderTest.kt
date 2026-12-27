package com.spades.game.core

import com.spades.game.core.model.BotNameProvider
import com.spades.game.core.model.PlayerPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BotNameProviderTest {

    @Test
    fun botNamePool_hasExact51UniqueNames() {
        assertEquals(51, BotNameProvider.BOT_NAMES.size)
        assertEquals(51, BotNameProvider.BOT_NAMES.distinct().size)
    }

    @Test
    fun assignTableNames_assigns3DistinctBotNamesExcludingHumanName() {
        // Test exact collision with "Duke" (case-insensitive) across multiple seeds
        for (seed in 0 until 25) {
            val names = BotNameProvider.assignTableNames(
                humanName = "duke",
                random = Random(seed)
            )
            assertEquals("duke", names[PlayerPosition.SOUTH])

            val botNames = listOf(
                names[PlayerPosition.NORTH]!!,
                names[PlayerPosition.WEST]!!,
                names[PlayerPosition.EAST]!!
            )
            assertEquals(3, botNames.distinct().size)
            assertFalse(botNames.any { it.equals("duke", ignoreCase = true) })
            assertTrue(botNames.all { it in BotNameProvider.BOT_NAMES })
        }
    }

    @Test
    fun formatBadgeName_appendsRelativeSeatForBotsAndKeepsHumanNameClean() {
        assertEquals("Duke (Top)", BotNameProvider.formatBadgeName(PlayerPosition.NORTH, "Duke"))
        assertEquals("LaToya (Left)", BotNameProvider.formatBadgeName(PlayerPosition.WEST, "LaToya"))
        assertEquals("Marcus (Right)", BotNameProvider.formatBadgeName(PlayerPosition.EAST, "Marcus"))
        assertEquals("Alex", BotNameProvider.formatBadgeName(PlayerPosition.SOUTH, "Alex"))
    }
}
