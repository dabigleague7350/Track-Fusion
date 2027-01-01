package com.biasnil.audioforge.ui
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlin.math.hypot
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap

import android.content.res.Configuration
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.biasnil.audioforge.R
import com.biasnil.audioforge.AppLanguage
import com.biasnil.audioforge.data.AppSettings
import com.biasnil.audioforge.data.Appearance
import com.biasnil.audioforge.data.ColourStyle
import java.util.Locale

private class Opt(
    val title: String,
    val choices: List<String>,
    val read: AppSettings.() -> Int,
    val write: AppSettings.(Int) -> AppSettings,
)

private val SWITCH = listOf("Off", "On")
private val ACCENTS = listOf(0xFF2FD3E6, 0xFF3AA0FF, 0xFFB07CFF, 0xFFE8368F, 0xFFFF9A3D, 0xFF8DE04B).map { it.toInt() }
private val LOOKS = listOf("Classic" to (0 to 0)) + THEME_PACKS.map { it.name to (it.look to it.extraLook) }

private fun flag(title: String, read: AppSettings.() -> Boolean, write: AppSettings.(Boolean) -> AppSettings) =
    Opt(title, SWITCH, { if (read()) 1 else 0 }) { write(it == 1) }

private val PAGES: List<Pair<String, List<Opt>>> = listOf(
    "Style" to listOf(
        Opt("Theme pack", THEME_PACKS.map { it.name }, {
            THEME_PACKS.indexOfFirst {
                frutigerAero == (it.look == 1) && aquaLook == (it.look == 2) && ecoLook == (it.look == 3) && extraLook == it.extraLook
            }
        }) {
            val p = THEME_PACKS[it]
            copy(
                colourStyle = ColourStyle.Custom,
                accentColor = p.accent,
                pureBlack = p.pureBlack,
                frutigerAero = p.look == 1,
                aquaLook = p.look == 2,
                ecoLook = p.look == 3,
                extraLook = p.extraLook,
            )
        },
        Opt("Appearance", listOf("System", "Light", "Dark", "Day cycle"), { appearance.ordinal }) {
            TimeOfDayState.selectedMode = 0
            copy(appearance = Appearance.entries[it], timeOfDayMode = 0)
        },
        Opt("Look", LOOKS.map { it.first }, {
            val look = if (ecoLook) 3 else if (aquaLook) 2 else if (frutigerAero) 1 else 0
            LOOKS.indexOfFirst { it.second.first == look && (look != 1 || it.second.second == extraLook) }
        }) {
            val (look, extra) = LOOKS[it].second
            copy(frutigerAero = look == 1, aquaLook = look == 2, ecoLook = look == 3, extraLook = extra)
        },
        Opt("Accent", listOf("Teal", "Blue", "Purple", "Pink", "Orange", "Green"), {
            if (colourStyle == ColourStyle.Custom) ACCENTS.indexOf(accentColor) else -1
        }) { copy(colourStyle = ColourStyle.Custom, accentColor = ACCENTS[it]) },
        flag("Pure black", { pureBlack }) { copy(pureBlack = it) },
        flag("Cover colours", { coverColours }) { copy(coverColours = it) },
        Opt("Bubbles", listOf("Off", "Calm", "Classic"), { bubbleLook }) { copy(bubbleLook = it) },
    ),
    "Player" to listOf(
        Opt("Song rows", listOf("Compact", "Comfortable", "Large"), { rowSize }) { copy(rowSize = it) },
        flag("Track numbers", { showTrackNumbers }) { copy(showTrackNumbers = it) },
        flag("Waveform seek bar", { waveformSeekBar }) { copy(waveformSeekBar = it) },
        flag("Video wallpapers", { videoWallpaperEnabled }) { copy(videoWallpaperEnabled = it) },
        flag("Clear mode button", { cleanScreenButton }) { copy(cleanScreenButton = it) },
        flag("Interface sounds", { uiSounds }) { copy(uiSounds = it) },
        flag("Mute SFX on music", { uiSoundsMuteWhilePlaying }) { copy(uiSoundsMuteWhilePlaying = it) },
    ),
    "Audio" to listOf(
        flag("Auto DJ", { autoDj }) { copy(autoDj = it) },
        flag("ReplayGain", { replayGainEnabled }) { copy(replayGainEnabled = it) },
        flag("Skip silence", { skipSilenceSongs }) { copy(skipSilenceSongs = it) },
        flag("Loudness boost", { loudnessEnabled }) { copy(loudnessEnabled = it) },
        flag("Limiter", { limiterEnabled }) { copy(limiterEnabled = it) },
        flag("Mono audio", { monoAudio }) { copy(monoAudio = it) },
        flag("Slowed + reverb", { slowedReverb }) { copy(slowedReverb = it) },
    ),
    "Library" to listOf(
        flag("Phone music", { includePhoneLibrary }) { copy(includePhoneLibrary = it) },
        Opt("Game difficulty", listOf("Easy", "Normal", "Hard", "Extreme"), { beatDifficulty }) { copy(beatDifficulty = it) },
        flag("Hit labels", { beatShowJudgement }) { copy(beatShowJudgement = it) },
    ),
)

