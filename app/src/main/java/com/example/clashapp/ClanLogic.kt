package com.example.clashapp

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class SortKey(val label: String) {
    RANK("Clan rank"),
    TROPHIES("Trophies"),
    DONATED("Donated"),
    RECEIVED("Received"),
    WAR("War (5 wk)"),
    MVP("MVP score")
}

data class WarStats(val fame: Int, val decks: Int, val weeks: Int)

data class WeekSummary(
    val season: Int,
    val section: Int,
    val rank: Int,
    val trophyChange: Int,
    val fame: Int,
    val activePlayers: Int,
    val decksUsed: Int
)

data class WeekCell(val fame: Int, val decks: Int)

data class WarData(
    val stats: Map<String, WarStats>,                 // last 5 wars (used for MVP and copy)
    val weeksCounted: Int,                            // wars counted in stats (max 5)
    val weeks: List<WeekSummary>,                     // up to 10 wars, newest first
    val memberWeeks: Map<String, List<WeekCell?>>     // per player, aligned with weeks (null = did not play)
)

data class DonationTotals(
    val donated: Map<String, Int>,
    val received: Map<String, Int>,
    val snapshotsUsed: Int,
    val spanDays: Int
)

data class MemberView(
    val m: ClanMember,
    val warFame: Int,
    val warDecks: Int,
    val warWeeks: Int,
    val mvpScore: Int,
    val donBasis: Int          // donation number the MVP score used
)

// MVP score = 40% donations + 60% war fame (last 5 weeks), each relative to the best member.
// Donations come from saved history (last 28 days) when available, else the current week.
const val DONATION_WEIGHT = 0.4
const val WAR_WEIGHT = 0.6

// ------------------------------------------------------------------ war log

fun computeWarData(log: RaceLog, clanTag: String): WarData {
    val fame = HashMap<String, Int>()
    val decks = HashMap<String, Int>()
    val weeks = HashMap<String, Int>()
    val cells = HashMap<String, Array<WeekCell?>>()
    val summaries = ArrayList<WeekSummary>()

    for (week in log.items.orEmpty().take(10)) {
        val standing = week.standings.orEmpty()
            .firstOrNull { it.clan?.tag.equals(clanTag, ignoreCase = true) } ?: continue
        val clan = standing.clan
        val idx = summaries.size                       // 0 = newest counted war
        val active = clan?.participants.orEmpty().filter { it.decksUsed > 0 || it.fame > 0 }
        for (p in active) {
            val t = p.tag ?: continue
            cells.getOrPut(t) { arrayOfNulls<WeekCell>(10) }[idx] = WeekCell(p.fame, p.decksUsed)
            if (idx < 5) {                             // MVP / copy use the newest 5 wars only
                fame[t] = (fame[t] ?: 0) + p.fame
                decks[t] = (decks[t] ?: 0) + p.decksUsed
                weeks[t] = (weeks[t] ?: 0) + 1
            }
        }
        summaries.add(
            WeekSummary(
                season = week.seasonId,
                section = week.sectionIndex,
                rank = standing.rank,
                trophyChange = standing.trophyChange,
                fame = clan?.fame ?: 0,
                activePlayers = active.size,
                decksUsed = active.sumOf { it.decksUsed }
            )
        )
    }
    val n = summaries.size
    val stats = fame.keys.associateWith { t ->
        WarStats(fame[t] ?: 0, decks[t] ?: 0, weeks[t] ?: 0)
    }
    val memberWeeks = cells.mapValues { e -> e.value.take(n) }
    return WarData(stats, minOf(5, n), summaries, memberWeeks)
}

/** Rebuilds the 5-war totals from a saved snapshot, so frequent background saves can skip the war request. */
fun warFromSnapshot(snap: Snapshot): WarData? {
    val members = snap.members.orEmpty().filter { it.warFame != null }
    if (members.isEmpty()) return null
    val stats = members.associate { it.tag to WarStats(it.warFame ?: 0, it.warDecks ?: 0, 0) }
    return WarData(stats, snap.weeksCounted ?: 0, emptyList(), emptyMap())
}

// ------------------------------------------------------------------ members / MVP

