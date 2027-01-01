package com.biasnil.audioforge.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 3D Glass is a lighting pass, not a separate background. Android 10+ uses the same
 * OpenGL ES 2.0 ray-intersection shader so the visual effect is not limited to AGSL/API 33.
 * If a device's EGL driver cannot create a transparent TextureView surface, a small Canvas
 * fallback is used instead. Appearance settings control its intensity and four quality tiers.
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

    val animate = LocalBackdropAnimated.current
    val phase = currentDayPhase()
    val spec = dayPhaseSpec(phase)
    val touchRevision = BackdropTouch.version
    val touchX = BackdropTouch.x
    val touchY = BackdropTouch.y
    val touchAt = BackdropTouch.atMs
    // Once this process discovers an unsupported GLES/TextureView path, keep using the safe
    // Canvas renderer for subsequent compositions instead of retrying the failing view.
    var glFailed by remember { mutableStateOf(RayTracingRendererFallback.disabledForProcess) }
    val frame = remember(light, strength, animate, quality, phase, accent, touchRevision, touchX, touchY, touchAt) {
        RayGlFrame(
            light = light,
            strength = strength.coerceIn(0f, 1f),
            animate = animate,
            quality = quality.coerceIn(0, 3),
            phase = spec,
            accent = accent,
            touchX = touchX,
            touchY = touchY,
            touchAtMs = touchAt,
        )
    }

    Box(modifier.fillMaxSize()) {
        if (!glFailed) {
            RayTracingGlOverlay(
                frame = frame,
                modifier = Modifier.fillMaxSize(),
                onRendererFailure = {
                    RayTracingRendererFallback.disabledForProcess = true
                    glFailed = true
                },
            )
        } else {
            NeoLightCanvasFallback(
                light = light,
                accent = accent,
                strength = strength,
                phase = spec,
                animate = animate,
                touchX = touchX,
                touchY = touchY,
                touchAt = touchAt,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Last-resort renderer for rare GLES/driver failures; deliberately fewer draw operations. */
@Composable
private fun NeoLightCanvasFallback(
    light: Boolean,
    accent: Color,
    strength: Float,
    phase: DayPhaseSpec,
    animate: Boolean,
    touchX: Float,
    touchY: Float,
    touchAt: Long,
    modifier: Modifier,
) {
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(animate) {
        var last = 0L
        while (animate) withFrameNanos { now ->
            if (last == 0L) last = now
            if (now - last >= 41_000_000L) {
                time += (now - last) / 1e9f
                last = now
            }
        }
    }
    val rayPath = remember { Path() }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val pwr = strength.coerceIn(0f, 1f)
        // 4-phase atmospheric sky glaze so the Canvas fallback matches the GLES shader.
        drawRect(
            Brush.verticalGradient(
                0f to phase.skyTop.copy(alpha = (if (light) 0.14f else 0.22f) * pwr),
                0.46f to phase.skyMid.copy(alpha = (if (light) 0.10f else 0.16f) * pwr),
                0.86f to phase.skyHorizon.copy(alpha = (if (light) 0.18f else 0.24f) * pwr),
                1f to phase.mistColor.copy(alpha = (if (light) 0.14f else 0.20f) * pwr),
            ),
            topLeft = Offset.Zero,
            size = Size(w, h),
        )
        val sun = Offset(w * phase.sunX, h * phase.sunY)
        val halo = w * 0.78f
        drawCircle(
            Brush.radialGradient(
                0f to phase.sunColor.copy(alpha = 0.27f * pwr),
                0.32f to phase.rayColor.copy(alpha = 0.13f * pwr),
                1f to Color.Transparent,
                center = sun,
                radius = halo,
            ),
            radius = halo,
            center = sun,
            blendMode = BlendMode.Screen,
        )

        val reach = maxOf(w, h) * 1.1f
        val base = if (phase.sunX > 0.5f) 2.2f else 0.9f
        for (i in 0 until 4) {
            val f = i / 3f
            val angle = base + (f - 0.5f) * 0.62f + sin(time * 0.18f + i) * 0.035f
            val half = 0.028f + (i % 2) * 0.018f
            rayPath.reset()
            rayPath.moveTo(sun.x, sun.y)
            rayPath.lineTo(sun.x + cos(angle - half) * reach, sun.y + sin(angle - half) * reach)
            rayPath.lineTo(sun.x + cos(angle + half) * reach, sun.y + sin(angle + half) * reach)
            rayPath.close()
            drawPath(
                rayPath,
                Brush.radialGradient(
                    0f to phase.rayColor.copy(alpha = 0.12f * phase.rayStrength * pwr),
                    1f to Color.Transparent,
                    center = sun,
                    radius = reach,
                ),
                blendMode = BlendMode.Screen,
            )
        }

        drawRect(
            Brush.verticalGradient(
                listOf(
                    Color.Transparent,
                    phase.cloudLit.copy(alpha = (if (light) 0.06f else 0.08f) * pwr),
                    phase.mistColor.copy(alpha = 0.12f * pwr),
                ),
                startY = h * 0.58f,
                endY = h,
            ),
            topLeft = Offset.Zero,
            size = Size(w, h),
            blendMode = BlendMode.Screen,
        )

        // Two glass lenses are enough for the fallback; the GLES path traces three spheres.
        for (i in 0..1) {
            val x = w * (if (i == 0) 0.22f else 0.78f) + sin(time * 0.22f + i * 1.6f) * w * 0.012f
            val y = h * (if (i == 0) 0.34f else 0.58f) + cos(time * 0.27f + i) * h * 0.012f
            val center = Offset(x, y)
            val radius = minOf(w, h) * (if (i == 0) 0.095f else 0.075f)
            drawCircle(
                Brush.radialGradient(
                    0f to Color.White.copy(alpha = 0.12f * pwr),
                    0.72f to lerp(phase.skyHorizon, accent, 0.28f).copy(alpha = 0.12f * pwr),
                    1f to phase.rayColor.copy(alpha = 0.32f * pwr),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
                blendMode = BlendMode.Screen,
            )
            drawCircle(
                lerp(Color.White, phase.rayColor, 0.22f).copy(alpha = 0.36f * pwr),
                radius = radius,
                center = center,
                style = Stroke(1.3.dp.toPx()),
                blendMode = BlendMode.Screen,
            )
            drawCircle(
                Brush.radialGradient(
                    0f to Color.White.copy(alpha = 0.62f * pwr),
                    1f to Color.Transparent,
                    center = Offset(x - radius * 0.30f, y - radius * 0.36f),
                    radius = radius * 0.34f,
                ),
                radius = radius * 0.34f,
                center = Offset(x - radius * 0.30f, y - radius * 0.36f),
                blendMode = BlendMode.Screen,
            )
        }

        val age = if (touchAt > 0L) (android.os.SystemClock.uptimeMillis() - touchAt).coerceAtLeast(0L) else Long.MAX_VALUE
        if (age < BackdropTouch.LIFE_MS) {
            val fade = (1f - age / BackdropTouch.LIFE_MS.toFloat()).coerceIn(0f, 1f)
            val c = Offset(touchX.coerceIn(0f, w), touchY.coerceIn(0f, h))
            val r = w * 0.24f
            drawCircle(
                Brush.radialGradient(
                    0f to accent.copy(alpha = 0.18f * fade * pwr),
                    1f to Color.Transparent,
                    center = c,
                    radius = r,
                ),
                radius = r,
                center = c,
                blendMode = BlendMode.Screen,
            )
        }
    }
}
