# Penny Pulse — Build Progress

**Purpose.** This file is the handover between Claude Code sessions. Every session reads it first and updates it last. It is the only place that records what is actually built, as opposed to what is planned (`specs.md`) or how it should be structured (`architecture.md`).

**Rules for whoever updates this file**
1. Update it at the **end of every session**, before the final commit. A session that does not update it is not finished.
2. Record only what is **verified** — tests passing, screen rendered on a device. Never mark something done because the code was written.
3. When you discover something the specs got wrong, write it in §6 and in the relevant spec file. Do not fix it silently.
4. Keep entries short. One line per fact.
5. Never delete history from §7; append.

---

## 1. Status at a glance

| Prompt | Scope | Status | Verified on device | Session date |
|---|---|---|---|---|
| P1 | Foundation: modules, theme, Room, domain rules, CI | ⬜ not started | — | — |
| P2 | Onboarding, app lock, Categories, icon picker | ⬜ not started | — | — |
| P3 | Settings, Accounts, Drive backup | ⬜ not started | — | — |
| P4 | Budgets, + page | ⬜ not started | — | — |
| P5 | Records, Home, hardening | ⬜ not started | — | — |

Legend: ⬜ not started · 🟡 in progress · 🟠 blocked · ✅ done and verified

---

## 2. Requirement coverage

Tick an ID only when a test or a screenshot proves it. Source: `specs.md`.

| Group | IDs | Done | Notes |
|---|---|---|---|
| Cross-cutting | S-G-1 … S-G-11 | 0 / 11 | |
| Onboarding & lock | S-ON-1 … S-ON-10 | 0 / 10 | |
| Categories | S-CA-1 … S-CA-13 | 0 / 13 | |
| Settings | S-SE-1 … S-SE-10 | 0 / 10 | |
| Accounts | S-AC-1 … S-AC-9 | 0 / 9 | |
| Budgets | S-BU-1 … S-BU-15 | 0 / 15 | |
| + page | S-AD-1 … S-AD-15 | 0 / 15 | |
| Records | S-RE-1 … S-RE-11 | 0 / 11 | |
| Home | S-HO-1 … S-HO-14 | 0 / 14 | |
| Backup | S-BK-1 … S-BK-8 | 0 / 8 | |
| Non-functional | S-NF-1 … S-NF-7 | 0 / 7 | |

---

## 3. Edge-case coverage

Every case in `architecture.md` Part C needs a named, passing test. Record the test's fully qualified name.

| ID | Case | Test | Status |
|---|---|---|---|
| C-01 | Keypad expression edge cases | | ⬜ |
| C-02 | Amount overflow / cap | | ⬜ |
| C-03 | Zero or negative result | | ⬜ |
| C-04 | Bucket allocation rounding | | ⬜ |
| C-05 | Bucket with no categories | | ⬜ |
| C-06 | Effective limit of zero | | ⬜ |
| C-07 | Date edit moves periods | | ⬜ |
| C-08 | Date edit into an unmaterialised past period | | ⬜ |
| C-09 | Salary-date change stretches the open period | | ⬜ |
| C-10 | Salary date 29–31 restricted; recurring allows 1–31 | | ⬜ |
| C-11 | Midnight boundary, occurred vs created | | ⬜ |
| C-12 | Time-zone change / DST | | ⬜ |
| C-13 | Streak rollover with no server; app unopened for days | | ⬜ |
| C-14 | Clock moved backwards | | ⬜ |
| C-15 | Forward period navigation cap | | ⬜ |
| C-16 | Name normalisation for duplicates | | ⬜ |
| C-17 | Name collides with an archived category | | ⬜ |
| C-18 | Merge sums limits in the same period | | ⬜ |
| C-19 | Merge leaves closed periods unchanged | | ⬜ |
| C-20 | Archive with a live limit | | ⬜ |
| C-21 | Bucket change without rewriting the past | | ⬜ |
| C-22 | Bucket to EXCLUDED with a live limit | | ⬜ |
| C-23 | Last category of a kind archived | | ⬜ |
| C-24 | Transfer delete removes both legs; duplicate blocked | | ⬜ |
| C-25 | Transfer amount edit | | ⬜ |
| C-26 | Transfer from == to | | ⬜ |
| C-27 | Deleting an account with transactions | | ⬜ |
| C-28 | Transaction with no account | | ⬜ |
| C-29 | Process death on the + page | | ⬜ |
| C-30 | Double-tap save is idempotent | | ⬜ |
| C-31 | Restoring a newer-schema backup | | ⬜ |

---

## 4. Architecture decisions in force

From `architecture.md` Part A. Any session that finds a reason to break one of these must stop and ask, not work around it.

