#!/bin/sh
set -eu

# Track Fusion visual recovery patch.
# This script edits only source files whose expected upstream blocks are present.
# It validates every replacement in memory before writing any file.
python3 <<'PY'
from pathlib import Path
import re
import os

ROOT = Path.cwd()
changes = {}


def load(rel):
    p = ROOT / rel
    if not p.is_file():
        raise SystemExit(f"[visual-rework] Missing required source file: {rel}")
    return p.read_text(encoding="utf-8")


def replace_once(text, old, new, label, count=1):
    if new in text and old not in text:
        print(f"[visual-rework] already applied: {label}")
        return text
    actual = text.count(old)
    if actual != count:
        raise SystemExit(f"[visual-rework] Refusing partial patch: {label} expected {count} match(es), found {actual}")
    return text.replace(old, new, count)


def replace_regex_once(text, pattern, replacement, label):
    if re.search(pattern, text, flags=re.S) is None:
        if replacement.strip() in text:
            print(f"[visual-rework] already applied: {label}")
            return text
        raise SystemExit(f"[visual-rework] Refusing partial patch: block not found: {label}")
    updated, count = re.subn(pattern, replacement, text, count=1, flags=re.S)
    if count != 1:
        raise SystemExit(f"[visual-rework] Refusing partial patch: {label} matched {count} blocks")
    return updated


# ---------------------------------------------------------------------------
# Backdrops: one coherent scene per theme, no legacy image underneath a second
# complete hand-drawn world. Keep the existing animation/game systems intact.
# ---------------------------------------------------------------------------
backdrops_rel = "android/app/src/main/java/com/biasnil/audioforge/ui/Backdrops.kt"
b = load(backdrops_rel)

b = replace_once(
    b,
    "    // Blend the original, textured Aqua artwork with the newer live rays, marine life and tint.\n    val oldBackdrop = ImageBitmap.imageResource(R.drawable.bg_aqua)\n",
    "    // One coherent underwater scene; the reef is drawn once rather than doubled over a wallpaper image.\n",
    "Aqua legacy backdrop declaration",
)
b = replace_once(
    b,
    "        drawImage(oldBackdrop, dstSize = androidx.compose.ui.unit.IntSize(w.toInt(), h.toInt()))\n        drawRect(\n            Brush.verticalGradient(\n                0f to Color(0xFF52D6EE).copy(alpha = 0.15f),\n                0.30f to Color(0xFF19A0D8).copy(alpha = 0.15f),\n                0.70f to Color(0xFF0B64B0).copy(alpha = 0.14f),\n                1f to Color(0xFF07407F).copy(alpha = 0.16f),\n            ),\n        )\n",
    "        val phase = dayPhaseSpec(currentDayPhase())\n        val phaseBlend = if (TimeOfDayState.dayCycleActive || TimeOfDayState.selectedMode > 0) {\n            if (phase.isNight) 0.58f else 0.36f\n        } else 0.18f\n        drawRect(\n            Brush.verticalGradient(\n                0f to lerp(Color(0xFF86E8F1), phase.skyTop, phaseBlend),\n                0.28f to lerp(Color(0xFF36C4E0), phase.skyMid, phaseBlend),\n                0.58f to lerp(Color(0xFF147DBD), phase.skyHorizon, phaseBlend),\n                0.82f to Color(0xFF0B4B8E),\n                1f to lerp(Color(0xFF062D62), phase.mistColor, phaseBlend * 0.55f),\n            ),\n        )\n",
    "Aqua standalone water gradient",
)
b = replace_once(
    b,
    "            val sun = Offset(w * 0.76f, -h * 0.06f)\n",
    "            val sun = Offset(w * phase.sunX, h * (phase.sunY - 0.08f))\n",
    "Aqua day/night sunlight position",
)
b = replace_once(
    b,
    "                for (k in 0 until 7) {\n                    val end = w * (-0.55f + k * 0.27f) + sin(2.0 * PI * (t + k * 0.17f)).toFloat() * w * 0.04f\n",
    "                for (k in 0 until 5) {\n                    val end = w * (-0.45f + k * 0.36f) + sin(2.0 * PI * (t + k * 0.17f)).toFloat() * w * 0.04f\n",
    "Aqua ray count",
)
b = replace_once(b, "                        drawPath(shaft, shaftBrush, alpha = 0.4f)\n", "                        drawPath(shaft, shaftBrush, alpha = 0.25f)\n", "Aqua ray opacity")

