package com.biasnil.audioforge.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** How long the bubble transition runs: the length of the intro sound. */
private const val INTRO_MS = 3000L

/** When in the run (0..1) the app comes back underneath: while the water is at its thickest. */
private const val REVEAL_AT = 0.30f

/** The longest the run waits for its own sound; past this the bubbles go without it. */
private const val SOUND_WAIT_MS = 900

/**
 * Whether the library screen (title bar, lists, mini player, tab bar) is out of the way, below the
 * screen, so only the background is left: held while the bubble transition plays (everything then
 * slides up from the bottom as the bubbles clear) and while Clear mode is on.
 */
object UiReveal {
    /** True from launch until the bubbles have cleared (released at once if there is no intro). */
    var introHolding by mutableStateOf(true)
    /** True until the startup storage-access prompt has been answered or is known to be unnecessary. */
    var permissionPending by mutableStateOf(true)
    /** Clear mode: all the buttons are hidden so the bubbles can be popped. */
    var cleanScreen by mutableStateOf(false)
    /** True while a full-screen page (Now Playing, a game page) is on top: the floating Clear button stays out of its way. */
    var fullPage by mutableStateOf(false)
    val hidden: Boolean get() = permissionPending || introHolding || cleanScreen
}

private class WipeBubble(val x: Float, val size: Float, val delay: Float, val sway: Int, val phase: Float)

/**
 * The first bubble transition: the screen floods with sea-blue water, a stream of bubbles of every
 * size rushes up from the bottom, and as the last ones float off the top the water clears and the
 * app is there. Runs once per launch and takes no touches.
 */
@Composable
fun BubbleIntroOverlay() {
    var done by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    val bubbles = remember {
        val random = Random(64)
        List(64) { WipeBubble(random.nextFloat(), 20f + random.nextFloat() * 130f, random.nextFloat() * 0.42f, 1 + random.nextInt(3), random.nextFloat()) }
    }
    LaunchedEffect(Unit) {
        // Never draw behind the Android storage prompt.
        while (UiReveal.permissionPending) delay(50)
        // No intro sound (sounds off, or a song is playing): nothing is held back.
        if (!AeroSounds.introExpected() && AeroSounds.introStartMs == 0L) {
            UiReveal.introHolding = false
            done = true
            return@LaunchedEffect
        }
        var waited = 0
        while (AeroSounds.introStartMs == 0L && waited < SOUND_WAIT_MS) {
            delay(50)
            waited += 50
        }
        val started = AeroSounds.introStartMs.takeIf { it != 0L } ?: SystemClock.uptimeMillis()
        while (true) {
            withFrameNanos { }
            val elapsed = SystemClock.uptimeMillis() - started
            if (elapsed >= INTRO_MS) break
            progress = (elapsed.toFloat() / INTRO_MS).coerceIn(0f, 1f)
            if (progress >= REVEAL_AT) UiReveal.introHolding = false
        }
        UiReveal.introHolding = false
        done = true
    }
    if (done) return
    Canvas(Modifier.fillMaxSize()) {
        val p = progress
        if (p <= 0f) return@Canvas
        val w = size.width
        val h = size.height
        // The water: floods in, holds while the bubbles rush by, then clears.
        fun smooth(x: Float): Float = x * x * (3f - 2f * x)
        val water = when {
            p < 0.30f -> smooth(p / 0.30f) * 0.88f
            p < 0.60f -> 0.88f
            else -> 0.88f * (1f - smooth(((p - 0.60f) / 0.40f).coerceIn(0f, 1f)))
        }
        drawRect(
            Brush.verticalGradient(
                listOf(Color(0xFF7ADAF8).copy(alpha = water), Color(0xFF1B8FDB).copy(alpha = water)),
            )
        )
        bubbles.forEach { b ->
            val travel = ((p - b.delay) / 0.55f)
            if (travel <= 0f || travel >= 1f) return@forEach
            val r = b.size.dp.toPx() / 2f
            val y = h + r - travel * (h + 2f * r)
            val x = b.x * w + sin(2.0 * PI * (travel * b.sway + b.phase)).toFloat() * 14.dp.toPx()
            val c = Offset(x, y)
            val edge = (minOf(travel, 1f - travel) / 0.08f).coerceIn(0f, 1f)
            drawCircle(
                Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.06f * edge), Color.White.copy(alpha = 0.30f * edge)),
                    center = c,
                    radius = r,
                ),
                radius = r,
                center = c,
            )
            drawCircle(Color.White.copy(alpha = 0.70f * edge), radius = r, center = c, style = Stroke(2.dp.toPx()))
            drawOval(
                Color.White.copy(alpha = 0.80f * edge),
                topLeft = Offset(c.x - r * 0.6f, c.y - r * 0.72f),
                size = Size(r * 0.55f, r * 0.3f),
            )
        }
    }
}
