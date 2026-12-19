package com.example.clashapp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ================================================================ WAR PAGE

internal fun LazyListScope.warItems(
    live: Load<CurrentRace>,
    war: WarData?,
    clanTag: String,
    onRefresh: () -> Unit
) {
    item { LiveRaceCard(live, clanTag, onRefresh) }
    item { LiveParticipants(live) }
    item { PastWars(war) }
    item { Spacer(Modifier.height(16.dp)) }
}

@Composable
private fun LiveRaceCard(live: Load<CurrentRace>, clanTag: String, onRefresh: () -> Unit) {
    Column(Modifier.padding(16.dp)) {
        Panel {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PanelTitle("This week's war")
                TextButton(onClick = onRefresh) { Text("\uD83D\uDD04") }
            }
            when (live) {
                Load.Idle -> Muted("Loading live war data\u2026")
                Load.Loading -> CircularProgressIndicator(Modifier.size(24.dp))
                is Load.Error -> Text(live.message, color = MaterialTheme.colorScheme.error)
                is Load.Success -> LiveBody(live.data, clanTag)
            }
        }
    }
}

@Composable
private fun LiveBody(r: CurrentRace, clanTag: String) {
    val clans = r.clans.orEmpty().sortedByDescending { it.fame }
    val mine = r.clan ?: clans.firstOrNull { it.tag.equals(clanTag, ignoreCase = true) }
    val rank = clans.indexOfFirst { it.tag.equals(clanTag, ignoreCase = true) } + 1

    Muted(periodLabel(r.periodType, r.periodIndex) + "  \u2022  Week ${r.sectionIndex + 1}")
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        BigStat("Fame", "${mine?.fame ?: 0}")
        BigStat("Rank", if (rank > 0) "#$rank" else "-")
        BigStat("Repairs", "${mine?.repairPoints ?: 0}")
    }

    if (clans.isNotEmpty()) {
        Muted("Standings")
        clans.forEachIndexed { i, c ->
            val isMine = c.tag.equals(clanTag, ignoreCase = true)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isMine) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "${i + 1}. ${c.name ?: "-"}", Modifier.weight(1f), maxLines = 1,
                    fontWeight = if (isMine) FontWeight.Bold else FontWeight.Normal
                )
                Text("${c.fame}", fontWeight = FontWeight.SemiBold)
            }
        }
    }

    // who still has decks to play today (not shown on training days)
    if (r.periodType != "training") {
        val parts = mine?.participants.orEmpty()
        val usedToday = parts.sumOf { it.decksUsedToday }
        val pending = parts.filter { it.decksUsedToday < 4 }.sortedBy { it.decksUsedToday }
        Spacer(Modifier.height(4.dp))
        InfoRow("Decks used today (clan)", "$usedToday")
        if (pending.isNotEmpty()) {
            Muted("Still to attack today (${pending.size}):")
            Text(
                pending.take(12).joinToString(", ") { "${it.name ?: "?"} (${it.decksUsedToday}/4)" } +
                    if (pending.size > 12) " \u2026" else "",
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun BigStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
        Muted(label, 11)
    }
}

@Composable
private fun LiveParticipants(live: Load<CurrentRace>) {
    val r = live.dataOrNull() ?: return
    val parts = r.clan?.participants.orEmpty()
        .filter { it.fame > 0 || it.decksUsed > 0 }
        .sortedByDescending { it.fame }
    if (parts.isEmpty()) return
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Panel {
            PanelTitle("Contributors this week (${parts.size})")
            parts.forEachIndexed { i, p ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", Modifier.width(26.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                    Text(p.name ?: "-", Modifier.weight(1f), maxLines = 1, fontSize = 13.sp)
                    Text(
                        "${p.decksUsed} decks", fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                    Text(
                        "${p.fame}", Modifier.width(56.dp), fontWeight = FontWeight.SemiBold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End
                    )
                }
            }
        }
    }
}

