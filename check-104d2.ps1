# check-104d2: 16KB page-size verifier for all native libs inside release APKs
$ErrorActionPreference = 'Stop'
$apks = Get-ChildItem "app\build\outputs\apk\release" -Filter *.apk
if (-not $apks) { throw 'no release APKs found' }
$tmp = Join-Path $env:TEMP 'chk104d'
if (Test-Path $tmp) { Remove-Item $tmp -Recurse -Force }
New-Item $tmp -ItemType Directory | Out-Null
$ok = 0; $bad = 0
foreach ($apk in $apks) {
  Write-Host ('=== ' + $apk.Name + ' ===')
  $ex = Join-Path $tmp ($apk.BaseName)
  $zipCopy = Join-Path $tmp ($apk.BaseName + '.zip')
  Copy-Item $apk.FullName $zipCopy -Force
  Expand-Archive -Path $zipCopy -DestinationPath $ex -Force
  $libs = Get-ChildItem (Join-Path $ex 'lib') -Recurse -Filter *.so
  foreach ($lib in $libs) {
    $bytes = [System.IO.File]::ReadAllBytes($lib.FullName)
    # ELF: e_phoff at 0x20 (8 bytes LE), e_phentsize at 0x36 (2), e_phnum at 0x38 (2)
    $phoff = [BitConverter]::ToInt64($bytes, 0x20)
    $phentsize = [BitConverter]::ToUInt16($bytes, 0x36)
    $phnum = [BitConverter]::ToUInt16($bytes, 0x38)
    $align = 0
    for ($i = 0; $i -lt $phnum; $i++) {
      $off = $phoff + $i * $phentsize
      $ptype = [BitConverter]::ToUInt32($bytes, $off)
      if ($ptype -eq 1) { $align = [BitConverter]::ToUInt64($bytes, $off + 48); break }  # PT_LOAD
    }
    $name = $apk.BaseName + ' / ' + $lib.Name
    if ($align -ge 16384) { $ok++; Write-Host ('  OK  ' + $name + '  align=' + $align) }
    else { $bad++; Write-Host ('  BAD ' + $name + '  align=' + $align) }
  }
}
Remove-Item $tmp -Recurse -Force
Write-Host ('RESULT: OK=' + $ok + '  BAD=' + $bad)
