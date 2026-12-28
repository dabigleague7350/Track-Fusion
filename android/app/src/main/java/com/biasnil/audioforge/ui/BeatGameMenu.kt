package com.biasnil.audioforge.ui

import androidx.compose.ui.layout.layout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.biasnil.audioforge.R

/** What Bubbles Beat is showing on top of the game. */
internal object BubbleGameMenu {
    var intro by mutableStateOf(false)
    var paused by mutableStateOf(false)
}

/** The intro menu (settings, Start), the pause button and the pause menu. */
@Composable
fun BeatGameMenu() {
    if (!(UiReveal.cleanScreen && BeatBubbles.gameEnabled)) return
    val container = LocalAppContainer.current
    val playback = container.playback
    val settings by container.store.settings.collectAsStateWithLifecycle()
    val playing by remember { playback.state.map { it.isPlaying }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(initialValue = false)
    DisposableEffect(Unit) { onDispose { BubbleGameMenu.intro = false; BubbleGameMenu.paused = false } }
    // The song must not run behind the intro; playing it from elsewhere while paused just resumes.
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        if (BubbleGameMenu.intro) {
            playback.pause()
            playback.seekTo(0L)
        } else {
            BubbleGameMenu.paused = false
        }
    }
    fun pause() { BubbleGameMenu.paused = true; playback.pause() }
    fun resume() { BubbleGameMenu.paused = false; playback.play() }
    fun quit() {
        playback.pause()
        BeatBubbles.endSession(showCard = true)
        BeatBubbles.gameEnabled = false
        UiReveal.cleanScreen = false
        BubbleGameMenu.intro = false
        BubbleGameMenu.paused = false
    }
    fun start(fromBeginning: Boolean) {
        BeatBubbles.lockRules(RunRules(settings.beatDifficulty, settings.beatTuneFocus, settings.beatDensity))
        BubbleGameMenu.intro = false
        BubbleGameMenu.paused = false
        if (fromBeginning) playback.seekTo(0L)
        playback.play()
    }
    val intro = BubbleGameMenu.intro
    val paused = BubbleGameMenu.paused

    if (intro || paused) BackHandler { quit() }
    if (!intro && !paused) {
        BackHandler { pause() }
        Box(Modifier.fillMaxSize().statusBarsPadding().padding(12.dp)) {
            FilledIconButton(
                onClick = { quit() },
                modifier = Modifier.align(Alignment.TopStart),
            ) { Icon(AppIcons.Close, contentDescription = stringResource(R.string.game_quit)) }
            FilledIconButton(onClick = { pause() }, modifier = Modifier.align(Alignment.TopEnd)) {
                Icon(AppIcons.Pause, contentDescription = stringResource(R.string.game_paused))
            }
        }
        return
    }
    GameMenuCard(
        title = stringResource(R.string.game_name_beat),
        intro = intro,
        onStart = { if (intro) start(true) else resume() },
        onRestart = {
            BeatBubbles.endSession(showCard = false)
            BeatBubbles.startSession(playback.state.value.current?.title.orEmpty())
            start(true)
        },
        onQuit = { quit() },
        running = BeatBubbles.rules.takeIf { !intro },
    )
}

