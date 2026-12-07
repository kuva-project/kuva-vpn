package com.kuva.vpn.ui.apps

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.animation.core.animateFloat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kuva.vpn.R

// ---- patch 304: metal chip spec, identical to the MyConfigs metal buttons ----
private val SelBodyBrush: Brush get() = Brush.linearGradient(
    0f to com.kuva.vpn.ui.theme.ForestGreenSoft,
    0.55f to com.kuva.vpn.ui.theme.ForestGreen,
    1f to com.kuva.vpn.ui.theme.ForestGreenDeep,
    start = androidx.compose.ui.geometry.Offset(300f, 0f),
    end = androidx.compose.ui.geometry.Offset(0f, 300f),
)

private val BtnGlassBrush = Brush.verticalGradient(
    0f to Color.White.copy(alpha = 0.12f),
    0.35f to Color.White.copy(alpha = 0.04f),
    0.6f to Color.Transparent,
)

// patch 370: immutable snapshot of one installed app - built once off the main
// thread so search filtering and list rows never call PackageManager again.
private data class AppEntry(
    val pkg: String,
    val label: String,
    val labelLower: String,
    val icon: android.graphics.Bitmap?,
)

// patch 370-a: rasterize ANY drawable (AdaptiveIcon / vector / bitmap) onto a
// canvas so every app gets a visible icon - a plain `as? BitmapDrawable`
// returned null for adaptive icons (most apps on API 26+).
private fun drawableToBitmap(d: android.graphics.drawable.Drawable): android.graphics.Bitmap {
    val w = if (d.intrinsicWidth > 0) d.intrinsicWidth else 96
    val h = if (d.intrinsicHeight > 0) d.intrinsicHeight else 96
    val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    d.setBounds(0, 0, w, h)
    d.draw(c)
    return bmp
}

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

/**
 * Installed-app picker for split tunneling. Multi-select with search,
 * select-all / clear, icons. Result persisted as a package-name set.
 */
@Composable
fun AppPickerScreen(
    selected: Set<String>,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var checked by remember { mutableStateOf(selected) }
    val pm = context.packageManager

    // patch 370: load + sort on a background dispatcher - getApplicationLabel
    // loads ApkAssets from disk per app on MIUI and froze the main thread (ANR
    // reported 2026-12-04, APP_SCOUT_HANG). Labels, lowercase keys and icons
    // are resolved once off-thread into AppEntry.
    LaunchedEffect(Unit) {
        apps = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            // patch 370-b: keep only launchable apps - drops system services,
            // non-UI components and orphan packages that cluttered the list.
            // Real system apps (browser, gallery, phone...) keep their place
            // because they have a launch intent too.
            pm.getInstalledApplications(0)
                .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
                .map { info ->
                val label = runCatching { pm.getApplicationLabel(info).toString() }
                    .getOrDefault(info.packageName)
                AppEntry(
                    pkg = info.packageName,
                    label = label,
                    labelLower = label.lowercase(),
                    icon = runCatching { pm.getApplicationIcon(info) }
                        .getOrNull()?.let { drawableToBitmap(it) },
                )
            }.sortedBy { it.labelLower }
        }
    }

    val filtered = apps.filter {
        query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.select_apps)) },
        text = {
            Column {
                // patch 306: EXACT clone of the MyConfigs clipboard button (Button, not chip)
                val goldTxt = TextStyle(brush = Brush.linearGradient(
                    listOf(com.kuva.vpn.ui.theme.GoldLight, com.kuva.vpn.ui.theme.Gold)))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // patch 312: NO Material Button at all — a hand-drawn frame,
                    // so the 36dp height is absolute (border + green body + glass
                    // all end exactly at 36dp, nothing can inflate it)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .requiredHeight(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SelBodyBrush)
                            .border(2.dp, shimmerGoldBorder(), RoundedCornerShape(12.dp))
                            .background(BtnGlassBrush)
                            .clickable { checked = apps.map { it.pkg }.toSet() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(stringResource(R.string.select_all), style = goldTxt,
                            fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    // patch 312: NO Material Button at all — a hand-drawn frame,
                    // so the 36dp height is absolute (border + green body + glass
                    // all end exactly at 36dp, nothing can inflate it)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .requiredHeight(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SelBodyBrush)
                            .border(2.dp, shimmerGoldBorder(), RoundedCornerShape(12.dp))
                            .background(BtnGlassBrush)
                            .clickable { checked = emptySet() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(stringResource(R.string.clear_selection), style = goldTxt,
                            fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    singleLine = true,
                )
                Text(stringResource(R.string.apps_count, checked.size),
                    style = MaterialTheme.typography.labelSmall)
                // patch 370: brief spinner while the background scan fills the list
                if (apps.isEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    }
                }
                LazyColumn(modifier = Modifier.height(340.dp)) {
                    items(filtered) { app ->
                        val pkg = app.pkg
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // patch 370-a: bitmap rasterized once during the background scan
                            val bmp = app.icon
                            bmp?.let {
                                Image(
                                    bitmap = it.asImageBitmap(),
                                    contentDescription = null,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(app.label,
                                    style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                Text(pkg, style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                            // patch 317: selected = green-gradient box + gold check
                            val isOn = pkg in checked
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (isOn) SelBodyBrush else SolidColor(Color.Transparent))
                                    .border(
                                        1.5.dp,
                                        if (isOn) SolidColor(com.kuva.vpn.ui.theme.Gold)
                                        else SolidColor(Color.White.copy(alpha = 0.35f)),
                                        RoundedCornerShape(7.dp),
                                    )
                                    .clickable {
                                        checked = if (isOn) checked - pkg else checked + pkg
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isOn) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = null,
                                        tint = com.kuva.vpn.ui.theme.Gold,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            // patch 301: gold actions
            TextButton(onClick = { onConfirm(checked.toSet()) }) {
                Text(stringResource(R.string.save), color = com.kuva.vpn.ui.theme.Gold, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel), color = com.kuva.vpn.ui.theme.Gold) }
        },
    )
}
