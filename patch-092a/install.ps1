# KUVA Android Patch 092a - Sotoon CDN CIDRs always-direct (hoosha.ai fix)
# Usage: powershell -ExecutionPolicy Bypass -File .\install.ps1
$ErrorActionPreference = "Stop"
$dst = "app\src\main\java\com\kuva\vpn\core\config\XrayConfigBuilder.kt"
Copy-Item (Join-Path $PSScriptRoot "XrayConfigBuilder.kt") $dst -Force
Write-Host "patched: $dst (092a: Sotoon /22 CIDRs before geoip:IR)"
Write-Host "=== 092a DONE. Now: .\gradlew :app:assembleRelease ==="
