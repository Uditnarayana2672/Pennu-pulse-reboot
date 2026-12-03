# Prompt 19 — Affordability Agent ("Buy or Wait?"), staged for GitHub Copilot

**Design source (source of truth):** the vault's `09 Design/LLD/LLD 24 Affordability Agent.md` (v1.1, **decided
3 Dec 2026**, AF1–AF25, guardrails G1–G7). It builds on LLD 22 (hybrid loop, ask card, ModelRouter, refs) and LLD 23
(behaviour engine, forecast chart, claim guard). Where they differ for affordability, LLD 24 wins.

**Prerequisite:** P18 (Debt categories with schedules) merged. Debt schedules are the engine's main commitment source.

**Tool:** GitHub Copilot, agent mode in VS Code, with the workspace that holds both repos and the Penny Pulse Vault.
`.github/copilot-instructions.md` and `CLAUDE.md` apply to every chat.

---

## How to run this with Copilot

1. **One part per chat.** Start a new chat for every part. Paste the **Context block** (below), then the part's block.
   Copilot keeps far less in mind than a long session, so never run two parts in one chat.
2. **Attach the context explicitly.** In the chat, add the files the part lists with `#file` (or drag them in), and the
   LLD 24 sections it names. Don't rely on Copilot finding them.
3. **Plan first.** Every part starts with "Plan, then wait for my OK". Read the plan; reply "go" or correct it.
4. **STOP means stop.** When a part says STOP, Copilot ends its turn and waits for Udit. It never decides a STOP item.
5. **Review in a separate chat.** After each part, open a fresh chat and paste the **Review block** (end of this file)
   with the part letter. Fix what it finds in the build chat (or a new one with the **Fix block**).
6. **Commit and record.** Each part ends with commit "P19 part X" and the line "P19 next part: Y" in `docs/progress.md`.
7. **Model choice in Copilot:** use the strongest reasoning model available for parts A, B and C (the maths); any
   capable model for D–G.

---

## Context block (paste at the top of every part's chat)

```
You are building the Affordability Agent for Penny Pulse (Android, Kotlin, local-first).

READ FIRST, every chat:
  - CLAUDE.md and AGENTS.md (rules; they apply to you)
  - docs/progress.md (what is built; find "P19 next part")
  - Vault: 09 Design/LLD/LLD 24 Affordability Agent.md (the sections this part names; it is the source of truth)
  - docs/prompts/P19-affordability-agent-copilot.md (this file: the named constraints and your part)

CODE MAP (look here before writing anything new):
  Domain (pure Kotlin):  android/core/domain/src/main/kotlin/app/pennypulse/domain/
                          affordability/  ← new package for this feature
                          behaviour/      ← Commitments, CutPlan, Forecaster, RecurringBills, KindPace, Finding,
                                            SpendPreference, Coverage (LLD 23) — reuse, don't duplicate
                          budget/ money/ period/ accounts/ settings/ port/
  AI harness:            android/core/ai/src/main/kotlin/app/pennypulse/core/ai/
                          harness/ (LaneSelector, Router, AskResolver, AskBack, TraceRecorder, RouteCatalog)
                          playbook/ (PlaybookRunner, PlaybookLibrary, SlotResolver)
                          loop/ (AgentLoop, TaskLedger, TurnValidator)
                          tools/ (ToolCatalog, BehaviourTools, PlanTools, ReadDefinitions)
                          privacy/ (NumberGuard, ClaimGuard, PrivacyFloor, TokenTable, PeopleMasker)
                          context/ models/ prepare/ workflow/
  Data adapters:         android/core/data, android/core/database (feature modules must not import these)
  Chat UI:               android/feature/chat
  Shipped content:       android/app/src/main/assets/content/bundled.json (playbooks, templates, config)
  Formats:               docs/formats/ (frozen formats, action-names.txt)
  Server:                server/supabase/functions/ai-converse (purposes), docs/server.md

NAMED CONSTRAINTS (from LLD 24; quote the ID when you apply one):
  AF-C1  App computes, AI explains. Every money number, date, ranking and verdict comes from
         domain/affordability. A model never writes a money number (refs only, LLD 22 HL5).
  AF-C2  Pure domain: no android.*, Room or Compose in domain/affordability. Long minor units; the tokens "Double" and
         "Float" never appear in money code. Time from an injected Clock and ZoneId.
  AF-C3  Reuse, don't replace: LaneSelector, PlaybookRunner, ToolCatalog, AskResolver, ask card, NumberGuard,
         ClaimGuard, TraceRecorder, ActionExecutor, review form, the LLD 23 forecast chart, behaviour Commitments /
         CutPlan / KindPace where they fit. A new method on a shared port = STOP.
  AF-C4  Deterministic: same input → same Decision. No randomness, no wall-clock reads inside the engine.
  AF-C5  Template first: every answer section exists in code-built templates (en, hi-Latn, hi) before any model call.
  AF-C6  The engine decides when and what to ask (fact schemas + value-of-information test); a model only words asks
         inside the validated ask schema (LLD 24 §7).
  AF-C7  Every value in LLD 24 §10 lives in signed config `afford.*` with those defaults; none hard-coded.
  AF-C8  Every write (anchors, profile, limits, goal, wishlist, debt) is a proposal the user saves, through
         ActionExecutor, in one Room transaction where it touches more than one row.
  AF-C9  Privacy: balances, income, cushion, commitments and goal amounts leave the phone only as refs; people as {Pn}.
  AF-C10 Room change, new dependency, new UI component not in the comp, frozen-format bump, server deploy: STOP and ask.
         For server changes, write the exact deploy commands for Udit; never deploy yourself.
  AF-C11 Tests are named after LLD 24 IDs (AF-E.., G1–G7, N-numbers). Build and checks green before any commit.

WORK STYLE:
  - Plan first: list files to add/change, mapped to LLD 24 node IDs, and the tests. Wait for my OK.
  - Small steps; run the relevant module tests after each step:
      ./gradlew :core:domain:test   ./gradlew :core:ai:test   ./gradlew :feature:chat:test
  - Before the commit: ./gradlew ktlintCheck detekt test, tools/check_tokens.sh, scripts/check-no-sample-data.sh
    (and verifyRoborazziDebug when UI changed).
  - If LLD 24 and the code disagree, or LLD 24 is silent, STOP and ask. Never guess.
```

