package com.biasnil.audioforge.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.graphics.graphicsLayer
import com.biasnil.audioforge.R
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import android.os.SystemClock
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import kotlin.math.abs
import kotlin.math.floor
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize

/** The Frutiger Aero accent: glossy aqua, the colour of the sky and the water in the background. */
val AeroAccent = Color(0xFF5FD9F0)

/** True while the Frutiger Aero look is on, so panels and tiles can add their glass sheen. */
val LocalAeroStyle = compositionLocalOf { false }

/** True in the Aero 7 mix (set together with LocalAeroStyle and LocalWin7). */
val LocalAeroMix = compositionLocalOf { false }

/**
 * The Aero glass sheen on a tile: a bright gloss over its top half and a thin light rim (in the
 * Windows 7 look also the diagonal glare of Aero Glass). Nothing when Aero is off; [strength]
 * 0..1 turns it down for tiles that hold text.
 */
@Composable
fun Modifier.aeroGloss(corner: Dp, strength: Float = 1f): Modifier {
    if (!LocalAeroStyle.current || strength <= 0f) return this
    val win7 = LocalWin7.current
    return this.drawWithContent {
        drawContent()
        val r = corner.toPx()
        drawRoundRect(
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.30f * strength), Color.White.copy(alpha = 0.02f * strength)),
                startY = 0f,
                endY = size.height * 0.5f,
            ),
            size = Size(size.width, size.height * 0.5f),
            cornerRadius = CornerRadius(r, r),
        )
        if (win7) {
            // A diagonal glare from the top left corner, like the reflection on Aero Glass windows.
            val glare = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width * 0.62f, 0f)
                lineTo(0f, size.height * 0.85f)
                close()
            }
            drawPath(glare, Color.White.copy(alpha = 0.10f * strength))
        }
        drawRoundRect(
            Color.White.copy(alpha = 0.38f * strength),
            cornerRadius = CornerRadius(r, r),
            style = Stroke(1.dp.toPx()),
        )
    }
}

internal class Bubble(val size: Float, val xPhase: Float, val yPhase: Float, val xCycles: Int, val yCycles: Int, val wobble: Float)
private class Bokeh(val x: Float, val y: Float, val size: Float, val cycles: Int, val phase: Float)
private class Spark(val x: Float, val y: Float, val size: Float, val cycles: Int, val phase: Float)
private class Ribbon(val y: Float, val thick: Float, val waves: Float, val speed: Int, val phase: Float, val slope: Float, val alpha: Float)
private class Cloud(val y: Float, val size: Float, val phase: Float, val alpha: Float)

/**
 * The touches on the glass background, several at once: every finger that lands (or slides over empty
 * glass) starts its own short reaction, a glint, a water ripple or a sprouting leaf, and up to
 * [SLOTS] of them play together, so two hands can play with the water at the same time.
 */
object BackdropTouch {
    const val SLOTS = 12
    const val LIFE_MS = 960L

    internal val xs = FloatArray(SLOTS)
    internal val ys = FloatArray(SLOTS)
    internal val born = LongArray(SLOTS)
    /** 1 = a tap, less = the small ripples a sliding finger leaves behind it. */
    internal val power = FloatArray(SLOTS)
    private var next = 0

    var version by mutableIntStateOf(0)
        private set
    @Volatile var x: Float = 0f
        private set
    @Volatile var y: Float = 0f
        private set
    /** When the newest reaction started; 0 once they have all played out. */
    var atMs by mutableStateOf(0L)
        private set
    /** 0 Aero, 1 Aqua, 2 Eco, -1 = classic/no effect. */
    @Volatile var theme: Int = -1

    fun tap(x: Float, y: Float, strength: Float = 1f) {
        val now = SystemClock.uptimeMillis()
        val i = next
        next = (next + 1) % SLOTS
        xs[i] = x
        ys[i] = y
        born[i] = now
        power[i] = strength.coerceIn(0.3f, 1f)
        this.x = x
        this.y = y
        // Two fingers in the same millisecond must still change the value, so the timer notices.
        atMs = if (now > atMs) now else atMs + 1L
        version++
    }

    fun invalidate() { version++ }

    fun expire(expectedStartedAt: Long) {
        if (atMs == expectedStartedAt) {
            atMs = 0L
            version++
        }
    }
}

@Composable
internal fun BackdropTouchTimer() {
    val startedAt = BackdropTouch.atMs
    LaunchedEffect(startedAt) {
        if (startedAt > 0L) {
            // Runs from the newest touch; a newer one restarts this effect, so every reaction gets its full time.
            val until = SystemClock.uptimeMillis() + BackdropTouch.LIFE_MS
            while (SystemClock.uptimeMillis() < until) {
                BackdropTouch.invalidate()
                kotlinx.coroutines.delay(16L)
            }
            BackdropTouch.expire(startedAt)
        }
    }
}

/** Short, low-cost reactions at every point touched: a glint, a water ripple or a sprouting leaf. */
internal fun DrawScope.drawBackdropTouchEffect(nowMs: Long = SystemClock.uptimeMillis()) {
    if (BackdropTouch.atMs <= 0L) return
    for (i in 0 until BackdropTouch.SLOTS) {
        val started = BackdropTouch.born[i]
        if (started <= 0L) continue
        val age = (nowMs - started).coerceAtLeast(0L)
        if (age >= BackdropTouch.LIFE_MS) continue
        drawOneTouch(
            Offset(BackdropTouch.xs[i], BackdropTouch.ys[i]),
            age / BackdropTouch.LIFE_MS.toFloat(),
            BackdropTouch.power[i],
        )
    }
}

