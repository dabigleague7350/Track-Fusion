package com.biasnil.audioforge.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val LANTERN_TAU = (2 * PI).toFloat()

/**
 * A serene lantern festival across Light, Dark, and DayCycle:
 * sky lanterns replace generic glass bubbles completely — gently swaying, glowing,
 * reflecting on the river, and drifting skyward beside a misty tiered pagoda.
 */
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
    val (clock, _) = rememberSceneClocks("lanternNight")
    val animated = LocalBackdropAnimated.current
    val path = remember { Path() }
    val dayPal = dayBubblePalette()
    Canvas(modifier.fillMaxSize()) {
        val t = if (animated) clock.value else 0.12f
        val w = size.width
        val h = size.height
        val water = h * 0.77f
        fun tinted(c: Color) = if (tint != null) lerp(c, tint, 0.16f) else c

        val sky = if (light) {
            listOf(
                lerp(Color(0xFF9AB4DA), dayPal.tint, 0.12f),
                lerp(Color(0xFFE8C8D4), dayPal.tint, 0.14f),
                lerp(Color(0xFFFFD0AA), Color(0xFFFFB482), 0.35f),
            )
        } else {
            listOf(
                Color(0xFF07091C),
                Color(0xFF1D1540),
                Color(0xFF56274C),
                Color(0xFF8C3B4B),
            )
        }
        drawRect(Brush.verticalGradient(sky.map(::tinted), endY = water))

        // Horizon atmospheric haze glow
        drawRect(
            Brush.verticalGradient(
                listOf(Color.Transparent, Color(if (light) 0x55FFE0BC else 0x44FF8844)),
                startY = water * 0.52f,
                endY = water,
            ),
            size = Size(w, water),
        )

        if (!light) {
            for (i in 0 until 72) {
                val glint = 0.45f + 0.55f * sin(LANTERN_TAU * (t * 8f + i * 0.37f))
                val sx = w * ((i * 0.61803f) % 1f)
                val sy = water * 0.68f * ((i * 0.38197f) % 1f)
                val sr = (0.7f + (i % 3) * 0.45f).dp.toPx()
                drawCircle(Color(0xFFFFF4E0).copy(alpha = 0.16f + 0.56f * glint), sr, Offset(sx, sy))
            }
        }

        // Soft glowing moon with feathered halo & subtle texture
        val moon = Offset(w * 0.77f, h * 0.145f)
        val moonR = minOf(w, h) * 0.088f
        drawCircle(
            Brush.radialGradient(
                listOf(
                    Color(if (light) 0x66FFF4DC else 0x77FFE2A6),
                    Color(if (light) 0x22FFD7A8 else 0x22FF9E5A),
                    Color.Transparent,
                ),
                center = moon,
                radius = moonR * 4.2f,
            ),
            radius = moonR * 4.2f,
            center = moon,
        )
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFFFFFAF0), Color(if (light) 0xFFFFEBCC else 0xFFFAD89A)),
                center = Offset(moon.x - moonR * 0.25f, moon.y - moonR * 0.25f),
                radius = moonR * 1.4f,
            ),
            radius = moonR,
            center = moon,
        )
        drawCircle(Color(if (light) 0x16C89A78 else 0x1CC89A58), moonR * 0.24f, Offset(moon.x + moonR * 0.28f, moon.y - moonR * 0.12f))
        drawCircle(Color(if (light) 0x12B88664 else 0x16A87E42), moonR * 0.16f, Offset(moon.x - moonR * 0.20f, moon.y + moonR * 0.28f))

        // Delicate festival fireworks with tapered sparks
        val burstPalette = listOf(Color(0xFFFFD07A), Color(0xFFFF8AA6), Color(0xFF9EE4FF))
        for (i in 0 until 2) {
            val p = (t * 5f + i * 0.48f) % 1f
            if (p < 0.36f) {
                val q = p / 0.36f
                val ease = 1f - (1f - q) * (1f - q)
                val centre = Offset(w * (0.30f + 0.34f * i), h * (0.18f + 0.06f * i))
                val colour = burstPalette[i]
                val reach = w * 0.16f * ease
                val fade = (1f - q) * (if (light) 0.50f else 0.85f)
                val drop = q * q * h * 0.025f
                for (n in 0 until 22) {
                    val a = n * LANTERN_TAU / 22f
                    val len = reach * (if (n % 2 == 0) 1f else 0.72f)
                    val dx = cos(a)
                    val dy = sin(a)
                    drawLine(
                        colour.copy(alpha = fade),
                        Offset(centre.x + dx * len * 0.65f, centre.y + dy * len * 0.65f + drop),
                        Offset(centre.x + dx * len, centre.y + dy * len + drop),
                        strokeWidth = (1.6f * (1f - q * 0.5f)).dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        // Layered misty mountain ridges
        fun ridge(base: Float, amp: Float, freq: Float, shift: Float, colour: Color) {
            path.reset()
            path.moveTo(0f, water)
            for (n in 0..48) {
                val u = n / 48f
                path.lineTo(u * w, water - h * (base + amp * sin(u * freq + shift) + amp * 0.42f * sin(u * freq * 2.2f + 1.3f)))
            }
            path.lineTo(w, water)
            path.close()
            drawPath(path, colour)
        }
        ridge(0.145f, 0.042f, 4.5f, 0.4f, tinted(if (light) Color(0xFFD5A9BC) else Color(0xFF3E204E)))
        ridge(0.095f, 0.030f, 6.2f, 1.8f, tinted(if (light) Color(0xFFB17B96) else Color(0xFF281236)))
        drawRect(
            Brush.verticalGradient(
                listOf(Color.Transparent, Color(if (light) 0x38FFE7D4 else 0x1E6C3460)),
                startY = water - h * 0.14f,
                endY = water,
            ),
            topLeft = Offset(0f, water - h * 0.14f),
            size = Size(w, h * 0.14f),
        )
        ridge(0.048f, 0.020f, 8.5f, 2.7f, tinted(if (light) Color(0xFF7D506E) else Color(0xFF150822)))

        // Detailed 5-tier lakeside pagoda with warm lattice windows & upturned eaves
        val ink = if (light) Color(0xFF472844) else Color(0xFF0C0518)
        val px = w * 0.19f
        val baseTop = water - h * 0.035f
        drawRoundRect(
            ink,
            topLeft = Offset(px - w * 0.105f, baseTop - h * 0.015f),
            size = Size(w * 0.21f, h * 0.03f),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
        )
        for (tier in 0 until 5) {
            val y = baseTop - h * 0.02f - tier * h * 0.032f
            val half = w * (0.095f - tier * 0.014f)
            drawRect(ink, Offset(px - half * 0.56f, y - h * 0.025f), Size(half * 1.12f, h * 0.030f))
            path.reset()
            path.moveTo(px - half * 1.24f, y - h * 0.020f)
            path.quadraticBezierTo(px - half * 0.48f, y - h * 0.022f, px, y - h * 0.040f)
            path.quadraticBezierTo(px + half * 0.48f, y - h * 0.022f, px + half * 1.24f, y - h * 0.020f)
            path.lineTo(px + half * 0.85f, y - h * 0.012f)
            path.lineTo(px - half * 0.85f, y - h * 0.012f)
            path.close()
            drawPath(path, ink)
            val winW = (half * 0.22f).coerceAtLeast(3.dp.toPx())
            val winH = (h * 0.012f).coerceAtLeast(5.dp.toPx())
            for (side in -1..1) {
                val wx = px + side * half * 0.26f - winW / 2f
                drawRoundRect(
                    Color(0xFFFFCA68).copy(alpha = 0.82f - tier * 0.06f),
                    topLeft = Offset(wx, y - winH - 1.dp.toPx()),
                    size = Size(winW, winH),
                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
                )
            }
        }
        val spireBase = baseTop - h * 0.02f - 5 * h * 0.032f - h * 0.015f
        drawLine(ink, Offset(px, spireBase), Offset(px, spireBase - h * 0.036f), 2.dp.toPx(), StrokeCap.Round)
        drawCircle(Color(0xFFFFD07A).copy(alpha = 0.8f), 2.dp.toPx(), Offset(px, spireBase - h * 0.038f))

        // River surface & shimmering moon path
        val river = if (light) listOf(Color(0xFFD99BAE), Color(0xFF9E8CB8), Color(0xFF6E628E))
        else listOf(Color(0xFF3E1C4C), Color(0xFF1A0F34), Color(0xFF070517))
        drawRect(Brush.verticalGradient(river.map(::tinted), startY = water, endY = h), Offset(0f, water), Size(w, h - water))
        drawLine(Color(if (light) 0x55FFEBD2 else 0x33FFAA66), Offset(0f, water), Offset(w, water), 1.dp.toPx())
        for (i in 0 until 18) {
            val fy = i / 18f
            val y = water + (h - water) * (0.04f + fy * 0.90f)
            val drift = sin(LANTERN_TAU * (t * 14f + i * 0.27f))
            val half = w * (0.020f + 0.055f * fy) * (0.68f + 0.32f * abs(drift))
            drawLine(
                Color(0xFFFFEBC0).copy(alpha = 0.48f - 0.34f * fy),
                Offset(moon.x - half + drift * 4.dp.toPx(), y),
                Offset(moon.x + half + drift * 4.dp.toPx(), y),
                (1.2f + fy * 1.4f).dp.toPx(),
                StrokeCap.Round,
            )
        }

        // Sky lanterns replace generic bubbles completely!
        val count = if (showBubbles) {
            when (AeroBubbles.bubbleLook) { 0 -> 6; 1 -> 14; else -> 22 }
        } else 8
        for (i in 0 until count) {
            val depth = (i % 4) / 3f
            val speed = 0.7f + 0.45f * depth
            val p = (t * speed + i * 0.1618f) % 1f
            val y = water + h * 0.02f - p * (water + h * 0.14f)
            val sway = sin(LANTERN_TAU * (p * 2.2f + i * 0.29f + t * 2f)) * w * (0.022f + 0.026f * depth)
            val x = w * ((i * 0.61803f + 0.08f) % 0.92f + 0.04f) + sway
            val lw = w * (0.024f + 0.042f * depth)
            val lh = lw * 1.32f
            val fade = (minOf(1f, p * 7f) * minOf(1f, (1f - p) * 5f)).coerceIn(0f, 1f)
            val flicker = 0.88f + 0.12f * sin(LANTERN_TAU * (t * 16f + i * 1.7f))
            val at = Offset(x, y)

            drawCircle(
                Brush.radialGradient(
                    listOf(
                        Color(0xFFFFAE42).copy(alpha = (if (light) 0.34f else 0.48f) * fade * flicker),
                        Color(0xFFFF6A2A).copy(alpha = 0.12f * fade),
                        Color.Transparent,
                    ),
                    center = at,
                    radius = lw * 2.1f,
                ),
                radius = lw * 2.1f,
                center = at,
            )

            path.reset()
            path.moveTo(x - lw * 0.28f, y - lh * 0.48f)
            path.quadraticBezierTo(x, y - lh * 0.66f, x + lw * 0.28f, y - lh * 0.48f)
            path.quadraticBezierTo(x + lw * 0.64f, y - lh * 0.08f, x + lw * 0.30f, y + lh * 0.46f)
            path.lineTo(x - lw * 0.30f, y + lh * 0.46f)
            path.quadraticBezierTo(x - lw * 0.64f, y - lh * 0.08f, x - lw * 0.28f, y - lh * 0.48f)
            path.close()
            drawPath(
                path,
                Brush.verticalGradient(
                    listOf(
                        Color(0xFFFF6230).copy(alpha = 0.92f),
                        Color(0xFFFFB84D).copy(alpha = 0.96f),
                        Color(0xFFFFF2B8).copy(alpha = 0.98f),
                    ),
                    startY = y - lh * 0.56f,
                    endY = y + lh * 0.46f,
                ),
                alpha = fade * flicker,
            )
            drawLine(
                Color(0xFF7A2A1A).copy(alpha = 0.72f * fade),
                Offset(x - lw * 0.30f, y + lh * 0.46f),
                Offset(x + lw * 0.30f, y + lh * 0.46f),
                (1.4f + depth * 0.8f).dp.toPx(),
                StrokeCap.Round,
            )
            drawPath(path, Color(0xFFFFE6A8).copy(alpha = 0.22f * fade), style = Stroke(0.7.dp.toPx()))

            if (p < 0.72f) {
                val mirror = water + (water - y) * 0.24f
                if (mirror < h) {
                    val reflFade = (1f - p / 0.72f) * fade * (if (light) 0.35f else 0.52f)
                    for (n in 0..2) {
                        val half = lw * (0.48f - 0.12f * n)
                        drawLine(
                            Color(0xFFFFBC58).copy(alpha = reflFade * (1f - n * 0.22f)),
                            Offset(x - half, mirror + n * 5.dp.toPx()),
                            Offset(x + half, mirror + n * 5.dp.toPx()),
                            1.8.dp.toPx(),
                            StrokeCap.Round,
                        )
                    }
                }
            }
        }

        // Tiny drifting embers near the water
        for (i in 0 until 14) {
            val ep = (t * 2f + i * 0.217f) % 1f
            val ex = w * ((i * 0.471f) % 1f) + sin(LANTERN_TAU * (ep * 2f + i)) * 18.dp.toPx()
            val ey = water + h * 0.04f - ep * h * 0.28f
            val ea = sin(ep * PI.toFloat()).coerceIn(0f, 1f) * 0.65f
            drawCircle(Color(0xFFFFD884).copy(alpha = ea), (1.1f + (i % 2) * 0.8f).dp.toPx(), Offset(ex, ey))
        }

        if (showTouchEffects) {
            BackdropTouch.version
            drawBackdropTouchEffect()
        }
    }
}
