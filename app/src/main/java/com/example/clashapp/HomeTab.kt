package com.example.clashapp

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun HomeTab(vm: MainViewModel) {
    val players = vm.stars.filter { !it.isClan }
    val clans = vm.stars.filter { it.isClan }
    val query = if (vm.homeSearchIsClan) vm.clanInput else vm.playerInput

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
