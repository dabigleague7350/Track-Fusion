package com.biasnil.audioforge.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin

const val DAY_PHASE_COUNT = 10

/**
 * Shared selected Time of Day mode:
 * 0 = Auto (follows clock), 1..10 = Midnight..Moonlit Night.
 * Backed by Compose state so every backdrop, shader, bubble, and theme recomposes immediately.
 */
object TimeOfDayState {
    var selectedMode: Int by mutableIntStateOf(0)
    var dayCycleActive: Boolean by mutableStateOf(false)
    /** Invalidates time-dependent themes once a minute when Auto is selected. */
    var clockRevision: Int by mutableIntStateOf(0)
        private set

    fun refreshClock() { clockRevision++ }
}

internal data class DayPhaseSpec(
    val id: Int,
    val name: String,
    val hoursLabel: String,
    val skyTop: Color,
    val skyMid: Color,
    val skyHorizon: Color,
    val cloudLit: Color,
    val cloudShade: Color,
    val sunColor: Color,
    val rayColor: Color,
    val mistColor: Color,
    val sunX: Float,
    val sunY: Float,
    val isNight: Boolean,
    val moonAmount: Float,
    val rayStrength: Float,
    val fogAmount: Float = 0.8f,
)

internal val DAY_PHASES: List<DayPhaseSpec> = listOf(
    // 1. Midnight (00:00–03:59): Abyssal indigo-navy, silver-blue moonbeam & subtle horizon mist
    DayPhaseSpec(
        id = 1, name = "Midnight", hoursLabel = "00:00–04:00",
        skyTop = Color(0xFF02071A), skyMid = Color(0xFF06133A), skyHorizon = Color(0xFF0E2C66),
        cloudLit = Color(0xFF4F8DFF), cloudShade = Color(0xFF081433),
        sunColor = Color(0xFFBBD7FF), rayColor = Color(0xFF5D9BFF), mistColor = Color(0xFF19458E),
        sunX = 0.24f, sunY = 0.14f, isNight = true, moonAmount = 1.0f, rayStrength = 0.52f,
    ),
    // 2. Pre-Dawn (04:00–05:59): Cool slate-violet fading into icy cyan-lavender dawn haze
    DayPhaseSpec(
        id = 2, name = "Pre-Dawn", hoursLabel = "04:00–06:00",
        skyTop = Color(0xFF16204A), skyMid = Color(0xFF39447A), skyHorizon = Color(0xFF7D85B8),
        cloudLit = Color(0xFFC2C9FF), cloudShade = Color(0xFF282E59),
        sunColor = Color(0xFFDDE5FF), rayColor = Color(0xFF9EAFFF), mistColor = Color(0xFF98A3DE),
        sunX = 0.72f, sunY = 0.36f, isNight = true, moonAmount = 0.65f, rayStrength = 0.56f,
    ),
    // 3. Dawn (06:00–07:59): Genshin Dawn — slate-blue zenith melting into champagne-rose-gold horizon
    DayPhaseSpec(
        id = 3, name = "Dawn", hoursLabel = "06:00–08:00",
        skyTop = Color(0xFF3E5070), skyMid = Color(0xFF9B928E), skyHorizon = Color(0xFFFFD8A8),
        cloudLit = Color(0xFFFFF0CF), cloudShade = Color(0xFF6B6573),
        sunColor = Color(0xFFFFEAB8), rayColor = Color(0xFFFFD28A), mistColor = Color(0xFFF5D0A4),
        sunX = 0.80f, sunY = 0.44f, isNight = false, moonAmount = 0.0f, rayStrength = 0.82f,
    ),
    // 4. Morning (08:00–10:59): Crisp airy sky blue with radiant pale-gold sunbeams
    DayPhaseSpec(
        id = 4, name = "Morning", hoursLabel = "08:00–11:00",
        skyTop = Color(0xFF2A86D9), skyMid = Color(0xFF7ECBF7), skyHorizon = Color(0xFFFFF1D6),
        cloudLit = Color(0xFFFFFFFF), cloudShade = Color(0xFF99C8E6),
        sunColor = Color(0xFFFFF6DC), rayColor = Color(0xFFFFE9B0), mistColor = Color(0xFFE6F4FF),
        sunX = 0.78f, sunY = 0.22f, isNight = false, moonAmount = 0.0f, rayStrength = 0.74f,
    ),
    // 5. High Noon (11:00–13:59): Genshin Day — vivid cerulean zenith, blinding sunlit white-gold rays & airy mist
    DayPhaseSpec(
        id = 5, name = "High Noon", hoursLabel = "11:00–14:00",
        skyTop = Color(0xFF0E5BB5), skyMid = Color(0xFF5CB8FF), skyHorizon = Color(0xFFEAF7FF),
        cloudLit = Color(0xFFFFFFFF), cloudShade = Color(0xFF8EC5F0),
        sunColor = Color(0xFFFFFFFF), rayColor = Color(0xFFE8F7FF), mistColor = Color(0xFFD9F0FF),
        sunX = 0.52f, sunY = 0.08f, isNight = false, moonAmount = 0.0f, rayStrength = 0.88f,
    ),
    // 6. Afternoon (14:00–15:59): Sun-drenched cobalt sky melting into silky warm cream-amber
    DayPhaseSpec(
        id = 6, name = "Afternoon", hoursLabel = "14:00–16:00",
        skyTop = Color(0xFF246CC2), skyMid = Color(0xFF8AC3EB), skyHorizon = Color(0xFFFFE2B3),
        cloudLit = Color(0xFFFFF5E0), cloudShade = Color(0xFF8DA6C4),
        sunColor = Color(0xFFFFEBB5), rayColor = Color(0xFFFFCE78), mistColor = Color(0xFFFFE4BC),
        sunX = 0.28f, sunY = 0.20f, isNight = false, moonAmount = 0.0f, rayStrength = 0.78f,
    ),
    // 7. Golden Hour (16:00–17:59): Luminous honey-gold-apricot warmth with long amber beams
    DayPhaseSpec(
        id = 7, name = "Golden Hour", hoursLabel = "16:00–18:00",
        skyTop = Color(0xFF47639E), skyMid = Color(0xFFE6A26A), skyHorizon = Color(0xFFFFE08A),
        cloudLit = Color(0xFFFFECC0), cloudShade = Color(0xFF9C695E),
        sunColor = Color(0xFFFFD86B), rayColor = Color(0xFFFFBA52), mistColor = Color(0xFFFFC97D),
        sunX = 0.20f, sunY = 0.36f, isNight = false, moonAmount = 0.0f, rayStrength = 0.92f,
    ),
    // 8. Dusk (18:00–19:59): Genshin Dusk — fiery tangerine-coral sunset & deep plum shadow floor
    DayPhaseSpec(
        id = 8, name = "Dusk", hoursLabel = "18:00–20:00",
        skyTop = Color(0xFF3E2457), skyMid = Color(0xFFD9644A), skyHorizon = Color(0xFFFFC169),
        cloudLit = Color(0xFFFFE294), cloudShade = Color(0xFF6B2D59),
        sunColor = Color(0xFFFFCC5C), rayColor = Color(0xFFFF884D), mistColor = Color(0xFFF58953),
        sunX = 0.14f, sunY = 0.46f, isNight = true, moonAmount = 0.0f, rayStrength = 0.96f,
    ),
    // 9. Twilight (20:00–21:59): Royal violet-indigo melting into glowing magenta-amber horizon ember
    DayPhaseSpec(
        id = 9, name = "Twilight", hoursLabel = "20:00–22:00",
        skyTop = Color(0xFF131347), skyMid = Color(0xFF4A2575), skyHorizon = Color(0xFFC4528A),
        cloudLit = Color(0xFFFF9EC9), cloudShade = Color(0xFF281952),
        sunColor = Color(0xFFFFB8D8), rayColor = Color(0xFFB46EFF), mistColor = Color(0xFF6841A3),
        sunX = 0.18f, sunY = 0.50f, isNight = true, moonAmount = 0.48f, rayStrength = 0.66f,
    ),
    // 10. Moonlit Night (22:00–23:59): Genshin Night — electric sapphire sky, cyan moon & glowing turquoise mist
    DayPhaseSpec(
        id = 10, name = "Moonlit Night", hoursLabel = "22:00–00:00",
        skyTop = Color(0xFF03144A), skyMid = Color(0xFF073A9E), skyHorizon = Color(0xFF1280D9),
        cloudLit = Color(0xFF63D9FF), cloudShade = Color(0xFF072363),
        sunColor = Color(0xFF9EEBFF), rayColor = Color(0xFF3CC2FF), mistColor = Color(0xFF1E97F0),
        sunX = 0.28f, sunY = 0.14f, isNight = true, moonAmount = 1.0f, rayStrength = 0.78f,
    ),
)

