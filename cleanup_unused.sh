#!/bin/sh
# Selectively undo the 2026-12-31 Android 10 port patch while retaining only
# the translucent glass treatment for Settings option panels.
set -eu

ROOT=$(git rev-parse --show-toplevel 2>/dev/null) || {
  echo "ERROR: Run this rollback from inside the Track Fusion Git repository." >&2
  exit 1
}
cd "$ROOT"

# Exact repository state immediately before the offending patch.
BASE_COMMIT=${TRACK_FUSION_ROLLBACK_BASE:-690ec0214e16d6545ab231ada6192b3a8d8c3a79}

if ! git remote get-url origin >/dev/null 2>&1; then
  echo "ERROR: The repository has no 'origin' remote; cannot retrieve the pre-patch files." >&2
  exit 1
fi

echo "Fetching pre-patch source state: $BASE_COMMIT"
git fetch --no-tags --depth=1 origin "$BASE_COMMIT"
git cat-file -e "${BASE_COMMIT}^{commit}"

# These are the 29 pre-existing source/resource files changed by the patch.
# CrystalGlass.kt was newly added and is removed separately below.
RESTORE_PATHS='
android/app/src/main/java/com/biasnil/audioforge/playback/PlaybackManager.kt
android/app/src/main/java/com/biasnil/audioforge/ui/AeroDock.kt
android/app/src/main/java/com/biasnil/audioforge/ui/AnimeMascot.kt
android/app/src/main/java/com/biasnil/audioforge/ui/BeatBubbles.kt
android/app/src/main/java/com/biasnil/audioforge/ui/BeatCascade.kt
android/app/src/main/java/com/biasnil/audioforge/ui/BeatGameMenu.kt
android/app/src/main/java/com/biasnil/audioforge/ui/Common.kt
android/app/src/main/java/com/biasnil/audioforge/ui/CoverBackdrop.kt
android/app/src/main/java/com/biasnil/audioforge/ui/DetailPages.kt
android/app/src/main/java/com/biasnil/audioforge/ui/FirstRunSetupWizard.kt
android/app/src/main/java/com/biasnil/audioforge/ui/FrutigerAero.kt
android/app/src/main/java/com/biasnil/audioforge/ui/GameHubPage.kt
android/app/src/main/java/com/biasnil/audioforge/ui/GlassMenu.kt
android/app/src/main/java/com/biasnil/audioforge/ui/HomeScreen.kt
android/app/src/main/java/com/biasnil/audioforge/ui/LengthLimitPages.kt
android/app/src/main/java/com/biasnil/audioforge/ui/MiniPlayerBar.kt
android/app/src/main/java/com/biasnil/audioforge/ui/MoreTiles.kt
android/app/src/main/java/com/biasnil/audioforge/ui/NowPlayingScreen.kt
android/app/src/main/java/com/biasnil/audioforge/ui/SettingsControls.kt
android/app/src/main/java/com/biasnil/audioforge/ui/SettingsTab.kt
android/app/src/main/java/com/biasnil/audioforge/ui/SoundStudioPage.kt
android/app/src/main/java/com/biasnil/audioforge/ui/ThemeSettings.kt
android/app/src/main/java/com/biasnil/audioforge/ui/VideoCutDialog.kt
android/app/src/main/java/com/biasnil/audioforge/ui/Visualizers.kt
android/app/src/main/java/com/biasnil/audioforge/ui/Windows7.kt
android/app/src/main/res/drawable/widget_background.xml
android/app/src/main/res/drawable/widget_fill_shape.xml
android/app/src/main/res/drawable/widget_glass.xml
android/app/src/main/res/drawable/widget_play_background.xml
'

