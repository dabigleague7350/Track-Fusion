#!/bin/sh
set -eu

# Track Fusion additive visual/gameplay/lyrics patch.
# No project source/resource file is removed. All replacements are checked in memory
# before any modified source file is written.
python3 <<'PY'
from pathlib import Path

ROOT = Path.cwd()
changes = {}


def load(rel):
    path = ROOT / rel
    if not path.is_file():
        raise SystemExit(f"[trackfusion-additive] Missing required file: {rel}")
    return changes.get(rel, path.read_text(encoding="utf-8"))


def replace_once(source, old, new, label, expected=1):
    count = source.count(old)
    if count == 0 and new in source:
        print(f"[trackfusion-additive] already applied: {label}")
        return source
    if count != expected:
        raise SystemExit(
            f"[trackfusion-additive] Refusing partial patch: {label}; "
            f"expected {expected} anchor(s), found {count}. No source files were written."
        )
    return source.replace(old, new, expected)


def edit(rel, old, new, label, expected=1):
    changes[rel] = replace_once(load(rel), old, new, label, expected)


def edit_segment(rel, start, end, transform, label):
    source = load(rel)
    if source.count(start) != 1:
        raise SystemExit(f"[trackfusion-additive] Refusing partial patch: {label} start marker is not unique")
    begin = source.index(start)
    stop = source.find(end, begin + len(start))
    if stop < 0:
        raise SystemExit(f"[trackfusion-additive] Refusing partial patch: {label} end marker is missing")
    segment = source[begin:stop]
    updated = transform(segment)
    if updated == segment:
        print(f"[trackfusion-additive] already applied: {label}")
        return
    changes[rel] = source[:begin] + updated + source[stop:]


# The new source file is unpacked directly from this ZIP. Refuse to proceed if it is absent.
reflection_path = "android/app/src/main/java/com/biasnil/audioforge/ui/CrystalReflection.kt"
reflection_file = ROOT / reflection_path
if not reflection_file.is_file() or "fun Modifier.crystalReflection" not in reflection_file.read_text(encoding="utf-8"):
    raise SystemExit("[trackfusion-additive] CrystalReflection.kt is missing or incomplete; refusing to edit the project")

# 1) Persist every one of the ten existing day/night phases. The UI and renderer already cycle 1..10.
store = "android/app/src/main/java/com/biasnil/audioforge/data/AppStore.kt"
edit(
    store,
    "    /** 0 = Auto (clock), 1 Dawn, 2 Morning, 3 Midday, 4 Afternoon, 5 Sunset, 6 Evening, 7 Night. */\n    val timeOfDayMode: Int = 0,",
    "    /** 0 = Auto; 1 Midnight, 2 Pre-Dawn, 3 Dawn, 4 Morning, 5 High Noon, 6 Afternoon, 7 Golden Hour, 8 Dusk, 9 Twilight, 10 Moonlit Night. */\n    val timeOfDayMode: Int = 0,",
    "ten-phase day/night setting description",
)
edit(store, 'timeOfDayMode = root.optInt("timeOfDayMode", 0).coerceIn(0, 7),',
      'timeOfDayMode = root.optInt("timeOfDayMode", 0).coerceIn(0, 10),',
      "persisted day/night phase range")

# 2) Wire the already-persisted ray intensity and quality settings into the existing GLES2 renderer.
app = "android/app/src/main/java/com/biasnil/audioforge/ui/AudioForgeApp.kt"
edit(
    app,
    """NeoLightOverlay(
            light = light,
            accent = accent,
            strength = if (settings.neoLight) 0.20f else 0f,
            modifier = Modifier.fillMaxSize(),
            quality = 1,
        )""",
    """NeoLightOverlay(
            light = light,
            accent = accent,
            strength = if (settings.neoLight) settings.neoLightPercent.coerceIn(0, 100) / 100f * 0.42f else 0f,
            modifier = Modifier.fillMaxSize(),
            quality = settings.rayQuality.coerceIn(0, 3),
        )""",
    "connect saved ray intensity and quality to GLES2 renderer",
)

