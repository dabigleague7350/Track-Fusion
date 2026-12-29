package com.biasnil.audioforge.emu

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * Libretro core metadata entry. Official open-source cores are downloaded on demand
 * from buildbot.libretro.com or imported as local .so / .zip files by the user.
 * No copyrighted ROMs, BIOS files, or commercial game assets are bundled.
 */
data class LibretroCoreInfo(
    val id: String,
    val displayName: String,
    val systemName: String,
    val soFileName: String,
    val ejsCore: String,
    val extensions: List<String>,
) {
    fun buildbotUrl(abi: String): String {
        val normAbi = when (abi) {
            "arm64-v8a", "armeabi-v7a", "x86_64", "x86" -> abi
            else -> "arm64-v8a"
        }
        return "https://buildbot.libretro.com/nightly/android/latest/$normAbi/${soFileName}.zip"
    }
}

data class InstalledCore(
    val fileName: String,
    val path: String,
    val sizeBytes: Long,
    val sha256Short: String,
    val matchedSystem: String,
)

data class ImportedRom(
    val id: String,
    val title: String,
    val fileName: String,
    val path: String,
    val sizeBytes: Long,
    val systemId: String,
)

object EmulatorCores {
    private const val PREFS_NAME = "emu_play_prefs"
    private const val KEY_SLOT_PREFIX = "slot_"

    val CATALOG: List<LibretroCoreInfo> = listOf(
        LibretroCoreInfo("fceumm", "FCEUmm", "NES", "fceumm_libretro_android.so", "nes", listOf("nes", "fds", "unif")),
        LibretroCoreInfo("snes9x", "Snes9x", "Super Nintendo", "snes9x_libretro_android.so", "snes", listOf("sfc", "smc")),
        LibretroCoreInfo("mgba", "mGBA", "Game Boy Advance", "mgba_libretro_android.so", "gba", listOf("gba")),
        LibretroCoreInfo("gambatte", "Gambatte", "Game Boy / Color", "gambatte_libretro_android.so", "gb", listOf("gb", "gbc")),
        LibretroCoreInfo("genesis", "Genesis Plus GX", "Sega Genesis / GG", "genesis_plus_gx_libretro_android.so", "segaMD", listOf("md", "gen", "sms", "gg")),
        LibretroCoreInfo("mupen64", "Mupen64Plus-Next", "Nintendo 64", "mupen64plus_next_gles3_libretro_android.so", "n64", listOf("z64", "n64", "v64")),
        LibretroCoreInfo("pcsx", "PCSX-ReARMed", "PlayStation", "pcsx_rearmed_libretro_android.so", "psx", listOf("bin", "cue", "chd", "pbp", "iso")),
        LibretroCoreInfo("melonds", "melonDS", "Nintendo DS", "melonds_libretro_android.so", "nds", listOf("nds")),
    )

    fun primaryAbi(): String = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
    fun coresDir(context: Context): File = File(context.filesDir, "emu/cores").apply { mkdirs() }
    fun romsDir(context: Context): File = File(context.filesDir, "emu/roms").apply { mkdirs() }
    private fun manifestFile(context: Context): File = File(context.filesDir, "emu/roms.json")

    private const val KEY_CDN_CHANNEL = "ejs_channel"
    private const val KEY_N64_CORE = "ejs_n64_core"

    fun cdnChannel(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CDN_CHANNEL, "nightly") ?: "nightly"

