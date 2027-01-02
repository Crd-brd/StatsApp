package com.example.clashapp

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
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

/** Short splash with a shared shield-logo movement into the Home layout. */
@Composable
fun SplashScreen(targetLogoBounds: Rect?, onDone: () -> Unit) {
    var progress by remember { mutableFloatStateOf(0f) }
    var sourceLogoBounds by remember { mutableStateOf<Rect?>(null) }
    val density = LocalDensity.current
    val moving = progress >= 0.86f && sourceLogoBounds != null && targetLogoBounds != null
    val source = sourceLogoBounds
    val target = targetLogoBounds
    val logoX by animateDpAsState(
        targetValue = with(density) { (if (moving) target!!.left else source?.left ?: 0f).toDp() },
        animationSpec = tween(420), label = "logo-x"
    )
    val logoY by animateDpAsState(
        targetValue = with(density) { (if (moving) target!!.top else source?.top ?: 0f).toDp() },
        animationSpec = tween(420), label = "logo-y"
    )
    val logoSize by animateDpAsState(
        targetValue = with(density) { (if (moving) target!!.width else source?.width ?: 0f).toDp() },
        animationSpec = tween(420), label = "logo-size"
    )
    val movingLogoAlpha by animateFloatAsState(if (moving) 1f else 0f, tween(100), label = "moving-logo-alpha")
    val secondaryAlpha = (1f - ((progress - 0.80f) / 0.07f).coerceIn(0f, 1f))
    val barAlpha by animateFloatAsState(if (progress >= 1f) 0f else 1f, tween(140), label = "progress-fade")

    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (progress < 1f) {
            val now = withFrameNanos { it }
            progress = ((now - start) / 1_400_000_000f).coerceAtMost(1f)
        }
        // The logo movement overlaps the final part of loading; this is not an added loading delay.
        delay(260)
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
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp).graphicsLayer { alpha = secondaryAlpha },
            color = Color.White.copy(alpha = 0.58f),
            fontSize = 12.sp
        )
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.onGloballyPositioned { sourceLogoBounds = it.boundsInRoot() }.graphicsLayer { alpha = secondaryAlpha }) {
                LogoMark(96.dp)
            }
            Spacer(Modifier.height(14.dp))
            Text("StatsApp", fontSize = 44.sp, fontWeight = FontWeight.Black, color = Color.White,
                modifier = Modifier.graphicsLayer { alpha = secondaryAlpha })
            Text("by cardboard", fontSize = 12.sp, letterSpacing = 3.sp, color = Cardboard,
                modifier = Modifier.graphicsLayer { alpha = secondaryAlpha })
            Spacer(Modifier.height(30.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.width(170.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).graphicsLayer { alpha = barAlpha },
                color = Cardboard,
                trackColor = Cardboard.copy(alpha = 0.2f)
            )
        }
        if (source != null && target != null) {
            Image(
                painter = painterResource(R.drawable.statsapp_logo),
                contentDescription = "StatsApp logo transition",
                modifier = Modifier.offset(x = logoX, y = logoY).size(logoSize)
                    .graphicsLayer { alpha = movingLogoAlpha },
                contentScale = ContentScale.Fit
            )
        }
        // Keep the splash as the active touch layer until Home is revealed.
        Box(Modifier.fillMaxSize().clickable(enabled = true) { })
    }
}
