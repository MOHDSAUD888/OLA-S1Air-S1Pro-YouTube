# Pegasus (`ola-s1-rea`) — Feature Tracker

Tracks features adapted from `ola-s1-mods` (`Asjohn720/ola-s1-mods`, GPLv3) and original Pegasus UX/engineering improvements, implemented cleanly in Java for Pegasus (MIT).

| # | Feature | Branch | Status | Notes |
|---|---|---|---|---|
| 1 | Startup Auto-Update Check Dialog | `feat/startup-update-check` | ✅ Implemented | Shared `UpdateTab.fetchRelease()` helper; checks GitHub `latest-debug` once on launch after PIN/Pattern unlock; **Install** / **Later** / **Don't ask again**. |
| 2 | First-Launch "How to Connect" Onboarding Dialog | `feat/onboarding-guide` | ✅ Implemented | 4-step connection guide shown once on first launch + **`?`** Help button in top bar (`OnboardingDialog`). |
| 3 | Head Unit Live RAM Card (`/proc/meminfo`) | `feat/head-unit-ram` | ✅ Implemented | Reuses `Rpc.ramInfo()` in `AppsTab` to display Total / Used / Free MB with Green (`>= 200 MB`), Orange (`150–199 MB`), and Red (`< 150 MB`) thresholds; auto-refreshes when connected. |
| 4 | MoveOS `>= 4.0.5` Support Badge | `feat/moveos-support-badge` | ✅ Implemented | Added `VehicleInfo.isMoveOsSupported()` in `:core` (tested in `SelfTest`) and a `Mods supported` / `MoveOS < 4.0.5` badge in `VehicleTab`. |
| 5 | Root Shell Quick Preset Chips | `feat/shell-presets` | ✅ Implemented | Scrollable preset command chips (`id -u`, `getprop ...`, `pm list packages -3`, `cat /proc/meminfo`, `df -h /data`, `dumpsys battery`) above the command box in `AdbTab`. |
| 6 | Direct MAC-to-IPv6 Input & Multicast Scan | `feat/ipv6-mac-discovery` | ✅ Implemented | `Addr` accepts bare 12-hex MACs too; `Net.connect()` & `MainActivity` resolve pasted MACs via EUI-64 across active Wi-Fi/hotspot interfaces; `ScanTab` adds `ping6 ff02::1%iface` and `ip neigh` IPv6 discovery alongside `/24` IPv4 scan. |
| 7 | Saved-Connection Startup Auto-Retry | `feat/startup-auto-retry` | ✅ Implemented | Silently probes the saved IPv4/MAC/IPv6 target once on cold start (`trySavedConnectOnLaunch`) and connects immediately if reachable; `autoTick` reuses `canReachTarget()`. |
| 8 | Connection Details Dialog | `feat/connection-details-sheet` | ✅ Implemented | `ℹ Details` chip (and long-press on status pill) opens `ConnectionDetailsDialog` with link type, target, Customer-mode safety, live scooter summary, plus **Reconnect** / **Disconnect**. |
| 9 | Hardware & Firmware Info Card | `feat/hardware-firmware-hub` | ✅ Implemented | `VehicleInfo.applyPropsLine()` parses Android version, build ID, SoC/board, and `scootermode` in one read-only RPC; shown in `VehicleTab`. |
| 10 | Shareable Diagnostic Report | `feat/shareable-diag-logs` | ✅ Implemented | **Share report** (`ACTION_SEND`) and **Copy report** in `DevTab` bundle app/phone info, link/bus state, and recent CAN frames without any tokens or private data. |
| 11 | Fast Scooter-Only Scan & Saved MAC Routing | `feat/fast-scooter-scan` | ✅ Implemented | `ScanTab` "Only scooters" mode probes only `{50005, 5555}` at 220 ms timeout (no ICMP fallback); `MainActivity.useTarget()` routes saved MAC addresses through `MODE_AUTO` EUI-64 resolution. |
| 12 | `HomeTab` Scooter Badge & `VehicleTab` Cleanup | `feat/home-vehicle-badge` | ✅ Implemented | `HomeTab` shows a live `Model · Gen · MoveOS` pill in the Vehicle card; removed duplicate plain-text RAM row from `VehicleTab`. |
| 13 | Modular Dialogs & Expanded `SelfTest` | `feat/modular-dialogs` | ✅ Implemented | Extracted `OnboardingDialog`, `ConnectionDetailsDialog`, and `SavedTargetsDialog` out of `MainActivity`; added `Rpc.parseRamInfo()` tests in `SelfTest`. |
| 14 | Configurable Charge Target Alerts | `feat/charge-alert` | ✅ Implemented | `Notify` + `CloudState` + `CloudTab` let the user pick an alert target (`Off`, `80%`, `90%`, `95%`, `99%`) and fire alerts during background cloud polls too. |
| 15 | CAN Telemetry CSV Export | `feat/telemetry-csv-export` | ✅ Implemented | **Share CSV** and **Copy CSV** in `LogTab` export snapshot metrics plus buffered CAN frames with timestamps. |
| 16 | Cloud Token Expiry & Freshness Indicator | `feat/cloud-expiry-indicator` | ✅ Implemented | `CloudTab` highlights HTTP `401`/`403` token expiry prompts and shows relative `"last ok X min ago"` age. |
| 17 | Dash Self-Install: SmartTube (`org.smarttube.stable`) | `feat/dash-smarttube-install` | ✅ Implemented | Added **SmartTube** button to `AdbTab` Dash self-install 2×2 grid and `Install / update ALL on dash`, dynamically resolving the latest official `yuliskov/SmartTube` universal APK release (with fallback). |
| — | Bundled `smartball-latest.apk` / Closed-source APKs | — | ⛔ Excluded | Closed-source APKs are excluded from GPLv3 and never decompiled or copied; Pegasus already supports your own `S1 Nav` (`com.saud.ball`). |
