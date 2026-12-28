package com.biasnil.audioforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.biasnil.audioforge.audio.NoteMap
import com.biasnil.audioforge.data.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * One-tap batch NoteMap analyzer for an album so every song is ready immediately
 * for rhythm games, synced wallpapers, and emulator soundtrack pairing.
 */
@Composable
fun AnalyzeWholeAlbumBar(
    tracks: List<Track>,
    modifier: Modifier = Modifier,
    label: String = "Analyze whole album",
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val eligible = remember(tracks) { tracks.filter { !it.isRadio && it.durationMs >= 20_000L } }
    var running by remember(eligible) { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    var doneCount by remember(eligible) { mutableIntStateOf(eligible.count { NoteMap.cached(it.uri) != null }) }

    if (eligible.isEmpty()) return

    val allDone = doneCount >= eligible.size
    val accent = MaterialTheme.colorScheme.primary

    androidx.compose.foundation.layout.Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            .clickable {
                if (running) {
                    job?.cancel()
                    running = false
                } else {
                    running = true
                    doneCount = eligible.count { NoteMap.cached(it.uri) != null }
                    job = scope.launch {
                        try {
                            for (t in eligible) {
                                if (!isActive) break
                                if (NoteMap.cached(t.uri) == null) {
                                    withContext(Dispatchers.Default) { NoteMap.get(context, t.uri) }
                                }
                                doneCount = eligible.count { NoteMap.cached(it.uri) != null }
                            }
                        } finally {
                            running = false
                        }
                    }
                }
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    if (allDone) AppIcons.CheckCircle else AppIcons.Sparkle,
                    contentDescription = null,
                    tint = if (allDone) Color(0xFF4CE0A8) else accent,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    when {
                        running -> "Analyzing $doneCount / ${eligible.size}…"
                        allDone -> "Album ready · ${eligible.size}/${eligible.size}"
                        else -> label
                    },
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Text(
                when {
                    running -> "Stop"
                    allDone -> "Re-scan"
                    else -> "$doneCount/${eligible.size}"
                },
                color = accent,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        if (running || (doneCount > 0 && !allDone)) {
            LinearProgressIndicator(
                progress = { (doneCount.toFloat() / eligible.size.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
            )
        }
    }
}
