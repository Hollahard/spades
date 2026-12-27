package com.spades.game.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spades.game.ui.theme.GoldAccent

/**
 * Hardwood Spades-inspired 10-segment visual sandbag tracker.
 * Displays 10 distinct pips that transition from gold to warning amber as the team approaches 10 bags (-100 penalty).
 */
@Composable
fun BagMeterView(
    bags: Int,
    modifier: Modifier = Modifier,
    label: String = "♠ Bags"
) {
    val clampedBags = bags.coerceIn(0, 10)
    val isNearPenalty = clampedBags >= 7

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "$label: $clampedBags/10",
                fontSize = 10.sp,
                fontWeight = if (isNearPenalty) FontWeight.Bold else FontWeight.Medium,
                color = if (isNearPenalty) Color(0xFFFFB74D) else Color.LightGray
            )
        }

        // 10-segment pip row
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (i in 0 until 10) {
                val isFilled = i < clampedBags
                val pipColor by animateColorAsState(
                    targetValue = when {
                        !isFilled -> Color(0x33FFFFFF)
                        isNearPenalty -> Color(0xFFFF7043) // Warning amber/orange for 7+ bags
                        else -> GoldAccent
                    },
                    label = "bag_pip_color_$i"
                )

                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(pipColor, shape = CircleShape)
                        .border(
                            width = 0.5.dp,
                            color = if (isFilled) Color.White.copy(alpha = 0.6f) else Color(0x44FFFFFF),
                            shape = CircleShape
                        )
                )
            }
        }
    }
}
