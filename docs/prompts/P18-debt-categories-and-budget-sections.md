# Prompt 18 — Debt categories, debt details and Budget sections

Prerequisite for the affordability agent (Buy or Wait). Small feature, built in ONE session: Phase 0 research,
one approval gate, then the migration, domain, UI and tests in the same session.

**Model:** Claude Code with Sonnet. Plan mode first. "In parallel" = subagents at once.
**Vault:** `/Users/lapify/My Drive/Vault/Penny pulse Vault` — read only, never edit.
**GATE** = pause in THIS session and wait for Udit's reply. Do not end the session. Never decide a GATE item alone.

```
Read docs/progress.md first.
  - Note the current branch and the latest Room schema version.
  - If any part of P16b or P17 that adds a Room migration is in progress or uncommitted, STOP and tell Udit.
    Never build two migrations on parallel branches.
  - Cut branch `Penny-Pulse-Debt-Categories` from the current step branch.
Then read CLAUDE.md (or AGENTS.md), docs/architecture.md (ADR-01, ADR-02 and the latest ADRs), docs/specs.md
(§2 seed categories, §3 Categories, §6 Budgets, onboarding section), docs/formats/README.md,
docs/formats/action-names.txt, design/reference/Penny_Pulse.html (Categories page, category form, Budget page,
limit sheet, onboarding), and from the vault:
  09 Design/LLD/LLD 02 Data Model.md, LLD 04 Action Registry.md, LLD 09 Privacy Floor and Placeholders.md,
  LLD 16 Backup and Restore.md, LLD 23 (§4.3 spend nature, committed paid/due), 09 Design/THEME.md,
  02 Principles/Least Friction.md, 07 Decisions/Decision Log.md (latest entries)
Plan first.

GOAL
  Categories come in three types: Need, Want and Debt. A Debt category carries a small schedule (EMI, money
  borrowed from someone, or another one-time debt). The Budget page shows two sections under small headings,
  "Budget categories" and "Debt". An EMI's monthly amount becomes that category's limit automatically in every
  budget period until its last month, with no monthly setup. Debt has no flexibility (always 1, never shown).
  Users can add debts from the Categories page "+ Add" and during onboarding. This data is what the affordability
  engine will later read as fixed commitments, so it must be exact.

WHAT THE USER ENTERS (keep it to this; least friction)
  Type picker in the category form: [Need] [Want] [Debt]. Choosing Debt shows a second picker and its fields:

  | Debt type             | Required                                   | Optional                    |
  |-----------------------|--------------------------------------------|-----------------------------|
  | EMI / loan            | Name, monthly EMI, EMIs left               | Payment day (1–31), lender  |
  |                       | (one stepper; shows "Last EMI: Mar 2028"   |                             |
  |                       |  under it as the user changes it)          |                             |
  | Borrowed from someone | Name, amount owed                          | From whom, pay back by date |
  | Other one-time debt   | Name, amount, due date                     | —                           |

  - No flexibility control for Debt anywhere (form, limit sheet, budget card).
  - Icon picker as for any category; default icon per debt type.
  - If the name looks like a credit card bill ("credit card", "card bill", "cc bill", Hindi/Hinglish forms from the
    normaliser if available), show one non-blocking line: "Cards work best as an account. Paying the bill is a
    transfer, so spends aren't counted twice." with an "Add as account" link. The user can still save.
  - Investments are NOT a type. SIPs are added as a normal Need or Want category (Udit's decision).

NAMED CONSTRAINTS
  DT-C1  Three category types in the create form: Need (bucket NEEDS), Want (WANTS), Debt (DEBT). FUTURE stays a
         valid bucket in data for existing categories and seeds; it is not offered in the create form. Existing
         FUTURE categories show under "Budget categories". The bucket split sheet (50·30·20·0) is unchanged.
  DT-C2  Debt details live in ONE new Room table linked 1:1 to category (no new columns on category). Proposed
         name `debt_detail`; align names with the Supabase `emi_schedule` table where sensible. Fields:
           category_id (PK, FK category), debt_type ('emi' | 'borrowed' | 'one_time'),
           emi_amount_minor (Long, emi only), last_due_month (year-month, emi only),
           due_day (1–31, nullable; clamp to month length), total_owed_minor (Long, borrowed/one_time),
           counterparty_name (nullable), due_on (date; required for one_time, optional for borrowed),
           created_at, updated_at, deleted_at, version — following existing Room conventions.
         Money is Long minor units. No Double/Float anywhere.
  DT-C3  Debt flexibility is always 1. The migration sets flexibility = 1 for every existing DEBT-bucket
         category/limit (wherever flexibility lives today; Phase 0 confirms whether it is on the limit or the
         category). Changing a category to Debt sets it to 1; the UI never offers another value.
  DT-C4  EMI limits are DERIVED from the schedule, not copied. A budget period carries an EMI limit equal to
         emi_amount × (number of EMI due dates inside the period). Due dates = due_day of each month up to and
         including last_due_month; when due_day is null, assume one EMI per period, due on the period's start date.
         Debt limits appear even in a new period that starts empty ("Set budget from last month" decision).
         Materialise them as normal budget_limit rows (so allocation, Home and existing readers keep working),
         marked as debt-derived. Editing the EMI amount or EMIs left updates the current and future periods only;
         closed periods never change. The limit sheet for a debt category opens the debt details sheet instead.
  DT-C5  Borrowed / one-time: remaining owed = total_owed − sum of expenses logged to that category since the debt
         was created (computed, never stored). With a due date: the period containing it gets a limit equal to the
         remaining owed. Borrowed with no due date: no limit; the Debt row shows "₹X owed".
  DT-C6  After the last EMI (or when remaining owed reaches 0): no more limits; the row shows "Finished" with an
         Archive action. Never auto-archive and never delete transactions.
  DT-C7  Debt rows show paid / due, never % pace. If LLD 23 committed paid/due (P17 part A) already exists, REUSE it;
         do not write a second implementation. Debt rows are excluded from over-pace lists.
  DT-C8  Pure domain: schedule maths (due dates in a period, EMIs left, last EMI month from EMIs left, remaining
         owed, finished state) lives in :core:domain as pure Kotlin with an injected Clock/ZoneId and no android.*.
         Repositories implement interfaces owned by the domain (dependency inversion). SOLID, DRY, KISS, YAGNI.
  DT-C9  Type changes: Need/Want → Debt opens the debt form (required fields before save). Debt → Need/Want
         soft-deletes the debt_detail row, stops derived limits from the current period on, and asks the user to set
         a flexibility. Past transactions keep their category.
  DT-C10 Reuse the existing ask/sheet/field/stepper/chip components. Any new component or layout not in the comp
         needs Udit's approval at the GATE (sketch or description first).
  DT-C11 Action registry: category create/edit actions accept the debt fields so chat and voice can create a debt
         ("bike loan 4,200 a month, 14 left"). If this needs a frozen-format version bump, propose it at the GATE.
  DT-C12 Privacy: counterparty names go through the people placeholders ({Pn}); debt amounts are treated as
         financial core in PrivacyFloor (masked for the cloud). A new method on a shared port = raise at the GATE.
  DT-C13 Room: exactly one migration for this prompt, schema JSON committed, migration test, backup format bump if
         needed, and old backups must restore (CLAUDE.md rule 8). Room only; do not change Supabase.
  DT-C14 Strings in en, hi-Latn and hi, like every other screen. All five themes.

NOT IN THIS PROMPT (YAGNI)
  Affordability engine; a general recurring table; SMS/log-based debt detection ("Is this a loan?" chip);
  investments section; lending (money others owe the user); paid-off celebration; interest/rate fields.

PHASE 0 — research (in parallel, read only), then GATE
  a. Category: Room entity, bucket and flexibility (on category or on limit today?), category form, Categories page
     "+ Add", seed templates (emi_loans is DEBT/flex 1), every reader of bucket/flexibility.
  b. Budget: period creation, "Set budget from last month", limit carry-forward, allocation, Budget page list and
     sorting, limit sheet; where derived debt limits plug in with the least change.
  c. Onboarding: steps and comp; where the category tiles step is; how a debt step fits.
  d. Existing DEBT data: how many seeds/user categories have bucket DEBT or FUTURE; what the migration must touch.
  e. P17 part A status: is committed paid/due already built? What can be reused?
  f. Action registry, frozen formats, PrivacyFloor, backup/restore format: what changes, and whether a version bump
     is needed.
  g. + page category grid: debt categories appear as expense categories; anything that would break.
  Write the findings in docs/progress.md under "P18 Phase 0", including the exact migration (version number, table,
  data updates) and a sketch or description of each UI change.

  GATE — questions for Udit:
    Q1 Migration plan and version number OK?
    Q2 UI: type picker in the category form, debt fields, Debt section rows on the Budget page, onboarding debt step
       (attach sketches). OK?
    Q3 Onboarding: replace the "EMI & Loans" tile with the new step ("Any EMIs or loans? [No] [Add one]", add several,
       skippable)? Recommended: yes, keep the template for chat and suggestions.
    Q4 Frozen-format or PrivacyFloor changes from (f), if any.
    Q5 Anything in a–g that contradicts this prompt.
  Wait for Udit's answers, then continue in the same session.

PHASE 1 — migration and data layer
  - The one migration (DT-C13): debt_detail table, flexibility = 1 for existing DEBT categories/limits (DT-C3),
    any marker needed for debt-derived limits (DT-C4).
  - Entity, DAO, repository behind a domain-owned interface. Backup/restore round-trip of the new table.
  - Tests: migration test from the previous version with real-looking data; old backup restores; new backup
    round-trips.

PHASE 2 — domain
  - DebtSchedule: due dates in a period, EMIs left on a date, last EMI month from EMIs left (and back), remaining
    owed, finished state, period limit amount (DT-C4, DT-C5, DT-C6).
  - Derived-limit sync: when a period is created or opened, and when debt details change; current and future
    periods only.
  - Type-change rules (DT-C9). Validation: EMI > 0, EMIs left ≥ 1, due_day 1–31, one_time needs due_on.
  - Tests (named, one per case):
      salary-date periods (28th → 27th), due_day 5 / 28 / 31 (February clamp), due_day null;
      a stretched period containing two due dates → 2 × EMI;
      last EMI month inclusive; the period after the last EMI has no limit;
      EMIs left 14 ↔ last month; edit EMI mid-period → current + future change, closed periods unchanged;
      borrowed ₹20,000 with ₹8,000 logged → ₹12,000 left; no due date → no limit; remaining 0 → finished;
      one-time due in a future period → limit only there;
      Need → Debt → Need round trip; flexibility always 1 for Debt;
      new empty period still gets debt limits; "Set budget from last month" doesn't duplicate them.

PHASE 3 — UI
  - Categories page "+ Add": type picker [Need] [Want] [Debt]; debt type picker and fields per the table above;
    EMIs-left stepper with the live "Last EMI: <month year>" line; credit-card hint. Edit uses the same form.
  - Categories list meta: "Need · flex 3", "Want · flex 5", "Debt · EMI · 14 left", "Debt · owed to {name}".
  - Budget page: "Budget categories" and "Debt" headings (small, per THEME.md). Debt rows: name, type, paid/due
    with date, "14 EMIs left · ends Mar 2028" or "₹12,000 left · due 15 Jan"; Finished rows with Archive.
    No flexibility and no pace bar on debt rows. Tapping a debt row opens the debt details sheet.
  - Onboarding debt step per the GATE answer (Q3).
  - Every string ×3 languages; all five themes; Roborazzi screenshots for each new state.

PHASE 4 — action registry and chat
  - Category create/edit actions accept type and debt fields (DT-C11); validation shared with the form (one
    validator, no duplication); proposals go through the existing review form.
  - Tests: "bike loan 4200 a month 14 left" (en), "bike ka EMI 4200, 14 baaki" (hi-Latn) produce the right proposal.

PHASE 5 — verification and docs
  - Separate test-author and qa-verifier subagents (no stake in the implementation) review coverage and run the
    flows: add each debt type from Categories, from onboarding and from chat; budget across three periods
    including the last EMI; type change both ways; backup and restore.
  - ./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal assembleRelease,
    tools/check_tokens.sh and scripts/check-no-sample-data.sh green.
  - docs/progress.md: "P18 done", what changed, the migration version.
  - ADR: "Debt categories carry a schedule; debt limits are derived". List the vault notes to update (do not edit
    the vault).
  - Commit "P18 debt categories and budget sections".

DEFINITION OF DONE
  - Every Phase 2 test case exists by name and passes; migration and backup tests pass.
  - A user can add an EMI in under 20 seconds with only name, amount and EMIs left.
  - The Budget page shows the two sections; EMI limits appear every period until the last month and then stop.
  - No flexibility shown or stored as anything other than 1 for Debt.
  - All build and check commands above are green.
```
