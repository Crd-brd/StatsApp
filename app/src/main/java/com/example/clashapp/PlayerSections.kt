package com.example.clashapp

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage

private val GREEN = Color(0xFF22C55E)
private val RED = Color(0xFFEF4444)

private const val TIP_BATTLES =
    "The latest battles the game lists for this player (usually about 25). Tap a battle to see both decks. " +
        "Friendly battles are shown but not counted in the card statistics."
private const val TIP_CARDS =
    "Levels are the in-game levels. Usage and win rates are counted from the recent battles listed above, " +
        "so they describe recent play, not the whole account. Friendlies are not counted."

private fun signed(n: Int) = (if (n >= 0) "+" else "") + n

// ================================================================ war details (inside the details panel)

@Composable
fun WarDetailsSection(p: Player, vm: MainViewModel) {
    val state by vm.playerWar.collectAsStateWithLifecycle()
    val open = vm.warDetailsOpen
    LaunchedEffect(open, p.tag) { if (open) vm.loadPlayerWar() }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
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
                        val shown = if (vm.showAllBattles) views else views.take(10)
                        shown.forEach { v ->
                            val key = v.battle.battleTime ?: ""
                            BattleRow(v, expanded = vm.expandedBattle == key) {
                                vm.expandedBattle = if (vm.expandedBattle == key) null else key
                            }
                        }
                        if (views.size > 10) {
                            TextButton(onClick = { vm.showAllBattles = !vm.showAllBattles }) {
                                Text(if (vm.showAllBattles) "Show fewer" else "Show all ${views.size} battles")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BattleRow(v: BattleView, expanded: Boolean, onToggle: () -> Unit) {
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
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            .clickable(onClick = onToggle)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(color.copy(alpha = 0.2f)).border(1.dp, color, CircleShape),
                contentAlignment = Alignment.Center
            ) { Text(letter, fontSize = 12.sp, fontWeight = FontWeight.Black, color = color) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(prettyMode(v.battle.gameMode?.name ?: v.battle.type), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                val ago = v.timeMs?.let { agoText(System.currentTimeMillis() - it) } ?: ""
                Text(
                    "vs ${opp?.name ?: "?"}  \u2022  ${v.me.crowns}-${opp?.crowns ?: 0}  \u2022  $ago",
                    fontSize = 11.sp, color = soft, maxLines = 1
                )
            }
            val tc = v.me.trophyChange
            if (tc != null && tc != 0) {
                IconText(Ico.Trophy, signed(tc), iconSize = 12.dp, fontSize = 12.sp, color = if (tc > 0) GREEN else RED, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(6.dp))
            AppIcon(if (expanded) Ico.ChevronUp else Ico.ChevronDown, iconSize = 18.dp, tint = soft)
        }
        if (expanded) {
            DeckStrip("You", v.me.cards.orEmpty())
            v.opponents.forEach { o -> DeckStrip(o.name ?: "Opponent", o.cards.orEmpty()) }
        }
    }
}

@Composable
private fun DeckStrip(label: String, cards: List<BattleCard>) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Muted(label, 10)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            cards.take(8).forEach { c ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    AsyncImage(
                        model = c.iconUrls?.medium,
                        contentDescription = c.name,
                        modifier = Modifier.fillMaxWidth().aspectRatio(0.85f)
                    )
                    Text(
                        "${cardLevel(c.level, c.maxLevel, c.rarity)}",
                        fontSize = 9.sp, color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            repeat((8 - cards.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
        }
    }
}

// ================================================================ cards

@Composable
fun CardsPanel(p: Player, vm: MainViewModel, onInfo: (String, String) -> Unit) {
    val state by vm.battles.collectAsStateWithLifecycle()
    val open = vm.cardsOpen
    LaunchedEffect(open, p.tag) { if (open) vm.loadBattles() }

    val counted = remember(state, p.tag) {
        countedBattles(state.dataOrNull()?.let { myBattles(it, p.tag) }.orEmpty())
    }
    val mine = remember(counted) { myCardStats(counted) }
    val faced = remember(counted) { opponentCardStats(counted) }

    Panel {
        CollapseHeader(
            title = "Cards",
            open = open,
            onToggle = { vm.cardsOpen = !vm.cardsOpen },
            subtitle = "Levels, usage and win rates",
            onInfo = { onInfo("Cards", TIP_CARDS) }
        )
        if (open) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = vm.cardsTab == 0, onClick = { vm.cardsTab = 0 }, label = { Text("My cards") })
                FilterChip(selected = vm.cardsTab == 1, onClick = { vm.cardsTab = 1 }, label = { Text("Opponents' cards") })
            }
            when (state) {
                Load.Idle, Load.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    BoxLoader(size = 24.dp)
                    Spacer(Modifier.width(8.dp))
                    Muted("Loading battle statistics\u2026", 11)
                }
                is Load.Error -> Muted("Battle statistics are not available right now. Card levels are still shown.", 11)
                is Load.Success -> Muted(
                    if (counted.isEmpty()) "No recent battles to count."
                    else "Statistics from the last ${counted.size} counted battles.",
                    11
                )
            }
            if (vm.cardsTab == 0) MyCards(p, vm, mine, counted.size) else OpponentCards(vm, faced, counted.size)
        }
    }
}

