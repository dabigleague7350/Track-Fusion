package com.biasnil.audioforge.ui
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.platform.LocalContext

import androidx.compose.foundation.layout.ExperimentalLayoutApi

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.biasnil.audioforge.R
import com.biasnil.audioforge.data.BandcampSearch
import com.biasnil.audioforge.data.BandcampTrack
import com.biasnil.audioforge.data.ShowcaseSearchRepository
import com.biasnil.audioforge.data.ShowcaseVideo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Track Fusion's in-app song search: one button, with the matches listed right here. Nothing opens a
 * website or another app. Matches may include covers or alternate recordings.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SourceLinkButtons(artist: String, title: String, modifier: Modifier = Modifier, album: String = "", showNote: Boolean = true, autoSearch: Boolean = false, onUse: ((com.biasnil.audioforge.data.FoundInfo) -> Unit)? = null) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    var results by remember(title, artist) { mutableStateOf<List<com.biasnil.audioforge.data.FoundInfo>?>(null) }
    var loading by remember(title, artist) { mutableStateOf(false) }
    var error by remember(title, artist) { mutableStateOf<String?>(null) }
    var videos by remember(title, artist) { mutableStateOf<List<ShowcaseVideo>>(emptyList()) }
    var bandcamp by remember(title, artist) { mutableStateOf<List<BandcampTrack>>(emptyList()) }
    var listed by remember(title, artist) { mutableStateOf<List<String>>(emptyList()) }
    var searchSeq by remember(title, artist) { mutableStateOf(0) }
    var tab by remember(title, artist) { mutableStateOf(0) } // 0 catalogues, 1 YouTube, 2 Bandcamp
    var withAlbum by remember(title, artist) { mutableStateOf(false) }
    var searchTitle by remember(title, artist) { mutableStateOf(cleanTrackTitle(title)) }
    var searchArtist by remember(title, artist) { mutableStateOf(artist) }
    var searchAlbum by remember(title, artist) { mutableStateOf(album) }
    val context = androidx.compose.ui.platform.LocalContext.current
    // Search text is editable because game/film tracks commonly have alternate titles or multiple composers.
    val base = listOf(
        searchArtist.takeUnless { it.contains("unknown", true) }.orEmpty(),
        cleanTrackTitle(searchTitle),
    ).filter { it.isNotBlank() }.joinToString(" ")
    val query = if (withAlbum && searchAlbum.isNotBlank()) "$base ${searchAlbum.trim()}" else base

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        if (showNote) Text(
            text = stringResource(R.string.source_search_note),
            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
        )
        fun searchHere() {
            val mySeq = searchSeq + 1
            searchSeq = mySeq
            loading = true
            error = null
            results = null
            videos = emptyList()
            bandcamp = emptyList()
            listed = emptyList()
            scope.launch {
                try {
                    coroutineScope {
                        // YouTube and Bandcamp are asked alongside the catalogues; one failing just leaves its tab empty.
                        val youtube = async { quietly { ShowcaseSearchRepository.searchYoutube(query, 8) } }
                        val camp = async { quietly { BandcampSearch.search(base, 8) } }
                        val catalogues = try {
                            Result.success(container.metadata.searchSongs(searchTitle.trim(), searchArtist.trim(), if (withAlbum) searchAlbum.trim() else ""))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Result.failure(e)
                        }
                        val foundVideos = youtube.await()
                        val foundBandcamp = camp.await()
                        // A slower previous request must never overwrite the latest edited query.
                        if (searchSeq != mySeq) return@coroutineScope
                        videos = foundVideos
                        bandcamp = foundBandcamp
                        // Only report a failure when nothing at all came back.
                        if (foundVideos.isEmpty() && foundBandcamp.isEmpty()) catalogues.getOrThrow()
                        val found = catalogues.getOrDefault(emptyList())
                        tab = when {
                            found.isNotEmpty() -> 0
                            foundVideos.isNotEmpty() -> 1
                            foundBandcamp.isNotEmpty() -> 2
                            else -> 0
                        }
                        results = found
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (searchSeq == mySeq) error = e.message ?: context.getString(R.string.source_search_failed)
                } finally {
                    if (searchSeq == mySeq) loading = false
                }
                // Slower (MusicBrainz is rate limited), so it fills in after the results are up.
                if (results != null && searchSeq == mySeq) {
                    val foundListed = quietly { container.metadata.listedOn(searchTitle.trim(), searchArtist.trim()) }
                    if (searchSeq == mySeq) listed = foundListed
                }
            }
        }

        OutlinedTextField(
            value = searchTitle,
            onValueChange = { searchTitle = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Song / track title") },
            singleLine = true,
        )
        OutlinedTextField(
            value = searchArtist,
            onValueChange = { searchArtist = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Artist / composer(s)") },
            singleLine = true,
        )
        // Game and film music is often only findable with the album's name.
        androidx.compose.material3.FilterChip(
            selected = withAlbum,
            onClick = { withAlbum = !withAlbum },
            label = { Text(if (withAlbum) "Searching with album" else stringResource(R.string.source_add_album), maxLines = 1) },
        )
        if (withAlbum) OutlinedTextField(
            value = searchAlbum,
            onValueChange = { searchAlbum = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Album / soundtrack") },
            singleLine = true,
        )
        androidx.compose.runtime.LaunchedEffect(title, artist) { if (autoSearch && searchTitle.isNotBlank()) searchHere() }

        androidx.compose.material3.FilledTonalButton(
            enabled = searchTitle.isNotBlank() && !loading,
            onClick = { searchHere() },
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (loading) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(9.dp))
            }
            Text(when { loading -> stringResource(R.string.source_searching); results != null -> stringResource(R.string.source_search_again); else -> stringResource(R.string.source_search_action) })
        }

        error?.let {
            Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error,
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
        }
        results?.let { catalogued ->
            // Bandcamp finds sit in the same list as the other catalogues.
            val matches = catalogued + bandcamp.map {
                com.biasnil.audioforge.data.FoundInfo(
                    title = it.title, artist = it.artist, album = it.album, source = "Bandcamp",
                    resourceUrl = it.url.ifBlank { "https://bandcamp.com/search?q=" + android.net.Uri.encode("${it.artist} ${it.title}") },
                )
            }
            SettingsSegments(
                options = listOf(
                    stringResource(R.string.source_catalogues_tab, matches.size),
                    stringResource(R.string.source_youtube_tab, videos.size),
                ),
                selected = tab,
                onSelect = { tab = it },
            )
            if (listed.isNotEmpty()) Text(stringResource(R.string.source_listed_on, listed.joinToString(", ")),
                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
            if (tab == 1) {
                SimpleResults(
                    videos.map { Triple(it.title, listOf(it.channel, it.duration).filter { part -> part.isNotBlank() }.joinToString(" · "), "https://www.youtube.com/watch?v=${it.videoId}") },
                    none = stringResource(R.string.source_no_youtube),
                    infos = videos.map { infoFromVideo(it.title, it.channel, cleanTrackTitle(searchTitle)) },
                    onUse = onUse,
                )
            } else if (matches.isEmpty()) {
                Text(stringResource(R.string.source_no_matches),
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
            } else {
                fun key(v: String) = v.lowercase().filter { it.isLetterOrDigit() }
                val wantedTitle = key(cleanTrackTitle(searchTitle))
                val wantedArtists = searchArtist
                    .split(Regex("(?i)\\s*(?:,|;|&|\\band\\b|\\bfeat\\.?\\b|\\bft\\.?\\b)\\s*"))
                    .map(::key)
                    .filter { it.length >= 3 }
                val titleMatches = matches.filter { match ->
                    val foundTitle = key(match.title)
                    wantedTitle.length >= 4 && foundTitle.length >= 4 &&
                        (foundTitle == wantedTitle || foundTitle.contains(wantedTitle) || wantedTitle.contains(foundTitle))
                }
                val sameArtist = titleMatches.filter { match ->
                    val foundArtists = match.artist
                        .split(Regex("(?i)\\s*(?:,|;|&|\\band\\b|\\bfeat\\.?\\b|\\bft\\.?\\b)\\s*"))
                        .map(::key)
                        .filter { it.length >= 3 }
                    wantedArtists.any { wanted -> foundArtists.any { found -> found.contains(wanted) || wanted.contains(found) } }
                }
                // Hide unrelated catalogue noise. Keep title-matching covers/alternate releases when
                // the credited artist differs, but never display a long list of different songs.
                val candidates = (sameArtist.sortedByDescending { key(it.title) == wantedTitle } +
                    (titleMatches - sameArtist.toSet()).sortedBy { if (it.year > 0) it.year else Int.MAX_VALUE }).take(12)
                val firstYear = sameArtist.map { it.year }.filter { it > 0 }.minOrNull() ?: 0
                val rows = candidates.map { match ->
                    val others = match.artist
                        .split(Regex("(?i)\\s*(?:,|;|&|\\band\\b|\\bfeat\\.?\\b|\\bft\\.?\\b)\\s*"))
                        .map(::key)
                        .filter { it.length >= 3 }
                        .any { found -> wantedArtists.none { found.contains(it) || it.contains(found) } }
                    val byArtist = if (wantedArtists.isEmpty()) null else match in sameArtist
                    match to releaseKind(match, searchTitle.lowercase(), byArtist, others, firstYear)
                }.sortedBy { it.second != null }
                val originals = rows.count { it.second == null }
                Text(
                    if (candidates.isEmpty()) "No close title matches. Try editing the title or adding the soundtrack album."
                    else if (sameArtist.isEmpty()) stringResource(R.string.source_result_summary_no_artist, candidates.size, searchArtist)
                    else stringResource(R.string.source_result_summary, originals, searchArtist, candidates.size - originals),
                    fontWeight = FontWeight.Bold,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface)
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    rows.forEach { (match, kind) ->
                        val encodedQuery = android.net.Uri.encode(listOf(match.artist, match.title).filter { it.isNotBlank() }.joinToString(" "))
                        val directUrl = match.resourceUrl?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                            ?: when {
                                match.source.contains("Deezer", true) -> "https://www.deezer.com/search/$encodedQuery"
                                match.source.contains("Apple", true) -> "https://music.apple.com/search?term=$encodedQuery"
                                match.source.contains("MusicBrainz", true) -> "https://musicbrainz.org/search?type=recording&query=$encodedQuery"
                                else -> "https://www.deezer.com/search/$encodedQuery"
                            }
                        Column(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(15.dp))
                                .clickable { InAppBrowser.open(directUrl) }
                                .background(androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(match.title, fontWeight = FontWeight.SemiBold,
                                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
                                maxLines = 2)
                            if (kind != null) Text(
                                kind,
                                color = androidx.compose.material3.MaterialTheme.colorScheme.tertiary,
                                style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                            )
                            Text(match.artist.ifEmpty { stringResource(R.string.source_unknown_artist) },
                                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                                style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                            val details = listOfNotNull(
                                match.album.takeIf { it.isNotBlank() },
                                match.genre.takeIf { it.isNotBlank() },
                                match.year.takeIf { it > 0 }?.toString(),
                            ).joinToString(" · ")
                            if (details.isNotBlank()) Text(details,
                                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                                style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
                            val ctx = androidx.compose.ui.platform.LocalContext.current
                            val copyLine = listOfNotNull(
                                match.title.takeIf { it.isNotBlank() },
                                match.artist.takeIf { it.isNotBlank() },
                                match.album.takeIf { it.isNotBlank() },
                                match.genre.takeIf { it.isNotBlank() },
                                match.year.takeIf { it > 0 }?.toString(),
                            ).joinToString(" · ")
                            androidx.compose.foundation.layout.FlowRow(
                                modifier = Modifier.padding(top = 6.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(
                                    "Copy info",
                                    color = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(androidx.compose.material3.MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                                        .clickable {
                                            val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                            cm.setPrimaryClip(android.content.ClipData.newPlainText("Track info", copyLine))
                                            AeroSounds.playSuccess()
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                            if (onUse != null) TextButton(onClick = { onUse(match) }) { Text("Use info") }
                        }
                    }
                }
            }
        }
    }
}

/** A side search: if it fails, only its own part stays empty. */
private suspend fun <T> quietly(block: suspend () -> List<T>): List<T> = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    emptyList()
}

/** A scrolling list of (title, detail) cards. */
@Composable
private fun SimpleResults(
    items: List<Triple<String, String, String>>, none: String,
    infos: List<com.biasnil.audioforge.data.FoundInfo> = emptyList(), onUse: ((com.biasnil.audioforge.data.FoundInfo) -> Unit)? = null,
) {
    val colors = androidx.compose.material3.MaterialTheme.colorScheme
    val type = androidx.compose.material3.MaterialTheme.typography
    if (items.isEmpty()) {
        Text(none, color = colors.onSurfaceVariant, style = type.bodySmall)
        return
    }
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        items.forEachIndexed { index, (title, detail, url) ->
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(15.dp))
                    .clickable { InAppBrowser.open(url) }
                    .background(colors.surfaceVariant.copy(alpha = 0.58f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(title, fontWeight = FontWeight.SemiBold, color = colors.onSurface, maxLines = 2)
                if (detail.isNotBlank()) Text(detail, color = colors.onSurfaceVariant, style = type.bodySmall)
                if (onUse != null && index < infos.size) TextButton(onClick = { onUse(infos[index]) }) { Text("Use info") }
            }
        }
    }
}

/** Reads title, album and artist out of a video's name; the song's own title tells the parts apart. */
private fun infoFromVideo(name: String, channel: String, known: String): com.biasnil.audioforge.data.FoundInfo {
    fun key(v: String) = v.lowercase().filter { it.isLetterOrDigit() }
    val byline = Regex("(?i)\\s+by\\s+(.+)$")
    val parts = name.replace(byline, "").replace(Regex("[\\[(].*?[\\])]"), "")
        .split(" - ", " – ", " | ").map { it.trim() }.filter { it.isNotEmpty() }
    val title = parts.firstOrNull { key(it).contains(key(known)) } ?: parts.lastOrNull() ?: name
    val album = parts.firstOrNull { it != title }.orEmpty()
        .replace(Regex("(?i)\\s*\\b(remastered|music|ost|soundtrack)\\b"), "").trim()
    val artist = byline.find(name)?.groupValues?.get(1)?.trim()
        ?: channel.takeIf { it.endsWith(" - Topic") }?.removeSuffix(" - Topic").orEmpty()
    return com.biasnil.audioforge.data.FoundInfo(title = title, artist = artist, album = album)
}

/** Info picked from a search result, waiting for that song's tag editor. */
internal var pickedInfo: Pair<String, com.biasnil.audioforge.data.FoundInfo>? = null

internal fun List<Pair<String, String>>.withPickedInfo(uri: String): List<Pair<String, String>> {
    val info = pickedInfo?.takeIf { it.first == uri }?.second ?: return this
    pickedInfo = null
    val found = linkedMapOf(
        "TITLE" to info.title, "ARTIST" to info.artist, "ALBUM" to info.album, "ALBUM_ARTIST" to info.albumArtist,
        "GENRE" to info.genre, "YEAR" to if (info.year > 0) "${info.year}" else "",
        "TRACK" to if (info.trackNumber > 0) "${info.trackNumber}" else "",
    )
    found.values.removeAll { it.isBlank() }
    return map { (key, value) -> key to (found.remove(key) ?: value) } + found.toList()
}

private val versionWords = arrayOf(
    "arrange", "arranged", "arrangement", "version", "ver", "edit", "piano", "jazz", "orchestral",
    "orchestra", "acoustic", "8-bit", "8 bit", "chiptune", "lofi", "lo-fi", "metal",
)

/**
 * Judges a search result by its title, album, credits and year. Null means it looks like the original release.
 * Words that are already in the searched title do not count against a result.
 */
private fun releaseKind(
    match: com.biasnil.audioforge.data.FoundInfo,
    wantedTitle: String,
    byArtist: Boolean?,
    shared: Boolean,
    firstYear: Int,
): String? {
    val text = "${match.title} ${match.album}".lowercase()
    fun says(vararg words: String) = words.any {
        val word = Regex("\\b" + Regex.escape(it) + "\\b")
        word.containsMatchIn(text) && !word.containsMatchIn(wantedTitle)
    }
    return when {
        says("karaoke", "instrumental") -> "Instrumental or karaoke"
        says("cover", "covers", "tribute") -> "Cover"
        says("remix", "remixed", "mashup") -> "Remix"
        says(*versionWords) -> if (byArtist == true && !shared) "Alternate version" else "Arrangement"
        says("live") -> "Live recording"
        byArtist == false -> "Likely a cover"
        firstYear > 0 && match.year > firstYear + 1 -> "Later release"
        else -> null
    }
}