settings_tab = "android/app/src/main/java/com/biasnil/audioforge/ui/SettingsTab.kt"
edit(
    settings_tab,
    """        SettingsRowDivider()
        val bubblesAvailable = lookIndex != 0 && !metro""",
    """        SettingsRowDivider()
        SettingAnchor("appearance.ray_quality") {
            Column(
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text("LARP ray tracing quality", style = MaterialTheme.typography.titleSmall)
                SettingsSegments(
                    options = listOf("Low", "Balanced", "High", "Ultra"),
                    selected = settings.rayQuality.coerceIn(0, 3),
                    onSelect = { quality -> store.update { it.copy(rayQuality = quality.coerceIn(0, 3)) } },
                )
                Text(
                    "Lightweight OpenGL ES 2.0 lighting; compatible with Android 10+.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        SettingsRowDivider()
        SettingAnchor("appearance.ray_strength") {
            Column(
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("Lighting strength · ${settings.neoLightPercent}%", style = MaterialTheme.typography.titleSmall)
                Slider(
                    value = settings.neoLightPercent.coerceIn(0, 100).toFloat(),
                    onValueChange = { amount -> store.update { it.copy(neoLightPercent = amount.toInt().coerceIn(0, 100)) } },
                    valueRange = 0f..100f,
                    enabled = settings.neoLight,
                )
            }
        }
        SettingsRowDivider()
        val bubblesAvailable = lookIndex != 0 && !metro""",
    "add Android-10-safe ray quality and intensity controls without replacing 3D Glass",
)

neo = "android/app/src/main/java/com/biasnil/audioforge/ui/NeoLight.kt"
edit(
    neo,
    " * If a device's EGL driver cannot create a transparent TextureView surface, a small Canvas\n * fallback is used instead. No extra settings panel or quality switches are exposed.",
    " * If a device's EGL driver cannot create a transparent TextureView surface, a small Canvas\n * fallback is used instead. Appearance settings control its intensity and four quality tiers.",
    "update renderer documentation to describe its settings",
)

# 3) A reusable, API-29-safe glass reflection is added as a real Kotlin source file in this ZIP.
# Settings panels gain this surface without removing or replacing their existing contents.
controls = "android/app/src/main/java/com/biasnil/audioforge/ui/SettingsControls.kt"
edit(
    controls,
    """        .clip(shape)
        .background(glassFill)
        .border(0.9.dp, glassRim, shape)""",
    """        .clip(shape)
        .background(glassFill)
        .crystalReflection(22.dp, if (dark) 0.58f else 0.42f)
        .border(0.9.dp, glassRim, shape)""",
    "add reflection to existing settings surfaces",
)

# 4) Sound Studio: retain all three sections and presets, but restore readable semi-transparent cards
# and add the reflection to its existing cards and selected preset chips.
studio = "android/app/src/main/java/com/biasnil/audioforge/ui/SoundStudioPage.kt"
edit(
    studio,
    """    val cardShape = RoundedCornerShape(24.dp)
    val glassBg = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
    val glassBorder = MaterialTheme.colorScheme.outline.copy(alpha = 0.34f)""",
    """    val cardShape = RoundedCornerShape(24.dp)
    val glassBg = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f)
    val glassBorder = MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)""",
    "reduce opaque Sound Studio card wash and strengthen neutral outline",
)
edit(
    studio,
    ".border(1.dp, glassBorder, cardShape)\n",
    ".border(1.dp, glassBorder, cardShape)\n                            .crystalReflection(24.dp, 0.50f)\n",
    "add reflection to all four Sound Studio glass cards",
    expected=4,
)
edit(
    studio,
    ".border(1.dp, if (selectedPreset == preset.name) accent else accent.copy(alpha = 0.30f), RoundedCornerShape(50))\n",
    ".border(1.dp, if (selectedPreset == preset.name) accent else accent.copy(alpha = 0.30f), RoundedCornerShape(50))\n                                        .crystalReflection(50.dp, 0.34f)\n",
    "reflective Sound Studio preset chips",
)
edit(
    studio,
    '    SoundPreset("Dawn Meadow", 0.08f, 0.22f, 0.62f, 0f, 0.68f, 0.30f),\n)',
    '    SoundPreset("Dawn Meadow", 0.08f, 0.22f, 0.62f, 0f, 0.68f, 0.30f),\n    SoundPreset("Deep Ocean", 0.16f, 0.88f, 0.18f, 0f, 0.36f, 0.18f),\n    SoundPreset("Rainy Window", 0.82f, 0.14f, 0.30f, 0.08f, 0.42f, 0.10f),\n)',
    "add two Sound Studio presets without removing the existing six",
)

