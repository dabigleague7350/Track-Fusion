#!/bin/sh
set -e
rm -f android/app/src/main/java/com/biasnil/audioforge/emu/EmulatorCores.kt
rm -f android/app/src/main/java/com/biasnil/audioforge/emu/RetroAchievements.kt
rm -f android/app/src/main/java/com/biasnil/audioforge/ui/EmulatorCoresPage.kt
rm -f android/app/src/main/java/com/biasnil/audioforge/ui/EmulatorTouchControls.kt
rm -f android/app/src/main/java/com/biasnil/audioforge/ui/EmulatorWebPlayer.kt
rm -f android/app/src/main/java/com/biasnil/audioforge/ui/RetroArchOverlays.kt
rmdir android/app/src/main/java/com/biasnil/audioforge/emu 2>/dev/null || true
