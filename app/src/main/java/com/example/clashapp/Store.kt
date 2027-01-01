package com.example.clashapp

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

private data class SettingsRecoveryCopy(
    val schemaVersion: Int,
    val savedAt: Long,
    val payload: String,
    val checksum: String
)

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
    val theme: Int = 1,                   // Light is the default for new installations
    val mergeAfterDays: Int = 7,          // older than this: one snapshot per day
    val schedWar: Boolean = true,         // save just before the war week ends (Monday 10:00 UTC)
    val schedDonation: Boolean = true,    // save just before donations reset (Sunday midnight GMT)
    val schedLeadMin: Int = 10,           // how many minutes before the moment
    val schedNotify: Boolean = false,     // wake up on time and show a short "updating" notification
    val savePlayers: Boolean = true,      // background / scheduled saves also save starred players
    // what a profile snapshot contains
    val psRecords: Boolean = true,        // trophies, wins, losses, 3-crown wins, stars, arena ...
    val psBattles: Boolean = true,        // recent battles: only win/loss and trophy change
    val psDonations: Boolean = true,
    val psClan: Boolean = true,           // clan, role, years played
    val psDeck: Boolean = true,           // names of the 8 cards (no levels)
    val psWar: Boolean = true             // war fame and decks from the clan's war log
)

data class Star(val tag: String, val name: String, val isClan: Boolean)
data class RecentProfile(val tag: String, val name: String, val isClan: Boolean)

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

/** One identifiable history section in a portable backup. */
data class ClanHistoryBackup(val clan_tag: String, val snapshots: List<Snapshot>, val weekly_snapshots: List<Snapshot>? = null)
data class PlayerHistoryBackup(val player_tag: String, val snapshots: List<ProfileSnapshot>, val weekly_snapshots: List<ProfileSnapshot>? = null)
data class BackupCounts(val clans: Int, val players: Int, val clan_snapshots: Int, val player_snapshots: Int)
private data class BackupPayload(
    val format: String = "statsapp-backup",
    val version: Int = 2,
    val exported_at: String,
    val counts: BackupCounts,
    val clan_histories: List<ClanHistoryBackup>,
    val player_histories: List<PlayerHistoryBackup>
)
private data class CompleteBackup(val payload: BackupPayload, val sha256: String)
data class BackupSummary(val clanCount: Int, val playerCount: Int, val clanSnapshots: Int, val playerSnapshots: Int, val bytes: Long)

/** One battle, reduced to what is worth keeping: when, win/loss/draw and the trophy change. */
data class BattleResult(val time: Long, val outcome: Int, val trophyChange: Int?)   // outcome: 1 win, -1 loss, 0 draw

/** A saved look at one player's profile. Every part can be switched off in the save options. */
data class ProfileSnapshot(
    val time: Long,
    val name: String,
    // records
    val expLevel: Int? = null,
    val trophies: Int? = null,
    val bestTrophies: Int? = null,
    val wins: Int? = null,
    val losses: Int? = null,
    val battleCount: Int? = null,
    val threeCrownWins: Int? = null,
    val challengeMaxWins: Int? = null,
    val warDayWins: Int? = null,
    val starPoints: Int? = null,
    val arena: String? = null,
    // donations
    val donations: Int? = null,
    val donationsReceived: Int? = null,
    val totalDonations: Int? = null,
    // clan
    val role: String? = null,
    val clanTag: String? = null,
    val clanName: String? = null,
    val yearsPlayed: Int? = null,
    // deck (card names only)
    val deck: List<String>? = null,
    // war (last 5 wars)
    val warFame: Int? = null,
    val warDecks: Int? = null,
    // results of battles played since the previous saved snapshot
    val battles: List<BattleResult>? = null,
    val keep: Boolean? = null,
    val note: String? = null,
    val merged: Int? = null
)

class Store(context: Context) {
    private val ctx = context.applicationContext
    private val prefs = ctx.getSharedPreferences("clash_prefs", Context.MODE_PRIVATE)
    // Kept separate from clash_prefs so settings recovery can never roll back stars or app state.
    private val settingsRecovery = ctx.getSharedPreferences("settings_recovery", Context.MODE_PRIVATE)
    private val gson = Gson()

    companion object {
        private const val SETTINGS_SCHEMA_VERSION = 1
        private const val RECOVERY_COPY_A = "copy_a"
        private const val RECOVERY_COPY_B = "copy_b"
        private val LOCK = Any()
    }
    private val dir = File(ctx.filesDir, "history").apply { mkdirs() }

    // ---------------- settings ----------------
    private fun settingInt(key: String, default: Int): Int =
        try { prefs.getInt(key, default) } catch (_: ClassCastException) { default }

    private fun settingBoolean(key: String, default: Boolean): Boolean =
        try { prefs.getBoolean(key, default) } catch (_: ClassCastException) { default }

    private fun recoveryString(key: String): String? =
        try { settingsRecovery.getString(key, null) } catch (_: ClassCastException) { null }

    private fun recoveryInt(key: String, default: Int): Int =
        try { settingsRecovery.getInt(key, default) } catch (_: ClassCastException) { default }

    private fun settingsChecksum(schema: Int, payload: String): String {
        val bytes = "$schema:$payload".toByteArray(Charsets.UTF_8)
        return MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
    }

    private fun encodeRecoveryCopy(settings: Settings): String {
        val payload = gson.toJson(settings)
        return gson.toJson(
            SettingsRecoveryCopy(
                schemaVersion = SETTINGS_SCHEMA_VERSION,
                savedAt = System.currentTimeMillis(),
                payload = payload,
                checksum = settingsChecksum(SETTINGS_SCHEMA_VERSION, payload)
            )
        )
    }

