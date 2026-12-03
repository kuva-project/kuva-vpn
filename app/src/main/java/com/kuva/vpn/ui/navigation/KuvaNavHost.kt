package com.kuva.vpn.ui.navigation

import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.kuva.vpn.R
import com.kuva.vpn.ui.dashboard.DashboardScreen
import com.kuva.vpn.ui.freecfg.FreeConfigsScreen
import com.kuva.vpn.ui.mycfg.MyConfigsScreen
import com.kuva.vpn.ui.settings.SettingsScreen

/** Gives inner screens access to the NavController for back-to-home handling. */
val LocalNavController = androidx.compose.runtime.staticCompositionLocalOf<androidx.navigation.NavHostController?> { null }

object Routes {
    const val HOME = "home"
    const val FREE = "free"
    const val MINE = "mine"
    const val SETTINGS = "settings"
}

private data class Tab(
    val route: String,
    val labelRes: Int,
    val iconRes: Int,
)

@Composable
fun KuvaNavHost(sharedLink: String? = null) {
    val navController = rememberNavController()

    // language toggle: fa <-> en via per-app locales
    val context = androidx.compose.ui.platform.LocalContext.current
    val isFa = androidx.appcompat.app.AppCompatDelegate.getApplicationLocales()
        .toLanguageTags().startsWith("fa")
    val toggleLanguage = {
        val target = if (isFa) "en" else "fa"
        androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(
            androidx.core.os.LocaleListCompat.forLanguageTags(target)
        )
    }
    // app-start update check result (computed once in KuvaApplication,
    // patch 283): drives the red dot on the home tab — where the update
    // banner lives — until the app is updated
    val latestVersion by (androidx.compose.ui.platform.LocalContext.current.applicationContext
        as com.kuva.vpn.KuvaApplication).latestVersion.collectAsState()
    val updateAvailable = latestVersion != null

    val tabs = listOf(
        Tab(Routes.HOME, R.string.nav_home, R.drawable.ic_nav_home),
        Tab(Routes.FREE, R.string.nav_free, R.drawable.ic_nav_free),
        Tab(Routes.MINE, R.string.nav_mine, R.drawable.ic_nav_mine),
        Tab(Routes.SETTINGS, R.string.nav_settings, R.drawable.ic_nav_settings),
    )

    // patch 257: during the cold-start transition MIUI briefly reports a
    // zero top (status-bar) inset, so the whole UI slid up ~statusbar-height
    // for a frame or two and back ("invisible space above the header
    // disappears and reappears"). Latch the largest top inset ever seen:
    // it can only grow, never shrink, so a transient zero can no longer
    // move the layout — the jump becomes structurally impossible.
    val density = androidx.compose.ui.platform.LocalDensity.current
    val statusBarTop = WindowInsets.statusBars.getTop(density)
    // patch 339: rememberSaveable — the per-app-language switch RECREATES the
    // activity, and plain remember threw the latch away on every recreation,
    // so the transient-zero inset jumped the layout up again (257 regression).
    // Saved-instance state survives recreation; the latch now persists.
    val maxStatusBarTop = androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableIntStateOf(statusBarTop)
    }
    if (statusBarTop > maxStatusBarTop.intValue) {
        maxStatusBarTop.intValue = statusBarTop
    }

    // bottom nav locked LTR: tab order identical in fa/en, only labels translate
    androidx.compose.runtime.CompositionLocalProvider(LocalNavController provides navController) {
    // patch 257: Scaffold's default contentWindowInsets would feed the
    // (possibly transient-zero) top inset straight into the body padding —
    // zero them out and apply the latched top inset ourselves below.
    // patch 369-c: system navigation mode → content bottom padding.
    // 0=3-button, 1=2-button → ACTIVE (110dp), 2=gesture → hidden (62dp);
    // unknown mode falls back to the nav-bar inset (>0 = active). Plain
    // vals OUTSIDE any lambda argument — remember/LocalContext live here
    // in the composable body, which is why 369-a/b failed to compile.
    // 369-d: LocalContext.current must be read in the COMPOSABLE body
    // itself, never inside remember's calculation lambda
    val ctx369 = androidx.compose.ui.platform.LocalContext.current
    val navMode = androidx.compose.runtime.remember {
        runCatching {
            android.provider.Settings.Secure.getInt(
                ctx369.contentResolver, "navigation_mode", -1)
        }.getOrDefault(-1)
    }
    val navBarInsetBottom = WindowInsets.navigationBars.getBottom(density)
    val navActive = when (navMode) {
        0, 1 -> true
        2 -> false
        else -> navBarInsetBottom > 0
    }
    val contentBottomPadding = if (navActive) 110.dp else 62.dp
    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        bottomBar = {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalLayoutDirection provides
                    androidx.compose.ui.unit.LayoutDirection.Ltr,
            ) {
            // patch 362: organic nav bar — the bar's top line sits LOW and a
            // soft Bezier bulge rises above it over the active tab, sliding
            // with a spring when tabs change; the icon size animates in the
            // same motion. Plain surface color (no tint) per user request.
            val backStack by navController.currentBackStackEntryAsState()
            val currentDest = backStack?.destination
            val selIdx = tabs.indexOfFirst { tab ->
                if (currentDest == null) tab.route == Routes.HOME
                else currentDest.hierarchy.any { it.route == tab.route }
            }.let { if (it < 0) 0 else it }
            Box(Modifier.fillMaxWidth()) {
                KuvaNavBar(
                    tabs = tabs,
                    selectedIdx = selIdx,
                    updateHomeDot = updateAvailable,
                    modifier = Modifier.navigationBarsPadding(),
                    onSelect = { tab ->
                        navController.navigate(tab.route) {
                            popUpTo(Routes.HOME) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
            }  // end LTR nav provider
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            // patch 257: top = latched status-bar inset (never shrinks);
            // bottom = Scaffold's own value (bottom bar + nav-bar inset)
            modifier = Modifier.padding(
                androidx.compose.foundation.layout.PaddingValues(
                    top = with(density) { maxStatusBarTop.intValue.toDp() },
                    // patch 260: calculateBottomPadding is a MEMBER of
                    // PaddingValues (no import needed) and already returns Dp
                    // patch 369-c: contentBottomPadding is computed ABOVE
                    // this call site as a plain val (369-c comment there) —
                    // composable calls (remember/LocalContext) must not sit
                    // inside a non-composable lambda argument.
                    bottom = contentBottomPadding,
                )
            ),
        ) {
            composable(Routes.HOME) { DashboardScreen(onToggleLanguage = toggleLanguage, isFa = isFa) }
            // screens locked LTR: only the texts translate, icons and their
            // order never mirror when the app language is Persian
            composable(Routes.FREE) { LtrBox { FreeConfigsScreen() } }
            composable(Routes.MINE) {
                // request #4: back on the "my configs" tab returns to the dashboard
                androidx.activity.compose.BackHandler {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.HOME) { inclusive = true }
                        launchSingleTop = true
                    }
                }
                LtrBox { MyConfigsScreen(sharedLink = sharedLink) }
            }
            composable(Routes.SETTINGS) { SettingsScreen() }
        }
    }
    }  // end LocalNavController provider
}