/** The intro / pause card all the bubble games share. [running] is the paused run's rules (null before a run). */
@Composable
internal fun GameMenuCard(
    title: String,
    intro: Boolean,
    onStart: () -> Unit,
    onRestart: () -> Unit,
    onQuit: () -> Unit,
    about: String = "",
    running: RunRules? = null,
) {
    val container = LocalAppContainer.current
    val settings by container.store.settings.collectAsStateWithLifecycle()
    val menuCtx = LocalContext.current
    LaunchedEffect(Unit) { GameOptions.ensureLoaded(menuCtx) }
    var tab by remember { mutableStateOf(0) }
    val accent = Color(0xFF167CF1)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
            .systemBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = Color(0xFF071528).copy(alpha = 0.97f),
            contentColor = Color.White,
            modifier = Modifier
                .padding(horizontal = 18.dp, vertical = 20.dp)
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .heightIn(max = 610.dp),
        ) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 10.dp, top = 14.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (intro) title else stringResource(R.string.game_paused),
                            color = Color.White,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                        )
                        if (running != null && running != RunRules(settings.beatDifficulty, settings.beatTuneFocus, settings.beatDensity)) {
                            Text(
                                stringResource(R.string.game_run_keeps_rules, GameOptions.difficultyLabels()[running.difficulty.coerceIn(0, 3)]),
                                color = Color(0xFFFFE27A),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                    TextButton(onClick = { FeatureGuideState.show() }) {
                        Text("? Guide", color = Color(0xFF7AE8FF), fontWeight = FontWeight.Bold)
                    }
                }

                // Compact 2-tab switch: Play | Extras
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf("Play", "Extras").forEachIndexed { idxTab, label ->
                        val picked = tab == idxTab
                        Box(
                            Modifier
                                .weight(1f)
                                .background(if (picked) accent else Color.Transparent, RoundedCornerShape(10.dp))
                                .clickable {
                                    if (!picked) AeroSounds.play(AeroSounds.Kind.Tab)
                                    tab = idxTab
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label,
                                color = if (picked) Color.White else Color.White.copy(alpha = 0.72f),
                                fontWeight = if (picked) FontWeight.Bold else FontWeight.Medium,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }

                // Scrollable middle section — no shrinkToFit crushing!
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (tab == 0) {
                        GameOptionHeading("Quick preset")
                        GameOptionGrid(
                            labels = GameOptions.presetLabels(),
                            selected = GameOptions.activePreset(settings.beatDifficulty, settings.beatApproach, settings.beatDensity),
                            accent = Color(0xFF28C7FF),
                            onPick = { GameOptions.applyPreset(container.store, menuCtx, it) },
                        )
                        GameOptionHeading(stringResource(R.string.game_difficulty))
                        GameOptionGrid(GameOptions.difficultyLabels(), settings.beatDifficulty, accent, { GameOptions.setDifficulty(container.store, it) })
                        Text(
                            stringResource(R.string.game_combo_multiplier_ceiling, GameOptions.maximumComboMultiplier(settings.beatDifficulty)),
                            color = Color.White.copy(alpha = 0.72f),
                            style = MaterialTheme.typography.labelSmall,
                        )
                        GameOptionHeading(stringResource(R.string.game_bubbles_follow))
                        GameOptionGrid(GameOptions.focusLabels(), settings.beatTuneFocus, accent, { GameOptions.setFocus(container.store, it) })
                        GameOptionHeading(stringResource(R.string.game_approach_speed))
                        GameOptionGrid(GameOptions.approachLabels(), settings.beatApproach, accent, { GameOptions.setApproach(container.store, it) })
                        GameOptionHeading(stringResource(R.string.game_note_density))
                        GameOptionGrid(GameOptions.densityLabels(), settings.beatDensity, accent, { GameOptions.setDensity(container.store, it) })
                    } else {
                        var syncOffset by remember(settings.beatSyncMs) { mutableFloatStateOf(settings.beatSyncMs.toFloat()) }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                stringResource(R.string.game_sound_timing, (if (syncOffset.toInt() > 0) "+" else "") + syncOffset.toInt()),
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                listOf(-10 to "-10", 0 to "0", 10 to "+10").forEach { (delta, lbl) ->
                                    TextButton(
                                        onClick = {
                                            val next = if (delta == 0) 0f else (syncOffset + delta).coerceIn(-300f, 300f)
                                            syncOffset = next
                                            container.store.update { it.copy(beatSyncMs = next.toInt()) }
                                            AeroSounds.play(AeroSounds.Kind.Tap)
                                        },
                                    ) { Text(lbl, color = Color(0xFF7AE8FF), style = MaterialTheme.typography.labelSmall) }
                                }
                            }
                        }
                        Slider(
                            value = syncOffset,
                            onValueChange = { syncOffset = (it / 10f).toInt() * 10f },
                            onValueChangeFinished = { container.store.update { it.copy(beatSyncMs = syncOffset.toInt()) } },
                            valueRange = -300f..300f,
                            modifier = Modifier.fillMaxWidth().height(30.dp),
                            colors = androidx.compose.material3.SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = accent,
                                inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                            ),
                        )
                        GameOptionHeading("Modifiers")
                        Toggle("Special power-ups", GameOptions.powerUpsOn) { GameOptions.setPowerUps(menuCtx, it) }
                        Toggle("Relaxed mode (no fail)", GameOptions.relaxMode) { GameOptions.setRelaxMode(menuCtx, it) }
                        Toggle("No holds (tap only)", GameOptions.noHolds) { GameOptions.setNoHolds(menuCtx, it) }
                        Toggle("No bombs (Orbit)", GameOptions.noBombs) { GameOptions.setNoBombs(menuCtx, it) }
                        Toggle("Mirror layout", GameOptions.mirrorLanes) { GameOptions.setMirrorLanes(menuCtx, it) }
                        Toggle("Strict timing", GameOptions.strictTiming) { GameOptions.setStrictTiming(menuCtx, it) }
                        if (intro) {
                            GameOptionHeading("Display")
                            Toggle(stringResource(R.string.game_toggle_score), settings.beatShowHud) { on -> container.store.update { it.copy(beatShowHud = on) } }
                            Toggle(stringResource(R.string.game_toggle_judgement), settings.beatShowJudgement) { on -> container.store.update { it.copy(beatShowJudgement = on) } }
                            Toggle(stringResource(R.string.game_toggle_result), settings.beatResultCard) { on -> container.store.update { it.copy(beatResultCard = on) } }
                        }
                    }
                }

                // Pinned footer: Start/Resume + Restart/Quit always visible!
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Color.White.copy(alpha = 0.05f))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { AeroSounds.play(AeroSounds.Kind.Tap); onStart() },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                    ) {
                        Text(
                            if (intro) stringResource(R.string.game_start) else stringResource(R.string.game_resume),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val outline = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.42f))
                        val ink = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        if (!intro) {
                            OutlinedButton(
                                onClick = { AeroSounds.play(AeroSounds.Kind.Tap); onRestart() },
                                modifier = Modifier.weight(1f).height(42.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ink,
                                border = outline,
                            ) { Text(stringResource(R.string.game_restart)) }
                        }
                        OutlinedButton(
                            onClick = { AeroSounds.play(AeroSounds.Kind.PageClose); onQuit() },
                            modifier = Modifier.weight(1f).height(42.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ink,
                            border = outline,
                        ) { Text(stringResource(R.string.game_quit)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.bodyMedium)
        Switch(
            checked = checked,
            onCheckedChange = {
                AeroSounds.play(AeroSounds.Kind.Tap)
                onChange(it)
            },
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF167CF1),
                uncheckedThumbColor = Color.White.copy(alpha = 0.88f),
                uncheckedTrackColor = Color.White.copy(alpha = 0.28f),
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}