# Keep the existing Play / Extras / Audacity preview workflow, while giving its cards the same glass treatment.
game_start = "android/app/src/main/java/com/biasnil/audioforge/ui/GameStart.kt"
edit(
    game_start,
    "val card = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.09f)).padding(horizontal = 16.dp, vertical = 12.dp)",
    "val card = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.09f)).crystalReflection(20.dp, 0.44f).padding(horizontal = 16.dp, vertical = 12.dp)",
    "add glass reflection to existing GameStart preview and options cards",
)

# 5) Ensure every song has a gentle first playable note if the analyser found no early event.
# The starter is injected after difficulty thinning, so it cannot be removed by note density.
balance = "android/app/src/main/java/com/biasnil/audioforge/ui/GameBalance.kt"
edit(
    balance,
    """        val kept = picked.keep(NoteMap.spread(picked.timesMs, picked.strength, picked.holdMs, NOTE_SHARE[level], MIN_GAP_MS[level]))
        val times = kept.timesMs
        val holds = kept.holdMs.copyOf()
        if (noHolds) return NoteMap.Picked(times, kept.strength, IntArray(times.size), kept.band)""",
    """        val kept = picked.keep(NoteMap.spread(picked.timesMs, picked.strength, picked.holdMs, NOTE_SHARE[level], MIN_GAP_MS[level]))
        // Give every song an audible visual opening: when the analyser finds no event in the first
        // 1.25 seconds, seed one at 900 ms. This happens after thinning, so difficulty cannot remove it.
        val addStarter = kept.timesMs.isEmpty() || kept.timesMs.first() > 1_250L
        val times = if (addStarter) longArrayOf(900L) + kept.timesMs else kept.timesMs
        val strengths = if (addStarter) FloatArray(times.size) { i -> if (i == 0) 0.98f else kept.strength[i - 1] } else kept.strength
        val holds = if (addStarter) IntArray(times.size) { i -> if (i == 0) 0 else kept.hold(i - 1) } else kept.holdMs.copyOf()
        val bands = if (addStarter) IntArray(times.size) { i -> if (i == 0) 2 else kept.band(i - 1) } else kept.band
        if (noHolds) return NoteMap.Picked(times, strengths, IntArray(times.size), bands)""",
    "guarantee a first bubble/note when the first analysed beat is late",
)
edit(
    balance,
    "return NoteMap.Picked(times, kept.strength, holds, kept.band)",
    "return NoteMap.Picked(times, strengths, holds, bands)",
    "preserve aligned strength/hold/band arrays after starter-note insertion",
)

