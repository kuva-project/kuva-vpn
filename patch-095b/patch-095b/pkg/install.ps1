# Kuva Patch 095b - fixed: Persian strings restored + rows in the right card
# SAFETY: this installer only COPIES files — no text editing of Persian
# content (the 095 installer corrupted values-fa via PS5.1 ANSI reads).
# This file is intentionally ASCII-only.
param(
    [string]$ProjectRoot = "D:\My Project\KUVA"
)
$ErrorActionPreference = "Stop"
$src = Join-Path $PSScriptRoot "files"

# 1) Kotlin files (searched by name, replaced wholesale)
$targets = @("SwiftCoreManager.kt","SettingsScreen.kt","SettingsViewModel.kt","SettingsRepository.kt","KuvaVpnService.kt")
foreach ($name in $targets) {
    $hits = Get-ChildItem -Recurse -Filter $name -Path (Join-Path $ProjectRoot "app\src") -ErrorAction SilentlyContinue
    if ($hits.Count -ne 1) { throw "$name found $($hits.Count) times (need exactly 1)" }
    Copy-Item (Join-Path $src $name) $hits[0].FullName -Force
    Write-Host "patched: $($hits[0].FullName)"
}

# 2) Persian strings: FULL replacement with the repaired file
$fa = Get-ChildItem -Recurse -Filter "strings.xml" -Path (Join-Path $ProjectRoot "app\src\main\res\values-fa") -ErrorAction SilentlyContinue
if ($fa.Count -ne 1) { throw "values-fa strings.xml not found" }
Copy-Item (Join-Path $src "strings-fa.xml") $fa[0].FullName -Force
Write-Host "restored: $($fa[0].FullName) (repaired Persian + new keys)"

# 3) English strings: append the ASCII addendum once (English-only = safe)
$en = Get-ChildItem -Recurse -Filter "strings.xml" -Path (Join-Path $ProjectRoot "app\src\main\res\values") -ErrorAction SilentlyContinue
if ($en.Count -ne 1) { throw "values strings.xml not found" }
$enText = [System.IO.File]::ReadAllText($en[0].FullName)
$add = [System.IO.File]::ReadAllText((Join-Path $src "strings-en-addendum.xml"))
if (-not $enText.Contains('name="scan_mode_balanced"')) {
    $new = $enText.Replace("</resources>", ($add.TrimEnd() + "`n</resources>"))
    [System.IO.File]::WriteAllText($en[0].FullName, $new, (New-Object System.Text.UTF8Encoding($false)))
    Write-Host "extended: $($en[0].FullName) (EN option labels)"
} else {
    Write-Host "EN strings already present: $($en[0].FullName)"
}

Write-Host "=== 095b DONE. Sync + Rebuild in Android Studio, then Run (DEBUG) ==="
Write-Host "Check: EN app language -> scan/noize rows English, inside Kuva Swift card."
Write-Host "       FA language -> whole app Persian again (mojibake gone)."