internal fun dayPhaseSpec(phase: Int = currentDayPhase()): DayPhaseSpec =
    DAY_PHASES[(phase - 1).coerceIn(0, DAY_PHASES.lastIndex)]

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

/** Resolves 1..10 phase from manual override or live clock. */
/** Phase start hours, and how thick the fog lies in each phase. */
private val PHASE_STARTS = intArrayOf(0, 4, 6, 8, 11, 14, 16, 18, 20, 22)
private val FOG_BY_PHASE = floatArrayOf(0.85f, 0.95f, 1f, 0.75f, 0.55f, 0.60f, 0.70f, 0.80f, 0.85f, 0.90f)

private var liveAt = 0L
private var liveFor = -1
private lateinit var liveSpec: DayPhaseSpec

/** The sky as it is now: each phase melts into the next. A hand-picked phase stays put. */
internal fun liveDayPhaseSpec(): DayPhaseSpec {
    @Suppress("UNUSED_VARIABLE") val clockRevision = TimeOfDayState.clockRevision
    val manual = TimeOfDayState.selectedMode
    val now = System.currentTimeMillis()
    // Some looks draw this every frame, so work it out only a few times a minute.
    if (now - liveAt !in 0L..20_000L || manual != liveFor) {
        liveAt = now
        liveFor = manual
        liveSpec = skyFor(manual)
    }
    return liveSpec
}

