#!/bin/sh
set -eu

# Track Fusion recovery patch. This script is run by the repository's patch.zip workflow
# after the archive is unpacked. It edits only verified source anchors and aborts before
# writing anything if the checked-out source does not match the expected version.
python3 - <<'PY'
from pathlib import Path
import re
import subprocess
import sys

ROOT = Path('.')
BASE = '0d0b21d38c2acfe50ed1a14640be8efb24e2c9db'
files = {}
changed = set()


def load(rel):
    if rel not in files:
        p = ROOT / rel
        if not p.is_file():
            raise RuntimeError(f'Missing expected source file: {rel}')
        files[rel] = p.read_text(encoding='utf-8')
    return files[rel]


def save(rel, value):
    files[rel] = value
    changed.add(rel)


def replace(rel, old, new, expected=1, label=None):
    src = load(rel)
    count = src.count(old)
    if count != expected:
        raise RuntimeError(
            f'{label or rel}: expected {expected} match(es), found {count}; no files were written'
        )
    save(rel, src.replace(old, new, expected))


def replace_between(rel, start, end, new, label):
    src = load(rel)
    if src.count(start) != 1:
        raise RuntimeError(f'{label}: start marker must occur once')
    a = src.index(start)
    b = src.find(end, a + len(start))
    if b < 0:
        raise RuntimeError(f'{label}: end marker was not found after start marker')
    save(rel, src[:a] + new + src[b:])


def restore_from_base(rel):
    # Checkout uses a shallow clone by default; fetch this one known-good commit only
    # when its tree is not already present.
    probe = subprocess.run(
        ['git', 'cat-file', '-e', f'{BASE}:{rel}'],
        stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
    )
    if probe.returncode != 0:
        subprocess.run(
            ['git', 'fetch', '--no-tags', '--depth=1', 'origin', BASE],
            check=True, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True,
        )
    data = subprocess.check_output(['git', 'show', f'{BASE}:{rel}'])
    files[rel] = data.decode('utf-8')
    changed.add(rel)


def top_level_function(src, signature):
    if src.count(signature) != 1:
        raise RuntimeError(f'Expected one function declaration: {signature}')
    start = src.index(signature)
    # The next unindented Kotlin function declaration terminates this top-level function.
    match = re.search(r'\n(?:(?:private|internal|public) )?fun\s+', src[start + len(signature):])
    end = start + len(signature) + match.start() if match else len(src)
    return src[start:end]


def replace_function_with_base(rel, base_text, signature):
    current = load(rel)
    old_block = top_level_function(current, signature)
    new_block = top_level_function(base_text, signature)
    if old_block == new_block:
        return
    save(rel, current.replace(old_block, new_block, 1))


# 1. Restore the fuller launch choreography, the complete first-run choices and the
#    stronger 10-phase light/night wash from the last known-good visual baseline.
for rel in (
    'android/app/src/main/java/com/biasnil/audioforge/ui/BubbleIntro.kt',
    'android/app/src/main/java/com/biasnil/audioforge/ui/FirstRunSetupWizard.kt',
    'android/app/src/main/java/com/biasnil/audioforge/ui/TimeOfDay.kt',
):
    restore_from_base(rel)

# 2. Restore the original Aero bubble glass and pop language, without layering the old
#    background image under a second static vector scene.
frutiger = 'android/app/src/main/java/com/biasnil/audioforge/ui/FrutigerAero.kt'
base_frutiger = subprocess.check_output(['git', 'show', f'{BASE}:{frutiger}']).decode('utf-8')
for signature in (
    'internal fun DrawScope.drawGlassBubble(',
    'private fun DrawScope.skinMarks(',
    'internal fun DrawScope.drawPop(',
):
    replace_function_with_base(frutiger, base_frutiger, signature)
