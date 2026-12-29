package com.biasnil.audioforge.ui

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import java.util.Calendar

/** Shared selected Time of Day mode: 0 = Auto (clock), 1..7 = Dawn..Night. */
object TimeOfDayState {
    @Volatile
    var selectedMode: Int = 0
}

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

/** Resolves 1..7 phase: 1 Dawn, 2 Morning, 3 Midday, 4 Afternoon, 5 Sunset, 6 Evening, 7 Night. */
internal fun currentDayPhase(): Int {
    val manual = TimeOfDayState.selectedMode
    if (manual in 1..7) return manual
    return when (hourOfDay()) {
        5, 6 -> 1      // Dawn
        in 7..10 -> 2  // Morning
        in 11..13 -> 3 // Midday
        in 14..16 -> 4 // Afternoon
        17, 18 -> 5    // Sunset
        in 19..21 -> 6 // Evening
        else -> 7      // Night
    }
}

/** True when the active time-of-day phase is dark/twilight (Evening or Night). */
internal fun isNightPhase(): Boolean = currentDayPhase() >= 6

/**
 * 7-phase atmospheric sky/lighting wash applied in both Light and Dark modes:
 * Dawn, Morning, Midday, Afternoon, Sunset, Evening, Night.
 */
internal fun DrawScope.daylight(light: Boolean) {
    val phase = currentDayPhase()
    val strength = if (light) 1.0f else 0.72f
    val colours = when (phase) {
        // 1. Dawn: lavender-indigo top dissolving into peach-rose horizon
        1 -> listOf(
            Color(0xFF4A3D8F).copy(alpha = 0.28f * strength),
            Color(0xFFC582B5).copy(alpha = 0.18f * strength),
            Color(0xFFFFB08E).copy(alpha = 0.30f * strength),
            Color(0xFFFFDFB5).copy(alpha = 0.16f * strength),
        )
        // 2. Morning: crisp cyan sky fading into soft rose-gold glow
        2 -> listOf(
            Color(0xFF67C9F5).copy(alpha = 0.18f * strength),
            Color(0xFFBFE9FF).copy(alpha = 0.10f * strength),
            Color(0xFFFFE5BE).copy(alpha = 0.24f * strength),
            Color(0xFFFFF4DC).copy(alpha = 0.12f * strength),
        )
        // 3. Midday: clean bright sky clarity
        3 -> if (light) {
            listOf(
                Color(0xFF7FD4FF).copy(alpha = 0.08f),
                Color.Transparent,
                Color.Transparent,
                Color(0xFFFFFFFF).copy(alpha = 0.06f),
            )
        } else {
            listOf(
                Color(0xFF2B6CA3).copy(alpha = 0.12f),
                Color.Transparent,
                Color.Transparent,
                Color.Transparent,
            )
        }
        // 4. Afternoon: warm amber-honey sunlit glow
        4 -> listOf(
            Color(0xFF4E86C8).copy(alpha = 0.18f * strength),
            Color(0xFFFFC87A).copy(alpha = 0.18f * strength),
            Color(0xFFFF9F4D).copy(alpha = 0.30f * strength),
            Color(0xFFFFD8A6).copy(alpha = 0.18f * strength),
        )
        // 5. Sunset: deep violet dusk melting into rich tangerine-coral horizon
        5 -> listOf(
            Color(0xFF2D2568).copy(alpha = 0.38f * strength),
            Color(0xFF9E3B7A).copy(alpha = 0.24f * strength),
            Color(0xFFFF6E3A).copy(alpha = 0.40f * strength),
            Color(0xFFC83228).copy(alpha = 0.26f * strength),
        )
        // 6. Evening: calm twilight blue-violet
        6 -> listOf(
            Color(0xFF0A1438).copy(alpha = 0.44f),
            Color(0xFF1A2559).copy(alpha = 0.32f),
            Color(0xFF2E2C66).copy(alpha = 0.24f),
            Color(0xFF090E21).copy(alpha = 0.36f),
        )
        // 7. Night: deep starlit midnight indigo
        else -> listOf(
            Color(0xFF02071A).copy(alpha = if (light) 0.36f else 0.26f),
            Color(0xFF040D2B).copy(alpha = if (light) 0.28f else 0.18f),
            Color(0xFF081433).copy(alpha = if (light) 0.24f else 0.16f),
            Color(0xFF020512).copy(alpha = if (light) 0.34f else 0.22f),
        )
    }
    drawRect(Brush.verticalGradient(colours))
}


/** Colour tint synced with the active 7-phase Day/Night cycle for ambient & game bubbles. */
internal data class DayBubblePalette(
    val tint: Color,
    val rim: Color,
    val line: Color,
    val popGlow: Color,
    val blend: Float,
)

internal fun dayBubblePalette(phase: Int = currentDayPhase()): DayBubblePalette = when (phase) {
    // 1. Dawn: lavender-peach-rose glass
    1 -> DayBubblePalette(
        tint = Color(0xFFFFD6DF),
        rim = Color(0xFFFFA996),
        line = Color(0xFF7D558B),
        popGlow = Color(0xFFFFC1B0),
        blend = 0.60f,
    )
    // 2. Morning: crisp cyan sky + soft morning gold
    2 -> DayBubblePalette(
        tint = Color(0xFFDDF5FF),
        rim = Color(0xFFFFE1A8),
        line = Color(0xFF3982B0),
        popGlow = Color(0xFFFFEBC2),
        blend = 0.42f,
    )
    // 3. Midday: pure sparkling Frutiger aqua
    3 -> DayBubblePalette(
        tint = Color(0xFFD8F6FF),
        rim = Color(0xFF7AE8FF),
        line = Color(0xFF217CB5),
        popGlow = Color(0xFF9FE8FF),
        blend = 0.28f,
    )
    // 4. Afternoon: sunlit amber-honey glass
    4 -> DayBubblePalette(
        tint = Color(0xFFFFEDD1),
        rim = Color(0xFFFFB261),
        line = Color(0xFF9A6126),
        popGlow = Color(0xFFFFCE8A),
        blend = 0.56f,
    )
    // 5. Sunset: glowing tangerine-coral dusk
    5 -> DayBubblePalette(
        tint = Color(0xFFFFCEDC),
        rim = Color(0xFFFF7A6B),
        line = Color(0xFF7D346A),
        popGlow = Color(0xFFFF9684),
        blend = 0.68f,
    )
    // 6. Evening: calm twilight sapphire-violet
    6 -> DayBubblePalette(
        tint = Color(0xFFB5C4FF),
        rim = Color(0xFF7B85EE),
        line = Color(0xFF2B3278),
        popGlow = Color(0xFF9DA7FF),
        blend = 0.68f,
    )
    // 7. Night: deep moonlit silver-indigo
    else -> DayBubblePalette(
        tint = Color(0xFF8AA8E0),
        rim = Color(0xFF5D8CE0),
        line = Color(0xFF1A2F66),
        popGlow = Color(0xFF7FA6F0),
        blend = 0.72f,
    )
}