b = replace_once(
    b,
    "    val turbines = remember {\n        listOf(\n            Turbine(0.17f, 0f, 0.21f, 8f, 0.0f),\n            Turbine(0.52f, 0f, 0.26f, 10f, 0.3f),\n            Turbine(0.84f, 0f, 0.20f, 7f, 0.6f),\n        )\n    }\n",
    "    val turbines = remember {\n        listOf(\n            Turbine(0.20f, 0f, 0.145f, 7f, 0.0f),\n            Turbine(0.78f, 0f, 0.155f, 8f, 0.5f),\n        )\n    }\n",
    "Eco turbine spacing and scale",
)
b = replace_once(
    b,
    "    val clouds = remember {\n        listOf(\n            Puff(0.10f, 52f, 0.08f, 0.32f),\n            Puff(0.18f, 44f, 0.40f, 0.26f),\n            Puff(0.24f, 38f, 0.72f, 0.22f),\n        )\n    }\n",
    "    val clouds = remember {\n        listOf(\n            Puff(0.14f, 62f, 0.14f, 0.17f),\n            Puff(0.23f, 48f, 0.66f, 0.13f),\n        )\n    }\n",
    "Eco cloud bank spacing and opacity",
)
b = replace_once(b, "        List(6) {\n            Leaf(\n", "        List(4) {\n            Leaf(\n", "Eco drifting leaf count")
b = replace_once(b, "        List(14) { Riser(random.nextFloat(), 1.8f + random.nextFloat() * 2.6f, 1 + random.nextInt(2), random.nextFloat()) }\n", "        List(8) { Riser(random.nextFloat(), 1.8f + random.nextFloat() * 2.6f, 1 + random.nextInt(2), random.nextFloat()) }\n", "Eco pollen count")
b = replace_once(b, "        List(7) { Riser(random.nextFloat(), 6f + random.nextFloat() * 6f, 1, random.nextFloat()) }\n", "        List(4) { Riser(random.nextFloat(), 6f + random.nextFloat() * 6f, 1, random.nextFloat()) }\n", "Eco seed count")
b = replace_once(b, "        List(52) { Blade(random.nextFloat(), 34f + random.nextFloat() * 52f, random.nextFloat(), greens[random.nextInt(greens.size)]) }\n", "        List(36) { Blade(random.nextFloat(), 34f + random.nextFloat() * 52f, random.nextFloat(), greens[random.nextInt(greens.size)]) }\n", "Eco foreground grass count")

