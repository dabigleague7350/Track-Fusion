package com.biasnil.audioforge.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.imageResource
import com.biasnil.audioforge.R
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private class Fish(val y: Float, val size: Float, val cycles: Int, val phase: Float, val body: Color, val stripe: Color, val leftToRight: Boolean)
private class Strand(val x: Float, val height: Float, val phase: Float, val color: Color)
private class Riser(val x: Float, val size: Float, val cycles: Int, val phase: Float)
private class Turbine(val x: Float, val ground: Float, val height: Float, val speed: Float, val phase: Float)
private class Leaf(val x: Float, val size: Float, val cycles: Int, val phase: Float, val spin: Float, val green: Color)
private class Jelly(val x: Float, val y: Float, val size: Float, val phase: Float, val colour: Color)
private class Puff(val y: Float, val size: Float, val phase: Float, val alpha: Float)

private fun tintColour(c: Color, tint: Color?): Color = if (tint == null) c else lerp(c, tint, 0.42f)

/**
 * Frutiger Aqua: an underwater world, the way the Aqua wallpapers show it. Bright water with shafts
 * of sunlight and a faint rainbow, a dolphin and tropical fish swimming past, swaying seaweed on a
 * sandy floor, little bubbles rising, and the seven big glass bubbles of the Aero look. The water,
 * shafts and rainbow never change, so they are drawn once; the moving parts read a 60 second clock
 * (and the bubbles a 4 minute one) while drawing, so nothing recomposes.
 */
