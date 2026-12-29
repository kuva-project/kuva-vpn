@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.kuva.vpn.ui.dashboard

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.TextButton
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kuva.vpn.R
import com.kuva.vpn.ui.common.CountryFlag
import com.kuva.vpn.ui.navigation.LocalNavController
import com.kuva.vpn.domain.model.ConnectionState
import com.kuva.vpn.util.Formatters
import com.kuva.vpn.ui.theme.Gold
import com.kuva.vpn.ui.theme.GoldLight
import com.kuva.vpn.ui.theme.StatusGray
import com.kuva.vpn.ui.theme.ForestGreen
import com.kuva.vpn.ui.theme.ForestGreenDeep
import com.kuva.vpn.ui.theme.ForestGreenSoft
import com.kuva.vpn.ui.theme.StatusGreen
import com.kuva.vpn.ui.theme.StatusOrange
import com.kuva.vpn.ui.theme.StatusRed
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.material.icons.filled.Warning
import androidx.compose.foundation.BorderStroke

// bright neon blue for the engine-switch active state — shared theme token
private val NeonSwitchBlue = com.kuva.vpn.ui.theme.AccentBlue

/**
 * Main dashboard, modeled on the reference screenshots: centered power button,
 * status pill, live stat cards, active-config info card.
 */
