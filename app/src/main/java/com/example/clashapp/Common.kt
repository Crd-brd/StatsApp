package com.example.clashapp

import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.background
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content
    )
}

@Composable
fun PanelTitle(text: String) {
    Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
}

@Composable
fun Muted(text: String, size: Int = 12) {
    Text(text, fontSize = size.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
}

@Composable
fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label, Modifier.weight(1f), fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SwitchRow(
    title: String,
    desc: String?,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            if (desc != null) Muted(desc, 11)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

private fun compact(v: Int): String = if (v >= 10_000) "${v / 1000}k" else "$v"

/** Simple vertical bar chart. fromMin = true scales bars between the smallest and largest value. */
@Composable
fun BarChart(
    values: List<Int>,
    labels: List<String>,
    modifier: Modifier = Modifier,
    fromMin: Boolean = false,
    color: Color = MaterialTheme.colorScheme.primary
) {
    val hi = (values.maxOrNull() ?: 0)
    val lo = if (fromMin) (values.minOrNull() ?: 0) else 0
    val range = (hi - lo).coerceAtLeast(1)
    Row(
        modifier.fillMaxWidth().height(112.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        values.forEachIndexed { i, v ->
            val frac = if (fromMin) 0.1f + 0.9f * (v - lo) / range else v.toFloat() / hi.coerceAtLeast(1)
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                Text(compact(v), fontSize = 9.sp, maxLines = 1)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height((70f * frac).coerceAtLeast(2f).dp)
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                        .background(color)
                )
                Text(labels.getOrElse(i) { "" }, fontSize = 9.sp, maxLines = 1)
            }
        }
    }
}

/**
 * Line chart in the same style as the bar charts: values above, a smooth-looking line with dots and a soft
 * fill underneath, dates below. Points line up with the labels.
 */
@Composable
fun LineChart(
    values: List<Int>,
    labels: List<String>,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary
) {
    val n = values.size
    if (n < 2) return
    val hi = values.max()
    val lo = values.min()
    val range = (hi - lo).coerceAtLeast(1)
    val dotCenter = MaterialTheme.colorScheme.surface

    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            values.forEach { v ->
                Text(
                    compact(v), Modifier.weight(1f), fontSize = 9.sp, maxLines = 1,
                    textAlign = TextAlign.Center
                )
            }
        }
        Canvas(Modifier.fillMaxWidth().height(90.dp)) {
            val w = size.width
            val h = size.height
            val padY = 8.dp.toPx()
            fun px(i: Int) = w * (i + 0.5f) / n
            fun py(v: Int) = if (hi == lo) h / 2f else padY + (h - 2 * padY) * (1f - (v - lo).toFloat() / range)

            for (g in 0..2) {
                val y = padY + (h - 2 * padY) * g / 2f
                drawLine(color.copy(alpha = 0.12f), Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
            }
            val line = Path()
            val fill = Path()
            values.forEachIndexed { i, v ->
                val x = px(i)
                val y = py(v)
                if (i == 0) {
                    line.moveTo(x, y)
                    fill.moveTo(x, h)
                    fill.lineTo(x, y)
                } else {
                    line.lineTo(x, y)
                    fill.lineTo(x, y)
                }
            }
            fill.lineTo(px(n - 1), h)
            fill.close()
            drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.32f), color.copy(alpha = 0f))))
            drawPath(
                line, color,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            values.forEachIndexed { i, v ->
                drawCircle(color, 4.dp.toPx(), Offset(px(i), py(v)))
                drawCircle(dotCenter, 1.8.dp.toPx(), Offset(px(i), py(v)))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            labels.forEach { l ->
                Text(l, Modifier.weight(1f), fontSize = 9.sp, maxLines = 1, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
fun HBar(label: String, value: Int, max: Int) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(54.dp), fontSize = 12.sp)
        Box(
            Modifier
                .weight(1f)
                .height(14.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(value.toFloat() / max.coerceAtLeast(1))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(7.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
        Text("$value", Modifier.width(34.dp), fontSize = 12.sp, textAlign = TextAlign.End)
    }
}

/** Dropdown listing starred profiles, using the app's restrained rounded menu style. */
@Composable
fun StarDropdown(items: List<Star>, compact: Boolean = false, onPick: (Star) -> Unit) {
    if (items.isNotEmpty()) {
        var open by remember { mutableStateOf(false) }
        Box {
            OutlinedButton(
                onClick = { open = true },
                contentPadding = PaddingValues(horizontal = if (compact) 10.dp else 16.dp)
            ) {
                AppIcon(Ico.Star, iconSize = 16.dp, filled = true)
                Spacer(Modifier.width(6.dp))
                Text(if (compact) "${items.size}" else "Starred (${items.size})")
                Spacer(Modifier.width(2.dp))
                AppIcon(Ico.ChevronDown, iconSize = 16.dp)
            }
            StarredProfilesMenu(
                items = items,
                expanded = open,
                onDismissRequest = { open = false },
                onPick = {
                    open = false
                    onPick(it)
                }
            )
        }
    }
}

@Composable
private fun StarredProfilesMenu(
    items: List<Star>,
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onPick: (Star) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = Modifier
            .widthIn(min = 220.dp)
            .clip(shape)
            .background(cs.surface)
            .border(1.dp, cs.onSurface.copy(alpha = 0.12f), shape)
    ) {
        if (items.isEmpty()) {
            DropdownMenuItem(
                text = {
                    Text(
                        "No starred profiles yet",
                        color = cs.onSurface.copy(alpha = 0.62f),
                        fontSize = 13.sp
                    )
                },
                onClick = onDismissRequest,
                enabled = false
            )
        } else {
            items.forEach { profile ->
                DropdownMenuItem(
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(profile.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(
                                profile.tag,
                                fontSize = 11.sp,
                                color = cs.onSurface.copy(alpha = 0.58f),
                                maxLines = 1
                            )
                        }
                    },
                    onClick = { onPick(profile) }
                )
            }
        }
    }
}

/** Standout star button: filled when starred, outlined when not. */
@Composable
fun StarButton(starred: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val pad = PaddingValues(horizontal = 8.dp)
    if (starred) {
        Button(onClick = onClick, modifier = modifier, contentPadding = pad) {
            AppIcon(Ico.Star, iconSize = 16.dp, filled = true)
            Spacer(Modifier.width(6.dp))
            Text("Starred", maxLines = 1, fontWeight = FontWeight.Bold)
        }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier, contentPadding = pad) {
            AppIcon(Ico.Star, iconSize = 16.dp)
            Spacer(Modifier.width(6.dp))
            Text("Star", maxLines = 1, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun ActionButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: Ico? = null,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val pad = PaddingValues(horizontal = 8.dp)
    val content: @Composable RowScope.() -> Unit = {
        if (icon != null) {
            AppIcon(icon, iconSize = 16.dp)
            Spacer(Modifier.width(6.dp))
        }
        Text(text, maxLines = 1, fontWeight = FontWeight.Bold)
    }
    if (primary) {
        Button(onClick = onClick, modifier = modifier, enabled = enabled, contentPadding = pad, content = content)
    } else {
        FilledTonalButton(onClick = onClick, modifier = modifier, enabled = enabled, contentPadding = pad, content = content)
    }
}

/** Small "i" button that opens an explanation dialog. */
@Composable
fun InfoDot(onClick: () -> Unit) {
    Box(
        Modifier.clip(CircleShape).clickable(onClick = onClick).padding(5.dp),
        contentAlignment = Alignment.Center
    ) {
        AppIcon(Ico.Info, iconSize = 16.dp, tint = MaterialTheme.colorScheme.primary)
    }
}

/** Panel title that folds the panel open and closed. */
@Composable
fun CollapseHeader(
    title: String,
    open: Boolean,
    onToggle: () -> Unit,
    subtitle: String? = null,
    onInfo: (() -> Unit)? = null
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            PanelTitle(title)
            if (subtitle != null) Muted(subtitle, 11)
        }
        if (onInfo != null) InfoDot(onInfo)
        AppIcon(if (open) Ico.ChevronUp else Ico.ChevronDown, iconSize = 22.dp)
    }
}

/** A setting shown as a dropdown, so a stray touch while scrolling cannot change it. */
@Composable
fun SettingDropdown(
    title: String,
    hint: String?,
    current: String,
    options: List<Pair<Int, String>>,
    onSelect: (Int) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            if (hint != null) Muted(hint, 11)
        }
        Box {
            OutlinedButton(onClick = { open = true }) {
                Text(current)
                Spacer(Modifier.width(6.dp))
                AppIcon(Ico.ChevronDown, iconSize = 16.dp)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { (value, label) ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = {
                            open = false
                            onSelect(value)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun PanelHeader(title: String, onInfo: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        PanelTitle(title)
        if (onInfo != null) InfoDot(onInfo)
    }
}

// ---------------------------------------------------------------- search bar

/** Rounded search field with the search button built in. */
@Composable
fun PillSearch(
    value: String,
    onValue: (String) -> Unit,
    hint: String,
    onGo: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp
) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(height / 2)
    Row(
        modifier
            .height(height)
            .clip(shape)
            .background(cs.surface)
            .border(1.dp, cs.onSurface.copy(alpha = 0.14f), shape)
            .padding(start = 18.dp, end = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValue,
            singleLine = true,
            textStyle = TextStyle(color = cs.onSurface, fontSize = 15.sp),
            cursorBrush = SolidColor(cs.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onGo() }),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(hint, fontSize = 15.sp, color = cs.onSurface.copy(alpha = 0.5f), maxLines = 1)
                    }
                    inner()
                }
            }
        )
        Box(
            Modifier
                .size(height - 10.dp)
                .clip(CircleShape)
                .background(cs.primary)
                .clickable(onClick = onGo),
            contentAlignment = Alignment.Center
        ) {
            AppIcon(Ico.Search, iconSize = 20.dp, tint = cs.onPrimary)
        }
    }
}