    private fun decodeRecoveryCopy(raw: String?): SettingsRecoveryCopy? {
        if (raw.isNullOrBlank()) return null
        return try {
            val copy = gson.fromJson(raw, SettingsRecoveryCopy::class.java) ?: return null
            if (copy.schemaVersion !in 1..SETTINGS_SCHEMA_VERSION) return null
            if (copy.checksum != settingsChecksum(copy.schemaVersion, copy.payload)) return null
            val value = gson.fromJson(copy.payload, Settings::class.java) ?: return null
            if (!isValidSettings(value)) return null
            copy
        } catch (_: Exception) {
            null
        }
    }

    private fun isValidSettings(s: Settings): Boolean =
        s.startOn in 0..1 &&
            s.bgIntervalMinutes in setOf(10, 30, 60, 180, 360, 720, 1440) &&
            s.retentionDays in 0..36500 &&
            s.theme in AppThemes.indices &&
            s.mergeAfterDays in 0..36500 &&
            s.schedLeadMin in setOf(5, 10, 20, 30)

    private fun saveRecoveryCopy(s: Settings): Boolean {
        if (!isValidSettings(s)) return false
        val a = decodeRecoveryCopy(recoveryString(RECOVERY_COPY_A))
        val b = decodeRecoveryCopy(recoveryString(RECOVERY_COPY_B))
        val target = when {
            a == null -> RECOVERY_COPY_A
            b == null -> RECOVERY_COPY_B
            a.savedAt <= b.savedAt -> RECOVERY_COPY_A
            else -> RECOVERY_COPY_B
        }
        return settingsRecovery.edit()
            .putString(target, encodeRecoveryCopy(s))
            .putInt("schema_version", SETTINGS_SCHEMA_VERSION)
            .commit()
    }

    private fun latestRecoverySettings(): Settings? {
        val copies = listOf(
            decodeRecoveryCopy(recoveryString(RECOVERY_COPY_A)),
            decodeRecoveryCopy(recoveryString(RECOVERY_COPY_B))
        ).filterNotNull().sortedByDescending { it.savedAt }
        for (copy in copies) {
            try {
                val migrated = migrateSettings(copy.schemaVersion, gson.fromJson(copy.payload, Settings::class.java))
                if (isValidSettings(migrated)) return migrated
            } catch (_: Exception) {
                // Try the next older valid recovery copy.
            }
        }
        return null
    }

    /**
     * Settings schema is independent of the app version. Existing installations are
     * treated as schema 1; future schema changes add an explicit step here.
     */
    private fun migrateSettings(fromVersion: Int, original: Settings): Settings {
        var version = fromVersion
        var value = original
        while (version < SETTINGS_SCHEMA_VERSION) {
            value = when (version) {
                0 -> value // Baseline migration: preserve all legacy setting values.
                else -> throw IllegalStateException("Unsupported settings schema")
            }
            version++
        }
        if (version != SETTINGS_SCHEMA_VERSION) throw IllegalStateException("Unsupported settings schema")
        return value
    }

    private fun hasInvalidStoredSettings(): Boolean {
        val expectedInts = listOf(
            "startOn", "bgIntervalMinutes", "retentionDays", "theme", "mergeAfterDays", "schedLeadMin"
        )
        for (key in expectedInts) {
            if (!prefs.contains(key)) continue
            val value = try { prefs.getInt(key, 0) } catch (_: ClassCastException) { return true }
            val valid = when (key) {
                "startOn" -> value in 0..1
                "bgIntervalMinutes" -> value in setOf(10, 30, 60, 180, 360, 720, 1440)
                "retentionDays", "mergeAfterDays" -> value in 0..36500
                "theme" -> value in 0..7
                "schedLeadMin" -> value in setOf(5, 10, 20, 30)
                else -> true
            }
            if (!valid) return true
        }
        val booleanKeys = listOf(
            "bgEnabled", "bgWifiOnly", "saveTrophies", "saveDonations", "saveWar",
            "saveClanStats", "schedWar", "schedDonation", "schedNotify", "savePlayers",
            "psRecords", "psBattles", "psDonations", "psClan", "psDeck", "psWar"
        )
        for (key in booleanKeys) {
            if (prefs.contains(key)) {
                try { prefs.getBoolean(key, false) } catch (_: ClassCastException) { return true }
            }
        }
        return false
    }

    private fun readSettingsFromPrefs(): Settings {
        val d = Settings()
        return Settings(
            startOn = settingInt("startOn", d.startOn).coerceIn(0, 1),
            bgEnabled = settingBoolean("bgEnabled", d.bgEnabled),
            bgIntervalMinutes = settingInt("bgIntervalMinutes", d.bgIntervalMinutes)
                .takeIf { it in setOf(10, 30, 60, 180, 360, 720, 1440) } ?: d.bgIntervalMinutes,
            bgWifiOnly = settingBoolean("bgWifiOnly", d.bgWifiOnly),
            saveTrophies = settingBoolean("saveTrophies", d.saveTrophies),
            saveDonations = settingBoolean("saveDonations", d.saveDonations),
            saveWar = settingBoolean("saveWar", d.saveWar),
            saveClanStats = settingBoolean("saveClanStats", d.saveClanStats),
            retentionDays = settingInt("retentionDays", d.retentionDays).coerceIn(0, 36500),
            theme = when (settingInt("theme", d.theme)) {
                0 -> 0 // Keep Classic selected by existing users.
                1 -> 1 // Keep Light selected by existing users.
                else -> 2 // Map all older colour themes to the new Dark theme.
            },
            mergeAfterDays = settingInt("mergeAfterDays", d.mergeAfterDays).coerceIn(0, 36500),
            schedWar = settingBoolean("schedWar", d.schedWar),
            schedDonation = settingBoolean("schedDonation", d.schedDonation),
            schedLeadMin = settingInt("schedLeadMin", d.schedLeadMin)
                .takeIf { it in setOf(5, 10, 20, 30) } ?: d.schedLeadMin,
            schedNotify = settingBoolean("schedNotify", d.schedNotify),
            savePlayers = settingBoolean("savePlayers", d.savePlayers),
            psRecords = settingBoolean("psRecords", d.psRecords),
            psBattles = settingBoolean("psBattles", d.psBattles),
            psDonations = settingBoolean("psDonations", d.psDonations),
            psClan = settingBoolean("psClan", d.psClan),
            psDeck = settingBoolean("psDeck", d.psDeck),
            psWar = settingBoolean("psWar", d.psWar)
        )
    }

