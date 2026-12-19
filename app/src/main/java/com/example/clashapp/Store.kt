package com.example.clashapp

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File

data class Settings(
    val startOn: Int = 0,               // 0 = starred clan, 1 = starred player
    val bgEnabled: Boolean = false,
    val bgIntervalHours: Int = 12,
    val bgWifiOnly: Boolean = true,
    val saveTrophies: Boolean = true,
    val saveDonations: Boolean = true,
    val saveWar: Boolean = true,
    val saveClanStats: Boolean = true,
    val retentionDays: Int = 90
)

data class Star(val tag: String, val name: String, val isClan: Boolean)

data class Snapshot(
    val time: Long,
    val clanName: String,
    val clanScore: Int? = null,
    val warTrophies: Int? = null,
    val memberCount: Int? = null,
    val members: List<SnapMember>? = null,
    val weeksCounted: Int? = null
)

data class SnapMember(
    val tag: String,
    val name: String,
    val trophies: Int? = null,
    val donations: Int? = null,
    val received: Int? = null,
    val warFame: Int? = null,
    val warDecks: Int? = null
)

class Store(context: Context) {
    private val ctx = context.applicationContext
    private val prefs = ctx.getSharedPreferences("clash_prefs", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val dir = File(ctx.filesDir, "history").apply { mkdirs() }

    // ---------------- settings ----------------
    fun loadSettings(): Settings {
        val d = Settings()
        return Settings(
            startOn = prefs.getInt("startOn", d.startOn),
            bgEnabled = prefs.getBoolean("bgEnabled", d.bgEnabled),
            bgIntervalHours = prefs.getInt("bgIntervalHours", d.bgIntervalHours),
            bgWifiOnly = prefs.getBoolean("bgWifiOnly", d.bgWifiOnly),
            saveTrophies = prefs.getBoolean("saveTrophies", d.saveTrophies),
            saveDonations = prefs.getBoolean("saveDonations", d.saveDonations),
            saveWar = prefs.getBoolean("saveWar", d.saveWar),
            saveClanStats = prefs.getBoolean("saveClanStats", d.saveClanStats),
            retentionDays = prefs.getInt("retentionDays", d.retentionDays)
        )
    }

    fun saveSettings(s: Settings) {
        prefs.edit()
            .putInt("startOn", s.startOn)
            .putBoolean("bgEnabled", s.bgEnabled)
            .putInt("bgIntervalHours", s.bgIntervalHours)
            .putBoolean("bgWifiOnly", s.bgWifiOnly)
            .putBoolean("saveTrophies", s.saveTrophies)
            .putBoolean("saveDonations", s.saveDonations)
            .putBoolean("saveWar", s.saveWar)
            .putBoolean("saveClanStats", s.saveClanStats)
            .putInt("retentionDays", s.retentionDays)
            .apply()
    }

    // ---------------- stars ----------------
    fun loadStars(): List<Star> {
        val json = prefs.getString("stars", null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<Star>>() {}.type
            gson.fromJson<List<Star>>(json, type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveStars(list: List<Star>) {
        prefs.edit().putString("stars", gson.toJson(list)).apply()
    }

    var defaultClan: String?
        get() = prefs.getString("defaultClan", null)
        set(v) { prefs.edit().putString("defaultClan", v).apply() }

    var defaultPlayer: String?
        get() = prefs.getString("defaultPlayer", null)
        set(v) { prefs.edit().putString("defaultPlayer", v).apply() }

    // ---------------- history (one small JSON file per clan) ----------------
    private fun fileFor(clanTag: String): File {
        val clean = clanTag.uppercase().replace(Regex("[^A-Z0-9]"), "")
        return File(dir, "$clean.json")
    }

    private fun readFile(f: File): List<Snapshot> {
        if (!f.exists()) return emptyList()
        return try {
            val type = object : TypeToken<List<Snapshot>>() {}.type
            gson.fromJson<List<Snapshot>>(f.readText(), type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun writeFile(f: File, list: List<Snapshot>) {
        if (list.isEmpty()) { f.delete(); return }
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(gson.toJson(list))
        if (!tmp.renameTo(f)) {
            f.delete()
            tmp.renameTo(f)
        }
    }

    fun loadSnapshots(clanTag: String): List<Snapshot> =
        synchronized(LOCK) { readFile(fileFor(clanTag)).sortedBy { it.time } }

    fun addSnapshot(clanTag: String, snap: Snapshot, s: Settings) {
        synchronized(LOCK) {
            val f = fileFor(clanTag)
            val cutoff = snap.time - s.retentionDays * 86_400_000L
            val list = (readFile(f) + snap)
                .filter { it.time >= cutoff }
                .sortedBy { it.time }
                .takeLast(MAX_SNAPSHOTS)
            writeFile(f, list)
        }
    }

    fun deleteSnapshot(clanTag: String, time: Long) {
        synchronized(LOCK) {
            val f = fileFor(clanTag)
            writeFile(f, readFile(f).filter { it.time != time })
        }
    }

    fun clearHistory(clanTag: String) {
        synchronized(LOCK) { fileFor(clanTag).delete() }
    }

    fun clearAllHistory() {
        synchronized(LOCK) { dir.listFiles()?.forEach { it.delete() } }
    }

    /** Drops snapshots older than the retention setting in every clan file. */
    fun pruneAll(s: Settings, now: Long) {
        synchronized(LOCK) {
            val cutoff = now - s.retentionDays * 86_400_000L
            dir.listFiles()?.forEach { f ->
                if (f.name.endsWith(".json")) writeFile(f, readFile(f).filter { it.time >= cutoff })
            }
        }
    }

    fun historySizeBytes(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0L

    private companion object {
        val LOCK = Any()
        const val MAX_SNAPSHOTS = 400
    }
}
