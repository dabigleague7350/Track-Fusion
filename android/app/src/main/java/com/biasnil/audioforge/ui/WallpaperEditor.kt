package com.biasnil.audioforge.ui

import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.biasnil.audioforge.data.VideoTrimmer
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal const val WALL_PREFS = "wallpaper_edit"

private fun clock(ms: Float) = "%d:%02d".format(ms.toInt() / 60000, ms.toInt() / 1000 % 60)

/** Opens after a download: pick the part, set the video's sound and speed, then save. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WallpaperEditor(uri: Uri, onDone: (Uri?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val file = remember(uri) { File(uri.path.orEmpty()) }
    var total by remember(uri) { mutableFloatStateOf((VideoTrimmer.durationMs(file) ?: 1_000L).coerceAtLeast(1_000L).toFloat()) }
    var range by remember(uri) { mutableStateOf(0f..total) }
    val savedPrefs = remember(context) { context.getSharedPreferences(WALL_PREFS, 0) }
    var volume by remember(uri) { mutableFloatStateOf(savedPrefs.getFloat("vol:$uri", 0.70f).coerceIn(0f, 1f)) }
    var speed by remember(uri) { mutableFloatStateOf(savedPrefs.getFloat("speed:$uri", 1f).coerceIn(0.5f, 2f)) }
    var fit by remember(uri) { mutableStateOf(readWallpaperFit(context, uri.toString())) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var view by remember { mutableStateOf<VideoView?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }

    fun pick(start: Float, end: Float) {
        val from = start.coerceIn(0f, total)
        val to = end.coerceIn(0f, total)
        if (to - from >= 1000f) range = from..to
    }
    // The preview loops only the picked part.
    LaunchedEffect(view, range) {
        val v = view ?: return@LaunchedEffect
        v.seekTo(range.start.toInt())
        while (true) {
            delay(100)
            if (v.currentPosition >= range.endInclusive || !v.isPlaying) {
                v.seekTo(range.start.toInt())
                v.start()
            }
        }
    }
    LaunchedEffect(player, volume, speed) {
        runCatching {
            player?.let {
                it.setVolume(volume, volume)
                it.playbackParams = it.playbackParams.setSpeed(speed)
            }
        }
    }

    Dialog(onDismissRequest = { if (!busy) onDone(null) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.systemBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Edit wallpaper", style = MaterialTheme.typography.headlineSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                AndroidView(
                    factory = { c ->
                        VideoView(c).apply {
                            setAudioFocusRequest(AudioManager.AUDIOFOCUS_NONE)
                            setOnPreparedListener {
                                player = it
                                if (it.duration > 1000 && total <= 1001f) {
                                    total = it.duration.toFloat()
                                    range = 0f..total
                                }
                                it.setVolume(volume, volume)
                                runCatching { it.playbackParams = it.playbackParams.setSpeed(speed) }
                                start()
                            }
                            setVideoURI(uri)
                            view = this
                        }
                    },
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                )
                    WallpaperMenu(
                        volume = volume, onVolume = { volume = it },
                        speed = speed, onSpeed = { speed = it },
                        fit = fit, onFit = { fit = it },
                        total = (total / 1000f).toLong(),
                        start = (range.start / 1000f).toLong(),
                        end = (range.endInclusive / 1000f).toLong(),
                        now = { (view?.currentPosition ?: 0) / 1000L },
                        onRange = { from, to -> pick(from * 1000f, if (to >= (total / 1000f).toLong()) total else to * 1000f) },
                        enabled = !busy,
                    )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        busy = true
                        scope.launch {
                            runCatching {
                                val whole = range.start <= 0f && range.endInclusive >= total
                                // Any change gets a new file, so the wallpaper reloads with it.
                                val out = if (whole) uri else VideoTrimmer.saveAsWallpaper(
                                    context, file,
                                    range.start.toLong() to range.endInclusive.toLong(),
                                )
                                savedPrefs.edit()
                                    .putFloat("vol:$out", volume)
                                    .putFloat("speed:$out", speed)
                                    .putFloat("vol:$uri", volume)
                                    .putFloat("speed:$uri", speed)
                                    .apply()
                                saveWallpaperFit(context, out.toString(), fit)
                                    AeroSounds.playSuccess()
                                onDone(out)
                            }.onFailure { error = it.message ?: "Could not save."; busy = false }
                        }
                    },
                ) { Text(if (busy) "Saving…" else "Save") }
                TextButton({ onDone(null) }, Modifier.fillMaxWidth()) { Text("Keep as downloaded") }
            }
        }
    }
}
