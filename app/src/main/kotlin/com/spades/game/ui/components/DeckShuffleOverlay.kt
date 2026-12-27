package com.spades.game.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.spades.game.ui.theme.GoldAccent
import kotlin.math.PI
import kotlin.math.sin

const val DECK_SHUFFLE_DURATION_MS = 3700

/**
 * 4-phase card shuffle animation inspired by Card_shuffle.mp4:
 * 1) Ribbon spread arc & split (0.00 - 0.24)
 * 2) Two-packet riffle interleave (0.24 - 0.50)
 * 3) High curved bridge arch (0.50 - 0.72)
 * 4) Waterfall cascade & square-up (0.72 - 1.00)
 */
@Composable
fun DeckShuffleOverlay(
    isShuffling: Boolean,
    modifier: Modifier = Modifier
) {
    val timeline = remember { Animatable(0f) }

    LaunchedEffect(isShuffling) {
        if (isShuffling) {
            timeline.snapTo(0f)
            timeline.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = DECK_SHUFFLE_DURATION_MS,
                    easing = LinearEasing
                )
            )
        }
    }

    AnimatedVisibility(
        visible = isShuffling,
        enter = fadeIn(animationSpec = tween(140)),
        exit = fadeOut(animationSpec = tween(260)),
        modifier = modifier.zIndex(20f)
    ) {
        val t = timeline.value
        val totalCards = 20

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.size(width = 240.dp, height = 148.dp),
                contentAlignment = Alignment.Center
            ) {
                for (i in 0 until totalCards) {
                    val norm = i.toFloat() / (totalCards - 1) // 0f .. 1f
                    val centered = (norm - 0.5f) * 2f         // -1f .. +1f
                    val isLeftPacket = i % 2 == 0
                    val packetRank = (i / 2).toFloat() / (totalCards / 2 - 1) // 0f (bottom) .. 1f (top)
                    val packetDir = if (isLeftPacket) -1f else 1f

                    // Compute smooth position, tilt, perspective curl, and elevation per phase
                    val xDp: Float
                    val yDp: Float
                    val rotZ: Float
                    val rotY: Float
                    val rotX: Float
                    val cardScale: Float
                    val cardZIndex: Float
                    val showEdgeFlash: Boolean

                    when {
                        // Phase 1: Ribbon Spread Arc -> Gather -> Split into 2 packets
                        t < 0.24f -> {
                            val p = (t / 0.24f).coerceIn(0f, 1f)
                            val fanAmount = when {
                                p < 0.48f -> easeOutCubic(p / 0.48f)
                                p < 0.72f -> 1f
                                else -> 1f - easeInOutCubic((p - 0.72f) / 0.28f)
                            }
                            val splitAmount = if (p > 0.72f) easeOutCubic((p - 0.72f) / 0.28f) else 0f

                            // Ribbon curve matching opening shot (sweeping C-arc across table)
                            val stagger = ((p / 0.42f) - norm * 0.45f).coerceIn(0f, 1f)
                            val ribbonX = centered * 82f * stagger * fanAmount
                            val ribbonY = (20f - sin(norm * PI).toFloat() * 34f) * stagger * fanAmount
                            val ribbonRot = centered * 24f * stagger * fanAmount

                            // Split into left & right stacks at end of Phase 1
                            val splitX = packetDir * 44f * splitAmount
                            val splitY = (-packetRank * 8f + 12f) * splitAmount
                            val splitRot = packetDir * 6f * splitAmount

                            xDp = ribbonX + splitX
                            yDp = ribbonY + splitY
                            rotZ = ribbonRot + splitRot
                            rotY = 0f
                            rotX = 10f * (1f - splitAmount)
                            cardScale = 0.96f + 0.04f * splitAmount
                            cardZIndex = i.toFloat()
                            showEdgeFlash = false
                        }

                        // Phase 2: Two-Packet Riffle Interleave (cards bend up and drop alternately)
                        t < 0.50f -> {
                            val p = ((t - 0.24f) / 0.26f).coerceIn(0f, 1f)
                            // Each card waits its turn based on packetRank (+ tiny L/R offset for true alternation)
                            val dropStart = packetRank * 0.72f + (if (isLeftPacket) 0f else 0.04f)
                            val dropP = ((p - dropStart) / 0.22f).coerceIn(0f, 1f)
                            val easedDrop = easeOutCubic(dropP)
                            val inFlight = 1f - easedDrop

                            // Un-dropped cards curl up sharply on left/right edges like thumb-bent packets
                            val curlX = packetDir * (44f * inFlight + 8f * easedDrop)
                            val curlY = (-22f - packetRank * 16f) * inFlight + (14f - i * 0.55f) * easedDrop
                            val curlRotZ = packetDir * (14f * inFlight)
                            val curlRotY = -packetDir * (46f * inFlight)

                            // Gentle flick scale during drop
                            val bounceY = -sin(dropP * PI).toFloat() * 8f

                            xDp = curlX
                            yDp = curlY + bounceY
                            rotZ = curlRotZ
                            rotY = curlRotY
                            rotX = 18f * inFlight
                            cardScale = 1f
                            cardZIndex = i.toFloat()
                            showEdgeFlash = dropP in 0.15f..0.75f
                        }

                        // Phase 3: Lift into High Curved Bridge Arch
                        t < 0.72f -> {
                            val p = ((t - 0.50f) / 0.22f).coerceIn(0f, 1f)
                            val archAmount = easeInOutCubic(p)

                            // Cards stay interlocked horizontally across the center while arching up steeply
                            val archX = centered * (18f + 36f * archAmount)
                            val archLift = -sin(norm * PI).toFloat() * 44f * archAmount
                            val archBaseY = 12f - 18f * archAmount
                            val archRotZ = centered * 26f * archAmount
                            val archRotX = (28f + sin(norm * PI).toFloat() * 24f) * archAmount

                            xDp = archX
                            yDp = archBaseY + archLift
                            rotZ = archRotZ
                            rotY = -centered * 18f * archAmount
                            rotX = archRotX
                            cardScale = 1f + sin(norm * PI).toFloat() * 0.06f * archAmount
                            cardZIndex = (totalCards - i).toFloat()
                            showEdgeFlash = false
                        }

                        // Phase 4: Waterfall Cascade & Crisp Square-Up
                        else -> {
                            val p = ((t - 0.72f) / 0.28f).coerceIn(0f, 1f)
                            // Cards fall one by one from the center of the bridge straight into a tight deck
                            val distFromCenter = kotlin.math.abs(centered)
                            val releaseStart = distFromCenter * 0.48f + (if (isLeftPacket) 0f else 0.02f)
                            val fallP = ((p - releaseStart) / 0.38f).coerceIn(0f, 1f)
                            val easedFall = easeInOutCubic(fallP)
                            val remaining = 1f - easedFall

                            val archX = centered * 54f
                            val archY = -6f - sin(norm * PI).toFloat() * 44f
                            val archRotZ = centered * 26f
                            val archRotY = -centered * 18f
                            val archRotX = 28f + sin(norm * PI).toFloat() * 24f

                            // Final crisp square-up settle (tiny vertical thickness for stacked look)
                            val squareProgress = ((p - 0.78f) / 0.22f).coerceIn(0f, 1f)
                            val targetY = (6f - i * 0.45f) * (1f - squareProgress) + (2f - i * 0.3f) * squareProgress

                            xDp = archX * remaining
                            yDp = archY * remaining + targetY * easedFall
                            rotZ = archRotZ * remaining
                            rotY = archRotY * remaining
                            rotX = archRotX * remaining
                            cardScale = 1f + sin(norm * PI).toFloat() * 0.06f * remaining
                            cardZIndex = if (fallP > 0.5f) i.toFloat() else (totalCards - i).toFloat()
                            showEdgeFlash = fallP in 0.1f..0.7f
                        }
                    }

                    // Show crisp white card rim/edge flash during fast riffle and waterfall like in the video
                    val outerBorderColor = if (showEdgeFlash) {
                        Color(0xFFF5F5F5)
                    } else {
                        Color(0xFFEAEAEA)
                    }

                    Box(
                        modifier = Modifier
                            .zIndex(cardZIndex)
                            .offset(x = xDp.dp, y = yDp.dp)
                            .graphicsLayer {
                                rotationZ = rotZ
                                rotationY = rotY
                                rotationX = rotX
                                scaleX = cardScale
                                scaleY = cardScale
                                cameraDistance = 14f * density
                            }
                            .size(width = 50.dp, height = 72.dp)
                            .shadow(elevation = 3.dp, shape = RoundedCornerShape(6.dp))
                            .clip(RoundedCornerShape(6.dp))
                            .background(outerBorderColor)
                            .padding(2.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFF142822), Color(0xFF0B1915), Color(0xFF1F3B33))
                                )
                            )
                            .border(1.dp, GoldAccent.copy(alpha = 0.85f), RoundedCornerShape(4.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 38.dp, height = 58.dp)
                                .border(0.75.dp, GoldAccent.copy(alpha = 0.42f), RoundedCornerShape(3.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "♠",
                                color = GoldAccent,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Subtle gold status pill + slim progress track
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xDD0A1914))
                    .border(1.dp, GoldAccent.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "SHUFFLING...",
                    color = GoldAccent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(3.dp))
                Box(
                    modifier = Modifier
                        .width(86.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.16f))
                ) {
                    Box(
                        modifier = Modifier
                            .width((86f * t.coerceIn(0f, 1f)).dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(GoldAccent)
                    )
                }
            }
        }
    }
}

private fun easeOutCubic(x: Float): Float {
    val inv = 1f - x.coerceIn(0f, 1f)
    return 1f - inv * inv * inv
}

private fun easeInOutCubic(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return if (c < 0.5f) {
        4f * c * c * c
    } else {
        val inv = -2f * c + 2f
        1f - (inv * inv * inv) / 2f
    }
}
