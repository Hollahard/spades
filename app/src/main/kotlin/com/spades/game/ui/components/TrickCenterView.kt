package com.spades.game.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.spades.game.core.model.JokerMode
import com.spades.game.core.model.PlayerPosition
import com.spades.game.core.model.Rank
import com.spades.game.core.model.Trick
import com.spades.game.core.rules.TrickResolver
import com.spades.game.ui.theme.BrassGold
import com.spades.game.ui.theme.BrassGoldDark
import com.spades.game.ui.theme.EmeraldFelt
import com.spades.game.ui.theme.EmeraldFeltDark
import com.spades.game.ui.theme.FeltAccent
import com.spades.game.ui.theme.GoldAccent
import com.spades.game.ui.theme.PokerGreenCenter
import com.spades.game.ui.theme.RoyalFeltCenter
import com.spades.game.ui.theme.RoyalFeltEdge
import com.spades.game.ui.theme.RoyalFeltMid
import com.spades.game.ui.theme.SlateFeltCenter
import com.spades.game.ui.theme.SlateFeltEdge
import com.spades.game.ui.theme.SlateFeltMid
import com.spades.game.ui.theme.SteelSilver
import com.spades.game.ui.theme.SteelSilverDark
import com.spades.game.ui.theme.TableTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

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
    isCutthroat: Boolean = false,
    tableTheme: TableTheme = TableTheme.CLASSIC_WOOD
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

    val isRoyal = tableTheme == TableTheme.CASINO_ROYAL
    val isSteel = tableTheme == TableTheme.STEEL_LOUNGE
    val usesOrnateRing = isRoyal || isSteel

    Box(
        modifier = modifier,
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (!usesOrnateRing) {
                // Classic Wood: Book/Lead pill cleanly above the circular table
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (trickWinner != null) Color(0xDD06231B) else Color(0x7706231B))
                        .border(
                            width = if (trickWinner != null) 1.2.dp else 0.8.dp,
                            color = if (trickWinner != null) GoldAccent else Color(0x33FFFFFF),
                            shape = RoundedCornerShape(10.dp)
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
            } else {
                Spacer(modifier = Modifier.height(14.dp))
            }

            Box(
                modifier = Modifier
                    .size(diameter)
                    .background(
                        brush = Brush.radialGradient(
                            colors = when (tableTheme) {
                                TableTheme.CASINO_ROYAL -> listOf(RoyalFeltCenter, RoyalFeltMid, RoyalFeltEdge)
                                TableTheme.STEEL_LOUNGE -> listOf(SlateFeltCenter, SlateFeltMid, SlateFeltEdge)
                                TableTheme.CLASSIC_WOOD -> listOf(PokerGreenCenter, EmeraldFelt, EmeraldFeltDark)
                            }
                        ),
                        shape = CircleShape
                    )
                    .then(
                        if (!usesOrnateRing) {
                            Modifier.border(
                                width = if (trickWinner != null) 2.5.dp else 2.dp,
                                color = if (trickWinner != null) GoldAccent.copy(alpha = 0.85f) else Color(0xFF4A2F18),
                                shape = CircleShape
                            )
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (usesOrnateRing) {
                    // Ornate double-ring geometric filigree (gold for Casino Royal, brushed silver for Steel Lounge)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val rOuter = size.minDimension / 2f - 2.dp.toPx()
                        val rInner = rOuter - 11.dp.toPx()
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val activeRing = when {
                            trickWinner != null -> GoldAccent
                            isSteel -> SteelSilver
                            else -> BrassGold
                        }
                        val secondaryRing = if (isSteel) SteelSilverDark else BrassGoldDark

                        drawCircle(
                            color = activeRing,
                            radius = rOuter,
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )
                        drawCircle(
                            color = secondaryRing,
                            radius = rOuter - 3.dp.toPx(),
                            center = center,
                            style = Stroke(width = 1.dp.toPx())
                        )
                        drawCircle(
                            color = activeRing.copy(alpha = 0.88f),
                            radius = rInner,
                            center = center,
                            style = Stroke(width = 1.5.dp.toPx())
                        )

                        // Geometric chevron/diamond band between the concentric rings
                        val segments = if (isSteel) 16 else 32
                        val path = Path()
                        for (i in 0 until segments) {
                            val a0 = (i * 2.0 * PI) / segments
                            val aMid = ((i + 0.5) * 2.0 * PI) / segments
                            val a1 = ((i + 1) * 2.0 * PI) / segments
                            val p0 = Offset(center.x + (rInner * cos(a0)).toFloat(), center.y + (rInner * sin(a0)).toFloat())
                            val pMid = Offset(center.x + ((rOuter - 3.dp.toPx()) * cos(aMid)).toFloat(), center.y + ((rOuter - 3.dp.toPx()) * sin(aMid)).toFloat())
                            val p1 = Offset(center.x + (rInner * cos(a1)).toFloat(), center.y + (rInner * sin(a1)).toFloat())
                            if (i == 0) path.moveTo(p0.x, p0.y)
                            path.lineTo(pMid.x, pMid.y)
                            path.lineTo(p1.x, p1.y)
                        }
                        drawPath(
                            path = path,
                            color = activeRing.copy(alpha = 0.55f),
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                }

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

        if (usesOrnateRing) {
            // Pill overlapping the top edge of the ornate centerpiece ring
            Box(
                modifier = Modifier
                    .zIndex(5f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = if (isSteel) {
                                listOf(Color(0xFF3E4758), Color(0xFF1F2530))
                            } else {
                                listOf(Color(0xFF3E4528), Color(0xFF1F2C1E))
                            }
                        )
                    )
                    .border(
                        width = 1.5.dp,
                        color = when {
                            trickWinner != null -> GoldAccent
                            isSteel -> SteelSilver
                            else -> BrassGold
                        },
                        shape = RoundedCornerShape(14.dp)
                    )
                    .padding(horizontal = 16.dp, vertical = 5.dp)
            ) {
                Text(
                    text = statusText,
                    color = if (trickWinner != null) GoldAccent else Color(0xFFF5F1E0),
                    fontSize = if (diameter < 180.dp) 11.sp else 12.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}
