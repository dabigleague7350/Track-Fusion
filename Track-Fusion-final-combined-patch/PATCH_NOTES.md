# Track Fusion — final combined patch

## Base
Apply to the exact `Track-Fusion-main-album-improved.zip` project snapshot delivered immediately before the two follow-up patches.

## Included changes
- Sonic album action controls share consistent accent, shape, outline, and icon sizing.
- The playing-song row equalizer reads the existing FFT visualizer feed rather than using a timer-only pulse.
- Test album uses the original bundled `minigame_cover.webp` (restored byte-for-byte from the user's original main ZIP); no shattered-glass overlay or cover filter is applied to the album cover. The separate dark violet/blue test-album backdrop remains.
- Intro animation duration is synchronized to 3.160 seconds.
- Intro audio is supplied as a 3.160-second, 44.1 kHz, 16-bit stereo WAV with a softened final 300 ms.
- Removes `bubble_intro.mp3` and adds `bubble_intro.wav`; do not keep both resource files because Android resource names would collide. The Kotlin reference remains `R.raw.bubble_intro`.

## Apply
From the parent directory containing `Track-Fusion-main/`, run `git apply patch.diff`. The patch includes binary changes.

## Verification
- Both source patches applied sequentially with `git apply --check` against their stated baselines.
- Combined patch was generated against the stated base and re-applied successfully in a clean test extraction.
- `git diff --check` passed.
- Original cover SHA-256: `ec6216ed2fda13ffa2bb81dbd8bfb54d60ac50925d8195ebeb089a88e74acf6d`.
- Intro WAV verified: stereo, 44,100 Hz, 16-bit PCM, 3.160 seconds.
- Full Android Gradle build was not run; Gradle distribution download was unavailable in the prior environment.
