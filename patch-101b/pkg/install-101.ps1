# KUVA patch 101 v3: one-shot battery prompt (never re-prompts)
$ErrorActionPreference = "Stop"
$dst = "app\src\main\java\com\kuva\vpn\ui\dashboard\DashboardScreen.kt"
$src = Join-Path $PSScriptRoot "DashboardScreen.kt"
Copy-Item $src $dst -Force
$v = [IO.File]::ReadAllText((Join-Path (Get-Location) $dst))
$c1 = $v.Contains('patch 101v3: show the exemption prompt ONCE per install')
$c2 = $v.Contains('kuva_battery_101')
$c3 = $v.Contains('showMiuiStep')
Write-Host "verify: oneshot=$c1 prefs=$c2 miuiStep=$c3"
if ($c1 -and $c2 -and $c3) { Write-Host "== patch 101 v3 installed. Build next (Android Studio Run) ==" -ForegroundColor Green }
else { Write-Host "VERIFY FAILED" -ForegroundColor Red; exit 1 }
