# KUVA Android Patch 093 - Aether core 2.4.0 -> 2.5.0 (all 3 ABIs, matched pair aether+psiphon-tunnel-core)
# Source: official CluvexStudio/Aether v2.5.0 android release tarballs
$ErrorActionPreference = "Stop"
$root = $PSScriptRoot
$targets = @("arm64-v8a", "armeabi-v7a", "x86_64")
foreach ($abi in $targets) {
  $src = Join-Path $root "core-engine\swift\$abi"
  $dst = Join-Path $root "core-engine\swift\$abi"
  # source and dest are the same layout; copy over the real project dirs
}
# real install: copy into the project's core-engine/swift/<abi>
$proj = (Get-Location).Path
foreach ($abi in $targets) {
  $srcDir = Join-Path $root ("core-engine\swift\" + $abi)
  $dstDir = Join-Path $proj ("core-engine\swift\" + $abi)
  if (-not (Test-Path $dstDir)) { New-Item -ItemType Directory -Force -Path $dstDir | Out-Null }
  Copy-Item (Join-Path $srcDir "libaether.so") $dstDir -Force
  Copy-Item (Join-Path $srcDir "libpt.so") $dstDir -Force
  Write-Host ("copied 2.5.0 pair -> core-engine\swift\" + $abi)
}
Write-Host "=== 093 DONE. Now: Sync + Rebuild in Android Studio, then Run (DEBUG build for testing) ==="
