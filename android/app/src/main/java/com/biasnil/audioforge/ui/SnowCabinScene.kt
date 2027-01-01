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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

private val SNOW_TAU = (2 * PI).toFloat()

/** A snowbound cabin: layered drifts, pines, warm windows, chimney smoke and falling snow. */
@Composable
internal fun SnowCabinBackground(
    modifier: Modifier = Modifier,
    light: Boolean = false,
    tint: Color? = null,
    showTouchEffects: Boolean = true,
    listenToTouch: Boolean = true,
) {
    if (listenToTouch) BackdropTouchTimer()
    val clock = rememberAmbientClock(MotionTokens.ambientLoopMs)
    val path = remember { Path() }
    Canvas(modifier.fillMaxSize()) {
        val t = clock.value
        val w = size.width
        val h = size.height
        val unit = minOf(w, h * 0.6f) // keeps shapes in proportion in landscape too
        fun tinted(c: Color) = if (tint != null) lerp(c, tint, 0.15f) else c
        val sky = if (light) listOf(Color(0xFFCFE0F8), Color(0xFFEEF1FB), Color(0xFFFBE0E4))
        else listOf(Color(0xFF050A1C), Color(0xFF102046), Color(0xFF3A3F72))
        drawRect(Brush.verticalGradient(sky.map { tinted(it) }, endY = h * 0.75f))
        if (!light) {
            for (band in 0 until 3) {
                path.reset()
                for (step in 0..36) {
                    val u = step / 36f
                    val x = w * u
                    val y = h * (0.13f + band * 0.09f) + h * 0.042f * sin(SNOW_TAU * (u * 0.55f + t + band * 0.31f))
                    if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path,
                    Color(0xFF77F0D1).copy(alpha = 0.075f + band * 0.012f),
                    style = Stroke(h * 0.035f),
                )
                drawPath(path, Color(0xFFC6FFF1).copy(alpha = 0.15f), style = Stroke(1.dp.toPx()))
            }
        }
        if (!light) for (i in 0 until 50) {
            val glint = 0.5f + 0.5f * sin(SNOW_TAU * (t * 12f + i * 0.37f))
            drawCircle(Color.White.copy(alpha = 0.15f + 0.55f * glint), 1.dp.toPx(), Offset(w * ((i * 0.618f) % 1f), h * 0.5f * ((i * 0.377f) % 1f)))
        }
        val moon = Offset(w * 0.22f, h * 0.15f)
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.45f), Color.Transparent), center = moon, radius = unit * 0.3f), unit * 0.3f, moon)
        drawCircle(if (light) Color(0xFFFFF1C4) else Color(0xFFF1F4FF), unit * 0.075f, moon)
        // Every tree and the cabin ask these lines where the snow is, so nothing floats.
        val farY = { x: Float -> h * 0.70f + h * 0.030f * sin(x / w * 5.2f + 0.7f) }
        val midY = { x: Float -> h * 0.790f + h * 0.022f * sin(x / w * 4.1f + 3.1f) }
        val nearY = { x: Float -> h * 0.900f + h * 0.020f * sin(x / w * 3.4f + 1.2f) }
        fun drift(line: (Float) -> Float, top: Color, bottom: Color) {
            path.reset()
            path.moveTo(0f, h)
            for (n in 0..64) path.lineTo(w * n / 64f, line(w * n / 64f))
            path.lineTo(w, h)
            path.close()
            drawPath(path, Brush.verticalGradient(listOf(tinted(top), tinted(bottom)), startY = line(w * 0.5f) - h * 0.04f, endY = h))
        }
        fun triangle(x: Float, top: Float, half: Float, base: Float, colour: Color) {
            path.reset()
            path.moveTo(x, top)
            path.lineTo(x + half, base)
            path.lineTo(x - half, base)
            path.close()
            drawPath(path, colour)
        }
        val green = if (light) Color(0xFF3E6B66) else Color(0xFF0D2B33)
        val cap = if (light) Color(0xFFF7FAFF) else Color(0xFFB9C8EA)
        fun pine(x: Float, ground: Float, tall: Float) {
            drawRect(Color(0xFF3B2A24), Offset(x - tall * 0.03f, ground - tall * 0.12f), Size(tall * 0.06f, tall * 0.14f))
            for (tier in 0 until 3) {
                val base = ground - tall * (0.10f + 0.24f * tier)
                val top = base - tall * (0.42f - 0.03f * tier)
                val half = tall * (0.27f - 0.055f * tier)
                triangle(x, top, half, base, green)
                triangle(x, top, half * 0.38f, top + (base - top) * 0.38f, cap)
            }
        }
        drift(farY, if (light) Color(0xFFD5E2F5) else Color(0xFF3B4C7C), if (light) Color(0xFFC3D3EE) else Color(0xFF232F57))
        for (i in 0 until 11) {
            val x = w * (i + 0.5f) / 11f
            pine(x, farY(x) + 3.dp.toPx(), unit * (0.09f + 0.025f * ((i * 7) % 3)))
        }
        drift(midY, if (light) Color(0xFFF1F6FF) else Color(0xFF6E82B8), if (light) Color(0xFFD3E0F6) else Color(0xFF2C3A68))
        for ((px, tall) in listOf(0.09f to 0.30f, 0.21f to 0.22f, 0.915f to 0.27f)) pine(w * px, midY(w * px) + 4.dp.toPx(), unit * tall)

        val cw = unit * 0.38f
        val ch = cw * 0.46f
        val cx = w * 0.57f
        val base = maxOf(midY(cx - cw / 2f), midY(cx + cw / 2f)) + 3.dp.toPx()
        val eaves = base - ch
        val ridge = eaves - cw * 0.36f
        val chimneyTop = eaves - cw * 0.36f
        drawRect(Color(0xFF6A433C), Offset(cx + cw * 0.22f, chimneyTop), Size(cw * 0.12f, cw * 0.32f))
        drawRect(cap, Offset(cx + cw * 0.20f, chimneyTop - cw * 0.025f), Size(cw * 0.16f, cw * 0.04f))
        drawRect(Color(0xFF6B4334), Offset(cx - cw / 2f, eaves), Size(cw, ch))
        drawRect(Color(0xFF3B2927), Offset(cx - cw * 0.57f, base - ch * 0.035f), Size(cw * 1.14f, ch * 0.11f))
        drawRect(cap.copy(alpha = 0.88f), Offset(cx - cw * 0.58f, base - ch * 0.055f), Size(cw * 1.16f, ch * 0.035f))
        for (n in 1..3) drawLine(Color(0xFF4A2C22), Offset(cx - cw / 2f, base - ch * n / 4f), Offset(cx + cw / 2f, base - ch * n / 4f), 1.5.dp.toPx())
        triangle(cx, ridge, cw * 0.62f, eaves + 1f, Color(0xFF3A2230))
        path.reset()
        path.moveTo(cx - cw * 0.62f, eaves)
        path.lineTo(cx, ridge)
        path.lineTo(cx + cw * 0.62f, eaves)
        path.lineTo(cx + cw * 0.50f, eaves)
        path.lineTo(cx, ridge + cw * 0.09f)
        path.lineTo(cx - cw * 0.50f, eaves)
        path.close()
        drawPath(path, cap)
        drawRect(Color(0xFF3A2018), Offset(cx - cw * 0.08f, base - ch * 0.66f), Size(cw * 0.16f, ch * 0.66f))
        drawCircle(Color(0xFFFFD27A), cw * 0.012f, Offset(cx + cw * 0.045f, base - ch * 0.32f))
        for (side in listOf(-1f, 1f)) {
            val lamp = Offset(cx + side * cw * 0.15f, base - ch * 0.56f)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFC45B).copy(alpha = 0.55f), Color.Transparent), center = lamp, radius = cw * 0.095f), cw * 0.095f, lamp)
            drawRect(Color(0xFF332531), Offset(lamp.x - cw * 0.025f, lamp.y - ch * 0.09f), Size(cw * 0.05f, ch * 0.18f))
            drawCircle(Color(0xFFFFD982), cw * 0.018f, lamp)
        }
        val flicker = 0.92f + 0.08f * sin(SNOW_TAU * t * 40f)
        for (side in listOf(-1f, 1f)) {
            val mid = Offset(cx + side * cw * 0.29f, base - ch * 0.52f)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFB347).copy(alpha = 0.55f * flicker), Color.Transparent), center = mid, radius = cw * 0.30f), cw * 0.30f, mid)
            drawRect(Color(0xFFFFD77E), Offset(mid.x - cw * 0.09f, mid.y - ch * 0.21f), Size(cw * 0.18f, ch * 0.42f))
            drawLine(Color(0xFF4A2C22), Offset(mid.x, mid.y - ch * 0.21f), Offset(mid.x, mid.y + ch * 0.21f), 1.5.dp.toPx())
            drawLine(Color(0xFF4A2C22), Offset(mid.x - cw * 0.09f, mid.y), Offset(mid.x + cw * 0.09f, mid.y), 1.5.dp.toPx())
        }
        drawOval(cap, Offset(cx - cw * 0.66f, base - cw * 0.035f), Size(cw * 1.32f, cw * 0.09f))
        // Smoke fades in and out, so puffs never pop.
        val smoke = if (light) Color(0xFF8D99B5) else Color(0xFFD5DCF0)
        for (k in 0 until 6) {
            val p = (t * 8f + k / 6f) % 1f
            val at = Offset(cx + cw * 0.28f + cw * 0.25f * p + sin(SNOW_TAU * p) * cw * 0.05f, chimneyTop - cw * 0.08f - cw * 0.8f * p)
            val puff = cw * (0.06f + 0.11f * p)
            drawCircle(Brush.radialGradient(listOf(smoke.copy(alpha = 0.60f * sin(PI.toFloat() * p).coerceAtLeast(0f)), Color.Transparent), center = at, radius = puff), puff, at)
        }
        drift(nearY, if (light) Color(0xFFFFFFFF) else Color(0xFF93A6D6), if (light) Color(0xFFDCE6F8) else Color(0xFF384875))
        for ((px, tall) in listOf(0.075f to 0.24f, 0.93f to 0.20f)) pine(w * px, nearY(w * px) + 6.dp.toPx(), unit * tall)
        val reflection = Offset(cx, base + h * 0.025f)
        drawOval(
            Brush.radialGradient(
                listOf(Color(0xFFFFC96B).copy(alpha = if (light) 0.18f else 0.30f), Color.Transparent),
                center = reflection,
                radius = cw * 0.62f,
            ),
            Offset(reflection.x - cw * 0.62f, reflection.y - h * 0.035f),
            Size(cw * 1.24f, h * 0.07f),
        )
        path.reset()
        path.moveTo(cx - cw * 0.08f, base)
        path.lineTo(cx + cw * 0.08f, base)
        path.lineTo(cx + cw * 0.34f, h)
        path.lineTo(cx - cw * 0.34f, h)
        path.close()
        drawPath(path, Color(0xFF586987).copy(alpha = if (light) 0.12f else 0.22f))
        for (i in 0 until 8) {
            val y = base + h * (0.025f + i * 0.023f)
            val x = cx + (if (i % 2 == 0) -1f else 1f) * cw * (0.10f + i * 0.018f)
            drawOval(
                Color(0xFFE9F2FF).copy(alpha = 0.24f),
                Offset(x - unit * 0.012f, y - unit * 0.006f),
                Size(unit * 0.024f, unit * 0.012f),
            )
        }
        // Flakes enter above the screen and leave below it; whole cycles keep the loop seamless.
        val flake = if (light) Color(0xFF8FA9D4) else Color.White
        for (i in 0 until 90) {
            val layer = i % 3
            val p = (t * (4 + 3 * layer) + i * 0.137f) % 1f
            val x = w * ((i * 0.618f) % 1f) + sin(SNOW_TAU * (t * (6 + layer) + i * 0.21f)) * w * 0.02f
            drawCircle(flake.copy(alpha = 0.45f + 0.18f * layer), (1.1f + 0.8f * layer).dp.toPx(), Offset(x, p * (h + 20.dp.toPx()) - 10.dp.toPx()))
        }
        daylight(light, 0.4f)
        if (showTouchEffects) {
            BackdropTouch.version
            drawBackdropTouchEffect()
        }
    }
}
