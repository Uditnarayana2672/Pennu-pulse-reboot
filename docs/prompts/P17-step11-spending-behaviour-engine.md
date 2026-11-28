# Prompt 17 — Phase 2, step 11: Spending Behaviour Engine and Diagnose Overspending

Branch: `Penny-Pulse-Phase-2-Step-11`, cut from `Penny-Pulse-Phase-2-Step-10` after P16a part H is recorded.
Order with P16b (decided 27 Nov): P16a H → **P17 parts A–F** → P16b parts G and I (sessions, memory; H if P16b Phase 0 says it can’t wait; changed 28 Nov) → **P17 parts G–I** →
rest of P16b. Never build P16b and P17 migrations on parallel branches.

**Design source (source of truth):** the vault's `09 Design/LLD/LLD 23 Spending Behaviour Engine and Diagnose
Overspending.md` (version 1.0, **decided 27 Nov**, all §16 decisions approved, SB1–SB14). It builds on LLD 22 (hybrid
loop, playbooks v2); LLD 23 wins where they differ for spending analysis.

**Tool-neutral.** Runs in Codex, Antigravity or Claude Code.
- "In parallel" = at once with subagents, otherwise one after another.
- "STOP" = end the session and wait for Udit. Never decide a STOP item alone.
- Vault (read only, never edit): `/Users/lapify/My Drive/Vault/Penny pulse Vault`.

**One prompt, several sessions.** Phase 0, then ONE part per session. At the end of each part:
1. Commit "P17 part X".
2. Write "P17 next part: Y" in `docs/progress.md`.
3. Udit starts a fresh session and pastes this prompt again.

```
Read docs/progress.md first.
  - If it does not show "P16a done", STOP and tell Udit.
  - If it names "P17 next part: G" or later and does not show "P16b part I done", STOP and tell Udit.
  - If it names "P17 next part: X", skip Phase 0 and run part X only.
Then read AGENTS.md (or CLAUDE.md), docs/architecture.md (ADR-01, ADR-02, ADR-17..19 and the step-10 ADR),
docs/formats/README.md, docs/formats/config.md, docs/formats/action-names.txt, docs/server.md,
docs/prompts/P16a-step10a-agent-loop.md (how step 10 was built), design/ai-trace/README.md,
and from the vault:
  09 Design/LLD/LLD 23 Spending Behaviour Engine and Diagnose Overspending.md   (all of it; this prompt)
  09 Design/LLD/LLD 22.md            (§4 lanes, §6 playbooks, §7 loop, §8 tools, §9.3 snapshot, §12 ask card, §17)
  09 Design/LLD/LLD 02 Data Model.md, LLD 04 Action Registry.md, LLD 07 Proposals and Review.md,
  LLD 09 Privacy Floor and Placeholders.md, LLD 11 Chat and Visuals.md, LLD 12 SMS Reader.md, LLD 16 Backup and Restore.md
  09 Design/THEME.md
  02 Principles/App Computes AI Explains.md, Least Friction.md
  07 Decisions/Decision Log.md (latest entries)
Plan first.

GOAL
  Penny answers spending questions the way a careful analyst who knows this user would. "How much did I spend
  on 27 Dec?" is instant. "Where did I overspend apart from EMI, why, and will I make it to month-end?" gets the
  overrun, the day and entries behind it, the 1–2 best-evidenced explanations (habits, add-on purchases, small
  leaks, one-off occasions, frequency vs price), a month-end forecast with a chart, and — only if asked — feasible
  changes within the user's flexibility. Every number is computed on the phone by the behaviour engine. The full
  answer exists before any model call; the model only merges and polishes. Wording never outruns evidence.

