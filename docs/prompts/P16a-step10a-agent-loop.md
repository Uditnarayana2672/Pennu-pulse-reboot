# Prompt 16a — Phase 2, step 10a: the hybrid agent loop (tools, context, ledger, playbooks, ask card, model routing)

Branch: `Penny-Pulse-Phase-2-Step-10`, cut from `Penny-Pulse-Phase-2-Step-9-Fixes` after P15 part F.
Step 10b (P16b: sessions, history, memory, voice chat) continues on the same branch after this prompt's part H.

**Design source (source of truth):** the vault's `09 Design/LLD/LLD 22.md` (version 2.1, 25 Nov). It extends LLD 21;
LLD 22 wins wherever they differ. Step 10a = LLD 22 §23 parts A–F plus HL29 (§7.7).

**In 10a:** tool cards and `query_ledger`, ContextBuilder with the money snapshot, AgentLoop with the task ledger and
plan revision, look-before-ask, playbook v2 and `plan_budget`, several questions in one message, lanes and the open loop,
ModelRouter v1, the ask card and ask resolver, trace notes.
**Not in 10a (P16b):** sessions and chat history, the conversation window and summaries, memory and reflection, the voice
question → chat session flow, the question log. In 10a, C4 (what Penny has learned) carries learned words only, and C6
carries today's conversation turns (LLD 21 §9.3) until P16b replaces it.
**Not in step 10 at all:** knowledge/RAG (L4), connectors, `cloud.large`, proactive loops.