replace(
    frutiger,
    'import androidx.compose.ui.graphics.graphicsLayer\n',
    'import androidx.compose.ui.graphics.graphicsLayer\n'
    'import androidx.compose.ui.graphics.ImageBitmap\n'
    'import androidx.compose.ui.res.imageResource\n'
    'import androidx.compose.ui.unit.IntSize\n',
    label='Aero image imports',
)
replace_between(
    frutiger,
    '    val phaseSpec = dayPhaseSpec()\n    val phaseSky = TimeOfDayState.dayCycleActive\n    Spacer(\n        modifier.fillMaxSize().cachedLayer().drawWithCache {',
    '\n\n    // Layer 2: everything that moves.',
    '    val originalAero = ImageBitmap.imageResource(R.drawable.bg_aero)\n'
    '    Canvas(modifier.fillMaxSize().cachedLayer()) {\n'
    '        drawImage(originalAero, dstSize = IntSize(size.width.toInt(), size.height.toInt()))\n'
    '        if (tint != null) drawRect(tint.copy(alpha = 0.10f))\n'
    '        if (!light && dimBackground) drawRect(Color(0xFF03122A).copy(alpha = 0.18f))\n'
    '    }\n',
    'Aero single-source background',
)

# 3. Aqua and Eco use their original image as the one static scene; the existing fish,
#    rays, leaves, turbines and particle overlays remain animated above it.
backdrops = 'android/app/src/main/java/com/biasnil/audioforge/ui/Backdrops.kt'
replace(
    backdrops,
    'import androidx.compose.ui.graphics.Color\n',
    'import androidx.compose.ui.graphics.Color\n'
    'import androidx.compose.ui.graphics.ImageBitmap\n'
    'import androidx.compose.ui.res.imageResource\n'
    'import androidx.compose.ui.unit.IntSize\n',
    label='Aqua/Eco image imports',
)
replace_between(
    backdrops,
    '    // One complete underwater scene: the old picture and the new reef drawing used to double-paint.',
    '    // Layer 2: everything that moves.',
    '    val phaseSpec = dayPhaseSpec()\n'
    '    val originalAqua = ImageBitmap.imageResource(R.drawable.bg_aqua)\n'
    '    Canvas(modifier.fillMaxSize().cachedLayer()) {\n'
    '        drawImage(originalAqua, dstSize = IntSize(size.width.toInt(), size.height.toInt()))\n'
    '        if (tint != null) drawRect(tint.copy(alpha = 0.10f))\n'
    '        if (!light && dimBackground) drawRect(Color(0xFF021226).copy(alpha = 0.12f))\n'
    '    }\n\n',
    'Aqua original backdrop',
)
replace_between(
    backdrops,
    '    // One rolling valley, not the old valley image painted underneath a second hill set.',
    '    // Layer 2: everything that moves.',
    '    val phaseSpec = dayPhaseSpec()\n'
    '    val originalEco = ImageBitmap.imageResource(R.drawable.bg_eco)\n'
    '    Canvas(modifier.fillMaxSize().cachedLayer()) {\n'
    '        drawImage(originalEco, dstSize = IntSize(size.width.toInt(), size.height.toInt()))\n'
    '        if (tint != null) drawRect(tint.copy(alpha = 0.08f))\n'
    '        if (!light && dimBackground) drawRect(Color(0xFF020F1C).copy(alpha = 0.12f))\n'
    '    }\n\n',
    'Eco original backdrop',
)

# Keep only the animated Eco foreground on top of the source artwork. These cached
# hills/flowers were static duplicates and made the old and new scenes visibly stack.
replace_between(
    backdrops,
    '            val fgHillColours = listOf(',
    '            val rayBrush = Brush.radialGradient(',
    '',
    'Eco duplicate hill geometry',
)
replace_between(
    backdrops,
    '            val rayBrush = Brush.radialGradient(',
    '            onDrawBehind {',
    '',
    'unused Eco radial brush',
)
# The preceding rayBrush-to-onDrawBehind removal already consumed the haze and
# flower declarations. Do not attempt a second, overlapping deletion here.
replace_between(
    backdrops,
    '        // Each nearer ridge sits behind a little haze and carries clumps of sunlit trees.',
    '        // Leaves drifting down, turning as they fall.',
    '',
    'Eco duplicate static foreground hills',
)
for stale in ('fgHillColours', 'fgHills', 'rayBrush', 'haze[', 'flowers.forEach'):
    if stale in load(backdrops):
        raise RuntimeError(f'Eco cleanup left an obsolete duplicate-scene reference: {stale}')