private fun DrawScope.drawOneTouch(c: Offset, progress: Float, power: Float) {
    val fade = 1f - progress
    val radius = (12f + 118f * progress).dp.toPx() * (0.35f + 0.65f * power)
    when (BackdropTouch.theme) {
        0 -> {
            drawCircle(Color.White.copy(alpha = 0.58f * fade), radius = radius, center = c, style = Stroke(2.dp.toPx()))
            drawCircle(Color(0xFF9CF4FF).copy(alpha = 0.50f * fade), radius = radius * 0.72f, center = c, style = Stroke(1.5.dp.toPx()))
            if (power > 0.7f) {
                for (i in 0 until 10) {
                    val a = i * (2.0 * PI / 10.0)
                    val dx = cos(a).toFloat(); val dy = sin(a).toFloat()
                    drawLine(Color.White.copy(alpha = 0.65f * fade), Offset(c.x + dx * radius * 0.78f, c.y + dy * radius * 0.78f), Offset(c.x + dx * radius * 1.03f, c.y + dy * radius * 1.03f), 2.dp.toPx(), cap = StrokeCap.Round)
                }
            }
        }
        1 -> {
            drawCircle(Color(0xFFB6F5FF).copy(alpha = 0.70f * fade), radius = radius, center = c, style = Stroke(2.dp.toPx()))
            drawCircle(Color.White.copy(alpha = 0.55f * fade), radius = radius * 0.52f, center = c, style = Stroke(1.5.dp.toPx()))
            if (power > 0.7f) {
                for (i in 0 until 5) {
                    val a = i * (2.0 * PI / 5.0) + progress * 1.4
                    val r = radius * (0.72f + (i % 2) * 0.12f)
                    drawCircle(Color.White.copy(alpha = 0.75f * fade), radius = (2f + i % 2).dp.toPx(), center = Offset(c.x + cos(a).toFloat() * r, c.y + sin(a).toFloat() * r))
                }
            }
        }
        2 -> {
            // Eco: a soft ring of dew, and a seedling that grows out of the touch, opens two leaves and then
            // lets them drift off as the ring fades.
            drawCircle(Color(0xFFD8FFC0).copy(alpha = 0.50f * fade), radius = radius * 0.85f, center = c, style = Stroke(2.dp.toPx()))
            val grow = (progress / 0.45f).coerceIn(0f, 1f)
            val ease = 1f - (1f - grow) * (1f - grow)
            val stem = 30.dp.toPx() * ease * (0.5f + 0.5f * power)
            val tip = Offset(c.x, c.y - stem)
            drawLine(Color(0xFFB8F08A).copy(alpha = 0.9f * fade), c, tip, 2.5.dp.toPx(), cap = StrokeCap.Round)
            val leaf = 13.dp.toPx() * ease * (0.5f + 0.5f * power)
            val sway = sin(progress * 9f) * 4f
            rotate(degrees = -48f + sway, pivot = tip) {
                drawOval(Color(0xFF7BE05A).copy(alpha = 0.92f * fade), topLeft = Offset(tip.x - leaf * 0.38f, tip.y - leaf * 1.7f), size = Size(leaf * 0.76f, leaf * 1.7f))
            }
            rotate(degrees = 48f - sway, pivot = tip) {
                drawOval(Color(0xFF55C848).copy(alpha = 0.92f * fade), topLeft = Offset(tip.x - leaf * 0.38f, tip.y - leaf * 1.7f), size = Size(leaf * 0.76f, leaf * 1.7f))
            }
            if (progress > 0.35f) {
                val spread = (progress - 0.35f) / 0.65f
                for (k in 0 until 3) {
                    val a = -PI / 2 + (k - 1) * 0.9 + sin(progress * 5f + k) * 0.2
                    val d = 26.dp.toPx() + 52.dp.toPx() * spread
                    drawCircle(Color.White.copy(alpha = 0.7f * fade), radius = 2.2.dp.toPx(), center = Offset(tip.x + cos(a).toFloat() * d, tip.y + sin(a).toFloat() * d - 14.dp.toPx() * spread))
                }
            }
        }
        3 -> {
            // Aurora: a ring of cold light and a pillar of aurora that rises out of the touch and thins away,
            // with a few sparks drifting up inside it.
            drawCircle(Color(0xFF7FFFD4).copy(alpha = 0.55f * fade), radius = radius, center = c, style = Stroke(2.dp.toPx()))
            drawCircle(Color(0xFFA9B8FF).copy(alpha = 0.40f * fade), radius = radius * 0.62f, center = c, style = Stroke(1.5.dp.toPx()))
            val rise = (progress / 0.6f).coerceIn(0f, 1f)
            val len = 150.dp.toPx() * (1f - (1f - rise) * (1f - rise)) * (0.5f + 0.5f * power)
            drawRect(
                Brush.verticalGradient(listOf(Color(0xFF7FFFD4).copy(alpha = 0f), Color(0xFF7FFFD4).copy(alpha = 0.55f * fade)), startY = c.y - len, endY = c.y),
                topLeft = Offset(c.x - 5.dp.toPx(), c.y - len),
                size = Size(10.dp.toPx(), len),
            )
            for (k in 0 until 4) {
                val y = c.y - len * ((progress * 1.6f + k * 0.25f) % 1f)
                drawCircle(Color.White.copy(alpha = 0.8f * fade), radius = 1.8.dp.toPx(), center = Offset(c.x + sin(progress * 6f + k * 1.7f) * 9.dp.toPx(), y))
            }
        }
        4 -> {
            // Metro: flat and graphic. A thick flat ring, and a flower that grows on a stem and opens.
            drawCircle(Color(0xFFE8368F).copy(alpha = 0.80f * fade), radius = radius * 0.8f, center = c, style = Stroke(4.dp.toPx()))
            val grow = (progress / 0.5f).coerceIn(0f, 1f)
            val ease = 1f - (1f - grow) * (1f - grow)
            val stem = 34.dp.toPx() * ease * (0.5f + 0.5f * power)
            val tip = Offset(c.x, c.y - stem)
            drawLine(Color(0xFF17191C).copy(alpha = 0.9f * fade), c, tip, 3.dp.toPx(), cap = StrokeCap.Round)
            val pr = 11.dp.toPx() * ease * (0.6f + 0.4f * power)
            rotate(degrees = progress * 200f, pivot = tip) {
                for (k in 0 until 5) {
                    val a = k * (2.0 * PI / 5.0)
                    drawCircle(Color(if (k % 2 == 0) 0xFFE8368F else 0xFF1FB5C9).copy(alpha = 0.95f * fade), radius = pr * 0.55f, center = Offset(tip.x + cos(a).toFloat() * pr * 0.75f, tip.y + sin(a).toFloat() * pr * 0.75f))
                }
            }
            drawCircle(Color(0xFFFFC93C).copy(alpha = fade), radius = pr * 0.38f, center = tip)
        }
        5 -> {
            // Dark Aero: a cyan glass shockwave and a black glass diamond that spins out and fades, with sharp glints.
            drawCircle(Color(0xFF38D6FF).copy(alpha = 0.65f * fade), radius = radius, center = c, style = Stroke(2.dp.toPx()))
            drawCircle(Color.White.copy(alpha = 0.35f * fade), radius = radius * 0.55f, center = c, style = Stroke(1.dp.toPx()))
            val half = (8f + 26f * progress).dp.toPx() * (0.5f + 0.5f * power)
            rotate(degrees = 45f + progress * 240f, pivot = c) {
                drawRect(Color(0xFF0A0B0E).copy(alpha = 0.85f * fade), topLeft = Offset(c.x - half, c.y - half), size = Size(2f * half, 2f * half))
                drawRect(Color.White.copy(alpha = 0.75f * fade), topLeft = Offset(c.x - half, c.y - half), size = Size(2f * half, 2f * half), style = Stroke(1.5.dp.toPx()))
            }
            for (k in 0 until 4) {
                val a = k * (PI / 2.0) + progress * 1.2
                drawLine(Color.White.copy(alpha = 0.8f * fade), Offset(c.x + cos(a).toFloat() * radius * 0.9f, c.y + sin(a).toFloat() * radius * 0.9f), Offset(c.x + cos(a).toFloat() * radius * 1.12f, c.y + sin(a).toFloat() * radius * 1.12f), 2.dp.toPx(), cap = StrokeCap.Round)
            }
        }
        7 -> {
            // Neo: a chrome shockwave, a ring of lavender light and sparks thrown off the glass.
            drawCircle(Color(0xFFCFE6FF).copy(alpha = 0.60f * fade), radius = radius, center = c, style = Stroke(1.6.dp.toPx()))
            drawCircle(Color(0xFF9C8CFF).copy(alpha = 0.50f * fade), radius = radius * 0.66f, center = c, style = Stroke(1.4.dp.toPx()))
            drawCircle(Color(0xFFFFFFFF).copy(alpha = 0.28f * fade), radius = radius * 0.30f, center = c)
            for (k in 0 until 10) {
                val a = k * (2.0 * PI / 10.0) + progress * 1.1
                val d = radius * (0.45f + 0.85f * progress)
                val q = Offset(c.x + cos(a).toFloat() * d, c.y + sin(a).toFloat() * d)
                drawCircle(Color.White.copy(alpha = 0.85f * fade), radius = (1.6f + (k % 3)).dp.toPx(), center = q)
            }
        }
        6 -> {
            // Technozen: a lime ring and little white cubes that pop out of the touch and tumble away.
            drawCircle(Color(0xFFB6F23A).copy(alpha = 0.65f * fade), radius = radius * 0.85f, center = c, style = Stroke(3.dp.toPx()))
            drawCircle(Color.White.copy(alpha = 0.55f * fade), radius = radius * 0.5f, center = c, style = Stroke(1.5.dp.toPx()))
            for (k in 0 until 6) {
                val a = k * (2.0 * PI / 6.0) + 0.4
                val d = radius * (0.35f + 0.9f * progress)
                val q = Offset(c.x + cos(a).toFloat() * d, c.y + sin(a).toFloat() * d - 10.dp.toPx() * progress)
                val sz = 5.dp.toPx() * (1f - 0.4f * progress)
                rotate(degrees = progress * 300f + k * 40f, pivot = q) {
                    drawRoundRect(Color.White.copy(alpha = 0.92f * fade), topLeft = Offset(q.x - sz, q.y - sz), size = Size(2f * sz, 2f * sz), cornerRadius = androidx.compose.ui.geometry.CornerRadius(sz * 0.3f))
                }
            }
        }
    }
}

/**
 * The seven big glass bubbles shared by the Aero, Aqua and Eco looks: five different sizes
 * (diameter in dp), each with its own start point and drift.
 */
internal val AERO_BUBBLES = listOf(
    Bubble(250f, 0.10f, 0.00f, 1, 1, 0.00f),
    Bubble(200f, 0.55f, 0.35f, 1, 1, 0.30f),
    Bubble(160f, 0.80f, 0.65f, 1, 1, 0.60f),
    Bubble(120f, 0.30f, 0.85f, 1, 1, 0.90f),
    Bubble(90f, 0.65f, 0.20f, 1, 1, 0.15f),
    Bubble(200f, 0.90f, 0.50f, 1, 1, 0.45f),
    Bubble(120f, 0.45f, 0.75f, 1, 1, 0.70f),
)

/**
 * Draws the bubbles: each slides in a straight line and turns around at the screen edges. Tap one
 * and it pops; a few seconds later a new one grows back. Only the copy of the background that is
 * really on screen and moving ([animated]) tells [AeroBubbles] where they are.
 */
