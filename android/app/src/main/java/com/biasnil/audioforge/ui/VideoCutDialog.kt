package com.biasnil.audioforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.min

private fun clock(s: Long): String =
    if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)

/**
 * Fast, interactive wallpaper preview & trimmer dialog. Closing only minimizes to a floating
 * pill so you can keep browsing tabs while your preview stays ready.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoCutDialog(
    durationMs: Long,
    previewUri: String,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    busy: Boolean,
    error: String?,
    hint: String? = null,
    progress: Float? = null,
    initialFollowSong: Boolean = false,
    initialFitWhole: Boolean = false,
    initialVolume: Float = 0.70f,
    initialSpeed: Float = 1f,
    onOptionsChanged: (followSong: Boolean, fitWhole: Boolean, volume: Float, speed: Float) -> Unit = { _, _, _, _ -> },
    onUsePart: (startMs: Long, endMs: Long) -> Unit,
    onUseWhole: () -> Unit,
    onCancel: () -> Unit,
    onResume: () -> Unit = {},
    onDismissPreview: () -> Unit = {},
) {
    val total = max(1L, durationMs / 1000)
    val least = min(3L, total)
    var start by remember(previewUri) { mutableLongStateOf(if (total >= 120) 30L else 0L) }
    var end by remember(previewUri) { mutableLongStateOf(min(total, start + 30)) }
    var looping by remember(previewUri) { mutableStateOf(true) }
    var previewVolume by remember(previewUri) { mutableFloatStateOf(initialVolume.coerceIn(0f, 1f)) }
    var previewSpeed by remember(previewUri) { mutableFloatStateOf(initialSpeed.coerceIn(0.5f, 2f)) }
    var playing by remember(previewUri) { mutableStateOf(true) }
    var buffering by remember(previewUri) { mutableStateOf(true) }
    var currentSec by remember(previewUri) { mutableLongStateOf(0L) }
    var followSong by remember(previewUri) { mutableStateOf(initialFollowSong) }
    var fitWhole by remember(previewUri) { mutableStateOf(initialFitWhole) }
    LaunchedEffect(followSong, fitWhole, previewVolume, previewSpeed) {
        onOptionsChanged(followSong, fitWhole, previewVolume, previewSpeed)
    }

    val context = LocalContext.current
    val player = remember(previewUri) {
        val lc = DefaultLoadControl.Builder()
            .setBufferDurationsMs(1_200, 8_000, 400, 800)
            .build()
        ExoPlayer.Builder(context)
            .setLoadControl(lc)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                /* handleAudioFocus = */ false,
            )
            .build().apply {
                volume = 0f
                setSeekParameters(SeekParameters.CLOSEST_SYNC)
                setMediaItem(MediaItem.fromUri(previewUri))
                prepare()
                playWhenReady = true
            }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    // This player belongs to the root-mounted host, not the Wallpapers tab. When minimized it
    // continues silently so leaving the page does not kill the draft preview.
    LaunchedEffect(player, previewVolume, visible) { player.volume = if (visible) previewVolume else 0f }
    LaunchedEffect(player, previewSpeed) { player.setPlaybackSpeed(previewSpeed) }
    // A long clip opens at the selected trim-in point, not at the beginning of the source file.
    LaunchedEffect(player, start) { player.seekTo(start * 1000L) }
    LaunchedEffect(player, looping, start, end) {
        while (true) {
            currentSec = (player.currentPosition / 1000L).coerceIn(0L, total)
            if (looping && (player.currentPosition >= end * 1000 || player.playbackState == Player.STATE_ENDED)) {
                player.seekTo(start * 1000)
                if (!player.playWhenReady) player.play()
            }
            delay(180)
        }
    }

    fun startAt(second: Long) {
        val length = end - start
        start = second.coerceIn(0L, total - least)
        end = min(total, start + length)
        player.seekTo(start * 1000)
    }
    fun endAt(second: Long) {
        end = second.coerceIn(least, total)
        start = min(start, end - least)
        player.seekTo(max(start, end - 2) * 1000)
    }

    val accent = MaterialTheme.colorScheme.primary
    if (visible) Dialog(
        onDismissRequest = { onCancel() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.systemBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Wallpaper Preview", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                    TextButton(onClick = onCancel, enabled = !busy) { Text("Keep minimized") }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black),
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = {
                            PlayerView(it).apply {
                                useController = false
                                resizeMode = if (fitWhole) AspectRatioFrameLayout.RESIZE_MODE_FIT else AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            }
                        },
                        update = {
                            it.player = player
                            it.resizeMode = if (fitWhole) AspectRatioFrameLayout.RESIZE_MODE_FIT else AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        },
                    )
                    if (buffering) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.Center).size(34.dp), strokeWidth = 3.dp)
                    }
                    // Sleek overlay transport bar
                    Row(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.56f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { if (playing) player.pause() else player.play() },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(if (playing) AppIcons.Pause else AppIcons.Play, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Text("${clock(currentSec)} / ${clock(total)}", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { spd ->
                            val sel = previewSpeed == spd
                            Text(
                                "${if (spd == 1f) "1" else spd}×",
                                color = if (followSong) Color.White.copy(alpha = 0.28f) else if (sel) Color.White else Color.White.copy(alpha = 0.65f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .padding(horizontal = 2.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (sel && !followSong) accent else Color.Transparent)
                                    .clickable(enabled = !followSong && !busy) { previewSpeed = spd }
                                    .padding(horizontal = 6.dp, vertical = 3.dp),
                            )
                        }
                        IconButton(
                            onClick = { previewVolume = if (previewVolume <= 0.01f) 0.70f else 0f },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                if (previewVolume <= 0.01f) AppIcons.Close else AppIcons.Speaker,
                                contentDescription = if (previewVolume <= 0.01f) "Enable wallpaper audio" else "Mute wallpaper audio",
                                tint = if (previewVolume <= 0.01f) Color.White.copy(alpha = 0.65f) else accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                WallpaperMenu(
                    volume = previewVolume, onVolume = { previewVolume = it },
                    speed = previewSpeed, onSpeed = { previewSpeed = it },
                    fit = fitWhole, onFit = { fitWhole = it },
                    follow = followSong, onFollow = { followSong = it },
                    total = total, start = start, end = end,
                    now = { player.currentPosition / 1000L },
                    onRange = { from, to ->
                        if (from == start && to != end) player.seekTo(maxOf(from, to - 2) * 1000)
                        start = from
                        end = to
                    },
                    enabled = !busy,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Loop part · ${currentSec * 100 / total}% watched", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    Switch(checked = looping, onCheckedChange = { looping = it })
                }
                hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = accent) }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                if (busy) {
                    val pct = progress?.let { (it * 100).toInt().coerceIn(0, 100) }
                    if (pct != null) {
                        Text("Saving clip… $pct%", style = MaterialTheme.typography.labelMedium, color = accent)
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    } else {
                        Text("Preparing fast stream cut…", style = MaterialTheme.typography.labelMedium, color = accent)
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
                Button({ onUsePart(start * 1000, end * 1000) }, Modifier.fillMaxWidth(), enabled = !busy) {
                    val pct = progress?.let { (it * 100).toInt().coerceIn(0, 100) }
                    Text(if (busy) (if (pct != null) "Saving $pct%…" else "Saving…") else "Use this part")
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    if (total <= 600) TextButton(onUseWhole, enabled = !busy) { Text("Whole video") }
                    TextButton(onCancel) { Text("Minimize") }
                }
            }
        }
    } else {
        // A slim bar that stays on top of every page and says how much is done.
        var loaded by remember(player) { mutableStateOf(0) }
        LaunchedEffect(player) {
            while (true) {
                loaded = player.bufferedPercentage.coerceIn(0, 100)
                delay(400)
            }
        }
        val saved = !busy && error == null && progress == 1f
        val done: Float? = if (busy) progress else if (saved) 1f else loaded / 100f
        val status = when {
            error != null -> "Couldn’t save. Tap to see why."
            saved -> "Saved · 100% complete"
            busy -> progress?.let { "Saving · ${(it * 100).toInt().coerceIn(0, 100)}% complete" } ?: "Saving…"
            else -> "$loaded% loaded · ${clock(currentSec)} / ${clock(total)}"
        }
        Column(
            modifier
                .padding(horizontal = 10.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black.copy(alpha = 0.86f))
                .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                .clickable { onResume() },
        ) {
            Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                AndroidView(
                    modifier = Modifier.width(96.dp).height(54.dp).clip(RoundedCornerShape(8.dp)),
                    // A texture view, so the picture shows inside the rounded bar.
                    factory = {
                        val view = android.view.LayoutInflater.from(it).inflate(com.biasnil.audioforge.R.layout.video_wallpaper, null) as PlayerView
                        view.apply { useController = false }
                    },
                    update = {
                        it.player = player
                        it.resizeMode = if (fitWhole) AspectRatioFrameLayout.RESIZE_MODE_FIT else AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    },
                )
                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    Text("Wallpaper preview", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(status, color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, maxLines = 1)
                }
                IconButton(onClick = { if (playing) player.pause() else player.play() }, modifier = Modifier.size(32.dp)) {
                    Icon(if (playing) AppIcons.Pause else AppIcons.Play, contentDescription = "Play or pause preview", tint = Color.White, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDismissPreview, enabled = !busy, modifier = Modifier.size(32.dp)) {
                    Icon(AppIcons.Close, contentDescription = "Dismiss wallpaper preview", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
            if (done != null) LinearProgressIndicator(progress = { done }, modifier = Modifier.fillMaxWidth().height(3.dp))
            else LinearProgressIndicator(Modifier.fillMaxWidth().height(3.dp))
        }
    }
}
