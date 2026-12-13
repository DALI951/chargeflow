# ChargeFlow

A free, open-source, ad-free native Android battery monitor, pure-black OLED Always-On Display (AOD) charging screen, battery health estimator, usage analyzer, and 13-widget suite built with Kotlin & Jetpack Compose.

## Features

- **Live Battery Telemetry (`Details`)**: Real-time `00.00%` precision radial battery gauge (hybrid live Coulomb integration + hardware fuel-gauge tracking so it never stalls on coarse OEM steps), voltage, current (auto-normalized for OEM µA/mA quirks and high-wattage fast charging), wattage, temperature, sparklines, interactive full-screen live metric graphs, battery life estimator, and device profile.
- **Coulomb-Counted Battery Health**: Tracks capacity degradation from real charging sessions (estimated vs. rated design mAh with manual override support) plus Android 14+ cycle count support when exposed by hardware.
- **Charging Analytics**: Unblurred, unlocked **Charging Power by Level** (AC / Wireless / USB 0–100% Avg & Peak wattage bars) and interactive dual-axis **Charging Profile** (speed & temperature curves across 0–100%).
- **Customizable OLED Charging Screen (`Design` & AOD)**:
  - **12 Clock styles** (bundled offline OFL fonts + LED dot-matrix renderer)
  - **34 seamlessly looping animated Speedometer styles** (arcs, ticks, dots, waves, liquid sphere, analog dial, atom orbits, spirograph, heart, brackets, funnel, equalizer, and more — with zero-stutter symmetry-aligned loops and clean uncluttered center readouts)
  - **11 Battery Details layouts** & **10 Color themes** (including dynamic multi-stop gradient) + brightness slider
  - **Live Media Player Controls** & **AOD Notification Icons**
  - **Tap-and-hold Torch & Camera shortcuts**, burn-in pixel shift, power-saving animation pause, dim/hide timers, quiet schedule, double-tap to exit, and responsive two-column **landscape charging stand layout**
- **13 Home Screen Widgets**: Quick (2×1), Stats (2×2), Full (4×2), 5 single-stat widgets (2×1), and 5 live history / dual-axis graph widgets (4×2 & 4×3) with one-tap pinning.
- **Charge History (`History`)**: Weekly/monthly cycle summaries, interactive 7D/1M daily charging bar charts, live active session tracking, proportional range bars, session inspection sheet, and CSV export.
- **Screen Time & App Usage (`Usage`)**: Accurate midnight-clamped `UsageStatsManager` 7-day screen time charts and per-app drain breakdowns.
- **Smart Alerts & Settings (`Settings`)**: Charge limit, low battery, and high-temperature alerts with custom system alarm tone picker, 30s auto-stop alarm safety, lock-screen notification visibility, dual-cell series battery mode, dark/light/system theme, and localization (`en`, `ar`, `fr`, `es`, `de`, `tr`).
- **Built-In GitHub Releases Updater**: Checks `DALI951/chargeflow` releases, verifies SHA-256 checksums, downloads APKs with progress, and installs updates cleanly in place with a consistent release signature.

## Permissions (All Optional / Official System Paths)

- **Notifications (`POST_NOTIFICATIONS`)**: Persistent live battery notification and alert alarms.
- **Display Over Other Apps (`SYSTEM_ALERT_WINDOW`)**: Automatically launching the AOD charging screen when plugging in on Android 10+.
- **Ignore Battery Optimizations**: Prevents aggressive OEM background killers from interrupting session recording.
- **Usage Access (`PACKAGE_USAGE_STATS`)**: Powers accurate 7-day screen time and app breakdown on the `Usage` tab.
- **Notification Access**: Powers live media player controls and notification icons on the AOD charging screen.
- **Install Unknown Apps (`REQUEST_INSTALL_PACKAGES`)**: Enables in-app updates from GitHub Releases.

## Building & Releasing

```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Build signed release APK (configure keystore.properties or KEYSTORE_* env vars)
./gradlew assembleRelease
```

Pushing a version tag (`git tag v1.1.0 && git push origin v1.1.0`) automatically builds, tests, signs, checksums, and publishes a GitHub Release via `.github/workflows/release.yml`.

## License

[MIT](LICENSE)
