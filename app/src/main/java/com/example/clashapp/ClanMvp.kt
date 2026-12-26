package com.example.clashapp

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * The MVP ranking. "This week" (default) uses this week's donations and the running war's fame;
 * "Overall" uses the tracked 28-day donations and the last 5 wars.
 */
internal fun LazyListScope.mvpItems(
    vm: MainViewModel,
    clan: Clan,
    all: List<MemberView>,
    hasWar: Boolean,
    hasHist: Boolean,
    live: Load<CurrentRace>
) {
    val week = vm.mvpMode == 0
    val weekWar = liveWarData(live.dataOrNull())
    val members = if (week) buildMembers(clan, weekWar, null) else all
    val useWar = if (week) weekWar != null else hasWar
    val useHist = if (week) false else hasHist
    val ranked = rankByMvp(members)
    val maxDon = (ranked.maxOfOrNull { it.donBasis } ?: 1).coerceAtLeast(1)
    val maxWar = (ranked.maxOfOrNull { it.warFame } ?: 1).coerceAtLeast(1)

    item {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) { MvpModeChips(vm) }
    }
    item {
        Column(Modifier.padding(16.dp)) {
            MvpIntro(week, useWar, useHist, loading = week && live is Load.Loading, failed = week && live is Load.Error)
        }
    }
    itemsIndexed(ranked, key = { _, v -> v.m.tag }) { i, v ->
        MvpRow(i + 1, v, maxDon, maxWar, useWar, useHist) { vm.openPlayer(v.m.tag) }
    }
    item { Spacer(Modifier.height(16.dp)) }
}

@Composable
private fun MvpModeChips(vm: MainViewModel) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = vm.mvpMode == 0, onClick = { vm.mvpMode = 0 }, label = { Text("This week") })
        FilterChip(selected = vm.mvpMode == 1, onClick = { vm.mvpMode = 1 }, label = { Text("Overall (28 days, 5 wars)") })
    }
}

@Composable
private fun MvpIntro(week: Boolean, hasWar: Boolean, hasHist: Boolean, loading: Boolean, failed: Boolean) {
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(Ico.Crown, iconSize = 20.dp, tint = Color(0xFFFFC107), filled = true)
            Spacer(Modifier.width(8.dp))
            PanelTitle(if (week) "MVP of this week" else "MVP ranking")
        }
        if (week) {
            Muted(
                if (hasWar) {
                    "Score out of 100 = 40% donations this week + 60% fame in the running war. " +
                        "Each part is measured against the clan's best."
                } else {
                    "Score out of 100 = donations this week only. Nobody has earned war fame yet " +
                        "(training days give none), so the war part is added as soon as fame appears."
                },
                12
            )
            if (loading) Muted("Loading the running war\u2026", 11)
            if (failed) Muted("The running war could not be loaded, so only donations count right now.", 11)
        } else {
            val don = if (hasHist) "tracked donations over the last 28 days" else "this week's donations"
            Muted(
                if (hasWar) "Score out of 100 = 40% $don + 60% war fame (last 5 wars). Each part is measured against the clan's best."
                else "Score out of 100 = $don (the war log is not available for this clan). Measured against the clan's best.",
                12
            )
        }
        Muted("Tap a player to open the profile.", 11)
    }
}

@Composable
private fun MvpRow(
    pos: Int,
    v: MemberView,
    maxDon: Int,
    maxWar: Int,
    hasWar: Boolean,
    hasHist: Boolean,
    onOpen: () -> Unit
) {
    val m = v.m
    val donMax = if (hasWar) 40 else 100
    val donPts = (donMax * v.donBasis.toFloat() / maxDon).roundToInt()
    val warPts = if (hasWar) (60 * v.warFame.toFloat() / maxWar).roundToInt() else 0

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onOpen)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(38.dp)) {
                if (pos == 1) {
                    AppIcon(Ico.Crown, iconSize = 24.dp, tint = Color(0xFFFFC107), filled = true)
                } else {
                    Text("#$pos", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(m.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Muted(roleLabel(m.role), 11)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "${v.mvpScore}", fontSize = 22.sp, fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.secondary
                )
                Muted("of 100", 10)
            }
        }
        ScorePart(
            "Donations", donPts, donMax,
            "${v.donBasis} " + if (hasHist) "tracked (28 days)" else "this week"
        )
        if (hasWar) ScorePart("War", warPts, 60, "${v.warFame} fame  \u2022  ${v.warDecks} decks")
    }
}

@Composable
private fun ScorePart(label: String, points: Int, max: Int, detail: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label, Modifier.width(66.dp), fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
            Box(
                Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth((points.toFloat() / max).coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
            Text(
                "$points/$max", Modifier.width(48.dp), fontSize = 11.sp, textAlign = TextAlign.End,
                fontWeight = FontWeight.SemiBold
            )
        }
        Muted(detail, 10)
    }
}
