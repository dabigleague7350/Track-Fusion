package com.biasnil.audioforge.ui

import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Redone 3D Glass / Ray-Tracing lighting pass inspired by cinematic sky shaders.
 *
 * Synced live to the 10-phase Day/Night sky system:
 *  - Volumetric sun/moon god rays sweeping from the real celestial position.
 *  - Backlit horizon cloud sea with luminous rim edges.
 *  - Floating beveled 3D glass prism orbs with Fresnel reflection, chromatic rims,
 *    internal caustic glow, and Blinn-Phong specular glints reacting to touch.
 *  - Delicate diamond dust motes catching the light shafts.
 *
 * Android 13+ runs the real-time AGSL [RayTracedScene] shader; Android 10–12 run this
 * matching GPU-friendly Canvas volumetric renderer so every device gets the full look.
 */
@Composable
fun NeoLightOverlay(
    light: Boolean,
    accent: Color,
    strength: Float,
    modifier: Modifier = Modifier,
    quality: Int = 2,
) {
    if (strength <= 0.01f) return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val tracer = remember { runCatching { android.graphics.RuntimeShader(RAY_TRACER_PROGRAM) }.getOrNull() }
        if (tracer != null) {
            RayTracedScene(tracer, light, accent, strength, quality, modifier.fillMaxSize())
            return
        }
    }

    val animate = LocalBackdropAnimated.current
    var time by remember { mutableFloatStateOf(1.2f) }
    LaunchedEffect(animate) {
        var last = 0L
        while (animate) withFrameNanos { now ->
            if (last == 0L) last = now
            if (now - last >= 33_000_000L) {
                time += (now - last) / 1e9f
                last = now
            }
        }
    }

    val spec = dayPhaseSpec(currentDayPhase())
    val activeDay = TimeOfDayState.dayCycleActive || TimeOfDayState.selectedMode > 0
    val power = strength.coerceIn(0f, 1f) * (if (activeDay) 1.0f else 0.78f)
    val path = remember { Path() }

    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        BackdropTouch.version
        val touchAlive = BackdropTouch.atMs > 0L && (SystemClock.uptimeMillis() - BackdropTouch.atMs) < BackdropTouch.LIFE_MS
        val touchAmt = if (touchAlive) {
            (1f - (SystemClock.uptimeMillis() - BackdropTouch.atMs) / BackdropTouch.LIFE_MS.toFloat()).coerceIn(0f, 1f)
        } else 0f
        val baseOrigin = Offset(w * spec.sunX, h * spec.sunY)
        val origin = if (touchAlive) {
            Offset(
                baseOrigin.x + (BackdropTouch.x - baseOrigin.x) * touchAmt * 0.22f,
                baseOrigin.y + (BackdropTouch.y - baseOrigin.y) * touchAmt * 0.22f,
            )
        } else baseOrigin

        drawCelestialBloom(origin, w, spec, power, time)
        drawVolumetricRays(origin, w, h, time, spec, power, path)
        drawCloudSea(w, h, time, spec, light, power)
        drawCrystalGlassOrbs(w, h, origin, accent, spec, light, power, time)
        drawLightMotes(w, h, origin, accent, spec, power, time)
        if (touchAlive) {
            val tc = Offset(BackdropTouch.x, BackdropTouch.y)
            val tr = w * 0.26f
            drawCircle(
                Brush.radialGradient(
                    0f to lerp(spec.sunColor, accent, 0.35f).copy(alpha = 0.38f * touchAmt * power),
                    0.5f to spec.rayColor.copy(alpha = 0.14f * touchAmt * power),
                    1f to Color.Transparent,
                    center = tc,
                    radius = tr,
                ),
                radius = tr,
                center = tc,
                blendMode = BlendMode.Screen,
            )
        }
    }
}

private data class CrystalOrb(
    val x: Float,
    val y: Float,
    val r: Float,
    val speed: Float,
    val phase: Float,
)

private val CRYSTAL_ORBS = listOf(
    CrystalOrb(0.16f, 0.32f, 0.115f, 0.52f, 0.0f),
    CrystalOrb(0.84f, 0.56f, 0.095f, 0.44f, 1.9f),
    CrystalOrb(0.68f, 0.24f, 0.068f, 0.62f, 3.6f),
)

private class LightMote(val x: Float, val y: Float, val r: Float, val speed: Float, val phase: Float)

private val LIGHT_MOTES: List<LightMote> = run {
    val random = Random(42)
    List(32) {
        LightMote(
            x = random.nextFloat(),
            y = random.nextFloat() * 0.90f,
            r = 1.6f + random.nextFloat() * 3.2f,
            speed = 0.3f + random.nextFloat() * 0.7f,
            phase = random.nextFloat() * 6.28f,
        )
    }
}

