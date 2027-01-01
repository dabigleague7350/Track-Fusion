package com.biasnil.audioforge.ui

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.os.Handler
import android.os.Looper
import android.view.TextureView
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean


/** Process-wide guard: after a device rejects the GLES TextureView, use the Canvas fallback. */
internal object RayTracingRendererFallback {
    @Volatile var disabledForProcess: Boolean = false
}

/** Immutable inputs for one frame of the Android 10+ GLES 2.0 lighting pass. */
internal data class RayGlFrame(
    val light: Boolean,
    val strength: Float,
    val animate: Boolean,
    val quality: Int,
    val phase: DayPhaseSpec,
    val accent: Color,
    val touchX: Float,
    val touchY: Float,
    val touchAtMs: Long,
)

/**
 * GPU shader overlay available from Android 10 onward (OpenGL ES 2.0).
 * TextureView keeps the layer transparent and in the normal view stack, unlike a topmost
 * GLSurfaceView. The render thread owns EGL completely and stops with the TextureView surface.
 */
@Composable
internal fun RayTracingGlOverlay(
    frame: RayGlFrame,
    modifier: Modifier,
    onRendererFailure: () -> Unit,
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            try {
                RayTracingTextureView(context, onRendererFailure).also { it.updateFrame(frame) }
            } catch (_: UnsupportedOperationException) {
                // Some Android builds reject optional TextureView operations at construction.
                // Return a transparent placeholder and let NeoLight switch to its Canvas renderer.
                onRendererFailure()
                View(context)
            }
        },
        update = { view -> (view as? RayTracingTextureView)?.updateFrame(frame) },
    )
}

