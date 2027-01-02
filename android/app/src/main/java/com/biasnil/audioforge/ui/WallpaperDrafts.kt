package com.biasnil.audioforge.ui

import androidx.compose.runtime.MutableState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biasnil.audioforge.data.VideoTrimmer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import kotlin.concurrent.thread

/** A downloaded or streamed video waiting for the person to preview or pick which part to keep. */
class WallpaperDraft(
    val file: File,
    val workDir: File,
    val durationMs: Long,
    val hint: String?,
    val onSaved: (Uri) -> Unit,
    val streamUrl: String? = null,
)

/**
 * Lives at the app root so a video preview stays alive even after navigating away from the
 * Wallpapers tab. Only dismissed explicitly or replaced by a new video.
 */
object WallpaperDrafts {
    private val draftFlow = MutableStateFlow<WallpaperDraft?>(null)
    private val openFlow = MutableStateFlow(false)

    val draft: StateFlow<WallpaperDraft?> = draftFlow.asStateFlow()
    val dialogOpen: StateFlow<Boolean> = openFlow.asStateFlow()

    fun offer(next: WallpaperDraft, open: Boolean = true) {
        val old = draftFlow.value
        draftFlow.value = next
        openFlow.value = open
        if (old != null && old !== next) deleteInBackground(old)
    }

    fun openDialog() {
        if (draftFlow.value != null) openFlow.value = true
    }

    /** Hides the dialog while keeping the draft alive across tabs. */
    fun hideDialog() {
        openFlow.value = false
    }

    /** Deletes the temporary draft file. */
    fun discard() {
        val old = draftFlow.value
        draftFlow.value = null
        openFlow.value = false
        if (old != null) deleteInBackground(old)
    }

    private fun deleteInBackground(old: WallpaperDraft) {
        thread(name = "wallpaper-draft-cleanup") { runCatching { old.workDir.deleteRecursively() } }
    }
}

/** Downloads run here rather than in a screen, so leaving the menu does not stop them. */
object WallpaperJobs {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var watching = 0
    private val states = HashMap<String, MutableState<Any?>>()

    @Suppress("UNCHECKED_CAST")
    fun <T> state(key: String, initial: T): MutableState<T> =
        states.getOrPut(key) { mutableStateOf<Any?>(initial) } as MutableState<T>
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Root-mounted host for the live wallpaper video preview & trimmer. When minimized, the same
 * player becomes a compact floating preview that remains available on every app page.
 */
@Composable
fun WallpaperDraftHost(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val draft by WallpaperDrafts.draft.collectAsStateWithLifecycle()
    val open by WallpaperDrafts.dialogOpen.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val container = LocalAppContainer.current
    val current = draft ?: return
    val draftKey = current.file.absolutePath
    var saving by remember(draftKey) { mutableStateOf(false) }
    var progress by remember(draftKey) { mutableStateOf<Float?>(null) }
    var cutError by remember(draftKey) { mutableStateOf<String?>(null) }
    var followSong by remember(draftKey) { mutableStateOf(false) }
    var fitWhole by remember(draftKey) { mutableStateOf(false) }
    var volume by remember(draftKey) { mutableStateOf(0.70f) }
    var speed by remember(draftKey) { mutableStateOf(1f) }

    fun keep(range: Pair<Long, Long>?) {
        if (saving) return
        saving = true
        cutError = null
        WallpaperJobs.scope.launch {
            try {
                progress = null
                val saved = current.streamUrl?.let { url ->
                    VideoTrimmer.saveFromStream(context, url, range?.first ?: 0L, range?.second ?: current.durationMs) { progress = it }
                } ?: VideoTrimmer.saveAsWallpaper(context, current.file, range)
                saveWallpaperFit(context, saved.toString(), fitWhole)
                val savedStr = saved.toString()
                context.getSharedPreferences(WALL_PREFS, 0).edit()
                    .putFloat("vol:$savedStr", volume.coerceIn(0f, 1f))
                    .putFloat("speed:$savedStr", speed.coerceIn(0.5f, 2f))
                    .apply()
                val wantFollow = followSong
                current.onSaved(saved)
                progress = 1f
                container.store.update { st ->
                    st.copy(
                        wallpapers = st.wallpapers.map { entry ->
                            if (entry.videoUri == savedStr) entry.copy(syncToSong = wantFollow) else entry
                        },
                    )
                }
                AeroSounds.playSuccess()
                WallpaperDrafts.hideDialog()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                cutError = (e.message ?: "The cut failed.").take(180)
                AeroSounds.playError()
            } finally {
                saving = false
            }
        }
    }

    // Keep the ExoPlayer composition mounted while minimized. The editor becomes a small floating
    // video window, so the user can still see, pause, resume, or reopen it on any app page.
    VideoCutDialog(
        durationMs = current.durationMs,
        previewUri = current.streamUrl ?: Uri.fromFile(current.file).toString(),
        modifier = modifier,
        visible = open,
        progress = progress,
        busy = saving,
        error = cutError,
        hint = current.hint,
        initialFollowSong = followSong,
        initialFitWhole = fitWhole,
        initialVolume = volume,
        initialSpeed = speed,
        onOptionsChanged = { follow, fit, nextVolume, nextSpeed ->
            followSong = follow
            fitWhole = fit
            volume = nextVolume
            speed = nextSpeed
        },
        onUsePart = { from, to -> keep(from to to) },
        onUseWhole = { keep(null) },
        onCancel = { WallpaperDrafts.hideDialog() },
        onResume = { cutError = null; AeroSounds.play(AeroSounds.Kind.Tap); WallpaperDrafts.openDialog() },
        onDismissPreview = { WallpaperDrafts.discard() },
    )
}
