package com.kuva.vpn.ui.settings

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import com.kuva.vpn.R
import com.kuva.vpn.data.settings.RoutingMode
import com.kuva.vpn.ui.apps.AppPickerScreen
import java.io.File
import com.kuva.vpn.ui.theme.Gold
import com.kuva.vpn.ui.theme.GoldLight
import com.kuva.vpn.ui.theme.ForestGreenSoft
import com.kuva.vpn.ui.theme.NeonPurple
import com.kuva.vpn.ui.theme.PurpleGradientEnd
import com.kuva.vpn.ui.theme.StatusRed
import com.kuva.vpn.ui.theme.Gold
import com.kuva.vpn.ui.theme.GoldLight
import com.kuva.vpn.ui.theme.ForestGreenSoft
import com.kuva.vpn.ui.theme.NeonPurpleLight
import com.kuva.vpn.ui.theme.Gold
import com.kuva.vpn.ui.theme.GoldLight
import com.kuva.vpn.ui.theme.ForestGreenSoft
import com.kuva.vpn.ui.theme.NeonPurpleSoft

/**
 * Settings, redesigned as grouped cards (appearance, split tunneling, DNS,
 * connection, security, advanced, about). Every row edits its value in
 * place; numeric rows open a small edit dialog.
 */
@Composable
fun SettingsScreen(viewModel: SettingsViewModel = hiltViewModel()) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val s by viewModel.settings.collectAsStateWithLifecycle()
    var showAppPicker by remember { mutableStateOf(false) }
    var showPrivacy by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showGeoInfo by remember { mutableStateOf(false) }
    var geoSourcePick by remember { mutableStateOf("") }
    var showSwiftLog by remember { mutableStateOf(false) }
    var swiftLog by remember { mutableStateOf<String?>(null) }
    var showXrayLog by remember { mutableStateOf(false) }
    var showLogPicker by remember { mutableStateOf(false) }
    var xrayLog by remember { mutableStateOf<String?>(null) }
    var showUrnetLog by remember { mutableStateOf(false) }
    var urnetLog by remember { mutableStateOf<String?>(null) }
    val geoState by viewModel.geoState.collectAsStateWithLifecycle()
    val geoMessage by viewModel.geoMessage.collectAsStateWithLifecycle()
    val batteryRestricted = viewModel.batteryRestricted.value

    // refresh the battery-optimization flag on every resume â€” including when
    // the user comes BACK from the settings screens, so the status column
    // flips the moment the change is applied
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                viewModel.refreshBatteryRestricted()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // which numeric editor is open (null = none)
    var editing by remember { mutableStateOf<NumField?>(null) }
    // patch 097: SNI manager sheet replaces the single-host editor
    var showSniSheet by remember { mutableStateOf(false) }
    var sniAddOpen by remember { mutableStateOf(false) }
    var sniDeleteTarget by remember { mutableStateOf<String?>(null) }
    var sniMsg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(sniMsg) { if (sniMsg != null) { delay(2500); sniMsg = null } }
    // patch 095: pickers for the aether scan mode and noize profile
    var showScanModeSheet by remember { mutableStateOf(false) }
    var showNoizeSheet by remember { mutableStateOf(false) }
    var showH3Sheet by remember { mutableStateOf(false) }  // patch 109e

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium)

        // ---------- theme (patch 340) ----------
        SectionCard(stringResource(R.string.brand_theme)) {
            ModeOption(
                title = stringResource(R.string.brand_theme_default),
                desc = stringResource(R.string.brand_theme_default_desc),
                selected = s.brandTheme == "default",
                onClick = { viewModel.setBrandTheme("default") },
            )
            // patch 342: second palette â€” glossy sharp silver over deep blue
            ModeOption(
                title = stringResource(R.string.brand_theme_blue_silver),
                desc = stringResource(R.string.brand_theme_blue_silver_desc),
                selected = s.brandTheme == "blue_silver",
                onClick = { viewModel.setBrandTheme("blue_silver") },
            )
            // patch 138: ocean palette
            ModeOption(
                title = stringResource(R.string.brand_theme_ocean),
                desc = stringResource(R.string.brand_theme_ocean_desc),
                selected = s.brandTheme == "ocean",
                onClick = { viewModel.setBrandTheme("ocean") },
            )
            // patch 138: crimson palette
            ModeOption(
                title = stringResource(R.string.brand_theme_crimson),
                desc = stringResource(R.string.brand_theme_crimson_desc),
                selected = s.brandTheme == "crimson",
                onClick = { viewModel.setBrandTheme("crimson") },
            )
            // patch 138: violet palette
            ModeOption(
                title = stringResource(R.string.brand_theme_violet),
                desc = stringResource(R.string.brand_theme_violet_desc),
                selected = s.brandTheme == "violet",
                onClick = { viewModel.setBrandTheme("violet") },
            )
            // patch 138: emerald palette
            ModeOption(
                title = stringResource(R.string.brand_theme_emerald),
                desc = stringResource(R.string.brand_theme_emerald_desc),
                selected = s.brandTheme == "emerald",
                onClick = { viewModel.setBrandTheme("emerald") },
            )
        }

        // ---------- split tunneling ----------
        SectionCard(stringResource(R.string.split_tunneling)) {
            Text(
                if (s.routingMode == RoutingMode.ONLY_SELECTED)
                    stringResource(R.string.routing_mode_only_desc)
                else
                    stringResource(R.string.routing_mode_bypass_desc),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            // full-width stacked options: bypass on top, only below
            ModeOption(
                title = stringResource(R.string.routing_mode_bypass),
                desc = stringResource(R.string.routing_mode_bypass_desc),
                selected = s.routingMode == RoutingMode.BYPASS_SELECTED,
                onClick = { viewModel.setRoutingMode(RoutingMode.BYPASS_SELECTED) },
            )
            ModeOption(
                title = stringResource(R.string.routing_mode_only),
                desc = stringResource(R.string.routing_mode_only_desc),
                selected = s.routingMode == RoutingMode.ONLY_SELECTED,
                onClick = { viewModel.setRoutingMode(RoutingMode.ONLY_SELECTED) },
            )
            ValueRow(
                title = stringResource(R.string.select_apps),
                value = stringResource(R.string.apps_count, s.selectedApps.size),
                onClick = { showAppPicker = true },
            )
            SwitchRow(stringResource(R.string.bypass_lan), null, s.bypassLan, viewModel::setBypassLan)
        }

        // ---------- DNS ----------
        SectionCard(stringResource(R.string.dns)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                listOf("cloudflare", "google", "quad9", "adguard", "custom").forEach { p ->
                    // patch 316: EXACT Select-all button recipe (312) â€” only the
                    // width differs: wrap-content so the frame hugs its text
                    val isSel = s.dnsProvider == p
                    val goldTxt = TextStyle(brush = Brush.linearGradient(
                        listOf(com.kuva.vpn.ui.theme.GoldLight, com.kuva.vpn.ui.theme.Gold)))
                    Box(
                        modifier = Modifier
                            .requiredHeight(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSel) SelBodyBrush else SolidColor(Color.White.copy(alpha = 0.06f)))
                            .border(
                                2.dp,
                                if (isSel) shimmerGoldBorder() else SolidColor(Color.White.copy(alpha = 0.15f)),
                                RoundedCornerShape(12.dp),
                            )
                            .then(if (isSel) Modifier.background(BtnGlassBrush2) else Modifier)
                            .clickable { viewModel.setDnsProvider(p) }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            p.replaceFirstChar { it.uppercase() },
                            style = if (isSel) goldTxt
                                    else LocalTextStyle.current.copy(color = Color.White),
                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (s.dnsProvider == "custom") {
                var custom by remember(s.customDns) { mutableStateOf(s.customDns) }
                OutlinedTextField(
                    value = custom,
                    onValueChange = { custom = it },
                    label = { Text(stringResource(R.string.dns_custom_hint)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                )
                TextButton(onClick = { viewModel.setCustomDns(custom) }) {
                    Text(stringResource(R.string.save),
                        color = com.kuva.vpn.ui.theme.Gold, fontWeight = FontWeight.Bold)
                }
            }
            SwitchRow(
                stringResource(R.string.dns_leak_protection),
                stringResource(R.string.dns_leak_desc),
                s.dnsLeakProtection,
                viewModel::setDnsLeak,
            )
        }

        // ---------- connection ----------
        SectionCard(stringResource(R.string.connection)) {
            SwitchRow(stringResource(R.string.auto_connect_launch), null, s.autoConnectLaunch, viewModel::setAutoLaunch)
            SwitchRow(stringResource(R.string.auto_connect_boot), null, s.autoConnectBoot, viewModel::setAutoBoot)
            SwitchRow(stringResource(R.string.auto_reconnect), null, s.autoReconnect, viewModel::setAutoReconnect)
            ValueRow(
                title = stringResource(R.string.conn_timeout),
                value = stringResource(R.string.fmt_val_sec, s.connTimeoutSec),
                onClick = { editing = NumField.TIMEOUT },
            )
            ValueRow(
                title = stringResource(R.string.retry_interval),
                value = stringResource(R.string.fmt_val_sec, s.retryIntervalSec),
                onClick = { editing = NumField.RETRY },
            )
            SwitchRow(stringResource(R.string.auto_ping), null, s.autoPingAfterImport, viewModel::setAutoPing)
            SwitchRow(
                stringResource(R.string.swift_scan),
                stringResource(R.string.swift_scan_desc),
                s.swiftScan,
                viewModel::setSwiftScan,
            )
            // psiphon on/off + exit country moved to the dashboard's quick
            // card (bottom sheet) â€” settings no longer duplicates them
            // server selection (manual/lowest ping/best performance) removed
            // by user request â€” manual profile choice is always used
        }

        // ---------- Kuva Swift (patch 216) ----------
        // anti-DPI controls in their own card, per user request; defaults
        // match the core (fragment off, noize off, SNI = core default) â€”
        // the always-on combination stalled tunnels on Hamrah-Aval
        SectionCard(stringResource(R.string.swift_settings)) {
            SwitchRow(
                stringResource(R.string.swift_fragment),
                stringResource(R.string.swift_fragment_desc),
                s.swiftFragment,
                viewModel::setSwiftFragment,
                // patch 357: fragment is a MASQUE ClientHello control â€”
                // meaningless on wireguard/gool, so it dims there too
                enabled = s.engineMode == "swift" && s.swiftTransport == "masque",
            )
            // patch 095b: gateway scan mode lives in the Kuva Swift card
            // (it is a Swift-engine setting, not a connection setting)
            ValueRow(
                title = stringResource(R.string.swift_scan_mode),
                value = swiftScanLabel(s.swiftScanMode),
                enabled = s.engineMode == "swift" && s.swiftScan,
                onClick = { showScanModeSheet = true },
            )
            // patch 095: noize became a profile picker. "auto" is the
            // per-engine default the app always shipped (masque/gool ->
            // firewall, wg -> core default); a picked value overrides all.
            ValueRow(
                title = stringResource(R.string.swift_noize),
                value = swiftNoizeLabel(s.swiftNoizeMode),
                enabled = s.engineMode == "swift",
                onClick = { showNoizeSheet = true },
            )
            // patch 224: HTTP/3 moved back above the SNI row and is now
            // dimmed when the engine is Xray â€” it only ever affects the
            // Swift core, same treatment as fragment/noize (user request:
            // "Ú©Ø§Ù…Ù„ ØºÛŒØ±ÙØ¹Ø§Ù„ Ù…Ø«Ù„ ÙØ±Ú¯Ù…Ù†Øª Ùˆ noize")
            // patch 109: h3 is now a 3-option cycler (Auto/H3/H2). Auto = h3-first
            // with the automatic h2 fallback (patch 108b4); tap cycles.
            // h2/h3 still only affect masque/gool hops â€” dim on wg (357f).
            ValueRow(
                title = stringResource(R.string.swift_h3),
                value = when (s.swiftH3Mode) {
                    "h3" -> stringResource(R.string.swift_h3_mode_h3)
                    "h2" -> stringResource(R.string.swift_h3_mode_h2)
                    else -> stringResource(R.string.swift_h3_mode_auto)
                },
                onClick = { showH3Sheet = true },
                enabled = s.engineMode == "swift" && s.swiftTransport != "wireguard",
            )
            ValueRow(
                title = stringResource(R.string.swift_sni),
                value = s.swiftSni.ifBlank { stringResource(R.string.swift_sni_default) },
                // patch 357: masque handshake SNI â€” dim on wg/gool
                enabled = s.engineMode == "swift" && s.swiftTransport == "masque",
                onClick = { showSniSheet = true },
            )
            // patch 357: wireguard persistent keepalive â€” numeric row like
            // socks port/MTU, only meaningful for wg/gool
            ValueRow(
                title = stringResource(R.string.swift_keepalive),
                value = s.swiftKeepalive.toString(),
                enabled = s.engineMode == "swift" && s.swiftTransport != "masque",
                onClick = { editing = NumField.KEEPALIVE },
            )
        }

        // ---------- security ----------
        SectionCard(stringResource(R.string.security)) {
            SwitchRow(
                stringResource(R.string.kill_switch),
                stringResource(R.string.kill_switch_desc),
                s.killSwitch,
                viewModel::setKillSwitch,
            )
            // always visible â€” the row vanishing after the setting was
            // applied left the user without any confirmation (patch 237)
            // patch 239: on MIUI the stock dialog is rerouted to PowerKeeper
            // with the package URI dropped in transit â€” it flashes and closes
            // without ever naming the app. Route the tap to the MIUI screen
            // directly (which also fixes the stock flag there); on other
            // devices the stock dialog is fine.
            ValueRow(
                stringResource(R.string.battery_optimization),
                if (batteryRestricted) stringResource(R.string.battery_state_restricted)
                else stringResource(R.string.battery_state_ok),
                onClick = {
                    if (viewModel.miuiDevice) viewModel.openMiuiBatterySettings()
                    else viewModel.openBatteryOptimizationSettings()
                },
            )
            if (viewModel.miuiDevice) {
                ValueRow(
                    stringResource(R.string.miui_battery),
                    "",
                    onClick = { viewModel.openMiuiBatterySettings() },
                )
                ValueRow(
                    stringResource(R.string.miui_autostart),
                    "",
                    onClick = { viewModel.openMiuiAutostart() },
                )
            }
            SwitchRow(
                stringResource(R.string.bypass_iran),
                stringResource(R.string.bypass_iran_desc),
                s.bypassIran,
                viewModel::setBypassIran,
            )
            SwitchRow(stringResource(R.string.ipv6), null, s.ipv6Enabled, viewModel::setIpv6)
            SwitchRow(stringResource(R.string.stats_enabled), null, s.statsEnabled, viewModel::setStats)
            SwitchRow(stringResource(R.string.notif_show_speed), null, s.showNotifSpeed, viewModel::setShowNotifSpeed)
        }

        // ---------- advanced ----------
        SectionCard(stringResource(R.string.advanced)) {
            Text(
                stringResource(R.string.advanced_desc),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ValueRow(
                title = stringResource(R.string.mtu),
                value = s.mtu.toString(),
                onClick = { editing = NumField.MTU },
            )
            ValueRow(
                title = stringResource(R.string.socks_port),
                value = s.socksPort.toString(),
                onClick = { editing = NumField.SOCKS_PORT },
            )
            ValueRow(
                title = stringResource(R.string.speed_test_limit),
                value = stringResource(R.string.fmt_val_mb, s.speedTestLimitMB),
                onClick = { editing = NumField.SPEED_LIMIT },
            )
        }

        // ---------- about ----------
        SectionCard(stringResource(R.string.about), initiallyExpanded = false) {  // patch 304: collapsed like the rest
            // patch 283: the in-app update UI lives on the dashboard
            // banner now (tap opens the Play Store page) â€” nothing here
            ValueRow(
                stringResource(R.string.geo_assets),
                stringResource(R.string.geo_check_short),
                onClick = {
                    geoSourcePick = s.geoSource
                    showGeoInfo = true
                },
            )
            geoMessage?.let { msg ->
                // patch 406: resolve the resource id in the active language
                val geoText = msg.arg?.let { arg ->
                    stringResource(msg.resId, arg)
                } ?: stringResource(msg.resId)
                Text(
                    geoText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            ValueRow(stringResource(R.string.privacy), "", onClick = { showPrivacy = true })
            // license line, same linear format as the Kuva Swift
            // attribution below (no clickable row needed)
            Text(
                "Xray-core â€” open-source under MPL-2.0.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Text(
                stringResource(R.string.about_swift_attribution),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            // patch 404: the third engine's attribution, same linear style
            Text(
                stringResource(R.string.about_urnet_attribution),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            ValueRow(stringResource(R.string.version), com.kuva.vpn.BuildConfig.VERSION_NAME, onClick = {})
            ValueRow(stringResource(R.string.telegram_channel), "@kuvaproject", onClick = {
                runCatching {
                    context.startActivity(
                        android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://t.me/kuvaproject")
                        )
                    )
                }
            })
            ValueRow(stringResource(R.string.github_repo), "github.com/kuva-project/kuva-vpn", onClick = {
                runCatching {
                    context.startActivity(
                        android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://github.com/kuva-project/kuva-vpn")
                        )
                    )
                }
            })
            ValueRow(stringResource(R.string.view_logs), "", onClick = {
                showLogPicker = true
            })
            ValueRow(stringResource(R.string.bug_report), "", onClick = {
                val ok = buildAndShareBugReport(context)
                if (!ok) {
                    android.widget.Toast.makeText(
                        context, context.getString(R.string.bug_report_failed),
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            })
        }

        // ---------- danger zone ----------
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = { showResetConfirm = true }) {
            Text(stringResource(R.string.reset_settings), color = StatusRed,
                fontSize = 16.sp)
        }
        TextButton(onClick = viewModel::clearCache) {
            Text(stringResource(R.string.clear_cache), color = StatusRed,
                fontSize = 16.sp)
        }
        Spacer(Modifier.height(32.dp))
    }

    // ---------- dialogs ----------
    if (showAppPicker) {
        AppPickerScreen(
            selected = s.selectedApps,
            onConfirm = {
                viewModel.setSelectedApps(it)
                showAppPicker = false
            },
            onDismiss = { showAppPicker = false },
        )
    }
    if (showGeoInfo) {
        AlertDialog(
            onDismissRequest = { showGeoInfo = false },
            title = { Text(stringResource(R.string.geo_assets)) },
            text = {
                Column {
                    Text(
                        "geoip:  " + geoState.geoip.ifBlank { "bundled" },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "geosite: " + geoState.geosite.ifBlank { "bundled" },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (geoState.source.isNotBlank()) {
                        Text(
                            "source: " + geoState.source,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    // selectable source repo (radio list, like v2rayNG's
                    // asset sources): picked with "Update", remembered in
                    // DataStore so later updates reuse it
                    Text(
                        stringResource(R.string.geo_source),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    com.kuva.vpn.core.engine.GeoUpdater.SOURCES.forEach { src ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { geoSourcePick = src }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = geoSourcePick == src,
                                onClick = { geoSourcePick = src },
                            )
                            Text(src, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.geo_assets_desc),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showGeoInfo = false
                    if (geoSourcePick != s.geoSource) {
                        viewModel.setGeoSource(geoSourcePick)
                    }
                    viewModel.updateGeo()
                }) { Text(stringResource(R.string.geo_update)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showGeoInfo = false
                    viewModel.resetGeo()
                }) { Text(stringResource(R.string.geo_reset)) }
            },
        )
    }

    if (showLogPicker) {
        AlertDialog(
            onDismissRequest = { showLogPicker = false },
            title = { Text(stringResource(R.string.view_logs)) },
            text = {
                Column {
                    TextButton(onClick = {
                        showLogPicker = false
                        showXrayLog = true
                    }) { Text(stringResource(R.string.log_pick_xray),
                        color = com.kuva.vpn.ui.theme.Gold, fontWeight = FontWeight.Bold) }
                    TextButton(onClick = {
                        showLogPicker = false
                        showSwiftLog = true
                    }) { Text(stringResource(R.string.log_pick_swift),
                        color = com.kuva.vpn.ui.theme.Gold, fontWeight = FontWeight.Bold) }
                        TextButton(onClick = {
                            showLogPicker = false
                            showUrnetLog = true
                        }) { Text(stringResource(R.string.log_pick_urnet),
                            color = com.kuva.vpn.ui.theme.Gold, fontWeight = FontWeight.Bold) }
                }
            },
            confirmButton = {},
        )
    }
    if (showXrayLog) {
        LogViewerDialog(
            title = stringResource(R.string.view_xray_log),
            emptyText = stringResource(R.string.xray_log_empty),
            log = xrayLog,
            onLoad = { xrayLog = viewModel.xrayLogText() },
            onShare = { shareLogOrToast(context, viewModel.coreLogSnapshot(), R.string.no_core_log) },
            onDismiss = { showXrayLog = false; xrayLog = null },
        )
    }
    if (showSwiftLog) {
        LogViewerDialog(
            title = stringResource(R.string.view_swift_log),
            emptyText = stringResource(R.string.swift_log_empty),
            log = swiftLog,
            onLoad = { swiftLog = viewModel.swiftLogText() },
            onShare = { shareLogOrToast(context, viewModel.swiftLogSnapshot(), R.string.no_swift_log) },
            onDismiss = { showSwiftLog = false; swiftLog = null },
        )
    }
    if (showUrnetLog) {
        LogViewerDialog(
            title = stringResource(R.string.log_pick_urnet),
            emptyText = stringResource(R.string.no_core_log),
            log = urnetLog,
            onLoad = { urnetLog = viewModel.urnetLogText() },
            onShare = { shareLogOrToast(context, viewModel.urnetLogSnapshot(), R.string.no_core_log) },
            onDismiss = { showUrnetLog = false; urnetLog = null },
        )
    }
    if (showPrivacy) {
        PrivacyPolicyDialog(onClose = { showPrivacy = false })
    }
    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(stringResource(R.string.reset_settings)) },
            text = { Text(stringResource(R.string.reset_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.resetSettings()
                    showResetConfirm = false
                }) { Text(stringResource(R.string.save), color = com.kuva.vpn.ui.theme.Gold, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(stringResource(R.string.close))
                }
            },
        )
    }
    editing?.let { field ->
        val row = when (field) {
            NumField.TIMEOUT -> PreferenceRow(
                stringResource(R.string.conn_timeout), s.connTimeoutSec, 5..120, R.string.fmt_val_sec,
            )
            NumField.RETRY -> PreferenceRow(
                stringResource(R.string.retry_interval), s.retryIntervalSec, 1..60, R.string.fmt_val_sec,
            )
            NumField.MTU -> PreferenceRow(
                stringResource(R.string.mtu), s.mtu, 1280..16000, R.string.edit_value,
            )
            NumField.SOCKS_PORT -> PreferenceRow(
                stringResource(R.string.socks_port), s.socksPort, 1024..65535, R.string.edit_value,
            )
            NumField.SPEED_LIMIT -> PreferenceRow(
                stringResource(R.string.speed_test_limit), s.speedTestLimitMB, 1..500, R.string.fmt_val_mb,
            )
            // patch 357: wireguard keepalive, seconds 2..60 (aether --keepalive)
            NumField.KEEPALIVE -> PreferenceRow(
                stringResource(R.string.swift_keepalive), s.swiftKeepalive, 2..60, R.string.fmt_val_sec,
            )
        }
        NumberEditDialog(
            title = row.title,
            initial = row.value,
            range = row.range,
            unit = stringResource(row.unitRes, row.value),
            onConfirm = {
                when (field) {
                    NumField.TIMEOUT -> viewModel.setConnTimeout(it)
                    NumField.RETRY -> viewModel.setRetryInterval(it)
                    NumField.MTU -> viewModel.setMtu(it)
                    NumField.SOCKS_PORT -> viewModel.setSocksPort(it)
                    NumField.SPEED_LIMIT -> viewModel.setSpeedLimit(it)
                    NumField.KEEPALIVE -> viewModel.setSwiftKeepalive(it)
                }
            },
            onDismiss = { editing = null },
        )
    }
    // patch 097: SNI manager sheet â€” Default + saved hosts + add/remove
    if (showSniSheet) {
        SniManagerSheet(
            active = s.swiftSni,
            saved = s.swiftSniList,
            msg = sniMsg,
            onSelect = { viewModel.setSwiftSniWithRestart(it) },
            onRemove = { sniDeleteTarget = it },
            onAddClick = { sniAddOpen = true },
            onDismiss = { showSniSheet = false },
        )
    }
    if (sniAddOpen) {
        TextEditDialog(
            title = stringResource(R.string.swift_sni_add),
            initial = "",
            placeholder = "www.cloudflare.com",
            hint = stringResource(R.string.swift_sni_hint),
            onConfirm = { host ->
                sniAddOpen = false
                viewModel.addSwiftSni(host) { res -> sniMsg = res }
            },
            onDismiss = { sniAddOpen = false },
        )
    }
    sniDeleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { sniDeleteTarget = null },
            title = { Text(stringResource(R.string.sni_delete_title)) },
            text = { Text(target) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.removeSwiftSni(target)
                    sniDeleteTarget = null
                }) { Text(stringResource(R.string.sni_delete_yes)) }
            },
            dismissButton = {
                TextButton(onClick = { sniDeleteTarget = null }) {
                    Text(androidx.compose.ui.res.stringResource(android.R.string.cancel))
                }
            },
        )
    }
    // patch 095: scan-mode + noize-profile pickers (radio dialogs, the same
    // pattern as the SNI editor â€” no new screen, no desktop-style form)
    if (showScanModeSheet) {
        OptionPickerDialog(
            title = stringResource(R.string.swift_scan_mode),
            options = swiftScanOptions(),
            selected = s.swiftScanMode,
            onSelect = { viewModel.setSwiftScanMode(it); showScanModeSheet = false },
            onDismiss = { showScanModeSheet = false },
        )
    }
    if (showNoizeSheet) {
        OptionPickerDialog(
            title = stringResource(R.string.swift_noize),
            options = swiftNoizeOptions(),
            selected = s.swiftNoizeMode,
            onSelect = { viewModel.setSwiftNoizeMode(it); showNoizeSheet = false },
            onDismiss = { showNoizeSheet = false },
        )
    }
    if (showH3Sheet) {
        OptionPickerDialog(
            title = stringResource(R.string.swift_h3),
            options = swiftH3Options(),
            selected = s.swiftH3Mode,
            onSelect = { viewModel.setSwiftH3Mode(it); showH3Sheet = false },
            onDismiss = { showH3Sheet = false },
        )
    }
}

/** Identifies which numeric setting is being edited. */
private enum class NumField { TIMEOUT, RETRY, MTU, SOCKS_PORT, SPEED_LIMIT, KEEPALIVE }

/** Small holder for the dialog config. */
private data class PreferenceRow(val title: String, val value: Int, val range: IntRange, val unitRes: Int)

/** Free-text editor (patch 216: custom MASQUE SNI). Blank confirm = reset. */
@Composable
private fun TextEditDialog(
    title: String,
    initial: String,
    placeholder: String,
    hint: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                placeholder = { Text(placeholder) },
                supportingText = { Text(hint) },
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(text)
                    onDismiss()
                },
            ) { Text(stringResource(R.string.save), color = com.kuva.vpn.ui.theme.Gold, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close), color = com.kuva.vpn.ui.theme.Gold) }
        },
    )
}

