# P15 local release

Build the minified, resource-shrunk signed APK with `./gradlew assembleRelease`.
The artifact is `app/build/outputs/apk/release/app-release.apk` (application id `app.mizan`, version `0.0.6`, versionCode 6).

Signing reads `MIZAN_KEYSTORE_PATH`, `MIZAN_KEYSTORE_PASSWORD`, `MIZAN_KEY_ALIAS` and `MIZAN_KEY_PASSWORD` first, then the git-ignored root `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). P15 generated a persistent local `mizan-release.jks`; both it and the properties file are ignored. Keep an encrypted off-device copy of both and reuse this certificate for every update. Neither signing passwords nor private keys belong in Git. CI release signing continues to use repository secrets.

The root `app/src/main/baseline-prof.txt` is a curated startup class/method profile. AGP compiles and packages it under `assets/dexopt/` in the release APK. This establishes the profile artifact; physical-device profile effectiveness and SPEC performance acceptance still need the phone checklist.

Phone installation, app-lock authentication, TalkBack, frame pacing and final performance acceptance are in `docs/PHONE_CHECKLIST.md`. Back up an existing debug installation before switching certificates: Android cannot upgrade a debug-signed package with a different release certificate. Restore that encrypted backup after a clean release installation.

No remote release, repository tag or uploaded artifact is created by the local build. Google Drive remains subject to the existing blocker in `docs/BLOCKERS.md`.

## Verified local artifact — 2026-10-19

- Minified release build passed; APK size: 13,262,234 bytes.
- APK SHA-256: `fc9792c0acb2c63b64a1a987a77120809717ee936efb21689af118399a338e73`.
- `apksigner verify --verbose --print-certs` passes APK Signature Scheme v2, RSA 4096.
- Certificate SHA-256: `d96002433a6c4d5b7532d84a776b64e91e68d7a3cdd4d675e829388105fe3288`.
- Packaged profile: `assets/dexopt/baseline.prof` (10,495 bytes) and `baseline.profm` (1,253 bytes).
- AGP emitted a Compose stack-trace mapping warning for Glance; it did not fail release assembly or signature verification.

## Emulator installation smoke check

The signed APK installed successfully on the API 37 emulator after preserving the existing debug app data in the ignored `app/build/p15-debug-app-data.tar` and removing the differently signed debug package. MainActivity resumed, the real Welcome screen rendered with Get started and Restore a backup, and the launch log contained no AndroidRuntime crash. Capture: `docs/UI/shots/p15/release-welcome.png`. This confirms the local artifact installs and launches on the emulator; phone installation remains in PHONE_CHECKLIST.md.

## Version 0.0.2 (versionCode 2) — 2026-12-15

The earlier local artifact (2026-10-19) was `0.0.1` with versionCode 1, and versionCode had never changed. Android only upgrades an installed package to a higher versionCode, so the next release bumps it to 2 (`versionName` 0.0.2). Every later release needs a versionCode above the one before it, signed with the same certificate.

## Version 0.0.3 (versionCode 3) — 2026-12-17

Second bump: `versionName` 0.0.3, versionCode 3 (was 0.0.2 / 2). Carries the unlock prompt on open, the tracker jump fix, per-currency Cash and Bank (Room v19) and the card rate fix. Same release certificate; the signed APK's certificate SHA-256 is checked against the one above.

## Version 0.0.4 (versionCode 4) — 2026-12-17

Third bump: `versionName` 0.0.4, versionCode 4 (was 0.0.3 / 3). Carries split income moving Cash/Bank by its full amount and the one-time correction for income saved with a partial effect. Same release certificate; checked against the one above.

## Version 0.0.5 (versionCode 5) — 2026-12-17

Fourth bump: `versionName` 0.0.5, versionCode 5 (was 0.0.4 / 4). Carries the Unallocated fix for income shares that land in accounts excluded from reconciliation. Same release certificate.

## Version 0.0.6 (versionCode 6) — 2026-12-17

Fifth bump: `versionName` 0.0.6, versionCode 6 (was 0.0.5 / 5). Carries the fix that counts only fully stored income as known money in Unallocated. Same release certificate.
