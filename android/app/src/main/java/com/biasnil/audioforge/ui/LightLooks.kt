package com.biasnil.audioforge.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * The daylight versions of Aurora and Dark Aero, drawn on their own (the dark looks' drawing was reused with
 * lighter colours before, which left dark shapes on a pale sky). Both are calm: pale colour, soft glass, light
 * from above and a slow drift on a 60 second loop with whole cycles, so nothing jumps. A custom colour or the
 * cover's colour ([tint]) leans the whole picture towards it.
 */
@Composable
private fun rememberDayClock(): androidx.compose.runtime.State<Float> {
    return rememberAmbientClock(MotionTokens.ambientLoopMs)
}

private fun wv(t: Float, cycles: Int, phase: Float): Float = sin(2.0 * PI * (t * cycles + phase)).toFloat()

/** Aurora by day: a bright sky of cyan, mint, violet and pink, silky bundles of lines and glass bubbles. */
@Composable
fun AuroraDayBackground(modifier: Modifier = Modifier, veil: Color = Color.White.copy(alpha = 0.08f), tint: Color? = null) {
    val clock = rememberDayClock()
    val path = androidx.compose.runtime.remember { Path() }
    Canvas(modifier.fillMaxSize()) {
        val t = clock.value
        val w = size.width
        val h = size.height
        fun mix(c: Color): Color = if (tint != null) lerp(c, tint, 0.22f) else c
        drawRect(Brush.verticalGradient(listOf(mix(Color(0xFF6FCBF7)), mix(Color(0xFFA6F0DA)), mix(Color(0xFFC6B4FF)), mix(Color(0xFFFFB9EC)))))
        // Curtains of light.
        for (i in 0 until 7) {
            val cx = w * (i + 0.5f) / 7f + wv(t, 1, i * 0.13f) * w * 0.05f
            val cw = w * 0.16f
            val colour = if (i % 2 == 0) Color.White else mix(Color(0xFF7CFFC9))
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, colour.copy(alpha = 0.34f), Color.Transparent), startX = cx - cw / 2f, endX = cx + cw / 2f), topLeft = Offset(cx - cw / 2f, 0f), size = Size(cw, h * 0.75f))
        }
        // Silk: three bundles of fine lines that cross the page.
        for (b in 0 until 3) {
            val colour = listOf(Color.White, Color(0xFFF4FFB0), Color.White)[b]
            for (i in 0 until 12) {
                val f = i / 11f - 0.5f
                path.reset()
                for (s in 0..24) {
                    val u = s / 24f
                    val y = h * (0.28f + 0.24f * b) + h * 0.07f * wv(t, 1, u * 0.9f + b * 0.3f) + f * h * 0.11f * wv(t, 1, u * 0.5f + b * 0.2f) - u * h * 0.08f
                    if (s == 0) path.moveTo(u * w, y) else path.lineTo(u * w, y)
                }
                drawPath(path, colour.copy(alpha = (0.28f - kotlin.math.abs(f) * 0.28f).coerceAtLeast(0f)), style = Stroke(1.2.dp.toPx()))
            }
        }
        // Glass bubbles drifting.
        for (k in 0 until 8) {
            val r = (16 + (k * 29) % 46).dp.toPx()
            val c = Offset(w * ((k * 0.37f + 0.08f) % 1f) + wv(t, 1, k * 0.21f) * r * 0.5f, h * ((k * 0.23f + 0.1f) % 0.95f) + wv(t, 2, k * 0.17f) * r * 0.4f)
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.05f), Color(0xFF8FE9FF).copy(alpha = 0.30f), Color.White.copy(alpha = 0.75f)), center = c, radius = r), radius = r, center = c)
            drawCircle(Color.White.copy(alpha = 0.9f), radius = r * 0.16f, center = Offset(c.x - r * 0.4f, c.y - r * 0.45f))
        }
        drawRect(veil)
    }
}