@Composable
private fun NumberEditDialog(
    title: String,
    initial: Int,
    range: IntRange,
    unit: String,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial.toString()) }
    val parsed = text.toIntOrNull()
    val valid = parsed != null && parsed in range
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter { c -> c.isDigit() } },
                singleLine = true,
                suffix = { if (unit.isNotEmpty()) Text(unit) },
                isError = !valid,
                supportingText = {
                    if (!valid) {
                        Text(stringResource(R.string.invalid_value_hint, range.first, range.last))
                    }
                },
            )
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    parsed?.let { onConfirm(it) }
                    onDismiss()
                },
            ) { Text(stringResource(R.string.save), color = com.kuva.vpn.ui.theme.Gold, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close), color = com.kuva.vpn.ui.theme.Gold) }
        },
    )
}

/**
 * Icon-only log-dialog button: outlined pill in the light neon purple
 * accent (variant 3 from the mockup). Icon paints the whole label, so
 * text can never clip or wrap.
 */
@Composable
private fun LogActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(width = 56.dp, height = 44.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(24.dp),
            tint = com.kuva.vpn.ui.theme.Gold,  // patch 319: brand gold
        )
    }
}

/**
 * Shared log viewer dialog (Xray and Swift): monospace tail of the log with
 * Share / Refresh / Close. `onLoad` runs on first show and on Refresh.
 */