@Composable
fun DashboardScreen(
    onToggleLanguage: () -> Unit = {},
    isFa: Boolean = false,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val exitIp by viewModel.exitIp.collectAsStateWithLifecycle()
    val directExitIp by viewModel.directExitIp.collectAsStateWithLifecycle()
    val selected by viewModel.selectedProfile.collectAsStateWithLifecycle()
    val swiftPsiphon by viewModel.swiftPsiphon.collectAsStateWithLifecycle()
    val swiftPsiphonCountry by viewModel.swiftPsiphonCountry.collectAsStateWithLifecycle()
    val swiftPsiphonMode by viewModel.swiftPsiphonMode.collectAsStateWithLifecycle()
    // patch 096: gool exit country (Server Location)
    val goolCountry by viewModel.goolCountry.collectAsStateWithLifecycle()
    // patch 357: swift transport (masque / wireguard / gool)
    val swiftTransport by viewModel.swiftTransport.collectAsStateWithLifecycle()

    // back on the dashboard opens the exit popup: Exit / Keep in background / Cancel
    var showExitDialog by remember { mutableStateOf(false) }
    // patch 375: URnetwork onboarding — terms dialog + account creation
    var showUrTerms by remember { mutableStateOf(false) }
    var urCreating by remember { mutableStateOf(false) }
    var urCreateFailed by remember { mutableStateOf(false) }
    var showPsiphonCountrySheet by remember { mutableStateOf(false) }
    var showGoolCountrySheet by remember { mutableStateOf(false) }
    // patch 377: UR exit-country sheet (URnetwork engine card row)
    val urCountries by viewModel.urnetCountries.collectAsStateWithLifecycle()
    val urCountryPicked by viewModel.urnetCountry.collectAsStateWithLifecycle()
    var showUrCountrySheet by remember { mutableStateOf(false) }
    // patch 101: battery exemption auto-prompt. MIUI auto-reverts manual
    // "No restrictions" back to Battery saver on every VPN connect (user
    // report 2026-12-27), which kills the service in Doze -> reconnect
    // loop -> the exact "high battery drain" complaints. The official
    // REQUEST_IGNORE_BATTERY_OPTIMIZATIONS dialog grants a system-level
    // exemption that MIUI does NOT auto-revert, so prompt for it once per
    // app open when the exemption is missing.
    val ctx101 = androidx.compose.ui.platform.LocalContext.current
    val isFa101 = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "fa"
    var showBatteryPrompt by remember { mutableStateOf(false) }
    // patch 101v3: show the exemption prompt ONCE per install. MIUI keeps
    // reverting the exemption flag on every connect, so keying the prompt on
    // isIgnoringBatteryOptimizations made it re-appear on every app open —
    // infuriating (user report 2026-12-27). A persisted SharedPreferences
    // flag turns it into a one-shot onboarding nudge; the manual path stays
    // in Settings for anyone who wants it later.
    var showMiuiStep by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val prefs = ctx101.getSharedPreferences("kuva_battery_101", android.content.Context.MODE_PRIVATE)
        val pm = ctx101.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
        if (!prefs.getBoolean("prompt_done", false) &&
            !pm.isIgnoringBatteryOptimizations(ctx101.packageName)) {
            kotlinx.coroutines.delay(2500)   // let the dashboard settle first
            showBatteryPrompt = true
        }
    }
    // patch 101v2: Xiaomi second step — PowerKeeper keeps its OWN per-app
    // battery mode and auto-reverts "No restrictions" on every VPN connect
    // even with the system exemption granted. Deep-link straight into
    // PowerKeeper's per-app battery screen so the user can set it in one tap.
    if (showMiuiStep) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showMiuiStep = false },
            title = { Text(if (isFa101) "\u062a\u0646\u0637\u06cc\u0645 \u0628\u0627\u062a\u0631\u06cc MIUI" else "MIUI battery setting") },
            text = { Text(if (isFa101)
                "\u0631\u0648\u06cc \u06af\u0648\u0634\u06cc\u200c\u0647\u0627\u06cc \u0634\u06cc\u0627\u0626\u0648\u0645\u06cc\u060c \u0645\u062f\u06cc\u0631 \u0628\u0627\u062a\u0631\u06cc MIUI \u062c\u062f\u0627 \u0627\u0632 \u0627\u0633\u062a\u062b\u0646\u0627\u06cc \u0633\u06cc\u0633\u062a\u0645\u060c \u062a\u0646\u0638\u06cc\u0645 \u062e\u0648\u062f\u0634 \u0631\u0627 \u062f\u0627\u0631\u062f. \u062f\u0631 \u0635\u0641\u062d\u0647\u0650 \u0628\u0627\u0632\u0634\u062f\u0647\u060c \u06af\u0632\u06cc\u0646\u0647\u0650 \u00ab\u0628\u062f\u0648\u0646 \u0645\u062d\u062f\u0648\u062f\u06cc\u062a\u00bb \u0631\u0627 \u0627\u0646\u062a\u062e\u0627\u0628 \u06a9\u0646\u06cc\u062f."
                else
                "On Xiaomi, MIUI's own battery manager ignores the system exemption. In the screen that opens, pick \u201cNo restrictions\u201d for KUVA.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    showMiuiStep = false
                    val pk = runCatching {
                        ctx101.startActivity(
                            android.content.Intent().setComponent(
                                android.content.ComponentName(
                                    "com.miui.powerkeeper",
                                    "com.miui.powerkeeper.ui.HiddenAppsConfigActivity",
                                )
                            ).putExtra("package_name", ctx101.packageName)
                             .putExtra("package_label", "KUVA")
                             .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                    if (pk.isFailure) {
                        // fallback: the app's system details page (battery section)
                        runCatching {
                            ctx101.startActivity(
                                android.content.Intent(
                                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    android.net.Uri.parse("package:" + ctx101.packageName),
                                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                }) { Text(if (isFa101) "\u0628\u0627\u0632 \u06a9\u0646" else "Open") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showMiuiStep = false }) {
                    Text(if (isFa101) "\u0628\u0639\u062f\u0627\u064b" else "Later") }
            },
        )
    }
    if (showBatteryPrompt) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showBatteryPrompt = false },
            title = { Text(if (isFa101) "\u0628\u0647\u06cc\u0646\u0647\u200c\u0633\u0627\u0632\u06cc \u0628\u0627\u062a\u0631\u06cc" else "Battery optimization") },
            text = { Text(if (isFa101)
                "\u0628\u0631\u0627\u06cc \u062c\u0644\u0648\u06af\u06cc\u0631\u06cc \u0627\u0632 \u0642\u0637\u0639\u200c\u0648\u0648\u0635\u0644 \u0627\u062a\u0635\u0627\u0644 \u0648 \u0645\u0635\u0631\u0641 \u0627\u0636\u0627\u0641\u0647\u200c\u06cc \u0628\u0627\u062a\u0631\u06cc\u060c \u0627\u062c\u0627\u0632\u0647\u0650 \u0627\u062c\u0631\u0627\u06cc \u0628\u062f\u0648\u0646 \u0645\u062d\u062f\u0648\u062f\u06cc\u062a \u0631\u0627 \u0628\u062f\u0647\u06cc\u062f."
                else
                "Allow KUVA to run unrestricted so Android does not kill the VPN in the background. This prevents reconnect loops and the extra battery drain they cause.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    showBatteryPrompt = false
                    ctx101.getSharedPreferences("kuva_battery_101", android.content.Context.MODE_PRIVATE)
                        .edit().putBoolean("prompt_done", true).apply()
                    // patch 101v2: on Xiaomi the PowerKeeper layer ignores the
                    // system exemption and auto-reverts on every connect, so
                    // chain the direct PowerKeeper screen right after Allow
                    if (android.os.Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true))
                        showMiuiStep = true
                    runCatching {
                        ctx101.startActivity(
                            android.content.Intent(
                                android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                android.net.Uri.parse("package:" + ctx101.packageName),
                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }) { Text(if (isFa101) "\u0627\u062c\u0627\u0632\u0647 \u0628\u062f\u0647" else "Allow") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = {
                    showBatteryPrompt = false
                    ctx101.getSharedPreferences("kuva_battery_101", android.content.Context.MODE_PRIVATE)
                        .edit().putBoolean("prompt_done", true).apply()
                }) {
                    Text(if (isFa101) "\u0628\u0639\u062f\u0627\u064b" else "Later") }
            },
        )
    }

    // patch 382: live provider dots
    val provTick by viewModel.provTick.collectAsStateWithLifecycle()
    // 377-a: engineMode is declared further down — read the flow directly
    LaunchedEffect(viewModel.engineMode.value) {
        if (viewModel.engineMode.value == "urnet") viewModel.loadUrnetCountries()
    }

    // compact header status: while the big power button has scrolled out of
    // view (>80% of its height hidden), the header shows a small colored dot
    // + state text under "KUVA VPN"; when the button is visible, nothing is
    // shown (user request 2026-11-15)
    val dashScrollState = rememberScrollState()
    var powerButtonHeightPx by remember { mutableStateOf(0) }
    // patch 255: before the first onSizeChanged the height is still 0, so
    // `0 < 0` was false and the header status chip appeared on frame one,
    // then collapsed a moment later — the whole layout jumped up/down.
    // Treat "not yet measured" as "visible" so the chip starts hidden.
    val powerButtonVisible = powerButtonHeightPx == 0 ||
        dashScrollState.value < (powerButtonHeightPx * 0.8f).toInt()
    val headerStateColor = when (state) {
        is ConnectionState.Connected -> StatusGreen
        is ConnectionState.Connecting -> StatusOrange
        is ConnectionState.SwiftConnecting -> StatusOrange
        is ConnectionState.Error -> StatusRed
        else -> StatusGray
    }
    val headerStateText = stringResource(
        when (state) {
            is ConnectionState.Connected -> R.string.state_connected
            is ConnectionState.Connecting -> R.string.state_connecting
            // patch 402: UR's provider search is NOT swift scanning
            is ConnectionState.SwiftConnecting ->
                if (viewModel.engineMode.value == "urnet") R.string.state_connecting
                else R.string.state_swift_scanning
            is ConnectionState.Disconnecting -> R.string.state_disconnecting
            is ConnectionState.Error -> R.string.state_error
            else -> R.string.state_disconnected
        }
    )

    val exitContext = androidx.compose.ui.platform.LocalContext.current

    // update banner: KuvaApplication checks GitHub once per app start;
    // while a newer release exists (not yet installed) the banner stays
    // visible — tapping it opens the Play Store page (patch 283)
    val appUpdateLatest by (exitContext.applicationContext as com.kuva.vpn.KuvaApplication)
        .latestVersion.collectAsState()
    androidx.activity.compose.BackHandler { showExitDialog = true }

    if (showPsiphonCountrySheet) {
        androidx.compose.material3.ModalBottomSheet(onDismissRequest = { showPsiphonCountrySheet = false }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 8.dp)
            ) {
                Text(
                    stringResource(R.string.swift_psiphon_country),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))
                // fixed-height scrollable country box: the bottom sheet is
                // otherwise clipped to the screen and the 28-row list got
                // cut off around "IE"; this box scrolls to the very top and
                // the very bottom of the list
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                listOf("", "AT", "AU", "BE", "CA", "CH", "CZ", "DE", "DK", "ES", "FI", "FR", "GB", "ID", "IE", "IN", "IT", "JP", "KR", "LT", "NL", "NO", "PL", "RO", "RS", "SE", "SG", "US").forEach { cc ->
                    // 380: the SAME gold pick style as the UR sheet — gold
                    // text + gold radio dot on the selected row (blue ✓ gone)
                    SheetRow(
                        selected = swiftPsiphonCountry == cc,
                        label = psiphonCountryName(cc, isFa),
                        leading = if (cc.isBlank()) "\uD83C\uDF0D" else flagOf(cc),
                        gold = Gold,
                    ) {
                        viewModel.setSwiftPsiphonCountryWithRestart(cc)
                        showPsiphonCountrySheet = false
                    }
                }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    // patch 096: gool exit-country sheet (Server Location) — same sheet
    // language as the psiphon country sheet: SheetRow + flagOf() emoji
    if (showGoolCountrySheet) {
        androidx.compose.material3.ModalBottomSheet(onDismissRequest = { showGoolCountrySheet = false }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 8.dp)
            ) {
                Text(
                    stringResource(R.string.swift_gool_location),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))
                // the core's NAT64 pool is exactly NL GB FI US (aether docs)
                listOf("", "GB", "NL", "FI", "US").forEach { cc ->
                    SheetRow(
                        selected = goolCountry == cc,
                        label = psiphonCountryName(cc, isFa),
                        leading = if (cc.isBlank()) "\uD83C\uDF0D" else flagOf(cc),
                        gold = Gold,
                    ) {
                        viewModel.setGoolCountryWithRestart(cc)
                        showGoolCountrySheet = false
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
    if (showUrCountrySheet) {
        androidx.compose.material3.ModalBottomSheet(onDismissRequest = { showUrCountrySheet = false }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 8.dp)
            ) {
                Text(
                    stringResource(R.string.ur_exit_country),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    // "auto" row first = the core's best available
                    SheetRow(
                        selected = urCountryPicked.isBlank(),
                        label = stringResource(R.string.ur_country_auto),
                        leading = "\uD83C\uDF0D",
                        gold = Gold,
                    ) {
                        viewModel.setUrnetCountryWithRestart("")
                        showUrCountrySheet = false
                    }
                    val list = urCountries
                    if (list == null && urCountryPicked.isNotBlank()) {
                        Text(
                            stringResource(R.string.ur_countries_need_connect),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.55f),
                        )
                    } else if (list != null) {
                        list.forEach { c ->
                            SheetRow(
                                selected = urCountryPicked == c.cc,
                                label = urCountryName(c.name, c.cc, isFa),
                                leading = flagOf(c.cc),
                                gold = Gold,
                            ) {
                                viewModel.setUrnetCountryWithRestart(c.cc)
                                showUrCountrySheet = false
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (showExitDialog) {
        // ---- 3D embossed exit dialog (user request) ----
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showExitDialog = false },
            containerColor = Color(0xFF17141F),
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.exit_title)) },
            text = { Text(stringResource(R.string.exit_question)) },
            confirmButton = {},
            dismissButton = {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // 1) KEEP IN BACKGROUND — green, full width, on top
                    Box(modifier = Modifier.fillMaxWidth()) {
                        androidx.compose.material3.Button(
                            onClick = {
                                showExitDialog = false
                                // keep the app running: move the task to the background
                                (exitContext as? android.app.Activity)?.moveTaskToBack(true)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(6.dp, RoundedCornerShape(16.dp))
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color(0xFF2E7D46), Color(0xFF164227))
                                    )
                                ),
                            shape = RoundedCornerShape(16.dp),
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = Color.Transparent,
                                contentColor = Color.White,
                            ),
                        ) {
                            Text(
                                stringResource(R.string.exit_background),
                                color = Color(0xFF39FF14),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    // 2) EXIT — red, right button, below keep-in-background
                    // 3) CANCEL — orange, left button, same row as exit
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            androidx.compose.material3.Button(
                                onClick = {
                                    showExitDialog = false
                                    // stop the tunnel if running, then close the app task
                                    viewModel.requestDisconnect()
                                    (exitContext as? android.app.Activity)?.finishAffinity()
                                    // fully end the process: a fresh process re-runs
                                    // Application.onCreate, which resets the engine to Xray
                                    android.os.Process.killProcess(android.os.Process.myPid())
                                    kotlin.system.exitProcess(0)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .shadow(6.dp, RoundedCornerShape(16.dp))
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color(0xFF8F1D1D), Color(0xFF4D0F0F))
                                        )
                                    ),
                                shape = RoundedCornerShape(16.dp),
                                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                    containerColor = Color.Transparent,
                                    contentColor = Color.White,
                                ),
                            ) {
                                Text(
                                    stringResource(R.string.exit_exit),
                                    color = StatusRed,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            androidx.compose.material3.Button(
                                onClick = { showExitDialog = false },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .shadow(6.dp, RoundedCornerShape(16.dp))
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color(0xFFB96A00), Color(0xFF6E4000))
                                        )
                                    ),
                                shape = RoundedCornerShape(16.dp),
                                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                    containerColor = Color.Transparent,
                                    contentColor = Color.White,
                                ),
                            ) {
                                Text(
                                    stringResource(R.string.cancel),
                                    color = Color(0xFFFFC800),
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            },
        )
    }

    // pinned header (logo + name + language + status) never scrolls away
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        // ---------- fixed header ----------
        // layout locked to LTR so the header never mirrors when the app
        // language switches to Persian — identical arrangement in fa/en
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.logo_main),
                contentDescription = null,
                modifier = Modifier.size(88.dp),
                contentScale = ContentScale.Fit,
            )
            Spacer(Modifier.size(2.dp))
            Column {
                Text(
                    "KUVA VPN",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    // patch 343: logo lock — stays default-gold in every theme
                    color = com.kuva.vpn.ui.theme.LogoGold,
                )
                // status chip: appears only while the power button is scrolled
                // away — colored dot + state text, same palette as the button
                androidx.compose.animation.AnimatedVisibility(visible = !powerButtonVisible) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(headerStateColor)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            headerStateText,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = headerStateColor,
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            // StatusPill removed from the header: the connected/disconnected
            // state was suspected of shifting the language icon size; the
            // state text still lives under the power button
            // language toggle sticker (fa <-> en) — user-designed icon.
            // plain clickable Box: IconButton clips its content to the touch
            // target and was eating the squircle corners + shrinking the
            // artwork; here the PNG renders 1:1, identical in fa/en
            Box(
                modifier = Modifier
                    .size(56.dp)                       // touch target
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,             // no ripple clipping over the artwork
                        onClick = onToggleLanguage,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(if (isFa) R.drawable.ic_lang_fa else R.drawable.ic_lang_en),
                    contentDescription = if (isFa) "فارسی" else "English",
                    modifier = Modifier.size(48.dp),   // visual size: between the two old looks
                )
            }
        }
        }  // end LTR header provider

        // update-available banner: visible until the app is updated.
        // patch 289: tap starts an in-app APK download for non-Play
        // installs (system installer dialog at the end); Play installs
        // still go to the Play Store page; any failure falls back to the
        // GitHub releases page. Taps are ignored while a download runs.
        // patch 113: progress is the updater's own StateFlow - survives
        // language/theme recreation (remember{} was wiped on recreate,
        // which lost the running download).
        val updateProgress by com.kuva.vpn.core.update.GitHubUpdater.updateProgress.collectAsState()
        androidx.compose.animation.AnimatedVisibility(visible = appUpdateLatest != null) {
            UpdateBanner(
                progress = updateProgress,
                onOpenPlay = {
                    if (updateProgress == null) {
                        com.kuva.vpn.core.update.GitHubUpdater.startBannerUpdate(
                            exitContext,
                            com.kuva.vpn.BuildConfig.VERSION_NAME,
                            onProgress = { },
                            onDone = { },
                        )
                    }
                },
            )
        }

        Spacer(Modifier.height(12.dp))

        // ---------- scrollable body ----------
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(dashScrollState),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
        // ---------- power button ----------
        // measured so the header chip knows when the button has left view
        Box(modifier = Modifier.onSizeChanged { powerButtonHeightPx = it.height }) {
            PowerButton(state = state, onClick = viewModel::toggle)
        }

        Spacer(Modifier.height(16.dp))
        // patch 357: transport change crossfades the status line, and the
        // connected label names the active transport. The power button and
        // its colours are untouched.
        androidx.compose.animation.Crossfade(targetState = swiftTransport, label = "statusX") { _ ->
        // 358-e: when the XRAY engine is active, the connected label names
        // the engine (متصل · ایکس ری) instead of the transport — the
        // transport pill lives inside the Swift card and doesn't apply to Xray
        val statusEngine = viewModel.engineMode.collectAsState().value
        Text(
            text = when (state) {
                is ConnectionState.Connected ->
                    stringResource(R.string.state_connected) + " · " +
                        when (statusEngine) {
                            "swift" -> transportLabel(swiftTransport, isFa)
                            "urnet" -> stringResource(R.string.engine_urnet)
                            else -> stringResource(R.string.engine_xray)
                        }
                is ConnectionState.Connecting -> stringResource(R.string.state_connecting)
                // patch 402: UR's provider search is NOT swift scanning
                is ConnectionState.SwiftConnecting ->
                    if (statusEngine == "urnet") stringResource(R.string.state_connecting)
                    else stringResource(R.string.state_swift_scanning)
                is ConnectionState.Disconnecting -> stringResource(R.string.state_disconnecting)
                is ConnectionState.Error -> stringResource(R.string.state_error)
                else -> stringResource(R.string.state_disconnected)
            },
            style = MaterialTheme.typography.titleMedium,
            color = when (state) {
                is ConnectionState.Connected -> StatusGreen
                is ConnectionState.Connecting -> StatusOrange
                is ConnectionState.SwiftConnecting -> StatusOrange
                is ConnectionState.Error -> StatusRed
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        }
        if (state is ConnectionState.Error) {
            // patch 405: known errors resolve as strings in the ACTIVE
            // language; raw engine errors keep their literal message
            val errMsg = (state as ConnectionState.Error).let { err ->
                err.messageRes?.let { stringResource(it) } ?: err.message
            }
            Text(
                errMsg,
                style = MaterialTheme.typography.labelSmall,
                color = StatusRed,
                textAlign = TextAlign.Center,
            )
        }

        // Swift scan feedback: "searching for route…" + thin progress bar.
        // Xray's plain Connecting… stays exactly as it was.
        if (state is ConnectionState.SwiftConnecting) {
            val pct = (state as ConnectionState.SwiftConnecting).progressPct
            val stageKey = viewModel.swiftStage.collectAsState().value
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { pct / 100f },
                modifier = Modifier
                    .fillMaxWidth(0.6f)
                    .height(4.dp),
                color = StatusOrange,
                trackColor = StatusOrange.copy(alpha = 0.15f),
            )
            // Real per-stage label under the bar — driven by the core's own
            // log events, so it always matches what the bar shows.
            if (stageKey != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = swiftStageLabel(stageKey),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // ---------- engine selector (patch 358): generic KuvaPill ----------
        // Same capsule component as the transport pill — one visual language
        // for every multi-state choice. LTR lock keeps Xray LEFT / Swift
        // RIGHT in every language, same rule as before.
        val engineMode = viewModel.engineMode.collectAsState().value
        // patch 375-a: hoisted out of the onPick lambda — collectAsState is a
        // composable call and may only run in composable bodies, not lambdas
        val urnetHasAccount = viewModel.urnetAccount.collectAsState().value
        Spacer(Modifier.height(14.dp))
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            // 358-a: compact 240dp pill, centered — full-width stretched the
            // two labels too far apart and overpowered the dashboard
            Box(
                Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                KuvaPill(
                    slots = listOf(
                        "xray" to stringResource(R.string.engine_xray),
                        "swift" to stringResource(R.string.engine_swift),
                        "urnet" to stringResource(R.string.engine_urnet),
                    ),
                    selected = engineMode,
                    onPick = { mode ->
                        if (mode == "urnet" && !urnetHasAccount) {
                            // patch 375: first pick of UR — terms dialog first,
                            // the switch lands after the account exists
                            showUrTerms = true
                        } else {
                            viewModel.setEngineMode(mode)
                        }
                    },
                    width = 300.dp,
                    swipeEnabled = true,
                )
            }
        }

        // ---------- patch 375: URnetwork terms + instant account ----------
        if (showUrTerms) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { if (!urCreating) showUrTerms = false },
                containerColor = Color(0xFF17141F),
                shape = RoundedCornerShape(24.dp),
                title = { Text(stringResource(R.string.ur_terms_title)) },
                text = { Text(stringResource(R.string.ur_terms_body)) },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        if (urCreating) return@TextButton
                        urCreating = true
                        urCreateFailed = false
                        // the core's -create job runs off the UI thread
                        viewModel.createUrnetAccount(
                            onDone = { ok ->
                                urCreating = false
                                if (ok) {
                                    showUrTerms = false
                                    viewModel.setEngineMode("urnet")
                                } else urCreateFailed = true
                            }
                        )
                    }) { Text(stringResource(R.string.ur_terms_accept)) }
                },
                dismissButton = {
                    if (!urCreating) {
                        androidx.compose.material3.TextButton(onClick = { showUrTerms = false }) {
                            Text(stringResource(R.string.ur_terms_cancel))
                        }
                    }
                },
            )
        }
        if (urCreating) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { },
                containerColor = Color(0xFF17141F),
                shape = RoundedCornerShape(24.dp),
                title = { Text(stringResource(R.string.ur_terms_title)) },
                text = {
                    androidx.compose.foundation.layout.Row(
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(14.dp))
                        Text(stringResource(R.string.ur_creating_account))
                    }
                },
                confirmButton = {},
                dismissButton = {},
            )
        } else if (urCreateFailed) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { urCreateFailed = false },
                containerColor = Color(0xFF17141F),
                shape = RoundedCornerShape(24.dp),
                title = { Text(stringResource(R.string.ur_account_failed)) },
                text = { Text(viewModel.urnetLastError ?: stringResource(R.string.ur_account_failed)) },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { urCreateFailed = false }) {
                        Text(stringResource(R.string.ur_terms_cancel))
                    }
                },
            )
        }

        // exit tiles stay blank until the next verified lookup after connecting
        if (state !is ConnectionState.Connected && exitIp != null) {
            SideEffect { viewModel.clearExitIp() }
        }

        Spacer(Modifier.height(28.dp))

        // ---------- live stats grid ----------
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            StatCard(Modifier.weight(1f), stringResource(R.string.duration),
                Formatters.duration(stats.elapsedSeconds * 1000))
            StatCard(Modifier.weight(1f), stringResource(R.string.ping),
                Formatters.ping(stats.livePingMs ?: stats.pingMs))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            StatCard(Modifier.weight(1f), stringResource(R.string.download),
                Formatters.speed(stats.downSpeedBps), sub = Formatters.bytes(stats.totalDownBytes))
            StatCard(Modifier.weight(1f), stringResource(R.string.upload),
                Formatters.speed(stats.upSpeedBps), sub = Formatters.bytes(stats.totalUpBytes))
        }

        Spacer(Modifier.height(20.dp))

        // ---------- psiphon quick card: swift mode only, one line tall ----------
        if (engineMode == "swift") {
            PsiphonCard(
                on = swiftPsiphon,
                country = swiftPsiphonCountry,
                isFa = isFa,
                mode = swiftPsiphonMode,
                transport = swiftTransport,
                onPickTransport = { viewModel.setSwiftTransportWithRestart(it) },
                onToggle = { viewModel.setSwiftPsiphonWithRestart(!swiftPsiphon) },
                // tap cycles chain <-> reverse (a live connection restarts)
                onPickMode = {
                    viewModel.setSwiftPsiphonModeWithRestart(
                        if (swiftPsiphonMode == "chain") "reverse" else "chain"
                    )
                },
                onPickCountry = { showPsiphonCountrySheet = true },
                goolCountry = goolCountry,
                onPickGoolCountry = { showGoolCountrySheet = true },
            )
            Spacer(Modifier.height(10.dp))
        }

        // ---------- patch 383: UR exit-country card — titleless, one tappable
        // row, UR engine only, right above the Exit IP tile ----------
        if (engineMode == "urnet") {
            UrCountryCard(
                country = urCountryPicked,
                countryLabel = urDisplayLabel(urCountries, urCountryPicked, isFa),
                onPickCountry = { showUrCountrySheet = true },
            )
            Spacer(Modifier.height(10.dp))
        }

        // ---------- exit tile FIRST: tunnel exit when connected, direct IP otherwise ----------
        val connectedNow = state is ConnectionState.Connected
        val exitInfo = if (connectedNow) exitIp else directExitIp
        // patch 242+244: WARP sessions sometimes exit with an IR-geolocated
        // IP (2026-11-17/18 swift.log: "IR via ARN/FRA, warp on") while the
        // user expects a foreign exit. Flag it inside the tile — no extra
        // banner; the warning is a separate line under the location row.
        val exitIso = exitInfo?.let { it.countryCode ?: isoFromCountryName(it.country) }
        val irExitWarning = connectedNow && exitIso?.equals("IR", ignoreCase = true) == true
        ExitTile(
            ip = exitInfo?.ip,
            countryIso = exitIso,
            location = exitInfo?.let { info ->
                listOfNotNull(info.country, info.city).joinToString(", ").ifEmpty { null }
            },
            isp = exitInfo?.isp,
            irWarning = irExitWarning,
        )

        Spacer(Modifier.height(10.dp))

        // ---------- active config card ----------
        // Swift mode has no config to show — a dedicated card replaces it
        // patch 377: URnetwork gets the same card form (title + info rows),
        // its exit-country row opens the picker sheet
        if (engineMode == "swift") {
            SwiftCard(
                psiphonOn = swiftPsiphon, psiphonMode = swiftPsiphonMode,
                isFa = isFa, transport = swiftTransport,
                connectedNow = state is ConnectionState.Connected,
            )
        } else if (engineMode == "urnet") {
            // provTick read HERE: any provider change recomposes this block
            // and the new counts flow into UrCard as plain params
            @Suppress("UNUSED_EXPRESSION") provTick
            val provNNow = viewModel.provConnectedCount()
            val provMNow = viewModel.provTotalCount()
            UrCard(
                country = urCountryPicked,
                provConnected = provNNow,
                provTotal = provMNow,
                provEvaluating = viewModel.provEvaluatingCount(),
                connectingNow = state is ConnectionState.SwiftConnecting,
                connectedNow = state is ConnectionState.Connected,
            )
        } else {
            ConfigCard(
                title = stringResource(R.string.engine_xray),
                name = selected?.name,
                protocol = selected?.protocol?.name,
                address = selected?.displayAddress,
            )
        }

        Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun StatusPill(state: ConnectionState) {
    val (label, color) = when (state) {
        is ConnectionState.Connected -> stringResource(R.string.state_connected) to StatusGreen
        is ConnectionState.Connecting -> stringResource(R.string.state_connecting) to StatusOrange
        else -> stringResource(R.string.state_disconnected) to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.size(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun PowerButton(state: ConnectionState, onClick: () -> Unit) {
    val busy = state.isBusy
    val connected = state is ConnectionState.Connected
    // while connecting (Xray or Swift) the button stays tappable: the second
    // tap routes through toggle() -> requestStop() and CANCELS the attempt
    val cancellable = state is ConnectionState.Connecting || state is ConnectionState.SwiftConnecting
    val transition = rememberInfiniteTransition(label = "pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.92f, targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulseScale",
    )

    // neon palette: gray = idle, yellow = connecting, green = connected,
    // red = error only (user request: red must signal a fault, not idle)
    val baseColor = when {
        connected -> StatusGreen
        state is ConnectionState.Connecting -> StatusOrange
        // Swift handshake/scan can take ~2 minutes: show it as connecting
        // (yellow), not gray-idle — the user must see the button is working
        state is ConnectionState.SwiftConnecting -> StatusOrange
        state is ConnectionState.Error -> StatusRed
        else -> StatusGray
    }
    val glowColor = baseColor

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(210.dp),
    ) {
        // outer neon glow ring (breathing, always visible)
        Box(
            Modifier
                .size(210.dp * pulse)
                .clip(CircleShape)
                .background(glowColor.copy(alpha = 0.10f))
        )
        Box(
            Modifier
                .size(178.dp)
                .shadow(18.dp, CircleShape, spotColor = glowColor.copy(alpha = 0.9f))
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(glowColor.copy(alpha = 0.95f), glowColor.copy(alpha = 0.65f))
                    )
                )
                .clickable(enabled = !busy || cancellable, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            if (busy) {
                CircularProgressIndicator(color = Color(0xFF101010), modifier = Modifier.size(54.dp))
            } else {
                // power glyph
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .size(6.dp, 34.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(0xFF101010))
                            .align(Alignment.CenterHorizontally)
                    )
                    Spacer(Modifier.size(2.dp))
                    Box(
                        Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Color.Transparent)
                            .padding(0.dp)
                    )
                }
                PowerGlyph(color = Color(0xFF101010))
            }
        }
    }
}

