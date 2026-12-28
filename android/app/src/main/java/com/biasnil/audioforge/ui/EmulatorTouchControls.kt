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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
) {
    companion object {
        private const val PREFS = "emu_touch_prefs"
        private const val KEY_SCALE = "scale"
        private const val KEY_OPACITY = "opacity"
        private const val KEY_ANALOG = "analog"
        private const val KEY_SHOULDERS = "shoulders"
        private const val KEY_HAPTICS = "haptics"

        fun load(context: Context): TouchControlPrefs {
            val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return TouchControlPrefs(
                controlScale = p.getFloat(KEY_SCALE, 1.0f).coerceIn(0.75f, 1.35f),
                controlOpacity = p.getFloat(KEY_OPACITY, 0.72f).coerceIn(0.25f, 1.0f),
                analogMode = p.getBoolean(KEY_ANALOG, false),
                showShoulders = p.getBoolean(KEY_SHOULDERS, true),
                hapticsOn = p.getBoolean(KEY_HAPTICS, true),
            )
        }

        fun save(context: Context, prefs: TouchControlPrefs) {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putFloat(KEY_SCALE, prefs.controlScale.coerceIn(0.75f, 1.35f))
                .putFloat(KEY_OPACITY, prefs.controlOpacity.coerceIn(0.25f, 1.0f))
                .putBoolean(KEY_ANALOG, prefs.analogMode)
                .putBoolean(KEY_SHOULDERS, prefs.showShoulders)
                .putBoolean(KEY_HAPTICS, prefs.hapticsOn)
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
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Scale: ${(prefs.controlScale * 100f).roundToInt()}%",
                fontWeight = FontWeight.SemiBold,
            )
            Slider(
                value = prefs.controlScale,
                onValueChange = { onPrefsChange(prefs.copy(controlScale = it)) },
                valueRange = 0.75f..1.35f,
            )
            Text(
                "Opacity: ${(prefs.controlOpacity * 100f).roundToInt()}%",
                fontWeight = FontWeight.SemiBold,
            )
            Slider(
                value = prefs.controlOpacity,
                onValueChange = { onPrefsChange(prefs.copy(controlOpacity = it)) },
                valueRange = 0.25f..1.0f,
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
                Text("Open full-screen gamepad")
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

            EmulatorTouchOverlay(
                modifier = Modifier.fillMaxSize(),
                prefs = prefs,
                onInputChanged = { inputState = it },
                onMenuPressed = onDismiss,
            )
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

    Box(modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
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
        Box(Modifier.align(Alignment.BottomStart).padding(bottom = 48.dp)) {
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
        Box(Modifier.align(Alignment.BottomEnd).padding(bottom = 48.dp)) {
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
