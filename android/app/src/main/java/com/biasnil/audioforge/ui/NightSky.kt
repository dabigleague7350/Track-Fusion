package com.biasnil.audioforge.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Deterministic integer hash -> [0f, 1f) with zero diagonal grid striping. */
private fun hash01(seed: Int): Float {
    var x = seed * -0x61c88647 + 0x5bd1e995
    x = (x xor (x ushr 15)) * 0x2c1b3c6d
    x = (x xor (x ushr 12)) * 0x297a2d39
    x = x xor (x ushr 15)
    return (x and 0x00FFFFFF) / 16777216f
}

/** Organic scattered night sky wash + stars + moon + soft glowing fireflies (moon design preserved). */
internal fun DrawScope.nightfall(t: Float, moon: Offset?, stars: Boolean, glow: Color, from: Float, to: Float) {
    val w = size.width
    val h = size.height
    val turn = 2f * PI.toFloat()
    drawRect(
        Brush.verticalGradient(
            0f to Color(0xFF020822).copy(alpha = 0.66f),
            0.55f to Color(0xFF050E2A).copy(alpha = 0.54f),
            1f to Color(0xFF030816).copy(alpha = 0.68f),
        )
    )
    if (stars) {
        for (i in 0 until 96) {
            val sx = hash01(i * 31 + 17) * w
            val syNorm = hash01(i * 53 + 101)
            val sy = syNorm * syNorm * h * 0.44f + h * 0.015f
            val freq = 8 + (i * 7 % 19)
            val twinkle = 0.45f + 0.55f * sin(turn * (t * freq + hash01(i * 19 + 7)))
            val r = (0.55f + hash01(i * 41 + 3) * 1.45f).dp.toPx()
            val starColor = when (i % 7) {
                0 -> Color(0xFFD9EBFF)
                1 -> Color(0xFFFFF1D6)
                else -> Color.White
            }
            drawCircle(starColor.copy(alpha = (0.35f + 0.60f * twinkle)), r, Offset(sx, sy))
            if (i % 13 == 0 && twinkle > 0.68f) {
                val halo = r * 3.8f
                drawCircle(
                    Brush.radialGradient(listOf(starColor.copy(alpha = 0.28f * twinkle), Color.Transparent), Offset(sx, sy), halo),
                    halo,
                    Offset(sx, sy),
                )
            }
        }
    }
    if (moon != null) {
        val r = 22.dp.toPx()
        drawCircle(Brush.radialGradient(listOf(Color(0x66CFE0FF), Color.Transparent), center = moon, radius = r * 4f), r * 4f, moon)
        drawCircle(Color(0xFFF2F4FA), r, moon)
        drawCircle(Color(0x338A94B0), r * 0.22f, moon + Offset(-r * 0.3f, -r * 0.25f))
        drawCircle(Color(0x338A94B0), r * 0.3f, moon + Offset(r * 0.25f, r * 0.1f))
        drawCircle(Color(0x338A94B0), r * 0.16f, moon + Offset(-r * 0.15f, r * 0.45f))
    }
    // Soft glowing organic fireflies / plankton with radial falloff (no flat double-circle blobs).
    for (i in 0 until 26) {
        val bx = hash01(i * 67 + 211)
        val by = from + (to - from) * hash01(i * 89 + 307)
        val phase = hash01(i * 47 + 13)
        val speedA = 1.5f + hash01(i * 23 + 5) * 2.5f
        val speedB = 2.0f + hash01(i * 29 + 11) * 3.0f
        val driftX = sin(turn * (t * speedA + phase)) * 18.dp.toPx()
        val driftY = cos(turn * (t * speedB + phase * 1.7f)) * 11.dp.toPx()
        val at = Offset((bx * w + driftX).coerceIn(0f, w), (by * h + driftY).coerceIn(0f, h))
        val pulse = 0.25f + 0.75f * (0.5f + 0.5f * sin(turn * (t * (3.5f + (i % 5)) + phase * 6f)))
        val haloR = (6.5f + hash01(i * 13 + 9) * 5.5f).dp.toPx()
        drawCircle(
            Brush.radialGradient(
                0f to Color(0xFFFFF8D6).copy(alpha = 0.92f * pulse),
                0.28f to glow.copy(alpha = 0.55f * pulse),
                0.65f to glow.copy(alpha = 0.14f * pulse),
                1f to Color.Transparent,
                center = at,
                radius = haloR,
            ),
            radius = haloR,
            center = at,
        )
    }
}

/** Sun and drifting clouds, where the night scene would have an aurora. */
internal fun DrawScope.daySky(t: Float) {
    val w = size.width
    val h = size.height
    val sun = Offset(w * 0.78f, h * 0.14f)
    drawCircle(Brush.radialGradient(listOf(Color(0xAAFFF0B0), Color(0x33FFF0B0), Color.Transparent), center = sun, radius = w * 0.48f), w * 0.48f, sun)
    drawCircle(Color(0xFFFFF6CC), 22.dp.toPx(), sun)
    val cloud = Path()
    for (i in 0 until 4) {
        val x = ((i * 0.29f + t * (1 + i % 2)) % 1f) * w * 1.5f - w * 0.25f
        val y = h * (0.20f + i * 0.085f)
        val r = (24 + i * 5).dp.toPx()
        cloud.reset()
        for (k in -2..2) cloud.addOval(Rect(Offset(x + k * r * 0.85f, y + abs(k) * r * 0.2f), r * (1f - 0.18f * abs(k))))
        drawPath(cloud, Color.White.copy(alpha = 0.65f))
    }
}