private fun DrawScope.drawCelestialBloom(
    origin: Offset,
    w: Float,
    spec: DayPhaseSpec,
    power: Float,
    time: Float,
) {
    val breath = 0.94f + 0.06f * sin(time * 0.7f)
    val outer = w * (if (spec.moonAmount > 0.4f) 0.68f else 0.92f) * breath
    drawCircle(
        Brush.radialGradient(
            0f to spec.sunColor.copy(alpha = 0.68f * power),
            0.22f to spec.rayColor.copy(alpha = 0.34f * power),
            0.55f to spec.skyHorizon.copy(alpha = 0.12f * power),
            1f to Color.Transparent,
            center = origin,
            radius = outer,
        ),
        radius = outer,
        center = origin,
        blendMode = BlendMode.Screen,
    )
    if (spec.moonAmount > 0.3f) {
        val mr = w * 0.082f
        drawCircle(
            Brush.radialGradient(
                0f to Color.White.copy(alpha = 0.90f * spec.moonAmount * power),
                0.55f to spec.sunColor.copy(alpha = 0.45f * spec.moonAmount * power),
                1f to Color.Transparent,
                center = origin,
                radius = mr * 1.9f,
            ),
            radius = mr * 1.9f,
            center = origin,
            blendMode = BlendMode.Screen,
        )
    }
}

private fun DrawScope.drawVolumetricRays(
    origin: Offset,
    w: Float,
    h: Float,
    time: Float,
    spec: DayPhaseSpec,
    power: Float,
    path: Path,
) {
    val reach = hypot(w, h) * 1.18f
    val axis = atan2(h * 0.56f - origin.y, w * 0.5f - origin.x)
    val count = 11
    val spread = 1.05f
    val rayBrush = Brush.radialGradient(
        0f to spec.sunColor.copy(alpha = 0.38f * spec.rayStrength * power),
        0.34f to spec.rayColor.copy(alpha = 0.16f * spec.rayStrength * power),
        0.74f to spec.skyHorizon.copy(alpha = 0.04f * spec.rayStrength * power),
        1f to Color.Transparent,
        center = origin,
        radius = reach,
    )
    for (i in 0 until count) {
        val f = (i + 0.5f) / count
        val seed = ((i * 5381) % 97) / 97f
        val theta = axis + (f - 0.5f) * 2f * spread + 0.045f * sin(time * 0.25f + i * 1.3f)
        val half = 0.022f + 0.032f * seed
        val envelope = sin(PI.toFloat() * f).coerceAtLeast(0f).pow(0.7f)
        val pulse = 0.72f + 0.28f * sin(time * (0.45f + 0.35f * seed) + i * 2.1f)
        val alpha = (envelope * pulse * (0.45f + 0.55f * seed)).coerceIn(0.04f, 0.92f)
        path.reset()
        path.moveTo(origin.x, origin.y)
        path.lineTo(origin.x + cos(theta - half) * reach, origin.y + sin(theta - half) * reach)
        path.lineTo(origin.x + cos(theta + half) * reach, origin.y + sin(theta + half) * reach)
        path.close()
        drawPath(path, brush = rayBrush, alpha = alpha * 0.62f, blendMode = BlendMode.Screen)
    }
}

private fun DrawScope.drawCloudSea(
    w: Float,
    h: Float,
    time: Float,
    spec: DayPhaseSpec,
    light: Boolean,
    power: Float,
) {
    val baseY = h * 0.88f
    drawRect(
        Brush.verticalGradient(
            listOf(
                Color.Transparent,
                spec.cloudLit.copy(alpha = (if (light) 0.14f else 0.16f) * power),
                spec.mistColor.copy(alpha = (if (light) 0.22f else 0.24f) * power),
            ),
            startY = h * 0.62f,
            endY = h,
        ),
        topLeft = Offset(0f, h * 0.62f),
        size = Size(w, h * 0.38f),
        blendMode = BlendMode.Screen,
    )
    // Backlit cloud billows drifting gently along the bottom horizon.
    for (i in 0..5) {
        val drift = sin(time * 0.18f + i * 1.4f) * w * 0.04f
        val cx = w * (i / 5f) + drift
        val cy = baseY + (if (i % 2 == 0) h * 0.03f else h * 0.07f)
        val r = w * (0.28f + (i % 3) * 0.09f)
        drawCircle(
            Brush.radialGradient(
                0f to spec.cloudLit.copy(alpha = 0.24f * power),
                0.55f to spec.cloudShade.copy(alpha = 0.10f * power),
                1f to Color.Transparent,
                center = Offset(cx, cy),
                radius = r,
            ),
            radius = r,
            center = Offset(cx, cy),
            blendMode = BlendMode.Screen,
        )
    }
}

