package com.example.clashapp

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage

@Composable
fun ClanTab(vm: MainViewModel) {
    val clanState by vm.clan.collectAsStateWithLifecycle()
    val warState by vm.war.collectAsStateWithLifecycle()
    val liveState by vm.live.collectAsStateWithLifecycle()
    val hist by vm.history.collectAsStateWithLifecycle()
    val weeklyHist by vm.weeklyHistory.collectAsStateWithLifecycle()

    val clan = clanState.dataOrNull()
    val war = warState.dataOrNull()

    // derived data is cached between recompositions
    val donTotals = remember(hist, clan) {
        donationTotals(hist, System.currentTimeMillis() - 28L * 86_400_000L, clan?.memberList.orEmpty())
    }
    val all = remember(clan, war, donTotals) {
        if (clan == null) emptyList() else buildMembers(clan, war, donTotals)
    }
    val sorted = remember(all, vm.sort) { sortMembers(all, vm.sort) }
    val analytics = remember(clan) { clan?.let { computeAnalytics(it, System.currentTimeMillis()) } }

    // live war data is only fetched when the War page is actually open
    LaunchedEffect(clan?.tag, vm.clanPage) {
        if (clan != null && (vm.clanPage == 1 || vm.clanPage == PAGE_MVP)) vm.loadLive()
    }

    val starredClans = vm.stars.filter { it.isClan }
    val collapse = remember { CollapseState() }
    LaunchedEffect(clanState) { collapse.offset = 0f }

    if (clanState == Load.Idle) {
        CenteredSearch(
            title = "Find a clan",
            hint = "Clan tag (e.g. #L2Y2L2PC)",
            value = vm.clanInput,
            onValue = { vm.clanInput = it },
            onGo = { vm.searchClan(force = true) },
            starred = starredClans,
            onPick = { vm.openClan(it.tag) }
        )
    } else {
        SearchScaffold(
            state = collapse,
            searchBar = {
                CompactSearch(
                    hint = "Clan tag",
                    value = vm.clanInput,
                    onValue = { vm.clanInput = it },
                    onGo = { vm.searchClan(force = true) },
                    starred = starredClans,
                    onPick = { vm.openClan(it.tag) }
                )
            },
            topActionsHeight = 0.dp,
            topActions = {
                clan?.let { ClanActionControls(it, vm) }
            }
        ) { pad ->
            PullRefresh(
                refreshing = vm.refreshing,
                onRefresh = { vm.pullRefreshClan() },
                topInset = pad.calculateTopPadding()
            ) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = pad) {
                    when (val s = clanState) {
                        Load.Idle -> {}
                        Load.Loading -> item {
                            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                BoxLoader(size = 44.dp)
                            }
                        }
                        is Load.Error -> item {
                            Text(s.message, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
                        }
                        is Load.Success -> {
                            val c = s.data
                            item { ClanHeader(c, vm) }
                            item { ClanStats(c) }
                            item { PageTabs(vm) }
                            when (vm.clanPage) {
                                0 -> overviewItems(vm, all, sorted, war != null, donTotals != null, warState)
                                PAGE_MVP -> mvpItems(vm, c, all, war != null, donTotals != null, liveState)
                                1 -> warItems(liveState, war, c.tag, onOpenClan = { vm.openClan(it) }) {
                                    vm.clanInput = c.tag
                                    vm.loadLive(force = true)
                                }
                                2 -> {
                                    if (analytics != null) analyticsItems(vm, c, war, analytics, hist, all)
                                }
                                3 -> historyItems(vm, c, hist, weeklyHist)
                                else -> copyItems(vm, sorted, war != null)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- pinned clan actions

@Composable
private fun ClanActionControls(c: Clan, vm: MainViewModel) {
    val cs = MaterialTheme.colorScheme
    val starred = vm.isStarred(c.tag, true)
    var moreOpen by remember(c.tag) { mutableStateOf(false) }

    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(13.dp))
                .background(cs.surface.copy(alpha = 0.94f))
                .border(1.dp, cs.onSurface.copy(alpha = 0.12f), RoundedCornerShape(13.dp))
                .clickable {
                    vm.clanInput = c.tag
                    vm.searchClan(force = true)
                },
            contentAlignment = Alignment.Center
        ) {
            AppIcon(Ico.Refresh, iconSize = 18.dp, tint = cs.primary)
        }
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(13.dp))
                .background(cs.surface.copy(alpha = 0.94f))
                .border(1.dp, cs.onSurface.copy(alpha = 0.12f), RoundedCornerShape(13.dp))
                .clickable { vm.toggleStar(c.tag, c.name, true) },
            contentAlignment = Alignment.Center
        ) {
            AppIcon(Ico.Star, iconSize = 18.dp, tint = if (starred) cs.primary else cs.onSurface.copy(alpha = 0.72f), filled = starred)
        }
        Box {
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(13.dp))
                    .background(cs.surface.copy(alpha = 0.94f))
                    .border(1.dp, cs.onSurface.copy(alpha = 0.12f), RoundedCornerShape(13.dp))
                    .clickable { moreOpen = true },
                contentAlignment = Alignment.Center
            ) {
                Text("⋮", fontSize = 23.sp, color = cs.onSurface, fontWeight = FontWeight.Bold)
            }
            val menuShape = RoundedCornerShape(16.dp)
            DropdownMenu(
                expanded = moreOpen,
                onDismissRequest = { moreOpen = false },
                modifier = Modifier.widthIn(min = 176.dp).clip(menuShape)
                    .background(cs.surface)
                    .border(1.dp, cs.onSurface.copy(alpha = 0.12f), menuShape)
            ) {
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(Ico.Save, iconSize = 17.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Save now")
                        }
                    },
                    onClick = {
                        moreOpen = false
                        vm.saveSnapshotNow()
                    }
                )
            }
        }
    }
}

