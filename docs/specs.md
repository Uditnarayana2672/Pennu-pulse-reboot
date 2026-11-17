# Penny Pulse — Specification (Phase 1)

Android · Kotlin · Compose · Room · local-first. This is the **single authoritative statement of what to build**. It supersedes `Penny-Pulse-Phase1-Feature-Spec.md`.

Companions: `architecture.md` (how it is structured, plus the edge-case register `C-01`–`C-31` and ADRs), `progress.md` (what is built), `prompt.md` (build sessions).

**Precedence when sources disagree:** the deployed Supabase cluster dump (`db_cluster-25-08-2026.backup`, 64 tables) → migrations `0001`–`0010` → `architecture.md` Parts A and A′ → this file → `spec.txt` / API docx → the comp `Penny_Pulse.html`. The comp is authoritative for **appearance** and for nothing else; it contains known behavioural bugs, listed in §12.

**The database is a port, not a new design.** Room mirrors the deployed Postgres schema — same tables, same column names, same semantics. The translation rules are in `architecture.md` Part F′.

Requirement IDs are `S-<page>-<n>`. `prompt.md` accepts a milestone only when every listed ID has a passing test or a screenshot.

---

## 0. Standing principle (P7)

**Least friction.** Every control has to earn its place. When two designs both work, choose the one with fewer taps, fields and words. Adding a field, toggle, confirmation or explanatory line the comp does not show needs the owner's say-so first.

## 1. Product rules that cut across every page

| ID | Rule |
|---|---|
| S-G-1 | Currency is INR only. All money is `Long` minor units (paise). `₹` formatting uses the `en-IN` locale (lakh/crore grouping) through one `MoneyFormatter` |
| S-G-2 | A budget period runs salary-date to salary-date, not calendar month. Salary date is 1–28 or "last day of the month" (stored as 31, clamped to 28/29/30/31) |
| S-G-3 | Five buckets exist: `NEEDS`, `WANTS`, `FUTURE`, `DEBT`, `EXCLUDED`. Only the first four are user-selectable in Phase 1 |
| S-G-4 | A transaction owns its bucket at write time. Changing a category's default affects future entries only, unless the user explicitly opts into "rewrite past" |
| S-G-5 | Account balances are **derived** (opening anchor + signed transactions), never stored. They are always presented as the user's own estimate, never as fact |
| S-G-6 | Transfers are excluded from every budget figure, both legs |
| S-G-7 | A streak day is earned by **creating** a manual transaction on that local day. Not by the transaction's date |
| S-G-8 | Exactly one notification per day exists in the whole product. Future features share that slot; they never add one |
| S-G-9 | Nothing leaves the device unless the user enables Drive backup |
| S-G-10 | Every destructive action is reversible or guarded. Soft delete (`deleted_at`) everywhere except the explicit "delete all data" |
| S-G-11 | No screen contains a literal colour, radius or font size; all come from `PennyTheme` tokens (architecture.md Part E) |

---

## 2. Onboarding, welcome and app lock

Replaces the comp's email/password/Google/Facebook login, which does not apply with no accounts.

| ID | Requirement |
|---|---|
| S-ON-1 | **Welcome** (first launch only): "Start fresh" or "Restore from Google Drive". Google sign-in appears only on the restore path |
| S-ON-2 | **Step 1 — income and salary date.** Monthly income > 0; salary date 1–28 or the last day of the month, presented as a 28-cell grid plus a full-width "Last day of the month" cell. Copy: "Your salary date becomes the start of every budget month — the 1st is a bank's idea of a month, not yours" |
| S-ON-3 | **Step 2 — categories to start with.** 12 expense templates as toggle tiles; counter "n of 12 chosen"; at least 1 required. The 4 income templates are always created and are not shown as choices |
| S-ON-4 | **Step 3 — budget preview.** 50/30/20 across NEEDS/WANTS/FUTURE, or **40/30/20/10** when any DEBT category is selected. Within a bucket, the target is split by each template's `suggested_share_pct`, using largest-remainder rounding so the parts sum exactly (C-04). A bucket with no selected categories contributes its whole target to Unallocated and is not redistributed (C-05). Shows Allocated, Unallocated, and the note about the empty FUTURE bucket |
| S-ON-5 | **Nothing is written until step 3's "Create my budget".** Backing out at any earlier point leaves no rows. One transaction creates profile, categories, first period and limits |
| S-ON-6 | **Step 4** has no screen. After creation the app opens the **+ page** with the first chosen category selected and the toast "Log one expense now" |
| S-ON-7 | The first period's start is derived from the salary date: if today's day-of-month ≥ salary date, it starts this month, otherwise last month. End is the day before the next occurrence |
| S-ON-8 | **App lock** (new): optional PIN or biometric, set in Settings, enforced on cold start and on return to foreground after a timeout. Lock screen offers biometric with PIN fallback |
| S-ON-9 | **Replay onboarding** from Settings must detect existing data and warn that it will create a second budget, offering "Delete all data" instead (architecture.md D3). Use the deployed `profile.onboarding_completed_at` and `onboarding_first_completed_at` pair rather than a local flag: a first run sets both, a replay updates only the former (ADR-12). The comp does not do this |
| S-ON-10 | The welcome screen and lock screens are not in the comp; design them from `PennyTheme` tokens in the comp's visual language |

