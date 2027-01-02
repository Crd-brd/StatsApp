package com.example.clashapp

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage

// ---------------------------------------------------------------- explanations shown by the (i) buttons

private const val TIP_TROPHIES =
    "Your current trophies. The bar shows how close you are to your personal best."
private const val TIP_WINLOSS =
    "Total wins and losses, and the win rate (wins divided by all battles played). The bar shows the wins/losses split."
private const val TIP_3CROWN =
    "Battles you won by destroying all three enemy towers, including the King Tower."
private const val TIP_WARDAY =
    "War day wins is an OLD record from Clan Wars 1, the earlier clan war mode. " +
        "The current mode is Clan Wars 2 (river races), and its battles are not added to this number, " +
        "so it usually stays the same. For current war results open War details below."
private const val TIP_CHALLENGE =
    "The most wins you have reached in a single challenge run (for example 12 wins in a Grand Challenge)."
private const val TIP_STARS =
    "Star Points collected by this account, as reported by the game. They come from the Star Level system " +
        "(cosmetic upgrades for fully upgraded cards)."
private const val TIP_ACTIVITY =
    "Donated and received count cards in the current donation week, which resets every week. " +
        "Total donated is the all-time number."
private const val TIP_FAVOURITE = "The card this player uses the most. Its art is also shown behind the name."
private const val TIP_DECK =
    "The 8 cards currently in the player's battle deck. Average elixir is the mean elixir cost of the 8 cards. " +
        "Card levels are the in-game levels."
private const val TIP_YEARS =
    "The Years Played badge the player has earned. It grows by one level for every year since the account was created."
private const val TIP_DETAILS =
    "More numbers about this player: records, clan activity and, when opened, Clan Wars 2 results from the clan's war log."

