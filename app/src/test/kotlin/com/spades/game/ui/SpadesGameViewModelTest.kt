package com.spades.game.ui

import com.spades.game.core.ai.AiDifficulty
import com.spades.game.core.model.Bid
import com.spades.game.core.model.BotNameProvider
import com.spades.game.core.model.Card
import com.spades.game.core.model.GameMode
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Rank
import com.spades.game.core.model.Suit
import com.spades.game.core.model.Team
import com.spades.game.core.network.BoothAuthRequest
import com.spades.game.core.network.BoothAuthResponse
import com.spades.game.core.network.ClientWsMessage
import com.spades.game.core.network.DisconnectPolicy
import com.spades.game.core.network.RoomHouseRules
import com.spades.game.core.network.SanitizedTableState
import com.spades.game.core.network.WireCard
import com.spades.game.core.network.WireTrick
import com.spades.game.core.profile.ActiveSession
import com.spades.game.core.profile.AuthProvider
import com.spades.game.core.profile.InMemoryProfileRepository
import com.spades.game.core.state.GamePhase
import com.spades.game.core.state.InMemoryMatchStateRepository
import com.spades.game.core.state.MatchPlayMode
import com.spades.game.data.InMemoryOnlineCredentialStore
import com.spades.game.network.OnlineMatchClient
import com.spades.game.network.OnlineSocketEvent
import com.spades.game.ui.viewmodel.AppScreen
import com.spades.game.ui.viewmodel.GameSpeed
import com.spades.game.ui.viewmodel.SpadesGameViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SpadesGameViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialState_hasHumanHandAndZeroScores() = runTest {
        val viewModel = SpadesGameViewModel(defaultSpeed = GameSpeed.INSTANT)
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(13, state.gameState.humanHand.size)
        assertEquals(0, state.gameState.teamScores[Team.NORTH_SOUTH])
        assertEquals(0, state.gameState.teamScores[Team.EAST_WEST])
    }

    @Test
    fun setGameSpeed_updatesUiState() = runTest {
        val viewModel = SpadesGameViewModel(defaultSpeed = GameSpeed.SLOW)
        assertEquals(GameSpeed.SLOW, viewModel.uiState.value.gameSpeed)

        viewModel.setGameSpeed(GameSpeed.NORMAL)
        assertEquals(GameSpeed.NORMAL, viewModel.uiState.value.gameSpeed)

        viewModel.setGameSpeed(GameSpeed.INSTANT)
        assertEquals(GameSpeed.INSTANT, viewModel.uiState.value.gameSpeed)

        viewModel.setGameSpeed(GameSpeed.SLOW)
        assertEquals(GameSpeed.SLOW, viewModel.uiState.value.gameSpeed)
    }

    @Test
    fun dragToPlay_playsCardDirectlyInOneMotion() = runTest {
        val viewModel = SpadesGameViewModel(defaultSpeed = GameSpeed.INSTANT)
        testDispatcher.scheduler.advanceUntilIdle()

        while (viewModel.uiState.value.gameState.phase == GamePhase.BIDDING) {
            if (viewModel.uiState.value.gameState.currentTurn == PlayerPosition.SOUTH) {
                viewModel.onBidSelected(Bid.Regular(3))
            }
            testDispatcher.scheduler.advanceUntilIdle()
        }

        while (viewModel.uiState.value.gameState.phase == GamePhase.PLAYING &&
            viewModel.uiState.value.gameState.currentTurn != PlayerPosition.SOUTH
        ) {
            testDispatcher.scheduler.advanceUntilIdle()
        }

        val state = viewModel.uiState.value
        if (state.gameState.phase == GamePhase.PLAYING && state.isHumanTurn) {
            val legalCard = state.legalCards.first()
            val initialCount = state.gameState.humanHand.size

            viewModel.playCardDirectly(legalCard)
            testDispatcher.scheduler.advanceUntilIdle()

            val updatedHand = viewModel.uiState.value.gameState.humanHand
            assertEquals(initialCount - 1, updatedHand.size)
            assertTrue(!updatedHand.contains(legalCard))
        }
    }

    @Test
    fun humanBidding_registersBid() = runTest {
        val viewModel = SpadesGameViewModel(defaultSpeed = GameSpeed.INSTANT)
        testDispatcher.scheduler.advanceUntilIdle()

        // Wait until it is South's turn to bid
        if (viewModel.uiState.value.gameState.phase == GamePhase.BIDDING &&
            viewModel.uiState.value.gameState.currentTurn == PlayerPosition.SOUTH
        ) {
            viewModel.onBidSelected(Bid.Regular(4))
            testDispatcher.scheduler.advanceUntilIdle()

            val registeredBid = viewModel.uiState.value.gameState.bids[PlayerPosition.SOUTH]
            assertEquals(Bid.Regular(4), registeredBid)
        }
    }

    @Test
    fun tapToPlay_firstTapSelects_secondTapPlays() = runTest {
        val viewModel = SpadesGameViewModel(defaultSpeed = GameSpeed.INSTANT)
        testDispatcher.scheduler.advanceUntilIdle()

        // Fast-forward bidding if needed
        while (viewModel.uiState.value.gameState.phase == GamePhase.BIDDING) {
            if (viewModel.uiState.value.gameState.currentTurn == PlayerPosition.SOUTH) {
                viewModel.onBidSelected(Bid.Regular(3))
            }
            testDispatcher.scheduler.advanceUntilIdle()
        }

        // Fast forward to South's turn in playing phase
        while (viewModel.uiState.value.gameState.phase == GamePhase.PLAYING &&
            viewModel.uiState.value.gameState.currentTurn != PlayerPosition.SOUTH
        ) {
            testDispatcher.scheduler.advanceUntilIdle()
        }

        val state = viewModel.uiState.value
        if (state.gameState.phase == GamePhase.PLAYING && state.isHumanTurn) {
            val legalCard = state.legalCards.first()

            // First tap: Selects
            viewModel.onCardClicked(legalCard)
            assertEquals(legalCard, viewModel.uiState.value.selectedCard)

            // Second tap: Plays
            val initialHandSize = state.gameState.humanHand.size
            viewModel.onCardClicked(legalCard)
            testDispatcher.scheduler.advanceUntilIdle()

            val updatedHand = viewModel.uiState.value.gameState.humanHand
            assertEquals(initialHandSize - 1, updatedHand.size)
            assertTrue("Played card should no longer be in hand", !updatedHand.contains(legalCard))
        }
    }

    @Test
    fun defaultConstructor_hasSlowSpeed() = runTest {
        val viewModel = SpadesGameViewModel()
        assertEquals(GameSpeed.SLOW, viewModel.uiState.value.gameSpeed)
        assertEquals("0.3x", viewModel.uiState.value.gameSpeed.label)
        assertEquals(1600L, viewModel.uiState.value.gameSpeed.delayMs)
    }

    @Test
    fun welcomeLobbyFlow_assignsGuestAndBotNamesAndSupportsPinProfile() = runTest {
        val repo = InMemoryProfileRepository()
        val viewModel = SpadesGameViewModel(
            defaultSpeed = GameSpeed.INSTANT,
            profileRepository = repo,
            initialScreen = AppScreen.WELCOME
        )
        assertEquals(AppScreen.WELCOME, viewModel.uiState.value.currentScreen)

        viewModel.onWelcomeFinished()
        assertEquals(AppScreen.LOBBY, viewModel.uiState.value.currentScreen)

        // Guest flow
        viewModel.playAsGuest("Duke")
        viewModel.startMatchFromLobby(GameMode.STANDARD, AiDifficulty.MEDIUM)
        testDispatcher.scheduler.advanceUntilIdle()

        var state = viewModel.uiState.value
        assertEquals(AppScreen.TABLE, state.currentScreen)
        assertEquals("Duke", state.gameState.rawNameFor(PlayerPosition.SOUTH))
        assertTrue(state.gameState.rawNameFor(PlayerPosition.NORTH) in BotNameProvider.BOT_NAMES)
        assertEquals(state.gameState.rawNameFor(PlayerPosition.NORTH), state.gameState.badgeNameFor(PlayerPosition.NORTH))
        assertEquals(state.gameState.rawNameFor(PlayerPosition.WEST), state.gameState.badgeNameFor(PlayerPosition.WEST))
        assertEquals(state.gameState.rawNameFor(PlayerPosition.EAST), state.gameState.badgeNameFor(PlayerPosition.EAST))

        // Profile creation + PIN sign-in flow
        viewModel.openLobby()
        assertEquals(AppScreen.LOBBY, viewModel.uiState.value.currentScreen)
        assertTrue(viewModel.createLocalProfile("Hollahard", "1357"))
        assertTrue(viewModel.uiState.value.activeSession is ActiveSession.SignedIn)

        viewModel.startMatchFromLobby(GameMode.MIRROR, AiDifficulty.HARD)
        testDispatcher.scheduler.advanceUntilIdle()
        state = viewModel.uiState.value
        assertEquals("Hollahard", state.gameState.rawNameFor(PlayerPosition.SOUTH))
        assertEquals(GameMode.MIRROR, state.gameState.gameMode)
    }

    @Test
    fun turnTimer_optionalInSolo_autoOnInMultiplayer_andAutoBidsOnExpiry() = runTest {
        val viewModel = SpadesGameViewModel(defaultSpeed = GameSpeed.INSTANT)
        testDispatcher.scheduler.advanceUntilIdle()

        // Default in SOLO_AI: OFF
        assertFalse(viewModel.uiState.value.gameState.isTurnTimerEffective)
        assertNull(viewModel.uiState.value.remainingTurnSeconds)

        // Enabling solo timer pops up 33s countdown during bidding on South's turn
        viewModel.setTurnTimerEnabledInSolo(true)
        testDispatcher.scheduler.runCurrent()
        assertEquals(33, viewModel.uiState.value.remainingTurnSeconds)

        // Advance 5 seconds -> 28 seconds remaining
        testDispatcher.scheduler.advanceTimeBy(5_000L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(28, viewModel.uiState.value.remainingTurnSeconds)

        // Disable solo timer before advancing remaining time so we test multiplayer auto-enable next
        viewModel.setTurnTimerEnabledInSolo(false)
        testDispatcher.scheduler.runCurrent()
        assertNull(viewModel.uiState.value.remainingTurnSeconds)

        // Switching to ONLINE_MULTIPLAYER forces timer ON automatically (33s for bidding) and auto-bids on expiry
        viewModel.setMatchPlayMode(MatchPlayMode.ONLINE_MULTIPLAYER)
        testDispatcher.scheduler.runCurrent()
        assertTrue(viewModel.uiState.value.gameState.isTurnTimerEffective)
        assertEquals(33, viewModel.uiState.value.remainingTurnSeconds)

        // Switch back to SOLO_AI right after advancing 33s to observe South's bid registered
        testDispatcher.scheduler.advanceTimeBy(33_000L)
        testDispatcher.scheduler.runCurrent()
        assertNotNull(viewModel.uiState.value.gameState.bids[PlayerPosition.SOUTH])

        viewModel.setMatchPlayMode(MatchPlayMode.SOLO_AI)
        testDispatcher.scheduler.advanceUntilIdle()
        assertNull(viewModel.uiState.value.remainingTurnSeconds)
    }

    @Test
    fun setTargetWinningScore_supports200_300_500() = runTest {
        val viewModel = SpadesGameViewModel(defaultSpeed = GameSpeed.INSTANT)
        assertEquals(500, viewModel.uiState.value.gameState.targetWinningScore)

        viewModel.setTargetWinningScore(200)
        assertEquals(200, viewModel.uiState.value.gameState.targetWinningScore)

        viewModel.setTargetWinningScore(300)
        assertEquals(300, viewModel.uiState.value.gameState.targetWinningScore)

        viewModel.setTargetWinningScore(500)
        assertEquals(500, viewModel.uiState.value.gameState.targetWinningScore)
    }

    @Test
    fun blindNil_disallowedOnFirstRound_startsFaceDownInRound2AtZeroOrDeficit_andHidesOnceRevealed() = runTest {
        val viewModel = SpadesGameViewModel(defaultSpeed = GameSpeed.INSTANT)
        testDispatcher.scheduler.advanceUntilIdle()

        // Round 1 (first hand of game) -> Blind Nil is NOT allowed even at 0-0; cards stay face-up
        assertEquals(1, viewModel.uiState.value.gameState.roundNumber)
        assertFalse(viewModel.uiState.value.isBlindNilAvailable)
        assertTrue(viewModel.uiState.value.areHumanCardsFaceUp)
        assertFalse(viewModel.uiState.value.legalBids.contains(Bid.BlindNil))

        // Round 2 at 0-0 (or negative / trailing 100+) -> Blind Nil unlocks and cards stay face-down before looking
        val round2State = viewModel.uiState.value.gameState.copy(roundNumber = 2)
        viewModel.setGameStateForTesting(round2State)
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isBlindNilAvailable)
        assertFalse(viewModel.uiState.value.areHumanCardsFaceUp)
        assertTrue(viewModel.uiState.value.legalBids.contains(Bid.BlindNil))

        // Looking at cards flips hand face-up and removes Blind Nil option
        viewModel.revealHandForBidding()
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(viewModel.uiState.value.areHumanCardsFaceUp)
        assertFalse(viewModel.uiState.value.isBlindNilAvailable)
        assertFalse(viewModel.uiState.value.legalBids.contains(Bid.BlindNil))
    }

    @Test
    fun rematch_resetsRoundAndScoresWhilePreservingNamesAndSettings() = runTest {
        val viewModel = SpadesGameViewModel(defaultSpeed = GameSpeed.INSTANT)
        viewModel.setTargetWinningScore(200)
        viewModel.setGameMode(GameMode.SUICIDE)
        viewModel.startNewGame(GameMode.SUICIDE, AiDifficulty.HARD)
        testDispatcher.scheduler.advanceUntilIdle()

        val initialNames = viewModel.uiState.value.gameState.playerNames
        viewModel.rematch()
        testDispatcher.scheduler.advanceUntilIdle()

        val afterRematch = viewModel.uiState.value.gameState
        assertEquals(1, afterRematch.roundNumber)
        assertEquals(0, afterRematch.teamScores[Team.NORTH_SOUTH])
        assertEquals(0, afterRematch.teamScores[Team.EAST_WEST])
        assertEquals(0, afterRematch.cumulativeBags[Team.NORTH_SOUTH])
        assertEquals(0, afterRematch.cumulativeBags[Team.EAST_WEST])
        assertNull(afterRematch.winningTeam)
        assertFalse(afterRematch.isFirstHandBoston)
        assertNull(afterRematch.roundSummary)
        assertEquals(200, afterRematch.targetWinningScore)
        assertEquals(GameMode.SUICIDE, afterRematch.gameMode)
        assertEquals(AiDifficulty.HARD, afterRematch.aiDifficulty)
        assertEquals(initialNames, afterRematch.playerNames)
    }

    @Test
    fun prepareCleanExit_cancelsActiveTimersAndClearsTransientUiState() = runTest {
        val viewModel = SpadesGameViewModel(defaultSpeed = GameSpeed.INSTANT)
        viewModel.setTurnTimerEnabledInSolo(true)
        testDispatcher.scheduler.runCurrent()
        assertNotNull(viewModel.uiState.value.remainingTurnSeconds)

        viewModel.prepareCleanExit()
        testDispatcher.scheduler.runCurrent()

        val state = viewModel.uiState.value
        assertNull(state.remainingTurnSeconds)
        assertNull(state.toastMessage)
        assertNull(state.selectedCard)
        assertFalse(state.isBotThinking)
    }

    @Test
    fun userPreferences_persistAcrossViewModelRestarts_andVerySlowSpeedIsAvailable() = runTest {
        val prefsRepo = com.spades.game.data.InMemoryUserPreferencesRepository()
        val vm1 = SpadesGameViewModel(
            defaultSpeed = GameSpeed.INSTANT,
            userPreferencesRepository = prefsRepo,
            initialScreen = AppScreen.LOBBY
        )
        vm1.setGameMode(GameMode.MIRROR)
        vm1.setJokerMode(com.spades.game.core.model.JokerMode.THREE_JOKERS_DEUCE)
        vm1.setTargetWinningScore(200)
        vm1.setAiDifficulty(com.spades.game.core.ai.AiDifficulty.MEDIUM)
        vm1.setTableTheme(com.spades.game.ui.theme.TableTheme.STEEL_LOUNGE)
        vm1.setGameSpeed(GameSpeed.VERY_SLOW)
        vm1.setTurnTimerEnabledInSolo(true)
        vm1.toggleMute()

        val vm2 = SpadesGameViewModel(
            defaultSpeed = GameSpeed.SLOW,
            userPreferencesRepository = prefsRepo,
            initialScreen = AppScreen.LOBBY
        )
        val ui = vm2.uiState.value
        assertEquals(GameMode.MIRROR, ui.gameState.gameMode)
        assertEquals(com.spades.game.core.model.JokerMode.THREE_JOKERS_DEUCE, ui.gameState.jokerMode)
        assertEquals(200, ui.gameState.targetWinningScore)
        assertEquals(com.spades.game.core.ai.AiDifficulty.MEDIUM, ui.gameState.aiDifficulty)
        assertEquals(com.spades.game.ui.theme.TableTheme.STEEL_LOUNGE, ui.tableTheme)
        assertEquals(GameSpeed.VERY_SLOW, ui.gameSpeed)
        assertEquals("0.1x", ui.gameSpeed.label)
        assertTrue(ui.gameState.turnTimerEnabledInSolo)
        assertTrue(ui.isMuted)
    }

    @Test
    fun deleteProfile_requiresMatchingPinAndReturnsSignedInPlayerToLobby() = runTest {
        val viewModel = SpadesGameViewModel(
            defaultSpeed = GameSpeed.INSTANT,
            initialScreen = AppScreen.LOBBY
        )

        assertTrue(viewModel.createLocalProfile("StatReset", "2468"))
        val profileId = viewModel.uiState.value.savedProfiles.first().id
        viewModel.startMatchFromLobby(GameMode.STANDARD, AiDifficulty.HARD)
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(AppScreen.TABLE, viewModel.uiState.value.currentScreen)
        assertNotNull(viewModel.uiState.value.gameState.partnerModel)

        // Deleting nonexistent profile fails cleanly
        assertFalse(viewModel.deleteProfile("missing-profile"))
        assertEquals("Profile not found.", viewModel.uiState.value.authError)
        assertEquals(1, viewModel.uiState.value.savedProfiles.size)

        // Deleting active profile removes profile, clears AI partner model, returns to Guest & Lobby
        assertTrue(viewModel.deleteProfile(profileId))
        assertTrue(viewModel.uiState.value.savedProfiles.isEmpty())
        assertTrue(viewModel.uiState.value.activeSession is ActiveSession.Guest)
        assertEquals(AppScreen.LOBBY, viewModel.uiState.value.currentScreen)
        assertNull(viewModel.uiState.value.gameState.partnerModel)
    }

    @Test
    fun midHandInterruption_restoresExactStateAndReenablesTurnTimerAndPlay() = runTest {
        val profileRepo = InMemoryProfileRepository()
        val matchRepo = InMemoryMatchStateRepository()

        // Instance 1: Create profile, start match, complete bidding, play 1st card, enable solo timer
        val firstVm = SpadesGameViewModel(
            defaultSpeed = GameSpeed.INSTANT,
            profileRepository = profileRepo,
            matchStateRepository = matchRepo,
            initialScreen = AppScreen.LOBBY
        )
        assertTrue(firstVm.createLocalProfile("RecoverMe", "7777"))
        firstVm.startMatchFromLobby(GameMode.STANDARD, AiDifficulty.HARD)
        testDispatcher.scheduler.advanceUntilIdle()

        while (firstVm.uiState.value.gameState.phase == GamePhase.BIDDING) {
            if (firstVm.uiState.value.gameState.currentTurn == PlayerPosition.SOUTH) {
                firstVm.onBidSelected(Bid.Regular(3))
            }
            testDispatcher.scheduler.advanceUntilIdle()
        }
        while (firstVm.uiState.value.gameState.phase == GamePhase.PLAYING &&
            firstVm.uiState.value.gameState.currentTurn != PlayerPosition.SOUTH
        ) {
            testDispatcher.scheduler.advanceUntilIdle()
        }
        firstVm.setTurnTimerEnabledInSolo(true)
        testDispatcher.scheduler.runCurrent()

        val savedBeforeKill = firstVm.uiState.value.gameState
        assertEquals(GamePhase.PLAYING, savedBeforeKill.phase)
        assertEquals(PlayerPosition.SOUTH, savedBeforeKill.currentTurn)
        assertTrue(savedBeforeKill.humanHand.isNotEmpty())
        val expectedLegalCards = firstVm.uiState.value.legalCards
        firstVm.saveActiveMatchIfInProgress()

        // Simulate app process death -> Instance 2 launches on WELCOME screen with same persistence
        val restoredVm = SpadesGameViewModel(
            defaultSpeed = GameSpeed.INSTANT,
            profileRepository = profileRepo,
            matchStateRepository = matchRepo,
            initialScreen = AppScreen.WELCOME
        )
        restoredVm.onWelcomeFinished()
        assertEquals(AppScreen.LOBBY, restoredVm.uiState.value.currentScreen)
        assertNotNull("Lobby must surface interrupted hand", restoredVm.uiState.value.resumableMatch)

        // Resume saved hand and verify state, turn timer, and legal play re-enable cleanly
        assertTrue(restoredVm.resumeSavedMatch())
        testDispatcher.scheduler.runCurrent()

        val restoredUi = restoredVm.uiState.value
        assertEquals(AppScreen.TABLE, restoredUi.currentScreen)
        assertNull(restoredUi.resumableMatch)
        assertEquals(savedBeforeKill.hands[PlayerPosition.SOUTH], restoredUi.gameState.hands[PlayerPosition.SOUTH])
        assertEquals(savedBeforeKill.bids, restoredUi.gameState.bids)
        assertEquals(savedBeforeKill.currentTrick, restoredUi.gameState.currentTrick)
        assertEquals(expectedLegalCards, restoredUi.legalCards)
        assertTrue(restoredUi.isHumanTurn)
        assertEquals(18, restoredUi.remainingTurnSeconds)

        // Turn timer ticks down cleanly on restored session, and human can play immediately
        testDispatcher.scheduler.advanceTimeBy(3_000L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(15, restoredVm.uiState.value.remainingTurnSeconds)

        val cardToPlay = expectedLegalCards.first()
        restoredVm.setTurnTimerEnabledInSolo(false)
        restoredVm.playCardDirectly(cardToPlay)
        testDispatcher.scheduler.advanceUntilIdle()
        assertFalse(restoredVm.uiState.value.gameState.humanHand.contains(cardToPlay))
    }

    @Test
    fun friendsOnlyBooth_handlesDeepLink_claimsSeat_andDispatchesIdempotentPlay() = runTest {
        val fakeEvents = MutableSharedFlow<OnlineSocketEvent>(extraBufferCapacity = 16)
        val sentMessages = mutableListOf<ClientWsMessage>()

        val fakeClient = object : OnlineMatchClient {
            override val events: SharedFlow<OnlineSocketEvent> = fakeEvents.asSharedFlow()

            override suspend fun authenticateBooth(baseUrl: String, request: BoothAuthRequest): Result<BoothAuthResponse> {
                return Result.success(
                    BoothAuthResponse(
                        userId = "friend_tester",
                        displayName = request.displayName,
                        authProvider = AuthProvider.FRIEND_BOOTH,
                        accessToken = "jwt-access-1",
                        refreshToken = "refresh-1",
                        expiresAtEpochMs = System.currentTimeMillis() + 900_000L
                    )
                )
            }

            override suspend fun refreshSession(baseUrl: String, refreshToken: String): Result<BoothAuthResponse> {
                return Result.failure(IllegalStateException("unused"))
            }

            override fun connectSocket(baseUrl: String, accessToken: String) {
                fakeEvents.tryEmit(OnlineSocketEvent.Connected)
            }

            override fun send(message: ClientWsMessage): Boolean {
                sentMessages.add(message)
                return true
            }

            override fun disconnect() = Unit
        }

        val credStore = InMemoryOnlineCredentialStore()
        val vm = SpadesGameViewModel(
            defaultSpeed = GameSpeed.INSTANT,
            onlineMatchClient = fakeClient,
            onlineCredentialStore = credStore,
            initialScreen = AppScreen.WELCOME
        )

        // Invite deep link routes to Lobby with normalized SPD-XXXX code
        vm.handleInviteDeepLink("7k4q", serverOrigin = "https://spades.example.com")
        assertEquals(AppScreen.LOBBY, vm.uiState.value.currentScreen)
        assertEquals("SPD-7K4Q", vm.uiState.value.pendingInviteCode)
        assertEquals("https://spades.example.com", vm.uiState.value.onlineServerUrl)

        vm.signInFriendBooth("CrewPlayer")
        testDispatcher.scheduler.advanceUntilIdle()

        assertNotNull(vm.uiState.value.onlineAuthSession)
        assertEquals("CrewPlayer", vm.uiState.value.onlineAuthSession?.displayName)
        assertEquals(AuthProvider.FRIEND_BOOTH, credStore.loadCredentials()?.authProvider)

        // Create private friends room & claim partner seat
        vm.createFriendsRoom(RoomHouseRules(targetWinningScore = 300), DisconnectPolicy.AUTO_BOT_30S, "4242")
        vm.claimOnlineSeat(PlayerPosition.NORTH)
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(sentMessages.any { it is ClientWsMessage.CreateRoom && it.passcode == "4242" })
        assertTrue(sentMessages.any { it is ClientWsMessage.ClaimSeat && it.seat == PlayerPosition.NORTH })

        // Simulate server syncing sanitized table state for NORTH seat
        val myNorthCard = Card(Suit.HEARTS, Rank.ACE)
        val tableSync = SanitizedTableState(
            roomCode = "SPD-7K4Q",
            stateSeq = 7L,
            mySeat = PlayerPosition.NORTH,
            gameMode = GameMode.STANDARD,
            aiDifficulty = AiDifficulty.HARD,
            targetWinningScore = 300,
            turnTimerDurationSeconds = 15,
            roundNumber = 2,
            phase = GamePhase.PLAYING,
            dealer = PlayerPosition.WEST,
            currentTurn = PlayerPosition.NORTH,
            myHand = listOf(WireCard.from(myNorthCard)),
            seatCardCounts = PlayerPosition.entries.associateWith { 1 },
            bids = emptyMap(),
            currentTrick = WireTrick(1, emptyList()),
            completedTrickCount = 12,
            tricksWon = PlayerPosition.entries.associateWith { 3 },
            spadesBroken = true,
            teamScores = mapOf(Team.NORTH_SOUTH to 120, Team.EAST_WEST to 100),
            cumulativeBags = mapOf(Team.NORTH_SOUTH to 2, Team.EAST_WEST to 1),
            playerNames = mapOf(
                PlayerPosition.SOUTH to "Partner",
                PlayerPosition.NORTH to "CrewPlayer",
                PlayerPosition.WEST to "Duke",
                PlayerPosition.EAST to "LaToya"
            ),
            remainingTurnSeconds = 14,
            isTramAdvisory = true
        )
        fakeEvents.tryEmit(OnlineSocketEvent.TableSynced(tableSync))
        testDispatcher.scheduler.advanceUntilIdle()

        val ui = vm.uiState.value
        assertEquals(AppScreen.TABLE, ui.currentScreen)
        assertTrue(ui.isOnlineMatch)
        assertEquals(PlayerPosition.NORTH, ui.mySeat)
        assertEquals(listOf(myNorthCard), ui.gameState.hands[PlayerPosition.NORTH])
        assertTrue(ui.gameState.hands[PlayerPosition.SOUTH].isNullOrEmpty())
        assertFalse("TRAM auto-claim stays disabled online", ui.isTramAvailable)
        assertTrue("TRAM advisory shows online", ui.isTramAdvisoryVisible)
        assertEquals(14, ui.remainingTurnSeconds)

        // Playing card sends PlayCard with server stateSeq = 7 and non-blank moveId
        vm.playCardDirectly(myNorthCard)
        testDispatcher.scheduler.advanceUntilIdle()
        val playMsg = sentMessages.filterIsInstance<ClientWsMessage.PlayCard>().last()
        assertEquals(7L, playMsg.stateSeq)
        assertTrue(playMsg.moveId.isNotBlank())
        assertEquals(WireCard.from(myNorthCard), playMsg.card)

        // Leaving mid-match preserves reconnect info so user can re-enter same session;
        // returning to foreground while disconnected auto-triggers ReconnectSession
        credStore.updateReconnectInfo("SPD-7K4Q", "tok-reconnect-7")
        vm.leaveOnlineRoom()
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals("SPD-7K4Q", credStore.loadCredentials()?.lastRoomCode)

        // Simulate active online match experiencing background disconnect -> onAppForegrounded reconnects
        fakeEvents.tryEmit(OnlineSocketEvent.TableSynced(tableSync))
        testDispatcher.scheduler.advanceUntilIdle()
        fakeEvents.tryEmit(OnlineSocketEvent.Disconnected("Socket closed by OS"))
        testDispatcher.scheduler.advanceUntilIdle()
        vm.onAppForegrounded()
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(sentMessages.any { it is ClientWsMessage.ReconnectSession && it.roomCode == "SPD-7K4Q" })
    }
}
