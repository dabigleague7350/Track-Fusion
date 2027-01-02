package com.biasnil.audioforge.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

/**
 * Track Fusion's shared motion language.
 *
 * Keep interaction, navigation, player, waveform and ambient motion on a small set
 * of named tiers. Real-time rhythm/game simulation is deliberately not retimed here:
 * its clocks are gameplay data, not decorative UI transitions.
 */
internal object MotionTokens {
    // Short, responsive feedback.
    const val microMs = 130
    const val feedbackMs = 150
    const val contentMs = 220

    // Larger transitions.
    const val pageMs = 220
    const val stageMs = 280
    const val sheetExitMs = 190
    const val ambientMs = 300
    const val ambientLongMs = 600
    const val directionHoldMs = 900

    // Page changes (the old page leaves, then the new one arrives) and the player sheet.
    const val pageOutMs = 80
    const val pageInMs = 150
    const val sheetEnterMs = 270
    const val sheetFadeMs = 150
    const val sheetCoveredMs = 100

    // Going into an album, artist, genre or playlist, and coming back out.
    const val detailOpenMs = 380
    const val detailCloseMs = 320
    const val boxOpenMs = 440
    const val boxCloseMs = 360
    val emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    // Visualizer and rhythm-result transitions.
    const val waveformMorphMs = 360
    const val skipPulseMs = 220
    const val seekGlideMs = 180
    const val resultRevealMs = 900

    // Background loops remain intentionally slow and linear.
    const val ambientLoopMs = 60_000
    const val bubbleLoopMs = 240_000

    val softLanding = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val crispExit = CubicBezierEasing(0.4f, 0f, 1f, 1f)

    fun <T> quickTween(): FiniteAnimationSpec<T> =
        tween(durationMillis = microMs, easing = softLanding)

    fun <T> feedbackTween(): FiniteAnimationSpec<T> =
        tween(durationMillis = feedbackMs, easing = softLanding)

    fun <T> contentTween(): FiniteAnimationSpec<T> =
        tween(durationMillis = contentMs, easing = softLanding)

    fun <T> stageTween(): FiniteAnimationSpec<T> =
        tween(durationMillis = stageMs, easing = softLanding)

    fun <T> ambientTween(): FiniteAnimationSpec<T> =
        tween(durationMillis = ambientMs, easing = softLanding)

    fun <T> ambientLongTween(): FiniteAnimationSpec<T> =
        tween(durationMillis = ambientLongMs, easing = softLanding)

    fun <T> waveformMorphTween(): FiniteAnimationSpec<T> =
        tween(durationMillis = waveformMorphMs, easing = softLanding)

    fun <T> skipPulseTween(): FiniteAnimationSpec<T> =
        tween(durationMillis = skipPulseMs, easing = softLanding)

    fun <T> seekGlideTween(): FiniteAnimationSpec<T> =
        tween(durationMillis = seekGlideMs, easing = softLanding)

    fun <T> resultRevealTween(): FiniteAnimationSpec<T> =
        tween(durationMillis = resultRevealMs, easing = softLanding)

    fun mascotTween(durationMs: Int): FiniteAnimationSpec<Float> =
        tween(durationMillis = durationMs.coerceAtLeast(1), easing = softLanding)

    fun pageFloatTween(): FiniteAnimationSpec<Float> =
        tween(durationMillis = pageMs, easing = softLanding)

    fun pageOffset(): FiniteAnimationSpec<IntOffset> =
        tween(durationMillis = pageMs, easing = softLanding)

    fun sheetExitOffset(): FiniteAnimationSpec<IntOffset> =
        tween(durationMillis = sheetExitMs, easing = crispExit)

    /** A quick, controlled press response without the pronounced overshoot. */
    fun <T> pressSpring(): SpringSpec<T> =
        spring(dampingRatio = 1f, stiffness = 800f)

    /** A damped spring for small transport-icon nudges. */
    fun transportSpring(): SpringSpec<Dp> =
        spring(dampingRatio = 1f, stiffness = 700f)

    val coverPlayingRadius: Dp = 28.dp
    val coverPausedRadius: Dp = 34.dp
    const val coverPausedScale = 0.94f
    val skipNudge: Dp = 3.dp
}