# 4. Match the Poweramp-style hand-off: slightly longer controlled exit, wait for the
#    incoming art, then a softer arrival. Apply the same timings to both skip buttons and swipes.
now_playing = 'android/app/src/main/java/com/biasnil/audioforge/ui/NowPlayingScreen.kt'
replace(now_playing, 'coverSwipe.animateTo(outX, tween(150, easing = MotionTokens.crispExit))',
        'coverSwipe.animateTo(outX, tween(220, easing = MotionTokens.crispExit))', expected=2, label='both cover exits')
replace(now_playing, 'withTimeoutOrNull(700L)', 'withTimeoutOrNull(900L)', expected=2, label='both incoming-cover waits')
replace(now_playing, 'coverSwipe.animateTo(0f, spring(dampingRatio = 0.76f, stiffness = 320f))',
        'coverSwipe.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 260f))', expected=2, label='both cover arrivals')
replace(now_playing, 'val square = minOf(maxWidth - 56.dp, maxHeight) * frameScale',
        'val square = minOf(maxWidth, maxHeight) * frameScale', label='edge-to-edge square artwork')
replace(now_playing, 'val fullW = (maxWidth - 24.dp) * frameScale',
        'val fullW = maxWidth * frameScale', label='edge-to-edge original artwork width')

# 5. Sound Studio is its own More destination, not a fourth Rhythm Games card.
game_hub = 'android/app/src/main/java/com/biasnil/audioforge/ui/GameHubPage.kt'
replace(game_hub,
        '            SoundStudioHubCard(ink, Modifier.weight(1f, fill = false).height(104.dp)) { onOpenGame(Page.SoundStudio) }\n',
        '', label='Game Hub Sound Studio removal')
replace(game_hub,
        '                SoundStudioHubCard(Color.White, Modifier.height(86.dp)) {\n'
        '                    onDismiss()\n'
        '                    onOpenGame(Page.SoundStudio)\n'
        '                }\n',
        '', label='Rhythm sheet Sound Studio removal')

# 6. Base text contrast on the actual opaque row surface, not the wallpaper behind it.
tab_settings = 'android/app/src/main/java/com/biasnil/audioforge/ui/TabBarSettings.kt'
replace(tab_settings, '    val ink = if (dark) Color.White else Color(0xFF102033)',
        '    val ink = if (cardBg.luminance() < 0.45f) Color.White else Color(0xFF102033)',
        label='tab editor surface contrast')

# 7. Serialize interface sounds so taps/toggles cannot stack into overlapping clicks;
#    gameplay judgement sounds keep their own stream.
aero_sounds = 'android/app/src/main/java/com/biasnil/audioforge/ui/AeroSounds.kt'
replace(aero_sounds, '    private var pool: SoundPool? = null\n',
        '    private var pool: SoundPool? = null\n'
        '    private val uiStreamLock = Any()\n'
        '    private var uiStreamId = 0\n', label='single interface SFX stream')
old_play_id = '''    private fun playId(id: Int, volume: Float, rate: Float, gameplay: Boolean = false) {
        if (id <= 0 || id !in loaded || !enabled) return
        val music = musicNow()
        if (music && !gameplay) {
            if (muteWhilePlaying) return
            val effective = (volume * 0.42f).coerceIn(0f, 1f)
            if (effective <= 0.004f) return
            pool?.play(id, effective, effective, 1, 0, rate.coerceIn(0.5f, 2f))
            return
        }
        val musicFactor = if (music) 0.36f else 1f
        val effective = (volume * musicFactor).coerceIn(0f, 1f)
        if (effective <= 0.004f) return
        pool?.play(id, effective, effective, 1, 0, rate.coerceIn(0.5f, 2f))
    }'''
new_play_id = '''    private fun playId(id: Int, volume: Float, rate: Float, gameplay: Boolean = false) {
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
    }'''
replace(aero_sounds, old_play_id, new_play_id, label='single-stream interface playback')

# 8. Orbit holds use the same unmistakable duration ring/glyph as Bubbles Beat, and the
#    HUD names the sustain action while a hold is active.
orbit = 'android/app/src/main/java/com/biasnil/audioforge/ui/BubbleOrbit.kt'
old_orbit_bubble = '''                                    drawCircle(Brush.radialGradient(0f to colour.copy(alpha = 0.06f), 0.65f to colour.copy(alpha = 0.20f), 1f to colour.copy(alpha = 0.55f), center = p, radius = r), radius = r, center = p)
                                    drawGlassBubble(p, r, now / 1000f, i * 0.17f)
                                    drawCircle(colour.copy(alpha = 0.95f), radius = r, center = p, style = Stroke(2.5.dp.toPx()))'''
