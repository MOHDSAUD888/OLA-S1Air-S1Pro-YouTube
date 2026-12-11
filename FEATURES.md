# Pegasus (`ola-s1-rea`) — Feature Tracker

Tracks features adapted from the `ola-s1-mods` reference repository (`Asjohn720/ola-s1-mods`, GPLv3), re-implemented cleanly in Java for Pegasus (MIT).

| # | Feature | Branch | Status | Notes |
|---|---|---|---|---|
| 1 | Startup Auto-Update Check Dialog | `feat/startup-update-check` | ✅ Implemented | Extracted `UpdateTab.fetchRelease()` helper shared with `UpdateTab`; checks GitHub `latest-debug` once on launch, waits until PIN/Pattern unlock completes, offers **Install** (`Tools → Update`), **Later**, or **Don't ask again** (`update_skip_marker`). |
| 2 | First-Launch "How to Connect" Onboarding Dialog | `feat/onboarding-guide` | ✅ Implemented | 4-step connection guide shown once on first launch (`has_seen_onboarding` pref, deferred until after lock screen if set) + **`?`** Help button in top bar. |
| 3 | Head Unit Live RAM Card (`/proc/meminfo`) | `feat/head-unit-ram` | ✅ Implemented | Reuses `Rpc.ramInfo()` in `AppsTab` to display Total / Used / Free MB with Green (`>= 200 MB`), Orange (`150–199 MB`), and Red (`< 150 MB`) thresholds; auto-refreshes when connected. |
| 4 | MoveOS `>= 4.0.5` Support Badge | `feat/moveos-support-badge` | ✅ Implemented | Added `VehicleInfo.isMoveOsSupported()` in `:core` (tested in `SelfTest`) and a `Mods supported` / `MoveOS < 4.0.5` badge in `VehicleTab`. |
| 5 | Root Shell Quick Preset Chips | `feat/shell-presets` | ✅ Implemented | Horizontal scrollable preset command chips (`id -u`, `getprop ...`, `pm list packages -3`, `cat /proc/meminfo`, `df -h /data`, `dumpsys battery`) above the command box in `AdbTab`. |
| 6 | Direct MAC-to-IPv6 Input & Multicast Scan | `feat/ipv6-mac-discovery` | ✅ Implemented | `Addr` accepts bare 12-hex MACs too; `Net.connect()` & `MainActivity` resolve pasted MACs via EUI-64 across active Wi-Fi/hotspot interfaces; `ScanTab` adds `ping6 ff02::1%iface` and `ip neigh` IPv6 discovery alongside `/24` IPv4 scan. |
| — | Bundled `smartball-latest.apk` | — | ⛔ Excluded | Closed-source APK excluded from GPLv3; Pegasus already supports your own `S1 Nav` (`com.saud.ball`). |
