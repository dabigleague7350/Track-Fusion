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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
private enum class HubGame(val title: Int, val page: Page, val tint: Color, val accent2: Color) {
    ORBIT(R.string.game_name_orbit, Page.BeatCatch, Color(0xFFFF7A59), Color(0xFFFFD166)),
    TILES(R.string.game_name_tiles, Page.BeatTiles, Color(0xFF8B5CF6), Color(0xFFEC4899)),
    BEAT(R.string.game_name_beat, Page.BeatGame, Color(0xFF06B6D4), Color(0xFF38BDF8)),
}

/** The Rhythm games tab: all three games on one screen with crisp status bar padding. */
@Composable
fun GameHubPage(onBack: () -> Unit, onOpenGame: (Page) -> Unit) {
    val container = LocalAppContainer.current
    val settings by container.store.settings.collectAsStateWithLifecycle()
    val ink = readableInk()
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            TabHeader(stringResource(R.string.game_hub_title), onBack = onBack, icon = AppIcons.Gamepad)
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                HubGame.values().forEach { game ->
                    HubCard(
                        game = game,
                        ink = ink,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(112.dp),
                    ) { onOpenGame(game.page) }
                }
            }
        }
    }
}

/** The games as a quick sheet from Now Playing or Home. */
@Composable
internal fun GameHubSheet(onDismiss: () -> Unit, onOpenGame: (Page) -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .background(Color(0xE80C1526))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .clickable(remember { MutableInteractionSource() }, indication = null) {}
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(44.dp, 5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.35f)))
                Text("Rhythm Games", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
                HubGame.values().forEach { game ->
                    HubCard(game, Color.White, Modifier.height(88.dp)) {
                        onDismiss()
                        onOpenGame(game.page)
                    }
                }
            }
        }
    }
}

/** One game as a glossy Frutiger Aero card with a lush illustrated thumbnail and play bubble. */
@Composable
private fun HubCard(game: HubGame, ink: Color, modifier: Modifier, onClick: () -> Unit) {
    val tint = lerp(game.tint, MaterialTheme.colorScheme.primary, 0.28f)
    val glow = game.accent2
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
            .background(
                Brush.horizontalGradient(
                    listOf(tint.copy(alpha = 0.56f), lerp(tint, glow, 0.45f).copy(alpha = 0.24f)),
                ),
            )
            .aeroGloss(28.dp)
            .border(1.4.dp, Color.White.copy(alpha = 0.42f), shape)
            .clickable(interaction, indication = null) {
                AeroSounds.play(AeroSounds.Kind.Tap)
                onClick()
            }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        HubArt(game, tint, glow, Modifier.size(76.dp))
        Text(
            stringResource(game.title),
            color = ink,
            fontSize = 21.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        Box(
            Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFE0F2FE))))
                .border(1.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Play, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
        }
    }
}

