package com.biasnil.audioforge.ui

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun part(time: Float, from: Float, to: Float) = ((time - from) / (to - from)).coerceIn(0f, 1f)
private fun ease(time: Float, from: Float, to: Float) = FastOutSlowInEasing.transform(part(time, from, to))
private fun depth(time: Float) = mix(0.2f, 1f, ease(time, 0.15f, 1f))

/** Plays by frames rather than the clock: a slow frame delays the box instead of skipping part of it. */
internal suspend fun Animatable<Float, AnimationVector1D>.glideTo(target: Float, ms: Int) {
    var last = withFrameNanos { it }
    while (value != target) {
        val now = withFrameNanos { it }
        val step = ((now - last) / 1_000_000f).coerceAtMost(20f) / ms
        last = now
        snapTo(if (target > value) (value + step).coerceAtMost(target) else (value - step).coerceAtLeast(target))
    }
}

/** Marks that a screen is moving, so background effects hold still and leave the frames to it. */
internal object ScreenMotion {
    @Volatile private var until = 0L
    val busy: Boolean get() = android.os.SystemClock.uptimeMillis() < until
    fun start() {
        until = android.os.SystemClock.uptimeMillis() + 700L
    }
}

/** Fades the box in as it appears on the tapped spot, and out as it shuts. */
internal fun boxAlpha(time: Float) = part(time, 0f, 0.06f)

/** Shrinks a full-screen layer onto the far wall of the box. [time] runs from 0 (shut) to 1 (inside). */
internal fun GraphicsLayerScope.onFarWall(origin: TransformOrigin, time: Float) {
    val scale = depth(time)
    transformOrigin = origin
    scaleX = scale
    scaleY = scale
    clip = scale < 1f
}

/** The screen shrunk by [scale] around the tapped point. */
private fun DrawScope.face(origin: TransformOrigin, scale: Float): Rect {
    val left = origin.pivotFractionX * size.width * (1f - scale)
    val top = origin.pivotFractionY * size.height * (1f - scale)
    return Rect(left, top, left + size.width * scale, top + size.height * scale)
}

private fun DrawScope.panel(path: Path, fill: Color, a: Offset, b: Offset, c: Offset, d: Offset) {
    path.reset()
    path.moveTo(a.x, a.y)
    path.lineTo(b.x, b.y)
    path.lineTo(c.x, c.y)
    path.lineTo(d.x, d.y)
    path.close()
    drawPath(path, fill)
}

/** The picture painted on the lid: the tapped album's or artist's cover. */
@Composable
internal fun boxCover(page: Page): Bitmap? {
    val tracks by LocalAppContainer.current.library.tracks.collectAsStateWithLifecycle()
    val track = remember(page, tracks) {
        when (page) {
            is Page.AlbumDetail -> tracks.firstOrNull { it.album == page.name }
            is Page.ArtistDetail -> tracks.firstOrNull { it.artist == page.name }
            else -> null
        }
    } ?: return null
    return rememberCoverArt(track, 320.dp).value
}

/**
 * A page at the bottom of a box: the cover splits into two doors, two inner flaps follow, light spills
 * out and the view flies in. [time] is only read while drawing, so nothing recomposes as it moves.
 */