internal fun DrawScope.drawBubbleField(bubbles: List<Bubble>, tb: Float, animated: Boolean) {
    val w = size.width
    val h = size.height
    val now = SystemClock.uptimeMillis()
    AeroBubbles.version // read so a pop redraws even when the clocks are standing still
    // Hide background bubbles during rhythm games to keep the playfield clear and lightweight.
    if (BeatBubbles.gameMode || BackdropPolicy.minigamePage || AeroSounds.minigameActive || AeroBubbles.bubbleLook == 0) {
        for (i in 0 until AeroBubbles.COUNT) AeroBubbles.alive[i] = false
        return
    }
    val seconds = tb * 240f
    bubbles.forEachIndexed { index, b ->
        val visible = AeroBubbles.bubbleLook == 2 || index == 0 || index == 3 || index == 5
        if (!visible) {
            AeroBubbles.alive[index] = false
            return@forEachIndexed
        }
        val calmScale = if (AeroBubbles.bubbleLook == 1) 0.56f else 1f
        val rBase = b.size.dp.toPx() / 2f * calmScale
        val dockReserve = minOf(h * 0.22f, 170.dp.toPx())
        val playH = (h - dockReserve).coerceAtLeast(rBase * 2.5f)
        val x = rBase + bounce(b.xPhase + tb * b.xCycles) * (w - 2f * rBase).coerceAtLeast(0f)
        val y = rBase + bounce(b.yPhase + tb * b.yCycles) * (playH - 2f * rBase).coerceAtLeast(0f)
        val edgeScale = ((playH - y) / (rBase * 1.4f)).coerceIn(0.62f, 1f)
        val r = rBase * edgeScale
        val c = Offset(x, y)
        val age = now - AeroBubbles.poppedAt[index]
        val popped = AeroBubbles.poppedAt[index] != 0L
        // Only the copy of the background that is really on screen and moving fills these in.
        if (animated) {
            AeroBubbles.xs[index] = x
            AeroBubbles.ys[index] = y
            AeroBubbles.rs[index] = r
            AeroBubbles.lastDrawMs = now
        }
        when {
            !popped || age >= AeroBubbles.POP_MS + AeroBubbles.GONE_MS + AeroBubbles.GROW_MS -> {
                AeroBubbles.alive[index] = true
                drawGlassBubble(c, r, seconds, b.wobble)
            }
            age < AeroBubbles.POP_MS -> {
                AeroBubbles.alive[index] = false
                drawPop(c, r, age.toFloat() / AeroBubbles.POP_MS, BackdropTouch.theme)
            }
            age < AeroBubbles.POP_MS + AeroBubbles.GONE_MS -> AeroBubbles.alive[index] = false
            else -> {
                // Growing back: starts small and settles.
                val g = (age - AeroBubbles.POP_MS - AeroBubbles.GONE_MS).toFloat() / AeroBubbles.GROW_MS
                val eased = 1f - (1f - g) * (1f - g)
                AeroBubbles.alive[index] = g > 0.7f
                drawGlassBubble(c, r * (0.15f + 0.85f * eased), seconds, b.wobble)
            }
        }
    }
}

/**
 * Frutiger Aero: a glossy sky fading from blue to aqua, a bright sun with light rays and lens
 * flare, slow clouds, glowing green hills, soft bokeh, twinkling sparkles and a few huge glass
 * bubbles that drift very slowly and bounce off the screen edges now and then. The sky, rays and
 * hills never change, so they are drawn once; a 60 second clock drives the moving parts and a 4
 * minute one the bubbles (each repeats a whole number of times, so both loop without a jump).
 * They are read only while drawing, so nothing recomposes.
 */
