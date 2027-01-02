package com.example.clashapp

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage

private val GREEN = Color(0xFF22C55E)
private val RED = Color(0xFFEF4444)
private val CROWN_BLUE = Color(0xFF3B82F6)
private val CLAN_BLUE = Color(0xFF60A5FA)
private val ELIXIR = Color(0xFFD946EF)

private const val TIP_BATTLES =
    "The latest battles the game lists for this player (usually about 25). Tap a battle to see both decks; " +
        "tap the opponent's name to open their profile. Friendly battles are shown but not counted in the card statistics."
private const val TIP_CARDS =
    "Levels are the in-game levels. Usage and win rates are counted from the recent battles, " +
        "so they describe recent play, not the whole account. Friendlies are not counted."
private const val TIP_PROFILE_HISTORY =
    "Snapshots of this profile saved over time. Battles are kept only as win/loss and trophy change. " +
        "The favourite card, card levels and card usage are never saved."

private fun signed(n: Int) = (if (n >= 0) "+" else "") + n

// ================================================================ war details (inside the details panel)

@Composable
fun WarDetailsSection(p: Player, vm: MainViewModel) {
    val state by vm.playerWar.collectAsStateWithLifecycle()
    val open = vm.warDetailsOpen
    LaunchedEffect(open, p.tag) { if (open) vm.loadPlayerWar() }

    val warShape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(warShape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f), warShape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CollapseHeader(
            title = "War details",
            open = open,
            onToggle = { vm.warDetailsOpen = !vm.warDetailsOpen },
            subtitle = "Clan Wars 2 results from the clan's war log"
        )
        if (open) {
            when (val s = state) {
                Load.Idle, Load.Loading -> BoxLoader(size = 30.dp)
                is Load.Error -> Text(s.message, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                is Load.Success -> WarBody(s.data)
            }
        }
    }
}

@Composable
private fun WarBody(w: PlayerWar) {
    if (w.clanName == null) {
        Muted("Not in a clan, so there are no Clan Wars 2 results.")
        return
    }
    InfoRow("Clan", w.clanName)

    // this week
    val tw = w.thisWeek
    if (tw != null && (tw.fame > 0 || tw.decksUsed > 0)) {
        InfoRow("This week's war fame", "${tw.fame}")
        InfoRow("Decks used (week / today)", "${tw.decksUsed} / ${tw.decksUsedToday} of 4")
    } else {
        Muted("No war activity this week yet.", 11)
    }

    if (w.weeks.isEmpty()) {
        Muted("No war history found for this clan.", 11)
        return
    }

    // one container per war, newest first, scrolls sideways like the clan tables
    Muted("Last ${w.weeks.size} wars (newest first, scroll sideways)", 11)
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        w.weeks.forEachIndexed { i, wk ->
            val cell = w.cells.getOrNull(i)
            val tint = if (cell != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
            val shape = RoundedCornerShape(10.dp)
            Column(
                Modifier
                    .width(58.dp)
                    .clip(shape)
                    .background(tint.copy(alpha = 0.14f))
                    .border(1.dp, tint.copy(alpha = 0.5f), shape)
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(weekLabel(wk), fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                Text(
                    if (cell != null) "${cell.fame}" else "\u2013",
                    fontSize = 14.sp, fontWeight = FontWeight.Bold
                )
                Text(
                    if (cell != null) "${cell.decks} decks" else "did not play",
                    fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), maxLines = 1
                )
            }
        }
    }

    val played = w.cells.filterNotNull()
    InfoRow("Wars played", "${played.size} of ${w.weeks.size}")
    if (played.isNotEmpty()) {
        InfoRow("Total war fame", "${played.sumOf { it.fame }}")
        InfoRow("Average fame per war played", "${played.sumOf { it.fame } / played.size}")
        InfoRow("Decks used in total", "${played.sumOf { it.decks }}")
        val bestIdx = w.cells.indices.maxByOrNull { w.cells[it]?.fame ?: -1 }
        val best = bestIdx?.let { w.cells[it] }
        if (bestIdx != null && best != null && bestIdx < w.weeks.size) {
            InfoRow("Best war", "${weekLabel(w.weeks[bestIdx])} (${best.fame})")
        }
    }
}

