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
import kotlin.math.hypot
import kotlin.math.sin

/** A cut-away ant colony: workers trudging the tunnels, a larder, eggs and the queen. */
@Composable
internal fun AntFarmBackground(
    modifier: Modifier = Modifier,
    light: Boolean = false,
    tint: Color? = null,
    showBubbles: Boolean = true,
    showTouchEffects: Boolean = true,
    listenToTouch: Boolean = true,
) {
    if (listenToTouch) BackdropTouchTimer()
    val (clock, bubbleClock) = rememberSceneClocks("AntFarm")
    val animated = LocalBackdropAnimated.current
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
        fun at(x: Float, y: Float) = Offset(w * x, h * y)
        val shaft = listOf(at(.50f, .17f), at(.46f, .28f), at(.56f, .40f), at(.48f, .52f), at(.54f, .66f), at(.44f, .80f))
        val routes = listOf(
            shaft,
            shaft.take(2) + listOf(at(.28f, .33f), at(.18f, .43f)),
            shaft.take(3) + listOf(at(.74f, .45f), at(.82f, .57f)),
            shaft.take(4) + listOf(at(.26f, .60f), at(.22f, .73f)),
            shaft + listOf(at(.66f, .86f), at(.74f, .90f)),
        )
        val dug = if (light) Color(0xFF8A5E3C) else Color(0xFF0B0503)
        drawOval(dug, Offset(w * 0.5f - unit * 0.09f, ground - unit * 0.035f), Size(unit * 0.18f, unit * 0.07f))
        for (route in routes) {
            path.reset()
            route.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
            drawPath(path, dug, style = Stroke(unit * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        for (route in routes.drop(1)) drawOval(dug, route.last() - Offset(unit * 0.13f, unit * 0.085f), Size(unit * 0.26f, unit * 0.17f))
        val larder = routes[1].last()
        for (k in 0 until 7) drawOval(Color(if (k % 3 == 0) 0xFFE8B84A else 0xFF6CC24A), larder + Offset(unit * (-0.09f + 0.027f * k), unit * (0.018f + 0.02f * (k % 2))), Size(unit * 0.045f, unit * 0.032f))
        val nursery = routes[2].last()
        for (k in 0 until 9) drawOval(Color(0xFFF7EBD5), nursery + Offset(unit * (-0.085f + 0.019f * k), unit * (0.015f + 0.022f * (k % 2))), Size(unit * 0.022f, unit * 0.034f))
        val body = if (light) Color(0xFF2B1208) else Color(0xFFE0844A)
        drawAnt(routes[4].last(), 0.08f * sin(tau * t * 12f), unit * 0.13f, 0f, body, false)
        fun ramp(x: Float) = (x / 0.04f + 0.5f).coerceIn(0f, 1f)
        for (i in 0 until 15) {
            val route = routes[i % 5]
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
        daylight(light, 0.4f)
        if (tint != null) drawRect(tint.copy(alpha = 0.06f))
        if (showBubbles) drawBubbleField(AERO_BUBBLES, bubbleClock.value, animated)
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