b = replace_once(
    b,
    "    // The original valley artwork supplies the painterly background; the live hills and theme\n    // tint are layered on top to retain the newer look's animation and colour-follow behavior.\n    val oldBackdrop = ImageBitmap.imageResource(R.drawable.bg_eco)\n",
    "    // A single valley painting. The day-phase sky and the foreground hills share one scene.\n",
    "Eco legacy backdrop declaration",
)
b = replace_once(
    b,
    "        drawImage(oldBackdrop, dstSize = androidx.compose.ui.unit.IntSize(w.toInt(), h.toInt()))\n        drawRect(\n            Brush.verticalGradient(\n                0f to Color(0xFF1B93D6).copy(alpha = 0.14f),\n                0.45f to Color(0xFF6FD0E6).copy(alpha = 0.14f),\n                0.72f to Color(0xFFCFF2C9).copy(alpha = 0.12f),\n                1f to Color(0xFFF3F7B8).copy(alpha = 0.14f),\n            ),\n        )\n        val sun = Offset(w * 0.82f, h * 0.048f)\n",
    "        val sky = dayPhaseSpec(currentDayPhase())\n        val phaseMix = if (TimeOfDayState.dayCycleActive || TimeOfDayState.selectedMode > 0) 0.72f else 0.24f\n        val ecoTop = if (light) Color(0xFF63B8D9) else Color(0xFF071A2D)\n        val ecoMid = if (light) Color(0xFF9DD4D7) else Color(0xFF17394B)\n        val ecoHorizon = if (light) Color(0xFFE9DDAE) else Color(0xFF28454B)\n        drawRect(\n            Brush.verticalGradient(\n                0f to lerp(ecoTop, sky.skyTop, phaseMix),\n                0.48f to lerp(ecoMid, sky.skyMid, phaseMix),\n                0.76f to lerp(ecoHorizon, sky.skyHorizon, phaseMix),\n                1f to if (light) Color(0xFFB5D88E) else Color(0xFF193B38),\n            ),\n        )\n        val sun = Offset(w * sky.sunX, h * sky.sunY)\n",
    "Eco standalone day/night sky",
)
b = replace_regex_once(
    b,
    r"        val farCrest = Path\(\)\n.*?        if \(tint != null\) drawRect\(tint\.copy\(alpha = 0\.14f\)\)\n",
    "        // Keep the hillside open and organic; no road, evenly spaced lamps or park strip.\n        if (tint != null) drawRect(tint.copy(alpha = 0.10f))\n",
    "Eco boulevard, repeated lamps and unused crest",
)
b = replace_once(b, "            val flowers = List(46) { i ->\n", "            val flowers = List(28) { i ->\n", "Eco flower density")
b = replace_once(
    b,
    "            val rayBrush = Brush.radialGradient(listOf(Color(0x38FFF8C8), Color.Transparent), center = Offset(w * 0.82f, h * 0.048f), radius = h * 0.75f)\n",
    "            val phaseSky = dayPhaseSpec(currentDayPhase())\n            val rayBrush = Brush.radialGradient(listOf(Color(0x38FFF8C8), Color.Transparent), center = Offset(w * phaseSky.sunX, h * phaseSky.sunY), radius = h * 0.75f)\n",
    "Eco day/night ray position",
)
b = replace_once(
    b,
    "        val sun = Offset(w * 0.82f, h * 0.048f)\n        // Soft radial sunlight bloom + subtle feathered beams (only in daytime; moon rules the night).\n",
    "        val sun = Offset(w * phaseSky.sunX, h * phaseSky.sunY)\n        // Soft radial sunlight bloom + subtle feathered beams (only in daytime; moon rules the night).\n",
    "Eco day/night sun position",
)
b = replace_once(
    b,
    "                val crest = Path().apply {\n                    for (i in 0..steps) {\n                        val u = i / steps.toFloat()\n                        if (i == 0) moveTo(0f, ecoHill(layer, 0f) * h) else lineTo(u * w, ecoHill(layer, u) * h)\n                    }\n                }\n                val brush = Brush.verticalGradient(fgHillColours[layer - 1], startY = (ecoHill(layer, 0.5f) - 0.06f) * h, endY = h)\n                Triple(hill, crest, brush)\n",
    "                val brush = Brush.verticalGradient(fgHillColours[layer - 1], startY = (ecoHill(layer, 0.5f) - 0.06f) * h, endY = h)\n                hill to brush\n",
    "Eco unused foreground hill crests",
)
b = replace_once(b, "        fgHills.forEachIndexed { n, (hill, _, brush) ->\n", "        fgHills.forEachIndexed { n, (hill, brush) ->\n", "Eco foreground hill pair destructuring")
# Keep shared Android/Compose resource imports intact; unused imports are harmless.
changes[backdrops_rel] = b


