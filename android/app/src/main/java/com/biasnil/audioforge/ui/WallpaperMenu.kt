package com.biasnil.audioforge.ui

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private fun time(s: Long) = "%d:%02d".format(s / 60, s % 60)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Chip(label: String, on: Boolean = false, enabled: Boolean = true, click: () -> Unit) {
    FilterChip(selected = on, enabled = enabled, onClick = { AeroSounds.play(AeroSounds.Kind.Tap); click() }, label = { Text(label) })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { content() }
}

/** One menu for every wallpaper video: Cut, Picture and Sound, one page at a time. Times are seconds. */
@Composable
fun WallpaperMenu(
    volume: Float, onVolume: (Float) -> Unit,
    speed: Float, onSpeed: (Float) -> Unit,
    fit: Boolean, onFit: (Boolean) -> Unit,
    follow: Boolean? = null, onFollow: (Boolean) -> Unit = {},
    total: Long = 0L, start: Long = 0L, end: Long = 0L,
    now: () -> Long = { 0L }, onRange: (Long, Long) -> Unit = { _, _ -> },
    enabled: Boolean = true,
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(WALL_PREFS, 0) }
    var page by remember { mutableStateOf(if (total > 0) "Cut" else "Picture") }
    var dim by remember { mutableStateOf(prefs.getFloat("dim", 0f)) }
    var mirror by remember { mutableStateOf(prefs.getBoolean("mirror", false)) }
    val least = minOf(3L, total)
    fun range(from: Long, to: Long) {
        val a = from.coerceIn(0L, total - least)
        onRange(a, to.coerceIn(a + least, total))
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Chips {
            listOf("Cut", "Picture", "Sound").filter { total > 0 || it != "Cut" }.forEach { Chip(it, page == it) { page = it } }
        }
        when (page) {
            "Cut" -> {
                val length = end - start
                Text("${time(start)} → ${time(end)}  (${time(length)} long)", style = MaterialTheme.typography.titleMedium)
                SfxRangeSlider(
                    value = start.toFloat()..end.toFloat(), valueRange = 0f..total.toFloat(), enabled = enabled,
                    onValueChange = { range(it.start.toLong(), it.endInclusive.toLong()) },
                )
                Chips {
                    Chip("Start here", enabled = enabled) { val t = now(); range(t, maxOf(end, t + least)) }
                    Chip("End here", enabled = enabled) { val t = now(); range(minOf(start, t - least), t) }
                    Chip("◀ Previous part", enabled = enabled) { val a = maxOf(0L, start - length); range(a, a + length) }
                    Chip("Next part ▶", enabled = enabled) { val a = minOf(total - length, start + length); range(a, a + length) }
                }
                Chips {
                    listOf(5L to "5s", 10L to "10s", 30L to "30s", 60L to "1m", 180L to "3m").filter { it.first <= total }.forEach { (s, label) ->
                        Chip(label, length == s, enabled) { val a = minOf(start, total - s); range(a, a + s) }
                    }
                    Chip("All", length == total, enabled) { range(0L, total) }
                }
                Chips {
                    Chip("Start −1s", enabled = enabled) { range(start - 1, end) }
                    Chip("Start +1s", enabled = enabled) { range(minOf(start + 1, end - least), end) }
                    Chip("End −1s", enabled = enabled) { range(start, maxOf(end - 1, start + least)) }
                    Chip("End +1s", enabled = enabled) { range(start, end + 1) }
                }
            }
            "Picture" -> {
                Chips {
                    Chip("Fill screen", !fit, enabled) { onFit(false) }
                    Chip("Whole video", fit, enabled) { onFit(true) }
                    if (follow != null) Chip("Follow song", follow, enabled) { onFollow(!follow) }
                }
                Text(if (follow == true) "Speed follows the song" else "Speed", style = MaterialTheme.typography.labelLarge)
                Chips {
                    listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach {
                        Chip(it.toString().removeSuffix(".0") + "×", speed == it, enabled && follow != true) { onSpeed(it) }
                    }
                }
                Text("Look (all video wallpapers)", style = MaterialTheme.typography.labelLarge)
                Chips {
                    listOf(0f to "No dim", 0.25f to "Dim 25%", 0.45f to "Dim 45%", 0.65f to "Dim 65%").forEach { (v, label) ->
                        Chip(label, dim == v) { dim = v; prefs.edit().putFloat("dim", v).apply() }
                    }
                    Chip("Mirror", mirror) { mirror = !mirror; prefs.edit().putBoolean("mirror", mirror).apply() }
                }
            }
            else -> {
                Text("Video sound: ${(volume * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                Chips {
                    listOf(0f to "Mute", 0.25f to "25%", 0.5f to "50%", 0.7f to "70%", 1f to "100%").forEach { (v, label) ->
                        Chip(label, volume == v, enabled) { onVolume(v) }
                    }
                }
                SfxSlider(value = volume, onValueChange = onVolume, enabled = enabled)
            }
        }
    }
}

/** Dim and mirror, applied to every video wallpaper. */
@Composable
fun Modifier.wallpaperLook(): Modifier {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(WALL_PREFS, 0) }
    var dim by remember { mutableStateOf(prefs.getFloat("dim", 0f)) }
    var mirror by remember { mutableStateOf(prefs.getBoolean("mirror", false)) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, _ ->
            dim = p.getFloat("dim", 0f)
            mirror = p.getBoolean("mirror", false)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    if (dim <= 0f && !mirror) return this // no extra layer unless a look is chosen
    return this
        .graphicsLayer { scaleX = if (mirror) -1f else 1f }
        .drawWithContent {
            drawContent()
            if (dim > 0f) drawRect(Color.Black, alpha = dim)
        }
}