new_orbit_bubble = '''                                    if (holdLen > 0) {
                                        drawHoldMark(p, r, false, 0f, holdLen, colour, gold, now)
                                    } else {
                                        drawCircle(Brush.radialGradient(0f to colour.copy(alpha = 0.06f), 0.65f to colour.copy(alpha = 0.20f), 1f to colour.copy(alpha = 0.55f), center = p, radius = r), radius = r, center = p)
                                        drawGlassBubble(p, r, now / 1000f, i * 0.17f)
                                        drawCircle(colour.copy(alpha = 0.95f), radius = r, center = p, style = Stroke(2.5.dp.toPx()))
                                    }'''
replace(orbit, old_orbit_bubble, new_orbit_bubble, label='Orbit pre-contact hold marker')
old_orbit_hold = '''                            val holdLen = live.plan.holds[i].coerceAtLeast(1)
                            val endAhead = live.plan.times[i] + sync + holdLen - pos
                            val tq = (endAhead / approachMs).coerceIn(0f, 1.35f)
                            val tDist = ringR + (outer - ringR) * tq
                            val tp = Offset(c.x + dirX * tDist, c.y + dirY * tDist)
                            val holdCol = if (nova || live.inFlow) gold else lerp(accent, Color.White, 0.35f)
                            drawLine(holdCol.copy(alpha = 0.72f), onRing, tp, strokeWidth = baseR * 1.15f, cap = StrokeCap.Round)
                            drawLine(Color.White.copy(alpha = 0.90f), onRing, tp, strokeWidth = baseR * 0.38f, cap = StrokeCap.Round)
                            val glow = 0.6f + 0.4f * sin(now / 70f)
                            drawCircle(holdCol.copy(alpha = 0.65f + 0.3f * glow), radius = baseR * (0.9f + 0.25f * glow), center = onRing)'''
new_orbit_hold = '''                            val holdLen = live.plan.holds[i].coerceAtLeast(1)
                            val endAhead = live.plan.times[i] + sync + holdLen - pos
                            val tq = (endAhead / approachMs).coerceIn(0f, 1.35f)
                            val tDist = ringR + (outer - ringR) * tq
                            val tp = Offset(c.x + dirX * tDist, c.y + dirY * tDist)
                            val holdCol = if (nova || live.inFlow) gold else lerp(accent, Color.White, 0.35f)
                            val holdProgress = ((pos - (live.plan.times[i] + sync)).toFloat() / holdLen).coerceIn(0f, 1f)
                            drawLine(holdCol.copy(alpha = 0.72f), onRing, tp, strokeWidth = baseR * 1.15f, cap = StrokeCap.Round)
                            drawLine(Color.White.copy(alpha = 0.90f), onRing, tp, strokeWidth = baseR * 0.38f, cap = StrokeCap.Round)
                            drawHoldMark(onRing, baseR, true, holdProgress, holdLen, holdCol, gold, now)'''
replace(orbit, old_orbit_hold, new_orbit_hold, label='Orbit sustained hold marker')
replace(orbit,
        '                        playback.positionMs() < live.novaUntil -> "NOVA \\u00D72"\n                        live.meter >= 1f -> "TAP THE STAR!"',
        '                        playback.positionMs() < live.novaUntil -> "NOVA \\u00D72"\n'
        '                        live.holdActiveIdx >= 0 -> "HOLD · KEEP AIMING"\n'
        '                        live.meter >= 1f -> "TAP THE STAR!"', label='Orbit hold status cue')

# 9. Sound Studio cards stay legible on any wallpaper; preset selection is visible and
#    applies values before the AudioTrack starts. The visualizer amplifies quiet bands.
studio = 'android/app/src/main/java/com/biasnil/audioforge/ui/SoundStudioPage.kt'
replace(studio, '    val ink = readableInk()', '    val ink = MaterialTheme.colorScheme.onSurface', label='Sound Studio surface text')
replace(studio, '    var binaural by remember { mutableFloatStateOf(AmbientMixerEngine.binaural) }\n',
        '    var binaural by remember { mutableFloatStateOf(AmbientMixerEngine.binaural) }\n'
        '    var selectedPreset by remember { mutableStateOf<String?>(null) }\n', label='Sound Studio preset selection state')
