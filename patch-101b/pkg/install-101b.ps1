# KUVA patch 101b: battery-aware keepalive (screen off) + background scan cap
$ErrorActionPreference = "Stop"
$pairs = @(
  @{ s = "SwiftCoreManager.kt"; d = "app\src\main\java\com\kuva\vpn\core\engine\SwiftCoreManager.kt" },
  @{ s = "ConfigTester.kt";     d = "app\src\main\java\com\kuva\vpn\core\diagnostics\ConfigTester.kt" }
)
foreach ($p in $pairs) {
  $src = Join-Path $PSScriptRoot $p.s
  if (-not (Test-Path $src)) { Write-Host "src missing: $($p.s)" -ForegroundColor Red; exit 1 }
  if (-not (Test-Path $p.d)) { Write-Host "target missing: $($p.d)" -ForegroundColor Red; exit 1 }
  Copy-Item $src $p.d -Force
}
$v1 = [IO.File]::ReadAllText((Resolve-Path $pairs[0].d))
$v2 = [IO.File]::ReadAllText((Resolve-Path $pairs[1].d))
$c1 = $v1.Contains('patch 101b: battery-aware keepalive')
$c2 = $v1.Contains('AETHER_MASQUE_H2_KEEPALIVE_SECS')
$c3 = $v2.Contains('patch 101b: battery-aware parallelism cap')
$c4 = $v2.Contains('batchStage2')
Write-Host "verify: keepalive=$c1 env=$c2 scancap=$c3 stage2=$c4"
if ($c1 -and $c2 -and $c3 -and $c4) { Write-Host "== patch 101b installed. Build next (Android Studio Run) ==" -ForegroundColor Green }
else { Write-Host "VERIFY FAILED" -ForegroundColor Red; exit 1 }
