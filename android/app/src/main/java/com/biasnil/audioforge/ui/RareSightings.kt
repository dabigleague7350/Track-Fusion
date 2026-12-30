package com.biasnil.audioforge.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val FULL = 2f * PI.toFloat()
private var lastT = 0f
private var lap = 0

/** Counts passes of the one-minute clock, so some sightings stay uncommon. */
private fun lapOf(t: Float): Int {
    if (t < lastT - 0.5f) lap++
    lastT = t
    return lap
}

private fun during(t: Float, from: Float, length: Float): Float = ((t - from) / length).let { if (it in 0f..1f) it else -1f }

private fun DrawScope.blob(c: Color, x: Float, y: Float, rx: Float, ry: Float) = drawOval(c, Offset(x - rx, y - ry), Size(rx * 2f, ry * 2f))

private fun DrawScope.tri(c: Color, ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float) =
    drawPath(Path().apply { moveTo(ax, ay); lineTo(bx, by); lineTo(cx, cy); close() }, c)

/** A shark scatters a shoal; now and then a yellow submarine passes. */
internal fun DrawScope.aquaRare(t: Float) {
    val n = lapOf(t)
    val w = size.width
    val h = size.height
    val d = 1.dp.toPx()
    var p = during(t, 0.7f, 0.25f)
    if (p >= 0f) {
        val x = w * (1.3f - 1.8f * p)
        val y = h * 0.68f
        val panic = 1f - abs(p - 0.5f) * 2f
        val gold = Color(0xFFFFD23F)
        for (i in 0 until 9) {
            val fx = x - (60 + i * 7 % 30) * d - panic * 30f * d
            val fy = y + (i - 4) * (6f + 14f * panic) * d
            blob(gold, fx, fy, 6f * d, 3f * d)
            tri(gold, fx + 4f * d, fy, fx + 10f * d, fy - 4f * d, fx + 10f * d, fy + 4f * d)
        }
        val grey = Color(0xFF6E8FA8)
        val wag = sin(t * FULL * 90f) * 7f * d
        blob(grey, x, y, 42f * d, 13f * d)
        tri(grey, x - 4f * d, y - 10f * d, x + 14f * d, y - 30f * d, x + 16f * d, y - 9f * d)
        tri(grey, x + 36f * d, y, x + 62f * d, y - 18f * d + wag, x + 54f * d, y + 10f * d + wag)
        blob(Color.White, x - 14f * d, y + 6f * d, 22f * d, 5f * d)
        blob(Color.Black, x - 30f * d, y - 3f * d, 2f * d, 2f * d)
    }
    p = during(t, 0.2f, 0.45f)
    if (n % 3 == 1 && p >= 0f) {
        val x = w * (-0.25f + 1.5f * p)
        val y = h * 0.24f + sin(p * 20f) * 6f * d
        val hull = Color(0xFFFFC93C)
        blob(hull, x, y, 34f * d, 16f * d)
        drawRoundRect(hull, Offset(x - 8f * d, y - 27f * d), Size(18f * d, 16f * d), CornerRadius(4f * d, 4f * d))
        drawLine(hull, Offset(x + 2f * d, y - 27f * d), Offset(x + 2f * d, y - 38f * d), 3f * d)
        for (k in -1..1) blob(Color(0xFFBDF3FF), x + k * 14f * d, y, 5f * d, 5f * d)
        for (i in 0 until 6) {
            val q = (t * 60f + i / 6f) % 1f
            drawCircle(Color(0x99FFFFFF), (1.5f + 2.5f * q) * d, Offset(x - (38f + 40f * q) * d, y - 30f * q * d))
        }
    }
}

