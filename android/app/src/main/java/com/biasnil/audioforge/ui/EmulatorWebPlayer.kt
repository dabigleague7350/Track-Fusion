package com.biasnil.audioforge.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.biasnil.audioforge.emu.EmulatorCores
import com.biasnil.audioforge.emu.ImportedRom
import java.io.BufferedOutputStream
import java.io.File
import java.net.InetAddress
import java.io.RandomAccessFile
import java.net.ServerSocket
import java.net.SocketException
import java.util.concurrent.atomic.AtomicBoolean

private fun Context.findHostActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/**
 * Tiny localhost-only HTTP server exposing the user's legal ROM file and EmulatorJS / Libretro-Web
 * host page to the in-app WebView. Automatically stopped when the player closes.
 */
private class LocalRomServer(
    private val romFile: File,
    private val romTitle: String,
    private val ejsCore: String,
    private val slot: Int,
) {
    private val running = AtomicBoolean(true)
    private var serverSocket: ServerSocket? = null
    private var thread: Thread? = null

    val port: Int
        get() = serverSocket?.localPort ?: -1

    fun start(): Int {
        val ss = ServerSocket(0, 12, InetAddress.getByName("127.0.0.1"))
        serverSocket = ss
        thread = Thread {
            while (running.get() && !ss.isClosed) {
                try {
                    val client = ss.accept()
                    Thread({
                        handleClient(client)
                    }, "LocalRomClient").apply {
                        isDaemon = true
                        start()
                    }
                } catch (_: Throwable) {
                    if (!running.get() || ss.isClosed) break
                }
            }
        }.apply { isDaemon = true; name = "LocalRomServer"; start() }
        return ss.localPort
    }

    private fun handleClient(client: java.net.Socket) {
        try {
            client.use { sock ->
                if (!running.get() || sock.isClosed) return
                sock.soTimeout = 10_000
                sock.tcpNoDelay = true
                val reader = sock.getInputStream().bufferedReader(Charsets.US_ASCII)
                val reqLine = reader.readLine() ?: return
                var rangeHeader: String? = null
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.startsWith("Range:", ignoreCase = true)) {
                        rangeHeader = line.substringAfter(":").trim()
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
                        val notFound = "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                        out.write(notFound.toByteArray(Charsets.US_ASCII))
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
                    val empty = "HTTP/1.1 204 No Content\r\nConnection: close\r\n\r\n"
                    out.write(empty.toByteArray(Charsets.US_ASCII))
                    out.flush()
                } else {
                    val safeName = romTitle
                        .replace("\\", "\\\\")
                        .replace("&", "&amp;")
                        .replace("<", "&lt;")
                        .replace("\"", "&quot;")
                        .replace("'", "\\'")
                    val html = """
                        <!doctype html>
                        <html>
                        <head>
                          <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
                          <style>
                            html,body{margin:0;padding:0;width:100%;height:100%;background:#05080f;overflow:hidden;font-family:system-ui,sans-serif;color:#dbe7f3;}
                            #game{width:100%;height:100%;}
                            #note{position:fixed;bottom:8px;left:12px;font-size:11px;opacity:.55;pointer-events:none;}
                          </style>
                        </head>
                        <body>
                          <div id="game"></div>
                          <div id="note">Libretro Web / EmulatorJS · Slot $slot</div>
                          <script>
                            window.EJS_player = '#game';
                            window.EJS_core = '$ejsCore';
                            window.EJS_gameName = '$safeName';
                            window.EJS_gameUrl = '/rom';
                            window.EJS_color = '#38bdf8';
                            window.EJS_startOnLoaded = true;
                            window.EJS_pathtodata = 'https://cdn.emulatorjs.org/stable/data/';
                            window.EJS_Buttons = { fullscreen: false, netplay: false };
                          </script>
                          <script src="https://cdn.emulatorjs.org/stable/data/loader.js"></script>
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

/**
 * Full-screen landscape Libretro-Web / EmulatorJS ROM player with optional custom multi-touch overlay.
 * Restores portrait orientation and tears down the WebView & localhost server on dismiss.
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
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findHostActivity() }
    var showOverlay by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val server = remember(rom.id, slot) {
        LocalRomServer(
            romFile = File(rom.path),
            romTitle = rom.title,
            ejsCore = EmulatorCores.ejsCoreFor(rom),
            slot = slot,
        )
    }
    val port = remember(server) { runCatching { server.start() }.getOrDefault(-1) }

    DisposableEffect(Unit) {
        val prev = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            activity?.requestedOrientation = prev
            runCatching {
                webViewRef?.stopLoading()
                webViewRef?.loadUrl("about:blank")
                webViewRef?.destroy()
            }
            webViewRef = null
            server.stop()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xFF05080F))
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
                            setBackgroundColor(android.graphics.Color.parseColor("#05080F"))
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            webChromeClient = WebChromeClient()
                            webViewClient = object : WebViewClient() {
                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?,
                                ) {
                                    if (request?.url?.host?.contains("emulatorjs.org") == true) {
                                        loadError = "Internet required once to load Libretro Web (EmulatorJS)."
                                    }
                                }
                            }
                            loadUrl("http://127.0.0.1:$port/")
                            webViewRef = this
                        }
                    },
                )
            } else {
                Text(
                    "Could not start local ROM server.",
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            if (showOverlay) {
                EmulatorTouchOverlay(
                    modifier = Modifier.fillMaxSize(),
                    prefs = touchPrefs,
                    onInputChanged = {},
                    onMenuPressed = { showOverlay = false },
                )
            }

            // Compact top control pill strip
            Row(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (raLabel != null) {
                    Text(
                        raLabel,
                        color = Color(0xFFFFD166),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.62f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
                if (soundtrackLabel != null && onToggleSoundtrack != null) {
                    Text(
                        soundtrackLabel,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.58f))
                            .clickable(onClick = onToggleSoundtrack)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                Text(
                    if (showOverlay) "Hide pad" else "Touch pad",
                    color = Color(0xFF7AE8FF),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.58f))
                        .clickable { showOverlay = !showOverlay }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
                Text(
                    "Exit",
                    color = Color(0xFFFF8A8A),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.58f))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            loadError?.let { msg ->
                Column(
                    Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xE60B1320))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(msg, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = {
                        loadError = null
                        if (port > 0) webViewRef?.loadUrl("http://127.0.0.1:$port/")
                    }) {
                        Text("Retry")
                    }
                }
            }
        }
    }
}
