package com.kuva.vpn.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kuva.vpn.core.control.VpnControl
import com.kuva.vpn.core.diagnostics.ConfigTester
import com.kuva.vpn.core.diagnostics.ExitIpChecker
import com.kuva.vpn.data.settings.SettingsRepository
import com.kuva.vpn.domain.model.ConnectionState
import com.kuva.vpn.domain.model.ExitIpInfo
import com.kuva.vpn.domain.model.LiveStats
import com.kuva.vpn.domain.model.Profile
import com.kuva.vpn.domain.repository.ConnectionRepository
import com.kuva.vpn.domain.repository.ProfileRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val vpnControl: VpnControl,
    private val connRepo: ConnectionRepository,
    private val profileRepo: ProfileRepository,
    private val settings: SettingsRepository,
    private val exitIpChecker: ExitIpChecker,
    private val tester: ConfigTester,
    private val urnet: com.kuva.vpn.core.engine.UrnetCoreManager,
) : ViewModel() {

    @Volatile private var fastestBusy = false

    val state: StateFlow<ConnectionState> = connRepo.state
    val stats: StateFlow<LiveStats> = connRepo.stats
    val exitIp: StateFlow<ExitIpInfo?> = connRepo.exitIp

    /** Swift connect stage key for the label under the progress bar. */
    val swiftStage: StateFlow<String?> = connRepo.swiftStage

    /** user's DIRECT (no-tunnel) public IP / location, shown when disconnected */
    private val _directExitIp = MutableStateFlow<ExitIpInfo?>(null)
    val directExitIp: StateFlow<ExitIpInfo?> = _directExitIp.asStateFlow()

    val selectedProfile: StateFlow<Profile?> = profileRepo.observeSelected()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** dashboard engine switch: "xray" (configs) vs "swift" (configless) */
    // patch 414: since 413 these values PERSIST, so the stateIn placeholders
    // must come from the STORED value, not hardcoded defaults — a hardcoded
    // "swift" made the pill flash Swift for a frame before DataStore's first
    // emission landed (the user saw swift -> picked-engine jump on launch).
    // The read is cheap: DataStore caches in memory, and MainActivity has
    // already blocked on the same flow once (theme) before setContent.
    private val bootSettings: com.kuva.vpn.data.settings.AppSettings =
        kotlinx.coroutines.runBlocking { settings.settings.first() }

    val engineMode: StateFlow<String> = settings.settings
        .map { it.engineMode }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), bootSettings.engineMode)

    val swiftPsiphon: StateFlow<Boolean> = settings.settings
        .map { it.swiftPsiphon }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), bootSettings.swiftPsiphon)

    val swiftPsiphonCountry: StateFlow<String> = settings.settings
        .map { it.swiftPsiphonCountry }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), bootSettings.swiftPsiphonCountry)

    /** patch 217: psiphon chain direction ("chain" / "reverse"). */
    val swiftPsiphonMode: StateFlow<String> = settings.settings
        .map { it.swiftPsiphonMode }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), bootSettings.swiftPsiphonMode)

    /** patch 357: swift transport ("masque" / "wireguard" / "gool"). */
    val swiftTransport: StateFlow<String> = settings.settings
        .map { it.swiftTransport }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), bootSettings.swiftTransport)

    /** patch 096: gool exit country ("Server Location"). */
    val goolCountry: StateFlow<String> = settings.settings
        .map { it.swiftGoolCountry }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), bootSettings.swiftGoolCountry)

    init {
        // refresh Exit IP / Location automatically on every successful connect.
        // IMPORTANT: reads connRepo.state (constructor param, already initialized),
        // never the `state` property, and delays inside a CHILD coroutine so the
        // collection itself is never suspended.
        // direct IP right away (dashboard shows it while disconnected)
        viewModelScope.launch { _directExitIp.value = exitIpChecker.lookupDirect() }
        viewModelScope.launch {
            var wasConnected = false
            connRepo.state.collect { st ->
                val connected = st is ConnectionState.Connected
                if (connected && !wasConnected) {
                    launch {
                        // Swift's first minutes: the WARP handshake settles slowly,
                        // so retry a few times before showing "unavailable"
                        kotlinx.coroutines.delay(2500)
                        // Psiphon (reverse mode): the whole tunnel is dialled
                        // THROUGH psiphon, so the socks inbound only answers once
                        // the tunnel — carried by psiphon — is up, and every
                        // probe already sees the real psiphon-country exit. The
                        // core's chain-mode "psiphon through the tunnel exit"
                        // log line never fires in this mode, so there is no
                        // isp == "Psiphon" marker to wait for either: the plain
                        // retry loop is enough for every engine mode.
                        // small psiphon regions (FI, BE, ...) can take a
                        // minute or more before the psiphon-carried tunnel
                        // is up, so psiphon mode gets a longer retry window
                        // (8 x 8 s ~ 64 s, matching the 90 s service gate);
                        // other modes keep the original 3 attempts
                        val maxAttempts = if (settings.current.swiftPsiphon) 8 else 3
                        for (attempt in 0 until maxAttempts) {
                            if (connRepo.state.value !is ConnectionState.Connected) break
                            val port = settings.current.socksPort
                            val info = exitIpChecker.lookup(port)
                            if (info != null) connRepo.setExitIp(info)
                            // first successful probe is final
                            if (info != null) break
                            kotlinx.coroutines.delay(8000)
                        }
                    }
                } else if (!connected && wasConnected) {
                    // tunnel dropped — refresh the direct (no-tunnel) IP
                    launch { _directExitIp.value = exitIpChecker.lookupDirect() }
                }
                wasConnected = connected
            }
        }
    }

    fun clearExitIp() = connRepo.clearExitIp()

    /** Switch engine; a live connection restarts on the NEW engine right
     *  away instead of waiting for the next connect.
     *  patch 396: re-picking the ACTIVE engine is a no-op — no settings
     *  write, no restart; the session on that engine stays untouched. */
    fun setEngineMode(mode: String) = viewModelScope.launch {
        if (settings.current.engineMode == mode) return@launch
        settings.setEngineMode(mode)
        restartEngineIfActive()
    }

    /** patch 375: the URnetwork account is opened ONCE from the dashboard
     *  (after the terms dialog) — the manager runs the core's -create job
     *  and reports back; the engine switch then unlocks. */
    val urnetAccount: StateFlow<Boolean> = settings.settings
        .map { it.urnetAccount }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /** patch 375: the core's last "[ur] error" for the failure dialog. */
    val urnetLastError: String?
        get() = urnet.lastError

    // ---- patch 377: UR exit-country picker -------------------------------
    /** The picked exit country ("" = best available), from settings. */
    val urnetCountry: StateFlow<String> = settings.settings
        .map { it.urnetCountry }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    /** Provider countries live from URnetwork (cache first, then the core). */
    private val _urnetCountries = MutableStateFlow<List<com.kuva.vpn.core.engine.UrnetCoreManager.UrCountry>?>(null)
    val urnetCountries: StateFlow<List<com.kuva.vpn.core.engine.UrnetCoreManager.UrCountry>?> = _urnetCountries.asStateFlow()

    // ---- patch 382: live provider dots ----
    /** Tick emitted on every provider change; the screen recomputes the
     *  counts from the manager on each tick (cheap — just two ints). */
    private val _provTick = MutableStateFlow(0)
    val provTick: StateFlow<Int> = _provTick.asStateFlow()

    init {
        urnet.onProvChanged = { _provTick.value = _provTick.value + 1 }
    }

    fun provConnectedCount(): Int = urnet.provConnected
    fun provTotalCount(): Int = urnet.provTotal

    /** patch 393: providers mid-quality-check for the stage line. */
    fun provEvaluatingCount(): Int = urnet.provEvaluating
    fun urnetStageNow(): String? = urnet.coreStage
    fun urnetCountryNow(): String = urnetCountry.value

    /** Loads the country list: cached immediately, refreshed from the core. */
    fun loadUrnetCountries() = viewModelScope.launch {
        val app: android.content.Context = com.kuva.vpn.KuvaApplication.instance!!
        _urnetCountries.value = urnet.cachedCountries(app)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val fresh = urnet.listCountries(app)
            if (fresh != null) _urnetCountries.value = fresh
        }
    }

    /** Pick an exit country; a live UR connection restarts so the change
     *  applies now (same pattern as the swift psiphon country). */
    fun setUrnetCountryWithRestart(cc: String) {
        viewModelScope.launch {
            settings.setUrnetCountry(cc)
            if (settings.current.engineMode == "urnet") restartEngineIfActive()
        }
    }

    /** patch 375: run the core's -create job off the main thread; on success
     *  the account flag lands in settings and the engine switch unlocks. */
    fun createUrnetAccount(onDone: (Boolean) -> Unit) = viewModelScope.launch {
        val app: android.content.Context = com.kuva.vpn.KuvaApplication.instance!!
        val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            urnet.createAccount(app)
        }
        if (res != null) settings.setUrnetAccount()
        onDone(res != null)
    }

    /** Toggle psiphon from the dashboard card; a live connection restarts so
     *  the change applies immediately instead of "on next connect". */
    fun setSwiftPsiphonWithRestart(on: Boolean) {
        viewModelScope.launch {
            settings.setSwiftPsiphon(on)
            restartSwiftIfActive()
        }
    }

    /** Change the psiphon exit country from the bottom sheet; restarts a live
     *  swift connection so the new country takes effect now.
     *  358-h: restart ONLY when psiphon is actually on — with psiphon off the
     *  country has zero effect on the running tunnel, and a pointless
     *  disconnect/reconnect made the connection blink on country pick. */
    fun setSwiftPsiphonCountryWithRestart(cc: String) {
        viewModelScope.launch {
            settings.setSwiftPsiphonCountry(cc)
            if (settings.current.swiftPsiphon) restartSwiftIfActive()
        }
    }

    /** patch 357: pick the psiphon chain direction from the dashboard card;
     *  a live swift connection restarts so the change applies now. */
    fun setSwiftPsiphonModeWithRestart(mode: String) {
        viewModelScope.launch {
            settings.setSwiftPsiphonMode(mode)
            restartSwiftIfActive()
        }
    }

    /** patch 357: change the swift transport (masque/wireguard/gool); a live
     *  swift connection restarts on the NEW transport right away. */
    fun setSwiftTransportWithRestart(t: String) {
        viewModelScope.launch {
            settings.setSwiftTransport(t)
            restartSwiftIfActive()
        }
    }

    /** patch 096: pick the gool exit country; a live GOOL connection
     *  restarts so the pin applies now (masque/wg are unaffected). */
    fun setGoolCountryWithRestart(cc: String) {
        viewModelScope.launch {
            settings.setSwiftGoolCountry(cc)
            if (settings.current.swiftTransport == "gool") restartSwiftIfActive()
        }
    }

    /** stop+start for ANY active or connecting state — used by the engine
     *  switch so the new engine takes effect immediately. */
    private suspend fun restartEngineIfActive() {
        when (connRepo.state.value) {
            is ConnectionState.Connected,
            is ConnectionState.Connecting,
            is ConnectionState.SwiftConnecting -> {
                vpnControl.requestStop(app())
                kotlinx.coroutines.delay(1200)   // let the service tear down
                vpnControl.requestStart(app())
            }
            else -> Unit
        }
    }

    private suspend fun restartSwiftIfActive() {
        when (connRepo.state.value) {
            is ConnectionState.Connected, is ConnectionState.SwiftConnecting -> {
                vpnControl.requestStop(app())
                kotlinx.coroutines.delay(1200)   // let the service tear down
                vpnControl.requestStart(app())
            }
            else -> Unit
        }
    }

    fun toggle() {
        vpnControl.toggle(app())
    }

    /** stop the tunnel if running (used by the exit dialog) */
    fun requestDisconnect() {
        vpnControl.requestStop(app())
    }

    /**
     * Pings EVERY config of the currently displayed list first, then connects
     * to the lowest-latency one. Ignores taps while a run is in progress.
     */
    fun connectFastest() {
        if (fastestBusy) return
        fastestBusy = true
        viewModelScope.launch {
            try {
                val pool = profileRepo.all(Profile.Scope.PERSONAL)
                    .ifEmpty { profileRepo.all(Profile.Scope.FREE) }
                if (pool.isEmpty()) return@launch
                profileRepo.clearPingFor(pool.map { it.id })
                val pingResults = java.util.concurrent.ConcurrentHashMap<Long, Int>()
                tester.testPingBatch(pool) { id, ms -> pingResults[id] = ms }
                profileRepo.markTestedBatch(
                    pingResults.filterValues { it > 0 }.map { it.toPair() }
                )
                val best = profileRepo.bestByPing() ?: profileRepo.bestByPerformance()
                best?.let {
                    profileRepo.select(it.id)
                    vpnControl.requestStart(app())
                }
            } finally {
                fastestBusy = false
            }
        }
    }

    fun openServerPicker() { /* navigation event handled via shared flow */ }
    fun openSettings() { /* navigation event handled via shared flow */ }

    /** After Connected: verify real exit IP through the tunnel. */
    fun verifyExitIp() {
        viewModelScope.launch {
            if (connRepo.state.value is ConnectionState.Connected) {
                val port = settings.current.socksPort
                val info = exitIpChecker.lookup(port)
                connRepo.setExitIp(info)
            }
        }
    }

    private fun app() = com.kuva.vpn.KuvaApplication.instance!!
}