// ================================================================ shared pieces

@Composable
fun SubHeader(title: String, subtitle: String?, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.clip(CircleShape).clickable(onClick = onBack).padding(8.dp),
            contentAlignment = Alignment.Center
        ) { AppIcon(Ico.ArrowLeft, iconSize = 24.dp) }
        Spacer(Modifier.width(8.dp))
        Column {
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (subtitle != null) Muted(subtitle, 12)
        }
    }
}

// ================================================================ recent battles

@Composable
fun RecentBattlesPanel(p: Player, vm: MainViewModel, onInfo: (String, String) -> Unit) {
    val state by vm.battles.collectAsStateWithLifecycle()
    val open = vm.battlesOpen
    LaunchedEffect(open, p.tag) { if (open) vm.loadBattles() }

    val views = remember(state, p.tag) { state.dataOrNull()?.let { myBattles(it, p.tag) }.orEmpty() }
    val subtitle = if (views.isEmpty()) {
        "Latest battles with both decks"
    } else {
        "${views.count { it.outcome == Outcome.WIN }}W  " +
            "${views.count { it.outcome == Outcome.LOSS }}L  " +
            "${views.count { it.outcome == Outcome.DRAW }}D in the last ${views.size}"
    }

    Panel {
        CollapseHeader(
            title = "Recent battles",
            open = open,
            onToggle = { vm.battlesOpen = !vm.battlesOpen },
            subtitle = subtitle,
            onInfo = { onInfo("Recent battles", TIP_BATTLES) }
        )
        if (open) {
            when (val s = state) {
                Load.Idle, Load.Loading -> BoxLoader(size = 30.dp)
                is Load.Error -> Text(s.message, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                is Load.Success -> {
                    if (views.isEmpty()) {
                        Muted("No recent battles found.")
                    } else {
                        views.take(5).forEach { v ->
                            val key = v.battle.battleTime ?: ""
                            BattleItem(
                                v,
                                expanded = vm.expandedBattle == key,
                                onToggle = { vm.expandedBattle = if (vm.expandedBattle == key) null else key },
                                onOpenPlayer = { vm.openPlayer(it) }
                            )
                        }
                        if (views.size > 5) {
                            TextButton(onClick = { vm.playerSub = SUB_BATTLES }) {
                                Text("Show all ${views.size} battles")
                                Spacer(Modifier.width(4.dp))
                                AppIcon(Ico.ChevronRight, iconSize = 16.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Page with every battle of the log. */
@Composable
fun AllBattlesPage(p: Player, vm: MainViewModel, pad: PaddingValues) {
    val state by vm.battles.collectAsStateWithLifecycle()
    LaunchedEffect(p.tag) { vm.loadBattles() }
    val views = remember(state, p.tag) { state.dataOrNull()?.let { myBattles(it, p.tag) }.orEmpty() }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = pad.calculateTopPadding() + 8.dp, start = 16.dp, end = 16.dp, bottom = 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            SubHeader(
                "Recent battles", "${p.name}  \u2022  " +
                    "${views.count { it.outcome == Outcome.WIN }}W ${views.count { it.outcome == Outcome.LOSS }}L " +
                    "${views.count { it.outcome == Outcome.DRAW }}D"
            ) { vm.playerSub = 0 }
        }
        when (val s = state) {
            Load.Idle, Load.Loading -> item { BoxLoader(size = 36.dp) }
            is Load.Error -> item { Text(s.message, color = MaterialTheme.colorScheme.error) }
            is Load.Success -> itemsIndexed(views) { _, v ->
                val key = v.battle.battleTime ?: ""
                BattleItem(
                    v,
                    expanded = vm.expandedBattle == key,
                    onToggle = { vm.expandedBattle = if (vm.expandedBattle == key) null else key },
                    onOpenPlayer = { vm.openPlayer(it) }
                )
            }
        }
    }
}

@Composable
private fun BattleItem(v: BattleView, expanded: Boolean, onToggle: () -> Unit, onOpenPlayer: (String) -> Unit) {
    val opp = v.opponents.firstOrNull()
    val soft = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
    val color = when (v.outcome) {
        Outcome.WIN -> GREEN
        Outcome.LOSS -> RED
        Outcome.DRAW -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
    }
    val letter = when (v.outcome) {
        Outcome.WIN -> "W"
        Outcome.LOSS -> "L"
        Outcome.DRAW -> "D"
    }
    val cardShape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f), cardShape),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(color.copy(alpha = 0.14f)).border(1.dp, color.copy(alpha = 0.85f), CircleShape),
                contentAlignment = Alignment.Center
            ) { Text(letter, fontSize = 12.sp, fontWeight = FontWeight.Black, color = color) }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    prettyMode(v.battle.gameMode?.name ?: v.battle.type),
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1
                )
                val ago = v.timeMs?.let { agoText(System.currentTimeMillis() - it) } ?: ""
                Text(
                    "vs ${opp?.name ?: "?"}  \u2022  ${v.me.crowns}-${opp?.crowns ?: 0}  \u2022  $ago",
                    fontSize = 11.sp, color = soft, maxLines = 1
                )
            }
            val tc = v.me.trophyChange
            if (tc != null && tc != 0) {
                IconText(
                    Ico.Trophy, signed(tc), iconSize = 12.dp, fontSize = 12.sp,
                    color = if (tc > 0) GREEN else RED, fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(7.dp))
            AppIcon(if (expanded) Ico.ChevronUp else Ico.ChevronDown, iconSize = 18.dp, tint = soft)
        }
        if (expanded) {
            Box(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) { BattleDetail(v, onOpenPlayer) }
        }
    }
}

/** The opened battle: result, score, both decks side by side. Tapping the opponent's name opens their profile. */
@Composable
private fun BattleDetail(v: BattleView, onOpenPlayer: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val opp = v.opponents.firstOrNull()
    val soft = cs.onSurface.copy(alpha = 0.7f)
    val line = cs.onSurface.copy(alpha = 0.15f)
    val shape = RoundedCornerShape(14.dp)
    val resultColor = when (v.outcome) {
        Outcome.WIN -> GREEN
        Outcome.LOSS -> RED
        Outcome.DRAW -> cs.onSurface.copy(alpha = 0.5f)
    }
    val resultText = when (v.outcome) {
        Outcome.WIN -> "Victory"
        Outcome.LOSS -> "Defeat"
        Outcome.DRAW -> "Draw"
    }
    val ago = v.timeMs?.let { agoText(System.currentTimeMillis() - it) } ?: ""

    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cs.surfaceVariant.copy(alpha = 0.32f))
            .border(1.dp, cs.onSurface.copy(alpha = 0.12f), shape)
    ) {
        Box(Modifier.fillMaxWidth().padding(12.dp)) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    prettyMode(v.battle.gameMode?.name ?: v.battle.type),
                    fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 56.dp)
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppIcon(Ico.Crown, iconSize = 26.dp, tint = CROWN_BLUE, filled = true)
                    Text(
                        "${v.me.crowns}", fontSize = 22.sp, fontWeight = FontWeight.Black,
                        color = if (v.outcome == Outcome.WIN) GREEN else cs.onSurface
                    )
                    Text("-", fontSize = 20.sp, color = soft)
                    Text(
                        "${opp?.crowns ?: 0}", fontSize = 22.sp, fontWeight = FontWeight.Black,
                        color = if (v.outcome == Outcome.LOSS) RED else cs.onSurface
                    )
                    AppIcon(Ico.Crown, iconSize = 26.dp, tint = RED, filled = true)
                }
                AppIcon(Ico.Swords, iconSize = 30.dp, tint = soft)
                if (ago.isNotEmpty()) Text(ago, fontSize = 12.sp, color = soft)
                v.battle.arena?.name?.let { Text(it, fontSize = 13.sp) }
            }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .clip(RoundedCornerShape(50))
                    .background(resultColor)
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) { Text(resultText, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(line))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            SidePane(v.me, Modifier.weight(1f), null)
            Box(Modifier.width(1.dp).fillMaxHeight().background(line))
            SidePane(opp, Modifier.weight(1f)) { opp?.tag?.let(onOpenPlayer) }
        }
    }
}

