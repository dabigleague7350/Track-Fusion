package com.biasnil.audioforge.ui

import android.os.SystemClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource

/**
 * While something is scrolling, sliding or changing page, the scenery holds still so the frame time
 * goes to that. Nothing recomposes for this: the scenery's clock just looks before it moves.
 */
internal object UiBusy {
    @Volatile private var until = 0L

    val isBusy: Boolean get() = SystemClock.uptimeMillis() < until

    fun hold(ms: Long = 150L) {
        until = maxOf(until, SystemClock.uptimeMillis() + ms)
    }

    /** Watches every list's scrolling and flinging, and takes none of it. */
    val scrollWatcher = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            hold()
            return Offset.Zero
        }
    }
}
