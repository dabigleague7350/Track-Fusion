package com.biasnil.audioforge.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biasnil.audioforge.R

/** The three rhythm games, in the order both menus list them. */
private enum class HubGame(val title: Int, val page: Page, val tint: Color) {
    ORBIT(R.string.game_name_orbit, Page.BeatCatch, Color(0xFFFF7A59)),
    TILES(R.string.game_name_tiles, Page.BeatTiles, Color(0xFF8B5CF6)),
    BEAT(R.string.game_name_beat, Page.BeatGame, Color(0xFF14B8D6)),
}

/** The Rhythm games tab: all three games on one screen, nothing to scroll. */
@Composable
fun GameHubPage(onBack: () -> Unit, onOpenGame: (Page) -> Unit) {
    val container = LocalAppContainer.current
    val settings by container.store.settings.collectAsStateWithLifecycle()
    val ink = readableInk()

    Column(Modifier.fillMaxSize()) {
        TabHeader(stringResource(R.string.game_hub_title), onBack = onBack, icon = AppIcons.Gamepad)
        Column(
            Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (settings.beatBestScore > 0) {
                Text(
                    "\u2605 %,d  %s".format(settings.beatBestScore, settings.beatBestRank),
                    color = ink,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(ink.copy(alpha = 0.08f))
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                )
            }
            HubGame.values().forEach { game ->
                HubCard(game, ink, Modifier.weight(1f, fill = false).height(118.dp)) { onOpenGame(game.page) }
            }
        }
    }
}

/** The Games button's menu on Now Playing: a sheet at the bottom with the same cards. */
@Composable
fun MinigamesSheet(onDismiss: () -> Unit, onOpenGame: (Page) -> Unit) {
    HubSheet("Rhythm Games", onDismiss) {
        HubGame.values().forEach { game ->
            HubCard(game, Color.White, Modifier.height(82.dp)) {
                onDismiss()
                onOpenGame(game.page)
            }
        }
    }
}

/** The Audio button's menu on Now Playing: the same sheet and cards as Games, in the same three colours. */
@Composable
fun ToolsSheet(onDismiss: () -> Unit, onEqualizer: () -> Unit, onEffects: () -> Unit, onSoundStudio: () -> Unit) {
    fun openTool(go: () -> Unit) {
        onDismiss()
        go()
    }
    HubSheet("Audio Tools", onDismiss) {
        SheetCard(stringResource(R.string.tab_equalizer), HubGame.ORBIT.tint, Color.White, Modifier.height(82.dp), { openTool(onEqualizer) }) { tint, tile ->
            EqualizerArt(tint, tile)
        }
        SheetCard(stringResource(R.string.effects), HubGame.TILES.tint, Color.White, Modifier.height(82.dp), { openTool(onEffects) }) { tint, tile ->
            EffectsArt(tint, tile)
        }
        SheetCard("Sound Studio", HubGame.BEAT.tint, Color.White, Modifier.height(82.dp), { openTool(onSoundStudio) }) { tint, tile ->
            SoundStudioHubArt(tint, tile)
        }
    }
}

/** The bottom sheet both Now Playing menus are built on: change it here and both follow. */
@Composable
private fun HubSheet(title: String, onDismiss: () -> Unit, cards: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // Tapping above the sheet closes it.
        Box(
            Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .background(Color(0xE60E1626))
                    // Taps on the sheet itself stay on it.
                    .clickable(remember { MutableInteractionSource() }, indication = null) {}
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(44.dp, 5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.35f)))
                Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
                cards()
            }
        }
    }
}

/** One game as a glass card: a little picture of how it plays, its name and a play bubble. */
@Composable
private fun HubCard(game: HubGame, ink: Color, modifier: Modifier, onClick: () -> Unit) {
    SheetCard(stringResource(game.title), game.tint, ink, modifier, onClick) { tint, tile -> HubArt(game, tint, tile) }
}

/** The glass card itself, shared by games and audio tools: picture, name and a play bubble. */
@Composable
private fun SheetCard(
    title: String,
    colour: Color,
    ink: Color,
    modifier: Modifier,
    onClick: () -> Unit,
    picture: @Composable (tint: Color, modifier: Modifier) -> Unit,
) {
    // The card takes on the current colour and keeps a hint of its own.
    val tint = lerp(colour, MaterialTheme.colorScheme.primary, 0.4f)
    val shape = RoundedCornerShape(28.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.96f else 1f, MotionTokens.pressSpring(), label = "hubPress")
    Row(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = press
                scaleY = press
            }
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(tint.copy(alpha = 0.34f), Color.White.copy(alpha = 0.09f))))
            .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
            .crystalReflection(28.dp, 0.34f)
            .clickable(interaction, indication = null) {
                AeroSounds.play(AeroSounds.Kind.Tap)
                onClick()
            }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        picture(tint, Modifier.size(72.dp))
        Text(title, color = ink, fontSize = 20.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
        Box(Modifier.size(42.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            Icon(AppIcons.Play, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        }
    }
}

/** The glossy bubble the thumbnails are drawn with; [x], [y] and [r] are shares of the tile's size. */
private fun DrawScope.artBubble(tint: Color, x: Float, y: Float, r: Float) {
    val u = size.minDimension
    val c = Offset(u * x, u * y)
    drawCircle(tint, u * r, c)
    drawCircle(Color.White, u * r, c, style = Stroke(u * 0.035f))
    drawCircle(Color.White, u * r * 0.24f, c - Offset(u * r * 0.4f, u * r * 0.4f))
}

/** Equalizer thumbnail: three sliders, each knob at its own height. */
@Composable
private fun EqualizerArt(tint: Color, modifier: Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(22.dp)).background(Color(0xFF0E1626))) {
        val u = size.minDimension
        listOf(0.22f to 0.66f, 0.5f to 0.32f, 0.78f to 0.54f).forEach { (x, y) ->
            drawLine(Color.White.copy(alpha = 0.2f), Offset(u * x, u * 0.12f), Offset(u * x, u * 0.88f), u * 0.045f, StrokeCap.Round)
            drawLine(tint, Offset(u * x, u * y), Offset(u * x, u * 0.88f), u * 0.045f, StrokeCap.Round)
            artBubble(tint, x, y, 0.11f)
        }
    }
}

