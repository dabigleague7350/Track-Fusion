package com.biasnil.audioforge.ui

import androidx.compose.material3.SegmentedButton as MaterialSegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape

/*
 * Standard Android Material 3 controls, matching the theme's accent and light/dark scheme cleanly.
 * Kept in this package so every screen uses native Android toggles, segments, and radio buttons
 * without forced glass pills or thick white outlines.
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
        colors = SegmentedButtonDefaults.colors(
            inactiveContainerColor = androidx.compose.ui.graphics.Color.Transparent,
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
