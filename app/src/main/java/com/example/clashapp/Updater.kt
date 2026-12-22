package com.example.clashapp

import com.google.gson.Gson
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class ReleaseAsset(val name: String?, val browser_download_url: String?, val size: Long)

data class ReleaseInfo(
    val tag_name: String?,
    val name: String?,
    val body: String?,
    val html_url: String?,
    val assets: List<ReleaseAsset>?
)

sealed interface UpdateUi {
    object Idle : UpdateUi
    object Checking : UpdateUi
    data class UpToDate(val current: String) : UpdateUi
    data class Available(
        val version: String,
        val notes: String,
        val sizeBytes: Long,
        val pageUrl: String
    ) : UpdateUi
    data class Error(val message: String) : UpdateUi
}

/** Looks for a newer release on GitHub. It only reads the release list; installing is done by the user. */
object Updater {
    private const val REPO = "Crd-brd/StatsApp"
    const val RELEASES_URL = "https://github.com/$REPO/releases/latest"

    // separate client: the Clash API key must never be sent to GitHub
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }
    private val gson = Gson()

    fun latest(): ReleaseInfo {
        val req = Request.Builder()
            .url("https://api.github.com/repos/$REPO/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .build()
        client.newCall(req).execute().use { r ->
            if (r.code == 404) {
                throw IllegalStateException("No release found. The GitHub repository must be public for the update check.")
            }
            if (!r.isSuccessful) throw IllegalStateException("GitHub answered with error ${r.code}")
            val text = r.body?.string() ?: throw IllegalStateException("Empty answer from GitHub")
            return gson.fromJson(text, ReleaseInfo::class.java)
        }
    }

    private fun parts(v: String): List<Int> =
        v.trim().removePrefix("v").removePrefix("V")
            .split('.', '-', '_')
            .map { piece -> piece.filter { it.isDigit() }.toIntOrNull() ?: 0 }

    /** Compares dotted version numbers such as 1.2.0 and 0.03. */
    fun isNewer(remote: String, current: String): Boolean {
        val a = parts(remote)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
