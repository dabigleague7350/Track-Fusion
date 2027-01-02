package com.biasnil.audioforge.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.biasnil.audioforge.R
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * Reworked Track Fusion crystal-water-and-glass SFX engine (v8).
 * Every interface tap, switch, counter, slider, favorite, shuffle, Day/Night shift,
 * milestone, roulette tick, bubble pop, and transport action has its own cohesive,
 * locally synthesised high-clarity sound (never taking audio focus from music).
 */
object AeroSounds {
    enum class Kind {
        PageOpen, PageClose, AlbumOpen, AlbumClose, SheetOpen, SheetClose, Tab, Tap, Dock,
        HitPerfect, HitGood, HitOk, HitQuick, Miss, Fanfare, FanfareRare, Power,
        Pop1, Pop2, Pop3,
        // Reworked & extra interactive SFXs
        ToggleOn, ToggleOff, CounterTick, SliderTick, FavoriteOn, FavoriteOff,
        Shuffle, Success, Error, Whoosh, WheelTick, Milestone, DayShift,
        PlayStart, PauseDrop,
        DragEnd, Hold, RouletteSpin, RouletteWin,
    }

    /** Bubbles inside rhythm minigames stay quiet so the song takes center stage. */
    const val GAME_BUBBLES_SILENT = true

    private const val BUBBLE_GAIN = 1.15f
    private const val POP_PEAK = 0.62
    private const val HIT_PEAK = 0.42
    private const val RATE = 32000

    @Volatile var enabled: Boolean = true
    @Volatile var muteWhilePlaying: Boolean = true
    @Volatile var musicPlaying: Boolean = false
    @Volatile var playingNow: () -> Boolean = { musicPlaying }
    @Volatile var silenceBubbles: Boolean = false
    @Volatile var minigameActive: Boolean = false

    private fun musicNow(): Boolean = try {
        playingNow()
    } catch (_: Throwable) {
        musicPlaying
    }

    private var pool: SoundPool? = null
    private val uiStreamLock = Any()
    private var uiStreamId = 0
    private val ids = ConcurrentHashMap<Kind, Int>()
    @Volatile private var introId = -1
    @Volatile private var keypadId = -1
    private val loaded = ConcurrentHashMap.newKeySet<Int>()
    @Volatile private var introPending = true
    @Volatile private var introGateOpen = false
    private val introLock = Any()

    // Rate limiters so fast sliders/wheels sound buttery and musical without buzzing.
    @Volatile private var lastSliderMs = 0L
    @Volatile private var lastWheelMs = 0L
    @Volatile private var lastCounterMs = 0L

    @Volatile var introStartMs: Long = 0L

    @Suppress("UNUSED_PARAMETER")
    private fun allowed(gameplay: Boolean = false): Boolean = enabled

    fun introExpected(): Boolean = introPending && introGateOpen && enabled && !musicNow()

    fun openIntroGate() {
        introGateOpen = true
        tryStartIntro()
    }

    private fun tryStartIntro() {
        synchronized(introLock) {
            val p = pool ?: return
            val id = introId
            if (!introGateOpen || !introPending || id <= 0 || id !in loaded) return
            introPending = false
            if (enabled && !musicNow()) {
                introStartMs = SystemClock.uptimeMillis()
                introStream = p.play(id, 0.92f, 0.92f, 1, 0, 1f)
            }
        }
    }

    @Volatile private var introStream = 0

    /** Cuts the intro sound when the person taps past the intro, and stops a late one from starting. */
    fun skipIntro() {
        synchronized(introLock) {
            introPending = false
            pool?.stop(introStream)
        }
    }