# 6) Soften only the chaotic tail of the existing intro; retain the intro overlay and all bubbles.
intro = "android/app/src/main/java/com/biasnil/audioforge/ui/BubbleIntro.kt"
edit(intro, "size = 9f + big * big * big * 92f", "size = 9f + big * big * big * 66f", "soften small intro bubbles", expected=2)
edit(intro, "size = 92f + random.nextFloat() * 86f", "size = 64f + random.nextFloat() * 58f", "scale down oversized intro hero bubbles")
edit(intro, "size = 72f + random.nextFloat() * 82f", "size = 56f + random.nextFloat() * 54f", "scale down late intro hero bubbles")
edit(intro, "val scramble = smooth01((p - 0.7f) / 0.25f)", "val scramble = smooth01((p - 0.78f) / 0.20f)", "delay the late intro scramble")
edit(intro, "- scramble * ((b.phase * 7.3f) % 1f) * h * 0.18f", "- scramble * ((b.phase * 7.3f) % 1f) * h * 0.07f", "reduce vertical intro scrambling")
edit(intro, "scramble * sin(b.phase * 40f + p * 9f) * 28f * unit", "scramble * sin(b.phase * 40f + p * 9f) * 12f * unit", "reduce horizontal intro scrambling")
edit(intro, "val wobble = sin(2.0 * PI * (p * 2.4f + b.phase)).toFloat() * 0.05f", "val wobble = sin(2.0 * PI * (p * 2.4f + b.phase)).toFloat() * 0.028f", "soften intro bubble deformation")
edit(intro, "0.55f to introTint.copy(alpha = 0.18f)", "0.55f to introTint.copy(alpha = 0.14f)", "soften intro inner tint")
edit(intro, "0.86f to introTint.copy(alpha = 0.36f)", "0.86f to introTint.copy(alpha = 0.28f)", "soften intro rim gradient")
edit(intro, "1f to introRim.copy(alpha = 0.52f)", "1f to introRim.copy(alpha = 0.40f)", "soften intro rim brightness")

# 7) Make the special-theme glass bubbles more rounded and translucent while keeping each skin identity.
aero = "android/app/src/main/java/com/biasnil/audioforge/ui/FrutigerAero.kt"
def soften_bubble(segment):
    pairs = [
        ("val wobble = 0.03f", "val wobble = 0.018f"),
        ("0.88f to Color.White.copy(alpha = 0.16f)", "0.88f to Color.White.copy(alpha = 0.10f)"),
        ("0.97f to Color.White.copy(alpha = 0.36f)", "0.97f to Color.White.copy(alpha = 0.22f)"),
        ("listOf(Color.White.copy(alpha = 0.30f), rim.copy(alpha = 0.12f), Color.Transparent)", "listOf(Color.White.copy(alpha = 0.18f), rim.copy(alpha = 0.08f), Color.Transparent)"),
        ("drawCircle(line.copy(alpha = 0.16f)", "drawCircle(line.copy(alpha = 0.11f)"),
        ("copy(alpha = if (isNightPhase()) 0.46f else 0.56f)", "copy(alpha = if (isNightPhase()) 0.32f else 0.40f)"),
        ("Color.White.copy(alpha = 0.88f)", "Color.White.copy(alpha = 0.66f)"),
        ("Color.White.copy(alpha = 0.45f)", "Color.White.copy(alpha = 0.34f)"),
        ("Color.White.copy(alpha = 0.85f)", "Color.White.copy(alpha = 0.62f)"),
        ("Color.White.copy(alpha = 0.40f)", "Color.White.copy(alpha = 0.28f)"),
    ]
    for old, new in pairs:
        segment = replace_once(segment, old, new, "soften glass bubble highlight")
    return segment
edit_segment(aero, "internal fun DrawScope.drawGlassBubble", "private fun DrawScope.skinMarks", soften_bubble, "soften crystal bubble rendering")