old_preset = '''    fun applyPreset(p: SoundPreset) {
        rain = p.rain; ocean = p.ocean; wind = p.wind; vinyl = p.vinyl; pad = p.pad; binaural = p.binaural
        if (!mixerPlaying) {
            AmbientMixerEngine.start()
            mixerPlaying = true
        }
        AeroSounds.playSuccess()
    }'''
new_preset = '''    fun applyPreset(p: SoundPreset) {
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
    }'''
replace(studio, old_preset, new_preset, label='Sound Studio preset start order')
replace(studio, '    val glassBg = glassColor().copy(alpha = 0.62f)\n    val glassBorder = Color.White.copy(alpha = 0.30f)',
        '    val glassBg = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)\n'
        '    val glassBorder = MaterialTheme.colorScheme.outline.copy(alpha = 0.34f)', label='Sound Studio opaque card surface')
replace(studio,
        '                                    .background(accent.copy(alpha = 0.16f))\n'
        '                                        .border(1.dp, accent.copy(alpha = 0.36f), RoundedCornerShape(50))',
        '                                    .background(if (selectedPreset == preset.name) accent.copy(alpha = 0.30f) else accent.copy(alpha = 0.10f))\n'
        '                                        .border(1.dp, if (selectedPreset == preset.name) accent else accent.copy(alpha = 0.30f), RoundedCornerShape(50))',
        label='selected sound preset chip')
replace(studio,
        '                        LayerSlider("Master level", masterVol, ink) { masterVol = it }\n'
        '                        LayerSlider("Rain & droplets", rain, ink) { rain = it }\n'
        '                        LayerSlider("Ocean surf", ocean, ink) { ocean = it }\n'
        '                        LayerSlider("Forest breeze", wind, ink) { wind = it }\n'
        '                        LayerSlider("Vinyl crackle", vinyl, ink) { vinyl = it }\n'
        '                        LayerSlider("Day-phase pad", pad, ink) { pad = it }\n'
        '                        LayerSlider("Binaural focus wave", binaural, ink) { binaural = it }',
        '                        Text("Selected: ${selectedPreset ?: "Custom mix"}", color = ink.copy(alpha = 0.72f), fontSize = 12.sp)\n'
        '                        LayerSlider("Master level", masterVol, ink) { masterVol = it; selectedPreset = null }\n'
        '                        LayerSlider("Rain & droplets", rain, ink) { rain = it; selectedPreset = null }\n'
        '                        LayerSlider("Ocean surf", ocean, ink) { ocean = it; selectedPreset = null }\n'
        '                        LayerSlider("Forest breeze", wind, ink) { wind = it; selectedPreset = null }\n'
        '                        LayerSlider("Vinyl crackle", vinyl, ink) { vinyl = it; selectedPreset = null }\n'
        '                        LayerSlider("Day-phase pad", pad, ink) { pad = it; selectedPreset = null }\n'
        '                        LayerSlider("Binaural focus wave", binaural, ink) { binaural = it; selectedPreset = null }',
        label='Sound Studio custom-mix feedback')
replace(studio, 'val spectrumEnergy = if (spectrum.isNotEmpty()) spectrum.average().toFloat() else 0.18f',
        'val spectrumEnergy = if (spectrum.isNotEmpty()) kotlin.math.sqrt(spectrum.average().toFloat().coerceAtLeast(0f)) else 0.18f',
        label='visualizer quiet-band response')
replace(studio, 'return spectrum[index].coerceIn(0f, 1f)',
        'return kotlin.math.sqrt(spectrum[index].coerceIn(0f, 1f))', label='visualizer frequency band gain')
replace(studio,
        '                                    Text(m.metric, color = ink.copy(alpha = 0.7f), fontSize = 12.sp)\n',
        '                                    Text(m.metric, color = ink.copy(alpha = 0.7f), fontSize = 12.sp)\n'
        '                                    Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(ink.copy(alpha = 0.10f))) {\n'
        '                                        Box(Modifier.fillMaxWidth(m.progress.coerceIn(0f, 1f)).height(4.dp).clip(CircleShape).background(accent))\n'
        '                                    }\n', label='Sound Studio milestone progress')