@Composable
private fun LogViewerDialog(
    title: String,
    emptyText: String,
    log: String?,
    onLoad: suspend () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // first open (log == null) triggers the load; Refresh relaunches it
    LaunchedEffect(log) { if (log == null) onLoad() }
    val clipboard = LocalClipboardManager.current
    val scroll = rememberScrollState()
    // auto-scroll to the END of the log: the latest lines are what matter
    LaunchedEffect(log, scroll.maxValue) {
        scroll.scrollTo(scroll.maxValue)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, modifier = Modifier.weight(1f))
                // X close icon at the top of the dialog
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(R.string.close),
                    )
                }
            }
        },
        text = {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(340.dp),
            ) {
                when {
                    log == null -> Text(
                        emptyText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    else -> androidx.compose.foundation.text.selection.SelectionContainer {
                        Text(
                            log,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.verticalScroll(scroll),
                        )
                    }
                }
            }
        },
        confirmButton = {
            // buttons wrap their own text, centered in one row â€”
            // each label is always fully visible on a single line
            Row(
                horizontalArrangement =
                    Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth(),
            ) {
                // Share: box with up arrow (user-chosen IosShare icon)
                LogActionButton(
                    Icons.Filled.IosShare,
                    stringResource(R.string.swift_log_share),
                    onClick = onShare,
                )
                LogActionButton(
                    Icons.Filled.Refresh,
                    stringResource(R.string.swift_log_refresh),
                    onClick = { scope.launch { onLoad() } },
                )
                // Copy replaces the old Close button: one tap copies the
                // whole log text; the X icon above closes the dialog
                LogActionButton(
                    Icons.Filled.ContentCopy,
                    stringResource(R.string.log_copy),
                    onClick = { clipboard.setText(AnnotatedString(log ?: "")) },
                )
            }
        },
    )
}