    fun init(context: Context) {
        if (pool != null) return
        val app = context.applicationContext
        val cacheDir = app.cacheDir
        val p = SoundPool.Builder()
            .setMaxStreams(14)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
        pool = p
        p.setOnLoadCompleteListener { _, id, status ->
            if (status == 0) {
                loaded.add(id)
                if (id == introId) tryStartIntro()
            }
        }
        Thread {
            introId = p.load(app, R.raw.bubble_intro, 1)
            tryStartIntro()
            keypadId = p.load(app, R.raw.ui_keypad, 1)
            ids[Kind.Fanfare] = p.load(app, R.raw.bubble_rare, 1)
            ids[Kind.FanfareRare] = ids[Kind.Fanfare] ?: 0
            ids[Kind.PageOpen] = p.load(app, R.raw.sfx_page_open, 1)
            ids[Kind.PageClose] = p.load(app, R.raw.sfx_page_close, 1)
            ids[Kind.AlbumOpen] = p.load(app, R.raw.sfx_album_open, 1)
            ids[Kind.AlbumClose] = p.load(app, R.raw.sfx_album_close, 1)
            ids[Kind.SheetOpen] = p.load(app, R.raw.sfx_sheet_open, 1)
            ids[Kind.SheetClose] = p.load(app, R.raw.sfx_sheet_close, 1)

            // Reworked & newly added high-clarity v8 crystal-water-and-glass sound bank.
            val synthKinds = listOf(
                Kind.Tap, Kind.Tab, Kind.Dock,
                Kind.HitPerfect, Kind.HitGood, Kind.HitOk, Kind.HitQuick, Kind.Miss, Kind.Power,
                Kind.Pop1, Kind.Pop2, Kind.Pop3,
                Kind.ToggleOn, Kind.ToggleOff, Kind.CounterTick, Kind.SliderTick,
                Kind.FavoriteOn, Kind.FavoriteOff, Kind.Shuffle,
                Kind.Success, Kind.Error, Kind.Whoosh, Kind.WheelTick,
                Kind.Milestone, Kind.DayShift, Kind.PlayStart, Kind.PauseDrop,
                Kind.DragEnd, Kind.Hold, Kind.RouletteSpin, Kind.RouletteWin,
            )
            for (kind in synthKinds) {
                try {
                    val file = File(cacheDir, "aero_${kind.name}_v10.wav")
                    if (!file.exists()) file.writeBytes(wav(synth(kind)))
                    ids[kind] = p.load(file.absolutePath, 1)
                } catch (_: Exception) {
                    // Leave silent if cache write fails.
                }
            }
            tryStartIntro()
        }.start()
    }

    private fun mix(kind: Kind): Float = when (kind) {
        Kind.PageOpen -> 0.72f
        Kind.PageClose -> 0.66f
        Kind.AlbumOpen -> 0.80f
        Kind.AlbumClose -> 0.84f
        Kind.SheetOpen -> 0.72f
        Kind.SheetClose -> 0.74f
        Kind.Tap -> 0.68f
        Kind.Tab -> 0.72f
        Kind.Dock -> 0.78f
        Kind.SliderTick, Kind.DragEnd -> 0.5f
        Kind.WheelTick -> 0.56f
        Kind.CounterTick -> 0.64f
        Kind.ToggleOn, Kind.ToggleOff -> 0.74f
        Kind.FavoriteOn -> 0.78f
        Kind.FavoriteOff -> 0.58f
        Kind.Shuffle -> 0.70f
        Kind.Success -> 0.82f
        Kind.Error -> 0.68f
        Kind.Whoosh -> 0.52f
        Kind.Milestone -> 0.84f
        Kind.DayShift -> 0.76f
        Kind.PlayStart, Kind.PauseDrop -> 0.62f
        else -> 1f
    }

    fun play(kind: Kind, rate: Float = 1f) {
        if (!allowed()) return
        val id = ids[kind] ?: if (kind == Kind.Tap || kind == Kind.Tab) keypadId else return
        playId(id, mix(kind), rate)
    }

    /** Crisp glassy toggle snap: upward two-note pop for ON, calm downward drop for OFF. */
    fun playToggle(on: Boolean) {
        play(if (on) Kind.ToggleOn else Kind.ToggleOff, if (on) 1.0f else 0.96f)
    }

    /** Warm sparkling heart chime for Like, gentle glass release for Unlike. */
    fun playFavorite(on: Boolean) {
        play(if (on) Kind.FavoriteOn else Kind.FavoriteOff)
    }

