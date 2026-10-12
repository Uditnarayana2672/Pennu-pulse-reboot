# Play Data Safety — notes (S-NF-5, S-NF-6)

Draft answers for the Play Console "Data safety" form, for Phase 1. Re-check them before every release that adds a network call,
an SDK or a permission.

| Question | Answer | Why |
|---|---|---|
| Does the app collect or share any of the required user data types? | **No** | There is no server. Every figure lives in the on-device Room database. No analytics, ads or crash-reporting SDK is included (S-NF-5) |
| Is all user data encrypted in transit? | Yes | The only network use is the optional Google Drive backup. It is HTTPS, and the archive is AES-GCM encrypted on the device before upload with a key derived from the user's passphrase (PBKDF2) |
| Do you provide a way for users to request that their data be deleted? | Yes | Settings → "Delete all data" removes every row on the device and, optionally, the Drive backup (S-SE-10) |
| Data shared with third parties | None | The Drive backup goes to the user's **own** Google account, into the app-private `appDataFolder`, under the non-sensitive `drive.appdata` scope. The developer never receives it and cannot read it |
| Permissions | `INTERNET` only | Used solely for the optional Drive backup |

## Why the Drive backup is not "collection"

Google's definition of collection is data transmitted off the device to the developer or a third party. An end-to-end encrypted
copy written to storage the user owns, which the developer cannot access, does not meet it. If Play review disagrees, declare
"Financial info → Other financial info", purpose "App functionality", optional, encrypted, deletable, not shared.

## Things that would change these answers

- Adding any crash reporter: amounts, notes and merchant names must be scrubbed first (S-NF-5), and "Crash logs" becomes collected.
- Any Phase 2 server sync, SMS/email capture, or AI features.
- Android Auto Backup: it is disabled (`allowBackup="false"`, `data_extraction_rules`) on purpose, so no plaintext copy of the
  database ever reaches Google's backup service.

The privacy policy that must exist before public launch is [privacy-policy.md](privacy-policy.md).