# 10. Audacity gets analyzed once at application startup, off the UI thread, and its
#     note count / hold count / BPM are shown on the test-song card.
analysis_rel = 'android/app/src/main/java/com/biasnil/audioforge/ui/MinigamePreviewAnalysis.kt'
files[analysis_rel] = '''package com.biasnil.audioforge.ui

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
'''
changed.add(analysis_rel)
app_rel = 'android/app/src/main/java/com/biasnil/audioforge/AudioForgeApplication.kt'
replace(app_rel, 'import android.content.Context\n',
        'import android.content.Context\n'
        'import com.biasnil.audioforge.ui.MinigamePreviewAnalysis\n'
        'import kotlinx.coroutines.CoroutineScope\n'
        'import kotlinx.coroutines.Dispatchers\n'
        'import kotlinx.coroutines.SupervisorJob\n'
        'import kotlinx.coroutines.launch\n', label='application analysis imports')
replace(app_rel, '        container.library.refresh()\n',
        '        container.library.refresh()\n'
        '        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {\n'
        '            MinigamePreviewAnalysis.preload(this@AudioForgeApplication)\n'
        '        }\n', label='application startup Audacity preload')
game_start = 'android/app/src/main/java/com/biasnil/audioforge/ui/GameStart.kt'
replace(game_start, 'import com.biasnil.audioforge.R\n',
        'import com.biasnil.audioforge.R\n'
        'import com.biasnil.audioforge.audio.NoteMap\n', label='game analysis import')
replace(game_start, '    androidx.compose.runtime.LaunchedEffect(Unit) { GameOptions.ensureLoaded(context) }\n',
        '    androidx.compose.runtime.LaunchedEffect(Unit) {\n'
        '        GameOptions.ensureLoaded(context)\n'
        '        MinigamePreviewAnalysis.preload(context.applicationContext)\n'
        '    }\n', label='game card analysis fallback preload')
replace(game_start, '    val settings by container.store.settings.collectAsStateWithLifecycle()\n',
        '    val settings by container.store.settings.collectAsStateWithLifecycle()\n'
        '    val previewNotes = MinigamePreviewAnalysis.notes\n'
        '    val previewLoading = MinigamePreviewAnalysis.loading\n'
        '    val previewAnalysis = remember(previewNotes, previewLoading, settings.beatDifficulty, settings.beatTuneFocus, settings.beatDensity, GameOptions.noHolds) {\n'
        '        previewNotes?.let { found ->\n'
        '            val chart = GameBalance.chart(NoteMap.pickForFlow(found, settings.beatTuneFocus, settings.beatDensity), settings.beatDifficulty, settings.beatDensity, GameOptions.noHolds)\n'
        '            val bpm = found.bpm?.let { " · %.0f BPM".format(it) }.orEmpty()\n'
        '            "${chart.timesMs.size} notes · ${chart.holdMs.count { it > 0 }} holds$bpm"\n'
        '        } ?: if (previewLoading) "Analyzing Audacity…" else "Analysis unavailable"\n'
        '    }\n', label='Audacity analysis summary state')
replace(game_start,
        '                    Text("dabigleague · 1:34", color = soft, fontSize = 14.sp, textAlign = TextAlign.Center)\n',
        '                    Text("dabigleague · 1:34", color = soft, fontSize = 14.sp, textAlign = TextAlign.Center)\n'
        '                    Text(previewAnalysis, color = lerp(accent, white, 0.55f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)\n',
        label='Audacity visible analysis status')

# 11. Make Listening Stats lists actionable: songs play, and artist/album/genre rows
#     open the matching detail page instead of looking like inert analytics.
stats_rel = 'android/app/src/main/java/com/biasnil/audioforge/ui/ListeningStatsPage.kt'
replace(stats_rel, 'import androidx.compose.foundation.background\n',
        'import androidx.compose.foundation.background\nimport androidx.compose.foundation.clickable\n', label='stats clickable import')
replace(stats_rel, 'fun ListeningStatsPage(onBack: () -> Unit) {',
        'fun ListeningStatsPage(onBack: () -> Unit, onOpenPage: (Page) -> Unit) {', label='stats navigation parameter')
