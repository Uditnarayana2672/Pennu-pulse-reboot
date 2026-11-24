# Prompt 16 — Phase 2, step 10: the hybrid agent loop (playbooks, open loop, context, trace notes, question log)

Branch: `Penny-Pulse-Phase-2-Step-10`, cut from `Penny-Pulse-Phase-2-Step-9-Fixes` after P15 part F.

**Design source:** the vault's `09 Design/LLD/LLD 22 Hybrid Agent Loop.md` (written 24 Nov; Udit copies it from the
Claude project `claude/LLD-22-Hybrid-Agent-Loop.md` and records approval in the Decision Log). It extends LLD 21; LLD 22
wins wherever they differ.

**Scope of step 10 = the LLD 22 core** (agreed 24 Nov): LLD 22 §18 parts A–E and H, plus the question log client and the
"Did I get that right? → No" path left open by step 7. **Not in step 10:** personal memory and the user card store
(§8.1, needs a Room change, later step), knowledge/RAG (§10), investment connectors (§12), proactive loops, on-device
loop model. Their **ports** are not built either (YAGNI): only the provider interface in the tool catalogue (§13), so
they plug in later without touching the loop.

**Masking (decided 24 Nov):** keep the financial core masked. Name, contacts, account names, income and balances leave
the phone only as placeholders; expenses, notes and categories are sent as typed. The user's name is sent as
`{USER_NAME}` and filled on the phone.

**Tool-neutral.** Runs in Codex, Antigravity or Claude Code.
- "In parallel" = at once with subagents, otherwise one after another.
- "STOP" = end the session and wait for Udit. Never decide a STOP item alone.
- Vault (read only, never edit): `/Users/lapify/My Drive/Vault/Penny pulse Vault`.

**One prompt, several sessions.** Phase 0, then ONE part per session. At the end of each part:
1. Commit "P16 part X".
2. Write "P16 next part: Y" in `docs/progress.md`.
3. Udit starts a fresh session and pastes this prompt again.