@Composable
private fun SidePane(side: BattleSide?, modifier: Modifier, onNameClick: (() -> Unit)?) {
    val cs = MaterialTheme.colorScheme
    val soft = cs.onSurface.copy(alpha = 0.7f)
    val cards = side?.cards.orEmpty()
    val costs = cards.mapNotNull { it.elixirCost }
    val avg = if (costs.isEmpty()) null else costs.average()
    val cycle = if (costs.size >= 4) costs.sorted().take(4).sum() else null
    val leaked = side?.elixirLeaked
    val hp = (side?.kingTowerHitPoints ?: 0) + (side?.princessTowersHitPoints?.sum() ?: 0)

    Column(modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .then(
                    if (onNameClick != null) Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onNameClick)
                    else Modifier
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                side?.name ?: "?", fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                color = if (onNameClick != null) cs.primary else cs.onSurface,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (onNameClick != null) {
                Spacer(Modifier.width(2.dp))
                AppIcon(Ico.ChevronRight, iconSize = 16.dp, tint = cs.primary)
            }
        }
        Text(side?.clan?.name ?: "No clan", fontSize = 12.sp, color = CLAN_BLUE, maxLines = 1)

        cards.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                row.forEach { c ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        AsyncImage(
                            model = c.iconUrls?.medium,
                            contentDescription = c.name,
                            modifier = Modifier.fillMaxWidth().aspectRatio(0.85f)
                        )
                        Text("${cardLevel(c.level, c.maxLevel, c.rarity)}", fontSize = 9.sp, color = cs.primary)
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }

        val tower = side?.supportCards.orEmpty().firstOrNull()
        if (tower != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = tower.iconUrls?.medium,
                    contentDescription = tower.name,
                    modifier = Modifier.width(30.dp).aspectRatio(0.85f)
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(tower.name ?: "Tower troop", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text("Level ${cardLevel(tower.level, tower.maxLevel, tower.rarity)}", fontSize = 11.sp, color = soft)
                }
            }
        }

        Row(Modifier.fillMaxWidth()) {
            Box(Modifier.weight(1f)) {
                if (avg != null) IconText(Ico.Droplet, "%.1f".format(avg), iconSize = 14.dp, fontSize = 12.sp, color = ELIXIR, fontWeight = FontWeight.SemiBold)
            }
            Box(Modifier.weight(1f)) {
                if (cycle != null) IconText(Ico.Repeat, "%.1f".format(cycle.toDouble()), iconSize = 14.dp, fontSize = 12.sp, color = soft, fontWeight = FontWeight.SemiBold)
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Box(Modifier.weight(1f)) {
                if (leaked != null) IconText(Ico.Droplet, "%.1f".format(leaked), iconSize = 14.dp, fontSize = 12.sp, color = RED, fontWeight = FontWeight.SemiBold)
            }
            Box(Modifier.weight(1f)) {
                if (hp > 0) IconText(Ico.Heart, "%,d".format(hp), iconSize = 14.dp, fontSize = 12.sp, color = soft, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ================================================================ cards

class CardCellData(
    val icon: String?,
    val name: String,
    val detail: String,
    val topRight: String?,
    val pct: Int,
    val record: String?
)

private class CardBundle(
    val counted: List<BattleView>,
    val mine: Map<String, CardStat>,
    val faced: List<CardStat>
)

@Composable
private fun rememberCardBundle(state: Load<List<Battle>>, tag: String): CardBundle {
    val counted = remember(state, tag) {
        countedBattles(state.dataOrNull()?.let { myBattles(it, tag) }.orEmpty())
    }
    val mine = remember(counted) { myCardStats(counted) }
    val faced = remember(counted) { opponentCardStats(counted) }
    return CardBundle(counted, mine, faced)
}

private fun sortOwned(owned: List<Card>, stats: Map<String, CardStat>, mode: Int): List<Card> = when (mode) {
    0 -> owned.sortedWith(
        compareByDescending<Card> { stats[it.name]?.uses ?: 0 }.thenByDescending { cardLevel(it) }
    )
    1 -> owned.sortedWith(
        compareByDescending<Card> { stats[it.name]?.winPct ?: -1 }.thenByDescending { stats[it.name]?.uses ?: 0 }
    )
    else -> owned.sortedByDescending { cardLevel(it) }
}

private fun myCardCells(p: Player, stats: Map<String, CardStat>, total: Int, mode: Int): List<CardCellData> =
    sortOwned(p.cards.orEmpty(), stats, mode).map { c ->
        val st = stats[c.name]
        val uses = st?.uses ?: 0
        CardCellData(
            icon = c.iconUrls?.medium,
            name = c.name,
            detail = when {
                total == 0 -> "No battle data"
                uses == 0 -> "Not used recently"
                else -> "Used in $uses of $total (${uses * 100 / total}%)"
            },
            topRight = "Lv ${cardLevel(c)}",
            pct = st?.winPct ?: -1,
            record = st?.let { "${it.wins}W ${it.losses}L" }
        )
    }

private fun opponentCells(faced: List<CardStat>, total: Int): List<CardCellData> =
    faced.map { f ->
        CardCellData(
            icon = f.icon,
            name = f.name,
            detail = "Faced in ${f.uses} of $total (${f.uses * 100 / total.coerceAtLeast(1)}%)",
            topRight = null,
            pct = f.winPct,
            record = "${f.wins}W ${f.losses}L"
        )
    }

@Composable
private fun CardCell(c: CardCellData, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val soft = cs.onSurface.copy(alpha = 0.68f)
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier
            .heightIn(min = 82.dp)
            .clip(shape)
            .background(cs.surface)
            .border(1.dp, cs.onSurface.copy(alpha = 0.10f), shape)
            .padding(horizontal = 9.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = c.icon,
            contentDescription = c.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .width(40.dp)
                .aspectRatio(0.82f)
                .clip(RoundedCornerShape(7.dp))
        )
        Spacer(Modifier.width(9.dp))
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                c.name,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                lineHeight = 14.sp
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (c.topRight != null) {
                    Text(
                        c.topRight,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = cs.primary,
                        maxLines = 1
                    )
                }
                if (c.pct >= 0) {
                    Text(
                        "${c.pct}%" + if (c.record != null) "  ${c.record}" else "",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (c.pct >= 50) GREEN else RED,
                        maxLines = 1
                    )
                }
            }
            Text(c.detail, fontSize = 10.sp, color = soft, maxLines = 2, lineHeight = 12.sp)
        }
    }
}

@Composable
private fun CardPairRow(pair: List<CardCellData>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        pair.forEach { CardCell(it, Modifier.weight(1f)) }
        if (pair.size == 1) Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun CardControls(vm: MainViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(selected = vm.cardsTab == 0, onClick = { vm.cardsTab = 0 }, label = { Text("My cards") })
            FilterChip(selected = vm.cardsTab == 1, onClick = { vm.cardsTab = 1 }, label = { Text("Opponents' cards") })
        }
        if (vm.cardsTab == 0) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Muted("Sort by", 10)
                listOf("Most used", "Win rate", "Level").forEachIndexed { i, t ->
                    FilterChip(selected = vm.cardsSort == i, onClick = { vm.cardsSort = i }, label = { Text(t) })
                }
            }
        }
    }
}

