# Penny Pulse — Architecture (v2)

Android · Kotlin · Jetpack Compose · Room (SQLite) · local-first · optional Google Drive backup

**Status:** supersedes `Penny-Pulse-Phase1-Architecture.md` (v1). v2 was written after a full audit of the design comp (`Penny_Pulse.html`), the SQL migrations `0001`–`0010`, `spec.txt`, the Phase 1 API spec, the ARD v2 **and the deployed Supabase cluster dump** (`db_cluster-25-08-2026.backup`). The audit found **eight architecture-level defects in v1**, **thirty-one edge cases**, and — from the cluster dump — **five further corrections recorded in Part A′**.

> **The deployed database is the real authority.** The dump contains **64 tables, 129 indexes, 39 triggers, 9 functions and 140 RLS policies** — far more than the ten migration files describe. Where the dump and the migration files differ, the dump wins. Precedence is now: **cluster dump → migrations `0001`–`0010` → this document → `specs.md` → `spec.txt` / API docx → the comp.**

Companion files: `specs.md` (what to build), `progress.md` (what is built), `prompt.md` (how to build it).

---

## Part A — What changed from v1, and why

These are not refinements. Each one would have cost a rewrite later.

### A1. Account balance must be DERIVED, not stored ⚠️ critical

**v1 said:** `account.balance_minor` is a column; every save, edit and delete mutates it.

**Migration `0005` says:** *"Account balance is DERIVED as: latest anchor + signed txns since. Never stored."* Phase 2 introduces `balance_anchor` — the user reads the real figure off their bank app, and the gap between that and the app's estimate becomes the **capture rate** ("you're logging 85% of what leaves your account", FR-71), posting an "Unaccounted" adjustment transaction (FR-70).

**Why v1 breaks:** a stored, mutated balance has no history. When Phase 2 asks "what did we think the balance was at 14:30 on 3 March?", a stored column cannot answer, so capture rate — a flagship Phase 2 metric — becomes uncomputable for all data logged during Phase 1. The migration comment is explicit that writing a wrong value "poisons capture rate on day one".

**v2 decision (ADR-01):** balance is **computed**, never stored.
- Phase 1 creates the `balance_anchor` table now, with only the `is_opening` path used. Creating an account writes **one opening anchor** (FR-74: *"Opening balance writes an anchor, never an income transaction"*).
- `displayedBalance(account) = latestAnchor.amount + Σ(signed txns with occurred_at > anchor.observed_at)`.
- A `balance_cache` table (account_id → cached minor, computed_through_txn_count) is an optimisation only, rebuildable from scratch, never authoritative. Add it only if profiling demands it.
- This also removes defect A7 (balance drift) at the root: there is no number to drift.

### A2. `flexibility` must be period-scoped ⚠️ critical

**v1 said:** the limit sheet writes `flexibility` to the category (copying the comp, which does exactly this in `commitLimit`).

**Migration `0002` says:** *"The limit editor is period-scoped ('Limit for this period') but writes flexibility, which lives on the category. Without a per-period override, changing it silently rewrites safe-to-spend for every CLOSED period."* Hence the column `budget_limit.flexibility_override SMALLINT NULL CHECK (BETWEEN 1 AND 5)`.

**v2 decision (ADR-02):** the limit sheet writes `budget_limit.flexibility_override`. Effective flexibility = `limit.flexibility_override ?: category.flexibility`. The category form still edits the category default. Closed periods never change. (This is the earlier project decision D1, which v1 lost.)

Chat may set a *usual* preference in `spend_preference`; the limit sheet still writes only the override.

### A3. `budget_limit → category` is RESTRICT, not CASCADE

**v1's ER diagram implied CASCADE.** Migration `0002` is explicit: *"RESTRICT, not CASCADE. CASCADE only ever fires for a category that has limits but no transactions — precisely the case where it does maximum damage: it silently erases the allocated_total of every CLOSED period."*

**v2 decision (ADR-03):** `RESTRICT`. Hard-deleting a category is allowed only when it has **no transactions and no limits in any period** — stricter than the comp, which checks transactions only. The comp's `hardDeleteCat` deletes limits alongside the category; that is a data-loss bug and is not reproduced.

### A4. Rollover has three modes, not two

**v1 and the comp** offer `none` / `carry`. The schema has `rollover IN ('none','carry','carry_capped')` plus `rollover_cap_minor`, with `CHECK (rollover <> 'carry_capped' OR rollover_cap_minor IS NOT NULL)`. The earlier project decisions mention `carry_capped` surfaced as two UI chips with cap-destruction guards.

**v2 decision (ADR-04):** store all three values from day one. Phase 1 UI exposes `none` and `carry`; `carry_capped` is storable and readable but not settable until the Budgets page gains the third chip. `carried_in_minor` is computed when a period is created (see C4).

### A5. The EXCLUDED bucket exists and is load-bearing

**v1 listed four buckets.** The schema has a fifth, `EXCLUDED`, used by the Phase 2 "Unaccounted" system category. A database trigger blocks limits on EXCLUDED and on income categories, *"because the rule spans two tables"* — without it *"the four bucket rollups would stop summing to the allocated total"*.

**v2 decision (ADR-05):** `Bucket` has five values. `EXCLUDED` is never offered in the Phase 1 picker but exists in the type, the schema and the rollup logic. Room cannot express a cross-table trigger portably, so the rule lives in `BudgetLimitValidator` **and** is asserted by a test that attempts the insert directly through the DAO.

### A6. Streak rules were already decided; v1 left them open

v1 raised "D-7 streak freeze: implement or drop?". `spec.txt` already specifies the whole engine:
- A day counts when ≥1 transaction with `source='manual'` was **created** that local day. Not `occurred_at`. Backfilling a past date does **not** earn that day.
- `streak.freezes_left` starts at **2 per calendar month**, applied **automatically**, reset on the first local day of each month, and **never accumulate**.
- Deleting a transaction **never** clears a `habit_log` row or breaks a streak.
- Phase 2 auto-posted (`source='recurring'`) transactions **never** earn a day (FR-83) — decided now so Phase 2 cannot inflate it.
- "Never miss twice": after exactly one missed day, Home offers a pre-filled two-day catch-up.

**v2 decision (ADR-06):** implement as specified. D-7 is closed. The server-side `streak_rollover` job (hourly, acts at 00:05 local) has no server here, so see C13 for the on-device equivalent.

### A7. `txn.budget_period_id` is authoritative, and recomputation is a real algorithm

The schema calls it *"AUTHORITATIVE statement of period membership. Set by the application from `occurred_on_local` at write time and recomputed whenever `occurred_at` changes. No aggregate re-derives it from dates."* v1 said this but did not specify the recomputation, which touches two periods' totals.

**v2 decision (ADR-07):** `RecomputePeriodMembership` is a named use case with its own tests (see C7).

### A8. The one-notification-per-day rule is a database constraint

*"Exactly one per user per day is enforced by a uniqueness constraint on `notification_log`, not by application discipline, because 'we will remember to check' is not a mechanism."*

**v2 decision (ADR-08):** create `notification_log` with `UNIQUE(local_date)` in Phase 1, even though notifications ship in Phase 2. The table costs nothing and the constraint cannot be retrofitted onto data already written without it.

---

## Part A′ — Corrections from the deployed cluster dump

The dump confirms two of my decisions and corrects five more.

**Confirmed.** `public.account` **has no balance column at all** — the deployed schema already derives it (ADR-01). `public.budget_limit` already carries `flexibility_override smallint CHECK (BETWEEN 1 AND 5)` (ADR-02). Both were right, and the dump is the proof.

### A9. A transfer is its own direction, not two opposite rows

**v2 said:** a transfer is an `out` row plus an `in` row, linked and excluded.