---

## Phase 0 — Research and map (read only), then STOP

```
Context block above, then:

PART: Phase 0. Read only. Change no code.

1. Check docs/progress.md:
   - "P18 done" must be present. If not, STOP and tell Udit.
   - Note the current branch and the Room schema version. Then cut branch `Penny-Pulse-Affordability` from the branch
     that contains P18 (ask Udit if unsure).
2. Read LLD 24 fully (all sections), then LLD 22 §4–§9, §12, §17 and LLD 23 §4.3, §5.10, §5.11, §6.
3. Map every LLD 24 node (N0–N35) to existing code. For each: "exists (file, function)", "extend (what)" or "new".
   Look especially at:
     a. behaviour/Commitments.kt, RecurringBills.kt: can they feed N7, or do we need CommitmentsSource adapters?
     b. behaviour/CutPlan.kt: how close is it to N27 (flex ≥ 4, ≤ 3 changes, reduce before stop)?
     c. behaviour/Forecaster.kt, ForecastModel.kt: what N16 can reuse (spending per day, kinds, spikes); confirm the
        forecast chart (LINE "forecast") exists for reuse in part F.
     d. Accounts: derived balances, balance anchors and their dates, liability (card) accounts, is there a due day?
     e. Debt schedules from P18 (table, repository, domain types).
     f. Goals, wishlist: do the tables exist in Room? Emergency-fund goal? Cushion setting?
     g. Profile: salary day, "last day of month" option (LLD 24 §20 item 15), income.
     h. Harness: where `can_i_spend` / `affordability_band` live; how LaneSelector routes them; RouteCatalog.
     i. Understanding: where slots like payment hints would be added (local model output vs cloud understand prompt);
        whether new slots need a frozen-format bump or a prompt version on the server.
     j. Ask card: does it support `form` and `confirm_facts` kinds, multi-select, typed inputs (amount, date, percent)?
     k. Server ai-converse: how purposes are declared; what adding `afford_ask` and `afford_write` needs.
     l. Signed config: where `afford.*` would go; how config defaults are tested.
4. Golden data: ask Udit for the HackerRank "Buy or Wait?" dataset (sample_requests.csv and the supporting CSVs) to
   place under tests/fixtures/affordability/hackathon/. Propose how to convert the sample rows into engine fixtures
   (FinancialState + AffordRequest → expected 7 outputs), skipping rows whose facts only exist in images.
5. Write all findings in docs/progress.md under "P19 Phase 0":
   - the node → code map (table),
   - Room changes needed (if any) with a migration plan and version number,
   - config block `afford.*` as JSON with LLD 24 §10 defaults,
   - UI components needed that the comp doesn't show (facts card form, EMI offer form, cut picker, option table,
     manual "Can I afford?" sheet) with a sketch or description each,
   - server changes (purposes, schemas) and the deploy commands,
   - risks.

QUESTIONS FOR UDIT (put them at the end):
  Q1 Room changes (card due day, goal, wishlist, cushion) and migration plan OK?
  Q2 Reuse plan for behaviour Commitments / CutPlan / Forecaster OK?
  Q3 UI sketches OK (attach)? Where does the manual "Can I afford?" sheet live: Home card or long-press on +?
  Q4 Understanding: new payment-hint slots via the cloud understand prompt first, local model later?
  Q5 Hackathon dataset location and fixture plan OK?
  Q6 Anything in LLD 24 that contradicts the code?

STOP.
```