    fun setCdnChannel(context: Context, channel: String) {
        val clean = if (channel == "stable") "stable" else "nightly"
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_CDN_CHANNEL, clean).apply()
    }

    fun n64Core(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_N64_CORE, "mupen64plus_next") ?: "mupen64plus_next"

    fun setN64Core(context: Context, core: String) {
        val clean = if (core == "parallel_n64") "parallel_n64" else "mupen64plus_next"
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_N64_CORE, clean).apply()
    }

    fun ejsCoreFor(rom: ImportedRom, n64Override: String? = null): String {
        val ext = rom.fileName.substringAfterLast('.', "").lowercase()
        val matched = CATALOG.firstOrNull { it.id == rom.systemId }
            ?: CATALOG.firstOrNull { ext in it.extensions }
        return when (ext) {
            "gbc" -> "gbc"
            "gb" -> "gb"
            "gg" -> "segaGG"
            "sms" -> "segaMS"
            "z64", "n64", "v64" -> "n64"
            else -> matched?.ejsCore ?: "nes"
        }
    }

    /** Launches a ROM natively in installed RetroArch (ARM64/32) for maximum FPS & real rcheevos unlocks. */
    fun launchInRetroArch(context: Context, rom: ImportedRom): Boolean {
        val pkgs = listOf("com.retroarch.aarch64", "com.retroarch", "com.retroarch.ra32")
        val pm = context.packageManager
        val pkg = pkgs.firstOrNull { p ->
            runCatching { pm.getPackageInfo(p, 0) }.isSuccess
        } ?: return false
        val coreInfo = CATALOG.firstOrNull { it.id == rom.systemId }
        val intent = android.content.Intent(android.content.Intent.ACTION_MAIN).apply {
            setClassName(pkg, "com.retroarch.browser.retroactivity.RetroActivityFuture")
            putExtra("ROM", rom.path)
            if (coreInfo != null) {
                putExtra("LIBRETRO", "/data/data/$pkg/cores/${coreInfo.soFileName}")
            }
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun savedSlot(context: Context, romId: String): Int =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_SLOT_PREFIX + romId, 1)
            .coerceIn(1, 5)

    fun saveSlot(context: Context, romId: String, slot: Int) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_SLOT_PREFIX + romId, slot.coerceIn(1, 5)).apply()
    }

    suspend fun listInstalledCores(context: Context): List<InstalledCore> = withContext(Dispatchers.IO) {
        val dir = coresDir(context)
        dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".so", ignoreCase = true) }
            ?.sortedBy { it.name.lowercase() }
            ?.map { file ->
                val matched = CATALOG.firstOrNull { file.name.contains(it.id, ignoreCase = true) }
                InstalledCore(
                    fileName = file.name,
                    path = file.absolutePath,
                    sizeBytes = file.length(),
                    sha256Short = sha256Short(file),
                    matchedSystem = matched?.systemName ?: "Custom core",
                )
            }
            .orEmpty()
    }

    /** Downloads and extracts an official Libretro Android core zip directly into app storage. */
    suspend fun downloadCore(
        context: Context,
        info: LibretroCoreInfo,
        abi: String,
        onProgress: (Float) -> Unit,
    ): Result<InstalledCore> = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL(info.buildbotUrl(abi))
            val tmpZip = File(context.cacheDir, "${info.id}_${System.currentTimeMillis()}.zip")
            try {
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "TrackFusion/1.0")
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    conn.disconnect()
                    error("Buildbot returned HTTP $code")
                }
                val total = conn.contentLengthLong
                var readTotal = 0L
                BufferedInputStream(conn.inputStream, 32 * 1024).use { input ->
                    tmpZip.outputStream().use { out ->
                        val buf = ByteArray(32 * 1024)
                        var n = input.read(buf)
                        while (n > 0) {
                            out.write(buf, 0, n)
                            readTotal += n
                            if (total > 0L) onProgress((readTotal.toFloat() / total.toFloat()).coerceIn(0f, 0.9f))
                            n = input.read(buf)
                        }
                    }
                }
                conn.disconnect()
                onProgress(0.95f)
                val target = extractSoFromZip(tmpZip, coresDir(context), info.soFileName)
                    ?: error("Archive did not contain a .so core")
                onProgress(1f)
                InstalledCore(
                    fileName = target.name,
                    path = target.absolutePath,
                    sizeBytes = target.length(),
                    sha256Short = sha256Short(target),
                    matchedSystem = info.systemName,
                )
            } finally {
                runCatching { tmpZip.delete() }
            }
        }
    }

    suspend fun importCore(context: Context, uri: Uri): Result<InstalledCore> = withContext(Dispatchers.IO) {
        runCatching {
            val rawName = displayName(context, uri) ?: "imported_libretro_android.so"
            val cleanName = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val target: File = if (cleanName.endsWith(".zip", ignoreCase = true)) {
                val tmpZip = File(context.cacheDir, "import_${System.currentTimeMillis()}.zip")
                try {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        tmpZip.outputStream().use { out -> input.copyTo(out, bufferSize = 64 * 1024) }
                    } ?: error("Could not read selected zip.")
                    extractSoFromZip(tmpZip, coresDir(context), null)
                        ?: error("No .so core found inside zip.")
                } finally {
                    runCatching { tmpZip.delete() }
                }
            } else {
                require(cleanName.endsWith(".so", ignoreCase = true)) { "Pick a .so or .zip Libretro core." }
                val outFile = File(coresDir(context), cleanName)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    outFile.outputStream().use { out -> input.copyTo(out, bufferSize = 64 * 1024) }
                } ?: error("Could not read selected core file.")
                outFile
            }
            val matched = CATALOG.firstOrNull { target.name.contains(it.id, ignoreCase = true) }
            InstalledCore(
                fileName = target.name,
                path = target.absolutePath,
                sizeBytes = target.length(),
                sha256Short = sha256Short(target),
                matchedSystem = matched?.systemName ?: "Custom core",
            )
        }
    }

    private fun extractSoFromZip(zipFile: File, outDir: File, preferredName: String?): File? {
        ZipInputStream(BufferedInputStream(zipFile.inputStream(), 32 * 1024)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val baseName = File(entry.name).name
                if (!entry.isDirectory && baseName.endsWith(".so", ignoreCase = true)) {
                    val outFile = File(outDir, preferredName ?: baseName.replace(Regex("[^A-Za-z0-9._-]"), "_"))
                    outFile.outputStream().use { out -> zis.copyTo(out, bufferSize = 64 * 1024) }
                    zis.closeEntry()
                    return outFile
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return null
    }

    suspend fun deleteCore(context: Context, fileName: String): Boolean = withContext(Dispatchers.IO) {
        val safe = File(fileName).name
        File(coresDir(context), safe).delete()
    }

    suspend fun listRoms(context: Context): List<ImportedRom> = withContext(Dispatchers.IO) {
        val f = manifestFile(context)
        if (!f.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(f.readText())
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                ImportedRom(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    fileName = o.optString("fileName"),
                    path = o.optString("path"),
                    sizeBytes = o.optLong("sizeBytes", 0L),
                    systemId = o.optString("systemId", "custom"),
                )
            }.filter { File(it.path).exists() }
        }.getOrDefault(emptyList())
    }

    suspend fun importRom(context: Context, uri: Uri): Result<ImportedRom> = withContext(Dispatchers.IO) {
        runCatching {
            val rawName = displayName(context, uri) ?: "game.rom"
            val cleanName = rawName.replace(Regex("[^A-Za-z0-9._ -]"), "_")
            val ext = cleanName.substringAfterLast('.', "").lowercase()
            val matchedCore = CATALOG.firstOrNull { ext in it.extensions }
            val target = File(romsDir(context), cleanName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { out -> input.copyTo(out, bufferSize = 64 * 1024) }
            } ?: error("Could not read selected ROM file.")
            val entry = ImportedRom(
                id = UUID.randomUUID().toString(),
                title = cleanName.substringBeforeLast('.'),
                fileName = cleanName,
                path = target.absolutePath,
                sizeBytes = target.length(),
                systemId = matchedCore?.id ?: "custom",
            )
            val current = listRoms(context)
            saveRoms(context, current.filterNot { it.path == entry.path } + entry)
            entry
        }
    }

    suspend fun deleteRom(context: Context, id: String) = withContext(Dispatchers.IO) {
        val current = listRoms(context)
        current.firstOrNull { it.id == id }?.let { File(it.path).delete() }
        saveRoms(context, current.filterNot { it.id == id })
    }

    fun formatBytes(bytes: Long): String = when {
        bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1_048_576.0)
        bytes >= 1024L -> "%.0f KB".format(bytes / 1024.0)
        else -> "$bytes B"
    }

    private fun saveRoms(context: Context, list: List<ImportedRom>) {
        val arr = JSONArray()
        list.forEach { rom ->
            arr.put(
                JSONObject()
                    .put("id", rom.id)
                    .put("title", rom.title)
                    .put("fileName", rom.fileName)
                    .put("path", rom.path)
                    .put("sizeBytes", rom.sizeBytes)
                    .put("systemId", rom.systemId),
            )
        }
        val f = manifestFile(context)
        f.parentFile?.mkdirs()
        f.writeText(arr.toString())
    }

    private fun displayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun sha256Short(file: File): String = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        BufferedInputStream(file.inputStream(), 32 * 1024).use { stream ->
            val buf = ByteArray(32 * 1024)
            var read = stream.read(buf)
            while (read > 0) {
                digest.update(buf, 0, read)
                read = stream.read(buf)
            }
        }
        digest.digest().take(6).joinToString("") { "%02x".format(it) }
    }.getOrDefault("n/a")
}
