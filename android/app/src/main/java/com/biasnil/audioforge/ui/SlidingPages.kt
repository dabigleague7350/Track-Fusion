package com.biasnil.audioforge.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** A lively landing: it overshoots a hair, then settles. */
private val landing = spring<Float>(dampingRatio = 0.8f, stiffness = 340f, visibilityThreshold = 0.001f)

/**
 * The main tabs side by side. They follow the finger, spring into place with a tick, and sink a little
 * while they travel. Only the two pages on screen are built, however far apart their tabs are.
 */
@Composable
internal fun SlidingPages(
    current: String,
    order: List<String>,
    swipeable: List<String>,
    onSwipeTo: (String) -> Unit,
    modifier: Modifier = Modifier,
    swipeEnabled: Boolean = true,
    content: @Composable (String) -> Unit,
) {
    var shown by remember { mutableStateOf(current) }
    var incoming by remember { mutableStateOf<String?>(null) }
    var side by remember { mutableIntStateOf(1) } // 1: the incoming page is on the later side
    var progress by remember { mutableFloatStateOf(0f) }
    var pull by remember { mutableFloatStateOf(0f) } // finger travel in px, positive towards later tabs
    var width by remember { mutableIntStateOf(1) }
    val release = remember { floatArrayOf(0f) } // speed of the swipe that was let go
    val returning = remember { arrayOf<Job?>(null) }
    val holder = rememberSaveableStateHolder()
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val mirror = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val swipeTo by rememberUpdatedState(onSwipeTo)
    val latest by rememberUpdatedState(current)

    fun settle() {
        shown = incoming ?: shown
        incoming = null
        progress = 0f
    }

    LaunchedEffect(current) {
        returning[0]?.cancel()
        returning[0] = coroutineContext[Job]
        if (current != shown && current != incoming) {
            // A tab was tapped: line the new page up beside this one. Mid-slide, keep the nearer page.
            if (progress < 0.5f) incoming = null
            settle()
            if (current != shown) {
                side = if (order.indexOf(current) >= order.indexOf(shown)) 1 else -1
                incoming = current
                release[0] = 0f
                // Let the new page be built before it starts to move.
                withFrameNanos { }
                withFrameNanos { }
            }
        }
        if (current != shown) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        val target = if (current == shown) 0f else 1f
        animate(progress, target, release[0], landing) { value, _ -> progress = value; UiBusy.hold() }
        release[0] = 0f
        if (current != shown) settle()
        incoming = null
    }

    val drag = rememberDraggableState { delta ->
        UiBusy.hold()
        pull -= delta * mirror
        val at = swipeable.indexOf(shown)
        val toward = if (pull > 0f) 1 else -1
        val next = if (at >= 0) swipeable.getOrNull(at + toward) else null
        side = toward
        incoming = next
        // At either end there is nowhere to go, so the page only stretches a little.
        progress = (abs(pull) / width * if (next == null) 0.18f else 1f).coerceIn(0f, 1f)
    }

    Box(
        modifier
            .clipToBounds()
            .onSizeChanged { width = it.width.coerceAtLeast(1) }
            .draggable(
                state = drag,
                enabled = swipeEnabled,
                orientation = Orientation.Horizontal,
                onDragStarted = {
                    returning[0]?.cancel()
                    // Finish a slide heading to the selected tab; catch one that is springing back.
                    if (incoming == latest) settle()
                    pull = if (incoming != null) side * progress * width else 0f
                },
                onDragStopped = { velocity ->
                    val forward = (-velocity * mirror / width * side).coerceIn(-6f, 6f)
                    val to = incoming
                    if (to != null && (forward > 1.2f || (progress > 0.35f && forward > -1.2f))) {
                        release[0] = forward
                        swipeTo(to)
                    } else {
                        returning[0] = scope.launch {
                            val back = if (to == null) 0f else forward // no fling past either end
                            animate(progress, 0f, back, landing) { value, _ -> progress = value; UiBusy.hold() }
                            incoming = null
                        }
                    }
                    pull = 0f
                },
            )
    ) {
        for (page in listOfNotNull(shown, incoming)) {
            key(page) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val x = if (page == shown) -side * progress else side * (1f - progress)
                            val away = abs(x).coerceAtMost(1f)
                            translationX = x * size.width * mirror
                            scaleX = 1f - 0.08f * away
                            scaleY = 1f - 0.08f * away
                            alpha = 1f - 0.45f * away
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        }
                ) {
                    holder.SaveableStateProvider(page) { content(page) }
                }
            }
        }
    }
}