@Composable
fun AquaBackground(
    modifier: Modifier = Modifier,
    light: Boolean = false,
    veil: Color = Color.Black.copy(alpha = 0.12f),
    tint: Color? = null,
    /** Hide the seven large glass bubbles when this is a frozen layer under the shared field. */
    showBubbles: Boolean = true,
    /** Disable touch ripples for a decorative underlay. */
    showTouchEffects: Boolean = true,
    /** Keep the dark contrast wash on normal backgrounds, but not on a rich underlay. */
    dimBackground: Boolean = true,
    /** Avoid starting another touch observer for a decorative underlay. */
    listenToTouch: Boolean = true,
) {
    if (listenToTouch) BackdropTouchTimer()
    val fishes = remember {
        listOf(
            Fish(0.34f, 26f, 1, 0.10f, Color(0xFFFFD23F), Color(0xFF1B1B1B), true),
            Fish(0.44f, 20f, 1, 0.55f, Color(0xFFFF8A2B), Color.White, false),
            Fish(0.55f, 30f, 1, 0.80f, Color(0xFF2E6BFF), Color(0xFFFFD23F), true),
            Fish(0.64f, 18f, 2, 0.30f, Color(0xFFFFC857), Color(0xFF1B1B1B), false),
            Fish(0.72f, 24f, 1, 0.95f, Color(0xFFFF6B8B), Color.White, true),
        )
    }
    val risers = remember {
        val random = Random(31)
        List(14) { Riser(random.nextFloat(), 2f + random.nextFloat() * 5f, 1 + random.nextInt(3), random.nextFloat()) }
    }
    val strands = remember {
        val random = Random(8)
        List(9) {
            Strand(
                x = it / 8f * 0.94f + 0.03f,
                height = 0.08f + random.nextFloat() * 0.09f,
                phase = random.nextFloat(),
                color = if (it % 3 == 0) Color(0xFF2F8F55) else if (it % 3 == 1) Color(0xFF5E9E3A) else Color(0xFF7A8F2E),
            )
        }
    }
    val jellies = remember {
        listOf(
            Jelly(0.16f, 0.30f, 20f, 0.10f, Color(0xFFFF9BD2)),
            Jelly(0.62f, 0.46f, 28f, 0.55f, Color(0xFFB8A2FF)),
            Jelly(0.86f, 0.24f, 16f, 0.85f, Color(0xFF9FF0FF)),
        )
    }
    val bubbles = AERO_BUBBLES
    val shaft = remember { Path() }
    val shape = remember { Path() }
    val animated = LocalBackdropAnimated.current
    val (clock, bubbleClock) = rememberSceneClocks("aqua")

    // Blend the original, textured Aqua artwork with the newer live rays, marine life and tint.
    val oldBackdrop = ImageBitmap.imageResource(R.drawable.bg_aqua)
    Canvas(modifier.fillMaxSize().cachedLayer()) {
        val w = size.width
        val h = size.height
        drawImage(oldBackdrop, dstSize = androidx.compose.ui.unit.IntSize(w.toInt(), h.toInt()))
        drawRect(
            Brush.verticalGradient(
                0f to Color(0xFF52D6EE).copy(alpha = 0.15f),
                0.30f to Color(0xFF19A0D8).copy(alpha = 0.15f),
                0.70f to Color(0xFF0B64B0).copy(alpha = 0.14f),
                1f to Color(0xFF07407F).copy(alpha = 0.16f),
            ),
        )
        // One light source, where the artwork's rays already come from.
        val sun = Offset(w * 0.76f, -h * 0.06f)
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.7f), Color(0x40C4F6FF), Color.Transparent), center = sun, radius = w * 0.9f), radius = w * 0.9f, center = sun)
        // Open water fades over the artwork's painted blobs before the reef is drawn.
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF0A4A9A)), startY = h * 0.72f, endY = h * 0.81f), Offset(0f, h * 0.72f), Size(w, h * 0.28f))
        for (k in 0 until 26) {
            val r = (10 + k * 7 % 22).dp.toPx()
            drawOval(Color(0x66083A72), Offset(w * ((k * 0.618f) % 1f) - r * 1.5f, h * 0.82f - r * 0.7f), Size(r * 3f, r * 2f))
        }
        fun branch(from: Offset, angle: Float, len: Float, width: Float, c: Color, depth: Int) {
            val to = Offset(from.x + sin(angle) * len, from.y - cos(angle) * len)
            drawLine(lerp(c, Color.Black, depth * 0.1f), from, to, width, StrokeCap.Round)
            if (depth > 0) for (side in intArrayOf(-1, 1)) branch(to, angle * 0.7f + side * (0.42f + depth * 0.04f), len * 0.74f, width * 0.68f, c, depth - 1)
            else drawCircle(lerp(c, Color.White, 0.4f), width * 0.7f, to)
        }
        val sand = listOf(listOf(Color(0xFF5E9DAE), Color(0xFF356F8E)), listOf(Color(0xFFE6D3A0), Color(0xFFA88A58)))
        for (layer in 0 until 2) {
            val dune = Path()
            dune.moveTo(0f, h)
            for (i in 0..56) dune.lineTo(i / 56f * w, aquaDune(layer, i / 56f) * h)
            dune.lineTo(w, h)
            dune.close()
            drawPath(dune, Brush.verticalGradient(sand[layer], startY = (aquaDune(layer, 0.5f) - 0.04f) * h, endY = h))
            for (k in 0 until 70) {
                val u = (k * 0.618f) % 1f
                val at = Offset(u * w, (aquaDune(layer, u) + 0.006f + 0.07f * ((k * 0.377f) % 1f)) * h)
                drawArc(Color(0x2E3A2A10), 200f, 140f, false, at, Size((10 + k % 4 * 6).dp.toPx(), 5.dp.toPx()), style = Stroke(1.dp.toPx()))
                if (k % 5 == 0) drawOval(Color(0x88705C45), at, Size((3 + k % 3 * 2).dp.toPx(), 3.dp.toPx()))
            }
            if (layer == 0) {
                listOf(0.06f, 0.30f, 0.63f, 0.92f).forEachIndexed { i, x ->
                    val r = (22 + i * 9 % 17).dp.toPx()
                    val c = Offset(x * w, aquaDune(0, x) * h + r * 0.35f)
                    drawOval(Color(0xFF27475A), Offset(c.x - r, c.y - r * 0.65f), Size(r * 2f, r * 1.2f))
                    drawOval(Color(0xFF4A7080), Offset(c.x - r * 0.65f, c.y - r * 0.6f), Size(r * 1.1f, r * 0.5f))
                }
                listOf(0xFFE8617F, 0xFFE8893F, 0xFF9B6BD6, 0xFFD94F5C, 0xFFE0A13A).forEachIndexed { i, argb ->
                    val x = 0.1f + i * 0.2f
                    branch(Offset(x * w, aquaDune(0, x) * h + 5.dp.toPx()), 0f, (15 + i * 5 % 9).dp.toPx(), 6.dp.toPx(), Color(argb), 3)
                }
                listOf(0.19f, 0.78f).forEach { x ->
                    val r = 19.dp.toPx()
                    val c = Offset(x * w, aquaDune(0, x) * h + r * 0.4f)
                    drawOval(Color(0xFF8C7A45), Offset(c.x - r, c.y - r * 0.8f), Size(r * 2f, r * 1.4f))
                    for (k in 1..4) drawArc(Color(0xFFC9B56E), 190f, 160f, false, Offset(c.x - r * k / 4.5f, c.y - r * 0.16f * k), Size(r * k / 2.25f, r * k / 3f), style = Stroke(1.6.dp.toPx()))
                }
            }
        }
        if (tint != null) drawRect(tint.copy(alpha = 0.22f))
        if (!light && dimBackground) drawRect(Color(0xFF021226).copy(alpha = 0.42f))
    }

    // Layer 2: everything that moves.
    Spacer(
        Modifier.fillMaxSize().drawWithCache {
            val w = size.width
            val h = size.height
            val shaftBrush = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.20f), Color.Transparent),
                startY = 0f,
                endY = h * 0.92f,
            )
            onDrawBehind {
                val t = clock.value
                val tb = bubbleClock.value
                // Shafts of sunlight from the surface, swaying very slowly.
                val apex = Offset(w * 0.76f, -h * 0.12f)
                for (k in 0 until 7) {
                    val end = w * (-0.55f + k * 0.27f) + sin(2.0 * PI * (t + k * 0.17f)).toFloat() * w * 0.04f
                    for (soft in 1..3) {
                        val half = w * (0.018f + (k % 3) * 0.008f) * soft
                        shaft.reset()
                        shaft.moveTo(apex.x, apex.y)
                        shaft.lineTo(end - half, h * 0.9f)
                        shaft.lineTo(end + half, h * 0.9f)
                        shaft.close()
                        drawPath(shaft, shaftBrush, alpha = 0.4f)
                    }
                }
        // Seaweed and coral swaying on the floor.
        strands.forEach { strand ->
            var from = Offset(strand.x * w, h)
            for (i in 1..12) {
                val f = i / 12f
                val to = Offset(strand.x * w + sin(2.0 * PI * (t * 2 + strand.phase) - f * 3.0).toFloat() * w * 0.035f * f, h - strand.height * h * 1.5f * f)
                drawLine(strand.color, from, to, (6f - f * 4.5f).dp.toPx(), StrokeCap.Round)
                val side = if (i % 2 == 0) 1f else -1f
                shape.reset()
                shape.moveTo(to.x, to.y)
                shape.quadraticBezierTo(to.x + side * 16.dp.toPx(), to.y - 2.dp.toPx(), to.x + side * 12.dp.toPx() * (1.2f - f), to.y - 18.dp.toPx())
                shape.quadraticBezierTo(to.x + side * 3.dp.toPx(), to.y - 10.dp.toPx(), to.x, to.y)
                drawPath(shape, strand.color.copy(alpha = 0.85f))
                from = to
            }
        }
        // A far-off school of small silver fish.
        for (i in 0 until 28) {
            val u = (t * 2f + i * 0.004f + (i % 5) * 0.012f) % 1f
            val x = w * (1.3f - u * 1.6f)
            val y = h * (0.58f + (i % 7) * 0.012f) + sin(2.0 * PI * (t * 8f + i * 0.09f)).toFloat() * 5.dp.toPx()
            val z = (3 + i % 3).dp.toPx()
            val silver = Color(0x88BFE6F5)
            drawOval(silver, Offset(x, y), Size(z * 2.6f, z))
            drawLine(silver, Offset(x + z * 2.4f, y + z * 0.5f), Offset(x + z * 3.4f, y), z * 0.35f)
            drawLine(silver, Offset(x + z * 2.4f, y + z * 0.5f), Offset(x + z * 3.4f, y + z), z * 0.35f)
        }
        // The dolphin: crosses the whole screen slowly in a gentle wave.
        run {
            val u = (t + 0.2f) % 1f
            val len = w * 0.34f
            val x = -len + (w + 2f * len) * u
            val waves = 1.5
            val y = h * 0.24f + sin(2.0 * PI * u * waves).toFloat() * h * 0.05f
            val dy = (2.0 * PI * waves * cos(2.0 * PI * u * waves)).toFloat() * h * 0.05f
            val dx = w + 2f * len
            drawDolphin(Offset(x, y), len, Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat(), shape)
        }
        // Tropical fish, with fins that flick as they swim.
        fishes.forEach { fish ->
            val u = (fish.phase + t * fish.cycles) % 1f
            val size = fish.size.dp.toPx() * 1.35f
            val span = w + 4f * size
            val dir = if (fish.leftToRight) 1f else -1f
            val x = if (fish.leftToRight) u * span - 2f * size else w + 2f * size - u * span
            val y = fish.y * h + sin(2.0 * PI * (u * 3 + fish.phase)).toFloat() * h * 0.012f
            val flick = sin(2.0 * PI * (t * 24f * fish.cycles + fish.phase)).toFloat()
            drawFish(Offset(x, y), size, dir, fish.body, fish.stripe, flick, shape)
        }
        // Little bubbles rising from the floor.
        risers.forEach { b ->
            val rise = 1.05f - ((t * b.cycles + b.phase) % 1f) * 1.15f
            val c = Offset(w * (b.x + sin(2.0 * PI * (t * 3 + b.phase)).toFloat() * 0.015f), h * rise)
            val r = b.size.dp.toPx()
            drawCircle(Color.White.copy(alpha = 0.10f), radius = r, center = c)
            drawCircle(Color.White.copy(alpha = 0.50f), radius = r, center = c, style = Stroke(1.dp.toPx()))
            drawCircle(Color.White.copy(alpha = 0.75f), radius = r * 0.22f, center = Offset(c.x - r * 0.35f, c.y - r * 0.35f))
        }
        // Jellyfish pulsing slowly upwards and drifting back down, their tentacles trailing.
        jellies.forEach { j ->
            val pulse = 0.5f + 0.5f * sin(2.0 * PI * (t * 20f + j.phase)).toFloat()
            val c = Offset(w * (j.x + sin(2.0 * PI * (t * 2f + j.phase)).toFloat() * 0.03f), h * (j.y + sin(2.0 * PI * (t * 3f + j.phase)).toFloat() * 0.035f))
            val r = j.size.dp.toPx() * (0.92f + 0.12f * pulse)
            // Tentacles first, so the bell covers where they start.
            for (k in -2..2) {
                val sway = sin(2.0 * PI * (t * 10f + j.phase + k * 0.12f)).toFloat() * r * 0.35f
                shape.reset()
                shape.moveTo(c.x + k * r * 0.35f, c.y)
                shape.quadraticBezierTo(c.x + k * r * 0.35f + sway, c.y + r * 1.1f, c.x + k * r * 0.30f - sway * 0.6f, c.y + r * 2.1f)
                drawPath(shape, j.colour.copy(alpha = 0.55f), style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
            }
            shape.reset()
            shape.moveTo(c.x - r, c.y)
            shape.cubicTo(c.x - r, c.y - r * 1.5f, c.x + r, c.y - r * 1.5f, c.x + r, c.y)
            shape.quadraticBezierTo(c.x, c.y + r * 0.35f * (1f - pulse * 0.5f), c.x - r, c.y)
            shape.close()
            drawPath(shape, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.70f), j.colour.copy(alpha = 0.50f)), startY = c.y - r * 1.2f, endY = c.y + r * 0.3f))
            drawOval(Color.White.copy(alpha = 0.55f), topLeft = Offset(c.x - r * 0.45f, c.y - r * 0.95f), size = Size(r * 0.55f, r * 0.22f))
        }
        // A net of light rippling over the sand.
        for (row in 0 until 4) {
            val y = h * (0.90f + row * 0.025f)
            shape.reset()
            shape.moveTo(0f, y)
            for (i in 0 until 10) {
                val wob = sin(2.0 * PI * (t * 6f + i * 0.21f + row * 0.37f)).toFloat() * 7.dp.toPx()
                shape.quadraticBezierTo(w * (i + 0.5f) / 10f, y + if (i % 2 == 0) wob else -wob, w * (i + 1) / 10f, y)
            }
            drawPath(shape, Color.White.copy(alpha = 0.13f), style = Stroke(1.5.dp.toPx()))
        }
        aquaVisitors(t)
        aquaRare(t)
        if (!light) nightfall(t, null, false, Color(0xFF5CFFE0), 0.25f, 0.95f)
        daylight(light)
        drawRect(veil)
        if (showBubbles) drawBubbleField(bubbles, tb, animated)
        if (showTouchEffects) {
            BackdropTouch.version
            drawBackdropTouchEffect()
        }
            }
        },
    )
}