@Composable
fun FrutigerAeroBackground(
    modifier: Modifier = Modifier,
    /** A bright daytime sky instead of the night one (Settings -> Appearance -> Light). */
    light: Boolean = false,
    /** Laid over everything so text stays readable; see [glassVeil]. */
    veil: Color = Color.Black.copy(alpha = 0.12f),
    /** The accent chosen in Settings > Appearance (a custom colour, or the playing cover's); the sky takes some of it. */
    tint: Color? = null,
    /** Suppress the legacy field when this artwork is a frozen underlay beneath the shared field. */
    showBubbles: Boolean = true,
    /** Suppress duplicate tap ripples when this artwork is only a decorative underlay. */
    showTouchEffects: Boolean = true,
    /** Keep the normal readability wash, except when the artwork is used as a rich underlay. */
    dimBackground: Boolean = true,
    /** Do not start a second touch observer for a decorative underlay. */
    listenToTouch: Boolean = true,
) {
    val bubbles = AERO_BUBBLES
    if (listenToTouch) BackdropTouchTimer()
    val sparks = remember {
        val random = Random(5)
        List(34) { Spark(random.nextFloat(), random.nextFloat(), 3f + random.nextFloat() * 5f, 2 + random.nextInt(5), random.nextFloat()) }
    }
    val bokeh = remember {
        val random = Random(41)
        List(9) { Bokeh(random.nextFloat(), random.nextFloat(), 16f + random.nextFloat() * 30f, 1 + random.nextInt(3), random.nextFloat()) }
    }
    val clouds = remember {
        listOf(
            Cloud(0.11f, 54f, 0.10f, 0.34f),
            Cloud(0.19f, 46f, 0.46f, 0.28f),
            Cloud(0.25f, 40f, 0.80f, 0.24f),
        )
    }
    val ribbons = remember {
        listOf(
            Ribbon(0.18f, 0.10f, 1.3f, 1, 0.0f, 0.10f, 0.20f),
            Ribbon(0.42f, 0.14f, 1.8f, 2, 0.4f, -0.06f, 0.16f),
            Ribbon(0.66f, 0.09f, 1.1f, 1, 0.7f, 0.08f, 0.18f),
        )
    }
    val ribbonPath = remember { Path() }
    val animated = LocalBackdropAnimated.current
    val (clock, bubbleClock) = rememberSceneClocks("aero")

    val oldBackdrop = ImageBitmap.imageResource(R.drawable.bg_aero)
    Spacer(
        modifier.fillMaxSize().cachedLayer().drawWithCache {
            val w = size.width
            val h = size.height
            val dstSize = IntSize(w.toInt(), h.toInt())
            val skyOverlay = Brush.verticalGradient(
                0f to Color(0xFF0847B8).copy(alpha = 0.16f),
                0.34f to Color(0xFF2284E6).copy(alpha = 0.16f),
                0.62f to Color(0xFF7CCBFF).copy(alpha = 0.13f),
                0.80f to Color(0xFFD6F3FF).copy(alpha = 0.12f),
                1f to Color(0xFFF2FFF2).copy(alpha = 0.14f),
            )
            val sun = Offset(w * 0.2f, h * 0.064f)
            val sunRadius = w * 0.62f
            val sunHalo = Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.95f), Color(0xFFDDF6FF).copy(alpha = 0.50f), Color.Transparent),
                center = sun,
                radius = sunRadius,
            )
            val mid = Offset(w * 0.5f, h * 0.5f)
            val flares = listOf(0.32f to 14f, 0.55f to 26f, 0.78f to 10f).mapIndexed { i, (k, r) ->
                Triple(
                    Offset(sun.x + (mid.x - sun.x) * k * 1.6f, sun.y + (mid.y - sun.y) * k * 1.6f),
                    r.dp.toPx(),
                    Color(if (i == 1) 0xFFBFF0FF else 0xFFFFFFFF).copy(alpha = 0.16f),
                )
            }
            val hillColours = listOf(
                listOf(Color(0xFF7FE0C4), Color(0xFF3FB59A)),
                listOf(Color(0xFF5DD85A), Color(0xFF1F9A3C)),
            )
            val hills = (0 until 2).map { layer ->
                val steps = 56
                val hill = Path().apply {
                    moveTo(0f, h)
                    for (i in 0..steps) {
                        val u = i / steps.toFloat()
                        lineTo(u * w, aeroHill(layer, u) * h)
                    }
                    lineTo(w, h)
                    close()
                }
                val crest = Path().apply {
                    for (i in 0..steps) {
                        val u = i / steps.toFloat()
                        if (i == 0) moveTo(0f, aeroHill(layer, 0f) * h) else lineTo(u * w, aeroHill(layer, u) * h)
                    }
                }
                val brush = Brush.verticalGradient(
                    hillColours[layer],
                    startY = (aeroHill(layer, 0.5f) - 0.06f) * h,
                    endY = h,
                )
                Triple(hill, crest, brush)
            }
            val glossBrush = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.30f), Color.Transparent),
                startY = h * 0.86f,
                endY = h * 0.99f,
            )
            val hazeBrush = Brush.verticalGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = 0.35f), Color.Transparent),
                startY = h * 0.62f,
                endY = h * 0.78f,
            )
            val sunCorePx = 22.dp.toPx()
            val sunRingPx = 46.dp.toPx()
            val sunRingStroke = Stroke(2.dp.toPx())
            val flareStroke = Stroke(1.dp.toPx())
            val crestStroke = Stroke(2.5.dp.toPx())

            onDrawBehind {
                drawImage(oldBackdrop, dstSize = dstSize)
                drawRect(skyOverlay)
                drawCircle(sunHalo, radius = sunRadius, center = sun)
                flares.forEach { (c, r, col) ->
                    drawCircle(col, radius = r, center = c)
                    drawCircle(Color.White.copy(alpha = 0.22f), radius = r, center = c, style = flareStroke)
                }
                listOf(Triple(0.69f, 0xFF9CC4E8, 1.3f), Triple(0.73f, 0xFF6E9FC8, 4.1f)).forEach { (base, argb, p) ->
                    val range = Path()
                    range.moveTo(0f, h)
                    for (i in 0..90) {
                        val u = i / 90f
                        val peak = 0.065f * (1f - abs(sin(u * 5.3f + p))) + 0.022f * (1f - abs(sin(u * 14f + p * 2f))) + 0.004f * sin(u * 61f)
                        range.lineTo(u * w, (base - peak) * h)
                    }
                    range.lineTo(w, h)
                    range.close()
                    drawPath(range, Brush.verticalGradient(listOf(Color(argb), Color(0xFFCDE9F5)), startY = (base - 0.08f) * h, endY = (base + 0.02f) * h))
                }
                hills.forEachIndexed { layer, (hill, _, brush) ->
                    drawPath(hill, brush)
                    if (layer == 0) {
                        for (q in 0 until 27) {
                            val u = ((q / 3) * 0.117f + (q % 3) * 0.024f + 0.03f) % 1f
                            val r = (4 + q * 5 % 6).dp.toPx()
                            val top = Offset(u * w, aeroHill(0, u) * h - r * 0.7f)
                            drawLine(Color(0xFF4A3622), top, Offset(top.x, top.y + r * 1.5f), r * 0.22f)
                            drawCircle(Color(0xFF1F6B3A), r, top)
                            drawCircle(Color(0xFF3E9A4A), r * 0.7f, top + Offset(-r * 0.22f, -r * 0.22f))
                        }
                    } else {
                        for (q in 0 until 220) {
                            val u = (q * 0.618f) % 1f
                            val deep = (q * 0.377f) % 1f
                            val foot = Offset(u * w, (aeroHill(1, u) + 0.004f + deep * 0.13f) * h)
                            val len = (5f + deep * 12f).dp.toPx()
                            val tip = Offset(foot.x + (q % 5 - 2) * len * 0.18f, foot.y - len)
                            drawLine(Color(0xFF2C7A30), foot, tip, 1.4.dp.toPx(), StrokeCap.Round)
                            if (q % 4 == 0) drawCircle(if (q % 8 == 0) Color.White else Color(0xFFFFE15A), (1.2f + deep * 2f).dp.toPx(), tip)
                        }
                    }
                }
                drawRect(hazeBrush, topLeft = Offset(0f, h * 0.62f), size = Size(w, h * 0.16f))
                if (tint != null) drawRect(tint.copy(alpha = 0.22f))
                if (!light && dimBackground) drawRect(Color(0xFF03122A).copy(alpha = 0.24f))
            }
        },
    )

    // Layer 2: everything that moves.
    Spacer(
        Modifier.fillMaxSize().drawWithCache {
            val w = size.width
            val h = size.height
            val unitCloudBrush = Brush.radialGradient(
                listOf(Color.White, Color.Transparent),
                center = Offset.Zero,
                radius = 1f,
            )
            val ribbonBrushes = ribbons.map { ribbon ->
                val topY = ribbon.y * h
                val thick = ribbon.thick * h
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF9FE3FF).copy(alpha = 0.0f),
                        Color(0xFF9FE3FF).copy(alpha = ribbon.alpha),
                        Color(0xFF9FE3FF).copy(alpha = 0.0f),
                    ),
                    startY = topY - h * 0.08f,
                    endY = topY + thick + h * 0.08f,
                )
            }
            val oneDp = 1.dp.toPx()
            val thinStroke = Stroke(oneDp)

            onDrawBehind {
                val t = clock.value
                val tb = bubbleClock.value
                clouds.forEach { cloud ->
                    val r = cloud.size.dp.toPx()
                    val span = w + r * 5.2f
                    val x = ((cloud.phase + t * 0.6f) % 1f) * span - r * 2.6f
                    val y = cloud.y * h
                    val puffs = arrayOf(
                        Triple(x - r * 1.1f, y + r * 0.16f, r * 0.62f),
                        Triple(x - r * 0.45f, y - r * 0.10f, r * 0.78f),
                        Triple(x + r * 0.25f, y - r * 0.20f, r * 0.90f),
                        Triple(x + r * 0.95f, y + r * 0.04f, r * 0.70f),
                        Triple(x + r * 1.45f, y + r * 0.22f, r * 0.52f),
                    )
                    puffs.forEach { (px, py, pr) ->
                        translate(px, py) {
                            scale(pr, pr * 0.68f, pivot = Offset.Zero) {
                                drawCircle(unitCloudBrush, radius = 1f, center = Offset.Zero, alpha = cloud.alpha)
                            }
                        }
                    }
                }
                ribbons.forEachIndexed { index, ribbon ->
                    ribbonPath.reset()
                    val steps = 28
                    val topY = ribbon.y * h
                    val thick = ribbon.thick * h
                    for (i in 0..steps) {
                        val x = w * i / steps
                        val u = i.toFloat() / steps
                        val y = topY + sin(2.0 * PI * (u * ribbon.waves + t * ribbon.speed + ribbon.phase)).toFloat() * h * 0.05f + u * h * ribbon.slope
                        if (i == 0) ribbonPath.moveTo(x, y) else ribbonPath.lineTo(x, y)
                    }
                    for (i in steps downTo 0) {
                        val x = w * i / steps
                        val u = i.toFloat() / steps
                        val y = topY + thick * (0.6f + 0.4f * sin(2.0 * PI * (u + index * 0.3f)).toFloat()) +
                            sin(2.0 * PI * (u * ribbon.waves + t * ribbon.speed + ribbon.phase + 0.08)).toFloat() * h * 0.05f + u * h * ribbon.slope
                        ribbonPath.lineTo(x, y)
                    }
                    ribbonPath.close()
                    drawPath(ribbonPath, ribbonBrushes[index])
                }
                bokeh.forEach { b ->
                    val pulse = 0.5f + 0.5f * sin(2.0 * PI * (t * b.cycles + b.phase)).toFloat()
                    val c = Offset(b.x * w, b.y * h)
                    val r = b.size.dp.toPx()
                    drawCircle(Color(0xFFD8F7FF).copy(alpha = 0.03f + 0.07f * pulse), radius = r, center = c)
                    drawCircle(Color.White.copy(alpha = 0.05f + 0.10f * pulse), radius = r, center = c, style = thinStroke)
                }
                // A small flock crossing the sky, wings beating.
                for (k in 0 until if (light) 5 else 0) {
                    val u = (t + k * 0.012f + (k % 2) * 0.008f) % 1f
                    val x = w * (u * 1.3f - 0.15f)
                    val y = h * (0.27f + (k % 3) * 0.014f) + sin(2.0 * PI * (t * 6f + k * 0.3f)).toFloat() * 6.dp.toPx()
                    val span = (6 + k % 3 * 2).dp.toPx()
                    val lift = sin(2.0 * PI * (t * 150f + k * 0.23f)).toFloat() * span * 0.5f
                    ribbonPath.reset()
                    ribbonPath.moveTo(x - span, y - lift)
                    ribbonPath.quadraticBezierTo(x - span * 0.5f, y - span * 0.35f - lift * 0.4f, x, y)
                    ribbonPath.quadraticBezierTo(x + span * 0.5f, y - span * 0.35f - lift * 0.4f, x + span, y - lift)
                    drawPath(ribbonPath, Color(0xCC1D4F7A), style = thinStroke)
                }
                if (!light) nightfall(t, Offset(size.width * 0.2f, size.height * 0.064f), true, Color(0xFFFFE27A), 0.74f, 0.97f)
                aeroVisitors(t, light)
        aeroRare(t, light)
                daylight(light)
        drawRect(veil)
                if (showBubbles) drawBubbleField(bubbles, tb, animated)
                if (showTouchEffects) {
                    BackdropTouch.version
                    drawBackdropTouchEffect()
                }
                sparks.forEach { s ->
                    val twinkle = 0.5f + 0.5f * sin(2.0 * PI * (t * s.cycles + s.phase)).toFloat()
                    val alpha = twinkle * twinkle * 0.9f
                    val r = s.size.dp.toPx() * 0.55f
                    val c = Offset(s.x * w, (0.86f + s.y * 0.13f) * h)
                    drawCircle(Color.White.copy(alpha = alpha), radius = r * 0.45f, center = c)
                    drawLine(Color.White.copy(alpha = alpha * 0.8f), Offset(c.x - r, c.y), Offset(c.x + r, c.y), strokeWidth = oneDp)
                    drawLine(Color.White.copy(alpha = alpha * 0.8f), Offset(c.x, c.y - r), Offset(c.x, c.y + r), strokeWidth = oneDp)
                }
            }
        },
    )
}

/** Where the top of an Aero hill is (0..1 of the screen's height) at [u] (0..1 across); layer 0 is the far one. */
private fun aeroHill(layer: Int, u: Float): Float = when (layer) {
    0 -> 0.72f + 0.035f * sin(u * 4.2f + 0.4f) + 0.012f * sin(u * 10f + 2f)
    else -> 0.85f + 0.040f * sin(u * 3.0f + 3.3f) + 0.010f * sin(u * 8f + 1f)
}

/** 0..1..0 as [u] grows: a straight run to one edge, a sharp turn, and a straight run back. */
private fun bounce(u: Float): Float = 1f - abs(2f * (u - floor(u)) - 1f)


/**
 * One soap bubble, drawn the way a real one looks: almost clear in the middle and brighter towards
 * the edge, a thin film of shifting rainbow colour that slowly turns, a big window reflection and a
 * small one on the far side, and a body that wobbles a little as it floats. [seconds] drives the
 * film and the wobble, [phase] makes each bubble's wobble different.
 */
