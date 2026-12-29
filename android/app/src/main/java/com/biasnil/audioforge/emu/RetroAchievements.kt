package com.biasnil.audioforge.emu

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

data class RaAccount(
    val username: String,
    val token: String,
    val score: Int,
    val softcoreScore: Int,
    val hardcore: Boolean,
)

data class RaAchievement(
    val id: Int,
    val title: String,
    val description: String,
    val points: Int,
    val unlocked: Boolean,
    val unlockedHardcore: Boolean,
)

data class RaGameProgress(
    val gameId: Int,
    val title: String,
    val md5: String,
    val achievements: List<RaAchievement>,
) {
    val totalCount: Int get() = achievements.size
    val unlockedCount: Int get() = achievements.count { it.unlocked || it.unlockedHardcore }
    val earnedPoints: Int get() = achievements.filter { it.unlocked || it.unlockedHardcore }.sumOf { it.points }
    val totalPoints: Int get() = achievements.sumOf { it.points }
}

/**
 * Lightweight RetroAchievements client backed by the official rcheevos Connect API
 * (https://retroachievements.org/dorequest.php).
 *
 * Passwords are sent once over HTTPS to obtain a session token and are never saved.
 * No API keys or secrets are embedded in the app.
 */
object RetroAchievements {
    private const val PREFS = "ra_connect_prefs"
    private const val KEY_USER = "user"
    private const val KEY_TOKEN = "token"
    private const val KEY_SCORE = "score"
    private const val KEY_SOFTCORE = "softcore"
    private const val KEY_HARDCORE = "hardcore"
    private const val BASE = "https://retroachievements.org/dorequest.php"
    private const val UA = "TrackFusion-Android/1.0"

    fun loadAccount(context: Context): RaAccount? {
        val sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val user = sp.getString(KEY_USER, null)?.trim().orEmpty()
        val token = sp.getString(KEY_TOKEN, null)?.trim().orEmpty()
        if (user.isEmpty() || token.isEmpty()) return null
        return RaAccount(
            username = user,
            token = token,
            score = sp.getInt(KEY_SCORE, 0),
            softcoreScore = sp.getInt(KEY_SOFTCORE, 0),
            hardcore = sp.getBoolean(KEY_HARDCORE, false),
        )
    }

    fun setHardcore(context: Context, hardcore: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_HARDCORE, hardcore).apply()
    }

    fun signOut(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().clear().apply()
    }

    private fun saveAccount(context: Context, account: RaAccount) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_USER, account.username)
            .putString(KEY_TOKEN, account.token)
            .putInt(KEY_SCORE, account.score)
            .putInt(KEY_SOFTCORE, account.softcoreScore)
            .putBoolean(KEY_HARDCORE, account.hardcore)
            .apply()
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun httpGetJson(urlString: String): JSONObject {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 12_000
            setRequestProperty("User-Agent", UA)
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (body.isBlank()) throw IllegalStateException("Empty response (HTTP $code)")
            return JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }

    suspend fun signIn(context: Context, username: String, password: String): Result<RaAccount> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanUser = username.trim()
                require(cleanUser.isNotEmpty() && password.isNotEmpty()) { "Enter username and password." }
                val json = httpGetJson("$BASE?r=login&u=${enc(cleanUser)}&p=${enc(password)}")
                if (!json.optBoolean("Success", false)) {
                    throw IllegalStateException(json.optString("Error", "Login failed."))
                }
                val token = json.optString("Token").trim()
                require(token.isNotEmpty()) { "No token returned." }
                val account = RaAccount(
                    username = json.optString("User", cleanUser),
                    token = token,
                    score = json.optInt("Score", 0),
                    softcoreScore = json.optInt("SoftcoreScore", 0),
                    hardcore = loadAccount(context)?.hardcore ?: false,
                )
                saveAccount(context, account)
                account
            }
        }

    suspend fun refreshProfile(context: Context, account: RaAccount): Result<RaAccount> =
        withContext(Dispatchers.IO) {
            runCatching {
                val json = httpGetJson("$BASE?r=login2&u=${enc(account.username)}&t=${enc(account.token)}")
                if (!json.optBoolean("Success", false)) {
                    throw IllegalStateException(json.optString("Error", "Session expired."))
                }
                val updated = account.copy(
                    username = json.optString("User", account.username),
                    score = json.optInt("Score", account.score),
                    softcoreScore = json.optInt("SoftcoreScore", account.softcoreScore),
                )
                saveAccount(context, updated)
                updated
            }
        }

    suspend fun computeRomMd5(romFile: File): String = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("MD5")
        romFile.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }

    suspend fun lookupGameForRom(
        romFile: File,
        account: RaAccount?,
    ): Result<RaGameProgress> = withContext(Dispatchers.IO) {
        runCatching {
            require(romFile.exists() && romFile.isFile) { "ROM file not found." }
            val md5 = computeRomMd5(romFile)
            val idJson = httpGetJson("$BASE?r=gameid&m=$md5")
            val gameId = idJson.optInt("GameID", 0)
            if (gameId <= 0) {
                throw IllegalStateException("ROM not recognized on RetroAchievements.")
            }
            if (account == null) {
                return@runCatching RaGameProgress(
                    gameId = gameId,
                    title = "Game #$gameId",
                    md5 = md5,
                    achievements = emptyList(),
                )
            }

            val patchJson = httpGetJson(
                "$BASE?r=patch&u=${enc(account.username)}&t=${enc(account.token)}&g=$gameId&f=3"
            )
            if (!patchJson.optBoolean("Success", false)) {
                throw IllegalStateException(patchJson.optString("Error", "Could not load achievements."))
            }
            val patchData = patchJson.optJSONObject("PatchData")
                ?: throw IllegalStateException("Missing achievement data.")
            val gameTitle = patchData.optString("Title", "Game #$gameId")

            val softUnlocks = mutableSetOf<Int>()
            val hardUnlocks = mutableSetOf<Int>()
            runCatching {
                val uSoft = httpGetJson(
                    "$BASE?r=unlocks&u=${enc(account.username)}&t=${enc(account.token)}&g=$gameId&h=0"
                ).optJSONArray("UserUnlocks")
                if (uSoft != null) {
                    for (i in 0 until uSoft.length()) softUnlocks.add(uSoft.optInt(i))
                }
            }
            runCatching {
                val uHard = httpGetJson(
                    "$BASE?r=unlocks&u=${enc(account.username)}&t=${enc(account.token)}&g=$gameId&h=1"
                ).optJSONArray("UserUnlocks")
                if (uHard != null) {
                    for (i in 0 until uHard.length()) hardUnlocks.add(uHard.optInt(i))
                }
            }

            val arr = patchData.optJSONArray("Achievements")
            val list = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optInt("ID", 0)
                        add(
                            RaAchievement(
                                id = id,
                                title = obj.optString("Title", "Achievement"),
                                description = obj.optString("Description", ""),
                                points = obj.optInt("Points", 0),
                                unlocked = id in softUnlocks,
                                unlockedHardcore = id in hardUnlocks,
                            )
                        )
                    }
                }
            }.sortedWith(compareByDescending<RaAchievement> { it.unlockedHardcore || it.unlocked }.thenByDescending { it.points })

            RaGameProgress(
                gameId = gameId,
                title = gameTitle,
                md5 = md5,
                achievements = list,
            )
        }
    }
}
