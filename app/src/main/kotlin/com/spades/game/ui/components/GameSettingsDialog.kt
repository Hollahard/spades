package com.spades.game.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.spades.game.core.ai.AiDifficulty
import com.spades.game.core.model.GameMode
import com.spades.game.core.model.JokerMode
import com.spades.game.core.rules.ScoreCalculator
import com.spades.game.core.state.MatchPlayMode
import com.spades.game.ui.theme.EmeraldFeltDark
import com.spades.game.ui.theme.GoldAccent
import com.spades.game.ui.theme.TableTheme

@Composable
fun GameSettingsDialog(
    currentMode: GameMode,
    currentJokerMode: JokerMode = JokerMode.NONE,
    cutthroatBagLimit: Int = ScoreCalculator.BAG_PENALTY_THRESHOLD,
    currentDifficulty: AiDifficulty,
    currentTableTheme: TableTheme = TableTheme.CLASSIC_WOOD,
    targetWinningScore: Int = ScoreCalculator.WINNING_SCORE,
    matchPlayMode: MatchPlayMode = MatchPlayMode.SOLO_AI,
    turnTimerEnabledInSolo: Boolean = false,
    turnTimerDurationSeconds: Int = 18,
    isMuted: Boolean,
    tableAnimationsEnabled: Boolean = true,
    onModeSelected: (GameMode) -> Unit,
    onJokerModeSelected: (JokerMode) -> Unit = {},
    onCutthroatBagLimitSelected: (Int) -> Unit = {},
    onDifficultySelected: (AiDifficulty) -> Unit,
    onTableThemeSelected: (TableTheme) -> Unit = {},
    onTargetWinningScoreSelected: (Int) -> Unit = {},
    onToggleSoloTimer: (Boolean) -> Unit = {},
    onTimerDurationSelected: (Int) -> Unit = {},
    onToggleMute: () -> Unit,
    onToggleTableAnimations: (() -> Unit)? = null,
    onlineRoomCode: String? = null,
    onlineInviteUrl: String? = null,
    onShareOnlineInvite: (() -> Unit)? = null,
    onOpenLobby: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var showRulesDialog by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = EmeraldFeltDark),
            border = BorderStroke(2.dp, GoldAccent)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "⚙️ GAME SETTINGS",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                    color = GoldAccent
                )

                Spacer(modifier = Modifier.height(12.dp))

                // 1. Game Mode Selection + Rules Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "HARDWOOD SPADES VARIANT",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.LightGray
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0x33FFD700))
                            .clickable { showRulesDialog = true }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "📖 Rules",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = GoldAccent
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                GameMode.entries.forEach { mode ->
                    val isSelected = mode == currentMode
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) GoldAccent else Color(0x33FFFFFF))
                            .clickable { onModeSelected(mode) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = mode.displayName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = if (isSelected) Color.Black else Color.White
                                )
                                if (isSelected) {
                                    Text(
                                        text = "✓ ACTIVE",
                                        fontWeight = FontWeight.Black,
                                        fontSize = 10.sp,
                                        color = Color.Black
                                    )
                                }
                            }
                            Text(
                                text = mode.description,
                                fontSize = 9.5.sp,
                                color = if (isSelected) Color(0xFF222222) else Color.LightGray
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = Color(0x33FFFFFF))
                Spacer(modifier = Modifier.height(10.dp))

                // 1b. Joker Deck Variant Selection
                Text(
                    text = "DECK & JOKERS",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.LightGray,
                    modifier = Modifier.align(Alignment.Start)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    JokerMode.entries.forEach { jm ->
                        val isSelected = jm == currentJokerMode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) GoldAccent else Color(0x33FFFFFF))
                                .clickable { onJokerModeSelected(jm) }
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = jm.shortLabel,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 10.sp,
                                color = if (isSelected) Color.Black else Color.White
                            )
                        }
                    }
                }
                Text(
                    text = currentJokerMode.description,
                    fontSize = 9.sp,
                    color = Color.LightGray,
                    modifier = Modifier.align(Alignment.Start).padding(top = 3.dp)
                )

                if (currentMode.isCutthroat) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "CUTTHROAT BAG PENALTY (-100)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.LightGray,
                        modifier = Modifier.align(Alignment.Start)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(10, 5).forEach { limit ->
                            val selected = limit == cutthroatBagLimit
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) GoldAccent else Color(0x33FFFFFF))
                                    .clickable { onCutthroatBagLimitSelected(limit) }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$limit Bags",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.Black else Color.White
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = Color(0x33FFFFFF))
                Spacer(modifier = Modifier.height(10.dp))

                // 2. AI Difficulty Selection
                Text(
                    text = "BOT AI DIFFICULTY",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.LightGray,
                    modifier = Modifier.align(Alignment.Start)
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AiDifficulty.entries.forEach { diff ->
                        val isSelected = diff == currentDifficulty
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) Color(0xFF1B5E20) else Color(0x33FFFFFF))
                                .clickable { onDifficultySelected(diff) }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${diff.displayName} (${(diff.optimalPlayProbability * 100).toInt()}%)",
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 10.5.sp,
                                color = if (isSelected) GoldAccent else Color.White
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = Color(0x33FFFFFF))
                Spacer(modifier = Modifier.height(10.dp))

                // 3. Winning Score Target (200, 300, or 500 pts)
                Text(
                    text = "WINNING SCORE TARGET",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.LightGray,
                    modifier = Modifier.align(Alignment.Start)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ScoreCalculator.TARGET_SCORE_OPTIONS.forEach { score ->
                        val selected = score == targetWinningScore
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) GoldAccent else Color(0x33FFFFFF))
                                .clickable { onTargetWinningScoreSelected(score) }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$score pts",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.Black else Color.White
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = Color(0x33FFFFFF))
                Spacer(modifier = Modifier.height(10.dp))

                // 4. Turn Timer Controls (Optional in Solo, Auto-ON in Local & Online Multiplayer)
                val isMultiplayer = matchPlayMode.isMultiplayer
                val timerEffective = isMultiplayer || turnTimerEnabledInSolo

                Text(
                    text = "TURN TIMER",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.LightGray,
                    modifier = Modifier.align(Alignment.Start)
                )
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x22FFFFFF))
                        .then(
                            if (!isMultiplayer) Modifier.clickable { onToggleSoloTimer(!turnTimerEnabledInSolo) }
                            else Modifier
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isMultiplayer) "Turn Timer (Multiplayer)" else "Turn Timer (Solo Mode)",
                        fontSize = 12.sp,
                        color = Color.White
                    )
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
                            val selected = seconds == turnTimerDurationSeconds
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) GoldAccent else Color(0x33FFFFFF))
                                    .clickable { onTimerDurationSelected(seconds) }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${seconds}s",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.Black else Color.White
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = Color(0x33FFFFFF))
                Spacer(modifier = Modifier.height(10.dp))

                // Table Theme Selector (Classic Wood default vs Casino Royal)
                Text(
                    text = "TABLE THEME",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.LightGray,
                    modifier = Modifier.align(Alignment.Start)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TableTheme.entries.forEach { theme ->
                        val isSelected = theme == currentTableTheme
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) GoldAccent else Color(0x33FFFFFF))
                                .clickable { onTableThemeSelected(theme) }
                                .padding(vertical = 8.dp, horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = theme.displayName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                maxLines = 1,
                                color = if (isSelected) Color.Black else Color.White
                            )
                        }
                    }
                }
                Text(
                    text = currentTableTheme.description,
                    fontSize = 9.sp,
                    color = Color.LightGray,
                    modifier = Modifier.align(Alignment.Start).padding(top = 3.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = Color(0x33FFFFFF))
                Spacer(modifier = Modifier.height(10.dp))

                // 4. Audio Sound Toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x22FFFFFF))
                        .clickable { onToggleMute() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sound Effects (Card Audio)",
                        fontSize = 12.sp,
                        color = Color.White
                    )
                    Text(
                        text = if (isMuted) "🔇 MUTED" else "🔊 ON",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isMuted) Color(0xFFFF7043) else Color(0xFF81C784)
                    )
                }

                if (onToggleTableAnimations != null) {
                    Spacer(modifier = Modifier.height(8.dp))

                    // 5. In-App Card Animations Toggle (independent of Android Developer Options scale)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x22FFFFFF))
                            .clickable { onToggleTableAnimations() }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Table Animations",
                                fontSize = 12.sp,
                                color = Color.White
                            )
                            Text(
                                text = "Ignores system animator scale",
                                fontSize = 9.5.sp,
                                color = Color.LightGray
                            )
                        }
                        Text(
                            text = if (tableAnimationsEnabled) "✨ ON" else "OFF",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (tableAnimationsEnabled) Color(0xFF81C784) else Color(0xFFFF7043)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (matchPlayMode == MatchPlayMode.ONLINE_MULTIPLAYER && !onlineInviteUrl.isNullOrBlank() && onShareOnlineInvite != null) {
                    Button(
                        onClick = onShareOnlineInvite,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF1565C0),
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                    ) {
                        Text(
                            text = "📤 SHARE INVITE (${onlineRoomCode ?: "TABLE"})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                if (onOpenLobby != null) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenLobby()
                        },
                        border = BorderStroke(1.dp, GoldAccent),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                    ) {
                        Text(
                            text = if (matchPlayMode == MatchPlayMode.ONLINE_MULTIPLAYER) {
                                "🚪 LEAVE TABLE (BOT TAKES MY SEAT)"
                            } else {
                                "👤 LOBBY / SWITCH PLAYER"
                            },
                            color = GoldAccent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = Color.Black),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                ) {
                    Text(text = "DONE", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                Spacer(modifier = Modifier.height(8.dp))

                val context = LocalContext.current
                Text(
                    text = "Privacy Policy",
                    fontSize = 10.5.sp,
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
                        .padding(vertical = 2.dp)
                )
            }
        }
    }

    if (showRulesDialog) {
        GameRulesDialog(
            initialMode = currentMode,
            jokerMode = currentJokerMode,
            onDismiss = { showRulesDialog = false }
        )
    }
}
