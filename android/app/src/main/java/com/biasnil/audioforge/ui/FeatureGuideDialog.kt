package com.biasnil.audioforge.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.biasnil.audioforge.R

/** Global state so Home, Settings, and Minigames can open the same visual Feature Guide. */
internal object FeatureGuideState {
    var visible by mutableStateOf(false)
    fun show() {
        AeroSounds.play(AeroSounds.Kind.SheetOpen)
        visible = true
    }
    fun dismiss() {
        AeroSounds.play(AeroSounds.Kind.SheetClose)
        visible = false
    }
}

private data class GuideTip(val icon: ImageVector, val title: String, val detail: String, val badge: String)

private val GUIDE_TIPS = listOf(
    GuideTip(
        AppIcons.Album,
        "Now Playing shortcuts",
        "Double-tap the cover to toggle original ratio. Swipe down to close or swipe up to open its album.",
        "Gestures",
    ),
    GuideTip(
        AppIcons.Sparkle,
        "Clear Screen & Bubbles",
        "Tap the floating circle at bottom-left to hide buttons and pop background bubbles or launch Bubbles Beat.",
        "Hidden",
    ),
    GuideTip(
        AppIcons.Movie,
        "Per-song video wallpapers",
        "In Wallpapers -> Preview & pick a part, trim any clip and choose Follow song or Fit whole video right there.",
        "Video",
    ),
    GuideTip(
        AppIcons.Search,
        "Synced Search",
        "Home Search and the Songs tab search bar share the same query so you never lose what you typed.",
        "Tip",
    ),
    GuideTip(
        AppIcons.Gamepad,
        "Minigame Power-Ups & Holds",
        "Gold star = Nova 2x score, Cyan ring = Shield, Purple cross = Slow-Time. Hold amber dashed rings until filled.",
        "Games",
    ),
    GuideTip(
        AppIcons.MoreHoriz,
        "Long-press & Smart analysis",
        "Long-press any song for quick queue, playlist, and info actions. Songs auto-analyze 7s after opening.",
        "Speed",
    ),
)

@Composable
fun FeatureGuideHost() {
    if (!FeatureGuideState.visible) return
    val accent = MaterialTheme.colorScheme.primary
    Dialog(
        onDismissRequest = { FeatureGuideState.dismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 24.dp)
                .widthIn(max = 460.dp)
                .heightIn(max = 700.dp),
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF07162A).copy(alpha = 0.97f),
            contentColor = Color.White,
        ) {
            Column(Modifier.fillMaxWidth()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 8.2f)
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)),
                ) {
                    Image(
                        painter = painterResource(R.drawable.feature_guide),
                        contentDescription = "Track Fusion visual feature guide",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.16f), Color(0xFF07162A).copy(alpha = 0.92f)),
                                ),
                            ),
                    )
                    IconButton(
                        onClick = { FeatureGuideState.dismiss() },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.42f)),
                    ) {
                        Icon(AppIcons.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Column(
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                    ) {
                        Text("TRACK FUSION GUIDE", color = Color(0xFF7AE8FF), fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.6.sp)
                        Text("Hidden features & tips", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
                    }
                }
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GUIDE_TIPS.forEach { tip ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.24f))
                                    .border(1.dp, accent.copy(alpha = 0.55f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(tip.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(tip.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Text(tip.badge.uppercase(), color = Color(0xFF7AE8FF), fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 0.8.sp)
                                }
                                Text(tip.detail, color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp, lineHeight = 16.sp)
                            }
                        }
                    }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Button(
                        onClick = { FeatureGuideState.dismiss() },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                    ) {
                        Text("Got it", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** Distinct luminous backdrop for the bundled Audacity test track across all minigames. */
@Composable
fun AudacityBackdrop(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize()) {
        Image(
            painter = painterResource(R.drawable.minigame_cover),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().blur(18.dp).alpha(0.62f),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF071326).copy(alpha = 0.56f),
                        Color(0xFF0D2140).copy(alpha = 0.42f),
                        Color(0xFF060E1C).copy(alpha = 0.74f),
                    ),
                ),
            ),
        )
    }
}
