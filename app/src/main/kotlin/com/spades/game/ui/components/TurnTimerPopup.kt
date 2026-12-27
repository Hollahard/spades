package com.spades.game.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spades.game.ui.theme.GoldAccent

@Composable
fun TurnTimerPopup(
    remainingSeconds: Int?,
    totalSeconds: Int,
    modifier: Modifier = Modifier
) {
    val isUrgent = (remainingSeconds ?: totalSeconds) <= 5
    val accentColor = if (isUrgent) Color(0xFFFF5252) else GoldAccent

    AnimatedVisibility(
        visible = remainingSeconds != null,
        enter = fadeIn() + scaleIn(initialScale = 0.85f),
        exit = fadeOut() + scaleOut(targetScale = 0.85f),
        modifier = modifier
    ) {
        val remaining = remainingSeconds ?: 0
        val progress = (remaining.toFloat() / totalSeconds.coerceAtLeast(1)).coerceIn(0f, 1f)

        OutlinedCard(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.outlinedCardColors(
                containerColor = if (isUrgent) Color(0xEE4A0F0F) else Color(0xEE08241C)
            ),
            border = BorderStroke(1.5.dp, accentColor)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.size(22.dp),
                        color = accentColor,
                        trackColor = Color.White.copy(alpha = 0.2f),
                        strokeWidth = 2.5.dp
                    )
                    Text(
                        text = "$remaining",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }

                Text(
                    text = if (isUrgent) "HURRY! ${remaining}s" else "TURN TIMER: ${remaining}s",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = accentColor
                )
            }
        }
    }
}