/** Shares a log file URI, or toasts when there is nothing to share yet. */
private fun shareLogOrToast(
    context: android.content.Context,
    uri: android.net.Uri?,
    noLogRes: Int,
) {
    if (uri != null) {
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_STREAM, uri)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(android.content.Intent.createChooser(intent, null))
    } else {
        android.widget.Toast.makeText(
            context, noLogRes, android.widget.Toast.LENGTH_SHORT).show()
    }
}

/** Grouped settings card with a small muted title at the top. */
@Composable
private fun SectionCard(
    title: String,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    // collapsed by default: only the title is visible; tapping the title row
    // expands the card contents, tapping again collapses them
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val chevronRotation by animateFloatAsState(
        // expanded: point down; collapsed: point toward the text start
        // edge â€” right in English, left in Persian
        targetValue = if (expanded) 0f else if (rtl) 90f else -90f,
        animationSpec = tween(200),
    )
    // patch 299: brand-gold section titles (gradient, matching the metal buttons)
    val titleBrush = Brush.linearGradient(listOf(com.kuva.vpn.ui.theme.GoldLight, com.kuva.vpn.ui.theme.Gold))
    val titleColor = com.kuva.vpn.ui.theme.Gold
    Spacer(Modifier.height(16.dp))
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.10f)),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = titleColor,
                    modifier = Modifier
                        .size(22.dp)
                        .rotate(chevronRotation),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium.copy(brush = titleBrush),
                    fontWeight = FontWeight.Bold,
                )
            }
            if (expanded) {
                Spacer(Modifier.height(6.dp))
                content()
            }
        }
    }
}

