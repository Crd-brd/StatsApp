package com.example.clashapp

import java.util.TimeZone

private const val HOUR_MS = 3_600_000L
private const val DAY_MS = 86_400_000L
const val MAX_SNAPSHOTS = 6000

/** Index of the local hour-block / day that a moment falls in (follows the phone's local midnight). */
private fun localIndex(time: Long, unitMs: Long): Long =
    Math.floorDiv(time + TimeZone.getDefault().getOffset(time), unitMs)

private class Inc(val donated: Map<String, Int>, val received: Map<String, Int>)

/**
 * Cards donated / received by every member between each snapshot and the one before it.
 * The weekly counters reset to 0, so a smaller value means "reset happened, count the new value".
 * Snapshots that were merged earlier carry their own totals (gainD / gainR) which are used as they are.
 */
private fun increments(sorted: List<Snapshot>): List<Inc> {
    val prevD = HashMap<String, Int>()
    val prevR = HashMap<String, Int>()
    return sorted.map { snap ->
        val d = HashMap<String, Int>()
        val r = HashMap<String, Int>()
        for (m in snap.members.orEmpty()) {
            val don = m.donations
            if (don != null) {
                val p = prevD[m.tag]
                d[m.tag] = m.gainD ?: (if (p == null || don < p) don else don - p)
                prevD[m.tag] = don
            }
            val rec = m.received
            if (rec != null) {
                val p = prevR[m.tag]
                r[m.tag] = m.gainR ?: (if (p == null || rec < p) rec else rec - p)
                prevR[m.tag] = rec
            }
        }
        Inc(d, r)
    }
}

/** Merges several snapshots into the last one, remembering how much was donated / received in between. */
private fun mergeGroup(group: List<Snapshot>, incs: List<Inc>): Snapshot {
    if (group.size == 1) return group[0]
    val sumD = HashMap<String, Int>()
    val sumR = HashMap<String, Int>()
    for (inc in incs) {
        for ((t, v) in inc.donated) sumD[t] = (sumD[t] ?: 0) + v
        for ((t, v) in inc.received) sumR[t] = (sumR[t] ?: 0) + v
    }
    val last = group.last()
    val members = last.members?.map { m ->
        m.copy(
            gainD = if (m.donations != null) (sumD[m.tag] ?: 0) else m.gainD,
            gainR = if (m.received != null) (sumR[m.tag] ?: 0) else m.gainR
        )
    }
    return last.copy(members = members, merged = group.sumOf { it.merged ?: 1 })
}

/**
 * The history ladder:
 *  - newer than 24 hours: every snapshot is kept
 *  - 24 hours up to mergeAfterDays: one snapshot per 3-hour block (the last one of the block)
 *  - older than mergeAfterDays: one snapshot per local day (the last one of the day)
 * Manual and scheduled saves (keep = true) are never merged. Blocks follow the phone's local time.
 */
fun compactSnapshots(list: List<Snapshot>, s: Settings, now: Long): List<Snapshot> {
    val sorted = list.sortedBy { it.time }
    val cutoff = if (s.retentionDays > 0) now - s.retentionDays * DAY_MS else Long.MIN_VALUE
    val fullFrom = now - DAY_MS
    val dayFrom = now - s.mergeAfterDays.coerceAtLeast(2) * DAY_MS
    val incs = increments(sorted)
    val out = ArrayList<Snapshot>()
    val group = ArrayList<Int>()
    var groupKey = Long.MIN_VALUE

    fun flush() {
        if (group.isNotEmpty()) {
            out.add(mergeGroup(group.map { sorted[it] }, group.map { incs[it] }))
            group.clear()
        }
    }

    for (i in sorted.indices) {
        val snap = sorted[i]
        if (snap.time < cutoff) continue
        if (snap.keep == true || snap.time >= fullFrom) {
            flush()
            out.add(snap)
            continue
        }
        // even keys = a local day, odd keys = a 3-hour block, so the two kinds never mix
        val key = if (snap.time < dayFrom) {
            localIndex(snap.time, DAY_MS) * 2
        } else {
            localIndex(snap.time, 3 * HOUR_MS) * 2 + 1
        }
        if (group.isNotEmpty() && key != groupKey) flush()
        group.add(i)
        groupKey = key
    }
    flush()
    return out.takeLast(MAX_SNAPSHOTS)
}

/** Same ladder as for clans. Merging keeps the last snapshot and gathers the battle results of all merged ones. */
fun compactProfiles(list: List<ProfileSnapshot>, s: Settings, now: Long): List<ProfileSnapshot> {
    val sorted = list.sortedBy { it.time }
    val cutoff = if (s.retentionDays > 0) now - s.retentionDays * DAY_MS else Long.MIN_VALUE
    val fullFrom = now - DAY_MS
    val dayFrom = now - s.mergeAfterDays.coerceAtLeast(2) * DAY_MS
    val out = ArrayList<ProfileSnapshot>()
    val group = ArrayList<ProfileSnapshot>()
    var groupKey = Long.MIN_VALUE

    fun flush() {
        if (group.isEmpty()) return
        if (group.size == 1) {
            out.add(group[0])
        } else {
            val battles = group.flatMap { it.battles.orEmpty() }.distinctBy { it.time }.sortedBy { it.time }
            out.add(
                group.last().copy(
                    battles = if (battles.isEmpty()) null else battles,
                    merged = group.sumOf { it.merged ?: 1 }
                )
            )
        }
        group.clear()
    }

    for (snap in sorted) {
        if (snap.time < cutoff) continue
        if (snap.keep == true || snap.time >= fullFrom) {
            flush()
            out.add(snap)
            continue
        }
        val key = if (snap.time < dayFrom) {
            localIndex(snap.time, DAY_MS) * 2
        } else {
            localIndex(snap.time, 3 * HOUR_MS) * 2 + 1
        }
        if (group.isNotEmpty() && key != groupKey) flush()
        group.add(snap)
        groupKey = key
    }
    flush()
    return out.takeLast(MAX_SNAPSHOTS)
}
