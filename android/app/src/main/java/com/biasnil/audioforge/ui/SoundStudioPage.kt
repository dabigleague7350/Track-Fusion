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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Lightweight, 100% native real-time ambient soundscape synthesizer backed by a single stereo AudioTrack.
 * Includes rain, ocean surf, forest breeze, vinyl crackle, day-phase pad, and stereo binaural focus tone.
 */
object AmbientMixerEngine {
    @Volatile var playing: Boolean = false
        private set
    @Volatile var master: Float = 0.72f
    @Volatile var rain: Float = 0f
    @Volatile var ocean: Float = 0f
    @Volatile var wind: Float = 0f
    @Volatile var vinyl: Float = 0f
    @Volatile var pad: Float = 0f
    @Volatile var binaural: Float = 0f
    @Volatile var dayPhase: Int = 3
    @Volatile var fadeMultiplier: Float = 1f

    private const val RATE = 22050
    private var worker: Thread? = null
    @Volatile private var running = false

    fun activeLayerCount(): Int {
        var count = 0
        if (rain > 0.02f) count++
        if (ocean > 0.02f) count++
        if (wind > 0.02f) count++
        if (vinyl > 0.02f) count++
        if (pad > 0.02f) count++
        if (binaural > 0.02f) count++
        return count
    }