@Composable
private fun CardsStatus(state: Load<List<Battle>>, counted: Int) {
    when (state) {
        Load.Idle, Load.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
            BoxLoader(size = 24.dp)
            Spacer(Modifier.width(8.dp))
            Muted("Loading battle statistics\u2026", 11)
        }
        is Load.Error -> Muted("Battle statistics are not available right now. Card levels are still shown.", 11)
        is Load.Success -> Muted(
            if (counted == 0) "No recent battles to count." else "Statistics from the last $counted counted battles.",
            11
        )
    }
}

@Composable
fun CardsPanel(p: Player, vm: MainViewModel, onInfo: (String, String) -> Unit) {
    val state by vm.battles.collectAsStateWithLifecycle()
    val open = vm.cardsOpen
    LaunchedEffect(open, p.tag) { if (open) vm.loadBattles() }
    val b = rememberCardBundle(state, p.tag)
    val cells = if (vm.cardsTab == 0) myCardCells(p, b.mine, b.counted.size, vm.cardsSort) else opponentCells(b.faced, b.counted.size)

    Panel {
        CollapseHeader(
            title = "Cards",
            open = open,
            onToggle = { vm.cardsOpen = !vm.cardsOpen },
            subtitle = "Levels, usage and win rates",
            onInfo = { onInfo("Cards", TIP_CARDS) }
        )
        if (open) {
            CardControls(vm)
            CardsStatus(state, b.counted.size)
            if (cells.isEmpty()) {
                Muted("Nothing to show yet.")
            } else {
                cells.take(8).chunked(2).forEach { CardPairRow(it) }
                if (cells.size > 8) {
                    TextButton(onClick = { vm.playerSub = SUB_CARDS }) {
                        Text("Show all ${cells.size} cards")
                        Spacer(Modifier.width(4.dp))
                        AppIcon(Ico.ChevronRight, iconSize = 16.dp)
                    }
                }
            }
        }
    }
}

