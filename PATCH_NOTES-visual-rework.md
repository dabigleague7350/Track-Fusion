# Track Fusion visual recovery patch

This is a guarded source-edit patch for the current `dabigleague7350/Track-Fusion` `main` branch as inspected on 2026-12-30 (HEAD `7b5a4c074e9618d261112f0e100320443133b85a`).

## What it changes

- Removes the second, overlapping legacy image layer from the Aqua, Eco and Aero animated scenes, leaving one coherent scene per theme.
- Makes Aqua, Eco and Aero sky gradients and light-source positions follow the existing ten-phase day/night system.
- Removes Eco's evenly spaced boulevard, lane marks, repeated trees and lamp row; reduces crowding from clouds, turbines, drifting leaves, pollen, seeds, grass and flowers.
- Softens Aero/Aqua touch reactions into cleaner water-like ripples; simplifies cloud silhouettes and reduces overly dense foreground vegetation.
- Reduces the global daylight wash and the optional 3D Glass overlay intensity so they illuminate the theme instead of repainting it.
- Prevents duplicate Eco/Aqua visitors from being drawn by both the scene and the shared living-object layer.
- Restores a near-white, readable Now Playing light-mode deck and reduces the cover/video colour wash in light mode.
- Gives Home's featured and secondary artist cards readable surfaces without changing Rediscover Albums or its reshuffle action.
- Removes Sound Studio from the Rhythm Games hub and Now Playing game sheet; it remains a separate destination. The Sound Studio visualizer keeps its current height, with clearer tap/drag guidance.
- Keeps the earlier Android 10 `TextureView` crash fix and the duplicate-resource fix intact; this patch does not edit the GL renderer or resource XML files.

## How it applies

The ZIP contains `cleanup_unused.sh`. The repository's Build APK workflow automatically runs this script after applying `patch.zip`, then removes the script itself. The script checks all expected source blocks before writing any modified file. If the checked-out source no longer matches, it exits without modifying any of the targeted files.

## Validation and limitations

- Shell syntax check: passed (`sh -n`).
- Embedded Python syntax check: passed (`python3 -m py_compile`).
- Live GitHub source anchors and the Eco block-removal regex were checked against the inspected `main` source.
- ZIP integrity is checked before delivery.
- A new Gradle APK build and physical-device visual test have not been run for these visual changes. The previous release build succeeded before this new patch; that is not evidence that this new patch builds or renders correctly.
