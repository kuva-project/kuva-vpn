# KUVAVpn

[English](README.md) | [فارسی](README.fa.md)

<p align="center">
  <img src="art/brand/kuva_logo.png" alt="KUVAVpn" width="220"/>
</p>

<p align="center">
  <img src="art/screenshots/dashboard_connected.png" width="200"/>&nbsp;&nbsp;
  <img src="art/screenshots/free_configs.png" width="200"/>&nbsp;&nbsp;
  <img src="art/screenshots/my_configs.png" width="200"/>
</p>
<p align="center">
  <img src="art/screenshots/dashboard.png" width="200"/>&nbsp;&nbsp;
  <img src="art/screenshots/free_configs_pool.png" width="200"/>&nbsp;&nbsp;
  <img src="art/screenshots/settings.png" width="200"/>
</p>

Premium Android VPN client with **three engines**: the classic **Xray-core**
(VLESS / VMess / Trojan / Shadowsocks / SOCKS / HTTP; REALITY, TLS, WebSocket,
gRPC, HTTP/2, HTTPUpgrade, XHTTP transports) and the serverless **Kuva Swift**
(MASQUE via the bundled open-source Aether core, AGPL-3.0) that connects with
no profile at all — with a **transport switch** (MASQUE / WireGuard / Gool,
i.e. WARP ← MASQUE) and an optional per-country **Psiphon** layer (chain or
reverse). Kotlin + Jetpack Compose (Material 3), Clean Architecture + MVVM.

## Quick start

