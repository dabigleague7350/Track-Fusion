package com.biasnil.audioforge.ui

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biasnil.audioforge.R
import com.biasnil.audioforge.audio.NoteMap
import com.biasnil.audioforge.data.MinigamePreview
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val PI_F = 3.1415927f
private const val TAU_F = 6.2831855f

/** Where the middle of the orbit sits on the screen, as a share of the height. */
private const val CENTRE_Y = 0.50f

private fun wrapAngle(a: Float): Float {
    var x = a
    while (x > PI_F) x -= TAU_F
    while (x <= -PI_F) x += TAU_F
    return x
}

private fun angleGap(a: Float, b: Float): Float = abs(wrapAngle(a - b))

/** How wide the catching shell is (half of it, in radians): wide on Easy, narrow on Hard. */
private fun shellHalf(level: Int): Float = when (level.coerceIn(0, 3)) { 0 -> 0.80f; 1 -> 0.64f; 2 -> 0.52f; else -> 0.44f }

/** The planned shots of one song: when each bubble reaches the ring, and at which angle of the ring. */
private class OrbitPlan(
    val times: LongArray,
    val angle: FloatArray,
    val speed: BooleanArray,
    val gold: BooleanArray,
    val bomb: BooleanArray,
    val swirl: FloatArray,
    val holds: IntArray,
)

/** How long Nova lasts, in song time (so pausing does not use it up). */
private const val NOVA_MS = 7000L

/**
 * Bubbles Orbit plans: every picked note becomes a bubble that drifts in from the edge of the screen along a
 * spoke and reaches the ring on its note. The angles never ask for more than a thumb can sweep in the time between
 * two notes. Notes in a fast passage form a sweep: small bubbles on neighbouring angles, tighter on Hard.
 */
private fun buildOrbitPlan(notes: NoteMap.Notes, difficulty: Int, focus: Int, density: Int, seed: Int, noHolds: Boolean): OrbitPlan {
    // The original movement and pacing, with holds, bombs, spirals and golden bubbles on top.
    val level = difficulty.coerceIn(0, 3)
    val picked = GameBalance.chart(NoteMap.pickForFlow(notes, focus, density), level, noHolds = noHolds)
    val minGap = when (level) { 0 -> 300L; 1 -> 220L; 2 -> 160L; else -> 120L }
    val maxJump = when (level) { 0 -> 1.2f; 1 -> 2.0f; 2 -> 2.9f; else -> 3.4f }
    val stride = when (level) { 0 -> 6; 1 -> 4; 2 -> 3; else -> 2 }
    val rng = Random(seed)
    val times = ArrayList<Long>()
    val strengths = ArrayList<Float>()
    val lengths = ArrayList<Int>()
    var last = -10_000L
    var freeAt = -10_000L
    for (i in picked.timesMs.indices) {
        val tm = picked.timesMs[i]
        if (tm - last < minGap || tm - freeAt < 100L) continue
        val length = picked.hold(i).let { if (it in 1..479) 520 else it } // too short to feel like a hold
        times += tm
        strengths += picked.strength[i]
        lengths += length
        last = tm
        freeAt = tm + length
        if (times.size >= 900) break
    }
    val n = times.size
    val holds = lengths.toIntArray()
    // Harder levels add more holds, only where one can finish before the next bubble.
    var since = stride
    if (!noHolds) for (k in 0 until n - 1) {
        since++
        val gap = times[k + 1] - times[k]
        if (holds[k] > 0) {
            if (since < 2) holds[k] = 0 else since = 0 // never two holds in a row
        } else if (since >= stride && gap >= 620L) {
            holds[k] = min(gap - 200L, 1_050L).toInt()
            since = 0
        }
    }
    val speed = BooleanArray(n) { k ->
        val before = if (k > 0) times[k] - times[k - 1] else Long.MAX_VALUE
        val after = if (k + 1 < n) times[k + 1] - times[k] else Long.MAX_VALUE
        holds[k] == 0 && (before < 300L || after < 300L)
    }
    val aims = FloatArray(n)
    var angle = -PI_F / 2f
    var dir = 1f
    for (k in 0 until n) {
        val held = if (k > 0) holds[k - 1] else 0
        // Time to move counts from the end of a hold.
        val free = if (k == 0) 1500L else times[k] - times[k - 1] - held
        if (k > 0 && held == 0 && free < 300L) {
            angle = wrapAngle(angle + 0.46f * dir) // a sweep along the ring
        } else {
            if (rng.nextFloat() < 0.55f) dir = -dir
            val reach = min(maxJump, 3.0f * (free / 1000f) + 0.4f) // what a thumb can sweep in this time
            angle = wrapAngle(angle + dir * reach * (0.55f + 0.45f * rng.nextFloat()))
        }
        aims[k] = if (GameOptions.mirrorLanes) wrapAngle(PI_F - angle) else angle
    }
    val swirlChance = when (level) { 0 -> 0f; 1 -> 0.16f; 2 -> 0.32f; else -> 0.46f }
    val bombAfter = GameBalance.hazardsAfter(times.toLongArray(), holds, level, rng)
    val outTimes = ArrayList<Long>()
    val outAngles = ArrayList<Float>()
    val outSpeed = ArrayList<Boolean>()
    val outGold = ArrayList<Boolean>()
    val outBomb = ArrayList<Boolean>()
    val outSwirl = ArrayList<Float>()
    val outHolds = ArrayList<Int>()
    fun add(t: Long, a: Float, fast: Boolean, gold: Boolean, bomb: Boolean, swirl: Float, holdMs: Int) {
        outTimes += t; outAngles += a; outSpeed += fast; outGold += gold; outBomb += bomb; outSwirl += swirl; outHolds += holdMs
    }
    for (k in 0 until n) {
        val gold = strengths[k] >= 0.92f
        val swirl = if (holds[k] == 0 && (gold || rng.nextFloat() < swirlChance)) (if (rng.nextBoolean()) 1.3f else -1.3f) else 0f
        add(times[k], aims[k], speed[k], gold, false, swirl, holds[k])
        if (!GameOptions.noBombs && k + 1 < n && bombAfter[k]) {
            add((times[k] + holds[k] + times[k + 1]) / 2L, aims[k], false, false, true, 0f, 0)
        }
    }
    return OrbitPlan(
        outTimes.toLongArray(), outAngles.toFloatArray(), outSpeed.toBooleanArray(),
        outGold.toBooleanArray(), outBomb.toBooleanArray(), outSwirl.toFloatArray(), outHolds.toIntArray(),
    )
}

