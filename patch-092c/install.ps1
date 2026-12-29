# KUVA Android Patch 092c - cap in-app font scale at 1.1x (fix XL/XXL layout breakage)
$ErrorActionPreference = "Stop"
$dst = "app\src\main\java\com\kuva\vpn\ui\MainActivity.kt"
Copy-Item (Join-Path $PSScriptRoot "MainActivity.kt") $dst -Force
Write-Host "patched: $dst (092c: fontScale cap 1.1 via attachBaseContext)"
Write-Host "=== 092c DONE. Now: Sync + Rebuild in Android Studio (or .\gradlew :app:assembleRelease) ==="