private fun skyFor(manual: Int): DayPhaseSpec {
    if (manual in 1..DAY_PHASE_COUNT) return DAY_PHASES[manual - 1].copy(fogAmount = FOG_BY_PHASE[manual - 1])
    val clock = Calendar.getInstance()
    val minute = clock.get(Calendar.HOUR_OF_DAY) * 60 + clock.get(Calendar.MINUTE)
    // Each phase looks exactly like itself in the middle of its hours.
    fun middle(i: Int): Int {
        val end = if (i + 1 < PHASE_STARTS.size) PHASE_STARTS[i + 1] else 24
        return (PHASE_STARTS[i] + end) * 30
    }
    var from = DAY_PHASE_COUNT - 1
    for (i in 0 until DAY_PHASE_COUNT) if (minute >= middle(i)) from = i
    val to = (from + 1) % DAY_PHASE_COUNT
    val t = ((minute - middle(from) + 1440) % 1440) / ((middle(to) - middle(from) + 1440) % 1440).toFloat()
    val a = DAY_PHASES[from]
    val b = DAY_PHASES[to]
    fun mix(x: Float, y: Float) = x + (y - x) * t
    return a.copy(
        skyTop = lerp(a.skyTop, b.skyTop, t),
        skyMid = lerp(a.skyMid, b.skyMid, t),
        skyHorizon = lerp(a.skyHorizon, b.skyHorizon, t),
        cloudLit = lerp(a.cloudLit, b.cloudLit, t),
        cloudShade = lerp(a.cloudShade, b.cloudShade, t),
        sunColor = lerp(a.sunColor, b.sunColor, t),
        rayColor = lerp(a.rayColor, b.rayColor, t),
        mistColor = lerp(a.mistColor, b.mistColor, t),
        sunX = mix(a.sunX, b.sunX),
        sunY = mix(a.sunY, b.sunY),
        moonAmount = mix(a.moonAmount, b.moonAmount),
        rayStrength = mix(a.rayStrength, b.rayStrength),
        fogAmount = mix(FOG_BY_PHASE[from], FOG_BY_PHASE[to]),
        isNight = dayPhaseSpec(currentDayPhase()).isNight,
    )
}

