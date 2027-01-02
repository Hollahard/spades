package com.spades.game.ui.screen

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.spades.game.core.model.GameMode
import com.spades.game.core.model.JokerMode
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Team
import com.spades.game.core.state.GamePhase
import com.spades.game.ui.audio.SoundManager
import com.spades.game.ui.components.BagMeterView
import com.spades.game.ui.components.BiddingBar
import com.spades.game.ui.components.DeckShuffleOverlay
import com.spades.game.ui.components.GameSettingsDialog
import com.spades.game.ui.components.PlayerBadgeView
import com.spades.game.ui.components.PlayerHandView
import com.spades.game.ui.components.ProfileStatsDialog
import com.spades.game.ui.components.ScoreSheetModal
import com.spades.game.ui.components.TramButton
import com.spades.game.ui.components.TrickCenterView
import com.spades.game.ui.components.TurnTimerPopup
import com.spades.game.ui.theme.BrassGold
import com.spades.game.ui.theme.EmeraldFelt
import com.spades.game.ui.theme.EmeraldFeltDark
import com.spades.game.ui.theme.GlassHeaderBg
import com.spades.game.ui.theme.GoldAccent
import com.spades.game.ui.theme.RoyalFeltCenter
import com.spades.game.ui.theme.RoyalFeltEdge
import com.spades.game.ui.theme.RoyalFeltMid
import com.spades.game.ui.theme.SlateFeltCenter
import com.spades.game.ui.theme.SlateFeltEdge
import com.spades.game.ui.theme.SlateFeltMid
import com.spades.game.ui.theme.SteelHeaderBg
import com.spades.game.ui.theme.SteelRailDark
import com.spades.game.ui.theme.SteelRailLight
import com.spades.game.ui.theme.SteelRailMid
import com.spades.game.ui.theme.SteelSilver
import com.spades.game.ui.theme.TableTheme
import com.spades.game.ui.theme.WalnutRailDark
import com.spades.game.ui.theme.WalnutRailLight
import com.spades.game.ui.theme.WalnutRailMid
import com.spades.game.ui.theme.WoodTableDark
import com.spades.game.ui.theme.WoodTableLight
import com.spades.game.ui.theme.WoodTableMid
import com.spades.game.ui.viewmodel.AppScreen
import com.spades.game.ui.viewmodel.GameSpeed
import com.spades.game.ui.viewmodel.SpadesGameViewModel

