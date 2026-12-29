# KUVA 16KB ELF alignment check v3 - corrected ELF32 p_align offset (0x1C)
$ErrorActionPreference = "Continue"
$apk = "app\build\outputs\apk\release\KUVAVpn-v1.4.2-universal.apk"
if (-not (Test-Path $apk)) { Write-Host "APK not found: $apk - build first" -ForegroundColor Red; exit 1 }
$out = "$env:TEMP\kuva-104d-libs"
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

# ELF64 phdr: p_type@0 p_flags@4 p_offset@8 p_vaddr@0x10 p_filesz@0x18 p_memsz@0x20 p_align@0x30
# ELF32 phdr: p_type@0 p_offset@4 p_vaddr@8  p_paddr@0xC  p_filesz@0x10 p_memsz@0x14 p_flags@0x18 p_align@0x1C
# ELF64 hdr: e_phoff@0x30(8B) e_phentsize@0x36(2B) e_phnum@0x38(2B)
# ELF32 hdr: e_phoff@0x1C(4B) e_phentsize@0x2A(2B) e_phnum@0x2C(2B)
$PAGE = 16384
$bad = 0; $ok = 0
$libs = @(Get-ChildItem $out -Recurse -Filter *.so)
Write-Host "libs found: $($libs.Count)"
foreach ($l in $libs) {
  try {
    $fs = [IO.File]::OpenRead($l.FullName)
    try {
      $hdr = New-Object byte[] 64
      if ($fs.Read($hdr, 0, 64) -lt 64 -or $hdr[0] -ne 0x7F) { continue }
      $is64 = ($hdr[4] -eq 2)
      if ($is64) {
        $phoff     = [BitConverter]::ToUInt64($hdr, 0x30)
        $phentsize = [BitConverter]::ToUInt16($hdr, 0x36)
        $phnum     = [BitConverter]::ToUInt16($hdr, 0x38)
        $alignOff  = 0x30
      } else {
        $phoff     = [BitConverter]::ToUInt32($hdr, 0x1C)
        $phentsize = [BitConverter]::ToUInt16($hdr, 0x2A)
        $phnum     = [BitConverter]::ToUInt16($hdr, 0x2C)
        $alignOff  = 0x1C
      }
      $worst = 0; $loads = 0
      $fs.Position = [int64]$phoff
      for ($i = 0; $i -lt $phnum; $i++) {
        $ph = New-Object byte[] $phentsize
        if ($fs.Read($ph, 0, $phentsize) -lt $phentsize) { break }
        $ptype = [BitConverter]::ToUInt32($ph, 0)
        if ($ptype -ne 1) { continue }
        $loads++
        if ($is64) { $align = [BitConverter]::ToUInt64($ph, $alignOff) } else { $align = [BitConverter]::ToUInt32($ph, $alignOff) }
        if ($align -gt 0 -and ($worst -eq 0 -or $align -lt $worst)) { $worst = $align }
      }
      if ($loads -eq 0) { continue }
      $kb = [int]($worst / 1024)
      $name = "$($l.Directory.Name)/$($l.Name)"
      if ($worst -ge $PAGE) { $ok++; Write-Host "OK  align=$kb`K  $name" }
      else { $bad++; Write-Host "BAD align=$kb`K  $name" -ForegroundColor Red }
    } finally { $fs.Close() }
  } catch { Write-Host "ERR reading $($l.Name): $($_.Exception.Message)" -ForegroundColor Yellow }
}
Write-Host ""
Write-Host "summary: OK=$ok BAD=$bad"
if ($bad -gt 0) { Write-Host "RESULT: $bad lib(s) below 16KB alignment" -ForegroundColor Red; exit 1 }
Write-Host "ALL GREEN: every ELF is 16KB-page safe" -ForegroundColor Green
