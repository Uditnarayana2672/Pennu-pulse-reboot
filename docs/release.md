# Releasing Penny Pulse

Everything here is configured; the three things only a person can supply are the **release keystore**, the **Google Cloud OAuth client for it** ([drive-setup.md](drive-setup.md)) and the **hosted privacy-policy URL**.

## Build configuration (already in `android/app/build.gradle.kts`)

| Item | Value |
|---|---|
| Application id | `app.pennypulse` |
| `versionCode` / `versionName` | `1` / `0.1.0` — raise `versionCode` for every upload |
| `minSdk` / `targetSdk` / `compileSdk` | 26 / 36 / 37 |
| Release type | `isMinifyEnabled = true` and `isShrinkResources = true` (R8); rules in `app/proguard-rules.pro` (Room, Hilt, WorkManager and AndroidX ship consumer rules) |
| Signing | read from `android/signing.properties` (git-ignored): `storeFile`, `storePassword`, `keyAlias`, `keyPassword`. Absent file = an unsigned release APK, which cannot be installed |
| Cleartext traffic | disabled; the only network use is HTTPS to Google (Drive backup) |
| Android Auto Backup / device transfer | excluded for every domain (`data_extraction_rules.xml`, S-BK-7) |

## Steps

1. Create the keystore (Android Studio → Build → Generate Signed App Bundle) and keep an encrypted copy of it and its passwords. Losing it means losing the ability to update the app.
2. Create `android/signing.properties` with the four keys above. Never commit it.
3. Register the release certificate's SHA-1 as a second Android OAuth client (drive-setup.md §3) — Drive sign-in fails on release builds without it. Record both SHA-1s in `docs/progress.md` §5.
4. `cd android && ./gradlew ktlintCheck detekt test verifyRoborazziDebug :app:bundleRelease` (the bundle is what Play wants; `:app:assembleRelease` gives an APK for a side-load check).
5. Install the release build on a real phone and run the week-long check in `docs/progress.md` §8 before uploading.
6. Play Console: upload the bundle, complete **Data safety** from [data-safety.md](data-safety.md), and paste the URL of the published [privacy-policy.md](privacy-policy.md).

## What to verify on a release build (R8 can strip what debug keeps)

- Cold start reaches Home (`adb logcat | grep "Fully drawn"` prints the time).
- Add an account, log an expense, open Records, Budget and Home.
- Settings → Back up now → Restore on a second device (needs the Cloud setup).
- Export JSON and CSV, then Delete all data.

## Measured so far

Cold start to Home on the Android 17 emulator (arm64), release build, 2,000 transactions over 13 periods: **1.2–1.4 s** steady state, about 2.4 s on the very first launch after an install. No physical mid-range phone has been measured yet; the target (S-NF-1) is 1.5 s there.