// ================================================================ header

@Composable
private fun ClanHeader(c: Clan, vm: MainViewModel) {
    var descriptionExpanded by remember(c.tag) { mutableStateOf(false) }
    val description = c.description?.trim().orEmpty()
    val hasDescription = description.isNotEmpty()
    val cs = MaterialTheme.colorScheme

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(cs.surface)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val badge = c.badgeUrls?.large ?: c.badgeUrls?.medium ?: c.badgeUrls?.small
            if (badge != null) {
                AsyncImage(model = badge, contentDescription = c.name, modifier = Modifier.size(58.dp))
            } else {
                Box(
                    Modifier.size(58.dp).clip(RoundedCornerShape(16.dp)).background(cs.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Text(c.name.take(1).uppercase(), fontSize = 28.sp, fontWeight = FontWeight.Black, color = cs.onPrimary)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(c.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                Text(c.tag, fontSize = 12.sp, color = cs.onSurface.copy(alpha = 0.62f), maxLines = 1)
                val metadata = listOfNotNull(c.location?.name, c.type?.let { "Join: $it" }).joinToString("  •  ")
                if (metadata.isNotBlank()) {
                    Text(metadata, fontSize = 11.sp, color = cs.secondary, maxLines = 2)
                }
            }
        }

        if (hasDescription) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    description,
                    color = cs.onSurface.copy(alpha = 0.78f),
                    fontSize = 12.sp,
                    maxLines = if (descriptionExpanded) Int.MAX_VALUE else 3
                )
                if (description.length > 130) {
                    TextButton(
                        onClick = { descriptionExpanded = !descriptionExpanded },
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp)
                    ) {
                        Text(if (descriptionExpanded) "Read less" else "Read more", fontSize = 12.sp)
                    }
                }
            }
        }

    }
}

@Composable
private fun ClanStats(c: Clan) {
    val cs = MaterialTheme.colorScheme
    val stats = listOf(
        "Clan score" to "${c.clanScore}",
        "War trophies" to "${c.clanWarTrophies}",
        "Donations / week" to "${c.donationsPerWeek}",
        "Required trophies" to "${c.requiredTrophies}"
    )
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(cs.surface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PanelTitle("Clan statistics")
        stats.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (label, value) ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(13.dp))
                            .background(cs.onSurface.copy(alpha = 0.055f))
                            .padding(horizontal = 11.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = cs.secondary, maxLines = 1)
                        Text(label, fontSize = 11.sp, color = cs.onSurface.copy(alpha = 0.68f), maxLines = 2)
                    }
                }
            }
        }
    }
}