/** Page with every card in two columns. */
@Composable
fun AllCardsPage(p: Player, vm: MainViewModel, pad: PaddingValues) {
    val state by vm.battles.collectAsStateWithLifecycle()
    LaunchedEffect(p.tag) { vm.loadBattles() }
    val b = rememberCardBundle(state, p.tag)
    val cells = if (vm.cardsTab == 0) myCardCells(p, b.mine, b.counted.size, vm.cardsSort) else opponentCells(b.faced, b.counted.size)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = pad.calculateTopPadding() + 8.dp, start = 16.dp, end = 16.dp, bottom = 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { SubHeader("Cards", "${p.name}  \u2022  ${cells.size} cards") { vm.playerSub = 0 } }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CardControls(vm)
                CardsStatus(state, b.counted.size)
            }
        }
        items(cells.chunked(2)) { pair -> CardPairRow(pair) }
    }
}

// ================================================================ profile history

@Composable
fun ProfileHistoryPanel(p: Player, vm: MainViewModel, onInfo: (String, String) -> Unit) {
    val hist by vm.profileHistory.collectAsStateWithLifecycle()
    val weekly by vm.weeklyProfileHistory.collectAsStateWithLifecycle()
    val open = vm.profileHistOpen
    val s = vm.settings
    LaunchedEffect(open, p.tag) { if (open) vm.loadProfileHistory() }

    Panel {
        CollapseHeader(
            title = "Profile history",
            open = open,
            onToggle = { vm.profileHistOpen = !vm.profileHistOpen },
            subtitle = "Trophies, results and records over time",
            onInfo = { onInfo("Profile history", TIP_PROFILE_HISTORY) }
        )
        if (open) {
            InfoRow("Saved snapshots", "${hist.size}  \u2022  ${fmtBytes(vm.profileBytes)}")
            if (weekly.isNotEmpty()) InfoRow("Permanent weekly records", "${weekly.size}")
            if (hist.isNotEmpty()) {
                InfoRow("Latest save", fmtDate(hist.last().time))
                InfoRow("Oldest save", fmtDate(hist.first().time))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton("Save now", Modifier.weight(1f), icon = Ico.Save, primary = true) { vm.saveProfileNow() }
                ActionButton("All saves", Modifier.weight(1f), icon = Ico.Book) { vm.playerSub = SUB_HISTORY }
            }

            val series = remember(hist, vm.profileMetric) { profileSeries(hist, vm.profileMetric).takeLast(12) }
            if (hist.size >= 2) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Trophies", "Wins", "Total donated").forEachIndexed { i, t ->
                        FilterChip(selected = vm.profileMetric == i, onClick = { vm.profileMetric = i }, label = { Text(t) })
                    }
                }
                if (series.size >= 2) {
                    LineChart(series.map { it.second }, series.map { fmtShort(it.first) })
                    val d = series.last().second - series.first().second
                    Muted("Latest ${series.last().second}  \u2022  ${signed(d)} since ${fmtShort(series.first().first)}", 11)
                } else {
                    Muted("This number was not saved in the snapshots (see What to save).", 11)
                }
            }

            val results = remember(hist) { hist.flatMap { it.battles.orEmpty() }.distinctBy { it.time } }
            if (results.isNotEmpty()) {
                InfoRow(
                    "Saved battle results",
                    "${results.count { it.outcome > 0 }}W ${results.count { it.outcome < 0 }}L ${results.count { it.outcome == 0 }}D" +
                        "  \u2022  trophies ${signed(results.sumOf { it.trophyChange ?: 0 })}"
                )
            }

            CollapseHeader(
                title = "What to save",
                open = vm.profileSaveOptionsOpen,
                onToggle = { vm.profileSaveOptionsOpen = !vm.profileSaveOptionsOpen }
            )
            if (vm.profileSaveOptionsOpen) {
                SwitchRow("Records", "Trophies, wins, losses, 3-crown wins, stars, arena, king level", s.psRecords) {
                    vm.updateSettings(s.copy(psRecords = it))
                }
                SwitchRow("Battle results", "Only win/loss and trophy change of each battle", s.psBattles) {
                    vm.updateSettings(s.copy(psBattles = it))
                }
                SwitchRow("Donations", "Donated, received and total donated", s.psDonations) {
                    vm.updateSettings(s.copy(psDonations = it))
                }
                SwitchRow("Clan", "Clan, role and years played", s.psClan) { vm.updateSettings(s.copy(psClan = it)) }
                SwitchRow("Deck", "Names of the 8 cards, no levels", s.psDeck) { vm.updateSettings(s.copy(psDeck = it)) }
                SwitchRow("War", "War fame and decks over the last 5 wars", s.psWar) { vm.updateSettings(s.copy(psWar = it)) }
                Muted(
                    "Never saved: favourite card, card levels and card usage. " +
                        "Starred players are also saved by background updates and scheduled saves (Settings).",
                    11
                )
            }
        }
    }
}

