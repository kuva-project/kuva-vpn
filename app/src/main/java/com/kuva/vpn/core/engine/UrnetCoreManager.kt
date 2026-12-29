package com.kuva.vpn.core.engine

import android.content.Context
import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.os.ParcelFileDescriptor
import android.os.Build
import android.util.Log
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * patch 375: the third engine — URnetwork, the same child-process pattern as
 * SwiftCoreManager. The core (built from urnet/ with Go, one binary per ABI)
 * runs as a child process serving a local SOCKS5 server; the VPN service
 * points Tun2Socks at that port. No JNI, no clash with the gomobile Xray AAR,
 * and a Go panic ends the core process, never the app.
 *
 * The app talks to the core ONLY through lines starting with "[ur] ":
 *   [ur] account <name>     — the instant account was opened (-create)
 *   [ur] seed <phrase>      — the account's recovery phrase (the only way back)
 *   [ur] listening <addr>   — the SOCKS5 server is up (a session began)
 *   [ur] ev {json}          — events (stage changes; more riders later)
 *   [ur] error <text>       — a failure the surface must know about
 *
 * The core binary is found in ONE of two places, in this order:
 *   1. nativeLibraryDir/libkuvaurnet.so  — bundled in the APK's jniLibs (the
 *      same ELF-executable-in-jniLibs trick libaether.so uses; exec from
 *      app data dirs is blocked for targetSdk 29+, so a bundled core must
 *      ride jniLibs to be runnable)
 *   2. filesDir/urnet/libkuvaurnet-<abi> — a side-loaded copy (works only on
 *      devices that still allow data-dir exec; kept for flexibility)
 */
@Singleton
class UrnetCoreManager @Inject constructor() {

    companion object {
        private const val TAG = "UrnetCore"

    /** patch 116: cap-aware append to filesDir/urnet/urnet.log (log viewer + bug report). */
    /** patch 117: true = keep the line. Drops traffic stats, verbose
      * resolver glog, and consecutive duplicates (glog prints every
      * line twice: stdout + its own file). */
    private var urLastLine: String? = null
    private fun urLogFilter(line: String): Boolean {
        if (line.contains("\"t\":\"stats\"")) return false
        if (line.contains("net_http_doh_observation")) return false
        // patch 126A: glog-format lines (sdk.go:NNN) = library debug,
        // emitted even by the startup account check - never log them.
        if (line.contains(".go:")) return false
        // patch 121: glog-format lines (any sdk.go:NNN style) = library
        // debug output, emitted even by the startup account check.
        if (line.contains(".go:")) return false
        // patch 130: quic-go buffer warning + raw locs JSON
        if (line.contains("receive buffer size")) return false
        if (line.startsWith("[ur] locs")) return false
        if (line.contains("[family]dial")) return false
        if (line == urLastLine) return false
        urLastLine = line
        return true
    }

    private fun appendUrLog(context: android.content.Context, line: String) {
        // patch 130: filter EVERY writer here, not just the stream mirror
        if (!urLogFilter(line)) return
        runCatching {
            val dir = java.io.File(context.filesDir, "urnet")
            if (!dir.exists()) dir.mkdirs()
            val f = java.io.File(dir, "urnet.log")
            if (f.length() > 512L * 1024) {
                val keep = f.readLines().takeLast(2000)
                f.writeText(keep.joinToString("\n") + "\n")
            }
            val ts = java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())
            f.appendText(ts + " " + line + "\n")
        }
    }