/** Full-width routing-mode option row with radio indicator. */
// ---- patch 301: metal visuals shared by selected routing options / DNS chips ----
private val BtnGlassBrush2 = Brush.verticalGradient(
    0f to Color.White.copy(alpha = 0.12f),
    0.35f to Color.White.copy(alpha = 0.04f),
    0.6f to Color.Transparent,
)

private val SelBodyBrush: Brush get() = Brush.linearGradient(
    0f to com.kuva.vpn.ui.theme.ForestGreenSoft,
    0.55f to com.kuva.vpn.ui.theme.ForestGreen,
    1f to com.kuva.vpn.ui.theme.ForestGreenDeep,
    start = androidx.compose.ui.geometry.Offset(300f, 0f),
    end = androidx.compose.ui.geometry.Offset(0f, 300f),
)

@Composable
private fun shimmerGoldBorder(): Brush {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "goldOrbit")
    val angle by t.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(
                3000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart,
        ),
        label = "goldAngle",
    )
    val dim = com.kuva.vpn.ui.theme.Gold.copy(alpha = 0.55f)
    val head = com.kuva.vpn.ui.theme.GoldLight
    val core = com.kuva.vpn.ui.theme.ShimmerCore
    val a = angle / 360f
    val base = listOf(
        0.00f to dim, 0.89f to dim,
        0.92f to head.copy(alpha = 0.9f),
        0.94f to core,
        0.96f to head.copy(alpha = 0.9f),
        0.99f to dim, 1.00f to dim,
    )
    val stops = base.map { (s, c) -> ((s + a) % 1f) to c }.sortedBy { it.first }
    return Brush.sweepGradient(colorStops = stops.toTypedArray())
}

