package com.biasnil.audioforge.ui
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biasnil.audioforge.R
import com.biasnil.audioforge.data.TrackSort
import com.biasnil.audioforge.data.searchTracks
import com.biasnil.audioforge.data.sortTracks
import com.biasnil.audioforge.linkdownload.LinkDownloadFeature
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

/**
 * The desktop's Wallpapers tab: a global video used for any song without
 * its own, plus videos assigned to chosen songs. The first assignment that
 * contains a song wins; turning wallpapers off and the opacity are in
 * Settings.
 */
@Composable
fun WallpapersTab(onOpenPage: (Page) -> Unit) {
    val container = LocalAppContainer.current
    val wallpapers = container.wallpapers
    val settings by container.store.settings.collectAsStateWithLifecycle()
    var removingId by rememberSaveable { mutableStateOf<String?>(null) }
    var timingId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingUri by remember { mutableStateOf<Uri?>(null) }

    val pickGlobal = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) wallpapers.setGlobal(uri)
    }
    // New assignment: pick the video, then the songs (the entry is only created once songs are chosen).
    val pickForSongs = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onOpenPage(Page.WallpaperTracks(entryId = null, newVideoUri = uri.toString()))
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        // Per-video Follow Song and Fit options live right inside the video cut/part picker.
        SectionHeader(stringResource(R.string.wallpaper_global))

        Text(
            text = settings.globalWallpaperUri.ifEmpty { null }?.let(wallpapers::displayName)
                ?: stringResource(R.string.wallpaper_none),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        Row(Modifier.padding(horizontal = 8.dp)) {
            TextButton(onClick = { pickGlobal.launch(arrayOf("video/*")) }) {
                Text(stringResource(R.string.wallpaper_choose_video))
            }
            if (settings.globalWallpaperUri.isNotEmpty()) {
                TextButton(onClick = { editingUri = Uri.parse(settings.globalWallpaperUri) }) { Text("Edit") }
                TextButton(onClick = wallpapers::clearGlobal) { Text(stringResource(R.string.wallpaper_clear)) }
            }
        }
        // The GitHub build exposes yt-dlp here for direct video URLs from supported third-party hosts.
        // The Play build's LinkDownloadFeature stub intentionally renders nothing.
        LinkDownloadFeature.WallpaperVideoImporter { uri ->
            wallpapers.setGlobal(uri)
            AeroSounds.play(AeroSounds.Kind.AlbumOpen)
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        SectionHeader(stringResource(R.string.wallpaper_per_song))
        if (settings.wallpapers.isEmpty()) {
            Text(
                text = stringResource(R.string.wallpaper_per_song_none),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        settings.wallpapers.forEach { entry ->
            ListItem(
                colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                headlineContent = {
                    Text(wallpapers.displayName(entry.videoUri), maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                supportingContent = {
                    val rowContext = androidx.compose.ui.platform.LocalContext.current
                    val rowFit = remember(entry.videoUri) { readWallpaperFit(rowContext, entry.videoUri) }
                    val cue = buildString {
                        append(trackCountText(entry.trackUris.size))
                        if (entry.syncToSong) append(" · Synced")
                        if (rowFit) append(" · Fit")
                        if (entry.songStartMs > 0L || entry.songEndMs > 0L) {
                            val from = "%d:%02d".format(entry.songStartMs / 60000, entry.songStartMs / 1000 % 60)
                            val to = if (entry.songEndMs > 0L) "%d:%02d".format(entry.songEndMs / 60000, entry.songEndMs / 1000 % 60) else "end"
                            append(" · $from–$to")
                        }
                    }
                    Text(cue)
                },
                trailingContent = {
                    Row {
                        TextButton(onClick = { editingUri = Uri.parse(entry.videoUri) }) { Text("Edit") }
                        TextButton(onClick = { timingId = entry.id }) { Text("Sync") }
                        TextButton(onClick = { onOpenPage(Page.WallpaperTracks(entryId = entry.id, newVideoUri = null)) }) {
                            Text(stringResource(R.string.wallpaper_edit_songs))
                        }
                        TextButton(onClick = { removingId = entry.id }) { Text(stringResource(R.string.remove)) }
                    }
                },
            )
        }
        Button(
            onClick = { pickForSongs.launch(arrayOf("video/*")) },
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(16.dp),
        ) {
            Icon(AppIcons.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.wallpaper_add))
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        // The level showcase: one look for every song of the album (a game level, a record) that is
        // playing, found and pinned as each song's own live wallpaper.
        LevelShowcase()
    }

    timingId?.let { id ->
        val entry = settings.wallpapers.firstOrNull { it.id == id }
        if (entry != null) {
            val dlgContext = androidx.compose.ui.platform.LocalContext.current
            var sync by remember(entry.id) { mutableStateOf(entry.syncToSong) }
            var fitWhole by remember(entry.id) { mutableStateOf(readWallpaperFit(dlgContext, entry.videoUri)) }
            var offsetMs by remember(entry.id) { mutableStateOf(entry.startOffsetMs) }
            var startMs by remember(entry.id) { mutableStateOf(entry.songStartMs) }
            var endMs by remember(entry.id) { mutableStateOf(entry.songEndMs) }
            fun fmt(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)
            AlertDialog(
                onDismissRequest = { timingId = null },
                title = { Text("Fix / Sync Wallpaper Part") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = sync, onCheckedChange = { sync = it })
                            Text("Follow song timeline (YouTube-style)")
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = fitWhole, onCheckedChange = { fitWhole = it })
                            Text("Fit whole video (no cropping)")
                        }
                        Text("Video starts at: ${fmt(offsetMs)}", style = MaterialTheme.typography.labelLarge)
                        Row {
                            TextButton({ AeroSounds.playCounter(0, 6); offsetMs = (offsetMs - 5000L).coerceAtLeast(0L) }) { Text("-5s") }
                            TextButton({ AeroSounds.playCounter(1, 6); offsetMs = (offsetMs - 1000L).coerceAtLeast(0L) }) { Text("-1s") }
                            TextButton({ AeroSounds.playCounter(3, 6); offsetMs += 1000L }) { Text("+1s") }
                            TextButton({ AeroSounds.playCounter(5, 6); offsetMs += 5000L }) { Text("+5s") }
                        }
                        Text("Show from song time: ${fmt(startMs)}", style = MaterialTheme.typography.labelLarge)
                        Row {
                            TextButton({ AeroSounds.playCounter(0, 6); startMs = (startMs - 5000L).coerceAtLeast(0L) }) { Text("-5s") }
                            TextButton({ AeroSounds.playCounter(1, 6); startMs = (startMs - 1000L).coerceAtLeast(0L) }) { Text("-1s") }
                            TextButton({ AeroSounds.playCounter(3, 6); startMs += 1000L }) { Text("+1s") }
                            TextButton({ AeroSounds.playCounter(5, 6); startMs += 5000L }) { Text("+5s") }
                        }
                        Text("Stop at song time: ${if (endMs == 0L) "End of song" else fmt(endMs)}", style = MaterialTheme.typography.labelLarge)
                        Row {
                            TextButton({ AeroSounds.playCounter(0, 6); endMs = (endMs - 5000L).coerceAtLeast(0L) }) { Text("-5s") }
                            TextButton({ AeroSounds.playCounter(1, 6); endMs = (endMs - 1000L).coerceAtLeast(0L) }) { Text("-1s") }
                            TextButton({ AeroSounds.playCounter(3, 6); endMs += 1000L }) { Text("+1s") }
                            TextButton({ AeroSounds.playCounter(5, 6); endMs += 5000L }) { Text("+5s") }
                            if (endMs > 0L) TextButton({ endMs = 0L }) { Text("Full") }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        saveWallpaperFit(dlgContext, entry.videoUri, fitWhole)
                        wallpapers.updateEntryTiming(entry.id, sync, offsetMs, startMs, endMs)
                        timingId = null
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { timingId = null }) { Text(stringResource(R.string.cancel)) } },
            )
        } else timingId = null
    }
    editingUri?.let { target ->
        WallpaperEditor(target) { out ->
            if (out != null && out != target) {
                val matched = settings.wallpapers.firstOrNull { it.videoUri == target.toString() }
                if (matched != null) {
                    wallpapers.addEntry(out, matched.trackUris, matched.syncToSong, matched.startOffsetMs, matched.songStartMs, matched.songEndMs)
                    wallpapers.removeEntry(matched.id)
                } else if (settings.globalWallpaperUri == target.toString()) {
                    wallpapers.setGlobal(out)
                }
            }
            editingUri = null
        }
    }
    removingId?.let { id ->
        AlertDialog(
            onDismissRequest = { removingId = null },
            title = { Text(stringResource(R.string.wallpaper_remove_title)) },
            text = { Text(stringResource(R.string.wallpaper_remove_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    wallpapers.removeEntry(id)
                    removingId = null
                }) { Text(stringResource(R.string.remove)) }
            },
            dismissButton = {
                TextButton(onClick = { removingId = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/**
 * In-app level showcase finder. It searches real video results and previews them in Track Fusion's WebView.
 * The local-video import remains available for assigning a file as a Media3 live wallpaper.
 */
@Composable
private fun LevelShowcase() {
    val container = LocalAppContainer.current
    val settings by container.store.settings.collectAsStateWithLifecycle()
    val tracks by container.library.tracks.collectAsStateWithLifecycle()
    val playback by container.playback.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val current = playback.current
    val level = current?.album.orEmpty()
    val levelTracks = remember(tracks, level) {
        if (level.isEmpty()) emptyList() else tracks.filter { it.album == level }
    }
    // These stay put when the song changes, so a download that is running (or a result list being read) is not
    // thrown away by the next track starting. Each download is applied to the song that was playing when it began.
    var results by remember { mutableStateOf<List<com.biasnil.audioforge.data.ShowcaseVideo>?>(null) }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    // The search words start as the playing song itself, cleaned of track numbers and "(Original Soundtrack)"
    // style extras; the two buttons add what they look for. Once the words are edited by hand, the buttons
    // use exactly those words instead.
    val cleanTitle = remember(current?.title) { showcaseTerm(current?.title.orEmpty()) }
    val cleanGame = remember(level) { showcaseTerm(level) }
    val cleanArtist = remember(current?.artist) { showcaseTerm(current?.artist.orEmpty()) }
    val suggestedQuery = remember(cleanTitle, cleanGame, cleanArtist) {
        listOf(cleanGame, cleanTitle).filter { it.isNotBlank() }.distinct().joinToString(" ")
            .ifBlank { cleanArtist }
    }
    var editing by remember { mutableStateOf<Pair<Uri, String>?>(null) }
    editing?.let { (video, song) ->
        WallpaperEditor(video) { out ->
            if (out != null && out != video) container.wallpapers.assignToSong(out, song)
            editing = null
        }
    }
    var query by rememberSaveable(current?.title, current?.artist, level) { mutableStateOf(suggestedQuery) }
    val edited = query.trim() != suggestedQuery.trim()
    val finder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val playing = current?.uri
        if (uri != null && playing != null) {
            container.wallpapers.assignToSong(uri, playing)
            AeroSounds.play(AeroSounds.Kind.AlbumOpen)
        }
    }

    var testing by remember { mutableStateOf(false) }
    var routes by remember { mutableStateOf<List<Pair<String, Boolean>>?>(null) }
    // Same layout as Music services (Settings -> Library): section title, one-line explanation, status ticks.
    // Clean wallpapers view without intrusive analyzer banner
    SectionHeader("Showcase finder")
    Column(Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
        // Clean UI without description blurb
        androidx.compose.material3.FilledTonalButton(
            onClick = {
                testing = true
                routes = null
                scope.launch {
                    routes = com.biasnil.audioforge.data.ShowcaseSearchRepository.ping()
                    testing = false
                }
            },
            enabled = !testing,
            modifier = Modifier.padding(top = 6.dp),
        ) { Text(if (testing) "Connecting\u2026" else "Connect and test") }
        if (testing) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
        routes?.forEach { (name, ok) ->
            if (ok || !name.startsWith("Invidious")) Text(
                if (ok) "\u2713 $name is connected" else "\u2717 $name could not be reached. Check your internet connection and try again.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
    if (current == null) {
        Text("Play a song first to find a matching level showcase.", color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        return
    }
    val covered = levelTracks.count { container.wallpapers.resolveVideoFor(it.uri, settings) != null }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "${current.title} · ${current.artist}",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "${levelTracks.size} level songs · $covered assigned",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        androidx.compose.material3.TextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search terms") },
            singleLine = true,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
            colors = androidx.compose.material3.TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                unfocusedContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                disabledContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f),
                focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                disabledIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    // Tries each wording in turn and shows the first that finds anything, so a too-specific first try
    // does not end in "no results".
    fun runSearch(wordings: List<String>) {
        searching = true
        searchError = null
        results = null
        scope.launch {
            try {
                var found: List<com.biasnil.audioforge.data.ShowcaseVideo> = emptyList()
                for (words in wordings.filter { it.isNotBlank() }.distinct()) {
                    found = com.biasnil.audioforge.data.ShowcaseSearchRepository.search(words, limit = 20)
                    if (found.isNotEmpty()) break
                }
                results = found
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                searchError = e.message ?: "Video search failed."
            } finally {
                searching = false
            }
        }
    }
    val gameplayWords = if (edited) listOf("$query gameplay", query)
    else listOf("$cleanGame $cleanTitle gameplay", "$cleanGame gameplay", "$cleanTitle gameplay")
    val musicWords = if (edited) listOf("$query music", query)
    else listOf("$cleanTitle $cleanArtist", "$cleanTitle music", cleanTitle)

    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        Button(
            enabled = !searching && query.isNotBlank(),
            onClick = { runSearch(gameplayWords) },
            modifier = Modifier.weight(1f),
        ) { Text(if (searching) "Searching…" else "Search gameplay") }
        Button(
            enabled = !searching && query.isNotBlank(),
            onClick = { runSearch(musicWords) },
            modifier = Modifier.weight(1f),
        ) { Text(if (searching) "Searching…" else "Search music") }
    }
    OutlinedButton(
        onClick = { finder.launch(arrayOf("video/*")) },
        modifier = Modifier.padding(horizontal = 12.dp),
    ) { Text("Import video") }
    if (searching) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
    searchError?.let {
        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
    }
    results?.let { matches ->
        // A wallpaper needs at least 3 seconds of footage; there is no upper limit.
        val usable = matches.filter { (it.seconds ?: Int.MAX_VALUE) >= MIN_WALLPAPER_SECONDS }
        if (usable.isEmpty()) {
            Text("No matching videos found.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        } else {
            Text("${usable.size} video results", style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            usable.forEach { video ->
                ListItem(
                    colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                    headlineContent = { Text(video.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Text(listOf(video.channel, video.duration).filter { it.isNotBlank() }.joinToString(" · "),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    trailingContent = {
                        TextButton(onClick = { InAppBrowser.open(video.embedUrl) }) { Text("Preview") }
                    },
                )
                if (video.isArchive) {
                    // Internet Archive items download as plain files (no yt-dlp, no FFmpeg), in every build.
                    ArchiveDownloadButton(video.videoId) { uri ->
                        container.wallpapers.assignToSong(uri, current.uri)
                        editing = uri to current.uri
                        AeroSounds.play(AeroSounds.Kind.AlbumOpen)
                    }
                } else if (LinkDownloadFeature.AVAILABLE) {
                    // Applied straight away, to the song that is playing and to no other.
                    LinkDownloadFeature.WallpaperVideoDownloadButton(video.watchUrl, video.seconds) { uri ->
                        container.wallpapers.assignToSong(uri, current.uri)
                        editing = uri to current.uri
                        AeroSounds.play(AeroSounds.Kind.AlbumOpen)
                    }
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)
            }
        }
    }
    if (settings.globalWallpaperUri.isNotEmpty() && levelTracks.isNotEmpty()) {
        TextButton(onClick = {
            container.wallpapers.addEntry(Uri.parse(settings.globalWallpaperUri), levelTracks.map { it.uri })
            AeroSounds.play(AeroSounds.Kind.AlbumOpen)
        }, modifier = Modifier.padding(horizontal = 8.dp)) { Text("Use global wallpaper") }
    }
}

/**
 * Checkbox list of every song, for which songs a wallpaper video applies to
 * (the desktop's WallpaperTrackPickerDialog). Editing an assignment starts
 * with its songs ticked; a new one ([newVideoUri]) is created on Done.
 */
@Composable
fun WallpaperTracksPage(entryId: String?, newVideoUri: String?, onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val settings by container.store.settings.collectAsStateWithLifecycle()
    val entry = entryId?.let { id -> settings.wallpapers.firstOrNull { it.id == id } }
    if (entry == null && newVideoUri == null) {
        LaunchedEffect(Unit) { onBack() } // assignment was removed
        return
    }
    val targetUri = entry?.videoUri ?: newVideoUri.orEmpty()
    val videoName = remember(entry, newVideoUri) {
        container.wallpapers.displayName(targetUri)
    }
    var followSong by remember(targetUri) { mutableStateOf(entry?.syncToSong ?: false) }
    var fitWhole by remember(targetUri) { mutableStateOf(readWallpaperFit(ctx, targetUri)) }
    val wallPrefs = remember(ctx) { ctx.getSharedPreferences(WALL_PREFS, 0) }
    var volume by remember(targetUri) { mutableFloatStateOf(wallPrefs.getFloat("vol:$targetUri", 0.70f).coerceIn(0f, 1f)) }
    var speed by remember(targetUri) { mutableFloatStateOf(wallPrefs.getFloat("speed:$targetUri", 1f).coerceIn(0.5f, 2f)) }
    SongChecklistPage(
        title = videoName,
        initial = entry?.trackUris.orEmpty(),
        allowNone = entry != null,
        onBack = onBack,
        header = {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).clickable { followSong = !followSong }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = followSong, onCheckedChange = { followSong = it })
                        Text("Follow song", style = MaterialTheme.typography.labelLarge)
                    }
                    Row(Modifier.weight(1f).clickable { fitWhole = !fitWhole }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = fitWhole, onCheckedChange = { fitWhole = it })
                        Text("Fit whole video", style = MaterialTheme.typography.labelLarge)
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Wallpaper audio", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                    Text("${(volume * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Slider(value = volume, onValueChange = { volume = it }, valueRange = 0f..1f)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Playback speed", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                    Text("${"%.2f".format(speed)}×", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Slider(value = speed, onValueChange = { speed = it }, valueRange = 0.5f..2f, enabled = !followSong)
                if (followSong) {
                    Text("Follow song uses the song's timing; speed is fixed at 1× while it is on.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
    ) { chosen ->
        saveWallpaperFit(ctx, targetUri, fitWhole)
        wallPrefs.edit()
            .putFloat("vol:$targetUri", volume.coerceIn(0f, 1f))
            .putFloat("speed:$targetUri", speed.coerceIn(0.5f, 2f))
            .apply()
        if (entry != null) {
            container.wallpapers.setEntryTracks(entry.id, chosen)
            container.wallpapers.updateEntryTiming(entry.id, followSong, entry.startOffsetMs, entry.songStartMs, entry.songEndMs)
        } else if (newVideoUri != null) {
            container.wallpapers.addEntry(Uri.parse(newVideoUri), chosen, syncToSong = followSong)
        }
    }
}

/**
 * A searchable checkbox list of every song, starting with [initial] ticked
 * (which songs a wallpaper video or visualizer GIF applies to). Done hands
 * the ticked songs, A-Z, to [onDone]; [allowNone] lets Done save none.
 */
@Composable
fun SongChecklistPage(
    title: String,
    initial: List<String>,
    allowNone: Boolean,
    onBack: () -> Unit,
    header: (@Composable () -> Unit)? = null,
    onDone: (List<String>) -> Unit,
) {
    val container = LocalAppContainer.current
    val libraryTracks by container.library.tracks.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf(initial) }
    val groups by container.library.groups.collectAsStateWithLifecycle()
    val shown = rememberInBackground(groups, query, debounceMs = if (query.isBlank()) 0 else SEARCH_DELAY_MS) {
        searchTracks(groups.byTitle, query)
    }.orEmpty()

    Scaffold(
        topBar = {
            DetailTopBar(title, onBack) {
                TextButton(
                    enabled = selected.isNotEmpty() || allowNone,
                    onClick = {
                        val chosen = selected.toSet()
                        onDone(groups.byTitle.map { it.uri }.filter { it in chosen })
                        onBack()
                    },
                ) { Text(stringResource(R.string.wallpaper_done_count, selected.size)) }
            }
        },
    ) { innerPadding ->
        Column(Modifier.padding(innerPadding)) {
            header?.invoke()
            SearchField(
                query = query,
                onQueryChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
            OutlinedButton(
                onClick = {
                    val shownUris = shown.map { it.uri }
                    selected = if (shownUris.all { it in selected }) selected - shownUris.toSet() else (selected + shownUris).distinct()
                },
                modifier = Modifier.padding(horizontal = 16.dp),
            ) { Text(stringResource(R.string.wallpaper_select_all_shown)) }
            LazyColumn {
                items(shown, key = { it.uri }) { track ->
                    val checked = track.uri in selected
                    ListItem(
                        colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                        leadingContent = { Checkbox(checked = checked, onCheckedChange = null) },
                        headlineContent = { Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(trackSubtitle(track), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.clickable {
                            selected = if (checked) selected - track.uri else selected + track.uri
                        },
                    )
                }
            }
        }
    }
}

/**
 * A song, album or artist name made fit for a video search: leading track numbers, bracketed extras such as
 * "(Original Soundtrack)" or "[Remastered]", and "OST" are dropped, since they make most searches find nothing.
 */
private fun showcaseTerm(raw: String): String =
    raw.replace(Regex("""[\(\[][^\)\]]*[\)\]]"""), " ")
        .replace(Regex("""^\s*\d{1,3}\s*[-.)_]*\s+"""), "")
        .replace(Regex("""(?i)\b(original (game )?soundtrack|ost|soundtrack)\b"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()

private const val MIN_WALLPAPER_SECONDS = 3

/** Preview an Internet Archive video, pick a part, and download only that part. */
@Composable
private fun ArchiveDownloadButton(identifier: String, onSaved: (Uri) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember(identifier) { mutableStateOf(false) }
    var error by remember(identifier) { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        var stage by remember(identifier) { mutableStateOf("Connecting\u2026") }
        OutlinedButton(
            enabled = !busy,
            onClick = {
                busy = true
                error = null
                stage = "Finding stream\u2026"
                scope.launch {
                    try {
                        val mirrors = com.biasnil.audioforge.data.ArchiveDownloader.streamMirrors(identifier)
                        var pickedStream: String? = null
                        var pickedMs: Long? = null
                        for ((idx, candidate) in mirrors.withIndex()) {
                            stage = if (idx == 0) "Loading preview\u2026" else "Trying mirror ${idx + 1}/${mirrors.size}\u2026"
                            val ms = withContext(Dispatchers.IO) {
                                runCatching { com.biasnil.audioforge.data.VideoTrimmer.remoteDurationMs(candidate) }.getOrNull()
                            }
                            if (ms != null && ms >= MIN_WALLPAPER_SECONDS * 1000L) {
                                pickedStream = candidate
                                pickedMs = ms
                                break
                            }
                        }
                        if (pickedStream == null || pickedMs == null) {
                            error = "No working mirror responded. Tap to retry or pick another result."
                        } else {
                            AeroSounds.playSuccess()
                            val work = java.io.File(context.cacheDir, "archive-video-" + java.util.UUID.randomUUID())
                            WallpaperDrafts.offer(WallpaperDraft(work, work, pickedMs, null, onSaved, pickedStream))
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error = (e.message ?: "Preview failed.").take(180)
                    } finally {
                        busy = false
                    }
                }
            },
        ) { Text(if (busy) stage else "Preview & pick a part") }
        if (busy) {
            androidx.compose.material3.LinearProgressIndicator(
                Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}