**The dump says:** `direction` is `'in' | 'out' | 'transfer'`, and there is a separate `transfer_role` of `'from' | 'to'`. Constraints enforce the whole shape: `txn_transfer_is_excluded` (a transfer is always excluded), `txn_transfer_role_required` (role present exactly when direction is transfer), `txn_bucket_matches_direction` (only `out` carries a bucket), `txn_category_required_unless_transfer` (so `category_id` is **nullable**, and null only for transfers).

**v2 decision (ADR-09):** adopt the deployed shape. A transfer is two rows with `direction='transfer'`, `transfer_role` of `from` and `to`, no category, no bucket. This is better than the v2 model: a query for spending filters `direction='out'` and cannot accidentally include a transfer leg.

### A10. The icon catalog already exists, and it is a two-table, server-driven design

**v2 said:** bundle a curated ~800-icon Tabler subset as a parsed asset file.

**The dump says:** `icon_pack` (pack_key, label, **renderer** — `glyph_font | unicode | image_url` — is_enabled, `min_app_build`, sort_order) and `icon_asset` (**token**, pack_key, render_value, label, **keywords text[]**, `kind_hint`, is_enabled, sort_order). Two packs are seeded (`tabler` as a glyph font, `emoji_food` as unicode) with **63 assets**, each carrying search keywords tuned for India — `{grocery,supermarket,vegetables,kirana}`, `{recharge,phone,prepaid,sim,postpaid}`, `{coffee,chai,cafe,tea,snacks}`.

This is the extensibility property the project already decided on: a new pack is seed rows and zero code, and `min_app_build` lets a pack be withheld from older clients.

**v2 decision (ADR-10):** port these two tables as they are, keep the `pack:name` token format and the `renderer` indirection, and seed the 63 existing assets. **Do not invent a parallel 800-icon asset file.** Growing the catalog is then an insert, exactly as designed. The picker searches `label` and `keywords`, and filters by `kind_hint` when the user is creating an income or expense category.

### A11. Merging a category is a tombstone, not a deletion

**v2 and the comp said:** merge moves the transactions and the source category disappears.

**The dump says:** `category.merged_into_category_id` exists, with `category_not_merged_into_self`. There is also `included_in_category_id` and `parent_id` (with `category_not_own_parent`) for the one-level sub-categories of ARD C12.

**v2 decision (ADR-11):** merging sets `merged_into_category_id` and archives the source; it never deletes the row. This preserves every historic foreign key, makes the merge auditable, and leaves a path to undo. Edge case C-18 (summing limits) still applies.

### A12. Onboarding replay is already modelled

`profile` carries **both** `onboarding_completed_at` and `onboarding_first_completed_at`. The second exists precisely so a replay can be distinguished from a first run — which is the guard I had to invent in D3.

**v2 decision (ADR-12):** use these two columns rather than a local flag. First completion sets both; a replay updates only `onboarding_completed_at`.

### A13. Several Phase 1 columns were missing from v2

| Column | Why it matters now |
|---|---|
| `profile.quiet_hours_start_local`, `quiet_hours_end_local` | The daily nudge must respect them. Settings should expose them in Phase 1 |
| `profile.theme` is `system \| light \| dark` | Three values, not two. Default `system` |
| `profile.month_start_day_effective_from` | The salary-date change (C-09) records *when* the new day takes effect, rather than relying on period dates alone |
| `profile.locale`, `preferred_currency_code` | Already `en-IN` / `INR`; keep them rather than hard-coding |
| `txn.instrument` (`cash, debit_card, credit_card, upi, netbanking, auto_debit`) | ARD N2: *"debit card is not an account"* — it is a field on the transaction. Cheap to capture in Phase 1, and UPI matters in India |
| `txn.created_on_local` | The streak keys on this. v2 inferred it; the dump stores it |
| `txn.entry_method`, `entry_duration_ms`, `edited_before_save` | Entry telemetry for the "seconds to first entry" metric. Populate from the + page now — it costs nothing and cannot be backfilled |
| `txn.is_refund`, `refunds_txn_id` | Refund linking (ARD C11 defers the logic to P3, but the columns exist) |
| `txn.base_amount_minor`, `fx_rate` | Multi-currency seam; leave null |
| `account.is_liability`, `credit_limit_minor`, `statement_day`, `due_day`, `institution_name`, `last4` | The whole credit-card model (ARD N7, FR-78). `account.type` is already `cash, bank, wallet, credit_card, loan, investment` — six values, not four |
| `category.colour` + the `colour_swatch` table (12 seeded) | ARD C10's twelve colours. You chose monochrome for v1, so store the colour and do not render it. The column is `NOT NULL DEFAULT '#889096'`, so it must be written |

### A14. There are 30 category templates, not 16

`category_template` has a `is_starter` flag. **18 starters** (13 expense including `unaccounted_out` in the EXCLUDED bucket, and 5 income including `unaccounted_in`) and **12 non-starter suggestions**: Fuel, Cafe & chai, Subscriptions, Insurance, **Mobile & internet**, Gifts, Family support, **Festivals**, Fitness, Pets, Repairs, Trips & travel.

Onboarding offers the 12 user-facing starters, exactly as the comp does. The other 12 become suggestions in the "create a category" flow. The `unaccounted_*` pair is a system category created silently, never offered.

**This closes D-14.** The "Recharge" tile in your screenshot is not a missing template — `tabler:mobile` carries the keyword `recharge`, and the `mobile_internet` template is "Mobile & internet". It was a user-created category in the prototype.

### A15. Things to port deliberately, not mechanically

The dump also contains Phase 3–6 machinery that must **not** be created in Phase 1: `chit_fund` and `chit_instalment` (Indian chit funds), `emi_schedule` and `emi_instalment`, `goal` and `goal_contribution`, `sinking_fund`, `wishlist_item`, `insight` and its five companions, `recurring_candidate`, `refund_match` and `refund_watch`, `regret_score`, `txn_anomaly`, `rebalance_proposal`, `review_session`, `daily_close`, `stat_baseline`, `query_intent`, `chat_message`, `llm_usage_day`, `attachment`, `txn_tag`. Create only the tables named in Part G.

