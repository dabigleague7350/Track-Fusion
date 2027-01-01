package com.biasnil.audioforge.ui

import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The four extra Frutiger sub-looks, picked in Settings -> Appearance (AppSettings.extraLook):
 * 1 Frutiger Aurora, 2 Metro, 3 Dark Aero, 4 Technozen. Each is drawn here from the reference wallpapers
 * (no pictures): a layer that never changes and a layer that moves with a 60 second clock (the glass
 * bubbles on a 4 minute one), so nothing recomposes while it plays. Every cycle count is a whole number,
 * so the 60 second loop has no jump.
 */

private class LookDot(val x: Float, val y: Float, val size: Float, val cycles: Int, val phase: Float)

@Composable
private fun rememberLookClocks(label: String): Pair<State<Float>, State<Float>> = rememberSceneClocks(label)

private fun wave(t: Float, cycles: Float, phase: Float): Float = sin(2.0 * PI * (t * cycles + phase)).toFloat()

private fun bez(a: Offset, b: Offset, c: Offset, d: Offset, s: Float): Offset {
    val u = 1f - s
    val x = u * u * u * a.x + 3f * u * u * s * b.x + 3f * u * s * s * c.x + s * s * s * d.x
    val y = u * u * u * a.y + 3f * u * u * s * b.y + 3f * u * s * s * c.y + s * s * s * d.y
    return Offset(x, y)
}

/**
 * A bundle of [count] thin curves that run across the screen together, twist round each other and fan out
 * in the middle: the silky ribbons of the Vista Aurora and the grey waves of the dark wallpapers.
 */
private fun DrawScope.silk(
    path: Path, t: Float, baseY: Float, amp: Float, spread: Float, count: Int, phase: Float, cycles: Int,
    from: Color, to: Color, alpha: Float, stroke: Float,
) {
    val w = size.width
    val steps = 26
    for (i in 0 until count) {
        val f = i / (count - 1f)
        path.reset()
        for (s in 0..steps) {
            val u = s / steps.toFloat()
            val open = 0.15f + 0.85f * sin(PI * u).toFloat()
            val y = baseY +
                amp * wave(t, cycles.toFloat(), u * 0.9f + phase) +
                (f - 0.5f) * spread * open * (0.75f + 0.25f * wave(t, cycles.toFloat(), f * 0.6f + phase + u * 0.3f))
            if (s == 0) path.moveTo(u * w, y) else path.lineTo(u * w, y)
        }
        val mid = 1f - abs(f - 0.5f) * 2f
        drawPath(path, lerp(from, to, f).copy(alpha = alpha * (0.35f + 0.65f * mid)), style = Stroke(stroke))
    }
}

/** How high the far shore's mountains rise above the horizon (a fraction of the screen's height) at [u]. */
private fun auroraRidge(u: Float, layer: Int): Float = when (layer) {
    0 -> 0.055f + 0.07f * (1f - abs(sin(u * 6.5f + 0.6f))) + 0.022f * (1f - abs(sin(u * 17f)))
    else -> 0.025f + 0.045f * (1f - abs(sin(u * 9f + 2f))) + 0.014f * (1f - abs(sin(u * 23f + 1f)))
}

private fun DrawScope.sparkle(c: Offset, r: Float, colour: Color, a: Float) {
    drawLine(colour.copy(alpha = a * 0.8f), Offset(c.x - r, c.y), Offset(c.x + r, c.y), strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round)
    drawLine(colour.copy(alpha = a * 0.8f), Offset(c.x, c.y - r), Offset(c.x, c.y + r), strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round)
    drawCircle(Color.White.copy(alpha = a), radius = r * 0.28f, center = c)
}

// ---------------------------------------------------------------------------------------------------------
// Frutiger Aurora
// ---------------------------------------------------------------------------------------------------------

/**
 * Frutiger Aurora, after the Vista Aurora wallpapers: soft vertical curtains of light falling from the
 * top of a deep blue sky, a bright horizon line with its reflection below, and silky bundles of fine
 * glowing lines that sweep and twist across the screen while the colours slowly drift between green,
 * teal, blue and violet. Stars twinkle and the glass bubbles float in front.
 */