internal fun currentDayPhase(): Int {
    // Reading this snapshot makes Compose-backed themes redraw when the local clock crosses a phase.
    @Suppress("UNUSED_VARIABLE") val clockRevision = TimeOfDayState.clockRevision
    val manual = TimeOfDayState.selectedMode
    if (manual in 1..DAY_PHASE_COUNT) return manual
    return when (hourOfDay()) {
        in 0..3 -> 1    // Midnight
        4, 5 -> 2       // Pre-Dawn
        6, 7 -> 3       // Dawn
        in 8..10 -> 4   // Morning
        in 11..13 -> 5  // High Noon
        14, 15 -> 6     // Afternoon
        16, 17 -> 7     // Golden Hour
        18, 19 -> 8     // Dusk
        20, 21 -> 9     // Twilight
        else -> 10      // Moonlit Night
    }
}

/** True when the active time-of-day phase uses dark chrome & light ink. */
internal fun isNightPhase(): Boolean = dayPhaseSpec(currentDayPhase()).isNight

/**
 * Prominent 10-phase atmospheric lighting wash inspired by cinematic sky cycles:
 * rich sky gradient, luminous backlit horizon mist, and soft volumetric sun/moon beams.
 */
internal fun DrawScope.daylight(light: Boolean, amount: Float = 1f) {
    val spec = liveDayPhaseSpec()
    val active = TimeOfDayState.dayCycleActive || TimeOfDayState.selectedMode > 0
    // The sun/atmospheric cycle belongs only to Day Cycle. Normal themes keep their own
    // scenery and palette instead of receiving an extra universal sun wash.
    if (!active) return
    val strength = amount * if (spec.isNight) 0.36f else 0.30f
    val w = size.width
    val h = size.height
    drawRect(
        Brush.verticalGradient(
            0f to spec.skyTop.copy(alpha = (strength * 0.92f).coerceIn(0f, 0.72f)),
            0.38f to spec.skyMid.copy(alpha = (strength * 0.58f).coerceIn(0f, 0.56f)),
            0.68f to spec.skyHorizon.copy(alpha = (strength * 0.86f).coerceIn(0f, 0.68f)),
            1f to spec.mistColor.copy(alpha = (strength * 0.74f).coerceIn(0f, 0.58f)),
        ),
    )

    // Soft backlit horizon cloud-sea band so every backdrop feels atmospheric & deep.
    val horizonY = h * 0.64f
    drawRect(
        Brush.verticalGradient(
            listOf(
                Color.Transparent,
                spec.cloudLit.copy(alpha = if (spec.isNight) 0.18f else 0.24f),
                spec.mistColor.copy(alpha = if (spec.isNight) 0.26f else 0.20f),
                Color.Transparent,
            ),
            startY = horizonY - h * 0.16f,
            endY = h,
        ),
        topLeft = Offset(0f, horizonY - h * 0.16f),
        size = Size(w, h - (horizonY - h * 0.16f)),
        blendMode = BlendMode.Screen,
    )

    // Day cycle gets a sunlit halo and rays; night phases use the same pass for moonlight.
    val origin = Offset(w * spec.sunX, h * spec.sunY)
    val haloR = w * (if (spec.moonAmount > 0.5f) 0.58f else 0.82f)
    val haloAlpha = if (spec.isNight) 0.36f else 0.28f
    drawCircle(
        Brush.radialGradient(
            0f to spec.sunColor.copy(alpha = haloAlpha),
            0.22f to spec.rayColor.copy(alpha = if (spec.isNight) 0.20f else 0.16f),
            0.65f to spec.skyHorizon.copy(alpha = 0.08f),
            1f to Color.Transparent,
            center = origin,
            radius = haloR,
        ),
        radius = haloR,
        center = origin,
        blendMode = BlendMode.Screen,
    )

    // Subtle volumetric ray fan fanning diagonally from the celestial origin.
    val reach = maxOf(w, h) * 1.15f
    val baseAngle = if (spec.sunX > 0.5f) 2.28f else 0.86f
    val shaft = Path()
    for (i in 0 until 4) {
        val a = baseAngle + (i - 1.5f) * 0.20f
        val half = 0.055f + (i % 2) * 0.025f
        shaft.reset()
        shaft.moveTo(origin.x, origin.y)
        shaft.lineTo(origin.x + cos(a - half) * reach, origin.y + sin(a - half) * reach)
        shaft.lineTo(origin.x + cos(a + half) * reach, origin.y + sin(a + half) * reach)
        shaft.close()
        drawPath(
            shaft,
            Brush.radialGradient(
                0f to spec.rayColor.copy(alpha = (if (spec.isNight) 0.15f else 0.11f) * spec.rayStrength),
                0.55f to spec.sunColor.copy(alpha = 0.05f * spec.rayStrength),
                1f to Color.Transparent,
                center = origin,
                radius = reach,
            ),
            blendMode = BlendMode.Screen,
        )
    }
}

