package com.biasnil.audioforge.ui

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Real-time soundscape synthesizer on one stereo AudioTrack: six core layers plus [EXTRA]. */
object AmbientMixerEngine {
    val EXTRA = listOf("Thunder", "Campfire", "Babbling stream", "Birdsong", "Crickets", "Wind chimes", "Underwater bubbles", "Brown noise", "Train ride")
    val extra = FloatArray(9)

    var playing: Boolean by mutableStateOf(false)
        private set
    @Volatile var master: Float = 0.72f
    @Volatile var rain: Float = 0f
    @Volatile var ocean: Float = 0f
    @Volatile var wind: Float = 0f
    @Volatile var vinyl: Float = 0f
    @Volatile var pad: Float = 0f
    @Volatile var binaural: Float = 0f
    @Volatile var beatHz: Float = 0f
    @Volatile var dayPhase: Int = 3
    @Volatile var fadeMultiplier: Float = 1f

    private const val RATE = 22050
    @Volatile private var generation = 0

    private fun levels() = floatArrayOf(rain, ocean, wind, vinyl, pad, binaural) + extra

    fun activeLayerCount(): Int = levels().count { it > 0.02f }

    private class Ping {
        var layer = 0
        var env = 0.0
        var freq = 0.0
        var phase = 0.0
        var decay = 0.0
        var glide = 1.0
        var pan = 0.5
    }

