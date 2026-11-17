# Prompt 8 — Phase 2, step 1 complete: every screen through ports and actions, the action catalogue, Lilac

Branch: `Penny-Pulse-Phase-2`. P8a (guardrails, action frame) is done.
Replaces `P8b-records.md`.
Design source: the vault's `09 Design/` folder. Start Claude Code with
`claude --add-dir "/Users/lapify/My Drive/Vault/Penny pulse Vault/09 Design"`.
Visual source for the chips and Lilac: `design/Penny_Pulse_Themes.html`.

**One prompt, several sessions.** Step 1 touches seven screens, about twenty actions and every
theme. That does not fit one context window. Paste this prompt once; Claude Code runs Phase 0,
waits for approval, then runs ONE part per session. At the end of each part it commits, updates
`docs/progress.md` with "next part: X", and you run `/clear` and paste the same prompt again. It
continues from the part `progress.md` names.

```
Read docs/progress.md first. If it names a "next part" for P8, skip Phase 0 and run that part
only. Otherwise start at Phase 0.
Also read CLAUDE.md, and from the vault: LLD 01 (As built table), LLD 03 §3, LLD 04 (all),
THEME.md §1-§4. Plan mode first.

GOAL OF STEP 1: no feature module imports core.data or core.database (konsist-baseline.txt is
EMPTY); every screen observes through domain read ports and writes through ActionExecutor; the
action catalogue chat will need later exists and is tested; Lilac is the fifth theme; Records has
the All / Expense / Income chips. The app behaves exactly as today otherwise.

NAMED CONSTRAINTS
  S1-C1  No behaviour change outside the chips and Lilac. Every existing test and screenshot
         passes; new goldens only for the chip row and the Lilac theme.
  S1-C2  Screens OBSERVE through domain read ports (Flow). Every WRITE or DELETE goes through
         ActionExecutor with Channel.MANUAL. One-shot READ actions are added for chat (Part G)
         and wrap the same ports; screens don't call them.
  S1-C3  Ports are role-sized (ISP): only methods a caller uses today.
  S1-C4  Existing repositories IMPLEMENT the ports. Don't rewrite their logic. Types a feature
         needs (AccountWithBalance, BoardData, HomeData, AnalysisData, RecordsData, SaveSummary,
         TransactionDraft, TxnEdit, the profile model) MOVE to :core:domain (rename *Data to
         *View); Room entities never leave :core:data.
  S1-C5  Exceptions (ClosedPeriodException, RuleViolationException, ...) are caught at the
         adapter edge and returned as PennyError with a message key (LLD 03 §3).
  S1-C6  Every action states kind, feature key, lockSafe and a sensitivity for EVERY output field
         (LLD 04 §2). Balances, income totals, account names, savings amounts are CORE.
  S1-C7  The baseline only shrinks. Each part removes its files; at the end it is empty and the
         Konsist rule stops allowing a baseline at all.
  S1-C8  YAGNI: no JSON decoding, no schema export, no event bus, no proposals, no AI tokens in
         themes, no "To review" chip, no mistake check (that is step 4). They come later.
  S1-C9  One part per session; commit at the end of each part with "P8 part X" in the message.

PHASE 0 — research (parallel read-only subagents, then STOP)
  - schema-auditor: for each baseline file, list the core.data/core.database symbols it uses,
    which repository method backs each, and which types must move to domain.
  - general agent A: propose the ports (names, methods) shared across screens so Budget, Home,
    Records and Analysis reuse PeriodNavigator instead of each getting its own.
  - general agent B: map every write the screens do today (save, edit, delete, transfer, set
    limit, remove limit, copy budgets, create/rename/archive/merge category, create/edit account,
    balance correction, settings changes, export, delete all data) to an action name from
    LLD 04 §5, or say why it stays outside actions (e.g. app lock, onboarding).
  - comp-reader: the Records chip row and the Lilac theme block in design/Penny_Pulse_Themes.html
    (exact sizes and token mapping).
  Present the full plan: ports, actions table (name, kind, key, lockSafe, output fields with
  sensitivity), part order, and conflicts. >>> WAIT FOR UDIT <<<

PART A — ActionContext confirmation + Records + chips
  - Replace ActionContext.proposalId with `confirmedBy: Confirmation?` (sealed: Dialog,
    Proposal(id)); update PolicyEngine and tests.
  - Ports: PeriodNavigator (prepareCurrent, previous, next), RecordsReader (observe),
    TransactionDeleter. Action delete_transaction (DESTRUCTIVE). The existing delete dialog is
    the confirmation (Confirmation.Dialog).
  - Chips All / Expense / Income (domain pure function, unit-tested): transfers only under All;
    empty days hidden; a day's header total = rows shown; the summary card and the
    "N transactions" line don't change; filter kept across periods and process death; empty
    line "No income logged this period." / "No expenses logged this period.". Chip from :core:ui.
    Port the chip markup into design/reference/Penny_Pulse.html and re-render references.
  - Records files leave the baseline.

PART B — Add page (logger)
  - Ports: AccountReader (observe accounts with balances), TransactionWriter (save, edit,
    transfer). Actions: log_transaction (WRITE, lockSafe TRUE, quick-add), edit_transaction
    (WRITE), plus transfers through log_transaction with direction transfer.
  - The logger's validation (account required, shake, "· required") stays in the ViewModel and
    domain exactly as today. Save calls the executor.
  - Add files leave the baseline.

PART C — Budget
  - Ports: BudgetBoardReader (observe board for a period) + PeriodNavigator.
    Actions: set_budget (set limit incl. flexibility_override, ADR-02), remove_limit,
    copy_budgets_from_last_month, plus READ get_budget_status and budget_pace.
  - Budget files leave the baseline.

PART D — Home
  - Ports: HomeReader, StreakReader. Home only observes; no new writes.
  - Home files leave the baseline.

PART E — Accounts and Categories
  - Ports: AccountReader (from Part B), AccountWriter. Actions: create_account, update_account,
    correct_balance (new balance anchor, ADR-01), archive_account; list_accounts and get_balance
    (READ, CORE).
  - Categories already uses domain ports; route its writes through actions: create_category,
    rename_category (update), archive_category, merge_categories (DESTRUCTIVE), list_categories.
  - Accounts files leave the baseline.

PART F — Settings and Analysis
  - Settings: a domain Profile model replaces ProfileEntity in the screen and ViewModel; ports
    ProfileReader, ProfileWriter, ThemePreference, SalaryDateChanger, DataExporter. Action
    set_preference (WRITE) for theme and toggles; change_salary_date (WRITE); export_data (READ,
    CORE); delete_all_data (DESTRUCTIVE, existing confirmation is the dialog).
  - Analysis: port AnalysisReader + PeriodNavigator; observes only.
  - Settings and Analysis files leave the baseline. The baseline is now EMPTY: change the Konsist
    rule to "no feature file imports core.data or core.database", delete the baseline file and
    its two-way check.

PART G — read actions for chat (no screen uses them yet)
  get_spending(category?, period), get_income(period) [CORE totals], top_categories(period, n),
  compare_months(category?, periodA, periodB), savings_this_month(period) [amount CORE, ratio
  PUBLIC], search_transactions(query, period?) [notes NOTE, account names CORE].
  Each wraps existing ports; each has a unit test with a fake port and an output-sensitivity
  test. Add a catalogue-wide test (LLD 04 §7): every action has a feature key and a sensitivity
  for every output field; no action moves money or sends messages; every WRITE from VOICE or
  CHAT returns ToReview; with locked = true only lockSafe actions run.

PART H — Lilac theme
  - ThemeId.LILAC; PennyTokens for Lilac from THEME.md §2.1 (core tokens and charts) and the
    `:root[data-theme="lilac"]` block in design/Penny_Pulse_Themes.html. Typography per THEME.md
    §3 (Lilac uses Instrument Sans like Midnight/Daylight). No AI tokens yet (S1-C8).
  - Settings theme grid shows five themes.
  - Add the Lilac block to design/reference/Penny_Pulse.html, render references for Lilac with
    design/tools/shoot.mjs, add Lilac to every screenshot test.
  - /pixel every screen in Lilac until pixel-reviewer reports no differences. Layout must be
    identical to the other themes (THEME.md rule 1).

FINAL — verification and docs (last session)
  test-author: tests for the chip rules, the policy table and the catalogue rules, written from
  this prompt and LLD 04, not from the code.
  ./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug, tools/check_tokens.sh,
  scripts/check-no-sample-data.sh: all green.
  docs/progress.md: "Step 1 complete" with the actions table and ports list; architecture.md:
  extend ADR-13 with the final port list. List any design correction for Udit (Claude Code does
  not edit the vault).

DONE WHEN:
  - konsist-baseline.txt is gone and no feature file imports core.data or core.database.
  - Every write in the app goes through ActionExecutor; deletes still ask first.
  - The catalogue tests pass for every action.
  - Records has the chips; Lilac works on every screen with the same layout as the other themes.
  - The app behaves as before on the phone. All checks green.
```

## Parts at a glance

| Part | Screen(s) | Baseline after |
| --- | --- | --- |
| A | Records + chips | 13 |
| B | Add page | 11 |
| C | Budget | 9 |
| D | Home | 7 |
| E | Accounts, Categories | 4 |
| F | Settings, Analysis | 0, baseline removed |
| G | Read actions for chat | — |
| H | Lilac | — |
| Final | Verification, docs | — |