    private fun writeSettingsToPrefs(s: Settings): Boolean =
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
            .putBoolean("savePlayers", s.savePlayers)
            .putBoolean("psRecords", s.psRecords)
            .putBoolean("psBattles", s.psBattles)
            .putBoolean("psDonations", s.psDonations)
            .putBoolean("psClan", s.psClan)
            .putBoolean("psDeck", s.psDeck)
            .putBoolean("psWar", s.psWar)
            .commit()

    fun loadSettings(): Settings {
        val schema = recoveryInt("schema_version", SETTINGS_SCHEMA_VERSION)
        val current = readSettingsFromPrefs()
        val hasRecovery = decodeRecoveryCopy(recoveryString(RECOVERY_COPY_A)) != null ||
            decodeRecoveryCopy(recoveryString(RECOVERY_COPY_B)) != null
        if (hasInvalidStoredSettings()) {
            val recovered = latestRecoverySettings()
            if (recovered != null && writeSettingsToPrefs(recovered)) {
                saveRecoveryCopy(recovered)
                return recovered
            }
        }
        val migrated = try {
            migrateSettings(schema, current)
        } catch (_: Exception) {
            latestRecoverySettings() ?: Settings()
        }
        // Seed recovery storage once for existing installations. Do not refresh it on
        // every launch: doing so would gradually erase the useful pre-change copies.
        if (!hasRecovery) saveRecoveryCopy(migrated)
        if (schema != SETTINGS_SCHEMA_VERSION) {
            settingsRecovery.edit().putInt("schema_version", SETTINGS_SCHEMA_VERSION).commit()
            writeSettingsToPrefs(migrated)
            saveRecoveryCopy(migrated)
        }
        return migrated
    }