---

## Part A — Engine core: state, projection, solver

```
Context block above, then:

PART A. LLD 24 sections: §5 (contracts), §6 N5–N11 and N15–N17, §10, §14.
Prerequisite: Phase 0 answered by Udit (read his answers in docs/progress.md). If Q1 or Q2 is unanswered, STOP.
If Q1 approved a Room change, do that migration first (schema JSON, migration test, backup rule) as its own commit.

BUILD (domain/affordability, pure Kotlin):
  - Contracts from §5: AffordRequest, FinancialState, Commitment (sealed), CashEvent, Projection, Grade, Assumption,
    NeedItem (no PlanOption/Decision yet beyond what A needs).
  - CommitmentsSource port + adapters in :core:data: DebtScheduleSource (P18), BudgetCommittedSource,
    CardDueSource, UserConfirmedSource; dedup rules (N7).
  - SpendingModeler (N8): max(limit, pace) for current period, max(limit, 3-period avg) later, spikes excluded
    (spikeMultiple), lumpy kinds via behaviour KindPace, unlogged residual from capture rate (captureRateFloor),
    daily spread.
  - IncomeModeler (N9): confirmed salary events, clamp to month end, "already received" rule (≥ 80%), no pending
    credits, scenario income only as ScenarioEvent.
  - OpeningPosition (N10): bank + cash + wallet, minus pending To-review expenses, minus reserved goal money except the
    emergency fund and a goal linked to the purchase.
  - Cushion (N11): settings → emergency fund → default (1 month of committed + essential), with assumption + grade drop;
    emergency requests evaluate with cushion 0.
  - StateBuilder: reads everything once into FactsSnapshot with dataVersion.
  - Horizon (N15), CashProjector (N16: undated commitments front-loaded to their period's salary event; variable
    spending spread daily), HeadroomSolver (N17: B, h, suffix-minimum M; safe today; single payment on t; earliest t*;
    schedule test M(tⱼ) ≥ cumulative; lowest point; EMI envelope m*(n)).

TESTS (named):
  - N17 maths: safe today = clamp(M(0)); t*; schedule test equals a brute-force day-by-day check on 200 random
    schedules (property test, fixed seed); partial second date == t*.
  - Properties: 0 ≤ safe ≤ amount; more opening never lowers safe; adding income never lowers safe; adding a
    commitment never raises it.
  - AF-E21, E22, E26–E28, E32–E35, E38, E39 from §11.2.
  - LLD 24 §12 worked example 1 (laptop): M(0) = 4,800; t* = 1 Jan; lowest ₹19,800 on 31 Dec — exact.
  - LLD 24 §12 example 2 (₹1,20,000): M(0) = 86,800.
  - Hackathon fixtures that only need parts A–B are added in part B.
  - Performance: evaluate state + projection < 30 ms for 2,000 transactions (JVM test with a budget, not flaky).

DONE WHEN: all tests green; checks green; docs/progress.md "P19 part A done", "P19 next part: B"; commit "P19 part A".
```

---

## Part B — Options, guardrails, EMI maths, ranking, decision

