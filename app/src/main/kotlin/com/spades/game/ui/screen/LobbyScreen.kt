package com.spades.game.ui.screen

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spades.game.core.ai.AiDifficulty
import com.spades.game.core.model.GameMode
import com.spades.game.core.model.JokerMode
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.network.DisconnectPolicy
import com.spades.game.core.network.RoomHouseRules
import com.spades.game.core.network.RoomLobbyState
import com.spades.game.core.network.SeatMode
import com.spades.game.core.profile.ActiveSession
import com.spades.game.core.profile.PlayerProfile
import com.spades.game.core.rules.ScoreCalculator
import com.spades.game.core.state.GamePhase
import com.spades.game.core.state.MatchPlayMode
import com.spades.game.core.state.SavedMatchSnapshot
import com.spades.game.data.OnlineSessionCredentials
import com.spades.game.ui.components.GameRulesDialog
import com.spades.game.ui.components.ProfileStatsDialog
import com.spades.game.ui.components.SpadesVectors
import com.spades.game.ui.theme.EmeraldFelt
import com.spades.game.ui.theme.EmeraldFeltDark
import com.spades.game.ui.theme.GoldAccent
import com.spades.game.ui.theme.TableTheme

private enum class LobbyTab {
    PROFILES,
    ONLINE,
    GUEST
}

