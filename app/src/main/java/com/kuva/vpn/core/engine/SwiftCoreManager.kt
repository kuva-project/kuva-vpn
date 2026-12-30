package com.kuva.vpn.core.engine

import android.content.Context
import android.util.Log
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lifecycle manager for the bundled configless core ("Kuva Swift"): a stock
 * MASQUE/WARP userspace binary shipped per-ABI as libaether.so and exec'd as a
 * separate process. The process runs under the app's own uid, and the VPN
 * builder already excludes the app's uid from the TUN, so the core's outbound
 * sockets can never loop back into the tunnel.
 *
 * The core exposes a local SOCKS5 proxy; the existing TUN -> SOCKS pipeline
 * (hev-socks5-tunnel) forwards captured device traffic to it on the very same
 * port Xray uses, so no JNI work is involved here.
 *
 * The WARP identity is kept in filesDir/swift so restarts reuse the same
 * device registration instead of enrolling a new one every launch (the
 * registration endpoint rate-limits repeated enrollments).
 */
@Singleton
class SwiftCoreManager @Inject constructor() {

    @Volatile
    private var process: Process? = null

    // patch 236: handle of the shared swift.log, captured in start() so the
    // service can append its own decisions ([service] lines) to the SAME
    // file the core writes â€” one file tells the whole session's story.
    @Volatile
    private var logFile: java.io.File? = null

    /** Invoked when the core process dies. Set by the VPN service. */
    @Volatile
    var onExited: (() -> Unit)? = null

    /**
     * True once the current core process has confirmed end-to-end data flow
     * through the MASQUE tunnel (the "tunnel validated" log line). The VPN
     * service waits for this instead of guessing with a fixed timer, so the
     * UI never claims Connected before traffic actually flows.
     */
    @Volatile
    var tunnelValidated: Boolean = false
        private set

    /**
     * True once the core printed "cloudflare, warp on" â€” in HTTP/3 mode the
     * QUIC path needs a few extra seconds after "tunnel validated" before
     * traffic actually flows; this line marks the moment it does.
     */
    @Volatile
    var warpReady: Boolean = false
        private set

    /**
     * True once the core printed "psiphon is ready" - the moment the local
     * psiphon inbound actually carries traffic. In --psiphon-reverse mode
     * the MASQUE tunnel is dialled THROUGH psiphon, so this fires before
     * "tunnel validated" and small psiphon regions (FI, BE, ...) can take
     * a minute or more to reach it. The VPN service uses it to keep the
     * progress bar honest instead of guessing with a fixed timer.
     */
    @Volatile
    var psiphonReady: Boolean = false
        private set

    /**
     * True once the core printed its own scan progress lines â€” from then on
     * the progress bar is driven by REAL scan events (each "candidate ok" is
     * a gateway found), not by the time-based fallback ramp.
     */
    @Volatile
    private var logDrivenProgress: Boolean = false

    /**
     * Maps the core's scan log lines to real progress. The core stops after
     * ~6 gateways ("reached target of 6 gateways"), so every "candidate ok"
     * is roughly one sixth of the scan work; "skipping scan" means the cached
     * gateway answered and no scan happens at all.
     */
    private fun parseScanLine(line: String) {
        // Real-event progress map (patch 122). Every event must land at or
        // above the current pct â€” the bar NEVER moves backwards, so mixed
        // paths (cached gateway dies mid-handshake, then a full scan) stay
        // monotonic. Stage keys ride along; the UI resolves them via
        // stringResource (fa + en) â€” the manager never hardcodes user text.
        val event = when {
            line.contains("skipping scan") -> 30 to STAGE_SAVED_CONFIRMED
            line.contains("scan mode=") -> 40 to STAGE_FINDING_SERVER
            line.contains("candidate ok") -> {
                // each real gateway found: +5 from the scan start (40) up
                // to 68 â€” the tunnel stages keep honest head-room above
                val p = (scanProgressPct.coerceAtLeast(40) + 5).coerceAtMost(68)
                p to STAGE_FINDING_SERVER
            }
            line.contains("best gateway") || line.contains("reached target") -> 72 to STAGE_SELECTING
            line.contains("tls established") -> 80 to STAGE_TUNNEL
            line.contains("connect-ip status: 200") -> 88 to STAGE_TUNNEL
            line.contains("validating data-plane") -> 93 to STAGE_TESTING
            line.contains("tunnel validated") -> 97 to STAGE_TESTING
            line.contains("warp on") -> 98 to STAGE_FINAL
            // patch 357: wireguard/gool readiness â€” the wg/gool paths print
            // "serving socks5" instead of "warp on"
            line.contains("serving socks5") -> 98 to STAGE_FINAL
            else -> null
        } ?: return
        val (pct, stage) = event
        if (pct >= scanProgressPct) {
            logDrivenProgress = true
            scanProgressPct = pct
            lastStageKey = stage
            onProgress?.invoke(scanProgressPct)
            onStage?.invoke(pct, stage)
        }
    }

    // Stage keys live in the class companion object (bottom of file) â€”
    // Kotlin allows only ONE companion object per class.

    /** True when the current ABI ships the core binary. */
    fun isAvailable(context: Context): Boolean = binary(context) != null

    /**
     * Fired when the core's log reveals the REAL exit through Psiphon:
     * "psiphon through the tunnel exit: <ip>, <CC> via <city>, <rtt>ms ...".
     * The VPN service forwards this to the UI so the exit-IP card switches
     * from the WARP (masque) exit to the Psiphon one as soon as Psiphon is
     * ready, without depending on a client-side probe that ran too early.
     */
    @Volatile
    var onPsiphonExit: ((String, String) -> Unit)? = null

