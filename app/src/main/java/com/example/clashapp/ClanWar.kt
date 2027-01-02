package com.example.clashapp

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ================================================================ WAR PAGE

internal fun LazyListScope.warItems(
    live: Load<CurrentRace>,
    war: WarData?,
    clanTag: String,
    onOpenClan: (String) -> Unit,
    onRefresh: () -> Unit
) {
    item { LiveRaceCard(live, clanTag, onOpenClan, onRefresh) }
    item { LiveParticipants(live) }
    item { PastWars(war) }
    item { Spacer(Modifier.height(16.dp)) }
}

@Composable
private fun LiveRaceCard(
    live: Load<CurrentRace>,
    clanTag: String,
    onOpenClan: (String) -> Unit,
    onRefresh: () -> Unit
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) {
        Panel {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PanelTitle("This week's war")
                ActionButton("Refresh", icon = Ico.Refresh, onClick = onRefresh)
            }
            when (live) {
                Load.Idle -> Muted("Loading live war data\u2026")
                Load.Loading -> BoxLoader(size = 30.dp)
                is Load.Error -> Text(live.message, color = MaterialTheme.colorScheme.error)
                is Load.Success -> LiveBody(live.data, clanTag, onOpenClan)
            }
        }
    }
}

@Composable
private fun LiveBody(r: CurrentRace, clanTag: String, onOpenClan: (String) -> Unit) {
    val clans = r.clans.orEmpty().sortedByDescending { it.fame }
    val mine = r.clan ?: clans.firstOrNull { it.tag.equals(clanTag, ignoreCase = true) }
    val rank = clans.indexOfFirst { it.tag.equals(clanTag, ignoreCase = true) } + 1

    Muted(periodLabel(r.periodType, r.periodIndex) + "  \u2022  Week ${r.sectionIndex + 1}")
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BigStat("Fame", "${mine?.fame ?: 0}", Modifier.weight(1f))
        BigStat("Rank", if (rank > 0) "#$rank" else "-", Modifier.weight(1f))
        BigStat("Repairs", "${mine?.repairPoints ?: 0}", Modifier.weight(1f))
    }

    if (clans.isNotEmpty()) {
        Muted("Standings  \u2022  tap another clan to see it")
        clans.forEachIndexed { i, c ->
            val isMine = c.tag.equals(clanTag, ignoreCase = true)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isMine) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.025f))
                    .clickable(enabled = !isMine && c.tag != null) { c.tag?.let(onOpenClan) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${i + 1}. ${c.name ?: "-"}", Modifier.weight(1f), maxLines = 1,
                    fontWeight = if (isMine) FontWeight.Bold else FontWeight.Normal
                )
                Text("${c.fame}", fontWeight = FontWeight.SemiBold)
                if (!isMine) {
                    Spacer(Modifier.width(4.dp))
                    AppIcon(Ico.ChevronRight, iconSize = 16.dp, tint = MaterialTheme.colorScheme.primary)
                }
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
private fun BigStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.045f))
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1)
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
    Column(Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) {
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
    Column(Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) {
        Panel {
            PanelTitle("Past wars")
            if (war == null || war.weeks.isEmpty()) {
                Muted("War history is not available for this clan.")
            } else {
                war.weeks.forEach { w ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(34.dp)) { RankBadge(w.rank) }
                        Column(Modifier.weight(1f)) {
                            Text("Season ${w.season}  \u2022  Week ${w.section + 1}", fontSize = 13.sp)
                            Muted("${w.activePlayers} players  \u2022  ${w.decksUsed} decks", 11)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${w.fame}", fontWeight = FontWeight.Bold)
                            IconText(
                                Ico.Trophy,
                                (if (w.trophyChange >= 0) "+" else "") + "${w.trophyChange}",
                                iconSize = 11.dp,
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

@Composable
private fun RankBadge(rank: Int) {
    when (rank) {
        1 -> AppIcon(Ico.Trophy, iconSize = 24.dp, tint = Color(0xFFFFC107), filled = true)
        2 -> AppIcon(Ico.Trophy, iconSize = 24.dp, tint = Color(0xFF90A4AE), filled = true)
        3 -> AppIcon(Ico.Trophy, iconSize = 24.dp, tint = Color(0xFFCD7F32), filled = true)
        else -> Text("#$rank", fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

// ================================================================ ANALYTICS PAGE

internal fun LazyListScope.analyticsItems(
    vm: MainViewModel,
    clan: Clan,
    war: WarData?,
    a: Analytics,
    hist: List<Snapshot>,
    all: List<MemberView>
) {
    item { Column(Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) { WarAnalytics(clan, war) } }
    item { Column(Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) { WarHistoryTable(vm, clan, war) } }
    item { Column(Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) { LeadershipAnalytics(all) } }
    item { Column(Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) { DonationAnalytics(a) } }
    item { Column(Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) { ActivityAnalytics(a) } }
    item { Column(Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) { TrophyAnalytics(a) } }
    if (hist.size >= 2) {
        item { Column(Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) { HistoryTrends(hist) } }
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
        val labels = weeks.map { weekLabel(it) }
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
        if (best != null) InfoRow("Best war", "${weekLabel(best)} (${best.fame})")
        if (worst != null) InfoRow("Weakest war", "${weekLabel(worst)} (${worst.fame})")
        InfoRow("Trophy change (last $n wars)", weeks.sumOf { it.trophyChange }.let { (if (it >= 0) "+" else "") + it })
        FinishRow(war.weeks)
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

// ---------------------------------------------------------------- all players: war history table

private val NAME_W = 108.dp
private val CELL_W = 46.dp
private val ROW_H = 32.dp

private data class TableRow(val name: String, val values: List<Int?>, val total: Int)

@Composable
private fun WarHistoryTable(vm: MainViewModel, clan: Clan, war: WarData?) {
    val open = vm.warTableOpen
    val n = war?.weeks?.size ?: 0
    Panel {
        Row(
            Modifier.fillMaxWidth().clickable { vm.warTableOpen = !vm.warTableOpen },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                PanelTitle("All players: war history")
                Muted(
                    if (n > 0) "Last $n wars  \u2022  tap to ${if (open) "hide" else "show"}"
                    else "Not available for this clan",
                    11
                )
            }
            AppIcon(if (open) Ico.ChevronUp else Ico.ChevronDown, iconSize = 22.dp)
        }
        if (open && war != null && n > 0) WarTable(vm, clan, war)
    }
}

@Composable
private fun WarTable(vm: MainViewModel, clan: Clan, war: WarData) {
    val metric = vm.warTableMetric
    val weeks = war.weeks                                   // newest first
    val rows = remember(clan, war, metric) {
        clan.memberList.orEmpty().map { m ->
            val cells = war.memberWeeks[m.tag].orEmpty()
            val values: List<Int?> = weeks.indices.map { i ->
                cells.getOrNull(i)?.let { c -> if (metric == 0) c.fame else c.decks }
            }
            TableRow(m.name, values, values.sumOf { it ?: 0 })
        }.sortedByDescending { it.total }
    }
    val maxCell = remember(rows) {
        (rows.maxOfOrNull { r -> r.values.maxOfOrNull { it ?: 0 } ?: 0 } ?: 1).coerceAtLeast(1)
    }
    val maxTotal = remember(rows) { (rows.maxOfOrNull { it.total } ?: 1).coerceAtLeast(1) }

    Row(
        Modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(selected = metric == 0, onClick = { vm.warTableMetric = 0 }, label = { Text("War fame") })
        FilterChip(selected = metric == 1, onClick = { vm.warTableMetric = 1 }, label = { Text("Decks used") })
    }

    // names stay fixed on the left, the weeks scroll sideways, so it fits narrow phones
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))) {
        Column(Modifier.width(NAME_W)) {
            HeaderCell("Player", NAME_W, left = true)
            rows.forEach { r -> NameCell(r.name) }
        }
        Column(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
            Row {
                HeaderCell("\u03A3", CELL_W)
                weeks.forEach { w -> HeaderCell(weekLabel(w), CELL_W) }
            }
            rows.forEach { r ->
                Row {
                    ValueCell(r.total, maxTotal, bold = true)
                    r.values.forEach { v -> ValueCell(v, maxCell) }
                }
            }
        }
    }
    Muted("\u03A3 = total.  \u2013 = did not play that war.  Headers are season-week. Newest war first; scroll sideways for older wars. Current members only.", 11)
}

@Composable
private fun HeaderCell(text: String, width: Dp, left: Boolean = false) {
    Box(
        Modifier.width(width).height(ROW_H),
        contentAlignment = if (left) Alignment.CenterStart else Alignment.Center
    ) {
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun NameCell(name: String) {
    Box(Modifier.width(NAME_W).height(ROW_H), contentAlignment = Alignment.CenterStart) {
        Text(name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ValueCell(v: Int?, max: Int, bold: Boolean = false) {
    val bg = if (v == null || v == 0) {
        Color.Transparent
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.10f + 0.40f * (v.toFloat() / max))
    }
    Box(Modifier.width(CELL_W).height(ROW_H).background(bg), contentAlignment = Alignment.Center) {
        Text(
            if (v == null) "\u2013" else "$v",
            fontSize = 11.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (v == null) 0.4f else 1f)
        )
    }
}

// ---------------------------------------------------------------- finishes (one container per war)

@Composable
private fun FinishRow(weeks: List<WeekSummary>) {          // newest first
    Muted("Finishes (newest first, scroll sideways)")
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        weeks.forEach { w ->
            val tint = when (w.rank) {
                1 -> Color(0xFFFFC107)
                2 -> Color(0xFF90A4AE)
                3 -> Color(0xFFCD7F32)
                else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
            }
            val shape = RoundedCornerShape(10.dp)
            Column(
                Modifier
                    .width(54.dp)
                    .clip(shape)
                    .background(tint.copy(alpha = 0.16f))
                    .border(1.dp, tint.copy(alpha = 0.6f), shape)
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "#${w.rank}", fontSize = 16.sp, fontWeight = FontWeight.Black,
                    color = if (w.rank <= 3) tint else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    weekLabel(w), fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
                Text(
                    (if (w.trophyChange >= 0) "+" else "") + w.trophyChange,
                    fontSize = 9.sp,
                    color = if (w.trophyChange >= 0) Color(0xFF22C55E) else Color(0xFFEF4444)
                )
            }
        }
    }
}

// ---------------------------------------------------------------- leaders, co-leaders, elders

@Composable
private fun LeadershipAnalytics(all: List<MemberView>) {
    val roles = remember(all) { roleSummaries(all) }
    val staff = remember(all) {
        all.filter { roleRank(it.m.role) <= 2 }
            .sortedWith(compareBy<MemberView> { roleRank(it.m.role) }.thenByDescending { it.mvpScore })
    }
    val now = remember(all) { System.currentTimeMillis() }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Panel {
            PanelTitle("Leadership")
            if (staff.isEmpty()) {
                Muted("No leader, co-leaders or elders found.")
                return@Panel
            }
            RoleRow("Role", "#", "MVP", "Donated", "War", "Trophies", header = true)
            roles.forEach { r ->
                RoleRow(r.label, "${r.count}", "${r.avgMvp}", "${r.avgDonated}", "${r.avgWar}", "${r.avgTrophies}")
            }
            Muted("Average per person. MVP is out of 100, donated is this week, war is fame over the last 5 wars.", 10)

            val rest = all.filter { roleRank(it.m.role) > 2 }
            val staffAvg = staff.sumOf { it.mvpScore } / staff.size
            InfoRow(
                "Leadership average MVP",
                "$staffAvg" + if (rest.isNotEmpty()) "  (members ${rest.sumOf { it.mvpScore } / rest.size})" else ""
            )
            staff.maxByOrNull { it.mvpScore }?.let { InfoRow("Best MVP in leadership", "${it.m.name} (${it.mvpScore})") }
            val inactive = staff.filter { v ->
                val t = parseApiTime(v.m.lastSeen)
                t != null && (now - t) / 86_400_000L >= 7
            }
            InfoRow("Leadership inactive 7+ days", "${inactive.size}")
            if (inactive.isNotEmpty()) Text(inactive.joinToString(", ") { it.m.name }, fontSize = 12.sp)
        }

        if (staff.isNotEmpty()) {
            Panel {
                PanelTitle("Leaders, co-leaders and elders")
                staff.forEachIndexed { i, v ->
                    if (i > 0) Spacer(Modifier.height(6.dp))
                    StaffRow(v)
                }
            }
        }
    }
}

@Composable
private fun RoleRow(a: String, b: String, c: String, d: String, e: String, f: String, header: Boolean = false) {
    val color = if (header) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    val weight = if (header) FontWeight.Bold else FontWeight.Normal
    Row(Modifier.fillMaxWidth().padding(vertical = if (header) 5.dp else 3.dp)) {
        Text(a, Modifier.weight(1.5f), fontSize = 11.sp, color = color, fontWeight = weight, maxLines = 1)
        listOf(b, c, d, e, f).forEach {
            Text(
                it, Modifier.weight(1f), fontSize = 11.sp, color = color, fontWeight = weight,
                textAlign = TextAlign.End, maxLines = 1
            )
        }
    }
}

@Composable
private fun StaffRow(v: MemberView) {
    val m = v.m
    val soft = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(m.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(
                roleLabel(m.role), fontSize = 11.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth((v.mvpScore / 100f).coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
            Spacer(Modifier.width(8.dp))
            Text("MVP ${v.mvpScore}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconText(Ico.ArrowUp, "${m.donations}", iconSize = 11.dp, fontSize = 11.sp, color = soft)
            IconText(Ico.Swords, "${v.warFame}", iconSize = 11.dp, fontSize = 11.sp, color = soft)
            Text("seen ${lastSeenText(m.lastSeen)}", fontSize = 11.sp, color = soft)
        }
    }
}
