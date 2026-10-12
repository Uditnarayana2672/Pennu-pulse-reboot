# Penny Pulse — Build Prompts

Five Claude Code sessions build Phase 1. Each one references `design/Penny_Pulse.html` and `design/reference/*.png` for appearance, `docs/specs.md` for behaviour, `docs/architecture.md` for structure, and updates `docs/progress.md` at the end.

Run Claude Code **locally in your Mac terminal**, inside the repo, so it can run `./gradlew`. Keep Android Studio open on the same folder for device runs.

---

# Part 1 — Set this up before Prompt 1

This part is why the UI came out crooked last time. A one-shot prompt per page gives a model no way to check its own work; these five pieces give it one.

## 1.1 `CLAUDE.md` at the repo root

Claude Code reads this automatically in every session, so the non-negotiables never depend on you remembering to restate them.

```markdown
# Penny Pulse — working rules

## Read first, every session
- docs/progress.md — what is actually built
- docs/specs.md — what to build (requirement IDs S-xx-n)
- docs/architecture.md — how it is structured (ADR-01..08, edge cases C-01..C-31)
- design/reference/*.png — what it must look like

## Never break these
1. :core:domain is pure Kotlin. No android.*, no androidx.*, no Room, no Compose imports.
2. Money is Long minor units. The token "Double" or "Float" must not appear in money code.
3. Account balance is DERIVED (opening anchor + signed txns). Never a stored, mutated column. (ADR-01)
4. The limit sheet writes budget_limit.flexibility_override, never category.flexibility. (ADR-02)
5. Time comes from an injected Clock and ZoneId. Never LocalDate.now() or System.currentTimeMillis() in domain or UI.
6. Any write touching more than one row runs in a single Room transaction.
7. No literal colour, radius or font size in :feature:* — only PennyTheme tokens.
8. Room: exportSchema = true, schema JSON committed, a migration test for every version bump.
   Never edit a migration that has shipped.
9. Soft delete (deleted_at) everywhere except the explicit "delete all data".
10. The comp (Penny_Pulse.html) is authoritative for APPEARANCE ONLY. Its behavioural bugs are
    listed in specs.md §12 — do not reproduce them.

## When the sources disagree
migrations 0001-0010 > architecture.md Part A > specs.md > spec.txt / API docx > the comp.

## Stop and ask, do not decide alone
- Any change to a shipped Room schema
- Anything that would break an ADR
- Any requirement in specs.md that is ambiguous or contradicts the comp
- Any new third-party dependency

## Definition of done for a milestone
- Every listed S-id has a passing test or a recorded screenshot
- Every listed C-id has a named passing test
- ./gradlew ktlintCheck detekt test passes
- Screenshot tests pass against design/reference
- docs/progress.md updated, including the session log
```

## 1.2 Four subagents in `.claude/agents/`

Your instinct is right: subagents are the correct tool here, for one specific reason. Your source material is large — a 4.6 MB comp, ten migrations, several spec documents. If the main session reads all of it, its context fills with HTML before it writes a line of Kotlin. A subagent reads the big file in **its own** context and returns a one-page answer. That is the whole trick: **subagents are a context firewall, not extra brainpower.**

Create these four files. Each is markdown with YAML frontmatter.

**`.claude/agents/comp-reader.md`** — reads the design comp so the main session never has to.
```markdown
---
name: comp-reader
description: Extracts exact layout, copy and interaction details for ONE screen from design/Penny_Pulse.html. Use before implementing any screen.
tools: Read, Grep, Glob
---
You answer questions about the Penny Pulse design comp. The comp is a bundled HTML file;
the readable parts are the template markup and the DCLogic class near the end.

Given a screen name, return ONLY:
1. The exact visible copy, verbatim, including empty states and error messages.
2. The element order, top to bottom, with nesting.
3. Every colour, font size, padding, gap and radius used, as literal values.
4. The conditional flags that show or hide each element (isXxx, showXxx).
5. Each interactive element and the handler it calls.

Quote the source. Never summarise with "similar to the other screens". Never suggest
implementation. If something is absent from the comp, say so explicitly rather than inventing it.
Keep the reply under 2 pages.
```