    /**
     * Fired when the core reports the MASQUE tunnel dying while the core
     * process itself keeps running ("MASQUE tunnel ended: ... reconnecting"
     * â€” h2 keepalive timeout, connection aborted, ...). The core reconnects
     * on its own; the service uses this to stop claiming Connected while
     * no traffic flows, then waits for [tunnelRestored].
     */
    @Volatile
    var onTunnelEnded: (() -> Unit)? = null

    /**
     * Latch for the core's own reconnect: false at startup, flips false on
     * every "MASQUE tunnel ended" line and true on every "tunnel validated"
     * line (which the core prints again after each successful reconnect).
     * The service polls this while waiting for the core to come back.
     */
    @Volatile
    var tunnelRestored: Boolean = false
        private set

    /** Service-side reset before waiting for the core's next latch. */
    fun resetTunnelRestoredLatch() {
        tunnelRestored = false
    }

    /**
     * Fired when tunnel ends BURST (>= GATE_BURST_LIMIT within
     * GATE_BURST_WINDOW_MS) â€” the poisoned-gateway pattern (Hamrah-Aval
     * 2026-11: h2 handshake ok, data plane stalled 30-60 s in, core loops
     * "keepalive timeout -> retrying last known-good gateway" forever).
     * The service stops the core, wipes the gateway cache and reconnects,
     * so the fresh process rescans and lands on a different edge.
     */
    @Volatile
    var onGatePoisoned: (() -> Unit)? = null

    /**
     * patch 219: fired ONCE per core process when the psiphon layer inside
     * the tunnel dies ("psiphon: tunnel failed" / "close tunnel ssh error",
     * real case 2026-11-16: sendSshKeepAlive EOF after 9 min). The MASQUE
     * tunnel and the core itself stay alive, so onExited never fires and
     * user traffic silently falls back to the raw WARP exit â€” IR-geolocated
     * on Hamrah-Aval. The service cuts tun2socks immediately so not a byte
     * leaves via WARP, waits for psiphon-tunnel-core's own reconnect
     * ("psiphon is ready" again) and restores the data path, or restarts
     * the core (fast: the lastconn gateway cache is kept).
     */
    @Volatile
    var onPsiphonDied: (() -> Unit)? = null

    /** One-shot latch for [onPsiphonDied] per core process. */
    @Volatile
    var psiphonDied: Boolean = false
        private set

    private val gateEndTimes = ArrayDeque<Long>()

    @Volatile
    private var lastGateNoteAt = 0L

    /**
     * patch 219: psiphon death lines (stdout AND stderr â€” both drain
     * threads call this). Also clears psiphonReady so the service's wait
     * loop keys on the NEXT "psiphon is ready", i.e. a genuine reconnect.
     */
    private fun notePsiphonDeath(line: String) {
        if (line.contains("psiphon: tunnel failed") ||
            line.contains("psiphon: close tunnel ssh error")
        ) {
            psiphonReady = false
            if (!psiphonDied) {
                psiphonDied = true
                Log.w(TAG, "psiphon layer died â€” service will cut traffic and wait for its reconnect")
                onPsiphonDied?.invoke()
            }
        }
    }

    private fun noteTunnelEnded() {
        val now = System.currentTimeMillis()
        // the same core log line can arrive on stdout AND stderr â€” the two
        // drain threads must not double-count one event (real tunnel ends
        // are always >= 2 s apart: the core waits AETHER_MASQUE_RECONNECT_SECS)
        if (now - lastGateNoteAt < 1_000L) return
        lastGateNoteAt = now
        synchronized(gateEndTimes) {
            gateEndTimes.addLast(now)
            while (gateEndTimes.isNotEmpty() && now - gateEndTimes.first() > GATE_BURST_WINDOW_MS) {
                gateEndTimes.removeFirst()
            }
            if (gateEndTimes.size >= GATE_BURST_LIMIT) {
                gateEndTimes.clear()
                onGatePoisoned?.invoke()
            }
        }
    }

    /** Clear the burst counter â€” the service calls it on every fresh connect. */
    fun resetGateBurst() {
        synchronized(gateEndTimes) { gateEndTimes.clear() }
    }

    /**
     * Delete the core's cached last-working-gateway files
     * (aether-*-lastconn.toml, saved next to the identity). The identity
     * files are kept â€” deleting those would re-register the device and
     * Cloudflare rate-limits registration.
     */
    fun clearGatewayCache(context: Context) {
        val dir = File(context.filesDir, DIR_NAME)
        dir.listFiles()?.forEach { f ->
            if (f.name.endsWith("-lastconn.toml")) runCatching { f.delete() }
        }
    }

    /** Parsed lazily on the log thread; ip and country code of the Psiphon exit. */
    private fun parsePsiphonExit(line: String) {
        val m = PSIPHON_EXIT_RE.find(line) ?: return
        onPsiphonExit?.invoke(m.groupValues[1], m.groupValues[2])
    }



    private fun binary(context: Context): File? {
        val dir = context.applicationInfo.nativeLibraryDir ?: return null
        return File(dir, LIB_NAME).takeIf { it.exists() }
    }