Seed data worth porting now: `icon_pack` (2), `icon_asset` (63), `colour_swatch` (12), `category_template` (30), `currency` (1), `analysis_block` (6 — these are the comp's six Analysis placeholders, already in the database). `synonym_group` (44) and `feature_flag_definition` (15) are Phase 2.

---

## Part A″ — Phase 2

### A16. Action registry and the coupling baseline (P8a)

**v2 decision (ADR-13):** every use case that screens, voice, chat, SMS or the agent can call is an `Action` in the pure-Kotlin `:core:actions` module, and every call goes through `ActionExecutor`: catalog lookup (unknown names are never guessed), then `PolicyEngine` (LLD 04 §4: manual writes run, voice/chat/agent/SMS/import writes go to review, destructive actions confirm, a locked phone allows only lock-safe actions, a closed `FeatureGate` denies), then the action. Results are `PennyResult` / `PennyError` (message keys, never text) from `:core:domain`, where `Channel` and the `FeatureGate` port also live so the data layer can use them. Design: vault `09 Design/LLD/LLD 04 Action Registry` and `LLD 03 Core Contracts`.

Feature modules must not import `core.data` or `core.database` (vault `LLD 01 Modules and Dependencies`). On 17 Nov 2026 14 files did; P8a listed them in a baseline that could only shrink, and P8 parts A-F moved every screen behind domain ports and actions, so the baseline reached empty in part F and was deleted. The Konsist test `ArchitectureTest` now fails on any feature file that imports, or names fully qualified, anything in those packages; feature modules use them only in test scope. The same module keeps `:core:actions` free of Android, DI and storage imports and keeps the system clock out of `src/main` outside the domain (the domain is covered by `DomainBoundaryTest`).

**ADR-13, as built at the end of Phase 2 step 1 (P8, 17 Nov 2026).** Screens observe through role-sized read ports in `:core:domain` (`app.pennypulse.domain.port` unless noted) and write only through `ActionExecutor`; the existing repositories implement the ports, and data-layer exceptions become `PennyError` keys at one adapter edge (`core.data.adapterEdge`; a rule broken inside a repository is a `KeyedProblem` or a problem-enum key).

| Port | Methods | Implemented by | Used by |
|---|---|---|---|
| `PeriodNavigator` | `prepareCurrent`, `previousPeriodId`, `nextPeriodId` | BudgetRepository | Records, Budget, Home, Analysis, `search_transactions` (housekeeping, not an action) |
| `RecordsReader` | `observe(periodId)` | RecordsRepository | Records, `search_transactions` |
| `TransactionDeleter` | `deleteTransaction` | TransactionRepository | `delete_transaction` |
| `TransactionWriter` | `saveTransaction`, `editTransaction` | TransactionRepository | `log_transaction`, `edit_transaction` |
| `TransactionLookup` | `prefill` | TransactionRepository | Add (edit mode) |
| `AccountReader` | `observeAccountsWithBalances` | AccountRepository | Add, Accounts, `list_accounts`, `get_balance` |
| `AccountWriter` | `saveAccount`, `archive`, `restore`, `delete` | AccountRepository | account actions |
| `BudgetBoardReader` | `observeBoard`, `limitSeed` | BudgetRepository | Budget, `get_budget_status`, `budget_pace` |
| `BudgetWriter` | `setLimit`, `clearLimit`, `copyPlanFromPrevious`, `setIncomeSplit` | BudgetRepository | budget actions |
| `HomeReader` | `observe` | HomeRepository | Home |
| `StreakKeeper` | `rollover` | StreakService | Home on resume, the daily worker (housekeeping, not an action) |
| `AnalysisReader` | `observe(periodId)` | AnalysisRepository | Analysis, the chat reads |
| `domain.repo.CategoryReader` | `observe`, `get`, `transactionCount` | RoomCategoryRepository | Categories, Add, `list_categories` |
| `domain.repo.CategoryWriter` | `create`, `update`, `archive`, `restore`, `merge`, `hardDelete` | RoomCategoryRepository | category actions |
| `ProfileReader` / `ProfileWriter` | `profile` / `setPreference` | SettingsRepository | Settings / `set_preference` |
| `ThemePreference` | `theme`, `set` | ThemeStore | Settings, `set_preference` |
| `SalaryDateChanger` | `changeSalaryDate` | SalaryDateService | `change_salary_date` |
| `DataExporter` | `export(format)` | core.data.export.DataExporter | `export_data` |
| `DataEraser` | `counts`, `eraseAll` | AppDataEraser (:app) | Settings (counts), `delete_all_data` |

The catalogue has 33 actions (LLD 04 §5 plus the additions approved in the P8 Phase 0 plan); `docs/progress.md` §9 lists each with kind, feature key, lock-safety and output sensitivities. Outside actions, by decision: onboarding, the app lock and PIN, Drive backup and restore, the tour, reminder scheduling, period preparation and the streak rollover. Guarded by `CatalogueTest` (LLD 04 §7 for every action) and Konsist: no feature file imports the data layer or a write port, `:core:actions` stays pure Kotlin, and every action class is provided in `ActionsModule` and covered by `CatalogueTest`.

**ADR-14: signed remote config (P9 part B and C, 17 Nov 2026).** The app downloads one signed JSON file and reads kill switches and the plan matrix from it, so a feature can be switched off without an app release. The file is an envelope `{keyId, payload (base64), signature (base64)}`; the signature is ECDSA P-256 / SHA-256 (`SHA256withECDSA`) over the exact payload bytes, checked before the payload is decoded. (Deviation from LLD 05 §5, which says Ed25519: minSdk 26, and Ed25519 is built into Android only from API 33. The vault still needs the correction.) Public keys are pinned per build type in `:core:config`: debug trusts `dev-1`, release trusts `prod-1` only, internal (testers) trusts both and follows the test channel. Trust is fixed at build time; config can never add or remove a key. Private keys live outside the repository (`~/.pennypulse/keys/`, a password manager); `*.key` and `*.pem` are git-ignored and `:tools:configsigner keygen` refuses any folder inside a git repository. Reading rules: unknown sections, fields and feature keys are ignored; a section that fails validation is skipped; a bad `meta` rejects the file; `configVersion` must be strictly greater than the highest accepted (no replay); the channel must match the build. A bad, missing or unsigned file keeps the last good copy; a first install uses the copy bundled in `src/<buildType>/assets/config/bundled.json`, verified like a download. `screens_all` and `reads_basic` are always allowed whatever the config says (Never Lock Users Out of Their Data). Code: `:core:formats` (types, verifier, pure Kotlin), `:core:config` (cache, refresher, worker, gate), `:tools:configsigner` (not part of the app). Format: `docs/formats/config.md`.

**ADR-15: frozen formats (P9 part A, 17 Nov 2026).** Formats that are expensive to change later are written down as code and locked by tests: the backup file (v1, magic `PPB1`, chosen by a registry in `BackupCrypto`; golden fixture `backup-v1.ppb` must always restore), feature keys (`FeatureKeys` in `:core:domain`, list in `docs/formats/feature-keys.txt`), action names (`docs/formats/action-names.txt`, checked against `ActionCatalog` including aliases), the workflow file and the visual spec (types and validators in `:core:formats`; nothing runs or draws them yet). The rule is append-only: adding is fine, removing or renaming fails a test; a renamed action keeps its old name as an alias. Backup v2 (recovery code, LLD 16 §2) is not built and waits for PP-Q44. Index: `docs/formats/README.md`.

**ADR-16: the review list and the chat store (step 5, P11, 18 Nov 2026).** Every write that did not come from a person tapping a form is a proposal first (PP-D15, LLD 07): `ProposalIntake` is the executor's `ReviewSink`, `ProposalValidator` (pure, `:core:domain`) leaves anything it cannot confirm empty and flagged, and `ProposalService` (`:core:actions`) confirms a batch through the `ActionExecutor` with `Confirmation.Proposal(id)` inside ONE transaction (`AtomicWrites`). The proposal id becomes the transaction id, so confirming twice saves once. `serializedTransaction` is re-entrant (a nested call joins the open transaction) and `runAfterCommit` defers domain events until the outermost commit, so a rolled-back batch tells the bus nothing. Room v4 adds `proposal_batch`, `proposal`, `learned_preference` and `txn_review` (Records → To review); like the v3 rule tables they are outside `PortedSchema`, so backup v1, export and restore are unchanged, and restore and delete-all empty them. Chats live in a separate Room file `chat.db` (`ChatDatabase`), so the Drive backup can never include them (PP-D69); `ChatCleanupWorker` deletes messages older than 60 days daily and on start. Charts are visual spec v1 JSON drawn by one `VisualRenderer` per kind in `:core:ui` (TABLE is the fallback); `PERCENT` values are hundredths of a percent.

---

### ADR-10 (step 6): the server decides who is paid; the phone only shows it

**Context.** Plans, packs and the Free allowance must work online and offline, must not be unlockable by editing the phone's storage or clock, and the server must hold no financial data (S6-C2, S6-C5).

**Decision.**
1. **Identity:** `sid = HMAC-SHA256(server secret, Google account number)`. No email, name or device id is stored. Supabase's own user login is used for admins only.
2. **Truth:** Google Play is verified by the server (Play Developer API); renewals, grace, hold, cancel and refund arrive as Play notifications. Refunded and revoked are final.
3. **What the phone holds:** a server-signed **entitlement token** (ECDSA P-256 / SHA-256, a key pair of its own, `ent-1`, separate from the config keys). It lists the plan, packs and grants. The phone verifies it against a pinned public key, so edited storage or a token from another account is refused, and an older token cannot bring back a more generous plan.
4. **Time:** validity uses the server's `serverTime`; the phone keeps the highest time it has ever seen, so moving the clock back gains nothing. Paid features have a **7-day offline grace**; after that the phone shows Free, but a bought **lifetime pack** stays.
5. **Gate:** screens ask `canUse(key)` and get one of five answers (Allowed, Locked, Hidden, LimitReached, Unsupported), in the order kill switch, device, override, campaign, plan or pack, limit. Nothing outside `:core:entitlements` and `:core:config` asks "is the user Pro?". Cloud features are enforced again on the server on every request; the phone's answer is for display.
6. **Plans screen:** data-driven from the signed config's `plans` section (the plan matrix in the database), so a matrix change shows after a config refresh without an app update. Payers keep the matrix version they bought under until renewal.
7. **Allowance:** one question = one `requestId` = at most one count, counted only after a successful answer.

**Consequences.** Sign-out removes the tier from the phone and never touches local data. Deleting the account keeps a count-only row so the Free allowance cannot be reset, and a refund record so the pack is refunded once. A rooted phone can show a lock differently, but cannot make the server answer a cloud call. Rotating `sid` (FC-103) is prepared, not built.

## Part B — Principles

1. **The phone owns the data.** Room is the source of truth. Nothing leaves the device unless the user enables Drive backup.
2. **Derived data is never stored.** Balance, streak, spent-per-category, pace and safe-to-spend are computed. Only user intent is persisted. (Caches are permitted, must be rebuildable, and are never read as truth.)
3. **The domain module is pure Kotlin.** No Android, Room or Compose imports. Enforced by Gradle module boundaries and a failing test, not by discipline.
4. **Money is `Long` minor units.** No `Double` or `Float` anywhere, including tests.
5. **Time is injected.** Every use case takes `Clock` and `ZoneId`. The comp's hard-coded `AS_OF = '2026-08-11'` and `'6:10 pm'` become real values.
6. **Rules are pure functions** with golden tests pinned to the comp's seed scenario.
7. **One write, one transaction.** Any use case touching more than one row runs inside a single Room transaction.
8. **Offline-ready from day one.** Client UUIDs; `created_at`, `updated_at`, `deleted_at`, `version` on every table.
9. **The deployed schema beats prose.** Where `spec.txt`, the API doc or the comp disagree with the cluster dump, the dump wins; then the migrations; then Part A and A′.
9b. **Port, do not redesign.** The Room schema is the deployed Postgres schema translated to SQLite — same table names, same column names, same semantics. A column is renamed or dropped only with a recorded reason. This keeps a future sync, a future export and the Phase 2 features all cheap.
10. **Phase 2 tables are created in Phase 1, empty.** Adding a column to a shipped SQLite database is a migration; creating an empty table on day one is free. See Part G.

---

## Part C — The edge-case register

Thirty-one cases. Each one is a test. ID format `C-nn`; `prompt.md` requires the matching test to exist before a milestone is accepted.

### Money and arithmetic
| ID | Case | Required behaviour |
|---|---|---|
| C-01 | Keypad expression `120+80-5`, trailing operator `50+`, double decimal `5..5`, leading operator | `ExpressionEvaluator` returns a value or a typed error; never crashes, never silently drops a term |
| C-02 | Amount exceeding `Long` range, or 15-digit input | Hard cap (₹99,99,99,999 suggested) enforced in the evaluator, with a visible message |
| C-03 | Amount of exactly 0, or negative after `=` | Save stays disabled; the comp's `if (!val)` already rejects 0 but not a negative result |
| C-04 | Bucket allocation rounding: income ₹26,250 split 50/30/20 across categories whose shares do not divide evenly | Largest-remainder method; allocated total equals the bucket target **exactly**, no lost or invented paise |
| C-05 | A bucket with a non-zero percentage but no selected categories (e.g. FUTURE at onboarding) | Its whole target becomes unallocated; it is **not** redistributed. The comp does this; keep it |
| C-06 | `effective_limit = 0` (limit removed, or set to 0) | `spent_pct` is **null**, not infinity or 100; status renders as "no limit", bar is empty |

### Periods and time
| ID | Case | Required behaviour |
|---|---|---|
| C-07 | Editing a transaction's date moves it to another period | Single transaction: recompute `budget_period_id`, materialise the target period if absent, and both source and target period totals must be correct afterwards |
| C-08 | Editing a date to one with **no** period, in the past | Materialise backwards; the new period gets **no** limits (nothing was budgeted then) |
| C-09 | Salary-date change while a period is open | Current period **stretches** to end the day before the new start; the next starts on the new date; **closed periods are never re-dated**. In Postgres the no-overlap constraint is `DEFERRABLE` for exactly this; SQLite has no such constraint, so the whole stretch-and-create runs in one transaction and `PeriodPlanner` asserts no overlap before commit |
| C-10 | Salary date 29, 30 or 31 | Restricted to 1–28 in the UI (*"so every month contains one"*), plus "Last day of the month", stored as `month_start_day = 31` and clamped to each month's length (`PeriodPlanner.salaryDate`); 29 and 30 stay rejected because they would be ambiguous in February. Room v2 relaxed the CHECK (`MIGRATION_1_2`, PORT_NOTES #12). **But** Phase 2 `recurring.day_of_month` allows 1–31 plus `on_last_day` because *"Indian EMIs debit on the 30th/31st"* — do not copy the 1–28 rule into the recurring table |
| C-11 | A transaction logged at 23:58, saved at 00:02 | `local_date` is captured from the **user's chosen** occurred date; the streak uses `created_at` in local time. These can legitimately differ by a day — test both |
| C-12 | Device time zone changes (travel), or DST | `local_date` is frozen at write time and never recomputed. A past day never moves between periods because the user flew somewhere |
| C-13 | No server to run `streak_rollover` at 00:05 local | On-device equivalent: a WorkManager daily job **plus** a catch-up evaluation on every app launch. The evaluator must be idempotent and must handle "app not opened for 11 days" by walking every missed day in order, consuming freezes per the monthly rule |
| C-14 | Device clock moved backwards by the user | Never write a `habit_log` row for a future date; ignore evaluation when `now < last_evaluated_date` and log it |
| C-15 | Forward navigation past the last period, repeatedly | Cap at **one** period beyond the current one. The comp creates an unbounded chain of empty periods, each carrying limits forward — a user tapping twenty times creates twenty periods of fictional budget |

### Categories
| ID | Case | Required behaviour |
|---|---|---|
| C-16 | Duplicate name differing only by case, accents, or surrounding spaces | Compare on a normalised form (trim, lowercase, collapse inner whitespace, Unicode NFKC) — the schema's `name_normalized` column |
| C-17 | Name colliding with an **archived** category | Allowed (the partial unique index excludes archived rows), but warn, because restoring the archived one would then collide |
| C-18 | Merging A into B where both hold a limit in the same period | **Sum** the limits into B, and record it. The comp drops A's limit, silently shrinking the allocated total of every period involved. Closes decision D-2 |
| C-19 | Merging across closed periods | Historic periods' allocated totals must not change. Merge moves transactions and sums limits; it never deletes a closed period's row |
| C-20 | Archiving a category that holds a live limit in the current period | The limit row stays and renders as read-only/removable. Archived categories vanish from the entry grid and pickers but not from Budgets history |
| C-21 | Changing a category's default bucket with "rewrite past" **off** | Existing transactions keep their stored bucket (ARD C5: *"the transaction owns its bucket at write time"*). Only future entries change |
| C-22 | Changing a category's bucket to EXCLUDED while it holds a live limit | Blocked with a named error. This was an earlier project decision and the trigger enforces it server-side |
| C-23 | The last category of a kind is archived | Entry grid shows an empty state with "Add a category", not a blank grid |

### Transactions, transfers, accounts
| ID | Case | Required behaviour |
|---|---|---|
| C-24 | Deleting one side of a transfer | Both sides are removed in one transaction. The comp handles delete correctly but **duplicates only one side** — duplicating a transfer is therefore disallowed |
| C-25 | Editing a transfer's amount | Both legs update; derived balances of both accounts follow automatically (no stored balance to fix — see A1) |
| C-26 | Transfer where from == to | Save disabled; the swap control must never produce this state |
| C-27 | Deleting an account that has transactions | Blocked. Archive instead (ARD N13, FR-77). The account's opening anchor is retained |
| C-28 | Logging with **no** account selected | Permitted (the comp allows it). The transaction has `account_id = null` and is excluded from every balance computation. Decision D-5 resolved: optional |
| C-29 | Process death while the + page is half-filled | Form state survives in `SavedStateHandle`, including the expression string and chosen category |
| C-30 | Double-tap on Save | The button disables on first click and the use case is idempotent on the client-generated UUID — a replayed save with the same id is a no-op, not a second row |
| C-31 | Restoring a Drive backup whose schema is **newer** than the installed app | Refuse, keep local data untouched, and tell the user to update the app. The manifest carries `schema_version` for exactly this |

---

## Part D — Diagram review: where the v1 flows were wrong

Each v1 diagram was re-checked against the comp and the migrations.

| v1 diagram | Defect found | Fixed in v2 |
|---|---|---|
| System context | Showed Drive as the only external edge; omitted that the **restore** path needs Google sign-in *before* any local data exists, which changes first-launch ordering | D1 below |
| Layer diagram | Correct, but did not show that `:core:backup` must not depend on `:feature:*`, nor the direction of the Phase 2 AI seam | D2 below |
| Navigation | Showed Welcome → Onboarding → + page, but missed: lock applies **after** restore too; and "Replay onboarding" re-enters the flow with data already present, which must not duplicate categories | D3 below |
| + page sequence | Updated the account balance inside the transaction — now invalid under A1. Also omitted the habit-log upsert's unique-per-day constraint and the idempotency check | D4 below |
| Onboarding sequence | Correct (nothing written until the last step) | kept, plus the "replay" branch |
| Backup flow | Did not show that a snapshot must be taken with the database **quiesced** (WAL checkpoint) or it can capture a torn write mid-transaction | D5 below |
| Period materialisation | Branching was right, but had no cap (C-15) and no salary-date-change path (C-09) | D6 below |
| ER diagram | Stored `balance_minor`; missed `flexibility_override`, `rollover_cap_minor`, `name_normalized`, `balance_anchor`, `notification_log`, `streak`; showed CASCADE where the schema says RESTRICT | D7 below |

### D1. System context (v2)

```mermaid
%%{init: {'theme':'base','themeVariables':{'fontFamily':'Comic Sans MS, cursive','fontSize':'13px'}}}%%
flowchart LR
    subgraph phone["User's Android phone"]
        ui["Compose UI"]
        dom["Domain rules<br/>(pure Kotlin)"]
        db[("Room / SQLite<br/>the only source of truth")]
        ds["DataStore<br/>(lock, theme, backup toggle)"]
        wm["WorkManager<br/>(daily backup, streak rollover)"]
        ui --> dom
        dom --> db
        ui --> ds
        wm --> dom
    end

    subgraph google["Google — only if the user opts in"]
        gsi["Google Sign-In<br/>(backup and restore only)"]
        drive[("Drive appDataFolder<br/>encrypted snapshots")]
    end

    subgraph p2["Phase 2 seam (not built)"]
        ai["Stateless AI endpoint"]
    end

    ui -->|"enable backup"| gsi
    wm -->|"daily snapshot"| drive
    ui -->|"restore before first launch completes"| drive
    dom -.->|"opt-in, nothing stored server side"| ai

    style phone fill:#E3F2FD,stroke:#1976D2
    style google fill:#FFE0B2,stroke:#F57C00
    style p2 fill:#F5F5F5,stroke:#9E9E9E,stroke-dasharray: 5 5
```

### D2. Module dependency graph (v2)

```mermaid
%%{init: {'theme':'base','themeVariables':{'fontFamily':'Comic Sans MS, cursive','fontSize':'13px'}}}%%
flowchart TB
    app[":app<br/>(Hilt, nav host, lock)"]
    subgraph features["Feature modules"]
        f1[":feature:onboarding"]
        f2[":feature:categories"]
        f3[":feature:settings"]
        f4[":feature:accounts"]
        f5[":feature:budget"]
        f6[":feature:add"]
        f7[":feature:records"]
        f8[":feature:home"]
    end
    cui[":core:ui<br/>(theme tokens, icons, components)"]
    cdata[":core:data<br/>(repository impls)"]
    cdb[":core:database<br/>(Room, DAOs, migrations)"]
    cbak[":core:backup<br/>(snapshot, crypto, Drive)"]
    cdom[":core:domain<br/>(models, rules, use cases)<br/>PURE KOTLIN"]

    app --> features
    app --> cdata
    app --> cbak
    features --> cui
    features --> cdom
    cdata --> cdb
    cdata --> cdom
    cbak --> cdb
    cbak --> cdom
    cui --> cdom
    cdb --> cdom

    style cdom fill:#B2EBF2,stroke:#00ACC1
    style features fill:#E3F2FD,stroke:#1976D2
    style cdb fill:#C8E6C9,stroke:#388E3C
    style cbak fill:#FFE0B2,stroke:#F57C00
```

Rules the build enforces: nothing depends on `:feature:*` except `:app`; `:core:domain` depends on nothing; `:core:ui` never touches `:core:database`.

### D3. Navigation and first-launch (v2)

```mermaid
%%{init: {'theme':'base','themeVariables':{'fontFamily':'Comic Sans MS, cursive','fontSize':'13px'}}}%%
flowchart TD
    boot(("Launch")) --> hasProfile{"Local profile<br/>exists?"}

    hasProfile -->|"No"| welcome["Welcome:<br/>Start fresh · Restore"]
    welcome -->|"Start fresh"| ob["Onboarding steps 1-3"]
    welcome -->|"Restore"| gsi["Google sign-in"]
    gsi --> pick["Pick a snapshot"]
    pick --> verify{"Manifest readable<br/>and schema not newer?"}
    verify -->|"No"| refuse["Refuse · keep nothing · explain"]
    refuse --> welcome
    verify -->|"Yes"| swap["Decrypt and install database"]
    swap --> lockGate
    ob -->|"Create my budget"| seedAdd["Open + page<br/>(step 4: log one expense)"]
    seedAdd --> shell

    hasProfile -->|"Yes"| lockGate{"App lock<br/>enabled?"}
    lockGate -->|"Yes"| unlock["Unlock<br/>(PIN or biometric)"]
    lockGate -->|"No"| shell
    unlock --> shell

    shell["Main shell"] --> replay["Settings: Replay onboarding"]
    replay --> obWarn{"Data already<br/>exists?"}
    obWarn -->|"Yes"| warn["Warn: this creates a second budget.<br/>Offer Delete all data instead"]
    obWarn -->|"No"| ob

    style welcome fill:#FFE0B2,stroke:#F57C00
    style shell fill:#E3F2FD,stroke:#1976D2
    style refuse fill:#FFCCBC,stroke:#D84315
```

The comp's "Replay onboarding" simply re-enters the flow, which would create duplicate categories and a second overlapping period. The `obWarn` branch is new.

### D4. Save an expense — corrected (v2)

```mermaid
%%{init: {'theme':'base','themeVariables':{'fontFamily':'Comic Sans MS, cursive','fontSize':'13px'}}}%%
sequenceDiagram
    actor U as User
    participant S as Add screen
    participant V as AddViewModel
    participant UC as SaveTransaction
    participant TX as Room transaction

    U->>S: Amount, category, tap Save
    S->>V: SaveClicked (button disables)
    V->>UC: execute(draft with client UUID)
    UC->>UC: validate amount, category active, cap
    UC->>TX: begin
    TX->>TX: 1. if txn id already exists, return no-op (C-30)
    TX->>TX: 2. resolve period for local date, materialise if absent
    TX->>TX: 3. insert txn (bucket frozen at write time)
    TX->>TX: 4. upsert habit_log for created local date
    TX->>TX: 5. evaluate streak (derived, no balance write)
    TX-->>UC: commit or roll back entirely
    UC->>UC: compute remaining for that category
    UC-->>V: Saved(remaining, streak)
    V-->>S: go Home, toast with remaining and streak
    Note over TX: No account balance is written.<br/>Balance is derived from anchor + txns (A1).
```

### D5. Backup snapshot — corrected (v2)

```mermaid
%%{init: {'theme':'base','themeVariables':{'fontFamily':'Comic Sans MS, cursive','fontSize':'13px'}}}%%
flowchart TD
    t{"Trigger"} -->|"Back up now"| q
    t -->|"Daily WorkManager job"| q
    q["1. Quiesce: finish open transactions,<br/>WAL checkpoint (TRUNCATE)"] --> copy
    copy["2. Copy database file<br/>(plus -wal and -shm if present)"] --> man
    man["3. Build manifest:<br/>app version, schema version,<br/>row counts, device id, created at"] --> enc
    enc["4. Encrypt AES-GCM<br/>(key from passphrase)"] --> up
    up["5. Upload under a temp name"] --> ver{"Size and hash<br/>match?"}
    ver -->|"No"| del["Delete temp, retry with backoff"]
    ver -->|"Yes"| ren["6. Rename to final, keep last N, prune"]
    ren --> rec["7. Record last-backup time, show in Settings"]

    style q fill:#E3F2FD,stroke:#1976D2
    style enc fill:#FFE0B2,stroke:#F57C00
    style ren fill:#C8E6C9,stroke:#388E3C
    style del fill:#FFCCBC,stroke:#D84315
```

Copying a live SQLite file without a checkpoint can capture a torn write; step 1 is not optional. Every repository write uses `serializedTransaction`, sharing `DatabaseGate` with checkpoint/copy and restore. Restore validates and migrates a staged file, then replaces all live table contents in one deferred-foreign-key transaction. This atomic logical replacement keeps the live Room instance and its observers valid; it does not close a singleton and leave repositories holding a closed connection.

### D6. Period resolution — corrected (v2)

```mermaid
%%{init: {'theme':'base','themeVariables':{'fontFamily':'Comic Sans MS, cursive','fontSize':'13px'}}}%%
flowchart TD
    need["Need the period for date D"] --> cov{"A period covers D?"}
    cov -->|"Yes"| use["Use it"]
    cov -->|"No"| dir{"Is D after the<br/>latest period?"}

    dir -->|"Yes"| fwd{"How far ahead?"}
    fwd -->|"Next period only"| mk["Create it:<br/>copy split, carry limits,<br/>compute carried_in from rollover"]
    fwd -->|"Beyond the next one<br/>(user tapping forward)"| cap["Refuse · cap at +1 period (C-15)"]
    fwd -->|"Beyond, but a real<br/>transaction needs it"| chain["Create the chain, but<br/>carry limits only into the first"]

    dir -->|"No, D precedes the first period"| back["Create backwards to cover D<br/>with no limits (C-08)"]

    mk --> use
    chain --> use
    back --> use

    sal["Salary date changed"] --> stretch["In ONE transaction:<br/>stretch the open period,<br/>start the next on the new date,<br/>never re-date closed periods (C-09)"]
    stretch --> assert{"Overlap check<br/>passes?"}
    assert -->|"No"| roll["Roll back, report"]
    assert -->|"Yes"| commit["Commit"]

    style cap fill:#FFCCBC,stroke:#D84315
    style roll fill:#FFCCBC,stroke:#D84315
    style commit fill:#C8E6C9,stroke:#388E3C
```

**Amended by P7 (2026-11-02, owner's decision):** materialising a period never copies limits — "carry limits" above no longer happens. An upcoming period starts empty; the user copies the plan with "Set budget from last month", or, if the period is still empty when it begins, it takes the latest earlier plan once (`PeriodService.startPlan`). `carried_in_minor` is then computed by the rollover rules, and only across adjacent periods.

The salary-date planner chooses the next occurrence **after the original open period ends**, so a salary day still ahead this month cannot shorten that period. This preserves every authoritative transaction membership and leaves closed periods unchanged.

### D7. Data model (v2)

```mermaid
%%{init: {'theme':'base','themeVariables':{'fontFamily':'Comic Sans MS, cursive','fontSize':'13px'}}}%%
erDiagram
    PROFILE ||--o{ CATEGORY : owns
    PROFILE ||--o{ ACCOUNT : owns
    PROFILE ||--o{ BUDGET_PERIOD : owns
    BUDGET_PERIOD ||--o{ BUDGET_LIMIT : scopes
    CATEGORY ||--o{ BUDGET_LIMIT : "RESTRICT"
    CATEGORY ||--o{ TXN : classifies
    ACCOUNT ||--o{ TXN : "signs balance"
    ACCOUNT ||--o{ BALANCE_ANCHOR : "observed at"
    BUDGET_PERIOD ||--o{ TXN : "authoritative membership"
    TXN ||--o| TXN : "transfer peer"
    PROFILE ||--o{ HABIT_LOG : "one per local date"
    PROFILE ||--|| STREAK : "derived cache"

    CATEGORY {
        string id PK
        string template_key
        string kind "expense or income"
        string name
        string name_normalized "unique per kind when active"
        string icon_key "tabler:xxx"
        string default_bucket "NEEDS WANTS FUTURE DEBT EXCLUDED"
        int flexibility "1-5 default"
        bool is_pinned "max 4 per kind"
        bool is_archived
        bool is_system
        int sort_order
        string deleted_at
        int version
    }
    BUDGET_LIMIT {
        string id PK
        string budget_period_id FK
        string category_id FK
        long limit_minor
        long carried_in_minor
        int flexibility_override "period scoped A2"
        string rollover "none carry carry_capped"
        long rollover_cap_minor
        int version
    }
    ACCOUNT {
        string id PK
        string name
        string icon_key
        string type "cash bank wallet card"
        bool include_in_spendable
        bool is_archived
        int version
    }
    BALANCE_ANCHOR {
        string id PK
        string account_id FK
        long amount_minor
        string observed_at
        string observed_on_local
        string source "opening manual"
        bool is_opening
        long estimated_at_time_minor
        long gap_minor
        string adjustment_txn_id
    }
    TXN {
        string id PK
        string direction "out or in"
        long amount_minor
        string category_id FK
        string account_id FK "nullable C-28"
        string budget_period_id FK "authoritative"
        string bucket "frozen at write time"
        string why "wants only"
        string merchant
        string note
        string occurred_at
        string occurred_on_local
        bool is_excluded "transfers"
        string transfer_peer_txn_id
        string source "manual recurring import"
        string deleted_at
        int version
    }
    HABIT_LOG {
        string id PK
        string local_date "unique"
        bool logged
        bool freeze_used
        int txn_count
    }
    STREAK {
        string id PK
        int current
        int longest
        int freezes_left "2 per month"
        string last_active_date
        string last_evaluated_date
    }
```

`BUDGET_PERIOD` and `PROFILE` keep the v1 columns, unchanged.

---

## Part E — Fixing the crooked UI

You said the UI came out crooked last time. That is the predictable result of asking a model to translate 400 KB of inline CSS into Compose screen by screen: each screen invents its own spacing, so nothing lines up across screens.

The fix is to make the design a **data file**, not a reading exercise.

### E1. Extract tokens once, mechanically

The comp uses a small, closed set of values. Extracted from the stylesheet:

| Token | Value | Used for |
|---|---|---|
| `bg` | `#0E0E10` | screen background |
| `bgDeep` | `#08080A` | behind sheets |
| `surface` | `#17181A` | cards, tiles, inputs |
| `surfaceRaised` | `#22242A` | selected tab background |
| `ink` | `#F2F2F3` | primary text, and the "on" fill |
| `inkOnFill` | `#0E0E10` | text on a light fill |
| `muted` | `#8E9099` | secondary text |
| `mutedDim` | `#6E7076` | tertiary text, disabled |
| `mutedBright` | `#A8AAB0` | labels |
| `hairline` | `rgba(255,255,255,.09)` | the standard 0.5px border |
| `divider` | `rgba(255,255,255,.06)` | row separators |
| `overlay` | `rgba(4,4,6,.66)` | sheet scrim |

Radii: `9, 10, 11, 12, 13, 14, 16, 22, 40, 99` — with **10** and **99** (pill) dominant.
Type scale: `9.5, 10, 10.5, 11, 11.5, 12, 12.5, 13, 13.5, 14, 15, 16, 17, 18, 19, 20, 22, 24, 26, 36, 38, 42, 52` px.
Borders are **0.5 px**, which on Android must be `Dp` hairlines, not `1.dp` — getting this wrong alone makes every card look heavier than the comp.

**Rule for the build:** Prompt 1 generates `PennyTheme` from this table, as the single source of these values. No screen may contain a literal colour, radius, or font size. A lint rule (detekt custom rule or a simple CI grep) fails the build on `Color(0x`, `.dp` radii outside the token set, or `fontSize =` literals in `:feature:*`.

### E2. Verify with screenshots, not with prose

Add Roborazzi (or Paparazzi) in Prompt 1. Every screen state gets a recorded screenshot. The pixel-reviewer subagent compares a rendered screen against the comp screenshot and reports **numeric** differences ("the card's top padding is 9 dp; the comp uses 12 px ≈ 12 dp"), not impressions. A screen is not accepted until the reviewer runs out of findings.

### E3. Render the comp to reference images first

Prompt 1's first act is to open `Penny_Pulse.html` at 460 × 940 and capture one PNG per screen and per sheet into `design/reference/`. Those PNGs — not the HTML — are what every later prompt compares against. Reading HTML tells a model what exists; a picture tells it what it should look like.

---

## Part F — Technology and layout

Unchanged from v1 except where Part A applies. Summary:

- **UI** Compose + Material 3 restyled by `PennyTheme`; **Nav** Navigation Compose; **DI** Hilt; **async** Coroutines/Flow.
- **DB** Room with `exportSchema = true`, committed schema JSON, a migration test per version.
- **Prefs** DataStore. **Background** WorkManager. **Backup** Drive REST `drive.appdata` + AES-GCM.
- **Charts (Phase 2)** Vico for line/bar, a Compose pie/donut library for buckets, custom `Canvas` for the daily grid and the pace bars. Verify each library's maintenance status and licence before adding it.
- **Icons** curated ~800 Tabler subset as a parsed asset; keys stored as `tabler:name`; unknown key falls back to `tabler:dots`.
- **Quality** ktlint, detekt, JUnit/Kotest, Turbine, Room migration tests, Compose UI tests, Roborazzi screenshots.

Repository layout (monorepo, one repo):

```
penny-pulse/
├── android/
│   ├── app/
│   ├── core/{domain,database,data,backup,ui}/
│   ├── feature/{onboarding,categories,settings,accounts,budget,add,records,home}/
│   └── gradle/libs.versions.toml
├── docs/{architecture.md,specs.md,progress.md,prompt.md,adr/}
├── design/{Penny_Pulse.html,reference/*.png,tokens.md}
├── .github/workflows/
└── CLAUDE.md
```

---

## Part F′ — Porting the deployed Postgres schema to Room

The Room schema is **the deployed schema, translated** — not a new design. This section is the translation rulebook.

### F′1. Do it mechanically, then review

Hand-typing 20 tables from a 679 KB dump is where transcription errors come from. Prompt 1 should:

1. Extract the Phase 1 subset of `CREATE TABLE`, `CREATE INDEX` and `COPY` statements from the dump into `docs/migrations/deployed/` — one file per table, so the source is in the repo and diffable.
2. Generate the Room entities from those files with a script, not by reading and retyping.
3. Run `schema-auditor` over the result, column by column, against the dump.
4. Commit the extracted SQL alongside the entities. Every later session then has the authority locally and never needs the 679 KB file in its context.

### F′2. What translates directly

Table names, column names, nullability, defaults, column order, partial unique indexes (SQLite supports `CREATE UNIQUE INDEX … WHERE`), ordinary indexes, and **almost every `CHECK` constraint** — SQLite supports `CHECK`, including the multi-column ones like `txn_bucket_matches_direction` and `txn_transfer_role_required`. Room will not generate these from annotations, so they go into the migration's raw `CREATE TABLE` statement, and a DAO-level test proves each one fires.

### F′3. What cannot translate, and where it goes instead

| Postgres | SQLite reality | Where the rule moves |
|---|---|---|
| `uuid` type | No native type | `TEXT`, client-generated. Keep the canonical hyphenated form so exports round-trip |
| `timestamptz` | No native type | `TEXT` in ISO-8601 UTC (`2026-08-11T13:45:02Z`). Sortable as text. `date` columns stay `yyyy-MM-dd` |
| `jsonb` (`metadata` on most tables) | No native type | `TEXT` holding JSON. Keep the column — Phase 2 features write to it |
| `text[]` (`icon_asset.keywords`) | No array type | `TEXT` with a delimiter, or a child table. Prefer a child `icon_asset_keyword` table so search can use an index |
| `EXCLUDE USING gist` (period no-overlap), `DEFERRABLE` | No equivalent at all | `PeriodPlanner` asserts no overlap inside the same transaction before commit (C-09), plus a DAO test that tries to insert an overlap |
| 39 triggers, 9 `plpgsql` functions | SQLite triggers exist but are not `plpgsql` | Three groups: `touch_updated_at` → a Room/repository helper; cross-table guards such as `budget_limit_category_is_budgetable` → domain validators **plus** a DAO-level test (A5); anything computing a derived value → a domain function. Do not write SQLite triggers; they are invisible to the domain tests |
| 140 RLS policies | Single user on a device | Dropped. There is one user, and the device is the boundary. Keep `user_id` columns so a future sync and the export format stay compatible |
| `gen_random_uuid()` defaults | None | The client generates every id (needed for idempotency, C-30) |
| `now()` defaults | SQLite has `CURRENT_TIMESTAMP` but in the wrong format | Set from the injected `Clock` in the repository layer, so tests control it |
| `character(3)`, `character(4)` | No fixed-width type | `TEXT` with a length `CHECK` |
| `numeric(18,8)` (`txn.fx_rate`) | Only `REAL` | `TEXT` holding the decimal string. Never `REAL` for anything money-adjacent |
| `smallint` / `bigint` | One `INTEGER` type | `Int` / `Long` in Kotlin; the `CHECK` constraints still enforce the ranges |

### F′4. The three deliberate divergences

Everything else is a faithful port. These three are not, and each has a reason:

1. **No `user_id` filtering in queries.** The column is kept for compatibility, written with a single local constant, and never used as a predicate. One user per device.
2. **No `auth.users` foreign keys.** They reference a Supabase-internal schema that does not exist here. The references are dropped; the columns remain.
3. **`household_id` columns are kept but unconstrained.** The Phase 6 foreign keys become a metadata-only migration later, exactly as migration `0007` does it.

### F′5. The test that proves the port

One test loads the extracted `COPY` seed data for `category_template`, `icon_pack`, `icon_asset`, `colour_swatch`, `currency` and `analysis_block` into the Room database and asserts the row counts match the dump: **30, 2, 63, 12, 1, 6**. If a seed is lost in translation, this fails on day one rather than at onboarding.

---

## Part G — Phase 2 readiness

Every Phase 2 feature in the migrations was checked against the Phase 1 design. Tables marked **create now** are created empty in Prompt 1, because adding them later is a migration and creating them now is free.

| Phase 2 feature | Tables | Phase 1 obligation |
|---|---|---|
| Balance truth, capture rate | `balance_anchor` | **Create now.** Opening balance writes an anchor (FR-74). Balance is derived (A1) |
| Recurring | `recurring`, `merchant_rule` | Create now, empty. `txn.source` must already accept `'recurring'`; streak must already ignore it (A6) |
| Notifications | `notification_log`, `push_subscription` | **Create `notification_log` now** with its unique index (A8). Settings already stores `notify_time` and `intention` |
| Analysis | reads existing tables | Keep `occurred_on_local`, `budget_period_id` and `bucket` accurate from day one; they are the only inputs |
| AI chat, NL entry | `chat_message`, `llm_usage_day` | Not created. The seam is a single outbound interface in `:core:domain`, with no implementation |
| SMS/email capture | `raw_signal`, `ingest_source`, `pending_txn` | Not created. Note the privacy stance: `raw_signal` stores **a hash only**, never the message body |
| Goals, sinking funds | `goal` | Not created. But FR-87 says envelope balances are **subtracted from safe-to-spend** — so `SafeToSpend` takes a `committedMinor` parameter now, fixed at 0, rather than growing one later |
| Households, cohort | `household`, `cohort` | Not created. Every Phase 1 table carries a nullable `household_id` column so the Phase 6 FK is metadata-only |
| Credit cards | `account.type` | **Add `type` and `include_in_spendable` to `account` now** (ARD N1, N6, N7). A card is a liability; its bill payment is an excluded transfer |
| Sub-categories (one level) | `category.parent_id` | Add the nullable column now; ignore it in Phase 1 |
| Multi-currency | `currency` | Out of scope permanently in v1. `currency_code` is pinned per period so a later switch cannot rewrite history |

**The forward-compatibility test:** a single test fixture inserts one row into every Phase 2 table created in Phase 1 and asserts the Phase 1 queries still return correct results. It costs an hour and catches the class of break described in A1.

---

## Part H — Open decisions

Closed by this audit: **D-1** (rollover: store three modes, expose two — A4), **D-2** (merge sums limits — C-18), **D-5** (account optional — C-28), **D-6** (auto-create with a +1 cap — C-15), **D-7** (freezes: 2/month, automatic — A6), **D-8** (accounts use the same `icon_asset` catalog as categories — A10), **D-14** ("Recharge" is not a missing template — A14).

Still yours to decide:

| ID | Decision | Recommendation |
|---|---|---|
| D-3 | Daily reminder in Phase 1 or 2? | **Phase 1.** It needs no server, the fields already exist, and the streak engine depends on it |
| D-4 | Editable fields on a transaction | **All of them** — account, bucket, why, merchant, note, date, amount, category |
| ~~D-8~~ | ~~Account icon picker~~ | Closed by A10 — one `icon_asset` catalog serves both |
| D-9 | SQLCipher in v1? | **No.** Rely on Android's device encryption; revisit before launch |
| D-10 | Backup key: Keystore or passphrase? | **Passphrase**, with an explicit warning and a recovery phrase |
| D-11 | `minSdk` | Needs your device list. Suggest API 26 unless you have a reason to go lower |
| D-12 | Analysis tab in Phase 1 | Keep the comp's locked placeholder; it sets expectations and costs one screen |
| **D-13** (new) | Credit-card accounts in Phase 1? | **No** — but ship the `account.type` column now (Part G) |
| ~~D-14~~ | ~~Is "Recharge" a missing template?~~ | Closed by A14 — it is a keyword on `tabler:mobile`; the template is `mobile_internet` |
| **D-15** (new) | `category.colour` is `NOT NULL` and `colour_swatch` seeds 12 colours. You chose monochrome for v1. Store the colour and not render it, or render it? | Store it, do not render it. Reversible later with no migration |
| **D-16** (new) | Capture `txn.instrument` (cash, UPI, card…) on the + page in Phase 1? | Yes. One extra chip row, and it cannot be backfilled |
| **D-17** (new) | Expose `profile.quiet_hours_*` in Settings in Phase 1? | Yes, alongside the reminder time — the fields exist and the nudge must respect them |

## Voice capture (P14, step 8)
- `:core:domain` holds the pure parts: the `SpeechInput` port, `EngineChooser`, the model manifest, `TranscriptFilter`. `:core:voice` holds the Android adapters (Whisper by sherpa-onnx, Android's on-device recogniser) and the model holder. Feature modules see only the port.
- **One ONNX Runtime in the app:** the one inside the sherpa-onnx AAR (`android/third_party/`). Anyone adding another on-device model runtime (for example the local understanding model) must reuse it, not ship a second one.
- Speech stays on the phone and audio is never written to disk (S8-C2). Only `createOnDeviceSpeechRecognizer` may be used; `tools/check_no_cloud_stt.sh` and a Konsist rule enforce it.
- The voice model and the local understanding model are never both loaded: the app wiring calls `VoiceHost.release()` before the understanding model loads.

**ADR-17: Debt categories carry a schedule; debt limits are derived (P18, 2 Dec 2026).** A category is Need, Want or Debt in the create form (Future stays a valid bucket in data and is kept when an existing Future category is edited). A Debt category carries one `debt_detail` row (Room 9, one row per category, soft delete, no foreign key like the other tables added after the port): an EMI (amount, last month, optional payment day), money borrowed from someone (amount owed, optional person and date) or any other one-time debt (amount and date). The amount still owed is computed (the total less what was logged to the category since the debt was entered), never stored. Debt flexibility is always 1 and never shown: the migration sets it on every Debt category and on every limit of one, closed periods included, and `DebtTypeRules.flexibilityFor` is the one place that enforces it afterwards.
- **A limit is derived if, and only if, its category has a live `debt_detail` row.** There is no marker (a copied plan resets a limit's metadata, and SQL would need JSON parsing). `DebtLimitSync` writes those limits for every open period (today's and later ones) when a period is opened or created, when the salary date changes, and whenever a schedule is saved or removed; closed periods never change. `copyPlan`, `startPlan` and "Set budget from last month" ignore such categories, so "empty period" means "no hand-set limits". Hand-set limits on a Debt category without a schedule are kept until a schedule exists, then overwritten.
- **EMI limit** = the amount times the due dates inside the period (payment day clamped to the month length; with no payment day, one per period on its first day). **Borrowed or one-time limit** = what was still owed at the start of the period, in the period holding the due date, so a payment made inside the period does not shrink the limit it is compared with. After the last EMI, or when nothing is owed, there is no limit and the row reads Finished; nothing is archived or deleted automatically, and Archive is offered at any time (it stops derived limits from the current period on).
- **Pure domain** (`app.pennypulse.domain.debt`, injected `Clock`): `DebtSchedule`, `DebtValidator` (the one validator for the form, onboarding and chat), `DebtTypeRules`, `DebtRows` (the Budget page's Debt section), `DebtDraft`. "EMIs left" counts this month's EMI until it is logged, plus every later one; `LimitMath.figures` takes an optional due amount so a Debt row reads Paid, Part paid or Due against what is due in the period, while every other committed row stays "anything spent is paid".
- **Type changes:** becoming Debt needs its details; leaving Debt needs a flexibility, soft-deletes the schedule and removes its limits from the current period on. A category with a live schedule cannot be merged (archive it instead) and its hard delete removes the schedule row.
- **Writes:** all go through the existing `create_category` / `rename_category` actions (`NewCategory.debt`, `CategoryEdit.debt`); no new action name, so `docs/formats/action-names.txt` is unchanged. Backup `PPB1` is unchanged; schema 9 adds `debt_detail` to the backed-up tables and `docs/formats/backup.md` says so. Strings are English only, like the rest of the app (there are no translation files yet).