@Composable
private fun PageTabs(vm: MainViewModel) {
    val pages = listOf(0 to "Overview", PAGE_MVP to "MVP", 1 to "War", 2 to "Analytics", 3 to "History", 4 to "Copy")
    ScrollableTabRow(
        selectedTabIndex = pages.indexOfFirst { it.first == vm.clanPage }.coerceAtLeast(0),
        edgePadding = 8.dp,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        pages.forEach { (id, title) ->
            Tab(
                selected = vm.clanPage == id,
                onClick = {
                    if (id == PAGE_MVP && vm.clanPage != PAGE_MVP) vm.mvpMode = 0   // always start with this week
                    vm.clanPage = id
                },
                text = { Text(title) }
            )
        }
    }
}

// ================================================================ overview page

private fun LazyListScope.overviewItems(
    vm: MainViewModel,
    all: List<MemberView>,
    sorted: List<MemberView>,
    hasWar: Boolean,
    hasHist: Boolean,
    warState: Load<WarData>
) {
    item { WarNote(warState, hasHist) }
    item {
        TopPerformers(
            all, hasWar, hasHist,
            onOpen = { vm.openPlayer(it) },
            onOpenMvp = { vm.openClanPage(PAGE_MVP) }
        )
    }
    item { SortChips(vm) }
    item {
        Text(
            "Members (${sorted.size})  \u2022  tap a name for the profile, the arrow for details",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
        )
    }
    itemsIndexed(sorted, key = { _, v -> v.m.tag }) { i, v ->
        MemberRow(
            pos = i + 1,
            v = v,
            key = vm.sort,
            expanded = vm.expandedTag == v.m.tag,
            hasWar = hasWar,
            hasHist = hasHist,
            onOpen = { vm.openPlayer(v.m.tag) },
            onToggle = { vm.expandedTag = if (vm.expandedTag == v.m.tag) null else v.m.tag }
        )
    }
    item { Spacer(Modifier.height(16.dp)) }
}

@Composable
private fun WarNote(warState: Load<WarData>, hasHist: Boolean) {
    val war = when (warState) {
        Load.Idle -> ""
        Load.Loading -> "Loading war log\u2026"
        is Load.Error -> "${warState.message} MVP score uses donations only."
        is Load.Success -> "War data: last ${warState.data.weeksCounted} weeks"
    }
    val don = if (hasHist) "Donations: saved history (28 days)" else "Donations: current week"
    Text(
        listOf(war, don).filter { it.isNotEmpty() }.joinToString("  \u2022  "),
        fontSize = 11.sp,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
    )
}

@Composable
private fun TopPerformers(
    all: List<MemberView>,
    hasWar: Boolean,
    hasHist: Boolean,
    onOpen: (String) -> Unit,
    onOpenMvp: () -> Unit
) {
    if (all.isEmpty()) return
    val mvp = topBy(all) { it.mvpScore } ?: return
    val topDonor = topBy(all) { it.m.donations } ?: return
    val topTrophies = topBy(all) { it.m.trophies } ?: return
    val topWar = if (hasWar) topBy(all) { it.warFame } else null

    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Top performers", fontSize = 18.sp, fontWeight = FontWeight.Bold)

        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.horizontalGradient(listOf(Color(0xFF7C3AED), Color(0xFF059669))))
                .clickable { onOpenMvp() }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(Ico.Crown, iconSize = 18.dp, tint = Color.White, filled = true)
                Spacer(Modifier.width(8.dp))
                Text(
                    "MOST VALUABLE MEMBER", fontSize = 11.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 2.sp, color = Color.White
                )
            }
            Text(mvp.m.name, fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color.White)
            Text("Score ${mvp.mvpScore}/100", color = Color.White, fontWeight = FontWeight.SemiBold)
            // the same number the member list shows, plus the longer tracked total that the score uses
            Text(
                "${mvp.m.donations} cards donated this week" +
                    if (hasHist) "  \u2022  ${mvp.donBasis} tracked over 28 days" else "",
                color = Color.White
            )
            if (hasWar) {
                Text(
                    "${mvp.warFame} war fame  \u2022  ${mvp.warDecks} decks in ${mvp.warWeeks} active week(s)",
                    fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f)
                )
            }
            val src = if (hasHist) "tracked 28-day donations" else "this week's donations"
            Text(
                if (hasWar) "Score = 40% $src + 60% war fame (last 5 wars)"
                else "Score = $src only (war log unavailable)",
                fontSize = 10.sp, color = Color.White.copy(alpha = 0.7f)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "See the full MVP ranking", fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.9f)
                )
                Spacer(Modifier.width(2.dp))
                AppIcon(Ico.ChevronRight, iconSize = 14.dp, tint = Color.White.copy(alpha = 0.9f))
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MiniCard(Ico.Gift, "Top donor", topDonor.m.name, "${topDonor.m.donations}", Modifier.weight(1f)) {
                onOpen(topDonor.m.tag)
            }
            if (topWar != null) {
                MiniCard(Ico.Swords, "Top war", topWar.m.name, "${topWar.warFame}", Modifier.weight(1f)) {
                    onOpen(topWar.m.tag)
                }
            }
            MiniCard(Ico.Trophy, "Top trophies", topTrophies.m.name, "${topTrophies.m.trophies}", Modifier.weight(1f)) {
                onOpen(topTrophies.m.tag)
            }
        }
    }
}