NAMED CONSTRAINTS
  S11-C1  One engine (SB1). All behaviour maths lives in :core:domain/behaviour (pure Kotlin, Long money, injected
          Clock/ZoneId, no android.*). Playbooks, tools and UI read Findings; nothing re-implements the maths.
  S11-C2  Code finds, AI explains (SB2). The model never writes a money number (HL5, refs only), a count, a date or
          a ranking that is not in a Finding.
  S11-C3  Template first (SB3). Every finding type has a sentence template in en, hi-Latn, hi. With zero model
          turns the answer is complete. Offline, locked, out of allowance, timeout or guard failure → that answer.
          "I couldn't finish checking this" must never show when any step produced a finding.
  S11-C4  Evidence ladder + claim guard (SB4, LLD 23 §5.10). Each Finding carries level and allowedClaims; the claim
          guard rejects place, purpose, item, sequence, causation and judgment words no cited finding allows. One
          rewrite, then the template.
  S11-C5  Time evidence (SB5, §4.1). Never fabricate a time. No more 12:00 stamping. Totals never depend on time.
  S11-C6  Spend nature (SB6, §4.3). Committed spend is "paid" or "due", never "over pace". Each entry is in exactly
          one forecast bucket (committed > occasion > routine > ordinary).
  S11-C7  Routine thresholds (SB7, §5.3) and coverage (SB8, §4.5) exactly as LLD 23, all numbers in signed config
          `behaviour.*` with these defaults; tests at every boundary.
  S11-C8  Forecast (SB9, §6): from today; actuals + unpaid commitments on due dates + routines + residual + recurring
          occasions; thin data → no projection. Chart and text read the same ForecastResult.
  S11-C9  Flexibility (SB10, §7): never ask during a diagnosis; one ask only when the user asks for actions and the
          candidate's flexibility is unknown; `spend_preference` usual vs period; ADR-02 gets exactly the approved line.
  S11-C10 Links (SB11, §4.4): personal cost via confirmed `txn_link`s only; candidates never change numbers.
  S11-C11 Question frame (SB12, §8.1) survives follow-ups in session state; exclusions apply before ranking.
  S11-C12 Extensible detectors (SB13): `PatternDetector` interface; adding one = detector + finding template ×3
          languages + golden cases, no loop or other-detector change.
  S11-C13 Reuse, don't replace: AgentLoop, PlaybookRunner, LaneSelector, ToolCatalog, ContextBuilder, PrivacyFloor,
          NumberGuard, TraceRecorder, ActionExecutor, review form, ask card. A new method on a shared port = STOP.
  S11-C14 Room: only the approved changes (LLD 23 §10), one migration per part that needs it, schema JSON committed,
          migration test, backup format bump if needed with old backups restoring (CLAUDE.md rule 8). Anything else: STOP.
  S11-C15 UI: the forecast chart (LINE variant "forecast", frozen-format bump) and the review-row time line need
          Udit's approved comp before building (LLD 23 §6.4, §4.1). No other new component.
  S11-C16 Privacy (§12): notes as typed (HL28); person-like payees {Pn}; entry/link/evidence ids never leave the phone.
  S11-C17 v1/v2 compatibility: old playbook files keep loading; `overspend_why` and `budget_tight` v1 stay for old
          phones; new phones route to `diagnose_spending` (SB14).
  S11-C18 Do not deploy hosted services or publish signed config yourself; write the exact commands for Udit.

PHASE 0 — research, then STOP for Udit
  In parallel, read and report:
    a. Every path that creates or edits a txn (keypad, voice result form, review list, edit, SMS stub, restore,
       import) and how occurred_at / occurred_on_local / created_at are set today; confirm the 12:00 stamping.
    b. Budget board pace (`BudgetBoardReader` figures) and every reader of budget_pace / over_pace; the v1→v2
       conversion of `budget_tight` (`only: over_pace`) and why it fails the tool card.
    c. RecurringDetector, BudgetBasis spikes, recurring table, category template keys: what can seed commitments.
    d. habit_log (zero_spend_confirmed, logged), streak, SMS reader status (LLD 12): what coverage can use today.
    e. Visual formats (VisualKind LINE), renderer, records navigation with filters (for evidence chips).
    f. Session/follow-up state today (ConversationState, grouped questions, "Tell me more") and where a frame lives.
    g. Normaliser: daypart words in en/hi-Latn/hi; date phrases needed by the frame ("first 20 days", weekends).
    h. Relay/loop timing: where the Free 20 s wall clock starts; how to count loop time only (decision 11).
  Report in docs/progress.md under "P17 Phase 0", with: the exact Room columns/tables and migration version, the
  config `behaviour.*` block, the commitment template keys found, and screenshots/sketches for the two UI items.
  Questions for Udit:
    Q1 Migration plan(s) and version numbers OK?
    Q2 Forecast chart comp and review-row time line comp (attach images).
    Q3 Commitment template keys actually present in the category templates.
    Q4 Anything in a–h that contradicts LLD 23.
  STOP.

