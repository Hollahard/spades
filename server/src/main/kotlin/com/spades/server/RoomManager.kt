package com.spades.server

import com.spades.game.core.network.DisconnectPolicy
import com.spades.game.core.network.RoomHouseRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

class RoomManager(
    private val tokenService: TokenService,
    private val config: ServerConfig,
    private val scope: CoroutineScope,
    private val json: Json,
    private val idleRoomTimeoutMs: Long = 30 * 60 * 1000L
) {
    private val rooms = ConcurrentHashMap<String, GameRoom>()
    private val roomByUser = ConcurrentHashMap<String, String>()
    private val secureRandom = SecureRandom()

    init {
        scope.launch {
            while (isActive) {
                delay(60_000L)
                sweepStaleRooms()
            }
        }
    }

    fun createRoom(
        hostUserId: String,
        houseRules: RoomHouseRules,
        disconnectPolicy: DisconnectPolicy,
        passcode: String?,
        inviteBaseUrl: String
    ): GameRoom {
        val code = generateUniqueCode()
        val cleanPasscode = passcode?.trim()?.takeIf { it.isNotEmpty() }
        val salt = if (cleanPasscode != null) {
            ByteArray(16).also { secureRandom.nextBytes(it) }.joinToString("") { "%02x".format(it) }
        } else null
        val hash = if (cleanPasscode != null && salt != null) GameRoom.hashPasscode(cleanPasscode, salt) else null
        val inviteUrl = "${inviteBaseUrl.trimEnd('/')}/join?code=$code"

        val room = GameRoom(
            roomCode = code,
            inviteUrl = inviteUrl,
            hostUserId = hostUserId,
            initialHouseRules = houseRules,
            initialDisconnectPolicy = disconnectPolicy,
            passcodeHash = hash,
            passcodeSalt = salt,
            tokenService = tokenService,
            config = config,
            scope = scope,
            json = json
        )
        rooms[code] = room
        roomByUser[hostUserId] = code
        return room
    }

    fun getRoom(roomCode: String): GameRoom? = rooms[normalizeCode(roomCode)]

    fun bindUserToRoom(userId: String, roomCode: String) {
        roomByUser[userId] = normalizeCode(roomCode)
    }

    fun unbindUser(userId: String) {
        roomByUser.remove(userId)
    }

    suspend fun removeRoomIfEmpty(roomCode: String) {
        val key = normalizeCode(roomCode)
        val room = rooms[key] ?: return
        val canRemove = (room.playerCountConnected() == 0 && !room.hasStartedMatch()) ||
            room.allHumansLeftOrConverted()
        if (canRemove) {
            room.closeRoom()
            rooms.remove(key)
            roomByUser.entries.removeIf { it.value == key }
        }
    }

    /**
     * Expires idle rooms (>30m inactive) and started rooms left with zero connected
     * humans beyond the 5-minute background keepalive window.
     */
    suspend fun sweepStaleRooms(nowMs: Long = System.currentTimeMillis()): Int {
        var swept = 0
        val emptyMatchTimeoutMs = 5 * 60 * 1000L
        val iterator = rooms.entries.iterator()
        while (iterator.hasNext()) {
            val (code, room) = iterator.next()
            val idleMs = nowMs - room.lastActivityEpochMs
            val abandonedAfterKeepalive = idleMs >= emptyMatchTimeoutMs && room.playerCountConnected() == 0
            if (idleMs >= idleRoomTimeoutMs || abandonedAfterKeepalive) {
                room.closeRoom()
                iterator.remove()
                roomByUser.entries.removeIf { it.value == code }
                swept++
            }
        }
        return swept
    }

    fun activeRoomCount(): Int = rooms.size

    private fun generateUniqueCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        while (true) {
            val suffix = buildString(4) {
                repeat(4) { append(alphabet[secureRandom.nextInt(alphabet.length)]) }
            }
            val code = "SPD-$suffix"
            if (!rooms.containsKey(code)) return code
        }
    }

    companion object {
        fun normalizeCode(raw: String): String {
            val clean = raw.trim().uppercase().replace(" ", "")
            return if (clean.startsWith("SPD-") || clean.length != 4) clean else "SPD-$clean"
        }
    }
}
