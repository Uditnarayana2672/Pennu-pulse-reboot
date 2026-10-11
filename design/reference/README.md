# Reference screenshots

Rendered from `design/Penny_Pulse.html` at a 460×940 viewport, 2× device scale (so 920×1880 px; the phone frame inside is 390×844 CSS px). Every later prompt compares against these, not against the HTML.

Screens: `home`, `add` (+ `add-filled`, `add-income`, `add-transfer`), `records`, `budget`, `categories` (+ `categories-income`), `analysis`, `accounts`, `settings`, `login`, `onboarding-1..3`.
Sheets: `sheet-limit`, `sheet-income`, `sheet-category`, `sheet-merge`, `sheet-txn`, `sheet-txn-edit`, `sheet-account`, `sheet-acct`, `sheet-catpick`, `sheet-notif`, `sheet-msd`, `sheet-del`, `sheet-menu`.
Home states: `home-ready`, `home-no_transactions`, `home-insufficient_data`, `home-no_budget`.

Known gaps between the comp and the product (specs.md §12 and progress.md §6):
* `login.png` and `onboarding-1.png` (email / Google / Facebook) are NOT built. The product has a Welcome screen (Start fresh / Restore) and step 1 is income + salary date (the comp's step 2).
* The comp's `AS_OF` is 2026-08-11 and its clock reads "9:41"; the app uses a real clock.
* The comp's sheets have a 40px bottom corner radius that belongs to its phone frame.