/** A fox chases a rabbit by day; at night the meadow trades wildlife cameos for fireflies. */
internal fun DrawScope.ecoRare(t: Float) {
    val n = lapOf(t)
    val w = size.width
    val h = size.height
    val d = 1.dp.toPx()

    // Night-only life: quiet amber fireflies rise between the trees instead of daytime animals/UFOs.
    if (isNightPhase()) {
        for (i in 0 until 11) {
            val drift = (t * FULL * (0.018f + (i % 4) * 0.003f) + i * 0.137f) % 1f
            val x = w * (0.06f + ((i * 37) % 87) / 100f) + sin(t * 5f + i * 1.7f) * 10f * d
            val y = h * (0.48f + ((i * 19) % 35) / 100f) - drift * h * 0.12f
            val pulse = (0.5f + 0.5f * sin(t * FULL * 0.8f + i * 2.1f)).coerceIn(0f, 1f)
            val glow = Color(0xFFFFE7A0).copy(alpha = 0.10f + pulse * 0.20f)
            drawCircle(
                Brush.radialGradient(listOf(glow, Color.Transparent), center = Offset(x, y), radius = (8f + pulse * 5f) * d),
                radius = (8f + pulse * 5f) * d,
                center = Offset(x, y),
            )
            drawCircle(Color(0xFFFFF2BF).copy(alpha = 0.35f + pulse * 0.62f), (1.1f + pulse * 0.75f) * d, Offset(x, y))
        }
        return
    }

    // Fox and rabbit stay on the near meadow. Their shadows anchor them to the grass.
    val p = during(t, 0.72f, 0.25f)
    if (p >= 0f) {
        val x = w * (-0.15f + 1.5f * p)
        val groundY = h * 0.885f
        val hop = abs(sin(t * FULL * 26f + 1.2f))
        val rx = x + 76f * d
        val ry = groundY - hop * 16f * d - 6f * d
        val fur = Color(0xFFE8E0D4)
        blob(Color(0x330B2214), rx, groundY + 4f * d, (9f - hop * 2.5f) * d, 2.5f * d)
        blob(fur, rx, ry, 9.5f * d, 6f * d)
        blob(Color.White, rx - 9f * d, ry - d, 3.2f * d, 3.2f * d)
        blob(fur, rx + 7.5f * d, ry - 4.5f * d, 5.2f * d, 4.8f * d)
        drawLine(fur, Offset(rx + 6f * d, ry - 7f * d), Offset(rx + 2f * d, ry - 17f * d), 3f * d, StrokeCap.Round)
        drawLine(fur, Offset(rx + 9f * d, ry - 7f * d), Offset(rx + 7f * d, ry - 16f * d), 2.8f * d, StrokeCap.Round)
        blob(Color(0xFF1F1612), rx + 10f * d, ry - 5f * d, 1.1f * d, 1.1f * d)

        val fHop = abs(sin(t * FULL * 26f))
        val y = groundY - fHop * 10f * d - 8f * d
        val fox = Color(0xFFD96926)
        val foxDark = Color(0xFF6B3214)
        blob(Color(0x330B2214), x, groundY + 5f * d, (17f - fHop * 3f) * d, 3.2f * d)
        val tailWag = sin(t * FULL * 38f) * 4.5f * d
        val tail = Path().apply {
            moveTo(x - 11f * d, y - 2f * d)
            quadraticBezierTo(x - 26f * d, y - 14f * d + tailWag, x - 39f * d, y - 7f * d + tailWag)
            quadraticBezierTo(x - 25f * d, y + 6f * d + tailWag * 0.5f, x - 11f * d, y + 4f * d)
            close()
        }
        drawPath(tail, fox)
        blob(Color(0xFFFBF7F0), x - 35f * d, y - 6f * d + tailWag, 4.5f * d, 3.4f * d)
        val stride = sin(t * FULL * 26f) * 7f * d
        drawLine(foxDark, Offset(x - 10f * d, y + 4f * d), Offset(x - 14f * d - stride, y + 13f * d), 3.2f * d, StrokeCap.Round)
        drawLine(foxDark, Offset(x + 10f * d, y + 4f * d), Offset(x + 14f * d + stride, y + 13f * d), 3.2f * d, StrokeCap.Round)
        blob(fox, x, y, 16f * d, 7.5f * d)
        blob(Color(0xFFF5EBDC).copy(alpha = 0.65f), x + 2f * d, y + 3.5f * d, 10f * d, 3f * d)
        blob(fox, x + 15.5f * d, y - 6.5f * d, 7.8f * d, 5.6f * d)
        tri(fox, x + 11f * d, y - 10f * d, x + 14.5f * d, y - 20f * d, x + 19f * d, y - 10f * d)
        tri(Color(0xFF331B0E), x + 13.5f * d, y - 12f * d, x + 14.5f * d, y - 17f * d, x + 17f * d, y - 12f * d)
        blob(Color(0xFF1F1612), x + 21.5f * d, y - 6f * d, 1.5f * d, 1.5f * d)
    }

    // A separate distant-hill cameo: the sheep and saucer never share the same x/y, so the
    // tractor beam cannot run through the animal or the foreground stag.
    val cameo = during(t, 0.52f, 0.30f)
    if (n % 3 == 1 && cameo >= 0f) {
        val sheepX = w * 0.28f
        val sheepY = h * 0.724f
        blob(Color(0x330B2214), sheepX, sheepY + 9f * d, 12f * d, 2.3f * d)
        for (leg in -1..1) {
            val lx = sheepX + leg * 5f * d
            drawLine(Color(0xFF554B43), Offset(lx, sheepY + 2f * d), Offset(lx - 1f * d, sheepY + 10f * d), 1.8f * d, StrokeCap.Round)
        }
        blob(Color(0xFFF4F0E8), sheepX, sheepY - 2f * d, 12f * d, 7f * d)
        for (k in -2..2) blob(Color(0xFFFFFEFA), sheepX + k * 4.3f * d, sheepY - 6f * d, 4.2f * d, 4.3f * d)
        blob(Color(0xFFB7A99A), sheepX + 12f * d, sheepY - 5f * d, 5.4f * d, 4.5f * d)
        blob(Color(0xFF3B322B), sheepX + 14f * d, sheepY - 6f * d, 1.1f * d, 1.1f * d)

        val flyX = w * (1.08f - cameo * 1.35f)
        val flyY = h * (0.30f + sin(cameo * PI.toFloat()) * 0.035f)
        val beamEnd = h * 0.61f
        if (cameo in 0.16f..0.82f) {
            val beam = Path().apply {
                moveTo(flyX - 9f * d, flyY + 4f * d)
                lineTo(flyX - 31f * d, beamEnd)
                lineTo(flyX + 31f * d, beamEnd)
                lineTo(flyX + 9f * d, flyY + 4f * d)
                close()
            }
            drawPath(beam, Brush.verticalGradient(listOf(Color(0x487BFFE7), Color(0x127BFFE7), Color.Transparent), startY = flyY, endY = beamEnd))
        }
        blob(Color(0xFF8BEFFF), flyX, flyY - 5.5f * d, 11f * d, 7f * d)
        blob(Color(0xFFC8D6E8), flyX, flyY, 25f * d, 6f * d)
        drawArc(Color.White.copy(alpha = 0.60f), 185f, 170f, false, Offset(flyX - 15f * d, flyY - 5.5f * d), Size(30f * d, 11f * d), style = Stroke(1.2f * d))
        for (k in -2..2) blob(Color(0xFFFFE57F), flyX + k * 9.5f * d, flyY + d, 1.8f * d, 1.8f * d)
    }
}