/** Dark Aero by day: a white studio with grey silk, glossy silver cubes and two blue and violet glass drops. */
@Composable
fun PearlAeroBackground(modifier: Modifier = Modifier, veil: Color = Color.White.copy(alpha = 0.06f), tint: Color? = null) {
    val clock = rememberDayClock()
    val path = androidx.compose.runtime.remember { Path() }
    Canvas(modifier.fillMaxSize()) {
        val t = clock.value
        val w = size.width
        val h = size.height
        fun mix(c: Color): Color = if (tint != null) lerp(c, tint, 0.20f) else c
        drawRect(Brush.verticalGradient(listOf(mix(Color(0xFFB8DCFF)), Color(0xFFF3F0FF), mix(Color(0xFFFFD6EC)), mix(Color(0xFFBFB2FF)))))
        // Soft diffused glass light spheres in corners (no harsh white cutout circles).
        for ((k, drop) in listOf(Offset(w * 0.92f, h * 0.10f) to Color(0xFF1A84FF), Offset(w * 0.08f, h * 0.88f) to Color(0xFF8B4BFF)).withIndex()) {
            val r = w * 0.56f
            val c = drop.first + Offset(0f, wv(t, 1, k * 0.5f) * h * 0.015f)
            drawCircle(Brush.radialGradient(listOf(mix(drop.second).copy(alpha = 0.42f), mix(drop.second).copy(alpha = 0.12f), Color.Transparent), center = c, radius = r), radius = r, center = c)
        }
        // iridescent silk ribbons, each with a bright hem
        listOf(Color(0xFF29C5F6), Color(0xFF9B6BFF), Color(0xFFFF7EC0)).forEachIndexed { i, hue ->
            fun edge(u: Float) = h * (0.36f + i * 0.17f - 0.05f * u) + h * 0.06f * wv(t, 1, u * 0.8f + i * 0.31f)
            path.reset()
            for (s in 0..24) if (s == 0) path.moveTo(0f, edge(0f)) else path.lineTo(w * s / 24f, edge(s / 24f))
            drawPath(path, Color.White.copy(alpha = 0.9f), style = Stroke(1.6.dp.toPx()))
            for (s in 24 downTo 0) path.lineTo(w * s / 24f, edge(s / 24f) + h * (0.06f + 0.03f * wv(t, 1, s / 24f + i * 0.2f)))
            path.close()
            drawPath(path, Brush.horizontalGradient(listOf(mix(hue).copy(alpha = 0.10f), mix(hue).copy(alpha = 0.38f), mix(hue).copy(alpha = 0.12f))))
        }
        // Glossy cubes, three faces each, gently rocking.
        for (k in 0 until 9) {
            val s = (18 + (k * 17) % 38).dp.toPx()
            val x = w * ((k * 0.39f + 0.10f) % 1f)
            val y = h * ((k * 0.27f + 0.14f) % 0.92f) + wv(t, 2, k * 0.13f) * s * 0.3f
            val glow = mix(if (k % 2 == 0) Color(0xFF2B9CF0) else Color(0xFF8A54F0))
            val low = Offset(x, y + s * 0.45f)
            drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.34f), Color.Transparent), center = low, radius = s * 1.9f), radius = s * 1.9f, center = low)
            rotate(k * 31f + wv(t, 1, k * 0.11f) * 18f, pivot = Offset(x, y)) {
                fun face(a: Offset, b: Offset, c: Offset, d: Offset, top: Color, bottom: Color) {
                    path.reset()
                    path.moveTo(x + a.x * s, y + a.y * s)
                    path.lineTo(x + b.x * s, y + b.y * s)
                    path.lineTo(x + c.x * s, y + c.y * s)
                    path.lineTo(x + d.x * s, y + d.y * s)
                    path.close()
                    drawPath(path, Brush.verticalGradient(listOf(top, bottom), startY = y + a.y * s, endY = y + c.y * s))
                    drawPath(path, Color.White, style = Stroke(1.2.dp.toPx()))
                }
                val up = Offset(0f, -1f)
                val ur = Offset(0.87f, -0.5f)
                val lr = Offset(0.87f, 0.5f)
                val down = Offset(0f, 1f)
                val ll = Offset(-0.87f, 0.5f)
                val ul = Offset(-0.87f, -0.5f)
                val mid = Offset(0f, 0f)
                face(up, ur, mid, ul, Color.White, mix(Color(0xFFCEE3FF)))
                face(ul, mid, down, ll, mix(Color(0xFF6B93D6)), mix(Color(0xFFB9D2F2)))
                face(mid, ur, lr, down, mix(if (k % 2 == 0) Color(0xFF1E63D6) else Color(0xFF7A3FE0)), mix(if (k % 2 == 0) Color(0xFF45D6FF) else Color(0xFFFF8FD0)))
            }
        }
        // twinkling four-point sparkles
        for (k in 0 until 20) {
            val p = Offset(w * ((k * 0.618f) % 1f), h * ((k * 0.377f + 0.05f) % 1f))
            val tw = 0.5f + 0.5f * wv(t, 3, k * 0.21f)
            val r = (3 + k % 4).dp.toPx() * tw
            drawLine(Color.White.copy(alpha = tw), p - Offset(r, 0f), p + Offset(r, 0f), 1.4.dp.toPx())
            drawLine(Color.White.copy(alpha = tw), p - Offset(0f, r), p + Offset(0f, r), 1.4.dp.toPx())
        }
    }
}
