package com.biasnil.audioforge.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private val TURN = 2f * PI.toFloat()

/** Runs [draw] with 0..1 while an occasional visitor is on screen; [t] loops once a minute. */
private inline fun visit(t: Float, from: Float, length: Float, draw: (Float) -> Unit) {
    val p = ((t - from + 1f) % 1f) / length
    if (p < 1f) draw(p)
}

private fun DrawScope.meteor(a: Offset, b: Offset, p: Float) {
    val head = a + (b - a) * p
    val tail = head - (b - a) * 0.2f
    drawLine(Brush.linearGradient(listOf(Color.Transparent, Color.White), tail, head), tail, head, 2.5.dp.toPx(), StrokeCap.Round)
    drawCircle(Color.White, 2.dp.toPx(), head)
}

/** A hot-air balloon by day, a shooting star by night. */
internal fun DrawScope.aeroVisitors(t: Float, light: Boolean) {
    val w = size.width
    val h = size.height
    // Butterflies work the meadow by day.
    if (light) for (i in 0 until 3) {
        val at = Offset(w * (0.2f + 0.3f * i) + sin(t * TURN * (3 + i)) * w * 0.1f, h * (0.78f + 0.04f * i) + sin(t * TURN * (7 + i)) * 14.dp.toPx())
        val r = 7.dp.toPx()
        val spread = 0.35f + 0.65f * abs(sin(t * TURN * 200f + i))
        val wing = if (i == 1) Color.White else Color(0xFFFF9F1C)
        for (side in intArrayOf(-1, 1)) drawOval(wing, Offset(at.x + if (side < 0) -r * spread else 0f, at.y - r * 0.8f), Size(r * spread, r * 1.2f))
        drawLine(Color(0xFF3A2A20), at - Offset(0f, r * 0.8f), at + Offset(0f, r * 0.5f), 1.5.dp.toPx())
    }
    if (!light) visit(t, 0.08f, 0.03f) { p -> meteor(Offset(w * 0.9f, h * 0.08f), Offset(w * 0.3f, h * 0.3f), p) }
    else visit(t, 0f, 0.8f) { p ->
        val c = Offset(w * (-0.15f + 1.3f * p), h * 0.2f + sin(p * 14f) * 8.dp.toPx())
        val r = 28.dp.toPx()
        listOf(1f to Color(0xFFE8413C), 0.68f to Color(0xFFFFC93C), 0.34f to Color(0xFF3C8BE8)).forEach { (k, paint) ->
            drawOval(paint, Offset(c.x - r * k, c.y - r * 1.15f), Size(r * 2f * k, r * 2.3f))
        }
        val basket = Offset(c.x - r * 0.22f, c.y + r * 1.6f)
        drawLine(Color(0xFF5A4030), Offset(c.x - r * 0.5f, c.y + r * 0.95f), basket, 1.dp.toPx())
        drawLine(Color(0xFF5A4030), Offset(c.x + r * 0.5f, c.y + r * 0.95f), basket + Offset(r * 0.44f, 0f), 1.dp.toPx())
        drawRect(Color(0xFF8A5A30), basket, Size(r * 0.44f, r * 0.32f))
    }
}

