package com.example.clashapp

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

data class Settings(
    val startOn: Int = 0,                 // 0 = starred clan, 1 = starred player
    val bgEnabled: Boolean = false,
    val bgIntervalMinutes: Int = 720,     // 10 min ... 24 h
    val bgWifiOnly: Boolean = true,
    val saveTrophies: Boolean = true,
    val saveDonations: Boolean = true,
    val saveWar: Boolean = true,
    val saveClanStats: Boolean = true,
    val retentionDays: Int = 90,          // 0 = keep forever
    val theme: Int = 0,                   // index into AppThemes
    val mergeAfterDays: Int = 7,          // older than this: one snapshot per day
    val schedWar: Boolean = true,         // save just before the war week ends (Monday 10:00 UTC)
    val schedDonation: Boolean = true,    // save just before donations reset (Sunday midnight GMT)
    val schedLeadMin: Int = 10,           // how many minutes before the moment
    val schedNotify: Boolean = false      // wake up on time and show a short "updating" notification
)

data class Star(val tag: String, val name: String, val isClan: Boolean)

data class Snapshot(
    val time: Long,
    val clanName: String,
    val clanScore: Int? = null,
    val warTrophies: Int? = null,
    val memberCount: Int? = null,
    val members: List<SnapMember>? = null,
    val weeksCounted: Int? = null,
    val keep: Boolean? = null,            // manual and scheduled saves: never merged
    val note: String? = null,             // e.g. "Manual", "Donation reset"
    val merged: Int? = null               // how many snapshots were merged into this one
)

data class SnapMember(
    val tag: String,
    val name: String,
    val trophies: Int? = null,
    val donations: Int? = null,
    val received: Int? = null,
    val warFame: Int? = null,
    val warDecks: Int? = null,
    val gainD: Int? = null,               // donated in the merged span (reset aware)
    val gainR: Int? = null,               // received in the merged span
    val weekFame: Int? = null,            // fame in the running war week (scheduled war-end saves)
    val weekDecks: Int? = null
)

