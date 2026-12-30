# check-104d4: 16KB page-size verifier - handles ELF32 and ELF64
$ErrorActionPreference = 'Stop'
$apks = Get-ChildItem "app\build\outputs\apk\release" -Filter *.apk
if (-not $apks) { throw 'no release APKs found' }
$tmp = Join-Path $env:TEMP 'chk104d3'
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
    $class = $bytes[4]  # 1 = ELF32, 2 = ELF64
    $is32 = ($class -eq 1)
    if ($is32) {
      $phoff = [BitConverter]::ToUInt32($bytes, 0x1C)
      $phentsize = [BitConverter]::ToUInt16($bytes, 0x2A)
      $phnum = [BitConverter]::ToUInt16($bytes, 0x2C)
    } else {
      $phoff = [BitConverter]::ToInt64($bytes, 0x20)
      $phentsize = [BitConverter]::ToUInt16($bytes, 0x36)
      $phnum = [BitConverter]::ToUInt16($bytes, 0x38)
    }
    $align = 0
    for ($i = 0; $i -lt $phnum; $i++) {
      $off = [int]($phoff + $i * $phentsize)
      $ptype = [BitConverter]::ToUInt32($bytes, $off)
      if ($ptype -eq 1) {
        if ($is32) { $align = [BitConverter]::ToUInt32($bytes, $off + 28) }
        else { $align = [BitConverter]::ToUInt64($bytes, $off + 48) }
        break
      }
    }
    $name = $apk.BaseName + ' / ' + $lib.Name
    if ($align -ge 16384) { $ok++; Write-Host ('  OK  ' + $name + '  align=' + $align) }
    else { $bad++; Write-Host ('  BAD ' + $name + '  align=' + $align) }
  }
}
Remove-Item $tmp -Recurse -Force
Write-Host ('RESULT: OK=' + $ok + '  BAD=' + $bad)
