package com.biasnil.audioforge.ui

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.material3.Text
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.ui.unit.sp

/** Day cycle picker: four painted skies, drawn in code, plus Auto. */
@Composable
internal fun SkyCycleCard(selected: Int, onPick: (Int) -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Midnight", "Late night", "Dawn", "Morning", "Day", "Afternoon", "Golden hour", "Dusk", "Twilight", "Night")
            .mapIndexed { index, name -> index + 1 to name }.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (id, name) ->
                    Box(
                        Modifier.weight(1f).aspectRatio(1.6f).clip(shape).clickable { onPick(id) }
                            .border(if (selected == id) 3.dp else 1.dp, Color.White.copy(alpha = if (selected == id) 1f else 0.3f), shape),
                    ) {
                        SkyScene(id, dayPhaseSpec(id), Modifier.fillMaxSize())
                        Text(name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(50))
                                .background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 10.dp, vertical = 2.dp))
                    }
                }
            }
        }
        Text(
            if (selected == 0) "✓ Auto" else "Auto",
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.CenterHorizontally).clip(shape).clickable { onPick(0) }.padding(horizontal = 24.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun SkyScene(id: Int, s: DayPhaseSpec, modifier: Modifier) = Canvas(modifier) {
    val w = size.width
    val h = size.height
    drawRect(Brush.verticalGradient(listOf(s.skyTop, s.skyMid, s.skyHorizon)))
    // The sun or moon crosses the sky from left to right through the day.
    val moon = id <= 2 || id >= 9
    val sun = Offset(w * (0.2f + 0.065f * ((id + 7) % 10)), h * if (id == 3 || id >= 7 && id <= 8) 0.5f else 0.26f)
    if (s.isNight) {
        repeat(24) { drawCircle(Color.White.copy(alpha = 0.8f), 1.dp.toPx(), Offset(w * ((it * 0.618f + id * 0.13f) % 1f), h * 0.6f * ((it * 0.371f) % 1f))) }
    } else {
        repeat(4) {
            val ray = Path().apply { moveTo(sun.x, sun.y); lineTo(w * (it * 0.3f - 0.2f), h); lineTo(w * (it * 0.3f - 0.06f), h); close() }
            drawPath(ray, s.rayColor.copy(alpha = 0.16f))
        }
    }
    drawCircle(Brush.radialGradient(listOf(s.sunColor.copy(alpha = 0.7f), Color.Transparent), sun, h * 0.42f), h * 0.42f, sun)
    drawCircle(s.sunColor, h * 0.09f, sun)
    if (moon) drawCircle(s.skyTop, h * 0.075f, sun + Offset(h * 0.05f, -h * 0.035f))
    // Cel-shaded clouds: the shade first, then a lit copy nudged upwards.
    fun cloud(x: Float, y: Float, r: Float) {
        listOf(s.cloudShade to 0f, s.cloudLit to -r * 0.22f).forEach { (colour, lift) ->
            drawCircle(colour, r * 0.7f, Offset(x - r, y + r * 0.2f + lift))
            drawCircle(colour, r, Offset(x, y - r * 0.2f + lift))
            drawCircle(colour, r * 0.7f, Offset(x + r, y + r * 0.2f + lift))
        }
    }
    cloud(w * (0.1f + (id * 0.29f) % 0.7f), h * 0.24f, h * (0.06f + 0.012f * (id % 4)))
    cloud(w * (0.15f + (id * 0.47f) % 0.7f), h * 0.52f, h * 0.06f)
    repeat(6) { cloud(w * it / 5f, h * (0.9f + 0.07f * (it % 2)), h * 0.17f) }
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, s.mistColor.copy(alpha = 0.5f)), startY = h * 0.55f))
}
