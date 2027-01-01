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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sin

private const val TURN = 6.2831855f

/** Light moving layer behind every minigame: colour glows, twinkles, rising bubbles and comets. */
@Composable
internal fun GameVisuals() {
    // Every speed below is a whole multiple of t, so the loop has no visible jump.
    val t by rememberInfiniteTransition(label = "gameFx").animateFloat(
        0f, 1f, infiniteRepeatable(tween(24_000, easing = LinearEasing)), label = "gameFxTime",
    )
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val hues = listOf(Color(0xFF38D6FF), Color(0xFFB79CFF), Color(0xFFFF7AD9))
        hues.forEachIndexed { i, hue ->
            val c = Offset(w * (0.2f + 0.3f * i) + sin(t * TURN + i * 2f) * w * 0.12f, h * (0.22f + 0.28f * i))
            drawCircle(Brush.radialGradient(listOf(hue.copy(alpha = 0.14f), Color.Transparent), c, w * 0.65f), w * 0.65f, c)
        }
        for (i in 0 until 36) {
            val star = Offset(w * ((i * 0.618f) % 1f), h * ((i * 0.267f) % 1f))
            val a = 0.12f + 0.40f * abs(sin(t * TURN * (6 + i % 5) + i))
            drawCircle(Color.White.copy(alpha = a), (1f + i % 3 * 0.6f).dp.toPx(), star)
        }
        for (i in 0 until 10) {
            val p = (t * (2 + i % 3) + i * 0.137f) % 1f
            val r = (7 + i % 4 * 4).dp.toPx()
            val c = Offset(w * ((i * 0.273f + 0.05f) % 1f) + sin(p * TURN * 2 + i) * 14.dp.toPx(), h * (1.1f - 1.2f * p))
            drawCircle(hues[i % 3].copy(alpha = 0.32f), r, c, style = Stroke(1.5.dp.toPx()))
            drawCircle(Color.White.copy(alpha = 0.45f), r * 0.18f, Offset(c.x - r * 0.35f, c.y - r * 0.35f))
        }
        for (i in 0 until 3) {
            val p = (t * 4 + i * 0.33f) % 1f
            if (p < 0.25f) {
                val q = p * 4f
                val head = Offset(w * (1.1f - 1.3f * q), h * (0.14f + 0.27f * i + 0.16f * q))
                val tail = Offset(head.x + w * 0.22f, head.y - h * 0.03f)
                val trail = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.7f * (1f - q)), Color.Transparent), head, tail)
                drawLine(trail, head, tail, strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
            }
        }
    }
}
