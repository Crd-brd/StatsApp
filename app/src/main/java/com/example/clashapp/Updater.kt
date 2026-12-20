package com.example.clashapp

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.google.gson.Gson
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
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
        val apkUrl: String?,
        val sizeBytes: Long,
        val pageUrl: String?
    ) : UpdateUi
    data class Downloading(val percent: Int) : UpdateUi
    data class Ready(val version: String) : UpdateUi
    data class Error(val message: String) : UpdateUi
}

/** Checks GitHub Releases for a newer APK, downloads it and hands it to Android's installer. */
object Updater {
    private const val REPO = "Crd-brd/StatsApp"

    // separate client: the Clash API key must never be sent to GitHub
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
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
                throw IllegalStateException("No release found. The GitHub repository must be public for in-app updates.")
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

    fun download(ctx: Context, url: String, onProgress: (Int) -> Unit): File {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "StatsApp-update.apk")
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw IllegalStateException("Download failed (${r.code})")
            val body = r.body ?: throw IllegalStateException("Empty download")
            val total = body.contentLength()
            body.byteStream().use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(32 * 1024)
                    var read = 0L
                    var last = -1
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        read += n
                        if (total > 0) {
                            val p = (read * 100 / total).toInt()
                            if (p != last) {
                                last = p
                                onProgress(p)
                            }
                        }
                    }
                }
            }
        }
        return out
    }

    /** Returns false when Android first needs "install unknown apps" to be allowed for this app. */
    fun install(ctx: Context, apk: File): Boolean {
        if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
            val open = Intent(
                android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + ctx.packageName)
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(open)
            return false
        }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
        return true
    }
}
