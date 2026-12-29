package com.biasnil.audioforge.ui

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import java.util.Calendar

private var readAt = 0L
private var hourNow = 12

private fun hourOfDay(): Int {
    val now = System.currentTimeMillis()
    if (now - readAt > 30_000L) {
        readAt = now
        hourNow = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    }
    return hourNow
}

/** Light mode follows the phone's clock: morning 5–11, afternoon 15–19. Sky colour only, no second sun. */
internal fun DrawScope.daylight(light: Boolean) {
    if (!light) return
    val colours = when (hourOfDay()) {
        in 5..10 -> listOf(Color(0x40B9A7F0), Color(0x14FFD1DC), Color(0x66FFB3A7), Color(0x33FFF1D6))
        in 15..18 -> listOf(Color(0x4D4A4AA8), Color(0x26FF9A5C), Color(0x80FF8A2A), Color(0x4DD9531E))
        else -> return
    }
    drawRect(Brush.verticalGradient(colours))
}