/** Something surfaces in the lake. */
internal fun DrawScope.auroraRare(t: Float) {
    val n = lapOf(t)
    val p = during(t, 0.35f, 0.4f)
    if (n % 3 != 0 || p < 0f) return
    val d = 1.dp.toPx()
    val rise = sin(p * PI.toFloat()).coerceAtLeast(0f)
    val x = size.width * (0.3f + 0.4f * p)
    val water = size.height * 0.86f
    val y = water + (1f - rise) * 70f * d
    val skin = Color(0xFF2F6F66)
    clipRect(bottom = water) {
        val neck = Path().apply {
            moveTo(x - 6f * d, y)
            quadraticBezierTo(x - 2f * d, y - 40f * d, x + 14f * d, y - 54f * d)
            lineTo(x + 22f * d, y - 46f * d)
            quadraticBezierTo(x + 9f * d, y - 34f * d, x + 12f * d, y)
            close()
        }
        drawPath(neck, skin)
        blob(skin, x + 22f * d, y - 52f * d, 12f * d, 7f * d)
        blob(Color(0xFFFFE16B), x + 27f * d, y - 54f * d, 2f * d, 2f * d)
        for (k in 1..2) blob(skin, x - k * 30f * d, water + (1f - rise) * 20f * d, 13f * d, 12f * d)
    }
    for (k in 1..3) drawOval(Color.White.copy(alpha = 0.3f * rise / k), Offset(x - 40f * k * d, water - 3f * k * d), Size(80f * k * d, 6f * k * d), style = Stroke(d))
}

