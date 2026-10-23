# Publishing Penny Pulse on Google Play

The build side is ready: `./gradlew :app:bundleRelease` produces `android/app/build/outputs/bundle/release/app-release.aab`
(R8-shrunk, about 6.4 MB). It is **unsigned** until you create the upload key in step 2. Everything marked **You** needs your
account, your passwords or your decision; nothing in this list is done for you on Google's side.

## 1. Google Play developer account (You)
- Sign up at play.google.com/console with the Google account that should own the app. One-time fee: US$25. Identity verification
  can take a few days.
- **Personal accounts created after Nov 2023** must run a **closed test with at least 12 testers for 14 continuous days** before
  production access is granted. Plan for this: it is the longest step.

## 2. Upload key (You — never share or commit it)
```bash
keytool -genkeypair -v -keystore ~/penny-pulse-upload.jks -alias upload \
  -keyalg RSA -keysize 4096 -validity 10000
```
Then create `android/signing.properties` (already git-ignored):
```
storeFile=/Users/<you>/penny-pulse-upload.jks
storePassword=…
keyAlias=upload
keyPassword=…
```
Keep an encrypted backup of the `.jks` and both passwords. With **Play App Signing** (the default, accept it) Google holds the real
signing key and this is only the *upload* key, so a lost upload key can be reset through Play support — but it is slow.

## 3. Build and check the release
```bash
cd android
./gradlew ktlintCheck detekt test checkTokens check-no-sample-data :app:bundleRelease
./gradlew :app:assembleRelease   # an APK to side-load on your own phone first
```
Run the release checklist in [release.md](release.md) on a real phone (R8 can strip things debug keeps).

## 4. Google Drive backup on release builds (You)
Drive sign-in only works for certificates registered as Android OAuth clients ([drive-setup.md](drive-setup.md) §3). After the
first upload, Play Console → *Test and release → App integrity* shows the **App signing key** SHA-1: register that one too, or
Drive backup fails for everyone who installs from Play.

## 5. Store listing
| Item | Status |
|---|---|
| App name | "Penny Pulse" (≤30 chars) |
| Short description (≤80) | Draft: *Know what you can safely spend today. A private budget that lives on your phone.* |
| Full description (≤4000) | Draft below |
| App icon 512×512 | `play-store/icon-512.png` ✅ |
| Feature graphic 1024×500 | `play-store/feature-graphic.png` ✅ |
| Phone screenshots (2–8) | **To do.** Play rejects images whose long side is more than 2× the short side, so a 1080×2400 capture must be cropped to 1080×2160 (or similar). |
| Category | Finance |
| Contact email | You |
| Privacy policy URL | **You:** host [privacy-policy.md](privacy-policy.md) on a public page (GitHub Pages, Google Sites, your site) and paste the URL |

Full description draft:
> Penny Pulse tells you one number each morning: what you can safely spend today. It comes from your own plan — your salary date,
> your limits and what you have already spent — not from a bank connection.
>
> • Safe-to-spend that carries yesterday forward: overspend and today shrinks, underspend and it grows.
> • Budgets that run salary-day to salary-day, with a pace marker on every category.
> • Log an expense in seconds with the built-in calculator keypad.
> • Records, accounts and an Analysis page with category, account and daily views.
> • Four themes. Optional app lock and encrypted Google Drive backup.
>
> Your data stays on your phone. No ads, no bank logins, no tracking.

## 6. App content forms in Play Console (You)
- **Data safety:** answer from [data-safety.md](data-safety.md) (financial info stored on device; optional backup to the user's own Drive; nothing shared).
- **Privacy policy:** the hosted URL from step 5.
- **Ads:** No ads.
- **Content rating:** complete the IARC questionnaire (finance utility, no user interaction → expected "Everyone").
- **Target audience:** 18+ (a finance app; avoids the Families policy).
- **Financial features declaration:** Penny Pulse is a personal budgeting tool; it does not lend, process payments or trade.
- **Permissions:** INTERNET (Drive backup), POST_NOTIFICATIONS (the daily "Remind me at" notification, asked for only when the
  person sets a reminder) and RECEIVE_BOOT_COMPLETED (re-arming that reminder after a restart); libraries add biometric and similar
  normal permissions. None of them needs a Play permissions declaration (no exact-alarm, location, SMS or storage permissions).

## 7. Release
1. Internal testing track → upload the `.aab`, add yourself, install from the Play link, smoke-test.
   Testers' Google accounts must also be **Test users** on the Google Cloud consent screen while it is in *Testing* (max 100), or
   Drive backup fails for them; or publish the consent screen (`drive.appdata` is non-sensitive, so no Google verification).
2. Closed testing → at least 12 testers for 14 days (new personal accounts).
3. Apply for production → staged rollout (e.g. 20%) → 100%.
4. For every later upload raise `versionCode` in `android/app/build.gradle.kts` (and `versionName`).

## Technical requirements already met
- Target SDK 36 (Play currently requires 35+ for new apps), min SDK 26, Android App Bundle.
- Adaptive launcher icon with a monochrome layer (`res/mipmap-anydpi-v26`), so themed icons work on Android 13+.
- No cleartext traffic; Android Auto Backup disabled (the app has its own encrypted backup).
