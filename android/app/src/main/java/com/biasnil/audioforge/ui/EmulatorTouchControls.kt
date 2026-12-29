package com.biasnil.audioforge.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Standard Libretro joypad button indices packed into a bitmask. */
object RetroPad {
    const val B = 1 shl 0
    const val Y = 1 shl 1
    const val SELECT = 1 shl 2
    const val START = 1 shl 3
    const val UP = 1 shl 4
    const val DOWN = 1 shl 5
    const val LEFT = 1 shl 6
    const val RIGHT = 1 shl 7
    const val A = 1 shl 8
    const val X = 1 shl 9
    const val L1 = 1 shl 10
    const val R1 = 1 shl 11
    const val L2 = 1 shl 12
    const val R2 = 1 shl 13
    const val L3 = 1 shl 14
    const val R3 = 1 shl 15
    const val C_UP = 1 shl 16
    const val C_DOWN = 1 shl 17
    const val C_LEFT = 1 shl 18
    const val C_RIGHT = 1 shl 19

    fun activeLabels(mask: Int): List<String> = buildList {
        if (mask and UP != 0) add("UP")
        if (mask and DOWN != 0) add("DOWN")
        if (mask and LEFT != 0) add("LEFT")
        if (mask and RIGHT != 0) add("RIGHT")
        if (mask and L1 != 0) add("L1")
        if (mask and L2 != 0) add("L2")
        if (mask and R1 != 0) add("R1")
        if (mask and R2 != 0) add("R2")
        if (mask and A != 0) add("A")
        if (mask and B != 0) add("B")
        if (mask and X != 0) add("X")
        if (mask and Y != 0) add("Y")
        if (mask and L3 != 0) add("L3")
        if (mask and R3 != 0) add("R3")
        if (mask and C_UP != 0) add("C▲")
        if (mask and C_DOWN != 0) add("C▼")
        if (mask and C_LEFT != 0) add("C◄")
        if (mask and C_RIGHT != 0) add("C►")
        if (mask and SELECT != 0) add("SEL")
        if (mask and START != 0) add("STA")
    }
}

data class TouchInputState(
    val buttonsMask: Int = 0,
    val analogX: Float = 0f,
    val analogY: Float = 0f,
)