@Composable
private fun PowerGlyph(color: Color) {
    // simple power icon drawn with canvas
    androidx.compose.foundation.Canvas(modifier = Modifier.size(70.dp)) {
        val stroke = 7.dp.toPx()
        val r = (size.minDimension - stroke) / 2
        val arcRect = androidx.compose.ui.geometry.Rect(
            center.x - r, center.y - r + stroke * 0.6f, center.x + r, center.y + r + stroke * 0.6f
        )
        drawArc(
            color = color,
            startAngle = -60f, sweepAngle = 300f, useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(arcRect.left, arcRect.top),
            size = androidx.compose.ui.geometry.Size(arcRect.width, arcRect.height),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
        )
        drawLine(
            color = color,
            start = androidx.compose.ui.geometry.Offset(center.x, center.y - r - stroke * 0.4f),
            end = androidx.compose.ui.geometry.Offset(center.x, center.y + stroke * 0.2f),
            strokeWidth = stroke,
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
        )
    }
}


/** patch 335: orbiting gold comet border — same as the config screens. */
@Composable
private fun shimmerGoldBorder(): Brush {
    val t = rememberInfiniteTransition(label = "goldOrbitDash")
    val angle by t.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(3000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "goldAngleDash",
    )
    val dim = com.kuva.vpn.ui.theme.Gold.copy(alpha = 0.55f)   // resting rim
    val head = com.kuva.vpn.ui.theme.GoldLight                 // comet glow
    val core = com.kuva.vpn.ui.theme.ShimmerCore                                // hot core
    val base = listOf(
        0.00f to dim, 0.89f to dim,
        0.92f to head.copy(alpha = 0.9f),
        0.94f to core,
        0.96f to head.copy(alpha = 0.9f),
        0.99f to dim, 1.00f to dim,
    )
    val a = angle / 360f
    val stops = base.map { (s, c) -> ((s + a) % 1f) to c }.sortedBy { it.first }
    return Brush.sweepGradient(colorStops = stops.toTypedArray())
}

