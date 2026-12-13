# HANDOFF.md — ChargeFlow

Last updated: 2026-12-13

## Status
**v1.0.1 releasing.** Hybrid real-time `00.00%` decimal battery precision, high-current Samsung mA scale fix, seamless looping speedometer animations, and uncluttered center readouts implemented and verified.

## Done
- `DecimalPercentInterpolator` upgraded to hybrid real-time Coulomb integration (`currentMa * dt / capacity`) + fine-grained `CHARGE_COUNTER` filtering (rejects coarse multi-percent OEM jumps, counts down smoothly while discharging).
- `OemCurrentNormalizer` updated so locked `MILLI_AMPS` kernels do not mis-scale during 45W+ (`> 10,000 mA`) charging.
- `BatteryReader.read()` synchronized; faster live polling (`500 ms` active AOD, `1 s` interactive service/UI).
- `SpeedometerLoopMath` added so all 34 speedometer styles loop seamlessly with zero reset jump, plus OLED-black radial center mask on intersecting orbital/vortex styles.
- Consistent `00.00%` precision across AOD, Design live mockup/thumbnails, and Details hero arc.
- 44/44 unit tests passing + signed `assembleRelease` green.

## In progress
Publishing `v1.0.1` release via GitHub Actions tag workflow.

## Next step
Verify `v1.0.1` GitHub Release has attached `ChargeFlow-v1.0.1.apk` and `.sha256` checksum.

## Blocked
None.

## Environment
- Local project: `F:\Projects\charge screen`
- APK output: `dist/` (gitignored)
- Signing: `keystore.properties` locally / GitHub Actions secrets in CI

## Watch-outs
- Keep the same signing key across releases or the built-in updater cannot install in place.
- `dist/`, screenshots, and internal docs are intentionally not in the repo.