    /** Musical ascending counter/stepper tick scaled smoothly across a pentatonic octave. */
    fun playCounter(value: Int, total: Int = 10) {
        val now = SystemClock.uptimeMillis()
        if (now - lastCounterMs < 35L) return
        lastCounterMs = now
        val ratio = if (total > 1) value.coerceIn(0, total).toFloat() / total.toFloat() else 0.5f
        val semitones = counterScale[(value.coerceAtLeast(0)) % counterScale.size]
        val rate = (0.86f + ratio * 0.28f) * 2.0.pow(semitones / 24.0).toFloat()
        play(Kind.CounterTick, rate.coerceIn(0.65f, 1.85f))
    }

    /** Ultra-subtle rate-limited slider/EQ detent tick mapped smoothly from 0..1. */
    fun playSlider(fraction: Float) {
        val now = SystemClock.uptimeMillis()
        if (now - lastSliderMs < 55L) return
        lastSliderMs = now
        val f = fraction.coerceIn(0f, 1f)
        play(Kind.SliderTick, 0.78f + f * 0.62f)
    }

    /** Wooden-glass click for spinning the Genre Roulette wheel and quick dials. */
    fun playWheelTick(speedFraction: Float = 0.5f) {
        val now = SystemClock.uptimeMillis()
        if (now - lastWheelMs < 45L || now - spinAt < 260L) return
        lastWheelMs = now
        play(Kind.WheelTick, 0.85f + speedFraction.coerceIn(0f, 1f) * 0.45f)
    }

    /** Distinct sunlit/twilight atmospheric chord shimmer when changing Time of Day phase (0..10). */
    fun playDayShift(phase: Int) {
        val rate = when (phase) {
            1 -> 0.70f // Midnight
            2 -> 0.82f // Pre-Dawn
            3 -> 0.94f // Dawn
            4 -> 1.08f // Morning
            5 -> 1.18f // High Noon
            6 -> 1.00f // Afternoon
            7 -> 0.93f // Golden Hour
            8 -> 0.88f // Dusk
            9 -> 0.78f // Twilight
            10 -> 0.74f // Moonlit Night
            else -> 1.04f // Auto
        }
        play(Kind.DayShift, rate)
    }

    /** Sparkling glass arpeggio for milestones (10/20/50/100 bubble pops, high scores, streaks). */
    fun playMilestone(count: Int = 10) {
        if (!allowed(gameplay = true)) return
        val boost = (count / 50).coerceAtMost(3) * 0.06f
        playId(ids[Kind.Milestone] ?: return, mix(Kind.Milestone), 1f + boost, gameplay = true)
    }

    fun playDragEnd() = play(Kind.DragEnd)
    fun playRouletteSpin() { spinAt = SystemClock.uptimeMillis(); play(Kind.RouletteSpin) }
    fun playRouletteWin() = play(Kind.RouletteWin)
    fun playShuffle() = play(Kind.Shuffle)
    fun playSuccess() = play(Kind.Success)
    fun playError() = play(Kind.Error)
    fun playWhoosh() = play(Kind.Whoosh)
    fun playPlayState(playing: Boolean) = play(if (playing) Kind.PlayStart else Kind.PauseDrop)

    private val comboScale = intArrayOf(0, 2, 4, 7, 9, 12, 9, 7, 4, 2)
    private val counterScale = intArrayOf(0, 2, 4, 7, 9, 12, 14, 16)

