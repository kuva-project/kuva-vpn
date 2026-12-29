# KUVA patch 104: 16KB page-size compliance (useLegacyPackaging = false)
$ErrorActionPreference = "Stop"
$p = "app\build.gradle.kts"
if (-not (Test-Path $p)) { Write-Host "target missing: $p" -ForegroundColor Red; exit 1 }
$t = [IO.File]::ReadAllText($p)

if ($t.Contains("useLegacyPackaging")) {
  # a packaging block already exists - report its state
  $has = $t.Contains("useLegacyPackaging = false")
  if ($has) { Write-Host "already fixed: useLegacyPackaging = false present" -ForegroundColor Yellow; exit 0 }
  Write-Host "existing packaging block uses legacy packaging - manual merge needed" -ForegroundColor Red
  Select-String -Path $p -Pattern "packaging|useLegacyPackaging" | ForEach-Object { $_.Line }
  exit 1
}

# find the android { ... } block: insert before its closing brace.
# Strategy: locate "android {" then the LAST "}" line before "dependencies {" or
# the first line that is exactly "}" at one-indent depth after android {.
$lines = [System.Collections.Generic.List[string]]($t -split "`r?`n")
$ai = -1
for ($i = 0; $i -lt $lines.Count; $i++) { if ($lines[$i] -match '^android\s*\{') { $ai = $i; break } }
if ($ai -lt 0) { Write-Host "android block not found" -ForegroundColor Red; exit 1 }
# walk to the matching closing brace of android { (depth counting)
$depth = 0; $close = -1
for ($i = $ai; $i -lt $lines.Count; $i++) {
  $depth += ([regex]::Matches($lines[$i], '\{')).Count
  $depth -= ([regex]::Matches($lines[$i], '\}')).Count
  if ($depth -le 0 -and $i -gt $ai) { $close = $i; break }
}
if ($close -lt 0) { Write-Host "android closing brace not found" -ForegroundColor Red; exit 1 }
$block = @(
  '',
  '    // patch 104: 16KB page-size compliance for Android 15+/Play - ship the',
  '    // native libs uncompressed and page-aligned instead of extracted at install',
  '    packaging {',
  '        jniLibs {',
  '            useLegacyPackaging = false',
  '        }',
  '    }'
)
$lines.Insert($close, ($block -join "`r`n"))
[IO.File]::WriteAllText($p, ($lines -join "`r`n"))
$v = [IO.File]::ReadAllText($p)
$c1 = $v.Contains('useLegacyPackaging = false')
$c2 = $v.Contains('packaging {')
Write-Host "verify: block=$c1 flag=$c2"
if ($c1 -and $c2) { Write-Host "== patch 104 installed. Next: gradlew :app:assembleRelease, then zipalign -c -P 16 16 ==" -ForegroundColor Green }
else { Write-Host "VERIFY FAILED" -ForegroundColor Red; exit 1 }