@Composable
private fun StatCard(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    sub: String? = null,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            // frosted-glass tile: brighter than background, slight translucency
            containerColor = Color.White.copy(alpha = 0.10f)
        ),
        shape = RoundedCornerShape(16.dp),
    ) {
        // centered text: stat tiles only (duration / ping / download / upload)
        Column(
            Modifier.fillMaxWidth().padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            // values like "222 ms" / "191.5 KB" are Latin: force LTR text
            // direction so the RTL layout doesn't mirror unit and number
            Text(value, style = MaterialTheme.typography.titleMedium.copy(
                textDirection = TextDirection.Ltr), fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center)
            if (sub != null) {
                Text(sub, style = MaterialTheme.typography.labelSmall.copy(
                    textDirection = TextDirection.Ltr),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center)
            }
        }
    }
}

/** patch 382: one line of the connect-stage column — green tick when done,
 *  pulsing orange dot while active. */
@Composable
private fun StageLine(label: String, done: Boolean, active: Boolean) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (done) {
            Text("\u2713", color = StatusGreen, fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyMedium)
        } else {
            val alpha = if (active) rememberInfiniteTransition(label = "stagePulse")
                .animateFloat(0f, 1f, infiniteRepeatable(tween(600, easing = androidx.compose.animation.core.LinearEasing)),
                    label = "sp").value else 0.35f
            Box(
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(
                        if (active) StatusOrange.copy(alpha = 0.35f + 0.65f * alpha)
                        else Color.White.copy(alpha = 0.35f)
                    ),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium,
            color = if (done || active) Color.White.copy(alpha = 0.85f)
                    else Color.White.copy(alpha = 0.45f))
    }
}