@Composable
fun AuroraBackground(
    modifier: Modifier = Modifier,
    light: Boolean = false,
    veil: Color = Color.Black.copy(alpha = 0.12f),
    tint: Color? = null,
    showBubbles: Boolean = true,
    showTouchEffects: Boolean = true,
    listenToTouch: Boolean = true,
) {
    // Light and dark are the same scene now (Round 7): the same curtains, ridges, lake, silk and
    // bubbles, only recoloured for daylight. Switching Appearance no longer jumps to a different place.
    if (listenToTouch) BackdropTouchTimer()
    val curtains = remember {
        val random = Random(5)
        val palette = listOf(Color(0xFF3DFFB0), Color(0xFF46C8FF), Color(0xFF7A6BFF), Color(0xFFB6FF5A), Color(0xFF00B3A6), Color(0xFFFF5AD1))
        List(15) { LookDot(random.nextFloat(), 0.15f + random.nextFloat() * 0.45f, 0.5f + random.nextFloat(), it % palette.size, random.nextFloat()) } to palette
    }
    val stars = remember {
        val random = Random(61)
        List(70) { LookDot(random.nextFloat(), random.nextFloat() * 0.62f, 0.6f + random.nextFloat() * 1.4f, 1 + random.nextInt(4), random.nextFloat()) }
    }
    val rays = remember {
        val random = Random(9)
        List(7) { LookDot(0.06f + it * 0.14f + random.nextFloat() * 0.04f, 0f, 0.6f + random.nextFloat() * 0.8f, 1 + it % 2, random.nextFloat()) }
    }
    val curtain = remember {
        Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color(0x66B46CFF), 0.88f to Color(0xCC3DFFB0), 1f to Color.Transparent, startY = 0f, endY = 1f)
    }
    val path = remember { Path() }
    val animated = LocalBackdropAnimated.current
    val (clock, bubbleClock) = rememberLookClocks("aurora")

    // Layer 1, never redrawn: the sky, the curtains of light, the horizon and its reflection.
    Canvas(modifier.fillMaxSize().cachedLayer()) {
        val w = size.width
        val h = size.height
        val horizon = h * 0.80f
        drawRect(
            Brush.verticalGradient(
                if (light) listOf(Color(0xFFF5FCFF), Color(0xFFC8F0F2), Color(0xFFD7D8FA), Color(0xFFF8F3FF))
                else listOf(Color(0xFF020A26), Color(0xFF05366A), Color(0xFF0A6C86), Color(0xFF031A4A)),
            ),
        )
        // Soft glowing aurora washes (feathered radially — no hard vertical stripe rectangles).
        val (dots, palette) = curtains
        dots.take(6).forEachIndexed { idx, d ->
            val c = palette[idx % palette.size]
            val cx = w * (0.12f + idx * 0.15f)
            val cy = h * (0.20f + (idx % 3) * 0.13f)
            val rad = w * (0.48f + 0.10f * d.size)
            drawCircle(
                Brush.radialGradient(
                    listOf(c.copy(alpha = if (light) 0.22f else 0.26f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = rad,
                ),
                radius = rad,
                center = Offset(cx, cy),
            )
        }
        // Smooth atmospheric horizon haze & calm lake mirror glow (no harsh white bar line).
        drawRect(
            Brush.verticalGradient(
                listOf(Color.Transparent, (if (light) Color(0xFF35A7E0) else Color(0xFF3DF2D5)).copy(alpha = 0.30f)),
                startY = horizon - h * 0.16f,
                endY = horizon,
            ),
            topLeft = Offset(0f, horizon - h * 0.16f),
            size = Size(w, h * 0.16f),
        )
        drawRect(
            Brush.verticalGradient(
                listOf((if (light) Color(0xFFBCE9FF) else Color(0xFF0B5C8A)).copy(alpha = 0.58f), (if (light) Color(0xFFE7F5FF) else Color(0xFF02112B)).copy(alpha = 0.90f)),
                startY = horizon,
                endY = h,
            ),
            topLeft = Offset(0f, horizon),
            size = Size(w, h - horizon),
        )
        drawRect(
            Brush.verticalGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = if (light) 0.45f else 0.26f), Color.Transparent),
                startY = horizon - 6.dp.toPx(),
                endY = horizon + 6.dp.toPx(),
            ),
            topLeft = Offset(0f, horizon - 6.dp.toPx()),
            size = Size(w, 12.dp.toPx()),
        )
        // Two ridges of dark mountains along the far shore, each with a faint mirror image in the lake.
        for (layer in 0 until 2) {
            val up = Path()
            val down = Path()
            up.moveTo(0f, horizon)
            down.moveTo(0f, horizon)
            val steps = 70
            for (i in 0..steps) {
                val u = i / steps.toFloat()
                val rise = auroraRidge(u, layer) * h
                up.lineTo(u * w, horizon - rise)
                down.lineTo(u * w, horizon + rise * 0.7f)
            }
            up.lineTo(w, horizon)
            up.close()
            down.lineTo(w, horizon)
            down.close()
            drawPath(down, (if (light) Color(0xFF6FA3C8) else Color(0xFF020A1E)).copy(alpha = if (layer == 0) 0.30f else 0.45f))
            drawPath(
                up,
                if (light) (if (layer == 0) Color(0xFF7FB6D9) else Color(0xFF4C7FA8))
                else (if (layer == 0) Color(0xFF05193A) else Color(0xFF020B1E)),
            )
            if (layer == 0) {
                val snow = Path()
                for (i in 0..steps) {
                    val y = horizon - auroraRidge(i / steps.toFloat(), 0) * h
                    if (i == 0) snow.moveTo(0f, y) else snow.lineTo(i / steps.toFloat() * w, y)
                }
                for (i in steps downTo 0) {
                    val rise = auroraRidge(i / steps.toFloat(), 0) * h
                    val deep = h * (0.014f + 0.012f * ((i * 7) % 5) / 5f)
                    snow.lineTo(i / steps.toFloat() * w, horizon - maxOf(minOf(rise, h * 0.092f), rise - deep))
                }
                snow.close()
                drawPath(snow, Color(0xFFBFD9F2).copy(alpha = if (light) 0.95f else 0.55f))
            }
        }
        // A dense fringe of firs, each in three tiers of boughs.
        val pine = Path()
        val ink = if (light) Color(0xFF2C5D3E) else Color(0xFF010712)
        for (i in 0 until 64) {
            val x = (i + (i * 0.618f) % 0.8f) / 64f * w
            val ph = (0.016f + 0.04f * ((i * 37) % 11) / 11f) * h
            pine.reset()
            for (tier in 0 until 3) {
                val top = horizon - ph + tier * ph * 0.26f
                val half = ph * (0.14f + tier * 0.07f)
                pine.moveTo(x, top)
                pine.lineTo(x + half, top + ph * 0.48f)
                pine.lineTo(x - half, top + ph * 0.48f)
                pine.close()
            }
            drawPath(pine, ink)
        }
        if (tint != null) drawRect(tint.copy(alpha = 0.14f))
    }

    // Layer 2: everything that moves.
    Canvas(Modifier.fillMaxSize()) {
        val t = clock.value
        val tb = bubbleClock.value
        val w = size.width
        val h = size.height
        // The whole sky drifts between green-yellow and magenta-violet over the minute.
        val drift = 0.5f + 0.5f * wave(t, 1f, 0f)
        drawRect(
            Brush.verticalGradient(listOf(Color(0xFFB6FF5A).copy(alpha = 0.20f * (1f - drift)), Color.Transparent), endY = h * 0.6f),
            size = Size(w, h * 0.6f),
        )
        drawRect(
            Brush.verticalGradient(listOf(Color(0xFFFF5AD1).copy(alpha = 0.22f * drift), Color.Transparent), endY = h * 0.6f),
            size = Size(w, h * 0.6f),
        )
        // Auroral curtains: upright rays hanging from a folding lower edge, mirrored in the lake.
        if (light) daySky(t)
        val turn = t * 2f * PI.toFloat()
        // silky ribbons of light with fine rays rising from each bright hem
        for (band in 0 until 3) {
            fun edge(u: Float) = h * (0.24f + band * 0.14f) + sin(u * 7f + band * 2.1f + turn * (band + 1)) * h * 0.035f + sin(u * 3f - band) * h * 0.04f
            val hue = listOf(Color(0xFF3DFFB0), Color(0xFF46C8FF), Color(0xFFB46CFF))[band]
            val a = if (light) 0.5f else 1f
            path.reset()
            for (n in 0..48) if (n == 0) path.moveTo(0f, edge(0f)) else path.lineTo(w * n / 48f, edge(n / 48f))
            for (n in 48 downTo 0) path.lineTo(w * n / 48f, edge(n / 48f) - h * (0.15f + 0.06f * sin(n / 48f * 11f + band + turn * 2f)))
            path.close()
            val mid = h * (0.24f + band * 0.14f)
            drawPath(path, Brush.verticalGradient(listOf(Color.Transparent, hue.copy(alpha = 0.22f * a), hue.copy(alpha = 0.55f * a), Color.Transparent), startY = mid - h * 0.2f, endY = mid + h * 0.08f))
            // Feathered soft vertical light wisps instead of stiff barcode stripes.
            for (n in 0..38) {
                val u = n / 38f
                val ray = 0.5f + 0.5f * sin(u * 29f + band * 7f + sin(u * 13f + turn * 3f) * 1.8f)
                val tall = h * (0.09f + 0.14f * ray)
                val rw = (w / 26f)
                translate(u * w - rw * 0.5f, edge(u) - tall) {
                    scale(1f, tall, pivot = Offset.Zero) {
                        drawRect(curtain, size = Size(rw, 1f), alpha = 0.22f * ray * a)
                    }
                }
            }
            // Luminous bottom curtain edge highlight
            path.reset()
            for (n in 0..48) if (n == 0) path.moveTo(0f, edge(0f)) else path.lineTo(w * n / 48f, edge(n / 48f))
            drawPath(path, hue.copy(alpha = 0.36f * a), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        }
        if (!light) stars.forEach { s ->
            val tw = 0.5f + 0.5f * wave(t, s.cycles.toFloat() * 3f, s.phase)
            drawCircle(Color.White.copy(alpha = 0.20f + 0.65f * tw), radius = s.size.dp.toPx() * 0.55f, center = Offset(s.x * w, s.y * h))
        }
        if (!light) {
            val moon = Offset(w * 0.80f, h * 0.115f)
            val mr = w * 0.048f
            drawCircle(Brush.radialGradient(listOf(Color(0x66CFE8FF), Color(0x2270B8FF), Color.Transparent), center = moon, radius = w * 0.28f), radius = w * 0.28f, center = moon)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0xFFD5E6FA)), center = Offset(moon.x - mr * 0.28f, moon.y - mr * 0.28f), radius = mr * 1.45f), radius = mr, center = moon)
            drawCircle(Color(0x188CA8C8), mr * 0.26f, Offset(moon.x + mr * 0.26f, moon.y - mr * 0.14f))
            drawCircle(Color(0x147894B4), mr * 0.18f, Offset(moon.x - mr * 0.18f, moon.y + mr * 0.24f))
        }
        // Shooting stars: four a minute, each a short bright streak that fades.
        for (k in 0 until 4) {
            val p = (t * 4f + k * 0.25f) % 1f
            if (p < 0.10f) {
                val q = p / 0.10f
                val sx = w * (0.15f + 0.2f * k) + q * w * 0.35f
                val sy = h * (0.06f + 0.05f * k) + q * h * 0.14f
                val tail = Offset(sx - w * 0.12f, sy - h * 0.04f)
                drawLine(
                    Brush.linearGradient(listOf(Color.White.copy(alpha = 0f), Color.White.copy(alpha = 0.9f * (1f - q))), start = tail, end = Offset(sx, sy)),
                    tail, Offset(sx, sy), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round,
                )
            }
        }
        // Soft diffused horizontal lake mirror ripples (no stiff vertical stripes)
        val shore = h * 0.80f
        for (i in 0 until 16) {
            val fy = i / 16f
            val ry = shore + (h - shore) * (0.04f + fy * 0.88f)
            val hue = listOf(Color(0xFF3DFFB0), Color(0xFF46C8FF), Color(0xFFB46CFF))[i % 3]
            val sway = wave(t, 2f, i * 0.23f) * w * 0.04f
            val span = w * (0.28f + 0.20f * ((i * 3) % 3) / 2f)
            val cx = w * ((i * 0.37f + 0.15f) % 1f) + sway
            drawLine(
                hue.copy(alpha = (if (light) 0.11f else 0.15f) * (1f - fy * 0.65f)),
                Offset(cx - span * 0.5f, ry),
                Offset(cx + span * 0.5f, ry),
                (3.5f + fy * 3f).dp.toPx(),
                StrokeCap.Round,
            )
        }
        if (!light) {
            for (i in 0 until 14) {
                val gy = shore + h * (0.014f + 0.012f * i)
                val half = w * (0.015f + 0.0055f * i) * (0.65f + 0.35f * wave(t, 3f, i * 0.19f))
                val gx = w * 0.80f + wave(t, 2f, i * 0.31f) * w * 0.016f
                drawLine(Color.White.copy(alpha = 0.42f - 0.024f * i), Offset(gx - half, gy), Offset(gx + half, gy), 1.4.dp.toPx(), StrokeCap.Round)
            }
        }
        // Aurora-only birds in daytime (hot-air balloon belongs strictly to Aero!)
        if (light) {
            for (b in 0 until 4) {
                val bp = (t * 2f + b * 0.26f) % 1f
                val bx = w * (-0.12f + bp * 1.24f)
                val by = h * (0.20f + 0.07f * b) + wave(t, 5f, b * 0.4f) * 8.dp.toPx()
                val flap = wave(t, 44f + b * 6f, b * 0.3f) * 4.dp.toPx()
                val span = (9f + (b % 2) * 3f).dp.toPx()
                val birdInk = Color(0xFF3A5A78).copy(alpha = 0.46f)
                drawLine(birdInk, Offset(bx - span, by - flap), Offset(bx, by), 1.5.dp.toPx(), StrokeCap.Round)
                drawLine(birdInk, Offset(bx, by), Offset(bx + span, by - flap), 1.5.dp.toPx(), StrokeCap.Round)
            }
        }
        auroraRare(t)
        if (showBubbles) drawBubbleField(AERO_BUBBLES, tb, animated)
        if (showTouchEffects) {
            BackdropTouch.version
            drawBackdropTouchEffect()
        }
        
    }
}