/** Effects thumbnail: a bubble with sound spreading out to both sides. */
@Composable
private fun EffectsArt(tint: Color, modifier: Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(22.dp)).background(Color(0xFF0E1626))) {
        val u = size.minDimension
        listOf(0.28f to 1f, 0.40f to 0.5f).forEach { (radius, alpha) ->
            val topLeft = Offset(u * (0.5f - radius), u * (0.5f - radius))
            val bounds = Size(u * radius * 2f, u * radius * 2f)
            listOf(-45f, 135f).forEach { start ->
                drawArc(tint.copy(alpha = alpha), start, 90f, false, topLeft, bounds, style = Stroke(u * 0.045f, cap = StrokeCap.Round))
            }
        }
        artBubble(tint, 0.5f, 0.5f, 0.16f)
    }
}

/** A cartoon thumbnail of each playfield. */
@Composable
private fun HubArt(game: HubGame, tint: Color, modifier: Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(22.dp)).background(Color(0xFF0E1626))) {
        val u = size.minDimension
        fun bubble(x: Float, y: Float, r: Float) = artBubble(tint, x, y, r)
        when (game) {
            // A bubble and the ring closing in on it.
            HubGame.BEAT -> {
                drawCircle(tint, u * 0.38f, style = Stroke(u * 0.045f))
                bubble(0.5f, 0.5f, 0.22f)
            }
            // Four lanes, with notes falling to the hit line.
            HubGame.TILES -> {
                for (i in 1..3) drawLine(Color.White.copy(alpha = 0.2f), Offset(u * i / 4f, 0f), Offset(u * i / 4f, u), u * 0.02f)
                drawLine(tint, Offset(0f, u * 0.82f), Offset(u, u * 0.82f), u * 0.05f)
                bubble(0.125f, 0.30f, 0.10f)
                bubble(0.375f, 0.62f, 0.10f)
                bubble(0.625f, 0.18f, 0.10f)
                bubble(0.875f, 0.48f, 0.10f)
            }
            // Bubbles circling the middle.
            HubGame.ORBIT -> {
                drawCircle(Color.White.copy(alpha = 0.35f), u * 0.33f, style = Stroke(u * 0.025f))
                drawCircle(Color.White.copy(alpha = 0.25f), u * 0.12f)
                bubble(0.73f, 0.27f, 0.14f)
                bubble(0.22f, 0.66f, 0.09f)
            }
        }
    }
}


/** Native Sound Studio launcher card styled to match the Rhythm Game HubCard artwork. */
@Composable
private fun SoundStudioHubCard(ink: Color, modifier: Modifier, onClick: () -> Unit) {
    val tint = lerp(Color(0xFF06B6D4), MaterialTheme.colorScheme.primary, 0.35f)
    val shape = RoundedCornerShape(28.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.96f else 1f, MotionTokens.pressSpring(), label = "studioHubPress")
    Row(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = press
                scaleY = press
            }
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(tint.copy(alpha = 0.56f), Color(0xFF0C223A).copy(alpha = 0.42f))))
            .border(1.5.dp, Color.White.copy(alpha = 0.38f), shape)
            .crystalReflection(28.dp, 0.52f)
            .clickable(interaction, indication = null) {
                AeroSounds.play(AeroSounds.Kind.Tap)
                onClick()
            }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SoundStudioHubArt(tint, Modifier.size(72.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Sound Studio", color = ink, fontSize = 19.sp, fontWeight = FontWeight.Black, maxLines = 1)
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf("Mixer", "Visualizer", "BPM").forEach { tag ->
                    Text(
                        tag,
                        color = Color.White.copy(alpha = 0.90f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.32f))
                            .padding(horizontal = 5.dp, vertical = 1.5.dp),
                    )
                }
            }
        }
        Box(Modifier.size(42.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            Icon(AppIcons.Waveform, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        }
    }
}

/** Stylized live audio wavebars thumbnail matching [HubArt]. */
@Composable
private fun SoundStudioHubArt(tint: Color, modifier: Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(22.dp)).background(Color(0xFF0A1626))) {
        val u = size.minDimension
        val heights = floatArrayOf(0.28f, 0.56f, 0.38f, 0.72f, 0.46f, 0.62f, 0.30f)
        val step = u / (heights.size + 1)
        heights.forEachIndexed { idx, frac ->
            val x = step * (idx + 1)
            val half = u * frac * 0.42f
            drawLine(
                color = lerp(tint, Color.White, idx / heights.size.toFloat() * 0.5f),
                start = Offset(x, u * 0.5f - half),
                end = Offset(x, u * 0.5f + half),
                strokeWidth = u * 0.065f,
            )
        }
    }
}