# ---------------------------------------------------------------------------
# Aero: phase-aware base sky, softer cloud silhouettes, no duplicate legacy
# image, and replace the old spiked touch reaction with a clean water ripple.
# ---------------------------------------------------------------------------
aero_rel = "android/app/src/main/java/com/biasnil/audioforge/ui/FrutigerAero.kt"
a = load(aero_rel)
a = replace_once(
    a,
    "        0 -> {\n            drawCircle(Color.White.copy(alpha = 0.58f * fade), radius = radius, center = c, style = Stroke(2.dp.toPx()))\n            drawCircle(Color(0xFF9CF4FF).copy(alpha = 0.50f * fade), radius = radius * 0.72f, center = c, style = Stroke(1.5.dp.toPx()))\n            if (power > 0.7f) {\n                for (i in 0 until 10) {\n                    val a = i * (2.0 * PI / 10.0)\n                    val dx = cos(a).toFloat(); val dy = sin(a).toFloat()\n                    drawLine(Color.White.copy(alpha = 0.65f * fade), Offset(c.x + dx * radius * 0.78f, c.y + dy * radius * 0.78f), Offset(c.x + dx * radius * 1.03f, c.y + dy * radius * 1.03f), 2.dp.toPx(), cap = StrokeCap.Round)\n                }\n            }\n        }\n",
    "        0 -> {\n            val ripple = radius * 0.92f\n            drawCircle(\n                Brush.radialGradient(\n                    0f to Color(0xFF9CF4FF).copy(alpha = 0.10f * fade),\n                    0.72f to Color.Transparent,\n                    1f to Color.Transparent,\n                    center = c,\n                    radius = ripple * 1.25f,\n                ),\n                radius = ripple * 1.25f,\n                center = c,\n            )\n            drawCircle(Color.White.copy(alpha = 0.30f * fade), radius = ripple, center = c, style = Stroke(1.4.dp.toPx()))\n            drawCircle(Color(0xFF9CF4FF).copy(alpha = 0.22f * fade), radius = ripple * 0.68f, center = c, style = Stroke(1.dp.toPx()))\n            val glintAngle = -2.55f + progress * 1.9f\n            val glint = Offset(c.x + cos(glintAngle) * ripple * 0.92f, c.y + sin(glintAngle) * ripple * 0.92f)\n            drawCircle(Color.White.copy(alpha = 0.52f * fade), radius = 1.8.dp.toPx() * (0.55f + power * 0.45f), center = glint)\n        }\n",
    "Aero radial spike ripple",
)
a = replace_once(
    a,
    "        1 -> {\n            drawCircle(Color(0xFFB6F5FF).copy(alpha = 0.70f * fade), radius = radius, center = c, style = Stroke(2.dp.toPx()))\n            drawCircle(Color.White.copy(alpha = 0.55f * fade), radius = radius * 0.52f, center = c, style = Stroke(1.5.dp.toPx()))\n            if (power > 0.7f) {\n                for (i in 0 until 5) {\n                    val a = i * (2.0 * PI / 5.0) + progress * 1.4\n                    val r = radius * (0.72f + (i % 2) * 0.12f)\n                    drawCircle(Color.White.copy(alpha = 0.75f * fade), radius = (2f + i % 2).dp.toPx(), center = Offset(c.x + cos(a).toFloat() * r, c.y + sin(a).toFloat() * r))\n                }\n            }\n        }\n",
    "        1 -> {\n            drawCircle(Color(0xFFB6F5FF).copy(alpha = 0.42f * fade), radius = radius, center = c, style = Stroke(1.4.dp.toPx()))\n            drawCircle(Color.White.copy(alpha = 0.30f * fade), radius = radius * 0.56f, center = c, style = Stroke(1.dp.toPx()))\n            if (power > 0.7f) {\n                val angle = -1.8f + progress * 2.2f\n                val r = radius * 0.78f\n                drawCircle(Color.White.copy(alpha = 0.48f * fade), radius = 1.7.dp.toPx(), center = Offset(c.x + cos(angle).toFloat() * r, c.y + sin(angle).toFloat() * r))\n            }\n        }\n",
    "Aqua touch sparkle reduction",
)
a = replace_once(
    a,
    "    val clouds = remember {\n        listOf(\n            Cloud(0.11f, 54f, 0.10f, 0.34f),\n            Cloud(0.19f, 46f, 0.46f, 0.28f),\n            Cloud(0.25f, 40f, 0.80f, 0.24f),\n        )\n    }\n",
    "    val clouds = remember {\n        listOf(\n            Cloud(0.14f, 62f, 0.14f, 0.18f),\n            Cloud(0.23f, 48f, 0.66f, 0.13f),\n        )\n    }\n",
    "Aero cloud count and opacity",
)
a = replace_once(
    a,
    "    val oldBackdrop = ImageBitmap.imageResource(R.drawable.bg_aero)\n    Spacer(\n        modifier.fillMaxSize().cachedLayer().drawWithCache {\n            val w = size.width\n            val h = size.height\n            val dstSize = IntSize(w.toInt(), h.toInt())\n            val skyOverlay = Brush.verticalGradient(\n                0f to Color(0xFF0847B8).copy(alpha = 0.16f),\n                0.34f to Color(0xFF2284E6).copy(alpha = 0.16f),\n                0.62f to Color(0xFF7CCBFF).copy(alpha = 0.13f),\n                0.80f to Color(0xFFD6F3FF).copy(alpha = 0.12f),\n                1f to Color(0xFFF2FFF2).copy(alpha = 0.14f),\n            )\n            val sun = Offset(w * 0.2f, h * 0.064f)\n",
    "    Spacer(\n        modifier.fillMaxSize().cachedLayer().drawWithCache {\n            val w = size.width\n            val h = size.height\n            val phase = dayPhaseSpec(currentDayPhase())\n            val phaseMix = if (TimeOfDayState.dayCycleActive || TimeOfDayState.selectedMode > 0) 0.62f else 0.20f\n            val baseTop = if (light) Color(0xFF1784D5) else Color(0xFF061A3A)\n            val baseMid = if (light) Color(0xFF72C5F5) else Color(0xFF123D70)\n            val baseHorizon = if (light) Color(0xFFDDF3FF) else Color(0xFF174D75)\n            val skyOverlay = Brush.verticalGradient(\n                0f to lerp(baseTop, phase.skyTop, phaseMix),\n                0.40f to lerp(baseMid, phase.skyMid, phaseMix),\n                0.78f to lerp(baseHorizon, phase.skyHorizon, phaseMix),\n                1f to if (light) Color(0xFFE6F5E8) else Color(0xFF102C4A),\n            )\n            val sun = Offset(w * phase.sunX, h * phase.sunY)\n",
    "Aero standalone phase-aware sky",
)
a = replace_once(a, "                drawImage(oldBackdrop, dstSize = dstSize)\n", "", "Aero remove legacy image draw")
a = replace_once(
    a,
    "                    val puffs = arrayOf(\n                        Triple(x - r * 1.1f, y + r * 0.16f, r * 0.62f),\n                        Triple(x - r * 0.45f, y - r * 0.10f, r * 0.78f),\n                        Triple(x + r * 0.25f, y - r * 0.20f, r * 0.90f),\n                        Triple(x + r * 0.95f, y + r * 0.04f, r * 0.70f),\n                        Triple(x + r * 1.45f, y + r * 0.22f, r * 0.52f),\n                    )\n",
    "                    val puffs = arrayOf(\n                        Triple(x - r * 0.78f, y + r * 0.10f, r * 0.62f),\n                        Triple(x, y - r * 0.04f, r * 0.78f),\n                        Triple(x + r * 0.82f, y + r * 0.10f, r * 0.60f),\n                    )\n",
    "Aero cloud lobe count",
)
a = replace_once(a, "drawCircle(unitCloudBrush, radius = 1f, center = Offset.Zero, alpha = cloud.alpha)", "drawCircle(unitCloudBrush, radius = 1f, center = Offset.Zero, alpha = cloud.alpha * 0.72f)", "Aero cloud softness")
a = replace_once(a, "for (q in 0 until 220) {", "for (q in 0 until 96) {", "Aero meadow object density")
# Preserve shared resource and geometry imports; a later upstream screen may still use them.
changes[aero_rel] = a


