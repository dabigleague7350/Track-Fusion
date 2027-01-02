package com.biasnil.audioforge.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/** Stretch sound while something is really being dragged, a plop when it is let go. */
fun Modifier.dragSfx(): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var dragged = false
        do {
            val c = awaitPointerEvent(PointerEventPass.Main).changes.firstOrNull { it.id == down.id } ?: break
            if (c.pressed && c.isConsumed && c.position != c.previousPosition) {
                dragged = true
                AeroSounds.playSlider(c.position.x / size.width.coerceAtLeast(1))
            }
        } while (c.pressed)
        if (dragged) AeroSounds.playDragEnd()
    }
}

/** Tap or hold sound for every button and row; a more specific sound always wins. */
fun Modifier.tapSfx(): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
        var moved = false
        do {
            val c = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == down.id } ?: break
            if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
            if (!c.pressed && !moved && c.isConsumed && !AeroSounds.minigameActive && !BeatBubbles.gameMode &&
                !AeroSounds.playedSince(down.uptimeMillis)
            ) {
                val held = c.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis
                AeroSounds.play(if (held) AeroSounds.Kind.Hold else AeroSounds.Kind.Tap)
            }
        } while (c.pressed)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SfxSlider(
    value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f, steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null, colors: SliderColors = SliderDefaults.colors(),
) = Slider(value = value, onValueChange = onValueChange, modifier = modifier.dragSfx(), enabled = enabled,
    valueRange = valueRange, steps = steps, onValueChangeFinished = onValueChangeFinished, colors = colors)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SfxRangeSlider(
    value: ClosedFloatingPointRange<Float>, onValueChange: (ClosedFloatingPointRange<Float>) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f, steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null, colors: SliderColors = SliderDefaults.colors(),
) = RangeSlider(value = value, onValueChange = onValueChange, modifier = modifier.dragSfx(), enabled = enabled,
    valueRange = valueRange, steps = steps, onValueChangeFinished = onValueChangeFinished, colors = colors)
