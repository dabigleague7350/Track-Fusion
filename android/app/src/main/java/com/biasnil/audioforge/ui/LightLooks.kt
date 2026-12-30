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
fun AuroraDayBackground(modifier: Modifier = Modifier, veil: Color = Color.White.copy(alpha = 0.06f), tint: Color? = null) {
    val clock = rememberDayClock()
    val path = androidx.compose.runtime.remember { Path() }
    BackdropTouchTimer()
    Canvas(modifier.fillMaxSize()) {
        val t = clock.value
        val w = size.width
        val h = size.height
        fun mix(c: Color): Color = if (tint != null) lerp(c, tint, 0.24f) else c
        drawRect(
            Brush.verticalGradient(
                listOf(mix(Color(0xFF8CD6FF)), mix(Color(0xFFCFF7F2)), mix(Color(0xFFE3DCFF)), mix(Color(0xFFFFDDF5))),
            ),
        )
        // Soft sunlit aurora waves drifting organically across the sky (no hard vertical stripe bands).
        for (i in 0 until 4) {
            val cy = h * (0.20f + i * 0.17f) + wv(t, 1, i * 0.24f) * h * 0.03f
            val glow = when (i % 3) {
                0 -> mix(Color(0xFF66FFE0))
                1 -> mix(Color(0xFF8AD8FF))
                else -> mix(Color(0xFFD9A6FF))
            }
            path.reset()
            path.moveTo(-w * 0.08f, cy)
            path.cubicTo(
                w * 0.26f, cy - h * 0.09f + wv(t, 1, i * 0.3f) * h * 0.04f,
                w * 0.72f, cy + h * 0.08f - wv(t, 1, i * 0.2f) * h * 0.04f,
                w * 1.08f, cy - h * 0.03f,
            )
            drawPath(path, glow.copy(alpha = 0.28f), style = Stroke(42.dp.toPx(), cap = StrokeCap.Round))
            drawPath(path, Color.White.copy(alpha = 0.34f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }
        // Gossamer glass silk lines with smooth taper.
        for (b in 0 until 2) {
            val colour = if (b == 0) Color.White else mix(Color(0xFFFFF3C4))
            for (i in 0 until 8) {
                val f = i / 7f - 0.5f
                path.reset()
                for (s in 0..24) {
                    val u = s / 24f
                    val y = h * (0.36f + 0.26f * b) + h * 0.06f * wv(t, 1, u * 0.9f + b * 0.3f) + f * h * 0.09f * wv(t, 1, u * 0.5f + b * 0.2f)
                    if (s == 0) path.moveTo(u * w, y) else path.lineTo(u * w, y)
                }
                drawPath(path, colour.copy(alpha = (0.30f - kotlin.math.abs(f) * 0.32f).coerceAtLeast(0f)), style = Stroke(1.3.dp.toPx()))
            }
        }
        // Glossy floating glass bubbles with luminous specular highlights.
        for (k in 0 until 7) {
            val r = (18 + (k * 31) % 44).dp.toPx()
            val c = Offset(
                w * ((k * 0.37f + 0.09f) % 1f) + wv(t, 1, k * 0.21f) * r * 0.45f,
                h * ((k * 0.25f + 0.12f) % 0.90f) + wv(t, 2, k * 0.17f) * r * 0.35f,
            )
            drawCircle(
                Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.06f), Color(0xFF9CEEFF).copy(alpha = 0.24f), Color.White.copy(alpha = 0.72f)),
                    center = c,
                    radius = r,
                ),
                radius = r,
                center = c,
            )
            drawCircle(Color.White.copy(alpha = 0.92f), radius = r * 0.15f, center = Offset(c.x - r * 0.38f, c.y - r * 0.42f))
        }
        daylight(light = true)
        drawRect(veil)
        BackdropTouch.version
        drawBackdropTouchEffect()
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
        drawRect(Brush.verticalGradient(listOf(mix(Color(0xFFCEE3FF)), Color(0xFFEEF4FF), mix(Color(0xFFE0D5FF)), mix(Color(0xFFB9D4F6)))))
        // Soft diffused glass light spheres in corners (no harsh white cutout circles).
        for ((k, drop) in listOf(Offset(w * 0.92f, h * 0.10f) to Color(0xFF1A84FF), Offset(w * 0.08f, h * 0.88f) to Color(0xFF8B4BFF)).withIndex()) {
            val r = w * 0.56f
            val c = drop.first + Offset(0f, wv(t, 1, k * 0.5f) * h * 0.015f)
            drawCircle(Brush.radialGradient(listOf(mix(drop.second).copy(alpha = 0.42f), mix(drop.second).copy(alpha = 0.12f), Color.Transparent), center = c, radius = r), radius = r, center = c)
        }
        // Silk waves.
        for (i in 0 until 16) {
            val f = i / 15f - 0.5f
            path.reset()
            for (s in 0..24) {
                val u = s / 24f
                val y = h * 0.54f + h * 0.05f * wv(t, 1, u) + f * h * 0.16f * wv(t, 1, u * 0.7f + 0.2f)
                if (s == 0) path.moveTo(u * w, y) else path.lineTo(u * w, y)
            }
            drawPath(path, Color(0xFF66758F).copy(alpha = (0.16f - kotlin.math.abs(f) * 0.16f).coerceAtLeast(0f)), style = Stroke(1.dp.toPx()))
        }
        // Glossy cubes, three faces each, gently rocking.
        for (k in 0 until 9) {
            val s = (20 + (k * 17) % 30).dp.toPx()
            val x = w * ((k * 0.39f + 0.10f) % 1f)
            val y = h * ((k * 0.27f + 0.14f) % 0.92f) + wv(t, 2, k * 0.13f) * s * 0.3f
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
                face(mid, ur, lr, down, mix(if (k % 2 == 0) Color(0xFF2B7CE0) else Color(0xFF6C54D9)), mix(if (k % 2 == 0) Color(0xFF6EC8FF) else Color(0xFFC6A6FF)))
            }
        }
        daylight(light = true)
        drawRect(veil)
        BackdropTouch.version
        drawBackdropTouchEffect()
    }
}