internal fun DrawScope.drawGlassBubble(c: Offset, r: Float, seconds: Float, phase: Float) {
    // Sync every bubble's tint, rim, contour, iridescence, AND light angle with the 10-phase sky + theme!
    val vibe = AeroBubbles.vibe
    val skin = AeroBubbles.skin
    val wobble = 0.028f * sin(2.0 * PI * (seconds / 7f + phase)).toFloat()
    val spec = dayPhaseSpec(currentDayPhase())
    val dayPal = dayBubblePalette()

    val baseTint = when (skin) {
        1 -> Color(0xFFDDC8FF) // Aurora: violet-mint glass
        2 -> Color(0xFFCDE2FF) // Metro: architectural slate-blue glass
        3 -> Color(0xFF9AC5E8) // Dark Aero: smoked obsidian chrome
        4 -> Color(0xFFDCFFB0) // Technozen: crisp lime-jade crystal
        5 -> Color(0xFFCAF5BE) // Eco: sunlit botanical dew
        6 -> Color(0xFF9BF2FF) // Aqua: tropical reef lagoon
        7 -> Color(0xFFEAECEF) // Classic: silver hi-fi crystal
        else -> Color(0xFFC2F0FF) // Aero: jewel aqua soap glass
    }
    val baseRim = when (skin) {
        1 -> Color(0xFF66FFD8)
        2 -> Color(0xFF5FA6FF)
        3 -> Color(0xFF47DBFF)
        4 -> Color(0xFFA8F52E)
        5 -> Color(0xFF66E066)
        6 -> Color(0xFF2EDBF5)
        7 -> Color(0xFFBAC4D4)
        else -> Color(0xFF68DCFF)
    }
    val baseLine = when (skin) {
        1 -> Color(0xFF4A3B8F)
        2 -> Color(0xFF1E3A6E)
        3 -> Color(0xFF0A1D38)
        4 -> Color(0xFF3E6B0C)
        5 -> Color(0xFF235C23)
        6 -> Color(0xFF0B5878)
        7 -> Color(0xFF5A6575)
        else -> Color(0xFF1B70A6)
    }

    val tint = lerp(lerp(baseTint, dayPal.tint, dayPal.blend), vibe ?: baseTint, if (vibe != null) 0.16f else 0f)
    val rim = lerp(lerp(baseRim, dayPal.rim, dayPal.blend), vibe ?: baseRim, if (vibe != null) 0.22f else 0f)
    val line = lerp(baseLine, dayPal.line, dayPal.blend * 0.8f)

    // Real sun/moon directional offset so specular dome & caustic lens track the active sky phase!
    val lx = (spec.sunX - 0.5f) * 0.7f - 0.18f
    val ly = (spec.sunY - 0.45f) * 0.5f - 0.22f
    val normL = kotlin.math.hypot(lx, ly).coerceAtLeast(0.01f)
    val sunDx = lx / normL
    val sunDy = ly / normL
    val focus = Offset(c.x - sunDx * r * 0.42f, c.y - sunDy * r * 0.42f)
    val hlCenter = Offset(c.x + sunDx * r * 0.36f, c.y + sunDy * r * 0.36f)
    val shimmerDeg = (seconds * 18f + phase * 360f) % 360f
    val night = spec.isNight

    scale(1f + wobble, 1f - wobble, pivot = c) {
        // 1. Soft atmospheric ambient aura around the glass sphere.
        drawCircle(
            Brush.radialGradient(
                0.55f to rim.copy(alpha = if (night) 0.22f else 0.14f),
                1f to Color.Transparent,
                center = c,
                radius = r * 1.38f,
            ),
            radius = r * 1.38f,
            center = c,
        )

        // 2. Volumetric thick-walled glass sphere body (clear center, pearlescent thick rim).
        drawCircle(
            Brush.radialGradient(
                0f to tint.copy(alpha = if (night) 0.08f else 0.04f),
                0.58f to tint.copy(alpha = if (night) 0.14f else 0.08f),
                0.84f to lerp(Color.White, tint, 0.45f).copy(alpha = if (night) 0.24f else 0.22f),
                0.95f to lerp(Color.White, rim, 0.35f).copy(alpha = if (night) 0.50f else 0.46f),
                1f to rim.copy(alpha = if (night) 0.56f else 0.44f),
                center = c,
                radius = r,
            ),
            radius = r,
            center = c,
        )

        // 3. Bespoke theme artwork tucked softly inside the glass sphere (before specular top gloss!).
        skinMarks(skin, c, r, seconds, tint, rim, line, vibe, spec)

        // 4. Internal caustic bounce pool refracted onto the far wall of the sphere.
        drawCircle(
            Brush.radialGradient(
                0f to lerp(Color.White, spec.sunColor, 0.5f).copy(alpha = if (night) 0.42f else 0.38f),
                0.55f to rim.copy(alpha = 0.18f),
                1f to Color.Transparent,
                center = focus,
                radius = r * 0.60f,
            ),
            radius = r * 0.60f,
            center = focus,
        )

        // 5. Thin-film soap iridescence rainbow arcs slowly rotating along the curved glass rim.
        val rainbow = listOf(
            Color(0xFF7CE8FF),
            Color(0xFFB48CFF),
            Color(0xFFFF8EC8),
            Color(0xFFFFDC7A),
        )
        for (k in 0..2) {
            val iridCol = lerp(rainbow[(k + skin) % rainbow.size], rim, 0.35f)
            drawArc(
                color = iridCol.copy(alpha = if (night) 0.40f else 0.34f),
                startAngle = shimmerDeg + k * 118f,
                sweepAngle = 52f,
                useCenter = false,
                topLeft = Offset(c.x - r * 0.93f, c.y - r * 0.93f),
                size = Size(r * 1.86f, r * 1.86f),
                style = Stroke((r * 0.055f).coerceAtLeast(1.2.dp.toPx()), cap = StrokeCap.Round),
            )
        }

        // 6. Crisp outer Fresnel contour & luminous white edge ring.
        drawCircle(line.copy(alpha = if (night) 0.28f else 0.20f), radius = r + 1.dp.toPx(), center = c, style = Stroke(1.1.dp.toPx()))
        drawCircle(lerp(Color.White, rim, if (night) 0.46f else 0.22f).copy(alpha = if (night) 0.66f else 0.72f), radius = r, center = c, style = Stroke(1.3.dp.toPx()))

        // 7. Glossy Frutiger Aero dome specular reflection facing the sky's sun/moon.
        drawCircle(
            Brush.radialGradient(
                0f to Color.White.copy(alpha = 0.80f),
                0.45f to lerp(Color.White, spec.sunColor, 0.45f).copy(alpha = 0.30f),
                1f to Color.Transparent,
                center = hlCenter,
                radius = r * 0.34f,
            ),
            radius = r * 0.34f,
            center = hlCenter,
        )
        // Curved window highlight arc + secondary slit + sharp pinpoint twinkle.
        drawArc(
            Color.White.copy(alpha = 0.92f),
            startAngle = 196f,
            sweepAngle = 58f,
            useCenter = false,
            topLeft = Offset(c.x - r * 0.74f, c.y - r * 0.74f),
            size = Size(r * 1.48f, r * 1.48f),
            style = Stroke((r * 0.075f).coerceAtLeast(1.2.dp.toPx()), cap = StrokeCap.Round),
        )
        drawArc(
            Color.White.copy(alpha = 0.50f),
            startAngle = 264f,
            sweepAngle = 22f,
            useCenter = false,
            topLeft = Offset(c.x - r * 0.74f, c.y - r * 0.74f),
            size = Size(r * 1.48f, r * 1.48f),
            style = Stroke((r * 0.038f).coerceAtLeast(0.8.dp.toPx()), cap = StrokeCap.Round),
        )
        drawCircle(Color.White.copy(alpha = 0.96f), radius = (r * 0.045f).coerceAtLeast(1.2.dp.toPx()), center = Offset(c.x - r * 0.40f, c.y - r * 0.48f))
        // Opposite bottom-right horizon reflection arc.
        drawArc(
            lerp(Color.White, spec.sunColor, 0.35f).copy(alpha = 0.48f),
            startAngle = 22f,
            sweepAngle = 52f,
            useCenter = false,
            topLeft = Offset(c.x - r * 0.84f, c.y - r * 0.84f),
            size = Size(r * 1.68f, r * 1.68f),
            style = Stroke((r * 0.048f).coerceAtLeast(0.9.dp.toPx()), cap = StrokeCap.Round),
        )
    }
}

/**
 * Redone bespoke artwork tucked inside each theme's glass bubble:
 * Aurora ribbons + stars, Metro Live Tiles, Dark Aero neon horizon, Technozen radar nodes,
 * Eco translucent veined leaf + dew drop, Aqua caustics + micro-bubbles, Classic vinyl grooves,
 * and Aero floating micro-spheres + prism glint.
 */
