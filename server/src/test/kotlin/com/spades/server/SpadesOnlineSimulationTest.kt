package com.spades.server

import com.spades.game.core.model.Bid
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.network.BoothAuthRequest
import com.spades.game.core.network.BoothAuthResponse
import com.spades.game.core.network.ClientWsMessage
import com.spades.game.core.network.DisconnectPolicy
import com.spades.game.core.network.RoomHouseRules
import com.spades.game.core.network.SanitizedTableState
import com.spades.game.core.network.ServerWsMessage
import com.spades.game.core.network.WireBid
import com.spades.game.core.rules.BiddingRulesValidator
import com.spades.game.core.rules.LegalPlayValidator
import com.spades.game.core.state.GamePhase
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation as ClientContentNegotiation
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets as ClientWebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.plugin
import io.ktor.server.testing.testApplication
import io.ktor.server.websocket.WebSockets
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class SpadesOnlineSimulationTest {

    private val wireJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "type"
    }

    private fun testConfig() = ServerConfig.fromEnvironment(
        botStepDelayMs = 15L,
        trickDwellMs = 15L,
        turnTimeoutSeconds = 15
    )

    private class SimPlayer(
        val name: String,
        var auth: BoothAuthResponse,
        var session: DefaultClientWebSocketSession,
        val inbox: Channel<ServerWsMessage> = Channel(Channel.UNLIMITED)
    ) {
        var seat: PlayerPosition = PlayerPosition.SOUTH
        var roomCode: String = ""
        var inviteUrl: String = ""
        var reconnectToken: String = ""
        var latestTable: SanitizedTableState? = null
        var leftRoomReceived: Boolean = false
        private var pumpJob = session.launch {
            for (frame in session.incoming) {
                if (frame is Frame.Text) {
                    val decoded = wireJson.decodeFromString<ServerWsMessage>(frame.readText())
                    inbox.trySend(decoded)
                }
            }
        }

        suspend fun sendCmd(msg: ClientWsMessage) {
            session.send(Frame.Text(wireJson.encodeToString<ClientWsMessage>(msg)))
        }

        suspend fun drainUntil(timeoutMs: Long = 4000L, predicate: () -> Boolean) {
            withTimeout(timeoutMs) {
                while (!predicate()) {
                    when (val msg = inbox.receive()) {
                        is ServerWsMessage.RoomUpdated -> {
                            seat = msg.yourSeat
                            roomCode = msg.room.roomCode
                            inviteUrl = msg.room.inviteUrl
                            reconnectToken = msg.reconnectToken
                        }
                        is ServerWsMessage.TableStateSync -> {
                            latestTable = msg.table
                        }
                        is ServerWsMessage.LeftRoom -> {
                            leftRoomReceived = true
                        }
                        is ServerWsMessage.ActionRejected -> {
                            error("$name rejected: ${msg.code} - ${msg.message}")
                        }
                        else -> Unit
                    }
                }
            }
        }

        fun drainBuffered() {
            while (true) {
                val msg = inbox.tryReceive().getOrNull() ?: break
                when (msg) {
                    is ServerWsMessage.RoomUpdated -> {
                        seat = msg.yourSeat
                        roomCode = msg.room.roomCode
                        inviteUrl = msg.room.inviteUrl
                        reconnectToken = msg.reconnectToken
                    }
                    is ServerWsMessage.TableStateSync -> latestTable = msg.table
                    is ServerWsMessage.LeftRoom -> leftRoomReceived = true
                    else -> Unit
                }
            }
        }

        fun rebindSocket(newAuth: BoothAuthResponse, newSession: DefaultClientWebSocketSession) {
            pumpJob.cancel()
            auth = newAuth
            session = newSession
            leftRoomReceived = false
            pumpJob = session.launch {
                for (frame in session.incoming) {
                    if (frame is Frame.Text) {
                        val decoded = wireJson.decodeFromString<ServerWsMessage>(frame.readText())
                        inbox.trySend(decoded)
                    }
                }
            }
        }

        companion object {
            private val wireJson = Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
                classDiscriminator = "type"
            }
        }
    }

    @Test
    fun syntheticFourPlayerOnlineMatch_supports60sReconnect_cleanExitWithBotContinuation_andMidSessionReentryViaInvite() = testApplication {
        lateinit var roomManagerRef: RoomManager
        var configuredTimeoutMs = 0L

        application {
            val cfg = testConfig()
            val tokenSvc = TokenService(cfg.jwtSecretBytes)
            val appScope = this
            roomManagerRef = RoomManager(tokenSvc, cfg, appScope, wireJson)
            configureSpadesServer(cfg, customRoomManager = roomManagerRef)
            configuredTimeoutMs = plugin(WebSockets).timeoutMillis
        }

        val client = createClient {
            install(ClientContentNegotiation) { json(wireJson) }
            install(ClientWebSockets)
        }

        suspend fun openBoothPlayer(name: String, deviceId: String): SimPlayer {
            val auth = client.post("/auth/booth") {
                contentType(ContentType.Application.Json)
                setBody(BoothAuthRequest(name, deviceId = deviceId))
            }.body<BoothAuthResponse>()
            val ws = client.webSocketSession("/ws/table") {
                header(HttpHeaders.Authorization, "Bearer ${auth.accessToken}")
                header("X-Forwarded-Proto", "https")
                header("X-Forwarded-Host", "hollahard-spades-server.onrender.com")
            }
            return SimPlayer(name, auth, ws)
        }

        // 1. Connect all 4 human players (also triggers lazy testApplication init)
        val hostSouth = openBoothPlayer("HostSouth", "dev-south-1")
        // Verify 5-minute WebSocket timeout configured so backgrounding does not drop clients < 5m
        assertEquals(300_000L, configuredTimeoutMs)
        val partnerNorth = openBoothPlayer("PartnerNorth", "dev-north-1")
        val oppWest = openBoothPlayer("OppWest", "dev-west-1")
        val oppEast = openBoothPlayer("OppEast", "dev-east-1")
        val allPlayers = listOf(hostSouth, partnerNorth, oppWest, oppEast)

        hostSouth.sendCmd(
            ClientWsMessage.CreateRoom(
                houseRules = RoomHouseRules(targetWinningScore = 500, allowBlindNil = false),
                disconnectPolicy = DisconnectPolicy.AUTO_BOT_60S,
                passcode = "9988"
            )
        )
        hostSouth.drainUntil { hostSouth.roomCode.isNotBlank() && hostSouth.reconnectToken.isNotBlank() }
        assertEquals(1, roomManagerRef.activeRoomCount())
        val actualRoomCode = hostSouth.roomCode
        assertTrue(actualRoomCode.startsWith("SPD-"))
        assertEquals("https://hollahard-spades-server.onrender.com/join?code=$actualRoomCode", hostSouth.inviteUrl)

        // Other 3 friends join using room code & passcode and take their seats
        partnerNorth.sendCmd(ClientWsMessage.JoinRoom(actualRoomCode, "9988"))
        partnerNorth.drainUntil { partnerNorth.reconnectToken.isNotBlank() }
        if (partnerNorth.seat != PlayerPosition.NORTH) {
            partnerNorth.sendCmd(ClientWsMessage.ClaimSeat(PlayerPosition.NORTH))
            partnerNorth.drainUntil { partnerNorth.seat == PlayerPosition.NORTH }
        }

        oppWest.sendCmd(ClientWsMessage.JoinRoom(actualRoomCode, "9988"))
        oppWest.drainUntil { oppWest.reconnectToken.isNotBlank() }
        if (oppWest.seat != PlayerPosition.WEST) {
            oppWest.sendCmd(ClientWsMessage.ClaimSeat(PlayerPosition.WEST))
            oppWest.drainUntil { oppWest.seat == PlayerPosition.WEST }
        }

        oppEast.sendCmd(ClientWsMessage.JoinRoom(actualRoomCode, "9988"))
        oppEast.drainUntil { oppEast.reconnectToken.isNotBlank() }
        if (oppEast.seat != PlayerPosition.EAST) {
            oppEast.sendCmd(ClientWsMessage.ClaimSeat(PlayerPosition.EAST))
            oppEast.drainUntil { oppEast.seat == PlayerPosition.EAST }
        }

        // Start Round 1
        hostSouth.sendCmd(ClientWsMessage.StartRoomMatch)
        allPlayers.forEach { player ->
            player.drainUntil { player.latestTable?.phase == GamePhase.BIDDING && player.latestTable?.myHand?.size == 13 }
        }

        // Verify zero-knowledge hand distribution: all 4 hands are disjoint and total 52 unique cards
        val combinedCards = allPlayers.flatMap { it.latestTable!!.myHand.map { w -> w.toCard() } }
        assertEquals(52, combinedCards.toSet().size)

        // 2. Test 60s Drop & Reconnect Before Bot Takeover
        // Drop PartnerNorth mid-bidding
        partnerNorth.session.close()
        hostSouth.drainUntil {
            hostSouth.latestTable?.pausedForSeat == PlayerPosition.NORTH &&
                (hostSouth.latestTable?.botTakeoverCountdownSeconds ?: 0) in 55..60
        }

        // Wait briefly (well under 60s), verify room remains paused for NORTH (bot has NOT taken over)
        delay(1_100L)
        hostSouth.drainBuffered()
        assertEquals(PlayerPosition.NORTH, hostSouth.latestTable?.pausedForSeat)
        assertTrue((hostSouth.latestTable?.botTakeoverCountdownSeconds ?: 0) >= 57)

        // PartnerNorth opens fresh socket and reconnects within 60s using reconnectToken
        val northWs2 = client.webSocketSession("/ws/table") {
            header(HttpHeaders.Authorization, "Bearer ${partnerNorth.auth.accessToken}")
        }
        partnerNorth.rebindSocket(partnerNorth.auth, northWs2)
        partnerNorth.sendCmd(ClientWsMessage.ReconnectSession(actualRoomCode, partnerNorth.reconnectToken))
        allPlayers.forEach { p ->
            p.drainUntil { p.latestTable?.pausedForSeat == null && p.latestTable?.phase == GamePhase.BIDDING }
        }

        // Helper to play a turn for any active human seat currently connected
        suspend fun stepHumanTurn(activePlayers: List<SimPlayer>) {
            val ref = activePlayers.maxBy { it.latestTable?.stateSeq ?: -1L }.latestTable ?: return
            val actor = activePlayers.firstOrNull { it.seat == ref.currentTurn } ?: return
            val table = actor.latestTable ?: return
            if (table.pausedForSeat != null) return

            if (table.phase == GamePhase.BIDDING) {
                val legalBids = BiddingRulesValidator.getLegalBids(
                    hand = table.myHand.map { it.toCard() },
                    player = actor.seat,
                    existingBids = table.bids.mapValues { it.value.toBid() },
                    gameMode = table.gameMode,
                    teamScores = table.teamScores,
                    roundNumber = table.roundNumber,
                    allowNil = table.houseRules.allowNil,
                    allowBlindNil = table.houseRules.allowBlindNil
                )
                val chosen = legalBids.firstOrNull { it is Bid.Regular && it.tricks >= 2 } ?: legalBids.first()
                actor.sendCmd(ClientWsMessage.SubmitBid(table.stateSeq, UUID.randomUUID().toString(), WireBid.from(chosen)))
            } else if (table.phase == GamePhase.PLAYING && table.currentTrick.plays.size < 4) {
                val legal = LegalPlayValidator.getLegalCards(
                    hand = table.myHand.map { it.toCard() },
                    currentTrick = table.currentTrick.toTrick(),
                    spadesBroken = table.spadesBroken
                )
                actor.sendCmd(
                    ClientWsMessage.PlayCard(
                        table.stateSeq,
                        UUID.randomUUID().toString(),
                        com.spades.game.core.network.WireCard.from(legal.first())
                    )
                )
            }
        }

        // Finish Bidding across all 4 connected humans
        withTimeout(10_000L) {
            while (allPlayers.first().latestTable!!.phase == GamePhase.BIDDING) {
                allPlayers.forEach { it.drainBuffered() }
                val seqBefore = allPlayers.maxOf { it.latestTable!!.stateSeq }
                stepHumanTurn(allPlayers)
                allPlayers.forEach { p -> p.drainUntil { p.latestTable!!.stateSeq > seqBefore || p.latestTable!!.phase != GamePhase.BIDDING } }
            }
        }
        assertEquals(GamePhase.PLAYING, hostSouth.latestTable!!.phase)

        // Play first 2 tricks with all 4 humans
        withTimeout(15_000L) {
            while ((hostSouth.latestTable?.completedTrickCount ?: 0) < 2) {
                allPlayers.forEach { it.drainBuffered() }
                val ref = allPlayers.maxBy { it.latestTable!!.stateSeq }.latestTable!!
                val seqBefore = ref.stateSeq
                if (ref.currentTrick.plays.size == 4) {
                    allPlayers.forEach { p -> p.drainUntil { p.latestTable!!.stateSeq > seqBefore } }
                } else {
                    stepHumanTurn(allPlayers)
                    allPlayers.forEach { p -> p.drainUntil { p.latestTable!!.stateSeq > seqBefore } }
                }
            }
        }

        // 3. Test Clean Voluntary Exit by HostSouth -> Bot Takes Over + "(bot)" label + Host Transfers + Game Continues Uninterrupted
        hostSouth.sendCmd(ClientWsMessage.LeaveRoom)
        hostSouth.drainUntil { hostSouth.leftRoomReceived }
        val activeThree = listOf(partnerNorth, oppWest, oppEast)
        partnerNorth.drainUntil {
            partnerNorth.latestTable?.playerNames?.get(PlayerPosition.SOUTH) == "HostSouth (bot)"
        }
        assertEquals("HostSouth (bot)", partnerNorth.latestTable?.playerNames?.get(PlayerPosition.SOUTH))

        // Assert game is NOT paused and SOUTH's turns are now played automatically by bot through Trick 6!
        withTimeout(20_000L) {
            while ((partnerNorth.latestTable?.completedTrickCount ?: 0) < 6) {
                activeThree.forEach { it.drainBuffered() }
                val ref = activeThree.maxBy { it.latestTable!!.stateSeq }.latestTable!!
                assertNull("Voluntary leave must not pause match", ref.pausedForSeat)
                val seqBefore = ref.stateSeq
                if (ref.currentTurn == PlayerPosition.SOUTH || ref.currentTrick.plays.size == 4) {
                    activeThree.forEach { p -> p.drainUntil { p.latestTable!!.stateSeq > seqBefore } }
                } else {
                    stepHumanTurn(activeThree)
                    activeThree.forEach { p -> p.drainUntil { p.latestTable!!.stateSeq > seqBefore } }
                }
            }
        }

        // 4. Test Mid-Session Re-Entry via Host's Resent Invite Link (fresh device/session ID + same display name)
        val freshSouthAuth = client.post("/auth/booth") {
            contentType(ContentType.Application.Json)
            setBody(BoothAuthRequest("HostSouth", deviceId = "dev-south-rejoin-fresh"))
        }.body<BoothAuthResponse>()
        val freshSouthWs = client.webSocketSession("/ws/table") {
            header(HttpHeaders.Authorization, "Bearer ${freshSouthAuth.accessToken}")
        }
        hostSouth.rebindSocket(freshSouthAuth, freshSouthWs)
        hostSouth.sendCmd(ClientWsMessage.JoinRoom(actualRoomCode, "9988"))

        hostSouth.drainUntil {
            hostSouth.seat == PlayerPosition.SOUTH &&
                hostSouth.latestTable?.phase == GamePhase.PLAYING &&
                (hostSouth.latestTable?.completedTrickCount ?: 0) >= 6
        }
        assertNotNull(hostSouth.latestTable)
        assertFalse(hostSouth.latestTable!!.myHand.isEmpty())
        assertEquals("HostSouth", hostSouth.latestTable?.playerNames?.get(PlayerPosition.SOUTH))

        // Complete the rest of Round 1 with all 4 humans back at the table!
        withTimeout(25_000L) {
            while (hostSouth.latestTable!!.phase == GamePhase.PLAYING) {
                allPlayers.forEach { it.drainBuffered() }
                val ref = allPlayers.maxBy { it.latestTable!!.stateSeq }.latestTable!!
                val seqBefore = ref.stateSeq
                if (ref.currentTrick.plays.size == 4) {
                    allPlayers.forEach { p -> p.drainUntil { p.latestTable!!.stateSeq > seqBefore || p.latestTable!!.phase != GamePhase.PLAYING } }
                } else {
                    stepHumanTurn(allPlayers)
                    allPlayers.forEach { p -> p.drainUntil { p.latestTable!!.stateSeq > seqBefore || p.latestTable!!.phase != GamePhase.PLAYING } }
                }
            }
        }

        assertEquals(GamePhase.ROUND_ENDED, hostSouth.latestTable!!.phase)
        assertNotNull(hostSouth.latestTable!!.roundSummary)

        // New host (one of the remaining 3 who received host transfer when HostSouth exited) advances to Round 2
        val currentHost = allPlayers.first { it.auth.userId == roomManagerRef.getRoom(actualRoomCode)!!.hostUserId }
        currentHost.sendCmd(ClientWsMessage.NextRound)
        allPlayers.forEach { p ->
            p.drainUntil { p.latestTable?.roundNumber == 2 && p.latestTable?.phase == GamePhase.BIDDING }
        }
        assertEquals(2, hostSouth.latestTable!!.roundNumber)

        allPlayers.forEach { it.session.close() }
    }
}
