# Mizan

A private, offline-first personal-finance app for Android, built for Egypt. It keeps one ledger of accounts in several currencies and shows balances, income, spending, budgets, plans, debts, goals, gold and stock holdings and net worth. It has no analytics, ads, telemetry or paywalls, and it asks for a permission only when you use the feature that needs it.

The product definition is `docs/SPEC.md`. When code and spec disagree, the spec wins.

## Modules

- `:domain` is pure Kotlin/JVM with no Android imports. Money maths, stats, income split, forecast, XIRR, inflation, FX, import parsing and the voice parser live here and are unit-tested.
- `:app` is the Android app: Jetpack Compose (Material 3), Room, Hilt, WorkManager and Glance. Screens are in `app/src/main/kotlin/app/mizan/ui/v2`.

Money is a `Long` in minor units plus an ISO currency. Rates and quantities are `BigDecimal` stored as text, rounded HALF_UP. Dates use `java.time` in `Africa/Cairo`.

## Build and verify

Set `ANDROID_HOME` to an Android SDK with API 37, then run the full check:

```powershell
.\gradlew.bat assembleDebug :domain:test :app:testDebugUnitTest lint spotlessCheck :app:compileDebugAndroidTestKotlin
```

On a small machine add `--max-workers=2 "-Dorg.gradle.jvmargs=-Xmx2g -XX:MaxMetaspaceSize=512m" "-Pkotlin.daemon.jvmargs=-Xmx1g"`. The instrumented tests (`:app:connectedDebugAndroidTest`) need an emulator or device; run them on an emulator, never on a phone holding real data.

The debug APK is `app/build/outputs/apk/debug/app-debug.apk`. Install it with `adb install -r`, or copy it to an Android 11+ phone. A debug build also has a Dev menu: tap **Wealth**, then press and hold the **Wealth** title.

## Where things are

- `docs/SPEC.md`: what the app does and why.
- `docs/ASSUMPTIONS.md`: decisions taken where the spec was silent.
- `docs/CHANGELOG.md`: what changed, newest first.
- `docs/UI/`: design rules (`RULES.md`), open design and backend gaps (`GAPS.md`), the release audit (`P15_AUDIT.md`) and acceptance list.
- `docs/PHONE_CHECKLIST.md`: checks that need a physical phone.
- `docs/RELEASE.md`: signed release build.
- `docs/BLOCKERS.md`: what waits on outside input (Google Drive backup).
