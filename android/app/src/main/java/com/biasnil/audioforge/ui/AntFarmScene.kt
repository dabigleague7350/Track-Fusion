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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** A cut-away ant colony: workers trudging the tunnels, a larder, eggs and the queen. */
@Composable
internal fun AntFarmBackground(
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
        val ground = h * 0.17f
        drawRect(if (light) Color(0xFFBDE3FF) else Color(0xFF0B1638))
        drawCircle(if (light) Color(0xFFFFD65A) else Color(0xFFF1F4FF), unit * 0.055f, Offset(w * 0.16f, h * 0.075f))
        drawRect(Brush.verticalGradient(if (light) listOf(Color(0xFFE7C39A), Color(0xFFC49468)) else listOf(Color(0xFF3A2416), Color(0xFF170D08)), startY = ground, endY = h), Offset(0f, ground), Size(w, h - ground))
        for (i in 0 until 60) {
            val r = (2 + i * 7 % 7).dp.toPx()
            drawOval(Color.White.copy(alpha = if (light) 0.22f else 0.07f), Offset(w * ((i * 0.618f) % 1f), ground + (h - ground) * ((i * 0.377f) % 1f)), Size(r * 1.6f, r))
        }
        for (band in 0 until 3) {
            val y = h * (0.36f + band * 0.19f)
            path.reset()
            path.moveTo(0f, y)
            for (step in 0..32) {
                val x = w * step / 32f
                path.lineTo(x, y + h * 0.012f * sin(x / w * 9f + band * 1.7f))
            }
            path.lineTo(w, y + h * 0.08f)
            path.lineTo(0f, y + h * 0.08f)
            path.close()
            drawPath(path, (if (light) Color(0xFF7B5238) else Color(0xFF080503)).copy(alpha = 0.08f + band * 0.025f))
        }
        for (i in 0 until 16) {
            val x = w * ((i * 0.731f + 0.09f) % 1f)
            val y = h * (0.29f + (i * 0.347f % 0.62f))
            val r = unit * (0.012f + (i % 3) * 0.004f)
            drawOval(
                (if (light) Color(0xFF76533D) else Color(0xFF080604)).copy(alpha = 0.18f),
                Offset(x - r, y - r * 0.55f),
                Size(r * 2f, r * 1.1f),
            )
            drawOval(Color.White.copy(alpha = if (light) 0.09f else 0.035f), Offset(x - r * 0.5f, y - r * 0.35f), Size(r, r * 0.3f))
        }
        val rootColor = if (light) Color(0xFFB88C63) else Color(0xFF20140C)
        for (i in 0 until 7) {
            val x = w * (0.06f + i * 0.145f)
            if (x in w * 0.40f..w * 0.60f) continue
            val endY = h * (0.29f + (i % 3) * 0.045f)
            path.reset()
            path.moveTo(x, ground)
            path.cubicTo(x + w * 0.018f, ground + h * 0.06f, x - w * 0.025f, endY - h * 0.04f, x + w * 0.012f, endY)
            drawPath(path, rootColor.copy(alpha = 0.58f), style = Stroke(unit * 0.006f, cap = StrokeCap.Round))
            for (side in listOf(-1f, 1f)) {
                path.reset()
                path.moveTo(x, ground + h * 0.07f)
                path.quadraticTo(x + side * w * 0.025f, ground + h * 0.10f, x + side * w * 0.035f, ground + h * 0.16f)
                drawPath(path, rootColor.copy(alpha = 0.42f), style = Stroke(unit * 0.004f, cap = StrokeCap.Round))
            }
        }
        fun at(x: Float, y: Float) = Offset(w * x, h * y)
        val shaft = listOf(at(.50f, .17f), at(.46f, .28f), at(.56f, .40f), at(.48f, .52f), at(.54f, .66f), at(.44f, .80f))
        val routes = listOf(
            shaft,
            shaft.take(2) + listOf(at(.28f, .33f), at(.18f, .43f)),
            shaft.take(3) + listOf(at(.74f, .45f), at(.82f, .57f)),
            shaft.take(4) + listOf(at(.26f, .60f), at(.22f, .73f)),
            shaft + listOf(at(.66f, .86f), at(.74f, .90f)),
            shaft.take(2) + listOf(at(.67f, .24f), at(.82f, .31f)),
            shaft.take(4) + listOf(at(.34f, .68f), at(.29f, .80f)),
            shaft + listOf(at(.29f, .88f), at(.20f, .93f)),
        )
        val dug = if (light) Color(0xFF956B4D) else Color(0xFF100804)
        val tunnelWall = if (light) Color(0xFF684631) else Color(0xFF050302)
        val tunnelHighlight = if (light) Color(0xFFD4A778) else Color(0xFF442414)
        drawOval(if (light) Color(0xFFAE805C) else Color(0xFF26130A), Offset(w * 0.42f, ground - unit * 0.045f), Size(unit * 0.16f, unit * 0.07f))
        drawOval(dug, Offset(w * 0.5f - unit * 0.09f, ground - unit * 0.035f), Size(unit * 0.18f, unit * 0.07f))
        for (route in routes) {
            path.reset()
            route.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
            drawPath(path, tunnelWall, style = Stroke(unit * 0.088f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path, dug, style = Stroke(unit * 0.064f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path, tunnelHighlight.copy(alpha = 0.42f), style = Stroke(unit * 0.006f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        for (route in routes.drop(1)) drawOval(dug, route.last() - Offset(unit * 0.13f, unit * 0.085f), Size(unit * 0.26f, unit * 0.17f))
        val larder = routes[1].last()
        for (k in 0 until 10) {
            val seed = larder + Offset(unit * (-0.11f + 0.024f * k), unit * (0.012f + 0.026f * (k % 2)))
            drawOval(Color(if (k % 3 == 0) 0xFFE8B84A else 0xFF6CC24A), seed, Size(unit * 0.042f, unit * 0.029f))
            drawLine(Color.White.copy(alpha = 0.28f), seed + Offset(unit * 0.01f, unit * 0.005f), seed + Offset(unit * 0.03f, unit * 0.022f), 1.dp.toPx())
        }
        val nursery = routes[2].last()
        for (k in 0 until 11) {
            val egg = nursery + Offset(unit * (-0.105f + 0.019f * k), unit * (0.014f + 0.022f * (k % 2)))
            drawOval(Color(0xFF5C4639).copy(alpha = 0.25f), egg + Offset(unit * 0.006f, unit * 0.008f), Size(unit * 0.025f, unit * 0.038f))
            drawOval(Color(0xFFF7EBD5), egg, Size(unit * 0.022f, unit * 0.034f))
        }
        val fungusRoom = routes[3].last()
        for (k in 0 until 4) {
            val x = fungusRoom.x + unit * (-0.075f + k * 0.05f)
            val y = fungusRoom.y + unit * (0.025f + (k % 2) * 0.015f)
            drawLine(Color(0xFFE1D2B8), Offset(x, y), Offset(x, y - unit * 0.055f), unit * 0.012f, StrokeCap.Round)
            drawOval(Color(if (k % 2 == 0) 0xFFB7CF79 else 0xFFC9A66B), Offset(x - unit * 0.025f, y - unit * 0.075f), Size(unit * 0.05f, unit * 0.035f))
        }
        val seedStore = routes[5].last()
        for (k in 0 until 8) {
            val x = seedStore.x + unit * (-0.08f + (k % 4) * 0.045f)
            val y = seedStore.y + unit * (0.015f + (k / 4) * 0.04f)
            drawOval(Color(if (k % 2 == 0) 0xFFD59A47 else 0xFF77B75D), Offset(x, y), Size(unit * 0.035f, unit * 0.026f))
        }
        val body = if (light) Color(0xFF2B1208) else Color(0xFFE0844A)
        val queenBody = if (light) Color(0xFF4B2418) else Color(0xFFFFB45C)
        drawAnt(routes[4].last(), 0.08f * sin(tau * t * 12f), unit * 0.17f, 0f, queenBody, false)
        fun ramp(x: Float) = (x / 0.04f + 0.5f).coerceIn(0f, 1f)
        for (i in 0 until 24) {
            val route = routes[i % routes.size]
            val cyc = (t * (1 + i % 2) + i * 0.173f) % 1f
            var left = (if (cyc < 0.5f) cyc * 2f else 2f - cyc * 2f) * (1 until route.size).sumOf { (route[it] - route[it - 1]).getDistance().toDouble() }.toFloat()
            var n = 1
            while (n < route.size - 1 && left > (route[n] - route[n - 1]).getDistance()) {
                left -= (route[n] - route[n - 1]).getDistance()
                n++
            }
            val step = route[n] - route[n - 1]
            val spot = route[n - 1] + step * (left / step.getDistance()).coerceIn(0f, 1f)
            // Ants swivel round at each end instead of snapping to face the other way.
            val turn = ramp(cyc) + ramp(cyc - 0.5f) + ramp(cyc - 1f) - 1f
            drawAnt(spot, atan2(step.y, step.x) + PI.toFloat() * turn, unit * 0.055f, sin(tau * (t * 150f + i * 0.3f)), body, i % 3 == 0 && cyc < 0.5f)
        }
        val grass = if (light) Color(0xFF4FA83D) else Color(0xFF1F5A35)
        drawRect(grass, Offset(0f, ground - 3.dp.toPx()), Size(w * 0.41f, 6.dp.toPx()))
        drawRect(grass, Offset(w * 0.59f, ground - 3.dp.toPx()), Size(w * 0.41f, 6.dp.toPx()))
        for (i in 0 until 48) {
            val x = w * (i + 0.5f) / 48f
            if (x > w * 0.40f && x < w * 0.60f) continue
            val bend = sin(tau * t * 10f + i * 0.7f) * 4.dp.toPx()
            drawLine(grass, Offset(x, ground), Offset(x + bend, ground - (10 + i * 7 % 18).dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
        }
        for (i in 0 until 4) {
            val x = w * (0.08f + i * 0.28f)
            if (x in w * 0.40f..w * 0.60f) continue
            val stem = Offset(x, ground - unit * 0.045f)
            drawLine(Color(0xFF3F8D47), Offset(x, ground), stem, 1.5.dp.toPx(), StrokeCap.Round)
            for (petal in 0 until 5) {
                val angle = tau * petal / 5f
                drawCircle(Color(0xFFFFD968), unit * 0.009f, stem + Offset(cos(angle), sin(angle)) * unit * 0.022f)
            }
            drawCircle(Color(0xFF8A512D), unit * 0.008f, stem)
        }
        for (i in 0 until 5) {
            val x = w * (0.42f + i * 0.04f) + sin(tau * (t * 8f + i * 0.2f)) * unit * 0.012f
            drawAnt(Offset(x, ground - unit * 0.012f), if (i % 2 == 0) 0f else PI.toFloat(), unit * 0.045f, sin(tau * t * 18f + i), body, i % 2 == 0)
        }
        daylight(light, 0.4f)
        if (tint != null) drawRect(tint.copy(alpha = 0.06f))
        if (showTouchEffects) {
            BackdropTouch.version
            drawBackdropTouchEffect()
        }
    }
}

private fun DrawScope.drawAnt(p: Offset, heading: Float, len: Float, stride: Float, body: Color, leaf: Boolean) {
    rotate(heading * 180f / PI.toFloat(), p) {
        for (k in -1..1) for (side in listOf(-1f, 1f)) {
            val root = Offset(p.x + k * len * 0.12f, p.y)
            val gait = if ((k + (if (side > 0f) 1 else 0)) % 2 == 0) 1f else -1f
            drawLine(body, root, Offset(root.x + k * len * 0.22f + stride * gait * len * 0.10f, p.y + side * len * 0.34f), len * 0.055f, StrokeCap.Round)
        }
        drawOval(body, Offset(p.x - len * 0.55f, p.y - len * 0.18f), Size(len * 0.44f, len * 0.36f))
        drawCircle(body, len * 0.11f, p)
        drawCircle(body, len * 0.15f, Offset(p.x + len * 0.25f, p.y))
        for (side in listOf(-1f, 1f)) drawLine(body, Offset(p.x + len * 0.33f, p.y), Offset(p.x + len * 0.55f, p.y + side * len * 0.22f), len * 0.04f, StrokeCap.Round)
        if (leaf) drawOval(Color(0xFF6CC24A), Offset(p.x + len * 0.36f, p.y - len * 0.22f), Size(len * 0.44f, len * 0.44f))
    }
}
