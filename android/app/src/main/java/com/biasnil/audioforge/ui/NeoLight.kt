package com.biasnil.audioforge.ui

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Ray tracing, the lighting option (it began life as "Neo light" and was recoded from scratch).
 *
 * A light source shines into the room and the scene is lit from it the way a ray tracer would light it, on a
 * phone's budget. The light holds still, so the pass is painted only once:
 *
 *  - **Volumetric rays**: shafts fan out from the light and shimmer through the haze.
 *  - **Specular reflections**: dozens of tiny glass facets, each with its own surface normal, catch the light with
 *    a real Blinn-Phong highlight, so glints flash exactly where the light, the facet and the eye line up and
 *    scatter across the screen.
 *  - **Lens flare**: bloom, an anamorphic streak and prism-coloured ghosts along the optical axis.
 *  - **Bounce light**: the accent colour leaks in from the screen's edges, stronger on the side the light is on.
 *  - **Glass-floor reflection**: the light's mirror image in rippling water at the bottom of the screen.
 *  - **Ambient occlusion**: a soft darkening of the corners that gives the light something to push against.
 *
 * It only ever adds light with a Screen blend (plus a very faint corner shadow), so every look keeps its own colours
 * and text stays readable. Quality (Low ... Ultra) chooses how many rays, facets and ghosts are traced. Android 13+
 * runs the same model in one AGSL shader; Android 10 to 12 draw it on the canvas, and so does any phone whose driver
 * rejects the shader. Nothing here is needed for the app to work.
 */
@Composable
fun NeoLightOverlay(light: Boolean, accent: Color, strength: Float, modifier: Modifier = Modifier, quality: Int = 1) {
    if (strength <= 0.01f) return
    // Android 13+: the real ray tracer. Older phones (or a driver that refuses it) keep the simple light below.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val tracer = remember { runCatching { android.graphics.RuntimeShader(RAY_TRACER_PROGRAM) }.getOrNull() }
        if (tracer != null) {
            RayTracedScene(tracer, light, accent, strength, quality, modifier.fillMaxSize())
            return
        }
    }
    // The light grows on a curve, and a light window needs a little more of it to show at all.
    val s = strength.coerceIn(0f, 1f)
    val lit = (s * s * 0.44f * (if (light) 0.90f else 1f)).coerceAtMost(0.55f)
    val path = remember { Path() }
    // The light holds still, so it is painted once and that picture is reused. Moving it meant repainting dozens
    // of screen-sized gradients many times a second, which was a large part of the interface lag.
    Canvas(modifier.fillMaxSize().cachedLayer()) {
        val time = 0f
        val w = size.width
        val h = size.height
        val source = rayLightPosition(w, h)
        // This full-resolution Canvas path is the compatibility fallback (not the downsampled AGSL
        // shader). Keep its cost bounded on older GPUs; Android 13+ devices using the shader still
        // receive the selected Ultra quality.
        val fallbackQuality = quality.coerceIn(0, 2)
        drawRayTracedLight(w, h, time, source, accent, light, lit, fallbackQuality, path)
    }
}

/** Where the light is: high up and a little right of centre. */
private fun rayLightPosition(w: Float, h: Float): Offset =
    Offset(x = w * 0.78f, y = -h * 0.06f)

/** A tiny glass facet: where it is, which way it faces (a unit normal) and how big its flare is. */
private class Glint(val x: Float, val y: Float, val nx: Float, val ny: Float, val nz: Float, val size: Float, val warm: Boolean)

private val GLINTS: List<Glint> = run {
    val random = Random(7)
    List(72) {
        val tx = (random.nextFloat() - 0.5f) * 1.5f
        val ty = (random.nextFloat() - 0.5f) * 1.5f
        val nz = 1f / sqrt(1f + tx * tx + ty * ty)
        Glint(random.nextFloat(), random.nextFloat() * 0.94f, tx * nz, ty * nz, nz, 2.2f + random.nextFloat() * 2.8f, random.nextInt(3) == 0)
    }
}

/** Distance along the optical axis, size in dp and colour of each flare ghost. */
private val GHOSTS = listOf(
    Triple(0.45f, 24f, Color(0xFF7FE9FF)),
    Triple(0.95f, 13f, Color(0xFFFFB86B)),
    Triple(1.45f, 36f, Color(0xFFB48CFF)),
    Triple(2.00f, 17f, Color(0xFFFF7BC0)),
    Triple(2.65f, 28f, Color(0xFF8CFFC9)),
)

