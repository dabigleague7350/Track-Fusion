package com.biasnil.audioforge.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Official RetroArch `libretro/common-overlays` button layouts (27 real `.cfg` descriptors)
 * plus 4 Track Fusion originals, all rendered procedurally with Track Fusion Aero / Glass /
 * Metro / Pearl / Neon / Eco textures instead of raw RetroArch PNG bitmaps.
 */
enum class RaShape { RADIAL, RECT }

enum class RaRole {
    DPAD, FACE_A, FACE_B, FACE_X, FACE_Y, CBUT, SHOULDER, UTIL,
    ANALOG_L, ANALOG_R, COMBO, MENU, FF, SLOW, SAVE, LOAD,
}

enum class OverlayTexture(val id: String, val label: String) {
    AERO_GLASS("aero_glass", "Aero Glass"),
    DARK_AERO("dark_aero", "Dark Aero"),
    METRO("metro", "Metro Flat"),
    PEARL_LIGHT("pearl_light", "Pearl Glass"),
    NEON_SYNTH("neon_synth", "Neon Synth"),
    ECO_BREEZE("eco_breeze", "Eco Breeze");

    companion object {
        fun byId(id: String): OverlayTexture = entries.firstOrNull { it.id == id } ?: AERO_GLASS
    }
}

enum class ScreenOverlayStyle(val id: String, val label: String) {
    NONE("none", "Clean"),
    CRT_SCANLINES("scanlines", "CRT Scanlines"),
    APERTURE_GRILLE("aperture", "Aperture Grille"),
    SHADOW_MASK("shadow_mask", "Shadow Mask"),
    DMG_GREEN_LCD("dmg_lcd", "DMG Green LCD"),
    GBA_DOT_MATRIX("gba_grid", "GBA LCD Grid"),
    CRT_INTERLACE("interlace", "CRT Interlace"),
    TRELLIS_GRID("trellis", "Trellis Weave"),
    PHOSPHOR_BLOOM("phosphor", "Phosphor Bloom"),
    CRT_VIGNETTE("vignette", "CRT Vignette"),
    TF_GLASS_BEZEL("tf_bezel", "TF Aero Bezel"),
    TF_ARCADE_CABINET("tf_cabinet", "TF Smoked Cab");

    companion object {
        fun byId(id: String): ScreenOverlayStyle = entries.firstOrNull { it.id == id } ?: NONE
    }
}

data class RaControlDef(
    val x: Float,
    val y: Float,
    val rx: Float,
    val ry: Float,
    val shape: RaShape,
    val mask: Int,
    val label: String,
    val role: RaRole,
)

data class RaOverlayLayout(
    val id: String,
    val name: String,
    val systemTag: String,
    val source: String,
    val portrait: Boolean,
    val controls: List<RaControlDef>,
)

data class RaPadActions(
    val onMenu: () -> Unit = {},
    val onFastForward: () -> Unit = {},
    val onSlowMotion: () -> Unit = {},
    val onSaveState: () -> Unit = {},
    val onLoadState: () -> Unit = {},
)

private data class TexPalette(
    val fillTop: Color,
    val fillBottom: Color,
    val pressedTop: Color,
    val pressedBottom: Color,
    val rim: Color,
    val rimPressed: Color,
    val specular: Color,
    val glyph: Color,
    val accentA: Color,
    val accentB: Color,
    val accentX: Color,
    val accentY: Color,
    val accentC: Color,
    val glossy: Boolean,
    val sharp: Boolean,
)

private fun paletteFor(tex: OverlayTexture): TexPalette = when (tex) {
    OverlayTexture.AERO_GLASS -> TexPalette(
        fillTop = Color(0x6649B8FF),
        fillBottom = Color(0x440D2F56),
        pressedTop = Color(0xCC5CE1FF),
        pressedBottom = Color(0xAA0284C7),
        rim = Color(0xAAFFFFFF),
        rimPressed = Color(0xFFFFFFFF),
        specular = Color(0x88FFFFFF),
        glyph = Color(0xFFF5FCFF),
        accentA = Color(0xFF38BDF8),
        accentB = Color(0xFF60A5FA),
        accentX = Color(0xFF7DD3FC),
        accentY = Color(0xFF2DD4BF),
        accentC = Color(0xFFFACC15),
        glossy = true,
        sharp = false,
    )
    OverlayTexture.DARK_AERO -> TexPalette(
        fillTop = Color(0x7818263C),
        fillBottom = Color(0x88070D19),
        pressedTop = Color(0xCC1E4B78),
        pressedBottom = Color(0xCC0C2440),
        rim = Color(0x667AE8FF),
        rimPressed = Color(0xFF7AE8FF),
        specular = Color(0x44CBEFFF),
        glyph = Color(0xFFE6F4FF),
        accentA = Color(0xFF38BDF8),
        accentB = Color(0xFFF43F5E),
        accentX = Color(0xFF818CF8),
        accentY = Color(0xFF2DD4BF),
        accentC = Color(0xFFFBBF24),
        glossy = true,
        sharp = false,
    )
    OverlayTexture.METRO -> TexPalette(
        fillTop = Color(0x700F172A),
        fillBottom = Color(0x700F172A),
        pressedTop = Color(0xD90284C7),
        pressedBottom = Color(0xD90284C7),
        rim = Color(0xAAFFFFFF),
        rimPressed = Color(0xFFFFFFFF),
        specular = Color.Transparent,
        glyph = Color.White,
        accentA = Color(0xFF00B4D8),
        accentB = Color(0xFFE63946),
        accentX = Color(0xFF6366F1),
        accentY = Color(0xFF10B981),
        accentC = Color(0xFFF59E0B),
        glossy = false,
        sharp = true,
    )
    OverlayTexture.PEARL_LIGHT -> TexPalette(
        fillTop = Color(0x88FFFFFF),
        fillBottom = Color(0x66B8D8F8),
        pressedTop = Color(0xDD38BDF8),
        pressedBottom = Color(0xCC0EA5E9),
        rim = Color(0xDDFFFFFF),
        rimPressed = Color(0xFFFFFFFF),
        specular = Color(0x99FFFFFF),
        glyph = Color(0xFF0A223D),
        accentA = Color(0xFF0284C7),
        accentB = Color(0xFF0EA5E9),
        accentX = Color(0xFF2563EB),
        accentY = Color(0xFF0D9488),
        accentC = Color(0xFFD97706),
        glossy = true,
        sharp = false,
    )
    OverlayTexture.NEON_SYNTH -> TexPalette(
        fillTop = Color(0x5512082E),
        fillBottom = Color(0x66060214),
        pressedTop = Color(0xCCEC4899),
        pressedBottom = Color(0xCC7C3AED),
        rim = Color(0xCC22D3EE),
        rimPressed = Color(0xFFF472B6),
        specular = Color(0x5522D3EE),
        glyph = Color(0xFFFDF2F8),
        accentA = Color(0xFF22D3EE),
        accentB = Color(0xFFF472B6),
        accentX = Color(0xFFA78BFA),
        accentY = Color(0xFF34D399),
        accentC = Color(0xFFFDE047),
        glossy = true,
        sharp = false,
    )
    OverlayTexture.ECO_BREEZE -> TexPalette(
        fillTop = Color(0x665CD69C),
        fillBottom = Color(0x55114232),
        pressedTop = Color(0xCC6EE7B7),
        pressedBottom = Color(0xAA059669),
        rim = Color(0xBBE6FFF3),
        rimPressed = Color(0xFFFFFFFF),
        specular = Color(0x77FFFFFF),
        glyph = Color(0xFFF2FFF8),
        accentA = Color(0xFF34D399),
        accentB = Color(0xFF4ADE80),
        accentX = Color(0xFF2DD4BF),
        accentY = Color(0xFFA3E635),
        accentC = Color(0xFFFACC15),
        glossy = true,
        sharp = false,
    )
}