@Composable
private fun PastWars(war: WarData?) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Panel {
            PanelTitle("Past wars")
            if (war == null || war.weeks.isEmpty()) {
                Muted("War history is not available for this clan.")
            } else {
                war.weeks.forEach { w ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(medal(w.rank), Modifier.width(34.dp), fontSize = 16.sp)
                        Column(Modifier.weight(1f)) {
                            Text("Season ${w.season}  \u2022  Week ${w.section + 1}", fontSize = 13.sp)
                            Muted("${w.activePlayers} players  \u2022  ${w.decksUsed} decks", 11)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${w.fame}", fontWeight = FontWeight.Bold)
                            Text(
                                (if (w.trophyChange >= 0) "+" else "") + "${w.trophyChange} \uD83C\uDFC6",
                                fontSize = 11.sp,
                                color = if (w.trophyChange >= 0) Color(0xFF22C55E) else Color(0xFFEF4444)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun medal(rank: Int) = when (rank) {
    1 -> "\uD83E\uDD47"
    2 -> "\uD83E\uDD48"
    3 -> "\uD83E\uDD49"
    else -> "#$rank"
}

// ================================================================ ANALYTICS PAGE

internal fun LazyListScope.analyticsItems(
    clan: Clan,
    war: WarData?,
    a: Analytics,
    hist: List<Snapshot>
) {
    item { Column(Modifier.padding(16.dp)) { WarAnalytics(clan, war) } }
    item { Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { DonationAnalytics(a) } }
    item { Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { ActivityAnalytics(a) } }
    item { Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { TrophyAnalytics(a) } }
    if (hist.size >= 2) {
        item { Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { HistoryTrends(hist) } }
    }
    item { Spacer(Modifier.height(16.dp)) }
}

@Composable
private fun WarAnalytics(clan: Clan, war: WarData?) {
    Panel {
        PanelTitle("War performance")
        if (war == null || war.weeks.isEmpty()) {
            Muted("War log not available for this clan.")
            return@Panel
        }
        val weeks = war.weeks.reversed()                     // oldest -> newest
        val labels = weeks.map { "W${it.section + 1}" }
        Muted("Clan fame per week")
        BarChart(weeks.map { it.fame }, labels, fromMin = false)
        Muted("Decks used per week")
        BarChart(weeks.map { it.decksUsed }, labels, color = MaterialTheme.colorScheme.secondary)

        val n = weeks.size
        val avgFame = weeks.sumOf { it.fame } / n
        val avgActive = weeks.sumOf { it.activePlayers } / n
        val totalDecks = weeks.sumOf { it.decksUsed }
        val totalActive = weeks.sumOf { it.activePlayers }.coerceAtLeast(1)
        val partRate = if (clan.members > 0) avgActive * 100 / clan.members else 0
        val best = weeks.maxByOrNull { it.fame }
        val worst = weeks.minByOrNull { it.fame }

        InfoRow("Average clan fame / week", "$avgFame")
        InfoRow("Average active players", "$avgActive of ${clan.members} ($partRate%)")
        InfoRow("Decks per active player / week", "%.1f / 16".format(totalDecks.toDouble() / totalActive))
        if (best != null) InfoRow("Best week", "W${best.section + 1} (${best.fame})")
        if (worst != null) InfoRow("Weakest week", "W${worst.section + 1} (${worst.fame})")
        InfoRow("Trophy change (last $n wars)", weeks.sumOf { it.trophyChange }.let { (if (it >= 0) "+" else "") + it })
        InfoRow("Finishes", weeks.joinToString(" ") { "#${it.rank}" })
    }
}

@Composable
private fun DonationAnalytics(a: Analytics) {
    Panel {
        PanelTitle("Donations (this week)")
        InfoRow("Cards donated (clan)", "${a.totalDonated}")
        InfoRow("Cards received (clan)", "${a.totalReceived}")
        InfoRow("Average donated / member", "${a.avgDonated}")
        InfoRow("Members with 0 donated", "${a.zeroDonors.size}")
        if (a.zeroDonors.isNotEmpty()) {
            Text(
                a.zeroDonors.take(10).joinToString(", ") { it.name } +
                    if (a.zeroDonors.size > 10) " \u2026" else "",
                fontSize = 12.sp
            )
        }
        if (a.topTakers.isNotEmpty()) {
            Muted("Biggest net receivers")
            a.topTakers.forEach {
                InfoRow(it.name, "+${it.donationsReceived - it.donations}")
            }
        }
    }
}

@Composable
private fun ActivityAnalytics(a: Analytics) {
    Panel {
        PanelTitle("Activity")
        if (a.inactive.isEmpty()) {
            Muted("Everyone was seen within the last 7 days.")
        } else {
            InfoRow("Inactive 7+ days", "${a.inactive.size}")
            a.inactive.take(8).forEach { (m, days) -> InfoRow(m.name, "${days}d ago") }
        }
    }
}

@Composable
private fun TrophyAnalytics(a: Analytics) {
    Panel {
        PanelTitle("Trophy distribution")
        InfoRow("Average trophies", "${a.avgTrophies}")
        val max = a.trophyBuckets.maxOfOrNull { it.second } ?: 1
        a.trophyBuckets.forEach { (label, count) -> HBar(label, count, max) }
    }
}

@Composable
private fun HistoryTrends(hist: List<Snapshot>) {
    Panel {
        PanelTitle("From saved history")
        val first = hist.first()
        val last = hist.last()
        Muted("${fmtDate(first.time)}  \u2192  ${fmtDate(last.time)}  (${hist.size} snapshots)")
        val a1 = first.clanScore
        val b1 = last.clanScore
        if (a1 != null && b1 != null) InfoRow("Clan score", "$a1 \u2192 $b1 (${signed(b1 - a1)})")
        val a2 = first.warTrophies
        val b2 = last.warTrophies
        if (a2 != null && b2 != null) InfoRow("War trophies", "$a2 \u2192 $b2 (${signed(b2 - a2)})")
        val a3 = first.memberCount
        val b3 = last.memberCount
        if (a3 != null && b3 != null) InfoRow("Members", "$a3 \u2192 $b3 (${signed(b3 - a3)})")
    }
}

private fun signed(n: Int) = (if (n >= 0) "+" else "") + n
