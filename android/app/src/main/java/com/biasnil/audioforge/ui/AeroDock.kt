package com.biasnil.audioforge.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.biasnil.audioforge.R

/** Shared spacing for the two persistent controls at the bottom of the app. */
internal object DockMetrics {
    val horizontalInset = 14.dp
    val verticalGap = 4.dp
    val dockBottomInset = 8.dp
    val dockCornerRadius = 30.dp
}

/**
 * The navigation bar: curved glass with a bright gloss over its top half.
 * Every tab shows its icon with its name underneath; the selected one sits in a glowing glass
 * pill and its icon bounces up. Home uses the same plain icon style as the other tabs.
 */
@Composable
fun AeroDock(
    items: List<Pair<String, LibraryTab?>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    val aero = LocalAeroStyle.current
    val win7 = LocalWin7.current
    val mix = LocalAeroMix.current
    val scheme = MaterialTheme.colorScheme

    val taskbar = win7 && !mix
    val shape = if (taskbar) RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp) else RoundedCornerShape(DockMetrics.dockCornerRadius)
    val glassy = aero || win7 || mix
    val darkBar = scheme.surface.luminance() < 0.48f
    val glass: Brush = Brush.verticalGradient(
        if (darkBar) {
            listOf(
                scheme.surface.copy(alpha = if (glassy) 0.56f else 0.92f),
                scheme.surface.copy(alpha = if (glassy) 0.44f else 0.86f),
            )
        } else {
            listOf(
                Color.White.copy(alpha = if (glassy) 0.72f else 0.92f),
                scheme.surface.copy(alpha = if (glassy) 0.62f else 0.86f),
            )
        }
    )
    val onBar = if (darkBar) Color.White else Color(0xFF102030)
    val accent = if (darkBar) lerp(scheme.primary, Color.White, 0.32f) else lerp(scheme.primary, Color(0xFF0A2438), 0.32f)

    val barModifier = if (taskbar) {
        Modifier.fillMaxWidth()
    } else {
        Modifier
            .navigationBarsPadding()
            .fillMaxWidth()
            .padding(
                start = DockMetrics.horizontalInset,
                end = DockMetrics.horizontalInset,
                top = DockMetrics.verticalGap,
                bottom = DockMetrics.dockBottomInset,
            )
    }

    Box(
        barModifier
            .clip(shape)
            .background(glass)
            .crystalReflection(DockMetrics.dockCornerRadius, if (darkBar) 0.26f else 0.34f)
            .border(0.6.dp, (if (darkBar) Color.White else Color(0xFF102030)).copy(alpha = if (darkBar) 0.16f else 0.12f), shape)
            .then(if (taskbar) Modifier.navigationBarsPadding() else Modifier)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { (key, tab) ->
                val isSelected = key == selected
                val icon = when {
                    key == HOME_TAB_KEY -> AppIcons.Home
                    tab != null -> tab.icon
                    else -> AppIcons.MoreHoriz
                }
                val label = when {
                    key == HOME_TAB_KEY -> "Home"
                    tab != null -> stringResource(tab.title)
                    else -> stringResource(R.string.tab_more)
                }
                val bounce by animateFloatAsState(
                    targetValue = if (isSelected) 1.18f else 1f,
                    animationSpec = tween(durationMillis = MotionTokens.feedbackMs, easing = MotionTokens.softLanding),
                    label = "dockBounce",
                )
                val lift by animateFloatAsState(
                    targetValue = if (isSelected) -2f else 0f,
                    animationSpec = tween(durationMillis = MotionTokens.feedbackMs, easing = MotionTokens.softLanding),
                    label = "dockLift",
                )
                val pill = RoundedCornerShape(if (taskbar) 8.dp else 22.dp)
                val orb = false // Home uses the same plain icon style as the other tabs
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 2.dp)
                        .clip(pill)
                        .then(
                            if (isSelected) {
                                Modifier
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                accent.copy(alpha = if (darkBar) 0.24f else 0.16f),
                                                accent.copy(alpha = if (darkBar) 0.10f else 0.08f),
                                            )
                                        )
                                    )
                                    .border(0.6.dp, accent.copy(alpha = if (darkBar) 0.34f else 0.24f), pill)
                            } else {
                                Modifier
                            }
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            if (!isSelected) {
                                val position = items.indexOfFirst { it.first == key }.coerceAtLeast(0)
                                AeroSounds.play(AeroSounds.Kind.Dock, 0.88f + 0.08f * position)
                            }
                            onSelect(key)
                        }
                        .padding(top = 7.dp, bottom = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.graphicsLayer {
                            scaleX = bounce
                            scaleY = bounce
                            translationY = lift * density
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            icon,
                            contentDescription = label,
                            tint = if (isSelected) accent else onBar.copy(alpha = if (darkBar) 0.72f else 0.64f),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            shadow = if (darkBar) androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.40f), Offset(0f, 1f), 3f) else null,
                        ),
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) accent else onBar.copy(alpha = if (darkBar) 0.76f else 0.68f),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