@Composable
private fun MyCards(p: Player, vm: MainViewModel, stats: Map<String, CardStat>, total: Int) {
    val owned = p.cards.orEmpty()
    if (owned.isEmpty()) {
        Muted("No card data for this player.")
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Most used", "Win rate", "Level").forEachIndexed { i, t ->
            FilterChip(selected = vm.cardsSort == i, onClick = { vm.cardsSort = i }, label = { Text(t) })
        }
    }
    val sorted = remember(owned, stats, vm.cardsSort) {
        when (vm.cardsSort) {
            0 -> owned.sortedWith(
                compareByDescending<Card> { stats[it.name]?.uses ?: 0 }.thenByDescending { cardLevel(it) }
            )
            1 -> owned.sortedWith(
                compareByDescending<Card> { stats[it.name]?.winPct ?: -1 }
                    .thenByDescending { stats[it.name]?.uses ?: 0 }
            )
            else -> owned.sortedByDescending { cardLevel(it) }
        }
    }
    val shown = if (vm.showAllCards) sorted else sorted.take(20)
    shown.forEach { c ->
        val st = stats[c.name]
        val uses = st?.uses ?: 0
        CardLine(
            icon = c.iconUrls?.medium,
            name = c.name,
            detail = when {
                total == 0 -> "No battle data"
                uses == 0 -> "Not used in the recent battles"
                else -> "Used in $uses of $total battles (${uses * 100 / total}%)"
            },
            topRight = "Lv ${cardLevel(c)}",
            pct = st?.winPct ?: -1,
            record = st?.let { "${it.wins}W ${it.losses}L" }
        )
    }
    if (sorted.size > 20) {
        TextButton(onClick = { vm.showAllCards = !vm.showAllCards }) {
            Text(if (vm.showAllCards) "Show fewer" else "Show all ${sorted.size} cards")
        }
    }
}

@Composable
private fun OpponentCards(vm: MainViewModel, faced: List<CardStat>, total: Int) {
    if (faced.isEmpty()) {
        Muted("No opponent decks to show yet.")
        return
    }
    Muted("Cards your opponents used most, and how you did against decks that contained them.", 11)
    val shown = if (vm.showAllCards) faced else faced.take(20)
    shown.forEach { f ->
        CardLine(
            icon = f.icon,
            name = f.name,
            detail = "Faced in ${f.uses} of $total battles (${f.uses * 100 / total.coerceAtLeast(1)}%)",
            topRight = null,
            pct = f.winPct,
            record = "${f.wins}W ${f.losses}L"
        )
    }
    if (faced.size > 20) {
        TextButton(onClick = { vm.showAllCards = !vm.showAllCards }) {
            Text(if (vm.showAllCards) "Show fewer" else "Show all ${faced.size} cards")
        }
    }
}

@Composable
private fun CardLine(
    icon: String?,
    name: String,
    detail: String,
    topRight: String?,
    pct: Int,
    record: String?
) {
    val soft = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
    Row(verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(model = icon, contentDescription = name, modifier = Modifier.width(38.dp).aspectRatio(0.85f))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(detail, fontSize = 11.sp, color = soft, maxLines = 2)
        }
        Column(horizontalAlignment = Alignment.End) {
            if (topRight != null) {
                Text(topRight, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            if (pct >= 0) {
                Text(
                    "$pct%", fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    color = if (pct >= 50) GREEN else RED, textAlign = TextAlign.End
                )
                if (record != null) Text(record, fontSize = 10.sp, color = soft)
            }
        }
    }
}
