@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.kuva.vpn.ui.freecfg // KUVA-P142

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.Image
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.ui.composed
import androidx.compose.material3.TabPosition
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kuva.vpn.R
import com.kuva.vpn.domain.model.Profile
import com.kuva.vpn.util.Formatters
import kotlin.math.roundToInt
import com.kuva.vpn.ui.theme.PurpleGradientEnd
import com.kuva.vpn.ui.theme.VlessBlue
import com.kuva.vpn.ui.theme.AccentBlue
import com.kuva.vpn.ui.theme.TrojanOrange
import com.kuva.vpn.ui.theme.TrojanOrangeLight
import com.kuva.vpn.ui.theme.SsGreen
import com.kuva.vpn.ui.theme.SuccessGreen
import com.kuva.vpn.ui.theme.SuccessGreenDeep
import com.kuva.vpn.ui.theme.WarnAmber
import com.kuva.vpn.ui.theme.StatusRed
import com.kuva.vpn.ui.theme.DangerLight
import com.kuva.vpn.ui.theme.NeonPurple
import com.kuva.vpn.ui.theme.pingColor

/**
 * Free configs screen with two panes:
 *  - SEARCH (workshop): find configs, ping them, move the alive ones to the
 *    vault (dead ones are deleted in the same action). Rows are display-only.
 *  - VAULT: the real storage. Tap = select for the dashboard, per-row
 *    share/speed/delete buttons, swipe left = delete, swipe right = ping.
 */