data class TouchControlPrefs(
    val controlScale: Float = 1.0f,
    val controlOpacity: Float = 0.72f,
    val analogMode: Boolean = false,
    val showShoulders: Boolean = true,
    val hapticsOn: Boolean = true,
    /** 0 = Custom Track Fusion Pad (hides EJS built-in pad), 1 = EmulatorJS Built-in, 2 = Hidden / Bluetooth. */
    val padMode: Int = 0,
    val edgeMarginDp: Float = 16f,
    val bottomMarginDp: Float = 44f,
    val profileName: String = "Default",
    val overlayId: String = "auto",
    val textureId: String = "aero_glass",
    val screenOverlayId: String = "none",
) {
    companion object {
        private const val PREFS = "emu_touch_prefs"
        private const val KEY_SCALE = "scale"
        private const val KEY_OPACITY = "opacity"
        private const val KEY_ANALOG = "analog"
        private const val KEY_SHOULDERS = "shoulders"
        private const val KEY_HAPTICS = "haptics"
        private const val KEY_PAD_MODE = "pad_mode"
        private const val KEY_EDGE_DP = "edge_dp"
        private const val KEY_BOTTOM_DP = "bottom_dp"
        private const val KEY_PROFILE = "profile_name"
        private const val KEY_PROFILES_JSON = "saved_profiles"
        private const val KEY_OVERLAY_ID = "overlay_id"
        private const val KEY_TEXTURE_ID = "texture_id"
        private const val KEY_SCREEN_OVERLAY_ID = "screen_overlay_id"

        val PRESETS = listOf(
            TouchControlPrefs(1.0f, 0.72f, false, true, true, 0, 16f, 44f, "Default", "auto", "aero_glass", "none"),
            TouchControlPrefs(0.84f, 0.58f, false, false, true, 0, 12f, 28f, "Compact", "tf_minimal_ghost", "dark_aero", "none"),
            TouchControlPrefs(1.08f, 0.76f, true, true, true, 0, 18f, 52f, "N64 / 3D", "n64_analog", "aero_glass", "vignette"),
            TouchControlPrefs(1.18f, 0.85f, false, true, true, 0, 14f, 40f, "Arcade", "arcade_6btn", "neon_synth", "scanlines"),
            TouchControlPrefs(1.0f, 0.78f, false, true, true, 0, 14f, 36f, "Handheld LCD", "gba", "eco_breeze", "gba_grid"),
            TouchControlPrefs(1.0f, 0.76f, false, true, true, 0, 14f, 40f, "Pro Aero", "tf_aero_pro", "aero_glass", "tf_bezel"),
        )

        fun load(context: Context): TouchControlPrefs {
            val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return TouchControlPrefs(
                controlScale = p.getFloat(KEY_SCALE, 1.0f).coerceIn(0.70f, 1.40f),
                controlOpacity = p.getFloat(KEY_OPACITY, 0.72f).coerceIn(0.20f, 1.0f),
                analogMode = p.getBoolean(KEY_ANALOG, false),
                showShoulders = p.getBoolean(KEY_SHOULDERS, true),
                hapticsOn = p.getBoolean(KEY_HAPTICS, true),
                padMode = p.getInt(KEY_PAD_MODE, 0).coerceIn(0, 2),
                edgeMarginDp = p.getFloat(KEY_EDGE_DP, 16f).coerceIn(4f, 64f),
                bottomMarginDp = p.getFloat(KEY_BOTTOM_DP, 44f).coerceIn(8f, 120f),
                profileName = p.getString(KEY_PROFILE, "Default") ?: "Default",
                overlayId = p.getString(KEY_OVERLAY_ID, "auto") ?: "auto",
                textureId = p.getString(KEY_TEXTURE_ID, "aero_glass") ?: "aero_glass",
                screenOverlayId = p.getString(KEY_SCREEN_OVERLAY_ID, "none") ?: "none",
            )
        }

        fun save(context: Context, prefs: TouchControlPrefs) {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putFloat(KEY_SCALE, prefs.controlScale.coerceIn(0.70f, 1.40f))
                .putFloat(KEY_OPACITY, prefs.controlOpacity.coerceIn(0.20f, 1.0f))
                .putBoolean(KEY_ANALOG, prefs.analogMode)
                .putBoolean(KEY_SHOULDERS, prefs.showShoulders)
                .putBoolean(KEY_HAPTICS, prefs.hapticsOn)
                .putInt(KEY_PAD_MODE, prefs.padMode.coerceIn(0, 2))
                .putFloat(KEY_EDGE_DP, prefs.edgeMarginDp.coerceIn(4f, 64f))
                .putFloat(KEY_BOTTOM_DP, prefs.bottomMarginDp.coerceIn(8f, 120f))
                .putString(KEY_PROFILE, prefs.profileName.ifBlank { "Custom" })
                .putString(KEY_OVERLAY_ID, prefs.overlayId.ifBlank { "auto" })
                .putString(KEY_TEXTURE_ID, prefs.textureId.ifBlank { "aero_glass" })
                .putString(KEY_SCREEN_OVERLAY_ID, prefs.screenOverlayId.ifBlank { "none" })
                .apply()
        }

        fun loadCustomProfiles(context: Context): List<TouchControlPrefs> {
            val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_PROFILES_JSON, "[]") ?: "[]"
            return runCatching {
                val arr = org.json.JSONArray(raw)
                List(arr.length()) { i ->
                    val o = arr.getJSONObject(i)
                    TouchControlPrefs(
                        controlScale = o.optDouble("scale", 1.0).toFloat().coerceIn(0.70f, 1.40f),
                        controlOpacity = o.optDouble("opacity", 0.72).toFloat().coerceIn(0.20f, 1.0f),
                        analogMode = o.optBoolean("analog", false),
                        showShoulders = o.optBoolean("shoulders", true),
                        hapticsOn = o.optBoolean("haptics", true),
                        padMode = o.optInt("padMode", 0).coerceIn(0, 2),
                        edgeMarginDp = o.optDouble("edgeDp", 16.0).toFloat().coerceIn(4f, 64f),
                        bottomMarginDp = o.optDouble("bottomDp", 44.0).toFloat().coerceIn(8f, 120f),
                        profileName = o.optString("name", "Custom ${i + 1}"),
                        overlayId = o.optString("overlayId", "auto"),
                        textureId = o.optString("textureId", "aero_glass"),
                        screenOverlayId = o.optString("screenOverlayId", "none"),
                    )
                }
            }.getOrDefault(emptyList())
        }

        fun saveCustomProfile(context: Context, prefs: TouchControlPrefs, name: String) {
            val cleanName = name.trim().ifBlank { "Custom" }
            val current = loadCustomProfiles(context).filterNot { it.profileName.equals(cleanName, ignoreCase = true) } +
                prefs.copy(profileName = cleanName)
            val arr = org.json.JSONArray()
            current.forEach { p ->
                arr.put(
                    org.json.JSONObject()
                        .put("name", p.profileName)
                        .put("scale", p.controlScale.toDouble())
                        .put("opacity", p.controlOpacity.toDouble())
                        .put("analog", p.analogMode)
                        .put("shoulders", p.showShoulders)
                        .put("haptics", p.hapticsOn)
                        .put("padMode", p.padMode)
                        .put("edgeDp", p.edgeMarginDp.toDouble())
                        .put("bottomDp", p.bottomMarginDp.toDouble())
                        .put("overlayId", p.overlayId)
                        .put("textureId", p.textureId)
                        .put("screenOverlayId", p.screenOverlayId)
                )
            }
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_PROFILES_JSON, arr.toString())
                .putString(KEY_PROFILE, cleanName)
                .apply()
        }

        fun deleteCustomProfile(context: Context, name: String) {
            val remaining = loadCustomProfiles(context).filterNot { it.profileName.equals(name, ignoreCase = true) }
            val arr = org.json.JSONArray()
            remaining.forEach { p ->
                arr.put(
                    org.json.JSONObject()
                        .put("name", p.profileName)
                        .put("scale", p.controlScale.toDouble())
                        .put("opacity", p.controlOpacity.toDouble())
                        .put("analog", p.analogMode)
                        .put("shoulders", p.showShoulders)
                        .put("haptics", p.hapticsOn)
                        .put("padMode", p.padMode)
                        .put("edgeDp", p.edgeMarginDp.toDouble())
                        .put("bottomDp", p.bottomMarginDp.toDouble())
                        .put("overlayId", p.overlayId)
                        .put("textureId", p.textureId)
                        .put("screenOverlayId", p.screenOverlayId)
                )
            }
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_PROFILES_JSON, arr.toString())
                .apply()
        }
    }
}

