# Prompt 8a — Phase 2, step 1a: guardrails and the action frame

Branch: `Penny-Pulse-Phase-2`. First session of phase 2.
Design source: the Penny Pulse vault, `09 Design/LLD/` (on the Mac:
`/Users/lapify/My Drive/Vault/Penny pulse Vault/09 Design/LLD/`). Start Claude Code with
`--add-dir` on that folder, or stop and ask if you can't read it.

```
Read docs/progress.md, then CLAUDE.md, then from the vault: LLD 00 Index, LLD 01 Modules and
Dependencies (including its "As built" table), LLD 03 Core Contracts and LLD 04 Action Registry.
Plan mode first.

GOAL: put the guardrails in BEFORE any screen moves. After this session nothing on screen has
changed, every existing test still passes, and the build fails on any NEW coupling between a
screen and the database. The frame for the action registry exists and is tested, with no actions
yet.

NAMED CONSTRAINTS (refer to them by ID in the plan and in commit messages)
  P8-C1  No behaviour change. Every Roborazzi screenshot and every existing test passes unchanged.
  P8-C2  :core:domain stays pure Kotlin (CLAUDE.md rule 1). The new :core:actions module is pure
         Kotlin/JVM too: no android.*, androidx.*, Room, Compose, Hilt annotations or core.data.
  P8-C3  The baseline only shrinks. A file may leave konsist-baseline.txt; nothing may join it
         without Udit's approval.
  P8-C4  YAGNI. Build only what this prompt lists. No JSON decoding, no JSON schema, no event bus,
         no proposals, no gate logic beyond "everything allowed". Those arrive in later steps.
  P8-C5  Konsist is the only new dependency (approved, PP-D74), test scope only. Use its latest
         stable release and confirm it supports this repo's Kotlin version. If it doesn't, stop
         and ask; do not downgrade Kotlin.
  P8-C6  New code returns PennyResult (LLD 03 §3). Existing sealed outcomes (CategoryOutcome,
         MergeOutcome, KeypadResult, ...) are NOT rewritten in this session.

PHASE 0 — research (parallel, read-only subagents, then STOP for approval)
  - Agent A: list every file under android/feature/*/src/main and android/app/src/main that
    imports app.pennypulse.core.data.* or app.pennypulse.core.database.*. Expect 13 files
    (3 of them also import core.database). Report the exact list with the imported symbols.
  - Agent B: read DomainBoundaryTest and tools/check_tokens.sh; report which rules they already
    enforce, so Konsist does NOT duplicate them (DRY).
  - Agent C: find Konsist's latest stable version and its supported Kotlin versions; check against
    gradle/libs.versions.toml (kotlin = 2.4.21). Report compatible / not compatible.
  - Agent D: read LLD 03 §3 and LLD 04 §1, §2, §4 and list the exact types this prompt must create
    (names, fields, sealed variants). Flag anything that conflicts with existing domain code
    (e.g. an existing IdGenerator, Clock usage, a type name already taken).
  Then present: the plan, the file list, the baseline list, and any conflict. >>> WAIT FOR UDIT <<<

PHASE 1 — shared result and error type (:core:domain, package app.pennypulse.domain.result)
  PennyResult<T> = Ok(value) | Err(error). PennyError sealed with: Validation(fields),
  NotFound, Conflict(reason), NotAllowed(reason), Locked, NeedsConfirmation(promptKey),
  Unavailable(retryable), QuotaExhausted(resetsOn: LocalDate), Unexpected(code).
  Errors carry a message KEY (String), never user-facing text.
  Small helpers only if a test needs them (map, flatMap, getOrNull). Unit tests for each.

PHASE 2 — :core:actions (new pure Kotlin/JVM module, depends on :core:domain only)
  Value types: ActionName, FeatureKey (constants SCREENS_ALL, READS_BASIC only).
  Enums: ActionKind {READ, NAVIGATE, WRITE, DESTRUCTIVE}, Sensitivity {PUBLIC, CORE, NOTE,
  IDENTITY}, Channel {MANUAL, WIDGET, VOICE, CHAT, SMS, IMPORT, AGENT}.
  ActionSpec(name, kind, featureKey, lockSafe, outputFields: List<OutputField>, aliases).
  OutputField(key, sensitivity) — no default sensitivity; it must be stated.
  ActionContext(channel, locked, proposalId: String?).
  interface Action<I, O> { val spec: ActionSpec; suspend fun run(input: I, ctx: ActionContext):
    PennyResult<O> }
  interface ActionCatalog { fun find(name): Action<*, *>?; fun all(): List<ActionSpec> } —
    implementation built from a Set<Action<*, *>> (so Hilt multibinding can feed it later) that
    also resolves aliases and rejects duplicate names at construction.
  Port in :core:domain: fun interface FeatureGate { fun canUse(key: String): Boolean }.
  PolicyEngine(gate) -> PolicyDecision {Run, ToReview, Confirm, Deny(reason)} following the
    policy table in LLD 04 §4 exactly (MANUAL/WIDGET writes run; VOICE/CHAT/AGENT/SMS/IMPORT
    writes go to review; DESTRUCTIVE always confirms unless ctx.proposalId is set by a confirmed
    dialog; locked context allows only lockSafe specs; gate closed -> Deny).
  Port: fun interface ReviewSink { suspend fun propose(...): PennyResult<Unit> } with
    NoReviewSink returning Err(Unavailable(retryable = false)) until step 5.
  ActionExecutor(catalog, policy, reviewSink).execute(name, input, ctx): unknown -> NotFound;
    Deny -> NotAllowed or Locked; Confirm -> NeedsConfirmation; ToReview -> reviewSink;
    Run -> action.run.
  Tests: a table-driven test for every row of the policy table; executor tests with two fake
  actions; catalog tests (alias lookup, duplicate name rejected).
  Wire into :app only: Hilt module providing an empty Set<Action<*, *>> (@Multibinds), the
  catalog, PolicyEngine with an AllowAllGate (everything free until step 3), NoReviewSink and
  ActionExecutor. Nothing calls the executor yet.

PHASE 3 — Konsist architecture tests (new JVM test-only module :konsist, or the module Agent C
recommends; nothing in it ships)
  Rule 1  Files under feature/*/src/main must not import app.pennypulse.core.data.* or
          app.pennypulse.core.database.*, EXCEPT files listed in
          android/konsist/konsist-baseline.txt (the Phase 0 list, one path per line).
          Two-way check: fail if a non-listed file violates, AND fail if a listed file no longer
          violates ("remove it from the baseline"). (P8-C3)
  Rule 2  :core:actions imports nothing from android.*, androidx.*, dagger.*, javax.inject.*,
          app.pennypulse.core.data.*, app.pennypulse.core.database.*. (P8-C2)
  Rule 3  No LocalDate.now(), LocalDateTime.now(), Instant.now(), System.currentTimeMillis()
          in any src/main outside :core:domain (domain is already covered by
          DomainBoundaryTest). Baseline today: none.
  (Sensitivity per output field is enforced by the type itself: OutputField has no default.)
  Do NOT re-implement what DomainBoundaryTest or check_tokens.sh already enforce.
  Add the module's test task to `./gradlew test` so CI runs it with no workflow change.

PHASE 4 — verification
  test-author: write tests for PennyResult, PolicyEngine and ActionExecutor from LLD 04 §4,
  not from the code.
  Run ./gradlew ktlintCheck detekt test verifyRoborazziDebug and tools/check_tokens.sh. All green.
  Prove the guard works: on a scratch branch, add one import of
  app.pennypulse.core.data.budget.BudgetRepository to a feature file not in the baseline,
  run the Konsist tests, confirm the failure message names the file, then discard the branch.

PHASE 5 — docs
  docs/progress.md: add a "Phase 2" section with P8a, the baseline size (13), the new modules,
  and a session-log entry. docs/architecture.md: add ADR-09 "Action registry and the coupling
  baseline" in two short paragraphs pointing to LLD 01 and LLD 04.

DONE WHEN:
  - The app looks and behaves exactly as before (all screenshots pass).
  - ./gradlew ktlintCheck detekt test passes, including the new Konsist rules.
  - The baseline lists exactly the 13 feature files, and adding a 14th fails the build.
  - :core:actions exists with tests and no actions, and nothing in the app calls it yet.
```

## What comes next

| Prompt | Scope |
| --- | --- |
| P8b | Records behind domain ports and actions (`search_transactions`, `open_records`); Records files leave the baseline |
| P8c | Add page: `log_transaction`, `edit_transaction`, `delete_transaction` through the executor; first domain events |
| P8d | Budget |
| P8e | Home |
| P8f | Accounts, Categories, Settings, Analysis, Onboarding; baseline ends empty |
| P8g | Lilac theme, AI tokens, Records filter chips |