@Composable
private fun ModeOption(
    title: String,
    desc: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .then(if (selected) Modifier.background(SelBodyBrush) else Modifier),
        colors = CardDefaults.cardColors(
            // patch 301: selected option = metal green body + orbiting gold rim
            containerColor = if (selected) Color.Transparent else Color.White.copy(alpha = 0.06f),
        ),
        border = if (selected) BorderStroke(1.5.dp, shimmerGoldBorder()) else null,
        shape = RoundedCornerShape(14.dp),
    ) {
        Row(
            Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    desc,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            RadioButton(
                selected = selected,
                onClick = null,
                colors = RadioButtonDefaults.colors(
                    selectedColor = com.kuva.vpn.ui.theme.Gold,
                ),
            )
        }
    }
}

/** Inner sub-title (theme / language / auto-select mode). */
@Composable
private fun CardTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun SwitchRow(
    title: String,
    desc: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .alpha(if (enabled) 1f else 0.45f),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (desc != null) {
                Text(
                    desc,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // patch 321: real sliding switch â€” green-gradient track with an
        // animated rotating gold border (same shimmer as the buttons),
        // and a gold thumb that actually slides left/right
        val thumbStart by animateDpAsState(
            targetValue = if (checked) 24.dp else 4.dp,
            animationSpec = tween(200),
            label = "kuvaSwitchSlide",
        )
        Box(
            modifier = Modifier
                .size(width = 52.dp, height = 32.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (checked)
                        Brush.linearGradient(
                            listOf(com.kuva.vpn.ui.theme.ForestGreenSoft, com.kuva.vpn.ui.theme.ForestGreen, com.kuva.vpn.ui.theme.ForestGreenDeep)
                        )
                    else
                        SolidColor(MaterialTheme.colorScheme.surfaceVariant)
                )
                .border(
                    2.dp,
                    if (checked) shimmerGoldBorder()
                    else SolidColor(Color.White.copy(alpha = 0.12f)),
                    RoundedCornerShape(16.dp),
                )
                .clickable(enabled = enabled) { onChange(!checked) },
        ) {
            // sliding gold thumb
            Box(
                modifier = Modifier
                    .padding(start = thumbStart)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(
                        if (checked)
                            Brush.linearGradient(listOf(com.kuva.vpn.ui.theme.GoldLight, com.kuva.vpn.ui.theme.Gold))
                        else
                            SolidColor(MaterialTheme.colorScheme.outline)
                    )
                    .border(1.dp, SolidColor(com.kuva.vpn.ui.theme.ForestGreenDeep.copy(alpha = 0.35f)), CircleShape)
                    .align(Alignment.CenterStart),
            ) {}
        }
    }
}

@Composable
private fun ValueRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    // patch 357: dim rows that do not apply to the active transport;
    // ALWAYS pass this named (enabled = ...) â€” trailing lambda binds to the
    // LAST parameter, so onClick must stay last for old call sites
    enabled: Boolean = true,
) {
    Row(
        Modifier
            .fillMaxWidth()
            // patch 365: dim rows whose condition doesn't apply (keepalive
            // on MASQUE, SNI on wg/gool, ...) â€” same 0.45 as SwitchRow
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        if (value.isNotEmpty()) {
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(140.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
            )
        }
    }
}