/** Big, centered search shown before the first search. */
@Composable
fun CenteredSearch(
    title: String,
    hint: String,
    value: String,
    onValue: (String) -> Unit,
    onGo: () -> Unit,
    starred: List<Star>,
    onPick: (Star) -> Unit
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(LocalExtras.current.hero))
            .statusBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            LogoMark(64.dp)
            Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            PillSearch(value, onValue, hint, onGo, Modifier.fillMaxWidth(), height = 56.dp)
            StarDropdown(starred, onPick = onPick)
        }
    }
}

/** Compact search field with the starred selector integrated into its trailing section. */
@Composable
fun CompactSearch(
    hint: String,
    value: String,
    onValue: (String) -> Unit,
    onGo: () -> Unit,
    starred: List<Star>,
    onPick: (Star) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    var focused by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .height(46.dp)
            .clip(shape)
            .background(cs.surface)
            .border(1.dp, cs.onSurface.copy(alpha = 0.14f), shape),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier.weight(4f).fillMaxHeight().padding(start = 15.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValue,
                singleLine = true,
                textStyle = TextStyle(color = cs.onSurface, fontSize = 14.sp),
                cursorBrush = SolidColor(cs.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onGo() }),
                modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused },
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) {
                            Text(
                                hint,
                                fontSize = 14.sp,
                                color = cs.onSurface.copy(alpha = 0.5f),
                                maxLines = 1
                            )
                        }
                        inner()
                    }
                }
            )
            if (value.isNotEmpty()) {
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .clickable { onValue("") },
                    contentAlignment = Alignment.Center
                ) {
                    Text("×", fontSize = 20.sp, color = cs.onSurface.copy(alpha = 0.62f))
                }
            }
        }

        Box(
            Modifier
                .width(1.dp)
                .height(24.dp)
                .background(cs.onSurface.copy(alpha = 0.16f))
        )

        Box(Modifier.weight(1f).fillMaxHeight()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable {
                        if (focused) onGo() else menuOpen = true
                    },
                contentAlignment = Alignment.Center
            ) {
                if (focused) {
                    AppIcon(Ico.Search, iconSize = 19.dp, tint = cs.primary)
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        AppIcon(Ico.Star, iconSize = 17.dp, tint = cs.primary, filled = true)
                        AppIcon(Ico.ChevronDown, iconSize = 14.dp, tint = cs.onSurface.copy(alpha = 0.72f))
                    }
                }
            }
            StarredProfilesMenu(
                items = starred,
                expanded = menuOpen && !focused,
                onDismissRequest = { menuOpen = false },
                onPick = {
                    menuOpen = false
                    onPick(it)
                }
            )
        }
    }
}

