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
            for (n in 0..110) {
                val u = n / 110f
                val ray = 0.5f + 0.5f * sin(u * 61f + band * 9f + sin(u * 19f + turn * 4f) * 2f)
                val tall = h * (0.08f + 0.13f * ray)
                translate(u * w, edge(u) - tall) { scale(1f, tall, pivot = Offset.Zero) { drawRect(curtain, size = Size(2.dp.toPx(), 1f), alpha = 0.55f * ray * a) } }
            }
        }
        if (!light) stars.forEach { s ->
            val tw = 0.5f + 0.5f * wave(t, s.cycles.toFloat() * 3f, s.phase)
            drawCircle(Color.White.copy(alpha = 0.20f + 0.65f * tw), radius = s.size.dp.toPx() * 0.55f, center = Offset(s.x * w, s.y * h))
        }
        if (!light) {
            val moon = Offset(w * 0.80f, h * 0.11f)
            drawCircle(Brush.radialGradient(listOf(Color(0x77DDEBFF), Color.Transparent), center = moon, radius = w * 0.22f), radius = w * 0.22f, center = moon)
            drawCircle(Color(0xFFF4F8FF), radius = w * 0.045f, center = moon)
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
        // the lake: coloured reflections under the ribbons and a moonlit shimmer path
        val shore = h * 0.80f
        for (i in 0 until 14) {
            val rx = w * (i + 0.5f) / 14f + wave(t, 2f, i * 0.17f) * w * 0.012f
            val hue = listOf(Color(0xFF3DFFB0), Color(0xFF46C8FF), Color(0xFFB46CFF))[i % 3]
            drawLine(hue.copy(alpha = 0.18f), Offset(rx, shore + h * 0.012f), Offset(rx, shore + h * (0.07f + 0.017f * ((i * 5) % 4))), w * 0.016f, StrokeCap.Round)
        }
        for (i in 0 until 16) {
            val gy = shore + h * (0.012f + 0.0115f * i)
            val half = w * (0.012f + 0.005f * i) * (0.6f + 0.4f * wave(t, 3f, i * 0.19f))
            val gx = w * 0.80f + wave(t, 2f, i * 0.31f) * w * 0.02f
            drawLine(Color.White.copy(alpha = 0.55f - 0.028f * i), Offset(gx - half, gy), Offset(gx + half, gy), 1.5.dp.toPx(), StrokeCap.Round)
        }
        if (light) aeroVisitors(t, true)
        auroraRare(t)
        daylight(light, 0.45f)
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
        // A Metro start screen: bold tiles on a strict grid, each flipping now and then.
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
                    val level = u * (0.4f + 1.4f * abs(wave(t, 60f + bar * 13f, bar * 0.21f + idx * 0.11f)))
                    drawRect(glyph, Offset(cx - u + bar * u * 0.45f, cy + u - level), Size(u * 0.28f, level))
                } }
                1 -> {
                    drawCircle(glyph, u, Offset(cx, cy), style = Stroke(line))
                    drawCircle(glyph, u * 0.62f, Offset(cx, cy), style = Stroke(line * 0.5f))
                    drawCircle(glyph, u * 0.2f, Offset(cx, cy))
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
                    val tall = u * (0.25f + abs(sin(k * 1.7f + idx)) * 1.1f)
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
        // Diagonal subtle Metro light sweep.
        val sweepX = (-0.5f + ((t * 1f) % 1f) * 2.0f) * w
        drawRect(
            Brush.linearGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = if (light) 0.14f else 0.06f), Color.Transparent),
                start = Offset(sweepX, 0f),
                end = Offset(sweepX + w * 0.42f, h * 0.65f),
            ),
        )
        daylight(light, 0.4f)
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
    val cubes = remember {
        val random = Random(73)
        List(9) { LookDot(random.nextFloat(), random.nextFloat(), 9f + random.nextFloat() * 16f, 1 + random.nextInt(3), random.nextFloat()) }
    }
    val portalBubbles = remember {
        val random = Random(33)
        List(14) { LookDot(random.nextFloat(), random.nextFloat(), 3f + random.nextFloat() * 9f, 1 + random.nextInt(2), random.nextFloat()) }
    }
    val animated = LocalBackdropAnimated.current
    val (clock, bubbleClock) = rememberLookClocks("technozen")
    val lime = if (light) Color(0xFFB6F23A) else Color(0xFF58C23A)
    val green = Color(0xFF2FD050)

    Canvas(modifier.fillMaxSize().cachedLayer()) {
        val w = size.width
        val h = size.height
        drawRect(
            Brush.verticalGradient(
                if (light) listOf(Color(0xFFDFFAEF), Color(0xFF9DE6B8), Color(0xFF42B87A))
                else listOf(Color(0xFF03140E), Color(0xFF073422), Color(0xFF0E613E)),
            ),
        )
        drawCircle(
            Brush.radialGradient(listOf(Color.White.copy(alpha = if (light) 0.85f else 0.16f), Color.Transparent), center = Offset(w * 0.5f, -h * 0.04f), radius = w * 0.95f),
            radius = w * 0.95f, center = Offset(w * 0.5f, -h * 0.04f),
        )
        // The round window, ringed in glossy white.
        val pc = Offset(w * 0.86f, h * 0.22f)
        val pr = w * 0.30f
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFFE9FFB0).copy(alpha = if (light) 0.95f else 0.45f), lime.copy(alpha = 0.85f)), center = Offset(pc.x - pr * 0.2f, pc.y - pr * 0.2f), radius = pr * 1.2f),
            radius = pr, center = pc,
        )
        drawCircle(Color.White.copy(alpha = if (light) 0.95f else 0.70f), radius = pr, center = pc, style = Stroke(12.dp.toPx()))
        drawCircle(Color.White.copy(alpha = 0.45f), radius = pr - 18.dp.toPx(), center = pc, style = Stroke(1.5.dp.toPx()))
        // The glossy floor: a swelling white curve with its reflection.
        val floor = Path()
        floor.moveTo(0f, h * 0.88f)
        floor.quadraticBezierTo(w * 0.5f, h * 0.78f, w, h * 0.90f)
        floor.lineTo(w, h)
        floor.lineTo(0f, h)
        floor.close()
        drawPath(floor, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (light) 0.95f else 0.35f), Color(0xFFD9F5A8).copy(alpha = if (light) 0.85f else 0.16f)), startY = h * 0.80f, endY = h))
        val rim = Path()
        rim.moveTo(0f, h * 0.88f)
        rim.quadraticBezierTo(w * 0.5f, h * 0.78f, w, h * 0.90f)
        drawPath(rim, Color.White.copy(alpha = 0.85f), style = Stroke(2.dp.toPx()))
        // a second, lower swell of green glass in front of it
        val front = Path()
        front.moveTo(0f, h * 0.96f)
        front.quadraticBezierTo(w * 0.35f, h * 0.90f, w, h * 0.985f)
        front.lineTo(w, h)
        front.lineTo(0f, h)
        front.close()
        drawPath(front, green.copy(alpha = if (light) 0.45f else 0.35f))
        // The curved white wall of the room, bulging in from the left.
        val wc = Offset(-w * 0.10f, h * 0.46f)
        val wr = w * 0.62f
        drawArc(Color.White.copy(alpha = if (light) 0.85f else 0.45f), startAngle = -70f, sweepAngle = 140f, useCenter = false, topLeft = Offset(wc.x - wr, wc.y - wr), size = Size(2f * wr, 2f * wr), style = Stroke(14.dp.toPx()))
        drawArc(Color(0xFF9BE03A).copy(alpha = 0.55f), startAngle = -70f, sweepAngle = 140f, useCenter = false, topLeft = Offset(wc.x - wr + 18.dp.toPx(), wc.y - wr + 18.dp.toPx()), size = Size(2f * (wr - 18.dp.toPx()), 2f * (wr - 18.dp.toPx())), style = Stroke(2.dp.toPx()))
        // Bamboo along the right edge: jointed canes with slender drooping leaves.
        for (k in 0 until 3) {
            val x = w * (0.985f - k * 0.055f)
            val top = h * (0.36f + k * 0.13f)
            val wide = (11 - k * 2).dp.toPx()
            var y = h
            var joint = 0
            while (y > top) {
                val next = maxOf(y - h * 0.075f, top)
                drawLine(Color(0xFF3F8F3A), Offset(x, y), Offset(x, next), wide)
                drawLine(Color(0x88C9F08A), Offset(x - wide * 0.22f, y), Offset(x - wide * 0.22f, next), wide * 0.2f)
                drawLine(Color(0xFF1F5A28), Offset(x - wide * 0.65f, next), Offset(x + wide * 0.65f, next), 2.5.dp.toPx(), StrokeCap.Round)
                if (joint % 2 == k % 2) for (leaf in 0 until 3) {
                    rotate(200f - leaf * 28f - joint % 3 * 8f, Offset(x, next)) {
                        drawOval(if (leaf == 1) Color(0xFF6BBF45) else Color(0xFF3F9A3C), Offset(x, next - 3.dp.toPx()), Size((46 - leaf * 8).dp.toPx(), 6.dp.toPx()))
                    }
                }
                y = next
                joint++
            }
        }
        if (tint != null) drawRect(tint.copy(alpha = 0.14f))
    }

    Canvas(Modifier.fillMaxSize()) {
        val t = clock.value
        val tb = bubbleClock.value
        val w = size.width
        val h = size.height
        // Techno: circuit traces with pulses of light running along them.
        val glow = Color(0xFFC8FF5A)
        fun between(from: Offset, to: Offset, f: Float) = from + (to - from) * f
        for (i in 0 until 8) {
            val way = if (i % 2 == 0) 1f else -1f
            val y0 = h * (0.12f + i * 0.095f)
            val a = Offset(if (way > 0) 0f else w, y0)
            val b = Offset(a.x + way * w * (0.14f + 0.03f * (i % 3)), y0)
            val c = Offset(b.x + way * w * 0.08f, y0 + w * 0.08f * (if (i % 4 < 2) 1f else -1f))
            val d = Offset(c.x + way * w * 0.10f, c.y)
            val wire = (if (light) Color(0xFF14663A) else glow).copy(alpha = 0.40f)
            drawLine(wire, a, b, 1.5.dp.toPx()); drawLine(wire, b, c, 1.5.dp.toPx()); drawLine(wire, c, d, 1.5.dp.toPx())
            drawCircle(wire, 4.dp.toPx(), d, style = Stroke(1.5.dp.toPx()))
            val p = ((t * 8f + i * 0.37f) % 1f) * 3f
            val at = if (p < 1f) between(a, b, p) else if (p < 2f) between(b, c, p - 1f) else between(c, d, p - 2f)
            drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.85f), Color.Transparent), center = at, radius = 12.dp.toPx()), 12.dp.toPx(), at)
            drawCircle(Color.White, 2.5.dp.toPx(), at)
        }
        // Zen: a turning brush ring round the globe and ripples spreading over the floor.
        for (k in 0 until 3) {
            val r = w * (0.27f + 0.008f * k)
            drawArc(Color.White.copy(alpha = (if (light) 0.75f else 0.40f) - 0.1f * k), t * 360f + k * 12f, 300f - k * 40f, false, Offset(w * 0.28f - r, h * 0.31f - r), Size(r * 2f, r * 2f), style = Stroke((9 - k * 3).dp.toPx(), cap = StrokeCap.Round))
        }
        for (k in 0 until 5) {
            val p = (t * 6f + k * 0.2f) % 1f
            val rw = w * 0.5f * p
            drawOval(Color.White.copy(alpha = 0.6f * (1f - p)), Offset(w * 0.5f - rw, h * 0.92f - rw * 0.18f), Size(rw * 2f, rw * 0.36f), style = Stroke(1.5.dp.toPx()))
        }
        // Bubbles rising in the round window.
        val pc = Offset(w * 0.86f, h * 0.22f)
        val pr = w * 0.30f
        portalBubbles.forEach { d ->
            val rise = 1f - ((t * d.cycles + d.phase) % 1f)
            val bx = pc.x + (d.x - 0.5f) * pr * 1.3f
            val by = pc.y - pr * 0.9f + rise * pr * 1.8f
            if ((bx - pc.x) * (bx - pc.x) + (by - pc.y) * (by - pc.y) < (pr - 10.dp.toPx()) * (pr - 10.dp.toPx())) {
                drawCircle(Color.White.copy(alpha = 0.55f), radius = d.size.dp.toPx() * 0.5f, center = Offset(bx, by), style = Stroke(1.3.dp.toPx()))
                drawCircle(Color.White.copy(alpha = 0.40f), radius = d.size.dp.toPx() * 0.12f, center = Offset(bx - d.size.dp.toPx() * 0.15f, by - d.size.dp.toPx() * 0.15f))
            }
        }
        // The globe: glass, with its meridians turning and three circles of latitude.
        val gc = Offset(w * 0.28f, h * 0.31f)
        val gr = w * 0.20f
        val oa = 2.0 * PI * (t * 2f)
        val oc = Offset(gc.x + cos(oa).toFloat() * gr * 1.35f, gc.y + sin(oa).toFloat() * gr * 0.45f)
        fun orbiter() = rotate(t * 720f, oc) {
            drawRoundRect(Color.White.copy(alpha = 0.95f), topLeft = Offset(oc.x - 7.dp.toPx(), oc.y - 7.dp.toPx()), size = Size(14.dp.toPx(), 14.dp.toPx()), cornerRadius = CornerRadius(3.dp.toPx()))
        }
        if (sin(oa) < 0.0) orbiter()
        drawCircle(
            Brush.radialGradient(listOf(Color.White.copy(alpha = 0.70f), Color(0xFFB8F26A).copy(alpha = 0.45f), green.copy(alpha = 0.55f)), center = Offset(gc.x - gr * 0.3f, gc.y - gr * 0.3f), radius = gr * 1.5f),
            radius = gr, center = gc,
        )
        for (k in 0 until 6) {
            val a = PI.toFloat() * (k / 6f + t)
            val ew = gr * abs(cos(a))
            drawOval(Color.White.copy(alpha = 0.50f), topLeft = Offset(gc.x - ew, gc.y - gr), size = Size(2f * ew, 2f * gr), style = Stroke(1.2.dp.toPx()))
        }
        for (lat in listOf(-0.55f, 0f, 0.55f)) {
            val rr = gr * sqrt(1f - lat * lat)
            drawOval(Color.White.copy(alpha = 0.50f), topLeft = Offset(gc.x - rr, gc.y + lat * gr - rr * 0.16f), size = Size(2f * rr, rr * 0.32f), style = Stroke(1.2.dp.toPx()))
        }
        drawCircle(Color.White.copy(alpha = 0.85f), radius = gr, center = gc, style = Stroke(2.dp.toPx()))
        drawOval(Color.White.copy(alpha = 0.40f), topLeft = Offset(gc.x - gr * 0.62f, gc.y - gr * 0.80f), size = Size(gr * 0.8f, gr * 0.36f))
        // A little white cube orbiting the globe.
        if (sin(oa) >= 0.0) orbiter()
        val orb = Offset(w * 0.18f, h * 0.83f + wave(t, 2f, 0.2f) * 6.dp.toPx())
        val orbR = w * 0.068f
        drawCircle(
            Brush.radialGradient(listOf(Color.White.copy(alpha = 0.75f), Color(0xFF8EFAC2).copy(alpha = 0.45f), Color.Transparent), center = Offset(orb.x - orbR * 0.28f, orb.y - orbR * 0.28f), radius = orbR * 1.45f),
            radius = orbR * 1.45f,
            center = orb,
        )
        drawCircle(Color.White.copy(alpha = 0.65f), radius = orbR, center = orb, style = Stroke(1.5.dp.toPx()))
        // The lamps on their cords.
        lamp(w * 0.58f, h * 0.10f, w * 0.055f, wave(t, 2f, 0.0f) * 3f, light)
        lamp(w * 0.70f, h * 0.05f, w * 0.040f, wave(t, 2f, 0.4f) * 3.5f, light)
        lamp(w * 0.07f, h * 0.06f, w * 0.045f, wave(t, 1f, 0.7f) * 3f, light)
        // Cubes drifting down, turning slowly.
        cubes.forEach { d ->
            val fall = ((t * d.cycles + d.phase) % 1f)
            val cx = w * (d.x + wave(t, 2f, d.phase) * 0.02f)
            val cy = (fall * 0.86f - 0.05f) * h
            val fade = minOf(1f, fall * 8f, (1f - fall) * 8f)
            val s = d.size.dp.toPx()
            rotate(t * 360f * d.cycles + d.phase * 360f, Offset(cx, cy)) {
                drawRoundRect(Color.White.copy(alpha = 0.88f * fade), topLeft = Offset(cx - s / 2f, cy - s / 2f), size = Size(s, s), cornerRadius = CornerRadius(s * 0.2f))
                drawRoundRect(Color(0xFF7FA84A).copy(alpha = 0.35f * fade), topLeft = Offset(cx - s / 2f, cy - s / 2f), size = Size(s, s), cornerRadius = CornerRadius(s * 0.2f), style = Stroke(1.dp.toPx()))
            }
        }
        // Green butterflies fluttering by.
        for (i in 0 until 4) {
            val bx = (((t * (1 + i % 2) + i * 0.27f) % 1f) * 1.3f - 0.15f) * w
            val by = h * (0.45f + i * 0.09f) + wave(t, 3f + i, i * 0.2f) * 20.dp.toPx()
            butterfly(Offset(bx, by), (9f + i * 1.5f).dp.toPx(), wave(t, 140f + i * 10f, i * 0.1f), green.copy(alpha = 0.92f), Color.White)
        }
        zenVisitors(t)
        zenRare(t)
        daylight(light, 0.4f)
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
