package com.biasnil.audioforge.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** The still colour wash behind every minigame. No particles and nothing moving, so the play field stays clear. */
@Composable
internal fun GameVisuals() {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val hues = listOf(Color(0xFF38D6FF), Color(0xFFB79CFF), Color(0xFFFF7AD9))
        hues.forEachIndexed { i, hue ->
            val c = Offset(w * (0.2f + 0.3f * i), h * (0.22f + 0.28f * i))
            drawCircle(Brush.radialGradient(listOf(hue.copy(alpha = 0.14f), Color.Transparent), c, w * 0.65f), w * 0.65f, c)
        }
    }
}
