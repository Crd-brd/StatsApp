package com.example.clashapp

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AppRoot() }
    }
}

private fun findActivity(ctx: Context): Activity? {
    var c = ctx
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

@Composable
fun AppRoot(vm: MainViewModel = viewModel()) {
    val tab = vm.tab
    val onHome = vm.onHome
    val context = LocalContext.current
    val view = LocalView.current
    var splash by rememberSaveable { mutableStateOf(true) }
    val theme = themeById(vm.settings.theme)

    LaunchedEffect(vm.toast) {
        val msg = vm.toast
        if (msg != null) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            vm.toast = null
        }
    }

    // dark icons in the status/navigation bar for the white theme, light icons otherwise
    val lightBars = !splash && theme.isLight
    SideEffect {
        val window = findActivity(view.context)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = lightBars
            controller.isAppearanceLightNavigationBars = lightBars
        }
    }

    if (splash) {
        // Startup is independent of starred profiles; Home is always the first destination.
        SplashScreen { splash = false }
        return
    }

    // system back: go to the previously visited page; only at the very start offer to exit
    BackHandler(enabled = true) {
        if (!vm.goBack()) vm.showExit = true
    }

    CompositionLocalProvider(LocalExtras provides theme.extras(tab)) {
        MaterialTheme(colorScheme = theme.scheme(tab)) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = { BottomBar(if (onHome) -1 else tab) { if (it == -1) vm.showHome() else vm.selectTab(it) } }
            ) { pad ->
                Box(Modifier.padding(pad)) {
                    if (onHome) HomeTab(vm) else when (tab) {
                        0 -> PlayerTab(vm)
                        1 -> ClanTab(vm)
                        else -> SettingsTab(vm)
                    }
                }
            }
            if (vm.showExit) {
                AlertDialog(
                    onDismissRequest = { vm.showExit = false },
                    title = { Text("Exit StatsApp?") },
                    text = { Text("You are on the first page. Do you want to close the app?") },
                    confirmButton = {
                        TextButton(onClick = {
                            vm.showExit = false
                            findActivity(context)?.finish()
                        }) { Text("Exit") }
                    },
                    dismissButton = { TextButton(onClick = { vm.showExit = false }) { Text("Stay") } }
                )
            }
        }
    }
}

/** Slim custom bottom bar (the stock one is fixed at 80 dp). */
@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val items = listOf(
        Ico.Search to "Home",
        Ico.User to "Player",
        Ico.Shield to "Clan",
        Ico.Settings to "Settings"
    )
    Row(
        Modifier
            .fillMaxWidth()
            .background(cs.surface)
            .navigationBarsPadding()
            .height(60.dp)
    ) {
        items.forEachIndexed { i, (icon, label) ->
            val destination = i - 1
            val sel = destination == selected
            Column(
                Modifier.weight(1f).fillMaxHeight().clickable { onSelect(if (i == 0) -1 else i - 1) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (sel) cs.secondaryContainer else Color.Transparent)
                        .padding(horizontal = 18.dp, vertical = 2.dp)
                ) {
                    AppIcon(icon, iconSize = 22.dp, tint = if (sel) cs.primary else cs.onSurface.copy(alpha = 0.7f))
                }
                Text(
                    label,
                    fontSize = 11.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    color = if (sel) cs.primary else cs.onSurface.copy(alpha = 0.7f)
                )
            }
        }
    }
}
