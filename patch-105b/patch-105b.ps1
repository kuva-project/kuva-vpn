# KUVA patch 105: 16KB page-size ELF patch for Go-built core libs
# Patches PT_LOAD p_align 4096 -> 16384 in core-engine libs (with .bak backup)
# Safe: verifies (p_vaddr - p_offset) mod 16384 == 0 per segment before writing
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
    $br = New-Object System.IO.BinaryReader([IO.MemoryStream]::new($bytes))
    if ($is64) {
      $phoff = $br.ReadUInt64()  # placeholder; read via struct below
    }
    $br.Close()
    # read header fields manually (PS 5.1-safe)
    if ($is64) {
      $phoff     = [BitConverter]::ToUInt64($bytes, 0x30)
      $phentsize = [BitConverter]::ToUInt16($bytes, 0x36)
      $phnum     = [BitConverter]::ToUInt16($bytes, 0x38)
      $alignOff  = 0x30
      $vaddrOff  = 0x10
      $offsetOff = 0x08
    } else {
      $phoff     = [BitConverter]::ToUInt32($bytes, 0x1C)
      $phentsize = [BitConverter]::ToUInt16($bytes, 0x2A)
      $phnum     = [BitConverter]::ToUInt16($bytes, 0x2C)
      $alignOff  = 0x1C
      $vaddrOff  = 0x0C
      $offsetOff = 0x04
    }
    $alreadyOK = $true; $congruent = $true; $changed = $false
    $detail = @()
    for ($i = 0; $i -lt $phnum; $i++) {
      $base = [int64]($phoff + [int64]$i * [int64]$phentsize)
      $ptype = [BitConverter]::ToUInt32($bytes, $base)
      if ($ptype -ne 1) { continue }  # PT_LOAD only
      if ($is64) {
        $poff  = [BitConverter]::ToUInt64($bytes, $base + $offsetOff)
        $pvad  = [BitConverter]::ToUInt64($bytes, $base + $vaddrOff)
        $palign= [BitConverter]::ToUInt64($bytes, $base + $alignOff)
      } else {
        $poff  = [BitConverter]::ToUInt32($bytes, $base + $offsetOff)
        $pvad  = [BitConverter]::ToUInt32($bytes, $base + $vaddrOff)
        $palign= [BitConverter]::ToUInt32($bytes, $base + $alignOff)
      }
      $detail += "LOAD off=$poff vad=$pvad align=$palign"
      if ($palign -lt $PAGE) {
        $alreadyOK = $false
        $delta = ($pvad - $poff)
        if (($delta % $PAGE) -ne 0) { $congruent = $false }
      }
    }
    $tag = "$abi/$name"
    if ($alreadyOK) { Write-Host "OK   (already 16K) $tag"; $skipped++; continue }
    if (-not $congruent) {
      Write-Host "FAIL $tag - segments NOT congruent mod 16KB, patch would break loading:" -ForegroundColor Red
      $detail | ForEach-Object { Write-Host "     $_" }
      $failed++; continue
    }
    # write p_align = 16384 for every PT_LOAD below it
    for ($i = 0; $i -lt $phnum; $i++) {
      $base = [int64]($phoff + [int64]$i * [int64]$phentsize)
      $ptype = [BitConverter]::ToUInt32($bytes, $base)
      if ($ptype -ne 1) { continue }
      if ($is64) {
        $palign = [BitConverter]::ToUInt64($bytes, $base + $alignOff)
        if ($palign -ge $PAGE) { continue }
        [Array]::Copy([BitConverter]::GetBytes([UInt64]$PAGE), 0, $bytes, $base + $alignOff, 8)
      } else {
        $palign = [BitConverter]::ToUInt32($bytes, $base + $alignOff)
        if ($palign -ge $PAGE) { continue }
        [Array]::Copy([BitConverter]::GetBytes([UInt32]$PAGE), 0, $bytes, $base + $alignOff, 4)
      }
      $changed = $true
    }
    if ($changed) {
      Copy-Item $p "$p.bak-4k" -Force
      [IO.File]::WriteAllBytes($p, $bytes)
      Write-Host "PATCHED $tag (backup: $name.bak-4k)" -ForegroundColor Green
      $patched++
    }
  }
}
Write-Host ""
Write-Host "summary: patched=$patched already-ok=$skipped failed=$failed"
if ($failed -gt 0) { Write-Host "NOTE: failed libs need real rebuild (Go 1.22+ / -Wl,-z,max-page-size=16384)" -ForegroundColor Yellow; exit 1 }
Write-Host "== patch 105 done. Next: gradlew :app:assembleRelease, then run check-104d to verify ALL GREEN ==" -ForegroundColor Green