        private const val DIR_NAME = "urnet"
        private const val ACCOUNT_REL = "account/jwt"
    }

    /** patch 118: wipe the urnet log (app/service teardown). */
    fun clearLog(context: android.content.Context) {
        runCatching {
            java.io.File(java.io.File(context.filesDir, "urnet"), "urnet.log").delete()
        }
        urLastLine = null
    }

    @Volatile
    private var process: Process? = null

    // true while the app itself asked for the stop — the exit of a core we
    // stopped must not surface as an error to the user
    @Volatile
    private var stoppedByUs = false

    /** True once the current core process reported its SOCKS server up. */
    @Volatile
    var listening: Boolean = false
        private set

    /** The last "[ur] error" the core printed, for the surface's error state. */
    @Volatile
    var lastError: String? = null
        private set

    /** Fired when the core reports its SOCKS server is up. */
    @Volatile
    var onListening: (() -> Unit)? = null

    /** Fired when a running session's core dies on its own (not stopped by us). */
    @Volatile
    var onExited: (() -> Unit)? = null

    // ---- patch 382: live provider dots ----
    /** Providers currently connected (routing-eligible). */
    @Volatile
    var provConnected: Int = 0
        private set

    /** Providers the window is currently trying to reach (>= connected). */
    @Volatile
    var provTotal: Int = 0

    /** patch 393: providers mid-quality-check («N در حال بررسی»). */
    var provEvaluating: Int = 0

    /**
     * patch 395: 1Hz cumulative traffic counters from the core (stats
     * event) — the speed cards diff these; Tun2Socks has no counter on the
     * direct IoLoop path.
     */
    @Volatile var upBytes: Long = 0
        private set
    @Volatile var downBytes: Long = 0
        private set

    /** Fired on every provider connect/disconnect change. */
    @Volatile
    var onProvChanged: (() -> Unit)? = null

    /** The core's latest lifecycle stage (register/registered/connect). */
    @Volatile
    var coreStage: String? = null

    /**
     * patch 391: the core's own tunnel addresses, from the tunaddr event —
     * the TUN the app builds uses THESE, not fixed literals; null until the
     * core reports them (and after stop()).
     */
    data class UrTunAddr(
        val v4: String,
        val v6: String,
        val p6: Int,
        val dns4: List<String>,
        val dns6: List<String>,
        val mtu: Int,
    )

    @Volatile
    var tunAddr: UrTunAddr? = null
        private set

    /** The unix socket the app hands the VPN's descriptor through. */
    private fun tunSockFile(context: Context): File =
        File(File(File(context.filesDir, DIR_NAME), "run"), "tun.sock")

    /** Blocks until the core reports its tunnel addresses, or timeout. */
    fun awaitTunAddr(timeoutMs: Long): UrTunAddr? {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            tunAddr?.let { return it }
            if (process == null) return null
            Thread.sleep(100)
        }
        return tunAddr
    }

    /**
     * Hands the VPN's TUN descriptor to the core over its unix socket (one
     * SCM_RIGHTS message, one byte, and the core's one byte back says the
     * packet loop runs). Retried briefly: the socket appears a moment after
     * the tunaddr event.
     */
    fun handTun(context: Context, fd: ParcelFileDescriptor): Boolean {
        val path = tunSockFile(context)
        repeat(20) {
            val ok = runCatching {
                LocalSocket().use { s ->
                    s.connect(LocalSocketAddress(path.absolutePath, LocalSocketAddress.Namespace.FILESYSTEM))
                    s.soTimeout = 10_000
                    s.setFileDescriptorsForSend(arrayOf(fd.fileDescriptor))
                    s.outputStream.write(1)
                    s.outputStream.flush()
                    s.inputStream.read() == 1
                }
            }.getOrDefault(false)
            if (ok) return true
            if (process == null) return false
            Thread.sleep(250)
        }
        return false
    }

    // ABI → the file name urnet/build.ps1 produces
    private fun downloadedName(): String? = when (Build.SUPPORTED_ABIS.firstOrNull()) {
        "arm64-v8a" -> "libkuvaurnet-arm64-v8a"
        "armeabi-v7a" -> "libkuvaurnet-armeabi-v7a"
        "x86_64" -> "libkuvaurnet-x86_64"
        else -> null
    }

    /**
     * The runnable core binary for this device: the bundled jniLibs copy
     * first, then a side-loaded copy under filesDir/urnet. Null = no core
     * on this ABI yet.
     */
    fun coreFile(context: Context): File? {
        // 1. bundled (libkuvaurnet.so — jniLibs extracts it into nativeLibraryDir)
        val native = context.applicationInfo.nativeLibraryDir
        if (native != null) {
            val f = File(native, "libkuvaurnet.so")
            if (f.exists() && f.canExecute()) return f
        }
        // 2. side-loaded
        val name = downloadedName() ?: return null
        val f = File(File(context.filesDir, DIR_NAME), name)
        return if (f.exists() && f.canExecute()) f else null
    }

    fun isAvailable(context: Context): Boolean = coreFile(context) != null

    /** The account token file the core reads and only -create/-restore write.
     *  patch 375-b: the parent folder is created here — the core writes the
     *  token with os.WriteFile, which fails on a missing parent dir
     *  ("account/jwt: no such file or directory" was exactly that). */
    fun accountFile(context: Context): File {
        val f = File(File(context.filesDir, DIR_NAME), ACCOUNT_REL)
        f.parentFile?.mkdirs()
        return f
    }

    fun hasAccount(context: Context): Boolean = accountFile(context).length() > 0

    /** Device name shown in the UR account for this phone's core. */
    fun deviceDesc(): String = "KUVAVpn"

    /**
     * Opens the instant anonymous account (runs -create). Only call after the
     * user accepted URnetwork's terms on screen — Terms:true is the recorded
     * acceptance. The core writes the account token itself; the recovery
     * phrase comes back here for the caller to persist (it is the only way
     * back to the account). Returns account name to seed phrase, or null
     * (failure text in [lastError]).
     */
    fun createAccount(context: Context): Pair<String, String>? {
        val bin = coreFile(context) ?: run {
            lastError = "core binary missing"
            return null
        }
        val state = File(File(context.filesDir, DIR_NAME), "onboarding").apply { mkdirs() }
        val args = listOf(
            bin.absolutePath,
            "-state", state.absolutePath,
            "-account", accountFile(context).absolutePath,
            "-create",
        )
        var name: String? = null
        var seed: String? = null
        var err: String? = null
        try {
            val p = ProcessBuilder(args).redirectErrorStream(true).start()
            BufferedReader(InputStreamReader(p.inputStream)).forEachLine { line ->
                // patch 115: mirror every core line to logcat (bug reports) and CoreLogStore (log viewer)
                    android.util.Log.i("KuvaUrnet", line)
                    appendUrLog(context, line)
                if (!line.startsWith("[ur] ")) return@forEachLine
                val body = line.removePrefix("[ur] ")
                when {
                    body.startsWith("account ") -> name = body.removePrefix("account ").trim()
                    body.startsWith("seed ") -> seed = body.removePrefix("seed ").trim()
                    body.startsWith("error ") -> err = body.removePrefix("error ").trim()
                }
            }
            if (!p.waitFor(120, TimeUnit.SECONDS)) {
                p.destroyForcibly()
                lastError = "account creation timed out"
                return null
            }
        } catch (e: Exception) {
            lastError = e.message ?: "account creation failed"
            return null
        }
        if (hasAccount(context) && name != null) return Pair(name!!, seed ?: "")
        lastError = err ?: "account creation failed"
        return null
    }

    // ---- patch 377: exit-country selection -------------------------------
    /** One provider country the UR network currently offers. */
    data class UrCountry(val cc: String, val name: String, val loc: String, val n: Int)

    private fun countriesCacheFile(context: Context): File =
        File(File(context.filesDir, DIR_NAME), "countries.json")

    /** Countries parsed from the on-disk cache; null when never fetched. */
    fun cachedCountries(context: Context): List<UrCountry>? = try {
        val f = countriesCacheFile(context)
        if (!f.exists()) null else parseCountries(f.readText())
    } catch (_: Exception) { null }

    /** Runs the core's -locations job (a plain API call, no device needed)
     *  and caches the answer on disk; null on failure (offline / no account). */
    fun listCountries(context: Context): List<UrCountry>? {
        val bin = coreFile(context) ?: return null
        if (!hasAccount(context)) return null
        val state = File(File(context.filesDir, DIR_NAME), "run").apply { mkdirs() }
        return try {
            val p = ProcessBuilder(listOf(
                bin.absolutePath,
                "-state", state.absolutePath,
                "-account", accountFile(context).absolutePath,
                "-locations",
            )).redirectErrorStream(true).start()
            var json: String? = null
            BufferedReader(InputStreamReader(p.inputStream)).forEachLine { line ->
                // patch 115: mirror every core line to logcat (bug reports) and CoreLogStore (log viewer)
                    android.util.Log.i("KuvaUrnet", line)
                    appendUrLog(context, line)
                if (line.startsWith("[ur] locs ")) json = line.removePrefix("[ur] locs ").trim()
            }
            if (!p.waitFor(60, TimeUnit.SECONDS)) { p.destroyForcibly(); return null }
            val text = json ?: return null
            countriesCacheFile(context).writeText(text)
            parseCountries(text)
        } catch (_: Exception) { null }
    }

    private fun parseCountries(text: String): List<UrCountry>? = try {
        val arr = org.json.JSONObject(text).optJSONArray("countries") ?: return null
        val out = mutableListOf<UrCountry>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(UrCountry(
                cc = o.optString("cc"),
                name = o.optString("name"),
                loc = o.optString("loc"),
                n = o.optInt("n"),
            ))
        }
        if (out.isEmpty()) null else out
    } catch (_: Exception) { null }

    /** The -location JSON for a picked country, read from the cache. */
    fun locationForCountry(context: Context, cc: String): String? =
        cachedCountries(context)?.firstOrNull { it.cc == cc }?.loc

    /** Starts the device job serving a local SOCKS5 server on socksPort.
     *  patch 377: locationJson (a ConnectLocation JSON from the countries
     *  cache) pins the exit; null/blank = the core's best-available. */
    fun start(context: Context, socksPort: Int, locationJson: String? = null): Boolean {
        if (process != null) return true
        val bin = coreFile(context) ?: run {
            lastError = "core binary missing"
            return false
        }
        if (!hasAccount(context)) {
            lastError = "no ur account"
            return false
        }
        stoppedByUs = false
        listening = false
        lastError = null
        provConnected = 0
        provTotal = 0
        coreStage = null
        val state = File(File(context.filesDir, DIR_NAME), "run").apply { mkdirs() }
        val args = mutableListOf(
            bin.absolutePath,
            "-state", state.absolutePath,
            "-account", accountFile(context).absolutePath,
            "-run",
            "-socks", "127.0.0.1:$socksPort",
            "-tun-sock", tunSockFile(context).absolutePath,
            "-desc", deviceDesc(),
        )
        if (!locationJson.isNullOrBlank()) args.addAll(listOf("-location", locationJson))
        return try {
            val p = ProcessBuilder(args).redirectErrorStream(true).start()
            process = p
            Thread {
                try {
                    BufferedReader(InputStreamReader(p.inputStream)).forEachLine { line ->
                        // patch 115: mirror every core line to logcat (bug reports) and CoreLogStore (log viewer)
                            android.util.Log.i("KuvaUrnet", line)
                            appendUrLog(context, line)
                appendUrLog(context, line)
                        if (!line.startsWith("[ur] ")) return@forEachLine
                        val body = line.removePrefix("[ur] ")
                        when {
                            body.startsWith("listening") -> {
                                listening = true
                                onListening?.invoke()
                            }
                            body.startsWith("error ") ->
                                lastError = body.removePrefix("error ").trim()
                            body.startsWith("ev ") -> {
                                // patch 382: {"prov":N,"total":M} — the live
                                // provider counts behind the dashboard dots
                                try {
                                    val o = org.json.JSONObject(body.removePrefix("ev ").trim())
                                    o.optString("s").takeIf { it.isNotBlank() }?.let { coreStage = it }
                                    provConnected = o.optInt("prov", provConnected)
                                    provTotal = maxOf(provTotal, o.optInt("total", provTotal))
                                    provEvaluating = o.optInt("eval", provEvaluating)
                                    // patch 395: traffic counters
                                    if (o.optString("t") == "stats") {
                                        upBytes = o.optLong("up", upBytes)
                                        downBytes = o.optLong("down", downBytes)
                                    }
                                    // patch 391: the core's tunnel addresses
                                    if (o.optString("t") == "tunaddr") {
                                        tunAddr = UrTunAddr(
                                            v4 = o.optString("v4"),
                                            v6 = o.optString("v6"),
                                            p6 = o.optInt("p6", 64),
                                            dns4 = o.optString("dns4").split(',').filter { it.isNotBlank() },
                                            dns6 = o.optString("dns6").split(',').filter { it.isNotBlank() },
                                            mtu = o.optInt("mtu", 1280),
                                        )
                                    }
                                    onProvChanged?.invoke()
                                } catch (_: Exception) { }
                            }
                        }
                    }
                } catch (_: Exception) {
                }
                // the reader ends only when the core dies
                process = null
                listening = false
                if (!stoppedByUs) onExited?.invoke()
            }.apply { isDaemon = true }.start()
            Log.i(TAG, "ur core started on :$socksPort")
            true
        } catch (e: Exception) {
            lastError = e.message ?: "ur core failed to start"
            process = null
            false
        }
    }

    /** Blocks until the core reports listening, the core dies, or timeout. */
    fun awaitListening(timeoutMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (listening) return true
            if (process == null) return false
            Thread.sleep(100)
        }
        return listening
    }

    /** Stops the core process; its exit will NOT surface as an error. */
    fun stop() {
        stoppedByUs = true
        runCatching { process?.destroy() }
        process = null
        listening = false
        provConnected = 0
        provTotal = 0
        provEvaluating = 0
        upBytes = 0
        downBytes = 0
        coreStage = null
        tunAddr = null
    }
}
