package com.example.clashapp

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File

data class Settings(
    val startOn: Int = 0,                 // 0 = starred clan, 1 = starred player
    val bgEnabled: Boolean = false,
    val bgIntervalMinutes: Int = 720,     // 30 min ... 24 h
    val bgWifiOnly: Boolean = true,
    val saveTrophies: Boolean = true,
    val saveDonations: Boolean = true,
    val saveWar: Boolean = true,
    val saveClanStats: Boolean = true,
    val retentionDays: Int = 90,          // 0 = keep forever
    val theme: Int = 0                    // index into AppThemes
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
            bgIntervalMinutes = prefs.getInt("bgIntervalMinutes", d.bgIntervalMinutes),
            bgWifiOnly = prefs.getBoolean("bgWifiOnly", d.bgWifiOnly),
            saveTrophies = prefs.getBoolean("saveTrophies", d.saveTrophies),
            saveDonations = prefs.getBoolean("saveDonations", d.saveDonations),
            saveWar = prefs.getBoolean("saveWar", d.saveWar),
            saveClanStats = prefs.getBoolean("saveClanStats", d.saveClanStats),
            retentionDays = prefs.getInt("retentionDays", d.retentionDays),
            theme = prefs.getInt("theme", d.theme)
        )
    }

    fun saveSettings(s: Settings) {
        prefs.edit()
            .putInt("startOn", s.startOn)
            .putBoolean("bgEnabled", s.bgEnabled)
            .putInt("bgIntervalMinutes", s.bgIntervalMinutes)
            .putBoolean("bgWifiOnly", s.bgWifiOnly)
            .putBoolean("saveTrophies", s.saveTrophies)
            .putBoolean("saveDonations", s.saveDonations)
            .putBoolean("saveWar", s.saveWar)
            .putBoolean("saveClanStats", s.saveClanStats)
            .putInt("retentionDays", s.retentionDays)
            .putInt("theme", s.theme)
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

    // ---------------- history ----------------
    // One file per clan, one JSON snapshot per line (.jsonl). Saving = appending a line, so
    // frequent background snapshots never rewrite the whole file. Once a day (or when the file
    // gets big) the file is compacted: last 7 days stay at full resolution, older data is
    // thinned to one snapshot per day, so "keep forever" stays small.

    private fun cleanName(tag: String) = tag.uppercase().replace(Regex("[^A-Z0-9]"), "")
    private fun fileFor(clanTag: String) = File(dir, cleanName(clanTag) + ".jsonl")
    private fun legacyFor(clanTag: String) = File(dir, cleanName(clanTag) + ".json")

    private fun parseLine(line: String): Snapshot? {
        if (line.isBlank()) return null
        return try {
            gson.fromJson(line, Snapshot::class.java)
        } catch (e: Exception) {
            null
        }
    }

    private fun readAll(f: File): List<Snapshot> {
        if (!f.exists()) return emptyList()
        return try {
            f.useLines { seq -> seq.mapNotNull { parseLine(it) }.toList() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun writeAll(f: File, list: List<Snapshot>) {
        if (list.isEmpty()) { f.delete(); return }
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(list.joinToString("") { gson.toJson(it) + "\n" })
        if (!tmp.renameTo(f)) {
            f.delete()
            tmp.renameTo(f)
        }
    }

    /** Converts the older single-array .json file (previous version) to the .jsonl format. */
    private fun migrateLegacy(clanTag: String) {
        val legacy = legacyFor(clanTag)
        if (!legacy.exists()) return
        try {
            val type = object : TypeToken<List<Snapshot>>() {}.type
            val old = gson.fromJson<List<Snapshot>>(legacy.readText(), type).orEmpty()
            if (old.isNotEmpty()) {
                fileFor(clanTag).appendText(old.joinToString("") { gson.toJson(it) + "\n" })
            }
        } catch (e: Exception) {
            // ignore unreadable legacy data
        }
        legacy.delete()
    }

    private fun compact(list: List<Snapshot>, s: Settings, now: Long): List<Snapshot> {
        val hourMs = 3_600_000L
        val dayMs = 86_400_000L
        val cutoff = if (s.retentionDays > 0) now - s.retentionDays * dayMs else Long.MIN_VALUE
        val fullFrom = now - dayMs              // last 24 h: keep everything
        val hourlyFrom = now - 7 * dayMs        // 1-7 days: one per hour
        val sorted = list.filter { it.time >= cutoff }.sortedBy { it.time }
        val recent = sorted.filter { it.time >= fullFrom }
        val mid = sorted.filter { it.time >= hourlyFrom && it.time < fullFrom }
            .groupBy { it.time / hourMs }
            .map { entry -> entry.value.last() }
        val older = sorted.filter { it.time < hourlyFrom }
            .groupBy { it.time / dayMs }
            .map { entry -> entry.value.last() }
        return (older + mid + recent).takeLast(MAX_SNAPSHOTS)
    }

    private fun maybeCompact(f: File, s: Settings, now: Long, force: Boolean) {
        val key = "compact_" + f.name
        val last = prefs.getLong(key, 0L)
        if (!force && now - last < 86_400_000L && f.length() < 4_000_000L) return
        writeAll(f, compact(readAll(f), s, now))
        prefs.edit().putLong(key, now).apply()
    }

    fun loadSnapshots(clanTag: String): List<Snapshot> =
        synchronized(LOCK) {
            migrateLegacy(clanTag)
            readAll(fileFor(clanTag)).sortedBy { it.time }
        }

    /** Newest snapshot only (cheap: streams the file, parses one line). */
    fun lastSnapshot(clanTag: String): Snapshot? =
        synchronized(LOCK) {
            migrateLegacy(clanTag)
            val f = fileFor(clanTag)
            if (!f.exists()) {
                null
            } else {
                try {
                    f.useLines { seq -> seq.lastOrNull { it.isNotBlank() } }?.let { parseLine(it) }
                } catch (e: Exception) {
                    null
                }
            }
        }

    fun addSnapshot(clanTag: String, snap: Snapshot, s: Settings) {
        synchronized(LOCK) {
            migrateLegacy(clanTag)
            val f = fileFor(clanTag)
            f.appendText(gson.toJson(snap) + "\n")
            maybeCompact(f, s, snap.time, force = false)
        }
    }

    fun deleteSnapshot(clanTag: String, time: Long) {
        synchronized(LOCK) {
            val f = fileFor(clanTag)
            writeAll(f, readAll(f).filter { it.time != time })
        }
    }

    fun clearHistory(clanTag: String) {
        synchronized(LOCK) {
            fileFor(clanTag).delete()
            legacyFor(clanTag).delete()
        }
    }

    fun clearAllHistory() {
        synchronized(LOCK) { dir.listFiles()?.forEach { it.delete() } }
    }

    /** Applies the current retention setting to every clan file. */
    fun pruneAll(s: Settings, now: Long) {
        synchronized(LOCK) {
            dir.listFiles()?.forEach { f ->
                if (f.name.endsWith(".jsonl")) maybeCompact(f, s, now, force = true)
            }
        }
    }

    fun lastWarFetch(clanTag: String): Long = prefs.getLong("warFetch_" + cleanName(clanTag), 0L)

    fun setLastWarFetch(clanTag: String, time: Long) {
        prefs.edit().putLong("warFetch_" + cleanName(clanTag), time).apply()
    }

    fun historySizeBytes(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0L

    private companion object {
        val LOCK = Any()
        const val MAX_SNAPSHOTS = 6000
    }
}
