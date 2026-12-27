package com.spades.game.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Team
import com.spades.game.core.rules.PlayerRoundScore
import com.spades.game.core.rules.TeamRoundScore
import com.spades.game.ui.theme.EmeraldFeltDark
import com.spades.game.ui.theme.GoldAccent

@Composable
fun ScoreSheetModal(
    roundSummary: Map<Team, TeamRoundScore>?,
    isGameOver: Boolean,
    winningTeam: Team?,
    onNextRound: () -> Unit,
    onNewGame: () -> Unit,
    onReturnToLobby: () -> Unit = {},
    onCleanExit: () -> Unit = {},
    rematchLabel: String = "REMATCH",
    isRematchEnabled: Boolean = true,
    playerNames: Map<PlayerPosition, String> = emptyMap(),
    targetWinningScore: Int = 500,
    isFirstHandBoston: Boolean = false,
    isCutthroat: Boolean = false,
    cutthroatRoundSummary: Map<PlayerPosition, PlayerRoundScore>? = null,
    winningPlayer: PlayerPosition? = null,
    cutthroatBagLimit: Int = 10
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val ns = roundSummary?.get(Team.NORTH_SOUTH)
    val ew = roundSummary?.get(Team.EAST_WEST)

    val southName = playerNames[PlayerPosition.SOUTH] ?: "You"
    val northName = playerNames[PlayerPosition.NORTH] ?: "Partner"
    val westName = playerNames[PlayerPosition.WEST] ?: "Left"
    val eastName = playerNames[PlayerPosition.EAST] ?: "Right"
    val usLabel = "$southName & $northName"
    val themLabel = "$westName & $eastName"

    Dialog(onDismissRequest = { /* Modal must be dismissed via button */ }) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isLandscape) 28.dp else 8.dp, vertical = if (isLandscape) 4.dp else 8.dp),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = EmeraldFeltDark),
            border = BorderStroke(2.dp, GoldAccent)
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = if (isLandscape) 10.dp else 18.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (isGameOver) "🏆 GAME OVER 🏆" else "ROUND SUMMARY",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = GoldAccent
                )
                Text(
                    text = if (isCutthroat) {
                        "Cutthroat Solo • Goal: $targetWinningScore pts"
                    } else {
                        "Winning Goal: $targetWinningScore pts"
                    },
                    fontSize = 11.sp,
                    color = Color.LightGray
                )

                if (isFirstHandBoston) {
                    Text(
                        text = "🔥 FIRST-HAND BOSTON! (13/13 BOOKS) 🔥",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        color = GoldAccent,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                if (isGameOver && isCutthroat && winningPlayer != null) {
                    val soloWinner = playerNames[winningPlayer] ?: winningPlayer.displayName
                    Text(
                        text = "${soloWinner.uppercase()} WINS!",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                } else if (isGameOver && !isCutthroat && winningTeam != null) {
                    val winnerName = if (winningTeam == Team.NORTH_SOUTH) {
                        "${usLabel.uppercase()} WIN!"
                    } else {
                        "${themLabel.uppercase()} WIN!"
                    }
                    Text(
                        text = winnerName,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (isCutthroat && cutthroatRoundSummary != null) {
                    val orderedRows = PlayerPosition.entries
                        .mapNotNull { cutthroatRoundSummary[it] }
                        .sortedByDescending { it.newTotalScore }

                    Row(
                        modifier = Modifier.fillMaxWidth().background(Color(0x33000000)).padding(vertical = 6.dp, horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Player", fontWeight = FontWeight.Bold, color = Color.LightGray, fontSize = 11.sp, modifier = Modifier.weight(1.3f))
                        Text("Bid/Won", fontWeight = FontWeight.Bold, color = Color.LightGray, fontSize = 10.5.sp, modifier = Modifier.weight(0.9f))
                        Text("Rnd", fontWeight = FontWeight.Bold, color = Color.LightGray, fontSize = 10.5.sp, modifier = Modifier.weight(0.8f))
                        Text("Bags", fontWeight = FontWeight.Bold, color = Color(0xFF80CBC4), fontSize = 10.5.sp, modifier = Modifier.weight(0.8f))
                        Text("Total", fontWeight = FontWeight.Bold, color = GoldAccent, fontSize = 11.sp, modifier = Modifier.weight(0.9f))
                    }
                    HorizontalDivider(color = Color(0x44FFFFFF))

                    orderedRows.forEach { row ->
                        val seatName = playerNames[row.player] ?: row.player.displayName
                        val isLeader = isGameOver && winningPlayer == row.player
                        val bidText = if (row.nilMade != null) {
                            "Nil/${row.tricksWon}"
                        } else {
                            "${row.contractBid}/${row.tricksWon}"
                        }
                        val rndText = if (row.roundTotal >= 0) "+${row.roundTotal}" else "${row.roundTotal}"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isLeader) Color(0x22FFD700) else Color.Transparent)
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isLeader) "★ $seatName" else seatName,
                                fontSize = 11.5.sp,
                                fontWeight = if (row.player == PlayerPosition.SOUTH || isLeader) FontWeight.Bold else FontWeight.Normal,
                                color = if (isLeader) GoldAccent else Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1.3f)
                            )
                            Text(bidText, fontSize = 11.sp, color = Color.White, modifier = Modifier.weight(0.9f))
                            Text(
                                text = rndText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (row.roundTotal >= 0) Color(0xFF81C784) else Color(0xFFFF8A80),
                                modifier = Modifier.weight(0.8f)
                            )
                            Text(
                                text = "${row.newCumulativeBags}/$cutthroatBagLimit",
                                fontSize = 10.5.sp,
                                color = Color(0xFF80CBC4),
                                modifier = Modifier.weight(0.8f)
                            )
                            Text(
                                text = "${row.newTotalScore}",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = GoldAccent,
                                modifier = Modifier.weight(0.9f)
                            )
                        }
                        HorizontalDivider(color = Color(0x22FFFFFF))
                    }
                } else {
                    // Table Header (Team Partnership)
                    Row(
                        modifier = Modifier.fillMaxWidth().background(Color(0x33000000)).padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "Category", fontWeight = FontWeight.Bold, color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.weight(1.2f))
                        Text(text = usLabel, fontWeight = FontWeight.Bold, color = GoldAccent, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(text = themLabel, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    }

                    HorizontalDivider(color = Color(0x44FFFFFF))

                    if (ns != null && ew != null) {
                        ScoreRow("Team Contract", "${ns.contractBid}", "${ew.contractBid}")
                        ScoreRow("Tricks Won", "${ns.regularTricksWon}", "${ew.regularTricksWon}")
                        ScoreRow("Contract Pts", "${ns.contractPoints}", "${ew.contractPoints}")
                        ScoreRow("Overtricks (Bags)", "+${ns.bagPoints}", "+${ew.bagPoints}")

                        if (ns.nilMade != null || ew.nilMade != null) {
                            ScoreRow(
                                "Nil Result",
                                formatNil(ns.nilBonusOrPenalty),
                                formatNil(ew.nilBonusOrPenalty)
                            )
                        }

                        if (ns.bagPenalty < 0 || ew.bagPenalty < 0) {
                            ScoreRow(
                                "Bag Penalty",
                                "${ns.bagPenalty}",
                                "${ew.bagPenalty}",
                                highlightColor = Color(0xFFFF5252)
                            )
                        }

                        HorizontalDivider(color = Color(0x66FFFFFF), modifier = Modifier.padding(vertical = 4.dp))

                        ScoreRow(
                            "Round Total",
                            (if (ns.roundTotal >= 0) "+${ns.roundTotal}" else "${ns.roundTotal}"),
                            (if (ew.roundTotal >= 0) "+${ew.roundTotal}" else "${ew.roundTotal}"),
                            isBold = true
                        )

                        ScoreRow(
                            "Cumulative Bags",
                            "${ns.newCumulativeBags} / 10",
                            "${ew.newCumulativeBags} / 10",
                            textColor = Color(0xFF80CBC4)
                        )

                        HorizontalDivider(color = GoldAccent, modifier = Modifier.padding(vertical = 6.dp))

                        ScoreRow(
                            "TOTAL SCORE",
                            "${ns.newTotalScore}",
                            "${ew.newTotalScore}",
                            isBold = true,
                            textColor = GoldAccent,
                            fontSize = 15
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                if (isGameOver) {
                    Button(
                        onClick = onNewGame,
                        enabled = isRematchEnabled,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Text(
                            text = if (isRematchEnabled) rematchLabel else "WAITING FOR HOST REMATCH...",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onReturnToLobby,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Text(
                                text = "LOBBY",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = onCleanExit,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFFEF5350).copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF8A80)),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Text(
                                text = "EXIT",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = onNextRound,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(
                            text = "NEXT ROUND",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScoreRow(
    label: String,
    nsValue: String,
    ewValue: String,
    isBold: Boolean = false,
    textColor: Color = Color.White,
    highlightColor: Color? = null,
    fontSize: Int = 12
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = fontSize.sp,
            color = Color.LightGray,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1.4f)
        )
        Text(
            text = nsValue,
            fontSize = fontSize.sp,
            color = highlightColor ?: textColor,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = ewValue,
            fontSize = fontSize.sp,
            color = highlightColor ?: textColor,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun formatNil(pts: Int): String {
    return when {
        pts > 0 -> "+$pts (Made)"
        pts < 0 -> "$pts (Failed)"
        else -> "-"
    }
}
