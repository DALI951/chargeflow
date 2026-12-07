# RULES.md — ChargeFlow

> Project rules. Binding for every session, on every machine.
> Injected into the system prompt automatically (plugin `project-contract.ts`).
> **Keep this file under ~120 lines** — it is prompt budget on every request.
> Rules only — state goes in `HANDOFF.md`.
> Last reviewed: 2026-12-07

## What this project is
Free, ad-free, open-source Android battery monitor + OLED AOD charging screen + 13-widget suite.
Shipping repo: `https://github.com/DALI951/chargeflow` (public, MIT). Package `com.dali951.chargeflow`.

## Stack
- Kotlin + Jetpack Compose, single `app` module, Gradle Kotlin DSL.
- compileSdk/targetSdk 35, minSdk 26, JDK 17, build-tools 34.0.0.
- Release build is minified (R8) + resource-shrunk; debug has `.debug` suffix.
- No analytics, no ads, no network calls except the GitHub Releases self-updater.

## Commands (exact, copy-ready)
| Purpose | Command | Working dir |
|---|---|---|
| unit tests | `.\gradlew.bat testDebugUnitTest` | `F:\Projects\charge screen` |
| debug build | `.\gradlew.bat assembleDebug` | `F:\Projects\charge screen` |
| signed release | `.\gradlew.bat assembleRelease` | `F:\Projects\charge screen` |
| full check | `.\gradlew.bat testDebugUnitTest assembleRelease` | `F:\Projects\charge screen` |
| release CI | push a `v*` tag | — |

## Conventions
- Version bumps go through `APP_VERSION_NAME` / `APP_VERSION_CODE` Gradle properties, matching CI inputs.
- `versionCode` is monotonic; never reuse or lower it.
- Release signing reads `keystore.properties` locally or `KEYSTORE_*` / `KEY_*` env vars in CI. Keep the same persistent key forever so in-place updates work.
- Publish each release by pushing a tag (`v1.0.1`): CI builds, tests, signs, checksums, and attaches the APK + `.sha256`.
- Keep `README.md` feature list in sync with shipped behaviour.

## Do NOT
- Never commit `keystore.properties`, `local.properties`, `*.jks`, `*.keystore`, `dist/`, `build/`, or APKs — `.gitignore` blocks them for a reason.
- Never change the signing key between releases: the self-updater verifies the signature and in-place installs will fail.
- Never hand-edit the `.sha256` file; it must match the attached APK byte-for-byte.
- Never remove the SHA-256 verification from the updater.
- Never add ads, telemetry, accounts, or paid locks — the app is 100% free/unlocked by design.
- Never force-push `main` or rewrite a published tag without telling Dali.

## Decisions (why, append-only)
- 2026-12-07 — Kotlin + Compose, single module — native battery APIs and fast UI without a cross-platform runtime.
- 2026-12-07 — Persistent PKCS12 release key + GitHub Actions signing — seamless in-place updates.
- 2026-12-07 — GitHub Releases as the only distribution channel — no Play Store, no ads, updater built in.
- 2026-12-07 — Screenshots, internal docs, `dist/`, and keystores stay gitignored — public repo carries source only.

## Open questions for Dali
- [ ] None.
