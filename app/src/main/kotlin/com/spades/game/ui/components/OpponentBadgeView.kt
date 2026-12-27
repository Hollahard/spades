package com.spades.game.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spades.game.core.model.Bid
import com.spades.game.core.model.PlayerPosition
import com.spades.game.ui.theme.GoldAccent
import com.spades.game.ui.theme.TurnHighlight

@Composable
fun PlayerBadgeView(
    position: PlayerPosition,
    cardCount: Int,
    bid: Bid?,
    tricksWon: Int,
    isTurn: Boolean,
    modifier: Modifier = Modifier,
    isCompact: Boolean = false,
    playerName: String = position.displayName,
    viewerSeat: PlayerPosition = PlayerPosition.SOUTH,
    isCutthroat: Boolean = false,
    cutthroatScore: Int? = null,
    cutthroatBags: Int? = null
) {
    val borderColor = when {
        isTurn -> TurnHighlight
        isCutthroat -> if (position == viewerSeat) GoldAccent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.25f)
        position.team == viewerSeat.team -> GoldAccent.copy(alpha = 0.6f)
        else -> Color.White.copy(alpha = 0.25f)
    }

    val borderWidth = if (isTurn) 2.dp else 1.dp

    OutlinedCard(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.outlinedCardColors(
            containerColor = Color(0xDD0A1914)
        ),
        border = BorderStroke(borderWidth, borderColor)
    ) {
        val bidStr = when (bid) {
            is Bid.Regular -> "Bid: ${bid.tricks}"
            is Bid.Nil -> "NIL"
            is Bid.BlindNil -> "B-NIL"
            null -> "Bid: -"
        }

        val isTight = isCompact || position == viewerSeat.next || position == viewerSeat.previous
        val horizontalPadding = if (isTight) 6.dp else 10.dp
        val verticalPadding = if (isTight) 3.dp else 4.dp
        val nameFontSize = if (isTight) 10.sp else 11.sp
        val statFontSize = if (isTight) 9.5.sp else 10.5.sp

        // Stack player name, current bid, books won, and remaining card count vertically for every player
        Column(
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = verticalPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = playerName,
                fontSize = nameFontSize,
                fontWeight = FontWeight.Bold,
                color = if (isTurn) TurnHighlight else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = bidStr,
                fontSize = statFontSize,
                fontWeight = FontWeight.SemiBold,
                color = GoldAccent
            )

            Text(
                text = "Won: $tricksWon",
                fontSize = statFontSize,
                color = Color(0xFF81C784)
            )

            if (isCutthroat && cutthroatScore != null) {
                val bagsSuffix = cutthroatBags?.let { " • ${it}b" } ?: ""
                Text(
                    text = "${cutthroatScore}pt$bagsSuffix",
                    fontSize = statFontSize,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF80DEEA)
                )
            }

            if (position != viewerSeat) {
                Text(
                    text = "🂠 $cardCount",
                    fontSize = statFontSize,
                    color = Color.LightGray
                )
            }
        }
    }
}
