# Kuva Patch 095c - repaired EN strings (double-mojibake) + FA engine names
# COPY-ONLY installer: no text editing of any res file, ever.
# This file is intentionally ASCII-only.
param(
    [string]$ProjectRoot = "D:\My Project\KUVA"
)
$ErrorActionPreference = "Stop"
$src = Join-Path $PSScriptRoot "files"

# 1) both strings files: full replacement with repaired versions
$fa = Get-ChildItem -Recurse -Filter "strings.xml" -Path (Join-Path $ProjectRoot "app\src\main\res\values-fa") -ErrorAction SilentlyContinue
if ($fa.Count -ne 1) { throw "values-fa strings.xml not found" }
Copy-Item (Join-Path $src "strings-fa.xml") $fa[0].FullName -Force
Write-Host "replaced: $($fa[0].FullName) (repaired Persian + Latin engine names + new keys)"

$en = Get-ChildItem -Recurse -Filter "strings.xml" -Path (Join-Path $ProjectRoot "app\src\main\res\values") -ErrorAction SilentlyContinue
if ($en.Count -ne 1) { throw "values strings.xml not found" }
Copy-Item (Join-Path $src "strings-en.xml") $en[0].FullName -Force
Write-Host "replaced: $($en[0].FullName) (repaired English + ASCII-safe new keys)"

Write-Host "=== 095c DONE. Sync + Rebuild in Android Studio, then Run (DEBUG) ==="
Write-Host "Check EN: no more odd characters; new pickers inside Kuva Swift card."
Write-Host "Check FA: engine rows read Xray Core / Kuva Swift / URnetwork (Latin)."