```
Read docs/progress.md first.
  - If it does not show "P15 done", STOP and tell Udit.
  - If it names "P16 next part: X", skip Phase 0 and run part X only.
Then read AGENTS.md (or CLAUDE.md), docs/server.md, docs/architecture.md (ADR-17, 18, 19),
docs/formats/README.md, docs/formats/config.md, docs/formats/action-names.txt,
docs/prompts/P13-step7-ai-harness.md (how step 7 was built), design/ai-trace/README.md,
and from the vault:
  09 Design/LLD/LLD 22 Hybrid Agent Loop.md          (all of it; §18 is this step's scope)
  09 Design/LLD/LLD 21 AI End to End.md              (§2–§11, §19)
  09 Design/LLD/LLD 09 Privacy Floor and Placeholders.md
  09 Design/LLD/LLD 04 Action Registry.md, LLD 07 Proposals and Review.md, LLD 11 Chat and Visuals.md
  09 Design/THEME.md                                  (trace component, tokens)
  02 Principles/App Computes AI Explains.md, Local-First Privacy.md, Least Friction.md
  07 Decisions/Decision Log.md (latest entries, the LLD 22 approval)
Plan first.

GOAL
  A question that a template can't answer is handled by ONE bounded agent: the playbook's
  opening steps run on the phone, then the cloud model, turn by turn, may call a few allowed
  read tools, ask the user, offer a proposal, and finally writes the answer. Questions no
  playbook covers run the same loop with no opening steps (open loop). Logs, setup, edits,
  settings, navigation, simple reads and template workflows stay on today's fast path,
  unchanged. Every money number in an answer is filled on the phone from tool results
  (numbers by reference). The trace shows each step and the model's one-line note per turn.
  One question costs one use however many turns it takes.

NAMED CONSTRAINTS
  S10-C1  Single agent. One loop, one model per turn. No second agent, no agent framework.
  S10-C2  The fast path is untouched. Harness, Router, CloudUnderstander, LocalUnderstander and
          the 26 workflows keep working; existing tests stay green without edits, except tests
          whose expected lane changes in part E (list them in the part's commit message).
  S10-C3  Lanes (LLD 22 §4): L0 instant, L1 fast, L2 playbook, L3 open loop. L4 knowledge is NOT
          built; a question about the app's policy goes to L0 "I can't answer that yet" + the
          policy screen link.
  S10-C4  Each model turn returns exactly one of tools · ask · propose · answer · stop, plus a
          `note` (LLD 22 §6.1). Anything else is invalid (one retry, then fallback §6.4).
  S10-C5  Only READ tools are offered in the loop. Writes only through `propose`, limited to
          the playbook's `mayPropose`, landing as rows in the existing review form. Destructive
          and account-level actions are never offered and never run from the loop.
  S10-C6  Numbers by reference (HL5): tools return facts + data + refs (HL6); refs stay on the
          phone; the model writes `{rN.field}`; the number guard stays as a second check.
  S10-C7  Budgets per plan from signed config (LLD 22 §6.2 table as the starting values), also
          enforced on the server per request id. The last allowed turn is told it must answer.
  S10-C8  Context is rebuilt for every turn by ContextBuilder from layers C1–C7 and C9 with the
          §7.2 budgets (C8 knowledge is not built). Stable layers first, same order every time.
          Results older than one turn keep only their facts (§7.4). No tool result ever sends
          more than 10 rows.
  S10-C9  Privacy floor on every turn: identity scrubbed, financial core as placeholders,
          `{USER_NAME}` for the name, notes and category names passed as quoted data.
  S10-C10 Visible notes only (HL10): the trace shows the model's `note`; provider "thinking"
          is never requested, shown, logged or stored.
  S10-C11 Workflow file format v2 (playbooks) is a frozen-format change: Phase 0 confirms Udit's
          approval and the format version number. v1 files must still load and run.
  S10-C12 Question log (PP-D60, PP-D91): anonymous, no account id, opt-out, 90 days; stores the
          masked question, lane, playbook id, the turn actions and notes (masked), success,
          language. Never refs, never memory, never names.
  S10-C13 Reuse: PrivacyFloor, TokenTable, NumberGuard, TraceRecorder, WorkflowRunner,
          ActionExecutor, PolicyEngine, the gate, QuotaGuard and the ai-converse relay are
          extended, not replaced. Adding a method to a shared port = STOP and ask (AGENTS.md).
  S10-C14 Local first stays: the local model still understands and routes; the loop is cloud
          only. Locked or offline → L1 only, L2/L3 show the playbook template or "Ask again
          online" and keep the words in the composer.

PHASE 0 — research, then STOP for Udit
  In parallel, read and report:
    a. LLD 22 vs the code: for every §17 row, the file it maps to today and what changes.
    b. The 47 actions (core/actions): kind, lockSafe, output fields and their sensitivity
       today; which need facts/refs added; which outputs can exceed 10 rows.
    c. The relay (server/supabase/functions/ai-converse, _shared/relay.ts): purposes, counting,
       request ids, the open_loop stub; what `agent_turn` needs.
    d. Workflow files v1 (config/source/*.json, core/ai/workflow) and the frozen-format rules
       (docs/formats/README.md).
    e. Chat UI and trace (feature chat, design/ai-trace): where asks, notes, partial answers
       and proposal rows under an answer will appear; what the comp already shows.
  Report in docs/progress.md under "P16 Phase 0", ending with these questions for Udit:
    Q1 LLD 22 HL1–HL14 approved in the Decision Log? (If not: STOP.)
    Q2 Playbook format version number and the 5 playbooks to convert (proposed:
       overspend_why, budget_health, month_summary, can_i_spend, compare_last_month).
    Q3 Budget numbers per plan (accept §6.2 or change).
    Q4 Which model and prompt version runs `agent_turn` for testing (ICA Haiku as step 7?).
    Q5 Any ambiguity found in a–e.
  STOP.

PART A — Tool descriptors and results (facts, data, refs)
  - ToolDescriptor (LLD 22 §13.1) for every READ action, generated from ActionSpec where
    possible (DRY): id, provider=app, kind, one-line description, args schema, output fields
    with sensitivity, facts templates, lockSafe, offline, featureKey, cost, minAppVersion, tags.
  - ToolCatalog with a ToolProvider interface and ONE implementation (AppActionProvider).
  - Every read action returns ToolResult { id, facts, data, refs }. Refs map ref names to
    values and never leave the phone. Facts are code-written templates using ref names.
  - Aggregate instead of listing: search_transactions, biggest_entries, unusual_entries return
    ≤ 10 rows + a total count.
  - ToolsetSelector: playbook extraTools, or by intent tags, minus gate-denied, minus
    non-lock-safe when locked; never W, D or A.
  - Tests: every read action's facts render with refs; sensitivity projection for each CORE
    field; 10-row cap; selector never offers W/D/A.

PART B — ContextBuilder, TurnCodec and refs in the privacy floor
  - ContextBuilder builds layers C1 system (from the server prompt version), C2 tools, C3 user
    card (name as {USER_NAME}, language, tone if set, intention, period start day, plan, streak;
    no memory store yet), C4 playbook card, C5 conversation (summary built by code from
    ConversationState + last 2 masked turns), C6 question, C7 scratchpad, C9 turn footer.
  - Token budgets per layer from config; compaction rules §7.4; a token estimator in code
    (characters ÷ 4 is acceptable; document it).
  - TurnCodec: encode the context into the ai-converse `agent_turn` body; decode one action
    (tools · ask · propose · answer · stop + note). Unknown fields ignored, missing ones invalid.
  - PrivacyFloor: ref table per question; {USER_NAME}; outbound lint (no core value, no name,
    no long digit run) — a lint hit sends nothing (as step 7).
  - Tests: golden context snapshots per lane (en, hinglish, hi); compaction at each budget
    edge; canary values (salary, account name, user name, phone, email) never in any turn body.

PART C — AgentLoop, budgets, turn validator, server purpose `agent_turn`
  - core/ai/loop/AgentLoop: runs turns until answer/stop/budget; emits HarnessEvents for each
    turn and tool step; saves loop state per turn under the request id so an app kill resumes
    or shows a partial answer (AL-17).
  - TurnValidator: every §6.3 row, plus AL-10 (same call → earlier result id), AL-11, AL-13
    (ask for a slot code can fill → code fills it and tells the model), AL-14, AL-15.
  - Budgets (turns, tool calls, asks, wall time, tokens) per plan from config; final turn
    flagged in C9; on hit → forced answer, else fallback §6.4.
  - Parallel execution of independent read calls within one turn (max 3).
  - Server: `agent_turn` purpose replaces the open_loop stub. One allowance use per question
    (request id), counted on success; server-side turn cap per plan; prompt version recorded;
    streaming only for the final answer text. Update docs/server.md.
  - Tests (fake model): a 3-turn investigate; budget hit mid-investigation produces an answer;
    invalid JSON twice → fallback; repeated tool call; cloud failure mid-loop → template from
    results; counted once across turns (server test); app kill resume.

PART D — Playbooks (format v2) and PlaybookRunner
  - Format v2 as LLD 22 §5.1 with the version number from Q2; v1 → v2 reader (§5.1 note);
    schema doc in docs/formats/ and a frozen fixture set.
  - PlaybookRunner: runs `open` steps (parallel where independent), fills slots, handles a
    missing required slot (§5.3: fill when one answer is obvious and say so in the trace;
    otherwise ask with chips before any model turn), then hands to AgentLoop with the playbook
    card, extraTools, mayAsk, mayPropose, guidance, maxWords.
  - Convert the 5 playbooks from Q2 to v2 in config/source; the other 21 stay v1.
  - Template fallback for every v2 playbook (offline, allowance used up, cloud down).
  - Tests: v1 files unchanged in behaviour; each converted playbook end to end with a fake
    model; missing slot both ways; template fallback.

PART E — LaneSelector, open loop, "Did I get that right?" and "Tell me more"
  - LaneSelector (LLD 22 §4.1) between Router and execution; mixed messages split by segment;
    the question waits for the form (PP-D42) as today.
  - L3 open loop: no opening steps, toolset by intent tags, same AgentLoop.
  - "Did I get that right? → No" on a medium-confidence playbook answer runs L3 with the same
    request id (no new use) and is logged (R17).
  - "Tell me more" chip under a template answer runs the same playbook in agent mode (one use).
  - Escalation L2 → L3 on `stop: needs_other_tools`, results kept, no new use.
  - Tests: lane table (every row of §4.1); AL-01 to AL-08; no-new-use cases on the server.

PART F — Question log client
  - Sink as S10-C12, sent after the answer; failures never affect the user.
  - Settings switch (existing Privacy section; no new screen) and the first-cloud notice wording
    (already designed). docs/data-safety.md row "Add when the question log ships (step 10)"
    now applies; docs/privacy-policy.md updated; both still "not ready to publish" until PP-Q49.
  - Admin view is NOT built here (later).
  - Tests: opt-out sends nothing; payload never contains refs, names, account names, income.

PART G — Chat UI: notes, asks, partial answers, proposals under an answer
  - Trace lines for each turn's note and each tool step, live, in the existing trace
    component; colours per THEME (ask Udit if the running/failed colour change from LLD 21 §14
    is not approved — then keep today's).
  - Ask mid-loop: Penny's question with chips + free reply; the loop pauses and resumes.
  - User sends something unrelated during an ask: loop parked with "Your earlier question is
    paused" + resume chip (AL-16). Second question while a loop runs waits (AL-18).
  - Proposal rows from `propose` appear under the answer as the existing review form.
  - Partial and fallback answers (§6.4) with their one line.
  - Pixel review against design/ai-trace and the comp; no new component unless STOP-approved.
  - Tests: screenshot tests for running, asked, answered, partial, failed.

PART H — Edge cases, golden set and replay
  - Named tests for LLD 22 §14 rows AL-01 to AL-53 that are in scope (memory, knowledge and
    connector rows are listed as "later", not tested).
  - Golden set: docs/test-plans/golden-agent.jsonl, ≥ 60 questions per language (en,
    hinglish, hi) with expected lane, playbook, slots and must-contain facts; a JVM test runs
    them against a recorded-response fake model.
  - Replay tool (internal builds only): saves a loop's turns (masked) and re-runs them against a
    new prompt version; prints the answer diff.
  - Metrics events (internal): lane, turns, tool calls, budget hits, fallbacks, cost estimate.

PART I — [Udit] phone test matrix
  Write docs/test-plans/P16-part-I.md, then STOP. Flows on an internal build with Free and
  Max test accounts: each converted playbook; an open-loop question; ask mid-loop; propose a
  limit and save it; budget hit on Free; offline mid-loop; app killed mid-loop; "Did I get
  that right? No"; "Tell me more"; locked app question; question log on and off; canary check
  (Udit's name, salary and account names never in the server log).

PART J — Docs and close
  - docs/architecture.md: ADR for the hybrid loop (lanes, single agent, numbers by reference,
    context layers, playbook v2).
  - docs/progress.md: what was built, tests, open items (memory, knowledge, connectors,
    proactive loops, PP-Q49).
  - Vault notes for Udit to update (list only): LLD 22 status, LLD 21 §18/§19, Build Order,
    Decision Log entries.
  - Write "P16 done" in docs/progress.md.

DEFINITION OF DONE
  - Every in-scope AL row and every lane in §4.1 has a named passing test.
  - Golden set passes at the agreed bar (Phase 0 sets it; proposed 90% lane + playbook).
  - ./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal
    assembleRelease, deno task check, deno task test, supabase test db,
    tools/check_tokens.sh, scripts/check-no-sample-data.sh all green.
  - Part I run by Udit, results recorded.
```
