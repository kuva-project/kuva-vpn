package com.kuva.vpn.ui.freecfg // KUVA-P142

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kuva.vpn.domain.model.Profile
import com.kuva.vpn.domain.repository.ProfileRepository
import com.kuva.vpn.domain.usecase.FreeConfigUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.kuva.vpn.core.diagnostics.ConfigTester
import javax.inject.Inject

@HiltViewModel
class FreeConfigViewModel @Inject constructor(
    private val repo: ProfileRepository,
    private val freeUseCase: FreeConfigUseCase,
    private val connRepo: com.kuva.vpn.domain.repository.ConnectionRepository,
    private val tester: com.kuva.vpn.core.diagnostics.ConfigTester,
    private val settingsRepo: com.kuva.vpn.data.settings.SettingsRepository,
    private val vpnControl: com.kuva.vpn.core.control.VpnControl,
) : ViewModel() {

    /** raw tunnel state; screens resolve the connected profile by name */
    val connectionState: StateFlow<com.kuva.vpn.domain.model.ConnectionState> = connRepo.state

    /** patch 287: current engine mode — Swift tunnels are not config-bound,
     *  so config screens hide their "connected" marker while it is active. */
    val engineMode: StateFlow<String> =
        settingsRepo.settings.map { it.engineMode }
            .stateIn(viewModelScope, SharingStarted.Eagerly, "xray")


    /** patch 231: ping runs are LIVE-SORTED — every ~1 s persisted batch
     *  re-fires the list flow and winners slide to the top as they arrive,
     *  so the best config is already on top when the run ends. Only the
     *  discovery (search) phase keeps its arrival order mid-run: new
     *  configs stream in while searching and must not reshuffle. */
    private fun stableOrder(flow: kotlinx.coroutines.flow.Flow<List<Profile>>): kotlinx.coroutines.flow.Flow<List<Profile>> =
        kotlinx.coroutines.flow.combine(flow, freeUseCase.progress) { list, prog ->
            if (prog.running && prog.phase == "search") {
                // arrival order while SEARCHING: rows must not reshuffle mid-run
                list.sortedBy { it.id }
            } else {
                // final order: alive by ping asc, then untested, then dead
                list.sortedWith(
                    compareBy<Profile> {
                        when { it.pingMs == null -> 2; it.pingMs < 0 -> 3; else -> 0 }
                    }.thenBy { it.pingMs ?: 0 }
                )
            }
        }

    // ---------- two-pane state ----------
    private val _tab = MutableStateFlow(0)
    val tab: StateFlow<Int> = _tab.asStateFlow()
    fun setTab(t: Int) { _tab.value = t }

    /** Workshop pane: found configs, not yet transferred to the vault. */
    val searchProfiles: StateFlow<List<Profile>> = stableOrder(repo.observeSearch(Profile.Scope.FREE))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * Vault ("Pool") pane: transferred configs, tap selects for the dashboard.
     * Sorted by ping ascending (lowest/fastest first); failed (-1) configs go
     * last. After each finished ping run the list re-sorts, so the top of the
     * list is always the fastest config (user request).
     */
    val vaultProfiles: StateFlow<List<Profile>> =
        repo.observeVault(Profile.Scope.FREE).map { list ->
            list.sortedWith(
                compareBy<Profile> { p -> if (p.pingMs != null && p.pingMs > 0) p.pingMs else Int.MAX_VALUE }
                    .thenBy { it.id }
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun transferToVault() = viewModelScope.launch {
        freeUseCase.transferToVault()
        // patch 266: the ping stats that stayed on screen after the run
        // disappear now — the move action is done, nothing left to count
        freeUseCase.resetProgress()
    }

    fun testVaultPings() = viewModelScope.launch { freeUseCase.testAllPings(scope = Profile.Scope.FREE, vaultOnly = true) }

    /** Search-pane ping: workshop rows only, never the vault. */
    fun testSearchPings() = viewModelScope.launch { freeUseCase.testAllPings(scope = Profile.Scope.FREE, searchOnly = true) }

    /** PING button — full-list ping + auto-delete of the dead (patch 142c). */
    fun smartPingOnly() = viewModelScope.launch { freeUseCase.smartPingOnly() }

    /** Second tap on the ping button stops the run. */
    fun cancelPing() = freeUseCase.cancelSearch()

    fun deleteDeadVault() = viewModelScope.launch {
        freeUseCase.deleteDeadVault()
        // patch 268: dead ones are gone — the finished ping report has nothing
        // left to describe, so it disappears with them
        freeUseCase.resetProgress()
    }

    /** Swipe-right single ping in the vault. */
    fun pingSingle(id: Long) = viewModelScope.launch {
        val p = repo.getById(id) ?: return@launch
        singlePinging.value = singlePinging.value + id
        try {
            val ms = freeUseCase.testSingle(p)
            repo.markTested(id, ms)
        } finally {
            singlePinging.value = singlePinging.value - id
        }
    }

    /** rows currently running a single (swipe) ping — spinner replaces the ping icon */
    val singlePinging = kotlinx.coroutines.flow.MutableStateFlow<Set<Long>>(emptySet())

    /** delete with undo support (5 s snackbar) */
    fun delete(id: Long) = viewModelScope.launch {
        val ok = freeUseCase.deleteFreeWithUndo(id)
        if (ok) _undoEvents.emit(UndoEvent.DeletedOne)
    }

    /** undo the last deleted free config */
    fun undoDelete() = viewModelScope.launch { freeUseCase.undoDeleteFree() }

    /** snackbar timed out without undo — free the stash */
    fun discardUndo() = freeUseCase.discardFreeUndo()

    sealed interface UndoEvent { data object DeletedOne : UndoEvent }
    private val _undoEvents = kotlinx.coroutines.flow.MutableSharedFlow<UndoEvent>(extraBufferCapacity = 8)
    val undoEvents: kotlinx.coroutines.flow.SharedFlow<UndoEvent> = _undoEvents

    val progress: StateFlow<FreeConfigUseCase.DiscoveryProgress> = freeUseCase.progress

    val selectedId: StateFlow<Long?> = repo.observeSelected()
        .map { it?.id }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // ---------- source selection (in-memory only, resets on app restart) ----------
    // null until the user confirms the Sources dialog once; while null the
    // search uses ALL catalog sources (default = option A).
    private var activeSources: List<com.kuva.vpn.core.discovery.FreeConfigSource>? = null

    private val _selNums = MutableStateFlow(freeUseCase.sourceCatalog().map { it.number })
    val selNums: StateFlow<List<Int>> = _selNums.asStateFlow()

    val sourceCatalog: List<FreeConfigUseCase.SourceDef> get() = freeUseCase.sourceCatalog()

    /** Called by the Sources dialog on confirm. Catalog numbers = sources,
     *  extra URLs become temporary SubUrl sources numbered 20 and up. */
    /** Checkbox / Select-All updates from the dialog — always applied. */
    fun updateSelNums(nums: List<Int>) { _selNums.value = nums }

    fun setSourceSelection(nums: List<Int>, customUrls: List<String>) {
        if (nums.isEmpty() && customUrls.isEmpty()) { activeSources = null; return }
        _selNums.value = nums
        val picked = freeUseCase.sourceCatalog().filter { it.number in nums }.map { it.source }
        val extra = customUrls.mapIndexed { i, u ->
            com.kuva.vpn.core.discovery.DefaultSources.SubUrl("[${20 + i}]", u)
        }
        activeSources = picked + extra
    }

    fun searchFree() = viewModelScope.launch { freeUseCase.searchFreeConfigs(enabled = activeSources) }
    fun cancelSearch() = freeUseCase.cancelSearch()
    fun testAllPings() = viewModelScope.launch { freeUseCase.testAllPings() }
    fun deleteDead() = viewModelScope.launch {
        freeUseCase.deleteDeadConfigs()
        freeUseCase.resetProgress()   // patch 268: same as vault — report dies with the dead
    }
    fun clearResults() = viewModelScope.launch {
        freeUseCase.clearSearchResults()
        // patch 266: empty list + stale stats make no sense together
        freeUseCase.resetProgress()
    }

    /** patch 142: ONE-button smart pipeline (search -> ping -> cleanup with
     *  zero-green source rotation). The user-selected sources start the
     *  rotation; Stop = cancelPing (the same flag covers every phase). */
    fun smartSearchAndPing() = viewModelScope.launch {
        freeUseCase.smartSearchAndPing(activeSources)
    }

    /** patch 142: wipe the status bar once its auto-hide timer fires. */
    fun resetProgress() = freeUseCase.resetProgress()

    fun select(id: Long) = viewModelScope.launch { repo.select(id) }

    /** double-tap on a row: select + connect, staying on this screen. If the
     *  engine is NOT xray (swift/urnet), quietly switch to Xray first (configs only run on
     *  Xray) and stop any live tunnel before starting. */
    fun connect(id: Long) = viewModelScope.launch {
        repo.select(id)
        if (settingsRepo.settings.first().engineMode != "xray") {
            settingsRepo.setEngineMode("xray")
            when (connRepo.state.value) {
                is com.kuva.vpn.domain.model.ConnectionState.Connected,
                is com.kuva.vpn.domain.model.ConnectionState.Connecting,
                is com.kuva.vpn.domain.model.ConnectionState.SwiftConnecting -> {
                    vpnControl.requestStop(app())
                    kotlinx.coroutines.delay(1200)   // let the service tear down
                }
                else -> Unit
            }
        }
        vpnControl.requestStart(app())
    }

    /** double-tap on the connected row itself = disconnect (same as the power button) */
    fun requestDisconnect() = vpnControl.requestStop(app())

    private fun app() = com.kuva.vpn.KuvaApplication.instance!!
    /** ids whose speed test is currently running (screen shows a spinner) */
    val testingSpeed = kotlinx.coroutines.flow.MutableStateFlow<Set<Long>>(emptySet())

    /** one-shot speed result events */
    sealed interface SpeedEvent { data class Done(val id: Long, val downKbps: Double) : SpeedEvent }
    private val _speedEvents = kotlinx.coroutines.flow.MutableSharedFlow<SpeedEvent>(extraBufferCapacity = 8)
    val speedEvents: kotlinx.coroutines.flow.SharedFlow<SpeedEvent> = _speedEvents

    fun testSpeed(id: Long) {
        if (id in testingSpeed.value) return
        testingSpeed.value = testingSpeed.value + id
        viewModelScope.launch {
            try {
                val (down, _) = freeUseCase.testSpeed(id, 10)
                _speedEvents.emit(SpeedEvent.Done(id, down))
            } finally {
                testingSpeed.value = testingSpeed.value - id
            }
        }
    }
    fun toggleFavorite(id: Long, fav: Boolean) =
        viewModelScope.launch { repo.setFavorite(id, fav, Profile.Scope.FREE) }
}