/** A graceful articulated stag strolling smoothly across the near meadow. */
internal fun DrawScope.ecoVisitors(t: Float) = visit(t, 0.02f, 0.7f) { p ->
    val s = 23.dp.toPx()
    val bob = abs(sin(p * 96f)) * s * 0.06f
    val at = Offset(size.width * (-0.15f + 1.3f * p), size.height * 0.885f - bob)
    val coat = Color(0xFF96633B)
    val coatDark = Color(0xFF633E22)
    val coatLight = Color(0xFFD6AE82)
    val horn = Color(0xFF47321E)
    // Soft grounded shadow under hooves
    drawOval(Color(0x380B2214), Offset(at.x - s * 0.95f, size.height * 0.885f + s * 0.86f), Size(s * 1.9f, s * 0.22f))
    // Articulated two-segment walking legs (back pair darker for depth)
    for (i in 0 until 4) {
        val isBack = i < 2
        val isFar = i % 2 == 0
        val hip = Offset(at.x + (if (isBack) -0.58f else 0.54f) * s, at.y + s * 0.10f)
        val stride = sin(p * 96f + i * 1.57f)
        val knee = Offset(hip.x + stride * s * 0.20f, hip.y + s * 0.44f - maxOf(0f, stride) * s * 0.08f)
        val hoof = Offset(knee.x + stride * s * 0.14f - if (isBack) s * 0.05f else 0f, at.y + s * 0.92f - maxOf(0f, stride) * s * 0.09f)
        val legCol = if (isFar) coatDark else coat
        drawLine(legCol, hip, knee, s * 0.15f, StrokeCap.Round)
        drawLine(legCol, knee, hoof, s * 0.11f, StrokeCap.Round)
        drawCircle(Color(0xFF2B1C10), s * 0.065f, hoof)
    }
    // Sculpted torso with warm top shading & lighter belly
    val torso = Path().apply {
        moveTo(at.x - s * 0.82f, at.y - s * 0.06f)
        cubicTo(at.x - s * 0.65f, at.y - s * 0.44f, at.x + s * 0.35f, at.y - s * 0.42f, at.x + s * 0.72f, at.y - s * 0.26f)
        cubicTo(at.x + s * 0.90f, at.y - s * 0.04f, at.x + s * 0.84f, at.y + s * 0.28f, at.x + s * 0.45f, at.y + s * 0.30f)
        cubicTo(at.x + s * 0.05f, at.y + s * 0.34f, at.x - s * 0.56f, at.y + s * 0.28f, at.x - s * 0.82f, at.y + s * 0.08f)
        close()
    }
    drawPath(torso, Brush.verticalGradient(listOf(coat, coatDark), at.y - s * 0.42f, at.y + s * 0.34f))
    drawOval(coatLight.copy(alpha = 0.55f), Offset(at.x - s * 0.52f, at.y + s * 0.10f), Size(s * 1.02f, s * 0.18f))
    // Curved neck & gentle head nod
    val headDip = sin(p * 48f) * s * 0.08f
    val head = at + Offset(s * 1.08f, -s * 0.84f + headDip)
    val neck = Path().apply {
        moveTo(at.x + s * 0.50f, at.y - s * 0.24f)
        quadraticBezierTo(at.x + s * 0.76f, at.y - s * 0.62f, head.x - s * 0.04f, head.y - s * 0.10f)
        lineTo(head.x + s * 0.12f, head.y + s * 0.14f)
        quadraticBezierTo(at.x + s * 0.86f, at.y - s * 0.20f, at.x + s * 0.68f, at.y + s * 0.12f)
        close()
    }
    drawPath(neck, coat)
    // Tapered muzzle & ears
    drawOval(coat, head + Offset(-s * 0.16f, -s * 0.18f), Size(s * 0.52f, s * 0.28f))
    drawOval(coatLight.copy(alpha = 0.72f), head + Offset(s * 0.14f, -s * 0.06f), Size(s * 0.24f, s * 0.14f))
    drawCircle(Color(0xFF1F1610), s * 0.055f, head + Offset(s * 0.34f, -s * 0.02f))
    drawCircle(Color(0xFF14100C), s * 0.045f, head + Offset(s * 0.08f, -s * 0.07f))
    drawOval(coatDark, head + Offset(-s * 0.24f, -s * 0.34f), Size(s * 0.18f, s * 0.24f))
    // Branching antlers
    for (side in listOf(-0.18f, 0.16f)) {
        val baseA = head + Offset(0f, -s * 0.14f)
        val tipA = head + Offset(side * s * 1.4f, -s * 0.72f)
        drawLine(horn, baseA, tipA, s * 0.068f, StrokeCap.Round)
        drawLine(horn, head + Offset(side * s * 0.7f, -s * 0.42f), head + Offset(side * s * 1.6f + s * 0.14f, -s * 0.52f), s * 0.048f, StrokeCap.Round)
        drawLine(horn, head + Offset(side * s * 0.9f, -s * 0.54f), head + Offset(side * s * 0.8f - s * 0.10f, -s * 0.74f), s * 0.042f, StrokeCap.Round)
    }
    // Tail with gentle flick
    val wag = sin(p * 120f) * s * 0.06f
    drawOval(Color(0xFFF4ECDE), at + Offset(-s * 0.92f, -s * 0.10f + wag), Size(s * 0.22f, s * 0.16f))
}