```
Context block above, then:

PART B. LLD 24 sections: §0 AF9–AF11, AF14, AF22, AF24, AF25; §6 N18–N21, N28; §6 N19 guardrail table and cost inputs;
§10; §11.3 and §11.5; §12.

BUILD (domain/affordability):
  - EmiMath: EMI formula; IRR / effective yearly rate from real cash flows; GST 18% on card-EMI interest and fees
    (incl. the interest inside no-cost card EMIs, estimated with assumedCardRate when unknown); default fee; envelope
    rates. No Double/Float: use Long minor units and a fixed-point or BigDecimal approach inside EmiMath only, with
    rounding rules written down and tested.
  - OptionGenerator (N18): FULL_NOW, WAIT_FULL (with priceLater), PARTIAL, EMI_OFFER_i, EMI_ENVELOPE, CARD_FLOAT,
    CUTS_* (hook only; optimiser in C), USE_CUSHION, NOT_RECOMMENDED; bundles (together + each alone); recurring
    requests. ALL options are always built, whatever the preference.
  - Guardrails (N19): G1–G7 exactly as the table, values from config; G7 rejects only if the user also accepts full
    payment (AF24); emergency rules.
  - StressTester (N20): salary +3 days (undated commitments move with salary), essentials +10%.
  - Ranker (N21): only accepted methods recommendable (AF22); hackathon order + stress + offer id.
  - DecisionAssembler (N28): status mapping, earliestFullDate without preferences, amountSafeToPay before cuts, AF25
    table ("has the money but wants EMI"), "EMI only and none passes" path, ConfidenceGrader A–D with assumptions.
  - Hackathon golden fixtures (Phase 0 plan): converter + tests matching all 7 outputs.

TESTS (named): every G1–G7 boundary (just under / at / just over); AF-E40–E50; AF-E80–E87; §12 example 1 end to end
(EMI 6 × 7,825 recommended, tight under stress, grade B); §12 example 2 (AF25); EmiMath against known schedules
(e.g. ₹45,000, 6 months, 16% → the standard EMI) and IRR of a no-cost offer with fee + GST; determinism (same input →
identical Decision); the hackathon set.

DONE WHEN: all green; progress "P19 part B done", "P19 next part: C"; commit "P19 part B".
```

---

## Part C — Questions engine and cut optimiser

```
Context block above, then:

PART C. LLD 24 sections: §7 (all), §6 N2–N4 (domain parts), N6, N12, N22, N26–N27; §10 ask.* and cut.*; §11.1, §11.5.

BUILD (domain/affordability):
  - FactSchemas (§7.2): common, EMI offer, long loan, travel, education fees, family transfer, debt repayment,
    emergency, recurring, investment contribution. Each fact: lookup order, required, safer default, VOI range,
    answer type and valid range.
  - Freshness and quality checks (N6) producing NeedItems.
  - VoiTester (§7.3): evaluate at both ends of the range; skip if status, method, plan and guardrail results match;
    otherwise rank by impact; required facts bypass; cap 3 (facts card = 1, form = 1); SILENT mode = no asks.
  - NeedPlanner + DialoguePlanner (N12, N22): the state machine in N22 as pure code returning the next AskSpec
    (fact, kind, candidates, reason code) or "report".
  - ConsistencyChecks (§7.5): EMI monthly × months < price, implied rate bounds, no-cost mismatch, salary day clamp,
    range checks with the likely fix.
  - Request normalisation helpers (N2, domain side): amount ranges → upper bound, "+ delivery" sums, deadline rules,
    type → partialEligible, payment-strength → methodsAccepted table (AF22), tier (N4).
  - CutOptimiser (N27): reuse behaviour/CutPlan if Phase 0 approved; greedy, flex 5 then 4, reduce before stop,
    ≤ 3 changes, never below spent; live re-run API for the picker (< 50 ms).

TESTS (named): §7.8 three question paths (expected asks AND expected non-asks); VOI skips a fee for a rich user and
asks it for a user on the edge; consistency checks at each boundary; AF-E01–E05, E08–E09, E62, E86, E88–E93; cut
optimiser minimality on fixtures; SILENT mode never asks.

DONE WHEN: all green; progress "P19 part C done", "P19 next part: D"; commit "P19 part C".
```

---

## Part D — Insight pack, report templates, tools, playbook, routing