@Composable
fun PlayerTab(vm: MainViewModel) {
    val state by vm.player.collectAsStateWithLifecycle()
    val starred = vm.stars.filter { !it.isClan }
    val collapse = remember { CollapseState() }
    LaunchedEffect(state) { collapse.offset = 0f }

    if (state == Load.Idle) {
        CenteredSearch(
            title = "Find a player",
            hint = "Player tag (e.g. #2PP)",
            value = vm.playerInput,
            onValue = { vm.playerInput = it },
            onGo = { vm.searchPlayer(force = true) },
            starred = starred,
            onPick = { vm.openPlayer(it.tag) }
        )
    } else {
        SearchScaffold(
            state = collapse,
            searchBar = {
                CompactSearch(
                    hint = "Player tag",
                    value = vm.playerInput,
                    onValue = { vm.playerInput = it },
                    onGo = { vm.searchPlayer(force = true) },
                    starred = starred,
                    onPick = { vm.openPlayer(it.tag) }
                )
            },
            topActionsHeight = 88.dp,
            topActions = {
                state.dataOrNull()?.let { player ->
                    PlayerActionControls(player, vm, collapse.hidden)
                }
            }
        ) { pad ->
            PullRefresh(
                refreshing = vm.refreshing,
                onRefresh = { vm.pullRefreshPlayer() },
                topInset = pad.calculateTopPadding()
            ) {
                val player = state.dataOrNull()
                if (player != null && vm.playerSub != 0) {
                    // pages opened from "show all" buttons: they scroll on their own
                    when (vm.playerSub) {
                        SUB_CARDS -> AllCardsPage(player, vm, pad)
                        SUB_BATTLES -> AllBattlesPage(player, vm, pad)
                        else -> ProfileHistoryPage(player, vm, pad)
                    }
                } else {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        Spacer(Modifier.height(pad.calculateTopPadding()))
                        Column(
                            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            when (val s = state) {
                                Load.Idle -> {}
                                Load.Loading -> Box(
                                    Modifier.fillMaxWidth().padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) { BoxLoader(size = 44.dp) }
                                is Load.Error -> Text(s.message, color = MaterialTheme.colorScheme.error)
                                is Load.Success -> PlayerContent(s.data, vm)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerContent(p: Player, vm: MainViewModel) {
    val accent = MaterialTheme.colorScheme.primary
    var info by remember { mutableStateOf<Pair<String, String>?>(null) }
    val showInfo: (String, String) -> Unit = { title, text -> info = title to text }

    PlayerHero(p, showInfo)

    // ---------- clan ----------
    p.clan?.let { c ->
        Panel(Modifier.clip(RoundedCornerShape(16.dp)).clickable { vm.openClan(c.tag) }) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val badge = c.badgeUrls?.medium ?: c.badgeUrls?.small ?: c.badgeUrls?.large
                if (badge != null) {
                    AsyncImage(model = badge, contentDescription = c.name, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.width(10.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Muted("Clan", 11)
                    Text(c.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 2)
                    p.role?.let { role ->
                        val label = roleLabel(role)
                        if (label.isNotBlank()) {
                            Text(
                                label,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 6.dp)
                ) {
                    Text("View", color = accent, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    AppIcon(Ico.ChevronRight, iconSize = 18.dp, tint = accent)
                }
            }
        }
    }

    // ---------- win / loss ----------
    Panel {
        PanelHeader("Battle record") { showInfo("Battle record", TIP_WINLOSS) }
        val rate = if (p.battleCount > 0) "%.1f%%".format(p.wins * 100.0 / p.battleCount) else "-"
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BattleMetric("${p.wins}", "Wins", Color(0xFF22C55E), Modifier.weight(1f))
            BattleMetric("${p.losses}", "Losses", Color(0xFFEF4444), Modifier.weight(1f))
            BattleMetric(rate, "Win rate", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))) {
            if (p.wins + p.losses > 0) {
                Box(Modifier.weight(p.wins.toFloat().coerceAtLeast(0.001f)).fillMaxHeight().background(Color(0xFF22C55E)))
                Box(Modifier.weight(p.losses.toFloat().coerceAtLeast(0.001f)).fillMaxHeight().background(Color(0xFFEF4444)))
            } else {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)))
            }
        }
        Muted("${p.battleCount} battles played", 11)
    }

    DetailsPanel(p, vm, showInfo)

    // ---------- deck (collapsed by default, small icons) ----------
    val deck = p.currentDeck.orEmpty()
    if (deck.isNotEmpty()) DeckPanel(deck) { showInfo("Current deck", TIP_DECK) }

    RecentBattlesPanel(p, vm, showInfo)
    CardsPanel(p, vm, showInfo)
    ProfileHistoryPanel(p, vm, showInfo)

    info?.let { (title, text) ->
        AlertDialog(
            onDismissRequest = { info = null },
            title = { Text(title) },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { info = null }) { Text("Got it") } }
        )
    }
}

@Composable
private fun BattleMetric(value: String, label: String, valueColor: Color, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f))
            .padding(horizontal = 10.dp, vertical = 9.dp)
    ) {
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = valueColor, maxLines = 1)
        Muted(label, 11)
    }
}

// ---------------------------------------------------------------- pinned player actions

