package com.biasnil.audioforge.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun part(time: Float, from: Float, to: Float) = ((time - from) / (to - from)).coerceIn(0f, 1f)
private fun depth(time: Float) = mix(0.2f, 1f, FastOutSlowInEasing.transform(part(time, 0.15f, 1f)))

/** Fades the box in as it appears on the tapped spot, and out as it shuts. */
internal fun boxAlpha(time: Float) = part(time, 0f, 0.12f)

/** Shrinks a full-screen layer onto the far wall of the box. [time] runs from 0 (shut) to 1 (inside). */
internal fun GraphicsLayerScope.onFarWall(origin: TransformOrigin, time: Float) {
    val scale = depth(time)
    transformOrigin = origin
    scaleX = scale
    scaleY = scale
    clip = scale < 1f
}

/** The screen shrunk by [scale] around the tapped point: every face of the box is one of these. */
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

/**
 * A page at the bottom of a box. Nothing here recomposes while it moves: [time] is only read while
 * drawing, so each frame is a few flat shapes and two layer transforms.
 */
@Composable
internal fun AlbumBox(
    origin: TransformOrigin,
    time: () -> Float,
    backWall: Boolean,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val path = remember { Path() }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = boxAlpha(time())
                // No off-screen copy of the whole page just to fade it.
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .drawWithContent {
                val t = time()
                if (t >= 1f) {
                    drawContent()
                    return@drawWithContent
                }
                val d = depth(t)
                val back = face(origin, d)
                val mouth = face(origin, d * mix(1.7f, 3f, (d - 0.2f) / 0.8f))
                fun shade(light: Float) = lerp(Color.Black, colors.primary, light)
                val edge = colors.primary
                val line = 1.5.dp.toPx()

                if (backWall) drawRect(colors.background, back.topLeft, back.size, alpha = 1f - part(t, 0.75f, 1f))
                // The four inside walls, lit from above.
                panel(path, shade(0.25f), mouth.topLeft, mouth.topRight, back.topRight, back.topLeft)
                panel(path, shade(0.4f), mouth.topLeft, back.topLeft, back.bottomLeft, mouth.bottomLeft)
                panel(path, shade(0.4f), mouth.topRight, back.topRight, back.bottomRight, mouth.bottomRight)
                panel(path, shade(0.55f), back.bottomLeft, back.bottomRight, mouth.bottomRight, mouth.bottomLeft)
                drawLine(edge, mouth.topLeft, back.topLeft, line)
                drawLine(edge, mouth.topRight, back.topRight, line)
                drawLine(edge, mouth.bottomLeft, back.bottomLeft, line)
                drawLine(edge, mouth.bottomRight, back.bottomRight, line)

                drawContent()

                // Flaps: shut over the middle at first, then swung out past the rim.
                val open = FastOutSlowInEasing.transform(part(t, 0f, 0.45f))
                val mid = mouth.center
                val wideX = mouth.width * 0.1f * open
                val wideY = mouth.height * 0.1f * open
                fun flap(light: Float, a: Offset, b: Offset, c: Offset, e: Offset) {
                    panel(path, shade(light), a, b, c, e)
                    drawLine(edge, c, e, line)
                }
                val leftX = mix(mid.x, mouth.left - mouth.width * 0.35f, open)
                val rightX = mix(mid.x, mouth.right + mouth.width * 0.35f, open)
                val topY = mix(mid.y, mouth.top - mouth.height * 0.35f, open)
                val bottomY = mix(mid.y, mouth.bottom + mouth.height * 0.35f, open)
                flap(0.6f, mouth.topLeft, mouth.bottomLeft,
                    Offset(leftX, mouth.bottom + wideY), Offset(leftX, mouth.top - wideY))
                flap(0.6f, mouth.topRight, mouth.bottomRight,
                    Offset(rightX, mouth.bottom + wideY), Offset(rightX, mouth.top - wideY))
                flap(0.75f, mouth.topLeft, mouth.topRight,
                    Offset(mouth.right + wideX, topY), Offset(mouth.left - wideX, topY))
                flap(0.68f, mouth.bottomLeft, mouth.bottomRight,
                    Offset(mouth.right + wideX, bottomY), Offset(mouth.left - wideX, bottomY))
            }
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { onFarWall(origin, time()) }) { content() }
    }
}