fun donationTotals(snaps: List<Snapshot>, sinceMs: Long): DonationTotals? {
    val usable = snaps
        .filter { s -> s.time >= sinceMs && s.members.orEmpty().any { it.donations != null } }
        .sortedBy { it.time }
    if (usable.size < 2) return null

    val donated = HashMap<String, Int>()
    val received = HashMap<String, Int>()
    val prevD = HashMap<String, Int>()
    val prevR = HashMap<String, Int>()
    for (snap in usable) {
        for (m in snap.members.orEmpty()) {
            val d = m.donations
            if (d != null) {
                val p = prevD[m.tag]
                // a drop means the weekly counter was reset: count what was donated since the reset
                if (p != null) donated[m.tag] = (donated[m.tag] ?: 0) + (if (d >= p) d - p else d)
                prevD[m.tag] = d
            }
            val r = m.received
            if (r != null) {
                val p = prevR[m.tag]
                if (p != null) received[m.tag] = (received[m.tag] ?: 0) + (if (r >= p) r - p else r)
                prevR[m.tag] = r
            }
        }
    }
    val span = ((usable.last().time - usable.first().time) / 86_400_000L).toInt()
    return DonationTotals(donated, received, usable.size, span)
}

fun buildMembers(clan: Clan, war: WarData?, hist: DonationTotals?): List<MemberView> {
    val members = clan.memberList.orEmpty()
    val donOf = { m: ClanMember -> hist?.donated?.get(m.tag) ?: m.donations }
    val maxDon = (members.maxOfOrNull(donOf) ?: 0).coerceAtLeast(1)
    val maxWar = (members.maxOfOrNull { war?.stats?.get(it.tag)?.fame ?: 0 } ?: 0).coerceAtLeast(1)
    return members.map { m ->
        val w = war?.stats?.get(m.tag)
        val fame = w?.fame ?: 0
        val donPart = donOf(m).toDouble() / maxDon
        val score = if (war != null) {
            DONATION_WEIGHT * donPart + WAR_WEIGHT * (fame.toDouble() / maxWar)
        } else {
            donPart
        }
        MemberView(m, fame, w?.decks ?: 0, w?.weeks ?: 0, Math.round(score * 100).toInt(), donOf(m))
    }
}

fun sortMembers(list: List<MemberView>, key: SortKey): List<MemberView> = when (key) {
    SortKey.RANK -> list.sortedBy { it.m.clanRank }
    SortKey.TROPHIES -> list.sortedByDescending { it.m.trophies }
    SortKey.DONATED -> list.sortedByDescending { it.m.donations }
    SortKey.RECEIVED -> list.sortedByDescending { it.m.donationsReceived }
    SortKey.WAR -> list.sortedByDescending { it.warFame }
    SortKey.MVP -> list.sortedByDescending { it.mvpScore }
}

/** Value + label shown on the right side of a member row for the active sort. */
fun metricFor(v: MemberView, key: SortKey): Pair<String, String> = when (key) {
    SortKey.RANK, SortKey.TROPHIES -> "${v.m.trophies}" to "trophies"
    SortKey.DONATED -> "${v.m.donations}" to "donated"
    SortKey.RECEIVED -> "${v.m.donationsReceived}" to "received"
    SortKey.WAR -> "${v.warFame}" to "war fame"
    SortKey.MVP -> "${v.mvpScore}" to "MVP score"
}

// ------------------------------------------------------------------ copy text

private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ')

fun memberLine(v: MemberView, tsv: Boolean, withWar: Boolean): String {
    val m = v.m
    return if (tsv) {
        val base = "${clean(m.name)}\t${m.donations}\t${m.donationsReceived}"
        if (withWar) base + "\t${v.warFame}\t${v.warDecks}\t${v.warWeeks}" else base
    } else {
        val base = "${m.name} - donated ${m.donations}, received ${m.donationsReceived}"
        if (withWar) "$base, war fame ${v.warFame} (${v.warDecks} decks, ${v.warWeeks} active weeks)" else base
    }
}

fun buildCopyText(rows: List<MemberView>, tsv: Boolean, withWar: Boolean): String {
    val header = if (tsv) {
        "Name\tDonated\tReceived" + (if (withWar) "\tWar fame\tWar decks\tActive weeks" else "") + "\n"
    } else ""
    return header + rows.joinToString("\n") { memberLine(it, tsv, withWar) }
}

fun roleLabel(role: String?) = when (role) {
    "leader" -> "Leader"
    "coLeader" -> "Co-leader"
    "elder" -> "Elder"
    else -> "Member"
}

// ------------------------------------------------------------------ analytics

data class Analytics(
    val totalDonated: Int,
    val totalReceived: Int,
    val avgDonated: Int,
    val avgTrophies: Int,
    val zeroDonors: List<ClanMember>,
    val topTakers: List<ClanMember>,
    val inactive: List<Pair<ClanMember, Int>>,   // member + days since last seen
    val trophyBuckets: List<Pair<String, Int>>
)