**Category templates** — the deployed `category_template` table holds **30 rows**, not 16. It has an `is_starter` flag:
- **12 expense starters** (the table below) — these are the onboarding tiles, matching the comp exactly.
- **5 income templates**: `salary`, `freelance`, `refund`, `other_income`, plus the system `unaccounted_in`.
- **1 system expense**: `unaccounted_out`, bucket `EXCLUDED`, created silently, never offered (Phase 2 adjustments land here).
- **12 non-starter suggestions** offered when creating a category: Fuel, Cafe & chai, Subscriptions, Insurance, Mobile & internet, Gifts, Family support, Festivals, Fitness, Pets, Repairs, Trips & travel.

Use the deployed keys and the `tabler:` icon tokens, not the comp's shortened ones:

| key | name | short | icon | bucket | flex | share % |
|---|---|---|---|---|---|---|
| `food` | Food | Food | utensils | WANTS | 4 | 40 |
| `groceries` | Groceries | Grocery | basket | NEEDS | 3 | 22 |
| `transport` | Transport | Travel | bus | NEEDS | 3 | 12 |
| `rent_housing` | Rent & Housing | Rent | home | NEEDS | 1 | 45 |
| `bills` | Bills & Utilities | Bills | bolt | NEEDS | 2 | 9 |
| `health` | Health | Health | heart | NEEDS | 2 | 6 |
| `personal_care` | Personal care | Personal | sparkles | NEEDS | 3 | 4 |
| `shopping` | Shopping | Shopping | cart | WANTS | 4 | 30 |
| `entertainment` | Entertainment | Fun | film | WANTS | 5 | 30 |
| `education` | Education | Learn | book | NEEDS | 2 | 2 |
| `emi_loans` | EMI & Loans | EMI | receipt | DEBT | 1 | 100 |
| `other` | Other | Other | dots | NEEDS | 3 | 2 (system) |

Income templates: `salary` (Salary), `freelance` (Freelance / Side), `refund` (Refund), `other_income` (Other income, system). Refunds count as income in v1 (ARD C11).

Rent and EMI seed at flexibility 1 deliberately, so safe-to-spend treats them as committed.

---

## 3. Categories