    fun start() {
        if (playing) return
        playing = true
        fadeMultiplier = 1f
        val gen = ++generation
        Thread({
            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                    .setBufferSizeInBytes(AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(8192))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (_: Throwable) {
                if (gen == generation) playing = false
                return@Thread
            }
            val random = java.util.Random()
            val dt = 1.0 / RATE
            fun noise() = random.nextDouble() * 2.0 - 1.0
            fun chance(perSecond: Double) = random.nextDouble() < perSecond * dt
            fun between(a: Double, b: Double) = a + random.nextDouble() * (b - a)
            val pool = Array(32) { Ping() }
            var near = 0
            var far = 24
            fun hit(layer: Int, amp: Double, freq: Double, ms: Double, glide: Double = 1.0) {
                val ping: Ping
                if (ms > 200.0) {
                    ping = pool[far]
                    far = if (far == 31) 24 else far + 1
                } else {
                    ping = pool[near]
                    near = (near + 1) % 24
                }
                ping.layer = layer
                ping.env = amp
                ping.freq = freq
                ping.phase = 0.0
                ping.decay = exp(-1000.0 / (ms * RATE))
                ping.glide = glide
                ping.pan = random.nextDouble()
            }
            val level = DoubleArray(15)
            val ph = DoubleArray(8)
            val chunk = ShortArray(2048)
            var gain = 0.0
            var t = 0.0
            var sample = 0L
            var b0 = 0.0
            var b1 = 0.0
            var b2 = 0.0
            var brown = 0.0
            var rainLp = 0.0
            var oceanLp = 0.0
            var windA = 0.0
            var windB = 0.0
            var fireLp = 0.0
            var rumble = 0.0
            var crack = 0.0
            var spark = 0.0
            var thunder = 0.0
            var clack = 0.0
            var chirps = 0
            var chirpWait = 0
            try {
                track.play()
                // A stopped mixer fades out and ends, even if a new one has already started.
                while (gen == generation || gain > 0.002) {
                    val goal = levels()
                    val target = if (gen == generation) (master * fadeMultiplier).coerceIn(0f, 1f).toDouble() else 0.0
                    val chord = when (dayPhase) {
                        1 -> doubleArrayOf(110.0, 130.81, 164.81)
                        2 -> doubleArrayOf(146.83, 174.61, 220.0)
                        3 -> doubleArrayOf(196.0, 246.94, 293.66)
                        4 -> doubleArrayOf(220.0, 277.18, 329.63)
                        5 -> doubleArrayOf(261.63, 329.63, 392.0)
                        6 -> doubleArrayOf(246.94, 293.66, 369.99)
                        7 -> doubleArrayOf(174.61, 220.0, 261.63)
                        8 -> doubleArrayOf(164.81, 196.0, 246.94)
                        9 -> doubleArrayOf(146.83, 185.0, 220.0)
                        else -> doubleArrayOf(130.81, 164.81, 196.0)
                    }
                    val night = dayPhase in listOf(1, 2, 8, 9, 10)
                    val base = if (night) 136.1 else 200.0
                    val beat = if (beatHz > 0f) beatHz.toDouble() else if (night) 4.0 else 10.0
                    for (i in 0 until 1024) {
                        for (k in level.indices) level[k] += (goal[k] - level[k]) * 0.002
                        gain += (target - gain) * 0.0015
                        val n = noise()
                        b0 = 0.997 * b0 + n * 0.029
                        b1 = 0.985 * b1 + n * 0.032
                        b2 = 0.950 * b2 + n * 0.048
                        val pink = (b0 + b1 + b2 + n * 0.12) * 0.45
                        brown = (brown + 0.02 * noise()) / 1.02
                        rainLp = 0.6 * rainLp + 0.4 * n
                        oceanLp = 0.96 * oceanLp + 0.04 * pink
                        fireLp = 0.98 * fireLp + 0.02 * n
                        rumble = 0.97 * rumble + 0.03 * noise()
                        crack *= 0.90
                        spark *= 0.985
                        thunder *= 0.99995
                        clack *= 0.996

                        if (level[0] > 0.01 && chance(45.0)) hit(0, between(0.05, 0.14), between(1200.0, 3200.0), 6.0)
                        if (level[3] > 0.01 && chance(9.0)) crack = between(0.2, 0.9)
                        if (level[6] > 0.01 && chance(0.09)) thunder = 1.0
                        if (level[7] > 0.01 && chance(14.0)) spark = between(0.1, 0.9)
                        if (level[8] > 0.01 && chance(40.0)) hit(8, between(0.04, 0.12), between(350.0, 1100.0), 18.0, 1.0008)
                        if (level[9] > 0.01) {
                            if (chirps == 0 && chance(0.6)) chirps = 2 + random.nextInt(4)
                            if (chirps > 0 && --chirpWait <= 0) {
                                hit(9, 0.13, between(2400.0, 4200.0), 45.0, if (random.nextBoolean()) 1.0005 else 0.9995)
                                chirps--
                                chirpWait = RATE / 9
                            }
                        }
                        if (level[11] > 0.01 && chance(0.7)) hit(11, 0.11, doubleArrayOf(1046.5, 1174.66, 1318.51, 1567.98, 1760.0)[random.nextInt(5)], 900.0)
                        if (level[12] > 0.01 && chance(5.0)) hit(12, between(0.1, 0.22), between(220.0, 650.0), 55.0, 1.0009)
                        val q = (sample % 26460L).toInt()
                        if (level[14] > 0.01 && (q == 0 || q == 2866 || q == 12789 || q == 15655)) {
                            clack = 1.0
                            hit(14, 0.22, 170.0, 30.0)
                        }

                        val wave = 0.5 + 0.5 * sin(t * 0.57)
                        val gust = 0.5 + 0.5 * sin(t * 0.23) * sin(t * 0.11 + 1.3)
                        val cut = 0.02 + 0.10 * gust
                        windA += cut * (n - windA)
                        windB += cut * (windA - windB)

                        var bed = (pink * 0.4 + (n - rainLp) * 0.12) * level[0]
                        bed += (oceanLp * (0.4 + 2.6 * wave * wave) + pink * wave * wave * wave * wave * 0.22) * level[1]
                        bed += windB * (0.6 + 2.4 * gust) * level[2]
                        bed += (crack * n + n * 0.012 + sin(2.0 * PI * 48.0 * t) * 0.012) * level[3]
                        bed += rumble * thunder * 6.0 * level[6]
                        bed += (spark * n * 0.6 + fireLp * 2.4) * level[7]
                        bed += (n - rainLp) * 0.03 * level[8]
                        if ((t * 2.1) % 1.0 < 0.45 && sin(2.0 * PI * 36.0 * t) > 0) bed += sin(2.0 * PI * 4300.0 * t) * 0.045 * level[10]
                        bed += brown * 3.2 * level[13]
                        bed += (brown * 1.2 + clack * n * 0.25) * level[14]
                        var tone = 0.0
                        for (v in 0 until 6) {
                            ph[v] += 2.0 * PI * chord[v % 3] * (if (v < 3) 1.0 else 1.004) * dt
                            tone += sin(ph[v]) * (if (v % 3 == 0) 0.22 else 0.15)
                        }
                        bed += tone * 0.19 * (0.8 + 0.2 * sin(t * 0.41)) * level[4]
                        ph[6] += 2.0 * PI * base * dt
                        ph[7] += 2.0 * PI * (base + beat) * dt
                        var left = bed + sin(ph[6]) * 0.11 * level[5]
                        var right = bed + sin(ph[7]) * 0.11 * level[5]
                        for (p in pool) {
                            if (p.env < 0.001) continue
                            p.glide += (1.0 - p.glide) * 0.001
                            p.freq *= p.glide
                            p.phase += 2.0 * PI * p.freq * dt
                            p.env *= p.decay
                            val v = sin(p.phase) * p.env * level[p.layer]
                            left += v * (1.3 - 0.6 * p.pan)
                            right += v * (0.7 + 0.6 * p.pan)
                        }
                        chunk[i * 2] = (tanh(left * gain) * 32000.0).toInt().toShort()
                        chunk[i * 2 + 1] = (tanh(right * gain) * 32000.0).toInt().toShort()
                        t += dt
                        sample++
                    }
                    track.write(chunk, 0, chunk.size)
                }
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }, "AmbientMixer").apply { isDaemon = true; start() }
    }

    /** The floating button: stop, or play the current mix (a calm one if nothing is set). */
    fun toggle() {
        if (playing) {
            stop()
            AeroSounds.playToggle(false)
            return
        }
        if (activeLayerCount() == 0) {
            rain = 0.22f
            ocean = 0.28f
            wind = 0.35f
            pad = 0.62f
            binaural = 0.35f
        }
        start()
        AeroSounds.playToggle(true)
    }

    fun stop() {
        playing = false
        generation++
        fadeMultiplier = 1f
    }
}

private data class SoundPreset(
    val name: String,
    val rain: Float,
    val ocean: Float,
    val wind: Float,
    val vinyl: Float,
    val pad: Float,
    val binaural: Float,
    val extra: Map<Int, Float> = emptyMap(),
)

private val STUDIO_PRESETS = listOf(
    SoundPreset("Focus", 0.22f, 0.28f, 0.35f, 0f, 0.62f, 0.35f),
    SoundPreset("Sleep", 0.55f, 0.72f, 0.20f, 0f, 0.28f, 0.25f),
    SoundPreset("Aero Calm", 0.12f, 0.45f, 0.55f, 0.10f, 0.78f, 0.20f),
    SoundPreset("Lo-Fi Vinyl", 0.35f, 0f, 0.15f, 0.78f, 0.50f, 0f),
    SoundPreset("Stormy Night", 0.88f, 0.38f, 0.66f, 0f, 0.14f, 0.18f),
    SoundPreset("Dawn Meadow", 0.08f, 0.22f, 0.62f, 0f, 0.68f, 0.30f),
    SoundPreset("Deep Ocean", 0.16f, 0.88f, 0.18f, 0f, 0.36f, 0.18f),
    SoundPreset("Rainy Window", 0.82f, 0.14f, 0.30f, 0.08f, 0.42f, 0.10f),
    SoundPreset("Thunderstorm", 0.85f, 0f, 0.4f, 0f, 0f, 0f, mapOf(0 to 0.8f)),
    SoundPreset("Campfire Night", 0f, 0f, 0.15f, 0f, 0f, 0f, mapOf(1 to 0.8f, 4 to 0.5f)),
    SoundPreset("Forest Stream", 0f, 0f, 0.3f, 0f, 0f, 0f, mapOf(2 to 0.75f, 3 to 0.45f)),
    SoundPreset("Zen Garden", 0f, 0f, 0f, 0f, 0.45f, 0f, mapOf(2 to 0.3f, 5 to 0.6f)),
    SoundPreset("Underwater", 0f, 0.35f, 0f, 0f, 0.3f, 0f, mapOf(6 to 0.7f)),
    SoundPreset("Night Train", 0.3f, 0f, 0f, 0f, 0f, 0f, mapOf(8 to 0.75f)),
    SoundPreset("Deep Focus", 0f, 0f, 0f, 0f, 0f, 0.3f, mapOf(7 to 0.7f)),
    SoundPreset("Surprise me", 0f, 0f, 0f, 0f, 0f, 0f),
)

private fun surprisePreset(): SoundPreset {
    val picks = (0 until 14).shuffled().take(3).associateWith { (30..80).random() / 100f }
    fun core(i: Int) = picks[i] ?: 0f
    return SoundPreset("Surprise me", core(0), core(1), core(2), core(3), core(4), 0f, picks.filterKeys { it >= 5 }.mapKeys { it.key - 5 })
}

private data class StudioMilestone(val title: String, val metric: String, val progress: Float, val unlocked: Boolean)
private data class TapBurst(val x: Float, val y: Float, val bornMs: Long, val hue: Color)

@Composable
fun SoundStudioPage(
    onBack: () -> Unit,
    onOpenPage: (Page) -> Unit,
) {
    val container = LocalAppContainer.current
    val settings by container.store.settings.collectAsStateWithLifecycle()
    val stats by container.songData.stats.collectAsStateWithLifecycle()
    val tracks by container.library.tracks.collectAsStateWithLifecycle()
    val playbackState by container.playback.state.collectAsStateWithLifecycle()
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    val dayPal = dayBubblePalette()

    var section by remember { mutableIntStateOf(0) } // 0 Soundscape, 1 Visualizer Toy, 2 Tempo & Goals
    var vizMode by remember { mutableIntStateOf(0) } // 0 Aurora Bars, 1 Liquid Orb, 2 Starfield Pulse, 3 Wave Ribbon
    var vizPaletteIdx by remember { mutableIntStateOf(0) }
    var vizSensitivity by remember { mutableFloatStateOf(0.75f) }
    var mixerPlaying by remember { mutableStateOf(AmbientMixerEngine.playing) }
    var masterVol by remember { mutableFloatStateOf(AmbientMixerEngine.master) }
    var rain by remember { mutableFloatStateOf(AmbientMixerEngine.rain) }
    var ocean by remember { mutableFloatStateOf(AmbientMixerEngine.ocean) }
    var wind by remember { mutableFloatStateOf(AmbientMixerEngine.wind) }
    var vinyl by remember { mutableFloatStateOf(AmbientMixerEngine.vinyl) }
    var pad by remember { mutableFloatStateOf(AmbientMixerEngine.pad) }
    var binaural by remember { mutableFloatStateOf(AmbientMixerEngine.binaural) }
    val more = remember { mutableStateListOf(*AmbientMixerEngine.extra.toTypedArray()) }
    var beat by remember { mutableFloatStateOf(AmbientMixerEngine.beatHz) }
    LaunchedEffect(AmbientMixerEngine.playing) {
        mixerPlaying = AmbientMixerEngine.playing
        if (mixerPlaying) {
            rain = AmbientMixerEngine.rain
            ocean = AmbientMixerEngine.ocean
            wind = AmbientMixerEngine.wind
            pad = AmbientMixerEngine.pad
            binaural = AmbientMixerEngine.binaural
        }
    }
    var selectedPreset by remember { mutableStateOf<String?>(null) }

    // Sleep fade timer (0 = Off, else minutes)
    var sleepMinutes by remember { mutableIntStateOf(0) }
    var sleepEndMs by remember { mutableLongStateOf(0L) }
    var sleepRemainingSec by remember { mutableIntStateOf(0) }

    val taps = remember { mutableStateListOf<Long>() }
    val bursts = remember { mutableStateListOf<TapBurst>() }
    var bpm by remember { mutableIntStateOf(0) }
    val pulse = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(rain, ocean, wind, vinyl, pad, binaural, masterVol) {
        AmbientMixerEngine.rain = rain
        AmbientMixerEngine.ocean = ocean
        AmbientMixerEngine.wind = wind
        AmbientMixerEngine.vinyl = vinyl
        AmbientMixerEngine.pad = pad
        AmbientMixerEngine.binaural = binaural
        AmbientMixerEngine.master = masterVol
    }
    val activeDayPhase = currentDayPhase()
    LaunchedEffect(activeDayPhase) {
        AmbientMixerEngine.dayPhase = activeDayPhase
    }

    // Sleep fade countdown
    LaunchedEffect(sleepMinutes, mixerPlaying) {
        if (sleepMinutes <= 0 || !mixerPlaying) {
            sleepEndMs = 0L
            sleepRemainingSec = 0
            AmbientMixerEngine.fadeMultiplier = 1f
            return@LaunchedEffect
        }
        val totalMs = sleepMinutes * 60_000L
        sleepEndMs = SystemClock.elapsedRealtime() + totalMs
        while (true) {
            val leftMs = sleepEndMs - SystemClock.elapsedRealtime()
            if (leftMs <= 0L) {
                AmbientMixerEngine.stop()
                mixerPlaying = false
                sleepMinutes = 0
                sleepRemainingSec = 0
                AeroSounds.playToggle(false)
                break
            }
            sleepRemainingSec = (leftMs / 1000L).toInt()
            // Gentle 20-second fade-out before stopping
            AmbientMixerEngine.fadeMultiplier = (leftMs / 20_000f).coerceIn(0f, 1f)
            delay(500L)
        }
    }

    DisposableEffect(Unit) {
        onDispose { }
    }

    val totalPlays = remember(stats) { stats.values.sumOf { it.playCount } }
    val lovedCount = remember(stats) { stats.values.count { it.favorite } }
    val totalTracks = tracks.size
    val distinctGenres = remember(tracks) { tracks.map { it.genre.trim() }.filter { it.isNotBlank() }.toSet().size }
    val milestones = remember(totalPlays, lovedCount, totalTracks, distinctGenres) {
        listOf(
            StudioMilestone("First Spin", "$totalPlays / 1 plays", (totalPlays / 1f).coerceIn(0f, 1f), totalPlays >= 1),
            StudioMilestone("Sound Explorer", "$distinctGenres / 5 genres", (distinctGenres / 5f).coerceIn(0f, 1f), distinctGenres >= 5),
            StudioMilestone("Heart Collector", "$lovedCount / 10 loved", (lovedCount / 10f).coerceIn(0f, 1f), lovedCount >= 10),
            StudioMilestone("Vinyl Devotee", "$totalPlays / 100 plays", (totalPlays / 100f).coerceIn(0f, 1f), totalPlays >= 100),
            StudioMilestone("Library Curator", "$totalTracks / 250 tracks", (totalTracks / 250f).coerceIn(0f, 1f), totalTracks >= 250),
        )
    }

    fun applyPreset(p: SoundPreset) {
        for (i in more.indices) {
            more[i] = p.extra[i] ?: 0f
            AmbientMixerEngine.extra[i] = more[i]
        }
        selectedPreset = p.name
        rain = p.rain; ocean = p.ocean; wind = p.wind; vinyl = p.vinyl; pad = p.pad; binaural = p.binaural
        // Set the engine first: starting the worker before the Compose effect runs used the previous mix.
        AmbientMixerEngine.rain = p.rain
        AmbientMixerEngine.ocean = p.ocean
        AmbientMixerEngine.wind = p.wind
        AmbientMixerEngine.vinyl = p.vinyl
        AmbientMixerEngine.pad = p.pad
        AmbientMixerEngine.binaural = p.binaural
        if (!mixerPlaying) {
            AmbientMixerEngine.start()
            mixerPlaying = true
        }
        AeroSounds.playSuccess()
    }

    fun registerTap() {
        val now = SystemClock.elapsedRealtime()
        if (taps.isNotEmpty() && now - taps.last() > 2600L) taps.clear()
        taps.add(now)
        if (taps.size > 10) taps.removeAt(0)
        if (taps.size >= 2) {
            val intervals = taps.zipWithNext { a, b -> (b - a).coerceAtLeast(180L) }
            val avg = intervals.average()
            bpm = (60_000.0 / avg).roundToInt().coerceIn(30, 240)
        }
        AeroSounds.play(AeroSounds.Kind.Tap)
        scope.launch {
            pulse.snapTo(1f)
            pulse.animateTo(0f, tween(340))
        }
    }

    val palettes = remember(accent, dayPal.popGlow, dayPal.rim) {
        listOf(
            "Theme" to listOf(accent, dayPal.popGlow, dayPal.rim),
            "Aurora" to listOf(Color(0xFF2DD4BF), Color(0xFF38BDF8), Color(0xFFA78BFA)),
            "Sunset" to listOf(Color(0xFFFB7185), Color(0xFFFB923C), Color(0xFFFDE047)),
            "Ocean" to listOf(Color(0xFF0EA5E9), Color(0xFF22D3EE), Color(0xFF67E8F9)),
        )
    }
    val activeColors = palettes[vizPaletteIdx].second
    // Use the same live output spectrum as Now Playing; idle motion is only a preview when nothing plays.
    val spectrumFrame = rememberVisualizerFrame(active = section == 1, idleMotion = true)

    val inf = rememberInfiniteTransition(label = "studioViz")
    val animPhase by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )

    val cardShape = RoundedCornerShape(24.dp)
    val glassBg = crystalFill()
    val glassBorder = Color.White.copy(alpha = 0.55f)

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TabHeader("Sound Studio", onBack = onBack, icon = AppIcons.Waveform)

            when (section) {
                0 -> {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(glassBg)
                            .border(1.dp, glassBorder, cardShape)
                            .crystalReflection(24.dp, 0.50f)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Ambient Mixer", color = ink, fontSize = 18.sp, fontWeight = FontWeight.Black)
                                val skyNow = dayPhaseSpec(activeDayPhase)
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(Brush.horizontalGradient(listOf(skyNow.skyTop, skyNow.skyHorizon)))
                                        .border(0.8.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(50))
                                        .clickable {
                                            val next = (activeDayPhase % DAY_PHASE_COUNT) + 1
                                            TimeOfDayState.dayCycleActive = true
                                            TimeOfDayState.selectedMode = next
                                            AmbientMixerEngine.dayPhase = next
                                            container.store.update { it.copy(appearance = com.biasnil.audioforge.data.Appearance.DayCycle, timeOfDayMode = next) }
                                            AeroSounds.playDayShift(next)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(skyNow.sunColor))
                                    Text(skyNow.name, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                                val count = AmbientMixerEngine.activeLayerCount()
                                Text(
                                    if (mixerPlaying && sleepRemainingSec > 0) {
                                        val mm = sleepRemainingSec / 60
                                        val ss = sleepRemainingSec % 60
                                        "$count active · Sleep %d:%02d".format(mm, ss)
                                    } else "$count active layers",
                                    color = ink.copy(alpha = 0.72f),
                                    fontSize = 12.sp,
                                )
                            }
                            Button(
                                onClick = {
                                    if (mixerPlaying) {
                                        AmbientMixerEngine.stop()
                                        mixerPlaying = false
                                        AeroSounds.playToggle(false)
                                    } else {
                                        if (AmbientMixerEngine.activeLayerCount() == 0) applyPreset(STUDIO_PRESETS[0])
                                        else {
                                            AmbientMixerEngine.start()
                                            mixerPlaying = true
                                            AeroSounds.playToggle(true)
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                shape = RoundedCornerShape(18.dp),
                            ) {
                                Icon(
                                    if (mixerPlaying) AppIcons.Pause else AppIcons.Play,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (mixerPlaying) "Stop" else "Play")
                            }
                        }

                        // Presets row
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            STUDIO_PRESETS.forEach { preset ->
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (selectedPreset == preset.name) accent.copy(alpha = 0.30f) else accent.copy(alpha = 0.10f))
                                        .border(1.dp, if (selectedPreset == preset.name) accent else accent.copy(alpha = 0.30f), RoundedCornerShape(50))
                                        .crystalReflection(50.dp, 0.34f)
                                        .clickable { applyPreset(if (preset.name == "Surprise me") surprisePreset() else preset) }
                                        .padding(horizontal = 13.dp, vertical = 7.dp),
                                ) {
                                    Text(preset.name, color = ink, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }

                        Text("Selected: ${selectedPreset ?: "Custom mix"}", color = ink.copy(alpha = 0.72f), fontSize = 12.sp)
                        LayerSlider("Master level", masterVol, ink) { masterVol = it; selectedPreset = null }
                        LayerSlider("Rain & droplets", rain, ink) { rain = it; selectedPreset = null }
                        LayerSlider("Ocean surf", ocean, ink) { ocean = it; selectedPreset = null }
                        LayerSlider("Forest breeze", wind, ink) { wind = it; selectedPreset = null }
                        LayerSlider("Vinyl crackle", vinyl, ink) { vinyl = it; selectedPreset = null }
                        LayerSlider("Day-phase pad", pad, ink) { pad = it; selectedPreset = null }
                        LayerSlider("Binaural focus wave", binaural, ink) { binaural = it; selectedPreset = null }
                        Text("Focus wave type", color = ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0f to "Auto", 2f to "Delta", 5f to "Theta", 10f to "Alpha", 16f to "Beta").forEach { (hz, label) ->
                                Box(
                                    Modifier.clip(RoundedCornerShape(50)).background(accent.copy(alpha = if (beat == hz) 0.35f else 0.10f))
                                        .clickable { beat = hz; AmbientMixerEngine.beatHz = hz }.padding(horizontal = 13.dp, vertical = 7.dp),
                                ) { Text(label, color = ink, fontSize = 12.sp) }
                            }
                        }
                        AmbientMixerEngine.EXTRA.forEachIndexed { i, name ->
                            LayerSlider(name, more[i], ink) { more[i] = it; AmbientMixerEngine.extra[i] = it; selectedPreset = null }
                        }
                    }

                    // Sleep Fade Timer card
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(glassBg)
                            .border(1.dp, glassBorder, cardShape)
                            .crystalReflection(24.dp, 0.50f)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Sleep Fade Timer", color = ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                            Icon(AppIcons.Moon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                        }
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(0 to "Off", 5 to "5m", 15 to "15m", 30 to "30m", 45 to "45m", 60 to "60m", 90 to "90m", 120 to "2h").forEach { (mins, label) ->
                                val selected = sleepMinutes == mins
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (selected) accent else ink.copy(alpha = 0.08f))
                                        .border(1.dp, if (selected) Color.White.copy(alpha = 0.45f) else ink.copy(alpha = 0.14f), RoundedCornerShape(50))
                                        .clickable {
                                            sleepMinutes = mins
                                            AeroSounds.play(AeroSounds.Kind.Tap)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 7.dp),
                                ) {
                                    Text(
                                        label,
                                        color = if (selected) Color.White else ink,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

            }
        }
    }
}

@Composable
private fun LayerSlider(label: String, value: Float, ink: Color, onChange: (Float) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text("${(value * 100).roundToInt()}%", color = ink.copy(alpha = 0.75f), fontSize = 12.sp)
        }
        SfxSlider(
            value = value,
            onValueChange = {
                AeroSounds.playSlider(it)
                onChange(it)
            },
            valueRange = 0f..1f,
        )
    }
}