/** The canvas version of the pass (Android 10 to 12, and any phone whose driver rejects the shader). */
private fun DrawScope.drawRayTracedLight(
    w: Float,
    h: Float,
    time: Float,
    source: Offset,
    accent: Color,
    light: Boolean,
    lit: Float,
    quality: Int,
    path: Path,
) {
    val q = quality.coerceIn(0, 3)
    val warm = lerp(Color(0xFFFFF3D9), accent, 0.30f)
    val core = lerp(Color.White, accent, 0.22f)
    val rays = when (q) { 0 -> 10; 1 -> 18; 2 -> 28; else -> 44 }
    val glints = when (q) { 0 -> 16; 1 -> 30; 2 -> 48; else -> 72 }
    val ghosts = when (q) { 0 -> 2; 1 -> 3; 2 -> 4; else -> 5 }
    drawCornerShadow(w, h, light, lit)
    drawBounceLight(source, w, h, accent, warm, lit)
    // Gentle edge-safe rays with no harsh diagonal caustic bolts cutting through UI text.
    drawRayFan(source, w, h, time, warm, lit * 0.44f, rays.coerceAtMost(7), path)
    drawBloom(source, w, core, lit * 0.42f)
    drawGlassEdgeRims(w, h, accent, light, lit)
    drawGlints(source, w, h, accent, lit, glints.coerceAtMost(24))
    if (q >= 2) drawGhosts(source, w, h, lit * 0.55f, ghosts.coerceAtMost(3))
}

/** Static diagonal caustic refraction bands — adds glass depth with zero per-frame cost. */
private fun DrawScope.drawCausticRibbons(source: Offset, w: Float, h: Float, accent: Color, light: Boolean, lit: Float) {
    val k = (lit / 0.62f).coerceIn(0f, 1f)
    val bandCol = lerp(Color.White, accent, if (light) 0.45f else 0.30f)
    val alpha = (if (light) 0.16f else 0.11f) * k
    for (idx in 0..2) {
        val xStart = source.x * (0.28f + idx * 0.30f) - w * 0.12f
        val xEnd = xStart - w * 0.44f
        val width = (36f + idx * 24f).dp.toPx()
        drawLine(
            brush = Brush.linearGradient(
                listOf(Color.Transparent, bandCol.copy(alpha = alpha), Color.Transparent),
                start = Offset(xStart, 0f),
                end = Offset(xEnd, h),
            ),
            start = Offset(xStart, 0f),
            end = Offset(xEnd, h),
            strokeWidth = width,
            cap = StrokeCap.Round,
            blendMode = BlendMode.Screen,
        )
    }
}

/** Thin optical specular rim along the top & lit right edge of the glass viewport. */
private fun DrawScope.drawGlassEdgeRims(w: Float, h: Float, accent: Color, light: Boolean, lit: Float) {
    val k = (lit / 0.62f).coerceIn(0f, 1f)
    val rimCol = lerp(Color.White, accent, 0.25f)
    drawLine(
        brush = Brush.horizontalGradient(
            listOf(Color.Transparent, rimCol.copy(alpha = (if (light) 0.42f else 0.32f) * k), Color.Transparent),
            startX = w * 0.08f,
            endX = w,
        ),
        start = Offset(0f, 1.dp.toPx()),
        end = Offset(w, 1.dp.toPx()),
        strokeWidth = 2.dp.toPx(),
        blendMode = BlendMode.Screen,
    )
    drawLine(
        brush = Brush.verticalGradient(
            listOf(rimCol.copy(alpha = (if (light) 0.34f else 0.26f) * k), Color.Transparent),
            startY = 0f,
            endY = h * 0.58f,
        ),
        start = Offset(w - 1.dp.toPx(), 0f),
        end = Offset(w - 1.dp.toPx(), h * 0.58f),
        strokeWidth = 1.6.dp.toPx(),
        blendMode = BlendMode.Screen,
    )
}

private fun DrawScope.drawCornerShadow(w: Float, h: Float, light: Boolean, lit: Float) {
    val k = (lit / 0.62f).coerceIn(0f, 1f)
    val edge = if (light) 0.05f else 0.16f
    drawRect(
        Brush.radialGradient(
            0f to Color.Transparent,
            0.62f to Color.Transparent,
            1f to Color.Black.copy(alpha = edge * k),
            center = Offset(w / 2f, h * 0.46f),
            radius = hypot(w, h) * 0.62f,
        ),
    )
}

