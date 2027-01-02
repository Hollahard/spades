package com.spades.game.ui.components

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.spades.game.core.model.Card
import com.spades.game.core.model.JokerMode
import com.spades.game.core.model.Rank
import com.spades.game.core.model.sortedWithAlternatingColors
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun PlayerHandView(
    cards: List<Card>,
    legalCards: List<Card>,
    selectedCard: Card?,
    isMyTurn: Boolean,
    onCardClicked: (Card) -> Unit,
    modifier: Modifier = Modifier,
    jokerMode: JokerMode = JokerMode.NONE,
    isFaceUp: Boolean = true,
    cardWidth: Dp = 56.dp,
    cardHeight: Dp = 86.dp,
    onCardDragPlayed: ((Card) -> Unit)? = null
) {
    // Automatically sort human hand with alternating suit colors (Black / Red / Black / Red)
    val displayCards = remember(cards, jokerMode) {
        cards.sortedWithAlternatingColors(jokerMode)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .height(cardHeight + 24.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        val totalCards = displayCards.size
        if (totalCards > 0) {
            val availableWidth = maxWidth - 8.dp
            val maxUnoverlappedWidth = cardWidth * totalCards

            val step = if (totalCards == 1 || maxUnoverlappedWidth <= availableWidth) {
                cardWidth.coerceAtMost(if (totalCards > 1) (availableWidth - cardWidth) / (totalCards - 1) else cardWidth)
            } else {
                (availableWidth - cardWidth) / (totalCards - 1)
            }

            val totalHandWidth = if (totalCards == 1) {
                cardWidth
            } else {
                step * (totalCards - 1) + cardWidth
            }

            val startX = (maxWidth - totalHandWidth) / 2

            val density = LocalDensity.current
            val playThresholdY = with(density) { -32.dp.toPx() }
            val dragPlayDistance = with(density) { 56.dp.toPx() }
            val cancelReturnY = with(density) { 12.dp.toPx() }
            val maxDownDragY = with(density) { 28.dp.toPx() }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(cardHeight + 24.dp),
                contentAlignment = Alignment.BottomStart
            ) {
                displayCards.forEachIndexed { index, card ->
                    key(card) {
                        val isLegal = isFaceUp && isMyTurn && card in legalCards
                        val isSelected = isFaceUp && selectedCard == card
                        val cardX = startX + step * index

                        var dragOffsetX by remember(card) { mutableFloatStateOf(0f) }
                        var dragOffsetY by remember(card) { mutableFloatStateOf(0f) }
                        var isDragging by remember(card) { mutableStateOf(false) }

                        PlayingCardView(
                            card = card,
                            isFaceUp = isFaceUp,
                            isLegal = if (isMyTurn && isFaceUp) isLegal else true,
                            isSelected = isSelected,
                            isDeucePromoted = jokerMode == JokerMode.THREE_JOKERS_DEUCE && card.isSpade && card.rank == Rank.TWO,
                            width = cardWidth,
                            height = cardHeight,
                            onClick = if (isFaceUp) ({ onCardClicked(card) }) else null,
                            modifier = Modifier
                                .offset(x = cardX)
                                .offset { IntOffset(dragOffsetX.roundToInt(), dragOffsetY.roundToInt()) }
                                .graphicsLayer {
                                    if (isDragging) {
                                        scaleX = 1.10f
                                        scaleY = 1.10f
                                        rotationZ = (dragOffsetX / (density.density * 14f)).coerceIn(-12f, 12f)
                                    }
                                }
                                .zIndex(if (isDragging) 200f else if (isSelected) 100f else index.toFloat())
                                .pointerInput(card, isLegal) {
                                    detectDragGestures(
                                        onDragStart = {
                                            if (isLegal) {
                                                isDragging = true
                                                dragOffsetX = 0f
                                                dragOffsetY = 0f
                                            }
                                        },
                                        onDragEnd = {
                                            if (isDragging) {
                                                val dist = hypot(dragOffsetX, dragOffsetY)
                                                val shouldPlay = dragOffsetY <= playThresholdY ||
                                                    (dist >= dragPlayDistance && dragOffsetY < cancelReturnY)
                                                dragOffsetX = 0f
                                                dragOffsetY = 0f
                                                isDragging = false
                                                if (shouldPlay) {
                                                    // Dropped onto the table -> play card immediately
                                                    (onCardDragPlayed ?: onCardClicked)(card)
                                                }
                                            }
                                        },
                                        onDragCancel = {
                                            dragOffsetX = 0f
                                            dragOffsetY = 0f
                                            isDragging = false
                                        },
                                        onDrag = { change, dragAmount ->
                                            if (isDragging) {
                                                change.consume()
                                                dragOffsetX += dragAmount.x
                                                dragOffsetY = (dragOffsetY + dragAmount.y).coerceAtMost(maxDownDragY)
                                            }
                                        }
                                    )
                                }
                        )
                    }
                }
            }
        }
    }
}