/** Colour tint synced with the active 10-phase Day/Night cycle for ambient & game bubbles. */
/** Bubbles' own colours at any hour; a blend of 0 leaves the theme's colours untouched. */
internal val defaultBubblePalette: DayBubblePalette
    get() = DayBubblePalette(Color(0xFFD8F3FF), Color(0xFF78E2FF), Color(0xFF146BB5), Color(0xFFB3F0FF), 0f)

internal data class DayBubblePalette(
    val tint: Color,
    val rim: Color,
    val line: Color,
    val popGlow: Color,
    val blend: Float,
)

internal fun dayBubblePalette(phase: Int = currentDayPhase()): DayBubblePalette {
    val s = dayPhaseSpec(phase)
    return when (phase) {
        1 -> DayBubblePalette(Color(0xFF7CA4E8), Color(0xFF4F8DFF), Color(0xFF0E235C), Color(0xFF8CBAFF), 0.74f)
        2 -> DayBubblePalette(Color(0xFFBAC4F7), Color(0xFF8FA0FF), Color(0xFF28306E), Color(0xFFCCD4FF), 0.66f)
        3 -> DayBubblePalette(Color(0xFFFFE5C7), Color(0xFFFFC98A), Color(0xFF6B5368), Color(0xFFFFE4B5), 0.58f)
        4 -> DayBubblePalette(Color(0xFFE3F5FF), Color(0xFFFFE5A6), Color(0xFF2C7AB0), Color(0xFFFFF0C4), 0.42f)
        5 -> DayBubblePalette(Color(0xFFD8F3FF), Color(0xFF78E2FF), Color(0xFF146BB5), Color(0xFFB3F0FF), 0.34f)
        6 -> DayBubblePalette(Color(0xFFFFEDD2), Color(0xFFFFBE6E), Color(0xFF426A99), Color(0xFFFFD89C), 0.52f)
        7 -> DayBubblePalette(Color(0xFFFFE1A8), Color(0xFFFFAA4C), Color(0xFF8C4E3A), Color(0xFFFFCC75), 0.64f)
        8 -> DayBubblePalette(Color(0xFFFFBFA3), Color(0xFFFF7A45), Color(0xFF5C2654), Color(0xFFFFA670), 0.72f)
        9 -> DayBubblePalette(Color(0xFFE2ADFF), Color(0xFFC45CF0), Color(0xFF331863), Color(0xFFE88AFF), 0.72f)
        else -> DayBubblePalette(s.sunColor, s.rayColor, Color(0xFF0B3A82), Color(0xFF57D4FF), 0.74f)
    }
}