replace(stats_rel, '    val entries by container.playLog.entries.collectAsStateWithLifecycle()\n',
        '    val entries by container.playLog.entries.collectAsStateWithLifecycle()\n'
        '    val tracks by container.library.tracks.collectAsStateWithLifecycle()\n', label='stats library tracks')
replace(stats_rel, '                TopList(stringResource(R.string.stats_top_songs), stats.songs)\n'
        '                TopList(stringResource(R.string.stats_top_artists), stats.artists)\n'
        '                TopList(stringResource(R.string.stats_top_albums), stats.albums)\n'
        '                TopList(stringResource(R.string.stats_top_genres), stats.genres)',
        '                TopList(stringResource(R.string.stats_top_songs), stats.songs) { item ->\n'
        '                    val matches = tracks.filter { it.title.equals(item.name, true) && (item.detail.isBlank() || it.artist.equals(item.detail, true)) }\n'
        '                    if (matches.isNotEmpty()) container.playback.playQueue(matches, 0, from = "Listening stats")\n'
        '                }\n'
        '                TopList(stringResource(R.string.stats_top_artists), stats.artists) { item -> onOpenPage(Page.ArtistDetail(item.name)) }\n'
        '                TopList(stringResource(R.string.stats_top_albums), stats.albums) { item -> onOpenPage(Page.AlbumDetail(item.name)) }\n'
        '                TopList(stringResource(R.string.stats_top_genres), stats.genres) { item -> onOpenPage(Page.GenreDetail(item.name)) }',
        label='stats list actions')
replace(stats_rel, '@Composable\nprivate fun TopList(title: String, items: List<RankedItem>) {',
        '@Composable\nprivate fun TopList(title: String, items: List<RankedItem>, onItemClick: (RankedItem) -> Unit) {',
        label='stats row callback')
replace(stats_rel,
        '                    .fillMaxWidth()\n                    .heightIn(min = 48.dp)\n                    .padding(horizontal = 12.dp, vertical = 8.dp),',
        '                    .fillMaxWidth()\n                    .heightIn(min = 56.dp)\n                    .clickable { onItemClick(item) }\n                    .padding(horizontal = 12.dp, vertical = 8.dp),',
        label='stats row click target')
replace(stats_rel,
        '                    color = MaterialTheme.colorScheme.onSurfaceVariant,\n                )\n            }\n            if (index < items.lastIndex) HorizontalDivider(Modifier.padding(start = 48.dp))',
        '                    color = MaterialTheme.colorScheme.onSurfaceVariant,\n                )\n                Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp))\n            }\n            if (index < items.lastIndex) HorizontalDivider(Modifier.padding(start = 48.dp))',
        label='stats navigation affordance')
app_ui = 'android/app/src/main/java/com/biasnil/audioforge/ui/AudioForgeApp.kt'
replace(app_ui, 'Page.ListeningStats -> ListeningStatsPage(onBack = onBack)',
        'Page.ListeningStats -> ListeningStatsPage(onBack = onBack, onOpenPage = onOpenPage)',
        label='stats page navigation wiring')

# 12. Put an unmistakable play control on Most played songs as well as keeping the
#     existing tap-to-play and long-press menu behavior.
home = 'android/app/src/main/java/com/biasnil/audioforge/ui/HomeScreen.kt'
replace(home,
        '        Text(\n            formatTime(track.durationMs),\n            style = MaterialTheme.typography.bodyMedium,\n            color = MaterialTheme.colorScheme.onSurfaceVariant,\n        )',
        '        Text(\n            formatTime(track.durationMs),\n            style = MaterialTheme.typography.bodyMedium,\n            color = MaterialTheme.colorScheme.onSurfaceVariant,\n        )\n'
        '        IconButton(onClick = { playback.playQueue(songs, index, from = "Most played songs") }) {\n'
        '            Icon(AppIcons.Play, contentDescription = "Play ${track.title}", tint = MaterialTheme.colorScheme.primary)\n'
        '        }', label='Most played songs play affordance')

# Write only after every source check and transformation above succeeded.
for rel in sorted(changed):
    path = ROOT / rel
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(files[rel], encoding='utf-8')

print('Track Fusion patch applied to:')
for rel in sorted(changed):
    print(' - ' + rel)
print(f'Updated {len(changed)} source files. All guarded replacements matched.')
PY
