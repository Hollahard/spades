package com.spades.game.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.spades.game.core.ai.AiDifficulty
import com.spades.game.core.ai.AiPlayContext
import com.spades.game.core.ai.SmartHeuristicAi
import com.spades.game.core.ai.SpadesAi
import com.spades.game.core.model.Bid
import com.spades.game.core.model.Card
import com.spades.game.core.model.GameMode
import com.spades.game.core.model.JokerMode
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Rank
import com.spades.game.core.model.Team
import com.spades.game.core.network.BoothAuthRequest
import com.spades.game.core.network.ClientWsMessage
import com.spades.game.core.network.DisconnectPolicy
import com.spades.game.core.network.RoomHouseRules
import com.spades.game.core.network.RoomLobbyState
import com.spades.game.core.network.SanitizedTableState
import com.spades.game.core.network.SeatMode
import com.spades.game.core.network.TableStateProjector
import com.spades.game.core.network.WireBid
import com.spades.game.core.network.WireCard
import java.util.UUID
import com.spades.game.core.profile.ActiveSession
import com.spades.game.core.profile.AuthProvider
import com.spades.game.core.profile.AuthResult
import com.spades.game.core.profile.InMemoryProfileRepository
import com.spades.game.core.profile.MatchResultRecord
import com.spades.game.core.profile.PartnerPlaystyleModel
import com.spades.game.core.profile.PartnerRoundObservation
import com.spades.game.core.profile.PlayerProfile
import com.spades.game.core.profile.ProfileRepository
import com.spades.game.core.rules.BiddingRulesValidator
import com.spades.game.core.rules.LegalPlayValidator
import com.spades.game.core.rules.ScoreCalculator
import com.spades.game.core.rules.TramCalculator
import com.spades.game.core.rules.TrickResolver
import com.spades.game.core.state.GamePhase
import com.spades.game.core.state.InMemoryMatchStateRepository
import com.spades.game.core.state.MatchPlayMode
import com.spades.game.core.state.MatchStateRepository
import com.spades.game.core.state.SavedMatchSnapshot
import com.spades.game.core.state.SpadesEngine
import com.spades.game.core.state.SpadesGameState
import com.spades.game.data.InMemoryOnlineCredentialStore
import com.spades.game.data.InMemoryUserPreferencesRepository
import com.spades.game.data.OnlineCredentialStore
import com.spades.game.data.OnlineSessionCredentials
import com.spades.game.data.UserPreferences
import com.spades.game.data.UserPreferencesRepository
import com.spades.game.network.OkHttpOnlineMatchClient
import com.spades.game.network.OnlineMatchClient
import com.spades.game.network.OnlineSocketEvent
import com.spades.game.ui.audio.SoundManager
import com.spades.game.ui.audio.TableTalkDetector
import com.spades.game.ui.audio.TableTalkEvent
import com.spades.game.ui.components.DECK_SHUFFLE_DURATION_MS
import com.spades.game.ui.theme.TableTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class GameSpeed(val label: String, val delayMs: Long) {
    VERY_SLOW("0.1x", 3200L), // Extra-slow pace for studying every single play
    SLOW("0.3x", 1600L),      // Default: relaxed pace allowing all plays & animations to be seen
    NORMAL("1x", 650L),
    INSTANT("⚡", 0L)
}

enum class AppScreen {
    WELCOME,
    LOBBY,
    TABLE
}

data class SpadesUiState(
    val currentScreen: AppScreen = AppScreen.TABLE,
    val activeSession: ActiveSession = ActiveSession.Guest("You"),
    val savedProfiles: List<PlayerProfile> = emptyList(),
    val resumableMatch: SavedMatchSnapshot? = null,
    val authError: String? = null,
    val gameState: SpadesGameState = SpadesGameState(),
    val selectedCard: Card? = null,
    val legalCards: List<Card> = emptyList(),
    val legalBids: List<Bid> = emptyList(),
    val isBlindNilAvailable: Boolean = false,
    val hasRevealedHandForBidding: Boolean = false,
    val areHumanCardsFaceUp: Boolean = true,
    val suggestedBid: Int = 1,
    val isHumanTurn: Boolean = false,
    val isBotThinking: Boolean = false,
    val isTramAvailable: Boolean = false,
    val isTramAdvisoryVisible: Boolean = false,
    val gameSpeed: GameSpeed = GameSpeed.SLOW,
    val tableTheme: TableTheme = TableTheme.CLASSIC_WOOD,
    val isMuted: Boolean = false,
    val toastMessage: String? = null,
    val tableTalkEvent: TableTalkEvent? = null,
    val trickWinner: PlayerPosition? = null,
    val isSweeping: Boolean = false,
    val isShuffling: Boolean = false,
    val remainingTurnSeconds: Int? = null,
    val turnTimerTotalSeconds: Int = 18,
    val mySeat: PlayerPosition = PlayerPosition.SOUTH,
    val isOnlineMatch: Boolean = false,
    val onlineAuthSession: OnlineSessionCredentials? = null,
    val onlineServerUrl: String = OnlineSessionCredentials.DEFAULT_ONLINE_SERVER_URL,
    val onlineConnected: Boolean = false,
    val onlineLoading: Boolean = false,
    val onlineError: String? = null,
    val onlineRoom: RoomLobbyState? = null,
    val pendingInviteCode: String? = null,
    val pausedForSeat: PlayerPosition? = null,
    val pausedReason: String? = null,
    val botTakeoverCountdownSeconds: Int? = null
)