/** patch 382: the live provider dot row — the user's four-state design:
 *  gray = known, green = trying, green + rotating gold comet ring =
 *  connected; leaving reverses. Dots capped at 16 — the count text beside
 *  them always carries the exact number. */
@Composable
private fun ProviderDotsRow(
    connected: Int,
    // patch 394: the REAL mid-check count from the window status — dots
    // color straight from live data, no artificial two-green sliding rule
    evaluating: Int,
    total: Int,
    showRow: Boolean,
) {
    // 385: the row NEVER disappears — disconnected shows fully gray dots;
    // before the first session 8 gray dots (the core's own min-peer target)
    val effTotal = if (total <= 0) 8 else total
    if (!showRow) return
    // patch 388: hard visual cap — the row never exceeds 14 dots
    val shown = minOf(effTotal, 14)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(5.dp)) {
            repeat(shown) { i ->
                val isConnected = i < connected
                // patch 394: «در حال بررسی» = the window's REAL evaluating
                // providers, the span right after the connected ones; the
                // staggered reveal (387) and two-green rule (388) are gone —
                // the window itself forms gradually, data drives the colors
                val isTrying = i >= connected && i < connected + evaluating
                // 387: the fill is a vertical palette-green GRADIENT (soft →
                // deep) — same fill for trying and connected, the gold ring
                // stays the only connected delta
                val goldBrush = if (isConnected) shimmerGoldBorder() else null
                Box(
                    Modifier
                        .size(12.dp)
                        .then(
                            if (goldBrush != null)
                                Modifier.border(1.dp, goldBrush, CircleShape)
                            else Modifier
                        )
                        .clip(CircleShape)
                        // patch 392: the gradient fill belongs to trying AND
                        // connected — 388 tied it to trying only, so dots went
                        // GRAY at the moment they connected (gold ring on gray)
                        .background(
                            if (isTrying || isConnected)
                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                    listOf(ForestGreenSoft, ForestGreenDeep)
                                )
                            else
                                androidx.compose.ui.graphics.SolidColor(
                                    Color.White.copy(alpha = 0.28f)
                                )
                        ),
                )
            }
        }
        if (effTotal > shown) {
            Spacer(Modifier.width(8.dp))
            Text("+${effTotal - shown}", style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.55f))
        }
    }
}

/** patch 377: display label for the picked UR country — the friendly
 *  Persian name when we have one, else the name UR itself reported. */
private fun urDisplayLabel(
    list: List<com.kuva.vpn.core.engine.UrnetCoreManager.UrCountry>?,
    picked: String,
    fa: Boolean,
): String {
    if (picked.isBlank()) return if (fa) "خودکار" else "Auto"
    val fromUr = list?.firstOrNull { it.cc == picked }?.name
    return urCountryName(picked, fromUr, fa)
}

private fun urCountryName(cc: String, fromUr: String?, fa: Boolean): String {
    // 378: full names in BOTH languages — psiphonCountryName maps cc to
    // "Austria"/"اتریش" for the whole known list; UR sometimes ships a bare
    // lowercase code as the country name, never show that raw
    psiphonCountryName(cc, fa).takeIf { it != cc }?.let { return it }
    if (!fromUr.isNullOrBlank() && fromUr.length > 2) return fromUr
    return cc.uppercase()
}

/** patch 377: the URnetwork engine card — same form as SwiftCard: title on
 *  top, info rows under it; the exit-country row is tappable and opens the
 *  country sheet (gold selected style, like the source picker). */
@Composable
private fun UrCard(
    country: String,
    // patch 382: live values passed IN (params change -> the card recomposes;
    // reading the manager inside would be skipped by Compose)
    provConnected: Int,
    provTotal: Int,
    // patch 393-b: the evaluating count rides in as a param too — UrCard has
    // no viewModel; the label is built here with stringResource
    provEvaluating: Int = 0,
    connectingNow: Boolean,
    connectedNow: Boolean,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color.White.copy(alpha = 0.10f)
        ),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(stringResource(R.string.engine_urnet), fontWeight = FontWeight.SemiBold, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.engine_urnet_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.55f),
            )
            Spacer(Modifier.height(12.dp))
            // ---- patch 383: stages column is PERMANENT (ticks only, never
            // collapses) + the live dot row always under it ----
            val provN = provConnected
            val provM = provTotal
            StageLine(
                label = stringResource(R.string.ur_stage_core),
                done = true, active = false,
            )
            StageLine(
                label = stringResource(R.string.ur_stage_register),
                done = provTotal > 0 || connectedNow, active = !connectedNow && provTotal == 0,
            )
            // patch 393-b: «۳ در حال بررسی · ۷ وصل» — bilingual via
            // resources; the evaluating part drops when zero
            val evalNow = provEvaluating
            val evalTxt = if (evalNow > 0) stringResource(R.string.ur_stage_eval, evalNow) else null
            val connTxt = if (provN > 0) stringResource(R.string.ur_stage_conn, provN)
                else if (evalNow > 0) stringResource(R.string.ur_stage_conn, 0) else null
            val provLabel = when {
                evalTxt != null && connTxt != null ->
                    stringResource(R.string.ur_stage_provs) + " — $evalTxt · $connTxt"
                connTxt != null ->
                    stringResource(R.string.ur_stage_provs) + " — $connTxt"
                else -> stringResource(R.string.ur_stage_provs)
            }
            StageLine(
                label = provLabel,
                done = connectedNow, active = !connectedNow && provTotal > 0,
            )
            StageLine(
                label = stringResource(R.string.ur_stage_probe),
                done = connectedNow, active = !connectedNow && provN > 0,
            )
            Spacer(Modifier.height(10.dp))
            // the live dot row: gray dots once the core knows the window
            // size, each turning green when a provider connects — the gold
            // ring is ADDED on top, the fill never changes
            ProviderDotsRow(
                connected = provN,
                evaluating = provEvaluating,
                total = provM,
                showRow = true,
            )
            Spacer(Modifier.height(10.dp))

        }
    }
}

/** patch 383: the UR exit-country card — NO title, one tappable row with the
 *  globe/flag + gold value; UR engine only, above the Exit IP tile. */
@Composable
private fun UrCountryCard(
    country: String,
    countryLabel: String,
    onPickCountry: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color.White.copy(alpha = 0.10f)
        ),
        shape = RoundedCornerShape(20.dp),
    ) {
        // 386: the SAME layout language as the psiphon row — title on the
        // start (Psiphon-style bodyLarge SemiBold), the chip centered in the
        // remaining span; the chip text = flag + name (the flag belongs to
        // the COUNTRY, not to the title)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .clickable(onClick = onPickCountry)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.ur_exit_country),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier
                    .weight(1f)
                    .clickable(onClick = onPickCountry),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (country.isBlank()) "\uD83C\uDF0D " + countryLabel
                    else flagOf(country) + " " + countryLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = GoldLight,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(
                        iterations = Int.MAX_VALUE, repeatDelayMillis = 4000),
                )
            }
        }
    }
}

/** patch 377: one pickable row inside the UR country sheet — the selected
 *  row lights up gold (dot + text), matching the source picker style. */
@Composable
private fun SheetRow(
    selected: Boolean,
    label: String,
    leading: String,
    gold: androidx.compose.ui.graphics.Color,
    onPick: () -> Unit,
) {
    // patch 096b: the picker dot now matches the free-config source radio
    // (patch 372-a) — selected = animated gold orbit ring (shimmerGoldBorder,
    // the same comet as the capsule rims) around a green-gradient core.
    // POSITION unchanged: still the trailing dot at the row's end.
    val orbitBrush = if (selected) shimmerGoldBorder() else null
    val coreBrush = Brush.linearGradient(
        listOf(
            com.kuva.vpn.ui.theme.ForestGreenSoft,
            com.kuva.vpn.ui.theme.ForestGreen,
            com.kuva.vpn.ui.theme.ForestGreenDeep,
        ),
    )
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onPick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(leading, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.width(12.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) gold else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f),
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
        Spacer(Modifier.weight(1f))
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .size(20.dp)
                .drawBehind {
                    if (selected && orbitBrush != null) {
                        drawCircle(brush = orbitBrush, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                        drawCircle(
                            brush = coreBrush,
                            radius = (size.minDimension / 2f - 4.dp.toPx()).coerceAtLeast(0f),
                        )
                    } else {
                        drawCircle(
                            color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.35f),
                            radius = size.minDimension / 2f - 1.dp.toPx(),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()),
                        )
                    }
                },
        )
    }
}

@Composable
private fun SwiftCard(
    psiphonOn: Boolean,
    psiphonMode: String,
    isFa: Boolean,
    // patch 357: transport + connection state for the info rows
    transport: String,
    connectedNow: Boolean,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color.White.copy(alpha = 0.10f)
        ),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(stringResource(R.string.engine_swift), fontWeight = FontWeight.SemiBold, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.swift_card_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            InfoRow(stringResource(R.string.swift_row_engine), transportLabel(transport, isFa))
            InfoRow(
                stringResource(R.string.swift_row_route),
                routeLabel(transport, psiphonOn, psiphonMode, isFa),
            )
            // 358-e: status row REMOVED — the live status sits under the
            // power button; keeping it here duplicated the state
        }
    }
}

