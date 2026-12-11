# Pegasus (`ola-s1-rea`) — Feature Tracker

Tracks features adapted from the `ola-s1-mods` reference repository (`Asjohn720/ola-s1-mods`, GPLv3), re-implemented cleanly in Java for Pegasus (MIT).

| # | Feature | Status | Notes |
|---|---|---|---|
| 1 | Startup Auto-Update Check Dialog | Implemented (`feat/startup-update-check`) | Extracted `UpdateTab.fetchRelease()` helper shared with `UpdateTab`; checks GitHub `latest-debug` once in `MainActivity.onCreate()`, waits until PIN/Pattern unlock completes, offers **Install** (opens `Tools → Update`), **Later**, or **Don't ask again** (`update_skip_marker` pref). |
| 2 | First-Launch "How to Connect" Onboarding Dialog | Planned | 4-step connection guide shown once on first launch + Help button. |
| 3 | Head Unit Live RAM Card (`/proc/meminfo`) | Planned | Read-only Total / Used / Free RAM card in `AppsTab` with Green/Orange/Red thresholds. |
| 4 | MoveOS `>= 4.0.5` Support Badge | Planned | Compatibility check in `VehicleInfo` + badge on connect/dashboard. |
| 5 | Root Shell Quick Preset Chips | Planned | Tappable read-only preset command chips above the shell input in `AdbTab`. |
| 6 | Direct MAC-to-IPv6 Input & Multicast Scan | Planned | EUI-64 conversion from pasted MAC in connect field + `ip neigh` / `ff02::1` fallback in `ScanTab` (ask before any new manifest permissions). |
| — | Bundled `smartball-latest.apk` | Excluded | Closed-source APK excluded from GPLv3; Pegasus already supports your own `S1 Nav` (`com.saud.ball`). |
