package com.example.clashapp

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.TextStyle
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
    var expandedPanel by remember { mutableStateOf<String?>(null) }
    val entries = vm.stars.filter { it.isClan == vm.homeSearchIsClan }
    val recent = vm.recentProfiles.filter { it.isClan == vm.homeSearchIsClan }
    val query = if (vm.homeSearchIsClan) vm.clanInput else vm.playerInput
    val accent = MaterialTheme.colorScheme.primary
    val lightMode = themeById(vm.settings.theme).isLight

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(if (lightMode) 0x663B82F6 else 0x383B82F6), Color.Transparent), center = androidx.compose.ui.geometry.Offset(100f, 180f), radius = 760f)))
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(if (lightMode) 0x5820BFA9 else 0x3020BFA9), Color.Transparent), center = androidx.compose.ui.geometry.Offset(900f, 260f), radius = 520f)))
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(if (lightMode) 0x4C7C3AED else 0x267C3AED), Color.Transparent), center = androidx.compose.ui.geometry.Offset(650f, 1250f), radius = 560f)))
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(if (lightMode) 0x4822D3EE else 0x2422D3EE), Color.Transparent), center = androidx.compose.ui.geometry.Offset(1000f, 1750f), radius = 460f)))
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(if (lightMode) 0x40A78BFA else 0x20A78BFA), Color.Transparent), center = androidx.compose.ui.geometry.Offset(80f, 1500f), radius = 380f)))
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val topSpace = ((maxHeight - 448.dp) / 2).coerceAtLeast(24.dp)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(topSpace))
                Image(
                    painter = painterResource(id = R.drawable.statsapp_logo),
                    contentDescription = "StatsApp",
                    modifier = Modifier.size(173.dp),
                    contentScale = ContentScale.Fit
                )
                Spacer(Modifier.height(24.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .background(
                            if (lightMode) Color(0x66DCE9FF)
                            else MaterialTheme.colorScheme.surface.copy(alpha = 0.30f),
                            RoundedCornerShape(26.dp)
                        )
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.16f),
                            RoundedCornerShape(26.dp)
                        )
                ) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Box(
                                Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(13.dp))
                                    .background(if (!vm.homeSearchIsClan) MaterialTheme.colorScheme.primary else Color.Transparent)
                                    .clickable { vm.homeSearchIsClan = false },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Player", color = if (!vm.homeSearchIsClan) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 0.25.sp)
                            }
                            Box(
                                Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(13.dp))
                                    .background(if (vm.homeSearchIsClan) MaterialTheme.colorScheme.primary else Color.Transparent)
                                    .clickable { vm.homeSearchIsClan = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Clan", color = if (vm.homeSearchIsClan) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 0.25.sp)
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().height(58.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                                .padding(start = 16.dp, end = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (query.isEmpty()) {
                                    Text(if (vm.homeSearchIsClan) "Enter clan tag" else "Enter player tag",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f))
                                }
                                BasicTextField(
                                    value = query,
                                    onValueChange = { if (vm.homeSearchIsClan) vm.clanInput = it else vm.playerInput = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp),
                                    cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary)
                                )
                            }
                            Box(
                                Modifier.size(44.dp).clip(CircleShape)
                                    .background(if (query.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                                    .clickable(enabled = query.isNotBlank()) { vm.searchFromHome() },
                                contentAlignment = Alignment.Center
                            ) {
                                AppIcon(Ico.Search, iconSize = 19.dp,
                                    tint = if (query.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                        Surface(Modifier.fillMaxWidth().height(48.dp).clickable { expandedPanel = if (expandedPanel == "starred") null else "starred" },
                            shape = RoundedCornerShape(17.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.58f)) {
                            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                AppIcon(Ico.Star, iconSize = 19.dp, tint = accent)
                                Spacer(Modifier.width(3.dp))
                                AppIcon(if (expandedPanel == "starred") Ico.ChevronUp else Ico.ChevronDown, iconSize = 13.dp)
                            }
                        }
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                        if (recent.isNotEmpty()) {
                            Surface(Modifier.fillMaxWidth().height(48.dp).clickable { expandedPanel = if (expandedPanel == "recent") null else "recent" },
                                shape = RoundedCornerShape(17.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.58f)) {
                                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                    AppIcon(Ico.Repeat, iconSize = 19.dp, tint = accent)
                                    Spacer(Modifier.width(3.dp))
                                    AppIcon(if (expandedPanel == "recent") Ico.ChevronUp else Ico.ChevronDown, iconSize = 13.dp)
                                }
                            }
                        }
                    }
                }
                if (expandedPanel != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                        Box(Modifier.weight(1f)) {
                            if (expandedPanel == "starred") {
                                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)) {
                                    Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                                        if (entries.isEmpty()) {
                                            Text(if (vm.homeSearchIsClan) "No starred clans yet." else "No starred players yet.",
                                                Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                        } else entries.forEachIndexed { index, entry ->
                                            Row(Modifier.fillMaxWidth().clickable { if (entry.isClan) vm.openClan(entry.tag) else vm.openPlayer(entry.tag) }
                                                .padding(horizontal = 11.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                                AppIcon(if (entry.isClan) Ico.Shield else Ico.User, iconSize = 17.dp, tint = accent)
                                                Spacer(Modifier.width(8.dp))
                                                Column(Modifier.weight(1f)) {
                                                    Text(entry.name, fontWeight = FontWeight.Medium, maxLines = 1, fontSize = 12.sp)
                                                    Text(entry.tag, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, maxLines = 1)
                                                }
                                            }
                                            if (index != entries.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                                        }
                                    }
                                }
                            }
                        }
                        Box(Modifier.weight(1f)) {
                            if (expandedPanel == "recent") {
                                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)) {
                                    Column {
                                        recent.take(2).forEachIndexed { index, item ->
                                            TextButton(onClick = { if (item.isClan) vm.openClan(item.tag) else vm.openPlayer(item.tag) },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp)) {
                                                Column(Modifier.fillMaxWidth()) {
                                                    Text(item.name, maxLines = 1, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                                    Text(item.tag, maxLines = 1, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                            if (index == 0 && recent.size > 1) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                                        }
                                        if (recent.size > 2) TextButton(onClick = { showAllRecent = true }, modifier = Modifier.align(Alignment.End)) {
                                            Text("More", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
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
