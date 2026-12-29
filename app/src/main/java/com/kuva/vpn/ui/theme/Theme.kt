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

// raw colors: OCEAN — deep navy bodies + bright turquoise metal (patch 137)
private val OcnBody = Color(0xFF0A1F33)       // ForestGreen slot: mid navy
private val OcnBodyDeep = Color(0xFF06121E)   // ForestGreenDeep slot: darkest navy
private val OcnBodySoft = Color(0xFF155E77)   // ForestGreenSoft slot: teal-navy stop
private val OcnMetal = Color(0xFF38C7E8)      // Gold slot: bright turquoise (M3 primary, rims)
private val OcnMetalLight = Color(0xFF8FE8FF) // GoldLight slot: icy highlight
private val OcnMetalDark = Color(0xFF1B7E9C)  // GoldDark slot: dim turquoise
private val OcnMetalCore = Color(0xFFE4F8FF)  // ShimmerCore slot: hottest ice spark
private val OcnOnBody = Color(0xFFCFF0FF)     // Cream slot: text on navy fill

// raw colors: CRIMSON / ROSE GOLD — deep wine bodies + warm rose-gold metal (patch 138)
private val CriBody = Color(0xFF3A0E1A)       // mid wine
private val CriBodyDeep = Color(0xFF1C060D)   // darkest maroon
private val CriBodySoft = Color(0xFF5E1C2C)   // lighter wine stop
private val CriMetal = Color(0xFFE8A0A8)      // rose gold (M3 primary, rims)
private val CriMetalLight = Color(0xFFF5C6CB) // rose highlight
private val CriMetalDark = Color(0xFFA86070)  // dim rose
private val CriMetalCore = Color(0xFFFFF0E8)  // hottest rose spark
private val CriOnBody = Color(0xFFFFE9EE)     // text on wine fill

// raw colors: VIOLET / AMETHYST — deep violet bodies + amethyst metal (patch 138)
private val VioBody = Color(0xFF2A1240)       // mid violet
private val VioBodyDeep = Color(0xFF150A22)   // darkest violet
private val VioBodySoft = Color(0xFF4A2A6E)   // lighter violet stop
private val VioMetal = Color(0xFFC9A0FF)      // amethyst (M3 primary, rims)
private val VioMetalLight = Color(0xFFE0C7FF) // amethyst highlight
private val VioMetalDark = Color(0xFF8C6AB8)  // dim amethyst
private val VioMetalCore = Color(0xFFF3EAFF)  // hottest amethyst spark
private val VioOnBody = Color(0xFFEDE0FF)     // text on violet fill

// raw colors: EMERALD / PLATINUM — emerald bodies + colorless platinum metal (patch 138)
private val EmrBody = Color(0xFF0E2A20)       // mid emerald
private val EmrBodyDeep = Color(0xFF06140F)   // darkest emerald
private val EmrBodySoft = Color(0xFF1C5038)   // lighter emerald stop
private val EmrMetal = Color(0xFFB8D8C8)      // platinum (M3 primary, rims)
private val EmrMetalLight = Color(0xFFD8F0E4) // platinum highlight
private val EmrMetalDark = Color(0xFF7FA893)  // dim platinum
private val EmrMetalCore = Color(0xFFFFFFFF)  // hottest platinum spark
private val EmrOnBody = Color(0xFFE4F2EB)     // text on emerald fill

val DefaultBrandPalette = KuvaBrandPalette(
    DefGreen, DefGreenDeep, DefGreenSoft,
    DefMetal, DefMetalLight, DefMetalDark, DefMetalCore, DefOnMetalSoft,
)

val BlueSilverBrandPalette = KuvaBrandPalette(
    BluSteel, BluSteelDeep, BluSteelSoft,
    SilMetal, SilMetalLight, SilMetalDark, SilMetalCore, Frost,
)

val OceanBrandPalette = KuvaBrandPalette(
    OcnBody, OcnBodyDeep, OcnBodySoft,
    OcnMetal, OcnMetalLight, OcnMetalDark, OcnMetalCore, OcnOnBody,
)

val CrimsonBrandPalette = KuvaBrandPalette(
    CriBody, CriBodyDeep, CriBodySoft,
    CriMetal, CriMetalLight, CriMetalDark, CriMetalCore, CriOnBody,
)

val VioletBrandPalette = KuvaBrandPalette(
    VioBody, VioBodyDeep, VioBodySoft,
    VioMetal, VioMetalLight, VioMetalDark, VioMetalCore, VioOnBody,
)

val EmeraldBrandPalette = KuvaBrandPalette(
    EmrBody, EmrBodyDeep, EmrBodySoft,
    EmrMetal, EmrMetalLight, EmrMetalDark, EmrMetalCore, EmrOnBody,
)

/** Active brand theme id — set on app start from DataStore and instantly from the Settings card. */
object KuvaBrand {
    private val _id = mutableStateOf("default")
    var id: String
        get() = _id.value
        set(v) { _id.value = v }
    val current: KuvaBrandPalette
        get() = when (_id.value) {
            "blue_silver" -> BlueSilverBrandPalette
            "ocean" -> OceanBrandPalette      // patch 137
            "crimson" -> CrimsonBrandPalette  // patch 138
            "violet" -> VioletBrandPalette    // patch 138
            "emerald" -> EmeraldBrandPalette  // patch 138
            else -> DefaultBrandPalette
        }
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