def soften_marks(segment):
    pairs = [
        ("Color(0xFF7CF2C8) else Color(0xFFB79BFF)).copy(alpha = 0.34f)", "Color(0xFF7CF2C8) else Color(0xFFB79BFF)).copy(alpha = 0.24f)"),
        ("line.copy(alpha = 0.55f)", "line.copy(alpha = 0.40f)"),
        ("tint.copy(alpha = 0.30f)", "tint.copy(alpha = 0.21f)"),
        ("Stroke(r * 0.09f)", "Stroke(r * 0.065f)"),
        ("Color.White.copy(alpha = 0.45f)", "Color.White.copy(alpha = 0.32f)"),
        ("Color.White.copy(alpha = 0.55f)", "Color.White.copy(alpha = 0.38f)"),
        ("Color(0xFFB6F23A).copy(alpha = 0.85f)", "Color(0xFFB6F23A).copy(alpha = 0.64f)"),
        ("Color(0xFF3E8E3E).copy(alpha = 0.40f)", "Color(0xFF3E8E3E).copy(alpha = 0.28f)"),
        ("Color(0xFF3E8E3E).copy(alpha = 0.30f)", "Color(0xFF3E8E3E).copy(alpha = 0.21f)"),
        ("Color.White.copy(alpha = 0.30f)", "Color.White.copy(alpha = 0.22f)"),
        ("line.copy(alpha = 0.45f)", "line.copy(alpha = 0.32f)"),
    ]
    for old, new in pairs:
        segment = replace_once(segment, old, new, "soften theme-specific bubble mark")
    return segment
edit_segment(aero, "private fun DrawScope.skinMarks", "internal fun DrawScope.drawPop", soften_marks, "soften theme bubble marks without flattening their palettes")

# 8) Light-theme Now Playing: adapt title/artist pills and transport ink to the actual colour scheme.
now = "android/app/src/main/java/com/biasnil/audioforge/ui/NowPlayingScreen.kt"
def title_button(segment):
    old = """    val pill = if (onClick == null) Modifier else Modifier
        .clip(RoundedCornerShape(50))
        .background(Color.Black.copy(alpha = 0.34f))
        .clickable(onClick = onClick)
    Row(
        pill.padding(horizontal = if (compact) 10.dp else 14.dp, vertical = if (compact) 3.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {"""
    new = """    val shape = RoundedCornerShape(50)
    val clickModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    val pill = Modifier
        .clip(shape)
        .background(Color.Black.copy(alpha = 0.26f))
        .crystalReflection(50.dp, 0.34f)
        .border(0.8.dp, Color.White.copy(alpha = 0.30f), shape)
        .then(clickModifier)
    Row(
        pill.padding(horizontal = if (compact) 10.dp else 14.dp, vertical = if (compact) 3.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {"""
    segment = replace_once(segment, old, new, "use rounded reflective title/artist glass pills")
    return segment
edit_segment(now, "private fun TitleButton(", "/** Fades two opposite", title_button, "theme-aware Now Playing title and artist")

def transport_ink(segment):
    segment = replace_once(segment, "    val accent = MaterialTheme.colorScheme.primary\n    val ghost = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)",
                           "    val accent = MaterialTheme.colorScheme.primary\n    val ink = MaterialTheme.colorScheme.onSurface\n    val ghost = MaterialTheme.colorScheme.surface.copy(alpha = 0.76f)",
                           "use readable theme ink on Now Playing transport")
    segment = replace_once(segment,
        "if (state.shuffleMode == ShuffleMode.Off) Color.White.copy(alpha = 0.55f) else accent",
        "if (state.shuffleMode == ShuffleMode.Off) ink.copy(alpha = 0.68f) else accent",
        "theme-aware secondary shuffle icon")
    segment = replace_once(segment,
        "Ghost(AppIcons.Replay, stringResource(R.string.replay_song), Color.White.copy(alpha = 0.9f), onReplay)",
        "Ghost(AppIcons.Replay, stringResource(R.string.replay_song), ink.copy(alpha = 0.88f), onReplay)",
        "theme-aware replay ghost icon")
    segment = replace_once(segment,
        "if (state.repeatMode == RepeatMode.Off) Color.White.copy(alpha = 0.55f) else accent",
        "if (state.repeatMode == RepeatMode.Off) ink.copy(alpha = 0.68f) else accent",
        "theme-aware repeat ghost icon")
    return segment
edit_segment(now, "private fun Controls(", "/** The row over the waveform", transport_ink, "theme-aware Now Playing transport icons")
edit(now, "val muted = Color.White.copy(alpha = 0.85f)",
     "val muted = Color.White.copy(alpha = 0.94f)",
     "strengthen shuffle/repeat/favourite contrast over the artwork")
