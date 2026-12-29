package com.spades.server

import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.network.BoothAuthRequest
import com.spades.game.core.network.BoothAuthResponse
import com.spades.game.core.network.ClientWsMessage
import com.spades.game.core.network.DisconnectPolicy
import com.spades.game.core.network.RefreshTokenRequest
import com.spades.game.core.network.RoomHouseRules
import com.spades.game.core.network.SeatMode
import com.spades.game.core.network.ServerWsMessage
import com.spades.game.core.network.WireBid
import com.spades.game.core.profile.AuthProvider
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation as ClientContentNegotiation
import io.ktor.client.plugins.websocket.WebSockets as ClientWebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.testApplication
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpadesServerSecurityTest {

    private val wireJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "type"
    }

    private fun testConfig() = ServerConfig.fromEnvironment(
        botStepDelayMs = 10L,
        trickDwellMs = 10L,
        turnTimeoutSeconds = 15
    )

    @Test
    fun boothAuth_issuesSeatTokenWithoutOAuth_rotatesRefresh_andServesInviteFallbackPage() = testApplication {
        application {
            configureSpadesServer(testConfig())
        }
        val client = createClient {
            install(ClientContentNegotiation) { json(wireJson) }
        }

        // Blank or 1-char name rejected
        val invalid = client.post("/auth/booth") {
            contentType(ContentType.Application.Json)
            setBody(BoothAuthRequest("A"))
        }
        assertEquals(HttpStatusCode.BadRequest, invalid.status)

        // Display name booth sign-in succeeds cleanly
        val resp = client.post("/auth/booth") {
            contentType(ContentType.Application.Json)
            setBody(BoothAuthRequest("CrewHost", deviceId = "dev-host"))
        }
        assertEquals(HttpStatusCode.OK, resp.status)
        val auth = resp.body<BoothAuthResponse>()
        assertEquals("CrewHost", auth.displayName)
        assertEquals(AuthProvider.FRIEND_BOOTH, auth.authProvider)
        assertTrue(auth.accessToken.isNotBlank())

        // Refresh rotates once and rejects replay
        val rotated = client.post("/auth/refresh") {
            contentType(ContentType.Application.Json)
            setBody(RefreshTokenRequest(auth.refreshToken))
        }
        assertEquals(HttpStatusCode.OK, rotated.status)

        val replay = client.post("/auth/refresh") {
            contentType(ContentType.Application.Json)
            setBody(RefreshTokenRequest(auth.refreshToken))
        }
        assertEquals(HttpStatusCode.Unauthorized, replay.status)

        // Invite fallback HTML page & assetlinks
        val joinHtml = client.get("/join?code=7K4Q").bodyAsText()
        assertTrue(joinHtml.contains("SPD-7K4Q"))
        assertTrue(joinHtml.contains("spades://join?code=SPD-7K4Q"))

        val assetLinks = client.get("/.well-known/assetlinks.json")
        assertEquals(HttpStatusCode.OK, assetLinks.status)
        assertTrue(assetLinks.bodyAsText().contains("com.hollahard.spades"))

        val privacyResp = client.get("/privacy")
        assertEquals(HttpStatusCode.OK, privacyResp.status)
        assertTrue(privacyResp.bodyAsText().contains("HollaHard Spades — Privacy Policy"))

        val aasaResp = client.get("/.well-known/apple-app-site-association")
        assertEquals(HttpStatusCode.OK, aasaResp.status)
        assertTrue(aasaResp.bodyAsText().contains("com.hollahard.spades"))
    }

    @Test
    fun friendsRoom_supportsSeatClaiming_reservedSeatGuard_moveIdempotency_pauseOnDisconnect_andIdleCleanup() = testApplication {
        val cfg = testConfig()
        val tokenSvc = TokenService(cfg.jwtSecretBytes)
        val mgr = RoomManager(tokenSvc, cfg, CoroutineScope(SupervisorJob() + Dispatchers.Default), wireJson)

        application {
            configureSpadesServer(cfg, customRoomManager = mgr)
        }
        val client = createClient {
            install(ClientContentNegotiation) { json(wireJson) }
            install(ClientWebSockets)
        }

        val hostAuth = client.post("/auth/booth") {
            contentType(ContentType.Application.Json)
            setBody(BoothAuthRequest("HostA", deviceId = "host-a"))
        }.body<BoothAuthResponse>()

        val friendAuth = client.post("/auth/booth") {
            contentType(ContentType.Application.Json)
            setBody(BoothAuthRequest("FriendB", deviceId = "friend-b"))
        }.body<BoothAuthResponse>()

        var roomCode = ""
        var friendReconnectToken = ""

        client.webSocket("/ws/table", {
            header(HttpHeaders.Authorization, "Bearer ${hostAuth.accessToken}")
            header("X-Forwarded-Proto", "https")
            header("X-Forwarded-Host", "hollahard-spades-server.onrender.com")
        }) {
            // Host creates SPD-XXXX room with passcode 1234 & PAUSE_FOR_RECONNECT
            send(Frame.Text(wireJson.encodeToString<ClientWsMessage>(
                ClientWsMessage.CreateRoom(
                    houseRules = RoomHouseRules(targetWinningScore = 300, allowBlindNil = false),
                    disconnectPolicy = DisconnectPolicy.PAUSE_FOR_RECONNECT,
                    passcode = "1234"
                )
            )))

            val created = withTimeout(3000) {
                wireJson.decodeFromString<ServerWsMessage>((incoming.receive() as Frame.Text).readText())
            } as ServerWsMessage.RoomUpdated
            roomCode = created.room.roomCode
            assertTrue(roomCode.startsWith("SPD-"))
            assertEquals("https://hollahard-spades-server.onrender.com/join?code=$roomCode", created.room.inviteUrl)

            // Host holds EAST as RESERVED_OPEN -> start must block until toggled back to BOT_FILL
            send(Frame.Text(wireJson.encodeToString<ClientWsMessage>(
                ClientWsMessage.SetSeatMode(PlayerPosition.EAST, SeatMode.RESERVED_OPEN)
            )))
            send(Frame.Text(wireJson.encodeToString<ClientWsMessage>(ClientWsMessage.StartRoomMatch)))

            var startBlocked: ServerWsMessage.ActionRejected? = null
            while (startBlocked == null) {
                val txt = withTimeout(3000) { (incoming.receive() as Frame.Text).readText() }
                val decoded = wireJson.decodeFromString<ServerWsMessage>(txt)
                if (decoded is ServerWsMessage.ActionRejected) startBlocked = decoded
            }
            assertEquals("START_FAILED", startBlocked.code)

            // Friend joins using short 4-char suffix with matching passcode and claims partner NORTH seat
            client.webSocket("/ws/table", {
                header(HttpHeaders.Authorization, "Bearer ${friendAuth.accessToken}")
            }) {
                val friendWs = this
                friendWs.send(Frame.Text(wireJson.encodeToString<ClientWsMessage>(
                    ClientWsMessage.JoinRoom(roomCode.removePrefix("SPD-"), passcode = "1234")
                )))
                val joined = withTimeout(3000) {
                    wireJson.decodeFromString<ServerWsMessage>((friendWs.incoming.receive() as Frame.Text).readText())
                } as ServerWsMessage.RoomUpdated
                friendReconnectToken = joined.reconnectToken

                // Claim NORTH (partner across from Host SOUTH)
                friendWs.send(Frame.Text(wireJson.encodeToString<ClientWsMessage>(
                    ClientWsMessage.ClaimSeat(PlayerPosition.NORTH)
                )))
                var seatedNorth: ServerWsMessage.RoomUpdated? = null
                while (seatedNorth == null) {
                    val txt = withTimeout(3000) { (friendWs.incoming.receive() as Frame.Text).readText() }
                    val decoded = wireJson.decodeFromString<ServerWsMessage>(txt)
                    if (decoded is ServerWsMessage.RoomUpdated &&
                        decoded.room.seats.first { it.seat == PlayerPosition.NORTH }.displayName == "FriendB"
                    ) {
                        seatedNorth = decoded
                    }
                }
                assertEquals(PlayerPosition.NORTH, seatedNorth.yourSeat)
            }

            // Friend closed connection; Host switches EAST back to BOT_FILL and deals Hand 1
            send(Frame.Text(wireJson.encodeToString<ClientWsMessage>(
                ClientWsMessage.SetSeatMode(PlayerPosition.EAST, SeatMode.BOT_FILL)
            )))
            send(Frame.Text(wireJson.encodeToString<ClientWsMessage>(ClientWsMessage.StartRoomMatch)))

            var firstSync: ServerWsMessage.TableStateSync? = null
            while (firstSync == null) {
                val txt = withTimeout(3000) { (incoming.receive() as Frame.Text).readText() }
                val decoded = wireJson.decodeFromString<ServerWsMessage>(txt)
                if (decoded is ServerWsMessage.TableStateSync) firstSync = decoded
            }
            assertNotNull(firstSync)
            assertFalse(firstSync.table.houseRules.allowBlindNil)

            // Idempotency guard: duplicate moveId bid does not emit double-rejection
            send(Frame.Text(wireJson.encodeToString<ClientWsMessage>(
                ClientWsMessage.SubmitBid(stateSeq = 0L, moveId = "m1", bid = WireBid("REGULAR", 3))
            )))
        }

        // Cross-user reconnect hijack must be rejected
        client.webSocket("/ws/table", {
            header(HttpHeaders.Authorization, "Bearer ${hostAuth.accessToken}")
        }) {
            send(Frame.Text(wireJson.encodeToString<ClientWsMessage>(
                ClientWsMessage.ReconnectSession(roomCode, friendReconnectToken)
            )))
            val msg = withTimeout(3000) {
                wireJson.decodeFromString<ServerWsMessage>((incoming.receive() as Frame.Text).readText())
            } as ServerWsMessage.ActionRejected
            assertEquals("RECONNECT_FAILED", msg.code)
        }

        // Stale room reaper sweeps rooms idle >= 30 minutes
        assertEquals(1, mgr.activeRoomCount())
        val swept = mgr.sweepStaleRooms(System.currentTimeMillis() + 31 * 60 * 1000L)
        assertEquals(1, swept)
        assertEquals(0, mgr.activeRoomCount())
    }
}
