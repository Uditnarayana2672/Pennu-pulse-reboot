# Google Drive backup setup

The Android integration is built. Google must recognize the app's package and signing certificate before it can authorize Drive. No Firebase project, backend, Google Services JSON, or client secret is used by this app's on-device authorization flow.

## 1. Create the Google Cloud project

1. Open [Google Cloud Console](https://console.cloud.google.com/), click the project selector, then **New project**. Name it **Penny Pulse** and create it.
2. Select that project. Open **APIs & Services → Library**, search **Google Drive API**, and click **Enable**.
3. Open **Google Auth Platform → Branding**. Set the app name and support/developer email. Use your real app homepage and privacy-policy URLs when preparing publication.
4. Under **Audience**, choose **External** for personal Gmail accounts. Keep the app in **Testing** while developing, and add your Gmail address and the second-device tester's Gmail address to **Test users**.
5. Under **Data Access**, add only `https://www.googleapis.com/auth/drive.appdata`. Do not add full Drive access. `drive.appdata` is non-sensitive; public branding and any production checks shown in the console remain separate.

Google's instructions: [Android authorization setup](https://developer.android.com/identity/authorization), [hidden app-data storage](https://developers.google.com/workspace/drive/api/guides/appdata), [scope classifications](https://developers.google.com/workspace/drive/api/guides/api-specific-auth).

## 2. Register the debug Android client now

In **Google Auth Platform → Clients → Create client**, choose **Android**:

- Name: `Penny Pulse debug`
- Package name: `app.pennypulse`
- SHA-1: `93:19:EE:95:1D:5B:D0:FE:A0:DA:34:BC:EA:B1:72:1B:D6:99:39:15`

Click **Create**. This fingerprint was read from this machine's debug keystore using Gradle `:app:signingReport` on 2026-10-12. Another developer's machine can have a different debug certificate and needs its own Android client.

This app requests an access token with AuthorizationClient and never calls `requestOfflineAccess`, so it does not use a web client ID or server authorization-code exchange.

## 3. Create and retain your release signing key

In Android Studio, open `android/`, then **Build → Generate Signed App Bundle / APK**. Choose **Android App Bundle**, module **app**, then **Create new** under the keystore path. Choose a private location, strong passwords and an alias such as `penny-pulse-upload`. Store an encrypted backup of the keystore and its credentials securely. Do not commit the keystore or passwords to Git.

The app supports a local `android/signing.properties` file (ignored by Git):

```properties
storeFile=/absolute/path/to/penny-pulse-upload.jks
storePassword=YOUR_LOCAL_PASSWORD
keyAlias=penny-pulse-upload
keyPassword=YOUR_LOCAL_KEY_PASSWORD
```

With that file populated, run `./gradlew :app:signingReport` from `android/` (Android Studio can run this Gradle task with its bundled Java). Copy the **release SHA1** into a second **Android** OAuth client named `Penny Pulse release` with the same package. Update `docs/progress.md` §5 with the fingerprint.

If using **Play App Signing**, also register the **app-signing certificate** SHA-1 from **Play Console → App integrity / App signing**. The upload certificate signs what you send to Play; the Play app-signing certificate signs what users install. The OAuth client must match the certificate on the installed app.

Official instructions: [Sign your Android app](https://developer.android.com/studio/publish/app-signing).

## 4. Verify the full flow

1. Install the debug build on a Google Play services device signed by the registered debug certificate.
2. In **Settings → Google Drive backup**, set a passphrase of at least 12 characters or generate the offered recovery phrase. Keep it safely: losing it makes those backups unrecoverable.
3. Enable **Automatic backup**, choose your Google account, and accept the app-data permission. Tap **Back up now**. Verify that Settings shows a successful time.
4. Install the same app on a second phone, use **Restore** from Welcome, choose the same Google account, select a snapshot, enter the original passphrase and inspect its details. Check the different-device warning, then confirm replacement.
5. Verify balances, accounts, profile, transactions and budget periods. App-lock PIN and device-bound backup automation credentials are deliberately not transferred. Reconfigure app lock and automatic backup on the new device.

Snapshots are hidden inside `appDataFolder` and do not appear in the ordinary My Drive file list. The app keeps the last five completed backups. Its encrypted snapshot includes a manifest and the checkpointed database; exports contain plaintext data and are shared only when explicitly requested.

## Troubleshooting

- **"Google rejected this copy of the app…"** in Settings (logcat: `UNREGISTERED_ON_API_CONSOLE` / "This android application is not registered to use OAuth2.0"): step 2 is missing or does not match. The Android OAuth client must have package `app.pennypulse` and the SHA-1 of the certificate that signed the *installed* APK. Check it with `keytool -list -v -keystore ~/.android/debug.keystore -storepass android` (debug) or `./gradlew :app:signingReport`. Seen on 2026-10-23 with the debug APK, SHA-1 `93:19:EE:95:1D:5B:D0:FE:A0:DA:34:BC:EA:B1:72:1B:D6:99:39:15`.
- **Emulator only:** if logcat shows `Connectivity error` / `[7] Network error` while ping works, the emulator's DNS is broken. Restart it with `-dns-server 8.8.8.8`.

- Authorization errors: check the **installed** signing certificate, exact package name, selected Cloud project, Drive API enablement and testing-user list. An unsigned release has no fingerprint; registering only debug will not authorize a differently signed release.
- Consent needed during a daily job: open Settings and reconnect; workers cannot show a consent dialog.
- Lost or wrong passphrase: there is no server recovery. Older snapshots may need a previous passphrase if you changed it.
- Newer-schema backup: update the receiving app first. The restore refusal leaves local data unchanged.

Local cryptography, real-file snapshot/restore, malformed snapshots, version refusal, and the transport protocol are covered by automated tests. A live Google upload and second-phone restore cannot be claimed until the Cloud project is configured and these steps pass.
