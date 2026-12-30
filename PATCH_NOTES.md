# Track Fusion — rebuilt Android 10+ visual/gameplay patch

This is a **repository-root overlay** for the Track Fusion project. Upload the archive itself to the repository root using the exact filename `patch.zip`, then run the repository's **Build APK** GitHub Actions workflow. The workflow unpacks this overlay into the root before starting Gradle.

The archive intentionally contains only changed/new project files and this note. It is not a full source archive and does not contain a prebuilt APK.

## Rebuilt 3D Glass / ray-light renderer

- Replaces the active Android 10–12 Canvas-only lighting path and Android 13+ AGSL split with a single OpenGL ES 2.0 / GLSL ES 1.00 renderer available from the app's Android 10 minimum API onward.
- The fragment shader traces camera rays against procedural glass spheres, computes sphere intersections, reflected and refracted environment colour, Fresnel edge response, specular highlights and caustic-like lighting. It also layers animated procedural cloud noise, phase-coloured atmospheric bloom, directional light shafts, moon glow and touch-reactive ripples.
- Uses the existing Day Cycle phase data and app accent rather than introducing a competing palette or a second time-of-day setting.
- Runs in a transparent `TextureView` with EGL owned by a dedicated render thread. The shader renders into a reduced-resolution framebuffer and is upscaled for the final pass. The standard preset uses a 50% internal render size; the existing internal quality value can select lower or higher scale without adding user-facing controls.
- The effect remains one **3D Glass** toggle. No new shader settings page or confusing collection of switches is added.
- If EGL setup, shader compilation or presentation fails on a device, the overlay switches to a lighter Compose Canvas fallback. GLES 2.0 is declared as optional so a driver problem does not prevent installation.
- This is **ray-tracing-inspired raster shader work**, not hardware ray tracing. It does not require Vulkan ray-tracing extensions and cannot guarantee identical performance or appearance on every Android 10+ GPU.

## Rhythm games and hold notes

- Uses a shared chart-balancing path across Beat Bubbles, Tiles Bubbles and Bubbles Orbit.
- Adds a common Hold notes option and captures that option when a run starts, so changing the menu does not unexpectedly alter an active chart.
- Preserves detected sustains where the chart is not overloaded, adds holds at a predictable difficulty-scaled cadence, lengthens very short holds to a playable minimum, and limits holds to about one third of a chart so dense analyser output remains mostly tappable.
- Updates the Beat Bubbles hold marker to use a readable theme/phase glass treatment and progress ring.
- Extends unit-test coverage for difficulty steps, hold density, hold disabling, hazards, chords, and timing windows.

## Day/night and appearance

- Makes automatic time updates invalidate the visual state as the clock moves, including when the user keeps a fixed Light or Dark appearance.
- Applies the day-phase atmospheric wash to the Classic backdrop as well as the other supported scene families, and synchronizes the Bubble Intro palette with the active phase.
- Adds day/night-specific Eco sightings: fireflies at night; daytime animal and distant cameo elements remain separated so their animation paths do not overlap.
- Adds short descriptions to the nine special-theme cards and gives the cards more room to show them.
- Makes the light group/album detail surface legible over a dark cover-derived blur, and replaces the Tab bar settings' low-contrast transparent rows with opaque theme-aware surfaces.

## Wallpaper preview and assignments

- Turns the minimized wallpaper preview into a small live floating player with pause/resume, elapsed time, reopen, and dismiss controls. The root host keeps the draft alive while navigating between pages.
- Adds a usable preview volume control and more playback-speed choices. Follow song locks speed at 1× while enabled.
- Saves volume, speed, and fit preferences for the resulting trimmed clip; new wallpaper assignments default to an audible but adjustable 70% instead of silently muting the video.
- Starts preview playback at the selected trim-in point.
- Preserves Follow song when an existing wallpaper assignment is replaced/trimmed, instead of silently resetting the flag.

## Search, Home, and supporting copy

- Makes Find this song on editable by title/artist, supports an optional soundtrack album, searches catalogues/YouTube/Bandcamp together, filters unrelated catalogue results, and prevents an older slow search from overwriting a newer query.
- Improves the Home Genre Roulette action layout on narrow screens.
- Restores explanatory text in settings switch rows and makes the shared supporting-copy component render text instead of suppressing it. Restores missing English/Arabic setting explanations; blank translated overrides are removed so untranslated locales fall back to English.
- Adds the missing paused-run rules string in English and Arabic.
- Adds concise Sound Studio helper copy. The source already keeps Sound Studio separate from the Game Hub, so that separation is preserved.

## Scope and safety

- There are no file deletions in this patch. No cleanup shell script is included, and no destructive script is required.
- The legacy AGSL experiment remains in the source tree but is no longer the active renderer. Keeping it avoids unnecessary source deletion while the GLES2 implementation is tested on more devices.
- Crossfade remains intentionally disabled in the supplied project; this patch does not change that playback policy or expose a non-functional switch.
- The existing 10-phase Day Cycle is reused; no second time-of-day system is introduced.

## Checks performed here

- Kotlin syntax/type smoke compile of `RayTracingGlOverlay.kt` and `NeoLight.kt` against lightweight Android/Compose API stubs: **passed**. This is not a full Android Gradle compile.
- Standalone `GameBalance` chart smoke test across all four difficulties: **passed**. It exercised note counts, minimum gaps, detected/added holds, the one-third hold cap on hold-heavy charts, no-holds mode, gold-note share, hazards, and chords.
- All 10 `strings.xml` locale files parsed successfully; no duplicate resource names.
- Kotlin-source `R.string` reference scan: no missing default-locale string resources.
- Locale format-placeholder comparison: no mismatches (literal-percent strings marked `formatted="false"` are excluded from format-token comparison).
- GLSL source structure/uniform scan: balanced braces/parentheses and no unused declared uniforms detected by the static scan.
- The ZIP is checked for integrity and extracted over a clean copy of the supplied source to verify every overlay file lands at the expected repository path.

## Build and runtime validation still required

A full Android/Compose Gradle build, Android unit-test task, APK installation, and live EGL/GLSL GPU test were **not completed in this environment**. The Gradle wrapper needs Gradle 8.14.3, which was not cached here and could not be downloaded because the environment could not resolve the Gradle distribution host. No GLSL validator or Android device/emulator was available for GPU-side validation.

Treat this as a source-reviewed and smoke-tested patch, **not** as a confirmed passing APK. The GitHub Actions runner should perform the real `assembleGithubRelease` build and publish the APK artifact. If the release build has device-independent optimizer issues, the workflow can also be run with the `debug` variant.