@Composable
fun FreeConfigsScreen(viewModel: FreeConfigViewModel = hiltViewModel()) {
    val searchProfiles by viewModel.searchProfiles.collectAsStateWithLifecycle()
    val vaultProfiles by viewModel.vaultProfiles.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val selectedId by viewModel.selectedId.collectAsStateWithLifecycle()
    val connState by viewModel.connectionState.collectAsStateWithLifecycle()
    val engineMode by viewModel.engineMode.collectAsStateWithLifecycle()
    val testingSpeed by viewModel.testingSpeed.collectAsStateWithLifecycle()
    val singlePinging by viewModel.singlePinging.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    // color hint for the status banner: "undo" = dark delete banner, null = default look
    var bannerKind by remember { mutableStateOf<String?>(null) }
    val speedDoneFmt = stringResource(R.string.speed_test_done)
    val speedZeroMsg = stringResource(R.string.speed_test_zero)
    LaunchedEffect(Unit) {
        viewModel.speedEvents.collect { ev ->
            when (ev) {
                is FreeConfigViewModel.SpeedEvent.Done ->
                    snackbarHostState.showSnackbar(
                        if (ev.downKbps > 0) String.format(speedDoneFmt,
                            com.kuva.vpn.util.Formatters.speed((ev.downKbps * 1000).toLong()))
                        else speedZeroMsg
                    )
            }
        }
    }
    // undo snackbar: delete is held in memory; Undo restores it, otherwise dropped
    val undoFmt = stringResource(R.string.undo_deleted_config)
    val undoLabel = stringResource(R.string.undo)
    LaunchedEffect(Unit) {
        viewModel.undoEvents.collect { ev ->
            when (ev) {
                FreeConfigViewModel.UndoEvent.DeletedOne -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    bannerKind = "undo"
                    // delete stays undoable for 4 s, then the stash is dropped
                    val r = kotlinx.coroutines.withTimeoutOrNull(4000L) {
                        snackbarHostState.showSnackbar(
                            undoFmt, actionLabel = undoLabel, duration = SnackbarDuration.Indefinite)
                    }
                    bannerKind = null
                    if (r == SnackbarResult.ActionPerformed) viewModel.undoDelete() else viewModel.discardUndo()
                }
            }
        }
    }
    // patch 287 + 142h: ONLY Xray is config-bound — Swift AND URNet tunnels
    // carry no config, so no row may look connected while they run
    val connectedId = (connState as? com.kuva.vpn.domain.model.ConnectionState.Connected)?.profileId
        ?.takeIf { engineMode == "xray" }
    val builder = remember { com.kuva.vpn.core.config.builder.ShareLinkBuilder() }
    var shareLink by remember { mutableStateOf<String?>(null) }
    var showSources by remember { mutableStateOf(false) }
    val tab by viewModel.tab.collectAsStateWithLifecycle()

    if (showSources) {
        SourcesDialog(viewModel = viewModel, onDismiss = { showSources = false })
    }

    Scaffold(snackbarHost = { UndoBannerHost(snackbarHostState, bannerKind) }, containerColor = Color.Transparent) { innerPad ->
    Column(Modifier.fillMaxSize().padding(innerPad).padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.nav_free),
            style = MaterialTheme.typography.headlineMedium,
            // page title: right-aligned ONLY in Persian, left in English
            modifier = Modifier.fillMaxWidth(),
            textAlign = if (androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "fa")
                androidx.compose.ui.text.style.TextAlign.End
            else androidx.compose.ui.text.style.TextAlign.Start,
        )
        // patch 142d: same title-to-buttons spacing as MyConfigs — a
        // transparent subtitle line keeps the exact same line height
        Text(
            stringResource(R.string.my_configs_protected),
            style = MaterialTheme.typography.labelSmall,
            color = Color.Transparent,
        )
        Spacer(Modifier.height(8.dp))

        // ---- pane switch (neon orange labels + indicator) ----
        val neon = Color(0xFFFF6D00)
        // patch 142: language flag for the merged tab, section headers and
        // the status bar (the old inner isFa inside the empty-state item
        // shadows this one harmlessly)
        val isFa = androidx.compose.ui.platform.LocalConfiguration.current
            .locales[0].language == "fa"
        // patch 359: swipe between the two tabs — both panes live in a
        // HorizontalPager, so dragging the screen moves them TOGETHER (glued
        // panes, exactly like flipping browser tabs). Tab taps page via
        // animateScrollToPage; the ViewModel tab syncs from the DRAGGED page
        // the moment the drag crosses halfway (currentPage flips early), so
        // the progress line and workflow stage switch along with the drag.
        val dragScope = rememberCoroutineScope()
        val pagerState = rememberPagerState(initialPage = tab, pageCount = { 1 })
        LaunchedEffect(pagerState.currentPage) {
            if (viewModel.tab.value != pagerState.currentPage)
                viewModel.setTab(pagerState.currentPage)
        }

        // ---- live progress line, shown ONLY while search/ping is running ----
        // patch 268: the two tabs are separate worlds — the panel belongs to
        // the tab that STARTED the run (search=0, vault=1, mine=other screen)
        val ownerTab = when (progress.runOwner) { "search" -> 0; "vault" -> 1; else -> -1 }
        if (progress.running && progress.stage.isEmpty() && tab == ownerTab) {
            if (progress.phase == "ping") {
                // part 1: plain remaining text; part 2: (alive green / dead red)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.progress_pinging, progress.total - progress.done),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "  (",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "${progress.alive}",   // alive — green, label not needed
                        style = MaterialTheme.typography.labelSmall,
                        color = com.kuva.vpn.ui.theme.StatusGreen,
                    )
                    Text(
                        " / ",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "${progress.dead}",    // dead — red, label not needed
                        style = MaterialTheme.typography.labelSmall,
                        color = com.kuva.vpn.ui.theme.StatusRed,
                    )
                    Text(
                        ")",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.search_found, progress.found),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(6.dp))
        } else if (progress.finished && progress.stage.isEmpty() && tab == ownerTab) {
            // patch 266/268: the final ping stats STAY on screen after the run
            // ends — but only in the tab that ran the ping
            // (until the user moves the alive configs to the vault, which wipes
            // the whole panel via resetProgress) — previously they vanished the
            // instant running became false and only the search summary survived
            if (progress.alive > 0 || progress.dead > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.ping_done),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "  (",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "${progress.alive}",
                        style = MaterialTheme.typography.labelSmall,
                        color = com.kuva.vpn.ui.theme.StatusGreen,
                    )
                    Text(
                        " / ",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "${progress.dead}",
                        style = MaterialTheme.typography.labelSmall,
                        color = com.kuva.vpn.ui.theme.StatusRed,
                    )
                    Text(
                        ")",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
            if (progress.newImported > 0 || progress.skippedDead > 0) {
                // patch 264: honest end-of-search summary — what was actually
                // ADDED after dedupe, and how many known-dead servers were rejected
                Text(
                    text = stringResource(R.string.search_result, progress.newImported, progress.skippedDead),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
            }
        }

        // ---- patch 142: ONE live status bar for the whole smart pipeline ----
        // narrates search/ping/cleanup AND the zero-green rotation; the final
        // line stays a few seconds after the run, then the bar hides itself.
        if (progress.running || progress.finished) {
            val line = when (progress.stage) {
                "search" -> if (isFa)
                    "در حال جستجو از منبع ${progress.currentSource} (تلاش ${progress.attempt} از ۳)"
                else "Searching source ${progress.currentSource} (attempt ${progress.attempt}/3)"
                "imported" -> if (isFa)
                    "${progress.newImported} کانفیگ اضافه شد، ${progress.skippedDead} تکراری/مرده رد شد"
                else "${progress.newImported} added, ${progress.skippedDead} skipped"
                "ping" -> if (isFa)
                    "در حال پینگ کل لیست — سالم ${progress.alive} / مرده ${progress.dead}"
                else "Pinging the whole list — alive ${progress.alive} / dead ${progress.dead}"
                "retry" -> if (isFa)
                    "تلاش دوباره کانفیگ‌هایی که پیش‌تر سالم بودند…"
                else "Retrying configs that were green before…"
                "deleting" -> if (isFa)
                    "هیچ کانفیگ سالمی نبود — حذف مرده‌ها…"
                else "Nothing green — deleting dead configs…"
                "nextsource" -> if (isFa)
                    "رفتن به منبع بعدی… (${progress.sourcesLeft} منبع باقی مانده)"
                else "Rotating to the next source… (${progress.sourcesLeft} left)"
                "exhausted" -> if (isFa)
                    "هیچ منبعی نتیجه نداد — منبع دیگری انتخاب کن"
                else "No source produced a green config — pick another source"
                "stopped" -> if (isFa)
                    "متوقف شد"
                else "Stopped"
                "done" -> if (isFa)
                    "پایان — سالم ${progress.alive} از ${progress.total}"
                else "Done — ${progress.alive} alive of ${progress.total}"
                else -> ""
            }
            if (line.isNotEmpty()) {
                // patch 142g: the ALIVE count renders GREEN and the DEAD count
                // RED inside the status bar (same convention as the old panel)
                val base = MaterialTheme.colorScheme.onSurfaceVariant
                when (progress.stage) {
                    "ping" -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (isFa) "در حال پینگ کل لیست — سالم " else "Pinging the whole list — alive ",
                            style = MaterialTheme.typography.labelSmall, color = base,
                        )
                        Text("${progress.alive}", style = MaterialTheme.typography.labelSmall,
                            color = com.kuva.vpn.ui.theme.StatusGreen, fontWeight = FontWeight.Bold)
                        Text(if (isFa) " / مرده " else " / dead ",
                            style = MaterialTheme.typography.labelSmall, color = base)
                        Text("${progress.dead}", style = MaterialTheme.typography.labelSmall,
                            color = com.kuva.vpn.ui.theme.StatusRed, fontWeight = FontWeight.Bold)
                    }
                    "done" -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (isFa) "پایان — سالم " else "Done — alive ",
                            style = MaterialTheme.typography.labelSmall, color = base,
                        )
                        Text("${progress.alive}", style = MaterialTheme.typography.labelSmall,
                            color = com.kuva.vpn.ui.theme.StatusGreen, fontWeight = FontWeight.Bold)
                        Text(if (isFa) " از " else " of ",
                            style = MaterialTheme.typography.labelSmall, color = base)
                        Text("${progress.total}", style = MaterialTheme.typography.labelSmall,
                            color = base)
                        // patch 142i2: only the DEAD count is red here, never the total
                        if (progress.dead > 0) {
                            Text(if (isFa) " — مرده " else " — dead ",
                                style = MaterialTheme.typography.labelSmall, color = base)
                            Text("${progress.dead}", style = MaterialTheme.typography.labelSmall,
                                color = com.kuva.vpn.ui.theme.StatusRed, fontWeight = FontWeight.Bold)
                        }
                    }
                    else -> Text(
                        text = line,
                        style = MaterialTheme.typography.labelSmall,
                        color = when (progress.stage) {
                            "deleting", "exhausted" -> com.kuva.vpn.ui.theme.StatusRed
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
        }
        // patch 142: the finished report auto-hides after a few seconds
        LaunchedEffect(progress.finished, progress.stage) {
            if (progress.finished && (progress.stage == "done" || progress.stage == "exhausted")) {
                delay(4000)
                viewModel.resetProgress()
            }
        }

        // list states (patch 231 below owns their scroll behaviour)
        val searchListState = rememberLazyListState()
        val vaultListState = rememberLazyListState()

        // run flags for BOTH panes: the vault ping button also turns green
        // with a spinner while its run is active (user request #4)
        val searching = progress.running && progress.phase == "search"
        val pinging = progress.running && progress.phase == "ping"
        // owner-aware: only the pane that STARTED the ping run shows the
        // green Stop state; the other pane's ping button is disabled so two
        // ping runs can never execute in parallel (they would slow each other)
        val myPing = pinging && progress.runOwner == "search"
        val vaultPing = pinging && progress.runOwner == "vault"
        // patch 234: keys must ALSO stay lifted for a short settle window
        // after the run ends — restoring keys immediately re-anchors the view
        // to a row that is still moving (the last ~1 s sort batch), which
        // dragged the user off the top right as the run finished
        var vaultSettle by remember { mutableStateOf(false) }
        var searchSettle by remember { mutableStateOf(false) }
        // patch 233: pressing a pane's ping button jumps to the top ONCE.
        // During the run the pane's row keys are LIFTED (see items(...) below):
        // without keys LazyColumn keeps the VIEW POSITION instead of anchoring
        // to a specific row, so the user stays at the top while the live sort
        // (patch 231 ViewModel) reshuffles rows beneath their eyes. All the
        // follow/snapshot machinery of 226/231/232 is gone — key anchoring was
        // exactly what dragged the view away; those patches fought the
        // symptom, not the cause. Scrolling during a run is simply free.
        LaunchedEffect(vaultPing) {
            if (vaultPing) {
                vaultSettle = true
                vaultListState.scrollToItem(0)
            } else if (vaultSettle) {
                // run just ended: let the last sort batch settle, then snap
                // to row 0 (lowest ping) before keys come back
                delay(1000)
                vaultListState.scrollToItem(0)
                vaultSettle = false
            }
        }
        LaunchedEffect(myPing) {
            if (myPing) {
                searchSettle = true
                searchListState.scrollToItem(0)
            } else if (searchSettle) {
                delay(1000)
                searchListState.scrollToItem(0)
                searchSettle = false
            }
        }
        // patch 359: BOTH panes inside one pager — dragging slides them
        // together; each page keeps its own list state (declared above)
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) { pg ->
        // 359-a: page content MUST be one Column — pager stacks multiple
        // root children OVERLAPPING (Box-like), which buried the lists
        // under the button rows. Column restores the vertical flow.
        Column(Modifier.fillMaxSize()) {
        if (pg == 0) {
            // ================= SEARCH PANE =================
            // patch 323: staged workflow — Search -> Ping -> Move to pool.
            // Each stage enables only its own button; finished steps go gray.
            // idle: search on | searched(+rows): ping on | pinged(+alive): move on
            // | after transfer (progress reset) back to idle. If a search or a
            // ping run ends with nothing usable, search re-enables to retry.
            // patch 324: the stage is derived from the PERSISTED rows
            // (each row's pingMs), NOT from in-memory progress — closing and
            // reopening the app resumes the workflow where it left off:
            //   rows empty                      -> search
            //   rows exist, none pinged         -> ping
            //   rows pinged, some alive         -> move to pool
            //   rows pinged, none alive         -> search (retry)
            val anyPinged = searchProfiles.any { it.pingMs != null }
            val anyAlive = searchProfiles.any { (it.pingMs ?: -1) >= 0 }
            val searchOn = !progress.running &&
                (searchProfiles.isEmpty() || (anyPinged && !anyAlive))
            val pingOn = myPing ||
                (!progress.running && searchProfiles.isNotEmpty() && !anyPinged)
            val moveOn = !progress.running && anyPinged && anyAlive
                        // patch 361: the three staged metal buttons became ONE capsule
            // with the protocol-pill anatomy — the spring thumb marks the
            // active stage (Search -> Ping -> Move) and ONLY that stage
            // responds to taps; no active stage = hidden thumb, taps no-op.
            // patch 142: ONE button — opens the source picker, then runs the
            // whole smart pipeline (search -> ping -> auto-cleanup with the
            // zero-green rotation). While a run is live it becomes Stop.
            // patch 142c: TWO separate buttons per user request
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                // SEARCH — opens the source picker, then imports + auto-ping + cleanup
                Button(
                    onClick = {
                        if (progress.running) viewModel.cancelPing()
                        else showSources = true
                    },
                    enabled = !progress.running || progress.runOwner == "search",
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(SearchBtnBodyBrush)
                        .border(2.dp, shimmerGoldBorder(), RoundedCornerShape(50))
                        .background(SearchBtnGlassBrush),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = Color.White,
                    ),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                ) {
                    Text(if (progress.running && progress.runOwner == "search")
                        (if (isFa) "توقف" else "Stop")
                        else (if (isFa) "جستجو" else "Search"),
                        style = TextStyle(brush = Brush.linearGradient(listOf(
                            com.kuva.vpn.ui.theme.GoldLight, com.kuva.vpn.ui.theme.Gold))),
                        fontWeight = FontWeight.Bold, maxLines = 1)
                }
                // PING — pings the WHOLE list, then deletes the dead (tombstone too)
                Button(
                    onClick = {
                        if (progress.running) viewModel.cancelPing()
                        else viewModel.smartPingOnly()
                    },
                    enabled = !progress.running || progress.runOwner == "search",
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(SearchBtnBodyBrush)
                        .border(2.dp, shimmerGoldBorder(), RoundedCornerShape(50))
                        .background(SearchBtnGlassBrush),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = Color.White,
                    ),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                ) {
                    Text(if (progress.running && progress.runOwner == "search")
                        (if (isFa) "توقف" else "Stop")
                        else (if (isFa) "پینگ" else "Ping"),
                        style = TextStyle(brush = Brush.linearGradient(listOf(
                            com.kuva.vpn.ui.theme.GoldLight, com.kuva.vpn.ui.theme.Gold))),
                        fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }

            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxSize()) {
                LazyColumn(
                    state = searchListState,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (searchProfiles.isEmpty() && vaultProfiles.isEmpty()) {
                        item {
                            // patch 325: 4-step workflow guide instead of the
                            // old "no configs" line; RTL in Persian, LTR in English
                            val isFa = androidx.compose.ui.platform.LocalConfiguration.current
                                .locales[0].language == "fa"
                            // patch 327: TextAlign.Start follows the PARAGRAPH
                            // direction — right edge for the RTL Persian lines,
                            // left edge for English (End flipped sides once the
                            // paragraph became RTL in patch 326)
                            Column(Modifier.padding(vertical = 32.dp)) {
                                listOf(
                                    R.string.wf_step1,
                                    R.string.wf_step2,
                                    R.string.wf_step3,
                                    R.string.wf_step4,
                                ).forEach { res ->
                                    Text(
                                        stringResource(res),
                                        // patch 326: force the paragraph direction —
                                        // without it the bidi algorithm renders the
                                        // Persian line as LTR and the number and the
                                        // final period swap to the wrong ends
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            textDirection = if (isFa)
                                                androidx.compose.ui.text.style.TextDirection.Rtl
                                            else
                                                androidx.compose.ui.text.style.TextDirection.Ltr
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                    // patch 233: no keys during THIS pane's ping run — the
                    // view then keeps its position (top) instead of following
                    // a specific row while the live sort reshuffles
                    // patch 142c: ONE flat list like the old vault tab —
                    // every config (vault + fresh finds) is a full-action row
                    val allKeys: ((Profile) -> Any)? =
                        if (vaultPing || vaultSettle || myPing || searchSettle ||
                            (progress.running && progress.phase == "ping")) null
                        else { p -> p.id }
                    items(vaultProfiles + searchProfiles, key = allKeys) { p ->
                        SwipeBothWaysRow(
                            onDelete = { viewModel.delete(p.id) },
                            onPing = { viewModel.pingSingle(p.id) },
                            enablePing = false,
                        ) {
                            ConfigRow(
                                profile = p,
                                selected = p.id == selectedId,
                                connected = p.id == connectedId,
                                testing = p.id in testingSpeed,
                                pinging = p.id in singlePinging,
                                onClick = { viewModel.select(p.id) },
                                onDoubleClick = {
                                    if (p.id == connectedId) viewModel.requestDisconnect()
                                    else viewModel.connect(p.id)
                                },
                                onDelete = { viewModel.delete(p.id) },
                                onTestSpeed = { viewModel.testSpeed(p.id) },
                                onFavorite = { viewModel.toggleFavorite(p.id, !p.isFavorite) },
                                onShare = { shareLink = builder.build(p) },
                                showSource = true,
                            )
                        }
                    }
                item { Spacer(Modifier.height(16.dp)) }
            }
            } // end LazyColumn
        } // end if (pg == 0)
        } // 359-a: end page Column
        } // patch 359: end HorizontalPager page lambda
    }

    shareLink?.let { link ->
        com.kuva.vpn.ui.share.QrShareDialog(
            link = link,
            title = stringResource(R.string.share_config),
            onDismiss = { shareLink = null },
        )
    }
}

}

