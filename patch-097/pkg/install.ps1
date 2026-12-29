# Kuva Patch 097 - SNI Manager Sheet (saved hosts, add/remove, restart-on-change)
# COPY-ONLY installer. ASCII-only.
param(
    [string]$ProjectRoot = "D:\My Project\KUVA"
)
$ErrorActionPreference = "Stop"
$src = Join-Path $PSScriptRoot "files"

$targets = @("SwiftCoreManager.kt","SettingsScreen.kt","SettingsViewModel.kt","SettingsRepository.kt","KuvaVpnService.kt","DashboardScreen.kt","DashboardViewModel.kt")
foreach ($name in $targets) {
    $hits = Get-ChildItem -Recurse -Filter $name -Path (Join-Path $ProjectRoot "app\src") -ErrorAction SilentlyContinue
    if ($hits.Count -ne 1) { throw "$name found $($hits.Count) times (need exactly 1)" }
    Copy-Item (Join-Path $src $name) $hits[0].FullName -Force
    Write-Host "patched: $($hits[0].FullName)"
}

$fa = Get-ChildItem -Recurse -Filter "strings.xml" -Path (Join-Path $ProjectRoot "app\src\main\res\values-fa") -ErrorAction SilentlyContinue
if ($fa.Count -ne 1) { throw "values-fa strings.xml not found" }
Copy-Item (Join-Path $src "strings-fa.xml") $fa[0].FullName -Force
Write-Host "replaced: $($fa[0].FullName)"

$en = Get-ChildItem -Recurse -Filter "strings.xml" -Path (Join-Path $ProjectRoot "app\src\main\res\values") -ErrorAction SilentlyContinue
if ($en.Count -ne 1) { throw "values strings.xml not found" }
Copy-Item (Join-Path $src "strings-en.xml") $en[0].FullName -Force
Write-Host "replaced: $($en[0].FullName)"

Write-Host "=== 097 DONE. Sync + Rebuild in Android Studio, then Run (DEBUG) ==="
Write-Host "Test: Settings > Kuva Swift > MASQUE SNI -> sheet with Default +"
Write-Host "      saved hosts (trash icon, confirm dialog) + Add SNI; cap 8;"
Write-Host "      select/remove while connected -> reconnect."
