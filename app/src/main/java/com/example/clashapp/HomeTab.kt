package com.example.clashapp

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun HomeTab(vm: MainViewModel) {
    val playerState by vm.player.collectAsState()
    val clanState by vm.clan.collectAsState()
    LaunchedEffect(playerState) {
        val p = playerState.dataOrNull()
        if (p != null) vm.recordRecent(p.tag, p.name, false)
    }
    LaunchedEffect(clanState) {
        val c = clanState.dataOrNull()
        if (c != null) vm.recordRecent(c.tag, c.name, true)
    }
    var showAllRecent by remember { mutableStateOf(false) }
    val players = vm.stars.filter { !it.isClan }
    val clans = vm.stars.filter { it.isClan }
    val query = if (vm.homeSearchIsClan) vm.clanInput else vm.playerInput

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
      Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x333B82F6), Color.Transparent), radius = 520f)))
      Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x2220BFA9), Color.Transparent), center = androidx.compose.ui.geometry.Offset(900f, 260f), radius = 420f)))
      Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("StatsApp", fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Muted("Your Clash profiles, all in one place.", 13)
        }

        Panel {
            PanelTitle("Find a profile")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !vm.homeSearchIsClan,
                    onClick = { vm.homeSearchIsClan = false },
                    label = { Text("Player") }
                )
                FilterChip(
                    selected = vm.homeSearchIsClan,
                    onClick = { vm.homeSearchIsClan = true },
                    label = { Text("Clan") }
                )
            }
            OutlinedTextField(
                value = query,
                onValueChange = {
                    if (vm.homeSearchIsClan) vm.clanInput = it else vm.playerInput = it
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(if (vm.homeSearchIsClan) "Clan tag" else "Player tag") },
                placeholder = { Text("Enter a tag") }
            )
            Button(
                onClick = {
                    if (vm.homeSearchIsClan) vm.searchClan() else vm.searchPlayer()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                AppIcon(Ico.Search, iconSize = 18.dp)
                Spacer(Modifier.width(8.dp))
                Text("Search")
            }
        }

        HomeRecentSection(
            entries = vm.recentProfiles.filter { it.isClan == vm.homeSearchIsClan },
            onOpen = { item -> if (item.isClan) vm.openClan(item.tag) else vm.openPlayer(item.tag) },
            onShowMore = { showAllRecent = true }
        )

        HomeStarredSection(
            title = "Starred players",
            emptyText = "Players you star will appear here.",
            entries = players,
            icon = Ico.User,
            onOpen = { vm.openPlayer(it) }
        )
        HomeStarredSection(
            title = "Starred clans",
            emptyText = "Clans you star will appear here.",
            entries = clans,
            icon = Ico.Shield,
            onOpen = { vm.openClan(it) }
        )
        Spacer(Modifier.height(8.dp))
      }
      if (showAllRecent) {
          val recent = vm.recentProfiles.filter { it.isClan == vm.homeSearchIsClan }
          AlertDialog(
              onDismissRequest = { showAllRecent = false },
              title = { Text(if (vm.homeSearchIsClan) "Recent clans" else "Recent players") },
              text = {
                  Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                      recent.forEach { item ->
                          TextButton(onClick = { showAllRecent = false; if (item.isClan) vm.openClan(item.tag) else vm.openPlayer(item.tag) }) {
                              Column(Modifier.fillMaxWidth()) {
                                  Text(item.name, fontWeight = FontWeight.SemiBold)
                                  Muted(item.tag, 11)
                              }
                          }
                      }
                  }
              },
              confirmButton = { TextButton(onClick = { showAllRecent = false }) { Text("Close") } }
          )
      }
    }
}

@Composable
private fun HomeStarredSection(
    title: String,
    emptyText: String,
    entries: List<Star>,
    icon: Ico,
    onOpen: (String) -> Unit
) {
    Panel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PanelTitle(title)
            Spacer(Modifier.weight(1f))
            AppIcon(Ico.Star, iconSize = 17.dp, tint = MaterialTheme.colorScheme.primary)
        }
        if (entries.isEmpty()) {
            Muted(emptyText, 12)
        } else {
            entries.forEach { entry ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(entry.tag) }.padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIcon(icon, iconSize = 21.dp, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(entry.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Muted(entry.tag, 11)
                    }
                    AppIcon(Ico.ChevronRight, iconSize = 18.dp)
                }
            }
        }
    }
}

@Composable
private fun HomeRecentSection(
    entries: List<RecentProfile>,
    onOpen: (RecentProfile) -> Unit,
    onShowMore: () -> Unit
) {
    Panel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PanelTitle("Recent")
            Spacer(Modifier.weight(1f))
            if (entries.size > 2) TextButton(onClick = onShowMore, contentPadding = PaddingValues(0.dp)) { Text("Show more") }
        }
        if (entries.isEmpty()) {
            Muted("Profiles you open will appear here.", 12)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                entries.take(2).forEach { item ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)).clickable { onOpen(item) }.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(item.name, fontWeight = FontWeight.SemiBold, maxLines = 1, fontSize = 13.sp)
                        Muted(item.tag, 10)
                    }
                }
                if (entries.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