@Composable
fun SpadesTableScreen(
    viewModel: SpadesGameViewModel = viewModel(),
    soundManager: SoundManager? = null,
    tableAnimationsEnabled: Boolean = true,
    onToggleTableAnimations: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(soundManager) {
        if (soundManager != null) {
            viewModel.soundManager = soundManager
        }
    }

    val uiState by viewModel.uiState.collectAsState()
    when (uiState.currentScreen) {
        AppScreen.WELCOME -> {
            WelcomeScreen(
                onFinished = viewModel::onWelcomeFinished,
                modifier = modifier
            )
            return
        }
        AppScreen.LOBBY -> {
            LobbyScreen(
                activeSession = uiState.activeSession,
                savedProfiles = uiState.savedProfiles,
                initialMode = uiState.gameState.gameMode,
                initialJokerMode = uiState.gameState.jokerMode,
                cutthroatBagLimit = uiState.gameState.cutthroatBagLimit,
                initialDifficulty = uiState.gameState.aiDifficulty,
                targetWinningScore = uiState.gameState.targetWinningScore,
                tableTheme = uiState.tableTheme,
                matchPlayMode = uiState.gameState.matchPlayMode,
                turnTimerEnabledInSolo = uiState.gameState.turnTimerEnabledInSolo,
                turnTimerDurationSeconds = uiState.gameState.turnTimerDurationSeconds,
                isMuted = uiState.isMuted,
                tableAnimationsEnabled = tableAnimationsEnabled,
                resumableMatch = uiState.resumableMatch,
                onlineAuthSession = uiState.onlineAuthSession,
                onlineServerUrl = uiState.onlineServerUrl,
                onlineConnected = uiState.onlineConnected,
                onlineLoading = uiState.onlineLoading,
                onlineError = uiState.onlineError,
                onlineRoom = uiState.onlineRoom,
                pendingInviteCode = uiState.pendingInviteCode,
                mySeat = uiState.mySeat,
                authError = uiState.authError,
                onCreateProfile = viewModel::createLocalProfile,
                onSignInProfile = viewModel::signInWithProfile,
                onDeleteProfile = viewModel::deleteProfile,
                onPlayAsGuest = viewModel::playAsGuest,
                onSignOut = viewModel::signOutToGuest,
                onResumeMatch = { viewModel.resumeSavedMatch() },
                onDiscardSavedMatch = viewModel::discardSavedMatch,
                onServerUrlChanged = viewModel::setOnlineServerUrl,
                onSignInFriendBooth = { name, url -> viewModel.signInFriendBooth(name, url) },
                onSignOutOnline = viewModel::signOutOnline,
                onCreateFriendsRoom = viewModel::createFriendsRoom,
                onJoinFriendsRoom = viewModel::joinFriendsRoom,
                onClaimOnlineSeat = viewModel::claimOnlineSeat,
                onSetOnlineSeatMode = viewModel::setOnlineSeatMode,
                onSetOnlineDisconnectPolicy = viewModel::setOnlineDisconnectPolicy,
                onReconnectOnlineRoom = viewModel::reconnectOnlineRoom,
                onStartOnlineRoomMatch = viewModel::startOnlineRoomMatch,
                onLeaveOnlineRoom = viewModel::leaveOnlineRoom,
                onClearPendingInvite = viewModel::clearPendingInviteCode,
                onClearOnlineError = viewModel::clearOnlineError,
                onGameModeSelected = viewModel::setGameMode,
                onJokerModeSelected = viewModel::setJokerMode,
                onCutthroatBagLimitSelected = viewModel::setCutthroatBagLimit,
                onDifficultySelected = viewModel::setAiDifficulty,
                onTargetWinningScoreSelected = viewModel::setTargetWinningScore,
                onTableThemeSelected = viewModel::setTableTheme,
                onToggleSoloTimer = viewModel::setTurnTimerEnabledInSolo,
                onTimerDurationSelected = viewModel::setTurnTimerDuration,
                onToggleMute = { viewModel.toggleMute() },
                onToggleTableAnimations = { onToggleTableAnimations?.invoke() },
                onClearError = viewModel::clearAuthError,
                onStartMatch = { mode, diff -> viewModel.startMatchFromLobby(mode, diff) },
                modifier = modifier
            )
            return
        }
        AppScreen.TABLE -> Unit
    }

    val gs = uiState.gameState
    val viewerSeat = uiState.mySeat
    val leftSeat = viewerSeat.next
    val topSeat = viewerSeat.partner
    val rightSeat = viewerSeat.previous
    val myTeam = viewerSeat.team
    val oppTeam = myTeam.opponent
    val myHand = gs.hands[viewerSeat] ?: emptyList()

    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    // Adaptive card sizing for Portrait vs Landscape
    val trickCardWidth = if (isLandscape) 38.dp else 48.dp
    val trickCardHeight = if (isLandscape) 54.dp else 66.dp
    val handCardWidth = if (isLandscape) 46.dp else 56.dp
    val handCardHeight = if (isLandscape) 68.dp else 86.dp

    val isRoyalTheme = uiState.tableTheme == TableTheme.CASINO_ROYAL
    val isSteelTheme = uiState.tableTheme == TableTheme.STEEL_LOUNGE

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                when (uiState.tableTheme) {
                    TableTheme.CASINO_ROYAL -> Brush.horizontalGradient(
                        colors = listOf(WalnutRailDark, WalnutRailLight, WalnutRailMid, WalnutRailLight, WalnutRailDark)
                    )
                    TableTheme.STEEL_LOUNGE -> Brush.horizontalGradient(
                        colors = listOf(SteelRailDark, SteelRailLight, SteelRailMid, SteelRailLight, SteelRailDark)
                    )
                    TableTheme.CLASSIC_WOOD -> Brush.radialGradient(
                        colors = listOf(WoodTableLight, WoodTableMid, WoodTableDark),
                        radius = if (isLandscape) 900f else 1350f
                    )
                }
            )
            .then(
                when {
                    isRoyalTheme -> Modifier
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(42.dp))
                        .background(
                            Brush.radialGradient(
                                colors = listOf(RoyalFeltCenter, RoyalFeltMid, RoyalFeltEdge),
                                radius = if (isLandscape) 900f else 1400f
                            )
                        )
                        .border(2.dp, BrassGold.copy(alpha = 0.85f), RoundedCornerShape(42.dp))
                    isSteelTheme -> Modifier
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(
                            Brush.radialGradient(
                                colors = listOf(SlateFeltCenter, SlateFeltMid, SlateFeltEdge),
                                radius = if (isLandscape) 900f else 1400f
                            )
                        )
                        .border(1.5.dp, SteelSilver.copy(alpha = 0.65f), RoundedCornerShape(28.dp))
                    else -> Modifier
                }
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Top Scoreboard Bar with Turn Speed Toggle, Bag Meters & Settings
            TopScoreHeader(
                round = gs.roundNumber,
                targetWinningScore = gs.targetWinningScore,
                gameMode = gs.gameMode,
                jokerMode = gs.jokerMode,
                isCutthroat = gs.isCutthroat,
                cutthroatBagLimit = gs.cutthroatBagLimit,
                playerScores = gs.playerScores,
                playerNames = gs.playerNames,
                viewerSeat = viewerSeat,
                nsScore = gs.teamScores[myTeam] ?: 0,
                nsBags = gs.cumulativeBags[myTeam] ?: 0,
                nsBidSummary = gs.teamBidSummary(myTeam),
                ewScore = gs.teamScores[oppTeam] ?: 0,
                ewBags = gs.cumulativeBags[oppTeam] ?: 0,
                ewBidSummary = gs.teamBidSummary(oppTeam),
                currentSpeed = uiState.gameSpeed,
                tableTheme = uiState.tableTheme,
                isMuted = uiState.isMuted,
                isLandscape = isLandscape,
                onToggleSpeed = {
                    val nextSpeed = when (uiState.gameSpeed) {
                        GameSpeed.VERY_SLOW -> GameSpeed.SLOW
                        GameSpeed.SLOW -> GameSpeed.NORMAL
                        GameSpeed.NORMAL -> GameSpeed.INSTANT
                        GameSpeed.INSTANT -> GameSpeed.VERY_SLOW
                    }
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.setGameSpeed(nextSpeed)
                },
                onToggleMute = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.toggleMute()
                },
                onOpenSettings = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    showSettingsDialog = true
                },
                onOpenProfileStats = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    showProfileDialog = true
                }
            )

            // Own-Connection Lost Banner with One-Tap Reconnect Button
            if (uiState.isOnlineMatch && !uiState.onlineConnected) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xEE8E1F1F)),
                    border = BorderStroke(1.dp, GoldAccent),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (uiState.onlineLoading) "↻ Reconnecting to table..." else "⚠ Connection lost — tap to rejoin",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (uiState.onlineLoading) "..." else "↻ Reconnect",
                            color = Color.Black,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(GoldAccent)
                                .clickable(enabled = !uiState.onlineLoading) {
                                    viewModel.reconnectOnlineRoom()
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Disconnected Friend Grace / Pause Banner (Friends-Only Online Tables)
            if (uiState.isOnlineMatch && uiState.pausedReason != null) {
                val isHost = uiState.onlineRoom?.hostSeat == viewerSeat
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xEE4A148C)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val countdown = uiState.botTakeoverCountdownSeconds?.let { " (${it}s)" } ?: ""
                        Text(
                            text = "⏸ ${uiState.pausedReason}$countdown",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        val pausedSeat = uiState.pausedForSeat
                        val room = uiState.onlineRoom
                        if (isHost && pausedSeat != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (room != null) {
                                    Text(
                                        text = "Resend Link",
                                        color = Color(0xFF80CBC4),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0x55000000))
                                            .clickable {
                                                shareOnlineInvite(context, room.roomCode, room.inviteUrl)
                                            }
                                            .padding(horizontal = 7.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = "Bot Takeover",
                                    color = GoldAccent,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0x55000000))
                                        .clickable { viewModel.forceOnlineBotTakeover(pausedSeat) }
                                        .padding(horizontal = 7.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 2. Partner / Top Seat (badge stays centered; timer circle floats on LEFT)
            Box(
                modifier = Modifier.padding(top = if (isLandscape) 0.dp else 4.dp),
                contentAlignment = Alignment.Center
            ) {
                PlayerBadgeView(
                    position = topSeat,
                    cardCount = gs.cardCountFor(topSeat),
                    bid = gs.bids[topSeat],
                    tricksWon = gs.tricksWon[topSeat] ?: 0,
                    isTurn = gs.currentTurn == topSeat,
                    isCompact = isLandscape,
                    playerName = gs.badgeNameFor(topSeat),
                    viewerSeat = viewerSeat,
                    isCutthroat = gs.isCutthroat,
                    cutthroatScore = gs.playerScores[topSeat],
                    cutthroatBags = gs.playerBags[topSeat]
                )
                if (gs.currentTurn == topSeat) {
                    TurnTimerPopup(
                        remainingSeconds = uiState.remainingTurnSeconds,
                        totalSeconds = uiState.turnTimerTotalSeconds,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset(x = (-42).dp)
                    )
                }
            }

            // 3. Center Table Area (Left, Trick Center, Right)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = if (isLandscape) 16.dp else 8.dp),
                contentAlignment = Alignment.Center
            ) {
                val maxCircleW = (maxWidth - 188.dp).coerceAtLeast(164.dp)
                val maxCircleH = (maxHeight - 46.dp).coerceAtLeast(156.dp)
                val dynamicDiameter = if (isLandscape) {
                    150.dp
                } else {
                    minOf(maxCircleW, maxCircleH, 212.dp)
                }

                // Left Opponent (West — timer shown on RIGHT of badge)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.align(Alignment.CenterStart)
                ) {
                    PlayerBadgeView(
                        position = leftSeat,
                        cardCount = gs.cardCountFor(leftSeat),
                        bid = gs.bids[leftSeat],
                        tricksWon = gs.tricksWon[leftSeat] ?: 0,
                        isTurn = gs.currentTurn == leftSeat,
                        isCompact = true,
                        playerName = gs.badgeNameFor(leftSeat),
                        viewerSeat = viewerSeat,
                        isCutthroat = gs.isCutthroat,
                        cutthroatScore = gs.playerScores[leftSeat],
                        cutthroatBags = gs.playerBags[leftSeat]
                    )
                    if (gs.currentTurn == leftSeat) {
                        TurnTimerPopup(
                            remainingSeconds = uiState.remainingTurnSeconds,
                            totalSeconds = uiState.turnTimerTotalSeconds
                        )
                    }
                }

                // Active Trick Center (with Book announcement above table & sweep animation)
                TrickCenterView(
                    trick = gs.currentTrick,
                    spadesBroken = gs.spadesBroken,
                    trickWinner = uiState.trickWinner,
                    isSweeping = uiState.isSweeping,
                    playerNames = gs.playerNames,
                    viewerSeat = viewerSeat,
                    jokerMode = gs.jokerMode,
                    isCutthroat = gs.isCutthroat,
                    tableTheme = uiState.tableTheme,
                    diameter = dynamicDiameter,
                    cardWidth = trickCardWidth,
                    cardHeight = trickCardHeight,
                    modifier = Modifier.align(Alignment.Center)
                )

                // Right Opponent (East — timer shown on LEFT of badge)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.align(Alignment.CenterEnd)
                ) {
                    if (gs.currentTurn == rightSeat) {
                        TurnTimerPopup(
                            remainingSeconds = uiState.remainingTurnSeconds,
                            totalSeconds = uiState.turnTimerTotalSeconds
                        )
                    }
                    PlayerBadgeView(
                        position = rightSeat,
                        cardCount = gs.cardCountFor(rightSeat),
                        bid = gs.bids[rightSeat],
                        tricksWon = gs.tricksWon[rightSeat] ?: 0,
                        isTurn = gs.currentTurn == rightSeat,
                        isCompact = true,
                        playerName = gs.badgeNameFor(rightSeat),
                        viewerSeat = viewerSeat,
                        isCutthroat = gs.isCutthroat,
                        cutthroatScore = gs.playerScores[rightSeat],
                        cutthroatBags = gs.playerBags[rightSeat]
                    )
                }

                // Animated riffle deck-shuffle overlay centered over the table between hands
                DeckShuffleOverlay(
                    isShuffling = uiState.isShuffling,
                    modifier = Modifier.align(Alignment.Center)
                )

                // Voice sound-bite speech quip banner (first spade cut, over-cut, beating an Ace)
                androidx.compose.animation.AnimatedVisibility(
                    visible = uiState.tableTalkEvent != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    uiState.tableTalkEvent?.let { talk ->
                        val speakerName = gs.badgeNameFor(talk.speaker)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xEE0B1D3A)),
                            border = BorderStroke(1.2.dp, GoldAccent),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.padding(top = 4.dp, start = 16.dp, end = 16.dp)
                        ) {
                            Text(
                                text = "💬 $speakerName: \"${talk.line}\"",
                                color = GoldAccent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Toast Banner
                androidx.compose.animation.AnimatedVisibility(
                    visible = uiState.toastMessage != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    uiState.toastMessage?.let { msg ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xEEB71C1C)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.padding(bottom = 8.dp)
                        ) {
                            Text(
                                text = msg,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            // 4. South (Player) Information, Actions & Hand
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // TRAM ("The Rest Are Mine!") Auto-Claim in Solo, Private Advisory Only in Multiplayer
                TramButton(
                    visible = uiState.isTramAvailable || uiState.isTramAdvisoryVisible,
                    isClaimEnabled = uiState.isTramAvailable,
                    onClaimTram = { viewModel.claimTram() },
                    modifier = Modifier.padding(bottom = 4.dp)
                )

                // South Player Badge (badge stays centered; timer circle floats on LEFT)
                Box(
                    modifier = Modifier.padding(bottom = if (isLandscape) 2.dp else 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    PlayerBadgeView(
                        position = viewerSeat,
                        cardCount = myHand.size,
                        bid = gs.bids[viewerSeat],
                        tricksWon = gs.tricksWon[viewerSeat] ?: 0,
                        isTurn = gs.currentTurn == viewerSeat,
                        isCompact = isLandscape,
                        playerName = gs.rawNameFor(viewerSeat),
                        viewerSeat = viewerSeat,
                        isCutthroat = gs.isCutthroat,
                        cutthroatScore = gs.playerScores[viewerSeat],
                        cutthroatBags = gs.playerBags[viewerSeat]
                    )
                    if (gs.currentTurn == viewerSeat) {
                        TurnTimerPopup(
                            remainingSeconds = uiState.remainingTurnSeconds,
                            totalSeconds = uiState.turnTimerTotalSeconds,
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .offset(x = (-42).dp)
                        )
                    }
                }

                // Bidding Controls (with Blind Nil unseen prompt, explicit Place Bid confirmation, and mode rules)
                if (gs.phase == GamePhase.BIDDING && gs.currentTurn == viewerSeat && !uiState.isShuffling) {
                    BiddingBar(
                        suggestedBid = uiState.suggestedBid,
                        gameMode = gs.gameMode,
                        legalBids = uiState.legalBids,
                        isBlindNilAvailable = uiState.isBlindNilAvailable,
                        areCardsFaceUp = uiState.areHumanCardsFaceUp,
                        onRevealHand = { viewModel.revealHandForBidding() },
                        onBidSelected = {
                            viewModel.onBidSelected(it)
                        }
                    )
                }

                // Player's Interactive Hand (Face-down while eligible for Blind Nil before looking)
                PlayerHandView(
                    cards = myHand,
                    legalCards = uiState.legalCards,
                    selectedCard = uiState.selectedCard,
                    isMyTurn = gs.phase == GamePhase.PLAYING && gs.currentTurn == viewerSeat,
                    jokerMode = gs.jokerMode,
                    isFaceUp = uiState.areHumanCardsFaceUp,
                    cardWidth = handCardWidth,
                    cardHeight = handCardHeight,
                    onCardClicked = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.onCardClicked(it)
                    },
                    onCardDragPlayed = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.playCardDirectly(it)
                    }
                )

                Spacer(modifier = Modifier.height(if (isLandscape) 2.dp else 6.dp))
            }
        }

        // 5. Round End / Game Over Score Sheet Modal
        if ((gs.phase == GamePhase.ROUND_ENDED || gs.phase == GamePhase.GAME_OVER) &&
            (gs.roundSummary != null || gs.cutthroatRoundSummary != null)
        ) {
            ScoreSheetModal(
                roundSummary = gs.roundSummary,
                isGameOver = gs.phase == GamePhase.GAME_OVER,
                winningTeam = gs.winningTeam,
                playerNames = gs.playerNames,
                targetWinningScore = gs.targetWinningScore,
                isFirstHandBoston = gs.isFirstHandBoston,
                isCutthroat = gs.isCutthroat,
                cutthroatRoundSummary = gs.cutthroatRoundSummary,
                winningPlayer = gs.winningPlayer,
                cutthroatBagLimit = gs.cutthroatBagLimit,
                rematchLabel = if (uiState.isOnlineMatch) "NEW MATCH (SAME CREW)" else "REMATCH",
                isRematchEnabled = !uiState.isOnlineMatch || uiState.onlineRoom?.hostSeat == viewerSeat,
                onNextRound = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.startNewRound()
                },
                onNewGame = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.rematch()
                },
                onReturnToLobby = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.openLobby()
                },
                onCleanExit = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.prepareCleanExit()
                    (context as? Activity)?.finishAndRemoveTask()
                }
            )
        }

        // 6. Game Mode & Difficulty Settings Dialog
        if (showSettingsDialog) {
            GameSettingsDialog(
                currentMode = gs.gameMode,
                currentJokerMode = gs.jokerMode,
                cutthroatBagLimit = gs.cutthroatBagLimit,
                currentDifficulty = gs.aiDifficulty,
                currentTableTheme = uiState.tableTheme,
                targetWinningScore = gs.targetWinningScore,
                matchPlayMode = gs.matchPlayMode,
                turnTimerEnabledInSolo = gs.turnTimerEnabledInSolo,
                turnTimerDurationSeconds = gs.turnTimerDurationSeconds,
                isMuted = uiState.isMuted,
                onModeSelected = { mode ->
                    viewModel.setGameMode(mode)
                },
                onJokerModeSelected = { jm ->
                    viewModel.setJokerMode(jm)
                },
                onCutthroatBagLimitSelected = { limit ->
                    viewModel.setCutthroatBagLimit(limit)
                },
                onDifficultySelected = { diff ->
                    viewModel.setAiDifficulty(diff)
                },
                onTableThemeSelected = { theme ->
                    viewModel.setTableTheme(theme)
                },
                onTargetWinningScoreSelected = { score ->
                    viewModel.setTargetWinningScore(score)
                },
                onToggleSoloTimer = { enabled ->
                    viewModel.setTurnTimerEnabledInSolo(enabled)
                },
                onTimerDurationSelected = { seconds ->
                    viewModel.setTurnTimerDuration(seconds)
                },
                onToggleMute = {
                    viewModel.toggleMute()
                },
                tableAnimationsEnabled = tableAnimationsEnabled,
                onToggleTableAnimations = onToggleTableAnimations,
                onlineRoomCode = uiState.onlineRoom?.roomCode,
                onlineInviteUrl = uiState.onlineRoom?.inviteUrl,
                onShareOnlineInvite = uiState.onlineRoom?.let { room ->
                    { shareOnlineInvite(context, room.roomCode, room.inviteUrl) }
                },
                onOpenLobby = {
                    viewModel.openLobby()
                },
                onDismiss = {
                    showSettingsDialog = false
                }
            )
        }

        // 7. Player Profile & Career Stats Dialog
        if (showProfileDialog) {
            ProfileStatsDialog(
                session = uiState.activeSession,
                onSwitchProfileOrLobby = {
                    viewModel.openLobby()
                },
                onDeleteProfile = { profileId, pin ->
                    viewModel.deleteProfile(profileId, pin)
                },
                onDismiss = {
                    showProfileDialog = false
                }
            )
        }
    }
}

