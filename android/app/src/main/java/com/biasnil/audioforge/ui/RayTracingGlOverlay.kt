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
                if (current.animate || dirty.getAndSet(false)) {
                    if (current.animate) frameTime += 1f / 24f
                    drawFrame(current)
                }
                if (current.animate) {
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
        GLES20.glUniform1f(alphaHandle, input.strength.coerceIn(0f, 0.90f))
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
                float amp = 0.55;
                float norm = 0.0;
                int octaves = uQuality < 0.5 ? 2 : (uQuality < 1.5 ? 3 : 4);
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
            void main() {
                vec2 uv = vUv;
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = vec2((uv.x - 0.5) * aspect, 0.5 - uv.y);
                vec2 sunUv = mix(uSunPos, uTouch.xy, uTouch.z * 0.22);
                vec2 sunP = vec2((sunUv.x - 0.5) * aspect, 0.5 - sunUv.y);
                vec2 delta = p - sunP;
                float sunDist = length(delta);
                float angle = atan(delta.y, delta.x);
                float phaseW = uTime * 0.10;

                // Atmospheric horizon: layered clouds are partially transparent so the theme below stays visible.
                float horizonMask = smoothstep(0.36, 0.92, uv.y);
                float cloudA = fbm(vec2(p.x * 3.4 + phaseW, (uv.y - 0.62) * 5.0));
                float cloudB = fbm(vec2(p.x * 6.2 - phaseW * 0.62, (uv.y - 0.68) * 8.0 + cloudA));
                float cloudDensity = smoothstep(0.43, 0.79, mix(cloudA, cloudB, 0.42)) * horizonMask;
                float backLight = exp(-length(vec2(p.x - sunP.x, (uv.y - sunUv.y) * 0.8)) * 2.0);
                float cloudEdge = smoothstep(0.43, 0.76, cloudB) * (1.0 - smoothstep(0.67, 0.96, cloudDensity));
                vec3 cloudColor = mix(uCloudShade, uCloudLit, clamp(0.22 + backLight * 0.88 + cloudEdge * 0.5, 0.0, 1.0));

                // Soft radial shafts with irregular noise modulation; not a flat gradient overlay.
                float streakNoise = fbm(vec2(angle * 3.6 + phaseW, sunDist * 7.0 - phaseW));
                float streakWave = 0.5 + 0.5 * sin(angle * 13.0 + streakNoise * 4.2 + uTime * 0.08);
                float shafts = smoothstep(0.55, 0.94, streakWave) * exp(-sunDist * 1.55) * uRayPower;
                float bloom = exp(-sunDist * 3.2) * 0.25 + exp(-sunDist * 12.0) * 0.45;
                vec3 color = cloudColor * cloudDensity * 0.52;
                color += uRayColor * shafts * 0.16 + uSunColor * bloom * 0.18;
                float alpha = cloudDensity * 0.18 + shafts * 0.10 + bloom * 0.06;

                // Tiny moon disc with a gentle crescent cutout in night phases.
                if (uMoon > 0.2) {
                    float disc = 1.0 - smoothstep(0.018, 0.024, sunDist);
                    float cut = smoothstep(0.010, 0.018, length(delta - vec2(0.012, 0.006)));
                    float moonGlow = exp(-sunDist * 9.0) * uMoon;
                    color += mix(uSunColor, vec3(0.66, 0.82, 1.0), 0.36) * (disc * cut * 0.74 + moonGlow * 0.17);
                    alpha = max(alpha, (disc * 0.38 + moonGlow * 0.06) * uMoon);
                }

                // Camera ray intersects three animated glass spheres. Refraction, Fresnel and reflected sky
                // create a lightweight ray-tracing-inspired effect without hardware RT or Vulkan RT extensions.
                vec3 ro = vec3(0.0, 0.0, 0.0);
                vec3 rd = normalize(vec3(p.x * 1.55, p.y * 1.55, 1.65));
                vec3 n;
                float nearest = 100.0;
                float hitId = 0.0;
                float t = sphereHit(ro, rd, vec3(-0.26 * aspect, 0.18, 2.45), 0.34, n);
                if (t > 0.0 && t < nearest) { nearest = t; hitId = 1.0; }
                t = sphereHit(ro, rd, vec3(0.28 * aspect, -0.18, 2.95), 0.28, n);
                if (t > 0.0 && t < nearest) { nearest = t; hitId = 2.0; }
                t = sphereHit(ro, rd, vec3(0.04 * aspect, 0.30, 3.65), 0.23, n);
                if (t > 0.0 && t < nearest) { nearest = t; hitId = 3.0; }
                if (hitId > 0.0) {
                    vec3 center = hitId < 1.5 ? vec3(-0.26 * aspect, 0.18, 2.45) :
                                  (hitId < 2.5 ? vec3(0.28 * aspect, -0.18, 2.95) : vec3(0.04 * aspect, 0.30, 3.65));
                    float radius = hitId < 1.5 ? 0.34 : (hitId < 2.5 ? 0.28 : 0.23);
                    vec3 hit = ro + rd * nearest;
                    n = normalize(hit - center);
                    float ndv = clamp(dot(n, -rd), 0.0, 1.0);
                    vec3 sunDir = normalize(vec3(sunP.x * 1.5, max(sunP.y + 0.12, 0.08), 1.0));
                    float fresnel = pow(1.0 - ndv, 3.1);
                    vec3 reflected = envSky(reflect(rd, n), sunDir);
                    vec3 refracted = envSky(refract(rd, n, 0.69), sunDir);
                    float caustic = pow(max(dot(reflect(rd, n), sunDir), 0.0), 36.0);
                    float rim = pow(1.0 - ndv, 2.0) * (0.42 + 0.58 * max(dot(n, sunDir), 0.0));
                    vec3 glass = mix(refracted, reflected, 0.28 + 0.58 * fresnel);
                    glass += uSunColor * (caustic * 0.9 + rim * 0.30);
                    glass += uAccent * fresnel * 0.16;
                    float glassAlpha = clamp(0.12 + 0.42 * fresnel + caustic * 0.38, 0.0, 0.66);
                    color = mix(color, glass, glassAlpha);
                    alpha = max(alpha, glassAlpha * 0.76);
                    // A crisp reflected highlight and a fine inner ring keep the sphere readable at phone scale.
                    float highlight = exp(-length((uv - vec2(0.5 + center.x / max(aspect, 0.01), 0.5 - center.y)) * vec2(1.8, 1.8)) * 34.0);
                    color += vec3(1.0) * highlight * 0.06;
                }

                // Each touch sends a local ripple/glint into the glass field.
                float touchDist = length(uv - uTouch.xy);
                float touchGlow = exp(-touchDist * 18.0) * uTouch.z;
                color += mix(uRayColor, uAccent, 0.38) * touchGlow * 0.32;
                alpha = max(alpha, touchGlow * 0.12);

                // Tone map and alpha guard: keep the rest of the UI legible.
                color = color / (1.0 + max(color, vec3(0.0)) * 0.38);
                float headerGuard = smoothstep(0.02, 0.24, 1.0 - uv.y);
                float uiSafe = mix(0.58, 1.0, headerGuard);
                float lightBalance = mix(0.92, 1.0, uLight);
                alpha = clamp(alpha * uAlpha * uiSafe * lightBalance, 0.0, 0.62);
                gl_FragColor = vec4(color * alpha, alpha);
            }
        """
    }
}
