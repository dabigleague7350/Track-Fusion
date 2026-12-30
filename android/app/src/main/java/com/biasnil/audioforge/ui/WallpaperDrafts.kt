package com.biasnil.audioforge.ui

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

    fun offer(next: WallpaperDraft) {
        val old = draftFlow.value
        draftFlow.value = next
        openFlow.value = true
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

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Root-mounted host for the live wallpaper video preview & trimmer. When minimized, shows a sleek
 * floating pill so you can jump back to the preview from anywhere in the app.
 */
@Composable
fun WallpaperDraftHost(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val draft by WallpaperDrafts.draft.collectAsStateWithLifecycle()
    val open by WallpaperDrafts.dialogOpen.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val container = LocalAppContainer.current
    var saving by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var cutError by remember { mutableStateOf<String?>(null) }
    var applied by remember { mutableStateOf(false) }
    var followSong by remember { mutableStateOf(false) }
    var fitWhole by remember { mutableStateOf(false) }

    val current = draft ?: return

    fun keep(range: Pair<Long, Long>?) {
        if (saving) return
        saving = true
        cutError = null
        scope.launch {
            try {
                progress = null
                val saved = current.streamUrl?.let { url ->
                    VideoTrimmer.saveFromStream(context, url, range?.first ?: 0L, range?.second ?: current.durationMs) { progress = it }
                } ?: VideoTrimmer.saveAsWallpaper(context, current.file, range)
                saveWallpaperFit(context, saved.toString(), fitWhole)
                val savedStr = saved.toString()
                val wantFollow = followSong
                current.onSaved(saved)
                container.store.update { st ->
                    st.copy(
                        wallpapers = st.wallpapers.map { entry ->
                            if (entry.videoUri == savedStr) entry.copy(syncToSong = wantFollow) else entry
                        },
                    )
                }
                applied = true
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

    if (open) {
        VideoCutDialog(
            durationMs = current.durationMs,
            previewUri = current.streamUrl ?: Uri.fromFile(current.file).toString(),
            progress = progress,
            busy = saving,
            error = cutError,
            hint = current.hint,
            initialFollowSong = followSong,
            initialFitWhole = fitWhole,
            onOptionsChanged = { follow, fit -> followSong = follow; fitWhole = fit },
            onUsePart = { from, to -> keep(from to to) },
            onUseWhole = { keep(null) },
            onCancel = { WallpaperDrafts.hideDialog() },
        )
    } else {
        val accent = MaterialTheme.colorScheme.primary
        Row(
            modifier = modifier
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(50))
                .background(Color(0xE00C1829))
                .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(50))
                .clickable { cutError = null; AeroSounds.play(AeroSounds.Kind.Tap); WallpaperDrafts.openDialog() }
                .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Play, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
            Text(
                if (applied) "Edit cut" else "Resume preview",
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
            IconButton(
                onClick = { applied = false; WallpaperDrafts.discard() },
                modifier = Modifier.size(28.dp),
            ) {
                Icon(AppIcons.Close, contentDescription = "Dismiss preview", tint = Color.White.copy(alpha = 0.78f), modifier = Modifier.size(16.dp))
            }
        }
    }
}