private fun shareOnlineInvite(context: Context, roomCode: String, inviteUrl: String) {
    val shareText = "Join my Hollahard Spades table! Code: $roomCode\nLink: $inviteUrl"
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Spades Invite: $roomCode")
        putExtra(Intent.EXTRA_TEXT, shareText)
    }
    context.startActivity(Intent.createChooser(shareIntent, "Invite Friend to Spades"))
}

@Composable
private fun TopScoreHeader(
    round: Int,
    targetWinningScore: Int,
    gameMode: GameMode,
    jokerMode: JokerMode = JokerMode.NONE,
    isCutthroat: Boolean = false,
    cutthroatBagLimit: Int = 10,
    playerScores: Map<PlayerPosition, Int> = emptyMap(),
    playerNames: Map<PlayerPosition, String> = emptyMap(),
    viewerSeat: PlayerPosition = PlayerPosition.SOUTH,
    nsScore: Int,
    nsBags: Int,
    nsBidSummary: String,
    ewScore: Int,
    ewBags: Int,
    ewBidSummary: String,
    currentSpeed: GameSpeed,
    tableTheme: TableTheme = TableTheme.CLASSIC_WOOD,
    isMuted: Boolean,
    isLandscape: Boolean,
    onToggleSpeed: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfileStats: () -> Unit
) {
    val isRoyal = tableTheme == TableTheme.CASINO_ROYAL
    val isSteel = tableTheme == TableTheme.STEEL_LOUNGE
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = if (isLandscape) 2.dp else 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = when (tableTheme) {
                TableTheme.CASINO_ROYAL -> GlassHeaderBg
                TableTheme.STEEL_LOUNGE -> SteelHeaderBg
                TableTheme.CLASSIC_WOOD -> Color(0xE60B1D3A)
            }
        ),
        border = when {
            isRoyal -> BorderStroke(1.dp, BrassGold.copy(alpha = 0.45f))
            isSteel -> BorderStroke(1.dp, SteelSilver.copy(alpha = 0.55f))
            else -> null
        },
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = if (isLandscape) 4.dp else 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Slot: Partnership US or Cutthroat Solo (Viewer & Top Seat scores)
            if (isCutthroat) {
                val topSeat = viewerSeat.partner
                val youScore = playerScores[viewerSeat] ?: 0
                val topScore = playerScores[topSeat] ?: 0
                val youName = playerNames[viewerSeat] ?: "You"
                val topName = playerNames[topSeat] ?: "Top"
                Column(horizontalAlignment = Alignment.Start) {
                    Text(text = "SOLO CUTTHROAT", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = GoldAccent)
                    Text(text = "$youName: $youScore", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(text = "$topName: $topScore", fontSize = 9.5.sp, color = Color(0xFF80DEEA))
                }
            } else {
                Column(horizontalAlignment = Alignment.Start) {
                    Text(text = "US (Top / Bottom)", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = GoldAccent)
                    if (isLandscape) {
                        Text(text = "$nsScore pts • $nsBidSummary", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    } else {
                        Text(text = "$nsScore pts", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(text = nsBidSummary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF80DEEA))
                    }
                    BagMeterView(bags = nsBags, label = "Bags")
                }
            }

            // Center: Mode Badge, Joker Badge, Round, Speed, Mute & Settings
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(text = "SPADES", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = GoldAccent)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF2E7D32))
                            .clickable { onOpenSettings() }
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        val jokerTag = when (jokerMode) {
                            JokerMode.NONE -> ""
                            JokerMode.TWO_JOKERS -> " • 2J"
                            JokerMode.THREE_JOKERS_DEUCE -> " • 3J"
                        }
                        Text(
                            text = "${gameMode.displayName.uppercase()}$jokerTag",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Text(text = "R$round • /${targetWinningScore}", fontSize = 9.5.sp, color = Color.LightGray)
                }

                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Speed Pill
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color(0xFF1B4D3E))
                            .clickable { onToggleSpeed() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = currentSpeed.label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = GoldAccent
                        )
                    }

                    // Sound Toggle Pill
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color(0xFF1B4D3E))
                            .clickable { onToggleMute() }
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (isMuted) "🔇" else "🔊",
                            fontSize = 13.5.sp
                        )
                    }

                    // Settings Button
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color(0xFF1B4D3E))
                            .clickable { onOpenSettings() }
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "⚙️",
                            fontSize = 13.5.sp
                        )
                    }

                    // Profile & Stats Button
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color(0xFF1B4D3E))
                            .clickable { onOpenProfileStats() }
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "👤",
                            fontSize = 13.5.sp
                        )
                    }
                }
            }

            // Right Slot: Partnership THEM or Cutthroat Solo (Left & Right Seat scores)
            if (isCutthroat) {
                val leftSeat = viewerSeat.next
                val rightSeat = viewerSeat.previous
                val leftScore = playerScores[leftSeat] ?: 0
                val rightScore = playerScores[rightSeat] ?: 0
                val leftName = playerNames[leftSeat] ?: "Left"
                val rightName = playerNames[rightSeat] ?: "Right"
                Column(horizontalAlignment = Alignment.End) {
                    Text(text = "BAGS / $cutthroatBagLimit", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color.LightGray)
                    Text(text = "$leftName: $leftScore", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(text = "$rightName: $rightScore", fontSize = 9.5.sp, color = Color(0xFF80DEEA))
                }
            } else {
                Column(horizontalAlignment = Alignment.End) {
                    Text(text = "THEM (Left / Right)", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.LightGray)
                    if (isLandscape) {
                        Text(text = "$ewScore pts • $ewBidSummary", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    } else {
                        Text(text = "$ewScore pts", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(text = ewBidSummary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF80DEEA))
                    }
                    BagMeterView(bags = ewBags, label = "Bags")
                }
            }
        }
    }
}
