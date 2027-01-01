package com.example.clashapp

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The supplied StatsApp shield logo, shared by the splash and centered search screen. */
@Composable
fun LogoMark(size: Dp) {
    Image(
        painter = painterResource(R.drawable.statsapp_logo),
        contentDescription = "StatsApp logo",
        modifier = Modifier.size(size),
        contentScale = ContentScale.Fit
    )
}

/** Full logo: mark, large "StatsApp", small "by cardboard". */
@Composable
fun Logo(markSize: Dp = 96.dp, textColor: Color = Color.White) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        LogoMark(markSize)
        Spacer(Modifier.height(14.dp))
        Text("StatsApp", fontSize = 44.sp, fontWeight = FontWeight.Black, color = textColor)
        Text("by cardboard", fontSize = 12.sp, letterSpacing = 3.sp, color = Cardboard)
    }
}

/** Very short splash (about 0.65 s). Data for the starred item loads in the background meanwhile. */
@Composable
fun SplashScreen(onDone: () -> Unit) {
    var progress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (progress < 1f) {
            val now = withFrameNanos { it }
            progress = ((now - start) / 650_000_000f).coerceAtMost(1f)
        }
        onDone()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF173B72), SplashBg),
                    center = androidx.compose.ui.geometry.Offset(160f, 260f),
                    radius = 1150f
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x553B82F6), Color.Transparent), center = androidx.compose.ui.geometry.Offset(100f, 420f), radius = 850f)))
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x447C3AED), Color.Transparent), center = androidx.compose.ui.geometry.Offset(950f, 1450f), radius = 900f)))
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x3320BFA9), Color.Transparent), center = androidx.compose.ui.geometry.Offset(800f, 400f), radius = 720f)))
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x33C99A5B), Color.Transparent), center = androidx.compose.ui.geometry.Offset(520f, 980f), radius = 520f)))
        Text(
            "Made with AI, by cardboard",
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
            color = Color.White.copy(alpha = 0.58f),
            fontSize = 12.sp
        )
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Logo()
            Spacer(Modifier.height(30.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.width(170.dp).height(4.dp).clip(RoundedCornerShape(2.dp)),
                color = Cardboard,
                trackColor = Cardboard.copy(alpha = 0.2f)
            )
        }
    }
}