/** Display-only row for the search pane: name, protocol/address, ping, source. */

// ---- patch 297: shared visual spec for the metal Search button (same as MyConfigs 296) ----
private val SearchBtnBodyBrush: Brush get() = Brush.linearGradient(
    0f to com.kuva.vpn.ui.theme.ForestGreenSoft,   // patch 298: dimmed light end
    0.55f to com.kuva.vpn.ui.theme.ForestGreen,
    1f to com.kuva.vpn.ui.theme.ForestGreenDeep,
    start = androidx.compose.ui.geometry.Offset(300f, 0f),
    end = androidx.compose.ui.geometry.Offset(0f, 300f),
)

private val SearchBtnGlassBrush = Brush.verticalGradient(
    0f to Color.White.copy(alpha = 0.12f),
    0.35f to Color.White.copy(alpha = 0.04f),
    0.6f to Color.Transparent,
)

@Composable
private fun shimmerGoldBorder(): Brush {
    // orbiting comet — bright sector of a conic gradient circling the frame,
    // seamless 360° rotation, never stops (same as patch 296)
    val t = rememberInfiniteTransition(label = "goldOrbit")
    val angle by t.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(3000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "goldAngle",
    )
    val dim = com.kuva.vpn.ui.theme.Gold.copy(alpha = 0.55f)
    val head = com.kuva.vpn.ui.theme.GoldLight
    val core = com.kuva.vpn.ui.theme.ShimmerCore
    val a = angle / 360f
    val base = listOf(
        0.00f to dim,
        0.89f to dim,
        0.92f to head.copy(alpha = 0.9f),
        0.94f to core,
        0.96f to head.copy(alpha = 0.9f),
        0.99f to dim,
        1.00f to dim,
    )
    val stops = base.map { (s, c) -> ((s + a) % 1f) to c }.sortedBy { it.first }
    return Brush.sweepGradient(colorStops = stops.toTypedArray())
}