/** A tropical fish facing [dir] (1 = right, -1 = left), about 2 * [size] long, its tail swinging with [flick] (-1..1). */
private fun DrawScope.drawFish(c: Offset, size: Float, dir: Float, body: Color, stripe: Color, flick: Float, path: Path) {
    fun p(fx: Float, fy: Float) = Offset(c.x + dir * fx * size, c.y + fy * size)
    val light = lerp(body, Color.White, 0.45f)
    val dark = lerp(body, Color.Black, 0.40f)
    // Tail fin, see-through like a real one.
    path.reset()
    path.moveTo(p(-0.70f, 0f).x, p(-0.70f, 0f).y)
    path.cubicTo(p(-1.1f, -0.15f).x, p(-1.1f, -0.15f).y, p(-1.45f, -0.62f + flick * 0.16f).x, p(-1.45f, -0.62f + flick * 0.16f).y, p(-1.65f, -0.70f + flick * 0.20f).x, p(-1.65f, -0.70f + flick * 0.20f).y)
    path.cubicTo(p(-1.45f, -0.25f).x, p(-1.45f, -0.25f).y, p(-1.45f, 0.25f).x, p(-1.45f, 0.25f).y, p(-1.65f, 0.70f + flick * 0.20f).x, p(-1.65f, 0.70f + flick * 0.20f).y)
    path.cubicTo(p(-1.45f, 0.62f + flick * 0.16f).x, p(-1.45f, 0.62f + flick * 0.16f).y, p(-1.1f, 0.15f).x, p(-1.1f, 0.15f).y, p(-0.70f, 0f).x, p(-0.70f, 0f).y)
    path.close()
    drawPath(path, Brush.horizontalGradient(listOf(body.copy(alpha = 0.25f), body.copy(alpha = 0.80f)), startX = p(-1.65f, 0f).x, endX = p(-0.7f, 0f).x))
    // Dorsal and belly fins.
    path.reset()
    path.moveTo(p(0.35f, -0.58f).x, p(0.35f, -0.58f).y)
    path.cubicTo(p(0.25f, -1.05f).x, p(0.25f, -1.05f).y, p(-0.25f, -1.20f).x, p(-0.25f, -1.20f).y, p(-0.75f, -0.55f).x, p(-0.75f, -0.55f).y)
    path.close()
    drawPath(path, dark.copy(alpha = 0.85f))
    path.reset()
    path.moveTo(p(0.10f, 0.58f).x, p(0.10f, 0.58f).y)
    path.cubicTo(p(0.0f, 0.95f).x, p(0.0f, 0.95f).y, p(-0.35f, 1.0f).x, p(-0.35f, 1.0f).y, p(-0.55f, 0.52f).x, p(-0.55f, 0.52f).y)
    path.close()
    drawPath(path, dark.copy(alpha = 0.70f))
    // The body, pointed at the nose, shaded from a bright back to a darker belly.
    path.reset()
    path.moveTo(p(1.05f, 0.05f).x, p(1.05f, 0.05f).y)
    path.cubicTo(p(0.75f, -0.78f).x, p(0.75f, -0.78f).y, p(-0.35f, -0.85f).x, p(-0.35f, -0.85f).y, p(-0.78f, -0.14f).x, p(-0.78f, -0.14f).y)
    path.lineTo(p(-0.78f, 0.14f).x, p(-0.78f, 0.14f).y)
    path.cubicTo(p(-0.35f, 0.82f).x, p(-0.35f, 0.82f).y, p(0.75f, 0.72f).x, p(0.75f, 0.72f).y, p(1.05f, 0.05f).x, p(1.05f, 0.05f).y)
    path.close()
    drawPath(path, Brush.verticalGradient(listOf(light, body, dark), startY = c.y - size * 0.8f, endY = c.y + size * 0.8f))
    clipPath(path) {
        // Two curved bands across the body, like a butterflyfish.
        drawOval(stripe.copy(alpha = 0.80f), topLeft = Offset(c.x + dir * size * 0.12f - size * 0.10f, c.y - size * 0.9f), size = Size(size * 0.20f, size * 1.8f))
        drawOval(stripe.copy(alpha = 0.55f), topLeft = Offset(c.x - dir * size * 0.55f - size * 0.06f, c.y - size * 0.9f), size = Size(size * 0.12f, size * 1.8f))
        // The sheen along the back.
        drawOval(Color.White.copy(alpha = 0.35f), topLeft = Offset(c.x - size * 0.7f, c.y - size * 0.70f), size = Size(size * 1.5f, size * 0.32f))
    }
    // Gill line, eye with a glint.
    drawArc(Color.Black.copy(alpha = 0.25f), startAngle = if (dir > 0f) -60f else 120f, sweepAngle = 120f, useCenter = false, topLeft = Offset(c.x + dir * size * 0.35f - size * 0.3f, c.y - size * 0.4f), size = Size(size * 0.6f, size * 0.8f), style = Stroke(1.dp.toPx()))
    drawCircle(Color.White, radius = size * 0.13f, center = p(0.68f, -0.14f))
    drawCircle(Color(0xFF101820), radius = size * 0.085f, center = p(0.70f, -0.14f))
    drawCircle(Color.White.copy(alpha = 0.9f), radius = size * 0.025f, center = p(0.67f, -0.18f))
}