private fun profileRows(sn: ProfileSnapshot): List<Pair<String, String>> = buildList {
    sn.trophies?.let { add("Trophies" to "$it") }
    sn.bestTrophies?.let { add("Best trophies" to "$it") }
    sn.arena?.let { add("Arena" to it) }
    sn.expLevel?.let { add("King level" to "$it") }
    sn.wins?.let { add("Wins" to "$it") }
    sn.losses?.let { add("Losses" to "$it") }
    sn.battleCount?.let { add("Battles" to "$it") }
    sn.threeCrownWins?.let { add("3-crown wins" to "$it") }
    sn.challengeMaxWins?.let { add("Best challenge" to "$it wins") }
    sn.warDayWins?.let { add("War day wins (old)" to "$it") }
    sn.starPoints?.let { add("Star points" to "$it") }
    sn.donations?.let { add("Donated (week)" to "$it") }
    sn.donationsReceived?.let { add("Received (week)" to "$it") }
    sn.totalDonations?.let { add("Total donated" to "$it") }
    sn.clanName?.let { add("Clan" to it) }
    sn.role?.let { add("Role" to roleLabel(it)) }
    sn.yearsPlayed?.let { add("Years played" to "$it") }
    sn.warFame?.let { add("War fame (5 wars)" to "$it") }
    sn.warDecks?.let { add("War decks (5 wars)" to "$it") }
    sn.deck?.let { add("Deck" to it.joinToString(", ")) }
    sn.battles?.let { b ->
        add(
            "Battle results" to "${b.count { it.outcome > 0 }}W ${b.count { it.outcome < 0 }}L " +
                "${b.count { it.outcome == 0 }}D  \u2022  trophies ${signed(b.sumOf { it.trophyChange ?: 0 })}"
        )
    }
}