edit(now,
     ".background(Color.Black.copy(alpha = 0.28f))\n                            .padding(horizontal = 12.dp, vertical = 8.dp),",
     ".background(MaterialTheme.colorScheme.surface.copy(alpha = 0.78f))\n                            .crystalReflection(28.dp, 0.48f)\n                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.38f), RoundedCornerShape(28.dp))\n                            .padding(horizontal = 12.dp, vertical = 8.dp),",
     "light/dark lyrics pane surface")

# 9) Mini-player colour is neutralized; its controls/navigation remain unchanged.
mini = "android/app/src/main/java/com/biasnil/audioforge/ui/MiniPlayerBar.kt"
edit(mini, "color = MaterialTheme.colorScheme.surface.copy(alpha = 0.12f)",
     "color = MaterialTheme.colorScheme.surface.copy(alpha = 0.36f)", "raise mini-player surface contrast")
edit(mini, ".aeroGloss(36.dp, strength = 0.55f)",
     ".aeroGloss(36.dp, strength = 0.36f)\n                .crystalReflection(36.dp, 0.48f)", "soften and reflect mini-player glass")
edit(mini, ".border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.38f), RoundedCornerShape(50))",
     ".border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.44f), RoundedCornerShape(50))",
     "remove over-saturated mini-player outline")

# 10) Home albums get a restrained irregular masonry rhythm (not an evenly tiled wall).
home = "android/app/src/main/java/com/biasnil/audioforge/ui/HomeScreen.kt"
edit(home, "        val ratio = 1f\n",
     "        val ratio = when (index % 5) { 0 -> 0.90f; 1 -> 1.12f; 2 -> 0.96f; 3 -> 1.08f; else -> 0.86f }\n",
     "restore uneven album-cover mosaic heights")
edit_segment(home, "private fun AlbumMasonryTile", "/**\n * Albums as two", lambda seg: replace_once(
    seg,
    ".aspectRatio(1f / heightPerWidth)\n                .clip(RoundedCornerShape(20.dp)),",
    ".aspectRatio(1f / heightPerWidth)\n                .clip(RoundedCornerShape(20.dp))\n                .crystalReflection(20.dp, 0.34f),",
    "reflective album mosaic artwork"), "add reflections to the Home album mosaic")

# 11) Game hub cards keep both Rhythm Games and Sound Studio destinations; add a restrained sheen.
hub = "android/app/src/main/java/com/biasnil/audioforge/ui/GameHubPage.kt"
edit(hub, ".border(1.5.dp, Color.White.copy(alpha = 0.35f), shape)\n",
     ".border(1.5.dp, Color.White.copy(alpha = 0.35f), shape)\n            .crystalReflection(28.dp, 0.52f)\n",
     "add sheen to rhythm-game cards")
edit(hub, ".border(1.5.dp, Color.White.copy(alpha = 0.38f), shape)\n",
     ".border(1.5.dp, Color.White.copy(alpha = 0.38f), shape)\n            .crystalReflection(28.dp, 0.52f)\n",
     "add sheen to Sound Studio launcher card")