@Composable
private fun UpdateBanner(progress: Int? = null, onOpenPlay: () -> Unit = {}) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .shadow(6.dp, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF1B1726))
            .border(1.dp, Gold.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .clickable { onOpenPlay() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(StatusRed),
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                stringResource(R.string.update_banner_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = GoldLight,
            )
            Text(
                if (progress != null)
                    stringResource(R.string.update_banner_downloading, progress)
                else
                    stringResource(R.string.update_banner_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ConfigCard(
    // patch 357: titled card — "Xray Core" header + config name/protocol/address
    title: String,
    name: String?,
    protocol: String?,
    address: String?,
) {
    // patch 250: LTR like the ExitTile — Latin values, English-style layout
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color.White.copy(alpha = 0.10f)
        ),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(18.dp)) {
            // patch 357: engine title always on top, matching SwiftCard
            Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            if (name == null) {
                Text(stringResource(R.string.no_server_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Spacer(Modifier.height(6.dp))
                InfoRow(stringResource(R.string.config_row_name), name)
                InfoRow(stringResource(R.string.protocol), protocol ?: "—")
                InfoRow(stringResource(R.string.address), address ?: "—")
            }
        }
    }
    }
}

@Composable
private fun ExitTile(
    ip: String?,
    countryIso: String?,
    location: String?,
    isp: String? = null,
    irWarning: Boolean = false,
) {
    // patch 250: the whole card is LTR (user decision — values are Latin
    // text, so the card is laid out like the English variant in every
    // language; this kills the marquee-direction issue entirely)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    // patch 242+244: amber accent when the tunnel exits via an IR-geolocated
    // IP; the location row stays exactly as before and the warning is its
    // own full-width line underneath (patch 244, user request)
    val accent = if (irWarning) Color(0xFFFFB300) else Color.Transparent
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (irWarning) Color(0xFFFFB300).copy(alpha = 0.08f)
            else Color.White.copy(alpha = 0.10f)
        ),
        border = if (irWarning) BorderStroke(1.5.dp, accent.copy(alpha = 0.55f)) else null,
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(18.dp)) {
            InfoRow(stringResource(R.string.exit_ip), ip ?: stringResource(R.string.unavailable))
            // same layout as InfoRow (90dp label), with the flag sized to
            // the text line height and drawn BEFORE the value
            // patch 272: hosting/ISP line ABOVE the location row (row order
            // swapped, user request) — same
            // geoip lookup already carries the isp/org field. ALWAYS shown
            // (user request): while the lookup has not answered yet the row
            // shows a placeholder, matching the exit-ip/location rows
            val ispShown = isp ?: stringResource(R.string.no_network)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
            ) {
                Text(stringResource(R.string.network),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(90.dp))
                Text(ispShown,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        textDirection = latinDir(ispShown)),
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, repeatDelayMillis = 4000))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
            ) {
                Text(stringResource(R.string.location),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(90.dp))
                // bundled flag (offline) — no flagcdn.com round-trip
                CountryFlag(
                    iso = countryIso,
                    modifier = Modifier.padding(end = 6.dp),
                )
                Text(
                    location ?: stringResource(R.string.no_location),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        textDirection = latinDir(location ?: "")),
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, repeatDelayMillis = 4000),
                )
            }
            if (irWarning) {
                // patch 244: warning as its own full-width line below the
                // location row — the row itself is untouched
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                ) {
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp).padding(end = 4.dp),
                    )
                    Text(
                        stringResource(R.string.exit_ir_warning),
                        style = MaterialTheme.typography.bodyMedium,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, repeatDelayMillis = 4000),
                    )
                }
            }
        }
    }
    }
}


