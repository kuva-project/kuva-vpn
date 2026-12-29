# KUVA patch 104 diagnostic: 16KB ELF alignment check on release APK libs
$ErrorActionPreference = "Stop"
$py = "python"
try { & $py --version | Out-Null } catch { $py = "py" }
$apk = "app\build\outputs\apk\release\KUVAVpn-v1.4.2-universal.apk"
if (-not (Test-Path $apk)) { Write-Host "APK not found: $apk - build first" -ForegroundColor Red; exit 1 }
$out = "$env:TEMP\kuva-104-libs"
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
Write-Host "extracted $($out)\lib"
& $py (Join-Path $PSScriptRoot "check_16kb.py") "$out\lib"
Write-Host "exit=$LASTEXITCODE"
