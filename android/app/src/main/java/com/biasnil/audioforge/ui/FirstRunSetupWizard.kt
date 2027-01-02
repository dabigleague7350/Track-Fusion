package com.biasnil.audioforge.ui
import android.view.HapticFeedbackConstants
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.lerp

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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.biasnil.audioforge.ui.theme.isDark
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

@Composable
private fun SetupThemeBackdrop(settings: AppSettings, tint: Color?) {
    val light = !isDark(settings.appearance)
    val veil = Color.Transparent
    when {
        settings.ecoLook -> EcoMeadowBackground(light = light, veil = veil, tint = tint)
        settings.aquaLook -> AquaBackground(light = light, veil = veil, tint = tint)
        settings.frutigerAero && settings.extraLook == 1 -> AuroraBackground(light = light, veil = veil, tint = tint)
        settings.frutigerAero && settings.extraLook == 2 -> MetroBackground(light = light, veil = veil, tint = tint)
        settings.frutigerAero && settings.extraLook == 3 -> DarkAeroBackground(light = light, veil = veil, tint = tint)
        settings.frutigerAero && settings.extraLook == 4 -> TechnozenBackground(light = light, veil = veil, tint = tint)
        settings.frutigerAero && settings.extraLook == 6 -> CosmosBackground(light = light, veil = veil, tint = tint)
        settings.frutigerAero && settings.extraLook == 7 -> SynthwaveBackground(light = light, veil = veil, tint = tint)
        settings.frutigerAero && settings.extraLook == 8 -> KoiPondBackground(light = light, tint = tint)
        settings.frutigerAero && settings.extraLook == 9 -> LanternNightBackground(light = light, tint = tint)
        settings.frutigerAero && settings.extraLook == 10 -> SnowCabinBackground(light = light, tint = tint)
        settings.frutigerAero && settings.extraLook == 11 -> AntFarmBackground(light = light, tint = tint)
        settings.frutigerAero && settings.extraLook == 12 -> MicroscopeBackground(light = light, tint = tint)
        settings.frutigerAero -> AeroGlassBackground(light = light, veil = veil, tint = tint)
        else -> ClassicVinylBackground(light = light, veil = veil, tint = tint)
    }
}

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
    val view = LocalView.current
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
    val bubbleSkin = when {
        draft.ecoLook -> 5
        draft.aquaLook -> 6
        !draft.frutigerAero -> 7
        draft.extraLook == 6 -> 1
        draft.extraLook == 7 -> 3
        draft.extraLook == 8 -> 6
        draft.extraLook == 9 -> 1
        draft.extraLook == 10 -> 3
        draft.extraLook == 11 -> 5
        draft.extraLook == 12 -> 6
        draft.extraLook > 0 -> draft.extraLook
        else -> 0
    }
    SideEffect {
        AeroBubbles.bubbleLook = draft.bubbleLook
        AeroBubbles.skin = bubbleSkin
    }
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
    LaunchedEffect(Unit) {
        AeroSounds.play(AeroSounds.Kind.PageOpen)
    }

    CompositionLocalProvider(
        LocalContext provides localizedPair.first,
        LocalConfiguration provides localizedPair.second,
    ) {
        Box(
            Modifier.fillMaxSize().bubbleTaps(enabled = draft.aquaLook && draft.bubbleLook > 0),
        ) {
            SetupThemeBackdrop(draft, if (draft.skyTint) accent else null)
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.34f),
                                Color.Black.copy(alpha = 0.18f),
                                Color.Black.copy(alpha = 0.38f),
                            ),
                        ),
                    ),
            )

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
                        val stretch by androidx.compose.animation.core.animateFloatAsState(
                            if (active) 2.2f else 1f,
                            androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 300f),
                            label = "step",
                        )
                        Box(
                            Modifier
                                .height(5.dp)
                                .weight(stretch)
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
                        val bounce = androidx.compose.animation.core.spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = 0.75f, stiffness = 260f)
                        (slideInHorizontally(bounce) { if (forward) it / 2 else -it / 2 } + fadeIn(tween(220)) +
                            androidx.compose.animation.scaleIn(tween(320), initialScale = 0.9f)) togetherWith
                            (slideOutHorizontally(tween(220)) { if (forward) -it / 3 else it / 3 } + fadeOut(tween(160)) +
                                androidx.compose.animation.scaleOut(tween(220), targetScale = 0.9f))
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
                                Box(Modifier.popIn(0), contentAlignment = Alignment.Center) {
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
                                            .squish()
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
                                    modifier = Modifier.popIn(2),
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
                                    featureActions.forEachIndexed { n, (icon, lbl, targetStep) ->
                                        Row(
                                            Modifier
                                                .popIn(3 + n)
                                                .squish()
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
                                    .popIn(0)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(Color.White.copy(alpha = 0.09f))
                                    .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(24.dp))
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(
                                        Modifier.size(46.dp).popIn(5).finishBurst(accent).clip(CircleShape).background(accent.copy(alpha = 0.25f)),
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
                                Text(heading, Modifier.popIn(0), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black)
                                opts.forEachIndexed { n, opt ->
                                    val now = opt.read(draft)
                                    fun choose(i: Int) {
                                        picks = picks + (all.indexOf(opt) to i)
                                    }
                                    if (opt.choices === SWITCH) {
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .popIn(n + 1)
                                                .squish()
                                                .clip(RoundedCornerShape(18.dp))
                                                .background(Color.White.copy(alpha = 0.09f))
                                                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                                                .clickable {
                                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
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
                                        Column(Modifier.popIn(n + 1), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        modifier = Modifier.squish(),
                        onClick = {
                            view.performHapticFeedback(
                                if (page < last) HapticFeedbackConstants.CLOCK_TICK else HapticFeedbackConstants.LONG_PRESS,
                            )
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
    val view = LocalView.current
    Text(
        label,
        Modifier
            .squish(selected)
            .clip(RoundedCornerShape(50))
            .background(if (selected) accent else Color.White.copy(alpha = 0.11f))
            .border(1.dp, if (selected) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
            .clickable {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onClick()
            }
            .padding(horizontal = 15.dp, vertical = 10.dp),
        color = if (selected) Color(0xFF061526) else Color.White,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
    )
}
