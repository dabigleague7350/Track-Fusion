# Track Fusion — corrected final patch (GitHub Actions compatible)

## Target
- Repository: https://github.com/dabigleague7350/Track-Fusion
- Branch/base checked: `main`
- Repository root contains `android/` directly. All overlay paths are relative to that root.

## Important: duplicate intro resource fix
The repository's `Build APK` workflow unpacks `patch.zip` as an overlay; it does not execute `patch.diff` or process `DELETE_THESE_FILES.txt`. The overlay adds `android/app/src/main/res/raw/bubble_intro.wav`, while the checked-out repository still contains `bubble_intro.mp3`. Android maps both to `R.raw.bubble_intro`, causing the duplicate-resource error.

This archive now includes a root-level `cleanup_unused.sh`. The existing workflow automatically runs that script after unpacking and before Gradle, removes `android/app/src/main/res/raw/bubble_intro.mp3`, then commits the deletion. The WAV remains as the single `bubble_intro` resource.

## Installation
- For the repository's GitHub Actions workflow: place this archive at the repository root as `patch.zip`, then run the Build APK workflow. The workflow unpacks it and runs `cleanup_unused.sh` automatically.
- For manual local installation: unzip at the repository root, then run `sh cleanup_unused.sh` before building.
- `patch.diff` remains included for normal `git apply` workflows and contains the tracked-file deletion.

## Included changes
- Restored richer 568-bubble intro sequence and synchronized intro timing.
- Responsive background/ray-light effects and a lighter fallback path.
- Wallpaper sync and preview behavior.
- Sonic album action-control consistency.
- Audio-reactive song-row equalizer.
- Original test-album cover preserved unchanged; separate violet/blue background retained.
- Intro audio changed to the softened 3.160-second WAV.
- Explicit removal of the old MP3 resource before Gradle resource merging.

## Verification
- Confirmed the repository workflow unpacks ZIP overlays and later runs a root `cleanup_unused.sh`.
- Simulated the exact unpack + cleanup sequence: MP3 removed, WAV retained.
- ZIP integrity check passed.
- Full Android build has not yet been rerun after this correction.