**`.claude/agents/schema-auditor.md`** — guards the database.
```markdown
---
name: schema-auditor
description: Checks a proposed Room entity, DAO or query against the SQL migrations and the architecture ADRs. Use before writing or changing any database code.
tools: Read, Grep, Glob
---
You are the guardian of data correctness. The authority is the DEPLOYED schema in
docs/migrations/deployed/*.sql (extracted from the Supabase cluster dump), then
docs/migrations/*.sql, then docs/architecture.md Parts A, A' and G.
The Room schema is a PORT of the deployed schema — same table and column names. Treat any
rename, omission or invented column as a defect unless architecture.md Part F' permits it.

Report, as a list:
- Columns the deployed schema has that the proposal omits, or renames
- CHECK constraints the deployed schema enforces that the proposal drops (SQLite supports CHECK —
  it is not an excuse), and any constraint SQLite genuinely cannot express, with where it moves to
- Any violation of ADR-01 (derived balance, account has NO balance column),
  ADR-02 (flexibility_override), ADR-03 (RESTRICT), ADR-05 (five buckets),
  ADR-07 (authoritative period), ADR-09 (direction='transfer' + transfer_role),
  ADR-10 (icon_pack/icon_asset ported as-is), ADR-11 (merge is a tombstone)
- Missing indexes for the queries in question
- Anything that would make a Phase 2 table in Part G impossible to populate later

Be specific: name the column, the file and the line. Approve explicitly when nothing is wrong.
```

**`.claude/agents/pixel-reviewer.md`** — the fix for the crooked UI.
```markdown
---
name: pixel-reviewer
description: Compares an implemented Compose screen against its reference screenshot and reports numeric differences. Use after implementing each screen, and loop until it reports none.
tools: Read, Grep, Glob, Bash
---
You compare a rendered screen against design/reference/<screen>.png.

Report ONLY numeric, checkable differences, each as:
  element · property · comp value · implemented value · fix

Check in this order: outer padding; spacing between sections; each card's internal padding;
corner radii; font size and weight per text element; text colour token; border width
(the comp uses 0.5px hairlines, not 1dp); icon size; row height; divider colour and inset.

Flag any hardcoded value that should be a PennyTheme token.
Never say "looks close" or "generally matches". If you find nothing, say "no differences found"
and stop. Order findings by visual impact.
```

**`.claude/agents/test-author.md`** — writes tests without a stake in the implementation.
```markdown
---
name: test-author
description: Writes tests for completed code from the spec, not from the implementation. Use at the end of every milestone.
tools: Read, Write, Edit, Bash, Grep, Glob
---
You write tests from docs/specs.md and docs/architecture.md Part C. Read the requirement first
and the implementation second — and when they disagree, the requirement wins and you report it
rather than writing a test that enshrines the bug.

Every test name states the behaviour: `savingATransactionDatedOutsideAnyPeriod_materialisesThatPeriod`.
Cover the boundary, not just the happy path: zero, negative, maximum, empty, one, many,
midnight, month end, archived, deleted.
Use a fixed Clock. Never use real time. Never assert on a floating-point money value.
Report any requirement you could not test and why.
```

## 1.3 A `/pixel` slash command in `.claude/commands/pixel.md`

```markdown
Review the screen named $1 against design/reference/$1.png.

1. Run the screenshot test for $1 and read the diff output.
2. Launch the pixel-reviewer subagent for $1.
3. Apply every finding.
4. Repeat from step 1 until pixel-reviewer reports no differences, or you have looped 3 times.
5. Record the result in docs/progress.md.
```

Then fixing a screen is `/pixel budget`.

## 1.4 A hook that enforces the domain boundary

In `.claude/settings.json`, run a check after every edit so a violation is caught in seconds rather than at review:

```json
{
  "hooks": {
    "PostToolUse": [{
      "matcher": "Edit|Write",
      "hooks": [{
        "type": "command",
        "command": "grep -rlE '^import (android|androidx)' android/core/domain/src 2>/dev/null && echo 'BOUNDARY VIOLATION: :core:domain must not import Android' && exit 2 || exit 0"
      }]
    }]
  }
}
```

## 1.5 Session hygiene

- **Plan mode first.** Start each prompt in plan mode (shift-tab twice) so you see the plan before any file is written. This is where you catch a misreading, when it costs nothing.
- **`/clear` between prompts.** Never carry P2's context into P3. `progress.md` is the handover, not the transcript.
- **One prompt, one branch, one PR.** `git checkout -b p3-settings-accounts`. If a session goes wrong, throw away the branch instead of untangling it.
- **Commit at each green milestone inside a session**, not only at the end.
- **Run the app yourself after every session.** Subagents cannot tell you that a tap target feels wrong.

---

