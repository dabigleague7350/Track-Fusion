# Track Fusion — additive visual and gameplay patch

**Target repository:** `dabigleague7350/Track-Fusion`  
**Target baseline:** `main` at `f500cac9c4343a3f572b30a40de218a4d0351d86`

This patch is additive and guarded. It updates 18 existing source files and adds one reusable Kotlin helper. It does not remove project source files, resources, pages, settings choices, or navigation entries. The repository's existing GitHub Actions workflow unpacks `patch.zip`, then runs `cleanup_unused.sh` before the Android build.

## New source file in this ZIP

- `android/app/src/main/java/com/biasnil/audioforge/ui/CrystalReflection.kt` — reusable, low-cost Compose reflection/rim overlay. It uses Canvas drawing only (no RenderEffect, AGSL, blur, or API-31-only calls), so it is suitable for Android 10+.

## Existing files updated by the installer

- `AppStore.kt` — persist manual Day/Night modes 1–10 instead of truncating them at 7.
- `AudioForgeApp.kt`, `SettingsTab.kt`, `NeoLight.kt` — connect the existing 3D Glass toggle, quality tier, and lighting-strength settings to the existing OpenGL ES 2.0 renderer. Adds Low / Balanced / High / Ultra and a 0–100% strength control. This is a lightweight shader lighting effect, not hardware ray tracing.
- `SettingsControls.kt` — add the new reflection treatment to existing settings panels.
- `FoldersTab.kt` — give both added-folder and phone-library folder rows reflected translucent surfaces while preserving their chips, switches, and remove actions.
- `AeroDock.kt` — add reflective icon backplates and a neutral glass body to the existing bottom dock; tab symbols, labels, order, and navigation behavior remain unchanged.
- `GameStart.kt` — keep the current Play / Extras / Audacity-preview flow and add the glass treatment to its existing cards.
- `GameBalance.kt` — add a 900 ms starter note only when a chart has no detected event in its first 1.25 seconds; the inserted note is a tap, not a hold, and is added after difficulty thinning.
- `BubbleIntro.kt`, `FrutigerAero.kt` — soften overly large/erratic intro bubbles and harsh internal bubble highlights while preserving the bubble stream and individual theme styles.
- `SoundStudioPage.kt` — reduce excessive card opacity, add reflections to existing cards/chips, and add Deep Ocean and Rainy Window presets. Existing sections, mixer behavior, controls, and six original presets remain.
- `NowPlayingScreen.kt`, `MiniPlayerBar.kt` — soften the title/artist glass, improve secondary control contrast, add a reflective lyrics pane, and neutralize the mini-player tint. The existing Poweramp-inspired swipe transition timings are retained.
- `HomeScreen.kt` — restore varied album mosaic heights and add cover reflections.
- `GameHubPage.kt` — add reflections to existing game and Sound Studio cards without removing either destination.
- `Lyrics.kt`, `LyricsRepository.kt` — keep provider result title/artist metadata and reject clearly mismatched LRCLIB or Musixmatch results.

## Explicitly preserved

- Existing themes, theme-picker choices, and `bg_aero` / `bg_aqua` / `bg_eco` assets.
- Existing 3D Glass toggle and Background bubbles controls.
- Existing GameStart Play / Extras choices, difficulty/focus/approach/density options, and hold-note toggle.
- Existing Audacity preview and `MinigamePreviewAnalysis` implementation (not duplicated).
- Existing Bubbles Orbit hold rendering/progress implementation (not duplicated or moved).
- Existing Sound Studio page, launcher, Rhythm Games page, Home navigation, and Listening Stats routes.
- Existing local/sidecar lyrics and user-edited synced lyrics paths.

## Applying

Place this ZIP at the repository root and run the existing **Build APK** GitHub Actions workflow. The workflow extracts the files first, then runs `cleanup_unused.sh`, then invokes Gradle. The installer verifies every expected source anchor in memory and writes changes only after all checks pass. If the repository has drifted, it stops rather than applying a partial patch.

## Validation status

- Live source anchors were checked against the target `main` commit listed above.
- Shell syntax and embedded Python syntax are checked before delivery.
- ZIP contents and CRC integrity are checked before delivery.
- A complete Gradle build and physical-device visual test have **not** been run here. The GitHub Actions build remains the final compile check.