PART A — Fixes that don't need the engine (LLD 23 §11.1)
  - budget_pace accepts `only` (over_pace | all) or the v1→v2 conversion maps it; add a test that every shipped
    v1 and v2 step validates against its tool card.
  - Committed categories (S11-C6, seeded list from Q3 + flexibility 1 + recurring link) show paid / due, not %-of-
    period pace, on the Budget screen and in budget_pace; over_pace_categories skips them.
  - AgentLoop.finish: when any step succeeded, render its facts/template, never the bare "couldn't finish" line.
  - Free wall clock counts loop time only (decision 11).
  - Tests: EMI paid on day 1 is "paid", not over; budget_tight → Tell me more works; timeout after a successful read
    shows the read.

PART B — Time evidence (LLD 23 §4.1)
  - Migration: txn.time_basis, time_window_min, daypart, source_at, logging_session_id; backfill per the §4.1 table.
  - TransactionRepository and every path from Phase 0 a: no 12:00 stamping; basis set per row of the §4.1 table;
    logging sessions (entries saved within 3 min); user edits are authoritative.
  - Normaliser: daypart words and "just paid" / "around 1" / "yesterday around 1" in en, hi-Latn, hi.
  - SMS boundary: parser output carries bank time and arrival; a delayed alert keeps its own date (midnight case).
    No new inbox reader.
  - Review row / edit screen time line per the approved comp.
  - Backup/restore round-trips the new columns; old backups restore with basis unknown.
  - Tests: every §4.1 row; same ₹215 across three capture paths; midnight alert; time-zone change keeps dates.

PART C — Engine core and the simple asks
  - :core:domain/behaviour: Coverage (§4.5), SpendNature + commitments (§4.3), Finding (§5.2), QuestionFrame (§8.1),
    BehaviourEngine.analyse; profile cache invalidated like the money snapshot.
  - Skills (READ, tool cards with returns): overrun_status, diagnose_spending for TOTAL, RANK, PEAK_DAY,
    BIGGEST_ENTRY, OVERRUN, WHEN; exclusions before ranking; ties; daily totals = sum per day.
  - Templates ×3 languages for these finding types.
  - Tests: ranking with exclusions (EMI on budget, third highest without EMI, largest overrun); daily aggregation
    (3×₹600 beats ₹1,500); DS-01..DS-10; year ambiguity; budget periods not calendar months; 150 ms on 1,500 rows.

PART D — Detectors, change decomposer, claim guard
  - Routine (§5.3: keys, windows ±45 learned, amount split, day type, frequency over observed days, dormancy),
    add-on (§5.4), small leak (§5.5), occasion + cross-category cluster + similar past occasions (§5.6), change
    decomposer with reconciliation (§5.7), repayment candidates (§5.8, read-only until part H), drift and data-quality
    (§5.9). All thresholds from config `behaviour.*`.
  - Claim guard (§5.10) with per-language word lists in config, next to the number guard.
  - Templates ×3 for every finding type.
  - Tests: lunch ₹1,440 → ₹1,650 (+₹210, 14 payments / 8 days, no item, no "office"); Church Street (₹600 over,
    ₹5,600 without dinner, "same day" only when date-only); Hyderabad ticket without dates → no attribution; routine
    boundaries (2 days no, 5 of 10 half rate, burst = occasion, stale = dormant, 9 pm batch logging = no time claim);
    property: contributions + residual = Δ.

