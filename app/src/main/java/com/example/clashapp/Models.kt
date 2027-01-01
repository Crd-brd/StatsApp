package com.example.clashapp

data class Player(
    val tag: String,
    val name: String,
    val expLevel: Int,
    val trophies: Int,
    val bestTrophies: Int,
    val wins: Int,
    val losses: Int,
    val battleCount: Int,
    val threeCrownWins: Int,
    val challengeMaxWins: Int,
    val warDayWins: Int,
    val starPoints: Int,
    val donations: Int,
    val donationsReceived: Int,
    val totalDonations: Int,
    val role: String?,
    val arena: Arena?,
    val clan: ClanInfo?,
    val currentFavouriteCard: FavCard?,
    val currentDeck: List<Card>?,
    val cards: List<Card>?,
    val badges: List<Badge>?
)

data class Arena(val name: String?)
data class BadgeUrls(val small: String?, val medium: String?, val large: String?)
data class ClanInfo(val tag: String, val name: String, val badgeUrls: BadgeUrls?)

data class Badge(val name: String?, val level: Int, val maxLevel: Int, val progress: Int, val iconUrls: BadgeIcons?)
data class BadgeIcons(val large: String?)
data class FavCard(val name: String?, val iconUrls: IconUrls?)

data class Card(
    val name: String,
    val level: Int,
    val maxLevel: Int,
    val elixirCost: Int?,
    val rarity: String?,
    val iconUrls: IconUrls?
)
data class IconUrls(val medium: String?)

data class ClanSearchResult(val tag: String, val name: String, val members: Int? = null, val clanScore: Int? = null, val location: Location? = null)

data class Clan(
    val tag: String,
    val name: String,
    val description: String?,
    val type: String?,
    val clanScore: Int,
    val clanWarTrophies: Int,
    val requiredTrophies: Int,
    val donationsPerWeek: Int,
    val members: Int,
    val location: Location?,
    val badgeUrls: BadgeUrls?,
    val memberList: List<ClanMember>?
)
data class Location(val name: String?)

data class ClanMember(
    val tag: String,
    val name: String,
    val role: String?,
    val expLevel: Int,
    val trophies: Int,
    val clanRank: Int,
    val previousClanRank: Int,
    val donations: Int,
    val donationsReceived: Int,
    val lastSeen: String?,
    val arena: Arena?
)

// ---- River race log (past wars) ----
data class RaceLog(val items: List<RaceWeek>?)
data class RaceWeek(val seasonId: Int, val sectionIndex: Int, val standings: List<Standing>?)
data class Standing(val rank: Int, val trophyChange: Int, val clan: RaceClan?)
data class RaceClan(val tag: String?, val name: String?, val fame: Int, val participants: List<RaceParticipant>?)
data class RaceParticipant(val tag: String?, val name: String?, val fame: Int, val decksUsed: Int)

// ---- Current river race (live war) ----
data class CurrentRace(
    val state: String?,
    val sectionIndex: Int,
    val periodIndex: Int,
    val periodType: String?,
    val clan: LiveClan?,
    val clans: List<LiveClan>?
)
data class LiveClan(
    val tag: String?,
    val name: String?,
    val fame: Int,
    val repairPoints: Int,
    val periodPoints: Int,
    val clanScore: Int,
    val participants: List<LiveParticipant>?
)
data class LiveParticipant(
    val tag: String?,
    val name: String?,
    val fame: Int,
    val repairPoints: Int,
    val boatAttacks: Int,
    val decksUsed: Int,
    val decksUsedToday: Int
)

// ---- Battle log ----
data class Battle(
    val type: String?,
    val battleTime: String?,
    val arena: Arena?,
    val gameMode: GameMode?,
    val team: List<BattleSide>?,
    val opponent: List<BattleSide>?
)
data class GameMode(val name: String?)
data class BattleSide(
    val tag: String?,
    val name: String?,
    val startingTrophies: Int?,
    val trophyChange: Int?,
    val crowns: Int,
    val cards: List<BattleCard>?,
    val supportCards: List<BattleCard>?,        // tower troop, e.g. Tower Princess
    val clan: ClanInfo?,
    val elixirLeaked: Double?,
    val kingTowerHitPoints: Int?,
    val princessTowersHitPoints: List<Int>?
)
data class BattleCard(
    val name: String?,
    val level: Int,
    val maxLevel: Int,
    val elixirCost: Int?,
    val rarity: String?,
    val iconUrls: IconUrls?
)