| ADR | Decision | Honoured by |
|---|---|---|
| ADR-01 | Account balance is derived, never stored | |
| ADR-02 | Flexibility is period-scoped (`budget_limit.flexibility_override`) | |
| ADR-03 | `budget_limit → category` is RESTRICT; delete blocked when limits exist | |
| ADR-04 | Rollover stores three modes; UI exposes two | |
| ADR-05 | Five buckets; EXCLUDED exists and cannot be budgeted | |
| ADR-06 | Streak: created-at, 2 automatic freezes per month | |
| ADR-07 | `txn.budget_period_id` authoritative, recomputed on date change | |
| ADR-08 | `notification_log` has a unique-per-day index from Phase 1 | |
| ADR-09 | A transfer is `direction='transfer'` + `transfer_role`, not two opposite rows | |
| ADR-10 | `icon_pack` + `icon_asset` ported as-is; new icons are inserts, not code | |
| ADR-11 | Merge sets `merged_into_category_id` and archives; never deletes | |
| ADR-12 | Onboarding replay uses `onboarding_first_completed_at` | |
| — | The Room schema is a **port** of the deployed Postgres schema (Part F′) | |

---

## 5. Build environment

Fill in during P1 and keep current — this is what makes a later session reproducible.

| Item | Value |
|---|---|
| Repository path | |
| `minSdk` / `targetSdk` / `compileSdk` | |
| Kotlin / AGP / Compose compiler / KSP | |
| Android Studio version | |
| Test device(s) | |
| CI status | |
| Debug signing SHA-1 (for Google sign-in) | |
| Release signing SHA-1 | |

---

## 6. Open questions and spec corrections

Anything a session discovered that the specs got wrong or left ambiguous. Each entry needs an owner and a resolution.

| # | Raised in | Question or correction | Status |
|---|---|---|---|
| 1 | Planning | D-3 daily reminder in Phase 1? | Open — awaiting Udit |
| 2 | Planning | D-4 which transaction fields are editable | Open — awaiting Udit |
| 3 | Cluster dump | ~~D-8 account icon picker scope~~ | **Closed** — one `icon_asset` catalog serves both |
| 4 | Planning | D-9 SQLCipher in v1 | Open — awaiting Udit |
| 5 | Planning | D-11 `minSdk` and target devices | Open — awaiting Udit |
| 6 | Planning | D-13 credit-card accounts in Phase 1 | Open — awaiting Udit |
| 7 | Cluster dump | ~~D-14 is "Recharge" a 13th seed template?~~ | **Closed** — keyword on `tabler:mobile`; template is `mobile_internet` |
| 8 | Cluster dump | D-15 store `category.colour` but render monochrome? | Open — recommend yes |
| 9 | Cluster dump | D-16 capture `txn.instrument` (cash/UPI/card) in Phase 1? | Open — recommend yes, cannot be backfilled |
| 10 | Cluster dump | D-17 expose `profile.quiet_hours_*` in Settings? | Open — recommend yes |

---

## 7. Session log

Append one entry per session. Never rewrite an earlier entry.

### Template

```
### Session <n> — <date> — Prompt <P?>
Goal:
Done:
Not done (and why):
Tests added:
Decisions taken (and by whom):
Surprises / spec corrections:
Next session should start by:
Commit:
```

---

### Session 0 — planning (this conversation)
Goal: decide the architecture and produce the build artefacts.
Done: `architecture.md` v2 (audit of the comp and migrations, 8 defects found, 31 edge cases, 7 diagrams), `specs.md`, `progress.md`, `prompt.md`.
Decisions taken: local-first with Room as the source of truth; optional encrypted Drive backup; no accounts, optional app lock; Kotlin + Compose, Android only; derived balances; ADR-01 … ADR-08.
Surprises: v1 of the architecture stored account balances, which would have broken the Phase 2 capture-rate feature; the limit sheet's flexibility control would have rewritten closed periods.

Then the deployed Supabase cluster dump was examined, and it changed the picture again: **64 tables, 129 indexes, 39 triggers, 140 RLS policies** — far more than the ten migration files describe. It confirmed ADR-01 (the deployed `account` table has no balance column at all) and ADR-02 (`flexibility_override` is already there), and corrected five more things: transfers are `direction='transfer'` with a `transfer_role` rather than two opposite rows; the icon catalog already exists as `icon_pack` + `icon_asset` with 63 seeded, keyword-tagged assets across two packs; merging a category is a tombstone (`merged_into_category_id`), not a deletion; onboarding replay is already modelled by `onboarding_first_completed_at`; and there are 30 category templates with an `is_starter` flag, not 16.

The database is therefore a **port** of the deployed schema, not a new design. Translation rules are in `architecture.md` Part F′.

Next session should start by: Prompt 1 in `prompt.md`, after Udit answers the open questions in §6.
