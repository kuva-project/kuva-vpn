# Kuva Patch 095 - scan-mode + noize-mode selectors (Android)
param(
    [string]$ProjectRoot = "D:\My Project\KUVA"
)
$ErrorActionPreference = "Stop"
$src = Join-Path $PSScriptRoot "files"
$targets = @("SwiftCoreManager.kt","SettingsScreen.kt","SettingsViewModel.kt","SettingsRepository.kt","KuvaVpnService.kt")
foreach ($name in $targets) {
    $hits = Get-ChildItem -Recurse -Filter $name -Path (Join-Path $ProjectRoot "app\src") -ErrorAction SilentlyContinue
    if ($hits.Count -eq 0) { throw "$name not found under app\src" }
    if ($hits.Count -gt 1) { throw "$name found multiple times: $($hits.FullName -join '; ')" }
    Copy-Item (Join-Path $src $name) $hits[0].FullName -Force
    Write-Host "patched: $($hits[0].FullName)"
}

# --- strings: add swift_scan_mode wherever strings.xml files live ---
$faEntry  = '    <string name="swift_scan_mode">حالت اسکن گیت‌وی</string>'
$enEntry  = '    <string name="swift_scan_mode">Gateway scan mode</string>'
Get-ChildItem -Recurse -Filter "strings.xml" -Path (Join-Path $ProjectRoot "app\src\main\res") -ErrorAction SilentlyContinue | ForEach-Object {
    $t = Get-Content $_.FullName -Raw
    if ($t.Contains('name="swift_scan_mode"')) {
        Write-Host "strings already present: $($_.FullName)"
        return
    }
    $entry = if ($_.FullName -like "*values-en*") { $enEntry } else { $faEntry }
    $idx = $t.LastIndexOf("</resources>")
    if ($idx -lt 0) { throw "no </resources> in $($_.FullName)" }
    $t = $t.Insert($idx, $entry + "`n")
    Set-Content $_.FullName $t -NoNewline -Encoding UTF8
    Write-Host "strings added: $($_.FullName)"
}
Write-Host "=== 095 DONE. Now: Sync + Rebuild in Android Studio, then Run (DEBUG) ==="