/** One run: what has been caught or missed so far, and the score. */
private class OrbitRun(val plan: OrbitPlan, val title: String, val rules: RunRules) {
    val n = plan.times.size
    /** 0 waiting, 1 caught, 2 missed. */
    val state = IntArray(n)
    val kind = IntArray(n)
    val doneAt = LongArray(n)
    var first = 0
    /** Where the shell points now (radians), set by the finger. */
    var aim = -PI_F / 2f
    /**
     * Round 10: these are Compose state, not plain ints. The HUD was reading a plain field that nothing
     * watched, so the score sat at 0 until something else recomposed the page (pause, close, result).
     * Reading a state object in composition is what makes the counter count while you play.
     */
    var score by androidx.compose.runtime.mutableIntStateOf(0)
    var combo by androidx.compose.runtime.mutableIntStateOf(0)
    var maxCombo = 0
    var n300 by androidx.compose.runtime.mutableIntStateOf(0)
    var n100 by androidx.compose.runtime.mutableIntStateOf(0)
    var n50 by androidx.compose.runtime.mutableIntStateOf(0)
    var misses by androidx.compose.runtime.mutableIntStateOf(0)
    var lastKind = -1
    var lastAt = 0L
    var missFlashAt = 0L
    var meter by androidx.compose.runtime.mutableFloatStateOf(0f)
    var novaUntil by androidx.compose.runtime.mutableLongStateOf(0L)
    var shakeAt = 0L
    var shakeDp = 0f
    var shield by androidx.compose.runtime.mutableStateOf(false)
    var holdActiveIdx = -1
    var holdLastTickMs = 0L
    var holdHits by androidx.compose.runtime.mutableIntStateOf(0)
    val inFlow: Boolean get() = combo >= 20
    val judged get() = n300 + n100 + n50 + misses
    val accuracy get() = if (judged == 0) 1f else (300f * n300 + 100f * n100 + 50f * n50) / (300f * judged)
}

/**
 * Bubbles Orbit: steer, don't tap. Bubbles drift in from the edge of the screen and reach a ring around the middle on
 * the beat. Point a finger anywhere and the shell on the ring turns towards it; a bubble that reaches the ring inside
 * the shell is caught, and the closer to the middle of the shell, the better the catch (300 / 100 / 50). Fast passages
 * are quick sweeps of small bubbles. Same menu, options, scoring and result card as the other two games.
 */
