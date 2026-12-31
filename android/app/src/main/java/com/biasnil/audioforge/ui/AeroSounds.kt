package com.biasnil.audioforge.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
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
            )
            for (kind in synthKinds) {
                try {
                    val file = File(cacheDir, "aero_${kind.name}_v8.wav")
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
        Kind.SliderTick -> 0.36f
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
        if (now - lastWheelMs < 32L) return
        lastWheelMs = now
        play(Kind.WheelTick, 0.85f + speedFraction.coerceIn(0f, 1f) * 0.45f)
    }

    /** Distinct sunlit/twilight atmospheric chord shimmer when changing Time of Day phase (0..7). */
    fun playDayShift(phase: Int) {
        val rate = when (phase) {
            1 -> 0.94f // Dawn
            2 -> 1.08f // Morning
            3 -> 1.18f // Midday
            4 -> 1.00f // Afternoon
            5 -> 0.88f // Sunset
            6 -> 0.78f // Evening
            7 -> 0.70f // Night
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
        if (silenceBubbles || minigameActive || musicNow() || BeatBubbles.gameMode) return rare
        if (rare) {
            playId(ids[if (AeroBubbles.lastWasRare) Kind.FanfareRare else Kind.Fanfare] ?: return rare, 0.98f, 1f, gameplay = true)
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
            playId(id, 0.66f, pitch, gameplay = true)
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

    private fun playId(id: Int, volume: Float, rate: Float, gameplay: Boolean = false) {
        if (id <= 0 || id !in loaded || !enabled) return
        val music = musicNow()
        if (music && !gameplay && muteWhilePlaying) return
        val musicFactor = when {
            music && !gameplay -> 0.42f
            music -> 0.36f
            else -> 1f
        }
        val effective = (volume * musicFactor).coerceIn(0f, 1f)
        if (effective <= 0.004f) return
        val player = pool ?: return
        if (gameplay) {
            player.play(id, effective, effective, 1, 0, rate.coerceIn(0.5f, 2f))
        } else synchronized(uiStreamLock) {
            if (uiStreamId != 0) player.stop(uiStreamId)
            uiStreamId = player.play(id, effective, effective, 1, 0, rate.coerceIn(0.5f, 2f))
        }
    }

    private fun synth(kind: Kind): ShortArray = when (kind) {
        Kind.Tap -> porcelainTap()
        Kind.Tab -> glassTab()
        Kind.Dock -> droplet()
        Kind.HitPerfect -> crystalHit(880.0, 11.5, HIT_PEAK, true)
        Kind.HitGood -> crystalHit(740.0, 14.5, HIT_PEAK * 0.90, false)
        Kind.HitOk -> crystalHit(587.3, 18.0, HIT_PEAK * 0.78, false)
        Kind.HitQuick -> crystalHit(1318.5, 20.0, HIT_PEAK * 0.86, true)
        Kind.Miss -> softMiss()
        Kind.Power -> powerChime()
        Kind.Pop1 -> bubblePop(0)
        Kind.Pop2 -> bubblePop(1)
        Kind.Pop3 -> bubblePop(2)
        Kind.ToggleOn -> toggleSnap(up = true)
        Kind.ToggleOff -> toggleSnap(up = false)
        Kind.CounterTick -> counterTick()
        Kind.SliderTick -> sliderTick()
        Kind.FavoriteOn -> heartChime(like = true)
        Kind.FavoriteOff -> heartChime(like = false)
        Kind.Shuffle -> shuffleFlutter()
        Kind.Success -> successChord()
        Kind.Error -> softError()
        Kind.Whoosh -> silkWhoosh()
        Kind.WheelTick -> wheelPeg()
        Kind.Milestone -> milestoneArp()
        Kind.DayShift -> dayShiftShimmer()
        Kind.PlayStart -> transportPulse(up = true)
        Kind.PauseDrop -> transportPulse(up = false)
        else -> droplet()
    }

    private fun porcelainTap(): ShortArray {
        val n = (RATE * 0.065).toInt()
        val out = DoubleArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            val f = 1480.0 * (1.0 + 0.14 * exp(-t * 140.0))
            phase += 2.0 * PI * f / RATE
            val env = (t / 0.0012).coerceAtMost(1.0) * exp(-t * 78.0)
            out[i] = (sin(phase) * 0.75 + sin(phase * 2.42) * 0.25 * exp(-t * 110.0)) * env
        }
        return finish(out, 0.34)
    }

    private fun glassTab(): ShortArray {
        val n = (RATE * 0.12).toInt()
        val out = DoubleArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            val f = 960.0 + 180.0 * (1.0 - exp(-t * 55.0))
            phase += 2.0 * PI * f / RATE
            val env = (t / 0.002).coerceAtMost(1.0) * exp(-t * 36.0)
            out[i] = (sin(phase) * 0.72 + sin(phase * 2.01) * 0.22 + sin(phase * 3.92) * 0.08) * env
        }
        return finish(out, 0.36)
    }

    private fun droplet(): ShortArray {
        val n = (RATE * 0.30).toInt()
        val out = DoubleArray(n)
        val tones = listOf(622.25 to 0.0, 932.33 to 0.052)
        for ((base, start) in tones) {
            var phase = 0.0
            val s0 = (start * RATE).toInt()
            for (i in s0 until n) {
                val t = (i - s0).toDouble() / RATE
                val freq = base * (1.0 + 0.10 * exp(-t * 38.0))
                phase += 2.0 * PI * freq / RATE
                val env = exp(-t * 18.0) * (1.0 - exp(-t * 1200.0))
                val body = sin(phase) + 0.18 * sin(phase * 2.76) * exp(-t * 24.0)
                out[i] += body * env * if (start == 0.0) 0.64 else 0.40
            }
        }
        return finish(withEcho(out, 0.042 to 0.18), 0.38)
    }

    private fun bubblePop(variant: Int): ShortArray {
        val n = (RATE * 0.26).toInt()
        val out = DoubleArray(n)
        val base = when (variant) { 0 -> 392.0; 1 -> 466.2; else -> 329.6 }
        val noise = java.util.Random((variant + 11).toLong() * 7919L)
        var phase = 0.0
        var lastNoise = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            val f = base * (1.0 + 1.42 * (1.0 - exp(-t * 48.0)))
            phase += 2.0 * PI * f / RATE
            val body = sin(phase) * exp(-t * 23.0) * (1.0 - exp(-t * 2800.0))
            val white = noise.nextDouble() * 2.0 - 1.0
            lastNoise += 0.58 * (white - lastNoise)
            val snap = lastNoise * exp(-t * 440.0) * 0.52
            val ring = sin(2.0 * PI * base * 5.02 * t) * exp(-t * 58.0) * 0.24 +
                sin(2.0 * PI * base * 7.55 * t) * exp(-t * 92.0) * 0.11
            val tail = if (t > 0.048) {
                val u = t - 0.048
                sin(2.0 * PI * (base * 2.1 - 760.0 * u) * u) * exp(-u * 30.0) * 0.16
            } else 0.0
            out[i] = body * 0.85 + snap + ring + tail
        }
        return finish(out, POP_PEAK)
    }

    private fun crystalHit(freq: Double, decay: Double, gain: Double, sparkle: Boolean): ShortArray {
        val n = (RATE * 0.36).toInt()
        val out = DoubleArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            val bend = 1.0 + 0.014 * exp(-t * 46.0)
            val env = (t / 0.0022).coerceAtMost(1.0) * exp(-t * decay * 0.46)
            var v = sin(2.0 * PI * freq * bend * t) * 0.78 +
                0.26 * sin(2.0 * PI * freq * 2.03 * t) * exp(-t * decay * 0.72) +
                0.14 * sin(2.0 * PI * freq * 3.94 * t) * exp(-t * decay * 1.02)
            if (sparkle && t > 0.045) {
                val u = t - 0.045
                v += 0.26 * sin(2.0 * PI * freq * 4.98 * u) * exp(-u * 26.0)
            }
            out[i] = v * env
        }
        return finish(out, gain)
    }

    private fun toggleSnap(up: Boolean): ShortArray {
        val n = (RATE * 0.16).toInt()
        val out = DoubleArray(n)
        val freqs = if (up) listOf(587.3 to 0.0, 880.0 to 0.042) else listOf(784.0 to 0.0, 523.25 to 0.044)
        for ((f, start) in freqs) {
            val s0 = (start * RATE).toInt()
            var ph = 0.0
            for (i in s0 until n) {
                val t = (i - s0).toDouble() / RATE
                ph += 2.0 * PI * f * (1.0 + (if (up) 0.08 else -0.06) * exp(-t * 42.0)) / RATE
                val env = (t / 0.0018).coerceAtMost(1.0) * exp(-t * 32.0)
                out[i] += (sin(ph) * 0.75 + sin(ph * 2.5) * 0.18) * env
            }
        }
        return finish(out, 0.36)
    }

    private fun counterTick(): ShortArray {
        val n = (RATE * 0.085).toInt()
        val out = DoubleArray(n)
        var ph = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            val f = 740.0 * (1.0 + 0.22 * exp(-t * 90.0))
            ph += 2.0 * PI * f / RATE
            val env = (t / 0.0012).coerceAtMost(1.0) * exp(-t * 58.0)
            out[i] = (sin(ph) * 0.70 + sin(ph * 3.0) * 0.22 * exp(-t * 95.0)) * env
        }
        return finish(out, 0.34)
    }

    private fun sliderTick(): ShortArray {
        val n = (RATE * 0.036).toInt()
        val out = DoubleArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            val env = (t / 0.0008).coerceAtMost(1.0) * exp(-t * 145.0)
            out[i] = sin(2.0 * PI * 1240.0 * t) * env
        }
        return finish(out, 0.26)
    }

    private fun heartChime(like: Boolean): ShortArray {
        val n = (RATE * (if (like) 0.42 else 0.22)).toInt()
        val out = DoubleArray(n)
        val notes = if (like) listOf(659.25 to 0.0, 987.77 to 0.055, 1318.5 to 0.115)
        else listOf(659.25 to 0.0, 493.88 to 0.055)
        for ((f, start) in notes) {
            val s0 = (start * RATE).toInt()
            var ph = 0.0
            for (i in s0 until n) {
                val t = (i - s0).toDouble() / RATE
                ph += 2.0 * PI * f / RATE
                val env = (t / 0.0025).coerceAtMost(1.0) * exp(-t * if (like) 9.5 else 18.0)
                out[i] += (sin(ph) * 0.72 + sin(ph * 2.0) * 0.20 + sin(ph * 4.0) * 0.08 * exp(-t * 25.0)) * env
            }
        }
        return finish(withEcho(out, 0.055 to 0.22), 0.38)
    }

    private fun shuffleFlutter(): ShortArray {
        val n = (RATE * 0.28).toInt()
        val out = DoubleArray(n)
        val notes = listOf(523.25 to 0.0, 659.25 to 0.04, 783.99 to 0.08, 1046.5 to 0.12)
        for ((f, start) in notes) {
            val s0 = (start * RATE).toInt()
            for (i in s0 until n) {
                val t = (i - s0).toDouble() / RATE
                val env = (t / 0.002).coerceAtMost(1.0) * exp(-t * 24.0)
                out[i] += (sin(2.0 * PI * f * t) * 0.76 + sin(2.0 * PI * f * 2.0 * t) * 0.16) * env * 0.55
            }
        }
        return finish(out, 0.34)
    }

    private fun successChord(): ShortArray {
        val n = (RATE * 0.65).toInt()
        val out = DoubleArray(n)
        val notes = listOf(523.25 to 0.0, 659.25 to 0.06, 783.99 to 0.12, 1046.5 to 0.18)
        for ((f, start) in notes) {
            val s0 = (start * RATE).toInt()
            for (i in s0 until n) {
                val t = (i - s0).toDouble() / RATE
                val env = (t / 0.004).coerceAtMost(1.0) * exp(-t * 6.5)
                out[i] += (sin(2.0 * PI * f * t) * 0.70 + sin(2.0 * PI * f * 2.01 * t) * 0.20) * env * 0.42
            }
        }
        return finish(withEcho(out, 0.065 to 0.25), 0.42)
    }

    private fun softError(): ShortArray {
        val n = (RATE * 0.26).toInt()
        val out = DoubleArray(n)
        val notes = listOf(260.0 to 0.0, 210.0 to 0.085)
        for ((f, start) in notes) {
            val s0 = (start * RATE).toInt()
            for (i in s0 until n) {
                val t = (i - s0).toDouble() / RATE
                val env = (t / 0.004).coerceAtMost(1.0) * exp(-t * 18.0)
                out[i] += (sin(2.0 * PI * f * t) * 0.78 + sin(2.0 * PI * f * 1.5 * t) * 0.16) * env
            }
        }
        return finish(out, 0.28)
    }

    private fun silkWhoosh(): ShortArray {
        val n = (RATE * 0.28).toInt()
        val out = DoubleArray(n)
        val rng = java.util.Random(42L)
        var lp = 0.0
        for (i in 0 until n) {
            val p = i.toDouble() / n
            val env = sin(PI * p).pow(1.6)
            val cutoff = 0.04 + 0.26 * sin(PI * p)
            val w = rng.nextDouble() * 2.0 - 1.0
            lp += cutoff * (w - lp)
            out[i] = lp * env
        }
        return finish(out, 0.24)
    }

    private fun wheelPeg(): ShortArray {
        val n = (RATE * 0.045).toInt()
        val out = DoubleArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            val env = (t / 0.0008).coerceAtMost(1.0) * exp(-t * 110.0)
            out[i] = (sin(2.0 * PI * 980.0 * t) * 0.65 + sin(2.0 * PI * 1960.0 * t) * 0.35 * exp(-t * 160.0)) * env
        }
        return finish(out, 0.32)
    }

    private fun milestoneArp(): ShortArray {
        val n = (RATE * 0.85).toInt()
        val out = DoubleArray(n)
        val arp = listOf(587.33 to 0.0, 739.99 to 0.065, 880.0 to 0.13, 1174.66 to 0.195, 1479.98 to 0.26)
        for ((f, start) in arp) {
            val s0 = (start * RATE).toInt()
            for (i in s0 until n) {
                val t = (i - s0).toDouble() / RATE
                val env = (t / 0.003).coerceAtMost(1.0) * exp(-t * 6.0)
                out[i] += (sin(2.0 * PI * f * t) * 0.68 + sin(2.0 * PI * f * 2.0 * t) * 0.22 + sin(2.0 * PI * f * 4.0 * t) * 0.08 * exp(-t * 18.0)) * env * 0.40
            }
        }
        return finish(withEcho(out, 0.058 to 0.26, 0.12 to 0.14), 0.44)
    }

    private fun dayShiftShimmer(): ShortArray {
        val n = (RATE * 0.72).toInt()
        val out = DoubleArray(n)
        val chord = listOf(392.0, 493.88, 587.33, 739.99) // lush Gmaj7
        chord.forEachIndexed { idx, f ->
            val s0 = (idx * 0.035 * RATE).toInt()
            for (i in s0 until n) {
                val t = (i - s0).toDouble() / RATE
                val env = (t / 0.018).coerceAtMost(1.0) * exp(-t * 4.2)
                out[i] += (sin(2.0 * PI * f * t) * 0.72 + sin(2.0 * PI * f * 2.0 * t) * 0.16) * env * 0.34
            }
        }
        return finish(withEcho(out, 0.08 to 0.22), 0.36)
    }

    private fun transportPulse(up: Boolean): ShortArray {
        val n = (RATE * 0.15).toInt()
        val out = DoubleArray(n)
        var ph = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            val f = if (up) 440.0 + 260.0 * (1.0 - exp(-t * 32.0)) else 620.0 - 220.0 * (1.0 - exp(-t * 32.0))
            ph += 2.0 * PI * f / RATE
            val env = (t / 0.004).coerceAtMost(1.0) * exp(-t * 22.0)
            out[i] = sin(ph) * env
        }
        return finish(out, 0.30)
    }

    private fun softMiss(): ShortArray {
        val n = (RATE * 0.24).toInt()
        val out = DoubleArray(n)
        var phase = 0.0
        var phase2 = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            val frequency = 290.0 - 120.0 * (t / 0.24)
            phase += 2.0 * PI * frequency / RATE
            phase2 += 2.0 * PI * (frequency * 1.49) / RATE
            val env = exp(-t * 17.0) * (1.0 - exp(-t * 900.0))
            out[i] = (sin(phase) * 0.72 + sin(phase2) * 0.16) * env
        }
        return finish(out, 0.19)
    }

    private fun powerChime(): ShortArray {
        val n = (RATE * 0.78).toInt()
        val out = DoubleArray(n)
        val notes = listOf(523.25 to 0.0, 783.99 to 0.085, 1046.5 to 0.185)
        for ((frequency, start) in notes) {
            val first = (start * RATE).toInt()
            var phase = 0.0
            for (i in first until n) {
                val t = (i - first).toDouble() / RATE
                phase += 2.0 * PI * frequency * (1.0 + 0.018 * exp(-t * 30.0)) / RATE
                val env = (t / 0.004).coerceAtMost(1.0) * exp(-t * 5.8)
                out[i] += (sin(phase) + 0.20 * sin(phase * 2.76)) * env * 0.42
            }
        }
        return finish(withEcho(out, 0.05 to 0.20), 0.36)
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
