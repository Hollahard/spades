package com.spades.game.network

import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.network.BoothAuthRequest
import com.spades.game.core.network.BoothAuthResponse
import com.spades.game.core.network.ClientWsMessage
import com.spades.game.core.network.RefreshTokenRequest
import com.spades.game.core.network.RoomLobbyState
import com.spades.game.core.network.SanitizedTableState
import com.spades.game.core.network.ServerWsMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

sealed interface OnlineSocketEvent {
    data object Connected : OnlineSocketEvent
    data class RoomUpdated(val room: RoomLobbyState, val yourSeat: PlayerPosition, val reconnectToken: String) : OnlineSocketEvent
    data class TableSynced(val table: SanitizedTableState) : OnlineSocketEvent
    data class ActionRejected(val code: String, val message: String) : OnlineSocketEvent
    data class Toast(val message: String) : OnlineSocketEvent
    data object LeftRoom : OnlineSocketEvent
    data class Disconnected(val reason: String) : OnlineSocketEvent
}

interface OnlineMatchClient {
    val events: SharedFlow<OnlineSocketEvent>
    suspend fun authenticateBooth(baseUrl: String, request: BoothAuthRequest): Result<BoothAuthResponse>
    suspend fun refreshSession(baseUrl: String, refreshToken: String): Result<BoothAuthResponse>
    fun connectSocket(baseUrl: String, accessToken: String)
    fun send(message: ClientWsMessage): Boolean
    fun disconnect()
}

class OkHttpOnlineMatchClient : OnlineMatchClient {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "type"
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private val _events = MutableSharedFlow<OnlineSocketEvent>(extraBufferCapacity = 64)
    override val events: SharedFlow<OnlineSocketEvent> = _events.asSharedFlow()

    @Volatile
    private var activeSocket: WebSocket? = null

    override suspend fun authenticateBooth(baseUrl: String, request: BoothAuthRequest): Result<BoothAuthResponse> {
        return postJson("$baseUrl/auth/booth", json.encodeToString(request))
    }

    override suspend fun refreshSession(baseUrl: String, refreshToken: String): Result<BoothAuthResponse> {
        return postJson("$baseUrl/auth/refresh", json.encodeToString(RefreshTokenRequest(refreshToken)))
    }

    override fun connectSocket(baseUrl: String, accessToken: String) {
        activeSocket?.close(1000, "Replacing connection")
        val wsUrl = baseUrl
            .trimEnd('/')
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://") + "/ws/table"

        val request = Request.Builder()
            .url(wsUrl)
            .header("Authorization", "Bearer $accessToken")
            .build()

        activeSocket = httpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                _events.tryEmit(OnlineSocketEvent.Connected)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val decoded = runCatching { json.decodeFromString<ServerWsMessage>(text) }.getOrNull() ?: return
                when (decoded) {
                    is ServerWsMessage.RoomUpdated ->
                        _events.tryEmit(OnlineSocketEvent.RoomUpdated(decoded.room, decoded.yourSeat, decoded.reconnectToken))
                    is ServerWsMessage.TableStateSync ->
                        _events.tryEmit(OnlineSocketEvent.TableSynced(decoded.table))
                    is ServerWsMessage.ActionRejected ->
                        _events.tryEmit(OnlineSocketEvent.ActionRejected(decoded.code, decoded.message))
                    is ServerWsMessage.ToastNotification ->
                        _events.tryEmit(OnlineSocketEvent.Toast(decoded.message))
                    is ServerWsMessage.LeftRoom ->
                        _events.tryEmit(OnlineSocketEvent.LeftRoom)
                    is ServerWsMessage.Pong -> Unit
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _events.tryEmit(OnlineSocketEvent.Disconnected(reason.ifBlank { "Closed ($code)" }))
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val msg = if (response?.code == 401) "Session expired (401)" else (t.message ?: "Connection failed")
                _events.tryEmit(OnlineSocketEvent.Disconnected(msg))
            }
        })
    }

    override fun send(message: ClientWsMessage): Boolean {
        val socket = activeSocket ?: return false
        return socket.send(json.encodeToString<ClientWsMessage>(message))
    }

    override fun disconnect() {
        activeSocket?.close(1000, "Client disconnect")
        activeSocket = null
    }

    private suspend fun postJson(url: String, bodyJson: String): Result<BoothAuthResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanedUrl = url.trim().replace("//auth", "/auth")
            val req = Request.Builder()
                .url(cleanedUrl)
                .post(bodyJson.toRequestBody("application/json".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string() ?: ""
                if (!resp.isSuccessful) {
                    error("Auth HTTP ${resp.code}: $raw")
                }
                json.decodeFromString<BoothAuthResponse>(raw)
            }
        }
    }
}