object RetroArchOverlays {
    val RETROARCH_LAYOUTS: List<RaOverlayLayout> = listOf(
        RaOverlayLayout(
            id = "retropad",
            name = "RetroPad",
            systemTag = "Universal",
            source = "gamepads/flat/retropad.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0719f, 0.7778f, 0.0448f, 0.0685f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1781f, 0.7778f, 0.0448f, 0.0685f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.1250f, 0.6833f, 0.0385f, 0.0796f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.1250f, 0.8722f, 0.0385f, 0.0796f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0563f, 0.6556f, 0.0302f, 0.0537f, RaShape.RECT, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.1938f, 0.6556f, 0.0302f, 0.0537f, RaShape.RECT, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0563f, 0.9000f, 0.0302f, 0.0537f, RaShape.RECT, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.1938f, 0.9000f, 0.0302f, 0.0537f, RaShape.RECT, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.9375f, 0.7778f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.A, "A", RaRole.FACE_A),
            RaControlDef(0.8750f, 0.8889f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.B, "B", RaRole.FACE_B),
            RaControlDef(0.8750f, 0.6667f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.X, "X", RaRole.FACE_X),
            RaControlDef(0.8125f, 0.7778f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.Y, "Y", RaRole.FACE_Y),
            RaControlDef(0.5604f, 0.9185f, 0.0396f, 0.0444f, RaShape.RECT, RetroPad.START, "START", RaRole.UTIL),
            RaControlDef(0.3458f, 0.9185f, 0.0406f, 0.0426f, RaShape.RECT, RetroPad.SELECT, "SEL", RaRole.UTIL),
            RaControlDef(0.0300f, 0.5000f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.L1, "L", RaRole.SHOULDER),
            RaControlDef(0.7188f, 0.9482f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.L1, "L", RaRole.SHOULDER),
            RaControlDef(0.0300f, 0.3000f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.L2, "L2", RaRole.SHOULDER),
            RaControlDef(0.9700f, 0.5000f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.R1, "R", RaRole.SHOULDER),
            RaControlDef(0.9700f, 0.3000f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.R2, "R2", RaRole.SHOULDER),
            RaControlDef(0.8375f, 0.7111f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.X or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.8500f, 0.7333f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.X or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.9000f, 0.8222f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.9125f, 0.8445f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8375f, 0.8445f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8500f, 0.8222f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.9000f, 0.7333f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.X or RetroPad.A, "", RaRole.COMBO),
            RaControlDef(0.9125f, 0.7111f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.X or RetroPad.A, "", RaRole.COMBO),
            RaControlDef(0.6000f, 0.0889f, 0.0260f, 0.0463f, RaShape.RADIAL, 0, "FF", RaRole.FF),
            ),
        ),
        RaOverlayLayout(
            id = "retropad_fast",
            name = "RetroPad Fast",
            systemTag = "Universal",
            source = "gamepads/flat/retropad-fast.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0719f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1990f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.1354f, 0.6648f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.1354f, 0.8907f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0531f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0531f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.9198f, 0.7241f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.A, "A", RaRole.FACE_A),
            RaControlDef(0.8448f, 0.8574f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.B, "B", RaRole.FACE_B),
            RaControlDef(0.8448f, 0.5907f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.X, "X", RaRole.FACE_X),
            RaControlDef(0.7698f, 0.7241f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.Y, "Y", RaRole.FACE_Y),
            RaControlDef(0.5604f, 0.9185f, 0.0396f, 0.0444f, RaShape.RECT, RetroPad.START, "START", RaRole.UTIL),
            RaControlDef(0.3458f, 0.9185f, 0.0406f, 0.0426f, RaShape.RECT, RetroPad.SELECT, "SEL", RaRole.UTIL),
            RaControlDef(0.0300f, 0.4667f, 0.0490f, 0.0537f, RaShape.RECT, RetroPad.L1, "L", RaRole.SHOULDER),
            RaControlDef(0.7188f, 0.9482f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.L1, "L", RaRole.SHOULDER),
            RaControlDef(0.0300f, 0.3000f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.L2, "L2", RaRole.SHOULDER),
            RaControlDef(0.9700f, 0.5000f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.R1, "R", RaRole.SHOULDER),
            RaControlDef(0.9700f, 0.3000f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.R2, "R2", RaRole.SHOULDER),
            RaControlDef(0.8000f, 0.6444f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.X or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.8146f, 0.6704f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.X or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.8750f, 0.7778f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8896f, 0.8037f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8000f, 0.8037f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8146f, 0.7778f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8750f, 0.6704f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.X or RetroPad.A, "", RaRole.COMBO),
            RaControlDef(0.8896f, 0.6444f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.X or RetroPad.A, "", RaRole.COMBO),
            ),
        ),
        RaOverlayLayout(
            id = "neo_retropad",
            name = "Neo-RetroPad",
            systemTag = "Universal",
            source = "gamepads/neo-retropad/neo-retropad.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0946f, 0.6434f, 0.0344f, 0.0755f, RaShape.RECT, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0457f, 0.5564f, 0.0425f, 0.0612f, RaShape.RECT, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1435f, 0.5564f, 0.0425f, 0.0612f, RaShape.RECT, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.0946f, 0.4694f, 0.0344f, 0.0755f, RaShape.RECT, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.0946f, 0.6812f, 0.0344f, 0.0378f, RaShape.RECT, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0300f, 0.5564f, 0.0212f, 0.0612f, RaShape.RECT, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1648f, 0.5564f, 0.0212f, 0.0612f, RaShape.RECT, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.0946f, 0.4316f, 0.0344f, 0.0378f, RaShape.RECT, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.0300f, 0.6759f, 0.0242f, 0.0430f, RaShape.RECT, RetroPad.DOWN or RetroPad.LEFT, "", RaRole.COMBO),
            RaControlDef(0.1618f, 0.6759f, 0.0242f, 0.0430f, RaShape.RECT, RetroPad.DOWN or RetroPad.RIGHT, "", RaRole.COMBO),
            RaControlDef(0.0300f, 0.4369f, 0.0242f, 0.0430f, RaShape.RECT, RetroPad.UP or RetroPad.LEFT, "", RaRole.COMBO),
            RaControlDef(0.1618f, 0.4369f, 0.0242f, 0.0430f, RaShape.RECT, RetroPad.UP or RetroPad.RIGHT, "", RaRole.COMBO),
            RaControlDef(0.9624f, 0.5564f, 0.0344f, 0.0612f, RaShape.RECT, RetroPad.A, "A", RaRole.FACE_A),
            RaControlDef(0.9054f, 0.6577f, 0.0344f, 0.0612f, RaShape.RECT, RetroPad.B, "B", RaRole.FACE_B),
            RaControlDef(0.9054f, 0.4551f, 0.0344f, 0.0612f, RaShape.RECT, RetroPad.X, "X", RaRole.FACE_X),
            RaControlDef(0.8484f, 0.5564f, 0.0344f, 0.0612f, RaShape.RECT, RetroPad.Y, "Y", RaRole.FACE_Y),
            RaControlDef(0.0333f, 0.8184f, 0.0301f, 0.0382f, RaShape.RECT, RetroPad.SELECT, "SEL", RaRole.UTIL),
            RaControlDef(0.9667f, 0.8184f, 0.0301f, 0.0382f, RaShape.RECT, RetroPad.START, "START", RaRole.UTIL),
            RaControlDef(0.0333f, 0.2868f, 0.0301f, 0.0459f, RaShape.RECT, RetroPad.L1, "L", RaRole.SHOULDER),
            RaControlDef(0.0333f, 0.1692f, 0.0301f, 0.0459f, RaShape.RECT, RetroPad.L2, "L2", RaRole.SHOULDER),
            RaControlDef(0.0333f, 0.0700f, 0.0301f, 0.0459f, RaShape.RECT, RetroPad.L3, "L3", RaRole.UTIL),
            RaControlDef(0.9667f, 0.2868f, 0.0301f, 0.0459f, RaShape.RECT, RetroPad.R1, "R", RaRole.SHOULDER),
            RaControlDef(0.9667f, 0.1692f, 0.0301f, 0.0459f, RaShape.RECT, RetroPad.R2, "R2", RaRole.SHOULDER),
            RaControlDef(0.9667f, 0.0700f, 0.0301f, 0.0459f, RaShape.RECT, RetroPad.R3, "R3", RaRole.UTIL),
            RaControlDef(0.1000f, 0.9560f, 0.0215f, 0.0382f, RaShape.RADIAL, 0, "FF", RaRole.FF),
            RaControlDef(0.9000f, 0.9560f, 0.0215f, 0.0382f, RaShape.RADIAL, 0, "MENU", RaRole.MENU),
            RaControlDef(0.8690f, 0.4924f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.X or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.8815f, 0.5147f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.X or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.9315f, 0.6035f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.9440f, 0.6258f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8690f, 0.6258f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8815f, 0.6035f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.9315f, 0.5147f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.X or RetroPad.A, "", RaRole.COMBO),
            RaControlDef(0.9440f, 0.4924f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.X or RetroPad.A, "", RaRole.COMBO),
            ),
        ),
        RaOverlayLayout(
            id = "neo_analog",
            name = "Neo-RetroPad 3D",
            systemTag = "Analog",
            source = "gamepads/neo-retropad/neo-retropad.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0946f, 0.5564f, 0.0871f, 0.1549f, RaShape.RADIAL, 0, "", RaRole.ANALOG_L),
            RaControlDef(0.9624f, 0.5564f, 0.0344f, 0.0612f, RaShape.RECT, RetroPad.A, "A", RaRole.FACE_A),
            RaControlDef(0.9054f, 0.6577f, 0.0344f, 0.0612f, RaShape.RECT, RetroPad.B, "B", RaRole.FACE_B),
            RaControlDef(0.9054f, 0.4551f, 0.0344f, 0.0612f, RaShape.RECT, RetroPad.X, "X", RaRole.FACE_X),
            RaControlDef(0.8484f, 0.5564f, 0.0344f, 0.0612f, RaShape.RECT, RetroPad.Y, "Y", RaRole.FACE_Y),
            RaControlDef(0.0333f, 0.8184f, 0.0301f, 0.0382f, RaShape.RECT, RetroPad.SELECT, "SEL", RaRole.UTIL),
            RaControlDef(0.9667f, 0.8184f, 0.0301f, 0.0382f, RaShape.RECT, RetroPad.START, "START", RaRole.UTIL),
            RaControlDef(0.0333f, 0.2868f, 0.0301f, 0.0459f, RaShape.RECT, RetroPad.L1, "L", RaRole.SHOULDER),
            RaControlDef(0.0333f, 0.1692f, 0.0301f, 0.0459f, RaShape.RECT, RetroPad.L2, "L2", RaRole.SHOULDER),
            RaControlDef(0.0333f, 0.0700f, 0.0301f, 0.0459f, RaShape.RECT, RetroPad.L3, "L3", RaRole.UTIL),
            RaControlDef(0.9667f, 0.2868f, 0.0301f, 0.0459f, RaShape.RECT, RetroPad.R1, "R", RaRole.SHOULDER),
            RaControlDef(0.9667f, 0.1692f, 0.0301f, 0.0459f, RaShape.RECT, RetroPad.R2, "R2", RaRole.SHOULDER),
            RaControlDef(0.9667f, 0.0700f, 0.0301f, 0.0459f, RaShape.RECT, RetroPad.R3, "R3", RaRole.UTIL),
            RaControlDef(0.1000f, 0.9560f, 0.0215f, 0.0382f, RaShape.RADIAL, 0, "FF", RaRole.FF),
            RaControlDef(0.9000f, 0.9560f, 0.0215f, 0.0382f, RaShape.RADIAL, 0, "MENU", RaRole.MENU),
            RaControlDef(0.8690f, 0.4924f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.X or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.8815f, 0.5147f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.X or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.9315f, 0.6035f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.9440f, 0.6258f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8690f, 0.6258f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8815f, 0.6035f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.9315f, 0.5147f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.X or RetroPad.A, "", RaRole.COMBO),
            RaControlDef(0.9440f, 0.4924f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.X or RetroPad.A, "", RaRole.COMBO),
            ),
        ),
        RaOverlayLayout(
            id = "nes",
            name = "NES",
            systemTag = "NES",
            source = "gamepads/flat/nes.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0719f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1990f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.1354f, 0.6648f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.1354f, 0.8907f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0531f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0531f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.9167f, 0.8518f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.A, "A", RaRole.FACE_A),
            RaControlDef(0.8021f, 0.8518f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.B, "B", RaRole.FACE_B),
            RaControlDef(0.8594f, 0.8333f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8594f, 0.8704f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.6396f, 0.9000f, 0.0458f, 0.0389f, RaShape.RADIAL, RetroPad.START, "START", RaRole.UTIL),
            RaControlDef(0.3604f, 0.9000f, 0.0458f, 0.0389f, RaShape.RADIAL, RetroPad.SELECT, "SEL", RaRole.UTIL),
            ),
        ),
        RaOverlayLayout(
            id = "snes",
            name = "SNES",
            systemTag = "SNES",
            source = "gamepads/flat/snes.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0719f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1990f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.1354f, 0.6648f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.1354f, 0.8907f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0531f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0531f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.9198f, 0.7241f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.A, "A", RaRole.FACE_A),
            RaControlDef(0.8448f, 0.8574f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.B, "B", RaRole.FACE_B),
            RaControlDef(0.8448f, 0.5907f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.X, "X", RaRole.FACE_X),
            RaControlDef(0.7698f, 0.7241f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.Y, "Y", RaRole.FACE_Y),
            RaControlDef(0.9375f, 0.2500f, 0.0396f, 0.0704f, RaShape.RECT, RetroPad.START, "START", RaRole.UTIL),
            RaControlDef(0.0625f, 0.1907f, 0.0396f, 0.0704f, RaShape.RECT, RetroPad.SELECT, "SEL", RaRole.UTIL),
            RaControlDef(0.0300f, 0.4407f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.L1, "L", RaRole.SHOULDER),
            RaControlDef(0.7188f, 0.9482f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.L1, "L", RaRole.SHOULDER),
            RaControlDef(0.9700f, 0.5000f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.R1, "R", RaRole.SHOULDER),
            RaControlDef(0.5844f, 0.9482f, 0.0542f, 0.0926f, RaShape.RECT, RetroPad.L1 or RetroPad.R1, "", RaRole.COMBO),
            RaControlDef(0.8000f, 0.6444f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.X or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.8146f, 0.6704f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.X or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.8750f, 0.7778f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8896f, 0.8037f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8000f, 0.8037f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8146f, 0.7778f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8750f, 0.6704f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.X or RetroPad.A, "", RaRole.COMBO),
            RaControlDef(0.8896f, 0.6444f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.X or RetroPad.A, "", RaRole.COMBO),
            ),
        ),
        RaOverlayLayout(
            id = "gameboy",
            name = "Game Boy / GBC",
            systemTag = "GB / GBC",
            source = "gamepads/flat/gameboy.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0719f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1990f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.1354f, 0.6648f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.1354f, 0.8907f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0531f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0531f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.9167f, 0.7778f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.A, "A", RaRole.FACE_A),
            RaControlDef(0.8083f, 0.8518f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.B, "B", RaRole.FACE_B),
            RaControlDef(0.8583f, 0.7955f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8667f, 0.8341f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.9375f, 0.4518f, 0.0396f, 0.0704f, RaShape.RADIAL, RetroPad.START, "START", RaRole.UTIL),
            RaControlDef(0.0625f, 0.4518f, 0.0396f, 0.0704f, RaShape.RADIAL, RetroPad.SELECT, "SEL", RaRole.UTIL),
            ),
        ),
        RaOverlayLayout(
            id = "gba",
            name = "GBA",
            systemTag = "GBA",
            source = "gamepads/flat/gba.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0719f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1990f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.1354f, 0.6648f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.1354f, 0.8907f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0531f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0531f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.9167f, 0.7778f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.A, "A", RaRole.FACE_A),
            RaControlDef(0.8083f, 0.8518f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.B, "B", RaRole.FACE_B),
            RaControlDef(0.8583f, 0.7955f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8667f, 0.8341f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.9375f, 0.3130f, 0.0396f, 0.0704f, RaShape.RADIAL, RetroPad.START, "START", RaRole.UTIL),
            RaControlDef(0.0625f, 0.1759f, 0.0396f, 0.0704f, RaShape.RADIAL, RetroPad.SELECT, "SEL", RaRole.UTIL),
            RaControlDef(0.0300f, 0.4185f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.L1, "L", RaRole.SHOULDER),
            RaControlDef(0.6833f, 0.9482f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.L1, "L", RaRole.SHOULDER),
            RaControlDef(0.9700f, 0.5556f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.R1, "R", RaRole.SHOULDER),
            RaControlDef(0.5490f, 0.9482f, 0.0542f, 0.0926f, RaShape.RECT, RetroPad.L1 or RetroPad.R1, "", RaRole.COMBO),
            ),
        ),
        RaOverlayLayout(
            id = "n64",
            name = "N64 D-Pad",
            systemTag = "N64",
            source = "gamepads/flat/nintendo64.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0719f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1990f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.1354f, 0.6648f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.1354f, 0.8907f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0531f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0531f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.8031f, 0.8759f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.A, "A", RaRole.FACE_A),
            RaControlDef(0.7281f, 0.7426f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.B, "B", RaRole.FACE_B),
            RaControlDef(0.7583f, 0.8222f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.B or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.7729f, 0.7963f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.B or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.9375f, 0.6148f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.C_RIGHT, "C►", RaRole.CBUT),
            RaControlDef(0.8750f, 0.7259f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.C_DOWN, "C▼", RaRole.CBUT),
            RaControlDef(0.8750f, 0.5037f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.C_UP, "C▲", RaRole.CBUT),
            RaControlDef(0.8125f, 0.6148f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.C_LEFT, "C◄", RaRole.CBUT),
            RaControlDef(0.8375f, 0.5482f, 0.0180f, 0.0247f, RaShape.RADIAL, (RetroPad.C_UP or RetroPad.C_LEFT), "", RaRole.COMBO),
            RaControlDef(0.8500f, 0.5704f, 0.0180f, 0.0247f, RaShape.RADIAL, (RetroPad.C_UP or RetroPad.C_LEFT), "", RaRole.COMBO),
            RaControlDef(0.9000f, 0.6593f, 0.0180f, 0.0247f, RaShape.RADIAL, (RetroPad.C_RIGHT or RetroPad.C_DOWN), "", RaRole.COMBO),
            RaControlDef(0.9125f, 0.6815f, 0.0180f, 0.0247f, RaShape.RADIAL, (RetroPad.C_RIGHT or RetroPad.C_DOWN), "", RaRole.COMBO),
            RaControlDef(0.8375f, 0.6815f, 0.0180f, 0.0247f, RaShape.RADIAL, (RetroPad.C_LEFT or RetroPad.C_DOWN), "", RaRole.COMBO),
            RaControlDef(0.8500f, 0.6593f, 0.0180f, 0.0247f, RaShape.RADIAL, (RetroPad.C_LEFT or RetroPad.C_DOWN), "", RaRole.COMBO),
            RaControlDef(0.9000f, 0.5704f, 0.0180f, 0.0247f, RaShape.RADIAL, (RetroPad.C_UP or RetroPad.C_RIGHT), "", RaRole.COMBO),
            RaControlDef(0.9125f, 0.5482f, 0.0180f, 0.0247f, RaShape.RADIAL, (RetroPad.C_UP or RetroPad.C_RIGHT), "", RaRole.COMBO),
            RaControlDef(0.6875f, 0.9482f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.L1, "L", RaRole.SHOULDER),
            RaControlDef(0.9187f, 0.9482f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.R1, "R", RaRole.SHOULDER),
            RaControlDef(0.5000f, 0.8759f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.START, "START", RaRole.UTIL),
            ),
        ),
        RaOverlayLayout(
            id = "n64_analog",
            name = "N64 Analog",
            systemTag = "N64",
            source = "gamepads/flat/nintendo64.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.1250f, 0.7771f, 0.0854f, 0.1519f, RaShape.RADIAL, 0, "", RaRole.ANALOG_L),
            RaControlDef(0.8031f, 0.8759f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.A, "A", RaRole.FACE_A),
            RaControlDef(0.7281f, 0.7426f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.B, "B", RaRole.FACE_B),
            RaControlDef(0.7583f, 0.8222f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.B or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.7729f, 0.7963f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.B or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.9375f, 0.6148f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.C_RIGHT, "C►", RaRole.CBUT),
            RaControlDef(0.8750f, 0.7259f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.C_DOWN, "C▼", RaRole.CBUT),
            RaControlDef(0.8750f, 0.5037f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.C_UP, "C▲", RaRole.CBUT),
            RaControlDef(0.8125f, 0.6148f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.C_LEFT, "C◄", RaRole.CBUT),
            RaControlDef(0.8375f, 0.5482f, 0.0180f, 0.0247f, RaShape.RADIAL, (RetroPad.C_UP or RetroPad.C_LEFT), "", RaRole.COMBO),
            RaControlDef(0.8500f, 0.5704f, 0.0180f, 0.0247f, RaShape.RADIAL, (RetroPad.C_UP or RetroPad.C_LEFT), "", RaRole.COMBO),
            RaControlDef(0.9000f, 0.6593f, 0.0180f, 0.0247f, RaShape.RADIAL, (RetroPad.C_RIGHT or RetroPad.C_DOWN), "", RaRole.COMBO),
            RaControlDef(0.9125f, 0.6815f, 0.0180f, 0.0247f, RaShape.RADIAL, (RetroPad.C_RIGHT or RetroPad.C_DOWN), "", RaRole.COMBO),
            RaControlDef(0.8375f, 0.6815f, 0.0180f, 0.0247f, RaShape.RADIAL, (RetroPad.C_LEFT or RetroPad.C_DOWN), "", RaRole.COMBO),
            RaControlDef(0.8500f, 0.6593f, 0.0180f, 0.0247f, RaShape.RADIAL, (RetroPad.C_LEFT or RetroPad.C_DOWN), "", RaRole.COMBO),
            RaControlDef(0.9000f, 0.5704f, 0.0180f, 0.0247f, RaShape.RADIAL, (RetroPad.C_UP or RetroPad.C_RIGHT), "", RaRole.COMBO),
            RaControlDef(0.9125f, 0.5482f, 0.0180f, 0.0247f, RaShape.RADIAL, (RetroPad.C_UP or RetroPad.C_RIGHT), "", RaRole.COMBO),
            RaControlDef(0.6875f, 0.9482f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.L2, "Z", RaRole.SHOULDER),
            RaControlDef(0.9187f, 0.9482f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.R1, "R", RaRole.SHOULDER),
            RaControlDef(0.5000f, 0.8759f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.START, "START", RaRole.UTIL),
            ),
        ),
        RaOverlayLayout(
            id = "psx",
            name = "PlayStation",
            systemTag = "PS1",
            source = "gamepads/flat/psx.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0719f, 0.7778f, 0.0448f, 0.0685f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1781f, 0.7778f, 0.0448f, 0.0685f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.1250f, 0.6833f, 0.0385f, 0.0796f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.1250f, 0.8722f, 0.0385f, 0.0796f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0563f, 0.6556f, 0.0302f, 0.0537f, RaShape.RECT, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.1938f, 0.6556f, 0.0302f, 0.0537f, RaShape.RECT, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0563f, 0.9000f, 0.0302f, 0.0537f, RaShape.RECT, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.1938f, 0.9000f, 0.0302f, 0.0537f, RaShape.RECT, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.9375f, 0.7778f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.A, "○", RaRole.FACE_A),
            RaControlDef(0.8750f, 0.8889f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.B, "×", RaRole.FACE_B),
            RaControlDef(0.8750f, 0.6667f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.X, "△", RaRole.FACE_X),
            RaControlDef(0.8125f, 0.7778f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.Y, "□", RaRole.FACE_Y),
            RaControlDef(0.5604f, 0.9185f, 0.0396f, 0.0444f, RaShape.RECT, RetroPad.START, "START", RaRole.UTIL),
            RaControlDef(0.3458f, 0.9185f, 0.0406f, 0.0426f, RaShape.RECT, RetroPad.SELECT, "SEL", RaRole.UTIL),
            RaControlDef(0.0300f, 0.5000f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.L1, "L1", RaRole.SHOULDER),
            RaControlDef(0.7188f, 0.9482f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.L1, "L1", RaRole.SHOULDER),
            RaControlDef(0.0300f, 0.3000f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.L2, "L2", RaRole.SHOULDER),
            RaControlDef(0.9700f, 0.5000f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.R1, "R1", RaRole.SHOULDER),
            RaControlDef(0.9700f, 0.3000f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.R2, "R2", RaRole.SHOULDER),
            RaControlDef(0.8375f, 0.7111f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.X or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.8500f, 0.7333f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.X or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.9000f, 0.8222f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.9125f, 0.8445f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8375f, 0.8445f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8500f, 0.8222f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.9000f, 0.7333f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.X or RetroPad.A, "", RaRole.COMBO),
            RaControlDef(0.9125f, 0.7111f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.X or RetroPad.A, "", RaRole.COMBO),
            ),
        ),
        RaOverlayLayout(
            id = "psx_simple",
            name = "PS1 Simple",
            systemTag = "PS1",
            source = "gamepads/flat/psx-simple.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0719f, 0.7778f, 0.0448f, 0.0685f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1781f, 0.7778f, 0.0448f, 0.0685f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.1250f, 0.6833f, 0.0385f, 0.0796f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.1250f, 0.8722f, 0.0385f, 0.0796f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0563f, 0.6556f, 0.0302f, 0.0537f, RaShape.RECT, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.1938f, 0.6556f, 0.0302f, 0.0537f, RaShape.RECT, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0563f, 0.9000f, 0.0302f, 0.0537f, RaShape.RECT, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.1938f, 0.9000f, 0.0302f, 0.0537f, RaShape.RECT, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.9375f, 0.7778f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.A, "○", RaRole.FACE_A),
            RaControlDef(0.8750f, 0.8889f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.B, "×", RaRole.FACE_B),
            RaControlDef(0.8750f, 0.6667f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.X, "△", RaRole.FACE_X),
            RaControlDef(0.8125f, 0.7778f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.Y, "□", RaRole.FACE_Y),
            RaControlDef(0.9400f, 0.5000f, 0.0396f, 0.0444f, RaShape.RECT, RetroPad.START, "START", RaRole.UTIL),
            RaControlDef(0.9400f, 0.3500f, 0.0406f, 0.0426f, RaShape.RECT, RetroPad.SELECT, "SEL", RaRole.UTIL),
            RaControlDef(0.0300f, 0.2000f, 0.0490f, 0.0537f, RaShape.RECT, RetroPad.L1, "L1", RaRole.SHOULDER),
            RaControlDef(0.0300f, 0.0700f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.L2, "L2", RaRole.SHOULDER),
            RaControlDef(0.9700f, 0.2000f, 0.0490f, 0.0537f, RaShape.RECT, RetroPad.R1, "R1", RaRole.SHOULDER),
            RaControlDef(0.9700f, 0.0700f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.R2, "R2", RaRole.SHOULDER),
            RaControlDef(0.0500f, 0.3500f, 0.0260f, 0.0463f, RaShape.RADIAL, 0, "MENU", RaRole.MENU),
            RaControlDef(0.8375f, 0.7111f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.X or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.8500f, 0.7333f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.X or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.9000f, 0.8222f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.9125f, 0.8445f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8375f, 0.8445f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8500f, 0.8222f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.9000f, 0.7333f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.X or RetroPad.A, "", RaRole.COMBO),
            RaControlDef(0.9125f, 0.7111f, 0.0180f, 0.0247f, RaShape.RADIAL, RetroPad.X or RetroPad.A, "", RaRole.COMBO),
            ),
        ),
        RaOverlayLayout(
            id = "dual_shock",
            name = "DualShock",
            systemTag = "PS1 / 3D",
            source = "gamepads/dual-shock/dual-shock.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0437f, 0.3521f, 0.0525f, 0.0875f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1938f, 0.3521f, 0.0525f, 0.0875f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.1187f, 0.2271f, 0.0525f, 0.0875f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.1187f, 0.4771f, 0.0525f, 0.0875f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.9437f, 0.9479f, 0.0437f, 0.0521f, RaShape.RECT, RetroPad.START, "START", RaRole.UTIL),
            RaControlDef(0.0563f, 0.9479f, 0.0437f, 0.0521f, RaShape.RECT, RetroPad.SELECT, "SEL", RaRole.UTIL),
            RaControlDef(0.9563f, 0.3521f, 0.0437f, 0.0729f, RaShape.RADIAL, RetroPad.A, "○", RaRole.FACE_A),
            RaControlDef(0.8812f, 0.4771f, 0.0437f, 0.0729f, RaShape.RADIAL, RetroPad.B, "×", RaRole.FACE_B),
            RaControlDef(0.8812f, 0.2271f, 0.0437f, 0.0729f, RaShape.RADIAL, RetroPad.X, "△", RaRole.FACE_X),
            RaControlDef(0.8063f, 0.3521f, 0.0437f, 0.0729f, RaShape.RADIAL, RetroPad.Y, "□", RaRole.FACE_Y),
            RaControlDef(0.0925f, 0.0700f, 0.0625f, 0.0521f, RaShape.RECT, RetroPad.L1, "L1", RaRole.SHOULDER),
            RaControlDef(0.2625f, 0.0700f, 0.0625f, 0.0521f, RaShape.RECT, RetroPad.L2, "L2", RaRole.SHOULDER),
            RaControlDef(0.9075f, 0.0700f, 0.0625f, 0.0521f, RaShape.RECT, RetroPad.R1, "R1", RaRole.SHOULDER),
            RaControlDef(0.7375f, 0.0700f, 0.0625f, 0.0521f, RaShape.RECT, RetroPad.R2, "R2", RaRole.SHOULDER),
            RaControlDef(0.0375f, 0.2167f, 0.0375f, 0.0625f, RaShape.RECT, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.2000f, 0.2167f, 0.0375f, 0.0625f, RaShape.RECT, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0375f, 0.4875f, 0.0375f, 0.0625f, RaShape.RECT, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.2000f, 0.4875f, 0.0375f, 0.0625f, RaShape.RECT, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.2884f, 0.7521f, 0.0830f, 0.1360f, RaShape.RADIAL, 0, "", RaRole.ANALOG_L),
            RaControlDef(0.7185f, 0.7521f, 0.0830f, 0.1360f, RaShape.RADIAL, 0, "", RaRole.ANALOG_R),
            ),
        ),
        RaOverlayLayout(
            id = "psp",
            name = "PSP",
            systemTag = "PSP",
            source = "gamepads/flat/psp.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0667f, 0.4852f, 0.0448f, 0.0685f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1729f, 0.4852f, 0.0448f, 0.0685f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.1198f, 0.3907f, 0.0385f, 0.0796f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.1198f, 0.5796f, 0.0385f, 0.0796f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0510f, 0.3630f, 0.0302f, 0.0537f, RaShape.RECT, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.1885f, 0.3630f, 0.0302f, 0.0537f, RaShape.RECT, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0510f, 0.6074f, 0.0302f, 0.0537f, RaShape.RECT, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.1885f, 0.6074f, 0.0302f, 0.0537f, RaShape.RECT, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.9198f, 0.7241f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.A, "○", RaRole.FACE_A),
            RaControlDef(0.8448f, 0.8574f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.B, "×", RaRole.FACE_B),
            RaControlDef(0.8448f, 0.5907f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.X, "△", RaRole.FACE_X),
            RaControlDef(0.7698f, 0.7241f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.Y, "□", RaRole.FACE_Y),
            RaControlDef(0.9396f, 0.1296f, 0.0396f, 0.0444f, RaShape.RECT, RetroPad.START, "START", RaRole.UTIL),
            RaControlDef(0.0604f, 0.1296f, 0.0406f, 0.0426f, RaShape.RECT, RetroPad.SELECT, "SEL", RaRole.UTIL),
            RaControlDef(0.0300f, 0.7593f, 0.0490f, 0.0537f, RaShape.RECT, RetroPad.L1, "L1", RaRole.SHOULDER),
            RaControlDef(0.7188f, 0.9482f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.L1, "L1", RaRole.SHOULDER),
            RaControlDef(0.9700f, 0.5000f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.R1, "R1", RaRole.SHOULDER),
            RaControlDef(0.3250f, 0.8056f, 0.0854f, 0.1519f, RaShape.RADIAL, 0, "", RaRole.ANALOG_L),
            RaControlDef(0.1146f, 0.9482f, 0.0646f, 0.0926f, RaShape.RECT, RetroPad.L1 or RetroPad.R1, "", RaRole.COMBO),
            RaControlDef(0.8000f, 0.6444f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.X or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.8146f, 0.6704f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.X or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.8750f, 0.7778f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8896f, 0.8037f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8000f, 0.8037f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8146f, 0.7778f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8750f, 0.6704f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.X or RetroPad.A, "", RaRole.COMBO),
            RaControlDef(0.8896f, 0.6444f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.X or RetroPad.A, "", RaRole.COMBO),
            ),
        ),
        RaOverlayLayout(
            id = "genesis",
            name = "Genesis 3-Btn",
            systemTag = "Mega Drive",
            source = "gamepads/flat/genesis.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0719f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1990f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.1354f, 0.6648f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.1354f, 0.8907f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0531f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0531f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.7500f, 0.8907f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.Y, "A", RaRole.FACE_Y),
            RaControlDef(0.8396f, 0.8000f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.B, "B", RaRole.FACE_B),
            RaControlDef(0.9375f, 0.7500f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.A, "C", RaRole.FACE_A),
            RaControlDef(0.9396f, 0.5185f, 0.0458f, 0.0389f, RaShape.RECT, RetroPad.START, "START", RaRole.UTIL),
            RaControlDef(0.7885f, 0.8259f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8010f, 0.8649f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8851f, 0.7537f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.B or RetroPad.A, "", RaRole.COMBO),
            RaControlDef(0.8920f, 0.7963f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.B or RetroPad.A, "", RaRole.COMBO),
            ),
        ),
        RaOverlayLayout(
            id = "genesis_6btn",
            name = "Genesis 6-Btn",
            systemTag = "Mega Drive",
            source = "gamepads/flat/genesis.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0719f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1990f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.1354f, 0.6648f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.1354f, 0.8907f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0531f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0531f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.7500f, 0.8907f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.Y, "A", RaRole.FACE_Y),
            RaControlDef(0.8396f, 0.8000f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.B, "B", RaRole.FACE_B),
            RaControlDef(0.9375f, 0.7500f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.A, "C", RaRole.FACE_A),
            RaControlDef(0.7100f, 0.7000f, 0.0454f, 0.0808f, RaShape.RECT, RetroPad.L1, "X", RaRole.SHOULDER),
            RaControlDef(0.8000f, 0.6093f, 0.0454f, 0.0808f, RaShape.RADIAL, RetroPad.X, "Y", RaRole.FACE_X),
            RaControlDef(0.9000f, 0.5593f, 0.0454f, 0.0808f, RaShape.RECT, RetroPad.R1, "Z", RaRole.SHOULDER),
            RaControlDef(0.9396f, 0.3500f, 0.0458f, 0.0389f, RaShape.RECT, RetroPad.START, "START", RaRole.UTIL),
            RaControlDef(0.9650f, 0.1000f, 0.0729f, 0.0926f, RaShape.RECT, RetroPad.SELECT, "MODE", RaRole.UTIL),
            RaControlDef(0.7885f, 0.8259f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8010f, 0.8649f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8851f, 0.7537f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.B or RetroPad.A, "", RaRole.COMBO),
            RaControlDef(0.8920f, 0.7963f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.B or RetroPad.A, "", RaRole.COMBO),
            RaControlDef(0.7537f, 0.6372f, 0.0180f, 0.0269f, RaShape.RADIAL, RetroPad.L1 or RetroPad.X, "", RaRole.COMBO),
            RaControlDef(0.7661f, 0.6721f, 0.0180f, 0.0269f, RaShape.RADIAL, RetroPad.L1 or RetroPad.X, "", RaRole.COMBO),
            RaControlDef(0.8414f, 0.5648f, 0.0180f, 0.0269f, RaShape.RADIAL, RetroPad.X or RetroPad.R1, "", RaRole.COMBO),
            RaControlDef(0.8482f, 0.6037f, 0.0180f, 0.0269f, RaShape.RADIAL, RetroPad.X or RetroPad.R1, "", RaRole.COMBO),
            RaControlDef(0.7234f, 0.8011f, 0.0180f, 0.0285f, RaShape.RADIAL, RetroPad.Y or RetroPad.L1, "", RaRole.COMBO),
            RaControlDef(0.7463f, 0.7896f, 0.0180f, 0.0285f, RaShape.RADIAL, RetroPad.Y or RetroPad.L1, "", RaRole.COMBO),
            RaControlDef(0.8083f, 0.7121f, 0.0180f, 0.0285f, RaShape.RADIAL, RetroPad.B or RetroPad.X, "", RaRole.COMBO),
            RaControlDef(0.8313f, 0.6971f, 0.0180f, 0.0285f, RaShape.RADIAL, RetroPad.B or RetroPad.X, "", RaRole.COMBO),
            RaControlDef(0.9031f, 0.6629f, 0.0180f, 0.0285f, RaShape.RADIAL, RetroPad.A or RetroPad.R1, "", RaRole.COMBO),
            RaControlDef(0.9240f, 0.6464f, 0.0180f, 0.0285f, RaShape.RADIAL, RetroPad.A or RetroPad.R1, "", RaRole.COMBO),
            ),
        ),
        RaOverlayLayout(
            id = "sms",
            name = "Master System",
            systemTag = "SMS / GG",
            source = "gamepads/flat/sms.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0719f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1990f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.1354f, 0.6648f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.1354f, 0.8907f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0531f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0531f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.9167f, 0.8518f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.A, "1", RaRole.FACE_A),
            RaControlDef(0.8021f, 0.8518f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.B, "2", RaRole.FACE_B),
            RaControlDef(0.9375f, 0.6204f, 0.0437f, 0.0426f, RaShape.RECT, RetroPad.START, "START", RaRole.UTIL),
            ),
        ),
        RaOverlayLayout(
            id = "arcade",
            name = "Arcade 4-Btn",
            systemTag = "Arcade",
            source = "gamepads/flat/arcade.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0719f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1990f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.1354f, 0.6648f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.1354f, 0.8907f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0531f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0531f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.8448f, 0.8574f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.B, "B", RaRole.FACE_B),
            RaControlDef(0.9198f, 0.7241f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.A, "A", RaRole.FACE_A),
            RaControlDef(0.7698f, 0.7241f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.Y, "Y", RaRole.FACE_Y),
            RaControlDef(0.8448f, 0.5907f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.X, "X", RaRole.FACE_X),
            RaControlDef(0.9396f, 0.3074f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.START, "P1", RaRole.UTIL),
            RaControlDef(0.0625f, 0.3074f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.SELECT, "COIN", RaRole.UTIL),
            RaControlDef(0.8000f, 0.6444f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.X or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.8146f, 0.6704f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.X or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.8750f, 0.7778f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8896f, 0.8037f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8000f, 0.8037f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8146f, 0.7778f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8750f, 0.6704f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.X or RetroPad.A, "", RaRole.COMBO),
            RaControlDef(0.8896f, 0.6444f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.X or RetroPad.A, "", RaRole.COMBO),
            ),
        ),
        RaOverlayLayout(
            id = "arcade_6btn",
            name = "Arcade 6-Btn",
            systemTag = "Arcade",
            source = "gamepads/flat/arcade.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0719f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1990f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.1354f, 0.6648f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.1354f, 0.8907f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0531f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0531f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.6979f, 0.7000f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.Y, "LP", RaRole.FACE_Y),
            RaControlDef(0.7875f, 0.6093f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.X, "MP", RaRole.FACE_X),
            RaControlDef(0.8854f, 0.5593f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.L1, "HP", RaRole.SHOULDER),
            RaControlDef(0.7500f, 0.8907f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.B, "LK", RaRole.FACE_B),
            RaControlDef(0.8396f, 0.8000f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.A, "MK", RaRole.FACE_A),
            RaControlDef(0.9375f, 0.7500f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.R1, "HK", RaRole.SHOULDER),
            RaControlDef(0.9396f, 0.3074f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.START, "P1", RaRole.UTIL),
            RaControlDef(0.0625f, 0.3074f, 0.0417f, 0.0741f, RaShape.RADIAL, RetroPad.SELECT, "COIN", RaRole.UTIL),
            RaControlDef(0.7365f, 0.6351f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.Y or RetroPad.X, "", RaRole.COMBO),
            RaControlDef(0.7490f, 0.6741f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.Y or RetroPad.X, "", RaRole.COMBO),
            RaControlDef(0.8330f, 0.5630f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.X or RetroPad.L1, "", RaRole.COMBO),
            RaControlDef(0.8399f, 0.6055f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.X or RetroPad.L1, "", RaRole.COMBO),
            RaControlDef(0.7885f, 0.8259f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.B or RetroPad.A, "", RaRole.COMBO),
            RaControlDef(0.8010f, 0.8649f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.B or RetroPad.A, "", RaRole.COMBO),
            RaControlDef(0.8851f, 0.7537f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.A or RetroPad.R1, "", RaRole.COMBO),
            RaControlDef(0.8920f, 0.7963f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.A or RetroPad.R1, "", RaRole.COMBO),
            RaControlDef(0.7146f, 0.8035f, 0.0208f, 0.0370f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.7333f, 0.7873f, 0.0208f, 0.0370f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8031f, 0.7136f, 0.0208f, 0.0370f, RaShape.RADIAL, RetroPad.A or RetroPad.X, "", RaRole.COMBO),
            RaControlDef(0.8240f, 0.6956f, 0.0208f, 0.0370f, RaShape.RADIAL, RetroPad.A or RetroPad.X, "", RaRole.COMBO),
            RaControlDef(0.9010f, 0.6636f, 0.0208f, 0.0370f, RaShape.RADIAL, RetroPad.L1 or RetroPad.R1, "", RaRole.COMBO),
            RaControlDef(0.9219f, 0.6456f, 0.0208f, 0.0370f, RaShape.RADIAL, RetroPad.L1 or RetroPad.R1, "", RaRole.COMBO),
            ),
        ),
        RaOverlayLayout(
            id = "arcade_mini",
            name = "Arcade Minimal",
            systemTag = "Arcade",
            source = "gamepads/arcade-minimal/arcade-minimal.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0437f, 0.8021f, 0.0525f, 0.0875f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1938f, 0.8021f, 0.0525f, 0.0875f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.1184f, 0.6771f, 0.0525f, 0.0875f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.1184f, 0.9271f, 0.0525f, 0.0875f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.9000f, 0.1000f, 0.0638f, 0.1050f, RaShape.RADIAL, RetroPad.START, "P1", RaRole.UTIL),
            RaControlDef(0.9350f, 0.7880f, 0.0638f, 0.1050f, RaShape.RADIAL, RetroPad.R1, "HK", RaRole.SHOULDER),
            RaControlDef(0.7850f, 0.8380f, 0.0638f, 0.1050f, RaShape.RADIAL, RetroPad.A, "MK", RaRole.FACE_A),
            RaControlDef(0.6350f, 0.8910f, 0.0638f, 0.1050f, RaShape.RADIAL, RetroPad.B, "LK", RaRole.FACE_B),
            RaControlDef(0.6150f, 0.6492f, 0.0638f, 0.1050f, RaShape.RADIAL, RetroPad.Y, "LP", RaRole.FACE_Y),
            RaControlDef(0.7600f, 0.5992f, 0.0638f, 0.1050f, RaShape.RADIAL, RetroPad.X, "MP", RaRole.FACE_X),
            RaControlDef(0.9100f, 0.5492f, 0.0638f, 0.1050f, RaShape.RADIAL, RetroPad.L1, "HP", RaRole.SHOULDER),
            RaControlDef(0.0437f, 0.9271f, 0.0312f, 0.0521f, RaShape.RADIAL, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.1938f, 0.6771f, 0.0312f, 0.0521f, RaShape.RADIAL, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0437f, 0.6771f, 0.0312f, 0.0521f, RaShape.RADIAL, RetroPad.UP or RetroPad.LEFT, "", RaRole.COMBO),
            RaControlDef(0.1938f, 0.9271f, 0.0312f, 0.0521f, RaShape.RADIAL, RetroPad.DOWN or RetroPad.RIGHT, "", RaRole.COMBO),
            RaControlDef(0.0600f, 0.1000f, 0.0250f, 0.0417f, RaShape.RADIAL, RetroPad.SELECT, "COIN", RaRole.UTIL),
            RaControlDef(0.1184f, 0.8021f, 0.0800f, 0.1400f, RaShape.RADIAL, 0, "", RaRole.ANALOG_L),
            ),
        ),
        RaOverlayLayout(
            id = "neogeo",
            name = "Neo Geo",
            systemTag = "Neo Geo",
            source = "gamepads/flat/neogeo.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0823f, 0.7593f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.2094f, 0.7593f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.1458f, 0.6463f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.1458f, 0.8722f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0635f, 0.6130f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.2281f, 0.6130f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0635f, 0.9055f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.2281f, 0.9055f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.6450f, 0.8800f, 0.0500f, 0.0889f, RaShape.RECT, RetroPad.B, "B", RaRole.FACE_B),
            RaControlDef(0.7300f, 0.7850f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.A, "A", RaRole.FACE_A),
            RaControlDef(0.8300f, 0.7500f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.Y, "Y", RaRole.FACE_Y),
            RaControlDef(0.9330f, 0.7500f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.X, "X", RaRole.FACE_X),
            RaControlDef(0.9396f, 0.1000f, 0.0417f, 0.0741f, RaShape.RECT, RetroPad.START, "P1", RaRole.UTIL),
            RaControlDef(0.0625f, 0.1000f, 0.0417f, 0.0741f, RaShape.RECT, RetroPad.SELECT, "COIN", RaRole.UTIL),
            RaControlDef(0.6813f, 0.8148f, 0.0180f, 0.0278f, RaShape.RADIAL, RetroPad.B or RetroPad.A, "", RaRole.COMBO),
            RaControlDef(0.6937f, 0.8502f, 0.0180f, 0.0278f, RaShape.RADIAL, RetroPad.B or RetroPad.A, "", RaRole.COMBO),
            RaControlDef(0.7779f, 0.7487f, 0.0180f, 0.0278f, RaShape.RADIAL, RetroPad.A or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.7821f, 0.7863f, 0.0180f, 0.0278f, RaShape.RADIAL, RetroPad.A or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.8815f, 0.7704f, 0.0180f, 0.0278f, RaShape.RADIAL, RetroPad.Y or RetroPad.X, "", RaRole.COMBO),
            RaControlDef(0.8815f, 0.7296f, 0.0180f, 0.0278f, RaShape.RADIAL, RetroPad.Y or RetroPad.X, "", RaRole.COMBO),
            ),
        ),
        RaOverlayLayout(
            id = "dreamcast",
            name = "Dreamcast",
            systemTag = "DC",
            source = "gamepads/flat/dreamcast.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0719f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1990f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.1354f, 0.6648f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.1354f, 0.8907f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0531f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0531f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.9198f, 0.7241f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.A, "A", RaRole.FACE_A),
            RaControlDef(0.8448f, 0.8574f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.B, "B", RaRole.FACE_B),
            RaControlDef(0.8448f, 0.5907f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.X, "X", RaRole.FACE_X),
            RaControlDef(0.7698f, 0.7241f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.Y, "Y", RaRole.FACE_Y),
            RaControlDef(0.9375f, 0.2500f, 0.0396f, 0.0704f, RaShape.RECT, RetroPad.START, "START", RaRole.UTIL),
            RaControlDef(0.0300f, 0.4407f, 0.0521f, 0.0926f, RaShape.RADIAL, RetroPad.SELECT, "SEL", RaRole.UTIL),
            RaControlDef(0.7188f, 0.9482f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.L2, "L2", RaRole.SHOULDER),
            RaControlDef(0.9700f, 0.5000f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.R2, "R2", RaRole.SHOULDER),
            RaControlDef(0.5844f, 0.9482f, 0.0542f, 0.0926f, RaShape.RECT, RetroPad.L2 or RetroPad.R2, "", RaRole.COMBO),
            RaControlDef(0.8000f, 0.6444f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.X or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.8146f, 0.6704f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.X or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.8750f, 0.7778f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8896f, 0.8037f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8000f, 0.8037f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8146f, 0.7778f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8750f, 0.6704f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.X or RetroPad.A, "", RaRole.COMBO),
            RaControlDef(0.8896f, 0.6444f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.X or RetroPad.A, "", RaRole.COMBO),
            RaControlDef(0.1500f, 0.1700f, 0.0854f, 0.1519f, RaShape.RADIAL, 0, "", RaRole.ANALOG_L),
            ),
        ),
        RaOverlayLayout(
            id = "saturn",
            name = "Sega Saturn",
            systemTag = "Saturn",
            source = "gamepads/flat/saturn.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0719f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1990f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.1354f, 0.6648f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.1354f, 0.8907f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0531f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0531f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.7500f, 0.8907f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.Y, "A", RaRole.FACE_Y),
            RaControlDef(0.8396f, 0.8000f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.B, "B", RaRole.FACE_B),
            RaControlDef(0.9375f, 0.7500f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.A, "C", RaRole.FACE_A),
            RaControlDef(0.7100f, 0.7000f, 0.0454f, 0.0808f, RaShape.RECT, RetroPad.L1, "X", RaRole.SHOULDER),
            RaControlDef(0.8000f, 0.6093f, 0.0454f, 0.0808f, RaShape.RADIAL, RetroPad.X, "Y", RaRole.FACE_X),
            RaControlDef(0.9000f, 0.5593f, 0.0454f, 0.0808f, RaShape.RECT, RetroPad.R1, "Z", RaRole.SHOULDER),
            RaControlDef(0.9396f, 0.0889f, 0.0458f, 0.0389f, RaShape.RECT, RetroPad.START, "START", RaRole.UTIL),
            RaControlDef(0.7885f, 0.8259f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8010f, 0.8649f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8851f, 0.7537f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.B or RetroPad.A, "", RaRole.COMBO),
            RaControlDef(0.8920f, 0.7963f, 0.0180f, 0.0296f, RaShape.RADIAL, RetroPad.B or RetroPad.A, "", RaRole.COMBO),
            RaControlDef(0.7537f, 0.6372f, 0.0180f, 0.0269f, RaShape.RADIAL, RetroPad.L1 or RetroPad.X, "", RaRole.COMBO),
            RaControlDef(0.7661f, 0.6721f, 0.0180f, 0.0269f, RaShape.RADIAL, RetroPad.L1 or RetroPad.X, "", RaRole.COMBO),
            RaControlDef(0.8414f, 0.5648f, 0.0180f, 0.0269f, RaShape.RADIAL, RetroPad.X or RetroPad.R1, "", RaRole.COMBO),
            RaControlDef(0.8482f, 0.6037f, 0.0180f, 0.0269f, RaShape.RADIAL, RetroPad.X or RetroPad.R1, "", RaRole.COMBO),
            RaControlDef(0.7234f, 0.8011f, 0.0180f, 0.0285f, RaShape.RADIAL, RetroPad.Y or RetroPad.L1, "", RaRole.COMBO),
            RaControlDef(0.7463f, 0.7896f, 0.0180f, 0.0285f, RaShape.RADIAL, RetroPad.Y or RetroPad.L1, "", RaRole.COMBO),
            RaControlDef(0.8083f, 0.7121f, 0.0180f, 0.0285f, RaShape.RADIAL, RetroPad.B or RetroPad.X, "", RaRole.COMBO),
            RaControlDef(0.8313f, 0.6971f, 0.0180f, 0.0285f, RaShape.RADIAL, RetroPad.B or RetroPad.X, "", RaRole.COMBO),
            RaControlDef(0.9031f, 0.6629f, 0.0180f, 0.0285f, RaShape.RADIAL, RetroPad.A or RetroPad.R1, "", RaRole.COMBO),
            RaControlDef(0.9240f, 0.6464f, 0.0180f, 0.0285f, RaShape.RADIAL, RetroPad.A or RetroPad.R1, "", RaRole.COMBO),
            RaControlDef(0.0300f, 0.3000f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.L2, "L2", RaRole.SHOULDER),
            RaControlDef(0.9700f, 0.3000f, 0.0521f, 0.0926f, RaShape.RECT, RetroPad.R2, "R2", RaRole.SHOULDER),
            ),
        ),
        RaOverlayLayout(
            id = "tg16",
            name = "TurboGrafx-16",
            systemTag = "PCE / TG16",
            source = "gamepads/flat/turbografx-16.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0719f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1990f, 0.7778f, 0.0536f, 0.0815f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.1354f, 0.6648f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.1354f, 0.8907f, 0.0458f, 0.0954f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0531f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.6315f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0531f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.2177f, 0.9241f, 0.0365f, 0.0648f, RaShape.RECT, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.9167f, 0.8518f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.A, "I", RaRole.FACE_A),
            RaControlDef(0.8021f, 0.8518f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.B, "II", RaRole.FACE_B),
            RaControlDef(0.9375f, 0.6204f, 0.0458f, 0.0389f, RaShape.RECT, RetroPad.START, "RUN", RaRole.UTIL),
            RaControlDef(0.0625f, 0.4518f, 0.0458f, 0.0389f, RaShape.RECT, RetroPad.SELECT, "SEL", RaRole.UTIL),
            ),
        ),
        RaOverlayLayout(
            id = "wonderswan",
            name = "WonderSwan",
            systemTag = "WS",
            source = "gamepads/flat/wonderswan.cfg",
            portrait = false,
            controls = listOf(
            RaControlDef(0.0719f, 0.7778f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.1990f, 0.7778f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.1354f, 0.6648f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.1354f, 0.8907f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0964f, 0.7083f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.1109f, 0.7343f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0818f, 0.6824f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0599f, 0.6435f, 0.0260f, 0.0463f, RaShape.RADIAL, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.1599f, 0.7343f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.1745f, 0.7083f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.1891f, 0.6824f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.2109f, 0.6435f, 0.0260f, 0.0463f, RaShape.RADIAL, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.0964f, 0.8472f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.1109f, 0.8213f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.0818f, 0.8731f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.0599f, 0.9120f, 0.0260f, 0.0463f, RaShape.RADIAL, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.1599f, 0.8213f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.1745f, 0.8472f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.1891f, 0.8731f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.2109f, 0.9120f, 0.0260f, 0.0463f, RaShape.RADIAL, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.0719f, 0.2222f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.L1, "L", RaRole.SHOULDER),
            RaControlDef(0.1990f, 0.2222f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.R1, "R", RaRole.SHOULDER),
            RaControlDef(0.1354f, 0.1092f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.R2, "R2", RaRole.SHOULDER),
            RaControlDef(0.1354f, 0.3352f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.L2, "L2", RaRole.SHOULDER),
            RaControlDef(0.0964f, 0.1528f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.L1 or RetroPad.R2, "", RaRole.COMBO),
            RaControlDef(0.1109f, 0.1787f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.L1 or RetroPad.R2, "", RaRole.COMBO),
            RaControlDef(0.0818f, 0.1268f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.L1 or RetroPad.R2, "", RaRole.COMBO),
            RaControlDef(0.0599f, 0.0880f, 0.0260f, 0.0463f, RaShape.RADIAL, RetroPad.L1 or RetroPad.R2, "", RaRole.COMBO),
            RaControlDef(0.1599f, 0.1787f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.R1 or RetroPad.R2, "", RaRole.COMBO),
            RaControlDef(0.1745f, 0.1528f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.R1 or RetroPad.R2, "", RaRole.COMBO),
            RaControlDef(0.1891f, 0.1268f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.R1 or RetroPad.R2, "", RaRole.COMBO),
            RaControlDef(0.2109f, 0.0880f, 0.0260f, 0.0463f, RaShape.RADIAL, RetroPad.R1 or RetroPad.R2, "", RaRole.COMBO),
            RaControlDef(0.0964f, 0.2917f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.L1 or RetroPad.L2, "", RaRole.COMBO),
            RaControlDef(0.1109f, 0.2657f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.L1 or RetroPad.L2, "", RaRole.COMBO),
            RaControlDef(0.0818f, 0.3176f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.L1 or RetroPad.L2, "", RaRole.COMBO),
            RaControlDef(0.0599f, 0.3565f, 0.0260f, 0.0463f, RaShape.RADIAL, RetroPad.L1 or RetroPad.L2, "", RaRole.COMBO),
            RaControlDef(0.1599f, 0.2657f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.R1 or RetroPad.L2, "", RaRole.COMBO),
            RaControlDef(0.1745f, 0.2917f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.R1 or RetroPad.L2, "", RaRole.COMBO),
            RaControlDef(0.1891f, 0.3176f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.R1 or RetroPad.L2, "", RaRole.COMBO),
            RaControlDef(0.2109f, 0.3565f, 0.0260f, 0.0463f, RaShape.RADIAL, RetroPad.R1 or RetroPad.L2, "", RaRole.COMBO),
            RaControlDef(0.9229f, 0.7685f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.A, "A", RaRole.FACE_A),
            RaControlDef(0.8594f, 0.8815f, 0.0500f, 0.0889f, RaShape.RADIAL, RetroPad.B, "B", RaRole.FACE_B),
            RaControlDef(0.8839f, 0.8120f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8984f, 0.8380f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.9130f, 0.8639f, 0.0180f, 0.0240f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.3594f, 0.9185f, 0.0458f, 0.0389f, RaShape.RECT, RetroPad.START, "START", RaRole.UTIL),
            ),
        ),
        RaOverlayLayout(
            id = "nds_portrait",
            name = "NDS Portrait",
            systemTag = "NDS",
            source = "gamepads/neo-ds-portrait/neo-ds-portrait.cfg",
            portrait = true,
            controls = listOf(
            RaControlDef(0.2161f, 0.9533f, 0.0612f, 0.0425f, RaShape.RECT, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.1291f, 0.9044f, 0.0755f, 0.0344f, RaShape.RECT, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.3031f, 0.9044f, 0.0755f, 0.0344f, RaShape.RECT, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.2161f, 0.8555f, 0.0612f, 0.0425f, RaShape.RECT, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.2161f, 0.9600f, 0.0612f, 0.0240f, RaShape.RECT, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.0913f, 0.9044f, 0.0378f, 0.0344f, RaShape.RECT, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.3408f, 0.9344f, 0.0378f, 0.0344f, RaShape.RECT, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.2161f, 0.8342f, 0.0612f, 0.0240f, RaShape.RECT, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.0966f, 0.9600f, 0.0430f, 0.0242f, RaShape.RECT, RetroPad.DOWN or RetroPad.LEFT, "", RaRole.COMBO),
            RaControlDef(0.3356f, 0.9600f, 0.0430f, 0.0242f, RaShape.RECT, RetroPad.DOWN or RetroPad.RIGHT, "", RaRole.COMBO),
            RaControlDef(0.0966f, 0.8372f, 0.0430f, 0.0242f, RaShape.RECT, RetroPad.UP or RetroPad.LEFT, "", RaRole.COMBO),
            RaControlDef(0.3356f, 0.8372f, 0.0430f, 0.0242f, RaShape.RECT, RetroPad.UP or RetroPad.RIGHT, "", RaRole.COMBO),
            RaControlDef(0.8853f, 0.9044f, 0.0612f, 0.0344f, RaShape.RECT, RetroPad.A, "A", RaRole.FACE_A),
            RaControlDef(0.7839f, 0.9600f, 0.0612f, 0.0344f, RaShape.RECT, RetroPad.B, "B", RaRole.FACE_B),
            RaControlDef(0.7839f, 0.8474f, 0.0612f, 0.0344f, RaShape.RECT, RetroPad.X, "X", RaRole.FACE_X),
            RaControlDef(0.6826f, 0.9044f, 0.0612f, 0.0344f, RaShape.RECT, RetroPad.Y, "Y", RaRole.FACE_Y),
            RaControlDef(0.4200f, 0.9600f, 0.0535f, 0.0240f, RaShape.RECT, RetroPad.SELECT, "SEL", RaRole.UTIL),
            RaControlDef(0.5800f, 0.9600f, 0.0535f, 0.0240f, RaShape.RECT, RetroPad.START, "START", RaRole.UTIL),
            RaControlDef(0.2000f, 0.7700f, 0.1400f, 0.0240f, RaShape.RECT, RetroPad.L1, "L", RaRole.SHOULDER),
            RaControlDef(0.8000f, 0.7700f, 0.1400f, 0.0240f, RaShape.RECT, RetroPad.R1, "R", RaRole.SHOULDER),
            RaControlDef(0.9600f, 0.9600f, 0.0382f, 0.0240f, RaShape.RADIAL, 0, "FF", RaRole.FF),
            RaControlDef(0.5000f, 0.7700f, 0.0382f, 0.0240f, RaShape.RADIAL, 0, "MENU", RaRole.MENU),
            RaControlDef(0.7193f, 0.7967f, 0.0247f, 0.0240f, RaShape.RADIAL, RetroPad.X or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.7446f, 0.8144f, 0.0247f, 0.0240f, RaShape.RADIAL, RetroPad.X or RetroPad.Y, "", RaRole.COMBO),
            RaControlDef(0.8269f, 0.8580f, 0.0247f, 0.0240f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8471f, 0.8757f, 0.0247f, 0.0240f, RaShape.RADIAL, RetroPad.A or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.7227f, 0.8711f, 0.0247f, 0.0240f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.7429f, 0.8580f, 0.0247f, 0.0240f, RaShape.RADIAL, RetroPad.Y or RetroPad.B, "", RaRole.COMBO),
            RaControlDef(0.8286f, 0.8110f, 0.0247f, 0.0240f, RaShape.RADIAL, RetroPad.X or RetroPad.A, "", RaRole.COMBO),
            RaControlDef(0.8479f, 0.7967f, 0.0247f, 0.0240f, RaShape.RADIAL, RetroPad.X or RetroPad.A, "", RaRole.COMBO),
            ),
        ),
        RaOverlayLayout(
            id = "one_hand",
            name = "One-Handed",
            systemTag = "Portrait",
            source = "gamepads/flat/one-handed-v2.cfg",
            portrait = true,
            controls = listOf(
            RaControlDef(0.9296f, 0.5000f, 0.0823f, 0.0463f, RaShape.RADIAL, RetroPad.A, "A", RaRole.FACE_A),
            RaControlDef(0.6852f, 0.6381f, 0.0823f, 0.0463f, RaShape.RADIAL, RetroPad.B, "B", RaRole.FACE_B),
            RaControlDef(0.6852f, 0.3619f, 0.0823f, 0.0463f, RaShape.RADIAL, RetroPad.X, "X", RaRole.FACE_X),
            RaControlDef(0.4407f, 0.5000f, 0.0823f, 0.0463f, RaShape.RADIAL, RetroPad.Y, "Y", RaRole.FACE_Y),
            RaControlDef(0.9296f, 0.6381f, 0.0722f, 0.0406f, RaShape.RECT, RetroPad.START, "START", RaRole.UTIL),
            RaControlDef(0.4407f, 0.6381f, 0.0722f, 0.0406f, RaShape.RECT, RetroPad.SELECT, "SEL", RaRole.UTIL),
            RaControlDef(0.4407f, 0.4200f, 0.0678f, 0.0255f, RaShape.RECT, RetroPad.L1, "L", RaRole.SHOULDER),
            RaControlDef(0.9296f, 0.4200f, 0.0678f, 0.0255f, RaShape.RECT, RetroPad.R1, "R", RaRole.SHOULDER),
            RaControlDef(0.6852f, 0.9367f, 0.0463f, 0.0261f, RaShape.RADIAL, 0, "MENU", RaRole.MENU),
            RaControlDef(0.9296f, 0.8367f, 0.0463f, 0.0261f, RaShape.RADIAL, 0, "FF", RaRole.FF),
            RaControlDef(0.4407f, 0.8367f, 0.0463f, 0.0261f, RaShape.RADIAL, 0, "SAVE", RaRole.SAVE),
            RaControlDef(0.9296f, 0.9367f, 0.0463f, 0.0261f, RaShape.RADIAL, 0, "SLOW", RaRole.SLOW),
            RaControlDef(0.4407f, 0.9367f, 0.0463f, 0.0261f, RaShape.RADIAL, 0, "LOAD", RaRole.LOAD),
            RaControlDef(0.5630f, 0.7374f, 0.0722f, 0.0406f, RaShape.RADIAL, 0, "", RaRole.ANALOG_L),
            RaControlDef(0.4407f, 0.3601f, 0.0678f, 0.0255f, RaShape.RADIAL, RetroPad.L2, "L2", RaRole.SHOULDER),
            RaControlDef(0.9296f, 0.3601f, 0.0678f, 0.0255f, RaShape.RADIAL, RetroPad.R2, "R2", RaRole.SHOULDER),
            RaControlDef(0.8074f, 0.7374f, 0.0722f, 0.0406f, RaShape.RADIAL, 0, "", RaRole.ANALOG_R),
            RaControlDef(0.6852f, 0.4469f, 0.0685f, 0.0448f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
            RaControlDef(0.6852f, 0.5531f, 0.0685f, 0.0448f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
            RaControlDef(0.5907f, 0.5000f, 0.0796f, 0.0385f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
            RaControlDef(0.7796f, 0.5000f, 0.0796f, 0.0385f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
            RaControlDef(0.8074f, 0.4313f, 0.0537f, 0.0302f, RaShape.RECT, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.5630f, 0.4313f, 0.0537f, 0.0302f, RaShape.RECT, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
            RaControlDef(0.8074f, 0.5687f, 0.0537f, 0.0302f, RaShape.RECT, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
            RaControlDef(0.5630f, 0.5687f, 0.0537f, 0.0302f, RaShape.RECT, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
            ),
        ),
    )

    val TRACK_FUSION_EXTRAS: List<RaOverlayLayout> = listOf(
        RaOverlayLayout(
            id = "tf_aero_pro",
            name = "TF Aero Pro",
            systemTag = "Track Fusion",
            source = "Track Fusion Original",
            portrait = false,
            controls = listOf(
                RaControlDef(0.115f, 0.72f, 0.082f, 0.145f, RaShape.RADIAL, 0, "", RaRole.ANALOG_L),
                RaControlDef(0.085f, 0.25f, 0.056f, 0.056f, RaShape.RECT, RetroPad.L1, "L1", RaRole.SHOULDER),
                RaControlDef(0.085f, 0.38f, 0.056f, 0.052f, RaShape.RECT, RetroPad.L2, "L2", RaRole.SHOULDER),
                RaControlDef(0.915f, 0.25f, 0.056f, 0.056f, RaShape.RECT, RetroPad.R1, "R1", RaRole.SHOULDER),
                RaControlDef(0.915f, 0.38f, 0.056f, 0.052f, RaShape.RECT, RetroPad.R2, "R2", RaRole.SHOULDER),
                RaControlDef(0.915f, 0.71f, 0.048f, 0.085f, RaShape.RADIAL, RetroPad.A, "A", RaRole.FACE_A),
                RaControlDef(0.840f, 0.83f, 0.048f, 0.085f, RaShape.RADIAL, RetroPad.B, "B", RaRole.FACE_B),
                RaControlDef(0.840f, 0.59f, 0.048f, 0.085f, RaShape.RADIAL, RetroPad.X, "X", RaRole.FACE_X),
                RaControlDef(0.765f, 0.71f, 0.048f, 0.085f, RaShape.RADIAL, RetroPad.Y, "Y", RaRole.FACE_Y),
                RaControlDef(0.39f, 0.90f, 0.044f, 0.040f, RaShape.RECT, RetroPad.SELECT, "SEL", RaRole.UTIL),
                RaControlDef(0.61f, 0.90f, 0.044f, 0.040f, RaShape.RECT, RetroPad.START, "START", RaRole.UTIL),
                RaControlDef(0.45f, 0.12f, 0.040f, 0.036f, RaShape.RECT, 0, "SAVE", RaRole.SAVE),
                RaControlDef(0.55f, 0.12f, 0.040f, 0.036f, RaShape.RECT, 0, "LOAD", RaRole.LOAD),
                RaControlDef(0.24f, 0.12f, 0.038f, 0.036f, RaShape.RECT, 0, "FF", RaRole.FF),
            ),
        ),
        RaOverlayLayout(
            id = "tf_crystal",
            name = "TF Frutiger Crystal",
            systemTag = "Track Fusion",
            source = "Track Fusion Original",
            portrait = false,
            controls = listOf(
                RaControlDef(0.068f, 0.73f, 0.048f, 0.076f, RaShape.RADIAL, RetroPad.LEFT, "◄", RaRole.DPAD),
                RaControlDef(0.184f, 0.73f, 0.048f, 0.076f, RaShape.RADIAL, RetroPad.RIGHT, "►", RaRole.DPAD),
                RaControlDef(0.126f, 0.62f, 0.044f, 0.082f, RaShape.RADIAL, RetroPad.UP, "▲", RaRole.DPAD),
                RaControlDef(0.126f, 0.84f, 0.044f, 0.082f, RaShape.RADIAL, RetroPad.DOWN, "▼", RaRole.DPAD),
                RaControlDef(0.068f, 0.62f, 0.034f, 0.056f, RaShape.RECT, RetroPad.LEFT or RetroPad.UP, "", RaRole.COMBO),
                RaControlDef(0.184f, 0.62f, 0.034f, 0.056f, RaShape.RECT, RetroPad.RIGHT or RetroPad.UP, "", RaRole.COMBO),
                RaControlDef(0.068f, 0.84f, 0.034f, 0.056f, RaShape.RECT, RetroPad.LEFT or RetroPad.DOWN, "", RaRole.COMBO),
                RaControlDef(0.184f, 0.84f, 0.034f, 0.056f, RaShape.RECT, RetroPad.RIGHT or RetroPad.DOWN, "", RaRole.COMBO),
                RaControlDef(0.915f, 0.72f, 0.050f, 0.088f, RaShape.RADIAL, RetroPad.A, "A", RaRole.FACE_A),
                RaControlDef(0.835f, 0.83f, 0.050f, 0.088f, RaShape.RADIAL, RetroPad.B, "B", RaRole.FACE_B),
                RaControlDef(0.835f, 0.61f, 0.046f, 0.080f, RaShape.RADIAL, RetroPad.X, "X", RaRole.FACE_X),
                RaControlDef(0.755f, 0.72f, 0.046f, 0.080f, RaShape.RADIAL, RetroPad.Y, "Y", RaRole.FACE_Y),
                RaControlDef(0.085f, 0.24f, 0.056f, 0.054f, RaShape.RECT, RetroPad.L1, "L", RaRole.SHOULDER),
                RaControlDef(0.915f, 0.24f, 0.056f, 0.054f, RaShape.RECT, RetroPad.R1, "R", RaRole.SHOULDER),
                RaControlDef(0.41f, 0.90f, 0.046f, 0.040f, RaShape.RECT, RetroPad.SELECT, "SEL", RaRole.UTIL),
                RaControlDef(0.59f, 0.90f, 0.046f, 0.040f, RaShape.RECT, RetroPad.START, "STA", RaRole.UTIL),
            ),
        ),
        RaOverlayLayout(
            id = "tf_rhythm4",
            name = "TF Rhythm 4-Key",
            systemTag = "Rhythm",
            source = "Track Fusion Original",
            portrait = false,
            controls = listOf(
                RaControlDef(0.11f, 0.80f, 0.072f, 0.145f, RaShape.RECT, RetroPad.LEFT, "◄", RaRole.DPAD),
                RaControlDef(0.27f, 0.80f, 0.072f, 0.145f, RaShape.RECT, RetroPad.DOWN, "▼", RaRole.DPAD),
                RaControlDef(0.73f, 0.80f, 0.072f, 0.145f, RaShape.RECT, RetroPad.UP, "▲", RaRole.FACE_X),
                RaControlDef(0.89f, 0.80f, 0.072f, 0.145f, RaShape.RECT, RetroPad.RIGHT, "►", RaRole.FACE_A),
                RaControlDef(0.11f, 0.56f, 0.056f, 0.070f, RaShape.RECT, RetroPad.B, "B", RaRole.FACE_B),
                RaControlDef(0.89f, 0.56f, 0.056f, 0.070f, RaShape.RECT, RetroPad.A, "A", RaRole.FACE_A),
                RaControlDef(0.44f, 0.90f, 0.044f, 0.038f, RaShape.RECT, RetroPad.SELECT, "SEL", RaRole.UTIL),
                RaControlDef(0.56f, 0.90f, 0.044f, 0.038f, RaShape.RECT, RetroPad.START, "STA", RaRole.UTIL),
            ),
        ),
        RaOverlayLayout(
            id = "tf_minimal_ghost",
            name = "TF Minimal Ghost",
            systemTag = "Minimal",
            source = "Track Fusion Original",
            portrait = false,
            controls = listOf(
                RaControlDef(0.11f, 0.78f, 0.076f, 0.132f, RaShape.RADIAL, 0, "", RaRole.ANALOG_L),
                RaControlDef(0.91f, 0.77f, 0.052f, 0.092f, RaShape.RADIAL, RetroPad.A, "A", RaRole.FACE_A),
                RaControlDef(0.80f, 0.84f, 0.052f, 0.092f, RaShape.RADIAL, RetroPad.B, "B", RaRole.FACE_B),
                RaControlDef(0.42f, 0.92f, 0.040f, 0.034f, RaShape.RECT, RetroPad.SELECT, "SEL", RaRole.UTIL),
                RaControlDef(0.58f, 0.92f, 0.040f, 0.034f, RaShape.RECT, RetroPad.START, "STA", RaRole.UTIL),
            ),
        ),
    )

    val ALL_LAYOUTS: List<RaOverlayLayout> = RETROARCH_LAYOUTS + TRACK_FUSION_EXTRAS

    fun byId(id: String): RaOverlayLayout? = ALL_LAYOUTS.firstOrNull { it.id == id }

    fun autoLayoutFor(systemId: String, fileName: String): RaOverlayLayout {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val id = when {
            ext == "nes" || ext == "fds" || ext == "unif" || systemId == "fceumm" -> "nes"
            ext == "sfc" || ext == "smc" || systemId == "snes9x" -> "snes"
            ext == "gba" || systemId == "mgba" -> "gba"
            ext == "gb" || ext == "gbc" || systemId == "gambatte" -> "gameboy"
            ext in setOf("n64", "z64", "v64") || systemId == "mupen64" -> "n64_analog"
            ext in setOf("md", "gen") || systemId == "genesis" -> "genesis_6btn"
            ext in setOf("sms", "gg") -> "sms"
            ext in setOf("bin", "cue", "chd", "pbp", "iso") || systemId == "pcsx" -> "psx"
            ext == "nds" || systemId == "melonds" -> "nds_portrait"
            else -> "neo_retropad"
        }
        return byId(id) ?: ALL_LAYOUTS.first()
    }

    fun resolve(overlayId: String, systemId: String, fileName: String): RaOverlayLayout =
        if (overlayId == "auto" || overlayId.isBlank()) autoLayoutFor(systemId, fileName)
        else byId(overlayId) ?: autoLayoutFor(systemId, fileName)
}

@Composable
fun RetroArchOverlayPad(
    layout: RaOverlayLayout,
    prefs: TouchControlPrefs,
    onInputChanged: (TouchInputState) -> Unit,
    actions: RaPadActions = RaPadActions(),
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val measurer = rememberTextMeasurer()
    val tex = OverlayTexture.byId(prefs.textureId)
    val palette = remember(tex) { paletteFor(tex) }
    val currentOnInput by rememberUpdatedState(onInputChanged)
    val currentActions by rememberUpdatedState(actions)
    val currentPrefs by rememberUpdatedState(prefs)
    val currentLayout by rememberUpdatedState(layout)

    var pressedMask by remember { mutableStateOf(0) }
    var activeUtility by remember { mutableStateOf<RaRole?>(null) }
    var analogL by remember { mutableStateOf(Offset.Zero) }
    var analogR by remember { mutableStateOf(Offset.Zero) }

    // Margin offsets shift the side edges inward / bottom slightly upward safely
    val edgeShiftPx = with(LocalDensity.current) { ((prefs.edgeMarginDp - 16f) * 0.45f).dp.toPx() }
    val bottomShiftPx = with(LocalDensity.current) { ((prefs.bottomMarginDp - 44f) * 0.35f).dp.toPx() }

    val controls = remember(layout, prefs.showShoulders) {
        if (prefs.showShoulders) layout.controls
        else layout.controls.filterNot { it.role == RaRole.SHOULDER }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(currentLayout.id, currentPrefs.controlScale, currentPrefs.showShoulders) {
                val activePtrs = mutableMapOf<PointerId, Pair<Int, Offset>>()
                var analogLPtr: PointerId? = null
                var analogRPtr: PointerId? = null
                var lastMask = 0
                var lastUtil: RaRole? = null

                fun centerOf(c: RaControlDef): Offset {
                    val shiftX = if (c.x < 0.42f) edgeShiftPx else if (c.x > 0.58f) -edgeShiftPx else 0f
                    val shiftY = if (c.y > 0.5f) -bottomShiftPx else 0f
                    return Offset(c.x * size.width + shiftX, c.y * size.height + shiftY)
                }

                fun halfSizeOf(c: RaControlDef): Pair<Float, Float> {
                    val s = currentPrefs.controlScale.coerceIn(0.70f, 1.40f)
                    return (c.rx * size.width * s) to (c.ry * size.height * s)
                }

                fun hitControl(pt: Offset): RaControlDef? {
                    // Check exact visible buttons first, combos as fallback for seamless diagonal rolling
                    var best: RaControlDef? = null
                    var bestDist = Float.MAX_VALUE
                    for (c in controls) {
                        val ctr = centerOf(c)
                        val (hw, hh) = halfSizeOf(c)
                        val dx = abs(pt.x - ctr.x)
                        val dy = abs(pt.y - ctr.y)
                        val hit = if (c.shape == RaShape.RECT) {
                            dx <= hw * 1.15f && dy <= hh * 1.15f
                        } else {
                            val r = max(hw, hh) * 1.15f
                            hypot(dx, dy) <= r
                        }
                        if (hit) {
                            val score = hypot(dx, dy) + if (c.role == RaRole.COMBO) 24f else 0f
                            if (score < bestDist) {
                                bestDist = score
                                best = c
                            }
                        }
                    }
                    return best
                }

                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        var nextMask = 0
                        var nextAL = Offset.Zero
                        var nextAR = Offset.Zero
                        var nextUtil: RaRole? = null

                        for (change in event.changes) {
                            val id = change.id
                            if (!change.pressed) {
                                activePtrs.remove(id)
                                if (analogLPtr == id) analogLPtr = null
                                if (analogRPtr == id) analogRPtr = null
                                continue
                            }

                            // Existing analog pointer stays locked smoothly
                            if (analogLPtr == id) {
                                val stick = controls.firstOrNull { it.role == RaRole.ANALOG_L }
                                if (stick != null) {
                                    val ctr = centerOf(stick)
                                    val maxR = max(halfSizeOf(stick).first, halfSizeOf(stick).second) * 0.72f
                                    val d = change.position - ctr
                                    val len = hypot(d.x, d.y)
                                    val cl = if (len > maxR && len > 0f) d * (maxR / len) else d
                                    nextAL = Offset((cl.x / maxR).coerceIn(-1f, 1f), (cl.y / maxR).coerceIn(-1f, 1f))
                                    // Digital threshold fallback for 8-bit/16-bit cores
                                    if (nextAL.x < -0.35f) nextMask = nextMask or RetroPad.LEFT
                                    if (nextAL.x > 0.35f) nextMask = nextMask or RetroPad.RIGHT
                                    if (nextAL.y < -0.35f) nextMask = nextMask or RetroPad.UP
                                    if (nextAL.y > 0.35f) nextMask = nextMask or RetroPad.DOWN
                                    change.consume()
                                    continue
                                }
                            }
                            if (analogRPtr == id) {
                                val stick = controls.firstOrNull { it.role == RaRole.ANALOG_R }
                                if (stick != null) {
                                    val ctr = centerOf(stick)
                                    val maxR = max(halfSizeOf(stick).first, halfSizeOf(stick).second) * 0.72f
                                    val d = change.position - ctr
                                    val len = hypot(d.x, d.y)
                                    val cl = if (len > maxR && len > 0f) d * (maxR / len) else d
                                    nextAR = Offset((cl.x / maxR).coerceIn(-1f, 1f), (cl.y / maxR).coerceIn(-1f, 1f))
                                    change.consume()
                                    continue
                                }
                            }

                            val hit = hitControl(change.position)
                            if (hit != null) {
                                change.consume()
                                when (hit.role) {
                                    RaRole.ANALOG_L -> {
                                        analogLPtr = id
                                        val ctr = centerOf(hit)
                                        val maxR = max(halfSizeOf(hit).first, halfSizeOf(hit).second) * 0.72f
                                        val d = change.position - ctr
                                        val len = hypot(d.x, d.y)
                                        val cl = if (len > maxR && len > 0f) d * (maxR / len) else d
                                        nextAL = Offset((cl.x / maxR).coerceIn(-1f, 1f), (cl.y / maxR).coerceIn(-1f, 1f))
                                    }
                                    RaRole.ANALOG_R -> {
                                        analogRPtr = id
                                        val ctr = centerOf(hit)
                                        val maxR = max(halfSizeOf(hit).first, halfSizeOf(hit).second) * 0.72f
                                        val d = change.position - ctr
                                        val len = hypot(d.x, d.y)
                                        val cl = if (len > maxR && len > 0f) d * (maxR / len) else d
                                        nextAR = Offset((cl.x / maxR).coerceIn(-1f, 1f), (cl.y / maxR).coerceIn(-1f, 1f))
                                    }
                                    RaRole.MENU, RaRole.FF, RaRole.SLOW, RaRole.SAVE, RaRole.LOAD -> {
                                        nextUtil = hit.role
                                    }
                                    else -> {
                                        nextMask = nextMask or hit.mask
                                        activePtrs[id] = hit.mask to change.position
                                    }
                                }
                            }
                        }

                        // Fire utility action once on press edge
                        if (nextUtil != null && nextUtil != lastUtil) {
                            if (currentPrefs.hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            when (nextUtil) {
                                RaRole.MENU -> currentActions.onMenu()
                                RaRole.FF -> currentActions.onFastForward()
                                RaRole.SLOW -> currentActions.onSlowMotion()
                                RaRole.SAVE -> currentActions.onSaveState()
                                RaRole.LOAD -> currentActions.onLoadState()
                                else -> {}
                            }
                        }
                        lastUtil = nextUtil
                        activeUtility = nextUtil

                        if (nextMask != lastMask && (nextMask and lastMask.inv()) != 0 && currentPrefs.hapticsOn) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        val changed = nextMask != lastMask || nextAL != analogL || nextAR != analogR
                        lastMask = nextMask
                        pressedMask = nextMask
                        analogL = nextAL
                        analogR = nextAR
                        if (changed) {
                            currentOnInput(TouchInputState(nextMask, nextAL.x, nextAL.y))
                        }
                    }
                }
            },
    ) {
        val opacity = prefs.controlOpacity.coerceIn(0.20f, 1.0f)
        val scale = prefs.controlScale.coerceIn(0.70f, 1.40f)

        for (c in controls) {
            if (c.role == RaRole.COMBO) continue
            val shiftX = if (c.x < 0.42f) edgeShiftPx else if (c.x > 0.58f) -edgeShiftPx else 0f
            val shiftY = if (c.y > 0.5f) -bottomShiftPx else 0f
            val ctr = Offset(c.x * size.width + shiftX, c.y * size.height + shiftY)
            val hw = c.rx * size.width * scale
            val hh = c.ry * size.height * scale
            val isPressed = when (c.role) {
                RaRole.MENU, RaRole.FF, RaRole.SLOW, RaRole.SAVE, RaRole.LOAD -> activeUtility == c.role
                RaRole.ANALOG_L -> analogL != Offset.Zero
                RaRole.ANALOG_R -> analogR != Offset.Zero
                else -> c.mask != 0 && (pressedMask and c.mask) == c.mask
            }
            drawTfControl(c, ctr, hw, hh, isPressed, opacity, palette, measurer, if (c.role == RaRole.ANALOG_L) analogL else analogR)
        }
    }
}

private fun DrawScope.drawTfControl(
    c: RaControlDef,
    ctr: Offset,
    hw: Float,
    hh: Float,
    pressed: Boolean,
    opacity: Float,
    p: TexPalette,
    measurer: TextMeasurer,
    stickOffset: Offset,
) {
    val roleAccent = when (c.role) {
        RaRole.FACE_A -> p.accentA
        RaRole.FACE_B -> p.accentB
        RaRole.FACE_X -> p.accentX
        RaRole.FACE_Y -> p.accentY
        RaRole.CBUT -> p.accentC
        else -> p.rim
    }

    if (c.role == RaRole.ANALOG_L || c.role == RaRole.ANALOG_R) {
        val r = min(hw, hh).coerceAtLeast(36f)
        // Outer translucent Aero ring
        drawCircle(
            brush = Brush.radialGradient(
                listOf(p.fillBottom.copy(alpha = p.fillBottom.alpha * opacity), Color.Black.copy(alpha = 0.25f * opacity)),
                center = ctr,
                radius = r,
            ),
            radius = r,
            center = ctr,
        )
        drawCircle(
            color = (if (pressed) p.rimPressed else p.rim).copy(alpha = (if (pressed) 0.9f else 0.55f) * opacity),
            radius = r,
            center = ctr,
            style = Stroke(width = if (pressed) 2.5f else 1.7f),
        )
        // Subtle 4-way tick marks
        for (dir in listOf(Offset(0f, -1f), Offset(0f, 1f), Offset(-1f, 0f), Offset(1f, 0f))) {
            drawCircle(p.specular.copy(alpha = 0.45f * opacity), radius = 2.4f, center = ctr + dir * (r * 0.78f))
        }
        // Movable Track Fusion glossy thumbstick puck
        val puckR = r * 0.44f
        val puckCtr = ctr + Offset(stickOffset.x * r * 0.56f, stickOffset.y * r * 0.56f)
        drawCircle(
            brush = Brush.verticalGradient(
                listOf(
                    (if (pressed) p.pressedTop else p.fillTop).copy(alpha = 0.95f * opacity),
                    (if (pressed) p.pressedBottom else p.fillBottom).copy(alpha = 0.95f * opacity),
                ),
                startY = puckCtr.y - puckR,
                endY = puckCtr.y + puckR,
            ),
            radius = puckR,
            center = puckCtr,
        )
        if (p.glossy) {
            drawArc(
                color = p.specular.copy(alpha = 0.70f * opacity),
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(puckCtr.x - puckR * 0.76f, puckCtr.y - puckR * 0.80f),
                size = Size(puckR * 1.52f, puckR * 0.95f),
                style = Stroke(width = 2.4f, cap = StrokeCap.Round),
            )
        }
        drawCircle(
            color = (if (pressed) p.rimPressed else p.rim).copy(alpha = 0.88f * opacity),
            radius = puckR,
            center = puckCtr,
            style = Stroke(width = 1.9f),
        )
        return
    }

    val pressScale = if (pressed) 0.91f else 1f
    val rx = hw * pressScale
    val ry = hh * pressScale

    val topCol = (if (pressed) p.pressedTop else p.fillTop).copy(alpha = (if (pressed) 0.95f else 0.78f) * opacity)
    val botCol = (if (pressed) p.pressedBottom else p.fillBottom).copy(alpha = (if (pressed) 0.95f else 0.78f) * opacity)
    val rimCol = (if (pressed) p.rimPressed else roleAccent).copy(alpha = (if (pressed) 1f else 0.78f) * opacity)

    if (c.shape == RaShape.RECT) {
        val corner = if (p.sharp) CornerRadius(4f, 4f) else CornerRadius(min(rx, ry) * 0.52f, min(rx, ry) * 0.52f)
        val tl = Offset(ctr.x - rx, ctr.y - ry)
        val sz = Size(rx * 2f, ry * 2f)
        if (pressed) {
            drawRoundRect(roleAccent.copy(alpha = 0.30f * opacity), tl - Offset(4f, 4f), Size(sz.width + 8f, sz.height + 8f), corner)
        }
        drawRoundRect(Brush.verticalGradient(listOf(topCol, botCol), tl.y, tl.y + sz.height), tl, sz, corner)
        if (p.glossy) {
            drawRoundRect(
                color = p.specular.copy(alpha = 0.36f * opacity),
                topLeft = Offset(tl.x + sz.width * 0.10f, tl.y + 2f),
                size = Size(sz.width * 0.80f, sz.height * 0.38f),
                cornerRadius = corner,
            )
        }
        drawRoundRect(rimCol, tl, sz, corner, style = Stroke(if (pressed) 2.2f else 1.5f))
    } else {
        val r = min(rx, ry).coerceAtLeast(18f)
        if (pressed) {
            drawCircle(roleAccent.copy(alpha = 0.34f * opacity), radius = r * 1.18f, center = ctr)
        }
        drawCircle(
            brush = Brush.verticalGradient(listOf(topCol, botCol), ctr.y - r, ctr.y + r),
            radius = r,
            center = ctr,
        )
        // Subtle inner color ring on face buttons for instant muscle memory
        if (c.role in listOf(RaRole.FACE_A, RaRole.FACE_B, RaRole.FACE_X, RaRole.FACE_Y, RaRole.CBUT)) {
            drawCircle(
                color = roleAccent.copy(alpha = 0.30f * opacity),
                radius = r * 0.78f,
                center = ctr,
                style = Stroke(width = 1.6f),
            )
        }
        if (p.glossy) {
            drawArc(
                color = p.specular.copy(alpha = 0.62f * opacity),
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(ctr.x - r * 0.72f, ctr.y - r * 0.76f),
                size = Size(r * 1.44f, r * 0.90f),
                style = Stroke(width = 2.0f, cap = StrokeCap.Round),
            )
        }
        drawCircle(rimCol, radius = r, center = ctr, style = Stroke(if (pressed) 2.4f else 1.5f))
    }

    if (c.label.isNotEmpty()) {
        val fs = (if (c.label.length > 2) 9.5f else if (c.label.length == 2) 11f else 14f).sp
        val layoutRes = measurer.measure(
            text = c.label,
            style = TextStyle(
                color = p.glyph.copy(alpha = opacity.coerceIn(0.45f, 1f)),
                fontSize = fs,
                fontWeight = FontWeight.ExtraBold,
            ),
        )
        drawText(
            textLayoutResult = layoutRes,
            topLeft = Offset(ctr.x - layoutRes.size.width / 2f, ctr.y - layoutRes.size.height / 2f),
        )
    }
}

/**
 * Lightweight hardware-accelerated RetroArch-style screen & bezel overlays
 * re-textured with Track Fusion Aero glass & classic CRT/LCD dot-matrix shaders.
 * Pure Canvas drawing — zero WebGL overhead on Android 10.
 */
@Composable
fun ScreenOverlayLayer(
    style: ScreenOverlayStyle,
    modifier: Modifier = Modifier,
) {
    if (style == ScreenOverlayStyle.NONE) return
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        when (style) {
            ScreenOverlayStyle.NONE -> {}
            ScreenOverlayStyle.CRT_SCANLINES -> {
                var y = 0f
                while (y < h) {
                    drawRect(Color.Black.copy(alpha = 0.24f), Offset(0f, y), Size(w, 2f))
                    y += 4f
                }
            }
            ScreenOverlayStyle.APERTURE_GRILLE -> {
                var x = 0f
                val stripeW = 2f
                while (x < w) {
                    drawRect(Color(0x18FF2A2A), Offset(x, 0f), Size(stripeW, h))
                    drawRect(Color(0x182AFF4A), Offset(x + stripeW, 0f), Size(stripeW, h))
                    drawRect(Color(0x182A78FF), Offset(x + stripeW * 2f, 0f), Size(stripeW, h))
                    x += stripeW * 3f
                }
                var y = 0f
                while (y < h) {
                    drawRect(Color.Black.copy(alpha = 0.14f), Offset(0f, y), Size(w, 1.5f))
                    y += 5f
                }
            }
            ScreenOverlayStyle.SHADOW_MASK -> {
                val step = 6f
                var y = 0f
                var row = 0
                while (y < h) {
                    val shift = if (row % 2 == 0) 0f else step / 2f
                    var x = shift
                    while (x < w) {
                        drawCircle(Color.Black.copy(alpha = 0.22f), radius = 1.4f, center = Offset(x, y))
                        x += step
                    }
                    y += step
                    row++
                }
            }
            ScreenOverlayStyle.DMG_GREEN_LCD -> {
                drawRect(Color(0x288BAC0F), Offset.Zero, size)
                val step = 5f
                var x = 0f
                while (x < w) {
                    drawLine(Color(0x2A0F380F), Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                    x += step
                }
                var y = 0f
                while (y < h) {
                    drawLine(Color(0x2A0F380F), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                    y += step
                }
            }
            ScreenOverlayStyle.GBA_DOT_MATRIX -> {
                val step = 4f
                var x = 0f
                while (x < w) {
                    drawLine(Color.Black.copy(alpha = 0.12f), Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                    x += step
                }
                var y = 0f
                while (y < h) {
                    drawLine(Color.Black.copy(alpha = 0.12f), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                    y += step
                }
            }
            ScreenOverlayStyle.CRT_INTERLACE -> {
                var y = 0f
                while (y < h) {
                    drawRect(Color.Black.copy(alpha = 0.18f), Offset(0f, y), Size(w, 1f))
                    y += 3f
                }
                var x = 0f
                while (x < w) {
                    drawRect(Color.White.copy(alpha = 0.03f), Offset(x, 0f), Size(1f, h))
                    x += 6f
                }
            }
            ScreenOverlayStyle.TRELLIS_GRID -> {
                val step = 8f
                var x = 0f
                while (x < w) {
                    drawLine(Color(0x187AE8FF), Offset(x, 0f), Offset(x + h, h), strokeWidth = 1f)
                    drawLine(Color(0x12000000), Offset(x, h), Offset(x + h, 0f), strokeWidth = 1f)
                    x += step * 2f
                }
            }
            ScreenOverlayStyle.PHOSPHOR_BLOOM -> {
                drawRect(
                    brush = Brush.radialGradient(
                        listOf(Color(0x1838BDF8), Color.Transparent, Color(0x40000000)),
                        center = Offset(w / 2f, h / 2f),
                        radius = max(w, h) * 0.65f,
                    ),
                    topLeft = Offset.Zero,
                    size = size,
                )
                var y = 0f
                while (y < h) {
                    drawRect(Color.Black.copy(alpha = 0.16f), Offset(0f, y), Size(w, 1.5f))
                    y += 4f
                }
            }
            ScreenOverlayStyle.CRT_VIGNETTE -> {
                drawRect(
                    brush = Brush.radialGradient(
                        listOf(Color.Transparent, Color.Transparent, Color(0x8A000000)),
                        center = Offset(w / 2f, h / 2f),
                        radius = max(w, h) * 0.58f,
                    ),
                    topLeft = Offset.Zero,
                    size = size,
                )
            }
            ScreenOverlayStyle.TF_GLASS_BEZEL -> {
                val strokeW = min(w, h) * 0.028f
                drawRoundRect(
                    brush = Brush.linearGradient(
                        listOf(Color(0x8838BDF8), Color(0x44FFFFFF), Color(0x770284C7)),
                        start = Offset.Zero,
                        end = Offset(w, h),
                    ),
                    topLeft = Offset(strokeW / 2f, strokeW / 2f),
                    size = Size(w - strokeW, h - strokeW),
                    cornerRadius = CornerRadius(24f, 24f),
                    style = Stroke(width = strokeW),
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.45f),
                    topLeft = Offset(strokeW, strokeW),
                    size = Size(w - strokeW * 2f, h - strokeW * 2f),
                    cornerRadius = CornerRadius(18f, 18f),
                    style = Stroke(width = 1.6f),
                )
                // Glossy Aero corner reflection arc
                val sheen = Path().apply {
                    moveTo(strokeW, strokeW + 32f)
                    lineTo(strokeW + 130f, strokeW)
                    lineTo(strokeW + 170f, strokeW)
                    lineTo(strokeW, strokeW + 64f)
                    close()
                }
                drawPath(sheen, Color.White.copy(alpha = 0.14f))
            }
            ScreenOverlayStyle.TF_ARCADE_CABINET -> {
                val rail = w * 0.022f
                drawRect(
                    brush = Brush.horizontalGradient(listOf(Color(0xD8040B18), Color.Transparent)),
                    topLeft = Offset.Zero,
                    size = Size(rail * 3.5f, h),
                )
                drawRect(
                    brush = Brush.horizontalGradient(listOf(Color.Transparent, Color(0xD8040B18))),
                    topLeft = Offset(w - rail * 3.5f, 0f),
                    size = Size(rail * 3.5f, h),
                )
                drawLine(Color(0x9938BDF8), Offset(rail * 0.8f, 0f), Offset(rail * 0.8f, h), strokeWidth = 2.5f)
                drawLine(Color(0x9938BDF8), Offset(w - rail * 0.8f, 0f), Offset(w - rail * 0.8f, h), strokeWidth = 2.5f)
                drawRect(
                    brush = Brush.verticalGradient(listOf(Color(0xAA040B18), Color.Transparent)),
                    topLeft = Offset.Zero,
                    size = Size(w, h * 0.07f),
                )
                drawRect(
                    brush = Brush.verticalGradient(listOf(Color.Transparent, Color(0xAA040B18))),
                    topLeft = Offset(0f, h * 0.93f),
                    size = Size(w, h * 0.07f),
                )
            }
        }
    }
}