# 12) Give the existing bottom dock a material glass body and reflected top edge; tab identities,
# labels, selection, ordering and click routing are deliberately unchanged.
dock = "android/app/src/main/java/com/biasnil/audioforge/ui/AeroDock.kt"
edit(
    dock,
    "    val glass: Brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))\n    val glassy = aero || win7 || mix",
    "    val glassy = aero || win7 || mix\n    val glass: Brush = Brush.verticalGradient(\n        listOf(\n            scheme.surface.copy(alpha = if (glassy) 0.34f else 0.92f),\n            scheme.surface.copy(alpha = if (glassy) 0.24f else 0.84f),\n        ),\n    )",
    "add neutral material fill to the existing bottom dock",
)
edit(
    dock,
    "            .background(glass)\n            .border(0.6.dp, Color.White.copy(alpha = 0.20f), shape)",
    "            .background(glass)\n            .crystalReflection(DockMetrics.dockCornerRadius, if (glassy) 0.38f else 0.24f)\n            .border(0.6.dp, scheme.outline.copy(alpha = 0.36f), shape)",
    "reflect the existing bottom dock without changing navigation icons",
)
edit(
    dock,
    """                        } else {
                            Icon(
                                icon,
                                contentDescription = label,
                                tint = if (isSelected) accent else onBar.copy(alpha = if (glassy) 0.85f else 0.75f),
                                modifier = Modifier.size(28.dp),
                            )
                        }""",
    """                        } else {
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(scheme.surface.copy(alpha = if (isSelected) 0.24f else 0.12f))
                                    .crystalReflection(999.dp, if (isSelected) 0.44f else 0.24f)
                                    .border(0.7.dp, scheme.outline.copy(alpha = if (isSelected) 0.34f else 0.18f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    icon,
                                    contentDescription = label,
                                    tint = if (isSelected) accent else onBar.copy(alpha = if (glassy) 0.85f else 0.75f),
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }""",
    "add reflective icon backplates to the existing bottom navigation symbols",
)

# Folder rows are kept intact and interactive, but now sit on translucent reflected surfaces.
folders = "android/app/src/main/java/com/biasnil/audioforge/ui/FoldersTab.kt"
edit(
    folders,
    "import androidx.compose.foundation.layout.width\n",
    "import androidx.compose.foundation.layout.width\nimport androidx.compose.foundation.background\nimport androidx.compose.ui.draw.clip\nimport androidx.compose.foundation.shape.RoundedCornerShape\n",
    "import reflective folder-row surface helpers",
)
edit(
    folders,
    "            ListItem(\n                colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),",
    "            ListItem(\n                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.68f)).crystalReflection(18.dp, 0.50f),\n                colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),",
    "reflect added-folder list rows while keeping chips and remove actions",
)
edit(
    folders,
    "        ListItem(\n            colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),",
    "        ListItem(\n            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.68f)).crystalReflection(18.dp, 0.50f),\n            colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),",
    "reflect phone-library folder rows while retaining switches and chips",
)

# 13) Match fetched lyrics to the requested recording when the provider supplies identity metadata.
lyrics = "android/app/src/main/java/com/biasnil/audioforge/lyrics/Lyrics.kt"
edit(lyrics,
     "data class LyricsCandidate(val durationSeconds: Double?, val synced: String, val plain: String)",
     """data class LyricsCandidate(
    val durationSeconds: Double?,
    val synced: String,
    val plain: String,
    val trackName: String? = null,
    val artistName: String? = null,
)

private fun normalizedLyricsIdentity(value: String): String = value
    .lowercase(java.util.Locale.ROOT)
    .replace(Regex("\\\\b(feat(?:uring)?\\\\.?|ft\\\\.?)\\\\b.*$"), " ")
    .replace(Regex("[^\\\\p{L}\\\\p{N}]+"), " ")
    .trim()
    .replace(Regex("\\\\s+"), " ")

internal fun lyricsIdentityMatches(expected: String, actual: String): Boolean {
    val left = normalizedLyricsIdentity(expected)
    val right = normalizedLyricsIdentity(actual)
    return left.isNotBlank() && left == right
}""",
     "store provider title and artist alongside lyrics candidates")