/** A dolphin facing right, [len] long, centred on [c] and tilted by [angle] degrees (positive = nose down). */
private fun DrawScope.drawDolphin(c: Offset, len: Float, angle: Float, scratch: Path) {
    fun q(fx: Float, fy: Float) = Offset(c.x + fx * len, c.y + fy * len)
    rotate(angle, pivot = c) {
        val dark = Color(0xFF1F5FB8)
        // Tail flukes, seen edge-on.
        scratch.reset()
        scratch.moveTo(q(-0.46f, -0.01f).x, q(-0.46f, -0.01f).y)
        scratch.quadraticBezierTo(q(-0.57f, -0.04f).x, q(-0.57f, -0.04f).y, q(-0.67f, -0.06f).x, q(-0.67f, -0.06f).y)
        scratch.quadraticBezierTo(q(-0.60f, 0.02f).x, q(-0.60f, 0.02f).y, q(-0.46f, 0.012f).x, q(-0.46f, 0.012f).y)
        scratch.close()
        drawPath(scratch, dark)
        // Dorsal fin, swept back.
        scratch.reset()
        scratch.moveTo(q(0.02f, -0.12f).x, q(0.02f, -0.12f).y)
        scratch.cubicTo(q(-0.03f, -0.21f).x, q(-0.03f, -0.21f).y, q(-0.09f, -0.24f).x, q(-0.09f, -0.24f).y, q(-0.16f, -0.25f).x, q(-0.16f, -0.25f).y)
        scratch.cubicTo(q(-0.14f, -0.19f).x, q(-0.14f, -0.19f).y, q(-0.15f, -0.14f).x, q(-0.15f, -0.14f).y, q(-0.18f, -0.10f).x, q(-0.18f, -0.10f).y)
        scratch.close()
        drawPath(scratch, dark)
        // The body: a long curved back, a high forehead, a slim beak and a pale belly.
        scratch.reset()
        scratch.moveTo(q(0.50f, 0.012f).x, q(0.50f, 0.012f).y)
        scratch.cubicTo(q(0.44f, -0.03f).x, q(0.44f, -0.03f).y, q(0.40f, -0.07f).x, q(0.40f, -0.07f).y, q(0.33f, -0.09f).x, q(0.33f, -0.09f).y)
        scratch.cubicTo(q(0.20f, -0.14f).x, q(0.20f, -0.14f).y, q(0.0f, -0.135f).x, q(0.0f, -0.135f).y, q(-0.20f, -0.09f).x, q(-0.20f, -0.09f).y)
        scratch.cubicTo(q(-0.36f, -0.055f).x, q(-0.36f, -0.055f).y, q(-0.44f, -0.02f).x, q(-0.44f, -0.02f).y, q(-0.49f, 0f).x, q(-0.49f, 0f).y)
        scratch.cubicTo(q(-0.44f, 0.03f).x, q(-0.44f, 0.03f).y, q(-0.26f, 0.11f).x, q(-0.26f, 0.11f).y, q(-0.04f, 0.125f).x, q(-0.04f, 0.125f).y)
        scratch.cubicTo(q(0.16f, 0.13f).x, q(0.16f, 0.13f).y, q(0.32f, 0.08f).x, q(0.32f, 0.08f).y, q(0.42f, 0.045f).x, q(0.42f, 0.045f).y)
        scratch.lineTo(q(0.50f, 0.03f).x, q(0.50f, 0.03f).y)
        scratch.close()
        drawPath(
            scratch,
            Brush.verticalGradient(
                0f to Color(0xFF184E9E),
                0.45f to Color(0xFF3F86D8),
                0.72f to Color(0xFFBFDDF7),
                1f to Color(0xFFF2F8FF),
                startY = c.y - len * 0.14f,
                endY = c.y + len * 0.13f,
            ),
        )
        // Flipper.
        scratch.reset()
        scratch.moveTo(q(0.17f, 0.085f).x, q(0.17f, 0.085f).y)
        scratch.quadraticBezierTo(q(0.10f, 0.20f).x, q(0.10f, 0.20f).y, q(0.01f, 0.21f).x, q(0.01f, 0.21f).y)
        scratch.quadraticBezierTo(q(0.07f, 0.13f).x, q(0.07f, 0.13f).y, q(0.09f, 0.10f).x, q(0.09f, 0.10f).y)
        scratch.close()
        drawPath(scratch, Color(0xFF2B6CC4).copy(alpha = 0.95f))
        // Mouth line, eye and the wet shine along the back.
        drawLine(Color(0xFF123A78).copy(alpha = 0.55f), q(0.32f, 0.045f), q(0.49f, 0.028f), strokeWidth = 1.dp.toPx())
        drawCircle(Color.White, radius = len * 0.011f, center = q(0.30f, -0.04f))
        drawCircle(Color(0xFF0B1B33), radius = len * 0.0065f, center = q(0.302f, -0.04f))
        drawOval(Color.White.copy(alpha = 0.38f), topLeft = q(-0.28f, -0.12f), size = Size(len * 0.5f, len * 0.035f))
    }
}