/**
 * Bug-report bundle: app/device info + the last core logs, zipped into
 * cache/exports (already exposed through the FileProvider) and handed to
 * the system share sheet (Telegram, email, ...). Nothing is uploaded by
 * the app itself â€” the user picks the destination and sees what is sent.
 * Logs are trimmed to their last 400 KB so the zip stays small.
 */
/**
 * Reads the recent system log buffer and extracts lines related to a crash
 * of this app. Native fatal signals (SIGSEGV/SIGABRT inside libaether.so /
 * libxray.so) kill the process without ever reaching the Java uncaught-
 * exception handler, so files/crash/ stays empty in those cases â€” but the
 * dying process itself logs "Fatal signal ..." (libc tag) before it dies,
 * which IS visible to a later launch of the same app. We keep those lines
 * plus ~60 lines of surrounding context (Java FATAL EXCEPTION traces and
 * everything the app itself logged) and trim the rest. Empty result when
 * logcat is unavailable or nothing relevant is found.
 */
private fun collectNativeCrashLog(context: android.content.Context): String {
    return runCatching {
        val pkg = context.packageName
        val proc = ProcessBuilder("logcat", "-d", "-t", "4000", "-v", "time")
            .redirectErrorStream(true)
            .start()
        val text = proc.inputStream.bufferedReader().readText()
        proc.waitFor()
        val lines = text.lines()
        val keep = BooleanArray(lines.size)
        val seeds = listOf(pkg, "Fatal signal", "FATAL EXCEPTION", "libc:")
        lines.forEachIndexed { i, ln ->
            if (seeds.any { ln.contains(it) }) {
                // keep the seed line plus the following context window
                // (covers the whole tombstone backtrace that follows it)
                val end = minOf(lines.size, i + 61)
                for (j in i until end) keep[j] = true
            }
        }
        buildString {
            appendLine("=== logcat crash evidence (filtered, last 4000 lines) ===")
            lines.forEachIndexed { i, ln -> if (keep[i]) appendLine(ln) }
        }.toString()
    }.getOrDefault("")
}

private fun buildAndShareBugReport(context: android.content.Context): Boolean {
    return runCatching {
        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val out = File(outDir, "kuva_report.zip")
        java.util.zip.ZipOutputStream(out.outputStream().buffered()).use { z ->
            fun put(name: String, text: String, maxBytes: Int = 400_000) {
                if (text.isEmpty()) return
                val bytes = text.toByteArray(Charsets.UTF_8)
                val trimmed = if (bytes.size > maxBytes)
                    bytes.copyOfRange(bytes.size - maxBytes, bytes.size)
                else bytes
                z.putNextEntry(java.util.zip.ZipEntry(name))
                z.write(trimmed)
                z.closeEntry()
            }
            val info = buildString {
                appendLine("KUVAVpn bug report")
                appendLine(
                    "time: " + java.text.SimpleDateFormat(
                        "yyyy-MM-dd HH:mm:ss", java.util.Locale.US
                    ).format(java.util.Date())
                )
                appendLine(
                    "app: " + context.packageName +
                        " v" + com.kuva.vpn.BuildConfig.VERSION_NAME +
                        " (" + com.kuva.vpn.BuildConfig.VERSION_CODE + ")"
                )
                appendLine(
                    "device: " + android.os.Build.MANUFACTURER + " " +
                        android.os.Build.MODEL +
                        " (Android " + android.os.Build.VERSION.RELEASE +
                        ", SDK " + android.os.Build.VERSION.SDK_INT + ")"
                )
            }
            put("info.txt", info)
            File(context.filesDir, "swift/swift.log").takeIf { it.exists() }
                ?.let { put("swift.log", it.readText()) }
File(context.filesDir, "urnet/urnet.log").takeIf { it.exists() }
?.let { put("urnet.log", it.readText()) }
            File(context.cacheDir, "logs/xray.log").takeIf { it.exists() }
                ?.let { put("xray.log", it.readText()) }
            // native-crash evidence recovered from the system log buffer
            // ("Fatal signal" lines are logged by the dying process itself
            // and survive a restart â€” see collectNativeCrashLog doc)
            put("logcat_crash.txt", collectNativeCrashLog(context))
            // persisted uncaught-exception logs (written by the crash handler
            // in KuvaApplication) â€” newest first, max 3 files
            File(context.filesDir, "crash").listFiles()
                ?.sortedByDescending { it.name }
                ?.take(3)
                ?.forEach { f ->
                    runCatching { put("crashes/" + f.name, f.readText()) }
                }
        }
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context, context.packageName + ".fileprovider", out
        )
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(android.content.Intent.EXTRA_STREAM, uri)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(android.content.Intent.createChooser(send, null))
        true
    }.getOrDefault(false)
}


// patch 095b: option lists are string resources â€” the labels follow the
// app language (user: Persian text must not appear in the English UI)
@Composable
private fun swiftH3Options(): List<Triple<String, String, String>> = listOf(
    Triple("auto", stringResource(R.string.swift_h3_mode_auto), stringResource(R.string.swift_h3_mode_auto_desc)),
    Triple("h3", stringResource(R.string.swift_h3_mode_h3), stringResource(R.string.swift_h3_mode_h3_desc)),
    Triple("h2", stringResource(R.string.swift_h3_mode_h2), stringResource(R.string.swift_h3_mode_h2_desc)),
)

@Composable
private fun swiftScanOptions(): List<Triple<String, String, String>> = listOf(
    Triple("balanced", stringResource(R.string.scan_mode_balanced), stringResource(R.string.scan_mode_balanced_desc)),
    Triple("turbo", stringResource(R.string.scan_mode_turbo), stringResource(R.string.scan_mode_turbo_desc)),
    Triple("thorough", stringResource(R.string.scan_mode_thorough), stringResource(R.string.scan_mode_thorough_desc)),
    Triple("stealth", stringResource(R.string.scan_mode_stealth), stringResource(R.string.scan_mode_stealth_desc)),
    Triple("ironclad", stringResource(R.string.scan_mode_ironclad), stringResource(R.string.scan_mode_ironclad_desc)),
)

