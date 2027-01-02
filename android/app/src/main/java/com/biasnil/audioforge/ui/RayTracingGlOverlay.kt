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
    val sun: Boolean = true,
    val fogTint: Color? = null,
    val fogDrift: Boolean = true,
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
    private var sunOnHandle = -1
    private var fogTintHandle = -1
    private var mistHandle = -1
    private var fogAmountHandle = -1
    private var fogDriftHandle = -1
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
                if (current.animate || dirty.getAndSet(false)) {
                    if (current.animate) frameTime += if (current.sun) 1f / 24f else 1f / 12f
                    drawFrame(current)
                }
                if (current.animate) {
                    try { sleep(if (current.sun) 41L else 83L) } catch (_: InterruptedException) { /* stop/update wakes the loop */ }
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
        sunOnHandle = uniform("uSun")
        fogTintHandle = uniform("uFogTint")
        mistHandle = uniform("uMist")
        fogAmountHandle = uniform("uFogAmount")
        fogDriftHandle = uniform("uFogDrift")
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
        val presentFragment = compileShader(GLES20.GL_FRAGMENT_SHADER, PRESENT_FRAGMENT_SHADER)
        if (presentVertex == 0 || presentFragment == 0) return false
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
            0 -> 0.28f
            1 -> 0.34f
            2 -> 0.42f
            else -> 0.50f
        }
        // Bound the long edge so shader cost does not grow with high-density display resolution.
        val renderScale = minOf(scale, 960f / maxOf(w, h).toFloat())
        val renderWidth = (w * renderScale).toInt().coerceAtLeast(128)
        val renderHeight = (h * renderScale).toInt().coerceAtLeast(128)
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
        GLES20.glUniform1f(alphaHandle, input.strength.coerceIn(0f, 0.90f))
        GLES20.glUniform1f(lightHandle, if (input.light) 1f else 0f)
        GLES20.glUniform1f(sunOnHandle, if (input.sun) 1f else 0f)
        setColor(mistHandle, input.phase.mistColor)
        GLES20.glUniform1f(fogAmountHandle, input.phase.fogAmount)
        GLES20.glUniform1f(fogDriftHandle, if (input.fogDrift) 0.16f else 0f)
        val tint = input.fogTint
        GLES20.glUniform4f(fogTintHandle, tint?.red ?: 0f, tint?.green ?: 0f, tint?.blue ?: 0f, if (tint != null) 1f else 0f)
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
            // runs at 28–50% of the display dimensions on mobile GPUs.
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
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif
            varying vec2 vUv;
            uniform vec2 uResolution;
            uniform float uTime;
            uniform float uAlpha;
            uniform float uLight;
            uniform float uSun;
            uniform vec4 uFogTint;
            uniform vec3 uMist;
            uniform float uFogAmount;
            uniform float uFogDrift;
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
                float amp = 0.55;
                float norm = 0.0;
                int octaves = uQuality < 0.5 ? 1 : (uQuality < 1.5 ? 2 : 3);
                for (int i = 0; i < 4; i++) {
                    if (i >= octaves) break;
                    sum += noise2(p) * amp;
                    norm += amp;
                    p = p * 2.03 + vec2(11.7, 7.3);
                    amp *= 0.48;
                }
                return sum / max(norm, 0.001);
            }
            vec3 envSky(vec3 d, vec3 sunDir) {
                float horizon = clamp(d.y * 0.5 + 0.5, 0.0, 1.0);
                vec3 c = mix(uSkyHorizon, uSkyMid, smoothstep(0.0, 0.58, horizon));
                c = mix(c, uSkyTop, smoothstep(0.42, 1.0, horizon));
                float hot = max(dot(normalize(d), sunDir), 0.0);
                c += uSunColor * (pow(hot, 12.0) * 0.32 + pow(hot, 72.0) * 0.95);
                return c;
            }
            float sphereHit(vec3 ro, vec3 rd, vec3 center, float radius, out vec3 normal) {
                vec3 oc = ro - center;
                float b = dot(oc, rd);
                float h = b * b - dot(oc, oc) + radius * radius;
                if (h <= 0.0) { normal = vec3(0.0); return -1.0; }
                float t = -b - sqrt(h);
                if (t <= 0.02) { normal = vec3(0.0); return -1.0; }
                vec3 hit = ro + rd * t;
                normal = normalize(hit - center);
                return t;
            }
            // Four clouds drifting across the sun's height, so they cross in front of it now and then.
            vec3 cloudShape(float i, float aspect, float sunY) {
                float span = aspect + 0.7;
                float x = mod(i * 0.37 * span + uTime * (0.018 + 0.006 * i), span) - span * 0.5;
                return vec3(x, sunY + 0.13 * sin(i * 2.4), 0.085 + 0.028 * mod(i, 2.0));
            }

            // A cumulus shape: a flat body, a dome on top and a smaller shoulder, with ragged edges.
            float puff(vec3 c, vec2 q, float n) {
                vec2 o = (q - c.xy) / c.z + (n - 0.45) * vec2(0.9, 1.1);
                float base = length(o * vec2(0.62, 1.35));
                float dome = length(o - vec2(0.25, 0.42)) * 1.30;
                float shoulder = length(o - vec2(-0.70, 0.20)) * 1.70;
                return 1.0 - smoothstep(0.70, 1.15, min(base, min(dome, shoulder)));
            }

            // How much a cloud lying between the sun and this pixel cuts off its light.
            float shadowOf(vec3 c, vec2 sunQ, vec2 q) {
                vec2 squash = vec2(1.0, 1.6);
                vec2 from = sunQ * squash;
                vec2 ray = q * squash - from;
                float along = clamp(dot(c.xy * squash - from, ray) / max(dot(ray, ray), 0.0001), 0.0, 1.0);
                float dist = length(from + ray * along - c.xy * squash);
                return 1.0 - smoothstep(c.z * 0.55, c.z * 1.50, dist);
            }

            void main() {
                // uv, uSunPos and uTouch all start at the bottom (GL); `down` is for what settles.
                vec2 uv = vUv;
                float down = 1.0 - uv.y;
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = vec2((uv.x - 0.5) * aspect, uv.y - 0.5);
                vec2 sunUv = mix(uSunPos, uTouch.xy, uTouch.z * 0.22);
                vec2 sunP = vec2((sunUv.x - 0.5) * aspect, sunUv.y - 0.5);
                vec2 delta = p - sunP;
                float d = length(delta);
                float t = uTime;

                // Fog creeps on its own, far slower clock; uFogDrift 0 holds it still.
                float ft = t * uFogDrift;
                // Fog: two noise layers drifting against each other, thick at the bottom, wisps higher up.
                float far = fbm(vec2(p.x * 1.7 + ft * 0.055, down * 4.2 - ft * 0.015));
                float near = fbm(vec2(p.x * 3.1 - ft * 0.100 + far * 1.8, down * 8.0 + ft * 0.020));
                float body = smoothstep(0.24, 0.62, mix(far, near, 0.42));
                float fog = body * (0.30 + 0.70 * smoothstep(0.12, 0.85, down));
                fog = max(fog, smoothstep(0.72, 1.02, down) * (0.65 + 0.35 * near));
                fog *= uFogAmount;
                // The day cycle sets the fog's colour; a touch of accent, and less white at night.
                vec3 fogCol = mix(mix(uCloudShade, uCloudLit, 0.35 + 0.65 * near), uMist, 0.55);
                fogCol = mix(fogCol, uAccent, 0.10 + 0.24 * uLight);
                fogCol = mix(fogCol, vec3(0.78, 0.83, 0.93), 0.20 * (1.0 - uMoon));

                vec3 lightCol = vec3(0.0);
                vec3 cloudCol = vec3(0.0);
                float light = 0.0;
                float cloud = 0.0;
                float cover = 0.0;
                float shade = 0.0;
                float hot = 0.0;
                if (uSun > 0.5) {
                    vec2 drift = vec2(t * 0.030, 0.0);
                    float edge = fbm(p * 9.0 + drift);
                    float sunEdge = fbm(sunP * 9.0 + drift);
                    float reach = 1.0;
                    for (int k = 0; k < 4; k++) {
                        vec3 c = cloudShape(float(k), aspect, sunP.y);
                        cloud = max(cloud, puff(c, p, edge));
                        cover = max(cover, puff(c, sunP, sunEdge));
                        reach *= 1.0 - 0.80 * shadowOf(c, sunP, p);
                    }
                    float day = 1.0 - smoothstep(0.0, 0.45, uMoon);
                    float angle = atan(delta.y, delta.x);
                    float disc = (1.0 - smoothstep(0.016, 0.046, d)) * day * (1.0 - cover * 0.9);
                    float open = 1.0 - cover * 0.72;
                    float sunGlow = disc + (exp(-d * 11.0) * 0.75 + exp(-d * 2.4) * 0.34) * open;
                    float beam = (0.5 + 0.5 * sin(angle * 9.0 + t * 0.16)) * (0.5 + 0.5 * sin(angle * 17.0 - t * 0.23));
                    float rays = beam * exp(-d * 1.1) * smoothstep(0.04, 0.22, d) * (0.5 + uRayPower) * reach * mix(1.0, 0.45, uMoon);
                    float streak = exp(-abs(delta.y) * 90.0) * exp(-abs(delta.x) * 3.2) * day * open;
                    float shafts = rays * 0.55 + streak * 0.45;
                    float r1 = (length(p + sunP * 0.30) - 0.085) * 55.0;
                    float r2 = (length(p + sunP * 0.85) - 0.150) * 45.0;
                    float dot1 = 1.0 - smoothstep(0.020, 0.032, length(p + sunP * 0.58));
                    float flare = (exp(-r1 * r1) * 0.16 + exp(-r2 * r2) * 0.10 + dot1 * 0.20) * day * (1.0 - cover);
                    float total = sunGlow + shafts + flare;
                    lightCol = (mix(uSunColor, vec3(1.0), disc * 0.7) * sunGlow + uRayColor * shafts
                        + mix(uAccent, vec3(0.75, 0.90, 1.0), 0.45) * flare) / max(total, 0.001);
                    light = min(total, 1.0);
                    if (uMoon > 0.2) {
                        float moon = (1.0 - smoothstep(0.034, 0.042, d)) * smoothstep(0.022, 0.034, length(delta - vec2(0.022, 0.012)))
                            * uMoon * (1.0 - cover * 0.9);
                        lightCol = mix(lightCol, mix(uSunColor, vec3(0.80, 0.90, 1.0), 0.6), moon);
                        light = max(light, moon);
                    }
                    float touch = exp(-length(uv - uTouch.xy) * 18.0) * uTouch.z * 0.35;
                    lightCol = mix(lightCol, mix(uRayColor, uAccent, 0.38), touch / max(light + touch, 0.001));
                    light = min(light + touch, 1.0);
                    fogCol = mix(fogCol, uSunColor, exp(-d * 2.4) * 0.65 * open);
                    // Shadow: wedges behind each cloud, and the whole scene dims as the sun goes in.
                    shade = (1.0 - reach) * 0.30 + cover * 0.20;
                    // Backlit clouds: darker bodies, bright edges near the sun.
                    float rim = clamp(cloud * (1.0 - cloud) * 4.0 * exp(-d * 3.0), 0.0, 1.0);
                    cloudCol = mix(mix(uCloudShade, uCloudLit, 0.40 + 0.60 * edge), vec3(0.86, 0.89, 0.95), 0.30)
                        * (1.0 - cover * 0.28 * exp(-d * 2.0));
                    cloudCol = mix(cloudCol, uSunColor, rim);
                    hot = exp(-d * d * 1100.0) * day * (1.0 - cover) * min(uAlpha * 1.35, 0.92);
                }
                // The song's colour, lifted so that a dark cover still gives a visible fog.
                float peak = max(uFogTint.r, max(uFogTint.g, uFogTint.b));
                fogCol = mix(fogCol, uFogTint.rgb / max(peak, 0.2) * mix(1.0, 0.65, uMoon), uFogTint.a * 0.90);

                // Back to front: fog, shadow, light, clouds (premultiplied).
                float aF = fog * 0.90;
                vec3 rgb = fogCol * aF;
                float alpha = aF;
                rgb *= 1.0 - shade;
                alpha = shade + alpha * (1.0 - shade);
                float aL = light * 0.85;
                rgb = lightCol * aL + rgb * (1.0 - aL);
                alpha = aL + alpha * (1.0 - aL);
                float aC = cloud * 0.86;
                rgb = cloudCol * aC + rgb * (1.0 - aC);
                alpha = aC + alpha * (1.0 - aC);

                // Scale by the strength slider, capped so text stays readable.
                float k = uAlpha * min(1.0, 0.64 / max(alpha * uAlpha, 0.001))
                    * mix(0.7, 1.0, smoothstep(0.02, 0.16, down));
                vec4 scene = vec4(min(rgb, vec3(alpha)) * k, alpha * k);
                gl_FragColor = vec4(mix(uSunColor, vec3(1.0, 0.93, 0.80), 0.6) * hot, hot) + scene * (1.0 - hot);
            }
        """
    }
}
