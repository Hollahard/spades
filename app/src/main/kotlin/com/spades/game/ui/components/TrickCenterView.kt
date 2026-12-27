package com.spades.game.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spades.game.core.model.JokerMode
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Rank
import com.spades.game.core.model.Trick
import com.spades.game.core.rules.TrickResolver
import com.spades.game.ui.theme.EmeraldFelt
import com.spades.game.ui.theme.EmeraldFeltDark
import com.spades.game.ui.theme.FeltAccent
import com.spades.game.ui.theme.GoldAccent
import com.spades.game.ui.theme.PokerGreenCenter

@Composable
fun TrickCenterView(
    trick: Trick,
    spadesBroken: Boolean,
    modifier: Modifier = Modifier,
    diameter: Dp = 210.dp,
    cardWidth: Dp = 48.dp,
    cardHeight: Dp = 68.dp,
    trickWinner: PlayerPosition? = null,
    isSweeping: Boolean = false,
    playerNames: Map<PlayerPosition, String> = emptyMap(),
    viewerSeat: PlayerPosition = PlayerPosition.SOUTH,
    jokerMode: JokerMode = JokerMode.NONE,
    isCutthroat: Boolean = false
) {
    val cardMargin = (diameter * 0.04f).coerceAtLeast(4.dp)
    val leftSeat = viewerSeat.next
    val topSeat = viewerSeat.partner
    val rightSeat = viewerSeat.previous

    val sweepTransition = updateTransition(targetState = isSweeping, label = "TrickSweep")
    val sweepProgress by sweepTransition.animateFloat(
        transitionSpec = {
            if (targetState) {
                tween(durationMillis = 350, easing = FastOutSlowInEasing)
            } else {
                snap()
            }
        },
        label = "SweepProgress"
    ) { sweeping ->
        if (sweeping) 1f else 0f
    }

    val maxSweepDistance = diameter * 0.85f
    val sweepOffsetX = when (trickWinner) {
        leftSeat -> -(maxSweepDistance * sweepProgress)
        rightSeat -> maxSweepDistance * sweepProgress
        else -> 0.dp
    }
    val sweepOffsetY = when (trickWinner) {
        topSeat -> -(maxSweepDistance * sweepProgress)
        viewerSeat -> maxSweepDistance * sweepProgress
        else -> 0.dp
    }
    val sweepAlpha = (1f - sweepProgress).coerceIn(0f, 1f)

    val leadSuit = trick.leadSuit
    val statusText = when {
        trickWinner != null -> {
            val winnerName = playerNames[trickWinner] ?: when (trickWinner) {
                viewerSeat -> "You"
                topSeat -> "Partner"
                leftSeat -> "Left"
                rightSeat -> "Right"
                else -> trickWinner.displayName
            }
            when {
                trickWinner == viewerSeat || winnerName.equals("You", ignoreCase = true) -> "★ You Take Book!"
                !isCutthroat && trickWinner.team == viewerSeat.team -> "★ $winnerName Takes Book!"
                else -> "$winnerName Takes Book"
            }
        }
        leadSuit != null -> "Lead: ${leadSuit.symbol}"
        spadesBroken -> "♠ Broken"
        else -> "Book #${trick.trickNumber}"
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Book/Lead announcement placed cleanly ABOVE the circular table so cards never cover it
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(if (trickWinner != null) Color(0xDD06231B) else Color(0x7706231B))
                .then(
                    if (trickWinner != null) {
                        Modifier.border(1.2.dp, GoldAccent, RoundedCornerShape(10.dp))
                    } else {
                        Modifier.border(0.8.dp, Color(0x33FFFFFF), RoundedCornerShape(10.dp))
                    }
                )
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Text(
                text = statusText,
                color = if (trickWinner != null) GoldAccent else Color.White.copy(alpha = 0.85f),
                fontSize = if (diameter < 180.dp) 11.sp else 12.5.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .size(diameter)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(PokerGreenCenter, EmeraldFelt, EmeraldFeltDark)
                    ),
                    shape = CircleShape
                )
                .border(
                    width = if (trickWinner != null) 2.5.dp else 2.dp,
                    color = if (trickWinner != null) GoldAccent.copy(alpha = 0.85f) else Color(0xFF4A2F18),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            val winningPlay = if (trick.isComplete) TrickResolver.resolveWinner(trick, jokerMode) else null

        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset(x = sweepOffsetX, y = sweepOffsetY)
                .alpha(sweepAlpha)
        ) {
            val playsByPlayer = trick.plays.associateBy { it.player }
            val isThreeJoker = jokerMode == JokerMode.THREE_JOKERS_DEUCE

            // Partner Play (Top)
            playsByPlayer[topSeat]?.let { play ->
                PlayingCardView(
                    card = play.card,
                    isFaceUp = true,
                    isHighlighted = winningPlay?.player == topSeat,
                    isDeucePromoted = isThreeJoker && play.card.isSpade && play.card.rank == Rank.TWO,
                    width = cardWidth,
                    height = cardHeight,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = cardMargin)
                )
            }

            // Viewer Play (Bottom)
            playsByPlayer[viewerSeat]?.let { play ->
                PlayingCardView(
                    card = play.card,
                    isFaceUp = true,
                    isHighlighted = winningPlay?.player == viewerSeat,
                    isDeucePromoted = isThreeJoker && play.card.isSpade && play.card.rank == Rank.TWO,
                    width = cardWidth,
                    height = cardHeight,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .offset(y = -cardMargin)
                )
            }

            // Left Seat Play
            playsByPlayer[leftSeat]?.let { play ->
                PlayingCardView(
                    card = play.card,
                    isFaceUp = true,
                    isHighlighted = winningPlay?.player == leftSeat,
                    isDeucePromoted = isThreeJoker && play.card.isSpade && play.card.rank == Rank.TWO,
                    width = cardWidth,
                    height = cardHeight,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = cardMargin)
                )
            }

            // Right Seat Play
            playsByPlayer[rightSeat]?.let { play ->
                PlayingCardView(
                    card = play.card,
                    isFaceUp = true,
                    isHighlighted = winningPlay?.player == rightSeat,
                    isDeucePromoted = isThreeJoker && play.card.isSpade && play.card.rank == Rank.TWO,
                    width = cardWidth,
                    height = cardHeight,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset(x = -cardMargin)
                )
            }
        }
        }
    }
}