private fun DrawScope.drawBounceLight(l: Offset, w: Float, h: Float, accent: Color, warm: Color, lit: Float) {
    val k = (lit / 0.62f).coerceIn(0f, 1f)
    val left = (1f - l.x / w).coerceIn(0f, 1f)
    val right = (l.x / w).coerceIn(0f, 1f)
    drawRect(
        Brush.horizontalGradient(listOf(accent.copy(alpha = 0.24f * k * left), Color.Transparent), startX = 0f, endX = w * 0.34f),
        size = Size(w * 0.34f, h),
        blendMode = BlendMode.Screen,
    )
    drawRect(
        Brush.horizontalGradient(listOf(Color.Transparent, accent.copy(alpha = 0.24f * k * right)), startX = w * 0.66f, endX = w),
        topLeft = Offset(w * 0.66f, 0f),
        size = Size(w * 0.34f, h),
        blendMode = BlendMode.Screen,
    )
    drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, warm.copy(alpha = 0.14f * k)), startY = h * 0.66f, endY = h),
        topLeft = Offset(0f, h * 0.66f),
        size = Size(w, h * 0.34f),
        blendMode = BlendMode.Screen,
    )
}

/** The volumetric shafts: thin wedges fanned from the light toward the middle of the screen, each shimmering on its own. */
private fun DrawScope.drawRayFan(l: Offset, w: Float, h: Float, time: Float, colour: Color, lit: Float, count: Int, path: Path) {
    val reach = hypot(w, h) * 1.15f
    val brush = Brush.radialGradient(
        0f to colour.copy(alpha = 0.46f),
        0.38f to colour.copy(alpha = 0.14f),
        0.78f to colour.copy(alpha = 0.03f),
        1f to Color.Transparent,
        center = l,
        radius = reach,
    )
    val axis = atan2(h * 0.5f - l.y, w * 0.5f - l.x)
    val spread = 1.15f
    val k = (lit / 0.62f).coerceIn(0f, 1f)
    for (i in 0 until count) {
        val f = (i + 0.5f) / count
        val seed = ((i * 7919) % 101) / 101f
        val theta = axis + (f - 0.5f) * 2f * spread + 0.05f * sin(time * 0.23f + i * 1.7f)
        val half = (0.010f + 0.020f * seed) * (0.9f + 0.1f * sin(time * 0.4f + i))
        val edge = sin(PI.toFloat() * f).coerceAtLeast(0f).pow(0.6f)
        val flicker = 0.55f + 0.45f * sin(time * (0.5f + 0.4f * seed) + i * 2.3f)
        val a = (0.55f * edge * flicker * (0.4f + 0.6f * seed) * k).coerceIn(0f, 0.9f)
        if (a < 0.012f) continue
        path.reset()
        path.moveTo(l.x, l.y)
        path.lineTo(l.x + cos(theta - half) * reach, l.y + sin(theta - half) * reach)
        path.lineTo(l.x + cos(theta + half) * reach, l.y + sin(theta + half) * reach)
        path.close()
        drawPath(path, brush = brush, alpha = a * 0.18f, blendMode = BlendMode.Screen)
    }
}

/** The glow around the source and a thin anamorphic streak through it. */
private fun DrawScope.drawBloom(l: Offset, w: Float, colour: Color, lit: Float) {
    val k = (lit / 0.62f).coerceIn(0f, 1f)
    val r = w * 0.62f
    drawCircle(
        brush = Brush.radialGradient(
            0f to colour.copy(alpha = 0.95f * k),
            0.18f to colour.copy(alpha = 0.50f * k),
            0.55f to colour.copy(alpha = 0.12f * k),
            1f to Color.Transparent,
            center = l,
            radius = r,
        ),
        radius = r,
        center = l,
        blendMode = BlendMode.Screen,
    )
    // Removed the razor-thin horizontal anamorphic streak that cut a visible white line across skies.
}

/**
 * The reflections. Every facet has a surface normal; the half vector between the direction to the light and the
 * direction to the eye decides how brightly it catches the light (Blinn-Phong, shininess 120), so a glint flashes
 * only while the geometry lines up, and then sweeps on to the next facet.
 */
