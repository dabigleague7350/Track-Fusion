#!/bin/sh
set -eu

# Android treats .mp3 and .wav files with the same basename as one raw resource.
# The patch supplies the new bubble_intro.wav, so remove the previous MP3 before Gradle runs.
OLD_INTRO="android/app/src/main/res/raw/bubble_intro.mp3"
if [ -f "$OLD_INTRO" ]; then
  rm -f "$OLD_INTRO"
  echo "Removed duplicate Android raw resource: $OLD_INTRO"
fi
