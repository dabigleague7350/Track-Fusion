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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val KOI_TAU = (2 * PI).toFloat()
private val KOI_SHAPE = floatArrayOf(0.55f, 0.86f, 1f, 0.98f, 0.9f, 0.76f, 0.6f, 0.44f, 0.3f, 0.19f, 0.12f)

/** A koi pond seen from above: fish circling, lily pads bobbing, ripples and drifting petals. */
@Composable
internal fun KoiPondBackground(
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
        fun tinted(c: Color) = if (tint != null) lerp(c, tint, 0.18f) else c
        val water = if (light) listOf(Color(0xFFE9FBF6), Color(0xFFBFEDE6), Color(0xFF98DAD9))
        else listOf(Color(0xFF03141F), Color(0xFF063440), Color(0xFF02101A))
        drawRect(Brush.verticalGradient(water.map { tinted(it) }))
        for (i in 0 until 6) {
            val c = Offset(w * (0.5f + 0.42f * sin(KOI_TAU * (t * (1 + i % 2) + i * 0.17f))), h * (i + 0.5f) / 6f)
            drawCircle(Brush.radialGradient(listOf(tinted(Color(0xFF6FF2D8)).copy(alpha = if (light) 0.30f else 0.13f), Color.Transparent), center = c, radius = w * 0.5f), w * 0.5f, c)
        }
        val pondTopLeft = Offset(w * 0.055f, h * 0.68f)
        val pondSize = Size(w * 0.89f, h * 0.29f)
        val pondCenter = Offset(pondTopLeft.x + pondSize.width / 2f, pondTopLeft.y + pondSize.height / 2f)
        drawOval(Color.Black.copy(alpha = if (light) 0.10f else 0.42f), pondTopLeft + Offset(0f, 6.dp.toPx()), pondSize)
        drawOval(
            Brush.verticalGradient(
                listOf(tinted(Color(0xFF59C9BC)), tinted(Color(0xFF146C74)), tinted(Color(0xFF07343F))),
                startY = pondTopLeft.y,
                endY = pondTopLeft.y + pondSize.height,
            ),
            pondTopLeft,
            pondSize,
        )
        drawOval(
            Color(0xFFB6F3DF).copy(alpha = if (light) 0.82f else 0.38f),
            pondTopLeft,
            pondSize,
            style = Stroke(2.dp.toPx()),
        )
        for (i in 0 until 18) {
            val angle = KOI_TAU * i / 18f
            val c = Offset(
                pondCenter.x + cos(angle) * pondSize.width * 0.49f,
                pondCenter.y + sin(angle) * pondSize.height * 0.46f,
            )
            val r = (4 + i % 4).dp.toPx()
            drawCircle(if (i % 3 == 0) Color(0xFFD8CBB0) else Color(0xFF59665B), r, c)
            drawCircle(Color.White.copy(alpha = 0.18f), r * 0.42f, c + Offset(-r * 0.2f, -r * 0.25f))
        }
        for (k in 0 until 5) drawKoi(path, t, k, w, h)
        for (i in 0 until 5) {
            val p = (t * 12f + i * 0.2f) % 1f
            val c = Offset(w * (0.25f + 0.12f * (i % 4)), h * (0.74f + 0.035f * (i % 3)))
            for (n in 0..1) {
                val q = p - n * 0.14f
                if (q > 0f) {
                    val ring = q * w * 0.22f
                    drawOval(
                        Color.White.copy(alpha = (if (light) 0.8f else 0.35f) * (1f - q)),
                        Offset(c.x - ring, c.y - ring * 0.32f),
                        Size(ring * 2f, ring * 0.64f),
                        style = Stroke(1.5.dp.toPx()),
                    )
                }
            }
        }
        listOf(0.18f to 0.76f, 0.77f to 0.73f, 0.84f to 0.86f, 0.30f to 0.89f, 0.58f to 0.70f).forEachIndexed { i, (px, py) ->
            val r = w * (0.055f + 0.015f * (i % 3))
            val c = Offset(w * px, h * py + sin(KOI_TAU * (t * 8f + i * 0.2f)) * 3.dp.toPx())
            val turn = i * 77f + sin(KOI_TAU * (t * 3f + i * 0.31f)) * 8f
            val corner = Offset(c.x - r, c.y - r)
            val box = Size(r * 2f, r * 2f)
            drawArc(Color.Black.copy(alpha = 0.22f), turn + 18f, 324f, true, corner + Offset(r * 0.12f, r * 0.2f), box)
            drawArc(Brush.radialGradient(listOf(Color(0xFF7BC96F), Color(0xFF2E7D4F)), center = c, radius = r), turn + 18f, 324f, true, corner, box)
            for (v in 1..7) {
                val a = (turn + 18f + v * 40f) * KOI_TAU / 360f
                drawLine(Color(0xFFB8E6A0).copy(alpha = 0.5f), c, c + Offset(cos(a), sin(a)) * (r * 0.85f), 1.dp.toPx())
            }
            if (i % 2 == 0) {
                for (ring in 0..1) for (n in 0 until 8) {
                    val len = r * (0.5f - ring * 0.16f)
                    rotate(n * 45f + ring * 22f + turn, c) {
                        drawOval(if (ring == 0) Color(0xFFFF8FB8) else Color(0xFFFFD1E1), Offset(c.x, c.y - len * 0.2f), Size(len, len * 0.4f))
                    }
                }
                drawCircle(Color(0xFFFFD54A), r * 0.09f, c)
            }
        }
        for (side in listOf(0.04f, 0.96f)) {
            val sway = sin(KOI_TAU * (t * 2f + side)) * w * 0.012f
            val base = Offset(w * side, h * 0.83f)
            for (i in 0 until 4) {
                val x = base.x + (i - 1.5f) * w * 0.018f
                val top = Offset(x + sway, h * (0.59f + (i % 2) * 0.055f))
                path.reset()
                path.moveTo(x, base.y)
                path.quadraticTo(x + sway * 0.4f, top.y + h * 0.14f, top.x, top.y)
                drawPath(path, Color(0xFF9BCB79).copy(alpha = 0.82f), style = Stroke(2.dp.toPx()))
                for (leafSide in listOf(-1f, 1f)) {
                    val leafBase = Offset(x + sway * 0.35f, top.y + h * (0.10f + i * 0.018f))
                    val leafTip = leafBase + Offset(leafSide * w * 0.035f, h * 0.035f)
                    path.reset()
                    path.moveTo(leafBase.x, leafBase.y)
                    path.quadraticTo(leafBase.x + leafSide * w * 0.01f, leafBase.y - h * 0.045f, leafTip.x, leafTip.y)
                    path.quadraticTo(leafBase.x + leafSide * w * 0.004f, leafBase.y - h * 0.012f, leafBase.x, leafBase.y)
                    path.close()
                    drawPath(path, Color(0xFF4F9B68))
                }
            }
        }
        for (i in 0 until 9) {
            val p = (t * (1 + i % 3) + i * 0.113f) % 1f
            val c = Offset(w * ((i * 0.618f) % 1f) + sin(KOI_TAU * (p * 2f + i * 0.3f)) * w * 0.05f, p * h * 1.1f - h * 0.05f)
            rotate(p * 720f + i * 40f, c) {
                drawOval(Color(0xFFFFA9C8).copy(alpha = 0.9f), Offset(c.x - 5.dp.toPx(), c.y - 3.dp.toPx()), Size(10.dp.toPx(), 6.dp.toPx()))
            }
        }
        daylight(light, 0.35f)
        if (showTouchEffects) {
            BackdropTouch.version
            drawBackdropTouchEffect()
        }
    }
}