/** A distant whale, then a sea turtle paddling past. */
internal fun DrawScope.aquaVisitors(t: Float) {
    val w = size.width
    val h = size.height
    // A crab scuttles sideways over the sand.
    val crab = Offset(w * (0.5f + 0.35f * sin(t * TURN * 3f)), h * 0.93f)
    val u = 9.dp.toPx()
    for (k in -3..3) if (k != 0) drawLine(Color(0xFFB8432E), crab, crab + Offset(k * u * 0.55f, u * 0.8f + sin(t * TURN * 120f + k) * u * 0.2f), u * 0.18f, StrokeCap.Round)
    drawOval(Color(0xFFE0603F), crab - Offset(u, u * 0.6f), Size(u * 2f, u * 1.2f))
    for (side in intArrayOf(-1, 1)) {
        drawCircle(Color(0xFFE0603F), u * 0.4f, crab + Offset(side * u * 1.3f, -u * 0.6f))
        drawCircle(Color.Black, u * 0.13f, crab + Offset(side * u * 0.35f, -u * 0.6f))
    }
    visit(t, 0.5f, 0.5f) { p ->
        val s = w * 0.24f
        val at = Offset(w * (-0.4f + 1.8f * p), h * 0.36f)
        val shade = Color(0x55042254)
        drawOval(shade, at + Offset(-s, -s * 0.28f), Size(s * 2f, s * 0.56f))
        val fluke = Path().apply {
            moveTo(at.x - s * 0.97f, at.y)
            lineTo(at.x - s * 1.6f, at.y - s * 0.3f)
            lineTo(at.x - s * 1.4f, at.y + s * 0.06f)
            close()
        }
        drawPath(fluke, shade)
    }
    visit(t, 0.05f, 0.6f) { p ->
        val s = 26.dp.toPx()
        val at = Offset(w * (-0.2f + 1.4f * p), h * (0.52f - 0.08f * p))
        val beat = sin(t * TURN * 30f)
        val skin = Color(0xFF6BA862)
        rotate(-20f + beat * 25f, at + Offset(s * 0.4f, 0f)) { drawOval(skin, at + Offset(s * 0.2f, 0f), Size(s * 0.36f, s)) }
        rotate(30f - beat * 15f, at + Offset(-s * 0.6f, 0f)) { drawOval(skin, at + Offset(-s * 0.75f, 0f), Size(s * 0.26f, s * 0.6f)) }
        drawCircle(skin, s * 0.24f, at + Offset(s, -s * 0.08f))
        drawOval(Color(0xFF3F6B3A), at + Offset(-s * 0.85f, -s * 0.5f), Size(s * 1.7f, s * 0.9f))
        for (k in -1..1) drawOval(Color(0x77C9D68A), at + Offset(k * s * 0.45f - s * 0.2f, -s * 0.34f), Size(s * 0.4f, s * 0.34f))
        drawCircle(Color.Black, s * 0.05f, at + Offset(s * 1.08f, -s * 0.13f))
    }
}

