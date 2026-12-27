package com.spades.game.core.network

import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.state.SpadesEngine
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TableStateProjectorTest {

    private val json = Json { encodeDefaults = true }

    @Test
    fun projectForSeat_leaksZeroHiddenOpponentOrPartnerCards() {
        val engine = SpadesEngine()
        engine.startNewGame()

        for (seat in PlayerPosition.entries) {
            val projected = TableStateProjector.projectForSeat(
                engineState = engine.state,
                mySeat = seat,
                roomCode = "ABC123",
                stateSeq = 1L,
                remainingTurnSeconds = 15
            )
            val myActualCards = engine.state.hands[seat]!!.map { WireCard.from(it) }
            assertEquals(13, projected.myHand.size)
            assertEquals(myActualCards, projected.myHand)
            assertEquals(PlayerPosition.entries.associateWith { 13 }, projected.seatCardCounts)

            val serializedJson = json.encodeToString(ServerWsMessage.TableStateSync(projected) as ServerWsMessage)

            // Verify zero cards from other seats appear anywhere in the serialized payload
            val otherCards = PlayerPosition.entries
                .filter { it != seat }
                .flatMap { other -> engine.state.hands[other]!! }

            for (hiddenCard in otherCards) {
                val pattern = "\"suit\":\"${hiddenCard.suit.name}\",\"rank\":\"${hiddenCard.rank.name}\""
                assertFalse(
                    "Serialized packet for $seat leaked hidden card $hiddenCard",
                    serializedJson.contains(pattern)
                )
            }

            // Client domain projection must keep hidden seats empty while preserving counts
            val clientState = TableStateProjector.toClientGameState(projected)
            assertEquals(13, clientState.hands[seat]?.size)
            for (other in PlayerPosition.entries.filter { it != seat }) {
                assertTrue(clientState.hands[other].isNullOrEmpty())
                assertEquals(13, clientState.cardCountFor(other))
            }
        }
    }
}