class SpadesGameViewModel(
    private val ai: SpadesAi = SmartHeuristicAi(),
    defaultSpeed: GameSpeed = GameSpeed.SLOW,
    var soundManager: SoundManager? = null,
    private val profileRepository: ProfileRepository = InMemoryProfileRepository(),
    private val matchStateRepository: MatchStateRepository = InMemoryMatchStateRepository(),
    private val userPreferencesRepository: UserPreferencesRepository = InMemoryUserPreferencesRepository(),
    private val onlineMatchClient: OnlineMatchClient = OkHttpOnlineMatchClient(),
    private val onlineCredentialStore: OnlineCredentialStore = InMemoryOnlineCredentialStore(),
    initialScreen: AppScreen = AppScreen.TABLE
) : ViewModel() {

    private val engine = SpadesEngine(ai = ai)
    private var currentSpeed: GameSpeed = defaultSpeed

    private val _uiState = MutableStateFlow(
        SpadesUiState(
            currentScreen = initialScreen,
            activeSession = profileRepository.getActiveSession(),
            savedProfiles = profileRepository.listProfiles(),
            resumableMatch = if (initialScreen != AppScreen.TABLE) {
                matchStateRepository.loadMatchForSession(profileRepository.getActiveSession())
            } else {
                null
            },
            onlineAuthSession = onlineCredentialStore.loadCredentials(),
            onlineServerUrl = onlineCredentialStore.loadCredentials()?.serverUrl
                ?: OnlineSessionCredentials.DEFAULT_ONLINE_SERVER_URL,
            gameSpeed = defaultSpeed
        )
    )
    val uiState: StateFlow<SpadesUiState> = _uiState.asStateFlow()

    private var botJob: Job? = null
    private var shuffleJob: Job? = null
    private var toastJob: Job? = null
    private var tableTalkJob: Job? = null
    private var turnTimerJob: Job? = null
    private var activeTurnKey: String? = null
    private var lastOnlineStateSeq: Long = 0L
    private var autoReconnectAttempted: Boolean = false
    private val pendingOnlineActions = mutableListOf<ClientWsMessage>()

    // Per-match stat accumulators recorded once when phase reaches GAME_OVER
    private var matchNilAttempted: Int = 0
    private var matchNilMade: Int = 0
    private var matchMoonShots: Int = 0
    private var matchTramClaims: Int = 0
    private var matchBagsAccumulated: Int = 0
    private var lastCapturedRound: Int = 0
    private var matchRecorded: Boolean = false

    init {
        val savedPrefs = userPreferencesRepository.load()
        val restoredSpeed = savedPrefs.gameSpeedName
            ?.let { runCatching { GameSpeed.valueOf(it) }.getOrNull() }
            ?: defaultSpeed
        currentSpeed = restoredSpeed
        soundManager?.isMuted = savedPrefs.isMuted
        engine.setGameMode(savedPrefs.gameMode)
        engine.setJokerMode(savedPrefs.jokerMode)
        engine.setCutthroatBagLimit(savedPrefs.cutthroatBagLimit)
        engine.setAiDifficulty(savedPrefs.aiDifficulty)
        engine.setTargetWinningScore(savedPrefs.targetWinningScore)
        engine.setTurnTimerEnabledInSolo(savedPrefs.turnTimerEnabledInSolo)
        engine.setTurnTimerDurationSeconds(savedPrefs.turnTimerDurationSeconds)
        _uiState.update {
            it.copy(
                gameState = engine.state,
                gameSpeed = restoredSpeed,
                tableTheme = savedPrefs.tableTheme,
                isMuted = savedPrefs.isMuted,
                turnTimerTotalSeconds = engine.state.activeTurnTimerSeconds
            )
        }
        if (initialScreen == AppScreen.TABLE) {
            startNewGame()
        }
        viewModelScope.launch {
            onlineMatchClient.events.collect { event ->
                handleOnlineSocketEvent(event)
            }
        }
    }

    private fun persistPreferences() {
        val gs = engine.state
        val ui = _uiState.value
        userPreferencesRepository.save(
            UserPreferences(
                gameMode = gs.gameMode,
                jokerMode = gs.jokerMode,
                cutthroatBagLimit = gs.cutthroatBagLimit,
                aiDifficulty = gs.aiDifficulty,
                targetWinningScore = gs.targetWinningScore,
                tableTheme = ui.tableTheme,
                turnTimerEnabledInSolo = gs.turnTimerEnabledInSolo,
                turnTimerDurationSeconds = gs.turnTimerDurationSeconds,
                isMuted = ui.isMuted,
                gameSpeedName = currentSpeed.name
            )
        )
    }

    // --- Navigation & Profile Actions ---

    fun onWelcomeFinished() {
        val session = profileRepository.getActiveSession()
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.LOBBY,
                activeSession = session,
                savedProfiles = profileRepository.listProfiles(),
                resumableMatch = matchStateRepository.loadMatchForSession(session),
                authError = null
            )
        }
    }

    fun openLobby() {
        if (_uiState.value.isOnlineMatch || _uiState.value.onlineConnected) {
            onlineMatchClient.send(ClientWsMessage.LeaveRoom)
            onlineMatchClient.disconnect()
            pendingOnlineActions.clear()
        } else {
            saveActiveMatchIfInProgress()
        }
        botJob?.cancel()
        toastJob?.cancel()
        cancelTurnTimer()
        activeTurnKey = null
        val session = profileRepository.getActiveSession()
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.LOBBY,
                activeSession = session,
                savedProfiles = profileRepository.listProfiles(),
                resumableMatch = matchStateRepository.loadMatchForSession(session),
                isOnlineMatch = false,
                onlineRoom = null,
                onlineConnected = false,
                onlineLoading = false,
                mySeat = PlayerPosition.SOUTH,
                authError = null,
                isBotThinking = false,
                toastMessage = null
            )
        }
    }

    // --- Friends-Only Booth & Private Room Actions ---

    fun setOnlineServerUrl(url: String) {
        _uiState.update { it.copy(onlineServerUrl = url.trim()) }
    }

    fun clearOnlineError() {
        _uiState.update { it.copy(onlineError = null) }
    }

    fun handleInviteDeepLink(rawCode: String?, serverOrigin: String? = null) {
        val cleanCode = rawCode?.trim()?.uppercase()?.takeIf { it.isNotEmpty() } ?: return
        val normalized = if (cleanCode.startsWith("SPD-") || cleanCode.length != 4) cleanCode else "SPD-$cleanCode"
        val validUrl = serverOrigin?.trim()?.trimEnd('/')?.takeIf {
            it.startsWith("https://") || it.startsWith("http://")
        }
        _uiState.update {
            it.copy(
                currentScreen = if (it.isOnlineMatch) it.currentScreen else AppScreen.LOBBY,
                pendingInviteCode = normalized,
                onlineServerUrl = validUrl ?: it.onlineServerUrl
            )
        }
    }

    fun clearPendingInviteCode() {
        _uiState.update { it.copy(pendingInviteCode = null) }
    }

    fun signInFriendBooth(
        displayName: String,
        serverUrl: String = _uiState.value.onlineServerUrl
    ) {
        val cleanName = displayName.trim().take(16)
        if (cleanName.length < 2) {
            _uiState.update { it.copy(onlineError = "Enter your display name (2–16 chars).") }
            return
        }

        val cleanUrl = serverUrl.trim().trimEnd('/').ifBlank { OnlineSessionCredentials.DEFAULT_ONLINE_SERVER_URL }
        val existingDeviceSeed = _uiState.value.onlineAuthSession?.userId?.removePrefix("friend_")
            ?: UUID.randomUUID().toString()

        _uiState.update { it.copy(onlineLoading = true, onlineError = null, onlineServerUrl = cleanUrl) }
        viewModelScope.launch {
            val result = onlineMatchClient.authenticateBooth(
                baseUrl = cleanUrl,
                request = BoothAuthRequest(
                    displayName = cleanName,
                    deviceId = existingDeviceSeed
                )
            )
            result.onSuccess { resp ->
                val creds = OnlineSessionCredentials(
                    userId = resp.userId,
                    displayName = resp.displayName,
                    authProvider = resp.authProvider,
                    accessToken = resp.accessToken,
                    refreshToken = resp.refreshToken,
                    expiresAtEpochMs = resp.expiresAtEpochMs,
                    serverUrl = cleanUrl
                )
                onlineCredentialStore.saveCredentials(creds)
                _uiState.update {
                    it.copy(
                        onlineAuthSession = creds,
                        onlineLoading = false,
                        onlineError = null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        onlineLoading = false,
                        onlineError = formatConnectionError(err.message ?: "Unable to reach friends room server.")
                    )
                }
            }
        }
    }

    fun signOutOnline() {
        onlineMatchClient.send(ClientWsMessage.LeaveRoom)
        onlineMatchClient.disconnect()
        onlineCredentialStore.clearCredentials()
        pendingOnlineActions.clear()
        _uiState.update {
            it.copy(
                onlineAuthSession = null,
                onlineRoom = null,
                onlineConnected = false,
                onlineError = null,
                isOnlineMatch = false,
                pausedForSeat = null,
                pausedReason = null,
                botTakeoverCountdownSeconds = null,
                mySeat = PlayerPosition.SOUTH,
                currentScreen = if (it.isOnlineMatch) AppScreen.LOBBY else it.currentScreen
            )
        }
    }

    fun createFriendsRoom(
        houseRules: RoomHouseRules,
        disconnectPolicy: DisconnectPolicy,
        passcode: String?
    ) {
        sendOrConnectThenSend(
            ClientWsMessage.CreateRoom(
                houseRules = houseRules,
                disconnectPolicy = disconnectPolicy,
                passcode = passcode?.trim()?.takeIf { it.isNotEmpty() }
            )
        )
    }

    fun joinFriendsRoom(roomCode: String, passcode: String?) {
        val raw = roomCode.trim().uppercase().replace(" ", "")
        val normalized = if (raw.startsWith("SPD-") || raw.length != 4) raw else "SPD-$raw"
        if (!normalized.matches(Regex("^SPD-[A-Z0-9]{4}$"))) {
            _uiState.update { it.copy(onlineError = "Enter an invite code like SPD-7K4Q (or last 4 characters).") }
            return
        }
        sendOrConnectThenSend(
            ClientWsMessage.JoinRoom(
                roomCode = normalized,
                passcode = passcode?.trim()?.takeIf { it.isNotEmpty() }
            )
        )
    }

    fun claimOnlineSeat(seat: PlayerPosition) {
        sendOrConnectThenSend(ClientWsMessage.ClaimSeat(seat))
    }

    fun setOnlineSeatMode(seat: PlayerPosition, mode: SeatMode) {
        sendOrConnectThenSend(ClientWsMessage.SetSeatMode(seat, mode))
    }

    fun setOnlineDisconnectPolicy(policy: DisconnectPolicy) {
        sendOrConnectThenSend(ClientWsMessage.SetDisconnectPolicy(policy))
    }

    fun forceOnlineBotTakeover(seat: PlayerPosition) {
        sendOrConnectThenSend(ClientWsMessage.ForceBotTakeover(seat))
    }

    fun reconnectOnlineRoom() {
        val creds = _uiState.value.onlineAuthSession ?: return
        val code = creds.lastRoomCode ?: return
        val token = creds.lastReconnectToken ?: return
        autoReconnectAttempted = false
        sendOrConnectThenSend(ClientWsMessage.ReconnectSession(roomCode = code, reconnectToken = token))
    }

    fun startOnlineRoomMatch() {
        sendOrConnectThenSend(ClientWsMessage.StartRoomMatch)
    }

    fun onAppForegrounded() {
        val ui = _uiState.value
        if (ui.isOnlineMatch && !ui.onlineConnected) {
            autoReconnectAttempted = false
            reconnectOnlineRoom()
        }
    }

    fun leaveOnlineRoom() {
        val wasInActiveMatch = _uiState.value.isOnlineMatch
        onlineMatchClient.send(ClientWsMessage.LeaveRoom)
        onlineMatchClient.disconnect()
        if (!wasInActiveMatch) {
            onlineCredentialStore.updateReconnectInfo(null, null)
        }
        pendingOnlineActions.clear()
        _uiState.update {
            it.copy(
                onlineRoom = null,
                onlineConnected = false,
                onlineLoading = false,
                onlineError = null,
                isOnlineMatch = false,
                pausedForSeat = null,
                pausedReason = null,
                botTakeoverCountdownSeconds = null,
                mySeat = PlayerPosition.SOUTH,
                onlineAuthSession = onlineCredentialStore.loadCredentials(),
                currentScreen = AppScreen.LOBBY
            )
        }
    }

    private fun sendOrConnectThenSend(message: ClientWsMessage) {
        val creds = _uiState.value.onlineAuthSession
        if (creds == null) {
            _uiState.update { it.copy(onlineError = "Enter your friend display name first.") }
            return
        }

        if (_uiState.value.onlineConnected && onlineMatchClient.send(message)) {
            _uiState.update { it.copy(onlineError = null) }
            return
        }

        pendingOnlineActions.add(message)
        _uiState.update { it.copy(onlineLoading = true, onlineError = null) }
        viewModelScope.launch {
            val activeCreds = ensureFreshOnlineCredentials(creds)
            if (activeCreds == null) {
                pendingOnlineActions.clear()
                _uiState.update {
                    it.copy(
                        onlineLoading = false,
                        onlineError = "Booth session expired; re-enter your display name."
                    )
                }
                return@launch
            }
            onlineMatchClient.connectSocket(activeCreds.serverUrl, activeCreds.accessToken)
        }
    }

    private suspend fun ensureFreshOnlineCredentials(creds: OnlineSessionCredentials): OnlineSessionCredentials? {
        if (System.currentTimeMillis() + 30_000L < creds.expiresAtEpochMs) return creds
        val refreshed = onlineMatchClient.refreshSession(creds.serverUrl, creds.refreshToken).getOrNull()
        if (refreshed != null) {
            val updated = creds.copy(
                accessToken = refreshed.accessToken,
                refreshToken = refreshed.refreshToken,
                expiresAtEpochMs = refreshed.expiresAtEpochMs
            )
            onlineCredentialStore.saveCredentials(updated)
            _uiState.update { it.copy(onlineAuthSession = updated) }
            return updated
        }
        // Silently re-authenticate with saved display name so Render cold starts/restarts never bounce users out
        val reauthed = onlineMatchClient.authenticateBooth(
            baseUrl = creds.serverUrl,
            request = BoothAuthRequest(
                displayName = creds.displayName,
                deviceId = creds.userId.removePrefix("friend_")
            )
        ).getOrNull() ?: return null
        val updated = creds.copy(
            userId = reauthed.userId,
            displayName = reauthed.displayName,
            accessToken = reauthed.accessToken,
            refreshToken = reauthed.refreshToken,
            expiresAtEpochMs = reauthed.expiresAtEpochMs
        )
        onlineCredentialStore.saveCredentials(updated)
        _uiState.update { it.copy(onlineAuthSession = updated) }
        return updated
    }

    private fun handleOnlineSocketEvent(event: OnlineSocketEvent) {
        when (event) {
            is OnlineSocketEvent.Connected -> {
                autoReconnectAttempted = false
                _uiState.update { it.copy(onlineConnected = true, onlineLoading = false, onlineError = null) }
                if (pendingOnlineActions.isNotEmpty()) {
                    val queued = pendingOnlineActions.toList()
                    pendingOnlineActions.clear()
                    queued.forEach { onlineMatchClient.send(it) }
                }
            }
            is OnlineSocketEvent.RoomUpdated -> {
                onlineCredentialStore.updateReconnectInfo(event.room.roomCode, event.reconnectToken)
                _uiState.update {
                    it.copy(
                        onlineRoom = event.room,
                        mySeat = event.yourSeat,
                        onlineLoading = false,
                        onlineError = null,
                        onlineAuthSession = onlineCredentialStore.loadCredentials()
                    )
                }
            }
            is OnlineSocketEvent.TableSynced -> applyOnlineTableSync(event.table)
            is OnlineSocketEvent.ActionRejected -> {
                if (event.code == "ROOM_NOT_FOUND" || event.code == "RECONNECT_FAILED") {
                    onlineCredentialStore.updateReconnectInfo(null, null)
                }
                _uiState.update {
                    it.copy(
                        onlineLoading = false,
                        onlineError = event.message,
                        onlineAuthSession = onlineCredentialStore.loadCredentials()
                    )
                }
                showToast(event.message)
            }
            is OnlineSocketEvent.Toast -> showToast(event.message)
            is OnlineSocketEvent.LeftRoom -> {
                if (!_uiState.value.isOnlineMatch) {
                    onlineCredentialStore.updateReconnectInfo(null, null)
                }
                _uiState.update {
                    it.copy(
                        onlineRoom = null,
                        isOnlineMatch = false,
                        mySeat = PlayerPosition.SOUTH,
                        onlineAuthSession = onlineCredentialStore.loadCredentials(),
                        currentScreen = AppScreen.LOBBY
                    )
                }
            }
            is OnlineSocketEvent.Disconnected -> {
                val friendlyReason = formatConnectionError(event.reason)
                val isAuthReject = event.reason.contains("401") ||
                    event.reason.contains("invalid bearer", ignoreCase = true) ||
                    event.reason.contains("1008")
                val creds = _uiState.value.onlineAuthSession
                if (isAuthReject && creds != null && !autoReconnectAttempted && pendingOnlineActions.isNotEmpty()) {
                    // Server likely restarted with a fresh ephemeral HMAC key; silently re-auth and retry once
                    autoReconnectAttempted = true
                    viewModelScope.launch {
                        val reauthed = onlineMatchClient.authenticateBooth(
                            baseUrl = creds.serverUrl,
                            request = BoothAuthRequest(
                                displayName = creds.displayName,
                                deviceId = creds.userId.removePrefix("friend_")
                            )
                        ).getOrNull()
                        if (reauthed != null) {
                            val updated = creds.copy(
                                userId = reauthed.userId,
                                displayName = reauthed.displayName,
                                accessToken = reauthed.accessToken,
                                refreshToken = reauthed.refreshToken,
                                expiresAtEpochMs = reauthed.expiresAtEpochMs
                            )
                            onlineCredentialStore.saveCredentials(updated)
                            _uiState.update { it.copy(onlineAuthSession = updated, onlineLoading = true, onlineError = null) }
                            onlineMatchClient.connectSocket(updated.serverUrl, updated.accessToken)
                        } else {
                            _uiState.update { it.copy(onlineLoading = false, onlineError = friendlyReason) }
                        }
                    }
                    return
                }
                val shouldAutoRecover = _uiState.value.isOnlineMatch &&
                    !autoReconnectAttempted &&
                    !isAuthReject &&
                    !event.reason.contains("Client disconnect")
                _uiState.update {
                    it.copy(
                        onlineConnected = false,
                        onlineLoading = false,
                        onlineError = if (it.isOnlineMatch) null else if (event.reason.contains("Client disconnect")) null else friendlyReason
                    )
                }
                if (shouldAutoRecover) {
                    autoReconnectAttempted = true
                    reconnectOnlineRoom()
                } else if (_uiState.value.isOnlineMatch && !event.reason.contains("Client disconnect")) {
                    showToast("Online connection lost: $friendlyReason")
                }
            }
        }
    }

    private fun applyOnlineTableSync(table: SanitizedTableState) {
        botJob?.cancel()
        cancelTurnTimer()
        lastOnlineStateSeq = table.stateSeq
        val gs = TableStateProjector.toClientGameState(table)
        val mySeat = table.mySeat
        val isTrickComplete = gs.currentTrick.isComplete
        val isHuman = gs.currentTurn == mySeat && !isTrickComplete
        val myHand = gs.hands[mySeat] ?: emptyList()

        val legal = if (gs.phase == GamePhase.PLAYING && isHuman) {
            LegalPlayValidator.getLegalCards(myHand, gs.currentTrick, gs.spadesBroken)
        } else {
            emptyList()
        }

        val blindNilEligible = (gs.gameMode == GameMode.STANDARD || gs.gameMode == GameMode.CUTTHROAT) &&
            gs.allowBlindNil &&
            if (gs.isCutthroat) {
                ScoreCalculator.isCutthroatBlindNilAllowed(gs.playerScores, mySeat, gs.roundNumber)
            } else {
                ScoreCalculator.isBlindNilAllowed(gs.teamScores, mySeat.team, gs.roundNumber)
            }
        val myAlreadyBid = gs.bids.containsKey(mySeat)
        val hasRevealed = if (!myAlreadyBid && gs.phase == GamePhase.BIDDING) {
            _uiState.value.hasRevealedHandForBidding
        } else {
            false
        }
        val isBlindNilAvail = blindNilEligible && !hasRevealed
        val cardsFaceUp = !(gs.phase == GamePhase.BIDDING && blindNilEligible && !myAlreadyBid && !hasRevealed)

        val legalBids = if (gs.phase == GamePhase.BIDDING && isHuman) {
            val baseLegal = BiddingRulesValidator.getLegalBids(
                hand = myHand,
                player = mySeat,
                existingBids = gs.bids,
                gameMode = gs.gameMode,
                teamScores = gs.teamScores,
                roundNumber = gs.roundNumber,
                allowNil = gs.allowNil,
                allowBlindNil = gs.allowBlindNil,
                playerScores = gs.playerScores
            )
            if (isBlindNilAvail) baseLegal else baseLegal.filterNot { it is Bid.BlindNil }
        } else {
            emptyList()
        }

        val suggested = if (gs.phase == GamePhase.BIDDING && isHuman) {
            val bid = ai.decideBid(myHand, mySeat, gs.bids, gs.gameMode, jokerMode = gs.jokerMode)
            if (bid is Bid.Regular) bid.tricks else 0
        } else {
            1
        }

        val trickWinner = if (isTrickComplete) TrickResolver.resolveWinner(gs.currentTrick, gs.jokerMode).player else null
        val prevTrick = _uiState.value.gameState.currentTrick
        if (gs.phase == GamePhase.PLAYING &&
            gs.roundNumber == _uiState.value.gameState.roundNumber &&
            gs.currentTrick.trickNumber == prevTrick.trickNumber &&
            gs.currentTrick.plays.size == prevTrick.plays.size + 1
        ) {
            maybeTriggerTableTalk(prevTrick, gs.currentTrick, gs)
        }

        _uiState.update {
            it.copy(
                currentScreen = AppScreen.TABLE,
                isOnlineMatch = true,
                mySeat = mySeat,
                gameState = gs,
                legalCards = legal,
                legalBids = legalBids,
                isBlindNilAvailable = isBlindNilAvail,
                hasRevealedHandForBidding = hasRevealed,
                areHumanCardsFaceUp = cardsFaceUp,
                suggestedBid = suggested,
                isHumanTurn = isHuman,
                isBotThinking = false,
                isTramAvailable = false, // Disabled in online multiplayer per fairness rules
                isTramAdvisoryVisible = table.isTramAdvisory,
                trickWinner = trickWinner,
                isSweeping = false,
                remainingTurnSeconds = table.remainingTurnSeconds,
                turnTimerTotalSeconds = table.turnTimerDurationSeconds,
                pausedForSeat = table.pausedForSeat,
                pausedReason = table.pausedReason,
                botTakeoverCountdownSeconds = table.botTakeoverCountdownSeconds,
                selectedCard = if (it.selectedCard !in myHand) null else it.selectedCard
            )
        }
    }

    /**
     * Saves the active in-progress match snapshot synchronously so OS background kills
     * or accidental closures mid-hand preserve the exact state.
     */
    fun saveActiveMatchIfInProgress() {
        val ui = _uiState.value
        val gs = engine.state
        val session = profileRepository.getActiveSession()
        val ownerId = (session as? ActiveSession.SignedIn)?.profile?.id

        if (gs.phase == GamePhase.GAME_OVER) {
            matchStateRepository.clearMatchForSession(session)
            return
        }

        val isInActiveMatch = ui.currentScreen == AppScreen.TABLE &&
            (gs.phase == GamePhase.BIDDING || gs.phase == GamePhase.PLAYING || gs.phase == GamePhase.ROUND_ENDED)
        if (!isInActiveMatch) return

        matchStateRepository.saveMatch(
            SavedMatchSnapshot(
                sessionOwnerId = ownerId,
                gameState = gs,
                hasRevealedHandForBidding = ui.hasRevealedHandForBidding,
                gameSpeedName = currentSpeed.name,
                matchNilAttempted = matchNilAttempted,
                matchNilMade = matchNilMade,
                matchMoonShots = matchMoonShots,
                matchTramClaims = matchTramClaims,
                matchBagsAccumulated = matchBagsAccumulated,
                lastCapturedRound = lastCapturedRound,
                matchRecorded = matchRecorded
            )
        )
    }

    /**
     * Restores an interrupted mid-hand match for the active session and re-enables
     * trick resolution, turn timers, and bot loops seamlessly.
     */
    fun resumeSavedMatch(): Boolean {
        val session = profileRepository.getActiveSession()
        val snapshot = matchStateRepository.loadMatchForSession(session) ?: return false

        botJob?.cancel()
        toastJob?.cancel()
        cancelTurnTimer()
        activeTurnKey = null

        val profileModel = (session as? ActiveSession.SignedIn)?.profile?.partnerModelForMode(snapshot.gameState.gameMode)
        val restoredState = snapshot.gameState.copy(partnerModel = profileModel)
        val restoredSpeed = runCatching { GameSpeed.valueOf(snapshot.gameSpeedName) }.getOrDefault(GameSpeed.SLOW)

        currentSpeed = restoredSpeed
        matchNilAttempted = snapshot.matchNilAttempted
        matchNilMade = snapshot.matchNilMade
        matchMoonShots = snapshot.matchMoonShots
        matchTramClaims = snapshot.matchTramClaims
        matchBagsAccumulated = snapshot.matchBagsAccumulated
        lastCapturedRound = snapshot.lastCapturedRound
        matchRecorded = snapshot.matchRecorded

        engine.restoreState(restoredState)
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.TABLE,
                hasRevealedHandForBidding = snapshot.hasRevealedHandForBidding,
                gameSpeed = restoredSpeed,
                resumableMatch = null,
                isBotThinking = false,
                trickWinner = null,
                isSweeping = false,
                toastMessage = null,
                authError = null
            )
        }
        syncState()
        triggerBotTurnsIfNeeded()
        return true
    }

    fun discardSavedMatch() {
        val session = profileRepository.getActiveSession()
        matchStateRepository.clearMatchForSession(session)
        _uiState.update { it.copy(resumableMatch = null) }
    }

    override fun onCleared() {
        saveActiveMatchIfInProgress()
        super.onCleared()
    }

    /**
     * Cancels active timers, bot turns, and toasts before returning to Lobby or exiting the app.
     */
    fun prepareCleanExit() {
        if (_uiState.value.isOnlineMatch || _uiState.value.onlineConnected) {
            onlineMatchClient.send(ClientWsMessage.LeaveRoom)
            onlineMatchClient.disconnect()
            pendingOnlineActions.clear()
        }
        botJob?.cancel()
        botJob = null
        toastJob?.cancel()
        toastJob = null
        cancelTurnTimer()
        activeTurnKey = null
        _uiState.update {
            it.copy(
                selectedCard = null,
                isBotThinking = false,
                toastMessage = null,
                remainingTurnSeconds = null,
                onlineConnected = false
            )
        }
    }

    private fun formatConnectionError(raw: String): String {
        val lower = raw.lowercase()
        return when {
            "nsposixerrordomain" in lower || "code=53" in lower || "connection abort" in lower || "econnaborted" in lower ->
                "Connection interrupted when switching apps. Tap Reconnect or Enter Friends Booth to rejoin."
            "timeout" in lower || "timed out" in lower ->
                "Server is waking up or timed out. Wait a moment and try again."
            "reset by peer" in lower || "broken pipe" in lower || "eof" in lower ->
                "Server connection dropped. Tap Reconnect to jump back in."
            "unable to resolve host" in lower || "unknownhost" in lower ->
                "No internet connection detected. Check Wi-Fi or cellular data."
            "401" in lower || "unauthorized" in lower ->
                "Booth session expired. Re-enter your display name to continue."
            else -> raw.take(140)
        }
    }

    fun clearAuthError() {
        _uiState.update { it.copy(authError = null) }
    }

    private fun currentSignedInPartnerModel(mode: GameMode = engine.state.gameMode): PartnerPlaystyleModel? =
        (profileRepository.getActiveSession() as? ActiveSession.SignedIn)?.profile?.partnerModelForMode(mode)

    fun createLocalProfile(username: String, pin: String = ""): Boolean {
        return when (val result = profileRepository.createLocalProfile(username, pin)) {
            is AuthResult.Success -> {
                val session = profileRepository.getActiveSession()
                engine.setPartnerModel(result.profile.partnerModelForMode(engine.state.gameMode))
                _uiState.update {
                    it.copy(
                        activeSession = session,
                        savedProfiles = profileRepository.listProfiles(),
                        resumableMatch = matchStateRepository.loadMatchForSession(session),
                        gameState = engine.state,
                        authError = null
                    )
                }
                true
            }
            is AuthResult.Failure -> {
                _uiState.update { it.copy(authError = result.reason) }
                false
            }
        }
    }

    fun signInWithProfile(profileId: String, pin: String = ""): Boolean {
        return when (val result = profileRepository.signInLocal(profileId, pin)) {
            is AuthResult.Success -> {
                val session = profileRepository.getActiveSession()
                engine.setPartnerModel(result.profile.partnerModelForMode(engine.state.gameMode))
                _uiState.update {
                    it.copy(
                        activeSession = session,
                        savedProfiles = profileRepository.listProfiles(),
                        resumableMatch = matchStateRepository.loadMatchForSession(session),
                        gameState = engine.state,
                        authError = null
                    )
                }
                true
            }
            is AuthResult.Failure -> {
                _uiState.update { it.copy(authError = result.reason) }
                false
            }
        }
    }

    fun playAsGuest(displayName: String) {
        val guest = profileRepository.playAsGuest(displayName)
        engine.setPartnerModel(null)
        _uiState.update {
            it.copy(
                activeSession = guest,
                savedProfiles = profileRepository.listProfiles(),
                resumableMatch = matchStateRepository.loadMatchForSession(guest),
                gameState = engine.state,
                authError = null
            )
        }
    }

    fun signOutToGuest() {
        saveActiveMatchIfInProgress()
        botJob?.cancel()
        cancelTurnTimer()
        val guest = profileRepository.signOutToGuest()
        engine.setPartnerModel(null)
        _uiState.update {
            it.copy(
                activeSession = guest,
                savedProfiles = profileRepository.listProfiles(),
                resumableMatch = matchStateRepository.loadMatchForSession(guest),
                gameState = engine.state,
                authError = null,
                currentScreen = AppScreen.LOBBY
            )
        }
    }

    fun deleteProfile(profileId: String, pin: String = ""): Boolean {
        val targetProfile = profileRepository.listProfiles().firstOrNull { it.id == profileId }
        val wasActive = (profileRepository.getActiveSession() as? ActiveSession.SignedIn)?.profile?.id == profileId
        val deleted = profileRepository.deleteProfile(profileId, pin)
        if (!deleted) {
            _uiState.update { it.copy(authError = "Profile not found.") }
            return false
        }
        if (targetProfile != null) {
            matchStateRepository.clearMatchForSession(ActiveSession.SignedIn(targetProfile))
        }
        val nextSession = profileRepository.getActiveSession()
        engine.setPartnerModel(currentSignedInPartnerModel())
        if (wasActive && _uiState.value.currentScreen == AppScreen.TABLE) {
            botJob?.cancel()
            toastJob?.cancel()
            cancelTurnTimer()
            activeTurnKey = null
        }
        _uiState.update {
            it.copy(
                activeSession = nextSession,
                savedProfiles = profileRepository.listProfiles(),
                resumableMatch = matchStateRepository.loadMatchForSession(nextSession),
                gameState = engine.state,
                authError = null,
                isBotThinking = if (wasActive) false else it.isBotThinking,
                currentScreen = if (wasActive && it.currentScreen == AppScreen.TABLE) AppScreen.LOBBY else it.currentScreen
            )
        }
        return true
    }

    fun startMatchFromLobby(
        gameMode: GameMode = _uiState.value.gameState.gameMode,
        aiDifficulty: AiDifficulty = _uiState.value.gameState.aiDifficulty
    ) {
        _uiState.update { it.copy(currentScreen = AppScreen.TABLE, authError = null) }
        startNewGame(gameMode = gameMode, aiDifficulty = aiDifficulty)
    }

    // --- Game Lifecycle ---

    fun startNewGame(
        gameMode: GameMode = _uiState.value.gameState.gameMode,
        aiDifficulty: AiDifficulty = _uiState.value.gameState.aiDifficulty
    ) {
        botJob?.cancel()
        toastJob?.cancel()
        cancelTurnTimer()
        activeTurnKey = null
        resetMatchStats()
        _uiState.update { it.copy(hasRevealedHandForBidding = false, toastMessage = null) }
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.TABLE,
                isOnlineMatch = false,
                mySeat = PlayerPosition.SOUTH,
                hasRevealedHandForBidding = false,
                toastMessage = null
            )
        }
        val session = profileRepository.getActiveSession()
        val humanName = session.displayName
        val partnerModel = (session as? ActiveSession.SignedIn)?.profile?.partnerModelForMode(gameMode)
        engine.startNewGame(
            gameMode = gameMode,
            aiDifficulty = aiDifficulty,
            humanName = humanName,
            partnerModel = partnerModel
        )
        soundManager?.playShuffle()
        syncState()
        playShuffleThenContinue { triggerBotTurnsIfNeeded() }
    }

    /**
     * Starts a fresh Round 1 match preserving current table rules and bot/player names.
     */
    fun rematch() {
        if (_uiState.value.isOnlineMatch) {
            onlineMatchClient.send(ClientWsMessage.Rematch)
            return
        }
        botJob?.cancel()
        toastJob?.cancel()
        cancelTurnTimer()
        activeTurnKey = null
        resetMatchStats()
        _uiState.update { it.copy(hasRevealedHandForBidding = false, toastMessage = null) }
        engine.rematch()
        soundManager?.playShuffle()
        syncState()
        playShuffleThenContinue { triggerBotTurnsIfNeeded() }
    }

    fun startNewRound() {
        if (_uiState.value.isOnlineMatch) {
            onlineMatchClient.send(ClientWsMessage.NextRound)
            return
        }
        botJob?.cancel()
        cancelTurnTimer()
        _uiState.update { it.copy(hasRevealedHandForBidding = false) }
        engine.startNewRound()
        soundManager?.playShuffle()
        syncState()
        playShuffleThenContinue { triggerBotTurnsIfNeeded() }
    }

    private fun playShuffleThenContinue(onFinished: () -> Unit) {
        shuffleJob?.cancel()
        if (currentSpeed == GameSpeed.INSTANT) {
            _uiState.update { it.copy(isShuffling = false) }
            onFinished()
            return
        }
        _uiState.update { it.copy(isShuffling = true) }
        shuffleJob = viewModelScope.launch {
            // 3.7s full 4-phase shuffle (spread -> riffle -> bridge -> waterfall)
            delay(1000L)
            soundManager?.playShuffle()
            delay(1700L)
            soundManager?.playSlide()
            delay((DECK_SHUFFLE_DURATION_MS - 2700).coerceAtLeast(300).toLong())
            _uiState.update { it.copy(isShuffling = false) }
            onFinished()
        }
    }

    fun revealHandForBidding() {
        _uiState.update { it.copy(hasRevealedHandForBidding = true) }
        soundManager?.playSlide()
        if (_uiState.value.isOnlineMatch) {
            _uiState.update {
                it.copy(
                    areHumanCardsFaceUp = true,
                    isBlindNilAvailable = false,
                    legalBids = it.legalBids.filterNot { bid -> bid is Bid.BlindNil }
                )
            }
        } else {
            syncState()
        }
    }

    fun setGameSpeed(speed: GameSpeed) {
        currentSpeed = speed
        _uiState.update { it.copy(gameSpeed = speed) }
        persistPreferences()
    }

    fun setTableTheme(theme: TableTheme) {
        _uiState.update { it.copy(tableTheme = theme) }
        persistPreferences()
    }

    fun setGameMode(mode: GameMode) {
        engine.setGameMode(mode)
        engine.setPartnerModel(currentSignedInPartnerModel(mode))
        syncState()
        persistPreferences()
    }

    fun setJokerMode(jokerMode: JokerMode) {
        engine.setJokerMode(jokerMode)
        syncState()
        persistPreferences()
    }

    fun setCutthroatBagLimit(bagLimit: Int) {
        engine.setCutthroatBagLimit(bagLimit)
        syncState()
        persistPreferences()
    }

    fun setAiDifficulty(difficulty: AiDifficulty) {
        engine.setAiDifficulty(difficulty)
        syncState()
        persistPreferences()
    }

    fun setTargetWinningScore(score: Int) {
        engine.setTargetWinningScore(score)
        syncState()
        persistPreferences()
    }

    fun setMatchPlayMode(playMode: MatchPlayMode) {
        engine.setMatchPlayMode(playMode)
        activeTurnKey = null
        syncState()
    }

    fun setTurnTimerEnabledInSolo(enabled: Boolean) {
        engine.setTurnTimerEnabledInSolo(enabled)
        activeTurnKey = null
        syncState()
        persistPreferences()
    }

    fun setTurnTimerDuration(seconds: Int) {
        engine.setTurnTimerDurationSeconds(seconds)
        activeTurnKey = null
        syncState()
        persistPreferences()
    }

    fun toggleMute(): Boolean {
        val newMuted = !(soundManager?.isMuted ?: false)
        soundManager?.isMuted = newMuted
        _uiState.update { it.copy(isMuted = newMuted) }
        persistPreferences()
        return newMuted
    }

    fun onBidSelected(bid: Bid) {
        val state = _uiState.value.gameState
        val seat = _uiState.value.mySeat
        if (state.phase != GamePhase.BIDDING || state.currentTurn != seat) return

        if (_uiState.value.isOnlineMatch) {
            onlineMatchClient.send(
                ClientWsMessage.SubmitBid(
                    stateSeq = lastOnlineStateSeq,
                    moveId = UUID.randomUUID().toString(),
                    bid = WireBid.from(bid)
                )
            )
            soundManager?.playSlide()
            return
        }

        cancelTurnTimer()
        engine.submitBid(PlayerPosition.SOUTH, bid)
        soundManager?.playSlide()
        syncState()
        triggerBotTurnsIfNeeded()
    }

    fun onCardClicked(card: Card) {
        val state = _uiState.value.gameState
        val seat = _uiState.value.mySeat
        if (state.phase != GamePhase.PLAYING) return
        if (state.currentTurn != seat) return

        val legal = _uiState.value.legalCards
        if (card !in legal) {
            showIllegalPlayToast(state, card)
            return
        }

        if (state.currentTrick.isComplete) return

        if (_uiState.value.selectedCard == card) {
            _uiState.update { it.copy(selectedCard = null) }
            playHumanCard(state, card)
        } else {
            _uiState.update { it.copy(selectedCard = card) }
            soundManager?.playSlide()
        }
    }

    /**
     * Plays a legal card directly (e.g. from an upward drag gesture) without requiring two taps.
     */
    fun playCardDirectly(card: Card) {
        val state = _uiState.value.gameState
        val seat = _uiState.value.mySeat
        if (state.phase != GamePhase.PLAYING) return
        if (state.currentTurn != seat) return
        if (state.currentTrick.isComplete) return

        val legal = _uiState.value.legalCards
        if (card !in legal) {
            showIllegalPlayToast(state, card)
            return
        }

        _uiState.update { it.copy(selectedCard = null) }
        playHumanCard(state, card)
    }

    private fun playHumanCard(state: SpadesGameState, card: Card) {
        if (_uiState.value.isOnlineMatch) {
            onlineMatchClient.send(
                ClientWsMessage.PlayCard(
                    stateSeq = lastOnlineStateSeq,
                    moveId = UUID.randomUUID().toString(),
                    card = WireCard.from(card)
                )
            )
            soundManager?.playCard()
            return
        }

        cancelTurnTimer()
        val prevTrick = state.currentTrick
        val wasBroken = state.spadesBroken
        engine.playCard(PlayerPosition.SOUTH, card, autoResolveTrick = false)
        soundManager?.playCard()
        if (!wasBroken && engine.state.spadesBroken) {
            soundManager?.playSpadesBroken()
        }
        maybeTriggerTableTalk(prevTrick, engine.state.currentTrick, engine.state)
        syncState()
        triggerBotTurnsIfNeeded()
    }

    private fun showIllegalPlayToast(state: SpadesGameState, card: Card) {
        val leadSuit = state.currentTrick.leadSuit
        val myHand = state.hands[_uiState.value.mySeat] ?: state.humanHand
        val msg = when {
            leadSuit != null && myHand.any { it.suit == leadSuit } ->
                "You must follow suit with a ${leadSuit.symbol}!"
            card.isSpade && !state.spadesBroken ->
                "Spades have not been broken yet!"
            else ->
                "Illegal play!"
        }
        showToast(msg)
    }

    fun claimTram() {
        val state = _uiState.value.gameState
        if (state.matchPlayMode.isMultiplayer) {
            showToast("TRAM is only available in single-player mode!")
            return
        }
        if (state.currentTrick.isComplete) return
        if (!TramCalculator.canClaimTram(state, Team.NORTH_SOUTH)) {
            showToast("TRAM conditions not met!")
            return
        }

        botJob?.cancel()
        cancelTurnTimer()
        val success = engine.claimTram(Team.NORTH_SOUTH)
        if (success) {
            matchTramClaims++
            showToast("⭐ The Rest Are Mine! (+Tricks Claimed) ⭐")
            syncState()
        }
    }

    fun clearToast() {
        toastJob?.cancel()
        _uiState.update { it.copy(toastMessage = null) }
    }

    private fun showToast(message: String) {
        toastJob?.cancel()
        _uiState.update { it.copy(toastMessage = message) }
        toastJob = viewModelScope.launch {
            delay(2400)
            _uiState.update { if (it.toastMessage == message) it.copy(toastMessage = null) else it }
        }
    }

    private fun maybeTriggerTableTalk(
        previousTrick: com.spades.game.core.model.Trick,
        newTrick: com.spades.game.core.model.Trick,
        gs: SpadesGameState
    ) {
        if (newTrick.plays.size != previousTrick.plays.size + 1) return
        val latestPlay = newTrick.plays.lastOrNull() ?: return
        val event = TableTalkDetector.pickEvent(
            previousTrick = previousTrick,
            newTrick = newTrick,
            playedCard = latestPlay.card,
            player = latestPlay.player,
            jokerMode = gs.jokerMode,
            isCutthroat = gs.isCutthroat
        ) ?: return
        soundManager?.speakTableTalk(event.line, gs.badgeNameFor(event.speaker))
        tableTalkJob?.cancel()
        _uiState.update { it.copy(tableTalkEvent = event) }
        tableTalkJob = viewModelScope.launch {
            delay(2800L)
            _uiState.update { if (it.tableTalkEvent == event) it.copy(tableTalkEvent = null) else it }
        }
    }

    private fun resetMatchStats() {
        matchNilAttempted = 0
        matchNilMade = 0
        matchMoonShots = 0
        matchTramClaims = 0
        matchBagsAccumulated = 0
        lastCapturedRound = 0
        matchRecorded = false
    }

    private fun captureRoundStatsAndRecordMatchIfOver(gs: SpadesGameState) {
        if ((gs.phase == GamePhase.ROUND_ENDED || gs.phase == GamePhase.GAME_OVER) &&
            gs.roundNumber > lastCapturedRound
        ) {
            lastCapturedRound = gs.roundNumber
            val southBid = gs.bids[PlayerPosition.SOUTH]
            val southTricks = gs.tricksWon[PlayerPosition.SOUTH] ?: 0
            val isNilBid = southBid is Bid.Nil || southBid is Bid.BlindNil
            if (isNilBid) {
                matchNilAttempted++
                if (southTricks == 0) {
                    matchNilMade++
                }
            }
            val nsSummary = gs.roundSummary?.get(Team.NORTH_SOUTH)
            val southCutthroatSummary = gs.cutthroatRoundSummary?.get(PlayerPosition.SOUTH)
            if (nsSummary != null) {
                if (nsSummary.contractBid == 13 && nsSummary.contractPoints > 0) {
                    matchMoonShots++
                }
                matchBagsAccumulated += nsSummary.bagPoints
            } else if (southCutthroatSummary != null) {
                if (southCutthroatSummary.contractBid == 13 && southCutthroatSummary.contractPoints > 0) {
                    matchMoonShots++
                }
                matchBagsAccumulated += southCutthroatSummary.bagPoints
            }

            // Update signed-in profile's per-mode adaptive AI model after every completed round (partnership modes)
            if (!gs.isCutthroat) {
                val southLeads = gs.completedTricks.mapNotNull { trick ->
                    trick.plays.firstOrNull()?.takeIf { it.player == PlayerPosition.SOUTH }?.card
                }
                val aggressiveLeads = southLeads.count { it.isSpade || it.rank.value >= Rank.QUEEN.value }
                val spadeLeads = southLeads.count { it.isSpade }

                var cutOpportunities = 0
                var spadeCuts = 0
                var discardOpportunities = 0
                var highDiscards = 0
                for (trick in gs.completedTricks) {
                    val leadSuit = trick.leadSuit ?: continue
                    val southPlay = trick.plays.firstOrNull { it.player == PlayerPosition.SOUTH } ?: continue
                    val playIdx = trick.plays.indexOfFirst { it.player == PlayerPosition.SOUTH }
                    if (playIdx > 0 && !leadSuit.isSpade && southPlay.card.suit != leadSuit) {
                        cutOpportunities++
                        if (southPlay.card.isSpade) {
                            spadeCuts++
                        } else {
                            discardOpportunities++
                            if (southPlay.card.rank.value >= Rank.TEN.value) {
                                highDiscards++
                            }
                        }
                    }
                }

                val updatedProfile = profileRepository.updatePartnerModel(
                    PartnerRoundObservation(
                        regularBid = (southBid as? Bid.Regular)?.tricks,
                        tricksWon = southTricks,
                        bidNil = isNilBid,
                        nilFailed = isNilBid && southTricks > 0,
                        totalLeads = southLeads.size,
                        aggressiveLeads = aggressiveLeads,
                        spadeLeads = spadeLeads,
                        cutOpportunities = cutOpportunities,
                        spadeCuts = spadeCuts,
                        discardOpportunities = discardOpportunities,
                        highDiscards = highDiscards
                    ),
                    mode = gs.gameMode
                )
                if (updatedProfile != null) {
                    engine.setPartnerModel(updatedProfile.partnerModelForMode(gs.gameMode))
                }
            }
        }

        if (gs.phase == GamePhase.GAME_OVER && !matchRecorded) {
            matchRecorded = true
            val playerScore = if (gs.isCutthroat) {
                gs.playerScores[PlayerPosition.SOUTH] ?: 0
            } else {
                gs.teamScores[Team.NORTH_SOUTH] ?: 0
            }
            val won = if (gs.isCutthroat) {
                gs.winningPlayer == PlayerPosition.SOUTH
            } else {
                gs.winningTeam == Team.NORTH_SOUTH
            }
            val updatedAfterMatch = profileRepository.recordMatchResult(
                MatchResultRecord(
                    won = won,
                    teamScore = playerScore,
                    roundsPlayed = gs.roundNumber,
                    nilAttempted = matchNilAttempted,
                    nilMade = matchNilMade,
                    moonShotsMade = matchMoonShots,
                    tramClaims = matchTramClaims,
                    bagsAccumulated = matchBagsAccumulated,
                    mode = gs.gameMode
                )
            )
            if (updatedAfterMatch != null) {
                engine.setPartnerModel(updatedAfterMatch.partnerModelForMode(gs.gameMode))
            }
        }
    }

    private fun syncState() {
        val gs = engine.state
        captureRoundStatsAndRecordMatchIfOver(gs)

        val isTrickComplete = gs.currentTrick.isComplete
        val isHuman = gs.currentTurn == PlayerPosition.SOUTH && !isTrickComplete
        val hand = gs.humanHand

        val legal = if (gs.phase == GamePhase.PLAYING && isHuman) {
            LegalPlayValidator.getLegalCards(hand, gs.currentTrick, gs.spadesBroken)
        } else {
            emptyList()
        }

        val blindNilEligible = (gs.gameMode == GameMode.STANDARD || gs.gameMode == GameMode.CUTTHROAT) &&
            if (gs.isCutthroat) {
                ScoreCalculator.isCutthroatBlindNilAllowed(gs.playerScores, PlayerPosition.SOUTH, gs.roundNumber)
            } else {
                ScoreCalculator.isBlindNilAllowed(gs.teamScores, Team.NORTH_SOUTH, gs.roundNumber)
            }
        val hasRevealed = _uiState.value.hasRevealedHandForBidding
        val isBlindNilAvail = blindNilEligible && !hasRevealed
        val southAlreadyBid = gs.bids.containsKey(PlayerPosition.SOUTH)
        val cardsFaceUp = !(gs.phase == GamePhase.BIDDING && blindNilEligible && !southAlreadyBid && !hasRevealed)

        val legalBids = if (gs.phase == GamePhase.BIDDING && isHuman) {
            val baseLegal = BiddingRulesValidator.getLegalBids(
                hand = hand,
                player = PlayerPosition.SOUTH,
                existingBids = gs.bids,
                gameMode = gs.gameMode,
                teamScores = gs.teamScores,
                roundNumber = gs.roundNumber,
                playerScores = gs.playerScores
            )
            if (isBlindNilAvail) baseLegal else baseLegal.filterNot { it is Bid.BlindNil }
        } else {
            emptyList()
        }

        val suggested = if (gs.phase == GamePhase.BIDDING && isHuman) {
            val bid = ai.decideBid(hand, PlayerPosition.SOUTH, gs.bids, gs.gameMode, jokerMode = gs.jokerMode)
            if (bid is Bid.Regular) bid.tricks else 0
        } else {
            1
        }

        val canTram = !isTrickComplete && TramCalculator.canClaimTram(gs, Team.NORTH_SOUTH)
        val showTramAdvisory = !isTrickComplete &&
            gs.matchPlayMode.isMultiplayer &&
            TramCalculator.hasGuaranteedRest(gs, Team.NORTH_SOUTH)

        _uiState.update {
            it.copy(
                activeSession = profileRepository.getActiveSession(),
                savedProfiles = profileRepository.listProfiles(),
                gameState = gs,
                legalCards = legal,
                legalBids = legalBids,
                isBlindNilAvailable = isBlindNilAvail,
                areHumanCardsFaceUp = cardsFaceUp,
                suggestedBid = suggested,
                isHumanTurn = isHuman,
                isTramAvailable = canTram,
                isTramAdvisoryVisible = showTramAdvisory,
                turnTimerTotalSeconds = gs.activeTurnTimerSeconds,
                selectedCard = if (it.selectedCard !in hand) null else it.selectedCard
            )
        }

        saveActiveMatchIfInProgress()
        updateTurnTimer(gs, isHuman)
    }

    internal fun setGameStateForTesting(state: SpadesGameState) {
        engine.restoreState(state)
        syncState()
    }

    private fun updateTurnTimer(gs: SpadesGameState, isHuman: Boolean) {
        val inTable = _uiState.value.currentScreen == AppScreen.TABLE
        val awaitingTurnAction = inTable && isHuman &&
            (gs.phase == GamePhase.BIDDING || gs.phase == GamePhase.PLAYING)

        if (!gs.isTurnTimerEffective || !awaitingTurnAction) {
            cancelTurnTimer()
            return
        }

        val activeDuration = gs.activeTurnTimerSeconds
        val turnKey = "${gs.roundNumber}-${gs.phase}-${gs.currentTurn}-${gs.currentTrick.trickNumber}-${gs.bids.size}-${gs.currentTrick.plays.size}-$activeDuration"
        if (turnKey != activeTurnKey || turnTimerJob?.isActive != true) {
            startTurnCountdown(turnKey, activeDuration)
        }
    }

    private fun startTurnCountdown(turnKey: String, totalSeconds: Int) {
        turnTimerJob?.cancel()
        activeTurnKey = turnKey
        _uiState.update {
            it.copy(
                remainingTurnSeconds = totalSeconds,
                turnTimerTotalSeconds = totalSeconds
            )
        }
        turnTimerJob = viewModelScope.launch {
            for (sec in (totalSeconds - 1) downTo 0) {
                delay(1000L)
                _uiState.update { it.copy(remainingTurnSeconds = sec) }
            }
            handleTurnTimeout()
        }
    }

    private fun cancelTurnTimer() {
        turnTimerJob?.cancel()
        turnTimerJob = null
        activeTurnKey = null
        if (_uiState.value.remainingTurnSeconds != null) {
            _uiState.update { it.copy(remainingTurnSeconds = null) }
        }
    }

    private fun handleTurnTimeout() {
        val ui = _uiState.value
        val gs = ui.gameState
        if (ui.currentScreen != AppScreen.TABLE || !gs.isTurnTimerEffective) return
        if (gs.currentTurn != PlayerPosition.SOUTH || gs.currentTrick.isComplete) return

        when (gs.phase) {
            GamePhase.BIDDING -> {
                _uiState.update { it.copy(hasRevealedHandForBidding = true) }
                val suggested = if (ui.suggestedBid == 0) Bid.Nil else Bid.Regular(ui.suggestedBid.coerceIn(1, 13))
                val autoBid = if (ui.legalBids.isEmpty() || suggested in ui.legalBids) {
                    suggested
                } else {
                    ui.legalBids.first()
                }
                showToast("⏱ Time expired — auto-bid submitted")
                onBidSelected(autoBid)
            }
            GamePhase.PLAYING -> {
                val legal = ui.legalCards
                if (legal.isEmpty()) return
                val context = AiPlayContext(
                    myPosition = PlayerPosition.SOUTH,
                    bids = gs.bids,
                    tricksWon = gs.tricksWon,
                    spadesBroken = gs.spadesBroken,
                    completedTricks = gs.completedTricks,
                    gameMode = gs.gameMode,
                    difficulty = gs.aiDifficulty,
                    jokerMode = gs.jokerMode
                )
                val autoCard = ai.selectPlay(gs.humanHand, gs.currentTrick, legal, context)
                _uiState.update { it.copy(selectedCard = null) }
                showToast("⏱ Time expired — auto-played $autoCard")
                playHumanCard(gs, autoCard)
            }
            else -> Unit
        }
    }

    private fun triggerBotTurnsIfNeeded() {
        botJob?.cancel()
        botJob = viewModelScope.launch {
            while (true) {
                val gs = engine.state
                if (gs.phase != GamePhase.BIDDING && gs.phase != GamePhase.PLAYING) break

                if (gs.currentTrick.isComplete) {
                    handleCompletedTrickInCoroutine()
                    continue
                }

                if (gs.currentTurn == PlayerPosition.SOUTH) {
                    _uiState.update { it.copy(isBotThinking = false) }
                    break
                }

                _uiState.update { it.copy(isBotThinking = true) }
                if (currentSpeed.delayMs > 0) {
                    delay(currentSpeed.delayMs)
                }

                val prevTrick = engine.state.currentTrick
                val didPlay = engine.playBotTurn(autoResolveTrick = false)
                if (didPlay && engine.state.currentTrick.trickNumber == prevTrick.trickNumber &&
                    engine.state.currentTrick.plays.size == prevTrick.plays.size + 1
                ) {
                    maybeTriggerTableTalk(prevTrick, engine.state.currentTrick, engine.state)
                }
                syncState()

                if (engine.state.currentTrick.isComplete) {
                    handleCompletedTrickInCoroutine()
                    continue
                }

                if (!didPlay) break
            }
            _uiState.update { it.copy(isBotThinking = false) }
        }
    }

    private suspend fun handleCompletedTrickInCoroutine() {
        val completedTrick = engine.state.currentTrick
        if (!completedTrick.isComplete) return

        val winningPlay = TrickResolver.resolveWinner(completedTrick, engine.state.jokerMode)
        val winner = winningPlay.player
        soundManager?.playTrickClear()

        _uiState.update {
            it.copy(
                trickWinner = winner,
                isSweeping = false,
                isBotThinking = false,
                isHumanTurn = false,
                legalCards = emptyList()
            )
        }

        val dwellMs = when (currentSpeed) {
            GameSpeed.VERY_SLOW -> 1300L
            GameSpeed.SLOW -> 800L
            GameSpeed.NORMAL -> 450L
            GameSpeed.INSTANT -> 0L
        }
        if (dwellMs > 0) delay(dwellMs)

        val sweepMs = when (currentSpeed) {
            GameSpeed.VERY_SLOW -> 600L
            GameSpeed.SLOW -> 400L
            GameSpeed.NORMAL -> 250L
            GameSpeed.INSTANT -> 0L
        }
        if (sweepMs > 0) {
            _uiState.update { it.copy(isSweeping = true) }
            delay(sweepMs)
        }

        engine.resolveCompletedTrick()
        _uiState.update {
            it.copy(
                trickWinner = null,
                isSweeping = false
            )
        }
        syncState()
    }

    /**
     * Factory for constructing [SpadesGameViewModel] with Android dependencies in MainActivity.
     */
    class Factory(
        private val soundManager: SoundManager?,
        private val profileRepository: ProfileRepository,
        private val matchStateRepository: MatchStateRepository = InMemoryMatchStateRepository(),
        private val userPreferencesRepository: UserPreferencesRepository = InMemoryUserPreferencesRepository(),
        private val onlineMatchClient: OnlineMatchClient = OkHttpOnlineMatchClient(),
        private val onlineCredentialStore: OnlineCredentialStore = InMemoryOnlineCredentialStore(),
        private val initialScreen: AppScreen = AppScreen.WELCOME
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SpadesGameViewModel(
                soundManager = soundManager,
                profileRepository = profileRepository,
                matchStateRepository = matchStateRepository,
                userPreferencesRepository = userPreferencesRepository,
                onlineMatchClient = onlineMatchClient,
                onlineCredentialStore = onlineCredentialStore,
                initialScreen = initialScreen
            ) as T
        }
    }
}
