package com.spades.game.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import kotlin.math.abs

/**
 * Animated riffle deck-shuffle overlay centered over the table between rounds/matches.
 */
@Composable
fun DeckShuffleOverlay(
    isShuffling: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = isShuffling,
        enter = fadeIn(animationSpec = tween(140)),
        exit = fadeOut(animationSpec = tween(220)),
        modifier = modifier.zIndex(20f)
    ) {
        val transition = rememberInfiniteTransition(label = "DeckShuffle")
        // Oscillates 0 -> 1 -> 0 rapidly to simulate splitting, fanning, and interleaving the deck
        val progress by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 360, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "ShuffleProgress"
        )

        val cardCount = 6

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.size(width = 160.dp, height = 96.dp),
                contentAlignment = Alignment.Center
            ) {
                for (i in 0 until cardCount) {
                    val isLeftPacket = i % 2 == 0
                    val depthIndex = i / 2
                    val direction = if (isLeftPacket) -1f else 1f
                    // Split outward and gently tilt, then interleave back together
                    val spreadX = direction * (progress * (34f + depthIndex * 8f))
                    val liftY = -(abs(progress - 0.5f) * 0f) - (progress * (depthIndex * 3.5f)) + (if (isLeftPacket) -1f else 1f) * progress * 3f
                    val rotZ = direction * progress * (10f + depthIndex * 3f)

                    Box(
                        modifier = Modifier
                            .offset(x = spreadX.dp, y = liftY.dp)
                            .graphicsLayer {
                                rotationZ = rotZ
                            }
                            .size(width = 50.dp, height = 72.dp)
                            .shadow(elevation = 4.dp, shape = RoundedCornerShape(6.dp))
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFF142822), Color(0xFF0B1915), Color(0xFF1F3B33))
                                )
                            )
                            .border(1.4.dp, GoldAccent.copy(alpha = 0.9f), RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 40.dp, height = 62.dp)
                                .border(0.8.dp, GoldAccent.copy(alpha = 0.4f), RoundedCornerShape(4.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "♠",
                                color = GoldAccent,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xDD0A1914))
                    .border(1.dp, GoldAccent.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "SHUFFLING...",
                    color = GoldAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                )
            }
        }
    }
}