| ID | Requirement |
|---|---|
| S-CA-1 | Two tabs, Expense and Income. Header: "n active · n archived · sprawl is what kills a category set" |
| S-CA-2 | Sort: pinned first, then active before archived, then `sort_order`. Archived rows render at 45% opacity |
| S-CA-3 | Each row shows icon, name, meta (`bucket · flex n · system`), and stats (`n txns · ₹total · last <date>`), or "Never used" |
| S-CA-4 | **Create** (P7): a dialog near the top — name (autofocused), icon (search + two rows that scroll sideways), default bucket (expense only), Save. Flexibility is not asked (a new DEBT category starts at 1, others at 3; it is set per period in Set limit). Opened in place from this page, the logger's category picker (selected on save) and Budget's "+ New category" (then Set limit). Edit adds the pin toggle and merge / archive / delete |
| S-CA-5 | **Edit**: same form. When the bucket changed, show "Apply the new bucket to past transactions?" — **off by default**, with the explanation "rewriting history would silently change every month you have already seen" |
| S-CA-6 | Validation — name required (`VALIDATION_ERROR`); exact duplicate per kind among non-archived, compared on the normalised name (trim, lowercase, collapse whitespace, NFKC) → hard block `DUPLICATE_CATEGORY_NAME`; near-duplicate (substring either way, or same first 4 characters when the new name is longer than 3) → soft warning `NEAR_DUPLICATE_CATEGORY` with "Add anyway"; more than 4 pins per kind → `PIN_LIMIT_REACHED` |
| S-CA-7 | A name may collide with an **archived** category (the unique index excludes archived rows), but warn, because restoring it would then collide (C-17) |
| S-CA-8 | **Archive / Restore.** History and past periods keep the category. Archived categories disappear from entry grids and pickers but remain in Budgets history. A live limit in the current period stays and renders read-only/removable (C-20) |
| S-CA-9 | **Merge into…**: choose a non-archived target of the same kind. All source transactions move. Where both hold a limit **in the same period, the limits are summed** into the target (C-18) — the comp drops the source's, shrinking historic allocated totals. Closed periods' totals must be unchanged afterwards (C-19). The source row is **not deleted**: set `merged_into_category_id` and archive it (ADR-11), so historic foreign keys survive and the merge is auditable and undoable |
| S-CA-10 | **Hard delete**: permitted only when the category has **no transactions and no limits in any period** (`CATEGORY_NOT_EMPTY`). Stricter than the comp, per the schema's `RESTRICT` rule. System categories can never be deleted **Delete asks first** (Udit, 17 Nov 2026, as S-RE-10): the trash button opens "Delete this category?" over the name with "No" / "Yes"; "No" changes nothing, and the delete cannot run unless that question was shown. |
| S-CA-11 | Changing a bucket to `EXCLUDED` while a live limit exists is blocked with a named error (C-22) |
| S-CA-12 | **Icon picker**: driven by the deployed `icon_pack` + `icon_asset` tables, ported as they are (architecture.md A10). Port all **63 seeded assets** across the **2 packs** (`tabler` rendered as a glyph font, `emoji_food` as unicode). The picker searches `label` and `keywords` (the seed keywords are already tuned for India — *kirana*, *chai*, *recharge*, *prepaid*), filters by `kind_hint` for income versus expense, and honours `is_enabled` and `min_app_build`. Tokens are `pack:name`; an unknown token falls back to `tabler:dots`. **Adding icons later is an insert, not a code change** — do not build a parallel bundled catalog |
| S-CA-12b | The same catalog serves accounts (closes D-8). `category.colour` is `NOT NULL DEFAULT '#889096'` and must be written; v1 stores it from `colour_swatch` (12 seeded) but renders monochrome (D-15) |
| S-CA-12c | No emoji beyond the seeded `emoji_food` pack, and no user-uploaded images |
| S-CA-13 | Archiving the last category of a kind shows an empty state with "Add a category" (C-23) |

---

## 4. Settings

| ID | Requirement |
|---|---|
| S-SE-1 | **Profile**: name, monthly income baseline, salary date, timezone (display only), currency (INR, fixed) |
| S-SE-2 | **Salary date change**: the same 1–28 + "Last day of the month" picker. Copy: "Closed months are never re-dated; the current one stretches to meet the new date." Implemented as one transaction that stretches the open period without shortening its original date range and starts the next on the new date, asserting no overlap before commit (C-09) |
| S-SE-3 | **The one daily nudge**: reminder time, implementation-intention text, and **quiet hours** (`profile.quiet_hours_start_local` / `_end_local`, which the deployed schema already carries — D-17). Copy: "Exactly one notification a day, across the whole product. Later features share this slot rather than adding one" |
| S-SE-4 | **Appearance**: `profile.theme` is `system \| light \| dark` — three values, defaulting to `system`. Light ships in 1.1; the setting is stored now and the token layer makes it a swap, not a rewrite **Phase 2 (P8 part H):** five themes (Midnight, Daylight, Parchment, Royal, Lilac), stored on the phone, never following the system setting. A brand-new install starts in **Lilac** (PP-Q40, approved 17 Nov 2026); an install that already has data keeps Midnight; the first choice is written once and never changed. |
| S-SE-5 | Shortcuts to Categories and Accounts; **Replay onboarding** (with the S-ON-9 guard) |
| S-SE-6 | **Export JSON** (`schema_version: 1`) and **Export CSV** (zip, one file per table), delivered through the Android share sheet / file picker |
| S-SE-7 | **Google Drive backup** (new): toggle, connected account, last-backup time, "Back up now", "Restore", and passphrase management. Daily automatic backup while the toggle is on |
| S-SE-8 | **Delete all my data**: two steps on purpose. Shows counts (transactions, categories, periods, limits). The comp's 5-minute server token is replaced by a type-to-confirm. Afterwards the app returns to onboarding. Offer to delete the Drive backup too |
| S-SE-9 | **App lock**: enable/disable, set or change PIN, biometric toggle, auto-lock delay, and an option to hide content in the recents preview |
| S-SE-10 | **Dropped from the comp**: "Sign out" (no accounts) and the read-only feature-flag list (operational, debug builds only) |