data class StorageInfo(val clanBytes: Long, val totalBytes: Long)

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
            theme = prefs.getInt("theme", d.theme),
            mergeAfterDays = prefs.getInt("mergeAfterDays", d.mergeAfterDays),
            schedWar = prefs.getBoolean("schedWar", d.schedWar),
            schedDonation = prefs.getBoolean("schedDonation", d.schedDonation),
            schedLeadMin = prefs.getInt("schedLeadMin", d.schedLeadMin),
            schedNotify = prefs.getBoolean("schedNotify", d.schedNotify)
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
            .putInt("mergeAfterDays", s.mergeAfterDays)
            .putBoolean("schedWar", s.schedWar)
            .putBoolean("schedDonation", s.schedDonation)
            .putInt("schedLeadMin", s.schedLeadMin)
            .putBoolean("schedNotify", s.schedNotify)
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
    // Per clan two files:
    //  <TAG>.jsonl    - the recent part (last ~24 h), one JSON snapshot per line, new saves are appended
    //  <TAG>.arch.gz  - everything older, compacted and gzip-compressed
    // Compaction (once a day, or when asked) merges snapshots, see compactSnapshots().

    private fun nameOf(tag: String) = tag.uppercase().replace(Regex("[^A-Z0-9]"), "")
    private fun tailFile(name: String) = File(dir, "$name.jsonl")
    private fun archFile(name: String) = File(dir, "$name.arch.gz")
    private fun legacyFile(name: String) = File(dir, "$name.json")

    private fun parseLine(line: String): Snapshot? {
        if (line.isBlank()) return null
        return try {
            gson.fromJson(line, Snapshot::class.java)
        } catch (e: Exception) {
            null
        }
    }

    private fun readPlain(f: File): List<Snapshot> {
        if (!f.exists()) return emptyList()
        return try {
            f.useLines { seq -> seq.mapNotNull { parseLine(it) }.toList() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun readArchive(f: File): List<Snapshot> {
        if (!f.exists()) return emptyList()
        return try {
            GZIPInputStream(FileInputStream(f)).bufferedReader().useLines { seq ->
                seq.mapNotNull { parseLine(it) }.toList()
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun swap(tmp: File, f: File) {
        if (!tmp.renameTo(f)) {
            f.delete()
            tmp.renameTo(f)
        }
    }

    private fun writePlain(f: File, list: List<Snapshot>) {
        if (list.isEmpty()) { f.delete(); return }
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(list.joinToString("") { gson.toJson(it) + "\n" })
        swap(tmp, f)
    }

    private fun writeGz(f: File, list: List<Snapshot>) {
        if (list.isEmpty()) { f.delete(); return }
        val tmp = File(f.parentFile, f.name + ".tmp")
        GZIPOutputStream(FileOutputStream(tmp)).bufferedWriter().use { w ->
            for (s in list) {
                w.write(gson.toJson(s))
                w.newLine()
            }
        }
        swap(tmp, f)
    }

    /** Converts the oldest single-array .json format to the line format. */
    private fun migrateLegacy(name: String) {
        val legacy = legacyFile(name)
        if (!legacy.exists()) return
        try {
            val type = object : TypeToken<List<Snapshot>>() {}.type
            val old = gson.fromJson<List<Snapshot>>(legacy.readText(), type).orEmpty()
            if (old.isNotEmpty()) {
                tailFile(name).appendText(old.joinToString("") { gson.toJson(it) + "\n" })
            }
        } catch (e: Exception) {
            // ignore unreadable legacy data
        }
        legacy.delete()
    }

    private fun readAll(name: String): List<Snapshot> {
        migrateLegacy(name)
        return (readArchive(archFile(name)) + readPlain(tailFile(name)))
            .distinctBy { it.time }
            .sortedBy { it.time }
    }

    /** Newer than 24 h goes to the plain file, the rest to the compressed archive. */
    private fun writeSplit(name: String, list: List<Snapshot>, now: Long) {
        val cut = now - 86_400_000L
        writeGz(archFile(name), list.filter { it.time < cut })   // archive first: a crash only leaves duplicates
        writePlain(tailFile(name), list.filter { it.time >= cut })
    }

    private fun maybeCompact(name: String, s: Settings, now: Long, force: Boolean) {
        val key = "compact_$name"
        val last = prefs.getLong(key, 0L)
        if (!force && now - last < 86_400_000L && tailFile(name).length() < 4_000_000L) return
        writeSplit(name, compactSnapshots(readAll(name), s, now), now)
        prefs.edit().putLong(key, now).apply()
    }

    fun loadSnapshots(clanTag: String): List<Snapshot> =
        synchronized(LOCK) { readAll(nameOf(clanTag)) }

    /** Newest snapshot only (cheap: reads the end of the recent file). */
    fun lastSnapshot(clanTag: String): Snapshot? =
        synchronized(LOCK) {
            val name = nameOf(clanTag)
            migrateLegacy(name)
            val tail = tailFile(name)
            val fromTail = if (tail.exists()) {
                try {
                    tail.useLines { seq -> seq.lastOrNull { it.isNotBlank() } }?.let { parseLine(it) }
                } catch (e: Exception) {
                    null
                }
            } else null
            fromTail ?: readArchive(archFile(name)).lastOrNull()
        }

    fun addSnapshot(clanTag: String, snap: Snapshot, s: Settings) {
        synchronized(LOCK) {
            val name = nameOf(clanTag)
            migrateLegacy(name)
            tailFile(name).appendText(gson.toJson(snap) + "\n")
            maybeCompact(name, s, snap.time, force = false)
        }
    }

    fun deleteSnapshot(clanTag: String, time: Long) {
        synchronized(LOCK) {
            val name = nameOf(clanTag)
            writeSplit(name, readAll(name).filter { it.time != time }, System.currentTimeMillis())
        }
    }

    fun clearHistory(clanTag: String) {
        synchronized(LOCK) {
            val name = nameOf(clanTag)
            tailFile(name).delete()
            archFile(name).delete()
            legacyFile(name).delete()
        }
    }

    fun clearAllHistory() {
        synchronized(LOCK) { dir.listFiles()?.forEach { it.delete() } }
    }

    /** (snapshots now, snapshots after merging) without changing anything. */
    fun compactPreview(clanTag: String, s: Settings, now: Long): Pair<Int, Int> =
        synchronized(LOCK) {
            val all = readAll(nameOf(clanTag))
            all.size to compactSnapshots(all, s, now).size
        }

    /** Merges old snapshots now. Returns (before, after). */
    fun compactNow(clanTag: String, s: Settings, now: Long): Pair<Int, Int> =
        synchronized(LOCK) {
            val name = nameOf(clanTag)
            val all = readAll(name)
            val out = compactSnapshots(all, s, now)
            writeSplit(name, out, now)
            prefs.edit().putLong("compact_$name", now).apply()
            all.size to out.size
        }

    private fun allNames(): List<String> =
        dir.listFiles().orEmpty()
            .map { it.name }
            .filter { it.endsWith(".jsonl") || it.endsWith(".arch.gz") || it.endsWith(".json") }
            .map { it.substringBefore('.') }
            .distinct()

    /** Applies only the retention setting (drops what is older than the chosen number of days). */
    fun pruneAll(s: Settings, now: Long) {
        synchronized(LOCK) {
            val cutoff = if (s.retentionDays > 0) now - s.retentionDays * 86_400_000L else Long.MIN_VALUE
            for (name in allNames()) {
                writeSplit(name, readAll(name).filter { it.time >= cutoff }, now)
            }
        }
    }

    fun historySizeBytes(clanTag: String): Long {
        val name = nameOf(clanTag)
        return tailFile(name).length() + archFile(name).length() + legacyFile(name).length()
    }

    fun historyTotalBytes(): Long = dir.listFiles().orEmpty().sumOf { it.length() }

    fun exportJson(clanTag: String): String =
        synchronized(LOCK) { gson.toJson(readAll(nameOf(clanTag))) }

    /** The planned moment of the scheduled save that was completed last (so it is not saved twice). */
    fun scheduledDone(event: String): Long = prefs.getLong("schedDone_$event", 0L)

    fun setScheduledDone(event: String, target: Long) {
        prefs.edit().putLong("schedDone_$event", target).apply()
    }

    fun lastWarFetch(clanTag: String): Long = prefs.getLong("warFetch_" + nameOf(clanTag), 0L)

    fun setLastWarFetch(clanTag: String, time: Long) {
        prefs.edit().putLong("warFetch_" + nameOf(clanTag), time).apply()
    }

    private companion object {
        val LOCK = Any()
    }
}