    /** Bubble pop with optional [comboStep] pitch climb so popping streams sound playful & musical. */
    fun playPop(rare: Boolean, comboStep: Int = -1): Boolean {
        if (!allowed(gameplay = BeatBubbles.gameMode)) return rare
        if (silenceBubbles || minigameActive || BeatBubbles.gameMode) return rare
        if (rare) {
            playId(ids[if (AeroBubbles.lastWasRare) Kind.FanfareRare else Kind.Fanfare] ?: return rare, 0.98f, 1f, gameplay = true, bubble = true)
        } else {
            val idx = if (comboStep >= 0) comboStep % 3 else kotlin.random.Random.nextInt(3)
            val id = when (idx) {
                0 -> ids[Kind.Pop1]
                1 -> ids[Kind.Pop2]
                else -> ids[Kind.Pop3]
            } ?: return rare
            val pitch = if (comboStep >= 0) {
                2.0.pow(comboScale[comboStep % comboScale.size] / 24.0).toFloat() * 0.94f
            } else {
                0.92f + kotlin.random.Random.nextFloat() * 0.24f
            }
            playId(id, 0.66f, pitch, gameplay = true, bubble = true)
        }
        return rare
    }

    fun playHit(kind: Int, combo: Int, quick: Boolean) {
        if (GAME_BUBBLES_SILENT) return
        if (!allowed(gameplay = true)) return
        val semitones = comboScale[combo.coerceAtLeast(0) % comboScale.size]
        val rate = 2.0.pow(semitones / 12.0).toFloat()
        val sound = if (quick) Kind.HitQuick else when (kind) {
            3 -> Kind.HitPerfect
            2 -> Kind.HitGood
            else -> Kind.HitOk
        }
        playId(ids[sound] ?: return, (if (kind == 3) 0.72f else 0.58f) * BUBBLE_GAIN, rate, gameplay = true)
    }

    fun playMiss() {
        if (GAME_BUBBLES_SILENT) return
        if (!allowed(gameplay = true)) return
        playId(ids[Kind.Miss] ?: return, 0.42f * BUBBLE_GAIN, 1f, gameplay = true)
    }

    fun playPower() {
        if (!allowed(gameplay = true)) return
        playId(ids[Kind.Power] ?: return, 0.56f, 1f, gameplay = true)
    }

    private fun playId(id: Int, volume: Float, rate: Float, gameplay: Boolean = false, bubble: Boolean = false) {
        if (id <= 0 || id !in loaded || !enabled) return
        val music = musicNow()
        if (music && !bubble) return // A song is on: only the background bubbles may sound.
        val musicFactor = if (music) 0.5f else 1f
        val effective = (volume * musicFactor).coerceIn(0f, 1f)
        if (effective <= 0.004f) return
        val player = pool ?: return
        if (gameplay) {
            gameAt = SystemClock.uptimeMillis()
            player.play(id, effective, effective, 1, 0, rate.coerceIn(0.5f, 2f))
        } else synchronized(uiStreamLock) {
            val rank = when (ids.entries.firstOrNull { it.value == id }?.key) {
                null, Kind.Tap -> 0
                Kind.Tab, Kind.Dock, Kind.SliderTick, Kind.DragEnd -> 1
                Kind.PageOpen, Kind.PageClose, Kind.AlbumOpen, Kind.AlbumClose, Kind.SheetOpen, Kind.SheetClose -> 2
                else -> 3
            }
            if (rank == 0 && SystemClock.uptimeMillis() - gameAt < 120L) return
            if (SystemClock.uptimeMillis() - firedAt < 140L && rank < firedRank) return
            val waiting = next
            if (waiting == null) main.postDelayed({ flush() }, 40L)
            if (waiting == null || rank >= waiting.rank) next = Request(id, effective, rate.coerceIn(0.5f, 2f), rank)
        }
    }

    private class Request(val id: Int, val volume: Float, val rate: Float, val rank: Int)
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private var next: Request? = null
    private var firedAt = 0L
    private var firedRank = 0
    @Volatile private var gameAt = 0L
    @Volatile private var spinAt = 0L
    fun playedSince(time: Long) = firedAt >= time

    private fun flush() = synchronized(uiStreamLock) {
        val r = next
        val player = pool
        next = null
        if (r != null && player != null && enabled && !musicNow()) {
            if (uiStreamId != 0) player.stop(uiStreamId)
            uiStreamId = player.play(r.id, r.volume, r.volume, 1, 0, r.rate)
            firedAt = SystemClock.uptimeMillis()
            firedRank = r.rank
        }
    }