/** Where the top of an Aqua dune is (0..1 of the screen's height) at [u] (0..1 across); layer 0 is the far one. */
private fun aquaDune(layer: Int, u: Float): Float = when (layer) {
    0 -> 0.83f + 0.025f * sin(u * 4.4f + 0.9f) + 0.010f * sin(u * 11f)
    else -> 0.92f + 0.022f * sin(u * 3.0f + 3.5f) + 0.008f * sin(u * 9f + 1f)
}

private class Blade(val x: Float, val length: Float, val phase: Float, val colour: Color)

/** Where the top of an Eco hill is (0..1 of the screen's height) at [u] (0..1 across); layer 0 is the far one. */
private fun ecoHill(layer: Int, u: Float): Float = when (layer) {
    0 -> 0.70f + 0.030f * sin(u * 5.0f + 0.6f) + 0.014f * sin(u * 11f + 1f)
    1 -> 0.79f + 0.035f * sin(u * 4.0f + 2.2f) + 0.014f * sin(u * 9f)
    else -> 0.89f + 0.028f * sin(u * 3.2f + 4f) + 0.010f * sin(u * 8f + 2f)
}

/**
 * Frutiger Eco, redone: a morning in a green valley, all drawn here (no picture). A sky that warms from
 * blue to pale gold with a sun whose rays turn slowly, drifting clouds, three layers of hills in
 * deepening green with wind turbines on the far one, grass that sways in the wind, big fern leaves in the
 * corners, leaves, pollen and dandelion seeds drifting by, and the seven glass dew-drop bubbles. Every
 * finger that touches it grows a seedling (see [drawBackdropTouchEffect]). The sky and hills never change,
 * so they are drawn once; the moving parts read a 60 second clock while drawing, so nothing recomposes.
 */