```
Context block above, then:

PART D. LLD 24 sections: §3, §6 N0–N1, N4, N29–N30, §8, §9, §13, §15; LLD 22 §4, §6, §8.

BUILD:
  - InsightBuilder (N29, domain): shortfall waterfall, binding day, what-would-change-it, everyday-terms impact,
    month-by-month balances, goal and cushion impact, habit levers from behaviour Findings (allowed claims only),
    past outcome hook, assumptions + grade, comparisons. Money as refs.
  - Layered report templates (N30) in en, hi-Latn, hi in bundled content: verdict, why, when-in-full, options rows,
    risks, what changes it, next steps, confidence. Sections with nothing true are omitted.
  - Tools/skills with cards (LLD 22 §8.2 "returns" style): afford_check, afford_scenario, emi_envelope, offer_check,
    cut_plan. Register in ToolCatalog; facts + data + refs.
  - Playbook afford_purchase (format v2) in bundled content: open step afford_check; agent.mode = explain;
    mayAsk = false (asks come from the DialoguePlanner); mayPropose = set_budget, create_goal, add_wishlist,
    create_debt; template tmpl.afford.*.
  - Routing: T0 via existing safe_to_spend (L1 template); T1/T2 → afford_purchase (L2). Replace affordability_band
    and can_i_spend above T0 (keep v1 files loading for old phones, like S11-C17).
  - Preflight additions (N0): locked → unlock line; distress → existing calm template; security purchase → refusal of
    "which", offer contribution check.
  - Understanding (N1): payment hints with strength and offer candidate ids per Phase 0 Q4 (cloud understand prompt
    version bump on the server: write deploy commands; local model unchanged).
  - Trace lines (§15) through TraceRecorder.

TESTS: routing table (T0/T1/T2); playbook loads and validates against its tool cards; template-only answers complete
for §12 examples with zero model calls; privacy canaries (balance, income, cushion, goal amount never in an outbound
body); golden understanding cases for payment strength (en, hi-Latn, hi: "only on EMI", "EMI options?", "no EMI").

DONE WHEN: all green; progress "P19 part D done", "P19 next part: E"; commit "P19 part D".
```

---

## Part E — Asks in the chat: composer, forms, facts card, dialogue

```
Context block above, then:

PART E. LLD 24 sections: §7.4–§7.7, §6 N12–N14, N22–N27; LLD 22 §12.
STOP first if Phase 0 Q3 (UI sketches) isn't approved for the facts card, EMI offer form and cut picker.

BUILD:
  - Ask composer client (cloud.small, purpose `afford_ask`, refs only, not counted, same request id, several asks in
    one call) + AskValidator (§7.4 rules) + template fallback (en, hi-Latn, hi). Offline / locked / no allowance →
    templates only.
  - Server purpose `afford_ask` in ai-converse with its schema and tests; deploy commands for Udit (don't deploy).
  - Ask card kinds `form` and `confirm_facts` if Phase 0 showed they're missing (approved UI only); typed inputs:
    amount, date, percent; multi-select parsing ("both", "all").
  - Facts card (N13) with Save cards; writes via ActionExecutor (N14): new balance anchors, profile income, salary-day
    change through the existing rule, debt proposal pre-filled (P18 form), card due day.
  - EMI offer form (N25) with consistency checks before use; envelope + store checklist when there's no offer.
  - Method ask (N23), partial ask (N24), need dialogue (N26), cut picker with live re-run (N27) and its proposals.
  - Case re-run after every answer; no fact asked twice in a case.

TESTS: each ask kind renders and resolves (tap, typed, spoken text through AskResolver); validator rejects an option
with an invented number, > 5 options, multi-select on exclusive options; fallback to templates; Save card Yes/No paths;
§7.8 paths end to end with a fake model; AF-E60–E62, E90–E93; Roborazzi for new UI in all five themes.

DONE WHEN: all green; pixel review done for new UI; progress "P19 part E done", "P19 next part: F"; commit "P19 part E".
```

---

## Part F — Writer, Tell me more, report card, proposals, follow-ups

