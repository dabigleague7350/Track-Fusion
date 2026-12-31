package com.biasnil.audioforge.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.biasnil.audioforge.audio.NoteMap
import com.biasnil.audioforge.data.MinigamePreview
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One shared, disk-cached analysis for the bundled Audacity practice track. */
internal object MinigamePreviewAnalysis {
    private val mutex = Mutex()
    var notes: NoteMap.Notes? by mutableStateOf(null)
        private set
    var loading: Boolean by mutableStateOf(false)
        private set

    suspend fun preload(context: Context) {
        mutex.withLock {
            if (notes != null) return@withLock
            loading = true
            try {
                notes = NoteMap.get(context.applicationContext, MinigamePreview.URI)
            } finally {
                loading = false
            }
        }
    }
}
