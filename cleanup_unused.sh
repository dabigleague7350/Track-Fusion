#!/bin/sh
set -eu

# Remove verified unreferenced legacy scenes and orphaned drawables.
rm -f -- "android/app/src/main/java/com/biasnil/audioforge/ui/AccentObjects.kt"
rm -f -- "android/app/src/main/java/com/biasnil/audioforge/ui/AlbumAnalysisBar.kt"
rm -f -- "android/app/src/main/java/com/biasnil/audioforge/ui/AquaScene.kt"
rm -f -- "android/app/src/main/java/com/biasnil/audioforge/ui/CartoonTexture.kt"
rm -f -- "android/app/src/main/java/com/biasnil/audioforge/ui/FlatScenes.kt"
rm -f -- "android/app/src/main/java/com/biasnil/audioforge/ui/GlassHallScene.kt"
rm -f -- "android/app/src/main/java/com/biasnil/audioforge/ui/HomeMenu.kt"
rm -f -- "android/app/src/main/java/com/biasnil/audioforge/ui/PhotoBackdrop.kt"
rm -f -- "android/app/src/main/java/com/biasnil/audioforge/ui/RayTracedScene.kt"
rm -f -- "android/app/src/main/java/com/biasnil/audioforge/ui/VocaloidArtGallery.kt"
rm -f -- "android/app/src/main/res/drawable-nodpi/feature_guide.jpg"
rm -f -- "android/app/src/main/res/drawable-nodpi/vocaloid_ensemble.webp"
