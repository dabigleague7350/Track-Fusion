package com.biasnil.audioforge.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.biasnil.audioforge.emu.EmulatorCores
import com.biasnil.audioforge.emu.ImportedRom
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

/** Lightweight localhost HTTP server feeding the selected ROM (with HTTP Range 206) to EmulatorJS. */
private class LocalRomServer(
    private val romFile: File,
    private val romTitle: String,
    private val ejsCore: String,
    private val ejsDefaultCore: String?,
    private val cdnChannel: String,
    private val hideBuiltinPad: Boolean,
    private val slot: Int,
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var thread: Thread? = null

    fun start(): Int {
        if (running.get()) return serverSocket?.localPort ?: -1
        val ss = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        serverSocket = ss
        running.set(true)
        thread = Thread({
            while (running.get()) {
                val sock = try {
                    ss.accept()
                } catch (_: Throwable) {
                    break
                }
                Thread({ handleClient(sock) }, "rom-http-client").apply {
                    isDaemon = true
                    start()
                }
            }
        }, "rom-http-server").apply {
            isDaemon = true
            start()
        }
        return ss.localPort
    }

    private fun handleClient(sock: Socket) {
        try {
            sock.soTimeout = 15_000
            sock.use {
                val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.US_ASCII))
                val reqLine = reader.readLine() ?: return
                var rangeHeader: String? = null
                while (true) {
                    val h = reader.readLine() ?: break
                    if (h.isEmpty()) break
                    if (h.startsWith("Range:", ignoreCase = true)) {
                        rangeHeader = h.substringAfter(":").trim()
                    }
                }
                if (sock.isClosed || !running.get()) return
                val parts = reqLine.split(" ")
                val method = parts.getOrNull(0)?.uppercase() ?: "GET"
                val path = parts.getOrNull(1)?.substringBefore("?") ?: "/"
                val isHead = method == "HEAD"
                val out = BufferedOutputStream(sock.getOutputStream(), 32 * 1024)

                if (path == "/rom") {
                    if (!romFile.exists() || !romFile.isFile) {
                        out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
                        out.flush()
                        return
                    }
                    val total = romFile.length()
                    var start = 0L
                    var end = (total - 1L).coerceAtLeast(0L)
                    var partial = false
                    if (rangeHeader != null && rangeHeader.startsWith("bytes=") && total > 0L) {
                        val spec = rangeHeader.removePrefix("bytes=").substringBefore(",").trim()
                        val dash = spec.indexOf('-')
                        if (dash >= 0) {
                            val sPart = spec.substring(0, dash).trim()
                            val ePart = spec.substring(dash + 1).trim()
                            val parsedStart = sPart.toLongOrNull()
                            val parsedEnd = ePart.toLongOrNull()
                            if (parsedStart != null) {
                                start = parsedStart.coerceIn(0L, total - 1L)
                                end = (parsedEnd ?: (total - 1L)).coerceIn(start, total - 1L)
                                partial = true
                            } else if (parsedEnd != null && parsedEnd > 0L) {
                                start = (total - parsedEnd).coerceAtLeast(0L)
                                end = total - 1L
                                partial = true
                            }
                        }
                    }
                    val contentLen = if (total == 0L) 0L else (end - start + 1L)
                    val header = buildString {
                        if (partial) append("HTTP/1.1 206 Partial Content\r\n")
                        else append("HTTP/1.1 200 OK\r\n")
                        append("Content-Type: application/octet-stream\r\n")
                        append("Accept-Ranges: bytes\r\n")
                        if (partial) append("Content-Range: bytes $start-$end/$total\r\n")
                        append("Content-Length: $contentLen\r\n")
                        append("Access-Control-Allow-Origin: *\r\n")
                        append("Cache-Control: no-store\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    out.write(header.toByteArray(Charsets.US_ASCII))
                    if (!isHead && contentLen > 0L) {
                        val buf = ByteArray(32 * 1024)
                        RandomAccessFile(romFile, "r").use { raf ->
                            raf.seek(start)
                            var remaining = contentLen
                            while (remaining > 0L && running.get() && !sock.isClosed) {
                                val want = minOf(buf.size.toLong(), remaining).toInt()
                                val n = raf.read(buf, 0, want)
                                if (n <= 0) break
                                out.write(buf, 0, n)
                                remaining -= n
                            }
                        }
                    }
                    out.flush()
                } else if (path == "/favicon.ico") {
                    out.write("HTTP/1.1 204 No Content\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
                    out.flush()
                } else {
                    val safeName = romTitle
                        .replace("\\", "\\\\")
                        .replace("&", "&amp;")
                        .replace("<", "&lt;")
                        .replace("\"", "&quot;")
                        .replace("'", "\\'")
                    val channel = if (cdnChannel == "stable") "stable" else "nightly"
                    val padCss = if (hideBuiltinPad) {
                        ".ejs_virtualGamepad_parent,.ejs_virtualGamepad_left,.ejs_virtualGamepad_right,.ejs_virtualGamepad_bottom,.ejs_virtualGamepad_top{display:none!important;opacity:0!important;pointer-events:none!important;}"
                    } else ""
                    val html = """
                        <!doctype html>
                        <html>
                        <head>
                          <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
                          <style>
                            html,body{margin:0;padding:0;width:100%;height:100%;background:#040812;overflow:hidden;font-family:system-ui,sans-serif;color:#dbe7f3;}
                            #game{width:100%;height:100%;background:#040812;}
                            .ejs_loading_text{color:#7ae8ff!important;font-weight:700!important;letter-spacing:.03em;}
                            .ejs_menu_bar{background:rgba(6,12,24,0.88)!important;backdrop-filter:blur(8px);}
                            .ejs_start_button{background:#0ea5e9!important;border-radius:999px!important;font-weight:800!important;}
                            $padCss
                          </style>
                        </head>
                        <body>
                          <div id="game"></div>
                          <script>
                            window.EJS_player = '#game';
                            window.EJS_core = '$ejsCore';
                            ${if (ejsDefaultCore != null) "window.EJS_defaultCore = '$ejsDefaultCore';" else ""}
                            window.EJS_gameName = '$safeName';
                            window.EJS_gameUrl = '/rom';
                            window.EJS_color = '#38bdf8';
                            window.EJS_startOnLoaded = true;
                            window.EJS_threads = false;
                            window.EJS_CacheLimit = 0;
                            window.EJS_pathtodata = 'https://cdn.emulatorjs.org/$channel/data/';
                            window.EJS_Buttons = { fullscreen: false, netplay: false, playPause: true };
                            window.EJS_defaultControls = {
                              0: {
                                0: { value: 'z', value2: 'BUTTON_2' },       // B
                                1: { value: 'a', value2: 'BUTTON_4' },       // Y
                                2: { value: 'v', value2: 'SELECT' },         // SELECT
                                3: { value: 'enter', value2: 'START' },      // START
                                4: { value: 'up arrow', value2: 'DPAD_UP' },
                                5: { value: 'down arrow', value2: 'DPAD_DOWN' },
                                6: { value: 'left arrow', value2: 'DPAD_LEFT' },
                                7: { value: 'right arrow', value2: 'DPAD_RIGHT' },
                                8: { value: 'x', value2: 'BUTTON_1' },       // A
                                9: { value: 's', value2: 'BUTTON_3' },       // X
                                10: { value: 'q', value2: 'LEFT_TOP_SHOULDER' },
                                11: { value: 'e', value2: 'RIGHT_TOP_SHOULDER' },
                                12: { value: '1', value2: 'LEFT_BOTTOM_SHOULDER' },
                                13: { value: '2', value2: 'RIGHT_BOTTOM_SHOULDER' },
                              }
                            };
                            ${if (hideBuiltinPad) "window.EJS_VirtualGamepadSettings = [];" else ""}
                            window.EJS_onGameStart = function() {
                              if (window.TFBridge && TFBridge.onGameStarted) TFBridge.onGameStarted();
                            };
                            window.addEventListener('error', function(e) {
                              if (window.TFBridge && TFBridge.onError && e && e.message) TFBridge.onError(String(e.message));
                            });
                            window.__tfMask = 0;
                            window.__tfHidePad = ${if (hideBuiltinPad) "true" else "false"};
                            window.__tfFastFwd = false;
                            window.__tfSlowMo = false;
                            window.__tfKeyMap = [
                              [1 << 0,  'z', 'KeyZ', 90, 0],        // B
                              [1 << 1,  'a', 'KeyA', 65, 1],        // Y
                              [1 << 2,  'v', 'KeyV', 86, 2],        // SELECT
                              [1 << 3,  'Enter', 'Enter', 13, 3],   // START
                              [1 << 4,  'ArrowUp', 'ArrowUp', 38, 4],
                              [1 << 5,  'ArrowDown', 'ArrowDown', 40, 5],
                              [1 << 6,  'ArrowLeft', 'ArrowLeft', 37, 6],
                              [1 << 7,  'ArrowRight', 'ArrowRight', 39, 7],
                              [1 << 8,  'x', 'KeyX', 88, 8],        // A
                              [1 << 9,  's', 'KeyS', 83, 9],        // X
                              [1 << 10, 'q', 'KeyQ', 81, 10],       // L1
                              [1 << 11, 'e', 'KeyE', 69, 11],       // R1
                              [1 << 12, '1', 'Digit1', 49, 12],     // L2 / Z
                              [1 << 13, '2', 'Digit2', 50, 13],     // R2
                              [1 << 14, '3', 'Digit3', 51, 14],     // L3
                              [1 << 15, '4', 'Digit4', 52, 15],     // R3
                              [1 << 16, 'i', 'KeyI', 73, 20],       // N64 C-Up
                              [1 << 17, 'k', 'KeyK', 75, 21],       // N64 C-Down
                              [1 << 18, 'j', 'KeyJ', 74, 22],       // N64 C-Left
                              [1 << 19, 'l', 'KeyL', 76, 23]        // N64 C-Right
                            ];
                            window.__tfApplyMask = function(nextMask) {
                              var prev = window.__tfMask || 0;
                              if (prev === nextMask) return;
                              window.__tfMask = nextMask;
                              var gm = window.EJS_emulator && window.EJS_emulator.gameManager;
                              var target = document.querySelector('canvas') || document;
                              for (var i = 0; i < window.__tfKeyMap.length; i++) {
                                var m = window.__tfKeyMap[i];
                                var was = (prev & m[0]) !== 0;
                                var now = (nextMask & m[0]) !== 0;
                                if (was === now) continue;
                                if (gm && typeof gm.simulateInput === 'function') {
                                  try { gm.simulateInput(0, m[4], now ? 1 : 0); } catch(_) {}
                                }
                                var ev = new KeyboardEvent(now ? 'keydown' : 'keyup', {
                                  key: m[1], code: m[2], keyCode: m[3], which: m[3], bubbles: true, cancelable: true
                                });
                                target.dispatchEvent(ev);
                              }
                            };
                            window.__tfApplyAnalog = function(ax, ay) {
                              var gm = window.EJS_emulator && window.EJS_emulator.gameManager;
                              if (!gm || typeof gm.simulateInput !== 'function') return;
                              var dead = 0.08;
                              var x = Math.abs(ax) < dead ? 0 : Math.max(-1, Math.min(1, ax));
                              var y = Math.abs(ay) < dead ? 0 : Math.max(-1, Math.min(1, ay));
                              try {
                                gm.simulateInput(0, 16, x > 0 ? Math.round(x * 32767) : 0);
                                gm.simulateInput(0, 17, x < 0 ? Math.round(-x * 32767) : 0);
                                gm.simulateInput(0, 18, y > 0 ? Math.round(y * 32767) : 0);
                                gm.simulateInput(0, 19, y < 0 ? Math.round(-y * 32767) : 0);
                              } catch(_) {}
                            };
                            window.__tfToggleFastFwd = function() {
                              window.__tfFastFwd = !window.__tfFastFwd;
                              try {
                                var em = window.EJS_emulator;
                                if (em && em.toggleFastForward) em.toggleFastForward(window.__tfFastFwd);
                              } catch(_) {}
                            };
                            window.__tfToggleSlow = function() {
                              window.__tfSlowMo = !window.__tfSlowMo;
                              try {
                                var em = window.EJS_emulator;
                                if (em && em.toggleSlowMotion) em.toggleSlowMotion(window.__tfSlowMo);
                              } catch(_) {}
                            };
                            if (window.MutationObserver) {
                              new MutationObserver(function() {
                                if (window.__tfHidePad && window.__tfSetPadHidden) window.__tfSetPadHidden(true);
                              }).observe(document.documentElement, { childList: true, subtree: true });
                            }
                            window.__tfPause = function(p) {
                              try {
                                var em = window.EJS_emulator;
                                if (!em) return;
                                if (p && em.pause) em.pause();
                                else if (!p && em.play) em.play();
                              } catch(_) {}
                            };
                            window.__tfSaveState = function() {
                              try { if (window.EJS_emulator && window.EJS_emulator.saveState) window.EJS_emulator.saveState(); } catch(_) {}
                            };
                            window.__tfLoadState = function() {
                              try { if (window.EJS_emulator && window.EJS_emulator.loadState) window.EJS_emulator.loadState(); } catch(_) {}
                            };
                            window.__tfSetPadHidden = function(hide) {
                              window.__tfHidePad = !!hide;
                              var nodes = document.querySelectorAll('.ejs_virtualGamepad_parent,.ejs_virtualGamepad_left,.ejs_virtualGamepad_right,.ejs_virtualGamepad_bottom,.ejs_virtualGamepad_top');
                              for (var i = 0; i < nodes.length; i++) {
                                nodes[i].style.display = hide ? 'none' : '';
                                nodes[i].style.pointerEvents = hide ? 'none' : '';
                              }
                            };
                          </script>
                          <script src="https://cdn.emulatorjs.org/$channel/data/loader.js"></script>
                        </body>
                        </html>
                    """.trimIndent().toByteArray(Charsets.UTF_8)
                    val header = "HTTP/1.1 200 OK\r\n" +
                        "Content-Type: text/html; charset=utf-8\r\n" +
                        "Content-Length: ${html.size}\r\n" +
                        "Connection: close\r\n\r\n"
                    out.write(header.toByteArray(Charsets.US_ASCII))
                    if (!isHead) out.write(html)
                    out.flush()
                }
            }
        } catch (_: SocketException) {
            // Android WebView routinely resets sockets when cancelling fetches or closing the player.
        } catch (_: Throwable) {
            // Never let a background localhost socket thread terminate the app process.
        }
    }

    fun stop() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        thread = null
    }
}

