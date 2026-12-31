package com.biasnil.audioforge.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.font.FontWeight

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** The app's menus: a rounded panel at the bottom of the screen in place of Android's pop-up lists. */
@Composable
internal fun GlassMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!expanded) return
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, tween(220)) }
    Dialog(onDismissRequest, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClick = onDismissRequest),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(
                modifier = Modifier.padding(12.dp).widthIn(max = 520.dp).fillMaxWidth()
                    .graphicsLayer { translationY = (1f - rise.value) * size.height * 0.3f; alpha = rise.value }
                    .crystalDialogSurface(corner = 28.dp, reflectionStrength = 0.85f)
                    .clickable(remember { MutableInteractionSource() }, null) {},
                shape = RoundedCornerShape(28.dp),
                color = Color.Transparent,
                contentColor = readableInk(),
            ) {
                Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                    Box(
                        Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp, bottom = 6.dp).size(36.dp, 4.dp)
                            .clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)),
                    )
                    if (title != null) {
                        Text(
                            title, Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                            style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 20.dp).padding(bottom = 4.dp))
                    }
                    content()
                }
            }
        }
    }
}

/** One full-width choice in a [GlassMenu]. */
@Composable
internal fun GlassMenuRow(text: String, color: Color = Color.Unspecified, onClick: () -> Unit) {
    Text(
        text, Modifier.padding(horizontal = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 15.dp),
        color = color, fontSize = 16.sp, fontWeight = FontWeight.Medium,
    )
}
