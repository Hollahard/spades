package com.spades.game.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.RoundRect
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

    val infiniteTransition = if (isTurn) rememberInfiniteTransition(label = "TurnBuzz") else null
    val sweepAngle by infiniteTransition?.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "TurnSweepAngle"
    ) ?: androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }

    val buzzAlpha by infiniteTransition?.animateFloat(
        initialValue = 0.30f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 360, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "TurnBuzzAlpha"
    ) ?: androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }

    val shape = RoundedCornerShape(10.dp)

    Box(modifier = modifier) {
        if (isTurn) {
            // Outer buzzing halo + racing electric cyan/white light ring (does not affect badge layout size)
            Canvas(modifier = Modifier.matchParentSize()) {
                val radiusPx = 10.dp.toPx()
                val glowExpand = 3.5.dp.toPx()
                val glowSize = Size(size.width + glowExpand * 2f, size.height + glowExpand * 2f)
                val glowTopLeft = Offset(-glowExpand, -glowExpand)

                // Soft buzzing neon halo
                drawRoundRect(
                    color = TurnHighlight.copy(alpha = buzzAlpha * 0.42f),
                    topLeft = glowTopLeft,
                    size = glowSize,
                    cornerRadius = CornerRadius(radiusPx + glowExpand, radiusPx + glowExpand),
                    style = Stroke(width = 5.dp.toPx())
                )

                // Secondary crisp buzz pulse
                drawRoundRect(
                    color = Color(0xFFB3E5FC).copy(alpha = buzzAlpha * 0.65f),
                    topLeft = Offset(-1.5.dp.toPx(), -1.5.dp.toPx()),
                    size = Size(size.width + 3.dp.toPx(), size.height + 3.dp.toPx()),
                    cornerRadius = CornerRadius(radiusPx + 1.5.dp.toPx(), radiusPx + 1.5.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        OutlinedCard(
            modifier = if (isTurn) {
                Modifier.drawWithContent {
                    drawContent()
                    // Trace two bright electric cyan-white chasing lights strictly along the badge border
                    val strokePx = 2.6.dp.toPx()
                    val half = strokePx / 2f
                    val radiusPx = (10.dp.toPx() - half).coerceAtLeast(1f)
                    val borderPath = Path().apply {
                        addRoundRect(
                            RoundRect(
                                left = half,
                                top = half,
                                right = size.width - half,
                                bottom = size.height - half,
                                cornerRadius = CornerRadius(radiusPx, radiusPx)
                            )
                        )
                    }
                    val pm = PathMeasure()
                    pm.setPath(borderPath, forceClosed = true)
                    val totalLen = pm.length
                    if (totalLen > 0f) {
                        val phase = (sweepAngle / 360f) * totalLen
                        val segLen = totalLen * 0.16f
                        val segPath = Path()
                        val headPath = Path()

                        for (offsetIdx in 0..1) {
                            val start = (phase + offsetIdx * (totalLen * 0.5f)) % totalLen
                            val end = start + segLen
                            segPath.reset()
                            if (end <= totalLen) {
                                pm.getSegment(start, end, segPath, true)
                            } else {
                                pm.getSegment(start, totalLen, segPath, true)
                                pm.getSegment(0f, end - totalLen, segPath, true)
                            }
                            drawPath(
                                path = segPath,
                                color = TurnHighlight.copy(alpha = 0.95f),
                                style = Stroke(width = strokePx + 1.2.dp.toPx(), cap = StrokeCap.Round)
                            )

                            val headStart = (start + segLen * 0.6f) % totalLen
                            val headEnd = headStart + segLen * 0.4f
                            headPath.reset()
                            if (headEnd <= totalLen) {
                                pm.getSegment(headStart, headEnd, headPath, true)
                            } else {
                                pm.getSegment(headStart, totalLen, headPath, true)
                                pm.getSegment(0f, headEnd - totalLen, headPath, true)
                            }
                            drawPath(
                                path = headPath,
                                color = Color(0xFFE0FFFF).copy(alpha = 0.8f + buzzAlpha * 0.2f),
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                        }
                    }
                }
            } else {
                Modifier
            },
            shape = shape,
            colors = CardDefaults.outlinedCardColors(
                containerColor = Color(0xDD0A1914)
            ),
            border = BorderStroke(borderWidth, if (isTurn) borderColor.copy(alpha = 0.55f + buzzAlpha * 0.45f) else borderColor)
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
}