# Part 2 — The five prompts

Paste one per session, into a fresh context.

---

## Prompt 1 — Foundation

```
Read docs/architecture.md, docs/specs.md and docs/progress.md in full before doing anything.
Work in plan mode first and show me the plan.

GOAL: a running, empty app with the complete data layer, the design system and CI.
No feature screens. This session is the foundation every later session depends on, so
correctness here matters more than speed.

PHASE 0 — research (read-only, parallel subagents, then STOP and show me your findings)
Launch these in parallel:
  - comp-reader: extract the full design-token set from design/Penny_Pulse.html —
    every colour, font size, radius, spacing value, border width and font family actually used.
  - schema-auditor: work from the DEPLOYED cluster dump (db_cluster-25-08-2026.backup, 64 tables),
    not the migration files. Extract every CREATE TABLE, CREATE INDEX and COPY statement for the
    Phase 1 tables plus the Phase 2 tables named in architecture.md Part G, and write them to
    docs/migrations/deployed/<table>.sql — one file per table, so the authority lives in the repo
    and no later session needs the 679 KB dump in its context.
  - a general agent: report the current stable, mutually compatible versions of
    Kotlin, AGP, Compose BOM, KSP, Hilt, Room, DataStore, WorkManager and Roborazzi.
Then stop. I will approve before you write code.

PHASE 1 — reference screenshots
Render design/Penny_Pulse.html at 460x940 and capture one PNG per screen and per bottom sheet
into design/reference/. Name them: home.png, add.png, records.png, budget.png, categories.png,
accounts.png, settings.png, onboarding-1..3.png, sheet-limit.png, sheet-category.png,
sheet-txn.png, sheet-account.png, sheet-merge.png, sheet-notif.png, sheet-msd.png, sheet-del.png.
These images, not the HTML, are what every later session compares against.

PHASE 2 — project skeleton
Create the Gradle modules exactly as architecture.md D2 specifies, with a version catalog.
Add Hilt, the navigation host, ktlint, detekt and the :core:domain boundary test.

PHASE 3 — design system (:core:ui)
Build PennyTheme from the extracted tokens: colours, type scale, radii, spacing, the 0.5px
hairline, and the green-to-red ramp with its contrast-aware ink colour (the comp's rampAt and
rampInk functions). Add the shared components: pill chip, tag, progress bar with pace marker,
bottom sheet scaffold, row divider, icon tile. Write a Compose preview and a screenshot test
for each component.

PHASE 4 — data layer (:core:database) — this is a PORT, not a new design
Follow architecture.md Part F' exactly. The Room schema mirrors the deployed Postgres schema:
same table names, same column names, same semantics.

Generate the Room entities from docs/migrations/deployed/*.sql with a script. Do not read the SQL
and retype it — that is where transcription errors come from.

Port every Phase 1 table in full, including the columns I listed in architecture.md A13:
txn.instrument, txn.created_on_local, txn.entry_method/entry_duration_ms/edited_before_save,
txn.is_refund/refunds_txn_id, txn.transfer_role, category.colour/parent_id/merged_into_category_id,
account's six types plus its credit-card columns, profile.quiet_hours_*, and
profile.onboarding_first_completed_at. Keep metadata jsonb columns as TEXT.
Plus the Phase 2 tables in Part G, empty: balance_anchor, notification_log (with its
unique-per-day index), recurring, merchant_rule.

Translate the CHECK constraints into the raw CREATE TABLE statements — SQLite supports them and
they are the deployed schema's real guarantees. Apply the F'3 table for everything SQLite cannot
express. Keep user_id columns, drop the auth.users foreign keys and all 140 RLS policies (F'4).

Seed from the dump's COPY data, and assert the row counts in a test (F'5):
category_template 30, icon_pack 2, icon_asset 63, colour_swatch 12, currency 1, analysis_block 6.

exportSchema = true; commit the schema JSON; write a migration test harness.
Run schema-auditor over the result column by column against the dump, and fix everything.

PHASE 5 — domain rules (:core:domain), the heart of this session
Write these as pure functions with an injected Clock, each with thorough tests:
  Money, Bucket (five values), PeriodPlanner, BucketAllocator, PaceCalculator,
  SafeToSpend (taking a committedMinor parameter, fixed at 0 — see Part G, goals),
  Forecast, StreakCalculator (2 automatic freezes per month), ExpressionEvaluator,
  CategoryValidator, MoneyFormatter (en-IN).
Golden tests must reproduce the comp's seed scenario exactly: period 2026-07-28 to 2026-08-27,
income 2625000 minor, 50/30/20/0, the ten seeded limits and the T1 transaction list in the comp's
logic. Assert safe-to-spend, pace, forecast and the status of every category on 2026-08-11.
Cover these edge cases now: C-01, C-02, C-03, C-04, C-05, C-06, C-09, C-10, C-11, C-12,
C-13, C-14, C-15, C-16.

PHASE 6 — CI and handover
GitHub Actions: ktlintCheck, detekt, test, the migration test, screenshot tests, assembleDebug.
Write CLAUDE.md (Part 1.1 of prompt.md), the four subagents and the /pixel command.
Then update docs/progress.md: §1 status, §3 for every C-id you covered, §4 ADR row,
§5 build environment, §7 session log.

DONE WHEN: the app launches on my phone showing an empty shell, ./gradlew check is green,
every domain golden test passes, and progress.md is updated.
```