    @Synchronized
    fun start(
        context: Context,
        bindPort: Int,
        scanMode: String = "balanced",
        h3: Boolean = false,
        // patch 109: "auto" (default) = h3-first with the patch-108b4 h2
        // fallback; "h3" = force h3, fallback disabled, blacklist ignored;
        // "h2" = never try h3. Selected via the settings menu (Swift card).
        h3Mode: String = "auto",
        scan: Boolean = true,
        psiphon: Boolean = false,
        // patch 217: how psiphon rides the tunnel â€” "chain" (--psiphon:
        // psiphon inside the tunnel, exit = psiphon, bootstrap never meets
        // the DPI) or "reverse" (--psiphon-reverse: tunnel dialled THROUGH
        // psiphon, exit = WARP)
        psiphonMode: String = "chain",
        // preferred exit country, "" = Auto (ISO-2 like "DE"; the core
        // validates two ASCII letters and uppercases them itself)
        psiphonRegion: String = "",
        // anti-DPI controls (patch 216) â€” all default OFF, matching the
        // core's own defaults and PattNG's out-of-the-box behaviour
        fragment: Boolean = false,
        // patch 095: "auto" = per-engine default (masque/gool -> firewall,
        // wg -> the core's own balanced); otherwise a picked profile that
        // overrides every engine: firewall/aggressive/balanced/light/off
        noizeMode: String = "auto",
        // custom MASQUE SNI; "" = core default (www.cloudflare.com on 2.4.0)
        sni: String = "",
        // patch 357: transport â€” "masque" (default), "wireguard" (direct
        // WARP over UDP, --wg) or "gool" (wireguard carried inside masque,
        // --gool). Flags verified against the aether CLI (cli.rs).
        transport: String = "masque",
        // patch 357: wireguard persistent keepalive seconds (wg + gool only)
        keepalive: Int = 5,
        // patch 096: gool exit country ("" = Auto)
        goolCountry: String = "",
    ): Boolean {
        if (process != null) return true
        val bin = binary(context) ?: run {
            Log.e(TAG, "swift core binary missing on this ABI")
            return false
        }
        killLeftovers()
        tunnelValidated = false
        warpReady = false
        psiphonReady = false
        logDrivenProgress = false
        tunnelRestored = false
        psiphonDied = false
        lastStageKey = null
        synchronized(gateEndTimes) { gateEndTimes.clear() }
        val cfgDir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
        logFile = File(cfgDir, LOG_NAME)
        // transport: HTTP/3 (QUIC) when enabled, HTTP/2 otherwise.
        // Psiphon mode always rides HTTP/2: with --psiphon-reverse the core
        // dials the tunnel through psiphon on an http/2 carrier and sets
        // AETHER_MASQUE_HTTP2=1 itself, so --h3 would be ignored/misleading.
        // patch 108: h3-first with automatic h2 fallback. The core has no
        // h3->h2 fallback of its own, and carriers split: Hamrah-Aval kills
        // h2 at the data-plane but connects on h3 (user-verified
        // 2026-12-28), Irancell only answers on h2. So MASQUE tries h3
        // first (faster, QUIC initial is encrypted); if it does not
        // validate within H3_PROBE_MS the core is restarted on h2 and the
        // failure is remembered for H3_DOWN_MS so the next connects go
        // straight to h2 instead of paying the probe again. A successful
        // h3 connect clears the memory.
        val h3Prefs = context.getSharedPreferences(H3_PREFS, Context.MODE_PRIVATE)
        // patch 108b: the fallback memory is PER-NETWORK, keyed on the
        // ConnectivityManager NetID (the same identity the service's
        // network-change callback uses). Without it, an h2-only network
        // (Irancell data) would poison the memory for a different network
        // that supports h3 (WiFi, Hamrah-Aval) for the whole 12h â€” exactly
        // the regression the 2026-12-28 review caught. No NetID (rare,
        // pre-connect or restricted environments) falls back to a global
        // key so the mechanism still works, just coarser.
        // patch 108b3: key the memory on the ACTIVE default network (the
        // one the system actually routes through â€” same source the VPN
        // service's network-change callback effectively sees), not
        // allNetworks.firstOrNull(): on a flapping WiFi the allNetworks
        // order changes between attempts, the key changed with it, and the
        // stored failure was never found again â€” the exact 2026-12-28
        // field case where two fallbacks fired back-to-back on ONE network
        // and the "no more h3 for 12h" guarantee broke. If no active
        // network is resolvable, a stable "global" key still works.
        val netId = runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            cm.activeNetwork?.let { "net${it.hashCode()}" }
        }.getOrNull() ?: "global"
        val h3Key = "$H3_DOWN_KEY:$netId"
        val h3DownUntil = h3Prefs.getLong(h3Key, 0L)
        val h3Blocked = h3Mode != "h3" && System.currentTimeMillis() < h3DownUntil
        val h3Allowed = !psiphon || psiphonMode == "chain"  /*KUVA-P141: chain psiphon may ride h3*/
val effectiveH3 = h3 && transport == "masque" && h3Allowed && !h3Blocked
        if (h3 && transport == "masque" && h3Allowed && h3Blocked) {
            Log.i(TAG, "h3 skipped â€” h3 failed on network $netId recently; trying h2")
        }
        val h2h3 = if (effectiveH3 || (h3 && h3Allowed && transport != "masque")) "--h3" else "--h2"
        // patch 357: transport selection â€” masque keeps the classic h2/h3
        // flags; wireguard/gool swap the tunnel protocol flag in. keepalive
        // only applies to the wireguard-carrying transports.
        val chainRide = psiphon && (psiphonMode != "reverse" || transport == "wireguard")
        val args = buildList {
            add(bin.absolutePath)
            when (transport) {
                "wireguard" -> add("--wg")
                // patch 357-f: the OUTER masque hop of gool reads the same
                // AETHER_MASQUE_HTTP2 env as plain masque (cli.rs:664-665) â€”
                // pass --h2/--h3 explicitly, otherwise the core defaults to
                // HTTP/3 which never connects on restricted networks
                // (the same h3 stall we fixed for masque in patch 224)
                "gool" -> {
                    add("--gool"); add(h2h3)
                    // patch 096: exit-country pin (desktop 074g parity).
                    // pinned -> --nat64 <CC> --exit-loc <CC>; the NAT64
                    // pool is exactly NL GB FI US. auto -> --exit-loc !IR
                    val gcc = goolCountry.trim().uppercase()
                    if (gcc.length == 2 && gcc.all { it in 'A'..'Z' }) {
                        add("--nat64"); add(gcc)
                        add("--exit-loc"); add(gcc)
                    } else {
                        add("--exit-loc"); add("!IR")
                    }
                }
                else -> { add("--masque"); add(h2h3) }
            }
            if (transport != "masque") { add("--keepalive"); add(keepalive.toString()) }
            // ClientHello fragmenting is opt-in since patch 216: with the
            // flag always on, Hamrah-Aval accepted the h2 control plane but
            // stalled the data plane 30-60 s in (keepalive-timeout loop).
            // The core's own default is fragment OFF.
            // patch 357: fragment splits the TLS ClientHello â€” masque-only
            if (transport == "masque" && fragment) add("--fragment")
            // Endpoint scan and psiphon: in reverse mode the tunnel is
            // dialled through psiphon, so a scan would measure endpoints
            // from psiphon's exit and slow the start down. In chain mode
            // (patch 217) the tunnel dials directly from the network and
            // the scan behaves exactly like plain Swift, so it is kept â€”
            // a fast gateway wins seconds there too.
            if (scan && !psiphon) { add("--scan"); add(scanMode) }
            if (scan && psiphon && psiphonMode == "chain") { add("--scan"); add(scanMode) }
            if (psiphon) {
                // --psiphon (chain, the default since patch 217) carries
                // psiphon INSIDE the tunnel: the MASQUE tunnel connects
                // directly from the network, psiphon bootstraps through it
                // (its meek round-trips never meet the DPI), and user
                // traffic leaves from the psiphon exit the region picked.
                // --psiphon-reverse turns it around: the whole MASQUE tunnel
                // is dialled THROUGH psiphon, so TCP and UDP/DNS alike leave
                // from the psiphon region while the final exit stays WARP.
                // Either way the app keeps dialling the core's own socks
                // port (the psiphon relay listener is TCP-only and must
                // never carry tun2socks).
                // patch 357: the core refuses --psiphon-reverse with
                // wireguard (needs_udp_to_warp); the UI locks the toggle,
                // but a stale stored mode must never crash the start â€”
                // coerce to chain there
                if (chainRide) add("--psiphon") else add("--psiphon-reverse")
                // aether's --psiphon-region maps to AETHER_PSIPHON_REGION and
                // only accepts exactly two ASCII letters; anything else would
                // silently fall back to Auto, so we pre-filter here too
                val cc = psiphonRegion.trim().uppercase()
                if (cc.length == 2 && cc.all { it in 'A'..'Z' }) {
                    add("--psiphon-region"); add(cc)
                }
            }
            // patch 095: real noize profile control. "off" sends nothing;
            // "auto" keeps what always shipped (firewall on the MASQUE
            // carriers â€” green on the user's network 2026-12-19 â€” and the
            // core's own default on wg, which is balanced)
            when (noizeMode) {
                "off" -> { }
                // patch 110c: wg auto -> gfw (heaviest) â€” field evidence on Hamrah-Aval
            // showed aggressive tunnels dying ~28 s in; gfw is the next step.
            "auto" -> if (transport == "wireguard") { add("--noize"); add("gfw") } else { add("--noize"); add("firewall") }
                "firewall", "aggressive", "balanced", "light" -> {
                    add("--noize"); add(noizeMode)
                }
            }
            // patch 112b: --dual (was -4) â€” let the scan also try IPv6;
            // Hamrah-Aval filters Cloudflare IPv4 (Bridge-app field notes)
            add("--quick-reconnect")
            // custom MASQUE SNI (patch 216): passed only when the user set
            // one; empty keeps the core's default (www.cloudflare.com)
            // patch 357: masque handshake SNI â€” meaningless on wg/gool
            // patch 100 (Irancell test): Aether 2.5.0 changed the default
            // MASQUE SNI to www.cloudflare.com; Irancell DPI kills those
            // sessions mid-flow (handshake green, data stalled ~40 s in).
            // Send the official WARP client name (the 2.4.0 behaviour)
            // whenever the user picked no custom SNI.
            if (transport == "masque") {
                add("--masque-sni")
                add(if (sni.isNotBlank()) sni else "consumer-masque.cloudflareclient.com")
            }
            // patch 220: the --bind proxy ALWAYS exits via WARP. In chain
            // mode that would silently send user traffic out of the WARP
            // exit (IR-geolocated on Hamrah-Aval, 2026-11-16) while the
            // psiphon layer only serves its OWN port (1821) â€” exactly like
            // --tor: the usual proxy keeps the WARP exit and a second one
            // comes out of the nested layer (DOCS.en.md, Tor table). So in
            // chain mode the core's WARP proxy moves aside and the user's
            // main port is given to psiphon via --psiphon-bind (v2.4.0):
            // tun2socks then dials the psiphon exit directly.
            if (psiphon && chainRide) {
                add("--bind"); add("127.0.0.1:${bindPort + 2}")
                add("--psiphon-bind"); add("127.0.0.1:$bindPort")
            } else {
                add("--bind"); add("127.0.0.1:$bindPort")
            }
        }
        return try {
            val pb = ProcessBuilder(args)
            pb.directory(cfgDir)
            pb.environment()["HOME"] = cfgDir.absolutePath
            // patch 100 (Irancell test): tighter h2 keepalive so a stalled
            // flow is dropped and reconnected in ~12 s instead of ~20 s
            // patch 101b: battery-aware keepalive, chosen ONLY at core start
            // (never changed mid-session â€” the tunnel must never bounce).
            // Screen ON (app visible OR backgrounded with display on, user
            // actively using the phone): tight 10/12 s. Screen OFF: loose
            // 20/30 s â€” the radio wakes half as often, real background
            // battery savings for always-on users.
            val screenOff = runCatching {
                (context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isInteractive
            }.getOrDefault(true).not()
            if (screenOff) {
                pb.environment()["AETHER_IP"] = "dual"
                pb.environment()["AETHER_MASQUE_H2_KEEPALIVE_SECS"] = "20"
                pb.environment()["AETHER_MASQUE_H2_KEEPALIVE_TIMEOUT_SECS"] = "30"
            } else {
                pb.environment()["AETHER_IP"] = "dual"
                pb.environment()["AETHER_MASQUE_H2_KEEPALIVE_SECS"] = "10"
                pb.environment()["AETHER_MASQUE_H2_KEEPALIVE_TIMEOUT_SECS"] = "12"
            }
            // patch 106: softer wg stale verdict. The core declares a wg
            // tunnel dead after ~10 s without valid data from the peer, but
            // the 2026-12-27/28 field logs (two routers, two ISPs, three
            // tunnels) show recurring 11 s data-plane stalls that the next
            // keepalive recovers on its own â€” each early "dead" verdict
            // costs a 3-50 s reconnect cycle. wg keepalive rides at 15-25 s
            // intervals, so one missed round is normal: widen the window to
            // 25 s (core honors AETHER_WG_STALE_SECS, wireguard.rs). Real
            // deaths still trigger at 25 s â€” 15 s later than before, a
            // deliberate price for removing the false ones. MASQUE is
            // untouched (its own reconnect logic is the engine default).
            if (transport == "wireguard") {
                pb.environment()["AETHER_IP"] = "dual"
                pb.environment()["AETHER_WG_ENDPOINT_COOLDOWN_SECS"] = "60"
                pb.environment()["AETHER_WG_STALE_SECS"] = "25"
            }
            // patch 106b: MASQUE TLS ClientHello fragmentation (bypass DPI).
            // Field evidence 2026-12-28: a Hamrah-Aval user shows MASQUE
            // fully blocked â€” the prober finds NO clean gateway (2x120s
            // scans, zero candidates pass), while wg handshakes but its
            // data-plane dies every ~12 s. The 403-challenge / ClientHello
            // fingerprinting on the well-known masque SNI is the likely
            // trigger. Fragmenting the ClientHello (core 2.5.0 supports it
            // natively, fragment.rs + cli.rs env vars) breaks the DPI
            // fingerprint without any protocol change. Defaults 8-16 byte
            // chunks, 2-10 ms delay â€” core's own, tested values.
            if (transport == "masque") {
                // patch 106c: MASQUE over HTTP/3 (QUIC) for everyone.
                // Field evidence 2026-12-28: a Hamrah-Aval user CONNECTED on
                // MASQUE with HTTP/3 enabled in the core â€” h2 (TCP/443) was
                // killed at the data-plane even with a fragmented ClientHello
                // (tls established, then connect-ip hung), while QUIC's
                // encrypted initial passes untouched. Core default is h2;
                // AETHER_MASQUE_HTTP2=0 (cli.rs) = --h3. Fragment stays on:
                // harmless on h3 paths and still covers h2 fallbacks.
                pb.environment()["AETHER_MASQUE_HTTP2"] = "0"
                pb.environment()["AETHER_MASQUE_H2_FRAGMENT"] = "1"
            }
            if (psiphon) {
                // The core spawns psiphon-tunnel-core as a helper process. We
                // ship it per-ABI as libpt.so so Android's package installer
                // extracts it next to libaether.so in nativeLibraryDir (the
                // "pt/" folder layout the core expects on desktop is not
                // possible on Android â€” only lib*.so files get extracted).
                // AETHER_PSIPHON_BIN points the core straight at it.
                val pt = File(bin.parentFile, PT_NAME)
                if (!pt.exists()) {
                    Log.e(TAG, "psiphon helper binary missing on this ABI")
                    return false
                }
                pb.environment()["AETHER_PSIPHON_BIN"] = pt.absolutePath

                // Psiphon dials its CDN fronting hosts (akamai, fastly, s3)
                // BEFORE the tunnel exists, so its own resolver must use plain
                // public DNS: with --psiphon-reverse the system resolver is
                // the VPN's own DNS and is not up yet, so every lookup fails
                // with "read: connection refused" and psiphon never becomes
                // ready. The core merges this file over its built-in config
                // (AETHER_PSIPHON_CONFIG, psiphon.rs read_base_config);
                // PattNG ships the same overlay.
                val overlay = File(cfgDir, "psiphon-overlay.json")
                overlay.writeText(
                    "{\"DNSResolverAlternateServers\": " +
                        "[\"1.1.1.1\", \"1.0.0.1\", \"8.8.8.8\", \"8.8.4.4\"]}"
                )
                pb.environment()["AETHER_PSIPHON_CONFIG"] = overlay.absolutePath
            }
            val p = pb.start()
            process = p
            // patch 108: h3 probe watchdog â€” if the h3 attempt does not
            // validate within H3_PROBE_MS, restart the core on h2 and
            // remember the failure. Runs only for plain MASQUE with h3
            // requested and not currently blacklisted. The service's
            // connect flow polls tunnelValidated on this manager, so the
            // h2 restart is transparent to it: validation comes from the
            // new process and Connected arrives a few seconds later.
            if (effectiveH3 && h3Mode != "h3") {
                Thread {
                    val deadline = System.currentTimeMillis() + H3_PROBE_MS
                    var ok = false
                    while (System.currentTimeMillis() < deadline) {
                        if (process !== p) return@Thread  // stopped/superseded
                        if (tunnelValidated) { ok = true; break }
                        runCatching { Thread.sleep(500) } ?: return@Thread
                    }
                    if (process !== p) return@Thread
                    if (ok) {
                        if (h3DownUntil != 0L) {
                            h3Prefs.edit().putLong(h3Key, 0L).apply()
                            Log.i(TAG, "h3 validated on $netId â€” fallback memory cleared")
                        }
                    } else {
                        h3Prefs.edit().putLong(
                            h3Key, System.currentTimeMillis() + H3_DOWN_MS
                        ).apply()
                        Log.w(TAG, "h3 probe failed â€” restarting core on h2")
                        serviceLog("h3 (HTTP/3) did not validate â€” falling back to h2")
                        runCatching { stop() }
                        start(
                            context, bindPort, scanMode,
                            h3 = false, scan = scan, psiphon = psiphon,
                            psiphonMode = psiphonMode, psiphonRegion = psiphonRegion,
                            fragment = fragment, noizeMode = noizeMode, sni = sni,
                            transport = transport, keepalive = keepalive,
                            h3Mode = h3Mode, goolCountry = goolCountry
                        )
                    }
                }.apply { isDaemon = true }.start()
            }
            // Drain both pipes continuously: a full pipe buffer would block the core.
            val log = File(cfgDir, LOG_NAME)
            Thread {
                runCatching {
                    p.inputStream.bufferedReader().forEachLine {
                        appendLog(log, it)
                        parseScanLine(it)
                        parsePsiphonExit(it)
                        if (it.contains("identity ready")) {
                            if (15 >= scanProgressPct) {
                                scanProgressPct = 15
                                lastStageKey = STAGE_IDENTITY
                                onProgress?.invoke(15)
                                onStage?.invoke(15, STAGE_IDENTITY)
                            }
                        }
                        if (!tunnelValidated && it.contains("tunnel validated")) tunnelValidated = true
                        if (it.contains("tunnel validated")) tunnelRestored = true
                        if (it.contains("MASQUE tunnel ended") ||
                            // patch 357: wg/gool teardown lines
                            it.contains("WireGuard tunnel ended") ||
                            it.contains("WireGuard tunnel closed") ||
                            it.contains("gool tunnel ended") ||
                            it.contains("gool tunnel closed")
                        ) {
                            tunnelRestored = false
                            noteTunnelEnded()
                            onTunnelEnded?.invoke()
                        }
                        if (!warpReady && it.contains("warp on")) warpReady = true
                        // patch 357: wg/gool print no "warp on" line; their
                        // end-to-end validation line is the ready marker
                        if (!warpReady && transport != "masque" &&
                            it.contains("wireguard tunnel validated")) warpReady = true
                        if (!psiphonReady && it.contains("psiphon is ready")) psiphonReady = true
                        notePsiphonDeath(it)
                    }
                }
            }.apply { isDaemon = true }.start()
            Thread {
                runCatching {
                    p.errorStream.bufferedReader().forEachLine {
                        appendLog(log, it)
                        // aether logs on stderr: "psiphon through the tunnel
                        // exit: ..." lives here, NOT on stdout
                        parsePsiphonExit(it)
                        if (it.contains("identity ready")) {
                            if (15 >= scanProgressPct) {
                                scanProgressPct = 15
                                lastStageKey = STAGE_IDENTITY
                                onProgress?.invoke(15)
                                onStage?.invoke(15, STAGE_IDENTITY)
                            }
                        }
                        if (!tunnelValidated && it.contains("tunnel validated")) tunnelValidated = true
                        if (it.contains("tunnel validated")) tunnelRestored = true
                        if (it.contains("MASQUE tunnel ended") ||
                            // patch 357: wg/gool teardown lines
                            it.contains("WireGuard tunnel ended") ||
                            it.contains("WireGuard tunnel closed") ||
                            it.contains("gool tunnel ended") ||
                            it.contains("gool tunnel closed")
                        ) {
                            tunnelRestored = false
                            noteTunnelEnded()
                            onTunnelEnded?.invoke()
                        }
                        if (!warpReady && it.contains("warp on")) warpReady = true
                        // patch 357: wg/gool print no "warp on" line; their
                        // end-to-end validation line is the ready marker
                        if (!warpReady && transport != "masque" &&
                            it.contains("wireguard tunnel validated")) warpReady = true
                        if (!psiphonReady && it.contains("psiphon is ready")) psiphonReady = true
                        notePsiphonDeath(it)
                    }
                }
            }
                .apply { isDaemon = true }.start()
            Thread {
                val code = runCatching { p.waitFor() }.getOrDefault(-1)
                Log.w(TAG, "swift core exited (code=$code)")
                if (process === p) process = null
                onExited?.invoke()
            }.apply { isDaemon = true }.start()
            Log.i(TAG, "swift core started")
            true
        } catch (t: Throwable) {
            Log.e(TAG, "swift core failed to start", t)
            process = null
            false
        }
    }