private fun DrawScope.skinMarks(
    skin: Int,
    c: Offset,
    r: Float,
    seconds: Float,
    tint: Color,
    rim: Color,
    line: Color,
    vibe: Color?,
    spec: DayPhaseSpec,
) {
    val t = seconds * 0.45f
    when (skin) {
        1 -> {
            // Aurora: silky dual polar curtains curving inside the sphere + 3 twinkling starlight dots.
            val p1 = Path().apply {
                moveTo(c.x - r * 0.72f, c.y + r * 0.14f)
                cubicTo(
                    c.x - r * 0.25f, c.y - r * (0.48f + 0.12f * sin(t).toFloat()),
                    c.x + r * 0.22f, c.y + r * (0.36f + 0.10f * cos(t * 0.9f).toFloat()),
                    c.x + r * 0.70f, c.y - r * 0.20f,
                )
            }
            val p2 = Path().apply {
                moveTo(c.x - r * 0.64f, c.y + r * 0.40f)
                cubicTo(
                    c.x - r * 0.18f, c.y - r * 0.08f,
                    c.x + r * 0.24f, c.y + r * 0.50f,
                    c.x + r * 0.66f, c.y + r * 0.10f,
                )
            }
            drawPath(p1, lerp(Color(0xFF5CFFD0), rim, 0.35f).copy(alpha = 0.48f), style = Stroke(r * 0.13f, cap = StrokeCap.Round))
            drawPath(p2, lerp(Color(0xFFB48CFF), spec.rayColor, 0.35f).copy(alpha = 0.42f), style = Stroke(r * 0.09f, cap = StrokeCap.Round))
            listOf(Offset(-0.32f, -0.34f), Offset(0.36f, -0.26f), Offset(0.12f, 0.32f)).forEachIndexed { idx, off ->
                val tw = 0.5f + 0.5f * sin(t * 2.2f + idx * 1.9f).toFloat()
                drawCircle(Color.White.copy(alpha = 0.85f * tw), radius = r * 0.042f, center = Offset(c.x + off.x * r, c.y + off.y * r))
            }
        }
        2 -> {
            // Metro: sleek crisp translucent 2x2 Live Tiles floating softly inside the glass.
            val tileSize = r * 0.34f
            val gap = r * 0.09f
            val colors = listOf(
                lerp(Color(0xFF2CC5FF), rim, 0.45f),
                lerp(Color(0xFFE8368F), spec.rayColor, 0.40f),
                lerp(Color(0xFF8B5CFF), tint, 0.35f),
                Color.White,
            )
            for (row in 0..1) for (col in 0..1) {
                val tx = c.x - tileSize - gap / 2f + col * (tileSize + gap)
                val ty = c.y - tileSize - gap / 2f + row * (tileSize + gap)
                val colr = colors[row * 2 + col]
                drawRoundRect(
                    colr.copy(alpha = if (row == 1 && col == 1) 0.42f else 0.32f),
                    topLeft = Offset(tx, ty),
                    size = Size(tileSize, tileSize),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(r * 0.06f),
                )
                drawRoundRect(
                    Color.White.copy(alpha = 0.42f),
                    topLeft = Offset(tx, ty),
                    size = Size(tileSize, tileSize),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(r * 0.06f),
                    style = Stroke(r * 0.018f),
                )
            }
        }
        3 -> {
            // Dark Aero: liquid-chrome horizon band + glowing cyan/violet crescent + diamond star.
            drawArc(
                Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFF47DBFF).copy(alpha = 0.72f), Color(0xFFD5A8FF).copy(alpha = 0.65f), Color.Transparent), startX = c.x - r, endX = c.x + r),
                startAngle = 8f,
                sweepAngle = 164f,
                useCenter = false,
                topLeft = Offset(c.x - r * 0.80f, c.y - r * 0.16f),
                size = Size(r * 1.60f, r * 0.72f),
                style = Stroke(r * 0.075f, cap = StrokeCap.Round),
            )
            drawCircle(
                Brush.radialGradient(listOf(Color(0xFF47DBFF).copy(alpha = 0.28f), Color.Transparent), center = Offset(c.x, c.y + r * 0.30f), radius = r * 0.56f),
                radius = r * 0.56f,
                center = Offset(c.x, c.y + r * 0.30f),
            )
            val sx = c.x + r * 0.28f
            val sy = c.y - r * 0.28f
            val sa = r * 0.14f
            drawLine(Color.White.copy(alpha = 0.82f), Offset(sx - sa, sy), Offset(sx + sa, sy), strokeWidth = r * 0.025f, cap = StrokeCap.Round)
            drawLine(Color.White.copy(alpha = 0.82f), Offset(sx, sy - sa), Offset(sx, sy + sa), strokeWidth = r * 0.025f, cap = StrokeCap.Round)
        }
        4 -> {
            // Technozen: glossy concentric zen rings + 3 glowing orbital lime-emerald spheres.
            drawCircle(Color(0xFF9BE63A).copy(alpha = 0.30f), radius = r * 0.62f, center = c, style = Stroke(r * 0.028f))
            drawCircle(Color.White.copy(alpha = 0.42f), radius = r * 0.36f, center = c, style = Stroke(r * 0.022f))
            for (k in 0 until 3) {
                val a = t * 1.15f + k * (2.0 * PI / 3.0)
                val px = c.x + cos(a).toFloat() * r * 0.62f
                val py = c.y + sin(a).toFloat() * r * 0.62f
                drawCircle(Color(0xFFB6F23A).copy(alpha = 0.36f), radius = r * 0.13f, center = Offset(px, py))
                drawCircle(Color.White.copy(alpha = 0.88f), radius = r * 0.065f, center = Offset(px, py))
            }
        }
        5 -> {
            // Eco: lush translucent botanical leaf blade with soft gradient fill, curved veins & dew bead!
            val leaf = Path().apply {
                moveTo(c.x - r * 0.38f, c.y + r * 0.42f)
                cubicTo(c.x - r * 0.56f, c.y - r * 0.12f, c.x - r * 0.06f, c.y - r * 0.56f, c.x + r * 0.42f, c.y - r * 0.46f)
                cubicTo(c.x + r * 0.50f, c.y + r * 0.08f, c.x + r * 0.10f, c.y + r * 0.52f, c.x - r * 0.38f, c.y + r * 0.42f)
                close()
            }
            drawPath(
                leaf,
                Brush.linearGradient(
                    listOf(Color(0xFFC2FF78).copy(alpha = 0.58f), Color(0xFF47BA3C).copy(alpha = 0.54f)),
                    start = Offset(c.x + r * 0.4f, c.y - r * 0.4f),
                    end = Offset(c.x - r * 0.4f, c.y + r * 0.4f),
                ),
            )
            // Delicate central midrib & symmetric leaf veins
            drawLine(
                Color.White.copy(alpha = 0.60f),
                Offset(c.x - r * 0.36f, c.y + r * 0.40f),
                Offset(c.x + r * 0.34f, c.y - r * 0.36f),
                strokeWidth = r * 0.032f,
                cap = StrokeCap.Round,
            )
            for (v in 1..2) {
                val u = v * 0.30f
                val mx = c.x - r * 0.36f + r * 0.70f * u
                val my = c.y + r * 0.40f - r * 0.76f * u
                drawLine(Color.White.copy(alpha = 0.42f), Offset(mx, my), Offset(mx - r * 0.16f, my - r * 0.10f), strokeWidth = r * 0.022f, cap = StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.42f), Offset(mx, my), Offset(mx + r * 0.14f, my + r * 0.12f), strokeWidth = r * 0.022f, cap = StrokeCap.Round)
            }
            // Tiny sparkling morning dew droplet on the leaf
            val dw = Offset(c.x + r * 0.08f, c.y + r * 0.02f)
            drawCircle(Color.White.copy(alpha = 0.78f), radius = r * 0.075f, center = dw)
        }
        6 -> {
            // Aqua: sweeping turquoise water-caustic ribbons + 3 tiny rising champagne micro-bubbles!
            for (k in 0..1) {
                drawArc(
                    lerp(Color.White, Color(0xFF6EF5FF), 0.45f).copy(alpha = 0.44f),
                    startAngle = 140f + 26f * sin(t * 1.1f + k * 2f).toFloat(),
                    sweepAngle = 72f,
                    useCenter = false,
                    topLeft = Offset(c.x - r * (0.64f - 0.14f * k), c.y - r * (0.40f - 0.18f * k)),
                    size = Size(r * (1.28f - 0.28f * k), r * (0.86f - 0.14f * k)),
                    style = Stroke(r * 0.048f, cap = StrokeCap.Round),
                )
            }
            listOf(Triple(-0.28f, 0.22f, 0.075f), Triple(0.18f, 0.34f, 0.055f), Triple(0.28f, -0.10f, 0.065f)).forEachIndexed { i, (bx, by, br) ->
                val rise = sin(t * 1.4f + i * 1.7f).toFloat() * r * 0.08f
                val bc = Offset(c.x + bx * r, c.y + by * r + rise)
                drawCircle(Color.White.copy(alpha = 0.24f), radius = r * br, center = bc)
                drawCircle(Color.White.copy(alpha = 0.78f), radius = r * br, center = bc, style = Stroke(r * 0.018f))
            }
        }
        7 -> {
            // Classic: refined concentric vinyl groove rings spinning softly inside crystal glass.
            drawCircle(line.copy(alpha = 0.34f), radius = r * 0.74f, center = c, style = Stroke(r * 0.025f))
            drawCircle(Color.White.copy(alpha = 0.36f), radius = r * 0.56f, center = c, style = Stroke(r * 0.022f))
            drawArc(
                Color.White.copy(alpha = 0.55f),
                startAngle = (t * 42f) % 360f,
                sweepAngle = 48f,
                useCenter = false,
                topLeft = Offset(c.x - r * 0.56f, c.y - r * 0.56f),
                size = Size(r * 1.12f, r * 1.12f),
                style = Stroke(r * 0.032f, cap = StrokeCap.Round),
            )
            drawCircle(lerp(tint, Color.White, 0.45f).copy(alpha = 0.45f), radius = r * 0.14f, center = c)
        }
        else -> {
            // Aero: dreamy suspended micro-bubbles & optional album-vibe inner rim glow.
            listOf(Triple(-0.24f, 0.18f, 0.09f), Triple(0.24f, -0.14f, 0.065f), Triple(0.10f, 0.36f, 0.052f)).forEachIndexed { i, (bx, by, br) ->
                val bob = cos(t * 1.2f + i * 2.1f).toFloat() * r * 0.06f
                val bc = Offset(c.x + bx * r, c.y + by * r + bob)
                drawCircle(lerp(Color.White, rim, 0.35f).copy(alpha = 0.22f), radius = r * br, center = bc)
                drawCircle(Color.White.copy(alpha = 0.72f), radius = r * br, center = bc, style = Stroke(r * 0.018f))
            }
            vibe?.let {
                drawCircle(it.copy(alpha = 0.24f), radius = r * 0.90f, center = c, style = Stroke(r * 0.045f))
            }
        }
    }
}

