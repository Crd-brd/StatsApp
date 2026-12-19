package com.example.clashapp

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

/** Dropdown listing starred ids. Renders nothing when the list is empty. */
@Composable
fun StarDropdown(items: List<Star>, compact: Boolean = false, onPick: (Star) -> Unit) {
    if (items.isNotEmpty()) {
        var open by remember { mutableStateOf(false) }
        Box {
            OutlinedButton(
                onClick = { open = true },
                contentPadding = PaddingValues(horizontal = if (compact) 10.dp else 16.dp)
            ) {
                Text(if (compact) "\u2B50 ${items.size} \u25BE" else "\u2B50 Starred (${items.size}) \u25BE")
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                items.forEach { s ->
                    DropdownMenuItem(
                        text = { Text(s.name + "  " + s.tag) },
                        onClick = {
                            open = false
                            onPick(s)
                        }
                    )
                }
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
            Text("\u2605 Starred", maxLines = 1, fontWeight = FontWeight.Bold)
        }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier, contentPadding = pad) {
            Text("\u2606 Star", maxLines = 1, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun ActionButton(text: String, modifier: Modifier = Modifier, primary: Boolean = false, onClick: () -> Unit) {
    val pad = PaddingValues(horizontal = 8.dp)
    if (primary) {
        Button(onClick = onClick, modifier = modifier, contentPadding = pad) {
            Text(text, maxLines = 1, fontWeight = FontWeight.Bold)
        }
    } else {
        FilledTonalButton(onClick = onClick, modifier = modifier, contentPadding = pad) {
            Text(text, maxLines = 1, fontWeight = FontWeight.Bold)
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
    colors: List<Color>,
    onPick: (Star) -> Unit
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(colors))
            .statusBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            LogoMark(64.dp)
            Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = value,
                onValueChange = onValue,
                label = { Text(hint) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onGo() }),
                modifier = Modifier.fillMaxWidth()
            )
            Button(onClick = onGo, modifier = Modifier.fillMaxWidth()) { Text("Search") }
            StarDropdown(starred, onPick = onPick)
        }
    }
}

/** Small search bar pinned to the top once results are showing. */
@Composable
fun CompactSearch(
    hint: String,
    value: String,
    onValue: (String) -> Unit,
    onGo: () -> Unit,
    starred: List<Star>,
    colors: List<Color>,
    onPick: (Star) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(colors))
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValue,
            placeholder = { Text(hint, fontSize = 13.sp) },
            singleLine = true,
            textStyle = TextStyle(fontSize = 14.sp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onGo() }),
            modifier = Modifier.weight(1f)
        )
        Button(onClick = onGo, contentPadding = PaddingValues(horizontal = 14.dp)) { Text("Go") }
        StarDropdown(starred, compact = true, onPick = onPick)
    }
}
