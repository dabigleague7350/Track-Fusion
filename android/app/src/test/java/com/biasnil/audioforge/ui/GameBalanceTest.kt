package com.biasnil.audioforge.ui

import com.biasnil.audioforge.audio.NoteMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GameBalanceTest {
    /** Four minutes of notes like a real chart: mostly eighths at about 86 BPM, some sixteenths, some rests. */
    private val song: NoteMap.Picked = run {
        val random = Random(7)
        val times = ArrayList<Long>()
        var t = 900L
        while (t < 240_000L) {
            times.add(t)
            t += when (random.nextInt(10)) { 0 -> 696L; 1, 2 -> 174L; else -> 348L }
        }
        NoteMap.Picked(
            timesMs = times.toLongArray(),
            strength = FloatArray(times.size) { 0.3f + random.nextFloat() * 0.7f },
            holdMs = IntArray(times.size) { if (it % 40 == 0) 800 else 0 },
        )
    }

    private fun gaps(times: LongArray) = (1 until times.size).map { times[it] - times[it - 1] }

    @Test
    fun `every level plays clearly more than the one below`() {
        val counts = (0..3).map { GameBalance.chart(song, it).timesMs.size }
        counts.zipWithNext().forEach { (lower, higher) -> assertTrue("$counts", higher >= lower * 1.15) }
    }

    @Test
    fun `no level puts two notes closer than its limit`() {
        val limits = listOf(360L, 250L, 170L, 100L)
        (0..3).forEach { level -> assertTrue(gaps(GameBalance.chart(song, level).timesMs).all { it >= limits[level] }) }
    }

    @Test
    fun `detected holds survive and sparse charts gain extra holds`() {
        (0..3).forEach { level ->
            val chart = GameBalance.chart(song, level)
            val byTime = chart.timesMs.withIndex().associate { it.value to it.index }
            song.timesMs.indices.filter { song.holdMs[it] > 0 }.forEach { sourceIndex ->
                byTime[song.timesMs[sourceIndex]]?.let { resultIndex ->
                    assertTrue("detected hold at ${song.timesMs[sourceIndex]} was lost", chart.holdMs[resultIndex] > 0)
                }
            }
            assertTrue("level $level should add holds to sparse charts", chart.holdMs.count { it > 0 } > 0)
        }
    }

    @Test
    fun `hold notes can be disabled without changing the chart`() {
        val chart = GameBalance.chart(song, 2, noHolds = true)
        assertTrue(chart.holdMs.all { it == 0 })
        assertEquals(GameBalance.chart(song, 2).timesMs.toList(), chart.timesMs.toList())
    }

    @Test
    fun `a song full of holds still plays mostly taps`() {
        val held = NoteMap.Picked(song.timesMs, song.strength, IntArray(song.timesMs.size) { if (it % 2 == 0) 500 else 0 })
        (0..3).forEach { level ->
            val chart = GameBalance.chart(held, level)
            assertTrue(chart.holdMs.count { it > 0 } <= chart.timesMs.size / 3)
        }
    }

    @Test
    fun `every level has about the same share of golden notes`() {
        val whole = song.strength.count { it >= 0.90f }.toFloat() / song.strength.size
        (0..3).forEach { level ->
            val chart = GameBalance.chart(song, level)
            val from = GameBalance.goldFrom(song.strength, chart.strength)
            val share = chart.strength.count { it >= from }.toFloat() / chart.strength.size
            assertTrue("$share against $whole", kotlin.math.abs(share - whole) < 0.03f)
        }
    }

    @Test
    fun `hazards start above Easy, grow with the level and never come twice in a row`() {
        val counts = (0..3).map { level ->
            val chart = GameBalance.chart(song, level)
            val after = GameBalance.hazardsAfter(chart.timesMs, chart.holdMs, level, Random(1))
            assertTrue((1 until after.size).none { after[it] && after[it - 1] })
            after.count { it }
        }
        assertEquals(0, counts[0])
        assertTrue("$counts", counts[1] > 0 && counts[2] > counts[1] && counts[3] > counts[2])
    }

    @Test
    fun `tile chords start above Easy and grow with the level`() {
        val counts = (0..3).map { level -> GameBalance.chordsOn(GameBalance.chart(song, level), level).count { it } }
        assertEquals(0, counts[0])
        assertTrue("$counts", counts[1] > 0 && counts[2] > counts[1] && counts[3] > counts[2])
    }

    @Test
    fun `tile windows narrow with the level`() {
        (1..3).forEach {
            assertTrue(GameBalance.tilePerfectMs(it) < GameBalance.tilePerfectMs(it - 1))
            assertTrue(GameBalance.tileGoodMs(it) < GameBalance.tileGoodMs(it - 1))
            assertTrue(GameBalance.tileOkMs(it) < GameBalance.tileOkMs(it - 1))
            assertTrue(GameBalance.travel(it) < GameBalance.travel(it - 1))
        }
    }
}