@Composable
private fun MiniCard(
    icon: Ico, title: String, name: String, value: String,
    modifier: Modifier = Modifier, onClick: () -> Unit
) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        IconText(
            icon, title, iconSize = 13.dp, fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )
        Text(name, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, textAlign = TextAlign.Center)
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.secondary)
    }
}

@Composable
private fun SortChips(vm: MainViewModel) {
    Column {
        Text(
            "Sort by", fontSize = 12.sp,
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(SortKey.values().toList()) { k ->
                FilterChip(
                    selected = vm.sort == k,
                    onClick = { vm.sort = k },
                    label = { Text(k.label) }
                )
            }
        }
    }
}

@Composable
private fun MemberRow(
    pos: Int,
    v: MemberView,
    key: SortKey,
    expanded: Boolean,
    hasWar: Boolean,
    hasHist: Boolean,
    onOpen: () -> Unit,
    onToggle: () -> Unit
) {
    val m = v.m
    val (value, label) = metricFor(v, key)
    val rowShape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clip(rowShape)
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier.weight(1f).clickable(onClick = onOpen).padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "#$pos", Modifier.width(38.dp), fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Column(Modifier.weight(1f)) {
                    Text(m.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    val soft = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(roleLabel(m.role), fontSize = 11.sp, color = soft, maxLines = 1)
                        Spacer(Modifier.width(8.dp))
                        IconText(Ico.ArrowUp, "${m.donations}", iconSize = 11.dp, fontSize = 11.sp, color = soft)
                        Spacer(Modifier.width(6.dp))
                        IconText(Ico.ArrowDown, "${m.donationsReceived}", iconSize = 11.dp, fontSize = 11.sp, color = soft)
                        Spacer(Modifier.width(6.dp))
                        IconText(Ico.Swords, "${v.warFame}", iconSize = 11.dp, fontSize = 11.sp, color = soft)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                    Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                }
            }
            Box(
                Modifier.clickable(onClick = onToggle).padding(horizontal = 14.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                AppIcon(if (expanded) Ico.ChevronUp else Ico.ChevronDown, iconSize = 22.dp)
            }
        }
        if (expanded) MemberDetails(v, hasWar, hasHist, onOpen)
    }
}

