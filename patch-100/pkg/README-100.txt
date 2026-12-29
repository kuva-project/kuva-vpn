KUVA Android patch 100 - Irancell DPI compat TEST build
========================================================
What it changes (SwiftCoreManager.kt only, all reversible, backup .bak kept):
  1) MASQUE SNI default -> consumer-masque.cloudflareclient.com (Aether 2.4.0 behaviour)
  2) wireguard "auto" noize -> aggressive (was core default balanced)
  3) tighter h2 keepalive: AETHER_MASQUE_H2_KEEPALIVE_SECS=10 / TIMEOUT_SECS=12

Install (PowerShell):
  cd "D:\My Project\KUVA"
  Expand-Archive "<downloaded zip>" -DestinationPath .\patch-100 -Force
  powershell -ExecutionPolicy Bypass -File ".\patch-100\pkg\install-100.ps1"

Then build the test APK:
  cd "D:\My Project\KUVA"
  .\gradlew.bat :app:assembleRelease

Test APK for the 3 Irancell users:
  app\build\outputs\apk\release\KUVAVpn-v1.4.1-universal.apk
  (versionCode stays 6023 - a TEST build, do NOT upload to Play)

If anything fails, restore: copy SwiftCoreManager.kt.patch100.bak over SwiftCoreManager.kt