// ---------------------------------------------------------------------------------------------------------
// Metro
// ---------------------------------------------------------------------------------------------------------

private fun DrawScope.ringCluster(c: Offset, r: Float, ink: Color, accent: Color, pulse: Float) {
    val radii = listOf(1f, 0.80f, 0.60f, 0.40f)
    radii.forEachIndexed { i, k ->
        val rr = r * k * (1f + 0.03f * pulse * (if (i % 2 == 0) 1f else -1f))
        drawCircle(if (i % 2 == 0) ink else accent, radius = rr, center = c, style = Stroke((if (i % 2 == 0) 5f else 2.5f).dp.toPx()))
    }
    drawCircle(ink, radius = r * 0.20f, center = c)
    drawCircle(Color.White.copy(alpha = 0.9f), radius = r * 0.07f, center = Offset(c.x - r * 0.05f, c.y - r * 0.05f))
}

private fun DrawScope.starOutline(c: Offset, r: Float, deg: Float, colour: Color, width: Float, p: Path) {
    rotate(deg, c) {
        p.reset()
        for (i in 0 until 10) {
            val a = -PI / 2.0 + i * PI / 5.0
            val rr = if (i % 2 == 0) r else r * 0.42f
            val x = c.x + cos(a).toFloat() * rr
            val y = c.y + sin(a).toFloat() * rr
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        drawPath(p, colour, style = Stroke(width, join = StrokeJoin.Round))
    }
}

private fun DrawScope.flower(c: Offset, r: Float, deg: Float, petal: Color, heart: Color) {
    for (k in 0 until 5) {
        val a = (deg + k * 72f) * (PI / 180.0)
        drawCircle(petal, radius = r * 0.44f, center = Offset(c.x + cos(a).toFloat() * r * 0.62f, c.y + sin(a).toFloat() * r * 0.62f))
    }
    drawCircle(heart, radius = r * 0.30f, center = c)
    drawCircle(Color.White.copy(alpha = 0.75f), radius = r * 0.10f, center = Offset(c.x - r * 0.07f, c.y - r * 0.07f))
}

/** A vine: a swirling curve with leaves along it and a flower on its tip. */
private fun DrawScope.vine(
    path: Path, a: Offset, b: Offset, c: Offset, d: Offset, ink: Color, thick: Float, leaf: Color,
    leaves: Int, leafSize: Float, sway: Float,
) {
    path.reset()
    path.moveTo(a.x, a.y)
    path.cubicTo(b.x, b.y, c.x, c.y, d.x, d.y)
    drawPath(path, ink, style = Stroke(thick, cap = StrokeCap.Round))
    for (i in 1..leaves) {
        val s = i / (leaves + 1f)
        val p = bez(a, b, c, d, s)
        val q = bez(a, b, c, d, (s + 0.02f).coerceAtMost(1f))
        val ang = (atan2(q.y - p.y, q.x - p.x) * 180.0 / PI).toFloat()
        val side = if (i % 2 == 0) 1f else -1f
        rotate(ang + side * (50f + sway * 8f), p) {
            drawOval(leaf, topLeft = Offset(p.x, p.y - leafSize * 0.28f), size = Size(leafSize * (1.1f - s * 0.4f), leafSize * 0.56f))
        }
    }
}

private fun DrawScope.butterfly(c: Offset, size: Float, flap: Float, colour: Color, edge: Color) {
    val f = 0.22f + 0.78f * abs(flap)
    scale(scaleX = f, scaleY = 1f, pivot = c) {
        drawOval(colour, topLeft = Offset(c.x - size, c.y - size * 0.85f), size = Size(size, size * 0.95f))
        drawOval(colour, topLeft = Offset(c.x, c.y - size * 0.85f), size = Size(size, size * 0.95f))
        drawOval(colour.copy(alpha = 0.85f), topLeft = Offset(c.x - size * 0.8f, c.y), size = Size(size * 0.8f, size * 0.75f))
        drawOval(colour.copy(alpha = 0.85f), topLeft = Offset(c.x, c.y), size = Size(size * 0.8f, size * 0.75f))
        for (left in listOf(c.x - size, c.x)) drawOval(edge, topLeft = Offset(left, c.y - size * 0.85f), size = Size(size, size * 0.95f), style = Stroke(1.2.dp.toPx()))
    }
    drawLine(edge, Offset(c.x, c.y - size * 0.6f), Offset(c.x, c.y + size * 0.7f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
}

/**
 * Metro, after the flat vector wallpapers: bold flat colour (a pastel teal-cream-pink by day, black with
 * neon blue at night), clusters of concentric rings, a halftone patch, outlined stars, and swirling vines
 * with leaves and flowers that sway while butterflies flutter across. Flat and graphic: no gloss and no
 * glass bubbles.
 */
@Composable
fun MetroBackground(
    modifier: Modifier = Modifier,
    light: Boolean = false,
    veil: Color = Color.Black.copy(alpha = 0.12f),
    tint: Color? = null,
    showTouchEffects: Boolean = true,
    listenToTouch: Boolean = true,
) {
    if (listenToTouch) BackdropTouchTimer()
    val (clock, _) = rememberLookClocks("metro")
    val container = LocalAppContainer.current
    val accent = blueTo(if (light) Color(0xFF0078D4) else Color(0xFF2CC5FF), tint)
    val accentAlt = if (light) Color(0xFF6B4FE8) else Color(0xFF8B5CFF)
    val tiles = remember {
        val random = Random(108)
        List(16) { i ->
            val col = i % 4
            val row = i / 4
            LookDot(
                x = 0.04f + col * 0.245f + (random.nextFloat() - 0.5f) * 0.03f,
                y = 0.05f + row * 0.23f + (random.nextFloat() - 0.5f) * 0.04f,
                size = 0.17f + (i % 3) * 0.045f,
                cycles = 1 + (i % 2),
                phase = random.nextFloat(),
            )
        }
    }

    Canvas(modifier.fillMaxSize().cachedLayer()) {
        val w = size.width
        val h = size.height
        drawRect(
            Brush.linearGradient(
                if (light) listOf(Color(0xFFF1F5FB), Color(0xFFDDE7F4), Color(0xFFECEFF8))
                else listOf(Color(0xFF070C18), Color(0xFF0C1830), Color(0xFF10132A)),
                start = Offset.Zero,
                end = Offset(w, h),
            ),
        )
        // Soft architectural corner light pools.
        drawCircle(
            Brush.radialGradient(listOf(accent.copy(alpha = if (light) 0.20f else 0.30f), Color.Transparent), center = Offset(w * 0.08f, h * 0.10f), radius = w * 0.85f),
            radius = w * 0.85f,
            center = Offset(w * 0.08f, h * 0.10f),
        )
        drawCircle(
            Brush.radialGradient(listOf(accentAlt.copy(alpha = if (light) 0.16f else 0.24f), Color.Transparent), center = Offset(w * 0.94f, h * 0.88f), radius = w * 0.82f),
            radius = w * 0.82f,
            center = Offset(w * 0.94f, h * 0.88f),
        )
        // Faint structural Metro grid lines.
        val gridCol = (if (light) Color(0xFF1B2B44) else Color.White).copy(alpha = if (light) 0.045f else 0.04f)
        val cols = 6
        for (i in 1 until cols) {
            val gx = w * i / cols
            drawLine(gridCol, Offset(gx, 0f), Offset(gx, h), strokeWidth = 1.dp.toPx())
        }
        val rows = 10
        for (j in 1 until rows) {
            val gy = h * j / rows
            drawLine(gridCol, Offset(0f, gy), Offset(w, gy), strokeWidth = 1.dp.toPx())
        }
        if (tint != null) drawRect(tint.copy(alpha = 0.08f))
    }

    Canvas(Modifier.fillMaxSize()) {
        val t = clock.value
        val w = size.width
        val h = size.height
        val liveBands = container.playback.visualizer.levels()
        val bassEnergy = if (liveBands.size >= 4) ((liveBands[0] + liveBands[1] + liveBands[2] + liveBands[3]) * 0.25f).coerceIn(0f, 1f) else 0f
        val musicActive = bassEnergy > 0.04f
        // Live Metro start screen: tiles breathe subtly with the song and EQ bars follow real audio bands.
        val gap = 6.dp.toPx()
        val unit = (w - gap * 5f) / 4f
        val a = listOf(intArrayOf(0, 0, 2, 2), intArrayOf(2, 0, 1, 1), intArrayOf(3, 0, 1, 1), intArrayOf(2, 1, 2, 1))
        val b = listOf(intArrayOf(0, 0, 1, 1), intArrayOf(1, 0, 1, 1), intArrayOf(2, 0, 2, 2), intArrayOf(0, 1, 2, 1))
        val palette = listOf(accent, Color(0xFFE3008C), accentAlt, Color(0xFF00A6B4), Color(0xFFF7630C), Color(0xFF10893E), Color(0xFF3F51C9))
        for (block in 0 until 5) (if (block % 2 == 0) a else b).forEachIndexed { slot, c ->
            val idx = block * 4 + slot
            val col = if (block % 4 >= 2) 4 - c[0] - c[2] else c[0]
            val tx = gap + col * (unit + gap)
            val ty = gap + (block * 2 + c[1]) * (unit + gap)
            val tw = unit * c[2] + gap * (c[2] - 1)
            val th = unit * c[3] + gap * (c[3] - 1)
            val x = t * 6f + idx * 0.137f
            val q = x - kotlin.math.floor(x)
            val flip = if (q < 0.06f) abs(kotlin.math.cos(q / 0.06f * PI.toFloat())).coerceAtLeast(0.02f) else 1f
            val kind = kotlin.math.floor(x + 0.97f).toInt().mod(6)
            val base = palette[(idx * 3) % palette.size]
            val hue = if (tint != null) lerp(base, tint, 0.35f) else base
            val cx = tx + tw * 0.5f
            val cy = ty + th * 0.5f
            scale(1f, flip, pivot = Offset(cx, cy)) {
            val end = lerp(hue, if (light) Color.White else Color.Black, 0.4f)
            drawRect(Brush.linearGradient(listOf(hue, end), Offset(tx, ty), Offset(tx + tw, ty + th)), Offset(tx, ty), Size(tw, th), alpha = if (light) 0.48f else 0.62f)
            drawRect(Color.White.copy(alpha = 0.16f), Offset(tx, ty), Size(tw, th), style = Stroke(1.dp.toPx()))
            val glyph = Color.White.copy(alpha = if (light) 0.85f else 0.55f)
            val u = minOf(tw, th) * 0.18f
            val line = 2.dp.toPx()
            when (kind) {
                0 -> { for (bar in 0 until 5) {
                    val bandIdx = ((bar * 3 + idx * 2) % liveBands.size.coerceAtLeast(1))
                    val liveVal = if (liveBands.isNotEmpty() && musicActive) liveBands[bandIdx] else abs(wave(t, 52f + bar * 11f, bar * 0.21f + idx * 0.11f)) * 0.55f
                    val level = u * (0.28f + 1.55f * liveVal.coerceIn(0.05f, 1f))
                    drawRect(glyph, Offset(cx - u + bar * u * 0.45f, cy + u - level), Size(u * 0.28f, level))
                } }
                1 -> {
                    val pulseR = 1f + bassEnergy * 0.18f
                    drawCircle(glyph, u * pulseR, Offset(cx, cy), style = Stroke(line))
                    drawCircle(glyph, u * (0.62f + bassEnergy * 0.10f), Offset(cx, cy), style = Stroke(line * 0.5f))
                    drawCircle(glyph, u * 0.20f, Offset(cx, cy))
                }
                2 -> {
                    drawOval(glyph, Offset(cx - u * 0.8f, cy + u * 0.35f), Size(u * 0.75f, u * 0.55f))
                    drawOval(glyph, Offset(cx + u * 0.35f, cy + u * 0.15f), Size(u * 0.75f, u * 0.55f))
                    drawLine(glyph, Offset(cx - u * 0.1f, cy + u * 0.6f), Offset(cx - u * 0.1f, cy - u * 0.7f), line)
                    drawLine(glyph, Offset(cx + u * 1.05f, cy + u * 0.4f), Offset(cx + u * 1.05f, cy - u * 0.9f), line)
                    drawLine(glyph, Offset(cx - u * 0.1f, cy - u * 0.7f), Offset(cx + u * 1.05f, cy - u * 0.9f), line * 2f)
                }
                3 -> {
                    val arrow = Path()
                    arrow.moveTo(cx - u * 0.6f, cy - u); arrow.lineTo(cx + u, cy); arrow.lineTo(cx - u * 0.6f, cy + u); arrow.close()
                    drawPath(arrow, glyph)
                }
                4 -> for (k in -4..4) {
                    val bandIdx = (((k + 4) * 2 + idx) % liveBands.size.coerceAtLeast(1))
                    val liveVal = if (liveBands.isNotEmpty() && musicActive) liveBands[bandIdx] else abs(sin(k * 1.7f + idx + t * 18f)) * 0.5f
                    val tall = u * (0.20f + liveVal.coerceIn(0.05f, 1f) * 1.18f)
                    drawLine(glyph, Offset(cx + k * u * 0.3f, cy - tall), Offset(cx + k * u * 0.3f, cy + tall), line, StrokeCap.Round)
                }
                else -> {
                    drawArc(glyph, 180f, 180f, false, Offset(cx - u, cy - u), Size(u * 2f, u * 2f), style = Stroke(line))
                    drawRoundRect(glyph, Offset(cx - u * 1.15f, cy - u * 0.1f), Size(u * 0.5f, u * 0.9f), CornerRadius(u * 0.2f, u * 0.2f))
                    drawRoundRect(glyph, Offset(cx + u * 0.65f, cy - u * 0.1f), Size(u * 0.5f, u * 0.9f), CornerRadius(u * 0.2f, u * 0.2f))
                }
            }
            }
        }
        // Audio-reactive architectural light sweep (no forced sun rays in Metro!).
        val sweepX = (-0.4f + ((t * 1.5f) % 1f) * 1.8f) * w
        drawRect(
            Brush.linearGradient(
                listOf(
                    Color.Transparent,
                    accent.copy(alpha = (if (light) 0.10f else 0.14f) + bassEnergy * 0.12f),
                    Color.Transparent,
                ),
                start = Offset(sweepX, 0f),
                end = Offset(sweepX + w * 0.46f, h * 0.72f),
            ),
        )
        if (showTouchEffects) {
            BackdropTouch.version
            drawBackdropTouchEffect()
        }
    }
}

// ---------------------------------------------------------------------------------------------------------
// Dark Aero
// ---------------------------------------------------------------------------------------------------------

/** A glossy black cube seen corner-on: a bright top, dark sides, a white rim and a sharp highlight. */
private fun DrawScope.glossCube(c: Offset, r: Float, deg: Float, glint: Color?, p: Path) {
    val dx = r * 0.866f
    val dy = r * 0.5f
    rotate(deg, c) {
        // top: glossy obsidian-slate glass with crisp cyan rim
        p.reset(); p.moveTo(c.x, c.y - r); p.lineTo(c.x + dx, c.y - dy); p.lineTo(c.x, c.y); p.lineTo(c.x - dx, c.y - dy); p.close()
        drawPath(p, Brush.linearGradient(listOf(Color(0xFF3E5570), Color(0xFF101824)), start = Offset(c.x - dx, c.y - r), end = Offset(c.x + dx, c.y)))
        drawPath(p, Color(0xFF9BE6FF).copy(alpha = 0.36f), style = Stroke(1.dp.toPx(), join = StrokeJoin.Round))
        // left
        p.reset(); p.moveTo(c.x - dx, c.y - dy); p.lineTo(c.x, c.y); p.lineTo(c.x, c.y + r); p.lineTo(c.x - dx, c.y + dy); p.close()
        drawPath(p, Brush.linearGradient(listOf(Color(0xFF162233), Color(0xFF060A12)), start = Offset(c.x - dx, c.y - dy), end = Offset(c.x, c.y + r)))
        drawPath(p, Color.White.copy(alpha = 0.20f), style = Stroke(1.dp.toPx(), join = StrokeJoin.Round))
        // right
        p.reset(); p.moveTo(c.x, c.y); p.lineTo(c.x + dx, c.y - dy); p.lineTo(c.x + dx, c.y + dy); p.lineTo(c.x, c.y + r); p.close()
        drawPath(p, Brush.linearGradient(listOf(Color(0xFF283A52), Color(0xFF0B111C)), start = Offset(c.x + dx, c.y - dy), end = Offset(c.x, c.y + r)))
        drawPath(p, Color(0xFFD5A8FF).copy(alpha = 0.24f), style = Stroke(1.dp.toPx(), join = StrokeJoin.Round))
        // crisp specular edge highlights (removed flat oval spot on top face)
        drawLine(Color.White.copy(alpha = 0.85f), Offset(c.x - dx, c.y - dy), Offset(c.x, c.y - r), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
        drawLine(Color(0xFF7FE9FF).copy(alpha = 0.55f), Offset(c.x, c.y - r), Offset(c.x + dx, c.y - dy), strokeWidth = 1.2.dp.toPx(), cap = StrokeCap.Round)
        drawLine(Color.White.copy(alpha = 0.40f), Offset(c.x - dx, c.y - dy), Offset(c.x - dx, c.y + dy), strokeWidth = 1.2.dp.toPx(), cap = StrokeCap.Round)
        if (glint != null) {
            drawLine(glint.copy(alpha = 0.85f), Offset(c.x + dx, c.y - dy), Offset(c.x, c.y + r), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(Brush.radialGradient(listOf(glint.copy(alpha = 0.55f), Color.Transparent), center = Offset(c.x + dx * 0.5f, c.y + dy * 0.6f), radius = r * 0.7f), radius = r * 0.7f, center = Offset(c.x + dx * 0.5f, c.y + dy * 0.6f))
        }
    }
}

/**
 * Dark Aero, after the black glass wallpapers: pure black, a field of glossy black cubes with white rims
 * that tumble and drift slowly (a few catching cyan and magenta light), long grey silk waves across the
 * middle, soft coloured glows in the corners and the glass bubbles with their bright rims.
 */
@Composable
fun DarkAeroBackground(
    modifier: Modifier = Modifier,
    light: Boolean = false,
    veil: Color = Color.Black.copy(alpha = 0.12f),
    tint: Color? = null,
    showBubbles: Boolean = true,
    showTouchEffects: Boolean = true,
    listenToTouch: Boolean = true,
) {
    if (light) { PearlAeroBackground(modifier, veil, tint); return }
    if (listenToTouch) BackdropTouchTimer()
    val cubes = remember {
        val random = Random(77)
        List(11) { LookDot(0.04f + random.nextFloat() * 0.92f, 0.04f + random.nextFloat() * 0.70f, 22f + random.nextFloat() * 44f, if (it % 2 == 0) 1 else -1, random.nextFloat()) }
    }
    val sparks = remember {
        val random = Random(17)
        List(24) { LookDot(random.nextFloat(), random.nextFloat(), 2f + random.nextFloat() * 4f, 2 + random.nextInt(4), random.nextFloat()) }
    }
    val path = remember { Path() }
    val animated = LocalBackdropAnimated.current
    val (clock, bubbleClock) = rememberLookClocks("darkAero")

    Canvas(modifier.fillMaxSize().cachedLayer()) {
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(if (light) listOf(Color(0xFFF4F8FF), Color(0xFFD4E3F6), Color(0xFFEEE6FB)) else listOf(Color(0xFF060B18), Color(0xFF03050C), Color(0xFF0A1024))))
        drawCircle(
            Brush.radialGradient(listOf(blueTo(Color(0xFF1FB8FF), tint).copy(alpha = 0.30f), Color.Transparent), center = Offset(0f, h * 0.95f), radius = w * 0.95f),
            radius = w * 0.95f, center = Offset(0f, h * 0.95f),
        )
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFFD13CFF).copy(alpha = 0.24f), Color.Transparent), center = Offset(w, h * 0.05f), radius = w * 0.9f),
            radius = w * 0.9f, center = Offset(w, h * 0.05f),
        )
        // A glossy black floor with a grid running back to the horizon and a cyan edge.
        val hy = h * 0.80f
        drawRect(Brush.verticalGradient(if (light) listOf(Color(0xFFEAF0F7), Color(0xFFC9D5E4)) else listOf(Color(0xFF0B0C10), Color(0xFF000000)), startY = hy, endY = h), topLeft = Offset(0f, hy), size = Size(w, h - hy))
        for (k in -8..8) {
            drawLine(blueTo(Color(0xFF38D6FF), tint).copy(alpha = 0.10f), Offset(w / 2f + k * w * 0.03f, hy), Offset(w / 2f + k * w * 0.30f, h), strokeWidth = 1.dp.toPx())
        }
        for (j in 1..6) {
            val y = hy + (h - hy) * (j / 6f) * (j / 6f)
            drawLine(blueTo(Color(0xFF38D6FF), tint).copy(alpha = 0.10f), Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
        }
        drawLine(blueTo(Color(0xFF38D6FF), tint).copy(alpha = 0.55f), Offset(0f, hy), Offset(w, hy), strokeWidth = 1.5.dp.toPx())
        // A night city beyond the glass floor, mirrored in it.
        for (i in 0 until 22) {
            val bw = w * (0.035f + (i * 7 % 5) * 0.008f)
            val x = i * w / 22f - w * 0.01f
            val bh = h * (0.04f + (i * 13 % 11) * 0.011f)
            drawRect(Color(0xFF0A1122), Offset(x, hy - bh), Size(bw, bh))
            drawRect(Color(0x55101C36), Offset(x, hy), Size(bw, bh * 0.6f))
            drawLine(Color(0x664FD8FF), Offset(x, hy - bh), Offset(x + bw, hy - bh), 1.dp.toPx())
            var y = hy - bh + 5.dp.toPx()
            var k = i
            while (y < hy - 5.dp.toPx()) {
                if (k % 3 != 0) {
                    val lit = if (k % 5 == 0) Color(0xFFD5A8FF) else Color(0xFF7FE3FF)
                    drawRect(lit.copy(alpha = 0.75f), Offset(x + bw * 0.2f, y), Size(bw * 0.22f, 2.5.dp.toPx()))
                    drawRect(lit.copy(alpha = 0.16f), Offset(x + bw * 0.2f, 2f * hy - y), Size(bw * 0.22f, 2.5.dp.toPx()))
                }
                y += 7.dp.toPx()
                k += 7
            }
        }
        if (tint != null) drawRect(tint.copy(alpha = 0.12f))
    }

    Canvas(Modifier.fillMaxSize()) {
        val t = clock.value
        val tb = bubbleClock.value
        val w = size.width
        val h = size.height
        // Slow searchlight beams sweeping down from above.
        val floorY = h * 0.80f
        for (k in 0 until 3) {
            val x0 = w * (0.18f + 0.3f * k) + wave(t, 1f, k * 0.3f) * w * 0.05f
            path.reset()
            path.moveTo(x0, 0f)
            path.lineTo(x0 + w * 0.06f, 0f)
            path.lineTo(x0 + w * 0.34f, floorY)
            path.lineTo(x0 + w * 0.12f, floorY)
            path.close()
            drawPath(path, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.09f), Color.Transparent), startY = 0f, endY = floorY))
        }
        // The silk waves sit behind the cubes.
        cubes.forEachIndexed { i, d ->
            val bob = wave(t, 2f, d.phase) * 10.dp.toPx()
            val deg = d.phase * 360f + t * 360f * d.cycles * (if (i % 3 == 0) 1 else 1)
            val glint = when (i) { 2 -> blueTo(Color(0xFF38D6FF), tint); 6 -> Color(0xFFFF4FD8); 9 -> blueTo(Color(0xFF38D6FF), tint); else -> null }
            glossCube(Offset(d.x * w, d.y * h + bob), d.size.dp.toPx(), deg, glint, path)
            val rr = d.size.dp.toPx()
            val low = floorY + (floorY - d.y * h - bob) * 0.24f
            drawOval(Color(0x224FD8FF), Offset(d.x * w - rr * 0.8f, low - rr * 0.18f), Size(rr * 1.6f, rr * 0.36f))
        }
        darkAeroTraffic(t)
        darkAeroRare(t)
        drawRect(veil)
        if (showBubbles) drawBubbleField(AERO_BUBBLES, tb, animated)
        if (showTouchEffects) {
            BackdropTouch.version
            drawBackdropTouchEffect()
        }
        if (light) drawRect(Color.White.copy(alpha = 0.42f))
        sparks.forEach { s ->
            val tw = 0.5f + 0.5f * wave(t, s.cycles.toFloat(), s.phase)
            val my = (((s.y - t * s.cycles) % 1f) + 1f) % 1f // the motes drift slowly upwards
            sparkle(Offset(s.x * w, my * h), s.size.dp.toPx(), Color(0xFFBFE4FF), tw * tw * 0.9f)
        }
    }
}