@Composable
private fun PlayerActionControls(p: Player, vm: MainViewModel, starInMoreMenu: Boolean) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val starred = vm.isStarred(p.tag, false)
    var moreOpen by remember(p.tag) { mutableStateOf(false) }
    var confirmUnstar by remember(p.tag) { mutableStateOf(false) }
    var lastRefreshAt by remember(p.tag) { mutableStateOf(0L) }

    val toggleStar = {
        if (vm.isStarred(p.tag, false)) confirmUnstar = true
        else vm.toggleStar(p.tag, p.name, false)
    }
    val refresh = {
        val now = System.currentTimeMillis()
        val remaining = 20_000L - (now - lastRefreshAt)
        when {
            vm.refreshing -> Unit
            lastRefreshAt != 0L && remaining > 0L -> {
                val seconds = (remaining + 999L) / 1_000L
                Toast.makeText(context, "Refresh available in ${seconds}s", Toast.LENGTH_SHORT).show()
            }
            else -> {
                lastRefreshAt = now
                vm.pullRefreshPlayer()
            }
        }
    }

    Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(cs.surface.copy(alpha = 0.94f))
                    .border(1.dp, cs.onSurface.copy(alpha = 0.12f), RoundedCornerShape(13.dp))
                    .clickable(onClick = refresh),
                contentAlignment = Alignment.Center
            ) {
                AppIcon(Ico.Refresh, iconSize = 18.dp, tint = cs.primary)
            }
            Box {
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(13.dp))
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
                    modifier = Modifier
                        .widthIn(min = 176.dp)
                        .clip(menuShape)
                        .background(cs.surface)
                        .border(1.dp, cs.onSurface.copy(alpha = 0.12f), menuShape)
                ) {
                    if (starInMoreMenu) {
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AppIcon(Ico.Star, iconSize = 17.dp, filled = starred)
                                    Spacer(Modifier.width(10.dp))
                                    Text(if (starred) "Remove from Starred" else "Add to Starred")
                                }
                            },
                            onClick = {
                                moreOpen = false
                                toggleStar()
                            }
                        )
                    }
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
                            vm.saveProfileNow()
                        }
                    )
                }
            }
        }

        if (!starInMoreMenu) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(cs.surface.copy(alpha = 0.94f))
                    .border(1.dp, cs.onSurface.copy(alpha = 0.12f), RoundedCornerShape(13.dp))
                    .clickable(onClick = toggleStar),
                contentAlignment = Alignment.Center
            ) {
                AppIcon(
                    Ico.Star,
                    iconSize = 18.dp,
                    tint = if (starred) cs.primary else cs.onSurface.copy(alpha = 0.72f),
                    filled = starred
                )
            }
        }
    }

    if (confirmUnstar) {
        AlertDialog(
            onDismissRequest = { confirmUnstar = false },
            title = { Text("Remove from Starred?") },
            text = { Text("Remove ${p.name} from your starred players?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmUnstar = false
                    vm.toggleStar(p.tag, p.name, false)
                }) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { confirmUnstar = false }) { Text("Cancel") }
            }
        )
    }
}

// ---------------------------------------------------------------- hero

@Composable
private fun PlayerHero(p: Player, onInfo: (String, String) -> Unit) {
    val ex = LocalExtras.current
    val years = p.badges.orEmpty().firstOrNull { it.name?.lowercase()?.contains("yearsplayed") == true }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var tagMenuOpen by remember(p.tag) { mutableStateOf(false) }
    val frac = if (p.bestTrophies > 0) (p.trophies.toFloat() / p.bestTrophies).coerceIn(0f, 1f) else 0f

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(ex.card))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        CompositionLocalProvider(LocalContentColor provides ex.onCard) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        p.name,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2
                    )
                    Box {
                        Text(
                            p.tag,
                            fontSize = 12.sp,
                            color = ex.onCard.copy(alpha = 0.78f),
                            modifier = Modifier.clickable { tagMenuOpen = true }
                        )
                        DropdownMenu(
                            expanded = tagMenuOpen,
                            onDismissRequest = { tagMenuOpen = false },
                            modifier = Modifier.clip(RoundedCornerShape(12.dp))
                        ) {
                            DropdownMenuItem(
                                text = { Text("Copy player tag") },
                                onClick = {
                                    clipboard.setText(AnnotatedString(p.tag))
                                    tagMenuOpen = false
                                    Toast.makeText(context, "Player tag copied", Toast.LENGTH_SHORT).show()
                                }
                            )
                        }
                    }
                    val yearsBadgeIcon = years?.iconUrls?.large
                    if (yearsBadgeIcon != null) {
                        AsyncImage(
                            model = yearsBadgeIcon,
                            contentDescription = "Years played badge, level ${years?.level}",
                            modifier = Modifier
                                .padding(top = 3.dp)
                                .size(30.dp)
                                .clickable { onInfo("Years played", TIP_YEARS) }
                        )
                    }
                    p.arena?.name?.let { arena ->
                        Text(
                            arena,
                            fontSize = 11.sp,
                            color = ex.onCard.copy(alpha = 0.78f),
                            maxLines = 1
                        )
                    }
                }

            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(Ico.Trophy, iconSize = 25.dp, tint = ex.onCard, filled = true)
                Spacer(Modifier.width(7.dp))
                Text("${p.trophies}", fontSize = 29.sp, fontWeight = FontWeight.Black)
                InfoDot { onInfo("Trophies", TIP_TROPHIES) }
                Spacer(Modifier.weight(1f))
                Text("Best ${p.bestTrophies}", fontSize = 11.sp, color = ex.onCard.copy(alpha = 0.82f))
            }
            LinearProgressIndicator(
                progress = { frac },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = ex.onCard,
                trackColor = ex.onCard.copy(alpha = 0.22f)
            )
        }
    }
}

