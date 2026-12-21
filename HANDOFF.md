# HANDOFF.md — ChargeFlow

Last updated: 2026-12-21

## Status
**v1.0.3 releasing.** Replaced all remaining preset/mock values on Design screen with live battery telemetry, added real-time kernel sysfs battery probing with `BatteryManager` fallbacks, hardened amperage scale/polarity detection, and wired instant refresh on screen wake and app resume.

## Done
- Replaced all hardcoded preset values in `DesignScreen` (`33.9°C`, `4.102 V`, `1h 12m`, `78.56%`, `18m` duration) with real live `snapshot` and `activeSession` telemetry.
- Added `SysfsBatteryProbe` to read uncached hardware `voltage_now`, `temp`, `current_now`, `charge_counter`, and `charge_full` when permitted by SELinux, with seamless `BatteryManager` / `ACTION_BATTERY_CHANGED` fallbacks.
- Fixed `BatteryReader` to check both `getLongProperty` and `getIntProperty` for `BATTERY_PROPERTY_CHARGE_COUNTER` and resolve dual-cell voltage using the current read's `rawVoltageMv`.
- Hardened `OemCurrentNormalizer` to avoid false `MILLI_AMPS` locks on tiny µA trickle readings and apply learned inverted kernel polarity in `FULL` / `NOT_CHARGING` states.
- Wired `ACTION_SCREEN_ON` in `BatteryMonitorService` and `ON_RESUME` refresh in `MainActivity` so waking or reopening the app always displays fresh telemetry immediately.

## In progress
Verifying unit tests, signed release build, and GitHub Actions `v1.0.3` release.

## Next step
Verify `v1.0.3` GitHub Release has attached `ChargeFlow-v1.0.3.apk` and `.sha256` checksum, and confirm real-time readings on device.

## Blocked
None.

## Environment
- Local project: `F:\Projects\charge screen`
- APK output: `dist/` (gitignored)
- Signing: `keystore.properties` locally / GitHub Actions secrets in CI

## Watch-outs
- Keep the same signing key across releases or the built-in updater cannot install in place.
- `dist/`, screenshots, and internal docs are intentionally not in the repo.