    private fun synth(kind: Kind): ShortArray = when (kind) {
        Kind.Tap -> bell(0.09, 0.34, N(1480.0, decay = 70.0, from = 1.14, glide = 140.0), N(740.0, decay = 90.0, amp = 0.35))
        Kind.Tab -> bell(0.14, 0.36, N(1140.0, decay = 34.0, from = 0.84, glide = 55.0))
        Kind.HitPerfect -> arp(0.36, HIT_PEAK, 7.0, 0.045, 880.0, 1760.0)
        Kind.HitGood -> bell(0.36, HIT_PEAK * 0.90, N(740.0, decay = 8.0))
        Kind.HitOk -> bell(0.36, HIT_PEAK * 0.78, N(587.3, decay = 10.0))
        Kind.HitQuick -> arp(0.30, HIT_PEAK * 0.86, 11.0, 0.045, 1318.5, 2637.0)
        Kind.Miss -> bell(0.24, 0.19, N(170.0, decay = 17.0, from = 1.7, glide = 9.0))
        Kind.Power -> arp(0.78, 0.36, 6.0, 0.09, 523.25, 783.99, 1046.5)
        Kind.Pop1 -> pop(392.0)
        Kind.Pop2 -> pop(466.2)
        Kind.Pop3 -> pop(329.6)
        Kind.ToggleOn -> arp(0.17, 0.36, 30.0, 0.042, 587.3, 880.0)
        Kind.ToggleOff -> arp(0.17, 0.36, 30.0, 0.044, 784.0, 523.25)
        Kind.CounterTick -> bell(0.09, 0.34, N(740.0, decay = 55.0, from = 1.22, glide = 90.0))
        Kind.SliderTick -> bell(0.11, 0.30, N(520.0, decay = 30.0, from = 0.6, glide = 26.0), N(1040.0, decay = 55.0, amp = 0.22, from = 0.6, glide = 26.0))
        Kind.DragEnd -> bell(0.20, 0.34, N(380.0, decay = 24.0, from = 1.9, glide = 40.0), N(1140.0, 0.035, 45.0, 0.35))
        Kind.Hold -> arp(0.24, 0.34, 20.0, 0.05, 440.0, 660.0)
        Kind.RouletteSpin -> bell(0.26, 0.36, N(620.0, decay = 9.0, from = 0.35, glide = 9.0), N(930.0, 0.05, 11.0, 0.5, 0.4, 9.0))
        Kind.RouletteWin -> arp(1.0, 0.46, 4.5, 0.08, 523.25, 659.25, 783.99, 1046.5, 783.99, 1318.5, 1567.98)
        Kind.FavoriteOn -> arp(0.46, 0.38, 9.5, 0.057, 659.25, 987.77, 1318.5)
        Kind.FavoriteOff -> arp(0.24, 0.38, 18.0, 0.055, 659.25, 493.88)
        Kind.Shuffle -> arp(0.30, 0.34, 24.0, 0.04, 523.25, 659.25, 783.99, 1046.5)
        Kind.Success -> arp(0.65, 0.42, 7.0, 0.06, 523.25, 659.25, 783.99, 1046.5)
        Kind.Error -> arp(0.26, 0.28, 18.0, 0.085, 260.0, 210.0)
        Kind.Whoosh -> silkWhoosh()
        Kind.WheelTick -> bell(0.05, 0.32, N(720.0, decay = 75.0, from = 1.5, glide = 220.0), N(1985.0, decay = 150.0, amp = 0.45))
        Kind.Milestone -> arp(0.85, 0.44, 6.0, 0.065, 587.33, 739.99, 880.0, 1174.66, 1479.98)
        Kind.DayShift -> arp(0.72, 0.36, 4.5, 0.035, 392.0, 493.88, 587.33, 739.99)
        Kind.PlayStart -> bell(0.16, 0.30, N(700.0, decay = 22.0, from = 0.63, glide = 32.0))
        Kind.PauseDrop -> bell(0.16, 0.30, N(400.0, decay = 22.0, from = 1.55, glide = 32.0))
        else -> arp(0.30, 0.38, 18.0, 0.052, 622.25, 932.33)
    }