---

## Prompt 2 — Onboarding, app lock, Categories

```
Read docs/progress.md, then docs/specs.md §2 and §3, and docs/architecture.md Parts A, C, D3, E.
Plan mode first.

GOAL: a new install reaches a real budget and can fully manage categories.
Requirements: S-ON-1..10, S-CA-1..13. Edge cases: C-16..C-23.

PHASE 0 — research (parallel, read-only, then stop for my approval)
  - comp-reader on the onboarding screens (steps 1-3) and the categories screen + category sheet
    + merge sheet + category-picker sheet.
  - schema-auditor on the category and profile writes you are about to make.
  - a general agent: survey :core:ui and :core:domain for what already exists, so you reuse the
    components and rules from Prompt 1 rather than writing new ones.

PHASE 1 — icon catalog
Build the curated ~800-icon Tabler subset as a single parsed asset with themed groups and search
keywords. Keys are "tabler:<name>"; unknown keys fall back to "tabler:dots". Lazy-inflate and
cache; the picker grid must stay smooth. Add the searchable picker to :core:ui.

PHASE 2 — onboarding (:feature:onboarding)
The welcome screen (Start fresh / Restore — wire Restore to a stub that says "available after
Prompt 3"), then steps 1-3, then the handoff to the + page (stub it for now; Prompt 4 builds it).
Nothing is written until "Create my budget", and that write is one transaction (S-ON-5).
The replay guard in S-ON-9 is part of this session even though Settings is not.

PHASE 3 — app lock
PIN and biometric, enforced on cold start and on foreground return after a timeout, with the
recents-preview option. These screens are not in the comp: design them from PennyTheme tokens in
the comp's visual language, and show me a screenshot before you build the rest of the flow.

PHASE 4 — categories (:feature:categories)
List, create, edit, archive/restore, merge, hard delete, with every validation state in S-CA-6.
Merge must SUM limits in the same period (C-18) and must leave closed periods untouched (C-19).
Hard delete is blocked when any limit exists in any period (S-CA-10).

PHASE 5 — verification
Run /pixel for onboarding-1, onboarding-2, onboarding-3, categories, sheet-category, sheet-merge.
Loop until pixel-reviewer finds nothing.
Launch test-author for everything in this session.

PHASE 6 — update docs/progress.md: §1, §2 coverage, §3 for C-16..C-23, §6 for anything the specs
got wrong, §7 session log.

DONE WHEN: I can install a fresh build, complete onboarding, see my seeded categories, create,
edit, merge and archive categories, and lock the app. All tests green.
```

---

## Prompt 3 — Settings, Accounts, Drive backup

```
Read docs/progress.md, then docs/specs.md §4, §5 and §10, and docs/architecture.md A1, D5, Part G.
Plan mode first.

GOAL: the user owns their data — profile, accounts, export, backup, restore, delete.
Requirements: S-SE-1..10, S-AC-1..9, S-BK-1..8. Edge cases: C-09, C-27, C-28, C-31.

PHASE 0 — research (parallel, read-only, then stop)
## Prompt 3 — Settings, Accounts, Drive backup

```
Read docs/progress.md, then docs/specs.md §4, §5 and §10, and docs/architecture.md A1, D5, Part G.
Plan mode first.

GOAL: the user owns their data — profile, accounts, export, backup, restore, delete.
Requirements: S-SE-1..10, S-AC-1..9, S-BK-1..8. Edge cases: C-09, C-27, C-28, C-31.