# ---------------------------------------------------------------------------
# Reduce the global daylight wash. The actual sky backgrounds now contain
# their own phase colours, so this pass should illuminate, not repaint them.
# ---------------------------------------------------------------------------
time_rel = "android/app/src/main/java/com/biasnil/audioforge/ui/TimeOfDay.kt"
t = load(time_rel)
t = replace_once(
    t,
    "    val strength = when {\n        active -> if (spec.isNight) 0.56f else 0.44f\n        light -> 0.16f\n        else -> 0.22f\n    }\n",
    "    val strength = when {\n        active -> if (spec.isNight) 0.18f else 0.14f\n        light -> 0.04f\n        else -> 0.06f\n    }\n",
    "daylight global wash strength",
)
t = replace_once(t, "spec.cloudLit.copy(alpha = if (spec.isNight) 0.18f else 0.24f),", "spec.cloudLit.copy(alpha = if (spec.isNight) 0.08f else 0.10f),", "daylight horizon cloud opacity")
t = replace_once(t, "spec.mistColor.copy(alpha = if (spec.isNight) 0.26f else 0.20f),", "spec.mistColor.copy(alpha = if (spec.isNight) 0.10f else 0.08f),", "daylight horizon mist opacity")
t = replace_once(t, "0f to spec.sunColor.copy(alpha = if (spec.isNight) 0.36f else 0.42f),", "0f to spec.sunColor.copy(alpha = if (spec.isNight) 0.18f else 0.22f),", "daylight halo intensity")
t = replace_once(t, "0.22f to spec.rayColor.copy(alpha = 0.20f),", "0.22f to spec.rayColor.copy(alpha = 0.08f),", "daylight ray halo intensity")
t = replace_once(t, "0.65f to spec.skyHorizon.copy(alpha = 0.08f),", "0.65f to spec.skyHorizon.copy(alpha = 0.03f),", "daylight horizon halo intensity")
t = replace_once(t, "0f to spec.rayColor.copy(alpha = 0.15f * spec.rayStrength),", "0f to spec.rayColor.copy(alpha = 0.10f * spec.rayStrength),", "daylight ray beam intensity")
t = replace_once(t, "0.55f to spec.sunColor.copy(alpha = 0.05f * spec.rayStrength),", "0.55f to spec.sunColor.copy(alpha = 0.03f * spec.rayStrength),", "daylight ray beam core")
changes[time_rel] = t


