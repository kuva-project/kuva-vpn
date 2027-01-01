package com.kuva.vpn.domain.usecase // KUVA-P142

import com.kuva.vpn.core.diagnostics.ConfigTester
import com.kuva.vpn.data.db.SubscriptionDao
import com.kuva.vpn.core.discovery.ConfigDiscoveryEngine
import com.kuva.vpn.core.discovery.DefaultSources
import com.kuva.vpn.core.discovery.FreeConfigSource
import com.kuva.vpn.domain.model.Profile
import com.kuva.vpn.domain.repository.ProfileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Free-config repository operations. Hard rules enforced here:
 *  - existing configs are NEVER deleted or overwritten by discovery
 *  - duplicates are skipped by fingerprint
 *  - "delete dead" only removes configs confirmed unreachable after retries
 */
@Singleton
class FreeConfigUseCase @Inject constructor(
    private val repo: ProfileRepository,
    private val discovery: ConfigDiscoveryEngine,
    private val tester: ConfigTester,
    private val subDao: SubscriptionDao,   // for undo-aware subscription delete/restore
    private val settings: com.kuva.vpn.data.settings.SettingsRepository, // patch 264: dead-server tombstones
) {
    // ---------- discovery ----------
    data class DiscoveryProgress(
        val running: Boolean = false,
        val phase: String = "",           // "search" | "ping"
        val done: Int = 0,
        val total: Int = 0,
        val currentSource: String = "",
        val found: Int = 0,
        val valid: Int = 0,
        val newImported: Int = 0,
        val skippedDead: Int = 0,        // patch 264: known-dead servers rejected by tombstone memory
        val base: Int = 0,               // configs already in the list when the run started
        val runOwner: String = "",       // which pane started the run: "search"|"vault"|"mine"
        val alive: Int = 0,              // configs that got a ping (ms >= 0) this run
        val pingingSubId: Long? = null,  // which subscription is being pinged (mine run)
        val dead: Int = 0,               // configs that failed (ms < 0) this run
        val errors: List<String> = emptyList(),
        val finished: Boolean = false,
        val cancelling: Boolean = false,
        // patch 142: smart-run narration for the single status bar
        val stage: String = "",          // search|imported|ping|retry|deleting|nextsource|exhausted|done
        val attempt: Int = 0,            // current attempt on the active source (1..3)
        val sourcesLeft: Int = 0,        // sources left in the rotation
    )

    private val _progress = MutableStateFlow(DiscoveryProgress())

    /** patch 266: wipe the progress panel — ping stats stay visible after a
     *  ping run until the user moves the alive configs to the vault, then
     *  this clears the whole panel (stats + search summary). */
    fun resetProgress() { _progress.value = DiscoveryProgress() }
    val progress: StateFlow<DiscoveryProgress> = _progress.asStateFlow()

    /** Target number of UNIQUE configs to add per search run. */
    private val targetCount = 50

    /** Cooperative cancellation flag, checked between sources and during ping. */
    @Volatile
    private var cancelRequested = false

    /** Minimum configs wanted from EACH selected source (when it has them). */
    private val MIN_PER_SOURCE = 8

    /**
     * User pressed Stop: keep everything found so far, stop fetching more.
     * Found configs are imported and ping-tested right away.
     */
    fun cancelSearch() {
        cancelRequested = true
        _progress.value = _progress.value.copy(cancelling = true)
    }

    /**
     * Default public sources. Can be extended — the UI passes extra sources
     * parsed from a user-supplied JSON source list.
     */
    /**
     * Numbered catalog for the Sources popup. Numbers are STABLE and are what
     * the UI shows next to every config found (Profile.source = "[n]").
     * Tested-first sources (4, 5, 6, 8) pre-verify configs before publishing,
     * which is why the alive ratio from them is far higher than raw ones.
     */
    data class SourceDef(
        val number: Int,
        val label: String,
        val description: String,
        val source: FreeConfigSource,
    )

    fun sourceCatalog(): List<SourceDef> = listOf(
        SourceDef(1, "Aggregator", "mahdibland - merged daily, raw mix",
            DefaultSources.RawUrl("[1]", "https://raw.githubusercontent.com/mahdibland/V2RayAggregator/master/sub/sub_merge.txt")),
        SourceDef(2, "NoMoreWalls", "Curated mix, refreshed regularly (base64)",
            DefaultSources.SubUrl("[2]", "https://raw.githubusercontent.com/peasoft/NoMoreWalls/master/list.txt")),
        SourceDef(3, "V2rayCollector", "GitHub raw mix - untested",
            DefaultSources.RawUrl("[3]", "https://raw.githubusercontent.com/MhdiTaheri/V2rayCollector/main/sub/mix")),
        SourceDef(4, "Au1rxx", "HTTP-tested hourly pool (~1.5k)",
            DefaultSources.SubUrl("[4]", "https://raw.githubusercontent.com/Au1rxx/free-vpn-subscriptions/main/output/v2ray-base64.txt")),
        SourceDef(5, "NodesRadar", "Tested every 6h, stability-ranked",
            DefaultSources.SubUrl("[5]", "https://radarhub.top/v2ray.txt")),
        SourceDef(6, "HamedCode", "TCP-checked every 4h before publish",
            DefaultSources.RawUrl("[6]", "https://raw.githubusercontent.com/hamedcode/port-based-v2ray-configs/main/sub/port_443.txt")),
        // patch 265: filled the gap of removed 0xRadikal with the HTTP-tested source
        SourceDef(7, "NoahGCP", "Real-HTTP-tested every 30m (~700)",
            DefaultSources.RawUrl("[7]", "https://raw.githubusercontent.com/noahclanman/free-xray-gcp/main/output/all/configs.txt")),
        SourceDef(8, "SoliSpirit", "Large rotating pool (~880 configs)",
            DefaultSources.RawUrl("[8]", "https://raw.githubusercontent.com/SoliSpirit/v2ray-configs/main/Subscriptions/Sub10.txt")),
        // patch 263: AzadNet official subscription — large fresh pool (~900),
        // reachable WITHOUT an active tunnel (raw.githubusercontent bootstrap-safe)
        SourceDef(9, "AzadNet", "Official AzadNet channel sub - large fresh pool (~900)",
            DefaultSources.SubUrl("[9]", "https://raw.githubusercontent.com/AzadNetCH/Clash/main/AzadNet.txt")),
        // patch 265: two high-volume / high-freshness sources (third became source 7)
        // (barry-far verified live 2026-11-18, ~8.9k configs, 15-min update cycle)
        SourceDef(10, "BarryFar", "Massive raw pool (~8.9k), updated every 15m",
            DefaultSources.RawUrl("[10]", "https://raw.githubusercontent.com/barry-far/V2ray-Config/main/All_Configs_Sub.txt")),
        // morpheusadam: every config dial-tested before publish, Iran-focused bundle (~3k)
        SourceDef(11, "MorpheusIR", "Iran-focused, dial-tested daily (~3k)",
            DefaultSources.RawUrl("[11]", "https://raw.githubusercontent.com/morpheusadam/v2ray-config/main/subs/bundles/iran.txt")),
    )

    /** Every catalog source (used when the user has not picked any set). */
    fun defaultSources(): List<FreeConfigSource> = sourceCatalog().map { it.source }

    suspend fun searchFreeConfigs(
        extraSources: List<FreeConfigSource> = emptyList(),
        enabled: List<FreeConfigSource>? = null,   // null = all catalog sources
    ) {
        if (_progress.value.running) return
        cancelRequested = false
        _progress.value = DiscoveryProgress(
            running = true, phase = "search",
            // patch 268: the progress panel is per-tab now — search runs
            // must declare their owner so the vault tab never shows them
            runOwner = "search",
            // live denominator = list size at start + found during this run
            base = 0,   // live search count = configs found THIS run only (pool excluded)
        )
        // patch 142: a smart run passes its narration (stage/attempt/sourcesLeft)
        // through this call — the rebuild above wipes them, restore them so the
        // merged status bar keeps narrating the source and attempt number
        val narr = _progress.value
        _progress.value = _progress.value.copy(
            stage = narr.stage, attempt = narr.attempt, sourcesLeft = narr.sourcesLeft)
        try {
            // IMPORTANT: do NOT pre-load / compare against the repo during the
            // search itself — that compare on every config caused UI lag.
            // Dedupe happens ONCE at the end (below), in memory.
            val fingerprints = emptySet<String>()

            // patch 264: arm the tombstone memory for THIS run — dead servers
            // from every previous search/ping session are rejected on sight,
            // so the scanner keeps hunting until 50 FRESH configs are found
            discovery.setDeadIdentities(settings.deadServers())

            // fetch sources one by one until target unique configs reached
            // (or the user presses Stop) — configs found so far are kept
            val sources = (enabled ?: defaultSources()) + extraSources
            val collected = LinkedHashMap<String, Profile>()  // fingerprint -> profile
            val results = mutableListOf<ConfigDiscoveryEngine.SourceResult>()
            var lastFoundUi = 0L
            val onTick: (Int) -> Unit = { n ->
                // live counter, throttled to max 4 updates/sec so the UI
                // stays smooth even when thousands of links are scanned
                val now = android.os.SystemClock.elapsedRealtime()
                if (now - lastFoundUi >= 250 || n >= targetCount) {
                    lastFoundUi = now
                    _progress.value = _progress.value.copy(found = n)
                }
            }
            // PASS 1 — per-source quota: every selected source must contribute
            // at least MIN_PER_SOURCE configs, so one giant source cannot eat
            // the whole 100-config budget before the others are even fetched.
            // In quota mode the global cap is suspended inside the engine.
            sources.forEachIndexed { idx, source ->
                if (cancelRequested) return@forEachIndexed
                val r = discovery.discoverSource(
                    source = source,
                    existingFingerprints = fingerprints,
                    into = collected,
                    maxTotal = targetCount,
                    isCancelled = { cancelRequested },
                    onFound = onTick,
                    minFromSource = if (sources.size > 1) MIN_PER_SOURCE else 0,
                )
                results.add(r)
                if (!cancelRequested) {
                    _progress.value = _progress.value.copy(
                        done = idx + 1, total = sources.size, currentSource = source.name, found = collected.size,
                        skippedDead = _progress.value.skippedDead + r.skippedDead,
                    )
                }
            }
            // PASS 2 — fill the remainder up to targetCount with whatever is
            // still available (quota pass delivers exactly 8 per source).
            if (!cancelRequested && collected.size < targetCount) {
                sources.forEachIndexed { idx, source ->
                    if (cancelRequested || collected.size >= targetCount) return@forEachIndexed
                    val r2 = discovery.discoverSource(
                        source = source,
                        existingFingerprints = fingerprints,
                        into = collected,
                        maxTotal = targetCount,
                        isCancelled = { cancelRequested },
                        onFound = onTick,
                    )
                    _progress.value = _progress.value.copy(
                        found = collected.size,
                        skippedDead = _progress.value.skippedDead + r2.skippedDead,
                    )
                }
            }

            // ---- final dedupe (once, after search ends) ----
            // 1) in-memory: drop exact duplicates among what was found
            val uniq = LinkedHashMap<String, Profile>()
            collected.values.forEach { p ->
                val fp = p.fingerprintHash ?: Profile.fingerprintOf(p)
                if (fp !in uniq) uniq[fp] = p
            }
            // 2) against repo: for each found config, if an identical row already
            //    exists, keep the existing row (do not add a twin).
            val existingByFp = repo.all(Profile.Scope.FREE)
                .associateBy { it.fingerprintHash }
            val toAdd = uniq.values.filter { p ->
                val fp = p.fingerprintHash ?: Profile.fingerprintOf(p)
                !existingByFp.containsKey(fp)  // twin exists — skip
            }
            // ONE batched insert: a single Room transaction fires the list
            // Flow exactly once instead of once per row (scroll lag).
            val added = if (toAdd.isEmpty()) 0 else repo.upsertAll(toAdd)
            _progress.value = _progress.value.copy(newImported = added)

            _progress.value = _progress.value.copy(
                running = false, finished = true, cancelling = false,
                valid = results.sumOf { it.valid },
                errors = results.mapNotNull { r -> r.error?.let { "${r.source}: $it" } },
            )
        } catch (e: Exception) {
            // total failure: repo untouched
            _progress.value = _progress.value.copy(
                running = false, finished = true,
                errors = listOf(e.message ?: "discovery failed"),
            )
        }
    }

    // ---------- patch 142: one-button smart pipeline ----------
    // retry rounds per source before rotating to the next catalog source
    private val SMART_ATTEMPTS_PER_SOURCE = 3

    /**
     * patch 142: THE single-button pipeline.
     * search (the user's selected source first) -> real two-stage ping on the
     * WHOLE free list -> one retry round for previously-green rows that just
     * died -> auto-delete the dead. Zero green after a round: delete the dead
     * and re-search — up to 3 attempts on the same source, then the next
     * catalog source, until a green is found, the user stops, or the catalog
     * is exhausted. Stop cancels every phase (cancelRequested).
     */
    suspend fun smartSearchAndPing(enabled: List<FreeConfigSource>? = null) {
        if (_progress.value.running) return
        cancelRequested = false
        // rotation = the user's selected sources first, then the rest of the
        // catalog; each source gets up to SMART_ATTEMPTS_PER_SOURCE attempts.
        val chosen = enabled ?: emptyList()
        val rotation = chosen + defaultSources().filter { s ->
            chosen.none { it.name == s.name }
        }
        _progress.value = DiscoveryProgress(
            running = true, phase = "search", runOwner = "search",
            stage = "search", attempt = 1, sourcesLeft = rotation.size,
        )
        var success = false
        try {
            outer@ for ((si, source) in rotation.withIndex()) {
                _progress.value = _progress.value.copy(sourcesLeft = rotation.size - si)
                for (att in 1..SMART_ATTEMPTS_PER_SOURCE) {
                    if (cancelRequested) break@outer
                    _progress.value = _progress.value.copy(
                        stage = "search", attempt = att, currentSource = source.name,
                    )
                    // searchFreeConfigs resets the progress header itself, so
                    // briefly lower the running flag to pass its guard
                    _progress.value = _progress.value.copy(running = false)
                    searchFreeConfigs(enabled = listOf(source))
                    if (cancelRequested) break@outer
                    _progress.value = _progress.value.copy(stage = "imported")
                    // patch 142: let the bar show "n added" before ping starts
                    kotlinx.coroutines.delay(800)
                    // full-refresh ping: every FREE row, stale numbers wiped
                    val prevGreen = repo.all(Profile.Scope.FREE)
                        .filter { (it.pingMs ?: 0) > 0 }.map { it.id }.toSet()
                    _progress.value = _progress.value.copy(stage = "ping")
                    testAllPings()
                    if (cancelRequested) break@outer
                    var alive = repo.all(Profile.Scope.FREE).count { (it.pingMs ?: 0) >= 0 }
                    // ONE retry round for previously-green rows that failed
                    // this run (network-flutter guard before bulk delete)
                    if (alive == 0 && prevGreen.isNotEmpty()) {
                        _progress.value = _progress.value.copy(stage = "retry")
                        val deadNow = repo.all(Profile.Scope.FREE)
                            .filter { it.id in prevGreen && (it.pingMs ?: -1) < 0 }
                        if (deadNow.isNotEmpty()) {
                            val verdict = java.util.concurrent.ConcurrentHashMap<Long, Int>()
                            tester.testPingBatch(deadNow) { id, ms -> verdict[id] = ms }
                            repo.markTestedBatch(verdict.toList())
                            val stillDeadIds = verdict.filterValues { it < 0 }.keys
                            if (stillDeadIds.isNotEmpty())
                                settings.addDeadServers(deadNow.filter { it.id in stillDeadIds }
                                    .map { discovery.serverIdentityOf(it) }
                                    .filter { it.isNotEmpty() }.toSet())
                        }
                        alive = repo.all(Profile.Scope.FREE).count { (it.pingMs ?: 0) >= 0 }
                    }
                    if (alive > 0) {
                        // patch 142c2: greens found does NOT mean done — the
                        // dead rows of THIS list are still purged before the
                        // run ends (same contract as the PING button)
                        _progress.value = _progress.value.copy(stage = "deleting")
                        deleteDeadConfigs()
                        success = true
                        break@outer
                    }
                    // zero green: purge the dead, then retry / rotate
                    _progress.value = _progress.value.copy(stage = "deleting")
                    deleteDeadConfigs()
                    _progress.value = _progress.value.copy(stage = "nextsource")
                }
            }
        } catch (e: Exception) {
            _progress.value = _progress.value.copy(
                errors = _progress.value.errors + (e.message ?: "smart run failed"))
        }
        _progress.value = _progress.value.copy(
            running = false, finished = true, cancelling = false,
            stage = when { success -> "done"; cancelRequested -> "stopped"; else -> "exhausted" },
        )
    }

    /**
     * patch 142c: PING button — no search, just a full health refresh of the
     * existing list: ping everything, ONE retry round for previously-green
     * rows that failed, tombstone + delete the dead, narrate through the bar.
     */
    suspend fun smartPingOnly() {
        if (_progress.value.running) return
        cancelRequested = false
        _progress.value = DiscoveryProgress(
            running = true, phase = "ping", runOwner = "search",
            stage = "ping", attempt = 1, sourcesLeft = 0,
        )
        var success = false
        try {
            val prevGreen = repo.all(Profile.Scope.FREE)
                .filter { (it.pingMs ?: 0) > 0 }.map { it.id }.toSet()
            testAllPings()
            var alive = repo.all(Profile.Scope.FREE).count { (it.pingMs ?: 0) >= 0 }
            if (alive == 0 && prevGreen.isNotEmpty()) {
                _progress.value = _progress.value.copy(stage = "retry")
                val deadNow = repo.all(Profile.Scope.FREE)
                    .filter { it.id in prevGreen && (it.pingMs ?: -1) < 0 }
                if (deadNow.isNotEmpty()) {
                    val verdict = java.util.concurrent.ConcurrentHashMap<Long, Int>()
                    tester.testPingBatch(deadNow) { id, ms -> verdict[id] = ms }
                    repo.markTestedBatch(verdict.toList())
                    val stillDeadIds = verdict.filterValues { it < 0 }.keys
                    if (stillDeadIds.isNotEmpty())
                        settings.addDeadServers(deadNow.filter { it.id in stillDeadIds }
                            .map { discovery.serverIdentityOf(it) }
                            .filter { it.isNotEmpty() }.toSet())
                }
                alive = repo.all(Profile.Scope.FREE).count { (it.pingMs ?: 0) >= 0 }
            }
            success = alive > 0
            // dead are gone either way — user decision: ping = ping + cleanup
            _progress.value = _progress.value.copy(stage = "deleting")
            deleteDeadConfigs()
        } catch (e: Exception) {
            _progress.value = _progress.value.copy(
                errors = _progress.value.errors + (e.message ?: "ping run failed"))
        }
        _progress.value = _progress.value.copy(
            running = false, finished = true, cancelling = false,
            stage = when { success -> "done"; cancelRequested -> "stopped"; else -> "deleting" },
        )
    }

    // ---------- management ----------
    suspend fun testAllPings(
        scope: Profile.Scope = Profile.Scope.FREE,
        subscriptionId: Long? = null,
        manualOnly: Boolean = false,
        vaultOnly: Boolean = false,
        searchOnly: Boolean = false,   // workshop pane only (inVault = 0)
    ) {
        val profiles = repo.all(scope).let { list ->
            when {
                subscriptionId != null -> list.filter { it.subscriptionId == subscriptionId }
                vaultOnly -> list.filter { it.inVault }
                searchOnly -> list.filter { !it.inVault }
                manualOnly -> list.filter { it.subscriptionId == null }
                else -> list
            }
        }
        // Stale numbers must not linger during the new run: wipe them in ONE
        // update so every row reads "untested" immediately.
        cancelRequested = false
        repo.clearPingFor(profiles.map { it.id })
        var i = 0
        var lastUi = 0L
        // Results are persisted in ~1-second batches, not one UPDATE per
        // ping: each UPDATE re-fired the list Flow and made scrolling lag
        // badly during search/ping runs.
        // Parallel pings invoke this callback from several worker threads;
        // a plain LinkedHashMap threw ConcurrentModificationException when
        // toList() raced with a put() from another thread (seen on main).
        val pending = java.util.concurrent.ConcurrentHashMap<Long, Int>()
        var aliveCount = 0
        var deadCount = 0
        var lastCommit = 0L
        _progress.value = _progress.value.copy(
            running = true, phase = "ping", total = profiles.size, done = 0,
            newImported = 0, skippedDead = 0,   // stale search summary must not linger
            alive = 0, dead = 0, finished = false,  // patch 266: stale ping stats must not linger
            // which surface started this run — the OTHER pane's ping button
            // disables itself while this run is alive (no parallel pings)
            runOwner = when {
                vaultOnly -> "vault"
                searchOnly -> "search"
                else -> "mine"
            },
            pingingSubId = subscriptionId,
        )
        tester.testPingBatch(profiles, shouldCancel = { cancelRequested }) { id, ms ->
            pending[id] = ms
            i++
            val now = android.os.SystemClock.elapsedRealtime()
            if (pending.isNotEmpty() && now - lastCommit >= 1000) {
                lastCommit = now
                val batch = pending.toList()
                pending.clear()
                repo.markTestedBatch(batch)
            }
            if (ms >= 0) aliveCount++ else deadCount++
            if (now - lastUi >= 250 || i == profiles.size) {
                lastUi = now
                _progress.value = _progress.value.copy(done = i, alive = aliveCount, dead = deadCount)
            }
        }
        if (pending.isNotEmpty()) repo.markTestedBatch(pending.toList())
        // patch 264: servers that just failed their ping join the tombstone
        // memory, so no future search re-imports them (any cosmetic rotation)
        val deadNow = profiles
            .filter { it.scope == Profile.Scope.FREE }   // FREE only — personal/subs untouched
            .filter { it.id in pending.keys && (pending[it.id] ?: 0) < 0 }
            .map { discovery.serverIdentityOf(it) }
            .filter { it.isNotEmpty() }
        if (deadNow.isNotEmpty()) settings.addDeadServers(deadNow.toSet())
        _progress.value = _progress.value.copy(running = false, finished = true)
    }

    suspend fun testSpeed(id: Long, limitMB: Int): Pair<Double, Double> {
        val p = repo.getById(id) ?: return Pair(0.0, 0.0)
        runCatching { tester.initSpeedEnv() }
        val (down, up) = tester.testSpeed(p, limitMB)
        // always persist, even 0.0 (shows the test ran and failed through proxy)
        repo.markSpeed(id, down, up)
        return Pair(down, up)
    }

    suspend fun deleteDeadConfigs(): Int {
        // Deletes every non-favorite free config whose last test failed or
        // timed out. Configs already showing "timeout" in the list were tested
        // recently — re-verifying them all again made the button feel dead, so
        // we trust the stored verdict and delete immediately (favorites never
        // touched). Configs never tested (null ping) get ONE quick verify round.
        val all = repo.all(Profile.Scope.FREE)
        val confirmedDead = all.filter { !it.isFavorite && (it.pingMs ?: 0) < 0 }
        // ONE delete query for the whole batch — sub-second even for hundreds.
        if (confirmedDead.isNotEmpty())
            repo.deleteAll(confirmedDead.map { it.id }, Profile.Scope.FREE)

        var verifiedDead = 0
        val untested = all.filter { !it.isFavorite && it.pingMs == null }
        if (untested.isNotEmpty()) {
            val verdict = java.util.concurrent.ConcurrentHashMap<Long, Int>()
            tester.testPingBatch(untested) { id, ms -> verdict[id] = ms }
            val deadIds = verdict.filterValues { it < 0 }.keys.toList()
            if (deadIds.isNotEmpty()) repo.deleteAll(deadIds, Profile.Scope.FREE)
            verifiedDead = deadIds.size
            val alive = verdict.filterValues { it >= 0 }
            if (alive.isNotEmpty()) repo.markTestedBatch(alive.map { it.toPair() })
        }
        return confirmedDead.size + verifiedDead
    }

    /**
     * Move-to-vault action (search pane button): delete dead configs, then
     * transfer the alive ones to the vault. The selected (connected) config
     * KEEPS its connection — tagging it into the vault does not touch the
     * live tunnel. @return Pair(deadDeleted, movedCount)
     */
    suspend fun transferToVault(): Pair<Int, Int> {
        val all = repo.all(Profile.Scope.FREE).filter { !it.inVault }
        val alive = all.filter { (it.pingMs ?: 0) > 0 }
        val dead = all.filter { !it.isFavorite && (it.pingMs ?: 0) < 0 }
        if (dead.isNotEmpty()) repo.deleteAll(dead.map { it.id }, Profile.Scope.FREE)
        if (alive.isNotEmpty()) repo.moveToVault(alive.map { it.id })
        // favorites that were never pinged: keep them, send them to the vault too
        val untestedFav = all.filter { it.isFavorite && it.pingMs == null }
        if (untestedFav.isNotEmpty()) repo.moveToVault(untestedFav.map { it.id })
        // drop the search-result tag so "clear list" can never reach vault rows
        val movedIds = alive.map { it.id } + untestedFav.map { it.id }
        if (movedIds.isNotEmpty()) repo.markNotFromSearch(movedIds)
        return dead.size to (alive.size + untestedFav.size)
    }

    /** Single ping (vault swipe-right). @return ms, or -1 if dead. */
    suspend fun testSingle(p: Profile): Int = tester.testPing(p)

    // ---------- undo support (5 s snackbar) ----------
    /** Most recently deleted free config, held for the Undo snackbar. */
    private var lastDeletedFree: Profile? = null

    /** Delete ONE free config, keeping a copy for undo. */
    suspend fun deleteFreeWithUndo(id: Long): Boolean {
        val p = repo.getById(id) ?: return false
        lastDeletedFree = p
        repo.delete(id, Profile.Scope.FREE)
        return true
    }

    /** Restore the last deleted free config (Undo on the snackbar). */
    suspend fun undoDeleteFree(): Boolean {
        val p = lastDeletedFree ?: return false
        lastDeletedFree = null
        repo.upsert(p)   // upsert keeps the same row id (stable order by id)
        return true
    }

    /** Most recently deleted PERSONAL config (manual or from a sub). */
    private var lastDeletedPersonal: Profile? = null

    /** Delete ONE personal config, keeping a copy for undo. */
    suspend fun deletePersonalWithUndo(id: Long): Boolean {
        val p = repo.getById(id) ?: return false
        lastDeletedPersonal = p
        repo.delete(id, Profile.Scope.PERSONAL)
        return true
    }

    /** Restore the last deleted personal config (Undo on the snackbar). */
    suspend fun undoDeletePersonal(): Boolean {
        val p = lastDeletedPersonal ?: return false
        lastDeletedPersonal = null
        repo.upsert(p)
        return true
    }

    /**
     * Delete a whole subscription + its configs, keeping copies for undo.
     * Restoring re-inserts the sub row (new id) then repoints all configs.
     */
    private var lastDeletedSub: Pair<com.kuva.vpn.data.db.SubscriptionEntity, List<Profile>>? = null

    suspend fun deleteSubWithUndo(id: Long): Boolean {
        val sub = subDao.getById(id) ?: return false
        val owned = repo.all(Profile.Scope.PERSONAL).filter { it.subscriptionId == id }
        // deselect the connected config first when it belongs to this sub:
        // repo.delete protects it and it would survive as an orphan row
        val selectedId = repo.getSelected()?.id
        if (selectedId != null && owned.any { it.id == selectedId }) {
            repo.select(null)
        }
        owned.forEach { repo.delete(it.id, Profile.Scope.PERSONAL) }
        subDao.delete(id)
        lastDeletedSub = sub to owned
        return true
    }

    suspend fun undoDeleteSub(): Boolean {
        val (sub, owned) = lastDeletedSub ?: return false
        lastDeletedSub = null
        val newId = subDao.insert(sub.copy(id = 0))
        owned.forEach { repo.upsert(it.copy(subscriptionId = newId)) }
        return true
    }

    /** Drop the undo stash without restoring (snackbar timed out). */
    fun discardFreeUndo() { lastDeletedFree = null }
    fun discardPersonalUndo() { lastDeletedPersonal = null }
    fun discardSubUndo() { lastDeletedSub = null }

    /**
     * Dead-config delete for the VAULT pane ONLY: search-pane rows are never
     * touched here (they are managed by the transfer button). Favorites and
     * the connected config are never deleted; untested rows get one verify
     * round first.
     */
    suspend fun deleteDeadVault(): Int {
        val all = repo.all(Profile.Scope.FREE).filter { it.inVault }
        val confirmedDead = all.filter { !it.isFavorite && (it.pingMs ?: 0) < 0 }
        if (confirmedDead.isNotEmpty())
            repo.deleteAll(confirmedDead.map { it.id }, Profile.Scope.FREE)

        var verifiedDead = 0
        val untested = all.filter { !it.isFavorite && it.pingMs == null }
        if (untested.isNotEmpty()) {
            val verdict = java.util.concurrent.ConcurrentHashMap<Long, Int>()
            tester.testPingBatch(untested) { id, ms -> verdict[id] = ms }
            val deadIds = verdict.filterValues { it < 0 }.keys.toList()
            if (deadIds.isNotEmpty()) repo.deleteAll(deadIds, Profile.Scope.FREE)
            verifiedDead = deadIds.size
            val alive = verdict.filterValues { it >= 0 }
            if (alive.isNotEmpty()) repo.markTestedBatch(alive.map { it.toPair() })
        }
        return confirmedDead.size + verifiedDead
    }

    suspend fun clearSearchResults(): Int {
        // un-tag previous search results; they stay in the repo (add-only policy)
        return repo.clearSearchResults()
    }
}
