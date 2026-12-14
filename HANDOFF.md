# HANDOFF.md — ChargeFlow

Last updated: 2026-12-14

## Status
**v1.0.2 releasing.** Continuous, never-stopping, zero-stutter VSYNC speedometer animations across all 33 visual styles + preview/plugged animation fix + default Power Saving pause set to Never (`0s`).

## Done
- Replaced `rememberInfiniteTransition` with a monotonic VSYNC `withFrameNanos` modular clock in `SpeedometerRenderer` (zero end-of-loop stall frame, immune to system "Reduce animations" / `MotionDurationScale == 0`).
- Default `powerSavingSeconds` changed from `30` to `0` (Never) in `UserPreferences` & `UserPreferencesRepository` so AOD animations do not stop after 30 seconds; `ChargingActivity` now resets interaction state on `onResume()` / `onNewIntent()` and never auto-pauses in Preview mode.
- Enabled live animations in Design mockup, full-screen Preview, and plugged-but-not-charging (`NOT_CHARGING` / Samsung Protect Battery) states via `SpeedometerLoopMath.shouldAnimate`.
- Animated all 33 visual speedometer styles with mathematically continuous start-equals-end loops (`periodicWave`, `windowedSweepAlpha`, exact symmetry rotations, 1-pitch `dashOffset`, and live liquid surface waves).
- Kept v1.0.1 hybrid real-time `00.00%` decimal battery precision and high-current Samsung mA scale fix.

## In progress
Verifying unit tests, signed release build, and GitHub Actions `v1.0.2` release.

## Next step
Verify `v1.0.2` GitHub Release has attached `ChargeFlow-v1.0.2.apk` and `.sha256` checksum.

## Blocked
None.

## Environment
- Local project: `F:\Projects\charge screen`
- APK output: `dist/` (gitignored)
- Signing: `keystore.properties` locally / GitHub Actions secrets in CI

## Watch-outs
- Keep the same signing key across releases or the built-in updater cannot install in place.
- `dist/`, screenshots, and internal docs are intentionally not in the repo.
