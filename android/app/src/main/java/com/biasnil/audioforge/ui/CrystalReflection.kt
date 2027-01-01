package com.biasnil.audioforge.ui

import androidx.compose.ui.draw.drawWithContent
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
): Modifier = drawWithContent {
    drawContent()
    if (!AeroBubbles.glass3d.value) return@drawWithContent
    val amount = strength.coerceIn(0f, 1f)
    drawRoundRect(
        Brush.verticalGradient(listOf(Color(0xFFFFDFAE).copy(alpha = 0.18f * amount), Color.Transparent, Color(0xFF5E9BFF).copy(alpha = 0.16f * amount))),
        cornerRadius = CornerRadius(radius.toPx().coerceAtMost(size.minDimension * 0.5f)),
    )
}