    private class N(val f: Double, val at: Double = 0.0, val decay: Double = 30.0, val amp: Double = 1.0, val from: Double = 1.0, val glide: Double = 48.0)

    /** One rounded water-glass voice for the whole bank. */
    private fun bell(seconds: Double, peak: Double, vararg notes: N): ShortArray {
        val out = DoubleArray((RATE * seconds).toInt())
        for (n in notes) {
            var ph = 0.0
            val first = (n.at * RATE).toInt()
            for (i in first until out.size) {
                val t = (i - first).toDouble() / RATE
                ph += 2.0 * PI * n.f * (1.0 + (n.from - 1.0) * exp(-t * n.glide)) / RATE
                val env = (1.0 - exp(-t * 900.0)) * exp(-t * n.decay)
                out[i] += n.amp * env * (sin(ph) + 0.16 * sin(2.0 * ph) * exp(-t * n.decay) + 0.05 * sin(3.01 * ph) * exp(-t * n.decay * 3.0))
            }
        }
        return finish(withEcho(out, 0.031 to 0.13, 0.067 to 0.06), peak)
    }

    private fun arp(seconds: Double, peak: Double, decay: Double, step: Double, vararg f: Double) =
        bell(seconds, peak, *f.mapIndexed { i, x -> N(x, i * step, decay) }.toTypedArray())

    private fun pop(base: Double) =
        bell(0.24, POP_PEAK, N(base * 2.42, decay = 24.0, from = 0.42), N(base * 5.02, decay = 70.0, amp = 0.16))

    private fun silkWhoosh(): ShortArray {
        val n = (RATE * 0.28).toInt()
        val out = DoubleArray(n)
        val rng = java.util.Random(42L)
        var lp = 0.0
        for (i in 0 until n) {
            val p = i.toDouble() / n
            val env = sin(PI * p).pow(2.2)
            val cutoff = 0.03 + 0.18 * sin(PI * p)
            val w = rng.nextDouble() * 2.0 - 1.0
            lp += cutoff * (w - lp)
            out[i] = lp * env
        }
        return finish(out, 0.24)
    }

    private fun withEcho(dry: DoubleArray, vararg taps: Pair<Double, Double>): DoubleArray {
        val out = dry.copyOf()
        val activeTaps = if (taps.isEmpty()) arrayOf(0.045 to 0.26, 0.10 to 0.14) else taps
        for ((delaySeconds, level) in activeTaps) {
            val delay = (delaySeconds * RATE).toInt()
            for (i in dry.indices) {
                if (i + delay < out.size) out[i + delay] += dry[i] * level
            }
        }
        return out
    }

    private fun finish(samples: DoubleArray, gain: Double): ShortArray {
        var peak = 0.0
        for (v in samples) if (abs(v) > peak) peak = abs(v)
        if (peak == 0.0) peak = 1.0
        val fade = (0.01 * RATE).toInt().coerceAtLeast(1)
        return ShortArray(samples.size) { i ->
            val toEnd = samples.size - i
            val f = if (toEnd < fade) toEnd.toDouble() / fade else 1.0
            (samples[i] / peak * gain * f * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun wav(pcm: ShortArray): ByteArray {
        val dataLength = pcm.size * 2
        val buffer = ByteBuffer.allocate(44 + dataLength).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray())
        buffer.putInt(36 + dataLength)
        buffer.put("WAVE".toByteArray())
        buffer.put("fmt ".toByteArray())
        buffer.putInt(16)
        buffer.putShort(1)
        buffer.putShort(1)
        buffer.putInt(RATE)
        buffer.putInt(RATE * 2)
        buffer.putShort(2)
        buffer.putShort(16)
        buffer.put("data".toByteArray())
        buffer.putInt(dataLength)
        for (sample in pcm) buffer.putShort(sample)
        return buffer.array()
    }
}