@Composable
fun BubbleOrbitPage(onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val playback = container.playback
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { if (com.biasnil.audioforge.data.MinigamePreview.isPreview(playback.state.value.current?.uri)) playback.clearPlayer() }
    }
    val settings by container.store.settings.collectAsStateWithLifecycle()
    val playState by playback.state.collectAsStateWithLifecycle()
    val track = playState.current
    val context = LocalContext.current.applicationContext
    val view = LocalView.current
    DisposableEffect(Unit) {
        AeroSounds.minigameActive = true
        onDispose {
            AeroSounds.minigameActive = false
            MinigameRun.playing = false
        }
    }
    val accent = rememberStageAccent(track)
    val playable = track != null && !track.isRadio && track.durationMs >= 20_000L

    LaunchedEffect(Unit) { GameOptions.ensureLoaded(context) }

    var notes by remember(track?.uri) { mutableStateOf(track?.let { NoteMap.cached(it.uri) }) }
    var analysisFinished by remember(track?.uri) { mutableStateOf(!playable || track?.let { NoteMap.cached(it.uri) } != null) }
    LaunchedEffect(track?.uri, playable) {
        if (playable && notes == null && track != null) {
            notes = NoteMap.get(context, track.uri)
        }
        analysisFinished = true
        // The test song is listened to in the background, so its game starts at once when asked for.
        NoteMap.get(context, MinigamePreview.URI)
    }
    // The plan is only rebuilt when something it depends on changes (and is cheap: it never touches the audio).
    val plan = remember(notes, track?.uri, settings.beatDifficulty, settings.beatTuneFocus, settings.beatDensity, GameOptions.noHolds, GameOptions.noBombs, GameOptions.mirrorLanes) {
        notes?.let {
            buildOrbitPlan(it, settings.beatDifficulty, settings.beatTuneFocus, settings.beatDensity, track?.uri.hashCode(), GameOptions.noHolds)
        }
    }

    var phase by remember { mutableIntStateOf(0) } // 0 ready, 1 playing, 2 result
    var run by remember { mutableStateOf<OrbitRun?>(null) }
    var paused by remember { mutableStateOf(false) }
    var intro by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<BeatResult?>(null) }
    var pendingTest by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(phase) {
        val playingGame = phase == 1
        if (playingGame) playback.setStopAtTrackEnd(true)
        onDispose { if (playingGame) playback.setStopAtTrackEnd(false) }
    }
    androidx.compose.runtime.SideEffect { MinigameRun.playing = phase != 0 }

    fun finish(showCard: Boolean) {
        val r = run ?: return
        playback.pause()
        run = null
        paused = false
        val qualifies = r.judged >= BeatBubbles.MIN_NOTES
        val done = BeatResult(
            title = r.title, score = r.score, maxCombo = r.maxCombo, accuracy = r.accuracy,
            rank = rankFor(r.accuracy, r.misses), n300 = r.n300, n100 = r.n100,
            n50 = r.n50, misses = r.misses,
            newBest = qualifies && r.score > settings.beatBestScore,
        )
        if (qualifies) {
            container.store.update {
                it.copy(
                    beatBestScore = maxOf(it.beatBestScore, done.score),
                    beatBestCombo = maxOf(it.beatBestCombo, done.maxCombo),
                    beatBestRank = if (rankValue(done.rank) > rankValue(it.beatBestRank)) done.rank else it.beatBestRank,
                )
            }
        }
        result = if (showCard && r.judged > 0) done else null
        phase = if (result != null) 2 else 0
    }

    fun startRun() {
        val p = plan ?: return
        if (p.times.isEmpty()) return
        result = null
        run = OrbitRun(p, track?.title.orEmpty(), RunRules(settings.beatDifficulty, settings.beatTuneFocus, settings.beatDensity, GameOptions.noHolds))
        phase = 1
        paused = false
        intro = false
        playback.pause()
        playback.seekTo(0L)
        playback.play()
    }

    LaunchedEffect(pendingTest, track?.uri, plan, phase, paused) {
        if (pendingTest && phase == 0 && !paused && plan != null && MinigamePreview.isPreview(track?.uri)) {
            pendingTest = false
            startRun()
        }
    }

    fun caught(r: OrbitRun, i: Int, kind: Int, now: Long) {
        when (kind) { 3 -> r.n300++; 2 -> r.n100++; else -> r.n50++ }
        val base = when (kind) { 3 -> 300; 2 -> 100; else -> 50 }
        var points = base + base * GameOptions.comboBonus(r.combo, r.rules.difficulty)
        if (r.plan.speed[i]) points = points * 3 / 2
        if (r.plan.gold[i]) { points *= 2; r.shakeAt = now; r.shakeDp = 6f }
        if (r.inFlow) points = points * 3 / 2
        if (playback.positionMs() < r.novaUntil) points *= 2
        else r.meter = min(1f, r.meter + if (r.plan.gold[i]) 0.12f else 0.04f)
        r.score += points
        r.combo++
        if (r.combo == 25 || (r.combo > 25 && r.combo % 40 == 0)) r.shield = true
        r.maxCombo = maxOf(r.maxCombo, r.combo)
        if (r.plan.holds[i] > 0) {
            // Stay aligned with the glowing hold tail as it enters the ring!
            r.state[i] = 3
            r.holdActiveIdx = i
            r.holdLastTickMs = playback.positionMs()
        } else {
            r.state[i] = 1
        }
        r.kind[i] = kind
        r.doneAt[i] = now
        r.lastKind = kind
        r.lastAt = now
        // Only the rhythm judgement is audible; ambient bubble-pop sounds are silent in minigames.
        AeroSounds.playHit(kind, r.combo, kind == 3 && r.plan.speed[i])
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    fun missed(r: OrbitRun, i: Int, now: Long) {
        if (GameOptions.relaxMode) { r.state[i] = 2; r.doneAt[i] = now; r.lastKind = 1; r.lastAt = now; return }
        r.misses++
        r.combo = 0
        r.state[i] = 2
        r.doneAt[i] = now
        r.lastKind = 0
        r.lastAt = now
        r.missFlashAt = now
        r.meter = (r.meter - 0.15f).coerceAtLeast(0f)
        AeroSounds.playMiss()
    }

    fun bombed(r: OrbitRun, i: Int, now: Long) {
        if (GameOptions.relaxMode) { r.state[i] = 1; r.kind[i] = 1; r.doneAt[i] = now; return }
        if (r.shield) {
            // Shield absorbs the bomb without killing your combo or meter!
            r.shield = false
            r.state[i] = 1
            r.kind[i] = 2
            r.doneAt[i] = now
            r.shakeAt = now
            r.shakeDp = 6f
            AeroSounds.playHit(2, r.combo, false)
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            return
        }
        missed(r, i, now)
        r.meter = 0f
        r.score = (r.score - 200).coerceAtLeast(0)
        r.shakeAt = now
        r.shakeDp = 14f
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    LaunchedEffect(run, paused) {
        val live = run ?: return@LaunchedEffect
        if (paused) return@LaunchedEffect
        while (run === live && !paused) {
            withFrameNanos { }
            tick++
            val pos = playback.positionMs()
            val now = SystemClock.uptimeMillis()
            val sync = settings.beatSyncMs
            val half = shellHalf(live.rules.difficulty)
            // Update active hold note in Bubbles Orbit
            val hIdx = live.holdActiveIdx
            if (hIdx >= 0) {
                val hStart = live.plan.times[hIdx] + sync
                val hEnd = hStart + live.plan.holds[hIdx]
                val novaNow = pos < live.novaUntil
                var hErr = angleGap(live.aim, live.plan.angle[hIdx])
                if (novaNow) hErr = min(hErr, angleGap(live.aim + PI_F, live.plan.angle[hIdx]))
                if (hErr <= half * 1.18f) {
                    if (pos - live.holdLastTickMs >= 95L) {
                        live.holdLastTickMs = pos
                        live.score += if (live.inFlow || novaNow) 60 else 40
                        live.meter = min(1f, live.meter + 0.015f)
                        live.lastAt = now
                    }
                    if (pos >= hEnd) {
                        live.state[hIdx] = 1
                        live.kind[hIdx] = 3
                        live.doneAt[hIdx] = now
                        live.score += if (live.inFlow || novaNow) 300 else 200
                        live.holdHits++
                        live.holdActiveIdx = -1
                        live.shakeAt = now
                        live.shakeDp = 5f
                        AeroSounds.playHit(3, live.combo, true)
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    }
                } else if (pos < hEnd - 120L) {
                    live.state[hIdx] = 2
                    live.doneAt[hIdx] = now
                    live.missFlashAt = now
                    live.holdActiveIdx = -1
                    if (live.combo >= 8) live.shakeAt = now
                    live.combo = 0
                    AeroSounds.playMiss()
                } else {
                    live.state[hIdx] = 1
                    live.doneAt[hIdx] = now
                    live.holdHits++
                    live.holdActiveIdx = -1
                }
            }
            var i = live.first
            while (i < live.n) {
                val delta = pos - (live.plan.times[i] + sync) // + = the bubble is already past the ring
                if (delta < -45L) break
                if (live.state[i] == 0) {
                    val nova = pos < live.novaUntil
                    var err = angleGap(live.aim, live.plan.angle[i])
                    if (nova) err = min(err, angleGap(live.aim + PI_F, live.plan.angle[i]))
                    if (live.plan.bomb[i]) {
                        // Touching a bomb hurts, except in Nova, where it bursts for a bonus. Dodging pays a little.
                        if (delta >= -20L && err <= half * 0.85f) {
                            if (nova) {
                                live.score += 500
                                live.state[i] = 1
                                live.kind[i] = 3
                                live.doneAt[i] = now
                                AeroSounds.playHit(3, live.combo, false)
                            } else bombed(live, i, now)
                        } else if (delta > 90L) {
                            live.score += 100
                            live.state[i] = 1
                            live.doneAt[i] = now
                        }
                    } else if (err <= half) {
                        val q = err / half
                        val kind = if (q < 0.42f && abs(delta) <= 100L) 3 else if (q < 0.78f) 2 else 1
                        caught(live, i, kind, now)
                    } else if (delta > 150L) {
                        missed(live, i, now)
                    }
                }
                i++
            }
            while (live.first < live.n && live.state[live.first] != 0) live.first++
            val state = playback.state.value
            val lastTime = live.plan.times.lastOrNull() ?: 0L
            val ended = state.durationMs > 0 && pos >= state.durationMs - 800L && !state.isPlaying
            if (ended || (live.first >= live.n && pos > lastTime + 1600L)) {
                finish(settings.beatResultCard)
                break
            }
        }
    }

    // Keep the game transparent so it uses the same live backdrop as Bubbles Beat.
    val isAudacity = MinigamePreview.isPreview(track?.uri)
    Box(Modifier.fillMaxSize()) {
        if (isAudacity) AudacityBackdrop()
        GameVisuals()
        val live = run
        if (phase == 0) {
            GameStartScreen(
                mode = 2,
                accent = accent,
                songTitle = track?.title.orEmpty(),
                songArtist = track?.artist.orEmpty(),
                playable = playable,
                status = plan?.let { p ->
                    val tempo = notes?.bpm?.let { " \u00B7 %.0f BPM".format(it) }.orEmpty()
                    "${p.times.size - p.bomb.count { it }} bubbles · ${p.holds.count { it > 0 }} holds$tempo"
                } ?: if (analysisFinished && playable) context.getString(R.string.game_analysis_unavailable) else "",
                analysing = playable && !analysisFinished,
                startEnabled = notes != null,
                onPlay = { playback.pause(); intro = true },
                onTest = {
                    pendingTest = true
                    playback.playQueue(listOf(MinigamePreview.track), 0, from = "Bubbles Orbit")
                },
                onBack = onBack,
            )
            if (intro) {
                androidx.compose.runtime.LaunchedEffect(playState.isPlaying) { if (playState.isPlaying) playback.pause() }
                BackHandler { intro = false }
                GameMenuCard(title = stringResource(R.string.game_name_orbit), intro = true, onStart = { startRun() }, onRestart = {}, onQuit = { intro = false })
            } else {
                BackHandler(onBack = onBack)
            }
        } else if (phase == 1 && live != null) {
            val approachMs = (when (settings.beatApproach.coerceIn(0, 3)) { 0 -> 1550f; 1 -> 1250f; 3 -> 760f; else -> 980f }) * GameBalance.travel(live.rules.difficulty)
            val half = shellHalf(live.rules.difficulty)
            val sync = settings.beatSyncMs
            Canvas(
                Modifier.fillMaxSize().pointerInput(live) {
                    awaitEachGesture {
                        // A tap on the star with a full meter starts Nova.
                        fun nova(at: Offset): Boolean {
                            val reach = min(size.width, size.height) * 0.11f
                            if (live.meter < 1f || hypot(at.x - size.width / 2f, at.y - size.height * CENTRE_Y) > reach) return false
                            live.novaUntil = playback.positionMs() + NOVA_MS
                            live.meter = 0f
                            AeroSounds.play(AeroSounds.Kind.Power, 0.92f)
                            return true
                        }
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!nova(down.position)) live.aim = atan2(down.position.y - size.height * CENTRE_Y, down.position.x - size.width / 2f)
                        var change = down
                        while (change.pressed) {
                            val event = awaitPointerEvent()
                            // A second finger can set it off while the first keeps steering.
                            event.changes.forEach { if (it.id != change.id && it.pressed && !it.previousPressed) nova(it.position) }
                            val next = event.changes.firstOrNull { it.id == change.id } ?: break
                            live.aim = atan2(next.position.y - size.height * CENTRE_Y, next.position.x - size.width / 2f)
                            next.consume()
                            change = next
                        }
                    }
                },
            ) {
                tick
                val now = SystemClock.uptimeMillis()
                val pos = playback.positionMs()
                val w = size.width
                val h = size.height
                val shakeAge = now - live.shakeAt
                val shake = if (shakeAge in 0L..260L) live.shakeDp.dp.toPx() * (1f - shakeAge / 260f) else 0f
                val c = Offset(w / 2f + sin(now / 17f) * shake, h * CENTRE_Y + cos(now / 13f) * shake)
                val nova = pos < live.novaUntil
                // Round 8: centred on the screen and a size smaller, so the whole orbit is in view at once.
                val ringR = min(w, h) * 0.185f
                val outer = hypot(w, h) * 0.5f + 60.dp.toPx()
                // Reserve the status bar, controls and score strip. Notes begin drawing only after
                // entering the playfield instead of passing translucently underneath the HUD.
                val hudBottom = if (settings.beatShowHud) 144.dp.toPx() else 84.dp.toPx()
                val gold = Color(0xFFFFE27A)
                val ringColour = lerp(accent, Color.White, 0.55f)
                val sinceHit = now - live.lastAt
                val pulse = if (live.lastAt != 0L && sinceHit in 0L..220L) 1f - sinceHit / 220f else 0f

                for (k in 0 until 60) {
                    val twinkle = 0.5f + 0.5f * sin(now / 900f + k)
                    drawCircle(Color.White.copy(alpha = 0.05f + 0.15f * twinkle), radius = (0.7f + (k % 3) * 0.45f).dp.toPx(),
                        center = Offset((k * 0.754877f) % 1f * w, (k * 0.569840f + 0.13f) % 1f * h))
                }
                // Layered radial lighting: a broad ambient halo, a glass edge and a slow breathing inner glow.
                val breathing = 0.5f + 0.5f * sin(now / 1450f)
                drawCircle(
                    Brush.radialGradient(
                        0f to accent.copy(alpha = 0.20f + 0.08f * pulse),
                        0.42f to accent.copy(alpha = 0.12f + 0.05f * breathing),
                        1f to Color.Transparent,
                        center = c,
                        radius = ringR * 3.0f,
                    ),
                    radius = ringR * 3.0f, center = c,
                )
                drawCircle(
                    accent.copy(alpha = 0.08f + 0.04f * breathing),
                    radius = ringR * 1.12f,
                    center = c,
                    style = Stroke(18.dp.toPx()),
                )
                drawCircle(
                    Color.White.copy(alpha = 0.12f + 0.04f * breathing),
                    radius = ringR * 1.04f,
                    center = c,
                    style = Stroke(1.5f.dp.toPx()),
                )
                // A hit lights the ring from inside with a soft bloom and the ring itself goes bright; no expanding rings.
                if (pulse > 0f) {
                    drawCircle(
                        Brush.radialGradient(0f to Color.White.copy(alpha = 0.50f * pulse), 0.45f to accent.copy(alpha = 0.30f * pulse), 1f to Color.Transparent, center = c, radius = ringR * 3.4f),
                        radius = ringR * 3.4f, center = c,
                    )
                    drawCircle(ringColour.copy(alpha = 0.85f * pulse), radius = ringR, center = c, style = Stroke(4.5.dp.toPx()))
                }
                val missAge = now - live.missFlashAt
                if (live.missFlashAt != 0L && missAge in 0L..280L) {
                    drawCircle(Color(0xFFFF4D6D).copy(alpha = 0.18f * (1f - missAge / 280f)), radius = ringR * 1.8f, center = c)
                }
                // The ring: a bright inner line, a soft outer halo and 24 tick marks that turn slowly with
                // the song, so the orbit reads as a dial instead of a plain circle.
                drawCircle(Color.White.copy(alpha = 0.16f), radius = ringR, center = c, style = Stroke(2.dp.toPx()))
                drawCircle(accent.copy(alpha = 0.35f), radius = ringR + 5.dp.toPx(), center = c, style = Stroke(1.dp.toPx()))
                drawCircle(
                    Brush.radialGradient(0f to Color.Transparent, 0.70f to accent.copy(alpha = 0.06f), 1f to accent.copy(alpha = 0.28f), center = c, radius = ringR),
                    radius = ringR, center = c,
                )
                drawArc(Color.White.copy(alpha = 0.30f), 200f, 70f, false, Offset(c.x - ringR * 0.86f, c.y - ringR * 0.86f),
                    Size(ringR * 1.72f, ringR * 1.72f), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                val spin = (pos / 1000f) * 0.18f
                for (k in 0 until 24) {
                    val a = spin + k * (2.0 * PI / 24)
                    val near = kotlin.math.abs(((a - live.aim + PI) % (2.0 * PI)) - PI) < 0.5
                    val inner = ringR + 7.dp.toPx()
                    val outerTick = inner + if (near) 11.dp.toPx() else 7.dp.toPx()
                    drawLine(
                        if (near) ringColour.copy(alpha = 0.95f) else Color.White.copy(alpha = 0.28f),
                        Offset(c.x + (cos(a) * inner).toFloat(), c.y + (sin(a) * inner).toFloat()),
                        Offset(c.x + (cos(a) * outerTick).toFloat(), c.y + (sin(a) * outerTick).toFloat()),
                        strokeWidth = if (near) 2.6.dp.toPx() else 1.4.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                // A trail behind the shell, fading the way a shooting star does.
                for (t in 0 until 6) {
                    val back = live.aim - half * (0.10f + t * 0.16f)
                    val rr = ringR - t * 1.6.dp.toPx()
                    drawCircle(
                        Color.White.copy(alpha = 0.20f - t * 0.03f),
                        radius = (5f - t * 0.6f).dp.toPx(),
                        center = Offset(c.x + cos(back) * rr, c.y + sin(back) * rr),
                    )
                }
                // Round 9: the middle is the beat core, not a bubble -- a four-point star that swells on
                // every hit inside two turning rings, so the centre belongs to the orbit instead of
                // repeating what the bubbles look like.
                val coreR = ringR * 0.30f * (1f + 0.16f * pulse)
                val coreSpin = pos / 1000f
                drawCircle(
                    Brush.radialGradient(0f to accent.copy(alpha = 0.50f + 0.28f * pulse), 0.55f to accent.copy(alpha = 0.14f), 1f to Color.Transparent, center = c, radius = coreR * 2.5f),
                    radius = coreR * 2.5f, center = c,
                )
                drawCircle(Color.White.copy(alpha = 0.26f), radius = coreR * 1.52f, center = c, style = Stroke(1.2.dp.toPx()))
                for (k in 0 until 3) {
                    drawArc(
                        Color.White.copy(alpha = 0.55f),
                        startAngle = -coreSpin * 46f + k * 120f, sweepAngle = 46f, useCenter = false,
                        topLeft = Offset(c.x - coreR * 1.95f, c.y - coreR * 1.95f),
                        size = Size(coreR * 3.9f, coreR * 3.9f),
                        style = Stroke(2.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
                val starPath = Path()
                for (i in 0 until 8) {
                    val ang = -PI / 2 + coreSpin * 0.55 + i * PI / 4
                    val rad = if (i % 2 == 0) coreR * (1.02f + 0.22f * pulse) else coreR * 0.27f
                    val x = c.x + (cos(ang) * rad).toFloat()
                    val y = c.y + (sin(ang) * rad).toFloat()
                    if (i == 0) starPath.moveTo(x, y) else starPath.lineTo(x, y)
                }
                starPath.close()
                drawPath(starPath, Brush.radialGradient(0f to Color.White, 0.62f to ringColour, 1f to accent, center = c, radius = coreR))
                drawPath(starPath, Color.White.copy(alpha = 0.60f), style = Stroke(1.3.dp.toPx()))

                // The bubbles: from the first one still waiting to the last that is near enough to show.
                var i = minOf((live.first - 16).coerceAtLeast(0), if (live.holdActiveIdx >= 0) live.holdActiveIdx else live.first)
                var shownAhead = 0
                while (i < live.n) {
                    val ahead = live.plan.times[i] + sync - pos
                    if (ahead > approachMs) break
                    val a = live.plan.angle[i]
                    val dirX = cos(a)
                    val dirY = sin(a)
                    val onRing = Offset(c.x + dirX * ringR, c.y + dirY * ringR)
                    val speed = live.plan.speed[i]
                    val baseR = (min(w, h) * 0.052f).coerceIn(18.dp.toPx(), 30.dp.toPx()) * (if (speed) 0.78f else 1f)
                    when (live.state[i]) {
                        0 -> {
                            val q = (ahead / approachMs).coerceIn(0f, 1f)
                            val dist = ringR + (outer - ringR) * q
                            val fa = a + live.plan.swirl[i] * q * q
                            val p = Offset(c.x + cos(fa) * dist, c.y + sin(fa) * dist)
                            val r = baseR * (0.55f + 0.45f * (1f - q))
                            // Hide each whole note until it clears the HUD; its spoke is hidden with it.
                            if (p.y + r >= hudBottom) {
                                if (live.plan.bomb[i]) {
                                    val hot = if (nova) gold else Color(0xFFFF4D6D)
                                    drawLine(hot.copy(alpha = 0.25f), onRing, p, strokeWidth = 1.5.dp.toPx())
                                    val warn = (0.5f + 0.5f * sin(now / 90f))
                                    drawCircle(hot.copy(alpha = 0.55f + 0.45f * warn), radius = (7f + 4f * (1f - q)).dp.toPx(), center = onRing, style = Stroke(2.5.dp.toPx()))
                                    drawCircle(hot.copy(alpha = 0.25f), radius = r * 1.5f, center = p)
                                    for (k in 0 until 8) {
                                        val spike = k * TAU_F / 8f + now / 220f
                                        drawLine(hot, p, Offset(p.x + cos(spike) * r * 1.35f, p.y + sin(spike) * r * 1.35f), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                                    }
                                    drawCircle(Color(0xFF1A0B12), radius = r * 0.78f, center = p)
                                    drawCircle(hot, radius = r * 0.30f, center = p)
                                } else {
                                    val colour = when {
                                        live.plan.gold[i] -> gold
                                        speed -> Color(0xFF7DE7FF)
                                        else -> lerp(accent, Color.White, 0.25f)
                                    }
                                    // The spoke and its landing mark show where the next few bubbles will arrive.
                                    if (shownAhead < 4) {
                                        drawLine(colour.copy(alpha = 0.16f), onRing, p, strokeWidth = 1.5.dp.toPx())
                                        drawCircle(colour.copy(alpha = 0.30f + 0.5f * (1f - q)), radius = 4.dp.toPx() + 3.dp.toPx() * (1f - q), center = onRing)
                                        shownAhead++
                                    }
                                    val holdLen = live.plan.holds[i]
                                    if (holdLen > 0) {
                                        val tailAhead = ahead + holdLen
                                        val tq = (tailAhead / approachMs).coerceIn(0f, 1.35f)
                                        val tDist = ringR + (outer - ringR) * tq
                                        val tp = Offset(c.x + cos(a) * tDist, c.y + sin(a) * tDist)
                                        drawLine(colour.copy(alpha = 0.48f), p, tp, strokeWidth = r * 1.05f, cap = StrokeCap.Round)
                                        drawLine(Color.White.copy(alpha = 0.72f), p, tp, strokeWidth = r * 0.34f, cap = StrokeCap.Round)
                                    }
                                    if (holdLen > 0) {
                                        drawHoldMark(p, r, false, 0f, holdLen, colour, gold, now)
                                    } else {
                                        drawCircle(Brush.radialGradient(0f to colour.copy(alpha = 0.06f), 0.65f to colour.copy(alpha = 0.20f), 1f to colour.copy(alpha = 0.55f), center = p, radius = r), radius = r, center = p)
                                        drawGlassBubble(p, r, now / 1000f, i * 0.17f)
                                        drawCircle(colour.copy(alpha = 0.95f), radius = r, center = p, style = Stroke(2.5.dp.toPx()))
                                    }
                                    if (speed) {
                                        val s = r * 0.30f
                                        for (k in 0..1) {
                                            val ox = p.x + (k - 0.5f) * s * 1.1f
                                            drawLine(Color.White, Offset(ox - s * 0.5f, p.y - s), Offset(ox + s * 0.4f, p.y), strokeWidth = 2.dp.toPx())
                                            drawLine(Color.White, Offset(ox + s * 0.4f, p.y), Offset(ox - s * 0.5f, p.y + s), strokeWidth = 2.dp.toPx())
                                        }
                                    }
                                }
                            }
                        }
                        1 -> {
                            val p = (now - live.doneAt[i]) / 420f
                            // A dodged bomb (kind 0) just disappears.
                            if (p in 0f..1f && live.kind[i] > 0) {
                                drawPop(onRing, baseR, p)
                                val k = when {
                                    live.plan.gold[i] -> Color(0xFFFFE27A)
                                    live.kind[i] == 3 -> Color(0xFF6BE4FF)
                                    live.kind[i] == 2 -> Color(0xFF9CFF8A)
                                    else -> Color(0xFFFFD54F)
                                }
                                drawCircle(k.copy(alpha = 0.85f * (1f - p)), radius = baseR * (1f + 1.6f * p), center = onRing, style = Stroke(4.dp.toPx() * (1f - p) + 1f))
                                if (live.plan.gold[i]) {
                                    drawCircle(
                                        Color(0xFFFFE27A).copy(alpha = 0.78f * (1f - p)),
                                        radius = baseR * (1.1f + 3.2f * p),
                                        center = onRing,
                                        style = Stroke(3.dp.toPx() * (1f - p) + 0.8f.dp.toPx()),
                                    )
                                    val secondRing = ((p - 0.18f) / 0.82f).coerceIn(0f, 1f)
                                    if (p >= 0.18f) {
                                        drawCircle(
                                            Color.White.copy(alpha = 0.72f * (1f - secondRing)),
                                            radius = baseR * (1.1f + 2.8f * secondRing),
                                            center = onRing,
                                            style = Stroke(2.dp.toPx() * (1f - secondRing) + 0.6f.dp.toPx()),
                                        )
                                    }
                                }
                                val sparks = if (live.plan.gold[i] || live.plan.bomb[i]) 16 else 8
                                for (n in 0 until sparks) {
                                    val ang = a + n * TAU_F / sparks
                                    val d = baseR * (1f + 3.2f * p)
                                    drawCircle(k.copy(alpha = 1f - p), radius = 4.dp.toPx() * (1f - p), center = Offset(onRing.x + cos(ang) * d, onRing.y + sin(ang) * d))
                                }
                            }
                        }
                        3 -> {
                            // Currently held note: glowing ribbon shortening smoothly into the ring!
                            val holdLen = live.plan.holds[i].coerceAtLeast(1)
                            val endAhead = live.plan.times[i] + sync + holdLen - pos
                            val tq = (endAhead / approachMs).coerceIn(0f, 1.35f)
                            val tDist = ringR + (outer - ringR) * tq
                            val tp = Offset(c.x + dirX * tDist, c.y + dirY * tDist)
                            val holdCol = if (nova || live.inFlow) gold else lerp(accent, Color.White, 0.35f)
                            val holdProgress = ((pos - (live.plan.times[i] + sync)).toFloat() / holdLen).coerceIn(0f, 1f)
                            drawLine(holdCol.copy(alpha = 0.72f), onRing, tp, strokeWidth = baseR * 1.15f, cap = StrokeCap.Round)
                            drawLine(Color.White.copy(alpha = 0.90f), onRing, tp, strokeWidth = baseR * 0.38f, cap = StrokeCap.Round)
                            drawHoldMark(onRing, baseR, true, holdProgress, holdLen, holdCol, gold, now)
                        }
                        else -> {
                            val p = (now - live.doneAt[i]) / 450f
                            if (p in 0f..1f) {
                                val out = Offset(c.x + dirX * (ringR + ringR * 0.5f * p), c.y + dirY * (ringR + ringR * 0.5f * p))
                                drawCircle(Color(0xFFFF6B8B).copy(alpha = 0.4f * (1f - p)), radius = baseR * (1f - 0.3f * p), center = out, style = Stroke(3.dp.toPx()))
                            }
                        }
                    }
                    i++
                }

                // The shell: an arc of the ring that follows the finger (a glossy line over a wider glow).
                val startDeg = Math.toDegrees((live.aim - half).toDouble()).toFloat()
                val sweepDeg = Math.toDegrees((2f * half).toDouble()).toFloat()
                val topLeft = Offset(c.x - ringR, c.y - ringR)
                val box = Size(ringR * 2f, ringR * 2f)
                drawArc(accent.copy(alpha = 0.30f), startDeg, sweepDeg, false, topLeft, box, style = Stroke(18.dp.toPx(), cap = StrokeCap.Round))
                drawArc(ringColour, startDeg, sweepDeg, false, topLeft, box, style = Stroke(10.dp.toPx(), cap = StrokeCap.Round))
                drawArc(Color.White.copy(alpha = 0.75f), startDeg + sweepDeg * 0.12f, sweepDeg * 0.76f, false, topLeft + Offset(2.dp.toPx(), 2.dp.toPx()), Size(box.width - 4.dp.toPx(), box.height - 4.dp.toPx()), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                if (live.shield) {
                    drawArc(Color(0xFF5CE1E6).copy(alpha = 0.85f), startDeg - 4f, sweepDeg + 8f, false,
                        Offset(c.x - (ringR + 9.dp.toPx()), c.y - (ringR + 9.dp.toPx())),
                        Size((ringR + 9.dp.toPx()) * 2f, (ringR + 9.dp.toPx()) * 2f),
                        style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                }
                val handle = Offset(c.x + cos(live.aim) * ringR, c.y + sin(live.aim) * ringR)
                drawCircle(if (live.inFlow) gold else Color.White, radius = 5.5.dp.toPx(), center = handle)
                // Nova: a warm glass halo and a second shell; the effect reads as one deliberate power-up,
                // not a spinning rainbow ornament competing with the notes.
                if (nova) {
                    val novaPulse = 0.5f + 0.5f * sin(now / 210f)
                    val novaRadius = ringR + 20.dp.toPx() + novaPulse * 5.dp.toPx()
                    drawCircle(
                        Brush.radialGradient(
                            0f to gold.copy(alpha = 0.20f + 0.06f * novaPulse),
                            0.62f to gold.copy(alpha = 0.07f),
                            1f to Color.Transparent,
                            center = c,
                            radius = novaRadius * 1.8f,
                        ),
                        radius = novaRadius * 1.8f,
                        center = c,
                    )
                    drawArc(gold.copy(alpha = 0.92f), startDeg + 180f, sweepDeg, false, topLeft, box,
                        style = Stroke(9.dp.toPx(), cap = StrokeCap.Round))
                    // Time left: a full circle that drains clockwise from the top, orange for the last 2 s.
                    val msLeft = live.novaUntil - pos
                    val left = (msLeft.toFloat() / NOVA_MS).coerceIn(0f, 1f)
                    val timerR = ringR + 30.dp.toPx()
                    val timerColour = if (msLeft < 2000L) Color(0xFFFF8A4D) else gold
                    drawCircle(Color.White.copy(alpha = 0.12f), radius = timerR, center = c, style = Stroke(6.dp.toPx()))
                    drawArc(timerColour, -90f, 360f * left, false, Offset(c.x - timerR, c.y - timerR), Size(timerR * 2f, timerR * 2f),
                        style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
                    val tip = (-90f + 360f * left) * PI_F / 180f
                    drawCircle(Color.White, radius = 4.5.dp.toPx(), center = Offset(c.x + cos(tip) * timerR, c.y + sin(tip) * timerR))
                }
                val meterR = coreR * 2.35f
                drawArc(gold, -90f, 360f * live.meter, false, Offset(c.x - meterR, c.y - meterR), Size(meterR * 2f, meterR * 2f), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                if (live.meter >= 1f) drawCircle(gold.copy(alpha = 0.20f + 0.25f * breathing), radius = meterR, center = c)
            }
            BeatLyricsStrip(forceVisible = true)
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                FilledIconButton(colors = IconButtonDefaults.filledIconButtonColors(containerColor = accent), onClick = { finish(true) }) {
                    Icon(AppIcons.Close, contentDescription = "Finish and show result", tint = Color.White)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val cue = when {
                        playback.positionMs() < live.novaUntil -> "NOVA \u00D72"
                        live.holdActiveIdx >= 0 -> "HOLD · KEEP AIMING"
                        live.meter >= 1f -> "TAP THE STAR!"
                        else -> null
                    }
                    Text(cue ?: "BUBBLES ORBIT", color = if (cue != null) Color(0xFFFFE27A) else accent, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                    if (settings.beatShowJudgement && live.lastKind >= 0 && SystemClock.uptimeMillis() - live.lastAt < 850L) {
                        val judgement = when (live.lastKind) { 3 -> "300"; 2 -> "100"; 1 -> "50"; else -> "MISS" }
                        val judgementColor = when (live.lastKind) { 3 -> Color(0xFF6BE4FF); 2 -> Color(0xFF9CFF8A); 1 -> Color(0xFFFFD54F); else -> Color(0xFFFF6B8B) }
                        Text(judgement, color = judgementColor, fontSize = 15.sp, fontWeight = FontWeight.Black)
                    }
                }
                FilledIconButton(colors = IconButtonDefaults.filledIconButtonColors(containerColor = accent), onClick = { paused = true; playback.pause() }) {
                    Icon(AppIcons.Pause, contentDescription = "Pause", tint = Color.White)
                }
            }
            if (settings.beatShowHud) {
                MinigameMetricStrip(
                    score = live.score,
                    combo = live.combo,
                    accuracy = live.accuracy,
                    misses = live.misses,
                    accent = accent,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 58.dp, start = 12.dp, end = 12.dp),
                )
            }
            if (paused) {
                GameMenuCard(
                    title = stringResource(R.string.game_name_orbit),
                    intro = false,
                    onStart = { paused = false; playback.play() },
                    onRestart = { startRun() },
                    onQuit = { finish(true) },
                    running = live.rules,
                )
            }
            BackHandler(enabled = paused) { finish(true) }
            BackHandler(enabled = !paused) { paused = true; playback.pause() }
        } else {
            val done = result
            if (done != null) {
                CascadeResultCard(done, accent, onAgain = { result = null; phase = 0 }, onClose = onBack)
            } else {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.game_too_short), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    GameButton("Back", false, accent, onBack)
                }
            }
            BackHandler(onBack = onBack)
        }
    }
}