    /** Live progress while the core is coming up (0..100), read by the UI. */
    @Volatile
    var scanProgressPct: Int = 0
        private set

    /** Polls the SOCKS5 port; true as soon as the core accepts TCP there. */
    /**
     * Active liveness probe through the local SOCKS port: minimal SOCKS5
     * handshake, CONNECT to cp.cloudflare.com:80 (WARP's own health
     * endpoint) and a tiny HEAD /generate_204 through the tunnel. Catches
     * silent tunnel death that neither the process-exit callback nor the
     * log-line watchdog can see. True only when a full HTTP 204 answer came
     * back within the timeout; any hiccup (connect refusal, SOCKS error,
     * read timeout) is a failure.
     */
    fun tunnelProbeReason(socksPort: Int, timeoutMs: Int): String? {
        var sock: Socket? = null
        return try {
            sock = Socket()
            sock.soTimeout = timeoutMs
            sock.connect(InetSocketAddress("127.0.0.1", socksPort), timeoutMs)
            val out = sock.getOutputStream()
            val inp = sock.getInputStream()
            // SOCKS5 greeting: no-auth
            out.write(byteArrayOf(0x05, 0x01, 0x00)); out.flush()
            val greet = ByteArray(2)
            if (readFully(inp, greet) != 2 ||
                greet[0] != 0x05.toByte() || greet[1] != 0x00.toByte()
            ) return "socks5 greeting failed"
            // CONNECT cp.cloudflare.com:80 by domain name (ATYP=3)
            val host = PROBE_HOST.toByteArray(Charsets.US_ASCII)
            val req = ByteArray(5 + host.size + 2)
            req[0] = 0x05; req[1] = 0x01; req[2] = 0x00
            req[3] = 0x03; req[4] = host.size.toByte()
            host.copyInto(req, 5)
            req[req.size - 2] = 0x00; req[req.size - 1] = 0x50  // port 80
            out.write(req); out.flush()
            // reply: VER REP RSV ATYP + variable-length BND.ADDR + BND.PORT
            val head4 = ByteArray(4)
            if (readFully(inp, head4) != 4 || head4[1] != 0x00.toByte()) return "socks5 connect refused"
            val addrLen = when (head4[3].toInt()) {
                0x01 -> 4
                0x03 -> {
                    val l = ByteArray(1)
                    if (readFully(inp, l) != 1) return "socks5 reply truncated"
                    l[0].toInt() and 0xFF
                }
                0x04 -> 16
                else -> return "socks5 bad address type"
            }
            val tail = ByteArray(addrLen + 2)
            if (readFully(inp, tail) != tail.size) return "socks5 reply truncated"
            // the real probe: 204 means the tunnel actually carries data
            val http = ("HEAD /generate_204 HTTP/1.1\r\n" +
                "Host: $PROBE_HOST\r\n" +
                "Connection: close\r\n\r\n").toByteArray(Charsets.US_ASCII)
            out.write(http); out.flush()
            val buf = ByteArray(32)
            val n = inp.read(buf)
            if (n <= 0) return "no http answer (tunnel may be stalled)"
            val first = String(buf, 0, n, Charsets.US_ASCII)
            if (first.startsWith("HTTP/1.1 204")) return null
            // patch 240: ANY valid HTTP answer proves the tunnel carries data.
            // On IR-exit WARP, Cloudflare's own health endpoint sometimes
            // answers 403 Forbidden (challenge) while normal traffic flows â€”
            // the 2026-11-18 swift.log shows 13 such "failures" on a healthy
            // tunnel. Report it as "endpoint challenged" so the caller can
            // treat it as alive without losing the detail.
            if (first.startsWith("HTTP/")) return "endpoint challenged: $first"
            return "unexpected answer: $first"
        } catch (t: Throwable) {
            t.javaClass.simpleName + ": " + (t.message ?: "probe error")
        } finally {
            runCatching { sock?.close() }
        }
    }

