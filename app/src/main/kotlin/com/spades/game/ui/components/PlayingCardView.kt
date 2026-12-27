package com.spades.game.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spades.game.core.model.Card
import com.spades.game.core.model.Rank
import com.spades.game.core.model.Suit
import com.spades.game.ui.theme.CardBack
import com.spades.game.ui.theme.CardFace
import com.spades.game.ui.theme.CardSuitBlack
import com.spades.game.ui.theme.CardSuitRed
import com.spades.game.ui.theme.GoldAccent

@Composable
fun PlayingCardView(
    card: Card,
    modifier: Modifier = Modifier,
    isFaceUp: Boolean = true,
    isLegal: Boolean = true,
    isSelected: Boolean = false,
    isHighlighted: Boolean = false,
    isDeucePromoted: Boolean = false,
    width: Dp = 68.dp,
    height: Dp = 96.dp,
    onClick: (() -> Unit)? = null
) {
    val elevationOffset by animateDpAsState(
        targetValue = if (isSelected) (-18).dp else 0.dp,
        label = "cardElevation"
    )

    val suitColor = when (card.suit) {
        Suit.HEARTS, Suit.DIAMONDS -> CardSuitRed
        Suit.CLUBS, Suit.SPADES -> CardSuitBlack
    }

    val borderStroke = when {
        isSelected || isHighlighted -> BorderStroke(2.5.dp, GoldAccent)
        isLegal && isFaceUp -> BorderStroke(1.dp, Color(0xFFCCCCCC))
        else -> BorderStroke(0.8.dp, Color(0xFF999999))
    }

    Box(
        modifier = modifier
            .offset(y = elevationOffset)
            .width(width)
            .height(height)
            .alpha(if (!isLegal && isFaceUp) 0.45f else 1.0f)
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
            )
    ) {
        if (isFaceUp) {
            OutlinedCard(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(8.dp),
                colors = CardDefaults.outlinedCardColors(containerColor = CardFace),
                border = borderStroke,
                elevation = CardDefaults.outlinedCardElevation(defaultElevation = if (isSelected) 8.dp else 2.dp)
            ) {
                val centerGlyphSize = (height.value * 0.32f).coerceIn(15f, 26f).sp
                val cornerRankSize = (height.value * 0.16f).coerceIn(9.5f, 13f).sp
                val cornerSuitSize = (height.value * 0.13f).coerceIn(8.5f, 11f).sp
                val innerPadding = (height.value * 0.04f).coerceIn(2f, 4f).dp

                if (card.isJoker) {
                    val isBig = card.rank == Rank.BIG_JOKER
                    val jokerAccent = if (isBig) Color(0xFFB71C1C) else Color(0xFF0D47A1)
                    val cornerText = if (isBig) "BJ" else "LJ"
                    val centerLabel = if (isBig) "BIG" else "LIL"

                    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                        Column(
                            modifier = Modifier.align(Alignment.TopStart),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = cornerText,
                                fontSize = (cornerRankSize.value * 0.9f).sp,
                                fontWeight = FontWeight.Black,
                                color = jokerAccent,
                                lineHeight = cornerRankSize
                            )
                            Text(
                                text = "★",
                                fontSize = cornerSuitSize,
                                color = jokerAccent,
                                lineHeight = cornerSuitSize
                            )
                        }

                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "🃏",
                                fontSize = (centerGlyphSize.value * 0.92f).sp,
                                lineHeight = centerGlyphSize
                            )
                            Text(
                                text = centerLabel,
                                fontSize = (cornerSuitSize.value * 0.85f).sp,
                                fontWeight = FontWeight.Black,
                                color = jokerAccent
                            )
                        }

                        Column(
                            modifier = Modifier.align(Alignment.BottomEnd),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = cornerText,
                                fontSize = (cornerRankSize.value * 0.9f).sp,
                                fontWeight = FontWeight.Black,
                                color = jokerAccent,
                                lineHeight = cornerRankSize
                            )
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                        // Top-left rank + suit
                        Column(
                            modifier = Modifier.align(Alignment.TopStart),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = card.rank.shortName,
                                fontSize = cornerRankSize,
                                fontWeight = FontWeight.Bold,
                                color = suitColor,
                                lineHeight = (cornerRankSize.value + 1f).sp
                            )
                            Text(
                                text = card.suit.symbol,
                                fontSize = cornerSuitSize,
                                color = suitColor,
                                lineHeight = cornerSuitSize
                            )
                        }

                        // Large Center Suit Glyph (plus 3rd-Joker badge when 2♠ is promoted)
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = card.suit.symbol,
                                fontSize = centerGlyphSize,
                                color = suitColor
                            )
                            if (isDeucePromoted) {
                                Text(
                                    text = "★JKR",
                                    fontSize = (cornerSuitSize.value * 0.72f).sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFFB71C1C)
                                )
                            }
                        }

                        // Bottom-right rank
                        Column(
                            modifier = Modifier.align(Alignment.BottomEnd),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = card.rank.shortName,
                                fontSize = cornerRankSize,
                                fontWeight = FontWeight.Bold,
                                color = suitColor,
                                lineHeight = cornerRankSize
                            )
                        }
                    }
                }
            }
        } else {
            // Face-down card back
            OutlinedCard(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(8.dp),
                colors = CardDefaults.outlinedCardColors(containerColor = CardBack),
                border = BorderStroke(1.5.dp, Color.White),
                elevation = CardDefaults.outlinedCardElevation(defaultElevation = 2.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(4.dp),
                        color = Color(0xFF13294B)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "♠",
                                fontSize = 24.sp,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }
        }
    }
}
