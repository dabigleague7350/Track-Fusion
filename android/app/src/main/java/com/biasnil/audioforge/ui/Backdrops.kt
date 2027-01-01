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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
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

    val phaseSpec = dayPhaseSpec()
    val originalAqua = ImageBitmap.imageResource(R.drawable.bg_aqua)
    Canvas(modifier.fillMaxSize().cachedLayer()) {
        drawImage(originalAqua, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
        if (tint != null) drawRect(tint.copy(alpha = 0.10f))
        if (!light && dimBackground) drawRect(Color(0xFF021226).copy(alpha = 0.12f))
    }

    // Layer 2: everything that moves.
    Spacer(
        Modifier.fillMaxSize().drawWithCache {
            val w = size.width
            val h = size.height
            val shaftBrush = Brush.verticalGradient(
                listOf(phaseSpec.rayColor.copy(alpha = 0.16f), Color.Transparent),
                startY = 0f,
                endY = h * 0.92f,
            )
            onDrawBehind {
                val t = clock.value
                val tb = bubbleClock.value
                // Shafts of sunlight from the surface, swaying very slowly.
                val apex = Offset(w * phaseSpec.sunX, h * phaseSpec.sunY)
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
            Turbine(0.18f, 0.665f, 0.20f, 1.0f, 0.0f),
            Turbine(0.52f, 0.690f, 0.26f, 1.3f, 0.3f),
            Turbine(0.82f, 0.700f, 0.17f, 0.8f, 0.6f),
        )
    }
    val leaves = remember {
        val random = Random(12)
        List(9) {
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
    val puffs = remember {
        val random = Random(23)
        List(3) { Puff(0.10f + random.nextFloat() * 0.30f, 70f + random.nextFloat() * 60f, random.nextFloat(), 0.20f + random.nextFloat() * 0.12f) }
    }
    val pollen = remember {
        val random = Random(77)
        List(18) { Riser(random.nextFloat(), 2f + random.nextFloat() * 3f, 1 + random.nextInt(2), random.nextFloat()) }
    }
    val daisies = remember {
        val random = Random(5)
        List(46) { Offset(random.nextFloat(), random.nextFloat()) }
    }
    val bubbles = AERO_BUBBLES
    val unitLeaf = remember {
        Path().apply {
            moveTo(0f, -1f)
            quadraticBezierTo(0.75f, -0.2f, 0f, 1f)
            quadraticBezierTo(-0.75f, -0.2f, 0f, -1f)
            close()
        }
    }
    val rayPath = remember { Path() }
    val hillPath = remember { Path() }
    val shape = remember { Path() }
    val animated = LocalBackdropAnimated.current
    val (clock, bubbleClock) = rememberSceneClocks("eco")

    // Layer 1, never redrawn: sky, sun, skyline, hills and daisies.
    Canvas(modifier.fillMaxSize().cachedLayer()) {
        val w = size.width
        val h = size.height
        val sky = if (light) {
            listOf(Color(0xFF3A9BEF), Color(0xFF7CC6F7), Color(0xFFC5ECFA))
        } else {
            listOf(Color(0xFF0A2F66), Color(0xFF135A9E), Color(0xFF2E88B8))
        }
        drawRect(Brush.verticalGradient(0f to tintColour(sky[0], tint), 0.45f to tintColour(sky[1], tint), 0.70f to tintColour(sky[2], tint), 1f to tintColour(sky[2], tint)))
        // The sun in the top right with rays and a lens flare.
        val sun = Offset(w * 0.82f, h * 0.06f)
        drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Transparent), center = sun, radius = w * 1.0f))
        val reach = h * 1.0f
        listOf(95f to 0.09f, 112f to 0.06f, 130f to 0.08f, 148f to 0.05f, 165f to 0.07f).forEach { (deg, alpha) ->
            val a0 = Math.toRadians((deg - 4.0))
            val a1 = Math.toRadians((deg + 4.0))
            rayPath.reset()
            rayPath.moveTo(sun.x, sun.y)
            rayPath.lineTo(sun.x + cos(a0).toFloat() * reach, sun.y + sin(a0).toFloat() * reach)
            rayPath.lineTo(sun.x + cos(a1).toFloat() * reach, sun.y + sin(a1).toFloat() * reach)
            rayPath.close()
            drawPath(rayPath, Brush.radialGradient(listOf(Color.White.copy(alpha = alpha), Color.Transparent), center = sun, radius = reach))
        }
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.95f), Color.Transparent), center = sun, radius = w * 0.18f), radius = w * 0.18f, center = sun)
        val toCentre = Offset(w * 0.5f - sun.x, h * 0.40f - sun.y)
        listOf(0.30f to 0.06f, 0.55f to 0.04f, 0.80f to 0.08f).forEach { (at, radius) ->
            val c = Offset(sun.x + toCentre.x * at, sun.y + toCentre.y * at)
            drawCircle(Color(0xFFD8F8FF).copy(alpha = 0.12f), radius = w * radius, center = c)
            drawCircle(Color.White.copy(alpha = 0.20f), radius = w * radius, center = c, style = Stroke(1.5.dp.toPx()))
        }
        // A glass city on the horizon.
        val buildings = Random(17)
        val horizon = h * 0.67f
        var bx = -w * 0.02f
        while (bx < w) {
            val bw = w * (0.03f + buildings.nextFloat() * 0.045f)
            val bh = h * (0.05f + buildings.nextFloat() * 0.14f)
            drawRect(
                Brush.verticalGradient(
                    listOf(Color(0xFFEAF8FF).copy(alpha = 0.55f), Color(0xFF9FD8F5).copy(alpha = 0.25f)),
                    startY = horizon - bh,
                    endY = horizon,
                ),
                topLeft = Offset(bx, horizon - bh),
                size = Size(bw, bh),
            )
            drawRect(Color.White.copy(alpha = 0.40f), topLeft = Offset(bx, horizon - bh), size = Size(bw * 0.16f, bh))
            bx += bw + w * 0.004f
        }
        // Three rolling hills of grass, far to near.
        listOf(
            Triple(0.66f, Color(0xFF8FDB5E), Color(0xFF58C23E)),
            Triple(0.72f, Color(0xFF5FC83F), Color(0xFF34A133)),
            Triple(0.82f, Color(0xFF3DB43A), Color(0xFF1F7F2C)),
        ).forEachIndexed { index, (top, near, far) ->
            hillPath.reset()
            hillPath.moveTo(0f, h)
            val steps = 28
            for (i in 0..steps) {
                val u = i.toFloat() / steps
                hillPath.lineTo(w * u, h * top + sin(2.0 * PI * (u * 0.9 + index * 0.31)).toFloat() * h * 0.018f)
            }
            hillPath.lineTo(w, h)
            hillPath.close()
            drawPath(hillPath, Brush.verticalGradient(listOf(tintColour(near, tint), tintColour(far, tint)), startY = h * top, endY = h))
        }
        // Daisies in the near grass.
        daisies.forEach { d ->
            val c = Offset(d.x * w, h * (0.84f + d.y * 0.15f))
            drawCircle(Color.White.copy(alpha = 0.85f), radius = 2.5.dp.toPx(), center = c)
            drawCircle(Color(0xFFFFD54F), radius = 1.dp.toPx(), center = c)
        }
    }

    // Layer 2: everything that moves.
    Canvas(Modifier.fillMaxSize()) {
        val t = if (animated) clock.value else 0.3f
        val tb = if (animated) bubbleClock.value else 0.2f
        val w = size.width
        val h = size.height
        // Clouds drifting across.
        puffs.forEach { cloud ->
            val r = cloud.size.dp.toPx()
            val x = ((cloud.phase + t) % 1f) * (w + 2f * r) - r
            val y = cloud.y * h
            listOf(Offset(x - r * 0.7f, y + r * 0.1f) to 0.75f, Offset(x, y) to 1f, Offset(x + r * 0.8f, y + r * 0.15f) to 0.7f).forEach { (c, scale) ->
                drawCircle(
                    Brush.radialGradient(listOf(Color.White.copy(alpha = cloud.alpha), Color.Transparent), center = c, radius = r * scale),
                    radius = r * scale,
                    center = c,
                )
            }
        }
        // Wind turbines turning.
        turbines.forEach { turbine ->
            val baseX = turbine.x * w
            val baseY = turbine.ground * h
            val height = turbine.height * h
            val hub = Offset(baseX, baseY - height)
            shape.reset()
            shape.moveTo(baseX - 3.dp.toPx(), baseY)
            shape.lineTo(baseX + 3.dp.toPx(), baseY)
            shape.lineTo(baseX + 1.5.dp.toPx(), hub.y)
            shape.lineTo(baseX - 1.5.dp.toPx(), hub.y)
            shape.close()
            drawPath(shape, Color.White.copy(alpha = 0.95f))
            val blade = height * 0.55f
            for (k in 0 until 3) {
                val angle = 2.0 * PI * (t * 6f * turbine.speed + turbine.phase + k / 3.0)
                drawLine(
                    Color.White.copy(alpha = 0.95f),
                    hub,
                    Offset(hub.x + cos(angle).toFloat() * blade, hub.y + sin(angle).toFloat() * blade),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            drawCircle(Color(0xFFE6F2F7), radius = 4.dp.toPx(), center = hub)
        }
        // Leaves drifting down, turning as they fall.
        leaves.forEach { leaf ->
            val fall = -0.05f + ((t * leaf.cycles + leaf.phase) % 1f) * 1.1f
            val cx = w * (leaf.x + sin(2.0 * PI * (t * 2 + leaf.phase)).toFloat() * 0.05f)
            val cy = h * fall
            val s = leaf.size.dp.toPx()
            translate(cx, cy) {
                rotate(degrees = (t * 360f * leaf.spin + leaf.phase * 360f), pivot = Offset.Zero) {
                    scale(s * 0.5f, s, pivot = Offset.Zero) {
                        drawPath(unitLeaf, leaf.green.copy(alpha = 0.92f))
                    }
                    drawLine(Color(0xFFE9FFD0).copy(alpha = 0.7f), Offset(0f, -s), Offset(0f, s), strokeWidth = 1.dp.toPx())
                }
            }
        }
        // Pollen glowing in the sunlight.
        pollen.forEach { p ->
            val rise = 1f - ((t * p.cycles + p.phase) % 1f)
            val c = Offset(w * (p.x + sin(2.0 * PI * (t * 3 + p.phase)).toFloat() * 0.02f), h * rise)
            val r = p.size.dp.toPx()
            drawCircle(Color(0xFFFFF6B0).copy(alpha = 0.16f), radius = r * 3f, center = c)
            drawCircle(Color.White.copy(alpha = 0.7f), radius = r * 0.7f, center = c)
        }
        ecoVisitors(t)
        ecoRare(t)
        daylight(light)
        drawRect(veil)
        if (showBubbles) drawBubbleField(bubbles, tb, animated)
        if (showTouchEffects) {
            BackdropTouch.version
            drawBackdropTouchEffect()
        }
    }
}