@Composable
fun LobbyScreen(
    activeSession: ActiveSession,
    savedProfiles: List<PlayerProfile>,
    initialMode: GameMode,
    initialJokerMode: JokerMode = JokerMode.NONE,
    cutthroatBagLimit: Int = ScoreCalculator.BAG_PENALTY_THRESHOLD,
    initialDifficulty: AiDifficulty,
    targetWinningScore: Int = ScoreCalculator.WINNING_SCORE,
    tableTheme: TableTheme = TableTheme.CLASSIC_WOOD,
    matchPlayMode: MatchPlayMode = MatchPlayMode.SOLO_AI,
    turnTimerEnabledInSolo: Boolean = false,
    turnTimerDurationSeconds: Int = 18,
    isMuted: Boolean = false,
    tableAnimationsEnabled: Boolean = true,
    resumableMatch: SavedMatchSnapshot? = null,
    onlineAuthSession: OnlineSessionCredentials? = null,
    onlineServerUrl: String = OnlineSessionCredentials.DEFAULT_ONLINE_SERVER_URL,
    onlineConnected: Boolean = false,
    onlineLoading: Boolean = false,
    onlineError: String? = null,
    onlineRoom: RoomLobbyState? = null,
    pendingInviteCode: String? = null,
    mySeat: PlayerPosition = PlayerPosition.SOUTH,
    authError: String?,
    onCreateProfile: (username: String, pin: String) -> Boolean,
    onSignInProfile: (profileId: String, pin: String) -> Boolean,
    onDeleteProfile: (profileId: String, pin: String) -> Boolean = { _, _ -> false },
    onPlayAsGuest: (displayName: String) -> Unit,
    onSignOut: () -> Unit,
    onResumeMatch: () -> Unit = {},
    onDiscardSavedMatch: () -> Unit = {},
    onServerUrlChanged: (String) -> Unit = {},
    onSignInFriendBooth: (String, String) -> Unit = { _, _ -> },
    onSignOutOnline: () -> Unit = {},
    onCreateFriendsRoom: (RoomHouseRules, DisconnectPolicy, String?) -> Unit = { _, _, _ -> },
    onJoinFriendsRoom: (String, String?) -> Unit = { _, _ -> },
    onClaimOnlineSeat: (PlayerPosition) -> Unit = {},
    onSetOnlineSeatMode: (PlayerPosition, SeatMode) -> Unit = { _, _ -> },
    onSetOnlineDisconnectPolicy: (DisconnectPolicy) -> Unit = {},
    onReconnectOnlineRoom: () -> Unit = {},
    onStartOnlineRoomMatch: () -> Unit = {},
    onLeaveOnlineRoom: () -> Unit = {},
    onClearPendingInvite: () -> Unit = {},
    onClearOnlineError: () -> Unit = {},
    onGameModeSelected: (GameMode) -> Unit = {},
    onJokerModeSelected: (JokerMode) -> Unit = {},
    onCutthroatBagLimitSelected: (Int) -> Unit = {},
    onDifficultySelected: (AiDifficulty) -> Unit = {},
    onTargetWinningScoreSelected: (Int) -> Unit = {},
    onTableThemeSelected: (TableTheme) -> Unit = {},
    onToggleSoloTimer: (Boolean) -> Unit = {},
    onTimerDurationSelected: (Int) -> Unit = {},
    onToggleMute: () -> Unit = {},
    onToggleTableAnimations: () -> Unit = {},
    onClearError: () -> Unit,
    onStartMatch: (GameMode, AiDifficulty) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember {
        mutableStateOf(
            if (pendingInviteCode != null || onlineRoom != null) LobbyTab.ONLINE else LobbyTab.PROFILES
        )
    }
    LaunchedEffect(pendingInviteCode) {
        if (!pendingInviteCode.isNullOrBlank()) {
            selectedTab = LobbyTab.ONLINE
        }
    }
    LaunchedEffect(onlineRoom?.roomCode) {
        if (onlineRoom != null) {
            selectedTab = LobbyTab.ONLINE
        }
    }
    var selectedMode by remember(initialMode) { mutableStateOf(initialMode) }
    var selectedJokerMode by remember(initialJokerMode) { mutableStateOf(initialJokerMode) }
    var selectedDifficulty by remember(initialDifficulty) { mutableStateOf(initialDifficulty) }

    // Guest input state
    var guestNameInput by remember(activeSession) {
        val seed = (activeSession as? ActiveSession.Guest)?.displayName?.takeIf { it != "You" } ?: "Guest"
        mutableStateOf(seed)
    }

    // Create profile state
    var showCreateForm by remember(savedProfiles.size) { mutableStateOf(savedProfiles.isEmpty()) }
    var newUsername by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var localValidationError by remember { mutableStateOf<String?>(null) }

    // Unlock existing profile state
    var unlockingProfile by remember { mutableStateOf<PlayerProfile?>(null) }
    var unlockPin by remember { mutableStateOf("") }

    // Delete existing profile confirmation state
    var deletingProfile by remember { mutableStateOf<PlayerProfile?>(null) }
    var deletePin by remember { mutableStateOf("") }
    var deleteError by remember { mutableStateOf<String?>(null) }

    // Online Friends-Only Booth + Room inputs
    val context = LocalContext.current
    var onlineHandleInput by remember(onlineAuthSession, activeSession) {
        val seed = onlineAuthSession?.displayName
            ?: (activeSession as? ActiveSession.SignedIn)?.profile?.username
            ?: ""
        mutableStateOf(seed)
    }
    var serverUrlInput by remember(onlineServerUrl) { mutableStateOf(onlineServerUrl) }
    var showServerConfig by remember { mutableStateOf(false) }
    var hostPasscodeInput by remember { mutableStateOf("") }
    var joinCodeInput by remember(pendingInviteCode) { mutableStateOf(pendingInviteCode ?: "") }
    var joinPasscodeInput by remember { mutableStateOf("") }
    var allowNilRule by remember { mutableStateOf(true) }
    var allowBlindNilRule by remember { mutableStateOf(true) }
    var bagPenaltyRule by remember { mutableStateOf(true) }
    var firstHandBostonRule by remember { mutableStateOf(true) }
    var disconnectPolicy by remember { mutableStateOf(DisconnectPolicy.AUTO_BOT_60S) }

    // Stats preview dialog, Game Rules dialog, collapsible Game Mode options & profile switcher
    var showStatsDialog by remember { mutableStateOf(false) }
    var showRulesDialog by remember { mutableStateOf(false) }
    var isMatchOptionsExpanded by remember { mutableStateOf(false) }
    var isOptionsExpanded by remember { mutableStateOf(false) }
    var showProfilesExpanded by remember(activeSession) {
        mutableStateOf(activeSession !is ActiveSession.SignedIn)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.radialGradient(colors = listOf(EmeraldFelt, EmeraldFeltDark), radius = 1200f))
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = SpadesVectors.Spade,
                        contentDescription = null,
                        tint = Color(0xFF66BB6A),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "HOLLAHARD SPADES",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                        color = GoldAccent
                    )
                    Icon(
                        imageVector = SpadesVectors.Spade,
                        contentDescription = null,
                        tint = Color(0xFF66BB6A),
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = "Player Profile & Match Setup",
                    fontSize = 11.5.sp,
                    color = Color.LightGray
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Unified Compact Profile Header (merges Signed-in banner + Profile Switcher to save ~110dp)
                if (activeSession is ActiveSession.SignedIn) {
                    val p = activeSession.profile
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xCC06231B)),
                        border = BorderStroke(1.5.dp, GoldAccent)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = p.username,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GoldAccent
                                )
                                Text(
                                    text = "${p.stats.gamesWon}W-${p.stats.gamesLost}L (${p.stats.winRatePercent}%) • AI ${p.partnerModel.syncPercent}%",
                                    fontSize = 10.5.sp,
                                    color = Color.LightGray
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { showStatsDialog = true },
                                    border = BorderStroke(1.dp, GoldAccent),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 40.dp)
                                ) {
                                    Text("Stats", color = GoldAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        if (selectedTab != LobbyTab.PROFILES) {
                                            selectedTab = LobbyTab.PROFILES
                                            showProfilesExpanded = true
                                        } else {
                                            showProfilesExpanded = !showProfilesExpanded
                                        }
                                    },
                                    border = BorderStroke(1.dp, Color.Gray),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 40.dp)
                                ) {
                                    Text(
                                        text = if (showProfilesExpanded && selectedTab == LobbyTab.PROFILES) "Hide ▲" else "Switch ▾",
                                        color = Color.LightGray,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

            // Resumable Interrupted Match Banner (if user closed mid-hand)
            if (resumableMatch != null) {
                val gs = resumableMatch.gameState
                val ns = gs.teamScores[com.spades.game.core.model.Team.NORTH_SOUTH] ?: 0
                val ew = gs.teamScores[com.spades.game.core.model.Team.EAST_WEST] ?: 0
                val phaseLabel = when (gs.phase) {
                    GamePhase.BIDDING -> "Bidding"
                    GamePhase.PLAYING -> "Trick #${gs.currentTrick.trickNumber}"
                    GamePhase.ROUND_ENDED -> "Round Summary"
                    else -> "In Progress"
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xEE144736)),
                    border = BorderStroke(2.dp, GoldAccent)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "⏸ INTERRUPTED HAND SAVED",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = GoldAccent
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        val scoreLabel = if (gs.isCutthroat) {
                            val you = gs.playerScores[PlayerPosition.SOUTH] ?: 0
                            val top = gs.playerScores.values.maxOrNull() ?: 0
                            "Cutthroat • You $you pts (Leader $top pts)"
                        } else {
                            "US $ns pts vs THEM $ew pts"
                        }
                        Text(
                            text = "Round ${gs.roundNumber} ($phaseLabel) • $scoreLabel",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onResumeMatch,
                                colors = ButtonDefaults.buttonColors(containerColor = GoldAccent),
                                modifier = Modifier.weight(1.6f)
                            ) {
                                Text(
                                    text = "▶ RESUME HAND",
                                    color = Color.Black,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                            OutlinedButton(
                                onClick = onDiscardSavedMatch,
                                border = BorderStroke(1.dp, Color.Gray),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Discard", color = Color.LightGray, fontSize = 11.sp)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Tab Selector: Compact Monochrome Vector Tabs (42dp height)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0x66000000))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LobbyTabButton(
                    label = "Local",
                    icon = SpadesVectors.Lock,
                    selected = selectedTab == LobbyTab.PROFILES,
                    onClick = {
                        selectedTab = LobbyTab.PROFILES
                        localValidationError = null
                        onClearError()
                        onClearOnlineError()
                    },
                    modifier = Modifier.weight(1f)
                )
                LobbyTabButton(
                    label = "Friends",
                    icon = SpadesVectors.Friends,
                    selected = selectedTab == LobbyTab.ONLINE,
                    badge = "BETA",
                    onClick = {
                        selectedTab = LobbyTab.ONLINE
                        localValidationError = null
                        onClearError()
                        onClearOnlineError()
                    },
                    modifier = Modifier.weight(1f)
                )
                LobbyTabButton(
                    label = "Guest",
                    icon = SpadesVectors.GuestDice,
                    selected = selectedTab == LobbyTab.GUEST,
                    onClick = {
                        selectedTab = LobbyTab.GUEST
                        localValidationError = null
                        onClearError()
                        onClearOnlineError()
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xCC06231B)),
                border = BorderStroke(1.dp, Color(0x33FFFFFF))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    val displayError = localValidationError ?: authError
                    if (displayError != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xCC8E0000))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(text = displayError, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    if (selectedTab == LobbyTab.PROFILES) {
                        // Saved Profiles List (collapsible when already signed in to avoid duplicate cards)
                        if (savedProfiles.isNotEmpty() && showProfilesExpanded) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "SAVED PROFILES",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.LightGray
                                )
                                if (activeSession is ActiveSession.SignedIn) {
                                    Text(
                                        text = "Sign Out",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFFF8A80),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { onSignOut() }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))

                            savedProfiles.forEach { profile ->
                                val isActive = (activeSession as? ActiveSession.SignedIn)?.profile?.id == profile.id
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isActive) Color(0x44FFD700) else Color(0x22FFFFFF))
                                        .clickable {
                                            onClearError()
                                            localValidationError = null
                                            if (!isActive) {
                                                onSignInProfile(profile.id, "")
                                                showProfilesExpanded = false
                                            }
                                        }
                                        .padding(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (isActive) "✓ ${profile.username}" else "👤 ${profile.username}",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isActive) GoldAccent else Color.White
                                            )
                                            Text(
                                                text = "${profile.stats.gamesWon}W - ${profile.stats.gamesLost}L (${profile.stats.winRatePercent}%) • AI ${profile.partnerModel.learningStatusLabel}",
                                                fontSize = 10.5.sp,
                                                color = Color.LightGray
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = if (isActive) "ACTIVE" else "PLAY",
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isActive) GoldAccent else Color(0xFF80CBC4)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(0x55B71C1C))
                                                    .clickable {
                                                        onClearError()
                                                        localValidationError = null
                                                        deletingProfile = profile
                                                        deletePin = ""
                                                        deleteError = null
                                                    }
                                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = "Delete",
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFFFFCDD2)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        // Create New Profile Section
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showCreateForm = !showCreateForm
                                    localValidationError = null
                                    onClearError()
                                }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "+ Create New Local Profile",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = GoldAccent
                            )
                            Text(
                                text = if (showCreateForm) "▲" else "▼",
                                color = GoldAccent,
                                fontSize = 12.sp
                            )
                        }

                        if (showCreateForm) {
                            Spacer(modifier = Modifier.height(6.dp))
                            LobbyTextField(
                                value = newUsername,
                                onValueChange = { if (it.length <= 16) newUsername = it },
                                label = "Username (2–16 chars)",
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    localValidationError = null
                                    if (onCreateProfile(newUsername, "")) {
                                        newUsername = ""
                                        newPin = ""
                                        confirmPin = ""
                                        showCreateForm = false
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = GoldAccent),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Create Profile & Sign In", color = Color.Black, fontWeight = FontWeight.Bold)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = Color(0x22FFFFFF))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Switch to Friends (Beta) to host an invite-only private table or join via invite link!",
                            fontSize = 10.5.sp,
                            color = Color(0xFF80CBC4)
                        )
                    } else if (selectedTab == LobbyTab.ONLINE) {
                        // Multiplayer Beta Notice Banner
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0x33FFD700))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(GoldAccent)
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "BETA",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFF111111)
                                )
                            }
                            Text(
                                text = "Multiplayer mode is in Beta — expect occasional reconnects or brief server wake-up delays.",
                                fontSize = 10.sp,
                                color = Color(0xFFFFF8E1),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (onlineError != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xCC8E0000))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(text = onlineError, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        if (onlineAuthSession == null) {
                            Text(
                                text = "FRIENDS-ONLY PRIVATE BOOTH",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = GoldAccent
                            )
                            Text(
                                text = "No Google/Facebook login required • Invite-only rooms • Zero opponent card leaks",
                                fontSize = 10.sp,
                                color = Color.LightGray
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            LobbyTextField(
                                value = onlineHandleInput,
                                onValueChange = { if (it.length <= 16) onlineHandleInput = it },
                                label = "Your Display Name (2–16 chars)",
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    onServerUrlChanged(serverUrlInput)
                                    onSignInFriendBooth(onlineHandleInput, serverUrlInput)
                                },
                                enabled = !onlineLoading,
                                colors = ButtonDefaults.buttonColors(containerColor = GoldAccent),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (onlineLoading) "Connecting..." else "🤝 ENTER FRIENDS BOOTH",
                                    color = Color.Black,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (showServerConfig) "▲ Hide Room Server URL" else "⚙ Room Server (${serverUrlInput})",
                                fontSize = 10.5.sp,
                                color = Color(0xFF80CBC4),
                                modifier = Modifier.clickable { showServerConfig = !showServerConfig }
                            )
                            if (showServerConfig) {
                                Spacer(modifier = Modifier.height(6.dp))
                                LobbyTextField(
                                    value = serverUrlInput,
                                    onValueChange = {
                                        serverUrlInput = it
                                        onServerUrlChanged(it)
                                    },
                                    label = "Room Server URL (https://...)",
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else if (onlineRoom == null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "🤝 ${onlineAuthSession.displayName}",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GoldAccent
                                    )
                                    Text(
                                        text = if (onlineConnected) "● Booth Ready (Encrypted Session)" else "○ Invite-Only Lobby",
                                        fontSize = 10.sp,
                                        color = Color(0xFF80CBC4)
                                    )
                                }
                                OutlinedButton(
                                    onClick = onSignOutOnline,
                                    border = BorderStroke(1.dp, Color(0xFFE57373))
                                ) {
                                    Text("Exit & Disconnect", color = Color(0xFFFFAB91), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            if (!onlineAuthSession.lastRoomCode.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = onReconnectOnlineRoom,
                                    border = BorderStroke(1.dp, GoldAccent),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("↻ Reconnect Table ${onlineAuthSession.lastRoomCode}", color = GoldAccent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = Color(0x22FFFFFF))
                            Spacer(modifier = Modifier.height(8.dp))

                            Text("JOIN WITH INVITE CODE OR LINK", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color.LightGray)
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LobbyTextField(
                                    value = joinCodeInput,
                                    onValueChange = { raw ->
                                        val clean = raw.uppercase().filter { it.isLetterOrDigit() }.take(7)
                                        joinCodeInput = if (clean.length > 3) {
                                            "${clean.substring(0, 3)}-${clean.substring(3)}"
                                        } else {
                                            clean
                                        }
                                    },
                                    label = "SPD-XXXX",
                                    modifier = Modifier.weight(1.2f)
                                )
                                LobbyTextField(
                                    value = joinPasscodeInput,
                                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) joinPasscodeInput = it },
                                    label = "PIN",
                                    isPin = true,
                                    modifier = Modifier.weight(0.9f)
                                )
                                Button(
                                    onClick = {
                                        onClearPendingInvite()
                                        onJoinFriendsRoom(joinCodeInput, joinPasscodeInput)
                                    },
                                    enabled = !onlineLoading,
                                    colors = ButtonDefaults.buttonColors(containerColor = GoldAccent)
                                ) {
                                    Text("Join", color = Color.Black, fontWeight = FontWeight.Bold)
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = Color(0x22FFFFFF))
                            Spacer(modifier = Modifier.height(8.dp))

                            Text("HOST PRIVATE FRIENDS TABLE (1v1 / 2v2 / MIX)", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = GoldAccent)
                            Spacer(modifier = Modifier.height(6.dp))
                            // Locked House Rules for the room
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ChoicePill(
                                    label = if (allowNilRule) "Nil ON" else "Nil OFF",
                                    selected = allowNilRule,
                                    onClick = { allowNilRule = !allowNilRule },
                                    modifier = Modifier.weight(1f)
                                )
                                ChoicePill(
                                    label = if (allowBlindNilRule) "B.Nil ON" else "B.Nil OFF",
                                    selected = allowBlindNilRule,
                                    onClick = { allowBlindNilRule = !allowBlindNilRule },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ChoicePill(
                                    label = if (bagPenaltyRule) "10-Bag -100" else "No Bag Pen",
                                    selected = bagPenaltyRule,
                                    onClick = { bagPenaltyRule = !bagPenaltyRule },
                                    modifier = Modifier.weight(1f)
                                )
                                ChoicePill(
                                    label = if (firstHandBostonRule) "1st Boston ON" else "Boston OFF",
                                    selected = firstHandBostonRule,
                                    onClick = { firstHandBostonRule = !firstHandBostonRule },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text("ON FRIEND DISCONNECT", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.LightGray)
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                DisconnectPolicy.entries.forEach { policy ->
                                    val shortLabel = when (policy) {
                                        DisconnectPolicy.AUTO_BOT_30S -> "Bot 30s"
                                        DisconnectPolicy.AUTO_BOT_60S -> "Bot 60s"
                                        DisconnectPolicy.PAUSE_FOR_RECONNECT -> "Pause"
                                    }
                                    ChoicePill(
                                        label = shortLabel,
                                        selected = disconnectPolicy == policy,
                                        onClick = { disconnectPolicy = policy },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LobbyTextField(
                                    value = hostPasscodeInput,
                                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) hostPasscodeInput = it },
                                    label = "Optional 4-Digit PIN",
                                    isPin = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = {
                                        onCreateFriendsRoom(
                                            RoomHouseRules(
                                                gameMode = selectedMode,
                                                jokerMode = selectedJokerMode,
                                                cutthroatBagLimit = cutthroatBagLimit,
                                                targetWinningScore = targetWinningScore,
                                                allowNil = allowNilRule,
                                                allowBlindNil = allowBlindNilRule,
                                                bagPenaltyEnabled = bagPenaltyRule,
                                                firstHandBoston = firstHandBostonRule
                                            ),
                                            disconnectPolicy,
                                            hostPasscodeInput
                                        )
                                    },
                                    enabled = !onlineLoading,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1B5E20))
                                ) {
                                    Text("Host Table", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        } else {
                            // Inside Friends-Only Private Waiting Room (ANY seated friend can invite more friends!)
                            val isHost = onlineRoom.hostSeat == mySeat
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "TABLE ${onlineRoom.roomCode}",
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Black,
                                        color = GoldAccent
                                    )
                                    val jokerStr = if (onlineRoom.houseRules.jokerMode != JokerMode.NONE) {
                                        " • ${onlineRoom.houseRules.jokerMode.shortLabel}"
                                    } else ""
                                    Text(
                                        text = "${onlineRoom.houseRules.gameMode.displayName}$jokerStr • /${onlineRoom.houseRules.targetWinningScore} • 15s Timer",
                                        fontSize = 10.sp,
                                        color = Color.LightGray
                                    )
                                }
                                Button(
                                    onClick = {
                                        val shareText = "Join my Hollahard Spades table! Code: ${onlineRoom.roomCode}\nLink: ${onlineRoom.inviteUrl}"
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "Spades Invite: ${onlineRoom.roomCode}")
                                            putExtra(Intent.EXTRA_TEXT, shareText)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Invite Friend to Spades"))
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1565C0))
                                ) {
                                    Text("📤 Share Invite", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (onlineRoom.houseRules.gameMode.isCutthroat) {
                                    "Tap an empty seat (Solo Free-for-All — no teams):"
                                } else {
                                    "Tap an empty seat to pair with your partner (N/S vs E/W):"
                                },
                                fontSize = 10.5.sp,
                                color = Color(0xFF80CBC4)
                            )
                            Spacer(modifier = Modifier.height(6.dp))

                            // 4-Seat Table Arrangement (North, West, East, South)
                            listOf(PlayerPosition.NORTH, PlayerPosition.WEST, PlayerPosition.EAST, PlayerPosition.SOUTH).forEach { pos ->
                                val seatInfo = onlineRoom.seats.first { it.seat == pos }
                                val isYou = seatInfo.seat == mySeat
                                val teamTag = when {
                                    onlineRoom.houseRules.gameMode.isCutthroat -> "Solo Seat"
                                    pos.team == com.spades.game.core.model.Team.NORTH_SOUTH -> "US Team"
                                    else -> "THEM Team"
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isYou) Color(0x44FFD700) else Color(0x22FFFFFF))
                                        .clickable(enabled = !seatInfo.isHuman && !isYou) {
                                            onClaimOnlineSeat(pos)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${pos.name} ($teamTag): ${seatInfo.displayName}${if (isYou) " (You)" else ""}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isYou) GoldAccent else Color.White
                                        )
                                        Text(
                                            text = when {
                                                seatInfo.isHuman -> if (seatInfo.isConnected) "● Human Ready" else "○ Reconnecting"
                                                seatInfo.seatMode == SeatMode.RESERVED_OPEN -> "⏳ Reserved for Friend (Tap to Sit)"
                                                else -> "🤖 AI Bot Fill (Tap to Sit)"
                                            },
                                            fontSize = 10.sp,
                                            color = Color(0xFF80CBC4)
                                        )
                                    }
                                    if (isHost && !seatInfo.isHuman) {
                                        val nextMode = if (seatInfo.seatMode == SeatMode.BOT_FILL) SeatMode.RESERVED_OPEN else SeatMode.BOT_FILL
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color(0x44000000))
                                                .clickable { onSetOnlineSeatMode(pos, nextMode) }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = if (seatInfo.seatMode == SeatMode.BOT_FILL) "Hold Seat" else "Fill w/ Bot",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = GoldAccent
                                            )
                                        }
                                    }
                                }
                            }

                            if (isHost) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    DisconnectPolicy.entries.forEach { policy ->
                                        val shortLabel = when (policy) {
                                            DisconnectPolicy.AUTO_BOT_30S -> "Drop: Bot 30s"
                                            DisconnectPolicy.AUTO_BOT_60S -> "Drop: Bot 60s"
                                            DisconnectPolicy.PAUSE_FOR_RECONNECT -> "Drop: Pause"
                                        }
                                        ChoicePill(
                                            label = shortLabel,
                                            selected = onlineRoom.disconnectPolicy == policy,
                                            onClick = { onSetOnlineDisconnectPolicy(policy) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onLeaveOnlineRoom,
                                    border = BorderStroke(1.dp, Color(0xFFE57373)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Exit & Disconnect", color = Color(0xFFFFAB91), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                if (isHost) {
                                    Button(
                                        onClick = onStartOnlineRoomMatch,
                                        colors = ButtonDefaults.buttonColors(containerColor = GoldAccent),
                                        modifier = Modifier.weight(1.6f)
                                    ) {
                                        Text("▶ READY & DEAL", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    } else {
                        // Guest Tab
                        Text(
                            text = "ENTER YOUR GUEST NAME",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.LightGray
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LobbyTextField(
                            value = guestNameInput,
                            onValueChange = { if (it.length <= 16) guestNameInput = it },
                            label = "Your Display Name",
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "3 random bot players will join the table. Guest games do not save win/loss stats.",
                            fontSize = 11.sp,
                            color = Color.LightGray
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Match Options: Collapsible Game Mode dropdown (Joker Deck, AI Difficulty, Winning Score, Table Theme)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xCC06231B)),
                border = BorderStroke(1.dp, Color(0x33FFFFFF))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { isMatchOptionsExpanded = !isMatchOptionsExpanded }
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "GAME MODE: ${selectedMode.displayName.uppercase()}",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Black,
                                color = GoldAccent
                            )
                            Text(
                                text = "${selectedJokerMode.shortLabel} • ${selectedDifficulty.displayName} • $targetWinningScore pts • ${tableTheme.displayName}",
                                fontSize = 9.5.sp,
                                color = Color.LightGray,
                                maxLines = 1
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0x33FFD700))
                                    .clickable { showRulesDialog = true }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "📖 Rules",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = GoldAccent
                                )
                            }
                            Text(
                                text = if (isMatchOptionsExpanded) "▲" else "▼",
                                color = GoldAccent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (isMatchOptionsExpanded) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GameMode.entries.forEach { mode ->
                            val selected = mode == selectedMode
                            ChoicePill(
                                label = mode.displayName,
                                selected = selected,
                                onClick = {
                                    selectedMode = mode
                                    onGameModeSelected(mode)
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "JOKER DECK",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.LightGray
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        JokerMode.entries.forEach { jm ->
                            ChoicePill(
                                label = jm.shortLabel,
                                selected = jm == selectedJokerMode,
                                onClick = {
                                    selectedJokerMode = jm
                                    onJokerModeSelected(jm)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Text(
                        text = selectedJokerMode.description,
                        fontSize = 9.5.sp,
                        color = Color.LightGray.copy(alpha = 0.85f),
                        modifier = Modifier.padding(top = 3.dp)
                    )

                    if (selectedMode.isCutthroat) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "CUTTHROAT BAG LIMIT (-100 PENALTY)",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.LightGray
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(10, 5).forEach { limit ->
                                ChoicePill(
                                    label = "$limit Bags",
                                    selected = limit == cutthroatBagLimit,
                                    onClick = { onCutthroatBagLimitSelected(limit) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "AI DIFFICULTY",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.LightGray
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AiDifficulty.entries.forEach { diff ->
                            ChoicePill(
                                label = diff.displayName,
                                selected = diff == selectedDifficulty,
                                onClick = {
                                    selectedDifficulty = diff
                                    onDifficultySelected(diff)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "WINNING SCORE",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.LightGray
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ScoreCalculator.TARGET_SCORE_OPTIONS.forEach { target ->
                            ChoicePill(
                                label = "$target pts",
                                selected = target == targetWinningScore,
                                onClick = { onTargetWinningScoreSelected(target) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Table Theme Selection (Classic Wood, Casino Royal, Steel Lounge)
                    Text(
                        text = "TABLE THEME",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.LightGray
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TableTheme.entries.forEach { theme ->
                            ChoicePill(
                                label = theme.displayName,
                                selected = theme == tableTheme,
                                onClick = { onTableThemeSelected(theme) },
                                fontSizeSp = 10f,
                                horizontalPaddingDp = 6f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Text(
                        text = tableTheme.description,
                        fontSize = 9.5.sp,
                        color = Color.LightGray.copy(alpha = 0.85f),
                        modifier = Modifier.padding(top = 3.dp)
                    )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Options Card: Sound Effects, Table Animations & Turn Timer
            val isMultiplayer = matchPlayMode.isMultiplayer
            val timerEffective = isMultiplayer || turnTimerEnabledInSolo
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xCC06231B)),
                border = BorderStroke(1.dp, Color(0x33FFFFFF))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { isOptionsExpanded = !isOptionsExpanded }
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "OPTIONS",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Black,
                                color = GoldAccent
                            )
                            val soundSummary = if (isMuted) "Sound OFF" else "Sound ON"
                            val animSummary = if (tableAnimationsEnabled) "Animations ON" else "Animations OFF"
                            val timerSummary = when {
                                isMultiplayer -> "Timer AUTO (${turnTimerDurationSeconds}s)"
                                turnTimerEnabledInSolo -> "Timer ${turnTimerDurationSeconds}s"
                                else -> "Timer OFF"
                            }
                            Text(
                                text = "$soundSummary • $animSummary • $timerSummary",
                                fontSize = 9.5.sp,
                                color = Color.LightGray,
                                maxLines = 1
                            )
                        }
                        Text(
                            text = if (isOptionsExpanded) "▲" else "▼",
                            color = GoldAccent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (isOptionsExpanded) {
                        Spacer(modifier = Modifier.height(10.dp))

                        // Sound Effects Toggle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0x22FFFFFF))
                                .clickable { onToggleMute() }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "SOUND EFFECTS",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.LightGray
                            )
                            Text(
                                text = if (isMuted) "🔇 MUTED" else "🔊 ON",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isMuted) Color(0xFFFF7043) else Color(0xFF81C784)
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Table Animations Toggle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0x22FFFFFF))
                                .clickable { onToggleTableAnimations() }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "ANIMATIONS",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.LightGray
                                )
                                Text(
                                    text = "Ignores system animator scale",
                                    fontSize = 9.5.sp,
                                    color = Color.LightGray.copy(alpha = 0.75f)
                                )
                            }
                            Text(
                                text = if (tableAnimationsEnabled) "✨ ON" else "OFF",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (tableAnimationsEnabled) Color(0xFF81C784) else Color(0xFFFF7043)
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Turn Timer Setup (Optional in Solo, Auto-ON in Local & Online Multiplayer)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0x22FFFFFF))
                                .then(
                                    if (!isMultiplayer) Modifier.clickable { onToggleSoloTimer(!turnTimerEnabledInSolo) }
                                    else Modifier
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "TURN TIMER",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.LightGray
                                )
                                Text(
                                    text = if (isMultiplayer) "Auto-ON (33s bid / ${turnTimerDurationSeconds}s play)" else "Solo optional (33s bid / ${turnTimerDurationSeconds}s play)",
                                    fontSize = 9.5.sp,
                                    color = Color.LightGray.copy(alpha = 0.75f)
                                )
                            }
                            Text(
                                text = when {
                                    isMultiplayer -> "🔒 AUTO-ON"
                                    turnTimerEnabledInSolo -> "⏱ ON"
                                    else -> "OFF"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (timerEffective) GoldAccent else Color.LightGray
                            )
                        }

                        if (timerEffective) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(10, 15, 18, 20, 30).forEach { seconds ->
                                    ChoicePill(
                                        label = "${seconds}s",
                                        selected = seconds == turnTimerDurationSeconds,
                                        onClick = { onTimerDurationSelected(seconds) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Privacy Policy",
                                fontSize = 10.sp,
                                color = Color(0xFF80CBC4),
                                textDecoration = TextDecoration.Underline,
                                modifier = Modifier
                                    .clickable {
                                        runCatching {
                                            context.startActivity(
                                                Intent(
                                                    Intent.ACTION_VIEW,
                                                    Uri.parse("https://hollahard-spades-server.onrender.com/privacy")
                                                )
                                            )
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            }

            // Bottom-Pinned Primary CTA (stays above bottom gesture bar on 6.1" & S26 Ultra)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(EmeraldFeltDark.copy(alpha = 0.94f))
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Button(
                    onClick = {
                        if (selectedTab == LobbyTab.GUEST) {
                            onPlayAsGuest(guestNameInput)
                            onStartMatch(selectedMode, selectedDifficulty)
                        } else {
                            if (activeSession is ActiveSession.SignedIn) {
                                onStartMatch(selectedMode, selectedDifficulty)
                            } else {
                                localValidationError = "Sign in to a profile, create one, or switch to Play as Guest."
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldAccent),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    val ctaText = when {
                        selectedTab == LobbyTab.GUEST -> {
                            val name = guestNameInput.trim().ifBlank { "Guest" }
                            "DEAL CARDS AS ${name.uppercase()}"
                        }
                        activeSession is ActiveSession.SignedIn -> {
                            "DEAL CARDS AS ${activeSession.profile.username.uppercase()}"
                        }
                        else -> "SELECT A PROFILE TO PLAY"
                    }
                    Text(
                        text = ctaText,
                        color = Color(0xFF111111),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }
        }

        if (showRulesDialog) {
            GameRulesDialog(
                initialMode = selectedMode,
                jokerMode = selectedJokerMode,
                onDismiss = { showRulesDialog = false }
            )
        }

        if (showStatsDialog) {
            ProfileStatsDialog(
                session = activeSession,
                onSwitchProfileOrLobby = { showStatsDialog = false },
                onDeleteProfile = { id, pin ->
                    val deleted = onDeleteProfile(id, pin)
                    if (deleted) {
                        unlockingProfile = null
                        deletingProfile = null
                    }
                    deleted
                },
                onDismiss = { showStatsDialog = false }
            )
        }

        deletingProfile?.let { targetProfile ->
            androidx.compose.ui.window.Dialog(onDismissRequest = { deletingProfile = null }) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = EmeraldFeltDark),
                    border = BorderStroke(1.5.dp, Color(0xFFEF5350))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Delete \"${targetProfile.username}\"?",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFFFF8A80)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "This permanently removes career stats and all adaptive AI learning for this profile. You can create a fresh profile anytime.",
                            fontSize = 12.sp,
                            color = Color.LightGray
                        )
                        if (deleteError != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = deleteError!!,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFF8A80)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    deletingProfile = null
                                    deletePin = ""
                                    deleteError = null
                                },
                                border = BorderStroke(1.dp, Color.Gray),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Cancel", color = Color.LightGray, fontSize = 12.sp)
                            }
                            Button(
                                onClick = {
                                    if (onDeleteProfile(targetProfile.id, "")) {
                                        if (unlockingProfile?.id == targetProfile.id) {
                                            unlockingProfile = null
                                            unlockPin = ""
                                        }
                                        deletingProfile = null
                                        deletePin = ""
                                        deleteError = null
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Delete Profile", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LobbyTabButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null
) {
    val contentColor = if (selected) Color(0xFF111111) else Color.White
    Box(
        modifier = modifier
            .heightIn(min = 42.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) GoldAccent else Color.Transparent)
            .clickable { onClick() }
            .padding(vertical = 8.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                color = contentColor
            )
            if (badge != null) {
                Spacer(modifier = Modifier.width(3.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (selected) Color(0xFF111111) else GoldAccent)
                        .padding(horizontal = 3.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = badge,
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Black,
                        color = if (selected) GoldAccent else Color(0xFF111111)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChoicePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fontSizeSp: Float = 11.5f,
    horizontalPaddingDp: Float = 10f
) {
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) GoldAccent else Color(0x33FFFFFF))
            .clickable { onClick() }
            .padding(horizontal = horizontalPaddingDp.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = fontSizeSp.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            color = if (selected) Color(0xFF111111) else Color.White
        )
    }
}

@Composable
private fun LobbyTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isPin: Boolean = false,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 11.sp) },
        singleLine = true,
        visualTransformation = if (isPin) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = if (isPin) KeyboardOptions(keyboardType = KeyboardType.NumberPassword) else KeyboardOptions.Default,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = GoldAccent,
            unfocusedBorderColor = Color(0x66FFFFFF),
            focusedLabelColor = GoldAccent,
            unfocusedLabelColor = Color.LightGray,
            cursorColor = GoldAccent
        ),
        modifier = modifier
    )
}
