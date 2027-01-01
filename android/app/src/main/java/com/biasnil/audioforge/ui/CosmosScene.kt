package com.biasnil.audioforge.ui

import androidx.compose.ui.graphics.drawscope.clipPath
import kotlin.math.cos
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Cosmos, the special theme: a slow walk through a nebula. Three soft clouds of colour drift past stars that
 * radiate from a distant core at different speeds, a ringed planet turns its tilt on the right, and now and
 * then a comet crosses the sky. By day (Light mode) the same scene becomes a
 * lilac-and-peach dawn with pale sparkles instead of stars.
 *
 * Everything is drawn from one 60 second clock with whole-number cycles, so it loops without a jump, and
 * nothing recomposes while it plays. It reuses the app's own colour: with "Tint the sky" or a custom accent
 * the clouds and the planet take that colour.
 */
@Composable
fun CosmosBackground(
    modifier: Modifier = Modifier,
    light: Boolean = false,
    veil: Color = Color.Black.copy(alpha = 0.12f),
    tint: Color? = null,
) {
    BackdropTouchTimer()
    val (clock, _) = rememberSceneClocks("cosmos")
    val stars = remember {
        val random = Random(61)
        List(126) { Mote(random.nextFloat(), random.nextFloat(), 0.5f + random.nextFloat() * 1.6f, 1 + random.nextInt(3), random.nextFloat()) }
    }
    val base = tint ?: Color(0xFFB07CFF)
    val cloudA = base
    val cloudB = lerp(base, Color(0xFF3FD0FF), 0.65f)
    val cloudC = lerp(base, Color(0xFFFF6FB5), 0.65f)

    val ribbon = remember { androidx.compose.ui.graphics.Path() }
    // Gradients are built once per size; only positions change from frame to frame.
    Spacer(modifier.fillMaxSize().drawWithCache {
        val w = size.width
        val h = size.height
        val sky = Brush.verticalGradient(
            if (light) listOf(Color(0xFFD9C7FF), Color(0xFFC6DCFF), Color(0xFFF4D0F0))
            else listOf(Color(0xFF04030D), Color(0xFF0C092A), Color(0xFF1F124C)),
        )
        val clouds = listOf(cloudA, cloudB, cloudC)
        val cloudR = w * 0.62f
        val cloudBrushes = clouds.map { Brush.radialGradient(listOf(it.copy(alpha = if (light) 0.32f else 0.34f), Color.Transparent), center = Offset.Zero, radius = cloudR) }
        val pr = minOf(w, h) * 0.115f
        val planetHalo = Brush.radialGradient(
            listOf(cloudB.copy(alpha = if (light) 0.45f else 0.48f), Color.Transparent),
            center = Offset.Zero,
            radius = pr * 2.2f,
        )
        val planetLight = lerp(cloudB, Color.White, if (light) 0.42f else 0.28f)
        val planetDark = if (light) lerp(cloudA, Color(0xFF3E268A), 0.62f) else lerp(cloudA, Color(0xFF08041C), 0.72f)
        val planetBrush = Brush.radialGradient(listOf(planetLight, planetDark), center = Offset(-pr * 0.4f, -pr * 0.4f), radius = pr * 1.85f)
        val glowCentre = Offset(w * 0.5f, h * 1.02f)
        val glow = Brush.radialGradient(listOf(cloudA.copy(alpha = if (light) 0.40f else 0.30f), Color.Transparent), center = glowCentre, radius = w * 0.9f)
        val dust = List(420) { i ->
            val u = (i * 0.618f) % 1f
            val spread = ((i * 0.377f) % 1f - 0.5f) * ((i * 0.831f) % 1f)
            Offset(u * w + spread * w * 0.25f, h * (0.70f - u * 0.55f) + spread * h * 0.22f)
        }
        val disc = androidx.compose.ui.graphics.Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset.Zero, pr)) }
        val shade = Brush.radialGradient(0.55f to Color.Transparent, 1f to Color(0xB0030110), center = Offset(-pr * 0.4f, -pr * 0.4f), radius = pr * 1.55f)
        onDrawBehind {
        val t = clock.value // holds its frame while paused
        drawRect(sky)
        for (k in 0 until 3) {
            val cx = w * (0.22f + 0.28f * k + 0.10f * wv(t, 1f, k * 0.31f))
            val cy = h * (0.20f + 0.26f * k + 0.06f * wv(t, 2f, k * 0.17f))
            val r = w * (0.62f + 0.06f * wv(t, 3f, k * 0.5f))
            translate(cx, cy) { scale(r / cloudR, Offset.Zero) { drawCircle(cloudBrushes[k], cloudR, Offset.Zero) } }
        }
        // Deep dust stays still while the brighter stars stream outward in overlapping waves.
        drawPoints(dust, androidx.compose.ui.graphics.PointMode.Points, Color.White.copy(alpha = 0.45f), 1.4.dp.toPx(), StrokeCap.Round)
        val starColour = if (light) Color.White else Color(0xFFEFF3FF)
        stars.forEach { s ->
            val dx = s.x - 0.5f
            val dy = s.y - 0.5f
            val directionLength = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
            val nx = dx / directionLength
            val ny = dy / directionLength
            val scatter = fract(t * (0.55f + s.cycles * 0.16f) + s.phase)
            val distance = 0.04f + scatter * 0.92f
            val x = w * (0.5f + nx * distance)
            val y = h * (0.5f + ny * distance)
            val twinkle = (0.25f + 0.75f * (0.5f + 0.5f * wv(t, s.cycles * 5f, s.phase))) * (0.45f + scatter * 0.55f)
            val radius = s.size.dp.toPx()
            val color = lerp(starColour, cloudB, (s.phase * 0.35f).coerceIn(0f, 0.35f))
            val center = Offset(x, y)
            if (s.size > 1.7f && scatter > 0.58f) {
                val trail = minOf(w, h) * (0.012f + scatter * 0.018f)
                drawLine(
                    color.copy(alpha = 0.24f * twinkle),
                    Offset(x - nx * trail, y - ny * trail),
                    center,
                    strokeWidth = (0.6f + s.size * 0.25f).dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            drawCircle(color.copy(alpha = (if (light) 0.95f else 0.9f) * twinkle), radius = radius, center = center)
            if (s.size > 1.7f) {
                // the bigger ones get a little cross of light
                val arm = radius * 3.2f
                drawLine(color.copy(alpha = 0.45f * twinkle), Offset(x - arm, y), Offset(x + arm, y), strokeWidth = 0.8.dp.toPx(), cap = StrokeCap.Round)
                drawLine(color.copy(alpha = 0.45f * twinkle), Offset(x, y - arm), Offset(x, y + arm), strokeWidth = 0.8.dp.toPx(), cap = StrokeCap.Round)
            }
        }
        // The ringed planet, tilted, with its shadow side turned away from the light.
        val pc = Offset(w * 0.80f, h * 0.17f + h * 0.012f * wv(t, 1f, 0f))
        // A small moon circles the planet, passing behind it and then in front.
        val orbit = t * 4f * 6.2832f
        val moon = Offset(pc.x + cos(orbit) * pr * 2.6f, pc.y + sin(orbit) * pr * 0.9f)
        val moonColour = if (light) Color(0xFF8E74D6) else Color(0xFFE8E4FF)
        if (sin(orbit) < 0f) drawCircle(moonColour, pr * 0.16f, moon)
        rotate(-18f, pc) {
            // the back half of the ring
            drawOval(Color.White.copy(alpha = 0.22f), topLeft = Offset(pc.x - pr * 2.1f, pc.y - pr * 0.55f), size = Size(pr * 4.2f, pr * 1.1f), style = Stroke(pr * 0.20f))
        }
        translate(pc.x, pc.y) {
            drawCircle(planetHalo, pr * 2.2f, Offset.Zero)
            drawCircle(planetBrush, pr, Offset.Zero)
            clipPath(disc) {
                rotate(-18f, Offset.Zero) {
                    for (k in -4..4) drawOval(if (k % 2 == 0) Color.White.copy(alpha = 0.12f) else planetDark.copy(alpha = 0.32f), Offset(-pr * 1.3f, k * pr * 0.23f - pr * 0.07f), Size(pr * 2.6f, pr * (0.10f + (k + 4) % 3 * 0.04f)))
                    drawOval(Color(0x66000000), Offset(-pr * 2.1f, -pr * 0.40f), Size(pr * 4.2f, pr * 1.1f), style = Stroke(pr * 0.12f))
                }
                drawCircle(shade, pr, Offset.Zero)
            }
            drawCircle(Color.White.copy(alpha = 0.28f), pr, Offset.Zero, style = Stroke(1.2.dp.toPx()))
        }
        rotate(-18f, pc) {
            // the front half of the ring: a thin bright arc across the planet
            drawArc(
                Color.White.copy(alpha = 0.7f), startAngle = 0f, sweepAngle = 180f, useCenter = false,
                topLeft = Offset(pc.x - pr * 2.1f, pc.y - pr * 0.55f), size = Size(pr * 4.2f, pr * 1.1f), style = Stroke(pr * 0.09f),
            )
        }
        if (sin(orbit) >= 0f) drawCircle(moonColour, pr * 0.16f, moon)
        // Two small companion worlds add motion without crowding the main planet.
        for (k in 0 until 2) {
            val companionOrbit = t * (1.8f + k * 0.7f) * 6.2832f + k * 2.4f
            val companionR = pr * (0.42f + k * 0.16f)
            val companion = Offset(
                w * (0.18f + k * 0.10f) + cos(companionOrbit) * w * (0.085f + k * 0.025f),
                h * (0.46f + k * 0.12f) + sin(companionOrbit) * h * 0.045f,
            )
            drawCircle(clouds[(k + 1) % 3].copy(alpha = 0.34f), companionR * 1.8f, companion)
            drawCircle(lerp(planetLight, planetDark, 0.42f + k * 0.18f), companionR, companion)
            drawCircle(Color.White.copy(alpha = 0.38f), companionR * 0.18f, companion + Offset(-companionR * 0.35f, -companionR * 0.28f))
        }
        // Glass ribbons, as in Aero: two soft aurora bands flowing across the lower sky.
        for (k in 0 until 2) {
            val y = h * (0.66f + 0.13f * k)
            val sway = h * 0.05f * wv(t, 2f, k * 0.4f)
            ribbon.apply {
                reset()
                moveTo(0f, y)
                cubicTo(w * 0.3f, y - h * 0.11f - sway, w * 0.65f, y + h * 0.09f + sway, w, y - h * 0.05f)
            }
            drawPath(ribbon, clouds[k].copy(alpha = 0.20f), style = Stroke(34.dp.toPx(), cap = StrokeCap.Round))
            drawPath(ribbon, Color.White.copy(alpha = 0.35f), style = Stroke(1.4.dp.toPx(), cap = StrokeCap.Round))
        }
        // A comet, three times a minute: a bright head and a tail that fades.
        val pass = fract(t * 3f)
        if (pass < 0.30f) {
            val p = pass / 0.30f
            val head = Offset(w * (1.10f - 1.30f * p), h * (0.08f + 0.34f * p))
            val tail = Offset(head.x + w * 0.22f, head.y - h * 0.075f)
            val fade = sin(p * 3.1416f)
            drawLine(
                Brush.linearGradient(listOf(Color.White.copy(alpha = 0.9f * fade), Color.Transparent), start = head, end = tail),
                head, tail, strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round,
            )
            drawCircle(Color.White.copy(alpha = fade), radius = 3.dp.toPx(), center = head)
        }
        // A last glow where the page ends, so the bottom bar sits on light and not on a flat edge.
        drawCircle(glow, w * 0.9f, glowCentre)
        val limb = Offset(w * 0.5f, h * 0.89f + w * 1.4f)
        drawCircle(if (light) Color(0xFFB9A7EE) else Color(0xFF070318), w * 1.4f, limb)
        for (k in 1..4) drawCircle(cloudB.copy(alpha = 0.40f / k), w * 1.4f, limb, style = Stroke((k * k * 1.5f).dp.toPx()))
        cosmosVisitors(t)
        cosmosRare(t)
        daylight(light, 0.35f)
        drawRect(veil)
        // Light gesture of the touch: handled by the shared reaction layer.
        drawBackdropTouchEffect()
        }
    })
}