// ---------------------------------------------------------------- details (collapsible)

@Composable
private fun DetailsPanel(p: Player, vm: MainViewModel, onInfo: (String, String) -> Unit) {
    val open = vm.detailsOpen
    Panel {
        CollapseHeader(
            title = "Player details",
            open = open,
            onToggle = { vm.detailsOpen = !vm.detailsOpen },
            subtitle = "Records, clan activity and war details",
            onInfo = { onInfo("Player details", TIP_DETAILS) }
        )
        if (open) {
            PanelHeader("Player records")
            val tiles = listOf(
                Triple("3-crown wins", "${p.threeCrownWins}", TIP_3CROWN),
                Triple("War day wins (old)", "${p.warDayWins}", TIP_WARDAY),
                Triple("Best challenge", "${p.challengeMaxWins} wins", TIP_CHALLENGE),
                Triple("Star points", "${p.starPoints}", TIP_STARS)
            )
            tiles.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (label, value, tip) ->
                        StatTile(label, value, Modifier.weight(1f)) { onInfo(label, tip) }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            PanelHeader("Clan activity") { onInfo("Clan activity", TIP_ACTIVITY) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Donated this week", "${p.donations}", Modifier.weight(1f)) {
                    onInfo("Clan activity", TIP_ACTIVITY)
                }
                StatTile("Received this week", "${p.donationsReceived}", Modifier.weight(1f)) {
                    onInfo("Clan activity", TIP_ACTIVITY)
                }
            }
            InfoRow("Total donated (all-time)", "${p.totalDonations}")
            Muted("Weekly donation counts reset each donation week.", 10)
            val fav = p.currentFavouriteCard
            if (fav?.name != null) {
                val favShape = RoundedCornerShape(14.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(favShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f), favShape)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = fav.iconUrls?.medium, contentDescription = fav.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(38.dp)
                    )
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Muted("Favourite card (most used)", 10)
                        Text(fav.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                    InfoDot { onInfo("Favourite card", TIP_FAVOURITE) }
                }
            }

            Spacer(Modifier.height(4.dp))
            WarDetailsSection(p, vm)
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier, onInfo: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .heightIn(min = 78.dp)
            .clip(shape)
            .background(cs.surface)
            .border(1.dp, cs.onSurface.copy(alpha = 0.10f), shape)
            .clickable(onClick = onInfo)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                value,
                modifier = Modifier.weight(1f),
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
            AppIcon(Ico.Info, iconSize = 14.dp, tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f))
        }
        Muted(label, 11)
    }
}

// ---------------------------------------------------------------- deck

@Composable
private fun DeckPanel(deck: List<Card>, onInfo: () -> Unit) {
    var open by remember(deck) { mutableStateOf(false) }
    val costs = deck.mapNotNull { it.elixirCost }
    val avg = if (costs.isEmpty()) 0.0 else costs.average()

    Panel {
        Row(
            Modifier.fillMaxWidth().clickable { open = !open },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                PanelTitle("Current deck")
                Muted("Avg elixir %.1f  \u2022  tap to ${if (open) "hide" else "show"}".format(avg), 11)
            }
            InfoDot(onInfo)
            AppIcon(if (open) Ico.ChevronUp else Ico.ChevronDown, iconSize = 22.dp)
        }
        if (open) {
            Spacer(Modifier.height(6.dp))
            deck.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { c -> DeckCard(c, Modifier.weight(1f)) }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun DeckCard(card: Card, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        AsyncImage(
            model = card.iconUrls?.medium,
            contentDescription = card.name,
            modifier = Modifier.size(52.dp)
        )
        Text(card.name, fontSize = 10.sp, maxLines = 1, textAlign = TextAlign.Center)
        Text("Lv ${cardLevel(card)}", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
    }
}
