# Track Fusion — Android 10 TextureView crash fix

## Root cause
`RayTracingTextureView` called `TextureView.setBackgroundColor(Color.TRANSPARENT)` during construction. On Android 10/API 29 this delegates to `TextureView.setBackgroundDrawable`, which throws `UnsupportedOperationException` because TextureView does not support background drawables.

## Fix
- Removed the background-color call. `TextureView.setOpaque(false)` and the EGL alpha channel are sufficient for transparent composition.
- Guarded TextureView construction. If the platform rejects construction with `UnsupportedOperationException`, the app returns a transparent placeholder and switches to the existing Canvas renderer.
- Added a process-wide fallback guard so a failed GLES path is not retried on subsequent compositions during the same app process.
- Kept the existing simple 3D Glass setting and effect; no user-facing switches were added or removed.

## Scope
Only two Kotlin source files are replaced:
- `android/app/src/main/java/com/biasnil/audioforge/ui/RayTracingGlOverlay.kt`
- `android/app/src/main/java/com/biasnil/audioforge/ui/NeoLight.kt`

No project files or assets are deleted.
