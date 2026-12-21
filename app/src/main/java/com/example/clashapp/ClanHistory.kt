package com.example.clashapp

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal fun LazyListScope.historyItems(vm: MainViewModel, clan: Clan, hist: List<Snapshot>) {
    item { Column(Modifier.padding(16.dp)) { HistorySummary(vm, hist) } }
    item { Column(Modifier.padding(horizontal = 16.dp)) { SaveOptions(vm) } }
    if (hist.size >= 2) {
        item { Column(Modifier.padding(16.dp)) { MemberTrend(vm, clan, hist) } }
    }
    if (hist.isNotEmpty()) {
        item {
            Text(
                "Saved snapshots (newest first)", fontSize = 16.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp)
            )
        }
        items(hist.asReversed().take(40), key = { it.time }) { snap -> SnapshotRow(vm, snap) }
        item { ClearHistory(vm) }
    }
    item { Spacer(Modifier.height(16.dp)) }
}

@Composable
private fun HistorySummary(vm: MainViewModel, hist: List<Snapshot>) {
    Panel {
        PanelTitle("Saved data")
        if (hist.isEmpty()) {
            Muted("No snapshots saved for this clan yet. Save one now, or turn on background updates in Settings (clan must be starred).")
        } else {
            InfoRow("Snapshots", "${hist.size}")
            InfoRow("Oldest", fmtDate(hist.first().time))
            InfoRow("Latest", fmtDate(hist.last().time))
        }
        Button(onClick = { vm.saveSnapshotNow() }, modifier = Modifier.fillMaxWidth()) {
            AppIcon(Ico.Save, iconSize = 18.dp)
            Spacer(Modifier.width(8.dp))
            Text("Save snapshot now")
        }
        Muted("With 2 or more snapshots that include donations, the MVP score uses your tracked donations over the last 28 days instead of just this week.", 11)
    }
}

@Composable
private fun SaveOptions(vm: MainViewModel) {
    val s = vm.settings
    Panel {
        PanelTitle("What to save")
        SwitchRow("Member trophies", null, s.saveTrophies) { vm.updateSettings(s.copy(saveTrophies = it)) }
        SwitchRow("Donations given and received", "Needed for the 28-day MVP donations", s.saveDonations) {
            vm.updateSettings(s.copy(saveDonations = it))
        }
        SwitchRow("War participation", "Fame and decks used over the last 5 weeks", s.saveWar) {
            vm.updateSettings(s.copy(saveWar = it))
        }
        SwitchRow("Clan stats", "Score, war trophies, member count", s.saveClanStats) {
            vm.updateSettings(s.copy(saveClanStats = it))
        }
        Spacer(Modifier.height(4.dp))
        RetentionChips(vm)
        Muted("Older data is thinned automatically: everything for 24 hours, hourly for a week, then one per day. That keeps \"Forever\" small.", 11)
    }
}