/** A little red plane skywrites a heart. */
internal fun DrawScope.aeroRare(t: Float, light: Boolean) {
    val n = lapOf(t)
    val p = during(t, 0.25f, 0.6f)
    if (!light || n % 3 != 0 || p < 0f) return
    val d = 1.dp.toPx()
    val c = Offset(size.width * 0.58f, size.height * 0.36f)
    val s = 4f * d
    fun heart(u: Float): Offset {
        val a = u * FULL
        val sn = sin(a)
        return Offset(c.x + 16f * sn * sn * sn * s, c.y - (13f * cos(a) - 5f * cos(2f * a) - 2f * cos(3f * a) - cos(4f * a)) * s)
    }
    val done = (p / 0.7f).coerceAtMost(1f)
    val fade = if (p > 0.7f) (1f - p) / 0.3f else 1f
    val trail = Path().apply {
        moveTo(heart(0f).x, heart(0f).y)
        for (i in 1..(done * 60f).toInt()) lineTo(heart(i / 60f).x, heart(i / 60f).y)
    }
    drawPath(trail, Color.White.copy(alpha = 0.85f * fade), style = Stroke(5f * d, cap = StrokeCap.Round))
    if (done < 1f) {
        val tip = heart(done)
        blob(Color(0xFFE8413C), tip.x, tip.y, 9f * d, 4f * d)
        drawLine(Color(0xFFE8413C), Offset(tip.x, tip.y - 10f * d), Offset(tip.x, tip.y + 10f * d), 3f * d, StrokeCap.Round)
    }
}

/** A star whale swims the void. */
internal fun DrawScope.cosmosRare(t: Float) {
    val n = lapOf(t)
    val p = during(t, 0.3f, 0.6f)
    if (n % 3 != 0 || p < 0f) return
    val d = 1.dp.toPx()
    val x = size.width * (1.4f - 1.9f * p)
    val y = size.height * 0.42f + sin(p * 9f) * 18f * d
    val wag = sin(p * 40f) * 8f * d
    val hide = Color(0x886FB7FF)
    blob(hide, x, y, 80f * d, 26f * d)
    tri(hide, x + 78f * d, y, x + 124f * d, y - 30f * d + wag, x + 116f * d, y + 18f * d + wag)
    blob(Color(0x55FFFFFF), x - 20f * d, y + 13f * d, 46f * d, 8f * d)
    blob(Color.White, x - 55f * d, y - 4f * d, 3f * d, 3f * d)
    for (i in 0 until 14) drawCircle(Color.White.copy(alpha = 1f - i / 15f), 1.6f * d, Offset(x + (130f + i * 9f) * d, y + sin(i * 2.1f + p * 40f) * 20f * d))
}

/** Fireworks over the night city. */
internal fun DrawScope.darkAeroRare(t: Float) {
    if (lapOf(t) % 2 != 0) return
    val d = 1.dp.toPx()
    for (k in 0 until 4) {
        val p = during(t, 0.4f + k * 0.05f, 0.09f)
        if (p < 0f) continue
        val c = Offset(size.width * (0.2f + 0.2f * k), size.height * (0.28f + 0.1f * (k % 2)))
        val paint = listOf(Color(0xFF4FD8FF), Color(0xFFFF6BD0), Color(0xFFFFE16B), Color(0xFF8CFF9E))[k].copy(alpha = 1f - p)
        val r = (20f + 80f * p) * d
        val drop = Offset(0f, p * p * 40f * d)
        for (i in 0 until 24) {
            val ray = Offset(cos(i / 24f * FULL), sin(i / 24f * FULL))
            drawLine(paint, c + ray * (r * 0.7f) + drop, c + ray * r + drop, 2f * d, StrokeCap.Round)
        }
    }
}

/** A red panda peeks out from the bamboo. */
internal fun DrawScope.zenRare(t: Float) {
    val n = lapOf(t)
    val p = during(t, 0.15f, 0.3f)
    if (n % 2 != 0 || p < 0f) return
    val d = 1.dp.toPx()
    val x = size.width + (30f - 72f * (sin(p * PI.toFloat()) * 2f).coerceIn(0f, 1f)) * d
    val y = size.height * 0.64f
    val fur = Color(0xFFC4561C)
    for (side in intArrayOf(-1, 1)) {
        tri(Color.White, x + side * 25f * d, y - 4f * d, x + side * 22f * d, y - 30f * d, x + side * 6f * d, y - 19f * d)
        tri(fur, x + side * 21f * d, y - 7f * d, x + side * 19f * d, y - 23f * d, x + side * 9f * d, y - 17f * d)
    }
    blob(fur, x, y, 26f * d, 22f * d)
    for (side in intArrayOf(-1, 1)) {
        blob(Color.White, x + side * 13f * d, y + 6f * d, 9f * d, 8f * d)
        blob(Color.White, x + side * 9f * d, y - 11f * d, 5f * d, 3f * d)
        blob(Color.Black, x + side * 9f * d, y - 3f * d, 3f * d, if ((t * 90f) % 1f < 0.06f) d else 3f * d)
    }
    blob(Color.White, x, y + 10f * d, 9f * d, 7f * d)
    blob(Color.Black, x, y + 6f * d, 3f * d, 2f * d)
}
