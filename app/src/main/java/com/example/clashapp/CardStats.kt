package com.example.clashapp

enum class Outcome { WIN, LOSS, DRAW }

/** One battle from the player's point of view. */
class BattleView(
    val battle: Battle,
    val me: BattleSide,
    val opponents: List<BattleSide>,
    val outcome: Outcome,
    val timeMs: Long?
) {
    val isFriendly: Boolean get() = battle.type?.contains("friendly", ignoreCase = true) == true
}

fun myBattles(battles: List<Battle>, playerTag: String): List<BattleView> =
    battles.mapNotNull { b ->
        val team = b.team.orEmpty()
        val me = team.firstOrNull { it.tag.equals(playerTag, ignoreCase = true) } ?: team.firstOrNull()
            ?: return@mapNotNull null
        val opps = b.opponent.orEmpty()
        val first = opps.firstOrNull() ?: return@mapNotNull null
        val outcome = when {
            me.crowns > first.crowns -> Outcome.WIN
            me.crowns < first.crowns -> Outcome.LOSS
            else -> Outcome.DRAW
        }
        BattleView(b, me, opps, outcome, parseApiTime(b.battleTime))
    }

/** Battles that count for card statistics: no friendlies and with decks on both sides. */
fun countedBattles(views: List<BattleView>): List<BattleView> =
    views.filter { !it.isFriendly && it.me.cards.orEmpty().isNotEmpty() }

fun prettyMode(raw: String?): String {
    if (raw.isNullOrBlank()) return "Battle"
    return raw.replace('_', ' ').replace(Regex("([a-z])([A-Z])"), "$1 $2").trim()
}

class CardStat(val name: String, val icon: String?, val uses: Int, val wins: Int, val losses: Int) {
    /** Win percentage, or -1 when there is no data. */
    val winPct: Int get() = if (uses == 0) -1 else wins * 100 / uses
}

private fun bump(map: HashMap<String, CardStat>, name: String, icon: String?, outcome: Outcome) {
    val o = map[name]
    map[name] = CardStat(
        name,
        icon ?: o?.icon,
        (o?.uses ?: 0) + 1,
        (o?.wins ?: 0) + if (outcome == Outcome.WIN) 1 else 0,
        (o?.losses ?: 0) + if (outcome == Outcome.LOSS) 1 else 0
    )
}

/** How often the player used each of their cards and how many of those battles were won. */
fun myCardStats(counted: List<BattleView>): Map<String, CardStat> {
    val map = HashMap<String, CardStat>()
    for (v in counted) {
        for (c in v.me.cards.orEmpty().distinctBy { it.name }) {
            val n = c.name ?: continue
            bump(map, n, c.iconUrls?.medium, v.outcome)
        }
    }
    return map
}

/** How often each card showed up in the opponents' decks and how the player did against it. */
fun opponentCardStats(counted: List<BattleView>): List<CardStat> {
    val map = HashMap<String, CardStat>()
    for (v in counted) {
        val cards = v.opponents.flatMap { it.cards.orEmpty() }.distinctBy { it.name }
        for (c in cards) {
            val n = c.name ?: continue
            bump(map, n, c.iconUrls?.medium, v.outcome)
        }
    }
    return map.values.sortedWith(compareByDescending<CardStat> { it.uses }.thenBy { it.name })
}

/** Clan Wars 2 numbers of one player, taken from the clan's war log and the live war. */
class PlayerWar(
    val clanName: String?,
    val weeks: List<WeekSummary>,            // newest first
    val cells: List<WeekCell?>,              // this player's result per war, aligned with weeks
    val thisWeek: LiveParticipant?,
    val periodType: String?
)

// pages inside the player tab (the profile itself is 0)
const val SUB_CARDS = 1
const val SUB_BATTLES = 2
const val SUB_HISTORY = 3
