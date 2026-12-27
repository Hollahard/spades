package com.spades.game.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spades.game.core.model.Bid
import com.spades.game.core.model.GameMode
import com.spades.game.ui.theme.GoldAccent

@Composable
fun BiddingBar(
    suggestedBid: Int,
    gameMode: GameMode = GameMode.STANDARD,
    legalBids: List<Bid> = emptyList(),
    isBlindNilAvailable: Boolean = false,
    areCardsFaceUp: Boolean = true,
    onRevealHand: () -> Unit = {},
    onBidSelected: (Bid) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    // Default staged bid to suggestedBid if legal, otherwise first legal bid
    val initialBid = remember(suggestedBid, legalBids, gameMode) {
        val suggested = if (suggestedBid == 0) Bid.Nil else Bid.Regular(suggestedBid.coerceIn(1, 13))
        if (legalBids.isEmpty() || suggested in legalBids) {
            suggested
        } else {
            legalBids.first()
        }
    }

    var stagedBid by remember(initialBid) {
        mutableStateOf<Bid>(initialBid)
    }

    OutlinedCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (isLandscape) 24.dp else 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.outlinedCardColors(
            containerColor = Color(0xF2081C15)
        ),
        border = BorderStroke(1.5.dp, GoldAccent.copy(alpha = 0.85f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header with Game Mode subtitle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "YOUR TURN TO BID",
                        color = GoldAccent,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp
                    )
                    if (gameMode != GameMode.STANDARD) {
                        Text(
                            text = "${gameMode.displayName.uppercase()} MODE",
                            color = Color(0xFF80CBC4),
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        )
                    }
                }

                if (areCardsFaceUp) {
                    Text(
                        text = "Suggested: $suggestedBid",
                        color = Color.LightGray,
                        fontSize = 11.sp
                    )
                } else {
                    Text(
                        text = "BLIND NIL ELIGIBLE",
                        color = Color(0xFFFF8A80),
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    )
                }
            }

            if (!areCardsFaceUp && isBlindNilAvailable) {
                // True Blind Nil choice before cards are revealed
                Text(
                    text = "Your cards are face-down. Bid Blind Nil (±200 pts) unseen, or look at your cards for a standard bid.",
                    color = Color.LightGray,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 6.dp, bottom = 8.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onBidSelected(Bid.BlindNil)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFB71C1C),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "BLIND NIL (±200)",
                            fontWeight = FontWeight.Black,
                            fontSize = 11.sp
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRevealHand()
                        },
                        border = BorderStroke(1.5.dp, GoldAccent),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "LOOK AT CARDS",
                            color = GoldAccent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }
            } else {
            if (isLandscape) {
                // Horizontal scrolling row in Landscape
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isNilLegal = legalBids.isEmpty() || Bid.Nil in legalBids
                    BidNilButton(
                        isSelected = stagedBid is Bid.Nil,
                        isEnabled = isNilLegal,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            stagedBid = Bid.Nil
                        }
                    )

                    if (isBlindNilAvailable) {
                        BidBlindNilButton(
                            isSelected = stagedBid is Bid.BlindNil,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                stagedBid = Bid.BlindNil
                            }
                        )
                    }

                    for (b in 1..13) {
                        val isNumLegal = legalBids.isEmpty() || Bid.Regular(b) in legalBids
                        BidNumberButton(
                            number = b,
                            isSelected = stagedBid is Bid.Regular && (stagedBid as Bid.Regular).tricks == b,
                            isSuggested = b == suggestedBid,
                            isEnabled = isNumLegal,
                            size = 38.dp,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                stagedBid = Bid.Regular(b)
                            }
                        )
                    }
                }
            } else {
                // Portrait 2-Row layout
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Row 1: NIL, [Blind Nil], 1..6
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isNilLegal = legalBids.isEmpty() || Bid.Nil in legalBids
                        BidNilButton(
                            isSelected = stagedBid is Bid.Nil,
                            isEnabled = isNilLegal,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                stagedBid = Bid.Nil
                            }
                        )

                        if (isBlindNilAvailable) {
                            BidBlindNilButton(
                                isSelected = stagedBid is Bid.BlindNil,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    stagedBid = Bid.BlindNil
                                }
                            )
                        }

                        for (b in 1..6) {
                            val isNumLegal = legalBids.isEmpty() || Bid.Regular(b) in legalBids
                            BidNumberButton(
                                number = b,
                                isSelected = stagedBid is Bid.Regular && (stagedBid as Bid.Regular).tricks == b,
                                isSuggested = b == suggestedBid,
                                isEnabled = isNumLegal,
                                size = 40.dp,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    stagedBid = Bid.Regular(b)
                                }
                            )
                        }
                    }

                    // Row 2: 7..13
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (b in 7..13) {
                            val isNumLegal = legalBids.isEmpty() || Bid.Regular(b) in legalBids
                            BidNumberButton(
                                number = b,
                                isSelected = stagedBid is Bid.Regular && (stagedBid as Bid.Regular).tricks == b,
                                isSuggested = b == suggestedBid,
                                isEnabled = isNumLegal,
                                size = 40.dp,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    stagedBid = Bid.Regular(b)
                                }
                            )
                        }
                    }
                }
            }

            // Confirm "Place Bid" Button (48dp accessible touch height)
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onBidSelected(stagedBid)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = GoldAccent,
                    contentColor = Color(0xFF1B1B1B)
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .height(48.dp)
            ) {
                val bidLabel = when (val b = stagedBid) {
                    is Bid.Nil -> "PLACE BID: NIL (0 Tricks)"
                    is Bid.BlindNil -> "PLACE BID: BLIND NIL (±200 Pts)"
                    is Bid.Regular -> if (b.tricks == 13) "PLACE BID: 13 🚀 (SHOOT THE MOON)" else "PLACE BID: ${b.tricks} ${if (b.tricks == 1) "TRICK" else "TRICKS"}"
                }
                Text(
                    text = bidLabel,
                    fontWeight = FontWeight.Black,
                    fontSize = 12.5.sp,
                    letterSpacing = 0.5.sp
                )
            }
            }
        }
    }
}

