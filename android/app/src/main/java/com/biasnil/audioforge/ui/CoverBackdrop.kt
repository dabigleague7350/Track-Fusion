package com.biasnil.audioforge.ui

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.biasnil.audioforge.data.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * A "shader" made from a song's cover: a soft frosted-glass blur of the picture (see
 * [SoftBlur], which works on every Android version, unlike Compose's blur() or AGSL shaders),
 * pushed to richer colours, then dimmed (dark theme) or washed (light theme) so the text on
 * top stays white on dark / black on light, and faded into the page colour towards the bottom.
 *
 * Used behind the Home / library screens for the playing song and behind album pages for the
 * album's own cover. With no song (or a radio station) it is just the page colour.
 */
@Composable
fun CoverBackdrop(track: Track?, modifier: Modifier = Modifier) {
    val page = MaterialTheme.colorScheme.background
    val dark = page.luminance() < 0.5f
    val safeBase = if (dark) page else Color(0xFF1A2230).copy(alpha = 0.08f)
    Box(modifier.background(if (track != null && !track.isRadio) safeBase else page)) {
        if (track != null && !track.isRadio) CoverShader(track, dark, page)
    }
}

/** Blurs already made, by the picture they were made from, so a backdrop that comes back has it at once. */
private val blurredCovers: MutableMap<Bitmap, ImageBitmap> =
    java.util.Collections.synchronizedMap(java.util.WeakHashMap())

private suspend fun blurOf(cover: Bitmap): ImageBitmap {
    blurredCovers[cover]?.let { return it }
    val made = withContext(Dispatchers.Default) { SoftBlur.fromCover(cover) }
    blurredCovers[cover] = made
    return made
}

/**
 * Gets the playing song's pictures ready while nothing is moving, so the player opens with its cover and
 * blurred background already there instead of sliding in blank and filling in afterwards.
 */
@Composable
internal fun PlayerArtPrewarm(track: Track?) {
    if (track == null || track.isRadio) return
    rememberCoverArt(track, decodeSize = 400.dp) // the player's big cover
    val small by rememberCoverArt(track, decodeSize = 72.dp)
    LaunchedEffect(small) { small?.let { blurOf(it) } }
}

@Composable
private fun CoverShader(track: Track, dark: Boolean, page: Color) {
    // Keep the previous blur while a replacement is prepared off the main thread.
    // A track with no artwork explicitly clears it instead of showing the previous song's cover.
    val cover by rememberCoverArt(track, decodeSize = 72.dp)
    // Starts with the blur if it has been made before: the sheet or page arrives with its picture.
    val blurred = remember { mutableStateOf<ImageBitmap?>(cover?.let { blurredCovers[it] }) }
    LaunchedEffect(track.uri, cover) {
        val picture = cover
        if (picture == null) {
            // Allow a just-selected track a short artwork lookup window; clear only if it stays missing.
            delay(500L)
            if (cover == null) blurred.value = null
        } else {
            blurred.value = blurOf(picture)
        }
    }
    val saturated = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.24f) }) }
    Crossfade(targetState = blurred.value, animationSpec = MotionTokens.ambientTween(), label = "coverShader", modifier = Modifier.fillMaxSize()) { image ->
        if (image != null) {
            Box(Modifier.fillMaxSize()) {
                Image(
                    bitmap = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = saturated,
                    modifier = Modifier.fillMaxSize().alpha(if (dark) 0.90f else 0.78f),
                )
                // Rich atmospheric glass tint: removes the washed-out milky white cast on light album pages.
                Box(
                    Modifier.fillMaxSize().background(
                        if (dark) Color.Black.copy(alpha = 0.28f)
                        else Color(0xFF0A1424).copy(alpha = 0.07f)
                    )
                )
                // Subtle bottom depth so album covers stay vivid across the full screen.
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.55f to page.copy(alpha = if (dark) 0.14f else 0.10f),
                            1f to page.copy(alpha = if (dark) 0.38f else 0.26f),
                        )
                    )
                )
            }
        }
    }
}

/** Richer cover colours, for a player that looks lit by its artwork. */
internal val LightingBoost = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.5f) })
