# Track Fusion — final patch (repository-root layout)

## Exact target
- Repository: https://github.com/dabigleague7350/Track-Fusion
- Branch: `main`
- Verified base commit: `3e9f1b5219b4bfefcc1e6f5a8159f2e8ff941113`
- Repository root contains `android/` directly. All paths in `patch.diff` and the overlay ZIP are relative to that root.

## Apply from the repository root
Run:

```bash
git apply --check /path/to/patch.diff
git apply /path/to/patch.diff
```

Do not put this ZIP or its contents inside a new `Track-Fusion-final-combined-patch/` directory. The source overlay starts at `android/` and belongs directly in the repository root. `patch.diff` includes the deletion of the old MP3 resource and addition of the WAV resource.

## Included changes
- Original richer bubble intro restored, including the layered 568-bubble sequence and timing improvements.
- Background/ray-light work from the initial patch: responsive light effects, reflections and a lighter fallback path for older Android devices.
- Wallpaper sync and preview behavior from the initial patch.
- Sonic album action controls aligned to a consistent accent, shape, fill, outline and icon sizing.
- Song-row equalizer animation uses the existing audio FFT/visualizer feed rather than timer-only pulsing.
- Test album cover remains the original `minigame_cover.webp` from the repository. No shattered-glass overlay, recolor or replacement artwork is applied to the cover. Its separate dark violet/blue backdrop remains.
- Intro audio replaced with a 3.160-second, 44.1 kHz stereo WAV with a softened final 300 ms; the animation duration is synchronized to 3.160 seconds.
- Removes `android/app/src/main/res/raw/bubble_intro.mp3` and adds `android/app/src/main/res/raw/bubble_intro.wav`. Do not retain both resources with the same Android resource name.

## Verification
- The ten edited source files' base Git blob SHAs match the current repository `main` branch as read during preparation.
- Patch paths start with `android/`, not `Track-Fusion-main/android/`.
- `git apply --check` passed against a clean extraction of the exact source snapshot.
- Applying the patch reproduced the final project tree byte-for-byte (443 files); `git diff --check` passed.
- ZIP integrity test passed.
- Full Android Gradle build was not run in this environment; Gradle distribution download was unavailable.
