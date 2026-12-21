package com.example.clashapp

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// The taped cardboard box animation, redrawn from the SVG keyframes (3 s loop in the original).
// A loader reads better a little quicker, so one loop takes 2 s here.
private const val LOOP_NANOS = 2_000_000_000L

// the part of the original 680 x 320 drawing that is shown (a square around the box)
private const val VIEW = 250f
private const val VIEW_X = 215f
private const val VIEW_Y = 43f

private val C_BACK = Color(0xFF8F6030)
private val C_FRONT = Color(0xFFC8935A)
private val C_LEFT = Color(0xFFDDAB6F)
private val C_RIGHT = Color(0xFFD4A063)
private val C_TAPE = Color(0xFFEBD6AE)
private val C_SHADOW = Color(0x24000000)

private class Track(val t: FloatArray, val v: FloatArray)

private fun track(vararg pairs: Pair<Float, Float>) =
    Track(FloatArray(pairs.size) { pairs[it].first }, FloatArray(pairs.size) { pairs[it].second })

/** Value of a keyframe track at x (0..1), easing in and out between keyframes like CSS ease-in-out. */
private fun Track.at(x: Float): Float {
    if (x <= t.first()) return v.first()
    for (i in 1 until t.size) {
        if (x <= t[i]) {
            val span = t[i] - t[i - 1]
            val f = if (span <= 0f) 1f else (x - t[i - 1]) / span
            val e = f * f * (3f - 2f * f)
            return v[i - 1] + (v[i] - v[i - 1]) * e
        }
    }
    return v.last()
}

private val BOX_TX = track(
    0f to 0f, 0.54f to 0f, 0.60f to -2f, 0.64f to 2f, 0.68f to -2f, 0.72f to 2f,
    0.76f to -1f, 0.82f to 1f, 0.88f to 0f, 1f to 0f
)
private val BOX_TY = track(
    0f to 0f, 0.06f to 0f, 0.20f to -34f, 0.34f to 0f, 0.44f to -12f, 0.54f to 0f, 1f to 0f
)
private val BOX_ROT = track(
    0f to 0f, 0.06f to 0f, 0.20f to -4f, 0.34f to 0f, 0.44f to 3f, 0.54f to 0f, 0.60f to -1.2f,
    0.64f to 1.2f, 0.68f to -1.2f, 0.72f to 1.2f, 0.76f to -0.6f, 0.82f to 0.6f, 0.88f to 0f, 1f to 0f
)
private val BOX_SX = track(
    0f to 1f, 0.06f to 1.06f, 0.20f to 0.97f, 0.34f to 1.07f, 0.44f to 0.99f, 0.54f to 1.03f,
    0.60f to 1.01f, 0.64f to 1.02f, 0.68f to 1.02f, 0.72f to 1.02f, 0.76f to 1.01f, 0.82f to 1f,
    0.88f to 1f, 1f to 1f
)
private val BOX_SY = track(
    0f to 1f, 0.06f to 0.92f, 0.20f to 1.05f, 0.34f to 0.91f, 0.44f to 1.02f, 0.54f to 0.96f,
    0.60f to 1.01f, 0.64f to 1.02f, 0.68f to 1.02f, 0.72f to 1.02f, 0.76f to 1.01f, 0.82f to 1f,
    0.88f to 1f, 1f to 1f
)
// left flap rotation in degrees; the right flap is the mirror image (negative)
private val FLAP = track(
    0f to 0f, 0.06f to 0f, 0.20f to -14f, 0.34f to 1f, 0.44f to -9f, 0.54f to 0f, 0.58f to -14f,
    0.62f to -8f, 0.66f to -16f, 0.70f to -9f, 0.74f to -15f, 0.80f to -5f, 0.88f to 0f, 1f to 0f
)
private val TAPE_TOP_SX = track(
    0f to 1f, 0.62f to 1f, 0.66f to 1.04f, 0.70f to 1f, 0.74f to 1.04f, 0.80f to 1f, 1f to 1f
)
private val TAPE_TOP_SY = track(
    0f to 1f, 0.06f to 1f, 0.20f to 1.4f, 0.34f to 1f, 0.44f to 1.25f, 0.54f to 1f, 0.58f to 1.4f,
    0.62f to 1.23f, 0.66f to 1.45f, 0.70f to 1.25f, 0.74f to 1.42f, 0.80f to 1.12f, 0.88f to 1f, 1f to 1f
)
private val TAPE_FRONT_SY = track(
    0f to 1f, 0.06f to 1f, 0.20f to 1.05f, 0.34f to 1f, 0.44f to 1.03f, 0.54f to 1f, 0.58f to 1.06f,
    0.66f to 1.08f, 0.74f to 1.07f, 0.80f to 1.02f, 0.88f to 1f, 1f to 1f
)
private val SHADOW = track(
    0f to 1f, 0.06f to 1.06f, 0.20f to 0.72f, 0.34f to 1.08f, 0.44f to 0.88f, 0.54f to 1f, 1f to 1f
)