private fun DrawScope.drawCrystalGlassOrbs(
    w: Float,
    h: Float,
    origin: Offset,
    accent: Color,
    spec: DayPhaseSpec,
    light: Boolean,
    power: Float,
    time: Float,
) {
    for (orb in CRYSTAL_ORBS) {
        val cx = w * orb.x + sin(time * orb.speed * 0.6f + orb.phase) * w * 0.018f
        val cy = h * orb.y + cos(time * orb.speed + orb.phase) * h * 0.016f
        val r = minOf(w, h) * orb.r
        val c = Offset(cx, cy)

        val dx = origin.x - cx
        val dy = origin.y - cy
        val dl = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
        val lx = dx / dl
        val ly = dy / dl
        val lightSpot = Offset(cx + lx * r * 0.42f, cy + ly * r * 0.42f)
        val opposite = Offset(cx - lx * r * 0.45f, cy - ly * r * 0.45f)

        // Outer soft ambient glow synced with the day/night phase.
        drawCircle(
            Brush.radialGradient(
                0f to lerp(spec.rayColor, accent, 0.35f).copy(alpha = 0.26f * power),
                1f to Color.Transparent,
                center = c,
                radius = r * 1.95f,
            ),
            radius = r * 1.95f,
            center = c,
            blendMode = BlendMode.Screen,
        )
        // Glass interior refraction tint.
        drawCircle(
            Brush.radialGradient(
                0f to Color.White.copy(alpha = (if (light) 0.20f else 0.10f) * power),
                0.55f to lerp(spec.skyHorizon, accent, 0.38f).copy(alpha = 0.14f * power),
                0.92f to spec.cloudLit.copy(alpha = 0.34f * power),
                1f to Color.Transparent,
                center = opposite,
                radius = r * 1.15f,
            ),
            radius = r,
            center = c,
            blendMode = BlendMode.Screen,
        )
        // Chromatic Fresnel edge ring (cyan-violet split).
        drawCircle(
            color = lerp(Color(0xFF7CE8FF), spec.rayColor, 0.45f).copy(alpha = 0.42f * power),
            radius = r,
            center = c,
            style = Stroke(width = 1.6.dp.toPx()),
            blendMode = BlendMode.Screen,
        )
        drawCircle(
            color = lerp(Color(0xFFFFA8E2), spec.sunColor, 0.55f).copy(alpha = 0.28f * power),
            radius = (r - 1.5.dp.toPx()).coerceAtLeast(1f),
            center = Offset(cx - lx * 1.5f, cy - ly * 1.5f),
            style = Stroke(width = 1.1.dp.toPx()),
            blendMode = BlendMode.Screen,
        )
        // Internal caustic glow on the side opposite the sun.
        drawCircle(
            Brush.radialGradient(
                0f to spec.sunColor.copy(alpha = 0.40f * power),
                1f to Color.Transparent,
                center = opposite,
                radius = r * 0.55f,
            ),
            radius = r * 0.55f,
            center = opposite,
            blendMode = BlendMode.Screen,
        )
        // Sharp Blinn-Phong specular highlight dome facing the sun/moon.
        drawCircle(
            Brush.radialGradient(
                0f to Color.White.copy(alpha = 0.88f * power),
                0.45f to spec.sunColor.copy(alpha = 0.36f * power),
                1f to Color.Transparent,
                center = lightSpot,
                radius = r * 0.38f,
            ),
            radius = r * 0.38f,
            center = lightSpot,
            blendMode = BlendMode.Screen,
        )
    }
}

private fun DrawScope.drawLightMotes(
    w: Float,
    h: Float,
    origin: Offset,
    accent: Color,
    spec: DayPhaseSpec,
    power: Float,
    time: Float,
) {
    for (m in LIGHT_MOTES) {
        val px = ((m.x + time * 0.008f * m.speed) % 1f) * w
        val py = ((m.y - time * 0.014f * m.speed + 10f) % 1f) * h
        val twinkle = (0.35f + 0.65f * (0.5f + 0.5f * sin(time * 2.1f + m.phase))).pow(1.4f)
        val distFade = (1f - (hypot(px - origin.x, py - origin.y) / (maxOf(w, h) * 1.15f))).coerceIn(0.25f, 1f)
        val a = twinkle * distFade * power * (if (spec.isNight) 0.72f else 0.52f)
        if (a < 0.05f) continue
        val rad = m.r.dp.toPx() * (0.8f + 0.4f * twinkle)
        val c = lerp(spec.sunColor, accent, 0.22f)
        val p = Offset(px, py)
        drawCircle(
            Brush.radialGradient(
                0f to Color.White.copy(alpha = a),
                0.45f to c.copy(alpha = a * 0.45f),
                1f to Color.Transparent,
                center = p,
                radius = rad * 2.4f,
            ),
            radius = rad * 2.4f,
            center = p,
            blendMode = BlendMode.Screen,
        )
        if (twinkle > 0.72f) {
            drawLine(Color.White.copy(alpha = a * 0.7f), Offset(px - rad * 2f, py), Offset(px + rad * 2f, py), strokeWidth = 0.9.dp.toPx(), cap = StrokeCap.Round, blendMode = BlendMode.Screen)
            drawLine(Color.White.copy(alpha = a * 0.7f), Offset(px, py - rad * 2f), Offset(px, py + rad * 2f), strokeWidth = 0.9.dp.toPx(), cap = StrokeCap.Round, blendMode = BlendMode.Screen)
        }
    }
}
