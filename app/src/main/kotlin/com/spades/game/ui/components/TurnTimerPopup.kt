package com.spades.game.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spades.game.ui.theme.GoldAccent

/**
 * Compact circular turn countdown badge displayed right beside the active player:
 * left side for South/North/East, right side for West.
 */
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
        enter = fadeIn() + scaleIn(initialScale = 0.75f),
        exit = fadeOut() + scaleOut(targetScale = 0.75f),
        modifier = modifier
    ) {
        val remaining = remainingSeconds ?: 0
        val progress = (remaining.toFloat() / totalSeconds.coerceAtLeast(1)).coerceIn(0f, 1f)

        Surface(
            modifier = Modifier.size(34.dp),
            shape = CircleShape,
            color = if (isUrgent) Color(0xEE4A0F0F) else Color(0xEE08241C),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.75f)),
            shadowElevation = 4.dp
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.size(28.dp),
                    color = accentColor,
                    trackColor = Color.White.copy(alpha = 0.18f),
                    strokeWidth = 2.8.dp
                )
                Text(
                    text = "$remaining",
                    fontSize = if (remaining >= 10) 10.5.sp else 11.5.sp,
                    fontWeight = FontWeight.Black,
                    color = if (isUrgent) Color(0xFFFFCDD2) else Color.White
                )
            }
        }
    }
}