@Composable
private fun MemberDetails(v: MemberView, hasWar: Boolean, hasHist: Boolean, onOpen: () -> Unit) {
    val m = v.m
    Column(
        Modifier.fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, bottom = 12.dp, top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
        Spacer(Modifier.height(2.dp))
        InfoRow("Tag", m.tag)
        InfoRow("Role", roleLabel(m.role))
        m.arena?.name?.let { InfoRow("Arena", it) }
        InfoRow("Last seen", lastSeenText(m.lastSeen))
        InfoRow(
            "Clan rank",
            "#${m.clanRank}" + if (m.previousClanRank > 0) " (was #${m.previousClanRank})" else ""
        )
        InfoRow("Donated / received (week)", "${m.donations} / ${m.donationsReceived}")
        val ratio = if (m.donationsReceived > 0) "%.2f".format(m.donations.toDouble() / m.donationsReceived) else "-"
        InfoRow("Donation ratio", ratio)
        if (hasHist) InfoRow("Donated (28 days, saved)", "${v.donBasis}")
        if (hasWar) {
            InfoRow("War fame (5 weeks)", "${v.warFame}")
            InfoRow("War decks used", "${v.warDecks}")
            InfoRow("Active war weeks", "${v.warWeeks} / 5")
            val avg = if (v.warWeeks > 0) v.warFame / v.warWeeks else 0
            InfoRow("Avg fame per active week", "$avg")
        }
        InfoRow("MVP score", "${v.mvpScore} / 100")
        TextButton(onClick = onOpen) {
            Text("Open full profile")
            Spacer(Modifier.width(4.dp))
            AppIcon(Ico.ChevronRight, iconSize = 16.dp)
        }
    }
}

// ================================================================ copy page

private fun copyToClipboard(
    clipboard: androidx.compose.ui.platform.ClipboardManager,
    context: android.content.Context,
    text: String
) {
    clipboard.setText(AnnotatedString(text))
    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
}

private fun LazyListScope.copyItems(vm: MainViewModel, sorted: List<MemberView>, hasWar: Boolean) {
    item { CopyControls(sorted, vm, hasWar) }
    item { SortChips(vm) }
    items(sorted, key = { it.m.tag }) { v ->
        CopyRow(v, vm.selectedTags.contains(v.m.tag), hasWar) { vm.toggleSelected(v.m.tag) }
    }
    item { Spacer(Modifier.height(16.dp)) }
}

@Composable
private fun CopyControls(rows: List<MemberView>, vm: MainViewModel, hasWar: Boolean) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val withWar = vm.copyIncludeWar && hasWar
    val selected = rows.filter { it.m.tag in vm.selectedTags }

    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Copy member data", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(
            "Tick the players you want, then copy. Name, cards donated and cards received" +
                if (hasWar) ", plus war data if you switch it on." else ".",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !vm.copyAsTsv,
                onClick = { vm.copyAsTsv = false },
                label = { Text("Plain text") }
            )
            FilterChip(
                selected = vm.copyAsTsv,
                onClick = { vm.copyAsTsv = true },
                label = { Text("Spreadsheet (tabs)") }
            )
        }
        SwitchRow(
            title = "Include war data",
            desc = if (hasWar) "War fame, decks used and active weeks (last 5 wars)" else "War log not available for this clan",
            checked = withWar,
            enabled = hasWar
        ) { vm.copyIncludeWar = it }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { vm.selectAll(rows.map { it.m.tag }) },
                modifier = Modifier.weight(1f)
            ) { Text("Select all") }
            OutlinedButton(
                onClick = { vm.clearSelection() },
                modifier = Modifier.weight(1f)
            ) { Text("Clear") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { copyToClipboard(clipboard, context, buildCopyText(selected, vm.copyAsTsv, withWar)) },
                enabled = selected.isNotEmpty(),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                AppIcon(Ico.Copy, iconSize = 16.dp)
                Spacer(Modifier.width(6.dp))
                Text("Copy selected (${selected.size})", maxLines = 1)
            }
            FilledTonalButton(
                onClick = { copyToClipboard(clipboard, context, buildCopyText(rows, vm.copyAsTsv, withWar)) },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) { Text("Copy all (${rows.size})", maxLines = 1) }
        }
    }
}

@Composable
private fun CopyRow(v: MemberView, checked: Boolean, hasWar: Boolean, onToggle: () -> Unit) {
    val m = v.m
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onToggle)
            .padding(end = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(m.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(
                "Donated ${m.donations}  \u2022  Received ${m.donationsReceived}" +
                    if (hasWar) "  \u2022  War fame ${v.warFame} (${v.warDecks} decks)" else "",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
        }
    }
}