private class TfJsBridge(
    private val onStarted: () -> Unit,
    private val onErrorMsg: (String) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onGameStarted() {
        main.post { onStarted() }
    }

    @JavascriptInterface
    fun onError(msg: String) {
        main.post { onErrorMsg(msg) }
    }
}

/**
 * Full-screen landscape RetroArch-inspired ROM player with:
 * - Single guaranteed touch pad (Custom Track Fusion pad hides EmulatorJS built-in buttons!)
 * - Real KeyboardEvent injection wired directly to EmulatorJS
 * - Branded animated loading screen replacing EmulatorJS's grey decompress view
 * - Real Pause menu that pauses emulation first so overlays never lag
 * - Optional native RetroArch launch Intent for maximum Android 10 performance & real rcheevos unlocks
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun EmulatorWebPlayerDialog(
    rom: ImportedRom,
    slot: Int,
    touchPrefs: TouchControlPrefs,
    soundtrackLabel: String?,
    onToggleSoundtrack: (() -> Unit)?,
    raLabel: String? = null,
    onPrefsChange: (TouchControlPrefs) -> Unit = {},
    onRefreshRa: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val channel = remember { EmulatorCores.cdnChannel(context) }
    val n64Core = remember { EmulatorCores.n64Core(context) }
    val activeCore = remember(rom, n64Core) { EmulatorCores.ejsCoreFor(rom, n64Core) }
    val initialHideBuiltin = remember { touchPrefs.padMode != 1 }

    var gameReady by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var lastMask by remember { mutableIntStateOf(0) }
    var lastAnalogX by remember { mutableFloatStateOf(0f) }
    var lastAnalogY by remember { mutableFloatStateOf(0f) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var statusToast by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val server = remember(rom.id, slot, channel, activeCore) {
        LocalRomServer(
            romFile = File(rom.path),
            romTitle = rom.title,
            ejsCore = activeCore,
            ejsDefaultCore = if (activeCore == "n64") n64Core else null,
            cdnChannel = channel,
            hideBuiltinPad = initialHideBuiltin,
            slot = slot,
        )
    }
    val port = remember(server) { runCatching { server.start() }.getOrDefault(-1) }

    fun setPaused(paused: Boolean) {
        menuOpen = paused
        webViewRef?.evaluateJavascript("window.__tfPause(${if (paused) "true" else "false"})", null)
        if (paused) onRefreshRa?.invoke()
    }

    fun applyPadMode(mode: Int) {
        val next = touchPrefs.copy(padMode = mode)
        TouchControlPrefs.save(context, next)
        onPrefsChange(next)
        val hideBuiltin = mode != 1
        webViewRef?.evaluateJavascript("window.__tfSetPadHidden(${if (hideBuiltin) "true" else "false"})", null)
    }

    DisposableEffect(Unit) {
        val prev = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            activity?.requestedOrientation = prev
            runCatching {
                webViewRef?.evaluateJavascript("window.__tfApplyMask(0)", null)
                webViewRef?.stopLoading()
                webViewRef?.loadUrl("about:blank")
                webViewRef?.destroy()
            }
            webViewRef = null
            server.stop()
        }
    }

    val pulse = rememberInfiniteTransition(label = "emuLoad")
    val glow by pulse.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "emuGlow",
    )

    Dialog(
        onDismissRequest = { if (menuOpen) setPaused(false) else setPaused(true) },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xFF040812))
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            if (port > 0) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            setBackgroundColor(android.graphics.Color.parseColor("#040812"))
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            addJavascriptInterface(
                                TfJsBridge(
                                    onStarted = {
                                        gameReady = true
                                        onRefreshRa?.invoke()
                                        val hideBuiltin = touchPrefs.padMode != 1
                                        evaluateJavascript("window.__tfSetPadHidden(${if (hideBuiltin) "true" else "false"})", null)
                                    },
                                    onErrorMsg = { msg ->
                                        if (msg.contains("memory", true) || msg.contains("WebGL", true) || msg.contains("failed", true)) {
                                            loadError = "Core error: $msg"
                                        }
                                    },
                                ),
                                "TFBridge",
                            )
                            webChromeClient = WebChromeClient()
                            webViewClient = object : WebViewClient() {
                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?,
                                ) {
                                    if (request?.url?.host?.contains("emulatorjs.org") == true) {
                                        loadError = "Internet required once to load EmulatorJS ($channel)."
                                    }
                                }
                            }
                            loadUrl("http://127.0.0.1:$port/")
                            webViewRef = this
                        }
                    },
                )
            } else {
                Text("Could not start local ROM server.", color = Color.White, modifier = Modifier.align(Alignment.Center))
            }

            // Lightweight RetroArch-style Screen / Bezel Overlay (pure Canvas, zero WebGL lag!)
            if (gameReady) {
                ScreenOverlayLayer(
                    style = ScreenOverlayStyle.byId(touchPrefs.screenOverlayId),
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Official RetroArch Overlay Layouts re-textured in Track Fusion style (mode 0) — NEVER drawn with EJS built-in pad!
            if (gameReady && !menuOpen && touchPrefs.padMode == 0) {
                val activeLayout = remember(touchPrefs.overlayId, rom.systemId, rom.fileName) {
                    RetroArchOverlays.resolve(touchPrefs.overlayId, rom.systemId, rom.fileName)
                }
                RetroArchOverlayPad(
                    layout = activeLayout,
                    prefs = touchPrefs,
                    onInputChanged = { state ->
                        if (state.buttonsMask != lastMask) {
                            lastMask = state.buttonsMask
                            webViewRef?.evaluateJavascript("window.__tfApplyMask(${state.buttonsMask})", null)
                        }
                        val ax = state.analogX
                        val ay = state.analogY
                        if (ax != lastAnalogX || ay != lastAnalogY) {
                            lastAnalogX = ax
                            lastAnalogY = ay
                            webViewRef?.evaluateJavascript("window.__tfApplyAnalog($ax, $ay)", null)
                        }
                    },
                    actions = RaPadActions(
                        onMenu = { setPaused(true) },
                        onFastForward = { webViewRef?.evaluateJavascript("window.__tfToggleFastFwd()", null) },
                        onSlowMotion = { webViewRef?.evaluateJavascript("window.__tfToggleSlow()", null) },
                        onSaveState = { webViewRef?.evaluateJavascript("window.__tfSaveState()", null) },
                        onLoadState = { webViewRef?.evaluateJavascript("window.__tfLoadState()", null) },
                    ),
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Single non-overlapping top-center floating pill (keeps corners completely clear for EJS & L/R!)
            if (!menuOpen && gameReady) {
                Row(
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xB8060E1C))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                        .clickable {
                            AeroSounds.play(AeroSounds.Kind.Tap)
                            setPaused(true)
                        }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Pause", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    if (raLabel != null) {
                        Text(raLabel, color = Color(0xFFFFD166), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }

            // Branded animated loading screen replacing EmulatorJS's ugly flat #333 screen
            if (!gameReady && loadError == null) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF040914), Color(0xFF091B33), Color(0xFF060E1E)),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.widthIn(max = 380.dp).padding(24.dp),
                    ) {
                        Box(
                            Modifier
                                .size(68.dp)
                                .graphicsLayer {
                                    scaleX = glow
                                    scaleY = glow
                                }
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(Color(0xFF38BDF8), Color(0xFF0369A1), Color(0xFF08203E)),
                                    ),
                                )
                                .border(2.dp, Color.White.copy(alpha = 0.45f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(AppIcons.Emulator, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                        Text(
                            rom.title,
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "${if (activeCore == "n64") n64Core else activeCore} · $channel · Slot $slot",
                            color = Color(0xFF7AE8FF),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                            color = Color(0xFF38BDF8),
                            trackColor = Color.White.copy(alpha = 0.14f),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TextButton(onClick = { gameReady = true }) {
                                Text("Show canvas", color = Color.White.copy(alpha = 0.72f))
                            }
                            TextButton(onClick = onDismiss) {
                                Text("Cancel", color = Color(0xFFFF8A8A))
                            }
                        }
                    }
                }
            }

            // Real Pause Menu (emulation is paused cleanly underneath so ZERO lag!)
            if (menuOpen) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color(0xCC040812))
                        .clickable { setPaused(false) },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        Modifier
                            .widthIn(max = 460.dp)
                            .fillMaxWidth(0.88f)
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xF50B1526))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(24.dp))
                            .clickable(enabled = false) {}
                            .verticalScroll(androidx.compose.foundation.rememberScrollState())
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(rom.title, color = Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${if (activeCore == "n64") n64Core else activeCore} · $channel · Slot $slot", color = Color(0xFF7AE8FF), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                            if (raLabel != null) {
                                Text(raLabel, color = Color(0xFFFFD166), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { setPaused(false) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8), contentColor = Color(0xFF041222)),
                            ) { Text("Resume", fontWeight = FontWeight.Black) }
                            OutlinedButton(onClick = {
                                AeroSounds.playSuccess()
                                webViewRef?.evaluateJavascript("window.__tfSaveState()", null)
                                statusToast = "State saved"
                            }) { Text("Save") }
                            OutlinedButton(onClick = {
                                AeroSounds.playWhoosh()
                                webViewRef?.evaluateJavascript("window.__tfLoadState()", null)
                                statusToast = "State loaded"
                                setPaused(false)
                            }) { Text("Load") }
                        }

                        // Pad mode switcher (ONLY ONE pad visible at a time)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Custom pad", "Built-in", "Hidden").forEachIndexed { idx, label ->
                                val picked = touchPrefs.padMode == idx
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (picked) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.10f))
                                        .clickable { applyPadMode(idx) }
                                        .padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        label,
                                        color = if (picked) Color(0xFF041222) else Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }

                        if (touchPrefs.padMode == 0) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Opacity ${(touchPrefs.controlOpacity * 100f).roundToInt()}%", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                                Slider(
                                    value = touchPrefs.controlOpacity,
                                    onValueChange = { v ->
                                        val next = touchPrefs.copy(controlOpacity = v)
                                        TouchControlPrefs.save(context, next)
                                        onPrefsChange(next)
                                    },
                                    valueRange = 0.20f..1.0f,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val autoPicked = touchPrefs.overlayId == "auto"
                                Text(
                                    "Auto",
                                    color = if (autoPicked) Color(0xFF041222) else Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (autoPicked) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.12f))
                                        .clickable {
                                            val next = touchPrefs.copy(overlayId = "auto")
                                            TouchControlPrefs.save(context, next)
                                            onPrefsChange(next)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                                RetroArchOverlays.ALL_LAYOUTS.forEach { lyt ->
                                    val picked = touchPrefs.overlayId == lyt.id
                                    Text(
                                        lyt.name,
                                        color = if (picked) Color(0xFF041222) else Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(if (picked) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.12f))
                                            .clickable {
                                                val next = touchPrefs.copy(overlayId = lyt.id)
                                                TouchControlPrefs.save(context, next)
                                                onPrefsChange(next)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                OverlayTexture.entries.forEach { tex ->
                                    val picked = touchPrefs.textureId == tex.id
                                    Text(
                                        tex.label,
                                        color = if (picked) Color(0xFF041222) else Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(if (picked) Color(0xFF7AE8FF) else Color.White.copy(alpha = 0.10f))
                                            .clickable {
                                                val next = touchPrefs.copy(textureId = tex.id)
                                                TouchControlPrefs.save(context, next)
                                                onPrefsChange(next)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                ScreenOverlayStyle.entries.forEach { st ->
                                    val picked = touchPrefs.screenOverlayId == st.id
                                    Text(
                                        st.label,
                                        color = if (picked) Color(0xFF041222) else Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(if (picked) Color(0xFFFFD166) else Color.White.copy(alpha = 0.10f))
                                            .clickable {
                                                val next = touchPrefs.copy(screenOverlayId = st.id)
                                                TouchControlPrefs.save(context, next)
                                                onPrefsChange(next)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }

                        statusToast?.let {
                            Text(it, color = Color(0xFF7AE8FF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (soundtrackLabel != null && onToggleSoundtrack != null) {
                                OutlinedButton(onClick = onToggleSoundtrack, modifier = Modifier.weight(1f)) {
                                    Text(soundtrackLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    val launched = EmulatorCores.launchInRetroArch(context, rom)
                                    if (launched) AeroSounds.playSuccess() else { AeroSounds.playError(); statusToast = "RetroArch app not installed" }
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text("RetroArch", maxLines = 1) }
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            if (onRefreshRa != null) {
                                TextButton(onClick = {
                                    onRefreshRa()
                                    statusToast = "RA status refreshed"
                                }) { Text("Refresh RA", color = Color(0xFFFFD166)) }
                            } else Spacer(Modifier.size(1.dp))
                            TextButton(onClick = onDismiss) {
                                Text("Exit game", color = Color(0xFFFF8A8A), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            loadError?.let { msg ->
                Column(
                    Modifier
                        .align(Alignment.Center)
                        .widthIn(max = 380.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xF00B1320))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(20.dp))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(msg, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            loadError = null
                            if (port > 0) webViewRef?.loadUrl("http://127.0.0.1:$port/")
                        }) { Text("Retry") }
                        OutlinedButton(onClick = {
                            if (!EmulatorCores.launchInRetroArch(context, rom)) {
                                statusToast = "RetroArch app not installed"
                            }
                        }) { Text("RetroArch") }
                        TextButton(onClick = onDismiss) { Text("Exit", color = Color(0xFFFF8A8A)) }
                    }
                }
            }
        }
    }
}
