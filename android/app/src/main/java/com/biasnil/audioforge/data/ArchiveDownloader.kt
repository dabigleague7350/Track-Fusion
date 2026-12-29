package com.biasnil.audioforge.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Fast multi-mirror downloader for Internet Archive videos (no yt-dlp/FFmpeg required).
 *
 * - Caches metadata in memory for 30 minutes so previewing & cutting are instant.
 * - Prefers mobile-friendly MP4 sizes (12-55 MB) instead of grabbing giant 200 MB copies.
 * - Automatically fails over across Archive's direct storage mirrors (d1, d2, server, archive.org).
 * - Supports HTTP Range resume and cooperative cancellation.
 */
object ArchiveDownloader {
    private const val MAX_BYTES = 200L * 1024 * 1024
    private const val IDEAL_MIN_BYTES = 4L * 1024 * 1024
    private const val IDEAL_MAX_BYTES = 55L * 1024 * 1024
    private const val CACHE_TTL_MS = 30 * 60_000L

    private data class CachedMeta(
        val atMs: Long,
        val fileName: String,
        val mirrors: List<String>,
    )

    private val metaCache = ConcurrentHashMap<String, CachedMeta>()

    /** Primary MP4 address for quick streaming preview. */
    suspend fun streamUrl(identifier: String): String = streamMirrors(identifier).first()

    /** Ranked list of direct MP4 mirror URLs for fast streaming fallback. */
    suspend fun streamMirrors(identifier: String): List<String> = withContext(Dispatchers.IO) {
        validateId(identifier)
        val meta = resolveMeta(identifier)
            ?: throw IOException("This item has no MP4 that can be used. Try another result.")
        meta.mirrors
    }

    suspend fun download(
        identifier: String,
        workDir: File,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        validateId(identifier)
        workDir.mkdirs()
        val meta = resolveMeta(identifier)
            ?: throw IOException("This item has no MP4 under 200 MB. Try another result.")
        val target = File(workDir, "archive.mp4")
        val partial = File(workDir, "archive.mp4.part")
        var lastError: Exception? = null

        for (mirrorUrl in meta.mirrors) {
            currentCoroutineContext().ensureActive()
            val already = if (partial.exists()) partial.length() else 0L
            val connection = (URL(mirrorUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6_500
                readTimeout = 18_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "TrackFusion/2.0 (Android)")
                if (already > 0L) setRequestProperty("Range", "bytes=$already-")
            }
            try {
                val code = connection.responseCode
                if (code !in listOf(200, 206)) {
                    throw IOException("Mirror returned HTTP $code")
                }
                val resumed = code == 206 && already > 0L
                val startBytes = if (resumed) already else 0L
                val serverLen = connection.contentLengthLong
                val total = when {
                    serverLen > 0L -> serverLen + startBytes
                    else -> -1L
                }
                if (total > MAX_BYTES) throw IOException("That video is too large for a wallpaper.")
                if (!resumed && partial.exists()) partial.delete()

                connection.inputStream.use { input ->
                    FileOutputStream(partial, resumed).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var done = startBytes
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            done += read
                            if (done > MAX_BYTES) throw IOException("That video is too large for a wallpaper.")
                            if (total > 0L) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
                if (partial.length() > 0L) {
                    if (target.exists()) target.delete()
                    if (!partial.renameTo(target)) partial.copyTo(target, overwrite = true)
                    return@withContext target
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            } finally {
                connection.disconnect()
            }
        }
        throw IOException("All mirrors failed (${lastError?.message ?: "network error"}). Try again or pick another result.")
    }

    private fun validateId(identifier: String) {
        require(identifier.matches(Regex("[A-Za-z0-9._-]{1,200}"))) { "That is not a valid Internet Archive item." }
    }

    private fun encodePath(name: String): String =
        name.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    private fun resolveMeta(identifier: String): CachedMeta? {
        val now = System.currentTimeMillis()
        metaCache[identifier]?.let { cached ->
            if (now - cached.atMs < CACHE_TTL_MS) return cached
        }
        val connection = (URL("https://archive.org/metadata/$identifier").openConnection() as HttpURLConnection).apply {
            connectTimeout = 6_000
            readTimeout = 9_000
            setRequestProperty("User-Agent", "TrackFusion/2.0 (Android)")
        }
        try {
            if (connection.responseCode !in 200..299) throw IOException("Internet Archive returned HTTP ${connection.responseCode}")
            val json = JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            val files = json.optJSONArray("files") ?: return null
            val candidates = ArrayList<Pair<String, Long>>()
            for (i in 0 until files.length()) {
                val file = files.optJSONObject(i) ?: continue
                val fileName = file.optString("name")
                if (!fileName.endsWith(".mp4", ignoreCase = true)) continue
                val size = file.optString("size").toLongOrNull() ?: continue
                if (size in 1..MAX_BYTES) candidates += fileName to size
            }
            if (candidates.isEmpty()) return null
            // Prefer fast-loading mobile MP4s (4..55 MB) closest to ~28 MB; else smallest under cap.
            val ideal = candidates.filter { it.second in IDEAL_MIN_BYTES..IDEAL_MAX_BYTES }
            val picked = if (ideal.isNotEmpty()) {
                ideal.minByOrNull { kotlin.math.abs(it.second - 28L * 1024 * 1024) }!!.first
            } else {
                candidates.minByOrNull { it.second }!!.first
            }
            val encoded = encodePath(picked)
            val dir = json.optString("dir").trimEnd('/')
            val hosts = LinkedHashSet<String>()
            listOf("d1", "d2", "server").forEach { key ->
                val h = json.optString(key).trim()
                if (h.isNotBlank() && dir.isNotBlank()) hosts += "https://$h$dir/$encoded"
            }
            json.optJSONArray("workable_servers")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val h = arr.optString(i).trim()
                    if (h.isNotBlank() && dir.isNotBlank()) hosts += "https://$h$dir/$encoded"
                }
            }
            hosts += "https://archive.org/download/$identifier/$encoded"
            val result = CachedMeta(now, picked, hosts.toList())
            metaCache[identifier] = result
            return result
        } finally {
            connection.disconnect()
        }
    }
}