/** A drifting astronaut, a saucer with its beam, and a comet. */
internal fun DrawScope.cosmosVisitors(t: Float) {
    val w = size.width
    val h = size.height
    val at = Offset(w * (0.2f + 0.08f * sin(t * TURN * 2f)), h * (0.6f + 0.04f * cos(t * TURN * 3f)))
    rotate(sin(t * TURN * 2f) * 35f, at) {
        val s = 17.dp.toPx()
        val suit = Color(0xFFE8ECF4)
        for (side in intArrayOf(-1, 1)) {
            drawLine(suit, at + Offset(side * s * 0.3f, s * 0.4f), at + Offset(side * s * 0.6f, s * 1.3f), s * 0.34f, StrokeCap.Round)
            drawLine(suit, at + Offset(side * s * 0.3f, -s * 0.2f), at + Offset(side * s * 1.1f, side * s * 0.3f), s * 0.3f, StrokeCap.Round)
        }
        drawRoundRect(suit, at + Offset(-s * 0.5f, -s * 0.45f), Size(s, s * 1.1f), CornerRadius(s * 0.3f, s * 0.3f))
        drawCircle(suit, s * 0.52f, at + Offset(0f, -s * 0.8f))
        drawOval(Color(0xFF2B4C8C), at + Offset(-s * 0.34f, -s * 1.08f), Size(s * 0.68f, s * 0.52f))
    }
    visit(t, 0.15f, 0.3f) { p ->
        val u = Offset(w * (-0.2f + 1.4f * p), h * (0.16f + 0.04f * sin(p * 18f)))
        val s = 24.dp.toPx()
        val beam = Path().apply {
            moveTo(u.x - s * 0.3f, u.y)
            lineTo(u.x - s, u.y + s * 3f)
            lineTo(u.x + s, u.y + s * 3f)
            lineTo(u.x + s * 0.3f, u.y)
            close()
        }
        drawPath(beam, Color(0x2A7FFFD4))
        drawOval(Color(0xFF7FE8FF), u + Offset(-s * 0.45f, -s * 0.5f), Size(s * 0.9f, s * 0.6f))
        drawOval(Color(0xFFB9C4D6), u + Offset(-s, -s * 0.2f), Size(s * 2f, s * 0.5f))
        for (k in -2..2) drawCircle(if (abs(k + (t * 240f).toInt()) % 2 == 0) Color(0xFFFFE16B) else Color(0xFFFF6BD0), s * 0.08f, u + Offset(k * s * 0.36f, s * 0.08f))
    }
    visit(t, 0.65f, 0.15f) { p -> meteor(Offset(w * 1.1f, h * 0.3f), Offset(-w * 0.1f, h * 0.55f), p) }
}

/** A skyline on the horizon and a sports car cruising the neon road. */
internal fun DrawScope.synthSkyline(horizon: Float, light: Boolean) {
    val w = size.width
    val h = size.height
    for (i in 0 until 26) {
        val x = w * i / 26f
        val wide = w / 30f
        val tall = h * (0.012f + 0.006f * ((i * 17) % 7)) * (0.35f + abs(i - 12.5f) / 12.5f)
        drawRect(if (light) Color(0xFF7A4E9E) else Color(0xFF14052E), Offset(x, horizon - tall), Size(wide, tall))
        var floor = 0
        while ((floor + 1) * 6.dp.toPx() < tall) {
            drawRect(Color(0xFFFFD36B).copy(alpha = if ((i + floor) % 3 == 0) 0.9f else 0.15f), Offset(x + wide * 0.3f, horizon - (floor + 1) * 6.dp.toPx()), Size(wide * 0.4f, 2.dp.toPx()))
            floor++
        }
    }
}

