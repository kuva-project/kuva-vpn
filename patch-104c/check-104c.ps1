# KUVA 16KB ELF alignment check v2 - pure PowerShell, corrected ELF offsets
$ErrorActionPreference = "Stop"
$apk = "app\build\outputs\apk\release\KUVAVpn-v1.4.2-universal.apk"
if (-not (Test-Path $apk)) { Write-Host "APK not found: $apk - build first" -ForegroundColor Red; exit 1 }
$out = "$env:TEMP\kuva-104c-libs"
if (Test-Path $out) { Remove-Item $out -Recurse -Force }
New-Item -ItemType Directory -Force -Path $out | Out-Null
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::OpenRead((Resolve-Path $apk).Path)
try {
  foreach ($e in $zip.Entries) {
    if ($e.FullName -like "lib/*/*.so") {
      $dst = Join-Path $out ($e.FullName -replace '/', '\')
      $dstDir = Split-Path $dst -Parent
      if (-not (Test-Path $dstDir)) { New-Item -ItemType Directory -Force -Path $dstDir | Out-Null }
      [System.IO.Compression.ZipFileExtensions]::ExtractToFile($e, $dst, $true)
    }
  }
} finally { $zip.Dispose() }

# ELF64: e_phoff@0x30, e_phentsize@0x36, e_phnum@0x38 ; phdr p_align@0x30
# ELF32: e_phoff@0x1C, e_phentsize@0x2A, e_phnum@0x2C ; phdr p_align@0x18
$PAGE = 16384
$bad = 0; $ok = 0
Get-ChildItem $out -Recurse -Filter *.so | ForEach-Object {
  $fs = [IO.File]::OpenRead($_.FullName)
  try {
    $hdr = New-Object byte[] 64
    if ($fs.Read($hdr, 0, 64) -lt 64 -or $hdr[0] -ne 0x7F) { return }
    $is64 = ($hdr[4] -eq 2)
    if ($is64) {
      $phoff    = [BitConverter]::ToUInt64($hdr, 0x30)
      $phentsize= [BitConverter]::ToUInt16($hdr, 0x36)
      $phnum    = [BitConverter]::ToUInt16($hdr, 0x38)
    } else {
      $phoff    = [BitConverter]::ToUInt32($hdr, 0x1C)
      $phentsize= [BitConverter]::ToUInt16($hdr, 0x2A)
      $phnum    = [BitConverter]::ToUInt16($hdr, 0x2C)
    }
    $worst = 0; $loads = 0
    $fs.Position = [int64]$phoff
    for ($i = 0; $i -lt $phnum; $i++) {
      $ph = New-Object byte[] $phentsize
      if ($fs.Read($ph, 0, $phentsize) -lt $phentsize) { break }
      $ptype = [BitConverter]::ToUInt32($ph, 0)
      if ($ptype -ne 1) { continue }  # PT_LOAD only
      $loads++
      if ($is64) { $align = [BitConverter]::ToUInt64($ph, 0x30) } else { $align = [BitConverter]::ToUInt32($ph, 0x18) }
      if ($align -gt 0 -and ($worst -eq 0 -or $align -lt $worst)) { $worst = $align }
    }
    if ($loads -eq 0) { return }
    $kb = [int]($worst / 1024)
    if ($worst -ge $PAGE) { $ok++; Write-Host "OK  align=$kb`K  $($_.Directory.Name)/$($_.Name)" }
    else { $bad++; Write-Host "BAD align=$kb`K  $($_.Directory.Name)/$($_.Name)" -ForegroundColor Red }
  } finally { $fs.Close() }
}
Write-Host ""
Write-Host "summary: OK=$ok BAD=$bad"
if ($bad -gt 0) { Write-Host "RESULT: $bad lib(s) need 16KB rebuild" -ForegroundColor Red; exit 1 }
Write-Host "ALL GREEN: every ELF is 16KB-page safe - Play/Android 15+ requirement met" -ForegroundColor Green