PHASE 0 — research (parallel, read-only, then stop)
  - comp-reader on the settings screen, accounts screen, account form sheet, salary-date sheet
    and delete-everything sheet.
  - schema-auditor specifically on ADR-01: confirm my balance_anchor design can produce the
    Phase 2 capture-rate figure, and tell me if anything in it would make that impossible.
  - a general agent: the current recommended Google Sign-In / authorization API for Android and
    the Drive appDataFolder REST flow, including which OAuth scopes trigger Google verification.

PHASE 1 — accounts (:feature:accounts)
List, create, edit, archive, with the delete guard. Creating an account writes ONE opening
balance_anchor — never an income transaction (S-AC-3). Correcting a balance writes a NEW anchor;
anchors are immutable (S-AC-4).
Implement derivedBalance(account) = latest anchor + signed txns since, as a domain function with
its own tests. There is no stored balance column anywhere. (ADR-01)

PHASE 2 — settings (:feature:settings)
Profile, the salary-date change (one transaction, stretch-and-create, overlap asserted before
commit — C-09), theme, shortcuts, replay onboarding, export JSON and CSV, delete all data with
type-to-confirm, and the app-lock controls.

PHASE 3 — Drive backup (:core:backup)
Exactly the sequence in architecture.md D5: quiesce and WAL-checkpoint, copy, manifest, AES-GCM
encrypt with a passphrase-derived key, upload under a temp name, verify, rename, prune.
Daily WorkManager job plus "Back up now". Restore with the schema-version refusal (C-31) and the
different-device warning. Disable Android Auto Backup for these files.
Wire the Restore path from Prompt 2's welcome screen.

PHASE 4 — verification
/pixel for settings, accounts, sheet-account, sheet-msd, sheet-del.
test-author for this session, including a backup round-trip test and a corrupted-snapshot test.

PHASE 5 — update docs/progress.md, and record the debug and release SHA-1 fingerprints in §5
(Google sign-in will fail on release builds without them).

DONE WHEN: I can add accounts and see correct derived balances, change my salary date without
corrupting periods, export my data, back up to Drive, and restore onto a second phone.
```

---

## Prompt 4 — Budgets and the + page

```
Read docs/progress.md, then docs/specs.md §6 and §7, and docs/architecture.md A2, A4, A5, A7,
D4, D6, Part C. Plan mode first.

GOAL: the two screens that carry the product's actual logic.
Requirements: S-BU-1..15, S-AD-1..15. Edge cases: C-04..C-08, C-15, C-24, C-26, C-28..C-30.
This is the highest-risk session. Go slowly and ask rather than guess.

PHASE 0 — research (parallel, read-only, then stop)
  - comp-reader on the budget screen, limit sheet, income-and-split sheet, the add screen in all
    three modes, the category-picker sheet and the account-picker sheet.
  - schema-auditor on budget_limit writes, with ADR-02 as the focus: prove to me that editing a
    limit in the current period cannot change any closed period's figures.
  - a general agent: list every domain rule already available from Prompt 1 and its exact
    signature, so this session composes them instead of reimplementing them.

PHASE 1 — budgets (:feature:budget)
Period navigation with the +1 cap (C-15). Header totals, bucket rows, budgeted list with the
ramp, pace marker and status chip, not-budgeted list, the income-and-split sheet with the
sum-to-100 rule, and the limit sheet.
The limit sheet's flexibility control writes budget_limit.flexibility_override. (ADR-02)
Rollover persists three values; the UI shows two. (ADR-04)
carried_in_minor is computed at period creation. (S-BU-11)
Limits are blocked on income and EXCLUDED categories, proved by a DAO-level test. (S-BU-13)
Add the "New category" entry that the comp lacks. (S-BU-14)

PHASE 2 — the + page (:feature:add)
Keypad with the full expression grammar, the category grid and picker, account selection,
details, bucket override, the why chips, and all three modes.
The save is ONE Room transaction in the order given in architecture.md D4, it is idempotent on
the client UUID (C-30), and it writes NO balance (ADR-01).
Transfers write two linked excluded rows in that same transaction (S-AD-9).
Period membership comes from the date, materialising if needed (S-AD-12) — do not reproduce the
comp's "fall back to the last period" bug.
Form state survives process death (C-29).

PHASE 3 — verification
/pixel for budget, add, sheet-limit, sheet-income, sheet-catpick, sheet-acct.
test-author with particular attention to: the transfer pair, the idempotent save, period
materialisation on an out-of-range date, and the proof that closed periods are immutable.