**Just want the app?** Download the latest APK from
[**Releases**](https://github.com/kuva-project/kuva-vpn/releases/latest):

| File | For |
|---|---|
| `KUVAVpn-vX.Y.Z-arm64-v8a.apk` | All modern phones (recommended) |
| `KUVAVpn-vX.Y.Z-armeabi-v7a.apk` | Older 32-bit phones |
| `KUVAVpn-vX.Y.Z-x86_64.apk` | Intel tablets / x86_64 emulators |
| `KUVAVpn-vX.Y.Z-universal.apk` | Works on any device (larger) |

Replace `X.Y.Z` with the latest version shown on the Releases page.
Minimum Android: **8.0 (API 26)**.

> **⚠️ Google Play Protect notice:** because the APK is downloaded from GitHub
> (outside Google Play), Play Protect may show *"Harmful app blocked — this app
> may be harmful"* on first install. Tap **Install anyway** — the release APKs
> are built and published directly in this repository and scan clean on
> [VirusTotal](https://www.virustotal.com/) (0/68 engines). A Play Protect
> appeal has been filed with Google to lift the warning.

### Updating

The app checks GitHub Releases for newer versions: **Settings → About KUVA VPN
→ Check for updates**. If a new version is found, tap **Download & install**
and confirm the system install dialog — your profiles and settings are kept.
First time only: if the app shows *"Install permission needed"*, tap it and
allow **Install unknown apps** for KUVAVpn, then retry.

### Themes

Six brand themes ship with the app — **Kuva** (default), **Steel**, **Ocean**,
**Ruby**, **Violet** and **Emerald** — switchable live from Settings, no
restart needed.

## Feature map

| Area | What's implemented |
|---|---|
| Real VPN tunnel | `VpnService` TUN + hev-socks5-tunnel (TUN→SOCKS) + Xray core (`core/service/KuvaVpnService.kt`, `core/tunnel/Tun2Socks.kt`) |
| Kuva Swift engine | Serverless MASQUE (HTTP/2 + TLS ClientHello fragmentation) — connects with no profile; **three transports** on a capsule switch: MASQUE / WireGuard / Gool (WARP ← MASQUE); bundled Aether core (AGPL-3.0); Psiphon layer (chain with every transport, reverse MASQUE/Gool-only) with 28-country exit picker (`core/swift/`, `ui/configless/`) |
| URnetwork engine (3rd) | Serverless peer-to-peer engine: anonymous instant account, live provider dots, exit-country picker, cores bundled for all ABIs — no in-app download (`core/engine/UrnetCoreManager.kt`, `urnet/`) |
| Config parsing | vless/vmess/trojan/ss/socks/http share links + raw Xray JSON, crash-safe (`core/config/parser/ShareLinkParser.kt`) |
| Config generation | Full Xray JSON (inbounds, DNS, routing, stats, REALITY/TLS) (`core/config/XrayConfigBuilder.kt`) |
| Free config discovery | Pluggable public sources (GitHub API, raw lists, public Telegram previews), HTTPS-only, add-only import, fingerprint dedup (`core/discovery/ConfigDiscoveryEngine.kt`) |
| Real latency & speed tests | TCP handshake + full proxy round-trip; size-limited HTTP up/down through the actual tunnel (`core/diagnostics/ConfigTester.kt`) |
| Live stats | Real byte counters from the native tunnel, 1 s polling: speeds + totals + duration (`core/stats/TrafficStatsCollector.kt`) |
| Swift tunnel watchdog | Detects `h2 keepalive timeout` / `connection aborted` drops from core logs, shows an honest reconnecting state, auto-recovers in place (`core/engine/SwiftCoreManager.kt`) |
| Exit IP verification | HTTPS geoip lookup **through the tunnel** after connect (`core/diagnostics/ExitIpChecker.kt`) |
| My Configs + subscriptions | Import (link/clipboard/QR/file/manual), subscription refresh with expiry metadata, hard isolation from the free repo (`domain/usecase/SubscriptionUseCase.kt`, `ui/mycfg/`) |
| Split tunneling | Per-app bypass/only modes via VpnService Builder, picker UI (`ui/apps/AppPickerScreen.kt`) |
| Settings | Theme (6 brand palettes), EN/FA + RTL, routing, DNS (5 providers + custom), kill switch, IPv6, auto-connect, smart selection (`ui/settings/`, `data/settings/SettingsRepository.kt`) |
| Smart selection | Weighted: measured ping 45% + measured down 35% + up 10% + freshness 10% (`ProfileRepositoryImpl.bestByPerformance`) |
| Iran bypass + geo DBs | geosite:ir / geosite:category-ir + geoip:ir go direct (banks/gov work while the VPN is on), bundled Loyalsoldier databases, in-app update from GitHub with sha256 check (`core/engine/GeoUpdater.kt`) |
| Security | Android Keystore AES-256-GCM field encryption for UUIDs/URLs, HTTPS everywhere, TLS validation, no third-party data transmission, crash-safe parsers (`data/crypto/FieldCrypto.kt`) |
| Extras | Boot auto-connect, QS tile, persistent notification with live speed, connection history, favorites, EN/FA localization (`core/service/`, `ui/notifications/`) |

## The URnetwork engine

KUVAVpn ships URnetwork as an independent third engine. It is serverless:
the app creates an anonymous instant account through the URnetwork SDK, and
your traffic exits through other network members' devices — the developer
operates no server and receives nothing.

How URnetwork gets past filtering (per ur.io/docs/overview and the connect
engine source):

- **Believable entry points.** Volunteer "extenders" answer TLS on ordinary
  service ports (443, DNS-over-TLS 853, LDAPS 636) and present to scanners
  like a misconfigured CDN; blocking the platform's own domain does not
  close the way in.
- **TLS handshake fragmentation.** The client splits the TLS ClientHello
  across TCP segments (optionally out of order, with an extra interior cut)
  so stateful DPI cannot read the SNI; the resilient layer applies no cost
  to throughput and needs no raw sockets, so it works on unrooted Android.
- **DNS-shaped transport.** Where only DNS escapes, QUIC packets are
  reshaped as DNS queries and answers (UDP 53/4053).
- **No chokepoint.** The connection window spreads over several rotating
  residential providers, so there is no single address to block.

Limits, stated plainly: URnetwork ships no padding or cover traffic, so a
global passive observer correlating both ends by size and timing is out of
scope (ur.io/docs/threat-model), and a full internet blackout leaves
nothing to tunnel through.

## Privacy

No accounts, no analytics, no telemetry — the developer operates no backend
and receives nothing. Full details: **docs/PRIVACY.md**.

## Hard guarantees (acceptance criteria)

1. **No fake functionality** — every ping/speed/stat value comes from a real
   measurement (TCP handshake, proxied HTTP, native tunnel counters). There is
   no simulated path in the code.
2. **Free and personal repos are isolated** — `scope` column + scope-guarded
   DAO queries; subscription refresh only touches rows of its own subscription;
   manual personal configs (subscriptionId == null) are never auto-deleted.
3. **Add-only discovery** — imports never overwrite or delete existing configs;
   duplicates skipped by content fingerprint; source attribution + timestamp kept.
4. **Delete-dead is verified** — only configs that fail re-verification are
   removed; recovered ones are re-marked working.
5. **Crash-safe parsing** — malformed share links / bodies return null, never throw.
6. **No plaintext secrets** — UUIDs, passwords, subscription URLs are
   AES-256-GCM encrypted with an Android Keystore key.

## Repository layout

```
kuva-vpn/
├── app/                        # Android application module
│   └── src/main/java/com/kuva/vpn/
│       ├── core/               # engine, config, tunnel, stats, discovery, diagnostics, service, control
│       ├── data/               # Room DB, DataStore settings, crypto, repositories
│       ├── domain/             # models, repository interfaces, use cases
│       ├── ui/                 # Compose screens (dashboard, free, mine, settings, apps), theme, navigation
│       └── di/                 # Hilt modules
├── core-engine/
│   ├── libv2ray/               # AndroidLibXrayLite source (LGPL-3.0) — build AAR from here
│   └── assets/                 # geoip.dat / geosite.dat (shipped with the app)
├── art/brand/                  # brand assets derived from the uploaded logo
└── docs/                       # BUILDING.md, SECURITY.md, LICENSES.md
```

## Building from source

See **docs/BUILDING.md** (one-time toolchain setup + two build commands).

```powershell
.\gradlew.bat assembleDebug     # debug build
.\gradlew.bat assembleRelease   # signed release — requires your own keystore
```

The release APK is produced with `.\gradlew assembleRelease` after you supply
your own signing key (never commit secrets).

## License

See the LICENSE file; component license list: **docs/LICENSES.md**.