private class RayTracingTextureView(
    context: Context,
    private val onRendererFailure: () -> Unit,
) : TextureView(context), TextureView.SurfaceTextureListener {
    @Volatile private var latestFrame: RayGlFrame? = null
    @Volatile private var renderer: RayGlRenderer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val failureSent = AtomicBoolean(false)

    init {
        // TextureView must not receive a background drawable or setBackgroundColor():
        // Android 10 throws UnsupportedOperationException from setBackgroundDrawable().
        // setOpaque(false) is sufficient for EGL's alpha channel to composite transparently.
        setOpaque(false)
        surfaceTextureListener = this
        // Do not consume touches: the app's Compose backdrop gesture listener remains active.
        setOnTouchListener { _, _ -> false }
        // EGL renders into this TextureView; keep it composited normally with Compose content.
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    fun updateFrame(frame: RayGlFrame) {
        latestFrame = frame
        renderer?.updateFrame(frame)
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        val next = RayGlRenderer(surface, width, height, latestFrame ?: return) {
            if (failureSent.compareAndSet(false, true)) mainHandler.post { onRendererFailure() }
        }
        renderer?.stopAndJoin()
        renderer = next
        next.start()
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        renderer?.resize(width, height)
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        renderer?.stopAndJoin()
        renderer = null
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    override fun onDetachedFromWindow() {
        renderer?.stopAndJoin()
        renderer = null
        super.onDetachedFromWindow()
    }
}

private class RayGlRenderer(
    private val surfaceTexture: SurfaceTexture,
    width: Int,
    height: Int,
    initialFrame: RayGlFrame,
    private val onFailure: () -> Unit,
) : Thread("TrackFusion-RayGlass-GLES2") {
    @Volatile private var running = true
    @Volatile private var frame = initialFrame
    @Volatile private var viewWidth = width.coerceAtLeast(1)
    @Volatile private var viewHeight = height.coerceAtLeast(1)
    private val dirty = AtomicBoolean(true)
    private val wakeLock = java.lang.Object()

    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var program = 0
    private var positionHandle = -1
    private var resolutionHandle = -1
    private var timeHandle = -1
    private var alphaHandle = -1
    private var lightHandle = -1
    private var sunHandle = -1
    private var touchHandle = -1
    private var moonHandle = -1
    private var rayPowerHandle = -1
    private var skyTopHandle = -1
    private var skyMidHandle = -1
    private var skyHorizonHandle = -1
    private var sunColorHandle = -1
    private var rayColorHandle = -1
    private var cloudLitHandle = -1
    private var cloudShadeHandle = -1
    private var accentHandle = -1
    private var qualityHandle = -1
    private var vertexBuffer: FloatBuffer? = null
    private var presentProgram = 0
    private var presentSampler = -1
    private var presentPosition = -1
    private var sceneFramebuffer = 0
    private var sceneTexture = 0
    private var targetWidth = 0
    private var targetHeight = 0
    private var frameTime = 0f

    fun updateFrame(value: RayGlFrame) {
        frame = value
        dirty.set(true)
        synchronized(wakeLock) { wakeLock.notifyAll() }
    }

    fun resize(width: Int, height: Int) {
        viewWidth = width.coerceAtLeast(1)
        viewHeight = height.coerceAtLeast(1)
        dirty.set(true)
        synchronized(wakeLock) { wakeLock.notifyAll() }
    }

    fun stopAndJoin() {
        running = false
        interrupt()
        synchronized(wakeLock) { wakeLock.notifyAll() }
        if (Thread.currentThread() !== this) {
            try { join(250L) } catch (_: InterruptedException) { interrupt() }
        }
    }

    override fun run() {
        try {
            if (!initEgl() || !initProgram()) {
                onFailure()
                return
            }
            while (running) {
                val current = frame
                val touchAge = if (current.touchAtMs > 0L) (android.os.SystemClock.uptimeMillis() - current.touchAtMs).coerceAtLeast(0L) else Long.MAX_VALUE
                val touchActive = touchAge < BackdropTouch.LIFE_MS
                val shouldDraw = current.animate || touchActive || dirty.getAndSet(false)
                if (shouldDraw) {
                    if (current.animate) frameTime += 1f / 24f
                    drawFrame(current)
                }
                if (current.animate || touchActive) {
                    try { sleep(41L) } catch (_: InterruptedException) { /* stop/update wakes the loop */ }
                } else {
                    synchronized(wakeLock) {
                        if (running && !dirty.get()) {
                            try { wakeLock.wait(1_000L) } catch (_: InterruptedException) { /* re-check state */ }
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            onFailure()
        } finally {
            releaseEgl()
        }
    }

    private fun initEgl(): Boolean {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) return false
        val versions = IntArray(2)
        if (!EGL14.eglInitialize(display, versions, 0, versions, 1)) return false
        val configAttributes = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        if (!EGL14.eglChooseConfig(display, configAttributes, 0, configs, 0, 1, count, 0) || count[0] == 0) return false
        val config = configs[0] ?: return false
        val contextAttributes = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
        eglContext = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, contextAttributes, 0)
        if (eglContext == EGL14.EGL_NO_CONTEXT) return false
        eglSurface = EGL14.eglCreateWindowSurface(display, config, surfaceTexture, intArrayOf(EGL14.EGL_NONE), 0)
        if (eglSurface == EGL14.EGL_NO_SURFACE) return false
        if (!EGL14.eglMakeCurrent(display, eglSurface, eglSurface, eglContext)) return false
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        vertexBuffer = ByteBuffer.allocateDirect(8 * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply { put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); position(0) }
        return true
    }

    private fun initProgram(): Boolean {
        val vertex = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        if (vertex == 0) return false
        val fragment = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        if (fragment == 0) {
            GLES20.glDeleteShader(vertex)
            return false
        }
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vertex)
        GLES20.glAttachShader(program, fragment)
        GLES20.glLinkProgram(program)
        GLES20.glDeleteShader(vertex)
        GLES20.glDeleteShader(fragment)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            GLES20.glDeleteProgram(program)
            program = 0
            return false
        }
        positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
        resolutionHandle = uniform("uResolution")
        timeHandle = uniform("uTime")
        alphaHandle = uniform("uAlpha")
        lightHandle = uniform("uLight")
        sunHandle = uniform("uSunPos")
        touchHandle = uniform("uTouch")
        moonHandle = uniform("uMoon")
        rayPowerHandle = uniform("uRayPower")
        skyTopHandle = uniform("uSkyTop")
        skyMidHandle = uniform("uSkyMid")
        skyHorizonHandle = uniform("uSkyHorizon")
        sunColorHandle = uniform("uSunColor")
        rayColorHandle = uniform("uRayColor")
        cloudLitHandle = uniform("uCloudLit")
        cloudShadeHandle = uniform("uCloudShade")
        accentHandle = uniform("uAccent")
        qualityHandle = uniform("uQuality")
        val presentVertex = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        if (presentVertex == 0) return false
        val presentFragment = compileShader(GLES20.GL_FRAGMENT_SHADER, PRESENT_FRAGMENT_SHADER)
        if (presentFragment == 0) {
            GLES20.glDeleteShader(presentVertex)
            return false
        }
        presentProgram = GLES20.glCreateProgram()
        GLES20.glAttachShader(presentProgram, presentVertex)
        GLES20.glAttachShader(presentProgram, presentFragment)
        GLES20.glLinkProgram(presentProgram)
        GLES20.glDeleteShader(presentVertex)
        GLES20.glDeleteShader(presentFragment)
        val presentStatus = IntArray(1)
        GLES20.glGetProgramiv(presentProgram, GLES20.GL_LINK_STATUS, presentStatus, 0)
        if (presentStatus[0] == 0) return false
        presentSampler = GLES20.glGetUniformLocation(presentProgram, "uScene")
        presentPosition = GLES20.glGetAttribLocation(presentProgram, "aPosition")
        return positionHandle >= 0 && resolutionHandle >= 0 && alphaHandle >= 0 && presentSampler >= 0 && presentPosition >= 0
    }

    private fun uniform(name: String): Int = GLES20.glGetUniformLocation(program, name)

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        if (shader == 0) return 0
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    private fun drawFrame(input: RayGlFrame) {
        if (display == EGL14.EGL_NO_DISPLAY || eglSurface == EGL14.EGL_NO_SURFACE) return
        val w = viewWidth
        val h = viewHeight
        val scale = when (input.quality.coerceIn(0, 3)) {
            0 -> 0.42f
            1 -> 0.50f
            2 -> 0.60f
            else -> 0.68f
        }
        val renderWidth = (w * scale).toInt().coerceAtLeast(128)
        val renderHeight = (h * scale).toInt().coerceAtLeast(128)
        val useOffscreen = ensureSceneTarget(renderWidth, renderHeight)

        if (useOffscreen) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, sceneFramebuffer)
            GLES20.glViewport(0, 0, targetWidth, targetHeight)
        } else {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glViewport(0, 0, w, h)
        }
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glUseProgram(program)
        val buffer = vertexBuffer ?: return
        buffer.position(0)
        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glVertexAttribPointer(positionHandle, 2, GLES20.GL_FLOAT, false, 0, buffer)
        val drawWidth = if (useOffscreen) targetWidth else w
        val drawHeight = if (useOffscreen) targetHeight else h
        GLES20.glUniform2f(resolutionHandle, drawWidth.toFloat(), drawHeight.toFloat())
        GLES20.glUniform1f(timeHandle, frameTime % 4096f)
        GLES20.glUniform1f(alphaHandle, input.strength.coerceIn(0f, 1.0f))
        GLES20.glUniform1f(lightHandle, if (input.light) 1f else 0f)
        GLES20.glUniform2f(sunHandle, input.phase.sunX, 1f - input.phase.sunY)
        val age = if (input.touchAtMs > 0L) (android.os.SystemClock.uptimeMillis() - input.touchAtMs).coerceAtLeast(0L) else Long.MAX_VALUE
        val touch = if (age < BackdropTouch.LIFE_MS) (1f - age / BackdropTouch.LIFE_MS.toFloat()).coerceIn(0f, 1f) else 0f
        GLES20.glUniform3f(touchHandle, (input.touchX / w.toFloat()).coerceIn(0f, 1f), (1f - input.touchY / h.toFloat()).coerceIn(0f, 1f), touch)
        GLES20.glUniform1f(moonHandle, input.phase.moonAmount)
        GLES20.glUniform1f(rayPowerHandle, input.phase.rayStrength)
        setColor(skyTopHandle, input.phase.skyTop)
        setColor(skyMidHandle, input.phase.skyMid)
        setColor(skyHorizonHandle, input.phase.skyHorizon)
        setColor(sunColorHandle, input.phase.sunColor)
        setColor(rayColorHandle, input.phase.rayColor)
        setColor(cloudLitHandle, input.phase.cloudLit)
        setColor(cloudShadeHandle, input.phase.cloudShade)
        setColor(accentHandle, input.accent)
        GLES20.glUniform1f(qualityHandle, input.quality.coerceIn(0, 3).toFloat())
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(positionHandle)

        if (useOffscreen) {
            // Upscale the translucent scene in one cheap texture pass; the expensive shader
            // runs at 42–68% of the display dimensions on mobile GPUs.
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glViewport(0, 0, w, h)
            GLES20.glClearColor(0f, 0f, 0f, 0f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glUseProgram(presentProgram)
            buffer.position(0)
            GLES20.glEnableVertexAttribArray(presentPosition)
            GLES20.glVertexAttribPointer(presentPosition, 2, GLES20.GL_FLOAT, false, 0, buffer)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sceneTexture)
            GLES20.glUniform1i(presentSampler, 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GLES20.glDisableVertexAttribArray(presentPosition)
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        }
        if (!EGL14.eglSwapBuffers(display, eglSurface)) {
            onFailure()
            running = false
        }
    }

    private fun ensureSceneTarget(width: Int, height: Int): Boolean {
        if (sceneFramebuffer != 0 && sceneTexture != 0 && targetWidth == width && targetHeight == height) return true
        if (sceneFramebuffer != 0) GLES20.glDeleteFramebuffers(1, intArrayOf(sceneFramebuffer), 0)
        if (sceneTexture != 0) GLES20.glDeleteTextures(1, intArrayOf(sceneTexture), 0)
        sceneFramebuffer = 0
        sceneTexture = 0
        targetWidth = width
        targetHeight = height
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        sceneTexture = textures[0]
        if (sceneTexture == 0) return false
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sceneTexture)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        val framebuffers = IntArray(1)
        GLES20.glGenFramebuffers(1, framebuffers, 0)
        sceneFramebuffer = framebuffers[0]
        if (sceneFramebuffer == 0) return false
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, sceneFramebuffer)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, sceneTexture, 0)
        val complete = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        if (!complete) {
            GLES20.glDeleteFramebuffers(1, intArrayOf(sceneFramebuffer), 0)
            GLES20.glDeleteTextures(1, intArrayOf(sceneTexture), 0)
            sceneFramebuffer = 0
            sceneTexture = 0
            return false
        }
        return true
    }

    private fun setColor(handle: Int, color: Color) {
        if (handle >= 0) GLES20.glUniform3f(handle, color.red, color.green, color.blue)
    }

    private fun releaseEgl() {
        if (display != EGL14.EGL_NO_DISPLAY) {
            if (eglContext != EGL14.EGL_NO_CONTEXT && eglSurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglMakeCurrent(display, eglSurface, eglSurface, eglContext)
                if (sceneFramebuffer != 0) GLES20.glDeleteFramebuffers(1, intArrayOf(sceneFramebuffer), 0)
                if (sceneTexture != 0) GLES20.glDeleteTextures(1, intArrayOf(sceneTexture), 0)
                if (program != 0) GLES20.glDeleteProgram(program)
                if (presentProgram != 0) GLES20.glDeleteProgram(presentProgram)
            }
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, eglSurface)
            if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, eglContext)
            EGL14.eglTerminate(display)
        }
        display = EGL14.EGL_NO_DISPLAY
        eglSurface = EGL14.EGL_NO_SURFACE
        eglContext = EGL14.EGL_NO_CONTEXT
    }

    companion object {
        private const val PRESENT_FRAGMENT_SHADER = """
            precision mediump float;
            varying vec2 vUv;
            uniform sampler2D uScene;
            void main() { gl_FragColor = texture2D(uScene, vUv); }
        """

        private const val VERTEX_SHADER = """
            attribute vec2 aPosition;
            varying vec2 vUv;
            void main() {
                vUv = aPosition * 0.5 + 0.5;
                gl_Position = vec4(aPosition, 0.0, 1.0);
            }
        """

        /** GLES 2.0 / GLSL ES 1.00: procedural sky, volumetric shafts and traced glass spheres. */
        private const val FRAGMENT_SHADER = """
            precision mediump float;
            varying vec2 vUv;
            uniform vec2 uResolution;
            uniform float uTime;
            uniform float uAlpha;
            uniform float uLight;
            uniform vec2 uSunPos;
            uniform vec3 uTouch;
            uniform float uMoon;
            uniform float uRayPower;
            uniform vec3 uSkyTop;
            uniform vec3 uSkyMid;
            uniform vec3 uSkyHorizon;
            uniform vec3 uSunColor;
            uniform vec3 uRayColor;
            uniform vec3 uCloudLit;
            uniform vec3 uCloudShade;
            uniform vec3 uAccent;
            uniform float uQuality;

            float hash21(vec2 p) {
                p = fract(p * vec2(123.34, 456.21));
                p += dot(p, p + 45.32);
                return fract(p.x * p.y);
            }
            float noise2(vec2 p) {
                vec2 i = floor(p);
                vec2 f = fract(p);
                f = f * f * (3.0 - 2.0 * f);
                float a = hash21(i);
                float b = hash21(i + vec2(1.0, 0.0));
                float c = hash21(i + vec2(0.0, 1.0));
                float d = hash21(i + vec2(1.0, 1.0));
                return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
            }
            float fbm(vec2 p) {
                float sum = 0.0;
                float amp = 0.54;
                float norm = 0.0;
                int octaves = uQuality < 0.5 ? 2 : (uQuality < 1.5 ? 3 : 4);
                for (int i = 0; i < 4; i++) {
                    if (i >= octaves) break;
                    sum += noise2(p) * amp;
                    norm += amp;
                    p = p * 2.04 + vec2(11.7, 7.3);
                    amp *= 0.49;
                }
                return sum / max(norm, 0.001);
            }

            void main() {
                // Convert OpenGL bottom-up vUv.y into screen top-down sy (0 = zenith, 1 = bottom).
                vec2 uv = vUv;
                float sy = 1.0 - uv.y;
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = vec2((uv.x - 0.5) * aspect, sy - 0.5);

                vec2 sunUv = mix(uSunPos, uTouch.xy, uTouch.z * 0.16);
                float sunSy = 1.0 - sunUv.y;
                vec2 sunP = vec2((sunUv.x - 0.5) * aspect, sunSy - 0.5);
                vec2 delta = p - sunP;
                float sunDist = length(delta);
                float angle = atan(delta.y, delta.x);
                float drift = uTime * 0.09;

                // 1) Translucent 4-phase Genshin-inspired atmospheric sky wash (zenith -> mid -> horizon).
                vec3 skyWash = mix(uSkyTop, uSkyMid, smoothstep(0.0, 0.46, sy));
                skyWash = mix(skyWash, uSkyHorizon, smoothstep(0.36, 0.86, sy));
                float skyAlpha = mix(0.20, 0.13, uLight) * (0.65 + 0.35 * smoothstep(0.0, 0.85, sy));

                // 2) Backlit volumetric sea-of-clouds along the lower horizon (properly at the bottom!).
                float horizonBand = smoothstep(0.30, 0.84, sy);
                float cloudA = fbm(vec2(p.x * 2.7 + drift, sy * 4.4 - drift * 0.18));
                float cloudB = fbm(vec2(p.x * 5.2 - drift * 0.55, sy * 7.2 + cloudA * 0.85));
                float cloudDensity = smoothstep(0.40, 0.78, mix(cloudA, cloudB, 0.42)) * horizonBand;
                // Silver/gold forward-scattering rim toward the celestial origin + cool cast shadows on far edges.
                float sunScatter = exp(-sunDist * 1.65);
                float cloudRim = smoothstep(0.38, 0.74, cloudB) * (1.0 - smoothstep(0.68, 0.96, cloudDensity));
                float rimLight = clamp(0.18 + sunScatter * 0.92 + cloudRim * 0.58, 0.0, 1.0);
                vec3 cloudColor = mix(uCloudShade, uCloudLit, rimLight);

                // Ultra quality adds a second higher drifting cirrus veil for cinematic depth.
                float cirrus = 0.0;
                if (uQuality > 2.2) {
                    float cHigh = fbm(vec2(p.x * 3.8 - drift * 0.42, sy * 3.0 + 1.9));
                    cirrus = smoothstep(0.54, 0.88, cHigh) * smoothstep(0.06, 0.34, sy) * (1.0 - smoothstep(0.52, 0.82, sy)) * 0.32;
                }

                // 3) Aerial horizon mist veil (cool turquoise at night, peach-gold at dusk, ivory at day, champagne at dawn).
                float mistD = (sy - 0.72) * 3.4;
                float mistBand = exp(-mistD * mistD);
                vec3 mistColor = mix(uSkyHorizon, uCloudLit, 0.42);

                // 4) Soft volumetric crepuscular god-rays + celestial bloom.
                float streakNoise = fbm(vec2(angle * 3.4 + drift * 0.8, sunDist * 5.8 - drift * 0.5));
                float rayMask = 0.5 + 0.5 * sin(angle * 11.0 + streakNoise * 3.8 + uTime * 0.06);
                float rays = smoothstep(0.50, 0.94, rayMask) * exp(-sunDist * 1.32) * uRayPower;
                float rayGate = uQuality < 0.5 ? 0.52 : (uQuality < 1.5 ? 0.78 : 1.0);
                rays *= rayGate;

                float halo = exp(-sunDist * 2.55) * 0.30 + exp(-sunDist * 9.5) * 0.52;
                vec3 color = skyWash * skyAlpha;
                color += cloudColor * cloudDensity * 0.62;
                color += mix(uCloudLit, uSunColor, 0.50) * cirrus;
                color += mistColor * mistBand * 0.24;
                color += uRayColor * rays * 0.26 + uSunColor * halo * 0.30;

                float alpha = skyAlpha * 0.72 + cloudDensity * 0.28 + cirrus * 0.16 + mistBand * 0.15 + rays * 0.15 + halo * 0.11;

                // 5) Crisp celestial sun core or glowing crescent moon in night phases.
                if (uMoon > 0.2) {
                    float disc = 1.0 - smoothstep(0.020, 0.027, sunDist);
                    float cut = smoothstep(0.011, 0.020, length(delta - vec2(0.013, -0.007)));
                    float moonGlow = exp(-sunDist * 7.8) * uMoon;
                    vec3 moonCol = mix(uSunColor, vec3(0.55, 0.88, 1.0), 0.44);
                    color += moonCol * (disc * cut * 0.86 + moonGlow * 0.24);
                    alpha = max(alpha, (disc * cut * 0.52 + moonGlow * 0.10) * uMoon);
                } else {
                    float sunCore = exp(-sunDist * 22.0) * 0.68;
                    color += uSunColor * sunCore;
                    alpha = max(alpha, sunCore * 0.20);
                }

                // 6) Ultra-tier atmospheric dust glints + subtle prismatic lens ring.
                if (uQuality > 2.2) {
                    float ringDist = abs(sunDist - 0.34);
                    float lensRing = exp(-ringDist * 38.0) * 0.14 * (1.0 - uMoon * 0.5);
                    vec3 prism = mix(uRayColor, uAccent, 0.45);
                    color += prism * lensRing;
                    float moteGrid = hash21(floor(vec2(p.x * 26.0 + drift * 2.0, sy * 34.0 - drift * 1.4)));
                    float mote = smoothstep(0.992, 0.999, moteGrid) * (0.45 + 0.55 * sin(uTime * 2.4 + moteGrid * 80.0));
                    color += mix(uSunColor, vec3(1.0), 0.35) * mote * 0.55;
                    alpha += lensRing * 0.08 + mote * 0.10;
                }

                // 7) Interactive touch refraction ring + specular glint.
                float touchDist = length(vec2((uv.x - uTouch.x) * aspect, uv.y - uTouch.y));
                float ringPos = (1.0 - uTouch.z) * 0.20 + 0.025;
                float touchRing = exp(-abs(touchDist - ringPos) * 44.0) * uTouch.z;
                float touchGlow = exp(-touchDist * 14.0) * uTouch.z;
                vec3 touchCol = mix(uRayColor, uAccent, 0.42);
                color += touchCol * (touchGlow * 0.32 + touchRing * 0.42);
                alpha = max(alpha, (touchGlow * 0.14 + touchRing * 0.20));

                // Smooth shoulder tone map + gentle top header readability guard.
                color = color / (1.0 + max(color, vec3(0.0)) * 0.42);
                float headerGuard = smoothstep(0.0, 0.16, sy);
                float uiSafe = mix(0.66, 1.0, headerGuard);
                float lightBalance = mix(0.94, 1.0, uLight);
                alpha = clamp(alpha * uAlpha * uiSafe * lightBalance, 0.0, 0.68);
                gl_FragColor = vec4(color * alpha, alpha);
            }
        """
    }
}