# ---------------------------------------------------------------------------
# Don't draw a second layer of Eco/Aqua visitors over scenes which already own
# their fish, leaves, bubbles and pollen. Turn down the remaining glass pass.
# ---------------------------------------------------------------------------
app_rel = "android/app/src/main/java/com/biasnil/audioforge/ui/AudioForgeApp.kt"
app = load(app_rel)
app = replace_once(
    app,
    "        LivingAccent(\n            when {\n                !settings.frutigerAero -> ThemeObjectKind.NONE\n                // Aurora, Metro, Dark Aero and Technozen already carry their own living scenery.\n                settings.extraLook in 1..4 && !settings.ecoLook && !settings.aquaLook -> ThemeObjectKind.NONE\n                settings.extraLook == 6 && !settings.ecoLook && !settings.aquaLook -> ThemeObjectKind.AURORA\n                settings.extraLook == 7 && !settings.ecoLook && !settings.aquaLook -> ThemeObjectKind.DARK_AERO\n                settings.ecoLook -> ThemeObjectKind.ECO\n                settings.aquaLook -> ThemeObjectKind.AQUA\n                else -> ThemeObjectKind.AERO\n            },\n        )\n",
    "        if (!settings.ecoLook && !settings.aquaLook) {\n            LivingAccent(\n                when {\n                    !settings.frutigerAero -> ThemeObjectKind.NONE\n                    settings.extraLook in 1..4 -> ThemeObjectKind.NONE\n                    settings.extraLook == 6 -> ThemeObjectKind.AURORA\n                    settings.extraLook == 7 -> ThemeObjectKind.DARK_AERO\n                    else -> ThemeObjectKind.AERO\n                },\n            )\n        }\n",
    "avoid duplicate Eco/Aqua living objects",
)
app = replace_once(app, "strength = if (settings.neoLight) 0.90f else 0f,", "strength = if (settings.neoLight) 0.20f else 0f,", "3D Glass overlay intensity")
changes[app_rel] = app


