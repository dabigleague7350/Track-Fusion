package com.biasnil.audioforge.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biasnil.audioforge.data.ColourStyle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Which theme's objects [LivingAccent] draws over the background (0 none, for Classic and the plain colour backdrops). */
object ThemeObjectKind {
    const val NONE = 0
    const val AURORA = 1
    const val METRO = 2
    const val DARK_AERO = 3
    const val TECHNOZEN = 4
    const val ECO = 5
    const val AQUA = 6
    const val AERO = 7
}

private fun Color.hueShifted(degrees: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(this.toArgb(), hsv)
    hsv[0] = (hsv[0] + degrees + 360f) % 360f
    hsv[1] = hsv[1].coerceIn(0.35f, 0.9f)
    hsv[2] = hsv[2].coerceIn(0.55f, 1f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/**
 * Three soft lights over every background, in the colour of the playing cover (else the theme's colour), and, for the
 * special themes, the theme's own objects drawn in shades of that same colour.
 */
@Composable
fun LivingAccent(kind: Int = ThemeObjectKind.NONE) {
    val container = LocalAppContainer.current
    val playback = container.playback
    val settings by container.store.settings.collectAsStateWithLifecycle()
    val track by remember { playback.state.map { it.current }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(initialValue = null)
    val cover = track?.let { rememberCoverArt(it, decodeSize = 64.dp).value }
    val fromCover = remember(cover) { cover?.themeColor() }
    val followsCover = settings.colourStyle == ColourStyle.AudioForge && settings.coverColours && track != null && track?.isRadio == false
    val targetColour = if (followsCover) fromCover ?: MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary
    val colourState = animateColorAsState(targetColour, tween(450), label = "livingAccent")
    val clock = rememberAmbientClock(40_000)
    val scratch = remember { Path() }

    Spacer(
        Modifier.fillMaxSize().drawWithCache {
            // Read here, not in composition: a colour change redraws without recomposing.
            val colour = colourState.value
            val shades = listOf(colour, colour.hueShifted(35f), colour.hueShifted(-35f), lerp(colour, Color.White, 0.55f))
            val w = size.width
            val h = size.height
            val radius = w * 0.65f
            val glowBrush = Brush.radialGradient(
                listOf(colour.copy(alpha = 0.30f), Color.Transparent),
                center = Offset.Zero,
                radius = radius,
            )
            val auroraBrushes = if (kind == ThemeObjectKind.AURORA) {
                List(3) { i ->
                    Brush.verticalGradient(
                        listOf(Color.Transparent, shades[i].copy(alpha = 0.20f), Color.Transparent),
                        startY = h * 0.05f,
                        endY = h * 0.6f,
                    )
                }
            } else {
                emptyList()
            }

            onDrawBehind {
                val t = clock.value
                for (k in 0..2) {
                    val a = 2.0 * PI * (t + k / 3f)
                    val cx = w * (0.15f + 0.35f * k + 0.12f * sin(a).toFloat())
                    val cy = h * (0.12f + 0.38f * k + 0.06f * sin(a * 2).toFloat())
                    translate(cx, cy) { drawCircle(glowBrush, radius, Offset.Zero) }
                }
                if (kind != ThemeObjectKind.NONE) drawThemeObjects(kind, t, shades, auroraBrushes, scratch)
            }
        },
    )
}

/** Where object [i] of [n] sits across the screen (0..1), spread evenly with a little scatter. */
private fun spread(i: Int, n: Int, seed: Float): Float =
    ((i + 0.5f + 0.35f * sin(seed * 12.9898f + i * 78.233f)) / n).coerceIn(0.02f, 0.98f)

private fun cyc(t: Float, cycles: Int, phase: Float): Float {
    val v = t * cycles + phase
    return v - kotlin.math.floor(v)
}

private fun DrawScope.drawThemeObjects(
    kind: Int,
    t: Float,
    shades: List<Color>,
    auroraBrushes: List<Brush>,
    path: Path,
) {
    val w = size.width
    val h = size.height
    val tau = (2.0 * PI).toFloat()
    when (kind) {
        ThemeObjectKind.AQUA -> {
            for (i in 0 until 6) {
                val dir = if (i % 2 == 0) 1f else -1f
                val f = cyc(t, 1 + i % 3, i * 0.17f)
                val x = if (dir > 0f) -0.15f * w + f * 1.3f * w else 1.15f * w - f * 1.3f * w
                val y = h * (0.18f + 0.13f * i) + sin(tau * (f * 3f + i)) * h * 0.012f
                val body = shades[(i + 1) % 4].copy(alpha = 0.55f)
                val s = w * (0.035f + 0.012f * (i % 3))
                path.reset()
                path.moveTo(x - dir * s * 1.0f, y)
                path.lineTo(x - dir * s * 1.9f, y - s * 0.7f)
                path.lineTo(x - dir * s * 1.9f, y + s * 0.7f)
                path.close()
                drawPath(path, body)
                drawOval(body, Offset(x - s, y - s * 0.55f), Size(s * 2f, s * 1.1f))
                drawCircle(Color.White.copy(alpha = 0.8f), s * 0.14f, Offset(x + dir * s * 0.55f, y - s * 0.12f))
            }
        }
        ThemeObjectKind.ECO -> {
            for (i in 0 until 9) {
                val f = cyc(t, 1 + i % 2, i * 0.11f)
                val x = w * spread(i, 9, 1f) + sin(tau * (f * 2f + i * 0.3f)) * w * 0.05f
                val y = -0.05f * h + f * 1.1f * h
                val s = w * (0.022f + 0.008f * (i % 3))
                withTransform({ translate(x, y); rotate(f * 540f + i * 40f, Offset.Zero) }) {
                    drawOval(shades[i % 4].copy(alpha = 0.55f), Offset(-s, -s * 0.5f), Size(s * 2f, s))
                    drawLine(Color.White.copy(alpha = 0.45f), Offset(-s, 0f), Offset(s, 0f), strokeWidth = 1.2f)
                }
            }
        }
        ThemeObjectKind.AERO -> {
            // Subtle drifting sky sparkles only — FrutigerAeroBackground renders the soft upper-sky clouds.
            for (i in 0 until 10) {
                val tw = 0.5f + 0.5f * sin(tau * (t * 6f + i * 0.37f))
                val c = Offset(w * spread(i, 10, 2f), h * ((i * 0.57f + 0.06f) % 0.68f))
                val r = w * 0.010f * (0.5f + tw)
                val col = shades[(i + 3) % 4].copy(alpha = 0.55f * tw)
                drawLine(col, Offset(c.x - r, c.y), Offset(c.x + r, c.y), strokeWidth = 1.4f, cap = StrokeCap.Round)
                drawLine(col, Offset(c.x, c.y - r), Offset(c.x, c.y + r), strokeWidth = 1.4f, cap = StrokeCap.Round)
            }
        }
        ThemeObjectKind.AURORA -> {
            // Soft radial drift glow & delicate shooting stars (removed hard-edged vertical stripes).
            for (i in 0 until 2) {
                val f = cyc(t, 3, i * 0.5f)
                if (f < 0.24f) {
                    val k = f / 0.24f
                    val start = Offset(w * (0.92f - 0.45f * i) - k * w * 0.35f, h * (0.09f + 0.14f * i) + k * h * 0.12f)
                    drawLine(shades[3].copy(alpha = 0.75f * (1f - k)), start, start + Offset(w * 0.09f, -h * 0.025f), strokeWidth = 2.0f, cap = StrokeCap.Round)
                }
            }
        }
        ThemeObjectKind.DARK_AERO -> {
            // Delicate ambient dust motes for Synthwave (removed spinning squares over the sunset/palms).
            for (i in 0 until 12) {
                val f = cyc(t, 1 + i % 2, i * 0.14f)
                val x = w * spread(i, 12, 3f) + sin(tau * (f + i)) * w * 0.02f
                val y = h * (0.72f - f * 0.70f)
                val tw = 0.4f + 0.6f * sin(tau * (t * 4f + i * 0.29f)).let { it * it }
                drawCircle(shades[(i + 3) % 4].copy(alpha = 0.45f * tw), radius = (1.5f + (i % 3)).toFloat().dp.toPx(), center = Offset(x, y))
            }
        }
        ThemeObjectKind.TECHNOZEN -> {
            for (i in 0 until 6) {
                val f = cyc(t, 1, i * 0.17f)
                val s = w * (0.02f + 0.01f * (i % 3))
                val c = Offset(w * spread(i, 6, 4f) + sin(tau * (f * 2f + i)) * w * 0.02f, h * (1.05f - f * 1.15f))
                drawRoundRect(shades[i % 4].copy(alpha = 0.22f), Offset(c.x - s, c.y - s), Size(s * 2f, s * 2f), CornerRadius(s * 0.4f))
                drawRoundRect(shades[(i + 1) % 4].copy(alpha = 0.75f), Offset(c.x - s, c.y - s), Size(s * 2f, s * 2f), CornerRadius(s * 0.4f), style = Stroke(1.5f))
            }
            for (i in 0 until 4) {
                val f = cyc(t, 2, i * 0.25f)
                val c = Offset(w * (0.1f + 0.8f * f), h * (0.25f + 0.15f * i) + sin(tau * (f * 6f + i)) * h * 0.02f)
                val flap = 0.35f + 0.65f * abs(sin(tau * (t * 40f + i)))
                val s = w * 0.018f
                val col = shades[(i + 1) % 4].copy(alpha = 0.75f)
                drawOval(col, Offset(c.x - s * 1.4f, c.y - s * flap), Size(s * 1.3f, s * 2f * flap))
                drawOval(col, Offset(c.x + s * 0.1f, c.y - s * flap), Size(s * 1.3f, s * 2f * flap))
            }
        }
        ThemeObjectKind.METRO -> {
            for (i in 0 until 9) {
                val f = cyc(t, 1 + i % 2, i * 0.1f)
                val c = Offset(w * spread(i, 9, 5f) + sin(tau * (f + i)) * w * 0.02f, h * (1.08f - f * 1.2f))
                val s = w * (0.02f + 0.012f * (i % 3))
                val col = shades[i % 4].copy(alpha = 0.40f)
                when (i % 3) {
                    0 -> drawCircle(col, s, c)
                    1 -> drawCircle(col, s, c, style = Stroke(s * 0.4f))
                    else -> {
                        path.reset()
                        path.moveTo(c.x, c.y - s)
                        path.lineTo(c.x + s, c.y + s)
                        path.lineTo(c.x - s, c.y + s)
                        path.close()
                        drawPath(path, col)
                    }
                }
            }
        }
    }
}
