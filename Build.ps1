# Kuva rescue build (v4 - auto-retry on Studio daemon locks, ASCII only)
# Usage:  .\build.ps1          -> assembleDebug
#         .\build.ps1 release  -> assembleRelease + bundleRelease
param([string]$Mode = "debug")

function Stop-Daemons {
    .\gradlew.bat --stop 2>$null | Out-Null
    Get-Process java -ErrorAction SilentlyContinue | Stop-Process -Force
    Start-Sleep -Seconds 3
}

function Invoke-Build([string]$log) {
    .\gradlew.bat --no-daemon assembleDebug 2>&1 | Out-File -Encoding utf8 $log
    Get-Content $log -Tail 8
}

function Invoke-Release {
    .\gradlew.bat --no-daemon assembleRelease 2>&1 | Out-File -Encoding utf8 rel_apk_log.txt
    Get-Content rel_apk_log.txt -Tail 8
    .\gradlew.bat --no-daemon bundleRelease 2>&1 | Out-File -Encoding utf8 rel_aab_log.txt
    Get-Content rel_aab_log.txt -Tail 8
}

Write-Host "== Stopping Gradle daemons ==" -ForegroundColor Cyan
Stop-Daemons

Write-Host "== Clearing locks ==" -ForegroundColor Cyan
Remove-Item -Recurse -Force ".gradle" -ErrorAction SilentlyContinue
Remove-Item -Recurse -Force "app\build" -ErrorAction SilentlyContinue
Remove-Item -Recurse -Force "build" -ErrorAction SilentlyContinue

Write-Host "== Building ($Mode) ==" -ForegroundColor Cyan
# Android Studio watches the project folder: extracting a patch zip makes it
# spawn its OWN daemon mid-build, which locks .gradle ("user-mapped section").
# Fix: when that exact error shows up, kill daemons and retry - up to 3 times.
$attempt = 0
while ($true) {
    $attempt++
    if ($Mode -eq "release") { Invoke-Release } else { Invoke-Build "build_log.txt" }

    $log = if ($Mode -eq "release") { "rel_apk_log.txt" } else { "build_log.txt" }
    $locked = Select-String -Path $log -Pattern "user-mapped section|Could not receive a message from the daemon" -Quiet
    if (-not $locked) { break }
    if ($attempt -ge 3) {
        Write-Host "  still locked after 3 attempts - close Android Studio, then run .\build.ps1 again." -ForegroundColor Red
        break
    }
    Write-Host "== Studio daemon locked the build - retry $attempt of 3 ==" -ForegroundColor Yellow
    Stop-Daemons
}
