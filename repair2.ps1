# KUVA repair part 2.
# PHASE A (android, D:\My Project\kuva-repo -> github kuva-vpn):
#   rewrite local tag v1.1.1 stripping ONLY app/build/ (108MB debug APKs
#   exceed GitHub limit; sources stay), force-push it, cleanup.
# PHASE B (desktop, D:\My Project\Kuva-Desktop-Repo -> github Kuva-Desktop):
#   strip android-only top-level paths from desktop history (android
#   commits got in via pull --rebase), prune empty commits, re-tag v1.4.2
#   on the clean tip, delete other local tags, set origin to Kuva-Desktop,
#   push main + v1.4.2, verify.
# Run: powershell -ExecutionPolicy Bypass -File repair2.ps1
$ErrorActionPreference = "Stop"

$androidRepo = "D:\My Project\kuva-repo"
$desktopRepo = "D:\My Project\Kuva-Desktop-Repo"
$androidGH   = "https://github.com/kuva-project/kuva-vpn.git"
$desktopGH   = "https://github.com/kuva-project/Kuva-Desktop.git"
$desktopWork = "D:\My Project\Kuva-Desktop"

# ---------------- PHASE A ----------------
Write-Host "===== PHASE A: android tag v1.1.1 (strip app/build only) ====="
Set-Location $androidRepo
$url = git remote get-url origin
if ($url -ne $androidGH) { Write-Host "UNEXPECTED ORIGIN: $url - ABORT" -ForegroundColor Red; exit 1 }
$tip = (git rev-parse HEAD).Trim()
if ($tip -ne "d2f49dc933744ccb3a24994ea2f39ce350400c46") {
    Write-Host "HEAD is $tip - expected d2f49dc - ABORT" -ForegroundColor Red; exit 1
}
Write-Host "  origin + HEAD OK"

Write-Host "== A1) rewrite tag v1.1.1: strip app/build/ only =="
$env:FILTER_BRANCH_SQUELCH_WARNING = "1"
git filter-branch --force --prune-empty `
    --index-filter "git rm -r --cached --ignore-unmatch -- 'app/build'" `
    --tag-name-filter cat -- refs/tags/v1.1.1
if ($LASTEXITCODE -ne 0) { Write-Host "FILTER FAILED - send output" -ForegroundColor Red; exit 1 }
git for-each-ref --format="%(refname)" refs/original/ | ForEach-Object { git update-ref -d $_ }
git reflog expire --expire=now --all
git gc --prune=now --quiet

Write-Host "== A2) push restored v1.1.1 =="
git push --force origin refs/tags/v1.1.1:refs/tags/v1.1.1
if ($LASTEXITCODE -ne 0) { Write-Host "PUSH v1.1.1 FAILED - send output" -ForegroundColor Red; exit 1 }

Write-Host "== A3) android remote verify =="
git ls-remote origin | Select-String "refs/tags/v1.1.1|refs/tags/v1.4.2|refs/heads/main"
Write-Host "  (main must be d2f49dc..., v1.1.1 present, v1.4.2 ABSENT)"

Remove-Item ".\repair-repos.ps1" -Force -ErrorAction SilentlyContinue

# ---------------- PHASE B ----------------
Write-Host ""
Write-Host "===== PHASE B: desktop history -> desktop-only, push to Kuva-Desktop ====="
Set-Location $desktopRepo
$cur = git remote get-url origin
Write-Host ("  origin currently: {0}" -f $cur)

Write-Host "== B1) android-only top-level paths (android tip tree minus desktop working dir minus shared) =="
$androidTop = git -C $androidRepo ls-tree --name-only d2f49dc933744ccb3a24994ea2f39ce350400c46
$workTop = @(Get-ChildItem $desktopWork -Directory | ForEach-Object { $_.Name })
$workTop += @(Get-ChildItem $desktopWork -File | ForEach-Object { $_.Name })
$shared = @("README.md",".gitignore","LICENSE","LICENSES","docs","gradle","gradlew","gradlew.bat",
            "settings.gradle.kts","build.gradle.kts","gradle.properties",".github",".gitattributes")
$strip = @()
foreach ($p in $androidTop) {
    $hit = $workTop | Where-Object { $_ -ieq $p }
    if (-not $hit -and ($shared -notcontains $p)) { $strip += $p }
}
if ($strip.Count -eq 0) {
    Write-Host "  nothing android-only found - desktop history is already desktop-only"
} else {
    $strip | ForEach-Object { Write-Host ("  will strip from desktop history: {0}" -f $_) -ForegroundColor Yellow }

    Write-Host "== B2) filter-branch desktop history (strip android paths, prune empty) =="
    $rmArgs = ($strip | ForEach-Object { '"' + $_ + '"' }) -join ' '
    $filter = "git rm -r --cached --ignore-unmatch -- $rmArgs"
    git filter-branch --force --prune-empty --index-filter $filter --tag-name-filter cat -- --all
    if ($LASTEXITCODE -ne 0) { Write-Host "FILTER FAILED - send output" -ForegroundColor Red; exit 1 }
    git for-each-ref --format="%(refname)" refs/original/ | ForEach-Object { git update-ref -d $_ }
    git reflog expire --expire=now --all
    git gc --prune=now --quiet
}

Write-Host "== B3) desktop-only verify: android dirs must be gone from tip tree =="
$tipTree = git ls-tree --name-only HEAD
$leak = $tipTree | Where-Object { $strip -contains $_ }
if ($leak) { Write-Host ("STILL PRESENT: {0}" -f ($leak -join ", ")) -ForegroundColor Red; exit 1 }
Write-Host "  tip tree is desktop-only:"
$tipTree | ForEach-Object { Write-Host ("    {0}" -f $_) }

Write-Host "== B4) re-create tag v1.4.2 on the clean tip =="
git tag -d v1.4.2 2>$null
git tag v1.4.2
Write-Host "== B5) delete every other local tag (android-era; originals live in kuva-vpn/bundle) =="
foreach ($t in (git tag -l)) { if ($t -ne "v1.4.2") { git tag -d $t | Out-Null } }
git tag -l

Write-Host "== B6) set origin to Kuva-Desktop and push =="
git remote set-url origin $desktopGH
$now = git remote get-url origin
if ($now -ne $desktopGH) { Write-Host "REMOTE SET FAILED - ABORT" -ForegroundColor Red; exit 1 }
Write-Host ("  origin now: {0}" -f $now)

git push --force origin main
if ($LASTEXITCODE -ne 0) {
    Write-Host "PUSH main FAILED - does github.com/kuva-project/Kuva-Desktop exist? If not, create it empty (no README) and re-run ONLY the push:" -ForegroundColor Red
    Write-Host "  cd 'D:\My Project\Kuva-Desktop-Repo'; git push --force origin main; git push origin v1.4.2" -ForegroundColor Red
    exit 1
}
git push origin v1.4.2
if ($LASTEXITCODE -ne 0) { Write-Host "PUSH v1.4.2 FAILED - send output" -ForegroundColor Red; exit 1 }

Write-Host "== B7) desktop remote verify =="
git ls-remote origin | Select-Object -First 10
Write-Host "===== done. Browser checks: ====="
Write-Host "  kuva-vpn    : main d2f49dc, tags original, NO v1.4.2, Releases + APKs intact"
Write-Host "  Kuva-Desktop: main = clean desktop-only tip, tag v1.4.2 present"