/** Lush glossy Frutiger Aero icon illustration for each rhythm game. */
@Composable
private fun HubArt(game: HubGame, tint: Color, glow: Color, modifier: Modifier) {
    val deep = lerp(tint, Color(0xFF061020), 0.72f)
    val mid = lerp(tint, Color(0xFF0F2442), 0.46f)
    Canvas(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(mid, deep)))
            .border(1.2.dp, Color.White.copy(alpha = 0.48f), RoundedCornerShape(22.dp)),
    ) {
        val u = size.minDimension
        fun glassBubble(x: Float, y: Float, r: Float, c1: Color, c2: Color) {
            val c = Offset(u * x, u * y)
            val rad = u * r
            drawCircle(Brush.radialGradient(listOf(c2.copy(alpha = 0.42f), Color.Transparent), c, rad * 1.6f), rad * 1.6f, c)
            drawCircle(
                Brush.radialGradient(listOf(Color.White, c2, c1), c - Offset(rad * 0.28f, rad * 0.30f), rad * 1.2f),
                rad,
                c,
            )
            drawCircle(Color.White.copy(alpha = 0.85f), rad, c, style = Stroke(u * 0.025f))
            drawCircle(Color.White.copy(alpha = 0.90f), rad * 0.24f, c - Offset(rad * 0.32f, rad * 0.34f))
        }
        // Subtle glossy diagonal top sheen across every game icon
        drawOval(
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent)),
            topLeft = Offset(-u * 0.1f, -u * 0.22f),
            size = Size(u * 1.2f, u * 0.62f),
        )
        when (game) {
            HubGame.ORBIT -> {
                // Orbit track with soft glow + glowing center planet + dual orbiting beat orbs
                val c = Offset(u * 0.5f, u * 0.5f)
                drawCircle(glow.copy(alpha = 0.18f), u * 0.36f, c, style = Stroke(u * 0.08f))
                drawCircle(Color.White.copy(alpha = 0.65f), u * 0.35f, c, style = Stroke(u * 0.025f))
                drawCircle(Color.White.copy(alpha = 0.24f), u * 0.20f, c, style = Stroke(u * 0.018f))
                glassBubble(0.50f, 0.50f, 0.11f, tint, Color(0xFFFFF3CC))
                // Motion arcs trailing the orbiting bubbles
                drawArc(glow.copy(alpha = 0.72f), -90f, 68f, false, Offset(u * 0.15f, u * 0.15f), Size(u * 0.70f, u * 0.70f), style = Stroke(u * 0.045f, cap = StrokeCap.Round))
                glassBubble(0.75f, 0.26f, 0.125f, tint, glow)
                glassBubble(0.24f, 0.74f, 0.09f, Color(0xFFEC4899), Color(0xFFFBCFE8))
            }
            HubGame.TILES -> {
                // Four glowing glass lanes with falling bubbles, vertical hold bar & sparkling hit bar
                for (i in 1..3) {
                    val lx = u * i / 4f
                    drawLine(Color.White.copy(alpha = 0.18f), Offset(lx, u * 0.08f), Offset(lx, u * 0.92f), u * 0.016f)
                }
                // Glowing hit line at bottom
                drawLine(glow.copy(alpha = 0.45f), Offset(u * 0.08f, u * 0.78f), Offset(u * 0.92f, u * 0.78f), u * 0.10f, cap = StrokeCap.Round)
                drawLine(Color.White, Offset(u * 0.08f, u * 0.78f), Offset(u * 0.92f, u * 0.78f), u * 0.03f, cap = StrokeCap.Round)
                // Vertical hold trail in lane 2
                drawRoundRect(
                    Brush.verticalGradient(listOf(glow.copy(alpha = 0.15f), Color(0xFFFDE047).copy(alpha = 0.90f))),
                    topLeft = Offset(u * 0.30f, u * 0.16f),
                    size = Size(u * 0.15f, u * 0.46f),
                    cornerRadius = CornerRadius(u * 0.08f),
                )
                glassBubble(0.375f, 0.62f, 0.10f, Color(0xFFF59E0B), Color(0xFFFEF08A))
                glassBubble(0.14f, 0.34f, 0.095f, tint, Color(0xFFDDD6FE))
                glassBubble(0.625f, 0.28f, 0.095f, glow, Color(0xFFFBCFE8))
                glassBubble(0.86f, 0.50f, 0.095f, tint, glow)
            }
            HubGame.BEAT -> {
                // Concentric luminous ripple rings + glossy cyan-white core beat orb + sparkles
                val c = Offset(u * 0.5f, u * 0.5f)
                drawCircle(glow.copy(alpha = 0.22f), u * 0.41f, c, style = Stroke(u * 0.06f))
                drawCircle(Color.White.copy(alpha = 0.72f), u * 0.40f, c, style = Stroke(u * 0.025f))
                drawCircle(tint.copy(alpha = 0.50f), u * 0.30f, c, style = Stroke(u * 0.035f))
                glassBubble(0.5f, 0.5f, 0.22f, Color(0xFF0284C7), Color(0xFFBAE6FD))
                // Small corner sparkle stars
                drawCircle(Color.White, u * 0.03f, Offset(u * 0.21f, u * 0.24f))
                drawCircle(glow, u * 0.024f, Offset(u * 0.80f, u * 0.76f))
            }
        }
    }
}
