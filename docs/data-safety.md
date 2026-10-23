# Play Console — Data safety answers (draft)

Penny Pulse is local-first: there is no server, no account, no analytics SDK, no ads SDK and no crash reporter. These are the answers the code supports today; re-check them whenever a dependency or feature changes.

| Question | Answer | Why |
|---|---|---|
| Does the app collect or share any of the required user data types? | **No data collected, no data shared** | Everything is stored on the device. The developer receives nothing. |
| Is all of the user data encrypted in transit? | Yes (only network use is HTTPS to Google for the optional backup) | `usesCleartextTraffic="false"`; Drive REST calls are HTTPS-only and the upload-session URL is pinned to `www.googleapis.com`. |
| Do you provide a way for users to request that their data be deleted? | Yes | Settings → **Delete all my data** (typed confirmation) wipes the local database and can delete the Drive backup too. Uninstalling removes local data. |

## The optional Google Drive backup, and why it is still "not collected"

Turning it on uploads an **AES-GCM encrypted** snapshot to the user's own Google Drive **app-data folder** (scope `drive.appdata`, a hidden folder only this app can read). The key is derived on the device from a passphrase only the user knows (PBKDF2-HMAC-SHA256, 600,000 rounds); the developer never sees the passphrase, the key or the contents, so the developer does not "collect" it. Plaintext metadata on Drive is limited to a creation time, device id and schema version.

Google's data-safety guidance treats data a user sends to their *own* storage that the developer cannot access as not collected. This reading should be confirmed against the current Play policy text at submission time; if Play disagrees, declare "Financial info → Other financial info; user-initiated; encrypted in transit; not shared; optional".

## Permissions

| Permission | Used for |
|---|---|
| `INTERNET` | Optional encrypted backup to the user's Google Drive |
| `USE_BIOMETRIC` / `USE_FINGERPRINT` (via androidx.biometric) | Optional app-lock unlock |
| `POST_NOTIFICATIONS` | The optional daily "log your expenses" reminder; requested only when a reminder time is saved |
| `RECEIVE_BOOT_COMPLETED` | Re-arming that reminder after the phone restarts |

No location, contacts, SMS, exact-alarm, notification-listener or storage permissions are requested. The reminder is a local alarm: nothing is sent to a server.

## Third-party SDKs

Google Play services (Identity AuthorizationClient) — only when the user connects Drive. No Firebase, no analytics, no advertising id.