internal fun DrawScope.synthDrive(t: Float) {
    val w = size.width
    val h = size.height
    val cx = w * 0.5f + sin(t * TURN * 4f) * w * 0.12f
    val cy = h * 0.84f
    val s = 46.dp.toPx()
    val soft = CornerRadius(s * 0.14f, s * 0.14f)
    drawOval(Color(0x66000000), Offset(cx - s * 1.15f, cy + s * 0.3f), Size(s * 2.3f, s * 0.35f))
    for (side in intArrayOf(-1, 1)) drawRoundRect(Color(0xFF0B0616), Offset(cx + side * s * 0.78f - s * 0.17f, cy + s * 0.15f), Size(s * 0.34f, s * 0.36f), soft)
    val cabin = Path().apply {
        moveTo(cx - s * 0.72f, cy - s * 0.1f)
        lineTo(cx - s * 0.45f, cy - s * 0.52f)
        lineTo(cx + s * 0.45f, cy - s * 0.52f)
        lineTo(cx + s * 0.72f, cy - s * 0.1f)
        close()
    }
    drawPath(cabin, Color(0xFF2A0F4A))
    drawRoundRect(Color(0xFFD2247E), Offset(cx - s, cy - s * 0.12f), Size(s * 2f, s * 0.48f), soft)
    for (side in intArrayOf(-1, 1)) {
        drawCircle(Color(0x55FF2A4D), s * 0.32f, Offset(cx + side * s * 0.6f, cy + s * 0.08f))
        drawRect(Color(0xFFFF5070), Offset(cx + side * s * 0.6f - s * 0.22f, cy + s * 0.04f), Size(s * 0.44f, s * 0.09f))
    }
    visit(t, 0.4f, 0.035f) { p -> meteor(Offset(w * 0.1f, h * 0.06f), Offset(w * 0.75f, h * 0.24f), p) }
}

/** Flying traffic with light trails, and an airship sweeping a searchlight. */
internal fun DrawScope.darkAeroTraffic(t: Float) {
    val w = size.width
    val h = size.height
    for (i in 0 until 4) {
        val way = if (i % 2 == 0) 1f else -1f
        val p = (t * (3 + i) + i * 0.27f) % 1f
        val at = Offset(w * (0.5f + way * (p - 0.5f) * 1.5f), h * (0.57f + i * 0.045f))
        val tail = at - Offset(way * 80.dp.toPx(), 0f)
        val paint = if (i % 2 == 0) Color(0xFF4FD8FF) else Color(0xFFD07CFF)
        drawLine(Brush.linearGradient(listOf(Color.Transparent, paint), tail, at), tail, at, 3.dp.toPx(), StrokeCap.Round)
        drawRoundRect(Color(0xFFE6F4FF), at - Offset(8.dp.toPx(), 3.dp.toPx()), Size(16.dp.toPx(), 6.dp.toPx()), CornerRadius(3.dp.toPx(), 3.dp.toPx()))
    }
    val c = Offset(w * (1.25f - 1.5f * t), h * 0.13f)
    val s = 46.dp.toPx()
    val sweep = sin(t * TURN * 9f) * w * 0.25f
    val beam = Path().apply {
        moveTo(c.x, c.y + s * 0.4f)
        lineTo(c.x + sweep - s * 0.8f, h * 0.55f)
        lineTo(c.x + sweep + s * 0.8f, h * 0.55f)
        close()
    }
    drawPath(beam, Color(0x149FD8FF))
    drawOval(Color(0xFF56678F), c + Offset(s * 0.65f, -s * 0.42f), Size(s * 0.4f, s * 0.84f))
    drawOval(Color(0xFF3D4C73), c + Offset(-s, -s * 0.34f), Size(s * 2f, s * 0.68f))
    drawRect(Color(0xFF9FE8FF), c + Offset(-s * 0.55f, -s * 0.03f), Size(s * 1.1f, s * 0.07f))
    drawRoundRect(Color(0xFF2A3554), c + Offset(-s * 0.25f, s * 0.3f), Size(s * 0.5f, s * 0.16f), CornerRadius(s * 0.06f, s * 0.06f))
}

