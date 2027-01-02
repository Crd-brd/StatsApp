package com.example.clashapp

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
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

/** Splash whose shield mark crossfades into its Home position as the loading layer dissolves. */
@Composable
fun SplashScreen(
    targetLogoBounds: Rect?,
    onTransitionStart: () -> Unit,
    onDone: () -> Unit
) {
    var progress by remember { mutableFloatStateOf(0f) }
    var splashAppeared by remember { mutableStateOf(false) }
    val introAlpha by animateFloatAsState(
        targetValue = if (splashAppeared) 1f else 0f,
        animationSpec = tween(180, easing = FastOutSlowInEasing),
        label = "splash-intro-fade"
    )
    var sourceLogoBounds by remember { mutableStateOf<Rect?>(null) }
    val density = LocalDensity.current
    val source = sourceLogoBounds
    val target = targetLogoBounds
    val transitionStarted = progress >= 0.80f && source != null && target != null
    val transitionFraction by animateFloatAsState(
        targetValue = if (transitionStarted) 1f else 0f,
        animationSpec = tween(560, easing = FastOutSlowInEasing),
        label = "splash-transition"
    )

    val logoX by animateDpAsState(
        targetValue = with(density) { (if (transitionStarted) target!!.left else source?.left ?: 0f).toDp() },
        animationSpec = tween(560, easing = FastOutSlowInEasing),
        label = "logo-x"
    )
    val logoY by animateDpAsState(
        targetValue = with(density) { (if (transitionStarted) target!!.top else source?.top ?: 0f).toDp() },
        animationSpec = tween(560, easing = FastOutSlowInEasing),
        label = "logo-y"
    )
    val logoSize by animateDpAsState(
        targetValue = with(density) { (if (transitionStarted) target!!.width else source?.width ?: 0f).toDp() },
        animationSpec = tween(560, easing = FastOutSlowInEasing),
        label = "logo-size"
    )

    LaunchedEffect(Unit) {
        splashAppeared = true
    }

    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (progress < 1f) {
            val now = withFrameNanos { it }
            progress = ((now - start) / 1_400_000_000f).coerceAtMost(1f)
        }
    }

    LaunchedEffect(transitionStarted) {
        if (transitionStarted) {
            onTransitionStart()
            delay(560)
            onDone()
        }
    }

    // Keep the animation layer at the full-window origin: logo bounds are measured in root
    // coordinates, so applying them inside an inset-padded parent causes an end-of-flight jump.
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = introAlpha }) {
        // Keep splash content in the same safe area as before, while the travelling logo uses root coordinates.
        Box(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .graphicsLayer { alpha = 1f - transitionFraction }
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF173B72), SplashBg),
                        center = androidx.compose.ui.geometry.Offset(160f, 260f),
                        radius = 1150f
                    )
                )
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
                Box(Modifier.onGloballyPositioned { sourceLogoBounds = it.boundsInRoot() }) {
                    LogoMark(96.dp)
                }
                Spacer(Modifier.height(14.dp))
                Text("StatsApp", fontSize = 44.sp, fontWeight = FontWeight.Black, color = Color.White)
                Text("by cardboard", fontSize = 12.sp, letterSpacing = 3.sp, color = Cardboard)
                Spacer(Modifier.height(30.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.width(170.dp).height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .graphicsLayer { alpha = 1f - transitionFraction },
                    color = Cardboard,
                    trackColor = Cardboard.copy(alpha = 0.2f)
                )
            }
        }

        if (source != null && target != null) {
            Image(
                painter = painterResource(R.drawable.statsapp_logo),
                contentDescription = "StatsApp logo transition",
                modifier = Modifier.offset(x = logoX, y = logoY).size(logoSize)
                    .graphicsLayer { alpha = transitionFraction },
                contentScale = ContentScale.Fit
            )
        }

        // Keep the splash as the active touch layer until the transition completes.
        Box(Modifier.fillMaxSize().clickable(enabled = true) { })
    }
}
