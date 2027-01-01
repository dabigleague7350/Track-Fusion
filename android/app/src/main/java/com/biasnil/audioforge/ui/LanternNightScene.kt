package com.biasnil.audioforge.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val LANTERN_TAU = (2 * PI).toFloat()

/** A lantern festival: paper lanterns rising over a moonlit river, with hills, a pagoda and fireworks. */
@Composable
internal fun LanternNightBackground(
    modifier: Modifier = Modifier,
    light: Boolean = false,
    tint: Color? = null,
    showBubbles: Boolean = true,
    showTouchEffects: Boolean = true,
    listenToTouch: Boolean = true,
) {
    if (listenToTouch) BackdropTouchTimer()
    val (clock, bubbleClock) = rememberSceneClocks("lanternNight")
    val animated = LocalBackdropAnimated.current
    val path = remember { Path() }
    Canvas(modifier.fillMaxSize()) {
        val t = clock.value
        val w = size.width
        val h = size.height
        val water = h * 0.78f
        fun tinted(c: Color) = if (tint != null) lerp(c, tint, 0.18f) else c
        val sky = if (light) listOf(Color(0xFFE9E4FF), Color(0xFFFFD9E0), Color(0xFFFFB68A))
        else listOf(Color(0xFF07061F), Color(0xFF2A1248), Color(0xFF7A2A52))
        drawRect(Brush.verticalGradient(sky.map { tinted(it) }, endY = water))
        if (!light) for (i in 0 until 60) {
            val glint = 0.5f + 0.5f * sin(LANTERN_TAU * (t * 12f + i * 0.37f))
            drawCircle(Color.White.copy(alpha = 0.2f + 0.6f * glint), (0.8f + i % 3 * 0.4f).dp.toPx(), Offset(w * ((i * 0.618f) % 1f), water * 0.7f * ((i * 0.377f) % 1f)))
        }
        val moon = Offset(w * 0.76f, h * 0.14f)
        drawCircle(Brush.radialGradient(listOf(Color(0x88FFE3A8), Color.Transparent), center = moon, radius = w * 0.32f), w * 0.32f, moon)
        drawCircle(Color(0xFFFFF1C9), w * 0.085f, moon)
        for (i in 0 until 3) {
            val p = (t * 10f + i * 0.33f) % 1f
            if (p < 0.45f) {
                val q = p / 0.45f
                val centre = Offset(w * (0.2f + 0.3f * i), h * (0.16f + 0.09f * ((i * 2) % 3)))
                val colour = listOf(Color(0xFFFF4FA3), Color(0xFF3FD4FF), Color(0xFFFFC93A))[i]
                val reach = w * 0.22f * (1f - (1f - q) * (1f - q))
                val fall = Offset(0f, q * q * h * 0.03f)
                for (n in 0 until 28) {
                    val a = n * LANTERN_TAU / 28f
                    val r = reach * (if (n % 2 == 0) 1f else 0.68f)
                    val ray = Offset(cos(a), sin(a))
                    drawLine(colour.copy(alpha = 1f - q), centre + ray * (r * 0.72f) + fall, centre + ray * r + fall, 2.dp.toPx(), StrokeCap.Round)
                }
            }
        }
        fun ridge(base: Float, amp: Float, freq: Float, colour: Color) {
            path.reset()
            path.moveTo(0f, water)
            for (n in 0..40) {
                val u = n / 40f
                path.lineTo(u * w, water - h * (base + amp * sin(u * freq) + amp * 0.5f * sin(u * freq * 2.3f + 1f)))
            }
            path.lineTo(w, water)
            path.close()
            drawPath(path, colour)
        }
        ridge(0.10f, 0.035f, 5f, if (light) Color(0xFFC490AC) else Color(0xFF3A1748))
        ridge(0.05f, 0.022f, 9f, if (light) Color(0xFF93607F) else Color(0xFF1C0A2C))
        val ink = if (light) Color(0xFF5E3556) else Color(0xFF10051C)
        val px = w * 0.17f
        for (tier in 0 until 4) {
            val y = water - h * 0.04f - tier * h * 0.036f
            val half = w * (0.11f - tier * 0.018f)
            drawRect(ink, Offset(px - half * 0.55f, y - h * 0.024f), Size(half * 1.1f, h * 0.04f))
            path.reset()
            path.moveTo(px - half * 1.2f, y - h * 0.018f)
            path.quadraticBezierTo(px - half * 0.4f, y - h * 0.026f, px, y - h * 0.046f)
            path.quadraticBezierTo(px + half * 0.4f, y - h * 0.026f, px + half * 1.2f, y - h * 0.018f)
            path.close()
            drawPath(path, ink)
            drawRect(Color(0xFFFFC861), Offset(px - 3.dp.toPx(), y - h * 0.012f), Size(6.dp.toPx(), 8.dp.toPx()))
        }
        val river = if (light) listOf(Color(0xFFE8A6B4), Color(0xFFD9D2FF)) else listOf(Color(0xFF30124A), Color(0xFF060418))
        drawRect(Brush.verticalGradient(river.map { tinted(it) }, startY = water, endY = h), Offset(0f, water), Size(w, h - water))
        for (i in 0 until 14) {
            val y = water + h * (0.01f + 0.015f * i)
            val half = w * (0.015f + 0.006f * i) * (0.7f + 0.3f * sin(LANTERN_TAU * (t * 20f + i * 0.23f)))
            drawLine(Color(0xFFFFF1C9).copy(alpha = 0.6f - 0.035f * i), Offset(moon.x - half, y), Offset(moon.x + half, y), 1.5.dp.toPx(), StrokeCap.Round)
        }
        for (i in 0 until 18) {
            val near = (i % 3) / 2f
            val p = (t * (1 + i % 2) + i * 0.137f) % 1f
            val y = water - p * (water + h * 0.1f)
            val x = w * ((i * 0.618f) % 1f) + sin(LANTERN_TAU * (p * 3f + i * 0.21f)) * w * 0.035f
            val lw = w * (0.035f + 0.05f * near)
            val lh = lw * 1.3f
            val fade = minOf(1f, p * 8f)
            val at = Offset(x, y)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFA23A).copy(alpha = 0.55f * fade), Color.Transparent), center = at, radius = lw * 1.8f), lw * 1.8f, at)
            path.reset()
            path.moveTo(x - lw * 0.3f, y - lh * 0.5f)
            path.quadraticBezierTo(x, y - lh * 0.7f, x + lw * 0.3f, y - lh * 0.5f)
            path.quadraticBezierTo(x + lw * 0.66f, y - lh * 0.1f, x + lw * 0.32f, y + lh * 0.5f)
            path.lineTo(x - lw * 0.32f, y + lh * 0.5f)
            path.quadraticBezierTo(x - lw * 0.66f, y - lh * 0.1f, x - lw * 0.3f, y - lh * 0.5f)
            path.close()
            drawPath(path, Brush.verticalGradient(listOf(Color(0xFFFF5A36), Color(0xFFFFB443), Color(0xFFFFF0A8)), startY = y - lh * 0.6f, endY = y + lh * 0.5f), alpha = fade)
            drawLine(Color(0xFF7A2E1E).copy(alpha = fade), Offset(x - lw * 0.32f, y + lh * 0.5f), Offset(x + lw * 0.32f, y + lh * 0.5f), 2.dp.toPx())
            val mirror = water + (water - y) * 0.22f
            for (n in 0..2) {
                val half = lw * (0.45f - 0.1f * n)
                drawLine(Color(0xFFFFB347).copy(alpha = 0.55f * fade * (1f - p)), Offset(x - half, mirror + n * 5.dp.toPx()), Offset(x + half, mirror + n * 5.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
            }
        }
        daylight(light, 0.35f)
        if (showBubbles) drawBubbleField(AERO_BUBBLES, bubbleClock.value, animated)
        if (showTouchEffects) {
            BackdropTouch.version
            drawBackdropTouchEffect()
        }
    }
}