# Restore each touched file atomically. Refuse partial rollback if a required
# pre-patch file is missing.
printf '%s\n' "$RESTORE_PATHS" | while IFS= read -r path; do
  [ -n "$path" ] || continue
  if ! git cat-file -e "${BASE_COMMIT}:${path}" 2>/dev/null; then
    echo "ERROR: Expected pre-patch file is missing from ${BASE_COMMIT}: $path" >&2
    exit 1
  fi
  mkdir -p "$(dirname "$path")"
  tmp="${path}.rollback-tmp"
  git show "${BASE_COMMIT}:${path}" > "$tmp"
  mv "$tmp" "$path"
done

# Remove the global glass utility introduced by the offending patch. The
# Settings option-panel surface below is deliberately self-contained.
rm -f android/app/src/main/java/com/biasnil/audioforge/ui/CrystalGlass.kt

# Keep only the Settings option-panel glass treatment. All other SettingsControls
# behavior is restored from the previous source state.
python3 - <<'PY'
from pathlib import Path

path = Path("android/app/src/main/java/com/biasnil/audioforge/ui/SettingsControls.kt")
source = path.read_text(encoding="utf-8")
old = '''internal fun settingsSurface(): Modifier {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    return Modifier
        .padding(horizontal = 12.dp, vertical = 5.dp)
        .clip(shape)
        .background(panelFill(scheme.surface))
        .border(1.dp, scheme.onSurface.copy(alpha = 0.075f), shape)
}'''
new = '''internal fun settingsSurface(): Modifier {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val shape = RoundedCornerShape(22.dp)
    val glassFill = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (dark) 0.10f else 0.28f),
            Color.White.copy(alpha = if (dark) 0.035f else 0.12f),
        ),
    )
    val glassRim = Brush.linearGradient(
        0f to Color.White.copy(alpha = if (dark) 0.34f else 0.62f),
        0.52f to Color.White.copy(alpha = if (dark) 0.10f else 0.24f),
        1f to Color.White.copy(alpha = if (dark) 0.22f else 0.44f),
    )
    return Modifier
        .padding(horizontal = 12.dp, vertical = 5.dp)
        .clip(shape)
        .background(glassFill)
        .border(0.9.dp, glassRim, shape)
}'''
count = source.count(old)
if count != 1:
    raise SystemExit(
        f"ERROR: Expected exactly one original settingsSurface() block, found {count}; "
        "refusing to write an uncertain glass edit."
    )
path.write_text(source.replace(old, new, 1), encoding="utf-8")
PY

# Verify restored Light treatments and ensure no other screen still depends on
# the removed global crystal-glass helpers.
NOW_PLAYING=android/app/src/main/java/com/biasnil/audioforge/ui/NowPlayingScreen.kt
DETAIL=android/app/src/main/java/com/biasnil/audioforge/ui/DetailPages.kt
BACKDROP=android/app/src/main/java/com/biasnil/audioforge/ui/CoverBackdrop.kt
SETTINGS=android/app/src/main/java/com/biasnil/audioforge/ui/SettingsControls.kt

grep -Fq '!npDark -> Color(0xFFF4F7FC)' "$NOW_PLAYING" || {
  echo "ERROR: Now Playing Light palette postcondition failed." >&2; exit 1;
}
grep -Fq 'Color.White.copy(alpha = 0.52f)' "$DETAIL" || {
  echo "ERROR: Album/collection Light veil postcondition failed." >&2; exit 1;
}
grep -Fq 'alpha(if (dark) 0.90f else 0.78f)' "$BACKDROP" || {
  echo "ERROR: Album cover Light rendering postcondition failed." >&2; exit 1;
}
grep -Fq '.background(glassFill)' "$SETTINGS" || {
  echo "ERROR: Settings option glass surface postcondition failed." >&2; exit 1;
}
if grep -R -n -E '\.(crystalGlass|crystalDialogSurface|crystalControlTrack|crystalSmallReflection)\(' android/app/src/main/java/com/biasnil/audioforge/ui; then
  echo "ERROR: Found a leftover call to the removed global crystal-glass helpers." >&2
  exit 1
fi

rm -f cleanup_unused.sh
echo "Selective rollback complete: pre-patch UI restored; Settings option-panel glass retained; Light Now Playing and Album treatments restored."
