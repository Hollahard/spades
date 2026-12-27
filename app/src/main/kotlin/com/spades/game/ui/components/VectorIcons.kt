package com.spades.game.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Custom lightweight monochrome [ImageVector] icons for crisp rendering across
 * Android 13–15 and Samsung One UI without emoji inconsistencies or APK bloat.
 */
object SpadesVectors {

    val Spade: ImageVector by lazy {
        ImageVector.Builder(
            name = "Spade",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 2f)
                curveTo(12f, 2f, 4f, 9.2f, 4f, 14f)
                curveTo(4f, 16.9f, 6.3f, 19f, 9f, 19f)
                curveTo(10.3f, 19f, 11.4f, 18.3f, 11.6f, 17.6f)
                lineTo(10.2f, 21.5f)
                lineTo(13.8f, 21.5f)
                lineTo(12.4f, 17.6f)
                curveTo(12.6f, 18.3f, 13.7f, 19f, 15f, 19f)
                curveTo(17.7f, 19f, 20f, 16.9f, 20f, 14f)
                curveTo(20f, 9.2f, 12f, 2f, 12f, 2f)
                close()
            }
        }.build()
    }

    val Lock: ImageVector by lazy {
        ImageVector.Builder(
            name = "Lock",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(18f, 9f)
                horizontalLineTo(17f)
                verticalLineTo(7f)
                curveTo(17f, 4.24f, 14.76f, 2f, 12f, 2f)
                curveTo(9.24f, 2f, 7f, 4.24f, 7f, 7f)
                verticalLineTo(9f)
                horizontalLineTo(6f)
                curveTo(4.9f, 9f, 4f, 9.9f, 4f, 11f)
                verticalLineTo(20f)
                curveTo(4f, 21.1f, 4.9f, 22f, 6f, 22f)
                horizontalLineTo(18f)
                curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f)
                verticalLineTo(11f)
                curveTo(20f, 9.9f, 19.1f, 9f, 18f, 9f)
                close()
                moveTo(9f, 7f)
                curveTo(9f, 5.34f, 10.34f, 4f, 12f, 4f)
                curveTo(13.66f, 4f, 15f, 5.34f, 15f, 7f)
                verticalLineTo(9f)
                horizontalLineTo(9f)
                verticalLineTo(7f)
                close()
                moveTo(12f, 17.2f)
                curveTo(11.1f, 17.2f, 10.4f, 16.5f, 10.4f, 15.6f)
                curveTo(10.4f, 14.7f, 11.1f, 14f, 12f, 14f)
                curveTo(12.9f, 14f, 13.6f, 14.7f, 13.6f, 15.6f)
                curveTo(13.6f, 16.5f, 12.9f, 17.2f, 12f, 17.2f)
                close()
            }
        }.build()
    }

    val Friends: ImageVector by lazy {
        ImageVector.Builder(
            name = "Friends",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(16f, 11f)
                curveTo(17.66f, 11f, 19f, 9.66f, 19f, 8f)
                curveTo(19f, 6.34f, 17.66f, 5f, 16f, 5f)
                curveTo(14.34f, 5f, 13f, 6.34f, 13f, 8f)
                curveTo(13f, 9.66f, 14.34f, 11f, 16f, 11f)
                close()
                moveTo(8f, 11f)
                curveTo(9.66f, 11f, 11f, 9.66f, 11f, 8f)
                curveTo(11f, 6.34f, 9.66f, 5f, 8f, 5f)
                curveTo(6.34f, 5f, 5f, 6.34f, 5f, 8f)
                curveTo(5f, 9.66f, 6.34f, 11f, 8f, 11f)
                close()
                moveTo(8f, 13f)
                curveTo(5.67f, 13f, 1f, 14.17f, 1f, 16.5f)
                verticalLineTo(19f)
                horizontalLineTo(15f)
                verticalLineTo(16.5f)
                curveTo(15f, 14.17f, 10.33f, 13f, 8f, 13f)
                close()
                moveTo(16f, 13f)
                curveTo(15.71f, 13f, 15.38f, 13.02f, 15.03f, 13.05f)
                curveTo(16.19f, 13.89f, 17f, 15.02f, 17f, 16.5f)
                verticalLineTo(19f)
                horizontalLineTo(23f)
                verticalLineTo(16.5f)
                curveTo(23f, 14.17f, 18.33f, 13f, 16f, 13f)
                close()
            }
        }.build()
    }

    val GuestDice: ImageVector by lazy {
        ImageVector.Builder(
            name = "GuestDice",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 3f)
                horizontalLineTo(5f)
                curveTo(3.9f, 3f, 3f, 3.9f, 3f, 5f)
                verticalLineTo(19f)
                curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f)
                horizontalLineTo(19f)
                curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
                verticalLineTo(5f)
                curveTo(21f, 3.9f, 20.1f, 3f, 19f, 3f)
                close()
                moveTo(7.5f, 9f)
                curveTo(6.67f, 9f, 6f, 8.33f, 6f, 7.5f)
                curveTo(6f, 6.67f, 6.67f, 6f, 7.5f, 6f)
                curveTo(8.33f, 6f, 9f, 6.67f, 9f, 7.5f)
                curveTo(9f, 8.33f, 8.33f, 9f, 7.5f, 9f)
                close()
                moveTo(12f, 13.5f)
                curveTo(11.17f, 13.5f, 10.5f, 12.83f, 10.5f, 12f)
                curveTo(10.5f, 11.17f, 11.17f, 10.5f, 12f, 10.5f)
                curveTo(12.83f, 10.5f, 13.5f, 11.17f, 13.5f, 12f)
                curveTo(13.5f, 12.83f, 12.83f, 13.5f, 12f, 13.5f)
                close()
                moveTo(16.5f, 18f)
                curveTo(15.67f, 18f, 15f, 17.33f, 15f, 16.5f)
                curveTo(15f, 15.67f, 15.67f, 15f, 16.5f, 15f)
                curveTo(17.33f, 15f, 18f, 15.67f, 18f, 16.5f)
                curveTo(18f, 17.33f, 17.33f, 18f, 16.5f, 18f)
                close()
            }
        }.build()
    }
}