    /**
     * Boolean wrapper over tunnelProbeReason (patch 238) â€” true only when a
     * full HTTP 204 answer came back within the timeout.
     */
    fun tunnelProbe(socksPort: Int, timeoutMs: Int): Boolean =
        tunnelProbeReason(socksPort, timeoutMs) == null

    /**
     * Liveness only (patch 240): true when the tunnel carried ANY data â€”
     * a clean 204 or any HTTP answer (e.g. a 403 challenge from the health
     * endpoint). False only for real failures: timeouts, refusals, broken
     * handshakes, no answer.
     */
    fun tunnelAlive(socksPort: Int, timeoutMs: Int): Boolean {
        val r = tunnelProbeReason(socksPort, timeoutMs)
        return r == null || r.startsWith("endpoint challenged")
    }

    /** Exact SOCKS5 reply-read: blocks until buf is full or EOF. */
    private fun readFully(inp: java.io.InputStream, buf: ByteArray): Int {
        var off = 0
        while (off < buf.size) {
            val n = inp.read(buf, off, buf.size - off)
            if (n < 0) break
            off += n
        }
        return off
    }

    fun awaitSocksReady(bindPort: Int, timeoutMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        scanProgressPct = 5
        while (System.currentTimeMillis() < deadline) {
            if (process == null) { scanProgressPct = 0; return false }
            try {
                Socket().use { it.connect(InetSocketAddress("127.0.0.1", bindPort), 500) }
                scanProgressPct = 100
                return true
            } catch (_: Exception) {
                // fallback ramp only: when the core prints its own scan
                // lines, parseScanLine drives the bar with REAL events and
                // this timer must not fight it
                if (!logDrivenProgress) {
                    // core silent so far: honest slow ramp capped at 38 so
                    // it can never fake the tunnel stages (80+)
                    scanProgressPct = (scanProgressPct + 2).coerceAtLeast(3).coerceAtMost(38)
                    onProgress?.invoke(scanProgressPct)
                    onStage?.invoke(scanProgressPct, STAGE_PREPARE)
                }
                try {
                    Thread.sleep(500)
                } catch (_: InterruptedException) {
                    scanProgressPct = 0
                    return false
                }
            }
        }
        scanProgressPct = 0
        return false
    }