---

## 5. Accounts

| ID | Requirement |
|---|---|
| S-AC-1 | List with a header total "Across all accounts", and the note "n accounts · your own estimates, never synced" |
| S-AC-2 | Each row: icon, name, derived balance, and "n transactions logged here" or "Nothing logged here yet" |
| S-AC-3 | **Create** (P7): a dialog near the top — name (required, autofocused), current balance (₹), icon. New accounts are `type = bank`; the type is no longer asked. Creating an account writes **one opening `balance_anchor`**, never an income transaction (FR-74) |
| S-AC-4 | **Edit**: name, icon, type. Correcting the balance writes a **new anchor**, it does not edit the opening one. Anchors are immutable |
| S-AC-5 | **Delete** is blocked when transactions reference the account ("n transactions still point at it"). Offer **Archive** instead (FR-77) **Delete asks first** (Udit, 17 Nov 2026, as S-RE-10): the button opens a centred "Delete this account?" over the account name with a quiet "No" and a filled `bad` "Yes"; "No" changes nothing, and the delete cannot run unless that question was shown. |
| S-AC-6 | Footer copy: "Balances are yours to maintain — nothing here connects to a bank. Logging an expense moves the account you paid from; your budget limits are untouched by which account you used" |
| S-AC-7 | An account can be created inline from the + page's account picker, and is auto-selected on return |
| S-AC-8 | No account is seeded. Accounts are optional; a transaction may have none (C-28) |
| S-AC-9 | `account.type` has **six** deployed values: `cash, bank, wallet, credit_card, loan, investment`. Phase 1 offers cash, bank and wallet in the picker, but ports all six plus `is_liability`, `include_in_spendable`, `credit_limit_minor`, `statement_day`, `due_day`, `institution_name` and `last4`. Credit-card semantics (outstanding, bill payment as an excluded transfer) are Phase 2 |
| S-AC-10 | `account.name_normalized` is `NOT NULL` and follows the same normalisation as categories. ARD N2: warn if an account is named "debit card" |

---

## 6. Budgets

