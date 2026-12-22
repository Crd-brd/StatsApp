package com.example.clashapp

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsTab(vm: MainViewModel) {
    if (vm.settingsSub == 1) LibrariesPage(vm) else SettingsMain(vm)
}

@Composable
private fun SettingsMain(vm: MainViewModel) {
    val s = vm.settings
    val uriHandler = LocalUriHandler.current
    var confirmClear by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Settings", fontSize = 28.sp, fontWeight = FontWeight.Bold)

        // ---------------- appearance ----------------
        Panel {
            PanelTitle("Appearance")
            Muted("Pick a color theme. Classic keeps a different color set on each tab.", 11)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AppThemes.indices.toList()) { i ->
                    val t = AppThemes[i]
                    FilterChip(
                        selected = s.theme == i,
                        onClick = { vm.updateSettings(s.copy(theme = i)) },
                        label = { Text(t.name) },
                        leadingIcon = {
                            Box(Modifier.size(12.dp).clip(CircleShape).background(t.preview))
                        }
                    )
                }
            }
        }

        // ---------------- app updates ----------------
        Panel {
            PanelTitle("App updates")
            InfoRow("Installed version", BuildConfig.VERSION_NAME)
            val u = vm.updateUi
            when (u) {
                UpdateUi.Idle -> Muted("Check GitHub for a newer version of StatsApp.", 11)
                UpdateUi.Checking -> Row(verticalAlignment = Alignment.CenterVertically) {
                    BoxLoader(size = 26.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Checking\u2026")
                }
                is UpdateUi.UpToDate -> IconText(
                    Ico.Check, "You are on the latest version (${u.current})",
                    iconSize = 16.dp, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary
                )
                is UpdateUi.Available -> {
                    Text("Version ${u.version} is available", fontWeight = FontWeight.Bold)
                    if (u.sizeBytes > 0) Muted("Download size: ${"%.1f".format(u.sizeBytes / 1_048_576.0)} MB", 11)
                    if (u.notes.isNotBlank()) Muted(u.notes.take(300), 11)
                    Muted("Open the release page, download the APK and tap it to install over this version.", 11)
                    ActionButton(
                        "Open release page", Modifier.fillMaxWidth(),
                        icon = Ico.ExternalLink, primary = true
                    ) { uriHandler.openUri(u.pageUrl) }
                }
                is UpdateUi.Error -> Text(u.message, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
            }
            val busy = u == UpdateUi.Checking
            ActionButton("Check for updates", Modifier.fillMaxWidth(), icon = Ico.Refresh, enabled = !busy) {
                vm.checkForUpdate()
            }
        }

        // ---------------- on launch ----------------
        Panel {
            PanelTitle("On launch")
            Muted("When the app opens, jump straight to a starred item.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = s.startOn == 0,
                    onClick = { vm.updateSettings(s.copy(startOn = 0)) },
                    label = { Text("Starred clan") }
                )
                FilterChip(
                    selected = s.startOn == 1,
                    onClick = { vm.updateSettings(s.copy(startOn = 1)) },
                    label = { Text("Starred player") }
                )
            }
            val hasAny = vm.stars.any { it.isClan == (s.startOn == 0) }
            if (!hasAny) {
                Muted(
                    "Nothing starred of this type yet, so the app opens normally. " +
                        "Tap Star on a ${if (s.startOn == 0) "clan" else "player profile"}.",
                    11
                )
            }
        }

        // ---------------- starred ----------------
        Panel {
            PanelTitle("Starred")
            if (vm.stars.isEmpty()) {
                Muted("No starred clans or players yet.")
            } else {
                Muted("The default one opens on launch. Tap an item to make it the default.", 11)
                vm.stars.forEach { st ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(if (st.isClan) Ico.Shield else Ico.User, iconSize = 22.dp, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(st.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Muted(st.tag + if (vm.isDefault(st)) "  \u2022  default" else "", 11)
                        }
                        if (!vm.isDefault(st)) {
                            TextButton(onClick = { vm.setDefault(st) }) { Text("Default") }
                        }
                        TextButton(onClick = { vm.removeStar(st) }) {
                            Text("Remove", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        // ---------------- background updates ----------------
        Panel {
            PanelTitle("Background updates")
            SwitchRow(
                "Save snapshots automatically",
                "Saves your starred clans (max 5) in the background so history and MVP stay current.",
                s.bgEnabled
            ) { vm.updateSettings(s.copy(bgEnabled = it)) }
            if (s.bgEnabled) {
                Muted("How often")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(
                        listOf(
                            10 to "10 min", 30 to "30 min", 60 to "1 hour", 180 to "3 hours",
                            360 to "6 hours", 720 to "12 hours", 1440 to "24 hours"
                        )
                    ) { (minutes, label) ->
                        FilterChip(
                            selected = s.bgIntervalMinutes == minutes,
                            onClick = { vm.updateSettings(s.copy(bgIntervalMinutes = minutes)) },
                            label = { Text(label) }
                        )
                    }
                }
                if (s.bgIntervalMinutes <= 30) {
                    Muted(
                        "Very short intervals use noticeably more battery and data. Android may still delay runs " +
                            "when the phone is idle, and nothing is saved when the clan has not changed.",
                        11
                    )
                }
                SwitchRow("Wi-Fi only", "Skips mobile data", s.bgWifiOnly) {
                    vm.updateSettings(s.copy(bgWifiOnly = it))
                }
                Muted(
                    "Runs only when the network is available and the battery is not low. " +
                        "Android may delay runs to save battery. What gets saved is set under Clan \u2192 History.",
                    11
                )
            }
        }

        // ---------------- scheduled saves ----------------
        Panel {
            PanelTitle("Scheduled saves")
            Muted(
                "Saves your starred clans just before the weekly resets, so every week's final numbers are kept. " +
                    "These saves are never merged. A clan must be starred.",
                11
            )
            SwitchRow(
                "Before the war week ends",
                "Mondays 10:00 UTC. Next save: ${ScheduledSaves.nextRunText(ScheduledSaves.WAR, s)}",
                s.schedWar
            ) { vm.updateSettings(s.copy(schedWar = it)) }
            SwitchRow(
                "Before donations reset",
                "Sunday midnight GMT (Monday 00:00 UTC). Next save: ${ScheduledSaves.nextRunText(ScheduledSaves.DON, s)}",
                s.schedDonation
            ) { vm.updateSettings(s.copy(schedDonation = it)) }
            Muted("Save this many minutes before")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 20, 30).forEach { m ->
                    FilterChip(
                        selected = s.schedLeadMin == m,
                        onClick = { vm.updateSettings(s.copy(schedLeadMin = m)) },
                        label = { Text("$m min") }
                    )
                }
            }
            Muted(
                "Needs a network connection. Android may delay background work when the phone is idle, " +
                    "so a save can come later than planned (it is then marked \"late\").",
                11
            )
        }

        // ---------------- data ----------------
        Panel {
            PanelTitle("Saved data")
            Muted("History uses ${vm.historySizeKb()} KB on this phone.")
            RetentionChips(vm)
            OutlinedButton(onClick = { confirmClear = true }) { Text("Delete all history") }
        }

        // ---------------- resource use ----------------
        Panel {
            PanelTitle("Light on resources")
            Muted(
                "\u2022 No polling: data loads only when you search or refresh.\n" +
                    "\u2022 Results are cached for 2 minutes in memory.\n" +
                    "\u2022 War data loads only when you open the War page.\n" +
                    "\u2022 Background updates are off by default, short, and respect battery and network limits.\n" +
                    "\u2022 History is capped by the retention period you choose.",
                12
            )
        }
        Panel(Modifier.clip(RoundedCornerShape(16.dp)).clickable { vm.settingsSub = 1 }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(Ico.Book, iconSize = 22.dp, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Libraries & credits", fontWeight = FontWeight.SemiBold)
                    Muted("Open-source libraries, icons and data sources used by this app", 11)
                }
                AppIcon(Ico.ChevronRight, iconSize = 20.dp)
            }
        }

        Panel {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Logo(markSize = 56.dp, textColor = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(6.dp))
                Muted("Made with Claude Code by cardboard", 11)
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Delete all history?") },
            text = { Text("Saved snapshots for every clan will be removed.") },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; vm.clearAllHistory() }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } }
        )
    }
}