@Composable
private fun MemberTrend(vm: MainViewModel, clan: Clan, hist: List<Snapshot>) {
    Panel {
        PanelTitle("Member trend")
        var open by remember { mutableStateOf(false) }
        val members = clan.memberList.orEmpty()
        val selTag = vm.trendTag ?: TREND_ALL
        val selName = if (selTag == TREND_ALL) {
            "All players (combined)"
        } else {
            members.firstOrNull { it.tag == selTag }?.name ?: "Select member"
        }

        Box {
            OutlinedButton(onClick = { open = true }) {
                Text(selName)
                Spacer(Modifier.width(6.dp))
                AppIcon(Ico.ChevronDown, iconSize = 16.dp)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(
                    text = { Text("All players (combined)", fontWeight = FontWeight.Bold) },
                    onClick = {
                        vm.trendTag = TREND_ALL
                        open = false
                    }
                )
                members.sortedBy { it.name.lowercase() }.forEach { mem ->
                    DropdownMenuItem(
                        text = { Text(mem.name) },
                        onClick = {
                            vm.trendTag = mem.tag
                            open = false
                        }
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Trophies", "Donated", "War fame").forEachIndexed { i, title ->
                FilterChip(
                    selected = vm.trendMetric == i,
                    onClick = { vm.trendMetric = i },
                    label = { Text(title) }
                )
            }
        }
        val series = memberSeries(hist, selTag, vm.trendMetric).takeLast(12)
        if (series.size < 2) {
            Muted("Not enough saved data for this selection and metric.")
        } else {
            LineChart(series.map { it.second }, series.map { fmtShort(it.first) })
            val first = series.first()
            val last = series.last()
            val d = last.second - first.second
            Muted(
                "Latest ${last.second}  \u2022  " + (if (d >= 0) "+" else "") + "$d since ${fmtShort(first.first)}",
                11
            )
            if (selTag == TREND_ALL) {
                Muted("Combined = the sum of every saved member at each snapshot, so members joining or leaving change it.", 11)
            }
            if (vm.trendMetric == 1) {
                Muted("Donations reset weekly, so the line shows the weekly total so far at each save.", 11)
            }
        }
    }
}

@Composable
private fun SnapshotRow(vm: MainViewModel, snap: Snapshot) {
    val open = vm.expandedSnap == snap.time
    val hasTrophies = snap.members.orEmpty().any { it.trophies != null }
    val hasDonations = snap.members.orEmpty().any { it.donations != null }
    val hasWar = snap.members.orEmpty().any { it.warFame != null }
    val soft = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { vm.expandedSnap = if (open) null else snap.time }
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(fmtDate(snap.time), fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    snap.memberCount?.let { IconText(Ico.Users, "$it", iconSize = 12.dp, fontSize = 11.sp, color = soft) }
                    if (hasTrophies) AppIcon(Ico.Trophy, iconSize = 12.dp, tint = soft)
                    if (hasDonations) AppIcon(Ico.Gift, iconSize = 12.dp, tint = soft)
                    if (hasWar) AppIcon(Ico.Swords, iconSize = 12.dp, tint = soft)
                    if (!hasTrophies && !hasDonations && !hasWar && snap.memberCount == null) {
                        Text("no data", fontSize = 11.sp, color = soft)
                    }
                }
            }
            AppIcon(if (open) Ico.ChevronUp else Ico.ChevronDown, iconSize = 20.dp)
        }
        if (open) {
            Column(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                snap.clanScore?.let { InfoRow("Clan score", "$it") }
                snap.warTrophies?.let { InfoRow("War trophies", "$it") }
                snap.memberCount?.let { InfoRow("Members", "$it") }
                snap.weeksCounted?.let { InfoRow("War weeks counted", "$it") }
                val rows = snap.members.orEmpty().sortedByDescending { it.trophies ?: it.donations ?: it.warFame ?: 0 }
                rows.forEach { m ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(m.name, Modifier.weight(1f), fontSize = 12.sp, maxLines = 1)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            m.trophies?.let { IconText(Ico.Trophy, "$it", iconSize = 11.dp, fontSize = 11.sp, color = soft) }
                            m.donations?.let { d ->
                                IconText(Ico.ArrowUp, "$d", iconSize = 11.dp, fontSize = 11.sp, color = soft)
                                IconText(Ico.ArrowDown, "${m.received ?: 0}", iconSize = 11.dp, fontSize = 11.sp, color = soft)
                            }
                            m.warFame?.let { IconText(Ico.Swords, "$it", iconSize = 11.dp, fontSize = 11.sp, color = soft) }
                        }
                    }
                }
                TextButton(onClick = { vm.deleteSnapshot(snap.time) }) {
                    Text("Delete this snapshot", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun ClearHistory(vm: MainViewModel) {
    var confirm by remember { mutableStateOf(false) }
    TextButton(onClick = { confirm = true }, modifier = Modifier.padding(horizontal = 8.dp)) {
        Text("Delete all history for this clan", color = MaterialTheme.colorScheme.error)
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Delete history?") },
            text = { Text("All saved snapshots for this clan will be removed.") },
            confirmButton = {
                TextButton(onClick = { confirm = false; vm.clearClanHistory() }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } }
        )
    }
}

/** Retention picker used on the History page and in Settings. 0 = keep forever. */
@Composable
internal fun RetentionChips(vm: MainViewModel) {
    val s = vm.settings
    Muted("Keep history for")
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(listOf(30, 90, 180, 365, 0)) { d ->
            FilterChip(
                selected = s.retentionDays == d,
                onClick = { vm.updateSettings(s.copy(retentionDays = d)) },
                label = { Text(if (d == 0) "Forever" else "$d days") }
            )
        }
    }
}