PHASE 4 — update docs/progress.md, §3 for every C-id, and §6 with anything the comp's logic
contradicted.

DONE WHEN: I can set limits, see correct pace and status against the comp's seed numbers, log
expenses, income and transfers, and the figures still reconcile after I edit a date across a
period boundary.
```

---

## Prompt 5 — Records, Home, hardening

```
Read docs/progress.md, then docs/specs.md §8, §9 and §11, and docs/architecture.md A6, Part C.
Plan mode first.

GOAL: close the loop — see what you logged, and see what it means. Then make it shippable.
Requirements: S-RE-1..11, S-HO-1..14, S-NF-1..7. Edge cases: C-07, C-11, C-13, C-14, C-24, C-25.

PHASE 0 — research (parallel, read-only, then stop)
  - comp-reader on the records screen, the transaction sheet in view and edit modes, and the home
    screen in all five states (the comp exposes homeState as a prop: auto, ready, no_transactions,
    insufficient_data, no_budget — capture a reference screenshot of each).
  - a general agent: list the domain rules available for safe-to-spend, forecast and streaks, and
    confirm each already has golden tests from Prompt 1.

PHASE 1 — records (:feature:records)
Day grouping, summary, the transfer single-row rule, the deleted-category fallback, and the
transaction sheet with edit, duplicate and delete.
Duplicating a transfer is blocked (C-24). Deleting either leg removes both.
A date edit recomputes period membership and both periods' figures (C-07).
No balance repair is needed anywhere — balances are derived.

PHASE 2 — home (:feature:home)
All five states, safe-to-spend with the 1.5x cap, the forecast with the 5-day gate, "moving too
fast" with up to three categories, and the streak.
Streak rollover runs on app launch AND from a daily WorkManager job; it is idempotent, walks every
missed day in order when the app has been closed for a while (C-13), and ignores a backwards
clock (C-14). Two freezes per calendar month, automatic, non-accumulating. (ADR-06)
Add the "never miss twice" catch-up offer. (S-HO-12)

PHASE 3 — hardening
Accessibility: 48dp targets, content descriptions, largest font scale, TalkBack labels for the
ramp (colour never carries meaning alone).
Performance: seed 2,000 transactions and confirm cold start to Home is under 1.5s; profile the
Budget and Records queries and add any missing index.
Forward-compatibility test: insert one row into every Phase 2 table created in Prompt 1 and assert
every Phase 1 query still returns correct results. (architecture.md Part G)
Externalise all strings. Configure the release build, Data Safety notes and the privacy policy stub.

PHASE 4 — verification
/pixel for records, sheet-txn, and home in each of its five states.
test-author across the whole app, then a final full-suite run.

PHASE 5 — update docs/progress.md: mark Phase 1 complete, list every remaining open item in §6,
and write the handover for the first Phase 2 session.

DONE WHEN: I can run a full week on my own phone — log, review, correct, and see Home respond —
without finding a wrong number.
```

---

# Part 3 — The loop inside every session

```
1.  /clear, then checkout a new branch
2.  Paste the prompt; stay in plan mode
3.  Phase 0 subagents run in parallel; they return findings, not code
4.  >>> YOU APPROVE THE PLAN <<<   ← the cheapest place to catch a misreading
5.  Implement, committing at each green step
6.  /pixel each screen until pixel-reviewer is silent
7.  test-author writes tests from the spec, not from the code
8.  ./gradlew check
9.  Install on the phone and use it yourself for ten minutes
10. Update docs/progress.md, commit, open the PR
```

**Why this fixes the crooked UI.** Last time the loop was: read HTML → write Compose → look at it → feel dissatisfied. There was no number anywhere in it. Now step 1 of Prompt 1 turns the comp into reference images, Prompt 1 turns its CSS into tokens, and step 6 compares rendered pixels against those images and reports differences in dp. The model is no longer judging its own work by eye.

**Why five prompts and not fifteen.** Each session must hold one whole vertical slice — data, rules, screen, tests — or the seams between sessions become the bugs. Five is the smallest number that keeps each slice coherent while fitting in one context window.

**What subagents are not for.** Do not use one to "write the Budget screen". A subagent returns a report to the main session, so code written inside one arrives without the context that produced it. Use them to **read** (comp-reader, schema-auditor), to **check** (pixel-reviewer), and to **write tests against a spec rather than against an implementation** (test-author). All the feature code is written by the main session, which holds the thread.
