package com.biasnil.audioforge.ui

import com.biasnil.audioforge.audio.NoteMap
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

/** The settings that shape a run's notes and score. A run keeps the ones it started with. */
internal data class RunRules(val difficulty: Int, val focus: Int, val density: Int)

/**
 * What each difficulty asks for, in one place all the minigames read, so a level means the same thing in each:
 * 0 Easy, 1 Normal, 2 Hard, 3 Extreme.
 */
internal object GameBalance {
    /** Share of the song's notes (as Note density left them) that a level plays. */
    private val NOTE_SHARE = floatArrayOf(0.40f, 0.62f, 0.82f, 1f)
    /** Never two notes closer than this, in ms of the song (ignored when density is "Every note"). */
    private val MIN_GAP_MS = longArrayOf(420L, 250L, 160L, 95L)
    /** Minimal gap when "Every note" is picked so simultaneous spam still stays playable on touchscreens. */
    private val EVERY_MIN_GAP_MS = longArrayOf(90L, 65L, 45L, 0L)
    /** Orbit: how long a bubble takes to arrive, compared with Normal. */
    private val TRAVEL = floatArrayOf(1.26f, 1.04f, 0.88f, 0.76f)
    /** Orbit bombs per note. */
    private val HAZARD_SHARE = floatArrayOf(0f, 0.035f, 0.07f, 0.11f)
    /** The room between two notes that a bomb goes into, and the tightest used when a chart has too little. */
    private val HAZARD_GAP_MS = longArrayOf(Long.MAX_VALUE, 680L, 520L, 340L)
    private val HAZARD_TIGHT_MS = longArrayOf(Long.MAX_VALUE, 520L, 340L, 300L)
    /** Tiles Bubbles: two-lane chords per note, and the room a chord needs before it. */
    private val CHORD_SHARE = floatArrayOf(0f, 0.04f, 0.10f, 0.16f)
    private const val CHORD_GAP_MS = 300L
    /** Tiles Bubbles hit windows, ms either side of the pad (past the last one is a miss). */
    private val TILE_PERFECT_MS = longArrayOf(165L, 115L, 85L, 65L)
    private val TILE_GOOD_MS = longArrayOf(260L, 195L, 145L, 115L)
    private val TILE_OK_MS = longArrayOf(340L, 265L, 205L, 160L)

    /** Orbit: a note this strong is golden. */
    private const val GOLD_STRENGTH = 0.90f

    private fun at(difficulty: Int) = difficulty.coerceIn(0, 3)

    /**
     * The notes a level plays. When [density] is 3 ("Every note"), 100% of detected notes stay
     * (only a tiny playable gap on Easy–Hard), so "Every" truly means every tune detected.
     * Holds keep up to 60% of the strongest long notes so holds feel rewarding instead of rare.
     */
    fun chart(picked: NoteMap.Picked, difficulty: Int, density: Int = NoteMap.density): NoteMap.Picked {
        val level = at(difficulty)
        val every = density >= 3
        val share = if (every) 1f else NOTE_SHARE[level]
        val minGap = if (every) EVERY_MIN_GAP_MS[level] else MIN_GAP_MS[level]
        val kept = if (every && minGap <= 0L) picked else picked.keep(NoteMap.spread(picked.timesMs, picked.strength, picked.holdMs, share, minGap))
        val holds = kept.holdMs.copyOf()
        val activeHolds = holds.indices.filter { holds[it] > 0 }.sortedByDescending { kept.strength[it] }
        val keepHolds = when {
            every -> activeHolds.size
            level == 0 -> (activeHolds.size * 2) / 5
            else -> (activeHolds.size * 3) / 5
        }
        activeHolds.drop(keepHolds).forEach { holds[it] = 0 }
        return NoteMap.Picked(kept.timesMs, kept.strength, holds, kept.band)
    }

    /**
     * The strength that makes a note golden on a level. A level keeps the song's strongest notes, so the plain mark
     * would turn close to half of an easy one golden; instead each level gets the same share of golds as the song.
     */
    fun goldFrom(song: FloatArray, level: FloatArray): Float {
        if (level.isEmpty()) return GOLD_STRENGTH
        val share = song.count { it >= GOLD_STRENGTH }.toFloat() / max(1, song.size)
        val sorted = level.sortedArray()
        return max(GOLD_STRENGTH, sorted[(sorted.size * (1f - share)).toInt().coerceAtMost(sorted.size - 1)])
    }

    fun travel(difficulty: Int): Float = TRAVEL[at(difficulty)]
    fun tilePerfectMs(difficulty: Int): Long = TILE_PERFECT_MS[at(difficulty)]
    fun tileGoodMs(difficulty: Int): Long = TILE_GOOD_MS[at(difficulty)]
    fun tileOkMs(difficulty: Int): Long = TILE_OK_MS[at(difficulty)]

    /** True at k when a bomb goes between note k and note k + 1. The room is counted from the end of a hold. */
    fun hazardsAfter(times: LongArray, holdMs: IntArray, difficulty: Int, random: Random): BooleanArray {
        val level = at(difficulty)
        val after = BooleanArray(times.size)
        var left = (times.size * HAZARD_SHARE[level]).roundToInt()
        // Not among the first few notes, and never in two gaps in a row. Roomy gaps first: a chart too busy to have
        // enough of those takes tighter ones, so a harder level does not end up with fewer.
        val gaps = (3 until times.size - 1).shuffled(random)
        for (least in longArrayOf(HAZARD_GAP_MS[level], HAZARD_TIGHT_MS[level])) {
            for (k in gaps) {
                if (left <= 0) return after
                if (after[k] || after[k - 1] || after[k + 1] || times[k + 1] - (times[k] + holdMs[k]) < least) continue
                after[k] = true
                left--
            }
        }
        return after
    }

    /** True at k when Tiles Bubbles puts a second tile beside note k: the strongest taps with room before them. */
    fun chordsOn(picked: NoteMap.Picked, difficulty: Int): BooleanArray {
        val n = picked.timesMs.size
        val on = BooleanArray(n)
        var left = (n * CHORD_SHARE[at(difficulty)]).roundToInt()
        for (k in (1 until n).sortedByDescending { picked.strength[it] }) {
            if (left <= 0) break
            if (picked.hold(k) > 0 || picked.timesMs[k] - picked.timesMs[k - 1] < CHORD_GAP_MS) continue
            if (on[k - 1] || (k + 1 < n && on[k + 1])) continue
            on[k] = true
            left--
        }
        return on
    }

}
