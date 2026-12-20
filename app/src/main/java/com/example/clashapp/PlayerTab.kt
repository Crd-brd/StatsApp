package com.example.clashapp

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage

// ---------------------------------------------------------------- explanations shown by the (i) buttons

private const val TIP_LEVEL =
    "King level (experience level). It goes up as you earn experience by upgrading cards and playing."
private const val TIP_TROPHIES =
    "Your current trophies. The bar shows how close you are to your personal best."
private const val TIP_WINLOSS =
    "Total wins and losses, and the win rate (wins divided by all battles played). The bar shows the wins/losses split."
private const val TIP_3CROWN =
    "Battles you won by destroying all three enemy towers, including the King Tower."
private const val TIP_WARDAY =
    "War day wins is an OLD record from Clan Wars 1, the earlier clan war mode. " +
        "The current mode is Clan Wars 2 (river races), and its battles are not added to this number, " +
        "so it usually stays the same. For current war results open the clan and check the War and Analytics pages."
private const val TIP_CHALLENGE =
    "The most wins you have reached in a single challenge run (for example 12 wins in a Grand Challenge)."
private const val TIP_STARS =
    "Star Points collected by this account, as reported by the game. They come from the Star Level system " +
        "(cosmetic upgrades for fully upgraded cards)."
private const val TIP_ACTIVITY =
    "Donated and received count cards in the current donation week, which resets every week. " +
        "Total donated is the all-time number."
private const val TIP_FAVOURITE = "The card this player picked as their favourite in the game."
private const val TIP_DECK =
    "The 8 cards currently in the player's battle deck. Average elixir is the mean elixir cost of the 8 cards. " +
        "Card levels come straight from the Clash Royale API and can differ from the in-game number for rarer cards."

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
            }
        ) { pad ->
            PullRefresh(
                refreshing = vm.refreshing,
                onRefresh = { vm.pullRefreshPlayer() },
                topInset = pad.calculateTopPadding()
            ) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Spacer(Modifier.height(pad.calculateTopPadding()))
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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

@Composable
private fun PlayerContent(p: Player, vm: MainViewModel) {
    val ex = LocalExtras.current
    val accent = MaterialTheme.colorScheme.primary
    var info by remember { mutableStateOf<Pair<String, String>?>(null) }

    // ---------- hero ----------
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.verticalGradient(ex.card))
            .padding(18.dp)
    ) {
        CompositionLocalProvider(LocalContentColor provides ex.onCard) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(ex.onCard)
                        .clickable { info = "King level" to TIP_LEVEL },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "${p.expLevel}", fontSize = 34.sp, fontWeight = FontWeight.Black,
                        color = ex.card.first()
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(p.name, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(p.tag, color = ex.onCard.copy(alpha = 0.65f))
                val sub = listOfNotNull(p.role?.let { roleLabel(it) }, p.arena?.name).joinToString("  \u2022  ")
                if (sub.isNotEmpty()) {
                    Text(sub, fontSize = 12.sp, color = ex.onCard.copy(alpha = 0.8f))
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(Ico.Trophy, iconSize = 30.dp, tint = ex.onCard, filled = true)
                    Spacer(Modifier.width(8.dp))
                    Text("${p.trophies}", fontSize = 34.sp, fontWeight = FontWeight.Black)
                    InfoDot { info = "Trophies" to TIP_TROPHIES }
                }
                val frac = if (p.bestTrophies > 0) (p.trophies.toFloat() / p.bestTrophies).coerceIn(0f, 1f) else 0f
                LinearProgressIndicator(
                    progress = { frac },
                    modifier = Modifier.fillMaxWidth(0.7f).height(8.dp).clip(RoundedCornerShape(4.dp)),
                    color = ex.onCard,
                    trackColor = ex.onCard.copy(alpha = 0.25f)
                )
                Spacer(Modifier.height(4.dp))
                Text("Best ${p.bestTrophies}", fontSize = 12.sp, color = ex.onCard.copy(alpha = 0.75f))
            }
        }
    }

    // ---------- actions ----------
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StarButton(vm.isStarred(p.tag, false), Modifier.weight(1f)) {
            vm.toggleStar(p.tag, p.name, false)
        }
        ActionButton("Refresh", Modifier.weight(1f), icon = Ico.Refresh) {
            vm.playerInput = p.tag
            vm.searchPlayer(force = true)
        }
    }

    // ---------- clan ----------
    p.clan?.let { c ->
        Panel(Modifier.clip(RoundedCornerShape(16.dp)).clickable { vm.openClan(c.tag) }) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Muted("Clan", 11)
                    Text(c.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("View clan", color = accent, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(2.dp))
                    AppIcon(Ico.ChevronRight, iconSize = 18.dp, tint = accent)
                }
            }
        }
    }

    // ---------- win / loss ----------
    Panel {
        PanelHeader("Battle record") { info = "Battle record" to TIP_WINLOSS }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${p.wins} wins", fontWeight = FontWeight.SemiBold, color = Color(0xFF22C55E))
            Text("${p.losses} losses", fontWeight = FontWeight.SemiBold, color = Color(0xFFEF4444))
        }
        Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))) {
            Box(Modifier.weight(p.wins.toFloat().coerceAtLeast(0.01f)).fillMaxHeight().background(Color(0xFF22C55E)))
            Box(Modifier.weight(p.losses.toFloat().coerceAtLeast(0.01f)).fillMaxHeight().background(Color(0xFFEF4444)))
        }
        val rate = if (p.battleCount > 0) "%.1f%%".format(p.wins * 100.0 / p.battleCount) else "-"
        Muted("Win rate $rate  \u2022  ${p.battleCount} battles")
    }

    // ---------- stat tiles (tap for an explanation) ----------
    val tiles = listOf(
        Triple("3-crown wins", "${p.threeCrownWins}", TIP_3CROWN),
        Triple("War day wins (old)", "${p.warDayWins}", TIP_WARDAY),
        Triple("Best challenge", "${p.challengeMaxWins} wins", TIP_CHALLENGE),
        Triple("Star points", "${p.starPoints}", TIP_STARS)
    )
    tiles.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { (label, value, tip) ->
                StatTile(label, value, Modifier.weight(1f)) { info = label to tip }
            }
        }
    }

    // ---------- donations + favourite ----------
    Panel {
        PanelHeader("Clan activity") { info = "Clan activity" to TIP_ACTIVITY }
        InfoRow("Donated this week", "${p.donations}")
        InfoRow("Received this week", "${p.donationsReceived}")
        InfoRow("Total donated", "${p.totalDonations}")
        val fav = p.currentFavouriteCard
        if (fav?.name != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = fav.iconUrls?.medium, contentDescription = fav.name,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Muted("Favourite card", 11)
                    Text(fav.name, fontWeight = FontWeight.SemiBold)
                }
                InfoDot { info = "Favourite card" to TIP_FAVOURITE }
            }
        }
    }

    // ---------- deck (collapsed by default, small icons) ----------
    val deck = p.currentDeck.orEmpty()
    if (deck.isNotEmpty()) DeckPanel(deck) { info = "Current deck" to TIP_DECK }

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
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier, onInfo: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onInfo)
            .padding(14.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            AppIcon(Ico.Info, iconSize = 14.dp, tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f))
        }
        Muted(label, 12)
    }
}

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
