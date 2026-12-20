package com.example.clashapp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Short ease-out animation of a float, driven by the frame clock. */
private suspend fun MutableFloatState.animateTo(target: Float, durationMs: Int) {
    val from = floatValue
    if (durationMs <= 0 || from == target) {
        floatValue = target
        return
    }
    val start = withFrameNanos { it }
    while (true) {
        val now = withFrameNanos { it }
        val f = ((now - start) / (durationMs * 1_000_000f)).coerceIn(0f, 1f)
        val e = 1f - (1f - f) * (1f - f) * (1f - f)
        floatValue = from + (target - from) * e
        if (f >= 1f) break
    }
}

private class PullState(
    val scope: CoroutineScope,
    val thresholdPx: Float,
    val maxPx: Float,
    val onRefresh: () -> Unit,
    val isRefreshing: () -> Boolean
) {
    var pull = 0f                                   // how far the finger has pulled (px, with resistance)
    val shown = mutableFloatStateOf(0f)             // 0..1: how much of the dimming and the box is visible
    var armed by mutableStateOf(false)              // true from release until the page has lightened again
    private var job: Job? = null

    private fun updateShown() {
        shown.floatValue = (pull / thresholdPx).coerceIn(0f, 1f)
    }

    private fun release() {
        val trigger = pull >= thresholdPx
        pull = 0f
        job?.cancel()
        job = scope.launch {
            if (trigger) {
                armed = true
                val begin = System.currentTimeMillis()
                onRefresh()
                shown.animateTo(1f, 130)
                withFrameNanos { }                  // give the ViewModel a moment to raise its refreshing flag
                withFrameNanos { }
                while (isRefreshing()) delay(40)
                val elapsed = System.currentTimeMillis() - begin
                if (elapsed < 600) delay(600 - elapsed)
                shown.animateTo(0f, 280)            // the page lightens up again
                armed = false
            } else {
                shown.animateTo(0f, 160)
            }
        }
    }

    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            // pushing back up while pulled: shrink the pull before the list scrolls
            if (pull > 0f && available.y < 0f && source == NestedScrollSource.Drag) {
                val take = maxOf(available.y, -pull)
                pull += take
                updateShown()
                return Offset(0f, take)
            }
            return Offset.Zero
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            // the list is already at the top and the finger keeps pulling down
            if (source == NestedScrollSource.Drag && available.y > 0f && !armed) {
                job?.cancel()
                pull = (pull + available.y * 0.55f).coerceAtMost(maxPx)
                updateShown()
                return Offset(0f, available.y)
            }
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (pull > 0f) {
                release()
                return available
            }
            return Velocity.Zero
        }
    }
}

private fun Modifier.blockTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent().changes.forEach { it.consume() }
        }
    }
}

/**
 * Pull down at the top of a page to refresh. The taped box slides down from under the search header,
 * the page gradually darkens while pulling, stays dark while loading and lightens when done.
 * topInset = height of the search header that the box slides out from.
 */
@Composable
fun PullRefresh(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    topInset: Dp,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val latestRefresh = rememberUpdatedState(onRefresh)
    val latestRefreshing = rememberUpdatedState(refreshing)
    val state = remember(density) {
        PullState(
            scope = scope,
            thresholdPx = with(density) { 70.dp.toPx() },
            maxPx = with(density) { 130.dp.toPx() },
            onRefresh = { latestRefresh.value() },
            isRefreshing = { latestRefreshing.value }
        )
    }
    val topPx = with(density) { topInset.toPx() }
    val chipPx = with(density) { 56.dp.toPx() }
    val marginPx = with(density) { 10.dp.toPx() }
    val active by remember(state) { derivedStateOf { state.shown.floatValue > 0.001f } }

    Box(Modifier.fillMaxSize().nestedScroll(state.connection)) {
        content()
        if (active) {
            // darkening layer (blocks taps while loading)
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = state.shown.floatValue * 0.62f }
                    .background(Color.Black)
                    .then(if (state.armed) Modifier.blockTouches() else Modifier)
            )
            // the box slides down from beneath the search header
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset {
                        IntOffset(
                            0,
                            (topPx - chipPx + state.shown.floatValue * (chipPx + marginPx)).roundToInt()
                        )
                    }
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                BoxLoader(size = 40.dp, animate = state.armed)
            }
        }
    }
}