    /** Progress callback wired by the service; called from the poller thread. */
    var onProgress: ((Int) -> Unit)? = null

    /**
     * Stage callback wired by the service: (pct, stageKey). Fired only from
     * real core log events in parseScanLine, so the label always matches
     * what the bar shows.
     */
    var onStage: ((Int, String) -> Unit)? = null

    /** Last stage key reported by the core's own log (null before any). */
    @Volatile
    var lastStageKey: String? = null
        private set

    fun isRunning(): Boolean = process != null

    @Synchronized
    fun stop() {
        val p = process ?: return
        process = null
        onExited = null
        tunnelValidated = false
        warpReady = false
        psiphonReady = false
        psiphonDied = false
        logDrivenProgress = false
        runCatching { p.destroy() }
        Thread {
            runCatching {
                if (!p.waitFor(2, TimeUnit.SECONDS)) {
                    p.destroyForcibly()
                    p.waitFor(2, TimeUnit.SECONDS)
                }
            }
        }.apply { isDaemon = true }.start()
    }

    /**
     * A previous app process may have died without stopping the core; the
     * orphan keeps the SOCKS port busy and would silently serve the next
     * session. Same-uid processes are killable without root.
     */
    private fun killLeftovers() {
        runCatching {
            File("/proc").listFiles { f -> f.name.all { c -> c.isDigit() } }?.forEach { dir ->
                runCatching {
                    val cmd = File(dir, "cmdline").readText()
                    if (cmd.contains(LIB_NAME) || cmd.contains(PT_NAME)) {
                        android.os.Process.killProcess(dir.name.toInt())
                    }
                }
            }
        }
    }

