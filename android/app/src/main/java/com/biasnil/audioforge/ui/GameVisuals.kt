package com.biasnil.audioforge.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.cos
import kotlin.math.sin

private const val TURN = 6.2831855f

/** Subtle breathing atmospheric glows behind minigames without distracting stray dots, rings, or streaks. */
@Composable
internal fun GameVisuals() {
    val t by rememberInfiniteTransition(label = "gameFx").animateFloat(
        0f, 1f, infiniteRepeatable(tween(24_000, easing = LinearEasing)), label = "gameFxTime",
    )
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val hues = listOf(Color(0xFF38D6FF), Color(0xFF9C7CFF), Color(0xFFFF6EC7))
        hues.forEachIndexed { i, hue ->
            val phase = t * TURN + i * 2.094f
            val cx = w * (0.22f + 0.28f * i) + sin(phase) * w * 0.14f
            val cy = h * (0.20f + 0.30f * i) + cos(phase * 1.0f) * h * 0.06f
            val radius = maxOf(w, h) * 0.56f
            val pulse = 0.09f + 0.04f * (0.5f + 0.5f * sin(phase))
            drawCircle(
                Brush.radialGradient(
                    listOf(hue.copy(alpha = pulse), hue.copy(alpha = pulse * 0.28f), Color.Transparent),
                    Offset(cx, cy),
                    radius,
                ),
                radius = radius,
                center = Offset(cx, cy),
            )
        }
        // Soft top-center vignette glow for playfield focus.
        val focus = Offset(w * 0.5f, h * 0.48f)
        val focusR = maxOf(w, h) * 0.68f
        drawCircle(
            Brush.radialGradient(
                0f to Color.Transparent,
                0.65f to Color(0xFF040814).copy(alpha = 0.12f),
                1f to Color(0xFF040814).copy(alpha = 0.34f),
                center = focus,
                radius = focusR,
            ),
            radius = focusR,
            center = focus,
        )
    }
}