private fun DrawScope.drawKoi(path: Path, t: Float, k: Int, w: Float, h: Float) {
    val cream = Color(0xFFFFF4E8)
    val body = listOf(cream, Color(0xFFFF7A2F), cream, Color(0xFF2B2833), Color(0xFFFFC640))[k]
    val patch = listOf(Color(0xFFFF6A2B), cream, Color(0xFFE23B3B), Color(0xFFFFB02E), cream)[k]
    val dir = if (k % 2 == 0) 1f else -1f
    val rx = w * (0.13f + 0.025f * (k % 3))
    val ry = h * (0.028f + 0.006f * (k % 2))
    val home = Offset(w * (0.5f + 0.13f * ((k % 3) - 1)), h * (0.77f + 0.025f * ((k % 3) - 1)))
    val long = w * (0.20f + 0.018f * (k % 3))
    val half = long * 0.13f
    val step = long / 10f / ((rx + ry) / 2f)
    val lead = dir * KOI_TAU * (t * (2 + k % 2) + k * 0.23f)
    val spine = Array(11) { i ->
        val a = lead - dir * step * i
        val wag = sin(i * 0.65f - KOI_TAU * t * 50f + k) * half * 0.6f * (i / 10f)
        Offset(home.x + (rx + wag) * cos(a), home.y + (ry + wag) * sin(a))
    }
    val normal = Array(11) { i ->
        val d = spine[maxOf(i - 1, 0)] - spine[minOf(i + 1, 10)]
        val len = d.getDistance().coerceAtLeast(0.01f)
        Offset(-d.y / len, d.x / len)
    }
    fun forward(i: Int) = Offset(normal[i].y, -normal[i].x)
    fun move(p: Offset) = path.moveTo(p.x, p.y)
    fun line(p: Offset) = path.lineTo(p.x, p.y)
    fun curve(c: Offset, p: Offset) = path.quadraticBezierTo(c.x, c.y, p.x, p.y)
    fun outline(shift: Offset) {
        path.reset()
        for (i in 0..10) {
            val p = spine[i] + normal[i] * (half * KOI_SHAPE[i]) + shift
            if (i == 0) move(p) else line(p)
        }
        for (i in 10 downTo 0) line(spine[i] - normal[i] * (half * KOI_SHAPE[i]) + shift)
        curve(spine[0] + forward(0) * (half * 1.1f) + shift, spine[0] + normal[0] * (half * KOI_SHAPE[0]) + shift)
        path.close()
    }
    outline(Offset(half * 0.9f, half * 1.6f))
    drawPath(path, Color.Black.copy(alpha = 0.20f))
    val back = forward(10) * -1f
    val side = normal[10] * (half * 1.2f)
    val end = spine[10] + back * (long * 0.28f)
    val middle = spine[10] + back * (long * 0.15f)
    path.reset()
    move(spine[10])
    curve(middle + side, end + side)
    curve(middle, end - side)
    curve(middle - side, spine[10])
    path.close()
    drawPath(path, body.copy(alpha = 0.72f))
    for (s in listOf(-1f, 1f)) {
        path.reset()
        move(spine[3] + normal[3] * (half * 0.8f * s))
        curve(spine[3] + normal[3] * (half * 2.3f * s), spine[5] + normal[5] * (half * 2.1f * s))
        line(spine[5] + normal[5] * (half * 0.6f * s))
        path.close()
        drawPath(path, body.copy(alpha = 0.65f))
    }
    outline(Offset.Zero)
    drawPath(path, body.copy(alpha = 0.92f))
    clipPath(path) {
        drawCircle(patch, half * 0.95f, spine[2] + normal[2] * (half * 0.35f))
        drawCircle(patch, half * 0.8f, spine[6] - normal[6] * (half * 0.35f))
    }
    for (i in 2..7) drawLine(Color.Black.copy(alpha = 0.14f), spine[i], spine[i + 1], 2.dp.toPx())
    for (s in listOf(-1f, 1f)) drawCircle(Color(0xFF17141C), half * 0.14f, spine[0] + normal[0] * (half * 0.4f * s) + forward(0) * (half * 0.2f))
}
