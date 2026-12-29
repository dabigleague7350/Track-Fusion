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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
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
import kotlinx.coroutines.launch

/**
 * Lightweight, 100% native real-time ambient soundscape synthesizer backed by a single AudioTrack.
 * Zero ROMs, zero WebViews, zero downloads — works instantly alongside music playback.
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
    @Volatile var dayPhase: Int = 3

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
        return count
    }

    fun start() {
        if (running) return
        running = true
        playing = true
        worker = Thread({
            val bufSize = AudioTrack.getMinBufferSize(
                RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(4096)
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
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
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
            val chunk = ShortArray(1024)
            var rngState = 0x1337CAFE91B45L
            var b0 = 0.0
            var b1 = 0.0
            var b2 = 0.0
            var windLp = 0.0
            var oceanLp = 0.0
            var phase1 = 0.0
            var phase2 = 0.0
            var phase3 = 0.0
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
                    val m = master.coerceIn(0f, 1f).toDouble()
                    val rAmt = rain.coerceIn(0f, 1f).toDouble()
                    val oAmt = ocean.coerceIn(0f, 1f).toDouble()
                    val wAmt = wind.coerceIn(0f, 1f).toDouble()
                    val vAmt = vinyl.coerceIn(0f, 1f).toDouble()
                    val pAmt = pad.coerceIn(0f, 1f).toDouble()
                    val chord = when (dayPhase) {
                        1 -> Triple(196.0, 246.94, 293.66) // Dawn Gmaj
                        2 -> Triple(220.0, 277.18, 329.63) // Morning Amaj
                        3 -> Triple(261.63, 329.63, 392.0) // Midday Cmaj
                        4 -> Triple(246.94, 293.66, 369.99) // Afternoon Bm7 feel
                        5 -> Triple(174.61, 220.0, 261.63) // Sunset Fmaj
                        6 -> Triple(164.81, 196.0, 246.94) // Evening Em
                        else -> Triple(130.81, 196.0, 246.94) // Night Cmaj7 low
                    }
                    for (i in chunk.indices) {
                        val w = nextRand()
                        var sample = 0.0
                        if (rAmt > 0.01) {
                            b0 = 0.997 * b0 + w * 0.029
                            b1 = 0.985 * b1 + w * 0.032
                            b2 = 0.950 * b2 + w * 0.048
                            if (dropEnv < 0.002 && abs(w) > 0.9965) {
                                dropEnv = 0.25 + abs(w) * 0.25
                                dropFreq = 1100.0 + (abs(w) * 1800.0)
                                dropPh = 0.0
                            }
                            if (dropEnv > 0.001) {
                                dropPh += 2.0 * PI * dropFreq * dt
                                sample += sin(dropPh) * dropEnv * rAmt * 0.35
                                dropEnv *= 0.994
                            }
                            sample += (b0 + b1 + b2 + w * 0.04) * rAmt * 0.58
                        }
                        if (oAmt > 0.01) {
                            oceanLp += 0.035 * (w - oceanLp)
                            val swell = 0.32 + 0.68 * (0.5 + 0.5 * sin(2.0 * PI * tSec * 0.11))
                            sample += oceanLp * swell * oAmt * 1.45
                        }
                        if (wAmt > 0.01) {
                            val gust = 0.012 + 0.025 * (0.5 + 0.5 * sin(2.0 * PI * tSec * 0.17))
                            windLp += gust * (w - windLp)
                            sample += windLp * (0.55 + 0.45 * sin(2.0 * PI * tSec * 0.07)) * wAmt * 1.6
                        }
                        if (vAmt > 0.01) {
                            val crackle = if (abs(w) > 0.9985) w * 0.85 else w * 0.018
                            sample += crackle * vAmt * 0.55
                        }
                        if (pAmt > 0.01) {
                            phase1 += 2.0 * PI * chord.first * dt
                            phase2 += 2.0 * PI * chord.second * dt
                            phase3 += 2.0 * PI * chord.third * dt
                            val breath = 0.72 + 0.28 * sin(2.0 * PI * tSec * 0.14)
                            sample += (sin(phase1) * 0.42 + sin(phase2) * 0.32 + sin(phase3) * 0.26) * breath * pAmt * 0.28
                        }
                        val out = (sample * m * 0.78).coerceIn(-0.98, 0.98)
                        chunk[i] = (out * Short.MAX_VALUE).toInt().toShort()
                        tSec += dt
                    }
                    track.write(chunk, 0, chunk.size)
                }
            } catch (_: Throwable) {
                // AudioTrack interrupted during release.
            } finally {
                runCatching { track.pause() }
                runCatching { track.flush() }
                runCatching { track.release() }
                running = false
                playing = false
            }
        }, "tf-ambient-mixer")
        worker?.priority = Thread.MIN_PRIORITY
        worker?.start()
    }

    fun stop() {
        running = false
        playing = false
        worker?.interrupt()
        worker = null
    }
}

private data class AmbientPreset(
    val name: String,
    val rain: Float,
    val ocean: Float,
    val wind: Float,
    val vinyl: Float,
    val pad: Float,
)

private val AMBIENT_PRESETS = listOf(
    AmbientPreset("Focus", 0.55f, 0.0f, 0.18f, 0.25f, 0.22f),
    AmbientPreset("Sleep", 0.38f, 0.62f, 0.22f, 0.0f, 0.18f),
    AmbientPreset("Aero Calm", 0.22f, 0.28f, 0.35f, 0.0f, 0.62f),
    AmbientPreset("Lo-Fi Vinyl", 0.15f, 0.0f, 0.0f, 0.72f, 0.38f),
    AmbientPreset("Ocean Breeze", 0.0f, 0.78f, 0.45f, 0.0f, 0.15f),
)

private data class StudioMilestone(
    val title: String,
    val metric: String,
    val unlocked: Boolean,
    val progress: Float,
)

@Composable
fun SoundStudioPage(
    onBack: () -> Unit,
    onOpenPage: (Page) -> Unit,
) {
    val container = LocalAppContainer.current
    val settings by container.store.settings.collectAsStateWithLifecycle()
    val playback by container.playback.state.collectAsStateWithLifecycle()
    val stats by container.songData.stats.collectAsStateWithLifecycle()
    val ink = readableInk()
    val accent = MaterialTheme.colorScheme.primary
    val dayPal = dayBubblePalette()

    var activeSection by remember { mutableIntStateOf(0) }
    var vizMode by remember { mutableIntStateOf(0) }
    var isMixing by remember { mutableStateOf(AmbientMixerEngine.playing) }
    var masterVol by remember { mutableFloatStateOf(AmbientMixerEngine.master) }
    var rain by remember { mutableFloatStateOf(AmbientMixerEngine.rain) }
    var ocean by remember { mutableFloatStateOf(AmbientMixerEngine.ocean) }
    var wind by remember { mutableFloatStateOf(AmbientMixerEngine.wind) }
    var vinyl by remember { mutableFloatStateOf(AmbientMixerEngine.vinyl) }
    var pad by remember { mutableFloatStateOf(AmbientMixerEngine.pad) }

    val taps = remember { mutableStateListOf<Long>() }
    var bpm by remember { mutableIntStateOf(0) }
    val pulse = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(rain, ocean, wind, vinyl, pad, masterVol) {
        AmbientMixerEngine.rain = rain
        AmbientMixerEngine.ocean = ocean
        AmbientMixerEngine.wind = wind
        AmbientMixerEngine.vinyl = vinyl
        AmbientMixerEngine.pad = pad
        AmbientMixerEngine.master = masterVol
        AmbientMixerEngine.dayPhase = currentDayPhase()
    }

    val clock = rememberInfiniteTransition(label = "studioClock")
    val animPhase by clock.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "studioPhase",
    )

    val cardShape = RoundedCornerShape(22.dp)
    val glassBg = lerp(Color.White, dayPal.tint, dayPal.blend * 0.4f).copy(alpha = if (ink == Color.White) 0.10f else 0.34f)
    val glassBorder = lerp(Color.White, dayPal.rim, 0.35f).copy(alpha = 0.28f)

    fun applyPreset(p: AmbientPreset) {
        rain = p.rain; ocean = p.ocean; wind = p.wind; vinyl = p.vinyl; pad = p.pad
        AmbientMixerEngine.rain = p.rain
        AmbientMixerEngine.ocean = p.ocean
        AmbientMixerEngine.wind = p.wind
        AmbientMixerEngine.vinyl = p.vinyl
        AmbientMixerEngine.pad = p.pad
        AmbientMixerEngine.dayPhase = currentDayPhase()
        if (!AmbientMixerEngine.playing) {
            AmbientMixerEngine.start()
            isMixing = true
        }
        AeroSounds.playSuccess()
    }

    fun registerTap() {
        val now = SystemClock.uptimeMillis()
        if (taps.isNotEmpty() && now - taps.last() > 2600L) taps.clear()
        taps.add(now)
        while (taps.size > 8) taps.removeAt(0)
        if (taps.size >= 2) {
            val intervals = (1 until taps.size).map { taps[it] - taps[it - 1] }
            val avg = intervals.average()
            if (avg > 180.0 && avg < 2400.0) bpm = (60_000.0 / avg).roundToInt().coerceIn(30, 260)
        }
        AeroSounds.playWheelTick((bpm / 220f).coerceIn(0f, 1f))
        scope.launch {
            pulse.snapTo(1f)
            pulse.animateTo(0f, tween(360))
        }
    }

    val totalPlays = remember(stats) { stats.values.sumOf { it.playCount } }
    val favCount = remember(stats) { stats.values.count { it.favorite } }
    val milestones = remember(totalPlays, favCount, AeroBubbles.total, settings.beatBestScore, isMixing) {
        listOf(
            StudioMilestone("First Spin", "${totalPlays.coerceAtMost(1)}/1 play", totalPlays >= 1, (totalPlays / 1f).coerceIn(0f, 1f)),
            StudioMilestone("Crate Digger", "$totalPlays/25 plays", totalPlays >= 25, (totalPlays / 25f).coerceIn(0f, 1f)),
            StudioMilestone("Heart Collector", "$favCount/5 liked", favCount >= 5, (favCount / 5f).coerceIn(0f, 1f)),
            StudioMilestone("Bubble Popper", "${AeroBubbles.total}/20 popped", AeroBubbles.total >= 20, (AeroBubbles.total / 20f).coerceIn(0f, 1f)),
            StudioMilestone("Rhythm Ace", "${settings.beatBestScore}/5000 pts", settings.beatBestScore >= 5000, (settings.beatBestScore / 5000f).coerceIn(0f, 1f)),
            StudioMilestone("Soundscaper", if (isMixing) "Active" else "Start mixer", isMixing, if (isMixing) 1f else 0f),
        )
    }

    Column(Modifier.fillMaxSize()) {
        TabHeader("Sound Studio", onBack = onBack, icon = AppIcons.Waveform)

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Section switcher
            SettingsSegments(
                options = listOf("Soundscape", "Visualizer", "Tempo & Goals"),
                selected = activeSection,
                onSelect = { activeSection = it },
            )

            when (activeSection) {
                0 -> {
                    // Ambient Soundscape Mixer
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(glassBg)
                            .border(1.dp, glassBorder, cardShape)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Ambient Mixer", color = ink, fontSize = 18.sp, fontWeight = FontWeight.Black)
                                Text(
                                    if (isMixing) "${AmbientMixerEngine.activeLayerCount()} active layers" else "Paused",
                                    color = ink.copy(alpha = 0.72f),
                                    fontSize = 12.sp,
                                )
                            }
                            Button(
                                onClick = {
                                    if (isMixing) {
                                        AmbientMixerEngine.stop()
                                        isMixing = false
                                        AeroSounds.playPlayState(false)
                                    } else {
                                        if (AmbientMixerEngine.activeLayerCount() == 0) {
                                            applyPreset(AMBIENT_PRESETS.first())
                                        } else {
                                            AmbientMixerEngine.start()
                                            isMixing = true
                                            AeroSounds.playPlayState(true)
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                            ) {
                                Icon(if (isMixing) AppIcons.Pause else AppIcons.Play, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isMixing) "Stop" else "Play")
                            }
                        }

                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AMBIENT_PRESETS.forEach { preset ->
                                FilterChip(
                                    selected = false,
                                    onClick = { applyPreset(preset) },
                                    label = { Text(preset.name, maxLines = 1) },
                                )
                            }
                        }

                        LayerSlider("Master level", masterVol, ink) { masterVol = it }
                        LayerSlider("Rain & droplets", rain, ink) { rain = it }
                        LayerSlider("Ocean surf", ocean, ink) { ocean = it }
                        LayerSlider("Forest breeze", wind, ink) { wind = it }
                        LayerSlider("Vinyl crackle", vinyl, ink) { vinyl = it }
                        LayerSlider("Day-phase pad", pad, ink) { pad = it }
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { onOpenPage(Page.BeatGame) },
                            modifier = Modifier.weight(1f),
                        ) { Text("Beat Bubbles") }
                        OutlinedButton(
                            onClick = { onOpenPage(Page.BeatTiles) },
                            modifier = Modifier.weight(1f),
                        ) { Text("Beat Cascade") }
                    }
                }

                1 -> {
                    // Native Interactive Visualizer Stage
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(Color(0xD80A1424))
                            .border(1.dp, dayPal.rim.copy(alpha = 0.45f), cardShape)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SettingsSegments(
                            options = listOf("Aurora Bars", "Hydro Ring", "Wave Ribbon"),
                            selected = vizMode,
                            onSelect = { vizMode = it },
                        )
                        val liveBoost = if (playback.isPlaying) 1f else 0.35f
                        Canvas(
                            Modifier
                                .fillMaxWidth()
                                .height(250.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color(0xFF071324), lerp(accent, dayPal.rim, 0.5f).copy(alpha = 0.25f), Color(0xFF050B16)),
                                    ),
                                )
                                .clickable {
                                    vizMode = (vizMode + 1) % 3
                                    AeroSounds.play(AeroSounds.Kind.Tab)
                                },
                        ) {
                            val w = size.width
                            val h = size.height
                            val c = Offset(w / 2f, h / 2f)
                            when (vizMode) {
                                0 -> {
                                    val count = 28
                                    val step = w / count
                                    for (i in 0 until count) {
                                        val norm = i.toFloat() / count
                                        val wave = (0.5f + 0.5f * sin(animPhase * 2f + i * 0.42f)) *
                                            (0.55f + 0.45f * cos(animPhase + i * 0.19f))
                                        val barH = (h * 0.12f) + wave * h * 0.68f * liveBoost
                                        val col = lerp(accent, dayPal.popGlow, norm)
                                        drawRoundRect(
                                            color = col.copy(alpha = 0.88f),
                                            topLeft = Offset(i * step + step * 0.16f, h - barH - 12f),
                                            size = Size(step * 0.68f, barH),
                                            cornerRadius = CornerRadius(step * 0.34f, step * 0.34f),
                                        )
                                    }
                                }
                                1 -> {
                                    val baseR = size.minDimension * 0.24f
                                    drawCircle(dayPal.rim.copy(alpha = 0.24f), baseR * (1.12f + 0.12f * sin(animPhase) * liveBoost), c)
                                    val spokes = 40
                                    for (i in 0 until spokes) {
                                        val ang = 2.0 * PI * i / spokes
                                        val len = (10f + 42f * (0.5f + 0.5f * sin(animPhase * 2f + i * 0.45f)) * liveBoost)
                                        val p0 = Offset(c.x + cos(ang).toFloat() * baseR, c.y + sin(ang).toFloat() * baseR)
                                        val p1 = Offset(c.x + cos(ang).toFloat() * (baseR + len), c.y + sin(ang).toFloat() * (baseR + len))
                                        drawLine(lerp(accent, dayPal.popGlow, i.toFloat() / spokes), p0, p1, strokeWidth = 5f)
                                    }
                                    drawCircle(Color.White.copy(alpha = 0.65f), baseR * 0.92f, c, style = Stroke(2.5f))
                                }
                                else -> {
                                    for (layer in 0..2) {
                                        val path = Path()
                                        val amp = (28f + layer * 14f) * liveBoost
                                        val midY = h * (0.44f + layer * 0.10f)
                                        val freq = 0.014f + layer * 0.004f
                                        for (x in 0..w.toInt() step 8) {
                                            val y = midY + sin(x * freq + animPhase * (layer + 1) * 0.65f) * amp
                                            if (x == 0) path.moveTo(x.toFloat(), y) else path.lineTo(x.toFloat(), y)
                                        }
                                        drawPath(
                                            path,
                                            color = lerp(accent, dayPal.rim, layer / 2f).copy(alpha = 0.85f - layer * 0.18f),
                                            style = Stroke(width = 6f - layer * 1.2f),
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            playback.current?.title?.ifBlank { "Ambient preview" } ?: "Tap canvas to switch mode",
                            color = Color.White.copy(alpha = 0.88f),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }

                else -> {
                    // Interactive Tap-Tempo BPM pad + Local Milestones
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(glassBg)
                            .border(1.dp, glassBorder, cardShape)
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Tap Tempo", color = ink, fontSize = 18.sp, fontWeight = FontWeight.Black)
                        Box(
                            Modifier
                                .size(132.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(
                                            lerp(accent, Color.White, 0.25f + pulse.value * 0.35f),
                                            lerp(accent, Color(0xFF0A1B30), 0.55f),
                                        ),
                                    ),
                                )
                                .border(2.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                                .clickable { registerTap() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    if (bpm > 0) "$bpm" else "TAP",
                                    color = Color.White,
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.Black,
                                )
                                Text(
                                    if (bpm > 0) "BPM · ${(60000 / bpm)} ms" else "Along to beat",
                                    color = Color.White.copy(alpha = 0.82f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        if (bpm > 0) {
                            OutlinedButton(onClick = { taps.clear(); bpm = 0; AeroSounds.play(AeroSounds.Kind.Tap) }) {
                                Text("Reset BPM")
                            }
                        }
                    }

                    // Native Achievements / Milestones
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(glassBg)
                            .border(1.dp, glassBorder, cardShape)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val done = milestones.count { it.unlocked }
                        Text("Milestones ($done/${milestones.size})", color = ink, fontSize = 16.sp, fontWeight = FontWeight.Black)
                        milestones.forEach { m ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (m.unlocked) accent.copy(alpha = 0.18f) else ink.copy(alpha = 0.06f))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    if (m.unlocked) AppIcons.Check else AppIcons.MusicNote,
                                    contentDescription = null,
                                    tint = if (m.unlocked) accent else ink.copy(alpha = 0.5f),
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(m.title, color = ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(m.metric, color = ink.copy(alpha = 0.7f), fontSize = 12.sp)
                                }
                                Text(
                                    if (m.unlocked) "Unlocked" else "${(m.progress * 100).roundToInt()}%",
                                    color = if (m.unlocked) accent else ink.copy(alpha = 0.65f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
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
