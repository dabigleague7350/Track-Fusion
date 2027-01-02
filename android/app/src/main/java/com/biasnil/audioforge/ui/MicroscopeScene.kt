package com.biasnil.audioforge.ui

import kotlin.math.atan2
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** A drop of pond water under the microscope: amoebas, a dividing cell, diatoms and paramecia. */
@Composable
internal fun MicroscopeBackground(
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
        val unit = minOf(w, h * 0.6f)
        val tau = (2 * PI).toFloat()
        drawRect(
            Brush.radialGradient(
                if (light) listOf(Color(0xFFF3F8F1), Color(0xFFC9DFD9), Color(0xFFA8C9C6))
                else listOf(Color(0xFF0A322E), Color(0xFF020B10)),
                radius = hypot(w, h) * 0.55f,
            ),
        )
        val ink = if (light) Color(0xFF245B61) else Color(0xFF9FFFE6)
        val middle = Offset(w / 2f, h / 2f)
        fun stain(argb: Long): Color {
            val base = Color(argb)
            if (!light) return base.copy(alpha = 0.9f)
            return when (argb) {
                0xFFB45CE6 -> Color(0xFF7135A8)
                0xFFE8903A -> Color(0xFF9B4A13)
                0xFF2FAE8F -> Color(0xFF087866)
                0xFFD6477F -> Color(0xFFA5265B)
                0xFF3F8FE0 -> Color(0xFF155CA5)
                0xFF7CB83A -> Color(0xFF477513)
                0xFFE0558F -> Color(0xFFA62D60)
                0xFF2FA8C8 -> Color(0xFF08728A)
                0xFF8C72E8 -> Color(0xFF5943A8)
                else -> base
            }
        }
        // Every drift is a whole number of cycles, so nothing jumps when the clock wraps.
        fun drift(x: Float, y: Float, k: Int) = Offset(w * x + sin(tau * (t * (1 + k % 2) + k * 0.21f)) * w * 0.14f, h * y + cos(tau * (t * (2 - k % 2) + k * 0.37f)) * h * 0.08f)
        // Out-of-focus shapes deeper in the drop.
        for (i in 0 until 8) {
            val p = drift((i * 0.618f + 0.3f) % 1f, (i * 0.377f + 0.5f) % 1f, i + 23)
            val r = unit * (0.07f + 0.03f * (i % 3))
            drawCircle(Brush.radialGradient(listOf(ink.copy(alpha = 0.13f), Color.Transparent), center = p, radius = r), r, p)
        }
        for (i in 0 until 40) {
            val p = drift((i * 0.618f) % 1f, (i * 0.377f) % 1f, i)
            val lean = tau * (t * 3f + i * 0.13f)
            val half = Offset(cos(lean), sin(lean)) * (unit * 0.012f)
            drawLine(ink.copy(alpha = 0.40f), p - half, p + half, 3.dp.toPx(), StrokeCap.Round)
        }
        for (i in 0 until 2) {
            val c = drift(if (i == 0) 0.24f else 0.76f, if (i == 0) 0.24f else 0.74f, i + 3)
            val reach = unit * (0.15f - 0.03f * i)
            val colour = stain(if (i == 0) 0xFFB45CE6 else 0xFFE8903A)
            path.reset()
            for (n in 0 until 72) {
                val a = n * tau / 72f
                val r = reach * (1f + 0.16f * sin(3f * a + tau * t * 9f + i) + 0.09f * sin(5f * a - tau * t * 14f))
                val x = c.x + r * cos(a)
                val y = c.y + r * sin(a)
                if (n == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, colour.copy(alpha = if (light) 0.30f else 0.24f))
            drawPath(path, colour.copy(alpha = if (light) 0.94f else 0.85f), style = Stroke(2.dp.toPx()))
            drawCircle(colour.copy(alpha = 0.72f), reach * 0.26f, c + Offset(reach * 0.15f, -reach * 0.1f))
            for (n in 0 until 9) drawCircle(colour.copy(alpha = 0.68f), reach * 0.05f, c + Offset(cos(n * 2.4f), sin(n * 2.4f)) * (reach * (0.25f + 0.05f * n)))
        }
        val split = 0.5f - 0.5f * cos(tau * t * 4f)
        val parent = drift(0.70f, 0.20f, 7)
        val cell = unit * 0.095f * (1f - 0.18f * split)
        for (side in listOf(-1f, 1f)) {
            val c = parent + Offset(side * unit * 0.085f * split, 0f)
            drawCircle(stain(0xFF2FAE8F).copy(alpha = if (light) 0.34f else 0.28f), cell, c)
            drawCircle(stain(0xFF2FAE8F), cell, c, style = Stroke(2.dp.toPx()))
            drawCircle(stain(0xFFD6477F).copy(alpha = 0.7f), cell * 0.30f, c)
        }
        for (i in 0 until 4) {
            val c = drift(listOf(0.14f, 0.86f, 0.22f, 0.60f)[i], listOf(0.52f, 0.46f, 0.88f, 0.90f)[i], i + 11)
            val r = unit * (0.055f + 0.012f * (i % 3))
            val points = 6 + i
            val colour = stain(if (i % 2 == 0) 0xFF3F8FE0 else 0xFF7CB83A)
            path.reset()
            for (n in 0 until points * 2) {
                val a = n * tau / (points * 2) + tau * t * (if (i % 2 == 0) 2f else -2f)
                val reach = if (n % 2 == 0) r else r * 0.72f
                if (n == 0) path.moveTo(c.x + reach * cos(a), c.y + reach * sin(a)) else path.lineTo(c.x + reach * cos(a), c.y + reach * sin(a))
                if (n % 2 == 0) drawLine(colour.copy(alpha = 0.6f), c, c + Offset(cos(a), sin(a)) * r, 1.dp.toPx())
            }
            path.close()
            drawPath(path, colour.copy(alpha = if (light) 0.28f else 0.22f))
            drawPath(path, colour, style = Stroke(1.5.dp.toPx()))
            drawCircle(colour, r * 0.30f, c, style = Stroke(1.5.dp.toPx()))
        }
        for (i in 0 until 3) {
            val dir = if (i % 2 == 0) 1f else -1f
            val a = dir * tau * (t * (2 + i % 2) + i * 0.31f)
            val rx = w * (0.28f + 0.05f * i)
            val ry = h * (0.15f + 0.06f * i)
            val c = Offset(w * 0.5f + rx * cos(a), h * (0.30f + 0.20f * i) + ry * sin(a))
            val heading = atan2(dir * ry * cos(a), -dir * rx * sin(a)) * 360f / tau
            val long = unit * (0.24f - 0.03f * i)
            val wide = long * 0.40f
            val colour = stain(listOf(0xFFE0558F, 0xFF2FA8C8, 0xFF8C72E8)[i])
            rotate(heading + sin(tau * t * 45f + i) * 5f, c) {
                val corner = c - Offset(long / 2f, wide / 2f)
                for (n in 0 until 44) {
                    val a = n * tau / 44f
                    val edge = c + Offset(cos(a) * long / 2f, sin(a) * wide / 2f)
                    val beat = a + 0.45f * sin(tau * t * 120f + n * 0.8f)
                    drawLine(colour.copy(alpha = 0.7f), edge, edge + Offset(cos(beat), sin(beat)) * (long * 0.065f), 1.dp.toPx())
                }
                drawOval(colour.copy(alpha = if (light) 0.34f else 0.28f), corner, Size(long, wide))
                drawOval(colour, corner, Size(long, wide), style = Stroke(2.dp.toPx()))
                drawOval(colour.copy(alpha = 0.7f), c - Offset(long * 0.08f, wide * 0.18f), Size(long * 0.22f, wide * 0.36f))
                for (k in listOf(-0.28f, 0.24f, 0.34f)) drawCircle(colour.copy(alpha = 0.5f), wide * 0.10f, c + Offset(long * k, wide * (if (k > 0.3f) -0.12f else 0.1f)), style = Stroke(1.5.dp.toPx()))
            }
        }
        // The round field of the eyepiece.
        val reachOut = hypot(w, h) * 0.5f
        drawRect(Brush.radialGradient(
            0.55f to Color.Transparent,
            1f to Color.Black.copy(alpha = if (light) 0.34f else 0.72f),
            center = middle, radius = reachOut,
        ))
        drawCircle(ink.copy(alpha = 0.22f), minOf(w, h) * 0.62f, middle, style = Stroke(2.dp.toPx()))
        daylight(light, 0.35f)
        if (tint != null) drawRect(tint.copy(alpha = 0.06f))
        if (showTouchEffects) {
            BackdropTouch.version
            drawBackdropTouchEffect()
        }
    }
}