internal fun DrawScope.drawPop(c: Offset, r: Float, p: Float, theme: Int = -1) {
    val ease = 1f - (1f - p) * (1f - p)
    val fade = (1f - p) * (1f - p * 0.35f)
    val popPal = dayBubblePalette()
    val tint = lerp(Color(0xFF9BE7FF), popPal.rim, 0.30f)
    // Soft luminous mist bloom expanding smoothly without harsh spiky lines.
    drawCircle(
        Brush.radialGradient(
            listOf(Color.White.copy(alpha = 0.24f * fade), tint.copy(alpha = 0.16f * fade), Color.Transparent),
            center = c,
            radius = r * (1.2f + 0.85f * ease),
        ),
        radius = r * (1.2f + 0.85f * ease),
        center = c,
    )
    // Silky concentric glass ripples.
    drawCircle(Color.White.copy(alpha = 0.52f * fade), radius = r * (0.96f + 0.55f * ease), center = c, style = Stroke(2.4.dp.toPx() * fade + 0.4f))
    drawCircle(tint.copy(alpha = 0.36f * fade), radius = r * (0.72f + 1.05f * ease), center = c, style = Stroke(1.4.dp.toPx() * fade + 0.3f))
    // Gentle organic water droplets with specular cores.
    for (k in 0 until 10) {
        val angle = 2.0 * PI * k / 10 + p * 0.35 + (k % 3) * 0.16
        val dist = r * (0.82f + (0.68f + (k % 3) * 0.18f) * ease)
        val dot = Offset(c.x + cos(angle).toFloat() * dist, c.y + sin(angle).toFloat() * dist)
        val dr = (2.4f + (k % 3) * 1.4f).dp.toPx() * fade
        drawCircle(tint.copy(alpha = 0.62f * fade), radius = dr * 1.25f, center = dot)
        drawCircle(Color.White.copy(alpha = 0.88f * fade), radius = dr * 0.62f, center = dot)
    }
    // Each look pops into something of its own, not only water: fish and weed in the lagoon, leaves in
    // the hills, light sparks in Aurora, petals in Metro, glass shards in Dark Aero, cubes in Technozen.
    val count = 5
    for (k in 0 until count) {
        val angle = 2.0 * PI * (k / count.toDouble()) + 0.6 + p * 1.2
        val dx = cos(angle).toFloat()
        val dy = sin(angle).toFloat()
        val dist = r * (0.55f + 1.15f * p)
        val at = Offset(c.x + dx * dist, c.y + dy * dist)
        val s = (3.4f + (k % 3) * 2.2f).dp.toPx() * (1f - 0.55f * p)
        when (theme) {
            1 -> { // Aqua: a quick little fish, a tail and a body
                drawLine(Color.White.copy(alpha = 0.55f * fade), Offset(at.x - s, at.y), Offset(at.x - s * 2.1f, at.y - s * 0.7f), strokeWidth = 1.6.dp.toPx())
                drawLine(Color.White.copy(alpha = 0.55f * fade), Offset(at.x - s, at.y), Offset(at.x - s * 2.1f, at.y + s * 0.7f), strokeWidth = 1.6.dp.toPx())
                drawCircle(Color.White.copy(alpha = 0.42f * fade), radius = s, center = at, style = Stroke(1.4.dp.toPx()))
            }
            2 -> drawOval(Color(0xFFB9F18B).copy(alpha = 0.55f * fade), topLeft = Offset(at.x - s, at.y - s * 0.55f), size = Size(s * 2f, s * 1.1f)) // Eco: a leaf
            3 -> { // Aurora: a four point spark
                drawLine(Color.White.copy(alpha = 0.6f * fade), Offset(at.x - s, at.y), Offset(at.x + s, at.y), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.6f * fade), Offset(at.x, at.y - s), Offset(at.x, at.y + s), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
            }
            4 -> { // Metro: a flat petal
                drawCircle(ThemePetal.copy(alpha = 0.5f * fade), radius = s * 0.9f, center = at)
                drawCircle(Color.White.copy(alpha = 0.35f * fade), radius = s * 0.4f, center = at)
            }
            5 -> drawRect(Color.White.copy(alpha = 0.38f * fade), topLeft = Offset(at.x - s * 0.6f, at.y - s * 0.6f), size = Size(s * 1.2f, s * 1.2f)) // Dark Aero: a shard
            6 -> drawRect(Color(0xFFB7F04A).copy(alpha = 0.55f * fade), topLeft = Offset(at.x - s * 0.7f, at.y - s * 0.7f), size = Size(s * 1.4f, s * 1.4f)) // Technozen: a cube
            7 -> { // Neo: a chrome bead with a lavender halo
                drawCircle(Color(0xFF9C8CFF).copy(alpha = 0.45f * fade), radius = s * 1.5f, center = at)
                drawCircle(Color(0xFFE8F2FF).copy(alpha = 0.75f * fade), radius = s * 0.8f, center = at)
                drawCircle(Color.White.copy(alpha = 0.9f * fade), radius = s * 0.3f, center = Offset(at.x - s * 0.25f, at.y - s * 0.25f))
            }
            else -> drawCircle(Color.White.copy(alpha = 0.35f * fade), radius = s * 0.5f, center = at)
        }
    }
}

/** Metro's petals: the flat look's magenta, kept here so the pop effect does not need a theme lookup. */
private val ThemePetal = Color(0xFFE8368F)

/** The fanfare of the rare pop: a golden ring, confetti thrown up that falls back, and twinkling stars. [p] runs 0..1. */
private fun DrawScope.drawFanfare(c: Offset, p: Float) {
    val fade = if (p > 0.7f) (1f - p) / 0.3f else 1f
    drawCircle(Color(0xFFFFE27A).copy(alpha = 0.7f * fade), radius = 40.dp.toPx() + 220.dp.toPx() * p, center = c, style = Stroke(4.dp.toPx() * (1f - p) + 1f))
    val colours = listOf(Color(0xFFFF6B8B), Color(0xFFFFD54F), Color(0xFF6BE4FF), Color(0xFF9CFF8A), Color(0xFFC49BFF))
    for (k in 0 until 36) {
        val angle = 2.0 * PI * k / 36 + (k % 5) * 0.09
        val speed = (110f + (k % 6) * 40f).dp.toPx()
        val x = c.x + cos(angle).toFloat() * speed * p
        val y = c.y + sin(angle).toFloat() * speed * p + 260.dp.toPx() * p * p - 70.dp.toPx() * p
        drawRect(
            colours[k % colours.size].copy(alpha = fade),
            topLeft = Offset(x, y),
            size = Size(5.dp.toPx(), 9.dp.toPx()),
        )
    }
    for (k in 0 until 5) {
        val star = Offset(c.x + (k - 2) * 46.dp.toPx(), c.y - (50f + (k % 2) * 30f).dp.toPx() - 40.dp.toPx() * p)
        val s = (6f + 10f * kotlin.math.abs(sin(2.0 * PI * (p * 3 + k * 0.2)).toFloat())).dp.toPx()
        drawLine(Color(0xFFFFF3B0).copy(alpha = fade), Offset(star.x - s, star.y), Offset(star.x + s, star.y), strokeWidth = 2.dp.toPx())
        drawLine(Color(0xFFFFF3B0).copy(alpha = fade), Offset(star.x, star.y - s), Offset(star.x, star.y + s), strokeWidth = 2.dp.toPx())
        drawCircle(Color.White.copy(alpha = fade), radius = s * 0.3f, center = star)
    }
}

/**
 * Where the bubbles are right now and which are popped, so a tap on the background can pop one.
 * The drawing fills in the positions every frame; [tap] reads them.
 */
object AeroBubbles {
    const val COUNT = 7
    const val POP_MS = 460L
    const val GONE_MS = 4500L
    const val GROW_MS = 900L

    internal val xs = FloatArray(COUNT)
    internal val ys = FloatArray(COUNT)
    internal val rs = FloatArray(COUNT)
    internal val alive = BooleanArray(COUNT)
    internal val poppedAt = LongArray(COUNT)