fun computeAnalytics(clan: Clan, now: Long): Analytics {
    val members = clan.memberList.orEmpty()
    val n = members.size.coerceAtLeast(1)
    val inactive = members.mapNotNull { m ->
        val t = parseApiTime(m.lastSeen) ?: return@mapNotNull null
        val days = ((now - t) / 86_400_000L).toInt()
        if (days >= 7) m to days else null
    }.sortedByDescending { it.second }
    val buckets = members.groupBy { (it.trophies / 1000) * 1000 }.entries
        .sortedByDescending { it.key }
        .map { "${it.key / 1000}k+" to it.value.size }
    return Analytics(
        totalDonated = members.sumOf { it.donations },
        totalReceived = members.sumOf { it.donationsReceived },
        avgDonated = members.sumOf { it.donations } / n,
        avgTrophies = members.sumOf { it.trophies } / n,
        zeroDonors = members.filter { it.donations == 0 },
        topTakers = members.filter { it.donationsReceived > it.donations }
            .sortedByDescending { it.donationsReceived - it.donations }.take(3),
        inactive = inactive,
        trophyBuckets = buckets
    )
}

// ------------------------------------------------------------------ time helpers

fun parseApiTime(s: String?): Long? {
    if (s.isNullOrBlank()) return null
    return try {
        val f = SimpleDateFormat("yyyyMMdd'T'HHmmss.SSS'Z'", Locale.US)
        f.timeZone = TimeZone.getTimeZone("UTC")
        f.parse(s)?.time
    } catch (e: Exception) {
        null
    }
}

fun agoText(diffMs: Long): String {
    val mins = diffMs / 60_000
    return when {
        mins < 1 -> "just now"
        mins < 60 -> "${mins}m ago"
        mins < 48 * 60 -> "${mins / 60}h ago"
        else -> "${mins / 1440}d ago"
    }
}

fun lastSeenText(s: String?): String {
    val t = parseApiTime(s) ?: return "unknown"
    return agoText(System.currentTimeMillis() - t)
}

fun fmtDate(ms: Long): String = SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(ms))
fun fmtShort(ms: Long): String = SimpleDateFormat("d/M", Locale.getDefault()).format(Date(ms))

fun periodLabel(type: String?, periodIndex: Int): String {
    val day = periodIndex % 7
    return when (type) {
        "training" -> "Training day ${(day + 1).coerceIn(1, 3)}"
        "warDay" -> "War day ${(day - 2).coerceIn(1, 4)}"
        "colosseum" -> "Colosseum day ${(day - 2).coerceIn(1, 4)}"
        else -> type ?: "-"
    }
}

// ------------------------------------------------------------------ snapshots

fun makeSnapshot(clan: Clan, war: WarData?, s: Settings, now: Long): Snapshot {
    val anyMemberData = s.saveTrophies || s.saveDonations || s.saveWar
    val snapMembers = if (anyMemberData) {
        clan.memberList.orEmpty().map { m ->
            val w = war?.stats?.get(m.tag)
            val withWar = s.saveWar && war != null
            SnapMember(
                tag = m.tag,
                name = m.name,
                trophies = if (s.saveTrophies) m.trophies else null,
                donations = if (s.saveDonations) m.donations else null,
                received = if (s.saveDonations) m.donationsReceived else null,
                warFame = if (withWar) (w?.fame ?: 0) else null,
                warDecks = if (withWar) (w?.decks ?: 0) else null
            )
        }
    } else null
    return Snapshot(
        time = now,
        clanName = clan.name,
        clanScore = if (s.saveClanStats) clan.clanScore else null,
        warTrophies = if (s.saveClanStats) clan.clanWarTrophies else null,
        memberCount = if (s.saveClanStats) clan.members else null,
        members = snapMembers,
        weeksCounted = if (s.saveWar) war?.weeksCounted else null
    )
}

/** metric: 0 = trophies, 1 = donated, 2 = war fame. Returns (time, value) pairs. */
fun memberSeries(snaps: List<Snapshot>, tag: String, metric: Int): List<Pair<Long, Int>> =
    snaps.mapNotNull { snap ->
        val m = snap.members.orEmpty().firstOrNull { it.tag == tag } ?: return@mapNotNull null
        val v = when (metric) {
            0 -> m.trophies
            1 -> m.donations
            else -> m.warFame
        } ?: return@mapNotNull null
        snap.time to v
    }

/** "Season-Week" label (e.g. 134-2). Weeks restart every season, so the season is part of the label. */
fun weekLabel(w: WeekSummary): String = "${w.season}-${w.section + 1}"