```
Context block above, then:

PART F. LLD 24 sections: §0 AF18–AF21, AF25; §6 N28–N35; §8; §12 (the rich answer text).

BUILD:
  - Writer (N31): server purpose `afford_write` (cloud.small, refs only), length by tier from config, input = insight
    pack + report skeleton + memory tone lines; never changes verdict, method, numbers, dates or ranking.
  - Guards (N32): NumberGuard + ClaimGuard reused; add verdict guard and wording guard; one rewrite, then the
    code-built report.
  - Tell me more (N31b, Pro/Max via the feature gate): AgentLoop read-only (mayAsk = false, mayPropose = false),
    tools query_ledger + behaviour findings + category_trend + goal progress, max 2 turns; verdict locked from the case.
  - Report card UI: verdict, sections, option table, forecast chart reuse (LINE "forecast") with cushion line and
    payment markers, confidence line; follow-up chips.
  - Proposals (N33): wishlist with reminder, goal from cuts, debt from an accepted EMI ("I took the EMI"), limit changes
    from cuts — only those whose tables exist per Phase 0.
  - Affordability Case in session state (N34): follow-ups map to case changes and re-run the engine; dataVersion bump
    → "Numbers updated".

TESTS: §12 example 1 and 2 answers contain the waterfall, earliest full date, every eligible option with cost, and the
risk line (example 1); writer output that changes a number/verdict is rejected and the template stands; Tell me more
can't change the verdict; follow-up "what if ₹40k?" re-runs with no new use; AF-E63–E70; server tests for both
purposes.

DONE WHEN: all green; pixel review done; progress "P19 part F done", "P19 next part: G"; commit "P19 part F".
```

---

## Part G — Manual sheet, advice log, metrics, silent mode

```
Context block above, then:

PART G. LLD 24 sections: §0 AF16–AF17; §6 N35; §15; §16.

BUILD:
  - Manual "Can I afford?" sheet (AF17) at the entry point Udit chose in Phase 0 Q3: amount + by when (+ optional EMI
    offer) → the same engine and report card; zero cloud.
  - Advice log + outcome (N35): link a later matching expense (category, ±5%, ≤ 45 days); past outcome feeds the
    insight pack.
  - Metrics (internal builds, anonymous): verdict mix, asks shown vs skipped by VOI, grades, plans accepted, outcomes,
    writer rejections, evaluate time.
  - Silent-mode API (AF16) for the future checkout warning: evaluate(request, mode = SILENT) → verdict + one line;
    no UI in this part.

TESTS: sheet flows offline and on Free with 0 uses; outcome linking edge cases; silent mode never asks.

DONE WHEN: all green; progress "P19 part G done", "P19 next part: H"; commit "P19 part G".
```

---

## Part H — Golden set, phone test, docs

```
Context block above, then:

PART H. LLD 24 sections: §11 (all), §14, §19.

H1:
  - Every AF-E case in §11 has a named passing test; every G1–G7 boundary; the hackathon set; properties; determinism.
  - Golden questions ≥ 40 per language (en, hi-Latn, hi) for understanding + expected asks + expected non-asks.
  - Write docs/test-plans/P19-part-H.md for Udit's phone test: the §12 laptop flow, the ₹1,20,000 EMI-only flow,
    "bike on EMI" with no offer, "education loan 8 lakh 10 years", an emergency, offline, locked, Free with 0 uses,
    Hinglish and Hindi.
  - STOP for Udit's phone test.
H2 (after the results):
  - Fix list from the phone test (one commit per fix).
  - ADR "Affordability engine: deterministic headroom solver, code-decided asks, model-written explanation".
  - docs/progress.md: "P19 done"; the server deploy and config-publish commands for Udit; the list of vault notes to
    update (LLD 00 Index line for LLD 24, Decision Log entries). Do not edit the vault.

DONE WHEN: Udit's phone test recorded; all green; commit "P19 done".
```

---

## Review block (paste in a fresh chat after each part)

```
Context block above, then:

REVIEW PART <X>. You did not write this code. Be strict.
1. Read LLD 24 sections listed for part <X> in docs/prompts/P19-affordability-agent-copilot.md and the diff of the
   "P19 part <X>" commit (git show --stat, then the files).
2. For every node and rule in those sections, report: implemented as written / differs (how) / missing.
3. Check the named constraints AF-C1–AF-C11 one by one with evidence (file:line).
4. Check tests: is every listed test present and named after its LLD 24 ID? Do they test behaviour, not the
   implementation? Any test that would pass with a wrong answer?
5. Hunt for: Double/Float in money code, LocalDate.now(), android imports in domain, hard-coded config values,
   a model writing numbers, data leaving the phone without refs, duplicated logic that behaviour/ already has.
Output a table: item · status · evidence · fix. Change no code.
```

## Fix block

```
Context block above, then:

FIX PART <X>. Here is the review table: <paste>. Fix each "differs" and "missing" row in order, smallest change first.
Re-run the module tests after each fix and the full checks at the end. Amend nothing that is already correct.
Commit "P19 part <X> fixes" and note them in docs/progress.md under the part.
```
