package com.kuva.vpn.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// ---- patch 342: brand theme engine -----------------------------------------
// Every brand token used to be a process-wide constant, so switching themes
// was impossible without a restart. Now the tokens are getters that read the
// active KuvaBrandPalette from KuvaBrand (a mutableStateOf) — reading the
// state during composition subscribes every screen, and setting KuvaBrand.id
// recomposes the whole UI instantly, no pause, no restart.
//
// Screen code still writes ForestGreen / Gold / GoldLight etc. — the names
// are preserved, they just resolve to the ACTIVE palette at read time.
// ----------------------------------------------------------------------------

/** One brand palette: green-deep family (bodies/containers) + metal family (rims/highlights). */
data class KuvaBrandPalette(
    val green: Color,        // ForestGreen   — mid body green
    val greenDeep: Color,    // ForestGreenDeep — darkest body / primaryContainer
    val greenSoft: Color,    // ForestGreenSoft — lightest body stop / secondary
    val metal: Color,        // Gold          — M3 primary, rims, radios
    val metalLight: Color,   // GoldLight     — comet glow / text gradients
    val metalDark: Color,    // GoldDark      — dim metal
    val metalCore: Color,    // ShimmerCore   — hottest spark of the orbit
    val onMetalSoft: Color,  // Cream         — text on green fill
)

// raw colors: DEFAULT (gold & green — the original brand palette)
private val DefGreen = Color(0xFF123B2A)
private val DefGreenDeep = Color(0xFF0A261A)
private val DefGreenSoft = Color(0xFF1C5038)
private val DefMetal = Color(0xFFD4AF37)
private val DefMetalLight = Color(0xFFF0D278)
private val DefMetalDark = Color(0xFF8C6919)
private val DefMetalCore = Color(0xFFFFF0B3)
private val DefOnMetalSoft = Color(0xFFF2EAD3)

// raw colors: BLUE / SILVER — glossy sharp chrome over deep steel blue
private val BluSteel = Color(0xFF0F2A44)
private val BluSteelDeep = Color(0xFF081A2C)
private val BluSteelSoft = Color(0xFF1B4468)
private val SilMetal = Color(0xFFC6CEDA)
private val SilMetalLight = Color(0xFFE9EEF6)
private val SilMetalDark = Color(0xFF8A94A3)
private val SilMetalCore = Color(0xFFFFFFFF)
private val Frost = Color(0xFFE8EDF4)

val DefaultBrandPalette = KuvaBrandPalette(
    DefGreen, DefGreenDeep, DefGreenSoft,
    DefMetal, DefMetalLight, DefMetalDark, DefMetalCore, DefOnMetalSoft,
)

val BlueSilverBrandPalette = KuvaBrandPalette(
    BluSteel, BluSteelDeep, BluSteelSoft,
    SilMetal, SilMetalLight, SilMetalDark, SilMetalCore, Frost,
)

/** Active brand theme id — set on app start from DataStore and instantly from the Settings card. */
object KuvaBrand {
    private val _id = mutableStateOf("default")
    var id: String
        get() = _id.value
        set(v) { _id.value = v }
    val current: KuvaBrandPalette
        get() = if (_id.value == "blue_silver") BlueSilverBrandPalette else DefaultBrandPalette
}

// ---- brand token getters (names preserved for all existing call sites) ----
val ForestGreen: Color get() = KuvaBrand.current.green
val ForestGreenDeep: Color get() = KuvaBrand.current.greenDeep
val ForestGreenSoft: Color get() = KuvaBrand.current.greenSoft
val Gold: Color get() = KuvaBrand.current.metal
val GoldLight: Color get() = KuvaBrand.current.metalLight
val GoldDark: Color get() = KuvaBrand.current.metalDark
val ShimmerCore: Color get() = KuvaBrand.current.metalCore
val Cream: Color get() = KuvaBrand.current.onMetalSoft