@Composable
internal fun AlbumBox(
    origin: TransformOrigin,
    time: () -> Float,
    backWall: Boolean,
    cover: Bitmap? = null,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val path = remember { Path() }
    val matrix = remember { Matrix() }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = boxAlpha(time())
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .drawWithContent {
                val t = time()
                if (t >= 1f) {
                    drawContent()
                    return@drawWithContent
                }
                val d = depth(t)
                // A small bounce as the box lands on the tapped spot.
                val pop = 1f + 0.08f * sin(part(t, 0f, 0.22f) * PI.toFloat())
                val land = mix(0.25f, 1f, ease(t, 0f, 0.16f))
                val back = face(origin, d)
                val mouth = face(origin, d * mix(1.7f, 3f, (d - 0.2f) / 0.8f) * pop * land)
                fun shade(light: Float) = lerp(Color.Black, colors.primary, light)
                val edge = colors.primary
                val line = 1.5.dp.toPx()
                if (backWall) drawRect(colors.background, back.topLeft, back.size, alpha = 1f - part(t, 0.75f, 1f))
                panel(path, shade(0.25f), mouth.topLeft, mouth.topRight, back.topRight, back.topLeft)
                panel(path, shade(0.4f), mouth.topLeft, back.topLeft, back.bottomLeft, mouth.bottomLeft)
                panel(path, shade(0.4f), mouth.topRight, back.topRight, back.bottomRight, mouth.bottomRight)
                panel(path, shade(0.55f), back.bottomLeft, back.bottomRight, mouth.bottomRight, mouth.bottomLeft)
                drawLine(edge, mouth.topLeft, back.topLeft, line)
                drawLine(edge, mouth.topRight, back.topRight, line)
                drawLine(edge, mouth.bottomLeft, back.bottomLeft, line)
                drawLine(edge, mouth.bottomRight, back.bottomRight, line)
                drawContent()

                val glow = sin(part(t, 0.08f, 0.8f) * PI.toFloat())
                val reach = mouth.width.coerceAtLeast(1f)
                if (glow > 0.01f) {
                    val light = lerp(colors.primary, Color.White, 0.6f).copy(alpha = 0.5f * glow)
                    drawCircle(Brush.radialGradient(listOf(light, Color.Transparent), mouth.center, reach), reach, mouth.center)
                }

                // Inner flaps, top and bottom, swing open second.
                val inner = ease(t, 0.22f, 0.62f) * 2.5f
                for (side in 0..1) {
                    val hinge = if (side == 0) mouth.top else mouth.bottom
                    val dir = if (side == 0) 1f else -1f
                    val y = hinge + dir * mouth.height / 2f * cos(inner)
                    val grow = mouth.width * 0.12f * sin(inner)
                    val free1 = Offset(mouth.left - grow, y)
                    val free2 = Offset(mouth.right + grow, y)
                    panel(path, shade(0.72f - side * 0.06f), Offset(mouth.left, hinge), Offset(mouth.right, hinge), free2, free1)
                    drawLine(edge, free1, free2, line)
                }

                // The lid: two doors carrying the cover, swinging open first.
                val angle = ease(t, 0.16f, 0.52f) * 2.6f
                for (side in 0..1) {
                    val hinge = if (side == 0) mouth.left else mouth.right
                    val dir = if (side == 0) 1f else -1f
                    val x = hinge + dir * mouth.width / 2f * cos(angle)
                    val grow = mouth.height * 0.14f * sin(angle)
                    val p1 = Offset(hinge, mouth.top)
                    val p2 = Offset(x, mouth.top - grow)
                    val p3 = Offset(x, mouth.bottom + grow)
                    val p4 = Offset(hinge, mouth.bottom)
                    panel(path, shade(0.62f), p1, p2, p3, p4)
                    if (cover != null && cos(angle) > 0.02f) {
                        val w = cover.width.toFloat()
                        val h = cover.height.toFloat()
                        val outer = if (side == 0) 0f else w
                        matrix.setPolyToPoly(
                            floatArrayOf(outer, 0f, w / 2f, 0f, w / 2f, h, outer, h), 0,
                            floatArrayOf(p1.x, p1.y, p2.x, p2.y, p3.x, p3.y, p4.x, p4.y), 0, 4,
                        )
                        drawIntoCanvas { it.nativeCanvas.drawBitmap(cover, matrix, paint) }
                        panel(path, Color.Black.copy(alpha = 0.45f * sin(angle).coerceIn(0f, 1f)), p1, p2, p3, p4)
                    }
                    drawLine(edge, p2, p3, line)
                }
            },
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { onFarWall(origin, time()) }) { content() }
    }
}
