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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
                    modifier = Modifier.clip(CircleShape).background(ink.copy(alpha = 0.10f)).padding(horizontal = 18.dp, vertical = 8.dp),
                )
            }
            HubGame.values().forEach { game ->
                HubCard(game, ink, Modifier.weight(1f, fill = false).height(132.dp)) { onOpenGame(game.page) }
            }
        }
    }
}

/** The Games button's menu on Now Playing: a sheet at the bottom with the same cards. */
@Composable
fun MinigamesSheet(onDismiss: () -> Unit, onOpenGame: (Page) -> Unit) {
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
                Text("Rhythm Games", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
                HubGame.values().forEach { game ->
                    HubCard(game, Color.White, Modifier.height(82.dp)) {
                        onDismiss()
                        onOpenGame(game.page)
                    }
                }
                Text(
                    "Emulator Cores",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 6.dp),
                )
                EmulatorHubCard(Color.White, Modifier.height(86.dp)) {
                    onDismiss()
                    onOpenGame(Page.EmulatorCores)
                }
            }
        }
    }
}

/** One game as a glass card: a little picture of how it plays, its name and a play bubble. */
@Composable
private fun HubCard(game: HubGame, ink: Color, modifier: Modifier, onClick: () -> Unit) {
    // The card takes on the current colour and keeps a hint of the game's own.
    val tint = lerp(game.tint, MaterialTheme.colorScheme.primary, 0.4f)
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
            .background(Brush.horizontalGradient(listOf(tint.copy(alpha = 0.55f), tint.copy(alpha = 0.14f))))
            .border(1.5.dp, Color.White.copy(alpha = 0.35f), shape)
            .clickable(interaction, indication = null) {
                AeroSounds.play(AeroSounds.Kind.Tap)
                onClick()
            }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        HubArt(game, tint, Modifier.size(72.dp))
        Text(stringResource(game.title), color = ink, fontSize = 20.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
        Box(Modifier.size(42.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            Icon(AppIcons.Play, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        }
    }
}

/** A cartoon thumbnail of each playfield. */
@Composable
private fun HubArt(game: HubGame, tint: Color, modifier: Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(22.dp)).background(Color(0xFF0E1626))) {
        val u = size.minDimension
        fun bubble(x: Float, y: Float, r: Float) {
            val c = Offset(u * x, u * y)
            drawCircle(tint, u * r, c)
            drawCircle(Color.White, u * r, c, style = Stroke(u * 0.035f))
            drawCircle(Color.White, u * r * 0.24f, c - Offset(u * r * 0.4f, u * r * 0.4f))
        }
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


/** Separate Emulator Cores launcher card styled to match the Rhythm Game HubCard artwork. */
@Composable
private fun EmulatorHubCard(ink: Color, modifier: Modifier, onClick: () -> Unit) {
    val tint = lerp(Color(0xFF0EA5E9), MaterialTheme.colorScheme.primary, 0.32f)
    val shape = RoundedCornerShape(28.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.96f else 1f, MotionTokens.pressSpring(), label = "emuHubPress")
    Row(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = press
                scaleY = press
            }
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(tint.copy(alpha = 0.58f), Color(0xFF1A2238).copy(alpha = 0.45f))))
            .border(1.5.dp, Color.White.copy(alpha = 0.38f), shape)
            .clickable(interaction, indication = null) {
                AeroSounds.play(AeroSounds.Kind.Tap)
                onClick()
            }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        EmulatorHubArt(tint, Modifier.size(72.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Emulator Cores", color = ink, fontSize = 19.sp, fontWeight = FontWeight.Black, maxLines = 1)
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf("NES", "SNES", "N64", "GBA").forEach { tag ->
                    Text(
                        tag,
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.35f))
                            .padding(horizontal = 5.dp, vertical = 1.5.dp),
                    )
                }
            }
        }
        Box(Modifier.size(42.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            Icon(AppIcons.Play, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        }
    }
}

/** Stylized retro console cartridge + D-pad + ABXY thumbnail matching [HubArt]. */
@Composable
private fun EmulatorHubArt(tint: Color, modifier: Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(22.dp)).background(Color(0xFF0E1626))) {
        val u = size.minDimension
        // Subtle CRT scanlines
        for (y in 1..6) {
            drawLine(
                tint.copy(alpha = 0.14f),
                Offset(0f, u * y / 7f),
                Offset(u, u * y / 7f),
                u * 0.015f,
            )
        }
        // Cartridge body
        drawRoundRect(
            color = Color(0xFF1F2A44),
            topLeft = Offset(u * 0.18f, u * 0.14f),
            size = androidx.compose.ui.geometry.Size(u * 0.64f, u * 0.44f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(u * 0.08f, u * 0.08f),
        )
        // Label strip glow
        drawRoundRect(
            brush = Brush.horizontalGradient(listOf(tint, Color(0xFF7C4DFF))),
            topLeft = Offset(u * 0.25f, u * 0.21f),
            size = androidx.compose.ui.geometry.Size(u * 0.50f, u * 0.22f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(u * 0.05f, u * 0.05f),
        )
        // Handheld controller bar
        drawRoundRect(
            color = Color(0xFF283552),
            topLeft = Offset(u * 0.10f, u * 0.56f),
            size = androidx.compose.ui.geometry.Size(u * 0.80f, u * 0.30f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(u * 0.15f, u * 0.15f),
        )
        // D-pad cross
        drawRect(Color.White.copy(alpha = 0.9f), Offset(u * 0.22f, u * 0.68f), androidx.compose.ui.geometry.Size(u * 0.18f, u * 0.06f))
        drawRect(Color.White.copy(alpha = 0.9f), Offset(u * 0.28f, u * 0.62f), androidx.compose.ui.geometry.Size(u * 0.06f, u * 0.18f))
        // ABXY glowing buttons
        drawCircle(Color(0xFFFF5E8A), u * 0.048f, Offset(u * 0.72f, u * 0.66f))
        drawCircle(Color(0xFFFFD166), u * 0.048f, Offset(u * 0.80f, u * 0.74f))
        drawCircle(tint, u * 0.048f, Offset(u * 0.64f, u * 0.74f))
    }
}