// ---- patch 361: staged action capsule — protocol-pill anatomy ----
// Track 46dp black@62% + 1dp gold rim; the 38dp green-gradient thumb with a
// shimmer gold rim slides (spring) onto the ACTIVE stage and only that stage
// runs. No active stage = thumb hidden, taps are no-ops. The pill body is
// forced LTR so slot hit-testing and thumb math stay correct in BOTH app
// languages (a plain Row would mirror in RTL and invert the tap mapping).
@Composable
private fun KuvaActionPill(
    slots: List<Triple<String, String, Boolean>>,
    activeId: String?,
    onTap: (String) -> Unit,
) {
    val currentOnTap by rememberUpdatedState(onTap)
    val idx = slots.indexOfFirst { it.first == activeId }
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides
            androidx.compose.ui.unit.LayoutDirection.Ltr,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.62f))
                .border(1.dp, com.kuva.vpn.ui.theme.Gold.copy(alpha = 0.55f),
                    RoundedCornerShape(50))
                .pointerInput(slots) {
                    detectTapGestures { pos ->
                        val w = size.width.toFloat()
                        val slotW = w / slots.size
                        val hit = (pos.x / slotW).toInt().coerceIn(0, slots.size - 1)
                        currentOnTap(slots[hit].first)
                    }
                },
        ) {
            val slotW = maxWidth / slots.size.toFloat()
            if (idx >= 0) {
                val pos by animateDpAsState(
                    targetValue = slotW * idx.toFloat(),
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    label = "kuvaActionThumb",
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = 4.dp + pos)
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
            }
            Row(Modifier.fillMaxSize()) {
                slots.forEach { (id, label, running) ->
                    // 361-b: spinner is centered OVER the label (overlay) so
                    // the running state never widens the slot or wraps text
                    Box(
                        Modifier.weight(1f).fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        val active = id == activeId
                        Text(
                            label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (active) com.kuva.vpn.ui.theme.GoldLight
                                else MaterialTheme.colorScheme.onSurfaceVariant
                                    .copy(alpha = 0.45f),
                            maxLines = 1,
                        )
                        if (running) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(30.dp), strokeWidth = 2.dp,
                                color = com.kuva.vpn.ui.theme.Gold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchRow(profile: Profile) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.10f)),
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    profile.name,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, repeatDelayMillis = 4000),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${profile.protocol.name} • ${profile.displayAddress}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Row {
                    Text(
                        Formatters.ping(profile.pingMs),
                        style = MaterialTheme.typography.labelSmall.copy(
                            textDirection = latinDir(Formatters.ping(profile.pingMs))),
                        color = when {
                            profile.pingMs == null -> MaterialTheme.colorScheme.onSurfaceVariant
                            profile.pingMs < 0 -> MaterialTheme.colorScheme.error
                            else -> com.kuva.vpn.ui.theme.StatusGreen
                        },
                    )
                    profile.source?.let {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Two-direction swipe row for the VAULT: left past ~96dp fires onDelete,
 * right past ~96dp fires onPing. Spring back on release either way.
 */
@Composable
fun SwipeBothWaysRow(
    onDelete: () -> Unit,
    onPing: () -> Unit,
    // 359-b: vault pane in FreeConfigs must NOT offer the right-swipe ping
    // (ping there runs from the buttons); MyConfigs keeps the default true
    enablePing: Boolean = true,
    content: @Composable () -> Unit,
) {
    var offsetX by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val threshold = remember(density) { with(density) { 96.dp.toPx() } }

    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        // red delete hint BEHIND the row, visible while dragging left
        Box(
            Modifier
                .matchParentSize()
                .alpha(if (offsetX < 0f) 1f else 0f)
                .background(MaterialTheme.colorScheme.errorContainer),
            contentAlignment = Alignment.CenterEnd,
        ) {
            ActionIcon(R.drawable.ic_action_delete)
            Spacer(Modifier.width(24.dp))
        }
        // green ping hint, visible while dragging right (only when enabled)
        Box(
            Modifier
                .matchParentSize()
                .alpha(if (enablePing && offsetX > 0f) 1f else 0f)
                .background(com.kuva.vpn.ui.theme.StatusGreen.copy(alpha = 0.25f)),
            contentAlignment = Alignment.CenterStart,
        ) {
            Spacer(Modifier.width(24.dp))
            Image(painterResource(R.drawable.ic_action_ping), contentDescription = null,
                modifier = Modifier.size(26.dp))
        }
        Box(
            Modifier
                .offset { IntOffset(x = offsetX.roundToInt(), y = 0) }
                .pointerInput(enablePing) {
                    if (enablePing) {
                        // full both-ways swipe (MyConfigs + any future caller)
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (offsetX < -threshold) onDelete()
                                else if (offsetX > threshold) onPing()
                                offsetX = 0f
                            },
                        ) { change, dragAmount ->
                            change.consume()
                            offsetX += dragAmount
                        }
                    } else {
                        // 359-d: LEFT-ONLY delete swipe. Rightward drags are
                        // never consumed, so the parent HorizontalPager keeps
                        // receiving them and the swipe goes to the other tab —
                        // the row itself stays perfectly still.
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = true)
                            val slop = viewConfiguration.touchSlop
                            var dragging = false
                            var totalX = 0f
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull() ?: break
                                if (!change.pressed) break
                                if (change.isConsumed) {
                                    // pager (or scroll) took over — stand down
                                    dragging = false
                                    totalX = 0f
                                    continue
                                }
                                val dx = change.positionChange().x
                                totalX += dx
                                if (!dragging && totalX < -slop) dragging = true
                                if (dragging && dx < 0f) {
                                    change.consume()
                                    offsetX += dx
                                }
                            }
                            if (offsetX < -threshold) onDelete()
                            offsetX = 0f
                        }
                    }
                },
        ) {
            content()
        }
    }
}