# ---------------------------------------------------------------------------
# Now Playing light palette: keep the cover tint as a hint, not a full-page
# gray wash; give the lower controls a stable near-white deck and readable text.
# ---------------------------------------------------------------------------
np_rel = "android/app/src/main/java/com/biasnil/audioforge/ui/NowPlayingScreen.kt"
np = load(np_rel)
np = replace_once(
    np,
    "                        modifier = Modifier\n                            .fillMaxSize()\n                            .alpha(0.55f),\n",
    "                        modifier = Modifier\n                            .fillMaxSize()\n                            .alpha(if (npDark) 0.55f else 0.07f),\n",
    "Now Playing light cover opacity",
)
np = replace_once(
    np,
    "                Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black.copy(alpha = 0.18f * mirror.value / 0.85f)) })\n",
    "                Box(Modifier.fillMaxSize().drawBehind {\n                    val scrim = if (npDark) Color.Black else Color.White\n                    drawRect(scrim.copy(alpha = (if (npDark) 0.14f else 0.30f) * mirror.value / 0.85f))\n                })\n",
    "Now Playing mirror scrim contrast",
)
np = replace_once(
    np,
    "targetValue = (liveColour ?: themeColor)?.copy(alpha = if (liveColour != null) 0.42f else 0.35f) ?: Color.Transparent,",
    "targetValue = (liveColour ?: themeColor)?.copy(alpha = if (npDark) { if (liveColour != null) 0.34f else 0.24f } else { if (liveColour != null) 0.12f else 0.07f }) ?: Color.Transparent,",
    "Now Playing cover tint strength",
)
np = replace_once(
    np,
    "                daySync && !npDark -> androidx.compose.ui.graphics.lerp(npDayPal.tint, Color(0xFF0E2036), 0.28f)\n                daySync -> androidx.compose.ui.graphics.lerp(Color(0xFF060E1E), npDayPal.line, 0.42f)\n                !npDark -> androidx.compose.ui.graphics.lerp(Color(0xFFEEF6FC), themeColor ?: Color(0xFF5CC8FF), 0.14f)\n",
    "                daySync && !npDark -> androidx.compose.ui.graphics.lerp(Color(0xFFF7FAFD), npDayPal.tint, 0.12f)\n                daySync -> androidx.compose.ui.graphics.lerp(Color(0xFF060E1E), npDayPal.line, 0.42f)\n                !npDark -> androidx.compose.ui.graphics.lerp(Color(0xFFF7FAFD), themeColor ?: Color(0xFF5CC8FF), 0.06f)\n",
    "Now Playing light deck background",
)
np = replace_once(
    np,
    "            val topWash = if (daySync) npDayPal.rim.copy(alpha = if (npDark) 0.20f else 0.26f)\n                else if (!npDark) Color.White.copy(alpha = 0.34f)\n",
    "            val topWash = if (daySync) npDayPal.rim.copy(alpha = if (npDark) 0.20f else 0.20f)\n                else if (!npDark) Color.White.copy(alpha = 0.82f)\n",
    "Now Playing light top wash",
)
np = replace_once(
    np,
    "                        0.42f to Color.Transparent,\n                        0.72f to baseBottom.copy(alpha = if (npDark) 0.72f else 0.56f),\n                        1f to baseBottom.copy(alpha = if (npDark) 0.94f else 0.88f),\n",
    "                        0.38f to (if (npDark) Color.Transparent else Color.White.copy(alpha = 0.72f)),\n                        0.70f to baseBottom.copy(alpha = if (npDark) 0.74f else 0.97f),\n                        1f to baseBottom.copy(alpha = if (npDark) 0.94f else 1f),\n",
    "Now Playing light deck gradient stops",
)
changes[np_rel] = np


# ---------------------------------------------------------------------------
# Home artist cards: real surfaces and spacing, while preserving album tiles
# and their reshuffle action. Sound Studio is not a rhythm-game card.
# ---------------------------------------------------------------------------
home_rel = "android/app/src/main/java/com/biasnil/audioforge/ui/HomeScreen.kt"
h = load(home_rel)
h = replace_once(
    h,
    "                .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.34f), glassColor(0.06f), accent.copy(alpha = 0.12f))))\n                .aeroGloss(28.dp)\n",
    "                .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f), MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f))))\n                .border(1.dp, accent.copy(alpha = 0.30f), RoundedCornerShape(28.dp))\n                .aeroGloss(28.dp)\n",
    "Home featured artist card surface",
)
h = replace_once(
    h,
    "                            .width(92.dp)\n                            .clip(RoundedCornerShape(16.dp))\n                            .clickable { onOpenPage(Page.ArtistDetail(artist.name)) },\n",
    "                            .width(106.dp)\n                            .clip(RoundedCornerShape(20.dp))\n                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))\n                            .border(1.dp, accent.copy(alpha = 0.22f), RoundedCornerShape(20.dp))\n                            .clickable { onOpenPage(Page.ArtistDetail(artist.name)) }\n                            .padding(vertical = 9.dp, horizontal = 7.dp),\n",
    "Home secondary artist card surface",
)
h = replace_once(
    h,
    "                                    .size(86.dp)\n                                    .border(\n                                        2.dp,\n                                        Brush.sweepGradient(listOf(accent.copy(alpha = 0.75f), Color.White.copy(alpha = 0.55f), accent.copy(alpha = 0.25f), accent.copy(alpha = 0.75f))),\n",
    "                                    .size(78.dp)\n                                    .border(\n                                        2.dp,\n                                        Brush.sweepGradient(listOf(accent.copy(alpha = 0.75f), Color.White.copy(alpha = 0.55f), accent.copy(alpha = 0.25f), accent.copy(alpha = 0.75f))),\n",
    "Home secondary artist cover size",
)
changes[home_rel] = h