@Composable
private fun swiftNoizeOptions(): List<Triple<String, String, String>> = listOf(
    Triple("auto", stringResource(R.string.noize_mode_auto), stringResource(R.string.noize_mode_auto_desc)),
    Triple("firewall", stringResource(R.string.noize_mode_firewall), stringResource(R.string.noize_mode_firewall_desc)),
    Triple("gfw", stringResource(R.string.noize_mode_gfw), stringResource(R.string.noize_mode_gfw_desc)),
    Triple("aggressive", stringResource(R.string.noize_mode_aggressive), stringResource(R.string.noize_mode_aggressive_desc)),
    Triple("balanced", stringResource(R.string.noize_mode_balanced), stringResource(R.string.noize_mode_balanced_desc)),
    Triple("light", stringResource(R.string.noize_mode_light), stringResource(R.string.noize_mode_light_desc)),
    Triple("off", stringResource(R.string.noize_mode_off), stringResource(R.string.noize_mode_off_desc)),
)

@Composable
private fun swiftScanLabel(mode: String): String =
    swiftScanOptions().firstOrNull { it.first == mode }?.second ?: mode

@Composable
private fun swiftNoizeLabel(mode: String): String =
    swiftNoizeOptions().firstOrNull { it.first == mode }?.second ?: mode

/** patch 095: radio-list picker (same dialog pattern as the SNI editor). */
@Composable
private fun OptionPickerDialog(
    title: String,
    options: List<Triple<String, String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (value, label, desc) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(value) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                                                // patch 109f: picker dot = the app standard radio
                        // (same as SheetRadioRow / country sheet since 096b):
                        // selected = animated gold orbit ring around a
                        // green-gradient core; unselected = thin gray ring
                        val orbitBrush = if (value == selected) shimmerGoldBorder() else null
                        val coreBrush = androidx.compose.ui.graphics.Brush.linearGradient(
                            listOf(
                                com.kuva.vpn.ui.theme.ForestGreenSoft,
                                com.kuva.vpn.ui.theme.ForestGreen,
                                com.kuva.vpn.ui.theme.ForestGreenDeep,
                            ),
                        )
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .drawBehind {
                                    if (orbitBrush != null) {
                                        drawCircle(
                                            brush = orbitBrush,
                                            style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()),
                                        )
                                        drawCircle(
                                            brush = coreBrush,
                                            radius = (size.minDimension / 2f - 4.dp.toPx()).coerceAtLeast(0f),
                                        )
                                    } else {
                                        drawCircle(
                                            color = Color.White.copy(alpha = 0.35f),
                                            radius = size.minDimension / 2f - 1.dp.toPx(),
                                            style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()),
                                        )
                                    }
                                },
                        )
                        Column(Modifier.padding(start = 8.dp)) {
                            Text(label, style = LocalTextStyle.current, color = if (value == selected) com.kuva.vpn.ui.theme.Gold else androidx.compose.material3.MaterialTheme.colorScheme.onSurface)
                            Text(
                                desc,
                                style = LocalTextStyle.current,
                                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(androidx.compose.ui.res.stringResource(android.R.string.cancel)) }
        },
    )
}

// patch 097: SNI manager bottom sheet â€” Default row, saved hosts with a
// delete action, an add row, and a transient rejection message.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SniManagerSheet(
    active: String,
    saved: List<String>,
    msg: String?,
    onSelect: (String) -> Unit,
    onRemove: (String) -> Unit,
    onAddClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                stringResource(R.string.swift_sni),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            msg?.let {
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(
                        when (it) {
                            "exists" -> R.string.sni_exists
                            "full" -> R.string.sni_full
                            else -> R.string.sni_invalid
                        }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFE53935),
                )
            }
            Spacer(Modifier.height(10.dp))
            SheetRadioRow(
                selected = active.isBlank(),
                label = stringResource(R.string.swift_sni_default),
                leading = "\uD83C\uDF0D",
                onClick = { onSelect("") },
                removable = false,
                onRemove = {},
            )
            saved.forEach { host ->
                SheetRadioRow(
                    selected = active.equals(host, ignoreCase = true),
                    label = host,
                    leading = "",
                    onClick = { onSelect(host) },
                    removable = true,
                    onRemove = { onRemove(host) },
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(onClick = onAddClick)
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("+", style = MaterialTheme.typography.titleMedium, color = com.kuva.vpn.ui.theme.GoldLight)
                Spacer(Modifier.width(12.dp))
                Text(
                    stringResource(R.string.swift_sni_add),
                    style = MaterialTheme.typography.bodyLarge,
                    color = com.kuva.vpn.ui.theme.GoldLight,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun SheetRadioRow(
    selected: Boolean,
    label: String,
    leading: String,
    onClick: () -> Unit,
    removable: Boolean,
    onRemove: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 097b: the picker dot is the app's standard radio (patch 372-a,
        // same as the dashboard sheets since 096b) â€” selected = animated
        // gold orbit ring (shimmerGoldBorder comet) around a green-gradient
        // core; unselected = thin gray ring
        val orbitBrush = if (selected) shimmerGoldBorder() else null
        val coreBrush = androidx.compose.ui.graphics.Brush.linearGradient(
            listOf(
                com.kuva.vpn.ui.theme.ForestGreenSoft,
                com.kuva.vpn.ui.theme.ForestGreen,
                com.kuva.vpn.ui.theme.ForestGreenDeep,
            ),
        )
        Box(
            modifier = Modifier
                .size(20.dp)
                .drawBehind {
                    if (selected && orbitBrush != null) {
                        drawCircle(
                            brush = orbitBrush,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()),
                        )
                        drawCircle(
                            brush = coreBrush,
                            radius = (size.minDimension / 2f - 4.dp.toPx()).coerceAtLeast(0f),
                        )
                    } else {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.35f),
                            radius = size.minDimension / 2f - 1.dp.toPx(),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()),
                        )
                    }
                },
        )
        Spacer(Modifier.width(12.dp))
        if (leading.isNotEmpty()) {
            Text(leading, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.width(10.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            color = if (selected) com.kuva.vpn.ui.theme.Gold else Color.White.copy(alpha = 0.85f),
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
        Spacer(Modifier.weight(1f))
        if (removable) {
            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.55f),
                )
            }
        }
    }
}
