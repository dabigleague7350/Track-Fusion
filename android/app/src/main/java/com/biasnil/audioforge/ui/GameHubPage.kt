package com.biasnil.audioforge.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biasnil.audioforge.R

/** Redesigned rhythm games hub: clean, focused, Orbit-first with live best score summary. */
@Composable
fun GameHubPage(onBack: () -> Unit, onOpenGame: (Page) -> Unit) {
    val container = LocalAppContainer.current
    val settings by container.store.settings.collectAsStateWithLifecycle()
    val ink = readableInk()

    data class Entry(
        val title: String,
        val tag: String,
        val description: String,
        val highlight: String,
        val icon: ImageVector,
        val colors: List<Color>,
        val page: Page,
    )

    val entries = listOf(
        Entry(
            title = stringResource(R.string.game_name_orbit),
            tag = stringResource(R.string.game_tag_steer),
            description = stringResource(R.string.game_desc_orbit),
            highlight = "Holds · Shield · Flow",
            icon = AppIcons.Shuffle,
            colors = listOf(Color(0xFF9A4D2E), Color(0xFF6B2472)),
            page = Page.BeatCatch,
        ),
        Entry(
            title = stringResource(R.string.game_name_tiles),
            tag = stringResource(R.string.game_tag_lanes),
            description = stringResource(R.string.game_desc_tiles),
            highlight = "Lanes · Holds · Fever",
            icon = AppIcons.LibraryMusic,
            colors = listOf(Color(0xFF5D3A9B), Color(0xFF1E3E78)),
            page = Page.BeatTiles,
        ),
        Entry(
            title = stringResource(R.string.game_name_beat),
            tag = stringResource(R.string.game_tag_timing),
            description = stringResource(R.string.game_desc_beat),
            highlight = "Timing · Classic",
            icon = AppIcons.SurroundSound,
            colors = listOf(Color(0xFF0A637D), Color(0xFF143C75)),
            page = Page.BeatGame,
        ),
    )

    Column(Modifier.fillMaxSize()) {
        TabHeader(stringResource(R.string.game_hub_title), onBack = onBack, icon = AppIcons.Gamepad)
        Column(
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Compact summary banner showing subtitle + best score/rank when played
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(ink.copy(alpha = 0.08f))
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        stringResource(R.string.game_hub_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ink,
                    )
                    Text(
                        "Pick a mode — every game plays to the music you choose.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ink.copy(alpha = 0.70f),
                    )
                }
                if (settings.beatBestScore > 0) {
                    Column(
                        Modifier.padding(start = 12.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            if (settings.beatBestRank.isNotEmpty()) settings.beatBestRank else "BEST",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                        )
                        Text(
                            "%,d".format(settings.beatBestScore),
                            color = ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            entries.forEachIndexed { index, entry ->
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn(tween(MotionTokens.contentMs, delayMillis = index * 50, easing = MotionTokens.softLanding)) +
                        slideInVertically(tween(MotionTokens.contentMs, delayMillis = index * 50, easing = MotionTokens.softLanding)) { it / 12 },
                ) {
                    val shape = RoundedCornerShape(24.dp)
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(shape)
                            .background(Brush.linearGradient(entry.colors))
                            .border(0.7.dp, Color.White.copy(alpha = 0.20f), shape)
                            .clickable {
                                AeroSounds.play(AeroSounds.Kind.Tap)
                                onOpenGame(entry.page)
                            }
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            Modifier.size(56.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.White.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(entry.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    entry.tag.uppercase(),
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 0.8.sp,
                                )
                                Text(
                                    "· ${entry.highlight}",
                                    color = Color.White.copy(alpha = 0.65f),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            Text(
                                entry.title,
                                color = Color.White,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Black,
                            )
                            Text(
                                entry.description,
                                color = Color.White.copy(alpha = 0.84f),
                                style = MaterialTheme.typography.bodySmall,
                                lineHeight = 17.sp,
                            )
                        }
                        Box(
                            Modifier.size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(AppIcons.Play, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}
