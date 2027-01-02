package com.spades.server

import com.spades.game.core.ai.AiDifficulty
import com.spades.game.core.ai.AiPlayContext
import com.spades.game.core.ai.SmartHeuristicAi
import com.spades.game.core.model.Bid
import com.spades.game.core.model.BotNameProvider
import com.spades.game.core.model.Card
import com.spades.game.core.model.Deck
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.network.DisconnectPolicy
import com.spades.game.core.network.RoomHouseRules
import com.spades.game.core.network.RoomLobbyState
import com.spades.game.core.network.RoomSeatInfo
import com.spades.game.core.network.SeatMode
import com.spades.game.core.network.ServerWsMessage
import com.spades.game.core.network.TableStateProjector
import com.spades.game.core.rules.BiddingRulesValidator
import com.spades.game.core.rules.LegalPlayValidator
import com.spades.game.core.state.GamePhase
import com.spades.game.core.state.MatchPlayMode
import com.spades.game.core.state.SpadesEngine
import io.ktor.websocket.WebSocketSession
import io.ktor.websocket.send
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.random.Random

class GameRoom(
    val roomCode: String,
    val inviteUrl: String,
    var hostUserId: String,
    initialHouseRules: RoomHouseRules,
    initialDisconnectPolicy: DisconnectPolicy,
    private val passcodeHash: String?,
    private val passcodeSalt: String?,
    private val tokenService: TokenService,
    private val config: ServerConfig,
    private val scope: CoroutineScope,
    private val json: Json
) {
    data class SeatMember(
        val seat: PlayerPosition,
        val userId: String,
        val displayName: String,
        var socket: WebSocketSession?,
        var isConnected: Boolean,
        var convertedToBot: Boolean = false
    )

    private val mutex = Mutex()
    private val secureRandom = SecureRandom()
    private val ai = SmartHeuristicAi(random = kotlin.random.Random(secureRandom.nextLong()))
    private val engine = SpadesEngine(
        ai = ai,
        deck = Deck(random = kotlin.random.Random(secureRandom.nextLong()))
    )

    private var houseRules: RoomHouseRules = initialHouseRules
    private var disconnectPolicy: DisconnectPolicy = initialDisconnectPolicy
    private var matchStarted: Boolean = false
    private var stateSeq: Long = 0L
    private var remainingTurnSeconds: Int? = null
    private var pausedForSeat: PlayerPosition? = null
    private var pausedReason: String? = null
    private var botTakeoverCountdownSeconds: Int? = null

    private val humanSeats = mutableMapOf<PlayerPosition, SeatMember>()
    private val unoccupiedModes = PlayerPosition.entries.associateWith { SeatMode.BOT_FILL }.toMutableMap()
    private val processedMoveIds = LinkedHashSet<String>()
    private var hostSeat: PlayerPosition = PlayerPosition.SOUTH

    private var loopJob: Job? = null
    private var turnTimerJob: Job? = null
    private var disconnectGraceJob: Job? = null

    @Volatile
    var lastActivityEpochMs: Long = System.currentTimeMillis()
        private set

    val hasPasscode: Boolean get() = passcodeHash != null

    private fun touchActivity() {
        lastActivityEpochMs = System.currentTimeMillis()
    }

    suspend fun joinSeat(
        userId: String,
        displayName: String,
        passcode: String?,
        socket: WebSocketSession
    ): Pair<Boolean, String?> = mutex.withLock {
        touchActivity()
        val existing = humanSeats.values.firstOrNull { it.userId == userId }
        if (existing != null) {
            if (passcodeHash != null && existing.convertedToBot &&
                !verifyPasscode(passcode ?: "", passcodeSalt ?: "", passcodeHash)
            ) {
                return false to "Incorrect room passcode."
            }
            existing.socket = socket
            existing.isConnected = true
            existing.convertedToBot = false
            syncSeatNameLocked(existing)
            clearDisconnectPauseIfResolvedLocked(existing.seat)
            val reconnect = tokenService.issueReconnectToken(roomCode, userId, existing.seat)
            sendTo(socket, ServerWsMessage.RoomUpdated(buildLobbyLocked(), existing.seat, reconnect))
            if (matchStarted) {
                stateSeq++
                broadcastTableLocked()
                scheduleProgressLocked()
            }
            broadcastRoomLocked()
            return true to null
        }

        if (passcodeHash != null && !verifyPasscode(passcode ?: "", passcodeSalt ?: "", passcodeHash)) {
            return false to "Incorrect room passcode."
        }

        if (matchStarted) {
            // Invite-only mid-session re-entry: if this invited player left cleanly or timed out past 60s
            // and now returns via a resent link (same display name), let them reclaim their bot seat.
            val cleanName = displayName.trim()
            val reclaimable = humanSeats.values.firstOrNull {
                it.convertedToBot && it.displayName.equals(cleanName, ignoreCase = true)
            } ?: return false to "Match already started in room $roomCode."

            val reclaimed = reclaimable.copy(
                userId = userId,
                displayName = cleanName,
                socket = socket,
                isConnected = true,
                convertedToBot = false
            )
            humanSeats[reclaimable.seat] = reclaimed
            syncSeatNameLocked(reclaimed)
            if (reclaimable.seat == hostSeat) {
                hostUserId = userId
            }
            clearDisconnectPauseIfResolvedLocked(reclaimed.seat)
            val reconnect = tokenService.issueReconnectToken(roomCode, userId, reclaimed.seat)
            sendTo(socket, ServerWsMessage.RoomUpdated(buildLobbyLocked(), reclaimed.seat, reconnect))
            stateSeq++
            broadcastTableLocked()
            scheduleProgressLocked()
            broadcastRoomLocked()
            return true to null
        }

        // Prefer RESERVED_OPEN seats first if host held a spot, else any unoccupied seat (preferring partner seat first if host only)
        val openSeat = PlayerPosition.entries.firstOrNull { it !in humanSeats && unoccupiedModes[it] == SeatMode.RESERVED_OPEN }
            ?: PlayerPosition.entries.firstOrNull { it !in humanSeats }
            ?: return false to "Room $roomCode is full."

        val member = SeatMember(
            seat = openSeat,
            userId = userId,
            displayName = displayName,
            socket = socket,
            isConnected = true
        )
        humanSeats[openSeat] = member
        unoccupiedModes[openSeat] = SeatMode.BOT_FILL
        if (userId == hostUserId) {
            hostSeat = openSeat
        }

        val reconnect = tokenService.issueReconnectToken(roomCode, userId, openSeat)
        sendTo(socket, ServerWsMessage.RoomUpdated(buildLobbyLocked(), openSeat, reconnect))
        broadcastRoomLocked()
        return true to null
    }

    suspend fun claimSeat(userId: String, targetSeat: PlayerPosition, socket: WebSocketSession): Pair<Boolean, String?> = mutex.withLock {
        touchActivity()
        if (matchStarted) {
            return false to "Seats are locked once cards are dealt."
        }
        val member = humanSeats.values.firstOrNull { it.userId == userId }
            ?: return false to "You are not seated in this room."
        if (member.seat == targetSeat) return true to null
        if (targetSeat in humanSeats) {
            return false to "${targetSeat.name} is already occupied."
        }

        humanSeats.remove(member.seat)
        val moved = member.copy(seat = targetSeat, socket = socket, isConnected = true)
        humanSeats[targetSeat] = moved
        unoccupiedModes[targetSeat] = SeatMode.BOT_FILL
        if (userId == hostUserId) {
            hostSeat = targetSeat
        }

        broadcastRoomLocked()
        return true to null
    }

    suspend fun setSeatMode(requesterUserId: String, targetSeat: PlayerPosition, mode: SeatMode): Pair<Boolean, String?> = mutex.withLock {
        touchActivity()
        if (requesterUserId != hostUserId) {
            return false to "Only the host can configure empty seats."
        }
        if (matchStarted) {
            return false to "Cannot change seat modes after match start."
        }
        if (targetSeat in humanSeats) {
            return false to "Seat ${targetSeat.name} is occupied by a player."
        }
        unoccupiedModes[targetSeat] = mode
        broadcastRoomLocked()
        return true to null
    }

    suspend fun setDisconnectPolicy(requesterUserId: String, policy: DisconnectPolicy): Pair<Boolean, String?> = mutex.withLock {
        touchActivity()
        if (requesterUserId != hostUserId) {
            return false to "Only the host can change disconnect handling."
        }
        disconnectPolicy = policy
        broadcastRoomLocked()
        if (matchStarted) {
            broadcastTableLocked()
        }
        return true to null
    }

    suspend fun forceBotTakeover(requesterUserId: String, targetSeat: PlayerPosition): Pair<Boolean, String?> = mutex.withLock {
        touchActivity()
        if (requesterUserId != hostUserId) {
            return false to "Only the host can trigger bot takeover."
        }
        val member = humanSeats[targetSeat]
            ?: return false to "No human player in ${targetSeat.name}."
        member.convertedToBot = true
        member.isConnected = false
        syncSeatNameLocked(member)
        clearDisconnectPauseIfResolvedLocked(targetSeat)
        stateSeq++
        broadcastRoomLocked()
        broadcastTableLocked()
        scheduleProgressLocked()
        return true to null
    }

    suspend fun reconnectSeat(
        userId: String,
        reconnectToken: String,
        socket: WebSocketSession
    ): Pair<Boolean, String?> = mutex.withLock {
        touchActivity()
        val claims = tokenService.verifyReconnectToken(reconnectToken)
            ?: return false to "Expired or invalid reconnect token."
        if (claims.roomCode != roomCode || claims.userId != userId) {
            return false to "Reconnect token does not belong to this player or room."
        }

        val member = humanSeats[claims.seat]
        if (member == null || member.userId != userId) {
            return false to "Seat is no longer reserved for this player."
        }

        member.socket = socket
        member.isConnected = true
        member.convertedToBot = false
        syncSeatNameLocked(member)
        clearDisconnectPauseIfResolvedLocked(member.seat)
        val newToken = tokenService.issueReconnectToken(roomCode, userId, member.seat)
        sendTo(socket, ServerWsMessage.RoomUpdated(buildLobbyLocked(), member.seat, newToken))
        if (matchStarted) {
            stateSeq++
            broadcastTableLocked()
            scheduleProgressLocked()
        }
        broadcastRoomLocked()
        return true to null
    }

    suspend fun startMatch(requesterUserId: String): Pair<Boolean, String?> = mutex.withLock {
        touchActivity()
        if (requesterUserId != hostUserId) {
            return false to "Only the room host can start the match."
        }
        val reservedEmpty = PlayerPosition.entries.filter { it !in humanSeats && unoccupiedModes[it] == SeatMode.RESERVED_OPEN }
        if (reservedEmpty.isNotEmpty()) {
            return false to "Waiting for reserved seat(s) (${reservedEmpty.joinToString { it.name }}) or toggle them to Bot Fill."
        }

        matchStarted = true
        engine.setHouseRules(houseRules)
        engine.setAiDifficulty(AiDifficulty.HARD)
        engine.setMatchPlayMode(MatchPlayMode.ONLINE_MULTIPLAYER)
        engine.setTurnTimerDurationSeconds(config.turnTimeoutSeconds)

        val takenNames = humanSeats.values.map { it.displayName }.toSet()
        val unusedPool = BotNameProvider.BOT_NAMES
            .filterNot { it in takenNames }
            .shuffled(Random(secureRandom.nextLong()))
            .iterator()
        val seatNames = PlayerPosition.entries.associateWith { pos ->
            humanSeats[pos]?.displayName ?: if (unusedPool.hasNext()) unusedPool.next() else pos.displayName
        }

        engine.startNewGame(
            gameMode = houseRules.gameMode,
            aiDifficulty = AiDifficulty.HARD,
            humanName = seatNames[PlayerPosition.SOUTH] ?: "South",
            random = Random(secureRandom.nextLong())
        )
        engine.setPlayerNames(seatNames)
        stateSeq++
        remainingTurnSeconds = null
        pausedForSeat = null
        pausedReason = null
        botTakeoverCountdownSeconds = null
        processedMoveIds.clear()

        broadcastRoomLocked()
        broadcastTableLocked()
        scheduleProgressLocked()
        return true to null
    }

    suspend fun submitBid(
        userId: String,
        expectedSeq: Long,
        moveId: String,
        bid: Bid,
        socket: WebSocketSession
    ) = mutex.withLock {
        touchActivity()
        if (moveId.isNotBlank() && moveId in processedMoveIds) {
            return@withLock // Duplicate / lagging tap idempotently ignored
        }
        val gs = engine.state
        if (!matchStarted || gs.phase != GamePhase.BIDDING || pausedForSeat != null) {
            sendTo(socket, ServerWsMessage.ActionRejected("WRONG_PHASE", "Not currently accepting bids."))
            return@withLock
        }
        if (expectedSeq != stateSeq) {
            sendTo(socket, ServerWsMessage.ActionRejected("STALE_SEQ", "State updated; resyncing table."))
            humanSeats.values.firstOrNull { it.userId == userId }?.let { sendTableSyncTo(it) }
            return@withLock
        }
        val activeSeat = gs.currentTurn
        val owner = humanSeats[activeSeat]
        if (owner == null || owner.userId != userId || owner.convertedToBot) {
            sendTo(socket, ServerWsMessage.ActionRejected("NOT_YOUR_TURN", "It is not your turn to bid."))
            return@withLock
        }

        val hand = gs.hands[activeSeat] ?: emptyList()
        if (!BiddingRulesValidator.isBidLegal(
                bid = bid,
                hand = hand,
                player = activeSeat,
                existingBids = gs.bids,
                gameMode = gs.gameMode,
                teamScores = gs.teamScores,
                roundNumber = gs.roundNumber,
                allowNil = gs.allowNil,
                allowBlindNil = gs.allowBlindNil,
                playerScores = gs.playerScores
            )
        ) {
            sendTo(socket, ServerWsMessage.ActionRejected("ILLEGAL_BID", "That bid is not legal under table rules."))
            return@withLock
        }

        recordMoveIdLocked(moveId)
        turnTimerJob?.cancel()
        remainingTurnSeconds = null
        engine.submitBid(activeSeat, bid)
        stateSeq++
        broadcastTableLocked()
        scheduleProgressLocked()
    }

    suspend fun playCard(
        userId: String,
        expectedSeq: Long,
        moveId: String,
        card: Card,
        socket: WebSocketSession
    ) = mutex.withLock {
        touchActivity()
        if (moveId.isNotBlank() && moveId in processedMoveIds) {
            return@withLock // Duplicate / lagging double-tap idempotently ignored
        }
        val gs = engine.state
        if (!matchStarted || gs.phase != GamePhase.PLAYING || gs.currentTrick.isComplete || pausedForSeat != null) {
            sendTo(socket, ServerWsMessage.ActionRejected("WRONG_PHASE", "Not currently accepting card plays."))
            return@withLock
        }
        if (expectedSeq != stateSeq) {
            sendTo(socket, ServerWsMessage.ActionRejected("STALE_SEQ", "State updated; resyncing table."))
            humanSeats.values.firstOrNull { it.userId == userId }?.let { sendTableSyncTo(it) }
            return@withLock
        }
        val activeSeat = gs.currentTurn
        val owner = humanSeats[activeSeat]
        if (owner == null || owner.userId != userId || owner.convertedToBot) {
            sendTo(socket, ServerWsMessage.ActionRejected("NOT_YOUR_TURN", "It is not your turn to play."))
            return@withLock
        }

        val hand = gs.hands[activeSeat] ?: emptyList()
        if (!LegalPlayValidator.isLegal(hand, card, gs.currentTrick, gs.spadesBroken)) {
            sendTo(socket, ServerWsMessage.ActionRejected("ILLEGAL_PLAY", "Must follow suit or wait for Spades to break."))
            return@withLock
        }

        recordMoveIdLocked(moveId)
        turnTimerJob?.cancel()
        remainingTurnSeconds = null
        engine.playCard(activeSeat, card, autoResolveTrick = false)
        stateSeq++
        broadcastTableLocked()
        scheduleProgressLocked()
    }

    suspend fun startNextRound(userId: String) = mutex.withLock {
        touchActivity()
        if (userId != hostUserId || engine.state.phase != GamePhase.ROUND_ENDED) return@withLock
        turnTimerJob?.cancel()
        remainingTurnSeconds = null
        engine.startNewRound()
        stateSeq++
        broadcastTableLocked()
        scheduleProgressLocked()
    }

    suspend fun rematch(userId: String) = mutex.withLock {
        touchActivity()
        if (userId != hostUserId || engine.state.phase != GamePhase.GAME_OVER) return@withLock
        turnTimerJob?.cancel()
        remainingTurnSeconds = null
        processedMoveIds.clear()
        engine.rematch()
        stateSeq++
        broadcastTableLocked()
        scheduleProgressLocked()
    }

    suspend fun markDisconnected(userId: String) = mutex.withLock {
        touchActivity()
        val member = humanSeats.values.firstOrNull { it.userId == userId } ?: return@withLock
        member.isConnected = false
        member.socket = null

        if (matchStarted && !member.convertedToBot &&
            (engine.state.phase == GamePhase.BIDDING || engine.state.phase == GamePhase.PLAYING)
        ) {
            turnTimerJob?.cancel()
            loopJob?.cancel()
            remainingTurnSeconds = null
            pausedForSeat = member.seat
            pausedReason = "${member.displayName} disconnected — waiting to reconnect"

            if (disconnectPolicy == DisconnectPolicy.PAUSE_FOR_RECONNECT) {
                botTakeoverCountdownSeconds = null
                broadcastTableLocked()
            } else {
                startDisconnectGraceTimerLocked(member)
            }
        }
        broadcastRoomLocked()
    }

    suspend fun leaveSeat(userId: String): Boolean = mutex.withLock {
        touchActivity()
        val member = humanSeats.values.firstOrNull { it.userId == userId } ?: return@withLock false
        val sock = member.socket
        if (!matchStarted) {
            humanSeats.remove(member.seat)
            unoccupiedModes[member.seat] = SeatMode.BOT_FILL
            if (userId == hostUserId) {
                val nextHost = humanSeats.values.firstOrNull()
                if (nextHost != null) {
                    hostUserId = nextHost.userId
                    hostSeat = nextHost.seat
                }
            }
        } else {
            member.isConnected = false
            member.socket = null
            member.convertedToBot = true
            syncSeatNameLocked(member)
            if (userId == hostUserId) {
                val nextHost = humanSeats.values.firstOrNull { it.isConnected && !it.convertedToBot && it.userId != userId }
                if (nextHost != null) {
                    hostUserId = nextHost.userId
                    hostSeat = nextHost.seat
                }
            }
            clearDisconnectPauseIfResolvedLocked(member.seat)
            stateSeq++
            broadcastTableLocked()
            scheduleProgressLocked()
        }
        sock?.let { sendTo(it, ServerWsMessage.LeftRoom) }
        broadcastRoomLocked()
        return@withLock humanSeats.values.none { it.isConnected }
    }

    suspend fun playerCountConnected(): Int = mutex.withLock {
        humanSeats.values.count { it.isConnected }
    }

    suspend fun allHumansLeftOrConverted(): Boolean = mutex.withLock {
        humanSeats.isEmpty() || humanSeats.values.all { it.convertedToBot }
    }

    fun hasStartedMatch(): Boolean = matchStarted

    fun closeRoom() {
        loopJob?.cancel()
        turnTimerJob?.cancel()
        disconnectGraceJob?.cancel()
    }

    private fun startDisconnectGraceTimerLocked(member: SeatMember) {
        disconnectGraceJob?.cancel()
        val graceSec = disconnectPolicy.graceSeconds.coerceAtLeast(1)
        botTakeoverCountdownSeconds = graceSec

        disconnectGraceJob = scope.launch {
            for (sec in graceSec downTo 1) {
                mutex.withLock {
                    if (member.isConnected || member.convertedToBot || pausedForSeat != member.seat) return@launch
                    botTakeoverCountdownSeconds = sec
                    broadcastTableLocked()
                }
                delay(1000L)
            }
            mutex.withLock {
                if (member.isConnected || member.convertedToBot || pausedForSeat != member.seat) return@launch
                member.convertedToBot = true
                syncSeatNameLocked(member)
                clearDisconnectPauseIfResolvedLocked(member.seat)
                stateSeq++
                broadcastRoomLocked()
                broadcastTableLocked()
                scheduleProgressLocked()
            }
        }
    }

    private fun clearDisconnectPauseIfResolvedLocked(seat: PlayerPosition) {
        if (pausedForSeat == seat) {
            disconnectGraceJob?.cancel()
            pausedForSeat = null
            pausedReason = null
            botTakeoverCountdownSeconds = null
        }
    }

    private fun recordMoveIdLocked(moveId: String) {
        if (moveId.isBlank()) return
        processedMoveIds.add(moveId)
        if (processedMoveIds.size > 64) {
            val first = processedMoveIds.first()
            processedMoveIds.remove(first)
        }
    }

    private fun isControlledByHuman(seat: PlayerPosition): Boolean {
        val member = humanSeats[seat] ?: return false
        return !member.convertedToBot
    }

    private fun scheduleProgressLocked() {
        loopJob?.cancel()
        turnTimerJob?.cancel()
        if (pausedForSeat != null) return
        val gs = engine.state
        if (gs.phase != GamePhase.BIDDING && gs.phase != GamePhase.PLAYING) {
            remainingTurnSeconds = null
            return
        }

        loopJob = scope.launch {
            while (true) {
                val shouldContinue = stepServerLoop()
                if (!shouldContinue) break
            }
        }
    }

    private suspend fun stepServerLoop(): Boolean {
        val action: String = mutex.withLock {
            if (pausedForSeat != null) return@withLock "STOP"
            val gs = engine.state
            if (gs.phase != GamePhase.BIDDING && gs.phase != GamePhase.PLAYING) {
                remainingTurnSeconds = null
                return@withLock "STOP"
            }
            if (gs.currentTrick.isComplete) {
                return@withLock "RESOLVE_TRICK"
            }
            if (!isControlledByHuman(gs.currentTurn)) {
                return@withLock "BOT_TURN"
            }
            startHumanTurnTimerLocked(gs.currentTurn)
            return@withLock "WAIT_HUMAN"
        }

        when (action) {
            "STOP", "WAIT_HUMAN" -> return false
            "RESOLVE_TRICK" -> {
                if (config.trickDwellMs > 0) delay(config.trickDwellMs)
                mutex.withLock {
                    if (engine.state.currentTrick.isComplete) {
                        engine.resolveCompletedTrick()
                        stateSeq++
                        broadcastTableLocked()
                    }
                }
                return true
            }
            "BOT_TURN" -> {
                if (config.botStepDelayMs > 0) delay(config.botStepDelayMs)
                mutex.withLock {
                    if (pausedForSeat != null) return@withLock
                    val gs = engine.state
                    if ((gs.phase == GamePhase.BIDDING || gs.phase == GamePhase.PLAYING) &&
                        !gs.currentTrick.isComplete &&
                        !isControlledByHuman(gs.currentTurn)
                    ) {
                        val seat = gs.currentTurn
                        val hand = gs.hands[seat] ?: return@withLock
                        if (gs.phase == GamePhase.BIDDING) {
                            val legalBids = BiddingRulesValidator.getLegalBids(
                                hand = hand,
                                player = seat,
                                existingBids = gs.bids,
                                gameMode = gs.gameMode,
                                teamScores = gs.teamScores,
                                roundNumber = gs.roundNumber,
                                allowNil = gs.allowNil,
                                allowBlindNil = gs.allowBlindNil,
                                playerScores = gs.playerScores
                            )
                            val suggested = ai.decideBid(hand, seat, gs.bids, gs.gameMode, jokerMode = gs.jokerMode)
                            val bid = if (suggested in legalBids) suggested else legalBids.first()
                            engine.submitBid(seat, bid)
                        } else {
                            val legal = LegalPlayValidator.getLegalCards(hand, gs.currentTrick, gs.spadesBroken)
                            val ctx = AiPlayContext(
                                myPosition = seat,
                                bids = gs.bids,
                                tricksWon = gs.tricksWon,
                                spadesBroken = gs.spadesBroken,
                                completedTricks = gs.completedTricks,
                                gameMode = gs.gameMode,
                                difficulty = gs.aiDifficulty,
                                jokerMode = gs.jokerMode
                            )
                            val card = ai.selectPlay(hand, gs.currentTrick, legal, ctx)
                            engine.playCard(seat, card, autoResolveTrick = false)
                        }
                        stateSeq++
                        broadcastTableLocked()
                    }
                }
                return true
            }
        }
        return false
    }

    private fun startHumanTurnTimerLocked(expectedSeat: PlayerPosition) {
        turnTimerJob?.cancel()
        val total = if (engine.state.phase == GamePhase.BIDDING) {
            config.biddingTimeoutSeconds
        } else {
            config.turnTimeoutSeconds
        }
        remainingTurnSeconds = total
        val capturedSeq = stateSeq

        turnTimerJob = scope.launch {
            for (sec in total downTo 1) {
                mutex.withLock {
                    if (pausedForSeat != null || stateSeq != capturedSeq || engine.state.currentTurn != expectedSeat) return@launch
                    remainingTurnSeconds = sec
                    broadcastTableLocked()
                }
                delay(1000L)
            }
            mutex.withLock {
                if (pausedForSeat != null || stateSeq != capturedSeq || engine.state.currentTurn != expectedSeat) return@launch
                remainingTurnSeconds = null
                val gs = engine.state
                val hand = gs.hands[expectedSeat] ?: return@withLock
                if (gs.phase == GamePhase.BIDDING) {
                    val legalBids = BiddingRulesValidator.getLegalBids(
                        hand = hand,
                        player = expectedSeat,
                        existingBids = gs.bids,
                        gameMode = gs.gameMode,
                        teamScores = gs.teamScores,
                        roundNumber = gs.roundNumber,
                        allowNil = gs.allowNil,
                        allowBlindNil = gs.allowBlindNil,
                        playerScores = gs.playerScores
                    )
                    val suggested = ai.decideBid(hand, expectedSeat, gs.bids, gs.gameMode, jokerMode = gs.jokerMode)
                    val chosen = if (suggested in legalBids) suggested else legalBids.first()
                    engine.submitBid(expectedSeat, chosen)
                } else if (gs.phase == GamePhase.PLAYING) {
                    val legal = LegalPlayValidator.getLegalCards(hand, gs.currentTrick, gs.spadesBroken)
                    if (legal.isNotEmpty()) {
                        val ctx = AiPlayContext(
                            myPosition = expectedSeat,
                            bids = gs.bids,
                            tricksWon = gs.tricksWon,
                            spadesBroken = gs.spadesBroken,
                            completedTricks = gs.completedTricks,
                            gameMode = gs.gameMode,
                            difficulty = gs.aiDifficulty,
                            jokerMode = gs.jokerMode
                        )
                        val card = ai.selectPlay(hand, gs.currentTrick, legal, ctx)
                        engine.playCard(expectedSeat, card, autoResolveTrick = false)
                    }
                }
                stateSeq++
                broadcastTableLocked()
                scheduleProgressLocked()
            }
        }
    }

    private fun effectiveSeatName(member: SeatMember): String =
        if (member.convertedToBot) "${member.displayName} (bot)" else member.displayName

    private fun syncSeatNameLocked(member: SeatMember) {
        if (matchStarted) {
            engine.setPlayerNames(engine.state.playerNames + (member.seat to effectiveSeatName(member)))
        }
    }

    private fun buildLobbyLocked(): RoomLobbyState {
        val seats = PlayerPosition.entries.map { pos ->
            val human = humanSeats[pos]
            if (human != null) {
                RoomSeatInfo(
                    seat = pos,
                    displayName = effectiveSeatName(human),
                    isHuman = !human.convertedToBot,
                    isBot = human.convertedToBot,
                    seatMode = SeatMode.BOT_FILL,
                    isConnected = human.isConnected
                )
            } else {
                val mode = unoccupiedModes[pos] ?: SeatMode.BOT_FILL
                RoomSeatInfo(
                    seat = pos,
                    displayName = if (mode == SeatMode.RESERVED_OPEN) "Open / Reserved" else (engine.state.playerNames[pos] ?: "AI Bot"),
                    isHuman = false,
                    isBot = mode == SeatMode.BOT_FILL,
                    seatMode = mode,
                    isConnected = mode == SeatMode.BOT_FILL
                )
            }
        }
        return RoomLobbyState(
            roomCode = roomCode,
            inviteUrl = inviteUrl,
            hostSeat = hostSeat,
            houseRules = houseRules,
            disconnectPolicy = disconnectPolicy,
            hasPasscode = hasPasscode,
            seats = seats,
            matchStarted = matchStarted
        )
    }

    private suspend fun broadcastRoomLocked() {
        val lobby = buildLobbyLocked()
        humanSeats.values.filter { it.isConnected && it.socket != null }.forEach { member ->
            val token = tokenService.issueReconnectToken(roomCode, member.userId, member.seat)
            sendTo(member.socket!!, ServerWsMessage.RoomUpdated(lobby, member.seat, token))
        }
    }

    private suspend fun broadcastTableLocked() {
        humanSeats.values.filter { it.isConnected && it.socket != null }.forEach { member ->
            sendTableSyncTo(member)
        }
    }

    private suspend fun sendTableSyncTo(member: SeatMember) {
        val socket = member.socket ?: return
        val sanitized = TableStateProjector.projectForSeat(
            engineState = engine.state,
            mySeat = member.seat,
            roomCode = roomCode,
            stateSeq = stateSeq,
            remainingTurnSeconds = remainingTurnSeconds,
            disconnectPolicy = disconnectPolicy,
            pausedForSeat = pausedForSeat,
            pausedReason = pausedReason,
            botTakeoverCountdownSeconds = botTakeoverCountdownSeconds
        )
        sendTo(socket, ServerWsMessage.TableStateSync(sanitized))
    }

    private suspend fun sendTo(socket: WebSocketSession, msg: ServerWsMessage) {
        runCatching {
            socket.send(json.encodeToString<ServerWsMessage>(msg))
        }
    }

    companion object {
        private val sha256 = ThreadLocal.withInitial { MessageDigest.getInstance("SHA-256") }

        fun hashPasscode(passcode: String, salt: String): String {
            val bytes = sha256.get().digest("$salt:$passcode".toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }

        fun verifyPasscode(passcode: String, salt: String, expectedHex: String): Boolean {
            val actual = hashPasscode(passcode, salt).toByteArray(Charsets.UTF_8)
            val expected = expectedHex.toByteArray(Charsets.UTF_8)
            return MessageDigest.isEqual(actual, expected)
        }
    }
}