@Composable
fun EcoBackground(
    modifier: Modifier = Modifier,
    light: Boolean = false,
    veil: Color = Color.Black.copy(alpha = 0.12f),
    tint: Color? = null,
    /** Hide the seven glass dew drops beneath the shared foreground bubble field. */
    showBubbles: Boolean = true,
    /** Disable tap ripples for the frozen decorative underlay. */
    showTouchEffects: Boolean = true,
    /** Keep the dark contrast wash on normal backgrounds, but not on a rich underlay. */
    dimBackground: Boolean = true,
    /** Avoid starting another touch observer for a decorative underlay. */
    listenToTouch: Boolean = true,
) {
    if (listenToTouch) BackdropTouchTimer()
    val turbines = remember {
        listOf(
            Turbine(0.17f, 0f, 0.21f, 8f, 0.0f),
            Turbine(0.52f, 0f, 0.26f, 10f, 0.3f),
            Turbine(0.84f, 0f, 0.20f, 7f, 0.6f),
        )
    }
    val leaves = remember {
        val random = Random(12)
        List(6) {
            Leaf(
                x = random.nextFloat(),
                size = 9f + random.nextFloat() * 9f,
                cycles = 1 + random.nextInt(2),
                phase = random.nextFloat(),
                spin = 1f + random.nextFloat() * 2f,
                green = if (it % 2 == 0) Color(0xFF6CD65A) else Color(0xFF3FB04A),
            )
        }
    }
    val clouds = remember {
        listOf(
            Puff(0.10f, 52f, 0.08f, 0.32f),
            Puff(0.18f, 44f, 0.40f, 0.26f),
            Puff(0.24f, 38f, 0.72f, 0.22f),
        )
    }
    val pollen = remember {
        val random = Random(77)
        List(14) { Riser(random.nextFloat(), 1.8f + random.nextFloat() * 2.6f, 1 + random.nextInt(2), random.nextFloat()) }
    }
    val seeds = remember {
        val random = Random(9)
        List(7) { Riser(random.nextFloat(), 6f + random.nextFloat() * 6f, 1, random.nextFloat()) }
    }
    val blades = remember {
        val random = Random(5)
        val greens = listOf(Color(0x664BB552), Color(0x706FD163), Color(0x553A9F4B), Color(0x668CE07A))
        List(52) { Blade(random.nextFloat(), 34f + random.nextFloat() * 52f, random.nextFloat(), greens[random.nextInt(greens.size)]) }
    }
    val frond = remember {
        Path().apply {
            moveTo(0f, 0f)
            quadraticBezierTo(0.8f, -0.45f, 0f, -1f)
            quadraticBezierTo(-0.8f, -0.45f, 0f, 0f)
            close()
        }
    }
    val unitLeaf = remember {
        Path().apply {
            moveTo(0f, -1f)
            quadraticBezierTo(0.75f, -0.2f, 0f, 1f)
            quadraticBezierTo(-0.75f, -0.2f, 0f, -1f)
            close()
        }
    }
    val shape = remember { Path() }
    val rayPath = remember { Path() }
    val animated = LocalBackdropAnimated.current
    val (clock, bubbleClock) = rememberSceneClocks("eco")

    // The original valley artwork supplies the painterly background; the live hills and theme
    // tint are layered on top to retain the newer look's animation and colour-follow behavior.
    val oldBackdrop = ImageBitmap.imageResource(R.drawable.bg_eco)
    Canvas(modifier.fillMaxSize().cachedLayer()) {
        val w = size.width
        val h = size.height
        drawImage(oldBackdrop, dstSize = androidx.compose.ui.unit.IntSize(w.toInt(), h.toInt()))
        drawRect(
            Brush.verticalGradient(
                0f to Color(0xFF1B93D6).copy(alpha = 0.14f),
                0.45f to Color(0xFF6FD0E6).copy(alpha = 0.14f),
                0.72f to Color(0xFFCFF2C9).copy(alpha = 0.12f),
                1f to Color(0xFFF3F7B8).copy(alpha = 0.14f),
            ),
        )
        val sun = Offset(w * 0.82f, h * 0.048f)
        val hillColours = listOf(
            listOf(Color(0xFF8ED36F), Color(0xFF5DB85A)),
            listOf(Color(0xFF58B94B), Color(0xFF2F9347)),
            listOf(Color(0xFF3AA043), Color(0xFF1C6B34)),
        )
        // Draw only the far hill on layer 1; mid & front hills are painted over the turbine bases on layer 2.
        val farHill = Path()
        val steps = 56
        farHill.moveTo(0f, h)
        for (i in 0..steps) {
            val u = i / steps.toFloat()
            farHill.lineTo(u * w, ecoHill(0, u) * h)
        }
        farHill.lineTo(w, h)
        farHill.close()
        drawPath(farHill, Brush.verticalGradient(hillColours[0], startY = (ecoHill(0, 0.5f) - 0.06f) * h, endY = h))
        val farCrest = Path()
        for (i in 0..steps) {
            val u = i / steps.toFloat()
            if (i == 0) farCrest.moveTo(0f, ecoHill(0, 0f) * h) else farCrest.lineTo(u * w, ecoHill(0, u) * h)
        }
        
        // Grounded distant horizon boulevard, lush park canopy & soft street lamps hiding building base edges.
        val roadY = 0.642f * h
        val roadH = 0.030f * h
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent,
                0.54f to Color.Transparent,
                0.62f to if (light) Color(0x98DDF2E8) else Color(0x90122236),
                0.66f to if (light) Color(0x886FB36A) else Color(0x820D1B2A),
                0.76f to Color.Transparent,
            ),
        )
        // Distant misty boulevard strip behind the rolling far hill
        drawRect(
            brush = Brush.verticalGradient(
                listOf(
                    if (light) Color(0x66A8C4C2) else Color(0x661C2C3F),
                    if (light) Color(0x807B9C98) else Color(0x80142233),
                ),
                startY = roadY,
                endY = roadY + roadH,
            ),
            topLeft = Offset(0f, roadY),
            size = Size(w, roadH),
        )
        // Delicate distant lane dashes & warm glowing evening lamps along the boulevard
        val lampCount = 12
        for (i in 0 until lampCount) {
            val lx = ((i + 0.5f) / lampCount) * w
            val dashX = (i.toFloat() / lampCount) * w + 8.dp.toPx()
            drawLine(
                Color.White.copy(alpha = if (light) 0.28f else 0.16f),
                Offset(dashX, roadY + roadH * 0.5f),
                Offset(dashX + 18.dp.toPx(), roadY + roadH * 0.5f),
                1.2.dp.toPx(),
            )
            // Soft park tree clusters hiding building corners
            val treeR = (9f + (i % 3) * 4f).dp.toPx()
            drawCircle(
                if (light) Color(0x994A9156) else Color(0x99163229),
                treeR,
                Offset(lx + 10.dp.toPx(), roadY - treeR * 0.15f),
            )
            // Warm glowing boulevard lamp posts
            drawLine(
                if (light) Color(0x886B7E80) else Color(0xAA4D6072),
                Offset(lx, roadY + roadH * 0.3f),
                Offset(lx, roadY - 12.dp.toPx()),
                1.4.dp.toPx(),
            )
            val bulbCol = if (light) Color(0xAAFFF5C8) else Color(0xFFFFD885)
            drawCircle(
                Brush.radialGradient(
                    listOf(bulbCol, bulbCol.copy(alpha = 0f)),
                    center = Offset(lx, roadY - 13.dp.toPx()),
                    radius = if (light) 5.dp.toPx() else 11.dp.toPx(),
                ),
                radius = if (light) 5.dp.toPx() else 11.dp.toPx(),
                center = Offset(lx, roadY - 13.dp.toPx()),
            )
            drawCircle(bulbCol, 1.8.dp.toPx(), Offset(lx, roadY - 13.dp.toPx()))
        }
        if (tint != null) drawRect(tint.copy(alpha = 0.14f))
        if (!light && dimBackground) drawRect(Color(0xFF020F1C).copy(alpha = 0.22f))
    }

    // Layer 2: everything that moves.
    Spacer(
        Modifier.fillMaxSize().drawWithCache {
            val w = size.width
            val h = size.height
            val fgHillColours = listOf(
                listOf(Color(0xFF58B94B), Color(0xFF2F9347)),
                listOf(Color(0xFF3AA043), Color(0xFF1C6B34)),
            )
            val fgHills = (1..2).map { layer ->
                val steps = 56
                val hill = Path().apply {
                    moveTo(0f, h)
                    for (i in 0..steps) {
                        val u = i / steps.toFloat()
                        lineTo(u * w, ecoHill(layer, u) * h)
                    }
                    lineTo(w, h)
                    close()
                }
                val crest = Path().apply {
                    for (i in 0..steps) {
                        val u = i / steps.toFloat()
                        if (i == 0) moveTo(0f, ecoHill(layer, 0f) * h) else lineTo(u * w, ecoHill(layer, u) * h)
                    }
                }
                val brush = Brush.verticalGradient(fgHillColours[layer - 1], startY = (ecoHill(layer, 0.5f) - 0.06f) * h, endY = h)
                Triple(hill, crest, brush)
            }
            val rayBrush = Brush.radialGradient(listOf(Color(0x38FFF8C8), Color.Transparent), center = Offset(w * 0.82f, h * 0.048f), radius = h * 0.75f)
            val haze = listOf(1, 2).map { Brush.verticalGradient(listOf(Color.Transparent, Color(0x66DDF3FF), Color.Transparent), startY = (ecoHill(it, 0.5f) - 0.08f) * h, endY = (ecoHill(it, 0.5f) + 0.02f) * h) }
            val fgCrestStroke = Stroke(2.dp.toPx())
            val petals = listOf(Color.White, Color(0xFFFFE45E), Color(0xFFFF8FB8))
            val flowers = List(46) { i ->
                val rng = kotlin.random.Random(2026 + i * 73)
                val u = rng.nextFloat()
                // Scatter across the entire rolling meadow (depth 0 = near crest, 1 = foreground)
                val depth = rng.nextFloat() * rng.nextFloat() // more delicate blossoms toward background
                val minY = ecoHill(2, u) + 0.02f
                val maxY = 0.985f
                val y = (minY + (maxY - minY) * (0.12f + 0.88f * (1f - depth))) * h
                Triple(
                    Offset(u * w, y),
                    (1.8f + (1f - depth) * 2.8f + rng.nextFloat() * 0.8f).dp.toPx(),
                    petals[i % 3],
                )
            }
            onDrawBehind {
                val t = clock.value
                val tb = bubbleClock.value
        val sun = Offset(w * 0.82f, h * 0.048f)
        // Soft radial sunlight bloom + subtle feathered beams (only in daytime; moon rules the night).
        if (light) {
            val haloOuter = h * 0.52f
            drawCircle(
                Brush.radialGradient(
                    0f to Color(0xBBFFF9D6),
                    0.18f to Color(0x55FFF3BA),
                    0.50f to Color(0x1EFFF3BA),
                    1f to Color.Transparent,
                    center = sun,
                    radius = haloOuter,
                ),
                radius = haloOuter,
                center = sun,
            )
            rotate(degrees = t * 24f, pivot = sun) {
                for (k in 0 until 6) {
                    val angle = (k * 60f) * (PI / 180f).toFloat()
                    val end = Offset(sun.x + cos(angle) * h * 0.58f, sun.y + sin(angle) * h * 0.58f)
                    drawLine(
                        brush = Brush.linearGradient(
                            0f to Color(0x28FFF7CC),
                            0.45f to Color(0x12FFF7CC),
                            1f to Color.Transparent,
                            start = sun,
                            end = end,
                        ),
                        start = sun,
                        end = end,
                        strokeWidth = 34.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
        // Layered, elongated cloud banks: broad soft bases with offset cumulus crowns and a
        // gently shaded underside. This avoids the old three-perfect-circles / cartoon-puff look.
        clouds.forEach { cloud ->
            val r = cloud.size.dp.toPx()
            val span = w + r * 8f
            val x = ((cloud.phase + t * 0.22f) % 1f) * span - r * 4f
            val y = cloud.y * h
            val softAlpha = cloud.alpha * 0.62f
            val cloudWhite = if (light) Color(0xFFFFFEFA) else Color(0xFFE6F2FF)
            val cloudShade = if (light) Color(0xFFB8D0D4) else Color(0xFF7892B4)
            drawOval(
                brush = Brush.verticalGradient(
                    0f to cloudWhite.copy(alpha = softAlpha * 0.64f),
                    0.58f to cloudWhite.copy(alpha = softAlpha * 0.82f),
                    1f to cloudShade.copy(alpha = softAlpha * 0.42f),
                ),
                topLeft = Offset(x - r * 2.45f, y - r * 0.16f),
                size = Size(r * 4.9f, r * 0.78f),
            )
            val crowns = listOf(
                Triple(-1.55f, 0.04f, 0.92f),
                Triple(-0.72f, -0.34f, 1.14f),
                Triple(0.08f, -0.45f, 1.34f),
                Triple(0.91f, -0.25f, 1.02f),
                Triple(1.63f, 0.02f, 0.72f),
            )
            crowns.forEachIndexed { puffIndex, (dx, dy, scale) ->
                val pr = r * scale
                val center = Offset(x + dx * r, y + dy * r)
                val opacity = softAlpha * (0.82f - puffIndex * 0.055f)
                drawOval(
                    brush = Brush.radialGradient(
                        0f to cloudWhite.copy(alpha = opacity),
                        0.62f to cloudWhite.copy(alpha = opacity * 0.74f),
                        1f to Color.Transparent,
                        center = center,
                        radius = pr * 1.42f,
                    ),
                    topLeft = Offset(center.x - pr * 1.14f, center.y - pr * 0.62f),
                    size = Size(pr * 2.28f, pr * 1.24f),
                )
            }
        }
        // Turbines stand on the far ridge: tapered towers, nacelles, curved aerofoil blades.
        turbines.forEach { m ->
            val x = m.x * w
            val base = (ecoHill(0, m.x) + 0.075f) * h
            val len = m.height * h
            val hub = Offset(x, base - len)
            val d = 1.dp.toPx() * (m.height / 0.2f)
            shape.reset()
            shape.moveTo(x - 3.5f * d, base); shape.lineTo(x - 1.5f * d, hub.y)
            shape.lineTo(x + 1.5f * d, hub.y); shape.lineTo(x + 3.5f * d, base); shape.close()
            drawPath(shape, Color(0xFFE9EEF2))
            drawLine(Color(0xFFAEBFCA), Offset(x - 2f * d, base), Offset(x - 0.8f * d, hub.y), 1.6f * d)
            drawLine(Color(0xFFD3DEE5), hub, Offset(x + 9f * d, hub.y), 7f * d, StrokeCap.Round)
            val blade = len * 0.52f
            for (k in 0 until 3) rotate((t * m.speed + m.phase) * 360f + k * 120f, hub) {
                shape.reset()
                shape.moveTo(x - 1.5f * d, hub.y)
                shape.cubicTo(x - 5f * d, hub.y - blade * 0.22f, x - 2f * d, hub.y - blade * 0.7f, x, hub.y - blade)
                shape.quadraticBezierTo(x + 1.5f * d, hub.y - blade * 0.4f, x + 1.5f * d, hub.y)
                shape.close()
                drawPath(shape, Color(0xFFF7FAFC))
            }
            drawCircle(Color(0xFFC9D5DD), 3.5f * d, hub)
        }
        // Each nearer ridge sits behind a little haze and carries clumps of sunlit trees.
        fgHills.forEachIndexed { n, (hill, _, brush) ->
            drawRect(haze[n])
            drawPath(hill, brush)
            for (q in 0 until 12) {
                val u = ((q / 3) * 0.27f + (q % 3) * 0.035f + n * 0.13f + 0.04f) % 1f
                val r = (5f + n * 3f + q % 3 * 2f).dp.toPx()
                val foot = Offset(u * w, ecoHill(n + 1, u) * h + r * 0.6f)
                val top = Offset(foot.x, foot.y - r * 1.6f)
                drawLine(Color(0xFF4A3622), foot, top, r * 0.22f)
                drawCircle(Color(0xFF1F5E2E), r, top)
                drawCircle(Color(0xFF3E8F3B), r * 0.75f, top + Offset(r * 0.18f, -r * 0.2f))
                drawCircle(Color(0x809BD65A), r * 0.4f, top + Offset(r * 0.35f, -r * 0.4f))
            }
        }
        flowers.forEach { (c, r, col) ->
            val petalCol = if (light) col else lerp(col, Color(0xFF1F2B44), 0.56f)
            val centerCol = if (light) Color(0xFFFFB300) else Color(0xFF7D6333)
            for (k in 0 until 5) drawCircle(petalCol, r, Offset(c.x + cos(k * 1.2566f) * r, c.y + sin(k * 1.2566f) * r))
            drawCircle(centerCol, r * 0.65f, c)
        }
        if (!light && dimBackground) drawRect(Color(0xFF020F1C).copy(alpha = 0.16f))
        // Leaves drifting down, turning as they fall.
        leaves.forEach { leaf ->
            val fall = -0.05f + ((t * leaf.cycles + leaf.phase) % 1f) * 1.1f
            val cx = w * (leaf.x + sin(2.0 * PI * (t * 2 + leaf.phase)).toFloat() * 0.05f)
            val cy = h * fall
            val s = leaf.size.dp.toPx()
            translate(cx, cy) {
                rotate(degrees = (t * 360f * leaf.spin.toInt() + leaf.phase * 360f), pivot = Offset.Zero) {
                    scale(s * 0.5f, s, pivot = Offset.Zero) {
                        drawPath(unitLeaf, Brush.verticalGradient(listOf(lerp(leaf.green, Color.White, 0.40f), leaf.green, lerp(leaf.green, Color.Black, 0.35f)), startY = -1f, endY = 1f), alpha = 0.95f)
                    }
                    drawLine(Color(0xFFE9FFD0).copy(alpha = 0.7f), Offset(0f, -s), Offset(0f, s), strokeWidth = 1.dp.toPx())
                }
            }
        }
        // Pollen glowing in the sunlight, and dandelion seeds drifting sideways with their tiny parasols.
        pollen.forEach { p ->
            val rise = 1f - ((t * p.cycles + p.phase) % 1f)
            val c = Offset(w * (p.x + sin(2.0 * PI * (t * 3 + p.phase)).toFloat() * 0.02f), h * rise)
            val r = p.size.dp.toPx()
            drawCircle(Color(0xFFFFF6B0).copy(alpha = 0.16f), radius = r * 3f, center = c)
            drawCircle(Color.White.copy(alpha = 0.7f), radius = r * 0.7f, center = c)
        }
        seeds.forEach { sd ->
            val u = (t * 2f * sd.cycles + sd.phase) % 1f
            val c = Offset(w * (u * 1.2f - 0.1f), h * (0.45f + sd.x * 0.3f) + sin(2.0 * PI * (u * 3 + sd.phase)).toFloat() * 14.dp.toPx())
            val r = sd.size.dp.toPx()
            val a = sin(PI * u).toFloat()
            drawLine(Color.White.copy(alpha = 0.8f * a), c, Offset(c.x - r * 0.4f, c.y + r), strokeWidth = 1.dp.toPx())
            for (k in -2..2) {
                drawLine(Color.White.copy(alpha = 0.75f * a), c, Offset(c.x + k * r * 0.35f, c.y - r * 0.55f), strokeWidth = 0.8.dp.toPx(), cap = StrokeCap.Round)
            }
        }
        // Grass in the foreground, leaning one way and the other in the wind.
        blades.forEach { b ->
            val baseX = b.x * w
            val baseY = ecoHill(2, b.x) * h + 6.dp.toPx()
            val len = b.length.dp.toPx()
            val lean = (0.35f * sin(2.0 * PI * (t * 20f + b.phase)).toFloat() + 0.18f) * len * 0.5f
            val d = 1.8.dp.toPx()
            shape.reset()
            shape.moveTo(baseX - d, baseY)
            shape.quadraticBezierTo(baseX - d * 0.5f, baseY - len * 0.65f, baseX + lean, baseY - len)
            shape.quadraticBezierTo(baseX + d, baseY - len * 0.55f, baseX + d, baseY)
            shape.close()
            drawPath(shape, b.colour)
        }
        // Big fern leaves from the two bottom corners, swaying a little.
        for (corner in 0 until 2) {
            val cx = if (corner == 0) -6.dp.toPx() else w + 6.dp.toPx()
            val dir = if (corner == 0) 1f else -1f
            for (k in 0 until 5) {
                val sway = 4f * sin(2.0 * PI * (t * 10f + k * 0.13f + corner * 0.4f)).toFloat()
                val deg = dir * (18f + k * 17f) + sway
                val colour = lerp(Color(0xFF2E8B3E), Color(0xFF6CCB52), k / 5f)
                translate(cx, h + 4.dp.toPx()) {
                    rotate(degrees = deg, pivot = Offset.Zero) {
                        val len = (120f + k * 14f).dp.toPx()
                        drawLine(colour, Offset.Zero, Offset(0f, -len), 2.dp.toPx())
                        for (q in 1..10) {
                            val f = q / 11f
                            val leaf = 20.dp.toPx() * (1f - f * 0.65f)
                            for (side in intArrayOf(-1, 1)) translate(0f, -len * f) {
                                rotate(side * 55f, Offset.Zero) {
                                    translate(0f, -leaf) { scale(leaf * 0.32f, leaf, Offset.Zero) { drawPath(unitLeaf, colour) } }
                                }
                            }
                        }
                    }
                }
            }
        }
        ecoVisitors(t)
        ecoRare(t)
        if (!light) {
            nightfall(t, Offset(size.width * 0.82f, size.height * 0.048f), true, Color(0xFFFFE27A), 0.74f, 0.97f)
            // Warm scattered lit building windows along the dark city skyline silhouette.
            val winColumns = listOf(0.06f, 0.14f, 0.22f, 0.30f, 0.38f, 0.48f, 0.58f, 0.68f, 0.77f, 0.87f, 0.94f)
            winColumns.forEachIndexed { bi, bx ->
                val towerTop = 0.48f + ((bi * 37) % 11) * 0.012f
                val rows = 4 + (bi * 13) % 5
                for (r in 0 until rows) {
                    for (c in 0 until 2) {
                        val litSeed = (bi * 17 + r * 31 + c * 11) % 7
                        if (litSeed <= 3) {
                            val wx = (bx + (c - 0.5f) * 0.018f) * size.width
                            val wy = (towerTop + r * 0.018f) * size.height
                            val shimmer = 0.72f + 0.28f * sin(2.0 * PI * (t * (0.4f + litSeed * 0.1f) + bi * 0.17f)).toFloat()
                            val winCol = if ((bi + r) % 4 == 0) Color(0xFFCDE9FF) else Color(0xFFFFDC88)
                            drawCircle(winCol.copy(alpha = 0.16f * shimmer), 5.dp.toPx(), Offset(wx, wy))
                            drawRect(
                                color = winCol.copy(alpha = 0.78f * shimmer),
                                topLeft = Offset(wx - 1.6.dp.toPx(), wy - 2.1.dp.toPx()),
                                size = androidx.compose.ui.geometry.Size(3.2.dp.toPx(), 4.2.dp.toPx()),
                            )
                        }
                    }
                }
            }
            // Red aircraft-warning lamps blink on the turbines.
            turbines.forEach { m ->
                val hub = Offset(m.x * size.width, (ecoHill(0, m.x) + 0.075f - m.height) * size.height)
                val blink = if ((t * 40f + m.phase) % 1f < 0.5f) 1f else 0.15f
                drawCircle(Color(0xFFFF3B30).copy(alpha = 0.3f * blink), 8.dp.toPx(), hub)
                drawCircle(Color(0xFFFF6A5F).copy(alpha = blink), 2.5.dp.toPx(), hub)
            }
        }
        daylight(light)
        drawRect(veil)
        if (showBubbles) drawBubbleField(AERO_BUBBLES, tb, animated)
        if (showTouchEffects) {
            BackdropTouch.version
            drawBackdropTouchEffect()
        }
            }
        },
    )
}
