# KUVA patch 100 (android): Irancell DPI compat TEST build
# Three changes, all inside SwiftCoreManager.kt, all reversible:
#   1) masque SNI default -> consumer-masque.cloudflareclient.com (2.4.0 behaviour)
#   2) wg "auto" noize -> aggressive (was: core default balanced)
#   3) tighter h2 keepalive (interval 10s / timeout 12s) via env
$ErrorActionPreference = "Stop"
$target = "D:\My Project\KUVA\app\src\main\java\com\kuva\vpn\core\engine\SwiftCoreManager.kt"
if (-not (Test-Path $target)) { Write-Host "TARGET NOT FOUND: $target" -ForegroundColor Red; exit 1 }
Write-Host "  target: $target"

# backup
$bk = "$target.patch100.bak"
Copy-Item $target $bk -Force

$t = [IO.File]::ReadAllText($target)
$nl = if ($t.Contains("`r`n")) { "`r`n" } else { "`n" }
$ok = 0

# ---- fix 1: masque SNI default ----
$a1 = '            if (transport == "masque" && sni.isNotBlank()) { add("--masque-sni"); add(sni) }'
$n1 = @'
            // patch 100 (Irancell test): Aether 2.5.0 changed the default
            // MASQUE SNI to www.cloudflare.com; Irancell DPI kills those
            // sessions mid-flow (handshake green, data stalled ~40 s in).
            // Send the official WARP client name (the 2.4.0 behaviour)
            // whenever the user picked no custom SNI.
            if (transport == "masque") {
                add("--masque-sni")
                add(if (sni.isNotBlank()) sni else "consumer-masque.cloudflareclient.com")
            }
'@.Replace("`n", $nl).TrimEnd()
if ($t.Contains($a1)) { $t = $t.Replace($a1, $n1); $ok++; Write-Host "  OK: fix 1 (masque SNI default)" -ForegroundColor Green }
else { Write-Host "  MISS: fix 1 anchor" -ForegroundColor Red }

# ---- fix 2: wg auto noize -> aggressive ----
$a2 = '"auto" -> if (transport != "wireguard") { add("--noize"); add("firewall") }'
$n2 = '"auto" -> if (transport == "wireguard") { add("--noize"); add("aggressive") } else { add("--noize"); add("firewall") }'
if ($t.Contains($a2)) { $t = $t.Replace($a2, $n2); $ok++; Write-Host "  OK: fix 2 (wg auto noize = aggressive)" -ForegroundColor Green }
else { Write-Host "  MISS: fix 2 anchor" -ForegroundColor Red }

# ---- fix 3: tighter h2 keepalive env ----
$a3 = '            pb.environment()["HOME"] = cfgDir.absolutePath'
$n3 = @'
            pb.environment()["HOME"] = cfgDir.absolutePath
            // patch 100 (Irancell test): tighter h2 keepalive so a stalled
            // flow is dropped and reconnected in ~12 s instead of ~20 s
            pb.environment()["AETHER_MASQUE_H2_KEEPALIVE_SECS"] = "10"
            pb.environment()["AETHER_MASQUE_H2_KEEPALIVE_TIMEOUT_SECS"] = "12"
'@.Replace("`n", $nl).TrimEnd()
if ($t.Contains($a3)) { $t = $t.Replace($a3, $n3); $ok++; Write-Host "  OK: fix 3 (h2 keepalive env)" -ForegroundColor Green }
else { Write-Host "  MISS: fix 3 anchor" -ForegroundColor Red }

if ($ok -ne 3) { Write-Host "FAILED: only $ok/3 fixes applied - file restored, send output" -ForegroundColor Red; Copy-Item $bk $target -Force; exit 1 }
[IO.File]::WriteAllText($target, $t)

# ---- verify (simple Contains checks - no tricky quoting) ----
$v = [IO.File]::ReadAllText($target)
$c1 = $v.Contains("consumer-masque.cloudflareclient.com")
$c2 = $v.Contains('add("--noize"); add("aggressive")')
$c3 = $v.Contains("AETHER_MASQUE_H2_KEEPALIVE_TIMEOUT_SECS")
Write-Host ""
Write-Host ("verify: sni={0} wg-noize={1} keepalive={2}" -f $c1, $c2, $c3) -ForegroundColor $(if ($c1 -and $c2 -and $c3) { "Green" } else { "Red" })
if (-not ($c1 -and $c2 -and $c3)) { Copy-Item $bk $target -Force; Write-Host "verify failed - restored from backup" -ForegroundColor Red; exit 1 }
Write-Host "== patch 100 installed. Build next: gradlew :app:assembleRelease ==" -ForegroundColor Green