/** Forces LTR layout for its content regardless of app locale. */
@Composable
private fun LtrBox(content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides
            androidx.compose.ui.unit.LayoutDirection.Ltr,
        content = content,
    )
}


// ---- patch 362: organic bottom bar with a Bezier bulge over the active tab.
// Geometry: body top line at y = bulgeH (LOW line, like the mockup); the
// bulge is a symmetric hill (cubic curves) centered on the active slot and
// slides there with a spring. Icon bottoms stay level in ALL states (each
// slot box is bottom-aligned; only the size animates). Fixed slot heights
// keep the Scaffold padding stable (patch-256 lesson). The bar is forced LTR
// so slot geometry matches the Canvas math in both app languages.
@Composable
private fun KuvaNavBar(
    tabs: List<Tab>,
    selectedIdx: Int,
    updateHomeDot: Boolean,
    modifier: Modifier = Modifier,
    onSelect: (Tab) -> Unit,
) {
    // 362-h: body painted 38dp-to-bottom in the pocket color; ONLY the
    // gesture-inset strip below stays transparent so the dashboard
    // scrolls visibly under the nav bar.
    val barColor = MaterialTheme.colorScheme.surface
    val bulgeH = 22.dp
    val iconSlot = 72.dp
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides
            androidx.compose.ui.unit.LayoutDirection.Ltr,
    ) {
        BoxWithConstraints(
            modifier
                .fillMaxWidth()
                .height(bulgeH + iconSlot + 24.dp),
        ) {
            val slotW = maxWidth / tabs.size
            val thumbX by animateDpAsState(
                targetValue = slotW * (selectedIdx.coerceIn(0, tabs.size - 1) + 0.5f),
                // 362-c: smooth glide — no spring bounce
                // 362-j: silky glide — 400ms ease-out-quint (fast start, whisper-soft
                // landing, zero bounce)
                animationSpec = tween(400, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
                label = "navBulgeX",
            )
            // 362-i: pocket 94x84 drawn UNDER the bar body — the body
            // paints over it, only the bulge above 38dp stays visible. The
            // icon underneath; same color as the body, gliding smoothly
            // under the active icon.
            Box(
                Modifier
                    .align(androidx.compose.ui.Alignment.TopStart)
                    .offset(
                        x = thumbX - 47.dp,
                        y = bulgeH - 6.dp,
                    )
                    .size(94.dp, 84.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(26.dp))
                    .background(barColor),
            )
            // 362-h: bar body — rounded-top rect from 38dp down, pocket color
            Canvas(Modifier.fillMaxSize()) {
                val top = 38.dp.toPx()
                val r = 22.dp.toPx()
                val p = Path()
                p.moveTo(0f, size.height)
                p.lineTo(0f, top + r)
                p.quadraticBezierTo(0f, top, r, top)
                p.lineTo(size.width - r, top)
                p.quadraticBezierTo(size.width, top, size.width, top + r)
                p.lineTo(size.width, size.height)
                p.close()
                drawPath(p, barColor)
            }
            Row(
                Modifier
                    .align(androidx.compose.ui.Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(iconSlot + 24.dp),
            ) {
                tabs.forEachIndexed { i, tab ->
                    val sel = i == selectedIdx
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                // 362-c: no ripple — no flashing square on tap
                                interactionSource = remember {
                                    androidx.compose.foundation.interaction.MutableInteractionSource()
                                },
                                indication = null,
                            ) { onSelect(tab) },
                        contentAlignment = androidx.compose.ui.Alignment.BottomCenter,
                    ) {
                        Column(
                            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                            modifier = Modifier.padding(bottom = 4.dp),
                        ) {
                            Box(
                                Modifier.height(iconSlot),
                                contentAlignment = androidx.compose.ui.Alignment.BottomCenter,
                            ) {
                                val iconSize by animateDpAsState(
                                    targetValue = if (sel) 72.dp else 52.dp,
                                    // 362-j: silky glide — 400ms ease-out-quint (fast start, whisper-soft
                // landing, zero bounce)
                animationSpec = tween(400, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
                                    label = "navIconSize",
                                )
                                Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                                    Image(
                                        painter = painterResource(tab.iconRes),
                                        contentDescription = null,
                                        modifier = Modifier.size(iconSize),
                                        alpha = if (sel) 1f else 0.75f,
                                        colorFilter = if (sel) null else
                                            androidx.compose.ui.graphics.ColorFilter.colorMatrix(
                                                androidx.compose.ui.graphics.ColorMatrix()
                                                    .apply { setToSaturation(0.85f) },
                                            ),
                                    )
                                    if (tab.route == Routes.HOME && updateHomeDot) {
                                        Box(
                                            modifier = Modifier
                                                .align(androidx.compose.ui.Alignment.TopEnd)
                                                .padding(top = 2.dp)
                                                .size(13.dp)
                                                .clip(androidx.compose.foundation.shape.CircleShape)
                                                .background(com.kuva.vpn.ui.theme.StatusRed),
                                        )
                                    }
                                }
                            }
                            // 362-e: fixed-height label zone (16dp) keeps the
                            // geometry deterministic — body top = 38dp = exactly
                            // 8dp above inactive icon tops
                            Box(
                                Modifier.height(16.dp),
                                contentAlignment = androidx.compose.ui.Alignment.Center,
                            ) {
                                Text(
                                    androidx.compose.ui.res.stringResource(tab.labelRes),
                                    maxLines = 1,
                                    fontSize = 11.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                    color = if (sel) MaterialTheme.colorScheme.onSurface
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
