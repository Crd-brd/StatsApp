package com.example.clashapp

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.ContentScale

@Composable
fun HomeTab(vm: MainViewModel) {
    val playerState by vm.player.collectAsState()
    val clanState by vm.clan.collectAsState()
    LaunchedEffect(playerState) {
        playerState.dataOrNull()?.let { vm.recordRecent(it.tag, it.name, false) }
    }
    LaunchedEffect(clanState) {
        clanState.dataOrNull()?.let { vm.recordRecent(it.tag, it.name, true) }
    }

    var showAllRecent by remember { mutableStateOf(false) }
    var showStarred by remember { mutableStateOf(false) }
    val entries = vm.stars.filter { it.isClan == vm.homeSearchIsClan }
    val recent = vm.recentProfiles.filter { it.isClan == vm.homeSearchIsClan }
    val query = if (vm.homeSearchIsClan) vm.clanInput else vm.playerInput
    val accent = MaterialTheme.colorScheme.primary

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x383B82F6), Color.Transparent), center = androidx.compose.ui.geometry.Offset(100f, 180f), radius = 760f)))
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x3020BFA9), Color.Transparent), center = androidx.compose.ui.geometry.Offset(900f, 260f), radius = 520f)))
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x267C3AED), Color.Transparent), center = androidx.compose.ui.geometry.Offset(650f, 1250f), radius = 560f)))
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x2422D3EE), Color.Transparent), center = androidx.compose.ui.geometry.Offset(1000f, 1750f), radius = 460f)))
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x20A78BFA), Color.Transparent), center = androidx.compose.ui.geometry.Offset(80f, 1500f), radius = 380f)))
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(26.dp))
            Image(
                painter = painterResource(id = R.drawable.statsapp_logo),
                contentDescription = "StatsApp",
                modifier = Modifier.size(104.dp),
                contentScale = ContentScale.Fit
            )
            Spacer(Modifier.height(22.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                tonalElevation = 1.dp
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Surface(
                            modifier = Modifier.weight(1f).height(46.dp).clickable { vm.homeSearchIsClan = false },
                            shape = RoundedCornerShape(13.dp),
                            color = if (!vm.homeSearchIsClan) MaterialTheme.colorScheme.primary else Color.Transparent
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("Player", color = if (!vm.homeSearchIsClan) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Surface(
                            modifier = Modifier.weight(1f).height(46.dp).clickable { vm.homeSearchIsClan = true },
                            shape = RoundedCornerShape(13.dp),
                            color = if (vm.homeSearchIsClan) MaterialTheme.colorScheme.primary else Color.Transparent
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("Clan", color = if (vm.homeSearchIsClan) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { if (vm.homeSearchIsClan) vm.clanInput = it else vm.playerInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        placeholder = { Text(if (vm.homeSearchIsClan) "Search clan by name or tag" else "Search player by name or tag") },
                        trailingIcon = {
                            FilledIconButton(
                                onClick = { if (vm.homeSearchIsClan) vm.searchClan() else vm.searchPlayer() },
                                enabled = query.isNotBlank(),
                                modifier = Modifier.padding(end = 4.dp)
                            ) { AppIcon(Ico.Search, iconSize = 19.dp) }
                        }
                    )
                }
            }

            if (recent.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Recent", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    if (recent.size > 2) {
                        TextButton(onClick = { showAllRecent = true }, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
                            Text("More", fontSize = 11.sp)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    recent.take(2).forEach { item ->
                        Surface(
                            modifier = Modifier.weight(1f).clickable { if (item.isClan) vm.openClan(item.tag) else vm.openPlayer(item.tag) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f)
                        ) {
                            Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                Text(item.name, maxLines = 1, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                Text(item.tag, maxLines = 1, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (recent.size == 1) Spacer(Modifier.weight(1f))
                }
            }

            Spacer(Modifier.height(12.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
            ) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().clickable { showStarred = !showStarred }.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppIcon(Ico.Star, iconSize = 18.dp, tint = accent)
                        Spacer(Modifier.width(9.dp))
                        Text(if (vm.homeSearchIsClan) "Starred clans" else "Starred players", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Spacer(Modifier.weight(1f))
                        Text(entries.size.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        Spacer(Modifier.width(7.dp))
                        AppIcon(if (showStarred) Ico.ChevronUp else Ico.ChevronDown, iconSize = 17.dp)
                    }
                    if (showStarred) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        if (entries.isEmpty()) {
                            Text(
                                if (vm.homeSearchIsClan) "No starred clans yet." else "No starred players yet.",
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        } else {
                            entries.forEachIndexed { index, entry ->
                                Row(
                                    Modifier.fillMaxWidth().clickable { if (entry.isClan) vm.openClan(entry.tag) else vm.openPlayer(entry.tag) }.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AppIcon(if (entry.isClan) Ico.Shield else Ico.User, iconSize = 19.dp, tint = accent)
                                    Spacer(Modifier.width(11.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(entry.name, fontWeight = FontWeight.Medium, maxLines = 1, fontSize = 14.sp)
                                        Text(entry.tag, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                                    }
                                    AppIcon(Ico.ChevronRight, iconSize = 17.dp)
                                }
                                if (index != entries.lastIndex) HorizontalDivider(
                                    modifier = Modifier.padding(start = 44.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        if (showAllRecent) {
            AlertDialog(
                onDismissRequest = { showAllRecent = false },
                title = { Text(if (vm.homeSearchIsClan) "Recent clans" else "Recent players") },
                text = {
                    Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                        recent.forEach { item ->
                            TextButton(onClick = { showAllRecent = false; if (item.isClan) vm.openClan(item.tag) else vm.openPlayer(item.tag) }) {
                                Column(Modifier.fillMaxWidth()) {
                                    Text(item.name, fontWeight = FontWeight.SemiBold)
                                    Text(item.tag, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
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