// ---- fixed accents & status colors (theme-independent by design) ----
val NeonPurple = Color(0xFFB026FF)
val NeonPurpleLight = Color(0xFFE0B0FF)
val NeonPurpleDeep = Color(0xFF3B1E63)
val NeonPurpleSoft = Color(0xFFD08FFF)   // card titles / M3 primary
val Charcoal = Color(0xFF141414)
val CharcoalCard = Color(0xFF1E1E1E)
val StatusGreen = Color(0xFF39FF14)
val StatusOrange = Color(0xFFFFC800)  // connecting state: original matte yellow
val StatusRed = Color(0xFFFF1744)
val StatusGray = Color(0xFF9E9E9E)   // idle/disconnected state color

// patch 343: LOGO LOCK — the "KUVA VPN" wordmark next to the logo keeps the
// DEFAULT gold in EVERY theme (user decision). Theme-independent on purpose,
// same class as the status colors: no palette ever overrides it.
val LogoGold = Color(0xFFF0D278)

// ---- Shared accents (theme tokens: screens must import these instead of
// hard-coding hex values) ----
val AccentBlue = Color(0xFF00E5FF)       // engine switch + usage bar blue (was 0xFF33CCFF on dashboard)
val PurpleGradientEnd = Color(0xFF7C4DFF) // second stop of every purple gradient
val VlessBlue = Color(0xFF2979FF)        // VLESS protocol badge
val TrojanOrange = Color(0xFFFF6D3B)     // TROJAN protocol badge
val TrojanOrangeLight = Color(0xFFFFAB40)
val SsGreen = Color(0xFF2ECC71)          // SHADOWSOCKS protocol badge
val WarnYellow = Color(0xFFFFEB3B)       // update-failed / warning gradient start
val WarnAmber = Color(0xFFFFC107)        // update-failed / warning gradient end
val DangerLight = Color(0xFFFF5252)      // destructive gradient end / hover red
val OveruseYellow = Color(0xFFFFEA00)    // usage bar >90% start
val OveruseAmber = Color(0xFFFFC400)     // usage bar >90% end
val SuccessGreen = Color(0xFF00E676)     // snackbar "ok" gradient start
val SuccessGreenDeep = Color(0xFF00C853) // snackbar "ok" gradient end

/**
 * One ping color scale for EVERY screen (vault rows, search rows, MyConfigs
 * rows via the shared ConfigRow): untested gray, dead red,
 * green <=200 ms, yellow 200-450 ms, red >450 ms.
 */
fun pingColor(pingMs: Int?): Color = when {
    pingMs == null -> StatusGray          // never tested
    pingMs < 0 -> StatusRed               // dead / timed out
    pingMs <= 200 -> StatusGreen          // fast
    pingMs <= 450 -> StatusOrange         // usable
    else -> StatusRed                     // slow
}

// patch 334: the M3 scheme IS the brand — every component that has no
// explicit color (spinners, radios, text fields, menus, ripples) renders in
// brand metal/green. patch 342: built from the ACTIVE palette, so switching
// KuvaBrand.id swaps it live.
private fun brandDarkColors(p: KuvaBrandPalette) = darkColorScheme(
    primary = p.metal,
    onPrimary = Charcoal,            // dark text on the metal fill
    primaryContainer = p.greenDeep,
    onPrimaryContainer = p.metalLight,
    secondary = p.greenSoft,
    onSecondary = p.onMetalSoft,
    background = Charcoal,
    onBackground = Color(0xFFEDEDED),
    surface = CharcoalCard,
    onSurface = Color(0xFFEDEDED),
    surfaceVariant = Color(0xFF262626),
    onSurfaceVariant = Color(0xFFB8B8B8),
    error = StatusRed,
)

private val KuvaTypography = Typography(
    headlineLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 30.sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 24.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun KUVAVpnTheme(content: @Composable () -> Unit) {
    // dark-only brand: light palette removed by design.
    // patch 342: KuvaBrand.current reads a mutableStateOf here — the scheme
    // (and every token getter) recomposes instantly when the id changes.
    MaterialTheme(
        colorScheme = brandDarkColors(KuvaBrand.current),
        typography = KuvaTypography,
        content = content,
    )
}
