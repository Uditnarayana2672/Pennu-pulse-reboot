# Play Console — Data safety answers (draft, updated for step 6)

Penny Pulse is still local-first: your budget, transactions and accounts never leave the phone except in the optional encrypted Drive backup. Step 6 added a small server (sign-in, plans, the cloud allowance). These are the answers the code supports today. Re-check them whenever a dependency or feature changes, and read Play's current wording at submission time.

## What the server holds

| Data | Where it comes from | Kept | Linked to the user |
|---|---|---|---|
| Scrambled account id (`sid`): HMAC-SHA256 of the Google account number with a server secret. No email, name, photo or device id | Sign-in | until the account is deleted | it is the account id |
| Plan, plan end date, matrix version | purchases | until the account is deleted | yes |
| Purchases: product, state, expiry, order id, **hash** of the purchase token (the token itself is never stored) | Play Billing, Play notifications | until the account is deleted | yes |
| Cloud-question counts per month and the request ids that were counted | Ask Penny | until the account is deleted; a count-only row for the current month is kept after deletion so deleting does not reset the Free allowance | yes |
| Sign-in refresh tokens (hashed) | Sign-in | until they expire plus 7 days | yes |
| Refund record for the local model pack (`sid`, product, order id) | pack refund | for ever, on purpose: one refund per user | yes |
| Question log: masked question, actions run, replies, success, language, app version, date | Ask Penny, **only when the user allows it, which is not built yet** | 90 days | **no, no `sid`, no link to the user** |

Not held: email, name, phone number, contacts, SMS, location, device id, advertising id, transactions, balances, budgets, categories, the Drive backup or its passphrase.

Processed but not stored: the Google ID token (checked, then discarded; it contains the email and name, neither is kept) and the Play Integrity token (checked, then discarded).

**Explanation profile card (step 7, approved by Udit 22 Nov 2026).** An explanation request carries exactly three fields about the user: `encouraging_only` (the quotes setting), `streak_days` and `months_using` (whole months since the profile was made). They are not linked to the user on the server (no `sid` is stored with them; the question log, when it is on, keeps only the masked question and replies). Not sent: name, intention, income, balances, account names, buckets, any other setting. Part L folds this into the final text.

Today the question text sent to the server is a fixed placeholder, not anything the user typed: the model relay is a stub until step 7, and the question log is switched off (`qlog=false`) until its Settings opt-out and the privacy layer exist.

**Chats (P16b part G, 28 Nov 2026).** Chats are stored only on the phone, outside the Drive backup. A chat is deleted as a whole 60 days after its last message, so a chat that is reopened and used keeps its older messages longer. A cloud question now carries the earlier messages of the same chat (not only today's), masked on the phone and dropped oldest-first to fit the size limit. The server does not store them.

**Long-chat summaries (P16b part H, 30 Nov 2026).** In a long chat the app sends the oldest messages, masked on the phone, to the model (purpose `summarise`). The server stores none of it: no question-log row and no counted use. The summary is kept in the chat database on the phone, outside backups, and is deleted with its chat.

**Memory and reflection (P16b part I, 28 Nov 2026).** When a chat ends, the app may send it once, masked on the phone, to the model (purpose `reflect`) for a title, a summary and things worth remembering. The server stores none of it: no question-log row is written for this purpose and it is not counted as a use. What is remembered stays on the phone, in the encrypted Drive backup and in the user's export; it is not "collected" by the developer. Remembered people are sent as placeholders and goal amounts as references in every cloud call. The reflection prompt forbids sensitive facts and the phone rejects them with a word list, which cannot be complete: re-check this answer before publishing.

## Answers

| Question | Answer | Why |
|---|---|---|
| Does the app collect or share any of the required user data types? | **Collected: yes. Shared: no** | Sign-in and purchases need the items below. Google Play and the hosting provider act as service providers for the developer; that is not "sharing". |
| Personal info → **User IDs** | Collected, not shared. Purpose: App functionality, Account management. Required for sign-in features, not needed otherwise | The scrambled `sid`. |
| Financial info → **Purchase history** | Collected, not shared. Purpose: App functionality. Not optional for paid plans | Product, state, expiry, order id, token hash. |
| App activity → **Other actions** (count of cloud questions) | Collected, not shared. Purpose: App functionality (the allowance) | Usage counts per month. |
| App activity → In-app search history / other user-generated content | **Add this when the question log ships (step 10).** Collected, not shared, optional (user can turn it off). Purpose: Analytics, App functionality | The masked question has no link to any user. |
| Email, name, financial transactions, balances, location, contacts, SMS, device or other IDs | Not collected | See "Not held" above. |
| Is all of the user data encrypted in transit? | **Yes** | `usesCleartextTraffic="false"`; every call is HTTPS: the server, Google sign-in, Play, Drive. |
| Do you provide a way for users to request that their data be deleted? | **Yes** | In the app: Settings → Account → **Delete account** (server data). Settings → **Delete all my data** (phone data and optionally the Drive backup). On the web: https://pennypulse.co.in/account-deletion (the page for the Play "delete account URL" field). |
| Is the data collection optional? | Yes: signed out, everything works except cloud AI, Drive backup and plans | Sign-in is asked for at three moments only. |

## The optional Google Drive backup, and why it is still "not collected"

Turning it on uploads an **AES-GCM encrypted** snapshot to the user's own Google Drive **app-data folder** (scope `drive.appdata`, a hidden folder only this app can read). The key is derived on the device from a passphrase only the user knows (PBKDF2-HMAC-SHA256, 600,000 rounds); the developer never sees the passphrase, the key or the contents, so the developer does not "collect" it. Plaintext metadata on Drive is limited to a creation time, device id and schema version.

Google's data-safety guidance treats data a user sends to their *own* storage that the developer cannot access as not collected. This reading should be confirmed against the current Play policy text at submission time; if Play disagrees, declare "Financial info → Other financial info; user-initiated; encrypted in transit; not shared; optional".

## Permissions

| Permission | Used for |
|---|---|
| `INTERNET` | The server (sign-in, plans, cloud allowance) and the optional encrypted backup to the user's Google Drive |
| `USE_BIOMETRIC` / `USE_FINGERPRINT` (via androidx.biometric) | Optional app-lock unlock |
| `POST_NOTIFICATIONS` | The optional daily "log your expenses" reminder; requested only when a reminder time is saved |
| `RECEIVE_BOOT_COMPLETED` | Re-arming that reminder after the phone restarts |

The Play Billing library adds the `com.android.vending.BILLING` permission through the merged manifest. No location, contacts, SMS, exact-alarm, notification-listener or storage permissions are requested.

## Third-party SDKs

- Google Play services: Credential Manager and Google ID (Sign in with Google), Identity AuthorizationClient (Drive, only when the user connects it).
- Google Play Billing library: purchases.
- Google Play Integrity API: proves to the server that the app is genuine; the token is checked and discarded.
- No Firebase, no analytics, no ads SDK, no advertising id, no crash reporter.

## Outside the Console form

- Play also asks for the **account deletion URL** (in App content → Data safety → Account deletion). Use `https://pennypulse.co.in/account-deletion`.
- The privacy policy URL (`https://pennypulse.co.in/privacy`) must describe the sign-in, the server and the question log before the first release that contains step 6. The live page still says "no account, no server": it has to change first. The new text is drafted in `docs/privacy-policy.md`.
