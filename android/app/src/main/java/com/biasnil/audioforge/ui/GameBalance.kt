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
    /** Share of the song's notes (as Note density left them) that a level plays: about 1.3x more per step. */
    private val NOTE_SHARE = floatArrayOf(0.48f, 0.62f, 0.80f, 1f)
    /** Never two notes closer than this, in ms of the song. */
    private val MIN_GAP_MS = longArrayOf(360L, 250L, 170L, 100L)
    /** Orbit: how long a bubble takes to arrive, compared with Normal. */
    private val TRAVEL = floatArrayOf(1.12f, 1f, 0.92f, 0.85f)
    /** Orbit bombs per note. */
    private val HAZARD_SHARE = floatArrayOf(0f, 0.04f, 0.07f, 0.10f)
    /** The room between two notes that a bomb goes into, and the tightest used when a chart has too little. */
    private val HAZARD_GAP_MS = longArrayOf(Long.MAX_VALUE, 650L, 520L, 340L)
    private val HAZARD_TIGHT_MS = longArrayOf(Long.MAX_VALUE, 500L, 340L, 340L)
    /** Tiles Bubbles: two-lane chords per note, and the room a chord needs before it. */
    private val CHORD_SHARE = floatArrayOf(0f, 0.04f, 0.09f, 0.15f)
    private const val CHORD_GAP_MS = 300L
    /** Tiles Bubbles hit windows, ms either side of the pad: 300, 100 and 50 (past the last one is a miss). */
    private val TILE_PERFECT_MS = longArrayOf(130L, 105L, 85L, 65L)
    private val TILE_GOOD_MS = longArrayOf(220L, 180L, 145L, 115L)
    private val TILE_OK_MS = longArrayOf(300L, 250L, 200L, 160L)

    /** Orbit: a note this strong is golden. */
    private const val GOLD_STRENGTH = 0.90f

    private fun at(difficulty: Int) = difficulty.coerceIn(0, 3)

    /** The notes a level plays: keeps detected holds generously and injects consistent periodic holds when sparse. */
    fun chart(picked: NoteMap.Picked, difficulty: Int, @Suppress("UNUSED_PARAMETER") density: Int = NoteMap.density): NoteMap.Picked {
        val level = at(difficulty)
        val kept = picked.keep(NoteMap.spread(picked.timesMs, picked.strength, picked.holdMs, NOTE_SHARE[level], MIN_GAP_MS[level]))
        val times = kept.timesMs
        val holds = kept.holdMs.copyOf()
        // Boost existing short holds to a satisfying playable length
        for (i in holds.indices) {
            if (holds[i] in 1..549) holds[i] = 650
        }
        // Guarantee consistent holds every ~6-8 notes whenever there is room before the next note
        val stride = when (level) { 0 -> 7; 1 -> 6; 2 -> 6; else -> 5 }
        val minGap = 760L
        var sinceLast = stride
        for (i in 1 until times.size - 1) {
            if (holds[i] > 0) {
                sinceLast = 0
                continue
            }
            sinceLast++
            val gap = times[i + 1] - times[i]
            if (sinceLast >= stride && gap >= minGap && holds[i - 1] == 0) {
                holds[i] = minOf(gap - 180L, 1250L).toInt().coerceAtLeast(620)
                sinceLast = 0
            }
        }
        return NoteMap.Picked(times, kept.strength, holds, kept.band)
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