    fun start() {
        if (running) return
        running = true
        playing = true
        fadeMultiplier = 1f
        worker = Thread({
            val bufSize = AudioTrack.getMinBufferSize(
                RATE,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(8192)
            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(RATE)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build(),
                    )
                    .setBufferSizeInBytes(bufSize)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (_: Throwable) {
                running = false
                playing = false
                return@Thread
            }
            val chunk = ShortArray(2048)
            var rngState = 0x1337CAFE91B45L
            var b0 = 0.0
            var b1 = 0.0
            var b2 = 0.0
            var windLp = 0.0
            var oceanLp = 0.0
            var phase1 = 0.0
            var phase2 = 0.0
            var phase3 = 0.0
            var binL = 0.0
            var binR = 0.0
            var tSec = 0.0
            var dropEnv = 0.0
            var dropFreq = 1600.0
            var dropPh = 0.0
            val dt = 1.0 / RATE

            fun nextRand(): Double {
                var x = rngState
                x = x xor (x shl 13)
                x = x xor (x shr 7)
                x = x xor (x shl 17)
                rngState = x
                return ((x and 0xFFFFFFL).toDouble() / 0x800000L.toDouble()) - 1.0
            }

            try {
                track.play()
                while (running) {
                    val m = (master * fadeMultiplier).coerceIn(0f, 1f).toDouble()
                    val rAmt = rain.coerceIn(0f, 1f).toDouble()
                    val oAmt = ocean.coerceIn(0f, 1f).toDouble()
                    val wAmt = wind.coerceIn(0f, 1f).toDouble()
                    val vAmt = vinyl.coerceIn(0f, 1f).toDouble()
                    val pAmt = pad.coerceIn(0f, 1f).toDouble()
                    val bnAmt = binaural.coerceIn(0f, 1f).toDouble()
                    val chord = when (dayPhase) {
                        1 -> Triple(110.0, 130.81, 164.81)  // Midnight: deep Am drone
                        2 -> Triple(146.83, 174.61, 220.0)  // Pre-Dawn: cool Dm mist
                        3 -> Triple(196.0, 246.94, 293.66)  // Dawn: rising G major
                        4 -> Triple(220.0, 277.18, 329.63)  // Morning: bright A major
                        5 -> Triple(261.63, 329.63, 392.0)  // High Noon: luminous C major
                        6 -> Triple(246.94, 293.66, 369.99) // Afternoon: warm Bm7 shimmer
                        7 -> Triple(174.61, 220.0, 261.63)  // Golden Hour: amber F major
                        8 -> Triple(164.81, 196.0, 246.94)  // Dusk: fiery Em twilight
                        9 -> Triple(146.83, 185.0, 220.0)   // Twilight: velvet D9
                        else -> Triple(130.81, 164.81, 196.0) // Moonlit Night: crystal C5
                    }
                    // Gentle stereo binaural beat: 4 Hz theta at night phases, 10 Hz alpha by day
                    val isNightChord = dayPhase in listOf(1, 2, 8, 9, 10)
                    val binBase = if (isNightChord) 136.1 else 200.0
                    val binBeat = if (isNightChord) 4.0 else 10.0

                    for (i in 0 until 1024) {
                        val n = nextRand()
                        b0 = 0.997 * b0 + n * 0.029
                        b1 = 0.985 * b1 + n * 0.032
                        b2 = 0.950 * b2 + n * 0.048
                        val pink = (b0 + b1 + b2 + n * 0.12) * 0.45

                        var sRain = 0.0
                        if (rAmt > 0.01) {
                            if (dropEnv < 0.002 && abs(nextRand()) > 0.9978) {
                                dropEnv = 0.55 + abs(nextRand()) * 0.45
                                dropFreq = 1100.0 + abs(nextRand()) * 1700.0
                                dropPh = 0.0
                            }
                            dropPh += 2.0 * PI * dropFreq * dt
                            dropEnv *= 0.993
                            sRain = (pink * 0.55 + sin(dropPh) * dropEnv * 0.20) * rAmt
                        }

                        var sOcean = 0.0
                        if (oAmt > 0.01) {
                            val swell = 0.42 + 0.58 * ((sin(tSec * 0.52) + 1.0) * 0.5)
                            oceanLp = 0.94 * oceanLp + pink * 0.06
                            sOcean = oceanLp * swell * 1.45 * oAmt
                        }

                        var sWind = 0.0
                        if (wAmt > 0.01) {
                            val gust = 0.48 + 0.52 * sin(tSec * 0.34 + 0.7) * sin(tSec * 0.17)
                            windLp = 0.90 * windLp + n * 0.032
                            sWind = windLp * gust * 1.85 * wAmt
                        }

                        var sVinyl = 0.0
                        if (vAmt > 0.01) {
                            val pop = if (abs(nextRand()) > 0.9985) nextRand() * 0.95 else 0.0
                            sVinyl = (pop + n * 0.015) * vAmt
                        }

                        var sPad = 0.0
                        if (pAmt > 0.01) {
                            val drift = 0.78 + 0.22 * sin(tSec * 0.41)
                            phase1 += 2.0 * PI * chord.first * dt
                            phase2 += 2.0 * PI * chord.second * dt
                            phase3 += 2.0 * PI * chord.third * dt
                            sPad = (sin(phase1) * 0.42 + sin(phase2) * 0.33 + sin(phase3) * 0.25) * 0.19 * drift * pAmt
                        }

                        var left = sRain + sOcean + sWind + sVinyl + sPad
                        var right = sRain * 0.94 + sOcean * 1.04 + sWind * 0.92 + sVinyl + sPad

                        if (bnAmt > 0.01) {
                            binL += 2.0 * PI * binBase * dt
                            binR += 2.0 * PI * (binBase + binBeat) * dt
                            left += sin(binL) * 0.11 * bnAmt
                            right += sin(binR) * 0.11 * bnAmt
                        }

                        left *= m
                        right *= m
                        chunk[i * 2] = (left.coerceIn(-0.98, 0.98) * 32000.0).toInt().toShort()
                        chunk[i * 2 + 1] = (right.coerceIn(-0.98, 0.98) * 32000.0).toInt().toShort()
                        tSec += dt
                    }
                    track.write(chunk, 0, chunk.size)
                }
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }, "AmbientMixer").apply { isDaemon = true; start() }
    }

    fun stop() {
        running = false
        playing = false
        fadeMultiplier = 1f
        worker = null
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
)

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
    val glassBg = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f)
    val glassBorder = MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)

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
                                        .clickable { applyPreset(preset) }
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
                            listOf(0 to "Off", 5 to "5m", 15 to "15m", 30 to "30m", 60 to "60m").forEach { (mins, label) ->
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
        Slider(
            value = value,
            onValueChange = {
                AeroSounds.playSlider(it)
                onChange(it)
            },
            valueRange = 0f..1f,
        )
    }
}
