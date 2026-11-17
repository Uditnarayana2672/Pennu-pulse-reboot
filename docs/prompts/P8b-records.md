# Prompt 8b — Records behind ports and actions, plus the filter chips

Branch: `Penny-Pulse-Phase-2`, after P8a.
Design source: the vault's `09 Design/` folder (LLD notes and THEME.md). Start Claude Code with
`claude --add-dir "/Users/lapify/My Drive/Vault/Penny pulse Vault/09 Design"`.
Visual source for the chips: `design/Penny_Pulse_Themes.html` (search `fchips`, `drawFChips`).

```
Read docs/progress.md (P8a section), CLAUDE.md, and from the vault: LLD 01 (As built table),
LLD 03 §3, LLD 04 §3-§4. Plan mode first.

GOAL: Records is the first screen that no longer touches the data layer. Its reads come through
domain ports, its delete goes through ActionExecutor, and it gains the filter chips
All / Expense / Income. RecordsViewModel.kt leaves konsist-baseline.txt.

NAMED CONSTRAINTS
  P8b-C1  Behaviour and pixels unchanged, except the new chip row. Every existing Records test and
          screenshot passes; new goldens only for the chip row.
  P8b-C2  Screens OBSERVE through domain read ports (Flow); one-shot reads for chat become actions
          later (YAGNI). WRITES and DELETES go through ActionExecutor with Channel.MANUAL.
  P8b-C3  Ports are role-sized (LLD 03, ISP): add only the methods Records calls today.
  P8b-C4  Existing repositories IMPLEMENT the new ports; do not rewrite their logic.
  P8b-C5  No "To review" chip yet. Nothing produces reviewable entries until voice and SMS
          exist; a chip that is always empty breaks the least-friction rule. It arrives with
          step 5 (LLD 07 §6).
  P8b-C6  Baseline only shrinks (P8-C3).

PHASE 0 — research (parallel, read-only, then STOP)
  - schema-auditor: confirm the delete path (TransactionRepository.delete, transfer legs, soft
    delete) and which types RecordsData exposes; list what must move to :core:domain.
  - comp-reader: read the chip row in design/Penny_Pulse_Themes.html (CSS .fchips, .chip, .chip.on,
    markup and drawFChips) and report exact sizes, gaps, colours by token, and where it sits under
    the "N transactions · logged on X of Y days" line.
  - general agent: list every caller of RecordsRepository, RecordsData, BudgetRepository.
    prepareCurrent/previousPeriodId/nextPeriodId, so the ports can be shared by Budget and Home later
    without changing their callers now.
  Present: ports (names, methods), actions, files to move, the chip filtering rules below, and
  anything that conflicts. >>> WAIT FOR UDIT <<<

PHASE 1 — confirmation in ActionContext (small cleanup of P8a)
  P8a uses ActionContext.proposalId as the "confirmed" flag. Replace it with
  `confirmedBy: Confirmation?` where Confirmation is sealed: Dialog (a person confirmed in a
  dialog) and Proposal(id) (a confirmed review row, step 5). Update PolicyEngine and its tests.

PHASE 2 — ports and actions
  :core:domain:
    - PeriodNavigator { suspend prepareCurrent(): String; suspend previous(id): String?;
      suspend next(id): String? }  — implemented by BudgetRepository.
    - RecordsReader { fun observe(periodId: String): Flow<RecordsView?> } — implemented by
      RecordsRepository. RecordsView replaces RecordsData and lives in domain.records
      (move it; keep fields).
    - TransactionDeleter { suspend delete(id: String): PennyResult<DeleteOutcome> } where
      DeleteOutcome says whether a transfer pair was removed — implemented by
      TransactionRepository; exceptions caught at the adapter edge (LLD 03 §3).
  :core:actions (new package app.pennypulse.core.actions.records):
    - DeleteTransactionAction: name delete_transaction, kind DESTRUCTIVE, key SCREENS_ALL,
      lockSafe false, outputFields [transfer: PUBLIC]. Delegates to TransactionDeleter.
  Wire in :app: @Binds for the three ports; @IntoSet for the action.
  Tests: port contract test for TransactionDeleter (real adapter on in-memory Room and a fake,
  same suite); action test; policy test that a MANUAL delete without confirmation returns
  NeedsConfirmation and with Confirmation.Dialog runs.

PHASE 3 — RecordsViewModel moves
  Inject PeriodNavigator, RecordsReader, ActionExecutor, Clock. Remove every core.data import.
  The existing confirm dialog stays the confirmation: on "Delete" it calls the executor with
  ctx(channel = MANUAL, locked = false, confirmedBy = Confirmation.Dialog).
  Map Err results to the existing Failed effect (message KEY, not exception text).
  Remove RecordsViewModel.kt from konsist-baseline.txt. If RecordsScreen.kt still needs RecordsData
  for previews, it uses RecordsView instead.

PHASE 4 — filter chips (All / Expense / Income)
  Rules (domain, pure function on RecordsModel, unit-tested):
    - All: every row, as today.
    - Expense: direction out only. Income: direction in only (refunds count as income rows,
      shown as today). Transfers appear only under All.
    - Day groups with no matching rows are hidden; a day's header total is the total of the rows
      shown under the current filter.
    - The period summary card (Expense / Income / Net) and the "N transactions" line do NOT change
      with the filter.
    - Filter survives period navigation and process death (SavedStateHandle); default All.
    - Empty result under a filter: one line, "No income logged this period." /
      "No expenses logged this period." Uses existing empty-state component.
  UI: chip row from :core:ui (PennyChip or the existing chip component; no new drawing code in the
  feature). Selected chip uses the accent fill, like other chips in the app. Placed under the
  "transactions" line in the top card, as in the themes comp.
  Port the chip markup and CSS into design/reference/Penny_Pulse.html (the comp of record), then
  re-render references with design/tools/shoot.mjs so the goldens have a target.

PHASE 5 — verification
  /pixel records in all four themes until pixel-reviewer reports no differences.
  test-author: tests for the filter rules above from this prompt, not from the code.
  ./gradlew ktlintCheck detekt test verifyRoborazziDebug; tools/check_tokens.sh;
  scripts/check-no-sample-data.sh. All green. Baseline shows 13 files.

PHASE 6 — docs/progress.md: P8b section, baseline 14 -> 13, session log. LLD notes are not
edited by Claude Code; list any design correction for Udit instead.

DONE WHEN:
  - Records looks and behaves as before, with the chip row added in all four themes.
  - RecordsViewModel imports nothing from core.data or core.database and is out of the baseline.
  - Delete goes through ActionExecutor and still asks first.
  - All checks green.
```

## After this

| Prompt | Scope |
| --- | --- |
| P8c | Lilac theme (fifth theme, tokens from THEME.md §2.1 and §2.3 only; AI tokens wait for the AI screens) |
| P8d | "Check before saving" mistake check; the Add page moves behind the executor in the same session |
