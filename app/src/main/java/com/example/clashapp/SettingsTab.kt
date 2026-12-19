package com.example.clashapp

import androidx.compose.foundation.layout.*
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
    val s = vm.settings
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
                        "Tap \u2606 Star on a ${if (s.startOn == 0) "clan" else "player profile"}.",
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
                        Text(if (st.isClan) "\uD83D\uDEE1\uFE0F" else "\uD83D\uDC64", fontSize = 20.sp)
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(6, 12, 24).forEach { h ->
                        FilterChip(
                            selected = s.bgIntervalHours == h,
                            onClick = { vm.updateSettings(s.copy(bgIntervalHours = h)) },
                            label = { Text("Every ${h}h") }
                        )
                    }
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

        // ---------------- data ----------------
        Panel {
            PanelTitle("Saved data")
            Muted("History uses ${vm.historySizeKb()} KB on this phone.")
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
