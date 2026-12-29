# KUVA Android Patch 092b - keep protocol/engine brand names in English (fa strings)
$ErrorActionPreference = "Stop"
$dst = "app\src\main\res\values-fa\strings.xml"
Copy-Item (Join-Path $PSScriptRoot "strings.xml") $dst -Force
Write-Host "patched: $dst (092b: MASQUE/WireGuard/Gool/Xray/Kuva Swift/URnetwork stay English)"
Write-Host "=== 092b DONE. Now: .\gradlew :app:assembleRelease ==="
