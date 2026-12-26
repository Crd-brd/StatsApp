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
    WAR("War (5 wk)")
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

fun donationTotals(snaps: List<Snapshot>, sinceMs: Long, current: List<ClanMember>): DonationTotals? {
    val usable = snaps
        .filter { s -> s.time >= sinceMs && s.members.orEmpty().any { it.donations != null } }
        .sortedBy { it.time }
    if (usable.size < 2) return null

    val donated = HashMap<String, Int>()
    val received = HashMap<String, Int>()
    val prevD = HashMap<String, Int>()
    val prevR = HashMap<String, Int>()

    // The counters are weekly and reset to 0. Going through the saved snapshots:
    //  - the first value we see for a player counts in full (it was donated before we started tracking)
    //  - a bigger value adds the difference
    //  - a smaller value means a weekly reset, so the new value counts in full
    for (snap in usable) {
        for (m in snap.members.orEmpty()) {
            val d = m.donations
            if (d != null) {
                val p = prevD[m.tag]
                val add = if (p == null) d else (m.gainD ?: if (d < p) d else d - p)
                donated[m.tag] = (donated[m.tag] ?: 0) + add
                prevD[m.tag] = d
            }
            val r = m.received
            if (r != null) {
                val p = prevR[m.tag]
                val add = if (p == null) r else (m.gainR ?: if (r < p) r else r - p)
                received[m.tag] = (received[m.tag] ?: 0) + add
                prevR[m.tag] = r
            }
        }
    }
    // bring the totals up to date with the live numbers from the clan screen
    for (m in current) {
        val pd = prevD[m.tag]
        if (pd != null) {
            donated[m.tag] = (donated[m.tag] ?: 0) + (if (m.donations < pd) m.donations else m.donations - pd)
        }
        val pr = prevR[m.tag]
        if (pr != null) {
            received[m.tag] = (received[m.tag] ?: 0) + (if (m.donationsReceived < pr) m.donationsReceived else m.donationsReceived - pr)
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

/** The game's own order in the clan list; it already breaks trophy ties (seniority). */
private val byClanRank = compareBy<MemberView> { it.m.clanRank }

fun sortMembers(list: List<MemberView>, key: SortKey): List<MemberView> = when (key) {
    SortKey.RANK -> list.sortedWith(byClanRank)
    SortKey.TROPHIES -> list.sortedWith(compareByDescending<MemberView> { it.m.trophies }.then(byClanRank))
    SortKey.DONATED -> list.sortedWith(compareByDescending<MemberView> { it.m.donations }.then(byClanRank))
    SortKey.RECEIVED -> list.sortedWith(compareByDescending<MemberView> { it.m.donationsReceived }.then(byClanRank))
    SortKey.WAR -> list.sortedWith(compareByDescending<MemberView> { it.warFame }.then(byClanRank))
}

/** Best member by a number; on a tie the one ranked higher in the clan wins. */
fun topBy(list: List<MemberView>, value: (MemberView) -> Int): MemberView? =
    list.sortedWith(compareByDescending<MemberView> { value(it) }.then(byClanRank)).firstOrNull()

/** Value + label shown on the right side of a member row for the active sort. */
fun metricFor(v: MemberView, key: SortKey): Pair<String, String> = when (key) {
    SortKey.RANK, SortKey.TROPHIES -> "${v.m.trophies}" to "trophies"
    SortKey.DONATED -> "${v.m.donations}" to "donated"
    SortKey.RECEIVED -> "${v.m.donationsReceived}" to "received"
    SortKey.WAR -> "${v.warFame}" to "war fame"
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

fun makeSnapshot(clan: Clan, war: WarData?, s: Settings, now: Long, live: CurrentRace? = null): Snapshot {
    val liveMap = live?.clan?.participants.orEmpty().filter { it.tag != null }.associateBy { it.tag ?: "" }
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
                warDecks = if (withWar) (w?.decks ?: 0) else null,
                weekFame = if (s.saveWar && live != null) (liveMap[m.tag]?.fame ?: 0) else null,
                weekDecks = if (s.saveWar && live != null) (liveMap[m.tag]?.decksUsed ?: 0) else null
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

/** Pass this as the player tag to get the combined numbers of all saved members. */
const val TREND_ALL = "*"

/** Clan page numbers (the MVP ranking is page 5 but is shown second in the tab row). */
const val PAGE_MVP = 5

/** metric: 0 = trophies, 1 = donated, 2 = war fame. Returns (time, value) pairs. */
fun memberSeries(snaps: List<Snapshot>, tag: String, metric: Int): List<Pair<Long, Int>> =
    snaps.mapNotNull { snap ->
        val members = snap.members.orEmpty()
        fun pick(m: SnapMember): Int? = when (metric) {
            0 -> m.trophies
            1 -> m.donations
            else -> m.warFame
        }
        if (tag == TREND_ALL) {
            val values = members.mapNotNull { pick(it) }
            if (values.isEmpty()) null else snap.time to values.sum()
        } else {
            val m = members.firstOrNull { it.tag == tag } ?: return@mapNotNull null
            val v = pick(m) ?: return@mapNotNull null
            snap.time to v
        }
    }

/** Everyone ranked by MVP score; ties go to the higher clan rank. */
fun rankByMvp(list: List<MemberView>): List<MemberView> =
    list.sortedWith(compareByDescending<MemberView> { it.mvpScore }.then(byClanRank))

// ------------------------------------------------------------------ roles

fun roleRank(role: String?): Int = when (role) {
    "leader" -> 0
    "coLeader" -> 1
    "elder" -> 2
    else -> 3
}

data class RoleSummary(
    val label: String,
    val count: Int,
    val avgMvp: Int,
    val avgDonated: Int,
    val avgWar: Int,
    val avgTrophies: Int
)

fun roleSummaries(all: List<MemberView>): List<RoleSummary> {
    val order = listOf(0 to "Leader", 1 to "Co-leaders", 2 to "Elders", 3 to "Members")
    return order.mapNotNull { (rank, label) ->
        val g = all.filter { roleRank(it.m.role) == rank }
        if (g.isEmpty()) null else RoleSummary(
            label = label,
            count = g.size,
            avgMvp = g.sumOf { it.mvpScore } / g.size,
            avgDonated = g.sumOf { it.m.donations } / g.size,
            avgWar = g.sumOf { it.warFame } / g.size,
            avgTrophies = g.sumOf { it.m.trophies } / g.size
        )
    }
}

/** "Season-Week" label (e.g. 134-2). Weeks restart every season, so the season is part of the label. */
fun weekLabel(w: WeekSummary): String = "${w.season}-${w.section + 1}"

/** In-game card level. The API numbers every rarity from 1; rares start at 3, epics 6, legendaries 9, champions 11. */
fun cardLevel(level: Int, maxLevel: Int, rarity: String?): Int {
    val offset = when (rarity?.lowercase()) {
        "common" -> 0
        "rare" -> 2
        "epic" -> 5
        "legendary" -> 8
        "champion" -> 10
        else -> when (maxLevel) {            // rarity missing: infer it from the maximum level
            16 -> 0
            14 -> 2
            11 -> 5
            8 -> 8
            6 -> 10
            else -> 0
        }
    }
    return level + offset
}

fun cardLevel(c: Card): Int = cardLevel(c.level, c.maxLevel, c.rarity)

// ------------------------------------------------------------------ storage / reset helpers

fun fmtBytes(b: Long): String = when {
    b < 1024 -> "$b B"
    b < 1024 * 1024 -> "%.1f KB".format(b / 1024.0)
    else -> "%.2f MB".format(b / 1048576.0)
}

fun fmtUtc(ms: Long): String {
    val f = SimpleDateFormat("EEE d MMM HH:mm", Locale.US)
    f.timeZone = TimeZone.getTimeZone("UTC")
    return f.format(Date(ms)) + " UTC"
}

/**
 * The latest moment where most members' weekly donation counters dropped between two saves,
 * which is when the weekly donation reset happened. Returns (save before, save after).
 */
fun detectDonationReset(hist: List<Snapshot>): Pair<Long, Long>? {
    var found: Pair<Long, Long>? = null
    for (i in 1 until hist.size) {
        val before = hist[i - 1].members.orEmpty().associateBy { it.tag }
        var both = 0
        var dropped = 0
        for (m in hist[i].members.orEmpty()) {
            val now = m.donations ?: continue
            val was = before[m.tag]?.donations ?: continue
            both++
            if (now < was) dropped++
        }
        if (both >= 5 && dropped * 100 / both >= 60) found = hist[i - 1].time to hist[i].time
    }
    return found
}

// ------------------------------------------------------------------ this week's war + profile snapshots

/** War numbers of the running war week (from the live race), or null when nobody has earned fame yet. */
fun liveWarData(live: CurrentRace?): WarData? {
    val parts = live?.clan?.participants.orEmpty().filter { it.tag != null }
    if (parts.sumOf { it.fame } <= 0) return null
    val stats = parts.associate { (it.tag ?: "") to WarStats(it.fame, it.decksUsed, 1) }
    return WarData(stats, 1, emptyList(), emptyMap())
}

/** Battle results reduced to what is saved in the profile history: time, win/loss/draw and the trophy change. */
fun battleResultsOf(views: List<BattleView>): List<BattleResult> =
    views.filter { !it.isFriendly && it.timeMs != null }.map { v ->
        BattleResult(
            v.timeMs ?: 0L,
            when (v.outcome) {
                Outcome.WIN -> 1
                Outcome.LOSS -> -1
                Outcome.DRAW -> 0
            },
            v.me.trophyChange
        )
    }

/**
 * Builds a profile snapshot. Favourite card, card levels and card usage are never saved;
 * battles are reduced to results; every other part follows the save options.
 */
fun makeProfileSnapshot(
    p: Player,
    warFame: Int?,
    warDecks: Int?,
    newBattles: List<BattleResult>,
    s: Settings,
    now: Long
): ProfileSnapshot {
    val years = p.badges.orEmpty().firstOrNull { it.name?.lowercase()?.contains("yearsplayed") == true }
    return ProfileSnapshot(
        time = now,
        name = p.name,
        expLevel = if (s.psRecords) p.expLevel else null,
        trophies = if (s.psRecords) p.trophies else null,
        bestTrophies = if (s.psRecords) p.bestTrophies else null,
        wins = if (s.psRecords) p.wins else null,
        losses = if (s.psRecords) p.losses else null,
        battleCount = if (s.psRecords) p.battleCount else null,
        threeCrownWins = if (s.psRecords) p.threeCrownWins else null,
        challengeMaxWins = if (s.psRecords) p.challengeMaxWins else null,
        warDayWins = if (s.psRecords) p.warDayWins else null,
        starPoints = if (s.psRecords) p.starPoints else null,
        arena = if (s.psRecords) p.arena?.name else null,
        donations = if (s.psDonations) p.donations else null,
        donationsReceived = if (s.psDonations) p.donationsReceived else null,
        totalDonations = if (s.psDonations) p.totalDonations else null,
        role = if (s.psClan) p.role else null,
        clanTag = if (s.psClan) p.clan?.tag else null,
        clanName = if (s.psClan) p.clan?.name else null,
        yearsPlayed = if (s.psClan) years?.level else null,
        deck = if (s.psDeck) p.currentDeck.orEmpty().map { it.name }.takeIf { it.isNotEmpty() } else null,
        warFame = if (s.psWar) warFame else null,
        warDecks = if (s.psWar) warDecks else null,
        battles = if (s.psBattles && newBattles.isNotEmpty()) newBattles else null
    )
}

/** Series of one number over time from saved profile snapshots. metric: 0 trophies, 1 wins, 2 total donated. */
fun profileSeries(snaps: List<ProfileSnapshot>, metric: Int): List<Pair<Long, Int>> =
    snaps.mapNotNull { sn ->
        val v = when (metric) {
            0 -> sn.trophies
            1 -> sn.wins
            else -> sn.totalDonations
        } ?: return@mapNotNull null
        sn.time to v
    }
