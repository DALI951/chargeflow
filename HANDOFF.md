# HANDOFF.md — ChargeFlow

Last updated: 2026-12-26

## Status
**v1.0.4 releasing.** Eliminated stuck persistent notification via zero-notification default mode + `JobScheduler` charging trigger + swipe-dismissible `IMPORTANCE_MIN` 24/7 mode, rebuilt `DecimalPercentInterpolator` with self-calibration / zero double-counting / smooth asymptotic boundaries (never freezes at `.99%`), and fixed `OemCurrentNormalizer` scale-poisoning & `SysfsBatteryProbe` cross-checks.

## Done
- **Zero stuck notification by default**: extracted `BatteryTelemetryRecorder` so live charts, sessions, health, alerts, and widgets record in-app without a foreground service; added `ChargingTriggerJobService` (`JobScheduler` `setRequiresCharging(true)`) so plug-in AOD works with zero notification; migrated monitoring notification to silent `IMPORTANCE_MIN` (`chargeflow_monitoring_v2`) with `setOngoing(false)` and `deleteIntent` so even opt-in 24/7 mode can be swiped away permanently.
- **Self-calibrating decimal percentage (`DecimalPercentInterpolator`)**: fixed `CHARGE_COUNTER` + Coulomb double-counting, used real fuel-gauge implied capacity for degraded cells, self-calibrated `mAh/%` on every observed integer step (charging & discharging separately), removed `.99` cold-start seed, persisted calibration across launches, and added $C^1$ asymptotic compression above `0.80` / below `0.20` so percentage never races ahead and freezes at `.99%`.
- **Accurate hardware current, voltage & temp**: isolated `CURRENT_NOW` / `CURRENT_AVERAGE` / `sysfs` scale detectors with 3-tick bidirectional self-healing, trusted discharge-proven polarity for weak-charger net drain, queried Health HAL `BATTERY_PROPERTY_CAPACITY` & `BATTERY_PROPERTY_STATUS` directly, removed `bms` sysfs probe, and added `±500 mV` / `±15°C` sanity cross-checks against `ACTION_BATTERY_CHANGED`.

## In progress
Verifying unit tests, signed release build, and GitHub Actions `v1.0.4` release.

## Next step
Verify `v1.0.4` GitHub Release has attached `ChargeFlow-v1.0.4.apk` and `.sha256` checksum.

## Blocked
None.

## Environment
- Local project: `F:\Projects\charge screen`
- APK output: `dist/` (gitignored)
- Signing: `keystore.properties` locally / GitHub Actions secrets in CI

## Watch-outs
- Keep the same signing key across releases or the built-in updater cannot install in place.
- `dist/`, screenshots, and internal docs are intentionally not in the repo.
