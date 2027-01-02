package com.biasnil.audioforge.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer

/**
 * The page cross-fade without an off-screen buffer: AnimatedContent's own fadeIn/fadeOut render a
 * whole page into a second full-screen picture every frame, this applies the alpha as it draws.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
internal fun AnimatedVisibilityScope.lightFade(): Modifier {
    val fade = transition.animateFloat(
        transitionSpec = {
            if (targetState == EnterExitState.Visible) {
                tween(MotionTokens.pageInMs, delayMillis = 40, easing = LinearOutSlowInEasing)
            } else {
                tween(MotionTokens.pageOutMs, easing = FastOutLinearInEasing)
            }
        },
        label = "lightFade",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    return Modifier.graphicsLayer {
        alpha = fade.value
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}