    /**
     * patch 236: service-side logging into swift.log. The core only logs
     * its own view; decisions of the app layer (user disconnect, connect
     * requests, health-probe failures, network changes) were invisible,
     * which made incident reports (2026-11-17 dashboard bug) impossible to
     * close from the log file alone. Prefix "[service]" separates app-layer
     * lines from core lines; same Iran-time stamp format as appendLog.
     * Never throws â€” logging must not break the connection path.
     */
    fun serviceLog(line: String) {
        runCatching {
            val f = logFile ?: return
            if (f.length() > MAX_LOG_BYTES) f.delete()
            val stamp = IRAN_LOG_TIME.format(java.time.ZonedDateTime.now(IRAN_ZONE))
            f.appendText("[$stamp] [service] $line\n")
        }
    }

    private fun appendLog(file: File, line: String) {
        runCatching {
            if (file.length() > MAX_LOG_BYTES) file.delete()
            // patch 221: the core logs its own timestamps in UTC, which made
            // log reports confusing (a 18:58 log was actually 22:28 local).
            // Prefix every line with an Iran-time stamp in brackets; the
            // core's UTC stamp stays after it for exact comparison.
            // DateTimeFormatter is thread-safe â€” both drain threads call this.
            val stamp = IRAN_LOG_TIME.format(java.time.ZonedDateTime.now(IRAN_ZONE))
            file.appendText("[$stamp] $line\n")
            // patch 107: mirror every core line into logcat under the
            // KuvaSwift tag. Bug reports attach logcat_crash.txt, which never
            // contained the core's own output (swift.log lives in app-private
            // storage) â€” the 2026-12-28 second-tester report arrived without
            // swift.log and was unusable. Logcat line limit is ~4 KB, so cap
            // the mirrored line; the full text stays in swift.log.
            Log.i(TAG, line.take(3000))
        }
    }