@Composable
private fun BidNilButton(
    isSelected: Boolean,
    isEnabled: Boolean = true,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        enabled = isEnabled,
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (isSelected) Color(0xFF9C27B0) else Color(0xFF4A148C),
            disabledContainerColor = Color(0x33333333),
            contentColor = Color.White,
            disabledContentColor = Color.Gray
        ),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) GoldAccent else if (isEnabled) Color(0x88BA68C8) else Color(0x33FFFFFF)
        ),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = "NIL",
            fontWeight = if (isSelected) FontWeight.Black else FontWeight.Bold,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun BidBlindNilButton(
    isSelected: Boolean,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (isSelected) Color(0xFFD81B60) else Color(0xFF880E4F),
            contentColor = Color.White
        ),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) GoldAccent else Color(0x88F06292)
        ),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = "B-NIL",
            fontWeight = if (isSelected) FontWeight.Black else FontWeight.Bold,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun BidNumberButton(
    number: Int,
    isSelected: Boolean,
    isSuggested: Boolean,
    isEnabled: Boolean = true,
    size: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        enabled = isEnabled,
        modifier = Modifier.size(size),
        shape = CircleShape,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = when {
                !isEnabled -> Color(0x22111111)
                isSelected -> GoldAccent
                isSuggested -> Color(0xFF1D5C49)
                else -> Color(0xFF123B2F)
            },
            disabledContainerColor = Color(0x22111111),
            contentColor = if (isSelected) Color.Black else Color.White,
            disabledContentColor = Color(0x44FFFFFF)
        ),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = when {
                !isEnabled -> Color(0x22FFFFFF)
                isSelected -> Color.White
                isSuggested -> GoldAccent.copy(alpha = 0.7f)
                else -> Color(0x44FFFFFF)
            }
        ),
        contentPadding = PaddingValues(0.dp)
    ) {
        Text(
            text = number.toString(),
            fontWeight = if (isSelected) FontWeight.Black else FontWeight.Bold,
            fontSize = 13.sp
        )
    }
}