private fun DrawScope.drawGlints(l: Offset, w: Float, h: Float, accent: Color, lit: Float, count: Int) {
    val k = (lit / 0.62f).coerceIn(0f, 1.2f)
    val lz = h * 0.5f
    for (i in 0 until count.coerceAtMost(GLINTS.size)) {
        val g = GLINTS[i]
        val px = g.x * w
        val py = g.y * h
        val lx = l.x - px
        val ly = l.y - py
        val ll = sqrt(lx * lx + ly * ly + lz * lz)
        val hx = lx / ll
        val hy = ly / ll
        val hz = lz / ll + 1f
        val hl = sqrt(hx * hx + hy * hy + hz * hz)
        val nDotH = (g.nx * hx + g.ny * hy + g.nz * hz) / hl
        if (nDotH <= 0.9f) continue
        val a = (nDotH.pow(120f) * 2.2f * k).coerceIn(0f, 1f)
        if (a < 0.05f) continue
        val r = g.size.dp.toPx() * (0.7f + 0.9f * a)
        val c = if (g.warm) lerp(Color(0xFFFFE2A8), accent, 0.25f) else lerp(Color.White, accent, 0.3f)
        val centre = Offset(px, py)
        drawLine(c.copy(alpha = a * 0.85f), Offset(px - r * 1.8f, py), Offset(px + r * 1.8f, py), strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round, blendMode = BlendMode.Screen)
        drawLine(c.copy(alpha = a * 0.85f), Offset(px, py - r * 1.8f), Offset(px, py + r * 1.8f), strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round, blendMode = BlendMode.Screen)
        drawCircle(Color.White.copy(alpha = a), radius = r * 0.45f, center = centre, blendMode = BlendMode.Screen)
        drawCircle(
            brush = Brush.radialGradient(0f to c.copy(alpha = 0.55f * a), 1f to Color.Transparent, center = centre, radius = r * 3f),
            radius = r * 3f,
            center = centre,
            blendMode = BlendMode.Screen,
        )
    }
}

/** Prism-coloured ghosts along the line from the light through the middle of the screen, like a lens. */
private fun DrawScope.drawGhosts(l: Offset, w: Float, h: Float, lit: Float, count: Int) {
    val k = (lit / 0.62f).coerceIn(0f, 1f)
    val centre = Offset(w / 2f, h / 2f)
    for (i in 0 until count.coerceAtMost(GHOSTS.size)) {
        val (t, radiusDp, colour) = GHOSTS[i]
        val p = Offset(l.x + (centre.x - l.x) * t, l.y + (centre.y - l.y) * t)
        val r = radiusDp.dp.toPx()
        drawCircle(
            brush = Brush.radialGradient(
                0f to Color.Transparent,
                0.65f to colour.copy(alpha = 0.10f * k),
                1f to colour.copy(alpha = 0.26f * k),
                center = p,
                radius = r,
            ),
            radius = r,
            center = p,
            blendMode = BlendMode.Screen,
        )
        drawCircle(colour.copy(alpha = 0.20f * k), radius = r, center = p, style = Stroke(width = 1.2.dp.toPx()), blendMode = BlendMode.Screen)
    }
}

/** The light's reflection on a glass floor: a pool of light and a few broken ripples of its mirror image. */
private fun DrawScope.drawGlassReflection(l: Offset, w: Float, h: Float, colour: Color, lit: Float, time: Float) {
    val k = (lit / 0.62f).coerceIn(0f, 1f)
    val baseY = h * 0.935f
    val halfW = w * 0.11f
    drawOval(
        brush = Brush.radialGradient(0f to colour.copy(alpha = 0.42f * k), 1f to Color.Transparent, center = Offset(l.x, baseY), radius = halfW * 1.6f),
        topLeft = Offset(l.x - halfW * 1.6f, baseY - h * 0.03f),
        size = Size(halfW * 3.2f, h * 0.06f),
        blendMode = BlendMode.Screen,
    )
    for (i in 0 until 6) {
        val y = baseY + (i - 2) * h * 0.0075f
        val sway = sin(time * 1.3f + i * 1.9f) * w * 0.012f
        val len = halfW * (1.2f - i * 0.12f)
        drawLine(
            colour.copy(alpha = ((0.34f - i * 0.045f) * k).coerceAtLeast(0f)),
            Offset(l.x - len + sway, y),
            Offset(l.x + len + sway, y),
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round,
            blendMode = BlendMode.Screen,
        )
    }
}