// ---------------------------------------------------------------------------------------------------------
// Technozen
// ---------------------------------------------------------------------------------------------------------

private fun DrawScope.lamp(x: Float, length: Float, r: Float, deg: Float, light: Boolean) {
    rotate(deg, Offset(x, 0f)) {
        drawLine(Color.White.copy(alpha = 0.7f), Offset(x, 0f), Offset(x, length), strokeWidth = 1.5.dp.toPx())
        val c = Offset(x, length + r)
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White, if (light) Color(0xFFE4F7C8) else Color(0xFFB8E0A8), if (light) Color(0xFFB7E27A) else Color(0xFF6BAA5A)),
                center = Offset(c.x - r * 0.3f, c.y - r * 0.3f), radius = r * 1.5f,
            ),
            radius = r, center = c,
        )
        // the dotted grid on the sphere
        for (gy in -2..2) for (gx in -2..2) {
            val px = c.x + gx * r * 0.36f
            val py = c.y + gy * r * 0.36f
            if ((px - c.x) * (px - c.x) + (py - c.y) * (py - c.y) < r * r * 0.72f) {
                drawCircle(Color.Black.copy(alpha = 0.10f), radius = r * 0.05f, center = Offset(px, py))
            }
        }
    }
}

/**
 * Technozen, after the lime-and-white futuristic rooms: a glowing lime gradient, a big round white-ringed
 * window with bubbles rising in it, a glossy white floor, a glass globe turning slowly with its
 * meridians, white spherical lamps swaying on their cords, small white cubes drifting down and green
 * butterflies fluttering by, with the glass bubbles in front. At night the lime becomes deep green.
 */