PART E — Forecast and chart
  - Forecaster (§6.1–6.2) with ranges; what-ifs (skip k of a routine, one more occasion, exclude an occasion).
  - LINE variant "forecast" (frozen-format bump, fixtures in docs/formats/) per the approved comp; accessible summary.
  - Tests: ₹29,500 / ₹500 left / what-if ₹32,500; Food ₹9,280 / ₹8,980 / ₹8,680 with ₹680 gap; small leaks ₹675 →
    ₹1,215 (15% of budget); thin data → no projection; chart end = text end; each entry in one bucket.

PART F — Playbook diagnose_spending and harness integration
  - Playbook v2 file per LLD 23 §8.3 (mode explain); routing per §8.2 lanes; v1 compatibility (S11-C17).
  - Answer build per §8.5 (lead, where/when, why, outlook, action-if-asked); local answer rendered first, model
    polish replaces it only if guards pass.
  - Frame in session state; follow-ups per §8.6 ("Tell me more", weekends, without that dinner, third highest,
    pattern or one bad week); multi-question sections keep their own results (LLD 22 §7.7).
  - Evidence chips open Records filtered to the entries.
  - Money snapshot gains top routine, committed paid/due, coverage (§11.4).
  - Tests: follow-up chain from LLD 23 §14; provider failure after local reads keeps the answer; 3-question message
    with affordability and plan_budget goals; golden questions ≥ 40 per language for this playbook.
  At the end of part F: write "P17 next part: G (after P16b part I)".

PART G — Flexibility, labels, suggestions (needs P16b part I)
  - spend_preference (usual / period), behaviour_label, behaviour_dismissal; labels and preferences appear in the
    P16b "Things Penny knows" screen as their own kinds; ADR-02 line added.
  - Ask flow §7.2 in the ask card; CUT ask type; suggestions §7.3 (code-computed savings, remaining gap); proposals
    set_spend_preference, confirm_label, dismiss_finding via the review form.
  - "Call these office lunch?" label question once per pattern, only when the user asks about the pattern.
  - Tests: no ask during diagnosis; one ask on "what can I do"; protect this month expires; usual carries forward;
    protected categories never suggested; existing overrides not migrated.

PART H — Links: refunds, repayments, splits
  - txn_link migration; confirm_link proposal; personal cost / paid / recovered / still owed (§4.4); cross-period;
    repayments excluded from income analyses; candidate chips only on relevant questions.
  - Tests: ₹4,000 − ₹2,500 = ₹1,500; unconfirmed credit changes nothing; partial and multi-person; December
    settlement of November dinner.

PART I — Golden set, metrics, phone test, docs
  - All LLD 23 §14 fixtures as named tests (DS-01..DS-26 included); property tests; recorded-model replay.
  - Metrics (internal builds): findings shown, claim-guard rewrites, asks shown vs avoided, local-only answers,
    dismissals per detector.
  - I1 Write docs/test-plans/P17-part-I.md (phone flows: the three demos — ₹210 lunch increase, Church Street,
    ₹680 gap — plus follow-up chain, offline, locked, Free timeout, Hinglish and Hindi), then STOP for Udit.
  - I2 After results: ADR for the behaviour engine; docs/progress.md; the deploy/config-publish commands for Udit;
    vault notes to update (list only). Write "P17 done".

DEFINITION OF DONE
  - Every LLD 23 §14 fixture, DS row and §5.3 boundary has a named passing test.
  - Golden set for diagnose_spending passes at the Phase 0 bar (proposed 90% frame + playbook, 0 forbidden claims).
  - ./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal assembleRelease,
    deno task check, deno task test, supabase test db, tools/check_tokens.sh, scripts/check-no-sample-data.sh green.
  - Part I run by Udit, results recorded.
```
