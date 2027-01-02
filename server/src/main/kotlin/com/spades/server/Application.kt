package com.spades.server

import com.spades.game.core.network.BoothAuthRequest
import com.spades.game.core.network.BoothAuthResponse
import com.spades.game.core.network.ClientWsMessage
import com.spades.game.core.network.RefreshTokenRequest
import com.spades.game.core.network.ServerWsMessage
import com.spades.game.core.profile.AuthProvider
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.http.content.staticFiles
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.origin
import io.ktor.server.request.host
import io.ktor.server.request.port
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondRedirect
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import io.ktor.websocket.send
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

fun main() {
    val config = ServerConfig.fromEnvironment()
    embeddedServer(Netty, port = config.port) {
        configureSpadesServer(config)
    }.start(wait = true)
}

fun Application.configureSpadesServer(
    config: ServerConfig = ServerConfig.fromEnvironment(),
    customRoomManager: RoomManager? = null
) {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "type"
    }
    val tokenService = TokenService(hmacKey = config.jwtSecretBytes)
    val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val roomManager = customRoomManager ?: RoomManager(tokenService, config, serverScope, json)
    val rateLimiter = RateLimiter()

    install(ContentNegotiation) {
        json(json)
    }

    install(WebSockets) {
        pingPeriodMillis = 25_000L
        timeoutMillis = 300_000L // Hold backgrounded connections >= 5 minutes without dropping
    }

    routing {
        val webDistDir = listOf(File("web/dist"), File("../web/dist")).firstOrNull { it.isDirectory }
        if (webDistDir != null) {
            get("/") {
                call.respondRedirect("/play/")
            }
            staticFiles("/play", webDistDir) {
                default("index.html")
            }
        }

        get("/health") {
            call.respond(mapOf("status" to "ok", "rooms" to roomManager.activeRoomCount().toString()))
        }

        // App Links verification endpoint (configure ASSET_LINKS_SHA256 in deployment env)
        get("/.well-known/assetlinks.json") {
            val sha = System.getenv("ASSET_LINKS_SHA256") ?: ""
            val payload = """
                [{
                  "relation": ["delegate_permission/common.handle_all_urls"],
                  "target": {
                    "namespace": "android_app",
                    "package_name": "com.hollahard.spades",
                    "sha256_cert_fingerprints": ["$sha"]
                  }
                }]
            """.trimIndent()
            call.respondText(payload, ContentType.Application.Json)
        }

        // Apple Universal Links verification endpoint (configure APPLE_TEAM_ID in deployment env)
        get("/.well-known/apple-app-site-association") {
            val teamId = System.getenv("APPLE_TEAM_ID")?.trim().orEmpty()
            val appId = if (teamId.isNotEmpty()) "$teamId.com.hollahard.spades" else "TEAMID.com.hollahard.spades"
            val payload = """
                {
                  "applinks": {
                    "details": [
                      {
                        "appIDs": ["$appId"],
                        "components": [
                          { "/": "/join*", "comment": "Friends-Only Spades table invite links" }
                        ]
                      }
                    ]
                  }
                }
            """.trimIndent()
            call.respondText(payload, ContentType.Application.Json)
        }

        // Invite fallback landing page (launches app via deep link or guides friends to enter code)
        get("/join") {
            val rawCode = call.request.queryParameters["code"].orEmpty()
            val code = RoomManager.normalizeCode(rawCode).ifBlank { "SPD-0000" }
            val safeCode = code.replace(Regex("[^A-Z0-9-]"), "")
            val deepLink = "spades://join?code=$safeCode"
            val html = """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="utf-8" />
                  <meta name="viewport" content="width=device-width,initial-scale=1" />
                  <title>Join Spades Table $safeCode</title>
                  <style>
                    body { font-family: system-ui, sans-serif; background:#09261E; color:#fff; text-align:center; padding:32px; }
                    .card { max-width:420px; margin:0 auto; background:#0D3B2E; border:2px solid #FFD700; border-radius:16px; padding:24px; }
                    .code { font-size:28px; font-weight:900; color:#FFD700; letter-spacing:2px; margin:12px 0; }
                    .btn { display:inline-block; background:#FFD700; color:#000; font-weight:800; padding:12px 24px; border-radius:10px; text-decoration:none; margin-top:12px; }
                    .btn-web { display:inline-block; background:#1565C0; color:#fff; font-weight:800; padding:12px 24px; border-radius:10px; text-decoration:none; margin-top:10px; }
                    p { color:#d7e7e0; font-size:14px; line-height:1.5; }
                  </style>
                </head>
                <body>
                  <div class="card">
                    <h2>♠ HollaHard Spades Invite</h2>
                    <p>You've been invited to a private Friends-Only Spades booth <strong>(Beta)</strong>.</p>
                    <div class="code">$safeCode</div>
                    <a class="btn" href="$deepLink">Open HollaHard Spades App</a>
                    <br />
                    <a class="btn-web" href="/play/?code=$safeCode">Play in Browser (iPhone / Web)</a>
                    <p style="margin-top:18px;">On iPhone? Tap <strong>Play in Browser</strong>, then tap Safari's <strong>Share → Add to Home Screen</strong> to install the game for free.</p>
                  </div>
                </body>
                </html>
            """.trimIndent()
            call.respondText(html, ContentType.Text.Html)
        }

        // Public Privacy Policy for Google Play Store listing
        get("/privacy") {
            val html = """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="utf-8" />
                  <meta name="viewport" content="width=device-width,initial-scale=1" />
                  <title>HollaHard Spades — Privacy Policy</title>
                  <style>
                    body { font-family: system-ui, -apple-system, sans-serif; background:#09261E; color:#eef5f1; margin:0; padding:28px 16px; line-height:1.6; }
                    .card { max-width:680px; margin:0 auto; background:#0D3B2E; border:1px solid rgba(255,215,0,0.45); border-radius:16px; padding:28px; }
                    h1 { color:#FFD700; margin-top:0; font-size:24px; }
                    h2 { color:#FFD700; font-size:16px; margin-top:22px; }
                    p, li { color:#dce9e2; font-size:14px; }
                  </style>
                </head>
                <body>
                  <div class="card">
                    <h1>HollaHard Spades — Privacy Policy</h1>
                    <p><strong>Effective Date:</strong> December 27, 2026</p>
                    <p>HollaHard Spades is a card game built for local solo play and private, invite-only games with friends. We keep data collection minimal and transparent.</p>

                    <h2>1. Local Profiles &amp; Stats (On-Device Only)</h2>
                    <p>When you create a local profile with a username, your profile, match history, saved in-progress hands, and adaptive AI preferences are stored locally on your device. They are never uploaded to our servers. You can permanently delete any local profile and all associated data inside the app at any time.</p>

                    <h2>2. Friends-Only Online Play (Beta)</h2>
                    <p>When you choose to join or host an invite-only online room, the game server temporarily processes your chosen display name, room code, seat assignment, and active match state so players can play together. All network traffic is encrypted over HTTPS/WSS. Room state lives in memory for active sessions and expires automatically when idle. Session tokens stored on your device are encrypted with Android Keystore (AES-256-GCM).</p>

                    <h2>3. No Ads, Tracking, or Data Sales</h2>
                    <ul>
                      <li>No third-party advertising SDKs.</li>
                      <li>No third-party analytics or behavioral tracking.</li>
                      <li>No selling, renting, or sharing of user data.</li>
                      <li>No Google Play Games, Facebook, email, or phone number required.</li>
                    </ul>

                    <h2>4. Audio &amp; Text-to-Speech</h2>
                    <p>Sound effects play locally from bundled audio assets, and optional table-talk voice bites use Android's built-in on-device Text-to-Speech engine. No microphone access is requested or recorded.</p>

                    <h2>5. Children's Privacy &amp; Content</h2>
                    <p>HollaHard Spades does not knowingly collect personal information from children under 13.</p>

                    <h2>6. Changes &amp; Contact</h2>
                    <p>If this policy changes, the updated version will be published at this URL. For questions or privacy requests, please open an issue at <a style="color:#FFD700;" href="https://github.com/Hollahard/spades">github.com/Hollahard/spades</a>.</p>
                  </div>
                </body>
                </html>
            """.trimIndent()
            call.respondText(html, ContentType.Text.Html)
        }

        // Frictionless display-name seat token issuance (no Google/Facebook sign-in needed)
        post("/auth/booth") {
            val req = runCatching { call.receive<BoothAuthRequest>() }.getOrNull()
            val cleanName = req?.displayName?.trim()?.take(16)
            if (cleanName == null || cleanName.length < 2) {
                call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Display name must be 2–16 characters."))
                return@post
            }

            val seed = req.deviceId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            val userId = "friend_${seed.take(24)}"
            val bundle = tokenService.issueTokens(userId, cleanName, AuthProvider.FRIEND_BOOTH)
            call.respond(
                BoothAuthResponse(
                    userId = userId,
                    displayName = cleanName,
                    authProvider = AuthProvider.FRIEND_BOOTH,
                    accessToken = bundle.accessToken,
                    refreshToken = bundle.refreshToken,
                    expiresAtEpochMs = bundle.expiresAtEpochMs
                )
            )
        }

        post("/auth/refresh") {
            val req = runCatching { call.receive<RefreshTokenRequest>() }.getOrNull()
            val rotated = req?.let { tokenService.rotateRefreshToken(it.refreshToken) }
            if (rotated == null) {
                call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Invalid or expired refresh token"))
                return@post
            }

            val (record, bundle) = rotated
            call.respond(
                BoothAuthResponse(
                    userId = record.userId,
                    displayName = record.displayName,
                    authProvider = record.provider,
                    accessToken = bundle.accessToken,
                    refreshToken = bundle.refreshToken,
                    expiresAtEpochMs = bundle.expiresAtEpochMs
                )
            )
        }

        webSocket("/ws/table") {
            val authHeader = call.request.headers[HttpHeaders.Authorization]
            val bearer = authHeader?.removePrefix("Bearer ")?.trim()?.takeIf { it.isNotEmpty() }
                ?: call.request.queryParameters["token"]?.trim()?.takeIf { it.isNotEmpty() }
            val claims = bearer?.let { tokenService.verifyAccessToken(it) }
            if (claims == null) {
                close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Missing or invalid bearer token"))
                return@webSocket
            }

            val forwardedProto = call.request.headers["X-Forwarded-Proto"]?.substringBefore(",")?.trim()
            val scheme = forwardedProto?.takeIf { it == "https" || it == "http" } ?: call.request.origin.scheme
            val forwardedHost = call.request.headers["X-Forwarded-Host"]?.substringBefore(",")?.trim()
            val hostHeader = forwardedHost ?: call.request.headers[HttpHeaders.Host]
            val requestBaseUrl = if (!hostHeader.isNullOrBlank()) {
                "$scheme://$hostHeader"
            } else {
                val host = call.request.host()
                val port = call.request.port()
                val portSuffix = if ((scheme == "http" && port == 80) || (scheme == "https" && port == 443)) "" else ":$port"
                "$scheme://$host$portSuffix"
            }

            var currentRoom: GameRoom? = null
            try {
                for (frame in incoming) {
                    if (frame !is Frame.Text) continue
                    if (!rateLimiter.allow(claims.sub)) {
                        send(json.encodeToString<ServerWsMessage>(
                            ServerWsMessage.ActionRejected("RATE_LIMITED", "Too many requests; slow down.")
                        ))
                        continue
                    }

                    val msg = runCatching { json.decodeFromString<ClientWsMessage>(frame.readText()) }.getOrNull()
                    if (msg == null) {
                        send(json.encodeToString<ServerWsMessage>(
                            ServerWsMessage.ActionRejected("BAD_MESSAGE", "Malformed command.")
                        ))
                        continue
                    }

                    when (msg) {
                        is ClientWsMessage.CreateRoom -> {
                            val room = roomManager.createRoom(
                                hostUserId = claims.sub,
                                houseRules = msg.houseRules,
                                disconnectPolicy = msg.disconnectPolicy,
                                passcode = msg.passcode,
                                inviteBaseUrl = requestBaseUrl
                            )
                            val (ok, err) = room.joinSeat(claims.sub, claims.name, msg.passcode, this)
                            if (ok) {
                                currentRoom = room
                            } else {
                                send(json.encodeToString<ServerWsMessage>(
                                    ServerWsMessage.ActionRejected("CREATE_FAILED", err ?: "Unable to join created room.")
                                ))
                            }
                        }

                        is ClientWsMessage.JoinRoom -> {
                            val normalizedCode = RoomManager.normalizeCode(msg.roomCode)
                            val room = roomManager.getRoom(normalizedCode)
                            if (room == null) {
                                send(json.encodeToString<ServerWsMessage>(
                                    ServerWsMessage.ActionRejected("ROOM_NOT_FOUND", "Room $normalizedCode not found.")
                                ))
                            } else {
                                val (ok, err) = room.joinSeat(claims.sub, claims.name, msg.passcode, this)
                                if (ok) {
                                    roomManager.bindUserToRoom(claims.sub, room.roomCode)
                                    currentRoom = room
                                } else {
                                    send(json.encodeToString<ServerWsMessage>(
                                        ServerWsMessage.ActionRejected("JOIN_FAILED", err ?: "Unable to join room.")
                                    ))
                                }
                            }
                        }

                        is ClientWsMessage.ClaimSeat -> {
                            val room = currentRoom
                            if (room == null) {
                                send(json.encodeToString<ServerWsMessage>(
                                    ServerWsMessage.ActionRejected("NOT_IN_ROOM", "Join a room first.")
                                ))
                            } else {
                                val (ok, err) = room.claimSeat(claims.sub, msg.seat, this)
                                if (!ok) {
                                    send(json.encodeToString<ServerWsMessage>(
                                        ServerWsMessage.ActionRejected("SEAT_ERROR", err ?: "Seat unavailable.")
                                    ))
                                }
                            }
                        }

                        is ClientWsMessage.SetSeatMode -> {
                            val room = currentRoom
                            if (room != null) {
                                val (ok, err) = room.setSeatMode(claims.sub, msg.seat, msg.mode)
                                if (!ok) {
                                    send(json.encodeToString<ServerWsMessage>(
                                        ServerWsMessage.ActionRejected("SEAT_MODE_ERROR", err ?: "Cannot update seat mode.")
                                    ))
                                }
                            }
                        }

                        is ClientWsMessage.SetDisconnectPolicy -> {
                            val room = currentRoom
                            if (room != null) {
                                val (ok, err) = room.setDisconnectPolicy(claims.sub, msg.policy)
                                if (!ok) {
                                    send(json.encodeToString<ServerWsMessage>(
                                        ServerWsMessage.ActionRejected("POLICY_ERROR", err ?: "Cannot update policy.")
                                    ))
                                }
                            }
                        }

                        is ClientWsMessage.ForceBotTakeover -> {
                            val room = currentRoom
                            if (room != null) {
                                val (ok, err) = room.forceBotTakeover(claims.sub, msg.seat)
                                if (!ok) {
                                    send(json.encodeToString<ServerWsMessage>(
                                        ServerWsMessage.ActionRejected("TAKEOVER_ERROR", err ?: "Cannot trigger bot takeover.")
                                    ))
                                }
                            }
                        }

                        is ClientWsMessage.ReconnectSession -> {
                            val normalizedCode = RoomManager.normalizeCode(msg.roomCode)
                            val room = roomManager.getRoom(normalizedCode)
                            if (room == null) {
                                send(json.encodeToString<ServerWsMessage>(
                                    ServerWsMessage.ActionRejected("ROOM_NOT_FOUND", "Room not found.")
                                ))
                            } else {
                                val (ok, err) = room.reconnectSeat(claims.sub, msg.reconnectToken, this)
                                if (ok) {
                                    roomManager.bindUserToRoom(claims.sub, room.roomCode)
                                    currentRoom = room
                                } else {
                                    send(json.encodeToString<ServerWsMessage>(
                                        ServerWsMessage.ActionRejected("RECONNECT_FAILED", err ?: "Reconnect rejected.")
                                    ))
                                }
                            }
                        }

                        is ClientWsMessage.StartRoomMatch -> {
                            val room = currentRoom
                            if (room == null) {
                                send(json.encodeToString<ServerWsMessage>(
                                    ServerWsMessage.ActionRejected("NOT_IN_ROOM", "Join a room first.")
                                ))
                            } else {
                                val (ok, err) = room.startMatch(claims.sub)
                                if (!ok) {
                                    send(json.encodeToString<ServerWsMessage>(
                                        ServerWsMessage.ActionRejected("START_FAILED", err ?: "Cannot start match.")
                                    ))
                                }
                            }
                        }

                        is ClientWsMessage.SubmitBid -> {
                            currentRoom?.submitBid(claims.sub, msg.stateSeq, msg.moveId, msg.bid.toBid(), this)
                        }

                        is ClientWsMessage.PlayCard -> {
                            currentRoom?.playCard(claims.sub, msg.stateSeq, msg.moveId, msg.card.toCard(), this)
                        }

                        is ClientWsMessage.NextRound -> {
                            currentRoom?.startNextRound(claims.sub)
                        }

                        is ClientWsMessage.Rematch -> {
                            currentRoom?.rematch(claims.sub)
                        }

                        is ClientWsMessage.LeaveRoom -> {
                            val room = currentRoom
                            if (room != null) {
                                room.leaveSeat(claims.sub)
                                roomManager.unbindUser(claims.sub)
                                roomManager.removeRoomIfEmpty(room.roomCode)
                                currentRoom = null
                            }
                        }

                        is ClientWsMessage.Ping -> {
                            send(json.encodeToString<ServerWsMessage>(ServerWsMessage.Pong(msg.timestampMs)))
                        }
                    }
                }
            } finally {
                currentRoom?.markDisconnected(claims.sub)
            }
        }
    }
}