    companion object {
        // "psiphon through the tunnel exit: 217.160.50.254, DE via FRA"
        private val PSIPHON_EXIT_RE = Regex(
            "psiphon through the tunnel exit: ([0-9a-fA-F:.]+), ([A-Z]{2}) via ([A-Z]{3})"
        )
        private const val TAG = "KuvaSwift"
        // patch 108: h3-first fallback memory (see start())
        private const val H3_PREFS = "kuva_h3_probe"
        private const val H3_DOWN_KEY = "h3_down_until"
        // patch 108b4: 45s was too generous â€” field data shows h3 validates
        // in 1-2s whenever it works at all (both 2026-12-28 field logs), so
        // 20s is plenty and cuts the dead-network connect penalty by 25s.
        private const val H3_PROBE_MS = 20_000L
        private const val H3_DOWN_MS = 12L * 60 * 60_000L
        // patch 221: Iran-time stamping for swift.log (see appendLog).
        private val IRAN_ZONE = java.time.ZoneId.of("Asia/Tehran")
        private val IRAN_LOG_TIME = java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")
        /** WARP's own connectivity-check endpoint, used by tunnelProbe. */
        private const val PROBE_HOST = "cp.cloudflare.com"
        private const val LIB_NAME = "libaether.so"
        private const val PT_NAME = "libpt.so"
        private const val DIR_NAME = "swift"
        private const val LOG_NAME = "swift.log"
        private const val MAX_LOG_BYTES = 512L * 1024

        // poisoned-gateway burst detection (patch 216): two tunnel ends in
        // five minutes = the cached edge is being killed mid-session
        private const val GATE_BURST_LIMIT = 2
        private const val GATE_BURST_WINDOW_MS = 5L * 60_000L

        // Swift progress stage keys (patch 122) â€” resolved to localized
        // strings in the UI (fa + en); the manager never hardcodes user text
        const val STAGE_PREPARE = "prepare"
        const val STAGE_IDENTITY = "identity"
        const val STAGE_CHECK_CACHED = "check_cached"
        const val STAGE_SAVED_CONFIRMED = "saved_confirmed"
        const val STAGE_FINDING_SERVER = "finding_server"
        const val STAGE_SELECTING = "selecting"
        const val STAGE_TUNNEL = "tunnel"
        const val STAGE_TESTING = "testing"
        const val STAGE_FINAL = "final"
    }
}

