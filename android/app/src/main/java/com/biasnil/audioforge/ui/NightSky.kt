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

/** Turns a daytime scene into night: call last, over everything else. */
internal fun DrawScope.nightfall(t: Float, moon: Offset?, stars: Boolean, glow: Color, from: Float, to: Float) {
    val w = size.width
    val h = size.height
    val turn = 2f * PI.toFloat()
    drawRect(Color(0xFF020824).copy(alpha = 0.62f))
    if (stars) for (i in 0 until 90) {
        val twinkle = 0.55f + 0.45f * sin(turn * (t * (20 + i % 17) + i * 0.13f))
        drawCircle(Color.White.copy(alpha = 0.85f * twinkle), (0.6f + (i % 4) * 0.35f).dp.toPx(), Offset((i * 0.618f) % 1f * w, (i * 0.377f) % 1f * h * 0.40f))
    }
    if (moon != null) {
        val r = 22.dp.toPx()
        drawCircle(Brush.radialGradient(listOf(Color(0x66CFE0FF), Color.Transparent), center = moon, radius = r * 4f), r * 4f, moon)
        drawCircle(Color(0xFFF2F4FA), r, moon)
        drawCircle(Color(0x338A94B0), r * 0.22f, moon + Offset(-r * 0.3f, -r * 0.25f))
        drawCircle(Color(0x338A94B0), r * 0.3f, moon + Offset(r * 0.25f, r * 0.1f))
        drawCircle(Color(0x338A94B0), r * 0.16f, moon + Offset(-r * 0.15f, r * 0.45f))
    }
    // Fireflies on land, glowing plankton under water.
    for (i in 0 until 36) {
        val drift = turn * (t * (3 + i % 4) + i * 0.17f)
        val at = Offset((i * 0.618f) % 1f * w + sin(drift) * 14.dp.toPx(), h * (from + (to - from) * ((i * 0.377f) % 1f)) + cos(drift * 2f) * 9.dp.toPx())
        val pulse = 0.5f + 0.5f * sin(drift * 5f)
        drawCircle(glow.copy(alpha = 0.22f * pulse), 7.dp.toPx(), at)
        drawCircle(glow.copy(alpha = 0.9f * pulse), 1.8.dp.toPx(), at)
    }
}

/** Sun and drifting clouds, where the night scene would have an aurora. */
internal fun DrawScope.daySky(t: Float) {
    val w = size.width
    val h = size.height
    val sun = Offset(w * 0.78f, h * 0.14f)
    drawCircle(Brush.radialGradient(listOf(Color(0xAAFFF0B0), Color.Transparent), center = sun, radius = w * 0.45f), w * 0.45f, sun)
    drawCircle(Color(0xFFFFF6CC), 24.dp.toPx(), sun)
    val cloud = Path()
    for (i in 0 until 4) {
        val x = ((i * 0.29f + t * (1 + i % 2)) % 1f) * w * 1.5f - w * 0.25f
        val y = h * (0.20f + i * 0.085f)
        val r = (24 + i * 5).dp.toPx()
        cloud.reset()
        for (k in -2..2) cloud.addOval(Rect(Offset(x + k * r * 0.85f, y + abs(k) * r * 0.2f), r * (1f - 0.18f * abs(k))))
        drawPath(cloud, Color.White.copy(alpha = 0.7f))
    }
}