/** Full country name → ISO-3166 alpha-2, for endpoints that return no code. */
@Composable
private fun PsiphonCard(
    on: Boolean,
    country: String,
    isFa: Boolean,
    // patch 357: transport selector state + callbacks — the pill lives at
    // the top of this card, above the psiphon toggles (layout v2)
    mode: String,
    transport: String,
    onPickTransport: (String) -> Unit,
    onToggle: () -> Unit,
    onPickMode: () -> Unit,
    onPickCountry: () -> Unit,
    // patch 096: gool exit-country pin
    goolCountry: String,
    onPickGoolCountry: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color.White.copy(alpha = 0.10f)
        ),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            // ---- patch 357: three-slot transport pill ----
            // LTR lock: MASQUE stays LEFT, Gool RIGHT in every language —
            // same rule as the engine switch row
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                TransportPill(
                    transport = transport,
                    onPick = onPickTransport,
                    reverseLocked = transport == "wireguard" && mode == "reverse",
                )
            }

            Spacer(Modifier.height(12.dp))
            // patch 096c: gool no longer replaces the psiphon rows — the
            // exit-country row is the FIRST row of the card (user layout),
            // and the classic two-mode psiphon rows sit BELOW it (desktop
            // parity): chain = user exit rides psiphon through the gool
            // tunnel, reverse = the gool tunnel is dialled THROUGH psiphon
            // and the exit stays the gool (WARP/NAT64) country
            if (transport == "gool") {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 096l: gool-only title block 136dp (Server Location
                    // fits); mirror 46 keeps the chip on the psiphon chip
                    // line (182) WITHOUT touching the psiphon rows
                    Row(
                        Modifier.width(136.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.swift_gool_location),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                    // 096e: invisible mirror of the psiphon row leading
                    // anatomy (3 + dot 9 + 6 + toggle slot 60 + 8 = 86dp):
                    // the chip span starts at the SAME x as the psiphon
                    // country chip, so both Auto chips share one vertical
                    // line in every language
                    Spacer(Modifier.width(46.dp))
                    // patch 096d: chip anatomy = the psiphon country chip
                    // (weighted span, CENTERED content, marquee for long names)
                    Box(
                        Modifier
                            .weight(1f)
                            .clickable(onClick = onPickGoolCountry),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (goolCountry.isBlank()) "\uD83C\uDF0D " + stringResource(R.string.psiphon_auto)
                            else flagOf(goolCountry) + " " + psiphonCountryName(goolCountry, isFa),
                            style = MaterialTheme.typography.bodyMedium,
                            color = GoldLight,
                            maxLines = 1,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.basicMarquee(
                                iterations = Int.MAX_VALUE, repeatDelayMillis = 4000),
                        )
                    }
                }
                // 096f: row gap = the psiphon-to-reverse gap (15dp)
                Spacer(Modifier.height(15.dp))
            }
            // 357-g: title back INLINE with the toggles (original two-half
            // layout): "Psiphon  ● Off" right half, country chip left half
            // 358-c: BOTH psiphon rows share the SAME fixed 112dp title
            // block, and the status dot sits IMMEDIATELY after it in each
            // row — so the two dots always share one vertical line,
            // regardless of title or status-text widths (the old
            // weighted-spacer layout moved the dot with the On/Off text).
            // The country chip is untouched: own weighted row at End.
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 358-c/096l: ORIGINAL psiphon title block (112dp) —
                // untouched by the gool layout work
                Row(
                    Modifier.width(112.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.psiphon_title),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, repeatDelayMillis = 4000),
                    )
                }
                // 358-o: gap 8 -> 3 — dot + On/Off sit 5dp closer to the
                // line start (both rows, same shift = dots stay aligned)
                Spacer(Modifier.width(3.dp))
                Box(
                    Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(if (on) Color(0xFF4CAF50) else Color(0xFFE53935))
                )
                Spacer(Modifier.width(6.dp))
                // 096g: fixed-width toggle slot — the country chip span
                // starts at a CONSTANT x (no jump between On/Off, same in
                // FA and EN); slot 60 -> 50 moves the shared chip line to 190
                Box(Modifier.width(50.dp)) {
                    Text(
                        stringResource(if (on) R.string.psiphon_on else R.string.psiphon_off),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (on) Color(0xFF4CAF50) else Color(0xFFE53935),
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onToggle,
                        ),
                    )
                }
                // 096f: gap 8 -> 2 — leading anatomy sums to 80dp, matching
                // the gool row mirror; On/Off slot keeps 60dp
                Spacer(Modifier.width(2.dp))
                // 358-p: chip touch region spans from here to the card's inner
                // edge (18dp padding from the visible edge); the flag+country
                // CONTENT is CENTERED inside that span. Touch bounds unchanged;
                // long country names still marquee.
                Box(
                    Modifier
                        .weight(1f)
                        .clickable(onClick = onPickCountry),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (country.isBlank()) "\uD83C\uDF0D " + stringResource(R.string.psiphon_auto)
                        else flagOf(country) + " " + psiphonCountryName(country, isFa),
                        style = MaterialTheme.typography.bodyMedium,
                        // 380: the picked country on the psiphon card is gold,
                        // same voice as the UR card's exit-country row
                        color = GoldLight,
                        maxLines = 1,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.basicMarquee(
                            iterations = Int.MAX_VALUE, repeatDelayMillis = 4000),
                    )
                }
            }
            // reverse-mode row (357-h): same size/color language as the main
            // row — bodyLarge title, status dot + colored On/Off. Locked
            // (gray, no tap) on wireguard — the core refuses --psiphon-reverse
            // with wg (needs_udp_to_warp); chain stays available on EVERY
            // transport. Dimmed while the psiphon layer is OFF.
            // 358-f: two distinct dimmed states — wireguard is a REAL lock
            // («قفل»), psiphon-off is merely inactive: gray + untappable but
            // still showing the LAST chosen mode (روشن/خاموش)
            val wgLocked = transport == "wireguard"
            val reverseLocked = wgLocked || !on
            val reverseOn = mode == "reverse" && on
            // 096f: row gap 12 -> 15 (uniform rhythm across all three rows)
            Spacer(Modifier.height(15.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 358-c: same 112dp title block as the main row -> the dot
                // lands on the exact same vertical line
                Row(
                    Modifier.width(112.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.psiphon_reverse_row),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (reverseLocked) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, repeatDelayMillis = 4000),
                    )
                }
                // 358-o: same 5dp shift toward line start (gap 8 -> 3)
                Spacer(Modifier.width(3.dp))
                Box(
                    Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                reverseLocked -> Color(0xFF9E9E9E).copy(alpha = 0.45f)
                                reverseOn -> Color(0xFF4CAF50)
                                else -> Color(0xFFE53935)
                            }
                        )
                        // 358-f: dot colors unchanged — gray wins whenever the
                        // psiphon layer is off or wg-locked
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = when {
                        wgLocked -> stringResource(R.string.psiphon_reverse_locked)
                        mode == "reverse" -> stringResource(R.string.psiphon_on)
                        else -> stringResource(R.string.psiphon_off)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        reverseLocked -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        reverseOn -> Color(0xFF4CAF50)
                        else -> Color(0xFFE53935)
                    },
                    modifier = Modifier.clickable(
                        enabled = !reverseLocked,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onPickMode,
                    ),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(
                    when (transport) {
                        "wireguard" -> R.string.transport_note_wg
                        "gool" -> R.string.transport_note_gool
                        else -> R.string.transport_note_masque
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * patch 357: three-slot capsule transport selector — MASQUE / WireGuard /
 * Gool. Capsule shape (radius = height/2), sliding thumb with the theme
 * green gradient + gold border, active label in the 3-stop gold gradient
 * (style.copy(brush) + color = Unspecified, patch 335/344 technique),
 * inactive labels at 45% alpha (patch 345). Spring thumb with a micro
 * overshoot; everything reads theme tokens so the blue/silver theme
 * adapts automatically.
 */
@Composable
private fun TransportPill(
    transport: String,
    onPick: (String) -> Unit,
    reverseLocked: Boolean,
) {
    KuvaPill(
        slots = listOf(
            "masque" to stringResource(R.string.transport_masque),
            "wireguard" to stringResource(R.string.transport_wireguard),
            "gool" to stringResource(R.string.transport_gool),
        ),
        selected = transport,
        onPick = onPick,
    )
    // reverse-locked warning rides with the card note (one-line, no dialog)
    if (reverseLocked) Unit
}

/**
 * patch 358: GENERIC capsule selector — one component for every multi-state
 * choice (engine, transport, future additions). Capsule track, sliding thumb
 * with the theme green gradient + 2dp shimmer-gold rim, flat GoldLight active
 * label (357-g sharpness), inactive labels at 45% alpha (patch 345). Spring
 * thumb with a soft overshoot; tap detection splits the width into equal
 * slots. Everything reads theme tokens so every brand theme adapts.
 */
@Composable
private fun KuvaPill(
    slots: List<Pair<String, String>>,
    selected: String,
    onPick: (String) -> Unit,
    // 358-a: null = fill the row (transport pill); a width = compact pill,
    // centered by the caller — used by the engine selector
    width: androidx.compose.ui.unit.Dp? = null,
    // patch 397: opt-in horizontal drag — the thumb follows the finger and
    // snaps to the nearest slot on release; engine pill only, the transport
    // pill keeps tap-only so a stray swipe can never switch mid-session
    swipeEnabled: Boolean = false,
) {
    val currentOnPick by rememberUpdatedState(onPick)
    // 398: stable slot list — the caller rebuilds `slots` every
    // recomposition, and keying pointerInput on the instance restarted the
    // detector MID-DRAG (the dashboard recomposes 1 Hz for the stat cards),
    // which is where the jumps came from
    val currentSlots = rememberUpdatedState(slots)
    val idx = slots.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    // 398: slider drag — the thumb sits UNDER the finger in raw local x
    // (the same space the tap hit-test uses), rides it 1:1 and PARKS
    // wherever the finger holds; release picks the hovered slot
    var dragX by remember { mutableStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var hovered by remember { mutableStateOf(-1) }
    // patch 400: the release-parked slot awaiting its engine's idx — the
    // thumb RENDERS this directly during the gap, so the stale spring value
    // of the OLD engine can never reach the screen
    var pendingSlot by remember { mutableStateOf(-1) }
    // patch 401: where the finger WAS at release (slot units) — the spring
    // starts from HERE instead of snapping, so the overshoot feel returns
    var releaseSlot by remember { mutableStateOf(0f) }
    val currentIdx by rememberUpdatedState(idx)
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current

    BoxWithConstraints(
        modifier = (if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
            .height(46.dp)
            .clip(RoundedCornerShape(50))
            // 357-f: track border REMOVED — the gold rim lives on the thumb only
            // 358-a: 0.38 -> 0.62 — the track was blending into the card bg
            .background(Color.Black.copy(alpha = 0.62f))
            // 358-b: thin theme-gold rim around the whole capsule
            .border(1.dp, com.kuva.vpn.ui.theme.Gold.copy(alpha = 0.55f), RoundedCornerShape(50))
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    val list = currentSlots.value
                    val slotW = size.width.toFloat() / list.size
                    val hit = (pos.x / slotW).toInt().coerceIn(0, list.size - 1)
                    currentOnPick(list[hit].first)
                }
            }
            // 398: absolute slider drag — tracked from the finger's raw x,
            // never cancelled by recomposition (stable keys)
            .pointerInput(swipeEnabled, slots.size) {
                if (!swipeEnabled) return@pointerInput
                val n = currentSlots.value.size
                detectHorizontalDragGestures(
                    onDragStart = { start ->
                        dragging = true
                        dragX = start.x
                        val slotW = size.width.toFloat() / n
                        hovered = (start.x / slotW).toInt().coerceIn(0, n - 1)
                    },
                    onDragEnd = {
                        dragging = false
                        if (hovered >= 0 && hovered != currentIdx) {
                            pendingSlot = hovered
                            // patch 401: the thumb center in slot units at
                            // release — the spring's true starting point
                            val sw = size.width.toFloat() / n
                            releaseSlot = (dragX / sw - 0.5f)
                                .coerceIn(0f, (n - 1).toFloat())
                            currentOnPick(currentSlots.value[hovered].first)
                        }
                        hovered = -1
                    },
                    onDragCancel = { dragging = false; hovered = -1; pendingSlot = -1 },
                ) { change, dragAmount ->
                    change.consume()
                    dragX += dragAmount
                    val slotW = size.width.toFloat() / n
                    val h = (dragX / slotW).toInt().coerceIn(0, n - 1)
                    if (h != hovered) {
                        hovered = h
                        haptics.performHapticFeedback(
                            androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove
                        )
                    }
                }
            },
    ) {
        val slotW = maxWidth / slots.size.toFloat()
        // patch 400: ONE Animatable owns the thumb — the old design ran a
        // parallel animateDpAsState toward the CURRENT idx, so during the
        // release gap it flew to the OLD slot and the parked render had to
        // fight it (the flash). Now: tap = spring to the new slot; drag
        // release = render the parked slot directly, and the moment the new
        // engine's idx lands the Animatable snaps there before rendering
        // switches back — no code path leads to the old slot.
        // patch 400-b: the thumb animates in SLOT UNITS (Float) — this
        // compose version resolves `Animatable(0.dp)` to the Float overload
        // and rejects Dp; Float needs no vector converter and renders as
        // slotW * value
        // patch 410: the Animatable STARTS at the current slot — frame one
        // already draws the thumb on its slot. Starting at 0 drew one frame
        // on the leftmost slot (visible as a left-edge flash on every
        // locale recreate).
        // patch 417: NO remember(idx) key — keying on idx recreated the
        // Animatable on every slot change, already AT the new value, so
        // animateTo was a no-op and the springy feel died (both pills:
        // engine + swift transport share KuvaPill). Without the key the
        // instance survives idx changes and animates; on a real recreate
        // (locale switch) the initializer still reads the live idx, so the
        // 410 first-frame guarantee is unchanged.
        val thumbSlot =
            remember { androidx.compose.animation.core.Animatable(idx.toFloat()) }
        val thumbSpring = spring<Float>(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        )
        LaunchedEffect(idx) {
            if (pendingSlot >= 0) {
                // patch 401: spring FROM the release point to the slot
                // center — the overshoot feel is back, and since this is
                // the single owner there is no old-slot flash path
                thumbSlot.snapTo(releaseSlot)
                pendingSlot = -1
                thumbSlot.animateTo(idx.toFloat(), thumbSpring)
            } else {
                thumbSlot.animateTo(idx.toFloat(), thumbSpring)
            }
        }
        // 398: while dragging the thumb sits under the finger and stays
        // there — even parked mid-way
        val dragThumb = with(androidx.compose.ui.platform.LocalDensity.current) {
            (dragX.toDp() - slotW / 2)
        }
        val thumbX = when {
            dragging -> dragThumb.coerceIn(0.dp, maxWidth - slotW)
            pendingSlot >= 0 ->
                (slotW * releaseSlot).coerceIn(0.dp, maxWidth - slotW)
            else -> slotW * thumbSlot.value
        }
        Box(
            // 357-d: CenterStart — the thumb was hugging the top edge
            modifier = Modifier
                .align(Alignment.CenterStart)
                // 358-d: 4dp symmetric inset (user request, was 8/8) —
                // thumb hugs the capsule edges; width slotW-8 keeps both
                // side gaps exactly 4/4, label dead-center
                .offset(x = 4.dp + thumbX)
                .size(width = slotW - 8.dp, height = 38.dp)
                .clip(RoundedCornerShape(50))
                .background(
                    Brush.verticalGradient(listOf(
                        com.kuva.vpn.ui.theme.ForestGreenSoft,
                        com.kuva.vpn.ui.theme.ForestGreen,
                        com.kuva.vpn.ui.theme.ForestGreenDeep,
                    ))
                )
                .border(2.dp, shimmerGoldBorder(), RoundedCornerShape(50)),
        )
        Row(Modifier.fillMaxSize()) {
            slots.forEachIndexed { slotIdx, (id, label) ->
                Box(
                    Modifier.weight(1f).fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    val active = id == selected
                    // 398: the hovered slot's label lights up while the
                    // thumb is over it — the user can park and read before
                    // releasing
                    val hoveredNow = dragging && slotIdx == hovered
                    Text(
                        label,
                        // 357-g: FLAT bright gold — gradients read matte at
                        // small sizes; a solid light gold stays crisp
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = when {
                            active -> com.kuva.vpn.ui.theme.GoldLight
                            hoveredNow -> com.kuva.vpn.ui.theme.Gold
                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        },
                    )
                }
            }
        }
    }
}

private fun flagOf(cc: String): String = try {
    cc.uppercase().map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
} catch (_: Exception) { "" }

private fun psiphonCountryName(cc: String, fa: Boolean = false): String = when (cc) {
    "" -> if (fa) "خودکار" else "Auto"
    "AT" -> if (fa) "اتریش" else "Austria"
    "AU" -> if (fa) "استرالیا" else "Australia"
    "BE" -> if (fa) "بلژیک" else "Belgium"
    "CA" -> if (fa) "کانادا" else "Canada"
    "CH" -> if (fa) "سوئیس" else "Switzerland"
    "CZ" -> if (fa) "چک" else "Czechia"
    "DE" -> if (fa) "آلمان" else "Germany"
    "DK" -> if (fa) "دانمارک" else "Denmark"
    "ES" -> if (fa) "اسپانیا" else "Spain"
    "FI" -> if (fa) "فنلاند" else "Finland"
    "FR" -> if (fa) "فرانسه" else "France"
    "GB" -> if (fa) "بریتانیا" else "United Kingdom"
    "ID" -> if (fa) "اندونزی" else "Indonesia"
    "IE" -> if (fa) "ایرلند" else "Ireland"
    "IN" -> if (fa) "هند" else "India"
    "IT" -> if (fa) "ایتالیا" else "Italy"
    "JP" -> if (fa) "ژاپن" else "Japan"
    "KR" -> if (fa) "کره‌ی جنوبی" else "South Korea"
    "LT" -> if (fa) "لیتوانی" else "Lithuania"
    "NL" -> if (fa) "هلند" else "Netherlands"
    "NO" -> if (fa) "نروژ" else "Norway"
    "PL" -> if (fa) "لهستان" else "Poland"
    "RO" -> if (fa) "رومانی" else "Romania"
    "RS" -> if (fa) "صربستان" else "Serbia"
    "SE" -> if (fa) "سوئد" else "Sweden"
    "SG" -> if (fa) "سنگاپور" else "Singapore"
    "US" -> if (fa) "ایالات متحده" else "United States"
    else -> cc
}

private fun isoFromCountryName(name: String?): String? {
    val byName = mapOf(
        "iran" to "IR", "germany" to "DE", "united states" to "US", "united kingdom" to "GB",
        "netherlands" to "NL", "france" to "FR", "turkey" to "TR", "russia" to "RU",
        "sweden" to "SE", "finland" to "FI", "switzerland" to "CH", "austria" to "AT",
        "poland" to "PL", "romania" to "RO", "moldova" to "MD", "ukraine" to "UA",
        "canada" to "CA", "japan" to "JP", "singapore" to "SG", "hong kong" to "HK",
        "armenia" to "AM", "georgia" to "GE", "azerbaijan" to "AZ", "uae" to "AE",
        "united arab emirates" to "AE", "spain" to "ES", "italy" to "IT", "belgium" to "BE",
        "denmark" to "DK", "ireland" to "IE", "india" to "IN", "norway" to "NO",
        "serbia" to "RS", "lithuania" to "LT", "australia" to "AU", "indonesia" to "ID",
        "south korea" to "KR", "korea" to "KR", "czechia" to "CZ", "czech republic" to "CZ",
    )
    val key = name?.trim()?.lowercase() ?: return null
    if (key.length == 2 && key.all { it in 'a'..'z' }) return key.uppercase()
    return byName[key]
}

/**
 * Bidi helper: values that are pure Latin ("222 ms", "191.5 KB / 5 GB",
 * "ger.example.ir:2083") get a forced LTR text direction; strings containing
 * Persian letters get an explicit RTL base direction — Unspecified inherits
 * the surrounding container's direction, and the sub cards render inside an
 * LTR-locked container, which mirrored mixed strings ("44 config",
 * "traffic: ... GB (unlimited)") and dropped the infinity glyph.
 */
/** patch 357: localized transport name for the status/engine rows. */
private fun transportLabel(t: String, fa: Boolean): String = when (t) {
    "wireguard" -> if (fa) "وایرگارد" else "WireGuard"
    "gool" -> if (fa) "گول" else "Gool"
    else -> if (fa) "ماسک" else "MASQUE"
}

/**
 * patch 357: route label for every transport x psiphon combination.
 * MASQUE: WARP / WARP-Psiphon / Psiphon-WARP (as before). WG: WARP only —
 * reverse is refused by the core, chain rides inside (exit = psiphon).
 * Gool: WARP inside MASQUE; psiphon chain/reverse wrap the whole thing.
 */
private fun routeLabel(t: String, psiOn: Boolean, psiMode: String, fa: Boolean): String {
    val warp = if (fa) "وارپ" else "WARP"
    val psi = if (fa) "سایفون" else "Psiphon"
    val arrow = if (fa) "\u2190" else "\u2192"
    return when {
        t == "wireguard" && !psiOn -> warp
        t == "wireguard" && psiMode == "chain" -> if (fa) "وارپ \u2190 سایفون" else "WARP \u2192 Psiphon"
        t == "wireguard" -> warp
        // 358-l: gool labels = rule B (user-approved FINAL): flow reading,
        // EXIT LAST — traffic enters from the right, exits from the left.
        //   plain:    MASQUE -> WARP (WG) exit
        //   chain:    MASQUE -> WARP (WG) -> Psiphon exit (psiphon inside tunnel)
        //   reverse:  Psiphon dial -> MASQUE -> WARP (WG) exit (exit stays WARP)
        // Single-line, standard marquee (InfoRow back to original form).
        t == "gool" && !psiOn -> if (fa) "ماسک \u2190 وارپ (وایرگارد)" else "MASQUE \u2192 WARP (WG)"
        t == "gool" && psiMode == "chain" -> if (fa) "ماسک \u2190 وارپ (وایرگارد) \u2190 سایفون" else "MASQUE \u2192 WARP (WG) \u2192 Psiphon"
        t == "gool" -> if (fa) "سایفون \u2190 ماسک \u2190 وارپ (وایرگارد)" else "Psiphon \u2192 MASQUE \u2192 WARP (WG)"
        !psiOn -> warp
        psiMode == "chain" -> if (fa) "وارپ \u2190 سایفون" else "WARP \u2192 Psiphon"
        else -> if (fa) "سایفون \u2190 وارپ" else "Psiphon \u2192 WARP"
    }
}

private fun latinDir(v: String): androidx.compose.ui.text.style.TextDirection =
    if (v.none { c -> c in '\u0590'..'\u08FF' })
        androidx.compose.ui.text.style.TextDirection.Ltr
    else androidx.compose.ui.text.style.TextDirection.Rtl

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(90.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(
            textDirection = latinDir(value)), maxLines = 1,
            modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, repeatDelayMillis = 4000))
    }
}

/**
 * Maps a Swift progress stage key (from the core's own log events) to a
 * localized label. Keys come from SwiftCoreManager.ProgressStages; unknown
 * keys fall back to the generic scanning string.
 */
@Composable
private fun swiftStageLabel(key: String): String = when (key) {
    "prepare" -> stringResource(R.string.stage_prepare)
    "identity" -> stringResource(R.string.stage_identity)
    "check_cached" -> stringResource(R.string.stage_check_cached)
    "saved_confirmed" -> stringResource(R.string.stage_saved_confirmed)
    "finding_server" -> stringResource(R.string.stage_finding_server)
    "selecting" -> stringResource(R.string.stage_selecting)
    "tunnel" -> stringResource(R.string.stage_tunnel)
    "testing" -> stringResource(R.string.stage_testing)
    "final" -> stringResource(R.string.stage_final)
    else -> stringResource(R.string.state_swift_scanning)
}
