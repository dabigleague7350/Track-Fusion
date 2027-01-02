package com.biasnil.audioforge.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

/** Rises into place with a little bounce. [order] makes neighbours arrive one after another. */
internal fun Modifier.popIn(order: Int): Modifier = composed {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(60L + order.coerceAtMost(10) * 55L)
        shown.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 300f))
    }
    graphicsLayer {
        val t = shown.value
        alpha = t.coerceIn(0f, 1f)
        compositingStrategy = CompositingStrategy.ModulateAlpha
        translationY = (1f - t) * 36.dp.toPx()
        scaleX = 0.85f + 0.15f * t
        scaleY = 0.85f + 0.15f * t
    }
}

/** Squeezes under the finger and springs back; a [selected] item stands a little proud. */
internal fun Modifier.squish(selected: Boolean = false): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val scale = animateFloatAsState(
        targetValue = if (pressed) 0.9f else if (selected) 1.05f else 1f,
        animationSpec = spring(dampingRatio = 0.4f, stiffness = 500f),
        label = "squish",
    )
    graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            pressed = true
            waitForUpOrCancellation()
            pressed = false
        }
    }
}

/** A ring of bubbles that bursts out once, for the finish. */
internal fun Modifier.finishBurst(color: Color): Modifier = composed {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(420L)
        progress.animateTo(1f, tween(1100, easing = LinearOutSlowInEasing))
    }
    drawBehind {
        val p = progress.value
        if (p > 0f && p < 1f) {
            repeat(20) { i ->
                val angle = i * (6.2832f / 20f)
                val far = i % 2 == 0
                val reach = size.minDimension * (if (far) 3.4f else 2.1f) * p
                drawCircle(
                    color = color.copy(alpha = 1f - p),
                    radius = (if (far) 5.dp else 3.dp).toPx() * (1f - p * 0.5f),
                    center = center + Offset(cos(angle) * reach, sin(angle) * reach),
                )
            }
        }
    }
}
