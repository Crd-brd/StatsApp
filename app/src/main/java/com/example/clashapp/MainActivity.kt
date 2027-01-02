package com.example.clashapp

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.geometry.Rect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
    var homeRevealing by remember { mutableStateOf(false) }
    var homeLogoBounds by remember { mutableStateOf<Rect?>(null) }
    val appAlpha by animateFloatAsState(
        if (homeRevealing || !splash) 1f else 0f,
        animationSpec = tween(560, easing = FastOutSlowInEasing),
        label = "home-reveal"
    )
    val theme = themeById(vm.settings.theme)

    LaunchedEffect(vm.toast) {
        val msg = vm.toast
        if (msg != null) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            vm.toast = null
        }
    }

    val lightBars = !splash && theme.isLight
    SideEffect {
        val window = findActivity(view.context)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = lightBars
            controller.isAppearanceLightNavigationBars = lightBars
        }
    }

    BackHandler(enabled = true) {
        if (!vm.goBack()) vm.showExit = true
    }

    CompositionLocalProvider(LocalExtras provides theme.extras(tab)) {
        MaterialTheme(colorScheme = theme.scheme(tab)) {
            Scaffold(
                modifier = Modifier.graphicsLayer { alpha = appAlpha },
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    BottomBar(if (onHome) -1 else tab) {
                        if (it == -1) vm.showHome() else vm.selectTab(it)
                    }
                }
            ) { pad ->
                Box(Modifier.padding(pad)) {
                    AnimatedContent(
                        targetState = onHome to tab,
                        transitionSpec = {
                            (fadeIn() + slideInVertically(initialOffsetY = { it / 28 }))
                                .togetherWith(fadeOut())
                        },
                        label = "destination-transition"
                    ) { destination ->
                        val (home, selectedTab) = destination
                        if (home) {
                            HomeTab(vm, logoVisible = !splash, onLogoBounds = { homeLogoBounds = it })
                        } else {
                            when (selectedTab) {
                                0 -> PlayerTab(vm)
                                1 -> ClanTab(vm)
                                else -> SettingsTab(vm)
                            }
                        }
                    }
                }
            }
            if (splash) {
                SplashScreen(
                    targetLogoBounds = homeLogoBounds,
                    onTransitionStart = { homeRevealing = true },
                    onDone = { splash = false }
                )
            }
            if (vm.showExit) {
                ExitConfirmation(
                    onStay = { vm.showExit = false },
                    onQuit = {
                        vm.showExit = false
                        findActivity(context)?.finish()
                    }
                )
            }
        }
    }
}

@Composable
private fun ExitConfirmation(onStay: () -> Unit, onQuit: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Dialog(
        onDismissRequest = onStay,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            Modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .padding(bottom = maxHeight * 0.20f),
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
            ) {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
                        .background(Brush.radialGradient(listOf(Color(0x553B82F6), Color.Transparent), center = androidx.compose.ui.geometry.Offset(40f, 30f), radius = 760f))
                        .background(Brush.radialGradient(listOf(Color(0x447C3AED), Color.Transparent), center = androidx.compose.ui.geometry.Offset(900f, 500f), radius = 620f))
                        .background(Brush.radialGradient(listOf(Color(0x3320BFA9), Color.Transparent), center = androidx.compose.ui.geometry.Offset(400f, 900f), radius = 520f))
                        .background(cs.surface)
                ) {
                Column(
                    Modifier.fillMaxWidth().padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Leave StatsApp?", fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Are you sure you want to quit?",
                        fontSize = 14.sp,
                        color = cs.onSurface.copy(alpha = 0.72f)
                    )
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = onStay,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text("Stay", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onQuit,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text("Quit")
                    }
                }
                }
            }
        }
    }
}

/** Slim custom bottom bar. */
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
                Modifier.weight(1f).fillMaxHeight().clickable {
                    onSelect(if (i == 0) -1 else i - 1)
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (sel) cs.secondaryContainer else Color.Transparent)
                        .padding(horizontal = 18.dp, vertical = 2.dp)
                ) {
                    AppIcon(
                        icon,
                        iconSize = 22.dp,
                        tint = if (sel) cs.primary else cs.onSurface.copy(alpha = 0.7f)
                    )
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