/** Koi circle below the stones while a dragonfly darts from spot to spot. */
internal fun DrawScope.zenVisitors(t: Float) {
    val w = size.width
    val h = size.height
    val rx = 100.dp.toPx()
    val ry = 24.dp.toPx()
    val pond = Offset(w * 0.45f, h * 0.875f)
    drawOval(Color(0x662C8C9A), pond - Offset(rx * 1.35f, ry * 1.5f), Size(rx * 2.7f, ry * 3f))
    fun stones() {
        var sitting = pond.y
        listOf(30, 23, 16, 10).forEachIndexed { k, stone ->
            val rw = stone.dp.toPx()
            val rh = rw * 0.5f
            val top = Offset(pond.x - rw + (k % 2) * 3.dp.toPx(), sitting - rh)
            drawOval(Color(0xFF4A5A52), top, Size(rw * 2f, rh))
            drawOval(Color(0x66D8E8DC), top + Offset(rw * 0.35f, rh * 0.1f), Size(rw * 0.9f, rh * 0.35f))
            sitting -= rh * 0.86f
        }
    }
    for (pass in 0..1) for (i in 0..2) {
        val a = t * TURN * 5f + (i % 2) * PI.toFloat()
        if (i == 2) {
            if (pass == 0) stones()
            continue
        }
        if ((sin(a) < 0f) != (pass == 0)) continue
        val at = pond + Offset(cos(a) * rx, sin(a) * ry)
        val s = 18.dp.toPx()
        rotate(atan2(cos(a) * ry, -sin(a) * rx) * 180f / PI.toFloat(), at) {
            val wag = sin(t * TURN * 90f + i * 2f) * s * 0.2f
            val body = if (i == 0) Color(0xFFF26B1D) else Color(0xFFF6F1E8)
            val fin = Path().apply {
                moveTo(at.x - s * 0.8f, at.y)
                lineTo(at.x - s * 1.5f, at.y - s * 0.35f + wag)
                lineTo(at.x - s * 1.5f, at.y + s * 0.35f + wag)
                close()
            }
            drawPath(fin, body.copy(alpha = 0.75f))
            drawOval(body, at + Offset(-s, -s * 0.3f), Size(s * 2f, s * 0.6f))
            drawOval(if (i == 0) Color(0xFFFFF3E0) else Color(0xFFE5482A), at + Offset(-s * 0.3f, -s * 0.24f), Size(s * 0.7f, s * 0.36f))
            drawCircle(Color.Black, s * 0.07f, at + Offset(s * 0.68f, -s * 0.1f))
            drawCircle(Color.Black, s * 0.07f, at + Offset(s * 0.68f, s * 0.1f))
        }
    }
    fun spot(i: Int) = Offset(w * (0.15f + 0.7f * ((i * 0.618f) % 1f)), h * (0.25f + 0.35f * ((i * 0.377f) % 1f)))
    val hop = (t * 24f).toInt()
    val from = spot(hop % 24)
    val dest = spot((hop + 1) % 24)
    val at = from + (dest - from) * minOf(1f, (t * 24f - hop) * 3f)
    val s = 13.dp.toPx()
    val flutter = 0.7f + 0.3f * abs(sin(t * TURN * 500f))
    rotate(atan2(dest.y - from.y, dest.x - from.x) * 180f / PI.toFloat(), at) {
        for (side in intArrayOf(-1, 1)) for (k in 0..1) {
            drawOval(Color(0x88E8FFFF), at + Offset(-s * 0.2f - k * s * 0.35f, if (side < 0) -s * flutter else 0f), Size(s * 0.32f, s * flutter))
        }
        drawLine(Color(0xFF1C8C8C), at + Offset(-s * 1.1f, 0f), at + Offset(s * 0.4f, 0f), s * 0.16f, StrokeCap.Round)
        drawCircle(Color(0xFF12605E), s * 0.17f, at + Offset(s * 0.5f, 0f))
    }
}
