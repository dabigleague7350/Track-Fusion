package com.biasnil.audioforge.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton as MaterialSegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/*
 * Standard Android Material 3 controls, styled with clean translucent tracks and no harsh
 * black or white borders/slabs in either Light or Dark mode.
 */

@Composable
fun Switch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    androidx.compose.material3.Switch(
        checked = checked,
        onCheckedChange = if (onCheckedChange == null) null else { next ->
            AeroSounds.play(AeroSounds.Kind.Tap)
            onCheckedChange(next)
        },
        modifier = modifier,
        enabled = enabled,
        colors = settingsSwitchColors(),
    )
}

@Composable
fun SingleChoiceSegmentedButtonRowScope.SegmentedButton(
    selected: Boolean,
    onClick: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val ink = scheme.onSurface
    val onAccent = if (scheme.primary.luminance() > 0.62f) Color(0xFF0A1420) else Color.White
    MaterialSegmentedButton(
        selected = selected,
        onClick = {
            if (!selected) AeroSounds.play(AeroSounds.Kind.Tap)
            onClick()
        },
        shape = shape,
        modifier = modifier,
        enabled = enabled,
        label = label,
        border = BorderStroke(0.dp, Color.Transparent),
        colors = SegmentedButtonDefaults.colors(
            activeContainerColor = scheme.primary,
            activeContentColor = onAccent,
            activeBorderColor = Color.Transparent,
            inactiveContainerColor = ink.copy(alpha = 0.08f),
            inactiveContentColor = ink,
            inactiveBorderColor = Color.Transparent,
            disabledActiveContainerColor = scheme.primary.copy(alpha = 0.35f),
            disabledActiveContentColor = onAccent.copy(alpha = 0.55f),
            disabledActiveBorderColor = Color.Transparent,
            disabledInactiveContainerColor = ink.copy(alpha = 0.04f),
            disabledInactiveContentColor = ink.copy(alpha = 0.40f),
            disabledInactiveBorderColor = Color.Transparent,
        ),
    )
}

@Composable
fun RadioButton(
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    androidx.compose.material3.RadioButton(
        selected = selected,
        onClick = if (onClick == null) null else { {
            if (!selected) AeroSounds.play(AeroSounds.Kind.Tap)
            onClick()
        } },
        modifier = modifier,
        enabled = enabled,
    )
}
