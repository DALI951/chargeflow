# HANDOFF.md — ChargeFlow

Last updated: 2026-12-07

## Status
**v1.0.0 shipped.** `main` and tag `v1.0.0` are pushed; GitHub Release is published with the signed APK and checksum.

## Done
- Source committed at `309374c` (`feat: initial ChargeFlow v1.0.0 release`).
- CI (`CI`) and `Release APK` workflows both green.
- `ChargeFlow-v1.0.0.apk` (2,600,531 bytes) attached to the release, signed with cert SHA-256 `d12b622f1908d315dd14800300cb608d20563847d2ce717ce8e7d74064330b2b`.
- `ChargeFlow-v1.0.0.apk.sha256` matches the uploaded APK (`4778451c...e0ea7`).
- APK verified with `apksigner`; package `com.dali951.chargeflow`, versionName `1.0.0`, versionCode `1`.

## In progress
Nothing.

## Next step
Nothing pending for v1.0.0. For the next version: bump version, commit, push `v1.0.1` tag, verify the release.

## Blocked
None.

## Environment
- Local project: `F:\Projects\charge screen`
- APK output: `dist/` (gitignored)
- Signing: `keystore.properties` locally / GitHub Actions secrets in CI

## Watch-outs
- Keep the same signing key across releases or the built-in updater cannot install in place.
- `dist/`, screenshots, and internal docs are intentionally not in the repo.