**Masking (decided):** identity masked (name → `{USER_NAME}`, contacts, people's names → `{P1}` if Udit approved LLD 22
§24 #2, account names, income, balances); expenses, notes and categories sent as typed.

**Tool-neutral.** Runs in Codex, Antigravity or Claude Code.
- "In parallel" = at once with subagents, otherwise one after another.
- "STOP" = end the session and wait for Udit. Never decide a STOP item alone.
- Vault (read only, never edit): `/Users/lapify/My Drive/Vault/Penny pulse Vault`.

**One prompt, several sessions.** Phase 0, then ONE part per session. At the end of each part:
1. Commit "P16a part X".
2. Write "P16a next part: Y" in `docs/progress.md`.
3. Udit starts a fresh session and pastes this prompt again.

```
Read docs/progress.md first.
  - If it does not show "P15 done", STOP and tell Udit.
  - If it names "P16a next part: X", skip Phase 0 and run part X only.
Then read AGENTS.md (or CLAUDE.md), docs/server.md, docs/architecture.md (ADR-17, 18, 19),
docs/formats/README.md, docs/formats/config.md, docs/formats/action-names.txt,
docs/prompts/P13-step7-ai-harness.md (how step 7 was built), design/ai-trace/README.md,
and from the vault:
  09 Design/LLD/LLD 22.md                              (all of it; §23 parts A–F + §7.7 are this prompt)
  09 Design/LLD/LLD 21 AI End to End.md                (§2–§11, §19)
  09 Design/LLD/LLD 09 Privacy Floor and Placeholders.md
  09 Design/LLD/LLD 04 Action Registry.md, LLD 07 Proposals and Review.md, LLD 11 Chat and Visuals.md
  09 Design/THEME.md
  02 Principles/App Computes AI Explains.md, Local-First Privacy.md, Least Friction.md
  07 Decisions/Decision Log.md (latest entries; the LLD 22 approvals)
Plan first.

GOAL
  A question that needs thinking is handled by ONE bounded agent. Code runs the playbook's
  opening steps; then the cloud model, turn by turn, reads a task ledger (goal, plan with step
  status, findings, budget left), may call allowed read tools, ask the user (only for what the
  app can't know), propose changes, revise the remaining plan, and finally answers, saying which
  goals it covered. Questions no playbook covers run the same loop with no opening steps. Several
  questions in one message share one loop and one reply. "Set my budget for next month based on
  this month" proposes limits computed by code. Logs, explicit setup, settings, navigation and
  simple reads stay on today's fast path. Every money number in answers and proposals is filled on
  the phone from refs. The trace shows each step, each note and each plan change.

NAMED CONSTRAINTS
  S10-C1  Single agent (HL15). One loop, one model per turn. No agent framework, no second agent.
  S10-C2  Fast path untouched. Harness, Router, CloudUnderstander, LocalUnderstander and the 26
          workflows keep working; existing tests stay green, except tests whose lane changes in
          part E (list them in that commit message).
  S10-C3  Lanes L0–L3 (LLD 22 §4.1). L4 is not built: app-policy questions get L0 "I can't answer
          that yet" + the policy screen link.
  S10-C4  Each model turn returns one of tools · ask · propose · expand · answer · stop, plus
          `note`, optional `plan_update`, and `covers[]` on answers (LLD 22 §7.1). Anything else is
          invalid: one retry, then fallback (§7.6).
  S10-C5  Only READ tools are offered in the loop. Writes only via `propose`, limited to the
          playbook's `mayPropose`, landing as rows in the existing review form. D and A actions are
          never offered or run from the loop.
  S10-C6  Numbers by reference (HL5) in answers AND proposal arguments. A money argument is a ref
          or a user amount candidate id; a literal number from the model is rejected.
  S10-C7  Budgets per plan from signed config (LLD 22 §7.3, plus the HL29 per-question extension),
          also enforced on the server per request id. The final turn is told it must answer.
  S10-C8  Context per LLD 22 §9.2: C1, C2, C3, C4 (learned words only in 10a), C5 snapshot, C6
          (today's turns until P16b), C7 ledger, C8, C9, C11. C10 is not built. Order fixed; trimming
          order §9.4. Tool results never enter the conversation history.
  S10-C9  Privacy floor on every call (HL28). The outbound lint blocks any call that contains a core
          value, the user's name, a people name from the token table, or a long digit run.
  S10-C10 Visible notes only (HL10). Provider "thinking" is never requested, shown, logged or stored.
  S10-C11 Playbook format v2 is a frozen-format change: Phase 0 confirms Udit's approval and the
          version number. v1 files must still load and run unchanged.
  S10-C12 Look before you ask (HL17, LLD 22 §7.4): an ask must carry `looked_at[]` and
          `why_user_only`; asks whose kind has a resolver are answered by code instead.
  S10-C13 Reuse: PrivacyFloor, TokenTable, NumberGuard, TraceRecorder, WorkflowRunner,
          ActionExecutor, PolicyEngine, the gate, QuotaGuard and the ai-converse relay are extended,
          not replaced. A new method on a shared port = STOP and ask.
  S10-C14 Local first (HL27): code → local → cloud per task through ModelRouter. Locked or
          offline → no cloud; L2/L3 show the playbook template or "Ask again online" and keep the
          words in the composer.
  S10-C15 No new UI component the comp doesn't show without Udit's approval: the ask card layout
          needs his sign-off in Phase 0 (LLD 22 §12.1, §24 #10).

PHASE 0 — research, then STOP for Udit
  In parallel, read and report:
    a. LLD 22 §22 vs the code: for every row, the file today and what changes.
    b. The 47 actions: kind, lockSafe, output fields and sensitivity; which outputs can exceed 10
       rows; which take only fixed periods (candidates for query_ledger).
    c. The normaliser's date handling: which phrases resolve to dates/ranges today ("last Tuesday",
       "kal", "12 Nov", "last 10 days", weekday names); what query_ledger needs that is missing.
    d. The relay (ai-converse, _shared/relay.ts): purposes, counting, request ids, the open_loop
       stub; what agent_turn needs.
    e. Workflow files v1 and the frozen-format rules.
    f. Chat UI and trace: where the ask card, notes, plan changes, multi-section answers and
       proposal rows under an answer go; what the comp already shows.
  Report in docs/progress.md under "P16a Phase 0", ending with questions for Udit:
    Q1 LLD 22 HL1–HL29 and §24 decisions approved in the Decision Log? (If not: STOP.)
    Q2 Playbook format version number; the 5 playbooks to convert (proposed: overspend_why,
       budget_health, month_summary, can_i_spend, compare_last_month) + the new plan_budget.
    Q3 Budget numbers per plan (accept §7.3 + HL29 or change).
    Q4 Model and prompt version for agent_turn in testing (ICA Haiku as in step 7?).
    Q5 Ask card layout: comp or approval of a proposal (screenshot in the report).
    Q6 Festival calendar for dates like "Diwali week": include now (config) or later?
    Q7 Any ambiguity found in a–f.
  STOP.

PART A — Tool cards, results and query_ledger
  - ToolDescriptor for every READ action (LLD 22 §8.3), generated from ActionSpec where possible:
    id, provider=app, kind, purpose, args schema with defaults, `returns` (facts templates, row
    fields with type/unit/meaning, meta, empty shape), output sensitivity, lockSafe, offline,
    featureKey, cost, minAppVersion, tags.
  - ToolCatalog with a ToolProvider interface and one implementation (AppActionProvider).
  - ToolCard renderer (§8.2) and the capability map (one line per toolset).
  - Every read action returns ToolResult { id, facts, data, refs }; refs never leave the phone.
  - New READ actions: query_ledger (all parameters in §8.1; dates only from date candidates or
    tokens; ≤ 10 rows + count; budget-period aware; transfers and To review excluded by default
    and reported in meta) and get_entry(id). Add their names to docs/formats/action-names.txt.
  - Extend the normaliser for the date phrases Phase 0 found missing.
  - ToolsetSelector: playbook extraTools, or by intent tags; minus gate-denied; minus non-lock-
    safe when locked; never W, D or A; `expand` adds one toolset once.
  - Tests: every read's facts render; sensitivity projection for each CORE field; query_ledger
    (specific date, range, weekday, words, amount band, group_by, compare, empty, clamp before
    first entry, transfers excluded); 10-row cap; selector never offers W/D/A; card snapshots.

PART B — ContextBuilder, money snapshot, TurnCodec, refs in the privacy floor
  - MoneySnapshot (LLD 22 §9.3): built by code from existing actions at chat open, invalidated by
    any write through ActionExecutor and at period rollover; its refs join the request's ref table.
    Simple reads the snapshot answers go to L1 with no action call (AL-09).
  - ContextBuilder: layers per S10-C8 with config budgets; trimming order §9.4; token estimate
    by characters ÷ 4 (documented).
  - TurnCodec: encode the agent_turn body; decode one action (+ note, plan_update, covers).
  - PrivacyFloor: per-request ref table; {USER_NAME}; people names → {Pn} (if approved);
    outbound lint (S10-C9).
  - Tests: golden context snapshots per lane (en, hinglish, hi); trimming at each budget edge;
    canaries (salary, account name, user name, a person's name, phone, email) never in any body;
    snapshot invalidation after save/edit/delete/setup.

PART C — AgentLoop, task ledger, turn validator, look-before-ask, agent_turn
  - TaskLedger (§7.2): goals g1…gN (from understanding; one refinement allowed on turn 1), plan
    steps with status and one-line result, OPEN, COVERED, BUDGET; saved per turn under the
    request id (AL-17).
  - AgentLoop: runs turns until answer/stop/budget; emits HarnessEvents per turn, step, note and
    plan change; parallel reads within a turn (max 3).
  - Plan revision: add / skip (with reason) / replace pending steps; never undo done steps; only
    if mayRevisePlan; revision budget; `stop: wrong_playbook` → L3 once with the ledger kept.
  - Coverage check: answer must list covers[]; uncovered goal with budget left → one more turn;
    on the last turn the answer must say what it couldn't cover (AL-61).
  - TurnValidator: every row of §7.5.
  - Look-before-ask (§7.4): ask kinds with resolvers (over_pace_categories, top_categories,
    default period/account, last_entries, profile income); resolver result → ledger fact and the
    model is told "answered from your data"; trace line "Found it in your data".
  - Several questions (HL29, §7.7): one ledger for all loop questions, goals tagged by segment;
    simple-read segments answered first by code and entered as done goals; budget extension;
    up to 3 cloud questions per use, the rest as "Ask now" chips.
  - Server: `agent_turn` replaces the open_loop stub; one use per message (request id), counted
    on success; server-side turn cap per plan; prompt version recorded; streaming only for the
    final answer text. Update docs/server.md.
  - Tests (fake model): 3-turn investigate; plan revision (skip, add, replace, over budget,
    touching a done step); wrong playbook → L3; budget hit → answer; invalid JSON twice →
    fallback; repeated call; cloud failure → template; ask rejected by look-before-ask; two and
    five questions in one message; counted once across turns and questions (server test); resume
    after kill.

PART D — Playbooks v2 and plan_budget
  - Format v2 (§6.1) with the Q2 version number; v1 → v2 reader; schema doc and frozen fixtures
    in docs/formats/.
  - PlaybookRunner: open steps (parallel when independent), slot resolvers before asks (§5.3 of
    v1 / §7.4), hand-off to AgentLoop with the playbook card.
  - Convert the 5 playbooks from Q2; the other 21 stay v1.
  - Skills (code, READ): budget_basis and suggest_limits exactly as LLD 22 §14.3, and
    recurring_detector. All maths in :core:domain (pure Kotlin, Long money, no Double/Float).
  - Playbook plan_budget (§14.2) with mayPropose set_budget and copy_budgets_from_last_month;
    proposals carry refs; the review form shows editable rows filled on the phone.
  - Template fallback for every v2 playbook; plan_budget's fallback is "Copy last month's
    budget?" (L1, free) (BG-10).
  - Tests: v1 unchanged; each converted playbook end to end with a fake model; budget_basis
    (unfinished period projected, spikes excluded, rollover, fixed vs flexible, < 10 days of
    data); suggest_limits (each strategy, income cap with real values on the phone, rounding,
    EXCLUDED bucket and income categories never limited, never below already spent); BG-01 to
    BG-10.

PART E — LaneSelector, open loop, ModelRouter v1
  - LaneSelector (§4.1) between Router and execution, per segment; mixed messages per PP-D42.
  - L3 open loop (no opening steps; toolset by intent tags).
  - "Did I get that right? → No" on a medium-confidence playbook answer → L3, same request id.
  - "Tell me more" under a template answer → same playbook in agent mode (one use).
  - ModelRouter v1 (§5): tasks understand, ask-reply, loop turn, explain; hard filters (installed,
    self-test, lock, network, plan/allowance, kill switch, breaker) and live state (warm/cold,
    thermal, battery saver); chains from signed config `modelPolicy`; fallback under the same
    request id; trace says where each task ran.
  - Tests: lane table (every §4.1 row); AL-01 to AL-09; router chains for each input in the §5.4
    table; no-new-use cases on the server.

PART F — Ask card, ask resolver, trace
  - Ask card docked above the composer (§12.1) per the layout Udit approved in Q5: question,
    options, "Something else…", collapsible; composer placeholder changes while open.
  - AskResolver (§12.3): option match → code parse by ask kind → understanding with pendingAsk →
    answer / new request (ask parked + resume chip) / both (answer then queue) / unclear (options
    only once, then parked). Typed and spoken replies both go through it. Same request id.
  - Trace: note lines, plan-change lines, "found it in your data" lines, steps grouped by goal for
    multi-question replies; multi-section answers with a visual and follow-ups per section.
  - Pixel review against design/ai-trace and the comp; no new component without approval.
  - Tests: resolver table (AL-16, AL-67, AL-68); screenshot tests for ask open, ask parked,
    multi-section answer, plan change, partial answer.

PART G — Edge cases and golden set
  - Named tests for every LLD 22 §19 row in 10a scope (memory, session, knowledge and connector
    rows are listed as P16b or later).
  - Golden set docs/test-plans/golden-agent.jsonl: ≥ 60 questions per language (en, hinglish,
    hi) with expected lane, playbook, slots, must-contain facts, must-not-ask; include ≥ 10
    multi-question messages and ≥ 10 budget-setting requests; a JVM test runs them against a
    recorded-response fake model.
  - Metrics events (internal builds): lane, turns, tool calls, asks and asks avoided, plan
    revisions, budget hits, fallbacks, model per task, cost estimate.

PART H — [Udit] phone test, then docs
  H1 Write docs/test-plans/P16a-part-H.md, then STOP. Flows on an internal build with Free and
     Max test accounts: each converted playbook; an open-loop question; a date-specific question
     ("what did I spend on 12 Nov", "Saturdays in October"); two and five questions in one
     message; an ask answered by option, by typing, by voice, and ignored with a new question;
     "set my budget for next month based on this month" → edit a row → save; plan change visible
     in the trace; budget hit on Free; offline and locked mid-question; app killed mid-loop;
     "Did I get that right? No"; "Tell me more"; canary check (name, salary, account names, a
     person's name never in the server log).
  H2 After Udit records results: docs/architecture.md ADR for the hybrid loop (lanes, single
     agent, task ledger, numbers by reference, context layers, playbook v2, ModelRouter);
     docs/progress.md (built, tests, open items); vault notes for Udit to update (list only).
     Write "P16a done. Next: P16b Phase 0".

DEFINITION OF DONE
  - Every in-scope LLD 22 §19 row, every §4.1 lane and BG-01 to BG-10 have named passing tests.
  - Golden set passes at the bar set in Phase 0 (proposed 90% lane + playbook, 0 forbidden asks).
  - ./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal
    assembleRelease, deno task check, deno task test, supabase test db, tools/check_tokens.sh,
    scripts/check-no-sample-data.sh all green.
  - Part H run by Udit, results recorded.
```
