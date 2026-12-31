package com.biasnil.audioforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shared optical glass system for Track Fusion.
 *
 * Every option panel, row, pill, menu, dock, tile, and dialog shares one crystal-clear
 * surface language: near-transparent body so the live sky shines straight through, a
 * hairline refractive rim, and just a small specular reflection along the upper edge.
 */

@Composable
internal fun isDarkGlassSurface(): Boolean =
    MaterialTheme.colorScheme.surface.luminance() < 0.5f

internal fun crystalHairline(ink: Color): Color =
    ink.copy(alpha = 0.11f)

/**
 * Crystal-clear option card background with a hairline diagonal rim and a small top reflection.
 */
@Composable
fun Modifier.crystalGlass(
    corner: Dp = 22.dp,
    tint: Color? = null,
    tintAlpha: Float = 0f,
    reflectionStrength: Float = 1f,
    borderAlpha: Float = 1f,
): Modifier {
    val dark = isDarkGlassSurface()
    val shape = RoundedCornerShape(corner)
    val baseTop = if (dark) Color.White.copy(alpha = 0.065f) else Color.White.copy(alpha = 0.22f)
    val baseBot = if (dark) Color.White.copy(alpha = 0.020f) else Color.White.copy(alpha = 0.08f)
    val bodyTop = if (tint != null && tintAlpha > 0f) lerp(baseTop, tint, tintAlpha.coerceIn(0f, 0.45f)) else baseTop
    val bodyBot = if (tint != null && tintAlpha > 0f) lerp(baseBot, tint, (tintAlpha * 0.65f).coerceIn(0f, 0.35f)) else baseBot

    val rimBrush = Brush.linearGradient(
        0f to Color.White.copy(alpha = (if (dark) 0.40f else 0.72f) * borderAlpha),
        0.48f to Color.White.copy(alpha = (if (dark) 0.08f else 0.20f) * borderAlpha),
        1f to Color.White.copy(alpha = (if (dark) 0.20f else 0.42f) * borderAlpha),
    )

    return this
        .clip(shape)
        .background(Brush.verticalGradient(listOf(bodyTop, bodyBot)))
        .border(0.85.dp, rimBrush, shape)
        .drawSmallCrystalReflection(corner = corner, strength = reflectionStrength, dark = dark)
}

/**
 * Ultra-clear pill track for segmented controls, headers, and floating option strips.
 */
@Composable
fun Modifier.crystalControlTrack(
    corner: Dp = 999.dp,
    reflectionStrength: Float = 0.6f,
): Modifier {
    val dark = isDarkGlassSurface()
    val shape = RoundedCornerShape(corner)
    val fill = if (dark) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.07f), Color.White.copy(alpha = 0.025f)))
    } else {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.10f)))
    }
    val rim = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = if (dark) 0.32f else 0.62f),
            Color.White.copy(alpha = if (dark) 0.09f else 0.22f),
        ),
    )
    return this
        .clip(shape)
        .background(fill)
        .border(0.8.dp, rim, shape)
        .drawSmallCrystalReflection(corner = corner, strength = reflectionStrength, dark = dark)
}

/**
 * Slightly smoked crystal surface for modal menus, bottom sheets, and pop-up cards so
 * typography stays effortless to read while the scenery still glows cleanly through.
 */
@Composable
fun Modifier.crystalDialogSurface(
    corner: Dp = 28.dp,
    tint: Color? = null,
    reflectionStrength: Float = 0.85f,
    darkOverride: Boolean? = null,
): Modifier {
    val dark = darkOverride ?: isDarkGlassSurface()
    val shape = RoundedCornerShape(corner)
    val topBase = if (dark) Color(0xFF0A1626).copy(alpha = 0.58f) else Color(0xFFF8FCFF).copy(alpha = 0.78f)
    val botBase = if (dark) Color(0xFF060E1A).copy(alpha = 0.68f) else Color(0xFFEDF5FD).copy(alpha = 0.70f)
    val top = if (tint != null) lerp(topBase, tint, 0.14f) else topBase
    val bot = if (tint != null) lerp(botBase, tint, 0.08f) else botBase
    val rim = Brush.linearGradient(
        0f to Color.White.copy(alpha = if (dark) 0.42f else 0.78f),
        0.5f to Color.White.copy(alpha = if (dark) 0.10f else 0.26f),
        1f to Color.White.copy(alpha = if (dark) 0.22f else 0.46f),
    )
    return this
        .clip(shape)
        .background(Brush.verticalGradient(listOf(top, bot)))
        .border(0.9.dp, rim, shape)
        .drawSmallCrystalReflection(corner = corner, strength = reflectionStrength, dark = dark)
}

/**
 * Adds just a small, crisp optical top-edge reflection (top 22% sheen + tiny upper-left glint).
 */
@Composable
fun Modifier.crystalSmallReflection(corner: Dp = 20.dp, strength: Float = 0.7f): Modifier {
    if (strength <= 0f) return this
    return drawSmallCrystalReflection(corner = corner, strength = strength, dark = isDarkGlassSurface())
}

private fun Modifier.drawSmallCrystalReflection(
    corner: Dp,
    strength: Float,
    dark: Boolean,
): Modifier {
    if (strength <= 0f) return this
    return this.drawWithContent {
        drawContent()
        val r = minOf(corner.toPx(), size.minDimension * 0.5f)
        val bandH = (size.height * 0.24f).coerceIn(8f, 36.dp.toPx())
        // Subtle narrow specular ribbon across the upper rim only.
        drawRoundRect(
            brush = Brush.verticalGradient(
                0f to Color.White.copy(alpha = (if (dark) 0.20f else 0.36f) * strength),
                0.55f to Color.White.copy(alpha = (if (dark) 0.05f else 0.10f) * strength),
                1f to Color.Transparent,
                startY = 0f,
                endY = bandH,
            ),
            topLeft = Offset(1f, 1f),
            size = Size((size.width - 2f).coerceAtLeast(0f), bandH),
            cornerRadius = CornerRadius((r - 1f).coerceAtLeast(0f), (r - 1f).coerceAtLeast(0f)),
        )
        // Small pinpoint glint along the top-left curve.
        val glintW = (size.width * 0.34f).coerceIn(18f, 120.dp.toPx())
        drawRoundRect(
            brush = Brush.horizontalGradient(
                0f to Color.Transparent,
                0.35f to Color.White.copy(alpha = (if (dark) 0.34f else 0.58f) * strength),
                1f to Color.Transparent,
                startX = r * 0.6f,
                endX = r * 0.6f + glintW,
            ),
            topLeft = Offset(r * 0.6f, 0.8f),
            size = Size(glintW.coerceAtMost((size.width - r).coerceAtLeast(0f)), 1.6.dp.toPx()),
            cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
        )
    }
}
