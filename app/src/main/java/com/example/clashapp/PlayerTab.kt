package com.example.clashapp

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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

@Composable
fun PlayerTab(vm: MainViewModel) {
    val state by vm.player.collectAsStateWithLifecycle()
    val starred = vm.stars.filter { !it.isClan }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(PlayerHero))
                .statusBarsPadding()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "PLAYER", fontSize = 13.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary, letterSpacing = 4.sp
            )
            OutlinedTextField(
                value = vm.playerInput,
                onValueChange = { vm.playerInput = it },
                label = { Text("Player tag (e.g. #2PP)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(onClick = { vm.searchPlayer(force = true) }, modifier = Modifier.weight(1f)) {
                    Text("Find player")
                }
                StarDropdown(starred) { vm.openPlayer(it.tag) }
            }
        }

        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (val s = state) {
                Load.Idle -> Text(
                    "Search a player tag to see their profile.",
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                )
                Load.Loading -> Box(
                    Modifier.fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator() }
                is Load.Error -> Text(s.message, color = MaterialTheme.colorScheme.error)
                is Load.Success -> PlayerContent(s.data, vm)
            }
        }
    }
}

@Composable
private fun PlayerContent(p: Player, vm: MainViewModel) {
    val gold = MaterialTheme.colorScheme.primary

    // ---------- hero ----------
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF1E40AF), MaterialTheme.colorScheme.surface)))
            .padding(18.dp)
    ) {
        Box(Modifier.align(Alignment.TopEnd)) {
            StarToggle(vm.isStarred(p.tag, false)) { vm.toggleStar(p.tag, p.name, false) }
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(88.dp)
                    .border(3.dp, gold, CircleShape)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(gold),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "${p.expLevel}", fontSize = 34.sp, fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(p.name, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(p.tag, color = Color.White.copy(alpha = 0.6f))
            val sub = listOfNotNull(p.role?.let { roleLabel(it) }, p.arena?.name).joinToString("  \u2022  ")
            if (sub.isNotEmpty()) {
                Text(sub, fontSize = 12.sp, color = Color.White.copy(alpha = 0.8f))
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "\uD83C\uDFC6 ${p.trophies}", fontSize = 34.sp, fontWeight = FontWeight.Black,
                color = gold
            )
            val frac = if (p.bestTrophies > 0) (p.trophies.toFloat() / p.bestTrophies).coerceIn(0f, 1f) else 0f
            LinearProgressIndicator(
                progress = { frac },
                modifier = Modifier.fillMaxWidth(0.7f).height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = gold,
                trackColor = Color.White.copy(alpha = 0.15f)
            )
            Spacer(Modifier.height(4.dp))
            Text("Best ${p.bestTrophies}", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f))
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
                Text("View clan \u2192", color = gold, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    // ---------- win / loss ----------
    Panel {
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

    // ---------- stat tiles ----------
    val tiles = listOf(
        "3-crown wins" to "${p.threeCrownWins}",
        "War day wins" to "${p.warDayWins}",
        "Best challenge" to "${p.challengeMaxWins} wins",
        "Star points" to "${p.starPoints}"
    )
    tiles.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { (label, value) -> StatTile(label, value, Modifier.weight(1f)) }
        }
    }

    // ---------- donations + favourite ----------
    Panel {
        PanelTitle("Clan activity")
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
                Column {
                    Muted("Favourite card", 11)
                    Text(fav.name, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    // ---------- deck (collapsed by default, small icons) ----------
    val deck = p.currentDeck.orEmpty()
    if (deck.isNotEmpty()) DeckPanel(deck)
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(14.dp)
    ) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Muted(label, 12)
    }
}

@Composable
private fun DeckPanel(deck: List<Card>) {
    var open by remember(deck) { mutableStateOf(false) }
    val costs = deck.mapNotNull { it.elixirCost }
    val avg = if (costs.isEmpty()) 0.0 else costs.average()

    Panel {
        Row(
            Modifier.fillMaxWidth().clickable { open = !open },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                PanelTitle("Current deck")
                Muted("Avg elixir %.1f  \u2022  tap to ${if (open) "hide" else "show"}".format(avg), 11)
            }
            Text(if (open) "\u25B4" else "\u25BE", fontSize = 22.sp)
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
        Text(
            "Lv ${card.level}", fontSize = 10.sp,
            color = MaterialTheme.colorScheme.primary
        )
    }
}