@Composable
fun EmulatorTouchControlsSettings(
    prefs: TouchControlPrefs,
    onPrefsChange: (TouchControlPrefs) -> Unit,
    onOpenTester: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var savedProfiles by remember { mutableStateOf(TouchControlPrefs.loadCustomProfiles(context)) }
    var newProfileName by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Active controller mode (guarantees ONLY ONE pad ever appears on screen)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Controller Mode", fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Custom pad", "Built-in", "Hidden").forEachIndexed { idx, label ->
                    val picked = prefs.padMode == idx
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                            .clickable {
                                AeroSounds.play(AeroSounds.Kind.Tap)
                                onPrefsChange(prefs.copy(padMode = idx))
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            color = if (picked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Profiles: built-in presets + user saved custom layouts
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Profiles (${prefs.profileName})", fontWeight = FontWeight.Bold)
            androidx.compose.foundation.layout.Row(
                Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                (TouchControlPrefs.PRESETS + savedProfiles).forEach { prof ->
                    val picked = prefs.profileName.equals(prof.profileName, ignoreCase = true)
                    Text(
                        prof.profileName,
                        color = if (picked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                            .clickable {
                                AeroSounds.play(AeroSounds.Kind.Tap)
                                onPrefsChange(prof.copy(padMode = prefs.padMode))
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.OutlinedTextField(
                    value = newProfileName,
                    onValueChange = { newProfileName = it },
                    placeholder = { Text("Profile name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    enabled = newProfileName.isNotBlank(),
                    onClick = {
                        TouchControlPrefs.saveCustomProfile(context, prefs, newProfileName)
                        savedProfiles = TouchControlPrefs.loadCustomProfiles(context)
                        onPrefsChange(prefs.copy(profileName = newProfileName.trim()))
                        newProfileName = ""
                        AeroSounds.playSuccess()
                    },
                ) { Text("Save") }
            }
            if (savedProfiles.any { it.profileName.equals(prefs.profileName, ignoreCase = true) }) {
                TextButton(onClick = {
                    TouchControlPrefs.deleteCustomProfile(context, prefs.profileName)
                    savedProfiles = TouchControlPrefs.loadCustomProfiles(context)
                    AeroSounds.playError()
                    onPrefsChange(TouchControlPrefs.PRESETS.first())
                }) { Text("Delete ${prefs.profileName}") }
            }
        }

        // RetroArch Gamepad Overlays re-textured with Track Fusion materials
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val activeLayoutLabel = if (prefs.overlayId == "auto") "Auto (match game)"
            else RetroArchOverlays.byId(prefs.overlayId)?.name ?: prefs.overlayId
            Text("Overlay layout ($activeLayoutLabel)", fontWeight = FontWeight.Bold)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val autoPicked = prefs.overlayId == "auto"
                Text(
                    "Auto",
                    color = if (autoPicked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (autoPicked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                        .clickable {
                            AeroSounds.play(AeroSounds.Kind.Tap)
                            onPrefsChange(prefs.copy(overlayId = "auto"))
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                )
                RetroArchOverlays.ALL_LAYOUTS.forEach { layout ->
                    val picked = prefs.overlayId == layout.id
                    Text(
                        layout.name,
                        color = if (picked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                            .clickable {
                                AeroSounds.play(AeroSounds.Kind.Tap)
                                onPrefsChange(prefs.copy(overlayId = layout.id))
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }

            Text("Track Fusion texture", fontWeight = FontWeight.Bold)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OverlayTexture.entries.forEach { tex ->
                    val picked = prefs.textureId == tex.id
                    Text(
                        tex.label,
                        color = if (picked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                            .clickable {
                                AeroSounds.play(AeroSounds.Kind.Tap)
                                onPrefsChange(prefs.copy(textureId = tex.id))
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }

            Text("Screen overlay", fontWeight = FontWeight.Bold)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ScreenOverlayStyle.entries.forEach { st ->
                    val picked = prefs.screenOverlayId == st.id
                    Text(
                        st.label,
                        color = if (picked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                            .clickable {
                                AeroSounds.play(AeroSounds.Kind.Tap)
                                onPrefsChange(prefs.copy(screenOverlayId = st.id))
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }

        // Size, opacity & thumb position editor sliders
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Scale: ${(prefs.controlScale * 100f).roundToInt()}%", fontWeight = FontWeight.SemiBold)
            Slider(
                value = prefs.controlScale,
                onValueChange = { AeroSounds.playSlider((it - 0.70f) / 0.70f); onPrefsChange(prefs.copy(controlScale = it)) },
                valueRange = 0.70f..1.40f,
            )
            Text("Opacity: ${(prefs.controlOpacity * 100f).roundToInt()}%", fontWeight = FontWeight.SemiBold)
            Slider(
                value = prefs.controlOpacity,
                onValueChange = { AeroSounds.playSlider((it - 0.20f) / 0.80f); onPrefsChange(prefs.copy(controlOpacity = it)) },
                valueRange = 0.20f..1.0f,
            )
            Text("Edge offset: ${prefs.edgeMarginDp.roundToInt()} dp", fontWeight = FontWeight.SemiBold)
            Slider(
                value = prefs.edgeMarginDp,
                onValueChange = { AeroSounds.playSlider((it - 4f) / 60f); onPrefsChange(prefs.copy(edgeMarginDp = it)) },
                valueRange = 4f..64f,
            )
            Text("Bottom height: ${prefs.bottomMarginDp.roundToInt()} dp", fontWeight = FontWeight.SemiBold)
            Slider(
                value = prefs.bottomMarginDp,
                onValueChange = { AeroSounds.playSlider((it - 8f) / 112f); onPrefsChange(prefs.copy(bottomMarginDp = it)) },
                valueRange = 8f..120f,
            )
        }

        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ControlToggleRow("Analog stick", prefs.analogMode) {
                onPrefsChange(prefs.copy(analogMode = it))
            }
            ControlToggleRow("L2 / R2 triggers", prefs.showShoulders) {
                onPrefsChange(prefs.copy(showShoulders = it))
            }
            ControlToggleRow("Haptics", prefs.hapticsOn) {
                onPrefsChange(prefs.copy(hapticsOn = it))
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = onOpenTester,
                modifier = Modifier.weight(1f),
            ) {
                Text("Preview & test pad")
            }
            OutlinedButton(
                onClick = { onPrefsChange(TouchControlPrefs()) },
            ) {
                Text("Reset")
            }
        }
    }
}

@Composable
private fun ControlToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, fontWeight = FontWeight.Medium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun EmulatorTouchControlsTesterDialog(
    prefs: TouchControlPrefs,
    onDismiss: () -> Unit,
) {
    var inputState by remember { mutableStateOf(TouchInputState()) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xFF060B12))
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Column(
                Modifier.align(Alignment.TopCenter).padding(top = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val active = RetroPad.activeLabels(inputState.buttonsMask)
                Text(
                    if (active.isEmpty()) "READY" else active.joinToString(" · "),
                    color = Color(0xFF7AE8FF),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
                if (prefs.analogMode) {
                    Text(
                        "X %.2f  Y %.2f".format(inputState.analogX, inputState.analogY),
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                    )
                }
            }

            ScreenOverlayLayer(
                style = ScreenOverlayStyle.byId(prefs.screenOverlayId),
                modifier = Modifier.fillMaxSize(),
            )
            RetroArchOverlayPad(
                layout = RetroArchOverlays.resolve(prefs.overlayId, "snes9x", "preview.sfc"),
                prefs = prefs,
                onInputChanged = { inputState = it },
                actions = RaPadActions(onMenu = onDismiss),
                modifier = Modifier.fillMaxSize(),
            )
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
            ) { Text("Done", color = Color(0xFF7AE8FF), fontWeight = FontWeight.Bold) }
        }
    }
}

/**
 * Multi-touch Libretro overlay. Tracks independent pointer clusters for the D-Pad / analog stick,
 * shoulder triggers, and ABXY diamond so simultaneous inputs never cancel each other.
 */
@Composable
fun EmulatorTouchOverlay(
    modifier: Modifier = Modifier,
    prefs: TouchControlPrefs,
    onInputChanged: (TouchInputState) -> Unit,
    onMenuPressed: (() -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    val scale = prefs.controlScale.coerceIn(0.75f, 1.35f)
    val alpha = prefs.controlOpacity.coerceIn(0.25f, 1.0f)
    val padSize = (156f * scale).dp
    val faceSize = (164f * scale).dp

    var dirMask by remember { mutableStateOf(0) }
    var analogVec by remember { mutableStateOf(Offset.Zero) }
    var faceMask by remember { mutableStateOf(0) }
    var shoulderMask by remember { mutableStateOf(0) }
    var sysMask by remember { mutableStateOf(0) }

    fun emit(
        newDir: Int = dirMask,
        newAnalog: Offset = analogVec,
        newFace: Int = faceMask,
        newShoulder: Int = shoulderMask,
        newSys: Int = sysMask,
    ) {
        val oldCombined = dirMask or faceMask or shoulderMask or sysMask
        val newCombined = newDir or newFace or newShoulder or newSys
        if (prefs.hapticsOn && (newCombined and oldCombined.inv()) != 0) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        dirMask = newDir
        analogVec = newAnalog
        faceMask = newFace
        shoulderMask = newShoulder
        sysMask = newSys
        onInputChanged(
            TouchInputState(
                buttonsMask = newCombined,
                analogX = newAnalog.x,
                analogY = newAnalog.y,
            ),
        )
    }

    Box(modifier.padding(horizontal = prefs.edgeMarginDp.dp, vertical = 14.dp)) {
        // Left shoulders
        Row(
            Modifier.align(Alignment.TopStart),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ShoulderButton("L1", alpha, (shoulderMask and RetroPad.L1) != 0) { down ->
                emit(newShoulder = if (down) shoulderMask or RetroPad.L1 else shoulderMask and RetroPad.L1.inv())
            }
            if (prefs.showShoulders) {
                ShoulderButton("L2", alpha, (shoulderMask and RetroPad.L2) != 0) { down ->
                    emit(newShoulder = if (down) shoulderMask or RetroPad.L2 else shoulderMask and RetroPad.L2.inv())
                }
            }
        }

        // Right shoulders
        Row(
            Modifier.align(Alignment.TopEnd),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (prefs.showShoulders) {
                ShoulderButton("R2", alpha, (shoulderMask and RetroPad.R2) != 0) { down ->
                    emit(newShoulder = if (down) shoulderMask or RetroPad.R2 else shoulderMask and RetroPad.R2.inv())
                }
            }
            ShoulderButton("R1", alpha, (shoulderMask and RetroPad.R1) != 0) { down ->
                emit(newShoulder = if (down) shoulderMask or RetroPad.R1 else shoulderMask and RetroPad.R1.inv())
            }
        }

        // Center-bottom Select / Menu / Start strip
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PillButton("SEL", alpha, (sysMask and RetroPad.SELECT) != 0) { down ->
                emit(newSys = if (down) sysMask or RetroPad.SELECT else sysMask and RetroPad.SELECT.inv())
            }
            if (onMenuPressed != null) {
                Box(
                    Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(17.dp))
                        .background(Color.White.copy(alpha = 0.14f * alpha))
                        .border(1.dp, Color.White.copy(alpha = 0.4f * alpha), RoundedCornerShape(17.dp))
                        .clickable(onClick = onMenuPressed)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "MENU",
                        color = Color.White.copy(alpha = (alpha + 0.2f).coerceAtMost(1f)),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            PillButton("STA", alpha, (sysMask and RetroPad.START) != 0) { down ->
                emit(newSys = if (down) sysMask or RetroPad.START else sysMask and RetroPad.START.inv())
            }
        }

        // Left control: D-Pad or Analog stick
        Box(Modifier.align(Alignment.BottomStart).padding(bottom = prefs.bottomMarginDp.dp)) {
            if (prefs.analogMode) {
                AnalogStickPad(
                    size = padSize,
                    alpha = alpha,
                    stickOffset = analogVec,
                    onStickChange = { vec ->
                        val mask = buildDirectionMaskFromAnalog(vec)
                        emit(newDir = mask, newAnalog = vec)
                    },
                )
            } else {
                DPadSurface(
                    size = padSize,
                    alpha = alpha,
                    mask = dirMask,
                    onMaskChange = { emit(newDir = it, newAnalog = Offset.Zero) },
                )
            }
        }

        // Right control: multi-touch ABXY diamond
        Box(Modifier.align(Alignment.BottomEnd).padding(bottom = prefs.bottomMarginDp.dp)) {
            FaceButtonsDiamond(
                size = faceSize,
                alpha = alpha,
                mask = faceMask,
                onMaskChange = { emit(newFace = it) },
            )
        }
    }
}

private fun buildDirectionMaskFromAnalog(vec: Offset): Int {
    var mask = 0
    if (vec.x < -0.35f) mask = mask or RetroPad.LEFT
    if (vec.x > 0.35f) mask = mask or RetroPad.RIGHT
    if (vec.y < -0.35f) mask = mask or RetroPad.UP
    if (vec.y > 0.35f) mask = mask or RetroPad.DOWN
    return mask
}

@Composable
private fun DPadSurface(
    size: Dp,
    alpha: Float,
    mask: Int,
    onMaskChange: (Int) -> Unit,
) {
    val currentMask by rememberUpdatedState(mask)
    val currentOnMaskChange by rememberUpdatedState(onMaskChange)

    Canvas(
        Modifier
            .size(size)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        var nextMask = 0
                        val w = this.size.width.toFloat().coerceAtLeast(1f)
                        val h = this.size.height.toFloat().coerceAtLeast(1f)
                        val cx = w / 2f
                        val cy = h / 2f
                        val dead = w * 0.14f
                        for (change in event.changes) {
                            if (!change.pressed) continue
                            val dx = change.position.x - cx
                            val dy = change.position.y - cy
                            if (dx < -dead) nextMask = nextMask or RetroPad.LEFT
                            if (dx > dead) nextMask = nextMask or RetroPad.RIGHT
                            if (dy < -dead) nextMask = nextMask or RetroPad.UP
                            if (dy > dead) nextMask = nextMask or RetroPad.DOWN
                            change.consume()
                        }
                        if (nextMask != currentMask) currentOnMaskChange(nextMask)
                    }
                }
            },
    ) {
        val w = this.size.width
        val h = this.size.height
        val arm = w * 0.32f
        val r = CornerRadius(arm * 0.22f, arm * 0.22f)
        val base = Color.White.copy(alpha = 0.14f * alpha)
        val stroke = Color.White.copy(alpha = 0.38f * alpha)
        val hi = Color(0xFF4FD8FF).copy(alpha = (alpha * 0.85f).coerceAtMost(0.95f))

        drawRoundRect(base, Offset((w - arm) / 2f, 0f), Size(arm, h), r)
        drawRoundRect(base, Offset(0f, (h - arm) / 2f), Size(w, arm), r)
        drawRoundRect(stroke, Offset((w - arm) / 2f, 0f), Size(arm, h), r, style = Stroke(2f))
        drawRoundRect(stroke, Offset(0f, (h - arm) / 2f), Size(w, arm), r, style = Stroke(2f))

        if (mask and RetroPad.UP != 0) drawRoundRect(hi, Offset((w - arm) / 2f, 0f), Size(arm, h * 0.38f), r)
        if (mask and RetroPad.DOWN != 0) drawRoundRect(hi, Offset((w - arm) / 2f, h * 0.62f), Size(arm, h * 0.38f), r)
        if (mask and RetroPad.LEFT != 0) drawRoundRect(hi, Offset(0f, (h - arm) / 2f), Size(w * 0.38f, arm), r)
        if (mask and RetroPad.RIGHT != 0) drawRoundRect(hi, Offset(w * 0.62f, (h - arm) / 2f), Size(w * 0.38f, arm), r)

        drawCircle(Color.White.copy(alpha = 0.22f * alpha), arm * 0.28f, Offset(w / 2f, h / 2f))
    }
}

@Composable
private fun AnalogStickPad(
    size: Dp,
    alpha: Float,
    stickOffset: Offset,
    onStickChange: (Offset) -> Unit,
) {
    val currentStick by rememberUpdatedState(stickOffset)
    val currentOnStickChange by rememberUpdatedState(onStickChange)

    Canvas(
        Modifier
            .size(size)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var activePointer: PointerId? = null
                    while (true) {
                        val event = awaitPointerEvent()
                        val w = this.size.width.toFloat().coerceAtLeast(1f)
                        val h = this.size.height.toFloat().coerceAtLeast(1f)
                        val cx = w / 2f
                        val cy = h / 2f
                        val maxR = w * 0.36f
                        val active = event.changes.firstOrNull { it.pressed && (activePointer == null || it.id == activePointer) }
                        if (active != null) {
                            activePointer = active.id
                            val dx = active.position.x - cx
                            val dy = active.position.y - cy
                            val dist = hypot(dx, dy).coerceAtLeast(0.001f)
                            val clamped = dist.coerceAtMost(maxR) / maxR
                            val nx = (dx / dist) * clamped
                            val ny = (dy / dist) * clamped
                            active.consume()
                            currentOnStickChange(Offset(nx, ny))
                        } else {
                            activePointer = null
                            if (currentStick != Offset.Zero) currentOnStickChange(Offset.Zero)
                        }
                    }
                }
            },
    ) {
        val w = this.size.width
        val h = this.size.height
        val c = Offset(w / 2f, h / 2f)
        val outerR = w * 0.44f
        val maxR = w * 0.30f
        drawCircle(Color.White.copy(alpha = 0.12f * alpha), outerR, c)
        drawCircle(Color.White.copy(alpha = 0.36f * alpha), outerR, c, style = Stroke(2.5f))
        val knobCenter = Offset(c.x + stickOffset.x * maxR, c.y + stickOffset.y * maxR)
        val engaged = abs(stickOffset.x) > 0.08f || abs(stickOffset.y) > 0.08f
        drawCircle(
            if (engaged) Color(0xFF4FD8FF).copy(alpha = (alpha * 0.9f).coerceAtMost(0.95f))
            else Color.White.copy(alpha = 0.38f * alpha),
            w * 0.19f,
            knobCenter,
        )
        drawCircle(Color.White.copy(alpha = 0.65f * alpha), w * 0.19f, knobCenter, style = Stroke(2f))
    }
}

@Composable
private fun FaceButtonsDiamond(
    size: Dp,
    alpha: Float,
    mask: Int,
    onMaskChange: (Int) -> Unit,
) {
    val currentMask by rememberUpdatedState(mask)
    val currentOnMaskChange by rememberUpdatedState(onMaskChange)
    val pxSize = with(LocalDensity.current) { size.toPx() }
    val btnRadius = pxSize * 0.18f
    val offsetPx = pxSize * 0.28f
    val offsetDp = size * 0.28f
    val buttons = listOf(
        Triple("X", RetroPad.X, Offset(pxSize / 2f, pxSize / 2f - offsetPx)),
        Triple("B", RetroPad.B, Offset(pxSize / 2f, pxSize / 2f + offsetPx)),
        Triple("Y", RetroPad.Y, Offset(pxSize / 2f - offsetPx, pxSize / 2f)),
        Triple("A", RetroPad.A, Offset(pxSize / 2f + offsetPx, pxSize / 2f)),
    )

    Box(
        Modifier
            .size(size)
            .pointerInput(pxSize) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        var nextMask = 0
                        for (change in event.changes) {
                            if (!change.pressed) continue
                            for ((_, bit, center) in buttons) {
                                val d = hypot(change.position.x - center.x, change.position.y - center.y)
                                if (d <= btnRadius * 1.45f) {
                                    nextMask = nextMask or bit
                                }
                            }
                            change.consume()
                        }
                        if (nextMask != currentMask) currentOnMaskChange(nextMask)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            for ((_, bit, center) in buttons) {
                val active = (mask and bit) != 0
                val tint = when (bit) {
                    RetroPad.A -> Color(0xFFFF5C6C)
                    RetroPad.B -> Color(0xFFFFD15C)
                    RetroPad.X -> Color(0xFF5C9DFF)
                    else -> Color(0xFF4CE0A8)
                }
                drawCircle(
                    if (active) tint.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.14f * alpha),
                    btnRadius,
                    center,
                )
                drawCircle(
                    tint.copy(alpha = if (active) 1f else 0.72f * alpha),
                    btnRadius,
                    center,
                    style = Stroke(if (active) 4f else 2.5f),
                )
            }
        }
        val textColor = Color.White.copy(alpha = (alpha + 0.2f).coerceAtMost(1f))
        Text("X", color = textColor, fontWeight = FontWeight.Black, fontSize = 15.sp, modifier = Modifier.offset(y = -offsetDp))
        Text("B", color = textColor, fontWeight = FontWeight.Black, fontSize = 15.sp, modifier = Modifier.offset(y = offsetDp))
        Text("Y", color = textColor, fontWeight = FontWeight.Black, fontSize = 15.sp, modifier = Modifier.offset(x = -offsetDp))
        Text("A", color = textColor, fontWeight = FontWeight.Black, fontSize = 15.sp, modifier = Modifier.offset(x = offsetDp))
    }
}

@Composable
private fun ShoulderButton(
    label: String,
    alpha: Float,
    active: Boolean,
    onPressed: (Boolean) -> Unit,
) {
    val currentActive by rememberUpdatedState(active)
    val currentOnPressed by rememberUpdatedState(onPressed)

    Box(
        Modifier
            .width(64.dp)
            .height(36.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (active) Color(0xFF4FD8FF).copy(alpha = 0.85f)
                else Color.White.copy(alpha = 0.14f * alpha),
            )
            .border(1.dp, Color.White.copy(alpha = 0.42f * alpha), RoundedCornerShape(12.dp))
            .pointerInput(label) {
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent()
                        val anyDown = ev.changes.any { it.pressed }
                        ev.changes.forEach { it.consume() }
                        if (anyDown != currentActive) currentOnPressed(anyDown)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = Color.White.copy(alpha = (alpha + 0.25f).coerceAtMost(1f)),
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
        )
    }
}

@Composable
private fun PillButton(
    label: String,
    alpha: Float,
    active: Boolean,
    onPressed: (Boolean) -> Unit,
) {
    val currentActive by rememberUpdatedState(active)
    val currentOnPressed by rememberUpdatedState(onPressed)

    Box(
        Modifier
            .height(30.dp)
            .clip(CircleShape)
            .background(
                if (active) Color(0xFF4FD8FF).copy(alpha = 0.85f)
                else Color.White.copy(alpha = 0.14f * alpha),
            )
            .border(1.dp, Color.White.copy(alpha = 0.36f * alpha), CircleShape)
            .pointerInput(label) {
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent()
                        val anyDown = ev.changes.any { it.pressed }
                        ev.changes.forEach { it.consume() }
                        if (anyDown != currentActive) currentOnPressed(anyDown)
                    }
                }
            }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = Color.White.copy(alpha = (alpha + 0.2f).coerceAtMost(1f)),
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
        )
    }
}