edit(lyrics,
     "fun pickLyrics(candidates: List<LyricsCandidate>, trackDurationMs: Long): Pair<String, Boolean>? {\n    val withLyrics = candidates.filter { it.synced.isNotBlank() || it.plain.isNotBlank() }\n    if (withLyrics.isEmpty()) return null\n    val durationMatched = if (trackDurationMs > 0) {\n        withLyrics.filter { c -> c.durationSeconds != null && kotlin.math.abs(c.durationSeconds * 1000 - trackDurationMs) <= 5_000 }\n    } else emptyList()\n    for (pool in listOf(durationMatched, withLyrics)) {\n        pool.firstOrNull { it.synced.isNotBlank() }?.let { return it.synced to true }\n        pool.firstOrNull { it.plain.isNotBlank() }?.let { return it.plain to false }\n    }\n    return null\n}",
     """fun pickLyrics(
    candidates: List<LyricsCandidate>,
    trackDurationMs: Long,
    trackTitle: String = "",
    trackArtist: String = "",
): Pair<String, Boolean>? {
    val withLyrics = candidates.filter { it.synced.isNotBlank() || it.plain.isNotBlank() }
    if (withLyrics.isEmpty()) return null
    val identityMatched = withLyrics.filter { candidate ->
        (trackTitle.isBlank() || candidate.trackName.isNullOrBlank() || lyricsIdentityMatches(trackTitle, candidate.trackName)) &&
            (trackArtist.isBlank() || candidate.artistName.isNullOrBlank() || lyricsIdentityMatches(trackArtist, candidate.artistName))
    }
    if (identityMatched.isEmpty()) return null
    val durationMatched = if (trackDurationMs > 0) {
        identityMatched.filter { c -> c.durationSeconds != null && kotlin.math.abs(c.durationSeconds * 1000 - trackDurationMs) <= 5_000 }
    } else emptyList()
    for (pool in listOf(durationMatched, identityMatched)) {
        pool.firstOrNull { it.synced.isNotBlank() }?.let { return it.synced to true }
        pool.firstOrNull { it.plain.isNotBlank() }?.let { return it.plain to false }
    }
    return null
}""",
     "reject mismatched LRCLIB title/artist while preserving old call signatures")

lyrics_repo = "android/app/src/main/java/com/biasnil/audioforge/lyrics/LyricsRepository.kt"
edit(lyrics_repo,
     """                    LyricsCandidate(
                        durationSeconds = if (result.isNull("duration")) null else result.optDouble("duration"),
                        synced = result.stringOrEmpty("syncedLyrics"),
                        plain = result.stringOrEmpty("plainLyrics"),
                    )""",
     """                    LyricsCandidate(
                        durationSeconds = if (result.isNull("duration")) null else result.optDouble("duration"),
                        synced = result.stringOrEmpty("syncedLyrics"),
                        plain = result.stringOrEmpty("plainLyrics"),
                        trackName = result.optString("trackName").takeIf { it.isNotBlank() },
                        artistName = result.optString("artistName").takeIf { it.isNotBlank() },
                    )""",
     "read LRCLIB track identity for safe matching")
edit(lyrics_repo, "pickLyrics(candidates, track.durationMs)",
     "pickLyrics(candidates, track.durationMs, track.title, track.artist)",
     "match LRCLIB lyrics to current title and artist")
edit(lyrics_repo,
     """            val trackId = JSONObject(searchBody).optJSONObject("message")?.optJSONObject("body")
                ?.optJSONArray("track_list")?.optJSONObject(0)
                ?.optJSONObject("track")?.optLong("track_id") ?: return null
            if (trackId <= 0) return null""",
     """            val resultTrack = JSONObject(searchBody).optJSONObject("message")?.optJSONObject("body")
                ?.optJSONArray("track_list")?.optJSONObject(0)?.optJSONObject("track") ?: return null
            val resultTitle = resultTrack.optString("track_name")
            val resultArtist = resultTrack.optString("artist_name")
            if (!lyricsIdentityMatches(track.title, resultTitle)) return null
            if (track.artist.isNotBlank() && !lyricsIdentityMatches(track.artist, resultArtist)) return null
            val trackId = resultTrack.optLong("track_id")
            if (trackId <= 0) return null""",
     "reject incorrect Musixmatch track-search matches")

# Every transformation has passed its anchor check. Only now write all source updates.
for rel, updated in changes.items():
    path = ROOT / rel
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(updated, encoding="utf-8")
    print(f"[trackfusion-additive] updated {rel}")

print(f"[trackfusion-additive] complete: {len(changes)} existing source files updated; no project files removed")
PY