/** Page listing every saved profile snapshot. */
@Composable
fun ProfileHistoryPage(p: Player, vm: MainViewModel, pad: PaddingValues) {
    val hist by vm.profileHistory.collectAsStateWithLifecycle()
    val weekly by vm.weeklyProfileHistory.collectAsStateWithLifecycle()
    LaunchedEffect(p.tag) { vm.loadProfileHistory() }
    var confirmClear by remember { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) vm.exportProfileHistory(uri) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = pad.calculateTopPadding() + 8.dp, start = 16.dp, end = 16.dp, bottom = 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { SubHeader("Profile history", "${p.name}  \u2022  ${hist.size} snapshots") { vm.playerSub = 0 } }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton("Export", Modifier.weight(1f), icon = Ico.Download) {
                    export.launch("statsapp-profile-${p.tag.removePrefix("#")}.json")
                }
                ActionButton("Delete all", Modifier.weight(1f), icon = Ico.Trash) { confirmClear = true }
            }
        }
        if (weekly.isNotEmpty()) {
            item { Text("Weekly records (kept permanently)", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            items(weekly.asReversed(), key = { "weekly-${it.time}" }) { sn ->
                val weeklyShape = RoundedCornerShape(14.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(weeklyShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f), weeklyShape)
                        .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(sn.note ?: "Weekly record", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Muted(fmtDate(sn.time), 11)
                    }
                    TextButton(onClick = { vm.deleteWeeklyProfileSnapshot(sn.time) }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        if (hist.isEmpty() && weekly.isEmpty()) item { Muted("Nothing saved for this player yet. Use Save now in the Profile history section.") }
        itemsIndexed(hist.asReversed()) { _, sn ->
            val open = vm.expandedProfileSnap == sn.time
            val snapshotShape = RoundedCornerShape(16.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(snapshotShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f), snapshotShape)
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { vm.expandedProfileSnap = if (open) null else sn.time }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(fmtDate(sn.time), fontWeight = FontWeight.SemiBold)
                        val tag = listOfNotNull(sn.note, if ((sn.merged ?: 0) > 1) "${sn.merged} merged" else null)
                        if (tag.isNotEmpty()) {
                            Text(
                                tag.joinToString("  \u2022  "), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    sn.trophies?.let { IconText(Ico.Trophy, "$it", iconSize = 14.dp, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(8.dp))
                    AppIcon(if (open) Ico.ChevronUp else Ico.ChevronDown, iconSize = 20.dp)
                }
                if (open) {
                    Column(
                        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        profileRows(sn).forEach { (k, v) -> InfoRow(k, v) }
                        TextButton(onClick = { vm.deleteProfileSnapshot(sn.time) }) {
                            Text("Delete this snapshot", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Delete profile history?") },
            text = { Text("All saved snapshots of ${p.name} will be removed.") },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; vm.clearProfileHistory() }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } }
        )
    }
}
