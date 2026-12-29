package com.spades.game.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.spades.game.core.model.GameMode
import com.spades.game.core.profile.ActiveSession
import com.spades.game.ui.theme.EmeraldFeltDark
import com.spades.game.ui.theme.GoldAccent

@Composable
fun ProfileStatsDialog(
    session: ActiveSession,
    onSwitchProfileOrLobby: () -> Unit,
    onDeleteProfile: ((profileId: String, pin: String) -> Boolean)? = null,
    onDismiss: () -> Unit
) {
    var selectedModeFilter by remember { mutableStateOf<GameMode?>(null) } // null = All modes combined
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var deletePinInput by remember { mutableStateOf("") }
    var deletePinError by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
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
                when (session) {
                    is ActiveSession.SignedIn -> {
                        val profile = session.profile
                        val stats = selectedModeFilter?.let { profile.statsForMode(it) } ?: profile.stats
                        val pm = selectedModeFilter?.let { profile.partnerModelForMode(it) }
                            ?: profile.partnerModelForMode(GameMode.STANDARD)

                        Text(
                            text = "👤 ${profile.username.uppercase()}",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            color = GoldAccent
                        )
                        Text(
                            text = "Offline PIN Profile • ${selectedModeFilter?.displayName ?: "All Modes"}",
                            fontSize = 11.sp,
                            color = Color.LightGray
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Per-Mode Stats Filter Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val options: List<GameMode?> = listOf(null) + GameMode.entries
                            options.forEach { modeOpt ->
                                val active = modeOpt == selectedModeFilter
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (active) GoldAccent else Color(0x33FFFFFF))
                                        .clickable { selectedModeFilter = modeOpt }
                                        .padding(horizontal = 9.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = modeOpt?.displayName ?: "All",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (active) Color.Black else Color.White
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Summary highlight cards
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatPill("Wins", "${stats.gamesWon}", Color(0xFF4CAF50), Modifier.weight(1f))
                            StatPill("Losses", "${stats.gamesLost}", Color(0xFFE57373), Modifier.weight(1f))
                            StatPill("Win %", "${stats.winRatePercent}%", GoldAccent, Modifier.weight(1f))
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = Color(0x33FFFFFF))
                        Spacer(modifier = Modifier.height(8.dp))

                        StatRow("Games Played", "${stats.gamesPlayed}")
                        StatRow("Rounds Played", "${stats.roundsPlayed}")
                        StatRow("Current Win Streak", "${stats.currentWinStreak}")
                        StatRow("Best Win Streak", "${stats.bestWinStreak}")
                        StatRow("Highest Match Score", "${stats.highestMatchScore} pts")
                        StatRow("Total Points Scored", "${stats.cumulativePointsScored} pts")
                        StatRow("Nil Bids Made", "${stats.nilBidsMade} / ${stats.nilBidsAttempted}")
                        StatRow("Moon Shots Made", "${stats.moonShotsMade}")
                        StatRow("TRAM Claims", "${stats.tramClaims}")
                        StatRow("Total Bags Taken", "${stats.totalBags}")

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = Color(0x33FFFFFF))
                        Spacer(modifier = Modifier.height(8.dp))

                        val aiModeLabel = (selectedModeFilter ?: GameMode.STANDARD).displayName
                        Text(
                            text = "🤖 ADAPTIVE AI ($aiModeLabel)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF80DEEA),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        if (selectedModeFilter == GameMode.CUTTHROAT) {
                            StatRow("Status", "Solo mode (independent bots)")
                        } else {
                            StatRow("Learning Status", pm.learningStatusLabel)
                            StatRow("Rounds Observed", "${pm.roundsObserved} rds")
                            StatRow("Bidding Style", pm.biddingTendencyLabel)
                            StatRow("Lead Style", pm.playStyleLabel)
                            StatRow("Cut Tendency", pm.cutTendencyLabel)
                            StatRow("Discard Style", pm.discardStyleLabel)
                            StatRow("Partner Nil Cover", pm.nilCoverLabel)
                            StatRow("Opponent Counter", if (pm.isActive) "Active" else "After 3 games")
                        }

                        if (onDeleteProfile != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            if (!showDeleteConfirm) {
                                OutlinedButton(
                                    onClick = {
                                        showDeleteConfirm = true
                                        deletePinInput = ""
                                        deletePinError = null
                                    },
                                    border = BorderStroke(1.dp, Color(0xFFEF5350)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Delete Profile",
                                        color = Color(0xFFFF8A80),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0x448E0000))
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = "Delete \"${profile.username}\"? Wipes all stats & learned AI history.",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFFFFCDD2)
                                    )
                                    if (deletePinError != null) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = deletePinError!!,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFFF8A80)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    OutlinedTextField(
                                        value = deletePinInput,
                                        onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) deletePinInput = it },
                                        label = { Text("Enter 4-Digit PIN to Delete", fontSize = 11.sp) },
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation(),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White,
                                            focusedBorderColor = Color(0xFFEF5350),
                                            unfocusedBorderColor = Color(0x99EF5350),
                                            focusedLabelColor = Color(0xFFFFCDD2),
                                            unfocusedLabelColor = Color.LightGray,
                                            cursorColor = GoldAccent
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                showDeleteConfirm = false
                                                deletePinInput = ""
                                                deletePinError = null
                                            },
                                            border = BorderStroke(1.dp, Color.Gray),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Cancel", color = Color.LightGray, fontSize = 11.sp)
                                        }
                                        Button(
                                            onClick = {
                                                if (deletePinInput.length != 4) {
                                                    deletePinError = "Enter your 4-digit PIN."
                                                } else if (onDeleteProfile(profile.id, deletePinInput)) {
                                                    showDeleteConfirm = false
                                                    onDismiss()
                                                } else {
                                                    deletePinError = "Incorrect 4-digit PIN."
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Confirm Delete", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    is ActiveSession.Guest -> {
                        Text(
                            text = "🎲 GUEST SESSION",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            color = GoldAccent
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Playing as \"${session.displayName}\"",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Guest games do not record career wins, streaks, or Nil/Moon stats. Switch to the Lobby to create or sign in to a local PIN profile!",
                            fontSize = 12.sp,
                            color = Color.LightGray
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onSwitchProfileOrLobby()
                        },
                        border = BorderStroke(1.dp, GoldAccent),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Lobby / Switch",
                            color = GoldAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = GoldAccent),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Close",
                            color = Color.Black,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatPill(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(Color(0x33000000), shape = RoundedCornerShape(10.dp))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = value, fontSize = 17.sp, fontWeight = FontWeight.Black, color = valueColor)
        Text(text = label, fontSize = 10.sp, color = Color.LightGray)
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, fontSize = 12.sp, color = Color.LightGray)
        Text(text = value, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}