    fun saveSettings(s: Settings): Boolean {
        if (!isValidSettings(s)) return false
        // Preserve the last readable state before replacing the live preferences.
        val previous = loadSettings()
        if (!saveRecoveryCopy(previous)) return false
        if (!writeSettingsToPrefs(s)) return false
        return saveRecoveryCopy(s)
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

    fun loadRecentProfiles(): List<RecentProfile> {
        val json = prefs.getString("recentProfiles", null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<RecentProfile>>() {}.type
            gson.fromJson<List<RecentProfile>>(json, type) ?: emptyList()
        } catch (_: Exception) { emptyList() }
    }

    fun saveRecentProfiles(list: List<RecentProfile>) {
        prefs.edit().putString("recentProfiles", gson.toJson(list.take(30))).apply()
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
    private fun weeklyFile(name: String) = File(dir, "$name.weekly.jsonl")
    private fun legacyFile(name: String) = File(dir, "$name.json")

    private fun parseLine(line: String): Snapshot? {
        if (line.isBlank()) return null
        return gson.fromJson(line, Snapshot::class.java)
            ?: throw IllegalStateException("Invalid snapshot record")
    }

    private fun readPlain(f: File): List<Snapshot> {
        if (!f.exists()) return emptyList()
        return f.useLines { seq ->
            seq.mapNotNull { line ->
                if (line.isBlank()) null else try {
                    parseLine(line)
                } catch (e: Exception) {
                    throw IllegalStateException("Unreadable history record in ${f.name}", e)
                }
            }.toList()
        }
    }

    private fun readArchive(f: File): List<Snapshot> {
        if (!f.exists()) return emptyList()
        return try {
            GZIPInputStream(FileInputStream(f)).bufferedReader().useLines { seq ->
                seq.mapNotNull { line ->
                    if (line.isBlank()) null else try {
                        parseLine(line)
                    } catch (e: Exception) {
                        throw IllegalStateException("Unreadable archived history record in ${f.name}", e)
                    }
                }.toList()
            }
        } catch (e: Exception) {
            throw IllegalStateException("Could not read history archive ${f.name}", e)
        }
    }

    /**
     * Replace a file without deleting the last known-good copy first.
     * The backup is retained if a replacement cannot be completed.
     */
    private fun swap(tmp: File, f: File) {
        // Never delete an older recovery copy just to make room for this replacement.
        var backup = File(f.parentFile, f.name + ".bak." + System.currentTimeMillis())
        var suffix = 1
        while (backup.exists()) {
            backup = File(f.parentFile, f.name + ".bak." + System.currentTimeMillis() + ".$suffix")
            suffix++
        }
        if (f.exists() && !f.renameTo(backup)) {
            throw IllegalStateException("Could not protect existing history file ${f.name}")
        }
        if (!tmp.renameTo(f)) {
            if (backup.exists() && !backup.renameTo(f)) {
                throw IllegalStateException("Replacement failed and previous history could not be restored: ${f.name}")
            }
            throw IllegalStateException("Could not install replacement history file ${f.name}")
        }
        // A successful replacement is complete; if cleanup fails, keep the dated recovery copy.
        if (backup.exists()) backup.delete()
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

    private fun isWeeklyRecord(note: String?): Boolean =
        note?.startsWith("Donation reset") == true || note?.startsWith("War week end") == true

    private fun readWeekly(name: String): List<Snapshot> =
        readPlain(weeklyFile(name)).distinctBy { it.time }.sortedBy { it.time }

    private fun writeWeekly(name: String, records: List<Snapshot>) {
        val expected = records.distinctBy { it.time }.sortedBy { it.time }
        writePlain(weeklyFile(name), expected)
        val actual = readPlain(weeklyFile(name))
        if (actual.map { it.time }.toSet() != expected.map { it.time }.toSet()) {
            throw IllegalStateException("Weekly history verification failed for $name")
        }
    }

    /** Migrates legacy clan files and moves scheduled records into permanent weekly storage. */
    private fun migrateLegacy(name: String) {
        val legacy = legacyFile(name)
        if (prefs.getBoolean("weekly_migration_v2_$name", false) && !legacy.exists()) return
        val archived = readArchive(archFile(name))
        val recent = readPlain(tailFile(name))
        val legacyRecords = if (legacy.exists()) {
            val type = object : TypeToken<List<Snapshot>>() {}.type
            try { gson.fromJson<List<Snapshot>>(legacy.readText(), type)
                ?: throw IllegalStateException("Legacy history is empty or invalid: ${legacy.name}") }
            catch (e: Exception) { throw IllegalStateException("Could not migrate legacy history ${legacy.name}; original file was preserved", e) }
        } else emptyList()
        if (legacyRecords.any { it.time <= 0L || it.clanName.isBlank() }) {
            throw IllegalStateException("Legacy history contains invalid records: ${legacy.name}; original file was preserved")
        }
        val all = (archived + recent + legacyRecords).distinctBy { it.time }.sortedBy { it.time }
        val weekly = (readWeekly(name) + all.filter { isWeeklyRecord(it.note) }).distinctBy { it.time }.sortedBy { it.time }
        val regular = all.filterNot { isWeeklyRecord(it.note) }
        if (weekly.isNotEmpty()) writeWeekly(name, weekly)
        if (legacy.exists() || all.any { isWeeklyRecord(it.note) }) {
            writeSplit(name, regular, System.currentTimeMillis())
            val verified = (readArchive(archFile(name)) + readPlain(tailFile(name))).distinctBy { it.time }
            if (verified.map { it.time }.toSet() != regular.map { it.time }.toSet()) {
                throw IllegalStateException("History migration verification failed for $name; legacy source was preserved")
            }
        }
        if (legacy.exists() && !legacy.delete() && legacy.exists()) {
            throw IllegalStateException("Migrated history but could not remove legacy file ${legacy.name}")
        }
        if (!prefs.edit().putBoolean("weekly_migration_v2_$name", true).commit()) {
            throw IllegalStateException("Could not record completion of history migration for $name")
        }
    }

    /** Player counterpart: recover p_TAG.json as well as current line/archive files. */
    private fun migrateLegacyProfile(name: String) {
        val legacy = legacyFile(name)
        if (prefs.getBoolean("weekly_migration_v2_$name", false) && !legacy.exists()) return
        val archived = readArchiveAs(archFile(name), ProfileSnapshot::class.java)
        val recent = readPlainAs(tailFile(name), ProfileSnapshot::class.java)
        val legacyRecords = if (legacy.exists()) {
            val type = object : TypeToken<List<ProfileSnapshot>>() {}.type
            try { gson.fromJson<List<ProfileSnapshot>>(legacy.readText(), type)
                ?: throw IllegalStateException("Legacy player history is empty or invalid: ${legacy.name}") }
            catch (e: Exception) { throw IllegalStateException("Could not migrate legacy player history ${legacy.name}; original file was preserved", e) }
        } else emptyList()
        if (legacyRecords.any { it.time <= 0L || it.name.isBlank() }) {
            throw IllegalStateException("Legacy player history contains invalid records: ${legacy.name}; original file was preserved")
        }
        val all = (archived + recent + legacyRecords).distinctBy { it.time }.sortedBy { it.time }
        val existingWeekly = readPlainAs(weeklyFile(name), ProfileSnapshot::class.java)
        val weekly = (existingWeekly + all.filter { isWeeklyRecord(it.note) }).distinctBy { it.time }.sortedBy { it.time }
        val regular = all.filterNot { isWeeklyRecord(it.note) }
        if (weekly.isNotEmpty()) {
            writePlainAny(weeklyFile(name), weekly)
            val verified = readPlainAs(weeklyFile(name), ProfileSnapshot::class.java)
            if (verified.map { it.time }.toSet() != weekly.map { it.time }.toSet()) {
                throw IllegalStateException("Weekly player history verification failed for $name")
            }
        }
        if (legacy.exists() || all.any { isWeeklyRecord(it.note) }) {
            writeProfiles(name, regular, System.currentTimeMillis())
            val verified = (readArchiveAs(archFile(name), ProfileSnapshot::class.java) +
                readPlainAs(tailFile(name), ProfileSnapshot::class.java)).distinctBy { it.time }
            if (verified.map { it.time }.toSet() != regular.map { it.time }.toSet()) {
                throw IllegalStateException("Player history migration verification failed for $name; legacy source was preserved")
            }
        }
        if (legacy.exists() && !legacy.delete() && legacy.exists()) {
            throw IllegalStateException("Migrated player history but could not remove legacy file ${legacy.name}")
        }
        if (!prefs.edit().putBoolean("weekly_migration_v2_$name", true).commit()) {
            throw IllegalStateException("Could not record completion of player history migration for $name")
        }
    }

    private fun readAll(name: String): List<Snapshot> {
        migrateLegacy(name)
        return (readArchive(archFile(name)) + readPlain(tailFile(name)))
            .filterNot { isWeeklyRecord(it.note) }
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
                tail.useLines { seq -> seq.lastOrNull { it.isNotBlank() } }?.let { line ->
                    try { parseLine(line) } catch (e: Exception) {
                        throw IllegalStateException("Could not read newest history record in ${tail.name}", e)
                    }
                }
            } else null
            fromTail ?: readArchive(archFile(name)).lastOrNull()
        }

    fun addSnapshot(clanTag: String, snap: Snapshot, s: Settings) {
        synchronized(LOCK) {
            val name = nameOf(clanTag)
            migrateLegacy(name)
            if (isWeeklyRecord(snap.note)) writeWeekly(name, readWeekly(name) + snap)
            else {
                tailFile(name).appendText(gson.toJson(snap) + "\n")
                maybeCompact(name, s, snap.time, force = false)
            }
        }
    }

    fun loadWeeklySnapshots(clanTag: String): List<Snapshot> = synchronized(LOCK) {
        val name = nameOf(clanTag); migrateLegacy(name); readWeekly(name)
    }

    fun deleteWeeklySnapshot(clanTag: String, time: Long) = synchronized(LOCK) {
        val name = nameOf(clanTag); writeWeekly(name, readWeekly(name).filterNot { it.time == time })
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
            weeklyFile(name).delete()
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

    private fun clanNames(): List<String> = allNames().filter { !it.startsWith("p_") }
    private fun playerNames(): List<String> = allNames().filter { it.startsWith("p_") }

    /** Applies only the retention setting (drops what is older than the chosen number of days). */
    fun pruneAll(s: Settings, now: Long) {
        synchronized(LOCK) {
            val cutoff = if (s.retentionDays > 0) now - s.retentionDays * 86_400_000L else Long.MIN_VALUE
            for (name in clanNames()) {
                writeSplit(name, readAll(name).filter { it.time >= cutoff }, now)
            }
            for (name in playerNames()) {
                writeProfiles(name, readProfiles(name).filter { it.time >= cutoff }, now)
            }
        }
    }

    fun historySizeBytes(clanTag: String): Long {
        val name = nameOf(clanTag)
        return tailFile(name).length() + archFile(name).length() + legacyFile(name).length() + weeklyFile(name).length()
    }

    fun historyTotalBytes(): Long = dir.listFiles().orEmpty().sumOf { it.length() }

    fun exportJson(clanTag: String): String =
        synchronized(LOCK) { val name = nameOf(clanTag); gson.toJson(readAll(name) + readWeekly(name)) }

    /** Builds a portable backup of every saved history without migrating or rewriting source files. */
    fun createAllHistoryBackup(): Pair<String, BackupSummary> = synchronized(LOCK) {
        fun <T> strictLines(file: File, parser: (String) -> T?): List<T> {
            if (!file.exists()) return emptyList()
            val result = ArrayList<T>()
            file.useLines { lines -> lines.forEach { line ->
                if (line.isNotBlank()) result += (parser(line) ?: throw IllegalStateException("Unreadable history file: ${file.name}"))
            } }
            return result
        }
        fun strictClan(name: String): List<Snapshot> {
            val archived = if (archFile(name).exists()) GZIPInputStream(FileInputStream(archFile(name))).bufferedReader().useLines { lines ->
                lines.filter { it.isNotBlank() }.map { gson.fromJson(it, Snapshot::class.java) ?: throw IllegalStateException("Invalid archive: $name") }.toList()
            } else emptyList()
            val recent = strictLines(tailFile(name)) { gson.fromJson(it, Snapshot::class.java) }
            val legacy = if (legacyFile(name).exists()) {
                val type = object : TypeToken<List<Snapshot>>() {}.type
                gson.fromJson<List<Snapshot>>(legacyFile(name).readText(), type) ?: throw IllegalStateException("Invalid legacy history: $name")
            } else emptyList()
            return (archived + recent + legacy).distinctBy { it.time }.sortedBy { it.time }
        }
        fun strictPlayer(name: String): List<ProfileSnapshot> {
            val archived = if (archFile(name).exists()) GZIPInputStream(FileInputStream(archFile(name))).bufferedReader().useLines { lines ->
                lines.filter { it.isNotBlank() }.map { gson.fromJson(it, ProfileSnapshot::class.java) ?: throw IllegalStateException("Invalid player archive: $name") }.toList()
            } else emptyList()
            val recent = strictLines(tailFile(name)) { gson.fromJson(it, ProfileSnapshot::class.java) }
            val legacy = if (legacyFile(name).exists()) {
                val type = object : TypeToken<List<ProfileSnapshot>>() {}.type
                gson.fromJson<List<ProfileSnapshot>>(legacyFile(name).readText(), type) ?: throw IllegalStateException("Invalid legacy player history: $name")
            } else emptyList()
            return (archived + recent + legacy).distinctBy { it.time }.sortedBy { it.time }
        }
        val names = allNames()
        val clans = names.filterNot { it.startsWith("p_") }.map { name ->
            val all = strictClan(name)
            val weekly = (readWeekly(name) + all.filter { isWeeklyRecord(it.note) }).distinctBy { it.time }.sortedBy { it.time }
            ClanHistoryBackup("#" + name, all.filterNot { isWeeklyRecord(it.note) }, weekly)
        }.filter { it.snapshots.isNotEmpty() || !it.weekly_snapshots.isNullOrEmpty() }
        val players = names.filter { it.startsWith("p_") }.map { name ->
            val all = strictPlayer(name)
            val weekly = (readPlainAs(weeklyFile(name), ProfileSnapshot::class.java) + all.filter { isWeeklyRecord(it.note) }).distinctBy { it.time }.sortedBy { it.time }
            PlayerHistoryBackup("#" + name.removePrefix("p_"), all.filterNot { isWeeklyRecord(it.note) }, weekly)
        }.filter { it.snapshots.isNotEmpty() || !it.weekly_snapshots.isNullOrEmpty() }
        val counts = BackupCounts(clans.size, players.size, clans.sumOf { it.snapshots.size }, players.sumOf { it.snapshots.size })
        val timestamp = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
        val payload = BackupPayload(exported_at = timestamp, counts = counts, clan_histories = clans, player_histories = players)
        val checksum = MessageDigest.getInstance("SHA-256")
            .digest(gson.toJson(payload).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val json = gson.toJson(CompleteBackup(payload, checksum))
        json to BackupSummary(counts.clans, counts.players, counts.clan_snapshots, counts.player_snapshots, json.toByteArray(Charsets.UTF_8).size.toLong())
    }

    /**
     * Validates and merges a portable backup. Existing records win on timestamp conflicts;
     * the operation is idempotent, so it can safely be repeated after an interrupted restore.
     * Each history is staged through the normal archive/tail replacement path.
     */
    fun restoreAllHistoryBackup(json: String): BackupSummary = synchronized(LOCK) {
        if (json.toByteArray(Charsets.UTF_8).size > 50L * 1024L * 1024L) {
            throw IllegalStateException("Backup is larger than the 50 MB safety limit")
        }
        val backup = try {
            gson.fromJson(json, CompleteBackup::class.java)
                ?: throw IllegalStateException("Backup file is empty")
        } catch (e: Exception) {
            throw IllegalStateException("Backup JSON is invalid", e)
        }
        val payload = backup.payload ?: throw IllegalStateException("Backup payload is missing")
        if (payload.format != "statsapp-backup" || payload.version !in 1..2) {
            throw IllegalStateException("Unsupported backup format or version")
        }
        if (!backup.sha256.matches(Regex("[0-9a-fA-F]{64}"))) {
            throw IllegalStateException("Backup checksum is missing or malformed")
        }
        val actual = MessageDigest.getInstance("SHA-256")
            .digest(gson.toJson(payload).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        if (!actual.equals(backup.sha256, ignoreCase = true)) {
            throw IllegalStateException("Backup checksum does not match; no history was restored")
        }

        val clanHistories = payload.clan_histories ?: throw IllegalStateException("Clan history section is missing")
        val playerHistories = payload.player_histories ?: throw IllegalStateException("Player history section is missing")
        val counts = payload.counts ?: throw IllegalStateException("Backup counts are missing")
        val declared = BackupCounts(
            clanHistories.size,
            playerHistories.size,
            clanHistories.sumOf { it.snapshots?.size ?: 0 },
            playerHistories.sumOf { it.snapshots?.size ?: 0 }
        )
        if (counts != declared) throw IllegalStateException("Backup counts do not match its contents")

        fun validateTag(tag: String, prefix: String): String {
            val clean = nameOf(tag)
            if (clean.isBlank() || clean != tag.removePrefix("#").uppercase()) {
                throw IllegalStateException("Backup contains an invalid history tag: $tag")
            }
            return prefix + clean
        }
        val clanNamesSeen = HashSet<String>()
        val playerNamesSeen = HashSet<String>()
        for (entry in clanHistories) {
            val name = validateTag(entry.clan_tag, "")
            if (!clanNamesSeen.add(name)) throw IllegalStateException("Backup contains duplicate clan tags")
            if (entry.snapshots.isEmpty() && entry.weekly_snapshots.isNullOrEmpty()) throw IllegalStateException("Backup contains an empty clan history")
            if ((entry.snapshots + entry.weekly_snapshots.orEmpty()).any { it.time <= 0L || it.clanName.isBlank() }) {
                throw IllegalStateException("Backup contains an invalid clan snapshot")
            }
            if ((entry.snapshots + entry.weekly_snapshots.orEmpty()).groupBy { it.time }.any { it.value.distinct().size > 1 }) {
                throw IllegalStateException("Backup contains conflicting clan snapshots at the same time")
            }
        }
        for (entry in playerHistories) {
            val name = validateTag(entry.player_tag, "p_")
            if (!playerNamesSeen.add(name)) throw IllegalStateException("Backup contains duplicate player tags")
            if (entry.snapshots.isEmpty() && entry.weekly_snapshots.isNullOrEmpty()) throw IllegalStateException("Backup contains an empty player history")
            if ((entry.snapshots + entry.weekly_snapshots.orEmpty()).any { it.time <= 0L || it.name.isBlank() }) {
                throw IllegalStateException("Backup contains an invalid player snapshot")
            }
            if ((entry.snapshots + entry.weekly_snapshots.orEmpty()).groupBy { it.time }.any { it.value.distinct().size > 1 }) {
                throw IllegalStateException("Backup contains conflicting player snapshots at the same time")
            }
        }

        // All content and checksum checks finish before the first on-device history is touched.
        var totalClanSnapshots = 0
        var totalPlayerSnapshots = 0
        for (entry in clanHistories) {
            val name = validateTag(entry.clan_tag, "")
            val current = readAll(name)
            val importedRegular = entry.snapshots.filterNot { isWeeklyRecord(it.note) }
            val importedWeekly = entry.weekly_snapshots.orEmpty() + entry.snapshots.filter { isWeeklyRecord(it.note) }
            val merged = (current + importedRegular).distinctBy { it.time }.sortedBy { it.time }
            val weekly = (readWeekly(name) + importedWeekly).distinctBy { it.time }.sortedBy { it.time }
            writeSplit(name, merged, System.currentTimeMillis())
            if (weekly.isNotEmpty()) writeWeekly(name, weekly)
            totalClanSnapshots += merged.size + weekly.size
        }
        for (entry in playerHistories) {
            val name = validateTag(entry.player_tag, "p_")
            val current = readProfiles(name)
            val importedRegular = entry.snapshots.filterNot { isWeeklyRecord(it.note) }
            val importedWeekly = entry.weekly_snapshots.orEmpty() + entry.snapshots.filter { isWeeklyRecord(it.note) }
            val merged = (current + importedRegular).distinctBy { it.time }.sortedBy { it.time }
            val weekly = (readPlainAs(weeklyFile(name), ProfileSnapshot::class.java) + importedWeekly).distinctBy { it.time }.sortedBy { it.time }
            writeProfiles(name, merged, System.currentTimeMillis())
            writePlainAny(weeklyFile(name), weekly)
            totalPlayerSnapshots += merged.size + weekly.size
        }
        BackupSummary(
            clanHistories.size,
            playerHistories.size,
            totalClanSnapshots,
            totalPlayerSnapshots,
            json.toByteArray(Charsets.UTF_8).size.toLong()
        )
    }

    /**
     * Restores older individual JSON exports. Their snapshot arrays did not include the
     * clan/player tag, so the user supplies it for this compatibility path.
     */
    fun restoreLegacyHistoryJson(json: String, tag: String): BackupSummary = synchronized(LOCK) {
        if (json.toByteArray(Charsets.UTF_8).size > 50L * 1024L * 1024L) throw IllegalStateException("Backup is larger than the 50 MB safety limit")
        val cleanTag = nameOf(tag)
        if (cleanTag.isBlank() || cleanTag != tag.removePrefix("#").uppercase()) throw IllegalStateException("Enter the exact clan or player tag used for this export")
        val root = try { com.google.gson.JsonParser.parseString(json) } catch (e: Exception) { throw IllegalStateException("Legacy export JSON is invalid", e) }
        if (!root.isJsonArray || root.asJsonArray.size() == 0) throw IllegalStateException("This is not an older individual history export")
        val first = root.asJsonArray[0]
        if (!first.isJsonObject) throw IllegalStateException("Legacy export contains an invalid snapshot")
        val isClan = first.asJsonObject.has("clanName")
        val isPlayer = first.asJsonObject.has("name") && !isClan
        if (!isClan && !isPlayer) throw IllegalStateException("Could not identify this legacy export as clan or player history")
        val now = System.currentTimeMillis()
        if (isClan) {
            val type = object : TypeToken<List<Snapshot>>() {}.type
            val snapshots = try { gson.fromJson<List<Snapshot>>(json, type) } catch (e: Exception) { throw IllegalStateException("Clan export could not be parsed", e) }
                ?: throw IllegalStateException("Clan export is empty")
            if (snapshots.isEmpty() || snapshots.any { it.time <= 0L || it.clanName.isBlank() }) throw IllegalStateException("Clan export contains invalid snapshots")
            if (snapshots.groupBy { it.time }.any { it.value.distinct().size > 1 }) throw IllegalStateException("Clan export contains conflicting snapshots at the same time")
            val merged = (readAll(cleanTag) + snapshots.filterNot { isWeeklyRecord(it.note) }).distinctBy { it.time }.sortedBy { it.time }
            val weekly = (readWeekly(cleanTag) + snapshots.filter { isWeeklyRecord(it.note) }).distinctBy { it.time }.sortedBy { it.time }
            writeSplit(cleanTag, merged, now)
            if (weekly.isNotEmpty()) writeWeekly(cleanTag, weekly)
            BackupSummary(1, 0, merged.size + weekly.size, 0, json.toByteArray(Charsets.UTF_8).size.toLong())
        } else {
            val type = object : TypeToken<List<ProfileSnapshot>>() {}.type
            val snapshots = try { gson.fromJson<List<ProfileSnapshot>>(json, type) } catch (e: Exception) { throw IllegalStateException("Player export could not be parsed", e) }
                ?: throw IllegalStateException("Player export is empty")
            if (snapshots.isEmpty() || snapshots.any { it.time <= 0L || it.name.isBlank() }) throw IllegalStateException("Player export contains invalid snapshots")
            if (snapshots.groupBy { it.time }.any { it.value.distinct().size > 1 }) throw IllegalStateException("Player export contains conflicting snapshots at the same time")
            val name = "p_" + cleanTag
            val merged = (readProfiles(name) + snapshots.filterNot { isWeeklyRecord(it.note) }).distinctBy { it.time }.sortedBy { it.time }
            val weekly = (loadWeeklyProfileSnapshots(cleanTag) + snapshots.filter { isWeeklyRecord(it.note) }).distinctBy { it.time }.sortedBy { it.time }
            writeProfiles(name, merged, now)
            writePlainAny(weeklyFile(name), weekly)
            BackupSummary(0, 1, 0, merged.size + weekly.size, json.toByteArray(Charsets.UTF_8).size.toLong())
        }
    }

    /** The planned moment of the scheduled save that was completed last (so it is not saved twice). */
    fun scheduledDone(event: String): Long = prefs.getLong("schedDone_$event", 0L)

    fun setScheduledDone(event: String, target: Long) {
        prefs.edit().putLong("schedDone_$event", target).apply()
    }

    // ---------------- profile history (same layout, files start with "p_") ----------------

    private fun pName(tag: String) = "p_" + nameOf(tag)

    private fun <T> parseAs(line: String, c: Class<T>): T? {
        if (line.isBlank()) return null
        return gson.fromJson(line, c)
            ?: throw IllegalStateException("Invalid ${c.simpleName} record")
    }

    private fun <T> readPlainAs(f: File, c: Class<T>): List<T> {
        if (!f.exists()) return emptyList()
        return f.useLines { seq ->
            seq.mapNotNull { line ->
                if (line.isBlank()) null else try {
                    parseAs(line, c)
                } catch (e: Exception) {
                    throw IllegalStateException("Unreadable history record in ${f.name}", e)
                }
            }.toList()
        }
    }

    private fun <T> readArchiveAs(f: File, c: Class<T>): List<T> {
        if (!f.exists()) return emptyList()
        return try {
            GZIPInputStream(FileInputStream(f)).bufferedReader().useLines { seq ->
                seq.mapNotNull { line ->
                    if (line.isBlank()) null else try {
                        parseAs(line, c)
                    } catch (e: Exception) {
                        throw IllegalStateException("Unreadable archived record in ${f.name}", e)
                    }
                }.toList()
            }
        } catch (e: Exception) {
            throw IllegalStateException("Could not read history archive ${f.name}", e)
        }
    }

    private fun <T> writePlainAny(f: File, list: List<T>) {
        if (list.isEmpty()) { f.delete(); return }
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(list.joinToString("") { gson.toJson(it) + "\n" })
        swap(tmp, f)
    }

    private fun <T> writeGzAny(f: File, list: List<T>) {
        if (list.isEmpty()) { f.delete(); return }
        val tmp = File(f.parentFile, f.name + ".tmp")
        GZIPOutputStream(FileOutputStream(tmp)).bufferedWriter().use { w ->
            for (item in list) {
                w.write(gson.toJson(item))
                w.newLine()
            }
        }
        swap(tmp, f)
    }

    private fun readProfiles(name: String): List<ProfileSnapshot> {
        migrateLegacyProfile(name)
        return (readArchiveAs(archFile(name), ProfileSnapshot::class.java) +
            readPlainAs(tailFile(name), ProfileSnapshot::class.java))
            .filterNot { isWeeklyRecord(it.note) }
            .distinctBy { it.time }
            .sortedBy { it.time }
    }

    private fun writeProfiles(name: String, list: List<ProfileSnapshot>, now: Long) {
        val cut = now - 86_400_000L
        writeGzAny(archFile(name), list.filter { it.time < cut })
        writePlainAny(tailFile(name), list.filter { it.time >= cut })
    }

    fun loadProfileSnapshots(tag: String): List<ProfileSnapshot> =
        synchronized(LOCK) { readProfiles(pName(tag)) }

    fun lastProfileSnapshot(tag: String): ProfileSnapshot? =
        synchronized(LOCK) { readProfiles(pName(tag)).lastOrNull() }

    fun addProfileSnapshot(tag: String, snap: ProfileSnapshot, s: Settings) {
        synchronized(LOCK) {
            val name = pName(tag)
            migrateLegacyProfile(name)
            if (isWeeklyRecord(snap.note)) {
                val old = readPlainAs(weeklyFile(name), ProfileSnapshot::class.java)
                writePlainAny(weeklyFile(name), old + snap)
            } else {
                tailFile(name).appendText(gson.toJson(snap) + "\n")
                val key = "compact_$name"
                val last = prefs.getLong(key, 0L)
                if (snap.time - last >= 86_400_000L || tailFile(name).length() >= 2_000_000L) {
                    writeProfiles(name, compactProfiles(readProfiles(name), s, snap.time), snap.time)
                    prefs.edit().putLong(key, snap.time).apply()
                }
            }
        }
    }

    fun loadWeeklyProfileSnapshots(tag: String): List<ProfileSnapshot> = synchronized(LOCK) {
        val name = pName(tag); migrateLegacyProfile(name)
        readPlainAs(weeklyFile(name), ProfileSnapshot::class.java).distinctBy { it.time }.sortedBy { it.time }
    }

    fun deleteWeeklyProfileSnapshot(tag: String, time: Long) = synchronized(LOCK) {
        val name = pName(tag)
        val rows = readPlainAs(weeklyFile(name), ProfileSnapshot::class.java).filterNot { it.time == time }
        writePlainAny(weeklyFile(name), rows)
    }

    fun deleteProfileSnapshot(tag: String, time: Long) {
        synchronized(LOCK) {
            val name = pName(tag)
            writeProfiles(name, readProfiles(name).filter { it.time != time }, System.currentTimeMillis())
        }
    }

    fun clearProfileHistory(tag: String) {
        synchronized(LOCK) {
            val name = pName(tag)
            tailFile(name).delete()
            archFile(name).delete()
            legacyFile(name).delete()
            weeklyFile(name).delete()
        }
    }

    fun profileSizeBytes(tag: String): Long {
        val name = pName(tag)
        return tailFile(name).length() + archFile(name).length() + legacyFile(name).length() + weeklyFile(name).length()
    }

    fun exportProfileJson(tag: String): String =
        synchronized(LOCK) { gson.toJson(readProfiles(pName(tag)) + loadWeeklyProfileSnapshots(tag)) }

    /** Time of the newest battle result already saved for this player, so results are never saved twice. */
    fun lastBattleSaved(tag: String): Long = prefs.getLong("battleSaved_" + nameOf(tag), 0L)

    fun setLastBattleSaved(tag: String, time: Long) {
        prefs.edit().putLong("battleSaved_" + nameOf(tag), time).apply()
    }

    fun lastWarFetch(clanTag: String): Long = prefs.getLong("warFetch_" + nameOf(clanTag), 0L)

    fun setLastWarFetch(clanTag: String, time: Long) {
        prefs.edit().putLong("warFetch_" + nameOf(clanTag), time).apply()
    }

}