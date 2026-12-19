package com.example.clashapp

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AppRoot() }
    }
}

@Composable
fun AppRoot(vm: MainViewModel = viewModel()) {
    val tab = vm.tab
    val context = LocalContext.current

    LaunchedEffect(vm.toast) {
        val msg = vm.toast
        if (msg != null) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            vm.toast = null
        }
    }

    var splash by rememberSaveable { mutableStateOf(true) }
    if (splash) {
        // the starred clan/player already starts loading in the ViewModel while this shows
        SplashScreen { splash = false }
        return
    }

    MaterialTheme(
        colorScheme = when (tab) {
            0 -> PlayerScheme
            1 -> ClanScheme
            else -> SettingsScheme
        }
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    NavigationBarItem(
                        selected = tab == 0,
                        onClick = { vm.tab = 0 },
                        icon = { Text("\uD83D\uDC64", fontSize = 22.sp) },
                        label = { Text("Player") }
                    )
                    NavigationBarItem(
                        selected = tab == 1,
                        onClick = { vm.tab = 1 },
                        icon = { Text("\uD83D\uDEE1\uFE0F", fontSize = 22.sp) },
                        label = { Text("Clan") }
                    )
                    NavigationBarItem(
                        selected = tab == 2,
                        onClick = { vm.tab = 2 },
                        icon = { Text("\u2699\uFE0F", fontSize = 22.sp) },
                        label = { Text("Settings") }
                    )
                }
            }
        ) { pad ->
            Box(Modifier.padding(pad)) {
                when (tab) {
                    0 -> PlayerTab(vm)
                    1 -> ClanTab(vm)
                    else -> SettingsTab(vm)
                }
            }
        }
    }
}
