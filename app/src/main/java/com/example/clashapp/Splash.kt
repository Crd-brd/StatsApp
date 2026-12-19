package com.example.clashapp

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The cardboard box with a tape strip and three bars. */
@Composable
fun LogoMark(size: Dp) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.22f))
            .background(Cardboard)
    ) {
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = size * 0.18f)
                .height(size * 0.60f),
            horizontalArrangement = Arrangement.spacedBy(size * 0.07f),
            verticalAlignment = Alignment.Bottom
        ) {
            listOf(0.43f, 0.70f, 1f).forEach { h ->
                Box(
                    Modifier
                        .width(size * 0.15f)
                        .fillMaxHeight(h)
                        .clip(RoundedCornerShape(size * 0.04f))
                        .background(CardboardDark)
                )
            }
        }
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .width(size * 0.30f)
                .height(size * 0.12f)
                .background(CardboardTape)
        )
    }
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
            .background(SplashBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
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
        Text(
            "Made with Claude Code by cardboard",
            Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
            fontSize = 12.sp,
            color = Color.White.copy(alpha = 0.55f)
        )
    }
}