/**
 * Redesigned startup wizard: sleek animated hero entry, live accent & language preview,
 * 10-phase Time of Day selection, no crossfade, full SFX feedback, and focused setup copy.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FirstRunSetupWizard(
    initialLanguage: String?,
    initial: AppSettings,
    onComplete: (String?, (AppSettings) -> AppSettings) -> Unit,
) {
    val baseContext = LocalContext.current
    val baseConfig = LocalConfiguration.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    var language by rememberSaveable { mutableStateOf(initialLanguage ?: "system") }
    var picks by rememberSaveable { mutableStateOf(listOf<Pair<Int, Int>>()) }
    val all = remember { PAGES.flatMap { it.second } }
    fun withPicks(base: AppSettings) = picks.fold(base) { s, (o, i) -> all[o].write(s, i) }
    fun setOpt(label: String, value: Int) {
        val idx = all.indexOfFirst { it.title == label }
        if (idx >= 0) picks = picks.filterNot { it.first == idx } + (idx to value)
    }
    val draft = withPicks(initial)
    val accent = Color(draft.accentColor)
    val dayPhase = currentDayPhase()
    val daySpec = dayPhaseSpec(dayPhase)
    val bubblePal = dayBubblePalette(dayPhase)
    // Match the chosen background theme's signature tint so intro bubbles & sky always agree.
    val themeTint = when {
        draft.ecoLook -> Color(0xFF72D648)
        draft.aquaLook -> Color(0xFF2CD3D9)
        draft.frutigerAero && draft.extraLook == 1 -> Color(0xFF4FD6C8) // Aurora
        draft.frutigerAero && draft.extraLook == 2 -> Color(0xFFE8368F) // Metro
        draft.frutigerAero && draft.extraLook == 3 -> Color(0xFF38D6FF) // Dark Aero
        draft.frutigerAero && draft.extraLook == 4 -> Color(0xFF9DE639) // Technozen
        draft.frutigerAero && draft.extraLook == 6 -> Color(0xFFB07CFF) // Cosmos
        draft.frutigerAero && draft.extraLook == 7 -> Color(0xFFFF3D9A) // Synthwave
        draft.frutigerAero && draft.extraLook == 8 -> Color(0xFFFF7A45) // Koi Pond
        draft.frutigerAero && draft.extraLook == 9 -> Color(0xFFFFA23A) // Lanterns
        draft.frutigerAero && draft.extraLook == 10 -> Color(0xFF7FB2FF) // Snow Cabin
        draft.frutigerAero && draft.extraLook == 11 -> Color(0xFFE8A33D) // Ant Farm
        draft.frutigerAero && draft.extraLook == 12 -> Color(0xFF2FAE8F) // Microscope
        draft.frutigerAero -> Color(0xFF5FD9F0)                         // Aero
        else -> accent
    }
    val bubbleBody = lerp(lerp(themeTint, accent, 0.32f), bubblePal.tint, bubblePal.blend.coerceIn(0.45f, 0.78f))
    val bubbleRim = lerp(lerp(themeTint, accent, 0.25f), bubblePal.rim, bubblePal.blend.coerceIn(0.48f, 0.80f))
    val bubbleLine = lerp(daySpec.skyTop, bubblePal.line, 0.55f)
    val last = PAGES.size + 2 // 0 hero, 1 language, 2..5 steps, 6 done

    val localizedPair = remember(language, baseContext, baseConfig) {
        if (language == "system") {
            baseContext to baseConfig
        } else {
            val locale = Locale.forLanguageTag(language)
            val cfg = Configuration(baseConfig).apply { setLocale(locale) }
            baseContext.createConfigurationContext(cfg) to cfg
        }
    }

    val pulse = rememberInfiniteTransition(label = "heroOrb")
    val glow by pulse.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "heroGlow",
    )
    val drift by pulse.animateFloat(
        initialValue = 0f,
        targetValue = 6.2831855f,
        animationSpec = infiniteRepeatable(tween(18000, easing = LinearEasing), RepeatMode.Restart),
        label = "introBubbleDrift",
    )

    // 0 = whole, 0..1 = bursting, 1..2 = growing back.
    val pops = remember { List(9) { Animatable(0f) } }
    val bubbleHits = remember { Array(9) { FloatArray(3) } } // x, y, radius as last drawn
    val popScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        AeroSounds.play(AeroSounds.Kind.PageOpen)
    }

    CompositionLocalProvider(
        LocalContext provides localizedPair.first,
        LocalConfiguration provides localizedPair.second,
    ) {
        // Deepened atmospheric sky gradient synced to Day/Night phase + chosen theme tint (keeps white text crisp).
        val bgTop = lerp(daySpec.skyTop, Color(0xFF061121), if (daySpec.isNight) 0.22f else 0.42f)
        val bgMid = lerp(lerp(daySpec.skyMid, themeTint, 0.18f), Color(0xFF081B31), if (daySpec.isNight) 0.26f else 0.48f)
        val bgHor = lerp(lerp(daySpec.skyHorizon, accent, 0.14f), Color(0xFF0A1D33), if (daySpec.isNight) 0.34f else 0.56f)
        val bgBot = lerp(daySpec.mistColor, Color(0xFF050C18), 0.55f)
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(listOf(bgTop, bgMid, bgHor, bgBot)),
                )
                // Buttons and switches consume their own taps, so only free taps reach the bubbles.
                .pointerInput(Unit) {
                    detectTapGestures { tap ->
                        val i = bubbleHits.indexOfLast { hypot(tap.x - it[0], tap.y - it[1]) <= it[2] * 1.15f }
                        if (i >= 0 && !pops[i].isRunning) {
                            AeroSounds.playPop(false)
                            popScope.launch {
                                pops[i].animateTo(1f, tween(380, easing = LinearEasing))
                                delay(1200)
                                pops[i].animateTo(2f, tween(600))
                                pops[i].snapTo(0f)
                            }
                        }
                    }
                },
        ) {
            // Volumetric sun/moon halo + floating intro bubbles synced with Day/Night, theme, and accent.
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val haloCenter = Offset(w * daySpec.sunX, h * daySpec.sunY)
                val sunR = w * 0.72f * glow
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            daySpec.sunColor.copy(alpha = 0.28f),
                            daySpec.rayColor.copy(alpha = 0.12f),
                            Color.Transparent,
                        ),
                        center = haloCenter,
                        radius = sunR,
                    ),
                    radius = sunR,
                    center = haloCenter,
                )
                val orbGlowC = Offset(w * 0.5f, h * (if (page == 0) 0.28f else 0.12f))
                val orbGlowR = w * 0.62f * glow
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(lerp(accent, bubbleRim, 0.42f).copy(alpha = 0.30f), bubbleBody.copy(alpha = 0.08f), Color.Transparent),
                        center = orbGlowC,
                        radius = orbGlowR,
                    ),
                    radius = orbGlowR,
                    center = orbGlowC,
                )
                // 9 glossy glass bubbles synced to the active sky phase, theme tint & accent colour.
                val seeds = listOf(
                    Triple(0.14f, 0.18f, 0.085f),
                    Triple(0.84f, 0.15f, 0.105f),
                    Triple(0.76f, 0.42f, 0.068f),
                    Triple(0.18f, 0.52f, 0.072f),
                    Triple(0.88f, 0.72f, 0.095f),
                    Triple(0.12f, 0.80f, 0.110f),
                    Triple(0.52f, 0.88f, 0.060f),
                    Triple(0.32f, 0.12f, 0.048f),
                    Triple(0.66f, 0.68f, 0.052f),
                )
                seeds.forEachIndexed { i, (bx, by, br) ->
                    val phaseOff = i * 0.83f
                    val full = minOf(w, h) * br
                    val p = pops[i].value
                    val r = (full * if (p > 1f) p - 1f else 1f).coerceAtLeast(1f)
                    val cx = w * bx + sin(drift + phaseOff) * full * 0.38f
                    val cy = h * by + cos(drift * (if (i % 2 == 0) 1f else 2f) + phaseOff) * full * 0.45f
                    val c = Offset(cx, cy)
                    bubbleHits[i][0] = cx
                    bubbleHits[i][1] = cy
                    bubbleHits[i][2] = if (p == 0f) full else 0f
                    if (p > 0f && p <= 1f) {
                        drawPop(c, full, p)
                        return@forEachIndexed
                    }
                    // Ambient outer aura matching day/night rim
                    drawCircle(
                        Brush.radialGradient(
                            listOf(bubbleRim.copy(alpha = 0.18f), Color.Transparent),
                            center = c,
                            radius = r * 1.55f,
                        ),
                        radius = r * 1.55f,
                        center = c,
                    )
                    // Glass sphere body
                    drawCircle(
                        Brush.radialGradient(
                            0f to bubbleBody.copy(alpha = 0.06f),
                            0.65f to bubbleBody.copy(alpha = 0.24f),
                            0.92f to lerp(Color.White, bubbleRim, 0.35f).copy(alpha = 0.42f),
                            1f to bubbleRim.copy(alpha = 0.58f),
                            center = c,
                            radius = r,
                        ),
                        radius = r,
                        center = c,
                    )
                    // Iridescent soap film
                    drawCircle(
                        Brush.sweepGradient(
                            listOf(Color(0xFFFF7AD9), Color(0xFF6EE7FF), Color(0xFFFFF08A), Color(0xFFB79CFF), Color(0xFFFF7AD9)),
                            center = c,
                        ),
                        radius = r * 0.92f,
                        center = c,
                        alpha = 0.45f,
                        style = Stroke(r * 0.10f),
                    )
                    // Outer contour & crisp Fresnel rim
                    drawCircle(bubbleLine.copy(alpha = 0.22f), radius = r + 1.dp.toPx(), center = c, style = Stroke(1.dp.toPx()))
                    drawCircle(lerp(Color.White, bubbleRim, 0.45f).copy(alpha = 0.62f), radius = r, center = c, style = Stroke(1.2.dp.toPx()))
                    // Internal caustic light opposite the sun/moon
                    val causticPos = Offset(cx + (0.5f - daySpec.sunX) * r * 0.55f, cy + r * 0.34f)
                    drawCircle(
                        Brush.radialGradient(
                            listOf(daySpec.sunColor.copy(alpha = 0.34f), Color.Transparent),
                            center = causticPos,
                            radius = r * 0.52f,
                        ),
                        radius = r * 0.52f,
                        center = causticPos,
                    )
                    // Top-left glossy specular highlight arc
                    drawArc(
                        Color.White.copy(alpha = 0.85f),
                        startAngle = 198f,
                        sweepAngle = 56f,
                        useCenter = false,
                        topLeft = Offset(cx - r * 0.72f, cy - r * 0.72f),
                        size = androidx.compose.ui.geometry.Size(r * 1.44f, r * 1.44f),
                        style = Stroke((r * 0.09f).coerceAtLeast(1.2.dp.toPx()), cap = StrokeCap.Round),
                    )
                    drawCircle(
                        Color.White.copy(alpha = 0.90f),
                        radius = (r * 0.08f).coerceAtLeast(1.5.dp.toPx()),
                        center = Offset(cx - r * 0.36f, cy - r * 0.42f),
                    )
                }
            }

            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Step bar
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(last + 1) { idx ->
                        val active = idx == page
                        val done = idx < page
                        Box(
                            Modifier
                                .height(5.dp)
                                .weight(if (active) 2.2f else 1f)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        active -> accent
                                        done -> accent.copy(alpha = 0.55f)
                                        else -> Color.White.copy(alpha = 0.18f)
                                    },
                                ),
                        )
                    }
                }

                val scroll = rememberScrollState()
                LaunchedEffect(page) { scroll.scrollTo(0) }

                AnimatedContent(
                    targetState = page,
                    transitionSpec = {
                        val forward = targetState > initialState
                        (slideInHorizontally(tween(240)) { if (forward) it / 4 else -it / 4 } + fadeIn(tween(200))) togetherWith
                            (slideOutHorizontally(tween(180)) { if (forward) -it / 5 else it / 5 } + fadeOut(tween(140)))
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    label = "wizardStep",
                ) { currentPage ->
                    when (currentPage) {
                        0 -> {
                            var previewIdx by remember { mutableIntStateOf(0) }
                            val featureActions = listOf(
                                Triple(AppIcons.Palette, "Themes", 2),
                                Triple(AppIcons.Movie, "Wallpapers", 3),
                                Triple(AppIcons.Waveform, "Sound Studio", 4),
                                Triple(AppIcons.Gamepad, "Rhythm", 4),
                                Triple(AppIcons.Moon, "Day cycle", 2),
                            )
                            Column(
                                Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                // Interactive concentric Aero glass orb: tapping plays sound & cycles accent preview!
                                Box(contentAlignment = Alignment.Center) {
                                    Box(
                                        Modifier
                                            .size(172.dp)
                                            .graphicsLayer {
                                                scaleX = glow * 1.05f
                                                scaleY = glow * 1.05f
                                            }
                                            .clip(CircleShape)
                                            .border(1.6.dp, bubbleRim.copy(alpha = 0.46f), CircleShape),
                                    )
                                    Box(
                                        Modifier
                                            .size(144.dp)
                                            .graphicsLayer {
                                                scaleX = 0.96f + (glow - 0.85f) * 0.35f
                                                scaleY = 0.96f + (glow - 0.85f) * 0.35f
                                            }
                                            .clip(CircleShape)
                                            .border(1.5.dp, lerp(Color.White, bubbleBody, 0.45f).copy(alpha = 0.48f), CircleShape),
                                    )
                                    Box(
                                        Modifier
                                            .size(116.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.radialGradient(
                                                    listOf(
                                                        lerp(daySpec.sunColor, Color.White, 0.35f),
                                                        lerp(accent, bubbleRim, 0.42f).copy(alpha = 0.86f),
                                                        lerp(daySpec.skyTop, themeTint, 0.25f),
                                                    ),
                                                ),
                                            )
                                            .border(2.dp, Color.White.copy(alpha = 0.72f), CircleShape)
                                            .clickable {
                                                val nextDay = (TimeOfDayState.selectedMode % DAY_PHASE_COUNT) + 1
                                                TimeOfDayState.dayCycleActive = true
                                                TimeOfDayState.selectedMode = nextDay
                                                AeroSounds.playDayShift(nextDay)
                                                previewIdx = (previewIdx + 1) % ACCENTS.size
                                                setOpt("Accent", previewIdx)
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(AppIcons.Play, contentDescription = null, tint = Color.White, modifier = Modifier.size(50.dp))
                                    }
                                }
                                Spacer(Modifier.height(22.dp))
                                Text(
                                    "Track Fusion",
                                    color = Color.White,
                                    fontSize = 38.sp,
                                    fontWeight = FontWeight.Black,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    dayPhaseSpec(currentDayPhase()).name,
                                    color = Color.White.copy(alpha = 0.68f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Spacer(Modifier.height(22.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                                ) {
                                    featureActions.forEach { (icon, lbl, targetStep) ->
                                        Row(
                                            Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(
                                                    Brush.horizontalGradient(
                                                        listOf(accent.copy(alpha = 0.24f), Color.White.copy(alpha = 0.10f)),
                                                    ),
                                                )
                                                .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(50))
                                                .clickable {
                                                    if (lbl == "Day cycle") {
                                                        val nextPhase = (TimeOfDayState.selectedMode % DAY_PHASE_COUNT) + 1
                                                        TimeOfDayState.dayCycleActive = true
                                                        TimeOfDayState.selectedMode = nextPhase
                                                        AeroSounds.playDayShift(nextPhase)
                                                        setOpt("Appearance", Appearance.DayCycle.ordinal)
                                                    } else {
                                                        AeroSounds.play(AeroSounds.Kind.PageOpen)
                                                        page = targetStep.coerceIn(0, last)
                                                    }
                                                }
                                                .padding(horizontal = 15.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                            Text(lbl, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        1 -> Column(
                            Modifier.fillMaxSize().verticalScroll(scroll),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Text(stringResource(R.string.settings_language), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                (listOf("system") + AppLanguage.TAGS).forEach { tag ->
                                    SetupChip(
                                        label = if (tag == "system") stringResource(R.string.setup_system_default) else AppLanguage.nativeName(tag),
                                        selected = language == tag,
                                        accent = accent,
                                    ) {
                                        AeroSounds.playCounter(AppLanguage.TAGS.indexOf(tag).coerceAtLeast(0), AppLanguage.TAGS.size)
                                        language = tag
                                    }
                                }
                            }
                        }

                        last -> Column(
                            Modifier.fillMaxSize().verticalScroll(scroll),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Text(stringResource(R.string.setup_ready), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black)
                            val chosen = picks.toMap()
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(Color.White.copy(alpha = 0.09f))
                                    .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(24.dp))
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(
                                        Modifier.size(46.dp).clip(CircleShape).background(accent.copy(alpha = 0.25f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(AppIcons.Check, contentDescription = null, tint = accent, modifier = Modifier.size(26.dp))
                                    }
                                    Column {
                                        Text(
                                            if (language == "system") stringResource(R.string.setup_system_default) else AppLanguage.nativeName(language),
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                        )
                                        Text(
                                            listOf("System", "Light", "Dark", "Day cycle")[draft.appearance.ordinal.coerceIn(0, 3)],
                                            color = accent,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                        )
                                    }
                                }
                                chosen.forEach { (o, i) ->
                                    Text(
                                        "${all[o].title}: ${all[o].choices[i]}",
                                        color = Color.White.copy(alpha = 0.82f),
                                        fontSize = 13.sp,
                                    )
                                }
                            }
                        }

                        else -> {
                            val (heading, opts) = PAGES[currentPage - 2]
                            Column(
                                Modifier.fillMaxSize().verticalScroll(scroll),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(heading, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black)
                                opts.forEach { opt ->
                                    val now = opt.read(draft)
                                    fun choose(i: Int) {
                                        picks = picks + (all.indexOf(opt) to i)
                                    }
                                    if (opt.choices === SWITCH) {
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(18.dp))
                                                .background(Color.White.copy(alpha = 0.09f))
                                                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                                                .clickable {
                                                    AeroSounds.playToggle(now != 1)
                                                    choose(if (now == 1) 0 else 1)
                                                }
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(opt.title, Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                            Switch(checked = now == 1, onCheckedChange = { choose(if (it) 1 else 0) })
                                        }
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(opt.title, color = Color.White.copy(alpha = 0.90f), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                opt.choices.forEachIndexed { i, label ->
                                                    SetupChip(label = label, selected = i == now, accent = accent) {
                                                        AeroSounds.play(AeroSounds.Kind.Tap)
                                                        choose(i)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (page > 0) {
                        TextButton(onClick = { AeroSounds.play(AeroSounds.Kind.PageClose); page-- }) {
                            Text(stringResource(R.string.setup_back), color = Color.White.copy(alpha = 0.88f))
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (page < last) {
                        TextButton(onClick = { AeroSounds.play(AeroSounds.Kind.PageOpen); page = last }) {
                            Text("Skip", color = Color.White.copy(alpha = 0.72f))
                        }
                    }
                    Button(
                        onClick = {
                            if (page < last) {
                                AeroSounds.play(AeroSounds.Kind.PageOpen)
                                page++
                            } else {
                                AeroSounds.playSuccess()
                                onComplete(language.takeUnless { it == "system" }) { base -> withPicks(base) }
                            }
                        },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF061526)),
                    ) {
                        Text(
                            when (page) {
                                0 -> "Start"
                                last -> stringResource(R.string.setup_start_listening)
                                else -> stringResource(R.string.setup_next)
                            },
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupChip(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    Text(
        label,
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) accent else Color.White.copy(alpha = 0.11f))
            .border(1.dp, if (selected) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 10.dp),
        color = if (selected) Color(0xFF061526) else Color.White,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
    )
}
