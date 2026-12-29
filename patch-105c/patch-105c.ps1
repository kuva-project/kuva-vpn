# KUVA patch 105c: 16KB page-size ELF patch for Go-built core libs (clean, PS5.1)
# Patches PT_LOAD p_align 4096 -> 16384 in core-engine libs (with .bak-4k backup)
$ErrorActionPreference = "Stop"
$root = "core-engine\swift"
if (-not (Test-Path $root)) { Write-Host "missing: $root (run from D:\My Project\KUVA)" -ForegroundColor Red; exit 1 }
$targets = @("libaether.so","libgojni.so","libkuvaurnet.so","libpt.so")
$PAGE = 16384
$patched = 0; $skipped = 0; $failed = 0

foreach ($abi in @("arm64-v8a","armeabi-v7a","x86_64")) {
  foreach ($name in $targets) {
    $p = Join-Path $root (Join-Path $abi $name)
    if (-not (Test-Path $p)) { Write-Host "SKIP (missing) $abi/$name"; continue }
    $bytes = [IO.File]::ReadAllBytes($p)
    if ($bytes.Length -lt 64 -or $bytes[0] -ne 0x7F -or $bytes[1] -ne 0x45) { Write-Host "SKIP (not ELF) $abi/$name"; continue }
    $is64 = ($bytes[4] -eq 2)
    if ($is64) {
      $phoff     = [int64][BitConverter]::ToUInt64($bytes, 0x30)
      $phentsize = [int][BitConverter]::ToUInt16($bytes, 0x36)
      $phnum     = [int][BitConverter]::ToUInt16($bytes, 0x38)
      $alignOff  = 0x30; $vaddrOff = 0x10; $offsetOff = 0x08
    } else {
      $phoff     = [int64][BitConverter]::ToUInt32($bytes, 0x1C)
      $phentsize = [int][BitConverter]::ToUInt16($bytes, 0x2A)
      $phnum     = [int][BitConverter]::ToUInt16($bytes, 0x2C)
      $alignOff  = 0x1C; $vaddrOff = 0x0C; $offsetOff = 0x04
    }
    $tag = "$abi/$name"
    $alreadyOK = $true; $congruent = $true; $detail = @()
    for ($i = 0; $i -lt $phnum; $i++) {
      $base = $phoff + [int64]($i * $phentsize)
      $ptype = [BitConverter]::ToUInt32($bytes, [int]$base)
      if ($ptype -ne 1) { continue }
      if ($is64) {
        $poff   = [int64][BitConverter]::ToUInt64($bytes, [int]($base + $offsetOff))
        $pvad   = [int64][BitConverter]::ToUInt64($bytes, [int]($base + $vaddrOff))
        $palign = [int64][BitConverter]::ToUInt64($bytes, [int]($base + $alignOff))
      } else {
        $poff   = [int64][BitConverter]::ToUInt32($bytes, [int]($base + $offsetOff))
        $pvad   = [int64][BitConverter]::ToUInt32($bytes, [int]($base + $vaddrOff))
        $palign = [int64][BitConverter]::ToUInt32($bytes, [int]($base + $alignOff))
      }
      $detail += "LOAD off=$poff vad=$pvad align=$palign"
      if ($palign -lt $PAGE) {
        $alreadyOK = $false
        if ((($pvad - $poff) % $PAGE) -ne 0) { $congruent = $false }
      }
    }
    if ($alreadyOK) { Write-Host "OK   (already 16K) $tag"; $skipped++; continue }
    if (-not $congruent) {
      Write-Host "FAIL $tag - segments NOT congruent mod 16KB, needs real rebuild:" -ForegroundColor Red
      $detail | ForEach-Object { Write-Host "     $_" }
      $failed++; continue
    }
    for ($i = 0; $i -lt $phnum; $i++) {
      $base = $phoff + [int64]($i * $phentsize)
      $ptype = [BitConverter]::ToUInt32($bytes, [int]$base)
      if ($ptype -ne 1) { continue }
      if ($is64) {
        if ([int64][BitConverter]::ToUInt64($bytes, [int]($base + $alignOff)) -ge $PAGE) { continue }
        [Array]::Copy([BitConverter]::GetBytes([UInt64]$PAGE), 0, $bytes, [int]($base + $alignOff), 8)
      } else {
        if ([int64][BitConverter]::ToUInt32($bytes, [int]($base + $alignOff)) -ge $PAGE) { continue }
        [Array]::Copy([BitConverter]::GetBytes([UInt32]$PAGE), 0, $bytes, [int]($base + $alignOff), 4)
      }
    }
    Copy-Item $p "$p.bak-4k" -Force
    [IO.File]::WriteAllBytes($p, $bytes)
    Write-Host "PATCHED $tag (backup: $name.bak-4k)" -ForegroundColor Green
    $patched++
  }
}
Write-Host ""
Write-Host "summary: patched=$patched already-ok=$skipped failed=$failed"
if ($failed -gt 0) { Write-Host "NOTE: failed libs need real rebuild (Go 1.22+ or -Wl,-z,max-page-size=16384)" -ForegroundColor Yellow; exit 1 }
Write-Host "== patch 105c done. Next: gradlew :app:assembleRelease, then check-104d to verify ==" -ForegroundColor Green