    /** Where the last golden bubble popped, and which golden bubble it was (read by [GoldenFanfareOverlay]). */
    internal var goldenX = 0f
    internal var goldenY = 0f
    var goldenVersion by mutableIntStateOf(0)
        private set
    /** How many golden bubbles have been popped so far. */
    var goldenCount by mutableIntStateOf(0)
    /** How many bubbles have been popped so far. */
    var total by mutableIntStateOf(0)
    /** Set by the app: saves the two counters. */
    var onCountsChanged: ((total: Int, golden: Int) -> Unit)? = null
    /** The rare character: about 1 golden bubble in [RARE_ONE_IN] brings her instead of the usual cast. */
    const val RARE_ONE_IN = 30
    /** How many rare finds so far (loaded by the app, saved through [onRareChanged]). */
    var rareCount by mutableIntStateOf(0)
    /** Whether the golden bubble that just popped brought the rare character (read by [GoldenFanfareOverlay]). */
    var lastWasRare by mutableStateOf(false)
        internal set
    /** Set by the app from Settings: false keeps her away. */
    var rareEnabled = true
    /** Background bubbles: 0 off, 1 calm, 2 classic. */
    var bubbleLook by mutableIntStateOf(1)
    /** The album vibe's colour, set from the playing cover: the bubbles and their pops take a hint of it. */
    var vibe by mutableStateOf<Color?>(null)
    /**
     * Round 9: which look's bubble this is. Every theme has its own skin now -- clear glass on Aero, mint
     * shimmer on Aurora, flat rings on Metro, chrome on Dark Aero, lime on Technozen, leaf green on Eco,
     * water blue on Aqua and the plainest ring on Classic -- so a bubble always looks like it belongs to
     * the scene it floats over.
     */
    var skin by mutableIntStateOf(0)
    /** Set by the app: saves the rare count. */
    var onRareChanged: ((rare: Int) -> Unit)? = null
    /** The time of the last pop, for the counter's little toast. */
    var lastPopMs by androidx.compose.runtime.mutableLongStateOf(0L)
        private set
    private var lastX = 0f
    private var lastY = 0f

    /** When the visible, moving background last drew; taps only count while this is recent. */
    @Volatile
    internal var lastDrawMs = 0L

    /** Read while drawing, so changing it redraws the bubbles even if no animation is running. */
    var version by mutableIntStateOf(0)
        private set

    /** Pops the bubble under ([x], [y]) (screen pixels), if any. Returns whether one popped. */
    fun tap(x: Float, y: Float): Boolean {
        if (SystemClock.uptimeMillis() - lastDrawMs > 400L) return false
        for (i in COUNT - 1 downTo 0) {
            if (!alive[i] || rs[i] <= 0f) continue
            val dx = x - xs[i]
            val dy = y - ys[i]
            if (dx * dx + dy * dy <= rs[i] * rs[i]) {
                poppedAt[i] = SystemClock.uptimeMillis()
                alive[i] = false
                lastX = xs[i]
                lastY = ys[i]
                version++
                return true
            }
        }
        return false
    }

    /**
     * Counts the pop that has just happened. One pop in a hundred is a golden bubble (returns true):
     * the golden fanfare starts where it popped and the golden count goes up.
     */
    fun registerPop(atX: Float = lastX, atY: Float = lastY): Boolean {
        total++
        lastPopMs = SystemClock.uptimeMillis()
        val golden = false // special bubbles are switched off
        if (golden) {
            // One golden bubble in 30 is the rare find.
            val rare = rareEnabled && Random.nextInt(RARE_ONE_IN) == 0
            lastWasRare = rare
            if (rare) {
                rareCount++
                onRareChanged?.invoke(rareCount)
            }
            goldenCount++
            goldenX = atX
            goldenY = atY
            goldenVersion++
        }
        onCountsChanged?.invoke(total, goldenCount)
        return golden
    }
}

/** One finger that is down: where it landed, when, and what has become of it. */
private class TouchTrack(val downX: Float, val downY: Float, val downTime: Long) {
    var moved = false
    /** Beat Bubbles already took this touch the moment it landed. */
    var usedByGame = false
    /** The hold bubble of Beat Bubbles this finger is holding down (-1 for none). */
    var holdSlot = -1
    var lastTrailMs = 0L
    var lastTrailX = downX
    var lastTrailY = downY
}

/** What one tap does: pops a beat bubble, else a background bubble, else starts a reaction in the glass. */
private fun handleBubbleTap(x: Float, y: Float) {
    if (BeatBubbles.tap(x, y)) {
        val golden = AeroBubbles.registerPop(BeatBubbles.lastPopX, BeatBubbles.lastPopY)
        AeroSounds.playHit(BeatBubbles.lastHitKind, BeatBubbles.combo, BeatBubbles.lastSpeedBonus > 0)
        if (golden) AeroSounds.playPop(true)
        BeatBubbles.hitFeedback()
    } else if (AeroBubbles.tap(x, y)) {
        val rare = AeroBubbles.registerPop()
        AeroSounds.playPop(rare, comboStep = AeroBubbles.total % 12)
        if (!rare && AeroBubbles.total > 0 && AeroBubbles.total % 10 == 0) {
            AeroSounds.playMilestone(AeroBubbles.total)
        }
    }
    // Round 11: and nothing else. The bubbles are the only thing in this app that answers a touch:
    // the scenery used to poke back (kites, comets, fish, leaves, cubes) and the glass rippled, and
    // every one of those fired a sound, which is what made the background feel like it was arguing
    // with the music. A tap that misses every bubble now does nothing at all -- not a ripple, not a
    // note, not a frame of extra work.
}

/**
 * Tapping a bubble pops it, wherever it is on the screen, even behind a tile or a list row: the
 * touch is only watched (after the screen's own buttons and lists have had it), never taken, so
 * the button still works too. A touch that moves (scrolling, dragging a slider) pops nothing.
 *
 * Every finger is followed on its own, so two or more hands can pop bubbles (and play in the
 * minigame) at the same time. In Beat Bubbles a bubble pops the moment the finger lands, not when
 * it lifts, because the timing is what is scored. A finger that slides over empty glass leaves a
 * trail of small ripples.
 */
/**
 * Touches the covered library swallowed: a tap on a page's empty space lands on the library underneath, which
 * marks it consumed so no row opens. That tap is still a tap on the sky behind the page, so the bubbles accept it.
 */
internal object BubbleSwallow {
    val ids = HashSet<Long>()
}

private fun androidx.compose.ui.input.pointer.PointerInputChange.free(): Boolean =
    !isConsumed || id.value in BubbleSwallow.ids

fun Modifier.bubbleTaps(enabled: Boolean = true): Modifier = pointerInput(enabled) {
    awaitPointerEventScope {
        val tracks = HashMap<PointerId, TouchTrack>()
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Final)
            // Round 10: a page or the player sheet covers the library, so a tap that nothing used is a
            // tap on that page's empty space, not on the sky behind it. No bubble, no pop, no counter.
            if (!enabled) {
                if (event.changes.none { it.pressed }) { tracks.clear(); BubbleSwallow.ids.clear() }
                continue
            }
            for (change in event.changes) {
                val id = change.id
                if (change.pressed && !change.previousPressed) {
                    val track = TouchTrack(change.position.x, change.position.y, change.uptimeMillis)
                    tracks[id] = track
                    if (BeatBubbles.gameMode && change.free() && BeatBubbles.tap(change.position.x, change.position.y)) {
                        track.usedByGame = true
                        track.holdSlot = BeatBubbles.lastHoldSlot
                        val golden = AeroBubbles.registerPop(BeatBubbles.lastPopX, BeatBubbles.lastPopY)
                        AeroSounds.playHit(BeatBubbles.lastHitKind, BeatBubbles.combo, BeatBubbles.lastSpeedBonus > 0)
                        if (golden) AeroSounds.playPop(true)
                        BeatBubbles.hitFeedback()
                    }
                } else if (change.pressed) {
                    val track = tracks[id] ?: continue
                    if (track.holdSlot >= 0) BeatBubbles.holdMoved(track.holdSlot, change.position.x, change.position.y, SystemClock.uptimeMillis())
                    if (!track.moved && (change.position - Offset(track.downX, track.downY)).getDistance() > 28f) track.moved = true
                    // Round 11: dragging across the glass used to leave a trail of ripples. It was the
                    // last thing in the background that reacted without being a bubble, so it is gone;
                    // a finger that slides over empty glass now just slides.
                } else if (change.previousPressed) {
                    val track = tracks.remove(id) ?: continue
                    if (track.holdSlot >= 0) BeatBubbles.release(track.holdSlot, SystemClock.uptimeMillis())
                    if (!track.moved && !track.usedByGame && change.uptimeMillis - track.downTime < 350L && change.free()) {
                        handleBubbleTap(track.downX, track.downY)
                    }
                }
            }
            if (event.changes.none { it.pressed }) {
                tracks.clear()
                BubbleSwallow.ids.clear()
            }
        }
    }
}

/**
 * The veil over a glass background: a little black on the night sky (Pure black on), a little
 * white on the softer dark sky (Pure black off) and on the daytime sky.
 */
fun glassVeil(light: Boolean, pureBlack: Boolean): Color = when {
    light -> Color.White.copy(alpha = 0.08f)
    pureBlack -> Color.Black.copy(alpha = 0.12f)
    else -> Color.White.copy(alpha = 0.05f)
}

/**
 * The bubble field on its own, for the looks that do not already paint it inside their scenery
 * (Round 9: Aurora, Metro, Technozen and Classic). Same seven bubbles, same pop, same counters; the
 * skin comes from [AeroBubbles.skin], so each look's bubbles look like that look.
 */
@Composable
fun BubbleField(modifier: Modifier = Modifier) {
    val moving = LocalBackdropAnimated.current
    val clock = rememberAmbientClock(MotionTokens.bubbleLoopMs)
    // A layer of their own, so moving bubbles don't repaint the page they float over.
    Canvas(modifier.fillMaxSize().graphicsLayer { }) {
        val tb = clock.value
        drawBubbleField(AERO_BUBBLES, tb, moving)
    }
}
