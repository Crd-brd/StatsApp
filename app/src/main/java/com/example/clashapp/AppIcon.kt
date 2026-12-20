package com.example.clashapp

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val pathCache = HashMap<Ico, Path>()

private fun pathFor(icon: Ico): Path =
    pathCache.getOrPut(icon) { PathParser().parsePathString(icon.d).toPath() }

/** Rounded line icon (Lucide outlines), drawn straight from path data. No fonts or images needed. */
@Composable
fun AppIcon(
    icon: Ico,
    modifier: Modifier = Modifier,
    iconSize: Dp = 20.dp,
    tint: Color = LocalContentColor.current,
    filled: Boolean = false,
    strokeWidth: Float = 2f
) {
    val path = remember(icon) { pathFor(icon) }
    Canvas(modifier.size(iconSize)) {
        val k = this.size.minDimension / 24f
        scale(k, k, Offset.Zero) {
            if (filled) drawPath(path, tint, style = Fill)
            drawPath(path, tint, style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** Small icon followed by text, on one line. */
@Composable
fun IconText(
    icon: Ico,
    text: String,
    modifier: Modifier = Modifier,
    iconSize: Dp = 14.dp,
    fontSize: TextUnit = 12.sp,
    color: Color = LocalContentColor.current,
    fontWeight: FontWeight? = null
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        AppIcon(icon, iconSize = iconSize, tint = color)
        Spacer(Modifier.width(4.dp))
        Text(text, fontSize = fontSize, color = color, fontWeight = fontWeight, maxLines = 1)
    }
}
