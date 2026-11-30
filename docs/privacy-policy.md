# Privacy Policy — Penny Pulse (draft for step 6)

*Draft. The live page (https://pennypulse.co.in/privacy, dated 31 Oct 2026) still says "no account, no server" and must be replaced with this text, reviewed, before the first release that contains sign-in and plans. Keep its layout and the contact address privacy@pennypulse.co.in. Last updated: [date of release].*

## The short version

- **Your budget stays on your phone.** Transactions, accounts, balances, categories and budgets are never sent to us.
- **Sign-in is optional.** You are asked to sign in with Google only when you turn on Drive backup, use cloud AI, or buy a plan. Everything else works signed out.
- **We keep very little about you.** A scrambled account id, your plan, your purchases and how many cloud questions you used this month. Not your email, your name or your phone number.
- **You can delete it.** Settings → Account → Delete account, or the page at https://pennypulse.co.in/account-deletion.

## What the app stores on your phone

Your name (optional), income and salary day, categories, budgets, accounts and balances you type in, and every transaction you log, with its amount, date, merchant and note. This lives only in a private database on your device. It is **not** included in Android's automatic cloud backup.

**Chats with Penny** are kept on your phone in a separate database, which is not part of the Google Drive backup. Each chat is deleted as a whole **60 days after its last message**. If you reopen a chat and keep using it, its older messages stay until 60 days after the newest one. You can delete one chat from Chat history, or all of them in Settings. When you ask a cloud question inside a chat, earlier messages of that chat go with it, masked on your phone first. *(Added 28 Nov 2026, P16b part G.)*

**Long chats.** If you use cloud AI, when a chat grows long (30 messages, or a lot of text) Penny sends its oldest messages to the AI model, with private words replaced on your phone first, to get a short summary. Later questions in that chat send the summary in place of those messages. If the call fails, your phone writes the summary itself. This call is not counted as a question and is never written to the question log. The summary stays with the chat on your phone, is not part of the backup, and is deleted with the chat. *(Added 30 Nov 2026, P16b part H.)*

**What Penny learns about you.** If you use cloud AI, when a chat ends Penny may send it once to the AI model, with private words replaced on your phone first, to give it a title and a short summary and to note things you said that are worth remembering: who people are to you, what your words mean, how you like answers, routines and, only if you agree, goals. A note is saved only if it comes from your own words. Penny is built not to save anything about health, family hardship, debts or money trouble, religion or caste, politics, sexuality, legal matters, ID or account numbers, or children; the phone checks this with a word list, which cannot catch everything. People you have told Penny about are sent to the cloud as placeholders, not names, and goal amounts are never sent as figures. This call is not counted as a question and is never written to the question log. Everything remembered is listed in Settings → Things Penny knows about you, where you can remove one line or all of it. It stays on your phone, is included in your encrypted Google Drive backup and in your export, and is erased by "Delete all my data". Chats are deleted after 60 days; what you let Penny remember stays until you remove it, a newer statement replaces it, or it is among the least used beyond 40 lines. *(Added 28 Nov 2026, P16b part I.)*

## What our server holds, only if you sign in

When you sign in, Google tells our server which Google account you are. The server turns that into a **scrambled account id** (a one-way code made with a secret only the server has) and discards the rest. We do **not** keep your email address, name, photo, phone number or device id.

| What | Why | How long |
|---|---|---|
| Scrambled account id | To know who you are the next time you sign in | Until you delete your account |
| Your plan and its end date | To show and honour what you bought | Until you delete your account |
| Purchases: product, state, expiry, order id, and a one-way hash of the purchase token (never the token) | To check with Google Play that you paid, and to handle renewals, cancellations and refunds | Until you delete your account |
| How many cloud questions you used this month | To apply your monthly allowance | Until you delete your account. After deletion, a count-only row for the current month stays so that deleting does not reset the Free allowance |
| Sign-in refresh tokens (stored hashed) | To keep you signed in | Until they expire, plus 7 days |
| A refund record for the local model pack (account id, product, order id) | The pack can be refunded once per user | Kept after deletion, to stop repeat refunds |

Our server also checks, each time, that the request comes from the real Penny Pulse app on a genuine phone (Google Play Integrity). That check is made and discarded; nothing about your phone is stored.

## Cloud questions ("Ask Penny")

If you ask a question that needs the cloud, the app sends a **masked** version of it (names, amounts and similar details replaced by placeholders on your phone first) to our server, which passes it to an AI model provider under terms that do not allow it to keep or train on the text. The reply comes back to your phone.

When Penny explains an answer, three small facts about how you use the app go with the numbers, so the explanation can be in the right tone: whether you chose "encouraging only" for quotes, how many days in a row you have logged, and how many whole months you have used the app. Nothing else from your profile is sent: not your name, your intention, your income, your balances, your account names or any other setting. *(Added 22 Nov 2026 for step 7; Part L rewrites this page with the real provider and its retention.)*

**Question log (not on yet).** To make the assistant better, a later version will offer to keep the masked question, the actions it led to, the reply, whether it worked, the language and the app version for 90 days. A log entry is **not linked to your account or to you** in any way. You will be able to turn this off in Settings, and it is off until that setting exists.

Today the cloud model is a placeholder: the app sends a fixed test question, nothing you typed.

## What leaves your phone because you choose it

- **Export** (JSON or CSV): a file you create and share with the app you pick. It contains your financial data in plain text; delete it when you are done.
- **Google Drive backup** (off by default): an encrypted snapshot stored in a hidden app folder of **your own** Google Drive. It is encrypted on your phone with a passphrase only you know. We cannot decrypt it; if you lose the passphrase the backup cannot be recovered. The app asks Google only for the `drive.appdata` permission, which cannot see your other Drive files.

## What we do not do

No ads. No analytics. No crash reports containing your data. No selling or sharing of information. We do not read your SMS, contacts, photos or location, and we do not connect to your bank.

Service providers act only for us: Google (sign-in, Play Billing, Play Integrity, Drive), our hosting provider for the server (Supabase, Mumbai region), and the AI model provider.

## Your controls

- **Sign out:** Settings → Account → Sign out. Your data on the phone is untouched; the paid plan is removed from the phone until you sign in again.
- **Delete account:** Settings → Account → Delete account removes your scrambled id, plan, purchases and usage from our server. It does not touch the data on your phone and does not cancel a Google Play subscription; cancel that in Google Play → Payments & subscriptions. If you cannot open the app, see https://pennypulse.co.in/account-deletion.
- **Delete all my data:** Settings → Delete all my data wipes your budget from the phone. You can also delete the Drive backup there.
- **App lock:** PIN and optional biometrics; your PIN is stored only as a salted hash.
- Uninstalling removes the local database. It does not delete your server account; delete the account first.

## Your rights

Under India's Digital Personal Data Protection Act, 2023: access and portability (export from Settings), correction (edit anything), erasure (the two delete options above), withdrawing consent (sign out, turn off backup, turn off the question log). For anything else, or a complaint, write to privacy@pennypulse.co.in; we aim to reply within 7 days. If you are not satisfied, you may complain to the Data Protection Board of India.

## Children

Penny Pulse is for people aged 18 and over and is not directed at children.

## Changes and contact

If this policy changes, the new version is published at https://pennypulse.co.in/privacy with a new date, before the change reaches the app. Questions: privacy@pennypulse.co.in.
