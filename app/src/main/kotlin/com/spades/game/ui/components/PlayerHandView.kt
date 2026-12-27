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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.spades.game.core.model.Card
import com.spades.game.core.model.JokerMode
import com.spades.game.core.model.Rank
import com.spades.game.core.model.sortedWithAlternatingColors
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

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(cardHeight + 24.dp),
                contentAlignment = Alignment.BottomStart
            ) {
                displayCards.forEachIndexed { index, card ->
                    val isLegal = isFaceUp && isMyTurn && card in legalCards
                    val isSelected = isFaceUp && selectedCard == card
                    val cardX = startX + step * index

                    var dragOffsetY by remember { mutableFloatStateOf(0f) }
                    var isDragging by remember { mutableStateOf(false) }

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
                            .offset { IntOffset(0, dragOffsetY.roundToInt()) }
                            .zIndex(if (isDragging) 200f else if (isSelected) 100f else index.toFloat())
                            .pointerInput(card, isLegal) {
                                detectDragGestures(
                                    onDragStart = {
                                        if (isLegal) {
                                            isDragging = true
                                            dragOffsetY = 0f
                                        }
                                    },
                                    onDragEnd = {
                                        if (isDragging) {
                                            if (dragOffsetY < -55f) {
                                                // Dragged upward toward table -> play card
                                                (onCardDragPlayed ?: onCardClicked)(card)
                                            }
                                            dragOffsetY = 0f
                                            isDragging = false
                                        }
                                    },
                                    onDragCancel = {
                                        dragOffsetY = 0f
                                        isDragging = false
                                    },
                                    onDrag = { change, dragAmount ->
                                        if (isDragging) {
                                            change.consume()
                                            dragOffsetY = (dragOffsetY + dragAmount.y).coerceAtMost(0f)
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
