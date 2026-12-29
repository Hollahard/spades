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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.spades.game.core.model.GameMode
import com.spades.game.core.model.JokerMode
import com.spades.game.ui.theme.EmeraldFeltDark
import com.spades.game.ui.theme.GoldAccent

@Composable
fun GameRulesDialog(
    initialMode: GameMode = GameMode.STANDARD,
    jokerMode: JokerMode = JokerMode.NONE,
    onDismiss: () -> Unit
) {
    var selectedMode by remember(initialMode) { mutableStateOf(initialMode) }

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
                Text(
                    text = "📖 GAME RULES",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = GoldAccent
                )
                Text(
                    text = "Select a mode to view its bidding & scoring rules",
                    fontSize = 11.sp,
                    color = Color.LightGray
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Mode Switcher Tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GameMode.entries.forEach { mode ->
                        val active = mode == selectedMode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) GoldAccent else Color(0x33FFFFFF))
                                .clickable { selectedMode = mode }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = mode.displayName,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) Color.Black else Color.White
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = Color(0x33FFFFFF))
                Spacer(modifier = Modifier.height(10.dp))

                val (summary, bullets) = modeRulesContent(selectedMode)

                Text(
                    text = selectedMode.displayName.uppercase(),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = GoldAccent,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = summary,
                    fontSize = 12.sp,
                    color = Color.White,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))

                bullets.forEach { line ->
                    Text(
                        text = "• $line",
                        fontSize = 11.5.sp,
                        color = Color(0xFFDCE9E2),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = Color(0x33FFFFFF))
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "CORE PLAY & SCORING",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF80DEEA),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                listOf(
                    "Follow the led suit if you can; otherwise play any card, including a Spade.",
                    "Spades cannot be led until broken (unless you hold only Spades).",
                    "Making your bid scores 10 pts per trick + 1 pt per overtrick (bag).",
                    "Every 10 accumulated bags costs -100 pts (Cutthroat can use 5-bag limit).",
                    "Missing your bid costs -10 pts per trick bid.",
                    "Win targets: 200, 300, or 500 pts (matching negative score also ends the match).",
                    "First-Hand Boston: winning all 13 books in Round 1 wins the game immediately."
                ).forEach { line ->
                    Text(
                        text = "• $line",
                        fontSize = 11.sp,
                        color = Color.LightGray,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 1.5.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = Color(0x33FFFFFF))
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "JOKER DECKS (ACTIVE: ${jokerMode.shortLabel.uppercase()})",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = GoldAccent,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                listOf(
                    "No Jokers: Standard 52-card deck (A♠ is highest trump).",
                    "2 Jokers: Adds Big & Little Joker as top trumps; removes 2♣ & 2♥.",
                    "3 Jokers: Big Joker > Little Joker > 2♠ > A♠ > K♠ down to 3♠ (removes 2♣ & 2♥)."
                ).forEach { line ->
                    Text(
                        text = "• $line",
                        fontSize = 11.sp,
                        color = Color.LightGray,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 1.5.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = GoldAccent, contentColor = Color.Black),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                ) {
                    Text("GOT IT", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}

private fun modeRulesContent(mode: GameMode): Pair<String, List<String>> = when (mode) {
    GameMode.STANDARD -> Pair(
        "Classic 2v2 partnership Spades (Top & Bottom vs Left & Right).",
        listOf(
            "Teammates bid back-to-back so each team sees the other's combined contract.",
            "Bid 1–13 tricks or Nil (+100 if 0 tricks won, -100 if you win any).",
            "Blind Nil (+200 / -200) unlocks from Round 2+ when at 0, negative, or trailing by 100+ pts.",
            "Shooting the Moon (team bids 13): +200 if made, -200 if set.",
            "TRAM auto-claim activates in solo play when remaining tricks are mathematically guaranteed."
        )
    )
    GameMode.MIRROR -> Pair(
        "Exact Spades bidding — your bid is locked to the number of Spades in your hand.",
        listOf(
            "Count your Spades (plus Jokers if enabled) — that exact number is your bid.",
            "If you hold 0 Spades, your bid is automatically Nil.",
            "No manual bidding flexibility — pure card play and bag control!"
        )
    )
    GameMode.SUICIDE -> Pair(
        "High-stakes 2v2 variant where every team must split one Nil and one regular bid.",
        listOf(
            "In each partnership, exactly one player must bid Nil.",
            "The other partner must bid a regular contract (1–13) and cover the team.",
            "Partners protect the Nil bidder by winning dangerous leads and avoiding stray tricks."
        )
    )
    GameMode.WHIZ -> Pair(
        "Fast-paced bidding choice: bid your exact Spade count or take a risk on Nil.",
        listOf(
            "On your turn to bid, your only legal choices are Nil or your exact number of Spades.",
            "Holding 0 Spades forces a Nil bid.",
            "Teamwork focuses on safely making your locked count without taking extra bags."
        )
    )
    GameMode.CUTTHROAT -> Pair(
        "Solo free-for-all for 4 players — every player bids and scores independently.",
        listOf(
            "No partners! Beat all three opponents to the winning score first.",
            "Bids and scores are tracked individually for each seat.",
            "Nil (+100 / -100) and Blind Nil (Round 2+, ±200) are much riskier with no partner to cover you.",
            "Choose either 10-bag (default) or stricter 5-bag (-100 penalty) rule before dealing."
        )
    )
}
