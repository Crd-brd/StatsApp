package com.example.clashapp

import android.app.Application
import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.ByteArrayOutputStream
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException

sealed interface Load<out T> {
    object Idle : Load<Nothing>
    object Loading : Load<Nothing>
    data class Success<T>(val data: T) : Load<T>
    data class Error(val message: String) : Load<Nothing>
}

fun <T> Load<T>.dataOrNull(): T? = if (this is Load.Success) this.data else null

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx: Context = app.applicationContext
    private val store = Store(ctx)
    private val api = Api.service

    // short in-memory cache so switching tabs / re-opening never re-downloads within 2 minutes
    private val cache = HashMap<String, Pair<Long, Any>>()

    var tab by mutableIntStateOf(0)
    var onHome by mutableStateOf(true)
    var homeSearchIsClan by mutableStateOf(false)
    var clanNameResults by mutableStateOf<List<ClanSearchResult>>(emptyList())
    var playerInput by mutableStateOf("")
    var clanInput by mutableStateOf("")

    // clan tab UI state
    var clanPage by mutableIntStateOf(0)       // 0 Overview, 1 War, 2 Analytics, 3 History, 4 Copy
    var sort by mutableStateOf(SortKey.RANK)
    var copyAsTsv by mutableStateOf(false)
    var expandedTag by mutableStateOf<String?>(null)
    var expandedSnap by mutableStateOf<Long?>(null)
    var trendTag by mutableStateOf<String?>(null)
    var trendMetric by mutableIntStateOf(0)
    var toast by mutableStateOf<String?>(null)

    // navigation: system back walks through the pages you visited
    private data class Page(val tab: Int, val tag: String?, val sub: Int)
    private val backStack = ArrayDeque<Page>()
    private var curPlayer: String? = null
    private var curClan: String? = null
    var showExit by mutableStateOf(false)
    var settingsSub by mutableIntStateOf(0)          // 0 = settings, 1 = libraries & credits

    // profile sections
    var detailsOpen by mutableStateOf(true)
    var warDetailsOpen by mutableStateOf(false)
    var battlesOpen by mutableStateOf(false)
    var cardsOpen by mutableStateOf(false)
    var cardsTab by mutableIntStateOf(0)            // 0 = my cards, 1 = opponents' cards
    var cardsSort by mutableIntStateOf(0)           // 0 = usage, 1 = win rate, 2 = level
    var showAllBattles by mutableStateOf(false)
    var playerSub by mutableIntStateOf(0)           // 0 profile, 1 all cards, 2 all battles, 3 profile history
    var mvpMode by mutableIntStateOf(0)             // 0 = this week (default), 1 = last 28 days / 5 wars
    var profileHistOpen by mutableStateOf(false)
    var profileSaveOptionsOpen by mutableStateOf(false)
    var profileMetric by mutableIntStateOf(0)
    var expandedProfileSnap by mutableStateOf<Long?>(null)
    var showAllCards by mutableStateOf(false)
    var expandedBattle by mutableStateOf<String?>(null)

    // pull-to-refresh: true while a refresh that keeps the current page on screen is running
    var refreshing by mutableStateOf(false)
        private set
    private var silentPending = 0

    // app updates
    var updateUi by mutableStateOf<UpdateUi>(UpdateUi.Idle)
        private set

    // copy page
    var selectedTags by mutableStateOf<Set<String>>(emptySet())
    var copyIncludeWar by mutableStateOf(false)

    // analytics: all-players war table
    var warTableOpen by mutableStateOf(false)
    var warTableMetric by mutableIntStateOf(0)       // 0 = fame, 1 = decks used

    // persisted state
    var settings by mutableStateOf(store.loadSettings())
        private set
    var stars by mutableStateOf(store.loadStars())
        private set
    var recentProfiles by mutableStateOf(store.loadRecentProfiles())
        private set

    fun recordRecent(tag: String, name: String, isClan: Boolean) {
        val clean = "#" + cleanTag(tag)
        if (clean == "#") return
        recentProfiles = listOf(RecentProfile(clean, name, isClan)) + recentProfiles.filterNot {
            it.isClan == isClan && it.tag.equals(clean, ignoreCase = true)
        }
        store.saveRecentProfiles(recentProfiles)
    }
    var defaultClan by mutableStateOf(store.defaultClan)
        private set
    var defaultPlayer by mutableStateOf(store.defaultPlayer)
        private set

    private val _player = MutableStateFlow<Load<Player>>(Load.Idle)
    val player: StateFlow<Load<Player>> = _player

    private val _clan = MutableStateFlow<Load<Clan>>(Load.Idle)
    val clan: StateFlow<Load<Clan>> = _clan

    private val _war = MutableStateFlow<Load<WarData>>(Load.Idle)
    val war: StateFlow<Load<WarData>> = _war

    private val _live = MutableStateFlow<Load<CurrentRace>>(Load.Idle)
    val live: StateFlow<Load<CurrentRace>> = _live

    private val _battles = MutableStateFlow<Load<List<Battle>>>(Load.Idle)
    val battles: StateFlow<Load<List<Battle>>> = _battles
    private var battlesTag: String? = null

    private val _playerWar = MutableStateFlow<Load<PlayerWar>>(Load.Idle)
    val playerWar: StateFlow<Load<PlayerWar>> = _playerWar
    private var playerWarTag: String? = null

    var storage by mutableStateOf(StorageInfo(0L, 0L))
        private set
    var compactPreview by mutableStateOf<Pair<Int, Int>?>(null)

    private val _profileHistory = MutableStateFlow<List<ProfileSnapshot>>(emptyList())
    val profileHistory: StateFlow<List<ProfileSnapshot>> = _profileHistory
    var profileBytes by mutableStateOf(0L)
        private set

    private val _history = MutableStateFlow<List<Snapshot>>(emptyList())
    val history: StateFlow<List<Snapshot>> = _history
    private val _weeklyHistory = MutableStateFlow<List<Snapshot>>(emptyList())
    val weeklyHistory: StateFlow<List<Snapshot>> = _weeklyHistory
    private val _weeklyProfileHistory = MutableStateFlow<List<ProfileSnapshot>>(emptyList())
    val weeklyProfileHistory: StateFlow<List<ProfileSnapshot>> = _weeklyProfileHistory

    private fun cleanTag(raw: String) =
        raw.trim().uppercase().removePrefix("#").replace("O", "0")

    // ------------------------------------------------------------ searching

    private fun same(a: String?, b: String?) = a != null && b != null && a.equals(b, ignoreCase = true)

    private fun currentPage(): Page = when (tab) {
        0 -> Page(0, curPlayer, playerSub)
        1 -> Page(1, curClan, clanPage)
        else -> Page(2, null, settingsSub)
    }

    private fun pushCurrent() {
        val p = currentPage()
        if (backStack.lastOrNull() != p) backStack.addLast(p)
        while (backStack.size > 40) backStack.removeFirst()
    }

    /** Opens another page of the clan tab; back returns to the page you came from. */
    fun openClanPage(page: Int) {
        if (page == clanPage) return
        pushCurrent()
        if (page == PAGE_MVP) mvpMode = 0
        clanPage = page
    }

    fun selectTab(i: Int) {
        if (i !in 0..2 || (!onHome && i == tab)) return
        if (!onHome) pushCurrent()
        tab = i
        onHome = false
    }

    fun showHome() {
        onHome = true
        backStack.clear()
    }

    /** Returns false when there is nothing left to go back to (the caller then offers to exit). */
    fun goBack(): Boolean {
        if (onHome) return false
        if (tab == 2 && settingsSub != 0) {
            settingsSub = 0
            return true
        }
        if (tab == 0 && playerSub != 0) {
            playerSub = 0
            return true
        }
        val p = backStack.removeLastOrNull()
        if (p == null) {
            onHome = true
            return true
        }
        tab = p.tab
        when (p.tab) {
            0 -> {
                val t = p.tag
                if (t != null && !same(t, curPlayer)) {
                    playerInput = t
                    runPlayerSearch(false)
                }
                playerSub = p.sub
            }
            1 -> {
                clanPage = p.sub
                val t = p.tag
                if (t != null && !same(t, curClan)) {
                    clanInput = t
                    runClanSearch(false)
                }
            }
            else -> settingsSub = p.sub
        }
        onHome = false
        return true
    }

    fun searchPlayer(force: Boolean = false) {
        val tag = cleanTag(playerInput)
        if (tag.isEmpty()) { _player.value = Load.Error("Enter a player tag"); return }
        if (curPlayer != null && !same(curPlayer, "#$tag")) pushCurrent()
        runPlayerSearch(force)
    }

    private fun runPlayerSearch(force: Boolean, silent: Boolean = false) {
        val tag = cleanTag(playerInput)
        if (tag.isEmpty()) { _player.value = Load.Error("Enter a player tag"); return }
        curPlayer = "#$tag"
        if (!silent) {
            battlesTag = null
            playerWarTag = null
            _battles.value = Load.Idle
            _playerWar.value = Load.Idle
            expandedBattle = null
            showAllBattles = false
            showAllCards = false
            playerSub = 0
            _profileHistory.value = emptyList()
            profileBytes = 0L
            expandedProfileSnap = null
        }
        load(_player, "Player", "p:$tag", force, silent) { api.getPlayer("%23$tag") }
    }

    /** Pull-to-refresh on the player page: reloads the shown player without replacing the page. */
    fun pullRefreshPlayer() {
        val t = curPlayer ?: return
        playerInput = t
        runPlayerSearch(force = true, silent = true)
        if (battlesOpen || cardsOpen) loadBattles(force = true, silent = true)
        if (warDetailsOpen) loadPlayerWar(force = true, silent = true)
    }

    /** Recent battles of the shown player (also used for the card statistics). Loaded when a section is opened. */
    fun loadBattles(force: Boolean = false, silent: Boolean = false) {
        val full = curPlayer ?: return
        val state = _battles.value
        if (!force && same(battlesTag, full) && state !is Load.Idle && state !is Load.Error) return
        battlesTag = full
        val tag = full.removePrefix("#")
        load(_battles, "Battles", "b:$tag", force, silent) { api.getBattleLog("%23$tag") }
    }

    /** Clan Wars 2 results of the shown player, from their clan's war log. */
    fun loadPlayerWar(force: Boolean = false, silent: Boolean = false) {
        val p = _player.value.dataOrNull() ?: return
        if (!force && same(playerWarTag, p.tag) && _playerWar.value is Load.Success) return
        playerWarTag = p.tag
        val clanTag = p.clan?.tag
        if (clanTag == null) {
            _playerWar.value = Load.Success(PlayerWar(null, emptyList(), emptyList(), null, null))
            return
        }
        val ct = clanTag.removePrefix("#")
        val keep = silent && _playerWar.value is Load.Success
        if (!keep) _playerWar.value = Load.Loading
        viewModelScope.launch {
            val result: Load<PlayerWar> = try {
                val war = cached("war:$ct", force) { computeWarData(api.getRaceLog("%23$ct", 10), clanTag) }
                val live = try {
                    cached("live:$ct", force) { api.getCurrentRace("%23$ct") }
                } catch (e: Exception) {
                    null
                }
                val mine = live?.clan?.participants.orEmpty().firstOrNull { it.tag.equals(p.tag, ignoreCase = true) }
                Load.Success(
                    PlayerWar(p.clan?.name, war.weeks, war.memberWeeks[p.tag].orEmpty(), mine, live?.periodType)
                )
            } catch (e: HttpException) {
                Load.Error("War data unavailable (${e.code()})")
            } catch (e: Exception) {
                Load.Error("War data could not be loaded")
            }
            if (!(keep && result is Load.Error)) _playerWar.value = result
        }
    }

    /** Pull-to-refresh on the clan page: reloads clan, war log and live war without replacing the page. */
    fun pullRefreshClan() {
        val t = curClan ?: return
        clanInput = t
        runClanSearch(force = true, silent = true)
    }

    fun searchFromHome() {
        if (homeSearchIsClan) {
            tab = 1
            clanPage = 0
            onHome = false
            searchClan()
        } else {
            tab = 0
            onHome = false
            searchPlayer()
        }
    }

    fun searchClan(force: Boolean = false) {
        val raw = clanInput.trim()
        if (raw.isEmpty()) { _clan.value = Load.Error("Enter a clan name or tag"); return }
        val tag = cleanTag(raw)
        val tagChars = "0289CGJLPQRUV"
        val isTag = tag.length >= 3 && tag.all { it in tagChars }
        if (isTag) {
            clanNameResults = emptyList()
            if (curClan != null && !same(curClan, "#$tag")) pushCurrent()
            runClanSearch(force)
            return
        }
        if (raw.length < 3) {
            _clan.value = Load.Error("Enter at least 3 characters for a clan name, or a clan tag")
            return
        }
        clanNameResults = emptyList()
        _clan.value = Load.Loading
        viewModelScope.launch {
            try {
                val matches = withContext(Dispatchers.IO) { api.searchClans(raw) }
                clanNameResults = matches
                if (matches.isEmpty()) {
                    _clan.value = Load.Error("No clans found. Try another name or use the clan tag.")
                } else if (matches.size == 1) {
                    clanInput = matches.first().tag
                    runClanSearch(false)
                } else {
                    _clan.value = Load.Idle
                }
            } catch (e: HttpException) {
                _clan.value = Load.Error(when (e.code()) {
                    403 -> "API key rejected (check key / allowed IP)."
                    429 -> "Too many requests. Try again shortly."
                    else -> "Clan search failed (${e.code()})."
                })
            } catch (e: Exception) {
                _clan.value = Load.Error("Could not search clans. Check your connection.")
            }
        }
    }

    fun selectClanSearchResult(result: ClanSearchResult) {
        clanNameResults = emptyList()
        openClan(result.tag)
    }

    private fun runClanSearch(force: Boolean, silent: Boolean = false) {
        val tag = cleanTag(clanInput)
        if (tag.isEmpty()) { _clan.value = Load.Error("Enter a clan tag"); return }
        curClan = "#$tag"
        if (!silent) {
            expandedTag = null
            selectedTags = emptySet()
        }
        load(_clan, "Clan", "c:$tag", force, silent) { api.getClan("%23$tag") }
        loadWar(tag, force, silent)
        refreshHistory("#$tag")
        if (clanPage == 1 || clanPage == PAGE_MVP) loadLive(force, silent)
    }

    /** From a profile / starred list: jump to the clan tab and load that clan. */
    fun openClan(tag: String) {
        val full = "#" + cleanTag(tag)
        if (!onHome && !(tab == 1 && same(curClan, full))) pushCurrent()
        clanInput = tag
        clanPage = 0
        tab = 1
        onHome = false
        runClanSearch(false)
    }

    /** From the clan tab / starred list: jump to the player tab and load that player. */
    fun openPlayer(tag: String) {
        val full = "#" + cleanTag(tag)
        if (!onHome && !(tab == 0 && same(curPlayer, full))) pushCurrent()
        playerInput = tag
        tab = 0
        onHome = false
        runPlayerSearch(false)
    }

    fun loadLive(force: Boolean = false, silent: Boolean = false) {
        val c = _clan.value.dataOrNull() ?: return
        val tag = c.tag.removePrefix("#")
        load(_live, "War", "live:$tag", force, silent) { api.getCurrentRace("%23$tag") }
    }

    private fun loadWar(tag: String, force: Boolean, silent: Boolean = false) {
        // a silent refresh keeps the old war data on screen until the new data arrives
        val keep = silent && _war.value is Load.Success
        if (keep) silentStart() else _war.value = Load.Loading
        viewModelScope.launch {
            try {
                val result: Load<WarData> = try {
                    Load.Success(cached("war:$tag", force) {
                        computeWarData(api.getRaceLog("%23$tag", 10), "#$tag")
                    })
                } catch (e: HttpException) {
                    Load.Error("War log unavailable (${e.code()}).")
                } catch (e: Exception) {
                    Load.Error("War log could not be loaded.")
                }
                if (!(keep && result is Load.Error)) _war.value = result
            } finally {
                if (keep) silentDone()
            }
        }
    }

    // ------------------------------------------------------------ history

    private fun refreshHistory(clanTag: String) {
        viewModelScope.launch {
            val (list, weekly, info) = withContext(Dispatchers.IO) {
                Triple(store.loadSnapshots(clanTag), store.loadWeeklySnapshots(clanTag), StorageInfo(store.historySizeBytes(clanTag), store.historyTotalBytes()))
            }
            _history.value = list
            _weeklyHistory.value = weekly
            storage = info
        }
    }

    fun saveSnapshotNow() {
        val c = _clan.value.dataOrNull() ?: return
        if (settings.saveWar && _war.value == Load.Loading) {
            toast = "War data is still loading, try again in a moment"
            return
        }
        val w = _war.value.dataOrNull()
        val s = settings
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                // manual saves are never merged
                val snap = makeSnapshot(c, w, s, System.currentTimeMillis()).copy(keep = true, note = "Manual")
                store.addSnapshot(c.tag, snap, s)
            }
            refreshHistory(c.tag)
            toast = "Snapshot saved"
        }
    }

    fun deleteSnapshot(time: Long) {
        val c = _clan.value.dataOrNull() ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.deleteSnapshot(c.tag, time) }
            refreshHistory(c.tag)
        }
    }

    fun deleteWeeklySnapshot(time: Long) {
        val c = _clan.value.dataOrNull() ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.deleteWeeklySnapshot(c.tag, time) }
            refreshHistory(c.tag)
        }
    }

    fun clearClanHistory() {
        val c = _clan.value.dataOrNull() ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.clearHistory(c.tag) }
            refreshHistory(c.tag)
            toast = "History cleared"
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.clearAllHistory() }
            _history.value = emptyList()
            _weeklyHistory.value = emptyList()
            _weeklyProfileHistory.value = emptyList()
            _profileHistory.value = emptyList()
            storage = StorageInfo(0L, 0L)
            toast = "All history cleared"
        }
    }

    /** Shows how many snapshots would be merged, then waits for the user to confirm. */
    fun previewCompact() {
        val c = _clan.value.dataOrNull() ?: return
        val s = settings
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { store.compactPreview(c.tag, s, System.currentTimeMillis()) }
            if (result.first == result.second) toast = "Nothing to merge yet" else compactPreview = result
        }
    }

    fun confirmCompact() {
        val c = _clan.value.dataOrNull() ?: return
        val s = settings
        compactPreview = null
        viewModelScope.launch {
            val freed = withContext(Dispatchers.IO) {
                val before = store.historySizeBytes(c.tag)
                val r = store.compactNow(c.tag, s, System.currentTimeMillis())
                r to (before - store.historySizeBytes(c.tag))
            }
            refreshHistory(c.tag)
            toast = "Merged ${freed.first.first} snapshots into ${freed.first.second}" +
                if (freed.second > 0) ", freed " + fmtBytes(freed.second) else ""
        }
    }

    fun dismissCompact() {
        compactPreview = null
    }

    /** Writes the history of the shown clan to a file the user picked. */
    fun exportHistory(uri: Uri) {
        val c = _clan.value.dataOrNull() ?: return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val bytes = store.exportJson(c.tag).toByteArray()
                    val out = ctx.contentResolver.openOutputStream(uri) ?: return@withContext false
                    out.use { it.write(bytes) }
                    true
                } catch (e: Exception) {
                    false
                }
            }
            toast = if (ok) "History exported" else "Export failed"
        }
    }

    /** Exports every locally saved clan and player history into one checksummed JSON backup. */
    fun exportAllHistory(uri: Uri) {
        viewModelScope.launch {
            try {
                val summary = withContext(Dispatchers.IO) {
                    val (json, details) = store.createAllHistoryBackup()
                    val temp = File(ctx.cacheDir, "statsapp-backup.tmp")
                    try {
                        FileOutputStream(temp).use { stream ->
                            stream.write(json.toByteArray(Charsets.UTF_8))
                            stream.fd.sync()
                        }
                        val output = ctx.contentResolver.openOutputStream(uri)
                            ?: throw IllegalStateException("Could not open the selected destination")
                        output.use { out -> FileInputStream(temp).use { input -> input.copyTo(out) } }
                    } finally { temp.delete() }
                    details
                }
                toast = "Backup exported: ${summary.clanCount} clans, ${summary.playerCount} players, ${summary.clanSnapshots + summary.playerSnapshots} snapshots"
            } catch (e: Exception) {
                toast = "Backup failed: ${e.message ?: "could not read all history"}"
            }
        }
    }

    /** Validates a complete backup, then merges it without replacing existing timestamps. */
    fun importAllHistory(uri: Uri, legacyTag: String? = null) {
        viewModelScope.launch {
            try {
                val summary = withContext(Dispatchers.IO) {
                    val input = ctx.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("Could not open the selected backup")
                    val bytes = input.use { stream ->
                        val output = ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val count = stream.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > 50 * 1024 * 1024) {
                                throw IllegalStateException("Backup is larger than the 50 MB safety limit")
                            }
                            output.write(buffer, 0, count)
                        }
                        output.toByteArray()
                    }
                    val json = String(bytes, Charsets.UTF_8)
                    if (json.trimStart().startsWith("[")) {
                        store.restoreLegacyHistoryJson(json, legacyTag.orEmpty())
                    } else {
                        store.restoreAllHistoryBackup(json)
                    }
                }
                _clan.value.dataOrNull()?.let { refreshHistory(it.tag) }
                if (curPlayer != null) loadProfileHistory()
                toast = "Restore merged: ${summary.clanSnapshots + summary.playerSnapshots} snapshots across ${summary.clanCount} clans and ${summary.playerCount} players. Existing records were kept."
            } catch (e: Exception) {
                toast = "Restore failed: ${e.message ?: "backup could not be read"}"
            }
        }
    }

    // ------------------------------------------------------------ profile history

    fun loadProfileHistory() {
        val tag = curPlayer ?: return
        viewModelScope.launch {
            val (list, weekly, bytes) = withContext(Dispatchers.IO) {
                Triple(store.loadProfileSnapshots(tag), store.loadWeeklyProfileSnapshots(tag), store.profileSizeBytes(tag))
            }
            _profileHistory.value = list
            _weeklyProfileHistory.value = weekly
            profileBytes = bytes
        }
    }

    /** Saves the shown player now: fetches battle results and war numbers if the save options ask for them. */
    fun saveProfileNow() {
        val p = _player.value.dataOrNull() ?: return
        val s = settings
        viewModelScope.launch {
            val tag = p.tag.removePrefix("#")
            val saved = withContext(Dispatchers.IO) { store.lastBattleSaved(p.tag) }
            val results = if (s.psBattles) {
                try {
                    val log = cached("b:$tag", false) { api.getBattleLog("%23$tag") }
                    battleResultsOf(myBattles(log, p.tag)).filter { it.time > saved }
                } catch (e: Exception) {
                    emptyList()
                }
            } else emptyList()

            var warFame: Int? = null
            var warDecks: Int? = null
            val clanTag = p.clan?.tag
            if (s.psWar && clanTag != null) {
                val clean = clanTag.removePrefix("#")
                try {
                    val war = cached("war:$clean", false) { computeWarData(api.getRaceLog("%23$clean", 10), clanTag) }
                    val mine = war.stats[p.tag]
                    warFame = mine?.fame
                    warDecks = mine?.decks
                } catch (e: Exception) {
                    // war numbers are optional
                }
            }
            val snap = makeProfileSnapshot(p, warFame, warDecks, results, s, System.currentTimeMillis())
                .copy(keep = true, note = "Manual")
            withContext(Dispatchers.IO) {
                store.addProfileSnapshot(p.tag, snap, s)
                if (results.isNotEmpty()) store.setLastBattleSaved(p.tag, results.maxOf { it.time })
            }
            loadProfileHistory()
            toast = "Profile snapshot saved"
        }
    }

    fun deleteProfileSnapshot(time: Long) {
        val tag = curPlayer ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.deleteProfileSnapshot(tag, time) }
            loadProfileHistory()
        }
    }

    fun deleteWeeklyProfileSnapshot(time: Long) {
        val tag = curPlayer ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.deleteWeeklyProfileSnapshot(tag, time) }
            loadProfileHistory()
        }
    }

    fun clearProfileHistory() {
        val tag = curPlayer ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.clearProfileHistory(tag) }
            loadProfileHistory()
            toast = "Profile history cleared"
        }
    }

    fun exportProfileHistory(uri: Uri) {
        val tag = curPlayer ?: return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val bytes = store.exportProfileJson(tag).toByteArray()
                    val out = ctx.contentResolver.openOutputStream(uri) ?: return@withContext false
                    out.use { it.write(bytes) }
                    true
                } catch (e: Exception) {
                    false
                }
            }
            toast = if (ok) "Profile history exported" else "Export failed"
        }
    }

    fun historySizeKb(): Long = store.historyTotalBytes() / 1024

    // ------------------------------------------------------------ copy selection

    fun toggleSelected(tag: String) {
        selectedTags = if (tag in selectedTags) selectedTags - tag else selectedTags + tag
    }

    fun selectAll(tags: List<String>) { selectedTags = tags.toSet() }

    fun clearSelection() { selectedTags = emptySet() }

    // ------------------------------------------------------------ stars

    fun isStarred(tag: String, isClan: Boolean) =
        stars.any { it.isClan == isClan && it.tag.equals(tag, ignoreCase = true) }

    fun toggleStar(tag: String, name: String, isClan: Boolean) {
        stars = if (isStarred(tag, isClan)) {
            stars.filterNot { it.isClan == isClan && it.tag.equals(tag, ignoreCase = true) }
        } else {
            stars + Star(tag, name, isClan)
        }
        store.saveStars(stars)
        fixDefault(isClan)
        if (isClan) Scheduler.sync(ctx, settings, replace = false)
    }

    fun removeStar(s: Star) = toggleStar(s.tag, s.name, s.isClan)

    private fun fixDefault(isClan: Boolean) {
        val list = stars.filter { it.isClan == isClan }
        val cur = if (isClan) defaultClan else defaultPlayer
        val next = if (list.any { it.tag.equals(cur, ignoreCase = true) }) cur else list.firstOrNull()?.tag
        if (isClan) { defaultClan = next; store.defaultClan = next }
        else { defaultPlayer = next; store.defaultPlayer = next }
    }

    fun setDefault(s: Star) {
        if (s.isClan) { defaultClan = s.tag; store.defaultClan = s.tag }
        else { defaultPlayer = s.tag; store.defaultPlayer = s.tag }
    }

    fun isDefault(s: Star): Boolean {
        val d = if (s.isClan) defaultClan else defaultPlayer
        return d != null && d.equals(s.tag, ignoreCase = true)
    }

    private fun defaultStar(isClan: Boolean): Star? {
        val d = if (isClan) defaultClan else defaultPlayer
        return stars.firstOrNull { it.isClan == isClan && it.tag.equals(d, ignoreCase = true) }
            ?: stars.firstOrNull { it.isClan == isClan }
    }

    // ------------------------------------------------------------ settings

    fun updateSettings(s: Settings) {
        val old = settings
        if (!store.saveSettings(s)) {
            toast = "Settings could not be saved. Please try again."
            return
        }
        settings = s
        if (old.bgEnabled != s.bgEnabled || old.bgIntervalMinutes != s.bgIntervalMinutes ||
            old.bgWifiOnly != s.bgWifiOnly
        ) {
            Scheduler.sync(ctx, s, replace = true)
        }
        if (old.bgEnabled != s.bgEnabled || old.bgIntervalMinutes != s.bgIntervalMinutes ||
            old.schedNotify != s.schedNotify
        ) {
            BackgroundWakeScheduler.sync(ctx, s, replace = true)
        }
        if (old.schedWar != s.schedWar || old.schedDonation != s.schedDonation ||
            old.schedLeadMin != s.schedLeadMin || old.schedNotify != s.schedNotify
        ) {
            ScheduledSaves.sync(ctx, s, replace = true)
        }
        val shorter = s.retentionDays != 0 && (old.retentionDays == 0 || s.retentionDays < old.retentionDays)
        if (shorter) {
            viewModelScope.launch {
                withContext(Dispatchers.IO) { store.pruneAll(s, System.currentTimeMillis()) }
                _clan.value.dataOrNull()?.let { refreshHistory(it.tag) }
            }
        }
    }

    // ------------------------------------------------------------ app updates

    fun checkForUpdate() {
        if (updateUi == UpdateUi.Checking) return
        updateUi = UpdateUi.Checking
        viewModelScope.launch {
            updateUi = try {
                val info = withContext(Dispatchers.IO) { Updater.latest() }
                val tag = info.tag_name ?: throw IllegalStateException("The latest release has no version")
                val current = BuildConfig.VERSION_NAME
                if (Updater.isNewer(tag, current)) {
                    val apk = info.assets.orEmpty().firstOrNull { it.name?.endsWith(".apk", ignoreCase = true) == true }
                    UpdateUi.Available(
                        version = tag.removePrefix("v"),
                        notes = info.body.orEmpty(),
                        sizeBytes = apk?.size ?: 0L,
                        pageUrl = info.html_url ?: Updater.RELEASES_URL
                    )
                } else {
                    UpdateUi.UpToDate(current)
                }
            } catch (e: Exception) {
                UpdateUi.Error(e.message ?: "Could not check for updates")
            }
        }
    }

    // ------------------------------------------------------------ plumbing

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> cached(key: String, force: Boolean, call: suspend () -> T): T {
        val now = System.currentTimeMillis()
        val hit = cache[key]
        if (!force && hit != null && now - hit.first < 120_000L) return hit.second as T
        val v = call()
        if (cache.size > 24) cache.clear()
        cache[key] = now to v
        return v
    }

    private fun silentStart() {
        silentPending++
        refreshing = true
    }

    private fun silentDone() {
        silentPending = (silentPending - 1).coerceAtLeast(0)
        if (silentPending == 0) refreshing = false
    }

    /**
     * silent = true (pull-to-refresh): if data is already shown it stays on screen while the new data loads,
     * and a failed refresh only shows a message instead of replacing the page with an error.
     */
    private fun <T : Any> load(
        target: MutableStateFlow<Load<T>>,
        what: String,
        key: String,
        force: Boolean,
        silent: Boolean = false,
        call: suspend () -> T
    ) {
        val keep = silent && target.value is Load.Success
        if (keep) silentStart() else target.value = Load.Loading
        viewModelScope.launch {
            try {
                val result: Load<T> = try {
                    Load.Success(cached(key, force, call))
                } catch (e: HttpException) {
                    Load.Error(
                        when (e.code()) {
                            404 -> "$what not found. Check the tag."
                            403 -> "API key rejected (check key / allowed IP)."
                            429 -> "Too many requests. Try again shortly."
                            else -> "Server error (${e.code()})"
                        }
                    )
                } catch (e: Exception) {
                    Load.Error("Network error. Check your connection.")
                }
                if (keep && result is Load.Error) {
                    toast = "Could not refresh: " + result.message
                } else {
                    target.value = result
                }
            } finally {
                if (keep) silentDone()
            }
        }
    }

    // keep this block last: it uses everything declared above
    init {
        Scheduler.sync(ctx, settings, replace = false)
        ScheduledSaves.sync(ctx, settings, replace = false)
        BackgroundWakeScheduler.sync(ctx, settings, replace = false)
        // Always start at Home. Starred profiles are opened only by an explicit user action.
        onHome = true
        backStack.clear()
    }
}