// patch 372-a: custom radio for source rows - unselected = thin gray ring,
// selected = animated gold orbit ring (same comet as the capsule rims) around
// a solid green-gradient core, matching the app's pill/button language.
@Composable
private fun SourceRadioDot(selected: Boolean) {
    if (!selected) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .drawBehind {
                    drawCircle(
                        color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.35f),
                        radius = size.minDimension / 2f - 1.dp.toPx(),
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                },
        )
    } else {
        val goldRing = shimmerGoldBorder()
        Box(
            modifier = Modifier
                .size(20.dp)
                .drawBehind {
                    drawCircle(brush = goldRing, style = Stroke(width = 2.dp.toPx()))
                    drawCircle(
                        brush = Brush.linearGradient(
                            listOf(
                                com.kuva.vpn.ui.theme.ForestGreenSoft,
                                com.kuva.vpn.ui.theme.ForestGreen,
                                com.kuva.vpn.ui.theme.ForestGreenDeep,
                            ),
                        ),
                        radius = size.minDimension / 2f - 4.dp.toPx(),
                    )
                },
        )
    }
}

@Composable
private fun SourcesDialog(
    viewModel: FreeConfigViewModel,
    onDismiss: () -> Unit,
) {
    val catalog = viewModel.sourceCatalog
    val selNums = viewModel.selNums.collectAsStateWithLifecycle().value
    // SINGLE selection: only one source per search run
    var picked by remember { mutableStateOf(selNums.firstOrNull() ?: catalog.firstOrNull()?.number ?: 1) }
    var custom by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sources_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                catalog.forEach { s ->
                    // patch 372-c: restore breathing room - the old RadioButton
                    // had intrinsic padding the custom dot does not
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .clickable { picked = s.number },
                    ) {
                        SourceRadioDot(selected = s.number == picked)
                        Column(Modifier.padding(start = 8.dp)) {
                            // patch 372: selected source label turns gold like its radio dot
                            Text(
                                "[${s.number}] ${s.label}",
                                fontWeight = FontWeight.SemiBold,
                                color = if (s.number == picked) com.kuva.vpn.ui.theme.Gold
                                    else androidx.compose.ui.graphics.Color.Unspecified,
                            )
                            Spacer(Modifier.height(2.dp))
                            // patch 372-d: description line goes gold too when selected
                            Text(
                                s.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (s.number == picked) com.kuva.vpn.ui.theme.Gold
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = custom,
                    onValueChange = { custom = it },
                    label = { Text(stringResource(R.string.sources_custom)) },
                    placeholder = { Text(stringResource(R.string.sources_custom_hint)) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val urls = custom.split(',', '\n').map { it.trim() }.filter { it.length > 8 }
                if (urls.isNotEmpty()) {
                    // custom link(s) win over the catalog selection
                    viewModel.setSourceSelection(emptyList(), urls)
                } else {
                    viewModel.setSourceSelection(listOf(picked), emptyList())
                }
                // patch 142: confirm = pick the source AND start the whole
                // smart pipeline (search -> ping -> cleanup) right away
                viewModel.smartSearchAndPing()
                onDismiss()
            }) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** V2Box-style vertical protocol ribbon: a slim colored bar at the START
 *  edge of a config card showing the protocol abbreviation rotated 90°.
 *  Colors are protocol-coded (vless blue, vmess purple, trojan orange,
 *  ss green) so a long list is scannable by color at a glance. */
@Composable
fun ProtocolRibbon(protocol: String) {
    val (label, colors) = when (protocol.uppercase()) {
        "VLESS" -> "VLESS" to listOf(VlessBlue, AccentBlue)
        "VMESS" -> "VMESS" to listOf(NeonPurple, PurpleGradientEnd)
        "TROJAN" -> "TROJAN" to listOf(TrojanOrange, TrojanOrangeLight)
        "SHADOWSOCKS" -> "SS" to listOf(SsGreen, SuccessGreen)
        "SOCKS" -> "SOCKS" to listOf(Color(0xFF90A4AE), Color(0xFFB0BEC5))
        "HTTP" -> "HTTP" to listOf(WarnAmber, Color(0xFFFFE082))
        else -> protocol.take(6).uppercase() to listOf(Color(0xFF90A4AE), Color(0xFFB0BEC5))
    }
    // fixed 58dp inside the 60dp card row: 1dp breathing room top & bottom
    Column(
        modifier = Modifier
            .width(22.dp)
            .height(58.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Brush.verticalGradient(colors)),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // letters stacked top-to-bottom, edge-to-edge inside the ribbon
        label.forEach { ch ->
            Text(
                ch.toString(),
                fontSize = 9.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
            )
        }
    }
    Spacer(Modifier.width(8.dp))
}

/**
 * Bidi helper: values that are pure Latin ("222 ms", "191.5 KB / 5 GB",
 * "ger.example.ir:2083") get a forced LTR text direction; strings containing
 * Persian letters get an explicit RTL base direction — Unspecified inherits
 * the surrounding container's direction, and the sub cards render inside an
 * LTR-locked container, which mirrored mixed strings ("44 config",
 * "traffic: ... GB (unlimited)") and dropped the infinity glyph.
 */
private fun latinDir(v: String): androidx.compose.ui.text.style.TextDirection =
    if (v.none { c -> c in '\u0590'..'\u08FF' })
        androidx.compose.ui.text.style.TextDirection.Ltr
    else androidx.compose.ui.text.style.TextDirection.Rtl

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun ConfigRow(
    profile: Profile,
    selected: Boolean,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit = {},   // double-tap: select + connect (or disconnect if already on it)
    onDelete: () -> Unit,
    onTestSpeed: () -> Unit,
    onFavorite: () -> Unit,
    onShare: () -> Unit = {},
    connected: Boolean = false,
    testing: Boolean = false,
    pinging: Boolean = false,   // single ping in progress: spinner instead of the ping value
    showSource: Boolean = false, // vault rows: show which source the config came from
) {
    // animated neon border: blue when selected, green when the tunnel is on it
    val pulse by rememberInfiniteTransition(label = "neonPulse").animateFloat(
        initialValue = 0.35f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "neonAlpha",
    )
    val neonBlue = listOf(AccentBlue, VlessBlue)
    val neonGreen = listOf(Color(0xFF39FF14), SuccessGreenDeep)
    val borderBrush = when {
        connected -> Brush.linearGradient(neonGreen.map { it.copy(alpha = 0.45f + 0.55f * pulse) })
        selected  -> Brush.linearGradient(neonBlue.map { it.copy(alpha = 0.45f + 0.55f * pulse) })
        else -> null
    }
    Card(
        modifier = Modifier.combinedClickable(
            onClick = onClick,
            onDoubleClick = onDoubleClick,
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (selected || connected) Color.White.copy(alpha = 0.22f)
            else Color.White.copy(alpha = 0.10f)
        ),
        shape = MaterialTheme.shapes.medium,
        border = borderBrush?.let { BorderStroke(2.dp, it) },
    ) {
        // compact row: smaller padding (user request #2)
        Row(Modifier.height(60.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            ProtocolRibbon(profile.protocol.name)
            Column(Modifier.weight(1f)) {
                Text(
                    profile.name,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, repeatDelayMillis = 4000),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (pinging) {
                        // patch 225: fixed 52.dp box keeps the ping column
                        // aligned across rows even while some rows still spin
                        Box(Modifier.width(52.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = com.kuva.vpn.ui.theme.Gold)
                        }
                    } else Text(
                        Formatters.ping(profile.pingMs),
                        modifier = Modifier.width(52.dp),   // patch 225: fixed ping column
                        style = MaterialTheme.typography.labelSmall.copy(
                            textDirection = latinDir(Formatters.ping(profile.pingMs))),
                        color = pingColor(profile.pingMs),
                    )
                    if (showSource) profile.source?.let {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    profile.speedDownKbps?.let {
                        Spacer(Modifier.width(6.dp))
                        Text("↓ ${Formatters.speed((it * 1000).toLong())}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                textDirection = TextDirection.Ltr))
                    }
                }
            }
            // right-packed action icons, smaller + closer (user request #1)
            Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                IconButton(onClick = onShare, modifier = Modifier.size(30.dp)) {
                    ActionIcon(R.drawable.ic_share)
                }
                IconButton(onClick = onTestSpeed, modifier = Modifier.size(30.dp)) {
                    if (testing) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = com.kuva.vpn.ui.theme.Gold)
                    else ActionIcon(R.drawable.ic_action_speed)
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                    ActionIcon(R.drawable.ic_action_delete)
                }
            }
        }
    }
}

/** Small raster action icon (user-designed squircle PNGs). */
@Composable
fun ActionIcon(resId: Int) {
    // plain raster icon, untouched artwork (no saturation filter)
    Image(
        painter = painterResource(resId),
        contentDescription = null,
        modifier = Modifier.size(26.dp),
    )
}

/** 359-b: indicator animates smoothly toward the TARGET page as soon as a
 *  drag/tap starts. The previous finger-following version read the raw
 *  currentPageOffsetFraction, whose sign flips at the halfway snap — dragging
 *  vault→search moved the bar RIGHT and then it jumped under Search. Keying
 *  the tween on targetPage is direction-symmetric and jump-free. */
@Composable
private fun Modifier.tabIndicatorOffsetDrag(
    tabPositions: List<TabPosition>,
    pagerState: androidx.compose.foundation.pager.PagerState,
): Modifier = composed {
    val tgt = pagerState.targetPage.coerceIn(0, tabPositions.lastIndex)
    val pos by animateDpAsState(
        targetValue = tabPositions[tgt].left,
        animationSpec = tween(250, easing = FastOutSlowInEasing),
        label = "tabDragOffset",
    )
    val w by animateDpAsState(
        targetValue = tabPositions[tgt].width,
        animationSpec = tween(250, easing = FastOutSlowInEasing),
        label = "tabDragWidth",
    )
    this
        .wrapContentSize(Alignment.BottomStart)
        .offset(x = pos)
        .width(w)
}

/** Material3 in this BOM lacks Modifier.tabIndicatorOffset as an extension;
 *  TabRowDefaults still exposes the offset function as a plain method. */
private fun Modifier.tabIndicatorOffsetCompat(currentTabPosition: TabPosition): Modifier =
    composed {
        val currentTabWidth by animateDpAsState(
            targetValue = currentTabPosition.width,
            animationSpec = tween(250, easing = FastOutSlowInEasing),
            label = "tabWidth",
        )
        val indicatorOffset by animateDpAsState(
            targetValue = currentTabPosition.left,
            animationSpec = tween(250, easing = FastOutSlowInEasing),
            label = "tabOffset",
        )
        this
            .wrapContentSize(Alignment.BottomStart)
            .offset(x = indicatorOffset)
            .width(currentTabWidth)
    }

/** Larger action icon for subscription headers. */
@Composable
fun ActionIconLarge(resId: Int) {
    Image(
        painter = painterResource(resId),
        contentDescription = null,
        modifier = Modifier.size(30.dp),
    )
}

/**
 * Swipe-left-to-delete wrapper using stable pointerInput gestures.
 * Dragging a row left past ~96dp fires onDelete and the row springs back.
 * (Still exported — MyConfigsScreen uses it.)
 */
@Composable
fun SwipeToDeleteRow(
    onDelete: () -> Unit,
    content: @Composable () -> Unit,
) {
    var offsetX by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val threshold = remember(density) { with(density) { 96.dp.toPx() } }

    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        // red delete hint lives BEHIND the row; invisible until the user drags left
        Box(
            Modifier
                .matchParentSize()
                .alpha(if (offsetX < 0f) 1f else 0f)
                .background(MaterialTheme.colorScheme.errorContainer),
            contentAlignment = Alignment.CenterEnd,
        ) {
            ActionIcon(R.drawable.ic_action_delete)
            Spacer(Modifier.width(24.dp))
        }
        Box(
            Modifier
                .offset { IntOffset(x = offsetX.roundToInt(), y = 0) }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (offsetX < -threshold) onDelete()
                            offsetX = 0f
                        },
                    ) { change, dragAmount ->
                        change.consume()
                        val next = offsetX + dragAmount
                        if (next <= 0f) offsetX = next
                    }
                },
        ) {
            content()
        }
    }
}

// delete/undo banner at the bottom of the vault screen: dark neutral card,
// red x mark, white text, purple Undo button — same style as My Configs
@Composable
private fun UndoBannerHost(
    hostState: SnackbarHostState,
    kind: String?,
) {
    SnackbarHost(hostState) { data ->
        // full-area box so a wrap-content banner can sit centered at the bottom
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            if (kind != "undo") {
                androidx.compose.material3.Snackbar(data)
            } else {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp)
                        .widthIn(max = 315.dp)
                        .background(
                            Brush.horizontalGradient(listOf(Color(0xFF2A2A2A), Color(0xFF1E1E1E))),
                            RoundedCornerShape(12.dp),
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "\u2715",
                        color = DangerLight,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        data.visuals.message,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.width(10.dp))
                    androidx.compose.material3.TextButton(
                        onClick = { data.performAction() },
                    ) {
                        Text(
                            data.visuals.actionLabel ?: "",
                            color = com.kuva.vpn.ui.theme.Gold,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}