// ---------------------------------------------------------------- fade on scroll

/**
 * Tracks scroll direction. Scrolling down fades the search bar out, scrolling up fades it back in.
 * Only an alpha value changes while scrolling (no recomposition, no relayout), so it stays smooth.
 */
class CollapseState {
    var offset by mutableFloatStateOf(0f)        // 0 = shown ... -maxPx = hidden
    var maxPx by mutableFloatStateOf(0f)         // height of the search bar
    val hidden: Boolean by derivedStateOf { maxPx > 0f && offset <= -maxPx + 1f }

    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (maxPx > 0f) offset = (offset + available.y).coerceIn(-maxPx, 0f)
            return Offset.Zero
        }
    }
}

/** Search bar floats above the content; the content gets top padding so nothing starts underneath it. */
@Composable
fun SearchScaffold(
    state: CollapseState,
    searchBar: @Composable () -> Unit,
    topActionsHeight: Dp = 0.dp,
    topActions: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit
) {
    val density = LocalDensity.current
    val hero = LocalExtras.current.hero
    val statusDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var barPx by remember { mutableIntStateOf(0) }
    val barHeight = with(density) { barPx.toDp() }

    Box(Modifier.fillMaxSize().nestedScroll(state.connection)) {
        content(PaddingValues(top = statusDp + barHeight + topActionsHeight))

        Column(Modifier.align(Alignment.TopCenter)) {
            // status bar area always stays solid so icons never sit on top of scrolling content
            Box(Modifier.fillMaxWidth().height(statusDp).background(hero.first()))
            if (!state.hidden) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .onSizeChanged {
                            barPx = it.height
                            state.maxPx = it.height.toFloat()
                        }
                        .graphicsLayer {
                            alpha = (1f + state.offset / state.maxPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                        }
                        .background(Brush.verticalGradient(hero))
                ) {
                    searchBar()
                }
            }
        }

        if (topActions != null) {
            val searchVisible = (1f + state.offset / state.maxPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = statusDp + barHeight * searchVisible + 12.dp, end = 14.dp)
            ) {
                topActions()
            }
        }
    }
}