@Composable
fun TechnozenBackground(
    modifier: Modifier = Modifier,
    light: Boolean = false,
    veil: Color = Color.Black.copy(alpha = 0.12f),
    tint: Color? = null,
    showBubbles: Boolean = true,
    showTouchEffects: Boolean = true,
    listenToTouch: Boolean = true,
) {
    if (listenToTouch) BackdropTouchTimer()
    val motes = remember {
        val random = Random(73)
        List(16) { LookDot(random.nextFloat(), random.nextFloat(), 2.2f + random.nextFloat() * 3.8f, 1 + random.nextInt(3), random.nextFloat()) }
    }
    val animated = LocalBackdropAnimated.current
    val (clock, bubbleClock) = rememberLookClocks("technozen")
    val dayPal = dayBubblePalette()
    val accentCol = tint?.let { lerp(Color(0xFF4CD97B), it, 0.42f) } ?: Color(0xFF4CD97B)
    val glowCol = lerp(accentCol, Color(0xFF9DF0B8), 0.35f)
    val caneCol = if (light) Color(0xFF4D7B5C) else Color(0xFF1F543E)
    val leafCol = if (light) Color(0xFF3E7852) else Color(0xFF286E4E)

    Canvas(modifier.fillMaxSize().cachedLayer()) {
        val w = size.width
        val h = size.height
        val sky = if (light) {
            listOf(
                lerp(Color(0xFFDEEFE6), dayPal.tint, 0.12f),
                lerp(Color(0xFFC2E0D2), dayPal.tint, 0.10f),
                Color(0xFF9CC8B6),
            )
        } else {
            listOf(
                Color(0xFF04110D),
                Color(0xFF09241B),
                Color(0xFF103A2C),
            )
        }
        drawRect(Brush.verticalGradient(sky))

        // Soft top ambient sanctuary light
        drawCircle(
            Brush.radialGradient(
                listOf(
                    (if (light) Color.White else glowCol).copy(alpha = if (light) 0.48f else 0.14f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.50f, h * 0.16f),
                radius = w * 0.90f,
            ),
            radius = w * 0.90f,
            center = Offset(w * 0.50f, h * 0.16f),
        )

        // Minimalist architectural moon-gate arch on the horizon
        val gateC = Offset(w * 0.50f, h * 0.39f)
        val gateR = minOf(w, h) * 0.30f
        drawCircle(
            Brush.radialGradient(
                listOf(glowCol.copy(alpha = if (light) 0.18f else 0.20f), Color.Transparent),
                center = gateC,
                radius = gateR * 1.45f,
            ),
            radius = gateR * 1.45f,
            center = gateC,
        )
        drawCircle(
            (if (light) Color.White else glowCol).copy(alpha = if (light) 0.52f else 0.26f),
            radius = gateR,
            center = gateC,
            style = Stroke(1.6.dp.toPx()),
        )
        drawCircle(
            (if (light) Color(0xFF42785E) else glowCol).copy(alpha = if (light) 0.16f else 0.12f),
            radius = gateR * 0.88f,
            center = gateC,
            style = Stroke(0.8.dp.toPx()),
        )

        // Layered bamboo grove flanking the right edge with crisp nodes and tapered leaves
        val bambooSpecs = listOf(
            Triple(0.95f, 0.08f, 10f),
            Triple(0.89f, 0.18f, 8f),
            Triple(0.83f, 0.28f, 6.5f),
        )
        bambooSpecs.forEachIndexed { idx, (xf, topF, widthDp) ->
            val x = w * xf
            val topY = h * topF
            val sw = widthDp.dp.toPx()
            val alpha = 0.92f - idx * 0.22f
            drawLine(caneCol.copy(alpha = alpha), Offset(x, h * 0.88f), Offset(x, topY), sw, StrokeCap.Round)
            drawLine(glowCol.copy(alpha = 0.18f * alpha), Offset(x - sw * 0.22f, h * 0.88f), Offset(x - sw * 0.22f, topY), sw * 0.22f, StrokeCap.Round)
            val segCount = 6 + idx
            for (s in 1 until segCount) {
                val ny = topY + (h * 0.88f - topY) * (s.toFloat() / segCount)
                drawLine((if (light) Color(0xFFDFF4E8) else Color(0xFF56A87A)).copy(alpha = 0.45f * alpha), Offset(x - sw * 0.58f, ny), Offset(x + sw * 0.58f, ny), 1.8.dp.toPx(), StrokeCap.Round)
                if (s % 2 == 1) {
                    val leafPath = Path()
                    val dir = if ((s + idx) % 2 == 0) -1f else 1f
                    for (l in 0..1) {
                        val len = (28f + l * 10f).dp.toPx() * (1f - idx * 0.14f)
                        val drop = (12f + l * 12f).dp.toPx()
                        leafPath.reset()
                        leafPath.moveTo(x, ny)
                        leafPath.quadraticBezierTo(x + dir * len * 0.52f, ny - 5.dp.toPx() + l * 8.dp.toPx(), x + dir * len, ny + drop)
                        leafPath.quadraticBezierTo(x + dir * len * 0.44f, ny + 8.dp.toPx() + l * 6.dp.toPx(), x, ny)
                        leafPath.close()
                        drawPath(leafPath, leafCol.copy(alpha = 0.72f * alpha))
                    }
                }
            }
        }

        // Calm zen reflecting pool deck at the bottom
        val poolTop = h * 0.76f
        drawRect(
            Brush.verticalGradient(
                if (light) listOf(Color(0xFF8DB9A8), Color(0xFF6B9888))
                else listOf(Color(0xFF061B15), Color(0xFF03100C)),
                startY = poolTop,
                endY = h,
            ),
            topLeft = Offset(0f, poolTop),
            size = Size(w, h - poolTop),
        )
        drawLine(
            (if (light) Color.White else glowCol).copy(alpha = 0.24f),
            Offset(0f, poolTop),
            Offset(w, poolTop),
            1.dp.toPx(),
        )
        if (tint != null) drawRect(tint.copy(alpha = 0.06f))
    }

    Canvas(Modifier.fillMaxSize()) {
        val t = if (animated) clock.value else 0.1f
        val tb = bubbleClock.value
        val w = size.width
        val h = size.height
        val poolTop = h * 0.76f

        // Clean geometric glowing circuit stems (minimalist, symmetric, never cluttered)
        fun between(from: Offset, to: Offset, f: Float) = from + (to - from) * f
        for (i in 0 until 6) {
            val leftSide = i % 2 == 0
            val y0 = h * (0.16f + (i / 2) * 0.17f)
            val xStart = if (leftSide) 0f else w
            val dir = if (leftSide) 1f else -1f
            val a = Offset(xStart, y0)
            val b = Offset(xStart + dir * w * (0.11f + (i % 3) * 0.03f), y0)
            val c = Offset(b.x + dir * w * 0.06f, y0 + w * 0.06f * (if (i < 4) 1f else -1f))
            val d = Offset(c.x + dir * w * 0.09f, c.y)
            val wireCol = (if (light) Color(0xFF286C4A) else glowCol).copy(alpha = if (light) 0.24f else 0.30f)
            drawLine(wireCol, a, b, 1.2.dp.toPx(), StrokeCap.Round)
            drawLine(wireCol, b, c, 1.2.dp.toPx(), StrokeCap.Round)
            drawLine(wireCol, c, d, 1.2.dp.toPx(), StrokeCap.Round)
            drawCircle(wireCol, 3.dp.toPx(), d, style = Stroke(1.2.dp.toPx()))
            val p = ((t * 5f + i * 0.29f) % 1f) * 3f
            val at = if (p < 1f) between(a, b, p) else if (p < 2f) between(b, c, p - 1f) else between(c, d, p - 2f)
            drawCircle(Brush.radialGradient(listOf(glowCol.copy(alpha = 0.72f), Color.Transparent), center = at, radius = 9.dp.toPx()), 9.dp.toPx(), at)
            drawCircle(Color.White.copy(alpha = 0.85f), 1.8.dp.toPx(), at)
        }

        // Slow luminous energy ring rotating softly along the moon-gate
        val gateC = Offset(w * 0.50f, h * 0.39f)
        val gateR = minOf(w, h) * 0.30f
        drawArc(
            Brush.sweepGradient(listOf(Color.Transparent, glowCol.copy(alpha = if (light) 0.55f else 0.65f), Color.Transparent), center = gateC),
            startAngle = t * 360f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(gateC.x - gateR, gateC.y - gateR),
            size = Size(gateR * 2f, gateR * 2f),
            style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round),
        )

        // Concentric calm water ripples expanding across the reflecting pool
        for (k in 0 until 4) {
            val p = (t * 4f + k * 0.25f) % 1f
            val rw = w * (0.08f + 0.42f * p)
            val cy = h * 0.86f
            drawOval(
                (if (light) Color.White else glowCol).copy(alpha = 0.32f * (1f - p)),
                topLeft = Offset(w * 0.50f - rw, cy - rw * 0.14f),
                size = Size(rw * 2f, rw * 0.28f),
                style = Stroke(1.2.dp.toPx()),
            )
        }

        // Sculpted 3D-shaded river stones balanced in the pool
        val stoneX = w * 0.50f
        val stoneY = h * 0.84f
        val stones = listOf(
            Triple(36f, 13f, 0f),
            Triple(25f, 10f, -15f),
            Triple(16f, 7.5f, -26f),
            Triple(9.5f, 5.5f, -35f),
        )
        stones.forEach { (rwDp, rhDp, dyDp) ->
            val rx = rwDp.dp.toPx()
            val ry = rhDp.dp.toPx()
            val cy = stoneY + dyDp.dp.toPx()
            drawOval(
                Brush.radialGradient(
                    if (light) listOf(Color(0xFF9EAFA8), Color(0xFF4F625B), Color(0xFF2F3E38))
                    else listOf(Color(0xFF6B847A), Color(0xFF2B3C36), Color(0xFF131D1A)),
                    center = Offset(stoneX - rx * 0.25f, cy - ry * 0.35f),
                    radius = rx * 1.45f,
                ),
                topLeft = Offset(stoneX - rx, cy - ry),
                size = Size(rx * 2f, ry * 2f),
            )
        }

        // Two graceful koi silhouettes gliding beneath the surface
        for (k in 0..1) {
            val dir = if (k == 0) 1f else -1f
            val kp = (t * (1.2f + k * 0.4f) + k * 0.5f) % 1f
            val kx = if (dir > 0) w * (-0.15f + 1.3f * kp) else w * (1.15f - 1.3f * kp)
            val ky = poolTop + (h - poolTop) * (0.34f + k * 0.34f) + wave(t, 3f, k * 0.4f) * 8.dp.toPx()
            val bodyCol = if (k == 0) Color(0xFFF28B50).copy(alpha = 0.72f) else Color(0xFFF4EDE4).copy(alpha = 0.68f)
            val fl = 14.dp.toPx()
            drawOval(bodyCol, Offset(kx - fl, ky - fl * 0.36f), Size(fl * 2f, fl * 0.72f))
            val tail = Path().apply {
                moveTo(kx - dir * fl * 0.9f, ky)
                lineTo(kx - dir * fl * 1.55f, ky - fl * 0.42f + wave(t, 28f, k * 0.3f) * 3.dp.toPx())
                lineTo(kx - dir * fl * 1.55f, ky + fl * 0.42f + wave(t, 28f, k * 0.3f) * 3.dp.toPx())
                close()
            }
            drawPath(tail, bodyCol.copy(alpha = 0.55f))
            if (k == 1) drawCircle(Color(0xFFE05240).copy(alpha = 0.65f), fl * 0.24f, Offset(kx + dir * fl * 0.25f, ky))
        }

        // Calm floating bioluminescent motes
        motes.forEach { d ->
            val p = (t * d.cycles + d.phase) % 1f
            val mx = w * (d.x + wave(t, 2f, d.phase) * 0.03f)
            val my = h * (0.86f - p * 0.80f)
            val fade = sin(p * PI.toFloat()).coerceIn(0f, 1f)
            drawCircle(
                Brush.radialGradient(listOf(glowCol.copy(alpha = 0.55f * fade), Color.Transparent), Offset(mx, my), d.size.dp.toPx() * 2.5f),
                d.size.dp.toPx() * 2.5f,
                Offset(mx, my),
            )
            drawCircle(Color.White.copy(alpha = 0.72f * fade), d.size.dp.toPx() * 0.45f, Offset(mx, my))
        }

        if (showBubbles) drawBubbleField(AERO_BUBBLES, tb, animated)
        if (showTouchEffects) {
            BackdropTouch.version
            drawBackdropTouchEffect()
        }
    }
}

/**
 * Looks that are painted in blue keep their blues from being fixed: with a tint (the cover's colour, a custom or
 * Material You accent) every blue in the scene turns to that colour's hue, lightness and strength unchanged, so
 * the scenery and the app are one colour scheme. Without a tint it returns the blue as it was.
 */
internal fun blueTo(blue: Color, tint: Color?): Color {
    if (tint == null) return blue
    val from = FloatArray(3)
    val to = FloatArray(3)
    android.graphics.Color.colorToHSV(android.graphics.Color.argb((blue.alpha * 255).toInt(), (blue.red * 255).toInt(), (blue.green * 255).toInt(), (blue.blue * 255).toInt()), from)
    android.graphics.Color.colorToHSV(android.graphics.Color.rgb((tint.red * 255).toInt(), (tint.green * 255).toInt(), (tint.blue * 255).toInt()), to)
    val argb = android.graphics.Color.HSVToColor((blue.alpha * 255).toInt(), floatArrayOf(to[0], from[1].coerceAtLeast(to[1] * 0.8f), from[2]))
    return Color(argb)
}