# ---------------------------------------------------------------------------
# Rhythm hub: make cards shorter and remove Sound Studio from the game list.
# It remains accessible from its own navigation destination.
# ---------------------------------------------------------------------------
game_rel = "android/app/src/main/java/com/biasnil/audioforge/ui/GameHubPage.kt"
g = load(game_rel)
g = replace_once(g, "HubCard(game, ink, Modifier.weight(1f, fill = false).height(118.dp))", "HubCard(game, ink, Modifier.weight(1f, fill = false).height(104.dp))", "Game hub card height")
g = replace_once(g, "            SoundStudioHubCard(ink, Modifier.weight(1f, fill = false).height(104.dp)) { onOpenGame(Page.SoundStudio) }\n", "", "Remove Sound Studio from main Rhythm Games hub")
g = replace_once(
    g,
    "                SoundStudioHubCard(Color.White, Modifier.height(86.dp)) {\n                    onDismiss()\n                    onOpenGame(Page.SoundStudio)\n                }\n",
    "",
    "Remove Sound Studio from Now Playing game sheet",
)
g = replace_once(
    g,
    "private fun HubCard(game: HubGame, ink: Color, modifier: Modifier, onClick: () -> Unit) {\n    // The card takes on the current colour and keeps a hint of the game's own.\n    val tint = lerp(game.tint, MaterialTheme.colorScheme.primary, 0.4f)\n    val shape = RoundedCornerShape(28.dp)\n",
    "private fun HubCard(game: HubGame, ink: Color, modifier: Modifier, onClick: () -> Unit) {\n    // The card takes on the current colour and keeps a hint of the game's own.\n    val tint = lerp(game.tint, MaterialTheme.colorScheme.primary, 0.4f)\n    val shape = RoundedCornerShape(22.dp)\n",
    "Game hub card corners",
)
g = replace_once(g, "HubArt(game, tint, Modifier.size(72.dp))", "HubArt(game, tint, Modifier.size(64.dp))", "Game hub thumbnail size")
g = replace_once(g, "Text(stringResource(game.title), color = ink, fontSize = 20.sp,", "Text(stringResource(game.title), color = ink, fontSize = 18.sp,", "Game hub title scale")
changes[game_rel] = g


# ---------------------------------------------------------------------------
# Sound Studio visualizer: clearer tap/drag affordance; preserve the current stage height;
# the tab and cards remain independent from the Game Hub.
# ---------------------------------------------------------------------------
studio_rel = "android/app/src/main/java/com/biasnil/audioforge/ui/SoundStudioPage.kt"
s = load(studio_rel)
s = replace_once(s, '"Tap anywhere to ripple"', '"Tap or drag to make ripples"', "Sound Studio visualizer hint", count=2)
changes[studio_rel] = s


# Transactional write: all source patterns above must pass before any file changes.
for rel, content in changes.items():
    path = ROOT / rel
    temp = path.with_suffix(path.suffix + ".visual.tmp")
    temp.write_text(content, encoding="utf-8")
    os.replace(temp, path)
    print(f"[visual-rework] updated {rel}")

print(f"[visual-rework] completed {len(changes)} guarded source replacements")
PY
