package com.biasnil.audioforge.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A lightweight crystal/glass reflection for cards and controls.
 *
 * This is a Compose Canvas overlay: it uses no blur, AGSL, RenderEffect or API-31-only calls,
 * so the same surface treatment works on Android 10 and later without adding GPU passes.
 */
internal fun Modifier.crystalReflection(
    radius: Dp = 22.dp,
    strength: Float = 0.55f,
): Modifier = drawWithCache {
    val amount = strength.coerceIn(0f, 1f)
    val corner = radius.toPx().coerceAtMost(size.minDimension * 0.5f)
    val rimWidth = 0.8.dp.toPx()
    val reflection = Brush.linearGradient(
        colorStops = arrayOf(
            0f to Color.White.copy(alpha = 0.22f * amount),
            0.20f to Color.White.copy(alpha = 0.075f * amount),
            0.58f to Color.Transparent,
            1f to Color.Transparent,
        ),
        start = Offset(0f, 0f),
        end = Offset(size.width * 0.92f, size.height * 0.62f),
    )
    val rim = Brush.linearGradient(
        colorStops = arrayOf(
            0f to Color.White.copy(alpha = 0.12f * amount),
            0.52f to Color.White.copy(alpha = 0.045f * amount),
            1f to Color.Transparent,
        ),
        start = Offset(0f, 0f),
        end = Offset(size.width, size.height),
    )
    onDrawWithContent {
        drawContent()
        drawRoundRect(
            brush = reflection,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = CornerRadius(corner, corner),
        )
        drawRoundRect(
            brush = rim,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = rimWidth),
        )
        if (size.width > 18.dp.toPx() && size.height > 8.dp.toPx()) {
            drawLine(
                color = Color.White.copy(alpha = 0.16f * amount),
                start = Offset(corner.coerceAtLeast(2.dp.toPx()), 1.dp.toPx()),
                end = Offset((size.width * 0.54f).coerceAtLeast(corner), 1.dp.toPx()),
                strokeWidth = 0.8.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}