| ID | Requirement |
|---|---|
| S-BU-1 | Period navigator with prev/next. Forward navigation is capped at **one period beyond the current one** (C-15); the comp is uncapped |
| S-BU-2 | Header: Expected income, Allocated, Unallocated (or **Over-allocated**, in the ramp's red when negative), the line "₹spent of ₹effective · pace n%", and the carry note ("Limits carried from the previous period" / "First period — nothing carried in") |
| S-BU-3 | **Income & bucket split sheet**: expected income for **this period only** ("Your baseline income lives in Settings"); four bucket percentages in 5% steps; Save disabled unless they total exactly 100 (`BUCKET_PERCENTAGES_INVALID`) |
| S-BU-4 | **Bucket rows**: per bucket — percentage, target amount, "allocated of target", bar, and note ("₹x over target" / "Nothing allocated yet" / "₹x spent") |
| S-BU-5 | **Budgeted categories**: icon, name, meta (`bucket · committed` or `bucket · flex n`), status chip, "₹spent of ₹limit", "₹left" or "₹over", a progress bar on the green→red ramp, and a pace marker. Committed categories sort first, then alphabetically |
| S-BU-6 | Derived values: `effective_limit = limit_minor + carried_in_minor`; `remaining = effective − spent` (may be negative); `spent_pct = round(spent / effective × 100, 1)`, **null when effective is 0** (C-06); `pace_pct = round(days_completed / days_in_period × 100, 1)` where `days_completed = days_elapsed − 1` |
| S-BU-7 | Status: `Breached` when remaining < 0; else `Over pace` when `spent_pct − pace_pct > 5`; else `Under pace` when `pace_pct − spent_pct > 5`; else `On pace`. The chip's background is the ramp colour at `spent_pct`, and its text colour is chosen for contrast |
| S-BU-8 | **Set limit** (P7, a dialog near the top): header (icon, name, `BUCKET bucket · period`, close); limit for this period (₹, autofocused; empty or zero → "Enter a limit above ₹0"); Leftovers chips; flexibility 1–5 with "Committed — excluded from safe-to-spend" at 1, else "Counts as day-to-day money · hard/easy to cut back"; Remove (only if a limit exists) + Save limit. A new limit defaults to the category's flexibility, else 1 for DEBT and 3 otherwise |
| S-BU-9 | ⚠️ The flexibility control writes **`budget_limit.flexibility_override`**, not the category (architecture.md A2). Effective flexibility = `override ?: category.flexibility`. Closed periods must never change when a limit is edited |
| S-BU-10 | `rollover` stores three values (`none`, `carry`, `carry_capped` with `rollover_cap_minor`). Phase 1 exposes the first two; the third is storable and readable |
| S-BU-11 | P7: periods are **created empty** — limits are never carried forward on creation. An upcoming period shows "An upcoming period. Limits you set here start when it begins.", the empty box and every category under "Not budgeted", with **"Set budget from last month"** (copies amount, flexibility, rollover; only on an empty period whose predecessor has limits) and **"+ New category"** below. A period that *begins* still empty takes the previous plan once (owner's decision). `carried_in_minor` follows the rollover rules: for a `carry` limit, the previous period's positive remainder; for `carry_capped`, that remainder bounded by the cap; for `none`, zero. Negative remainders never carry |
| S-BU-12 | **Not budgeted this month**: non-archived expense categories with no limit, showing "₹x spent with no limit" or "Nothing spent, no limit". The row and its "Set limit" pill button open Set limit |
| S-BU-13 | A limit can never be created on an income category (`INCOME_CATEGORY_NOT_BUDGETABLE`) or an `EXCLUDED` one (`EXCLUDED_CATEGORY_NOT_BUDGETABLE`). Enforced in the validator and proved by a DAO-level test |
| S-BU-14 | **New category from the Budgets page** (requested; absent in the comp): opens the category form, then goes straight to Set limit for the new category |
| S-BU-15 | `committed_minor` is 0 throughout Phase 1 and `free_minor` therefore equals `effective_limit`. Both exist in the model so the contract does not change when recurring arrives |

---

## 7. The + page

One screen, three modes, one atomic save.

| ID | Requirement |
|---|---|
| S-AD-1 | Tabs: Expense · Income · Transfer |
| S-AD-2 | **Keypad**: `1-9`, `0`, `00`, `.`, `+`, `−`, `=`, backspace. Expressions evaluate left to right. Reject a leading operator, a doubled operator, and a second decimal point in the same term (C-01). Cap the maximum amount (C-02) |
| S-AD-3 | The amount line shows the live expression with spaced operators; the subtitle shows "today, 6:10 pm · Food" style context, using the **real** current time |
| S-AD-4 | **Category grid**: up to 11 tiles — pinned first, then by usage, then `sort_order` — plus an "Others" tile opening the full picker. The picker offers "Add a new category" and returns with it selected |
| S-AD-5 | **Account** (P7): "Paid from" (expense) / "Received into" (income), showing the derived balance. **Required in the logger**; nothing is preselected. The picker is a dialog listing accounts with balances and a dashed "Add an account" (opens the New account dialog; the new account is selected on save). The repository still accepts a transaction with no account (C-28) so older rows stay valid |
| S-AD-6 | **Note + date** (P7): one row directly above the keypad — a note field and a date chip ("Today" / "Tue 11 Aug") that opens the date picker. There is no Details panel and no merchant field |
| S-AD-7 | **Bucket** (P7): no chips. A new transaction takes its category's default bucket, frozen onto the row (S-G-4). An edit keeps the stored bucket while the category is unchanged and takes the new category's default otherwise |
| S-AD-8 | **"Why this want"** (P7): no longer asked. New rows write null; an edit keeps a stored value while the bucket stays WANTS |
| S-AD-9 | **Transfer**: From and To accounts (never equal, C-26), swap control, amount, note, date. Shows before/after balance on both sides. Writes **two rows with `direction='transfer'`** — one `transfer_role='from'`, one `='to'` — each referencing the other via `transfer_peer_txn_id`, both `is_excluded=true`, both with **no category and no bucket** (ADR-09). One transaction. Copy: "Doesn't count as spending" |
| S-AD-9b | The deployed `CHECK` constraints must all hold and each needs a DAO-level test: `txn_transfer_is_excluded`, `txn_transfer_role_required`, `txn_bucket_matches_direction` (only `out` carries a bucket), `txn_category_required_unless_transfer`, `txn_why_only_on_spend`, `txn_amount_minor_check` (strictly > 0) |
| S-AD-9c | **Payment method** (P7): no "Paid with" chips — the account already says how it was paid. `txn.instrument` (and `merchant`) are written null on new rows and left untouched by edits; the columns stay |
| S-AD-9d | Populate `entry_method='keypad'`, `entry_duration_ms` and `edited_before_save` on every save. This is the "seconds to first entry" telemetry; it is local-only and cannot be reconstructed afterwards |
| S-AD-10 | **Save is one Room transaction**: resolve or materialise the period → insert the row(s) → upsert `habit_log` → evaluate the streak. All or nothing. No stored balance is written (architecture.md A1, D4) |
| S-AD-11 | The save is **idempotent on the client-generated UUID**; a double tap cannot create two rows (C-30) |
| S-AD-12 | Period membership comes from the transaction's **date**, materialising the period if needed (C-07, C-08). The comp's fallback to "the last period" is a bug and is not reproduced |
| S-AD-13 | Save is **never disabled** (P7). Copy: "Save ₹260" / "Add income ₹26,250" / "Transfer ₹5,000", "Save changes" when editing, "Enter an amount" before there is one. A save with fields missing marks them: the account field gets a 1.5dp `bad` border, `bad` tint and "· REQUIRED"; the category grid a `bad` outline and "Pick a category"; the amount turns `bad` and its sub-line reads "Enter an amount"; a transfer says "Pick two different accounts". Marked fields shake once (300ms, ±5dp); each mark clears when its field is fixed. Amounts display with Indian grouping (`₹1,25,000.5 + 2,000`) |
| S-AD-14 | After saving (P7): the logger — a full-height sheet over the current screen, not a route — closes where it was opened, and a toast shows with the category, the amount, the account, and either "₹x left this month" or "No limit on this category", plus the streak |
| S-AD-15 | Form state survives process death (C-29) |

---

## 8. Records and the transaction sheet

| ID | Requirement |
|---|---|
| S-RE-1 | Period navigator, matching Budgets |
| S-RE-2 | Summary: Expense, Income, Net — all excluding transfers — plus "n transactions · logged on x of y days so far" |
| S-RE-3 | Grouped by day, newest first. Day header shows "Today · Tue 11 Aug" and the day's totals (−expense, +income) |
| S-RE-4 | Rows show icon, category name, a sub-line (P7: the note, else the account name, else nothing), and the signed amount. A transfer shows once, as its outgoing leg, reading "Transfer · HDFC → Cash · not spending" in muted type |
| S-RE-5 | A transaction whose category was hard-deleted renders as "Deleted category" rather than crashing |
| S-RE-6 | Empty state: "Nothing logged this period · This screen fills itself in as you log. Five seconds a time." with "Log an expense" |
| S-RE-7 | **Transaction sheet** (P7): amount, date, category row (`Expense · BUCKET` / `Income` / `Transfer · not counted as spending`), then Note, Paid from / Received into (From + To), Date. Actions: Edit + Delete only. It drags down to dismiss (>~100dp or a fling) |
| S-RE-8 | **Edit** (P7) opens the logger prefilled — title "Edit expense/income/transfer" instead of the tabs, "Save changes" — covering amount, category, account (From/To for a transfer), note, date. Changing the date may move the transaction between periods; both periods' figures are correct afterwards (C-07) |
| S-RE-9 | ~~Duplicate~~ removed in P7 (least friction) |
| S-RE-10 | **Delete** asks first (P7): a centred dialog, red trash badge, "Delete this transaction?", `Category · −₹amount · Tue 11 Aug`, quiet "No" / filled `bad` "Yes". It is a soft delete and never affects the streak. Deleting either leg of a transfer removes both (C-24) |
| S-RE-11 | Because balances are derived, edit and delete need no balance repair — the figure simply recomputes. This removes the comp's balance-drift bug by construction |

---

## 9. Home

| ID | Requirement |
|---|---|
| S-HO-1 | Five states: `no_budget`, `no_transactions`, `insufficient_data` (fewer than 5 elapsed days), `ready`, and the over-pace variant |
| S-HO-2 | Header: period label and a streak chip |
| S-HO-3 | **Safe to spend today** = `floor(flexibleRemaining / daysRemaining)`, capped at `floor(1.5 × baseline)` where `baseline = floor(flexibleTotal / daysInPeriod)`. "Flexible" excludes committed categories (effective flexibility 1, bucket DEBT, or bucket EXCLUDED) |
| S-HO-4 | Shows "Baseline ₹x/day", "₹x ahead of pace" or "₹x behind pace", "₹x flexible left", "Day n of m · k left", and a period progress bar. When the cap binds: "Capped at 1.5× baseline · ₹x held back" |
| S-HO-5 | `no_budget` state: "Safe-to-spend comes from your plan, not your bank balance. Set limits once and the number takes care of itself." with "Set your budget" |
| S-HO-6 | **Log nudge** when nothing is logged today: "Nothing logged today · Keep the n-day streak alive · never miss twice" (or "freeze available") |
| S-HO-7 | **Month-end forecast** (`ready` only): spent so far, projected total (`spent × daysInPeriod / daysElapsed`), budgeted, variance, and status — "On track" within ±2% of budgeted, else "Over budget" / "Under budget". Before 5 days: "The forecast needs 5 days of data — n to go. Two days of spending would project a fiction." |
| S-HO-8 | **Moving too fast**: up to three categories where `spent_pct − pace_pct > 0`, sorted by that gap, each with a bar, pace marker, "n days to breach" or "₹x over limit", and "n% used · pace n%". Tapping opens Budget. An "All limits" link sits alongside |
| S-HO-9 | **Streak**: current and longest, derived from `habit_log`. A day counts when ≥1 `source='manual'` transaction was **created** that local day (S-G-7). Backfilling a past date does not earn that day |
| S-HO-10 | **Freezes**: 2 per calendar month, applied **automatically**, reset on the first local day of the month, never accumulating. A freeze is consumed by the rollover evaluation, not by the user |
| S-HO-11 | **Rollover evaluation** runs on every app launch and from a daily WorkManager job. It must be idempotent, must walk every missed day in order when the app has not been opened for a while (C-13), and must ignore a backwards clock (C-14) |
| S-HO-12 | **Never miss twice**: after exactly one missed day, offer a pre-filled two-day catch-up that logs through the ordinary save path |
| S-HO-13 | Deleting a transaction never clears a `habit_log` row |
| S-HO-14 | The notification bell opens the daily-nudge sheet (Phase 2 content; the sheet itself may ship in Phase 1 as a read-only preview) |

---

## 9b. Analysis

Added 2026-10-23 at the owner's request; this supersedes the out-of-scope note in §13 (D-12) for the charts. Figures are computed in SQL from Room; nothing in the comp's sample data is used.

| ID | Requirement |
|---|---|
| S-AN-1 | Analysis uses the same budget period as Budget and Records, with previous/next and the forward cap of C-15. The chosen period and view survive process death |
| S-AN-2 | **Expense** = sum of live `txn` with `direction='out'` in the period; **Income** = `direction='in'` (refunds are income). **Transfers are excluded everywhere** (their direction is `transfer`). Spending in the EXCLUDED bucket counts: it is real spending. **Total** = income − expense, negative shown with a minus and the `neg` colour |
| S-AN-3 | Category rollup groups by `COALESCE(category.merged_into_category_id, txn.category_id)` (ADR-11), so a merged category rolls into its target; archived and deleted categories keep their stored name; no category is "No category" |
| S-AN-4 | Share % is each category's share of the type total in **hundredths of a percent by the largest-remainder method**, so the shares add up to exactly 100.00 |
| S-AN-5 | Overview ordering is amount descending, ties by name. The donut shows the top 8 and merges the rest into one "Other (n)" slice; the list below shows every category with its bar and share |
| S-AN-6 | Account Analysis: expense and income per account for the period. A transaction with no account is its own "No account" row, last (C-28). Accounts with no activity are omitted |
| S-AN-7 | Flow: one value per **day of the period**, zero days included. The calendar is Sun–Sat with leading/trailing blanks, handles 28–31 day periods and periods that straddle two months (the month is named on the first cell and on the 1st), outlines today and dims empty days; amounts are abbreviated (`12.4k`, `1.2L`, `3.4Cr`) so a cell never overflows |
| S-AN-8 | Heat is five steps relative to the period's own busiest day; an empty day is step 0 |
| S-AN-9 | Five views from one dropdown (Account Analysis, Expense Overview, Expense Flow, Income Flow, Income Overview); default Expense Overview. Charts are drawn with Compose `Canvas`, take every colour from the theme, carry a text description of their figures, and the lists beside them carry the same data as text |
| S-AN-10 | States: loading skeleton only if loading outlasts 150 ms; empty period ("Nothing recorded in this period" + Add a transaction); empty income/expense pane; error with retry |
| S-AN-11 | Aggregation is one SQL `GROUP BY` per figure; the page updates live when a transaction, category or account changes |

## 10. Backup and restore

| ID | Requirement |
|---|---|
| S-BK-1 | Off by default. Enabling it prompts Google sign-in with the `drive.appdata` scope only — a hidden app folder, with no access to the user's other files |
| S-BK-2 | A snapshot is: quiesce and WAL-checkpoint → copy the database → build a manifest (app version, schema version, row counts, device id, timestamp) → AES-GCM encrypt → upload under a temporary name → verify size and hash → rename → prune to the last N (architecture.md D5) |
| S-BK-3 | Triggers: "Back up now", and a daily WorkManager job while the toggle is on. Timing is best-effort; phone-brand battery managers may delay it, so Settings always shows the last successful time |
| S-BK-4 | The encryption key is derived from a user passphrase (decision D-10), with an explicit warning that a lost passphrase makes the backup unrecoverable, and an offer to show a recovery phrase |
| S-BK-5 | **Restore** lists snapshots with date, device and row counts. It refuses a snapshot whose `schema_version` is newer than the installed app, leaving local data untouched (C-31), and warns when the snapshot came from a different device or is older than local data |
| S-BK-6 | Restoring replaces the database atomically and runs migrations if the snapshot is older |
| S-BK-7 | Android Auto Backup is disabled for the database and snapshot files, so data is not duplicated into Google's device backup uncontrolled |
| S-BK-8 | Settings shows backup state honestly: off, on with a last-success time, or failing with a reason |

---

## 11. Non-functional

| ID | Requirement |
|---|---|
| S-NF-1 | Cold start to interactive Home under 1.5 s on a mid-range phone with a year of data (~1,500 transactions) |
| S-NF-2 | Budget and Home queries are period-scoped and indexed; no screen loads the full transaction history |
| S-NF-3 | Accessibility: minimum 48 dp touch targets, content descriptions on all icon-only controls, correct behaviour at the largest system font scale, and TalkBack labels for the ramp colours (colour alone never carries meaning) |
| S-NF-4 | All text is externalised to string resources from the first screen, even though v1 ships English only |
| S-NF-5 | No crash reporting of financial content. If crash reporting is added, amounts, notes and merchant names are scrubbed |
| S-NF-6 | Play Data Safety: "no data collected" while there is no server; a privacy policy exists before public launch |
| S-NF-7 | Every Room schema version is exported and committed; every version bump has a migration test |

---

## 12. Known bugs in the comp — do not reproduce

| # | Comp behaviour | Correct behaviour |
|---|---|---|
| 1 | Editing or deleting a transaction leaves the account balance stale | Balance is derived, so the problem disappears (S-G-5) |
| 2 | Duplicating a transfer copies one leg only | Duplication is disallowed for transfers (S-RE-9) |
| 3 | A transaction dated outside every period falls back to "the last period" | Materialise the correct period (S-AD-12) |
| 4 | "Carry leftovers" is selectable but `carried` is always 0 | Compute `carried_in_minor` at period creation (S-BU-11) |
| 5 | The limit sheet writes `flexibility` onto the category, rewriting closed periods | Write `flexibility_override` on the limit (S-BU-9) |
| 6 | Hard-deleting a category also deletes its limits | Block the delete entirely when limits exist (S-CA-10) |
| 7 | Merging drops the source category's limits | Sum them into the target (S-CA-9) |
| 8 | Forward period navigation is unbounded | Cap at +1 (S-BU-1) |
| 9 | Streak "freeze" is in the copy but not implemented | Implement 2 automatic freezes per month (S-HO-10) |
| 10 | `AS_OF` and "6:10 pm" are hard-coded | Inject a real `Clock` (S-AD-3) |
| 11 | "Replay onboarding" would duplicate data | Guard it (S-ON-9) |
| 12 | Template keys are shortened (`rent`, `personal`, `emi`) | Use the migration keys (§2) |

---

## 13. Out of scope for Phase 1

Notifications delivery, Recurring, AI chat, natural-language and voice entry, SMS/email capture, goals and sinking funds, households and cohorts, credit-card semantics, sub-categories, multi-currency, light theme, iOS, web.

The Analysis tab's locked-placeholder treatment (decision D-12) is superseded by §9b.

---

## 14. Decisions still open

`D-3` daily reminder in Phase 1 (recommend yes) · `D-4` editable transaction fields (recommend all) · `D-9` SQLCipher (recommend no) · `D-11` `minSdk` · `D-13` credit cards in Phase 1 (recommend no, ship the columns) · `D-15` store `category.colour` without rendering it (recommend yes) · `D-16` capture `txn.instrument` in Phase 1 (recommend yes) · `D-17` quiet hours in Settings (recommend yes).

Closed by the architecture audit: `D-1`, `D-2`, `D-5`, `D-6`, `D-7`, `D-10`, `D-12`. Closed by the cluster dump: `D-8` (one icon catalog serves categories and accounts) and `D-14` ("Recharge" is a keyword on `tabler:mobile`; the template is `mobile_internet`).