private class BoxShapes {
    val back = Path().apply {
        moveTo(276f, 118f); lineTo(404f, 118f); lineTo(420f, 170f); lineTo(260f, 170f); close()
    }
    val leftFlap = Path().apply {
        moveTo(260f, 170f); lineTo(340f, 170f); lineTo(340f, 118f); lineTo(276f, 118f); close()
    }
    val rightFlap = Path().apply {
        moveTo(340f, 170f); lineTo(420f, 170f); lineTo(404f, 118f); lineTo(340f, 118f); close()
    }
}

private fun DrawScope.drawBox(t: Float, p: BoxShapes) {
    val k = this.size.minDimension / VIEW
    scale(k, k, Offset.Zero) {
        translate(-VIEW_X, -VIEW_Y) {
            // soft shadow on the ground
            val sh = SHADOW.at(t)
            scale(sh, sh, Offset(340f, 272f)) {
                drawOval(C_SHADOW, Offset(248f, 264f), Size(184f, 16f))
            }
            // the box bounces, squashes and shakes about its bottom centre
            val origin = Offset(340f, 254f)
            translate(BOX_TX.at(t), BOX_TY.at(t)) {
                rotate(BOX_ROT.at(t), origin) {
                    scale(BOX_SX.at(t), BOX_SY.at(t), origin) {
                        drawPath(p.back, C_BACK)
                        drawRect(C_FRONT, Offset(260f, 170f), Size(160f, 84f))
                        val flap = FLAP.at(t)
                        rotate(flap, Offset(260f, 170f)) { drawPath(p.leftFlap, C_LEFT) }
                        rotate(-flap, Offset(420f, 170f)) { drawPath(p.rightFlap, C_RIGHT) }
                        scale(1f, TAPE_FRONT_SY.at(t), Offset(340f, 170f)) {
                            drawRect(C_TAPE, Offset(324f, 170f), Size(32f, 46f))
                        }
                        scale(TAPE_TOP_SX.at(t), TAPE_TOP_SY.at(t), Offset(340f, 170f)) {
                            drawRect(C_TAPE, Offset(324f, 118f), Size(32f, 52f))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Small loading animation: the taped cardboard box. animate = false shows the box at rest.
 * Only the draw step reads the animation time, so nothing is recomposed while it plays.
 */
@Composable
fun BoxLoader(modifier: Modifier = Modifier, size: Dp = 36.dp, animate: Boolean = true) {
    val phase = remember { mutableFloatStateOf(0f) }
    val shapes = remember { BoxShapes() }
    if (animate) {
        LaunchedEffect(Unit) {
            val start = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                phase.floatValue = ((now - start) % LOOP_NANOS) / LOOP_NANOS.toFloat()
            }
        }
    }
    Canvas(modifier.size(size)) { drawBox(phase.floatValue, shapes) }
}
