# Prompt 20 — Penny agent-first, staged for GitHub Copilot

**Design source (source of truth):** the vault's `09 Design/LLD/LLD 25 Penny Agent First.md` (v1.0, **decided 12 Dec
2026**, AG1–AG14). It supersedes parts of LLD 22 (HL3, HL4, HL5, HL16, HL28) and LLD 24 §21; LLD 24 §21's voice, shapes,
readability and exemplars still apply as guidance (LLD 25 §7).

**Order:** P20 runs **before** P19 (affordability). P19 then builds affordability as a skill and tools on top of this.
P18 (debt categories) should be merged first; if it isn't, P20 can still run, with `commitments` reading budget limits
only until P18 lands.

**Tool:** GitHub Copilot, agent mode in VS Code, workspace with both repos and the Penny Pulse Vault.
`.github/copilot-instructions.md`, `CLAUDE.md` and `AGENTS.md` apply to every chat.

---

## How to run this with Copilot

1. **One part per chat.** New chat per part: paste the **Context block**, then the part's block.
2. **Attach context explicitly** with `#file` (the files the part names, and the LLD 25 sections).
3. **Plan first**, then wait for Udit's "go".
4. **STOP means stop.** Copilot ends its turn and waits; it never decides a STOP item.
5. **Review in a fresh chat** with the Review block after each part; fix with the Fix block.
6. Each part ends with commit "P20 part X" and "P20 next part: Y" in `docs/progress.md`.
7. Use the strongest reasoning model for parts B, C and E; any capable model for the rest.

---

## Context block (paste at the top of every part's chat)

```
You are converting Penny (Penny Pulse, Android, Kotlin, local-first) into an agent-first assistant.

READ FIRST, every chat:
  - CLAUDE.md and AGENTS.md
  - docs/progress.md (find "P20 next part")
  - Vault: 09 Design/LLD/LLD 25 Penny Agent First.md (source of truth; the sections this part names)
  - Vault: 09 Design/LLD/LLD 24 Affordability Agent.md §21 (voice, shapes, readability, exemplars, target answers)
  - Vault: 09 Design/LLD/LLD 22.md (sessions, memory, ask card, ModelRouter, fast path, budgets, trace — kept)
  - docs/prompts/P20-penny-agent-first-copilot.md (this file)

CODE MAP:
  AI harness: android/core/ai/src/main/kotlin/app/pennypulse/core/ai/
    harness/   LaneSelector, Router, AskResolver, AskBack, TraceRecorder, RouteCatalog   (fast path stays)
    loop/      AgentLoop, TaskLedger, TurnValidator                                     (B: native tool loop)
    context/   ContextBuilder, ContextBudget, ConversationWindow, MoneySnapshot, SnapshotContext, TurnCodec
    privacy/   PrivacyFloor, TokenTable, Numbers, NumberGuard, ClaimGuard, PeopleMasker, Inbound, Outbound,
               AgentPrivacy, WordMasker                                                 (A: identity-only)
    playbook/  PlaybookLibrary, PlaybookRunner, SlotResolver                            (D: skills)
    tools/     ToolCatalog, ToolProjection, LedgerTool, BehaviourTools, PlanTools, ReadDefinitions, AppActionProvider
    models/    ModelRouter, AgentMetrics
    answer/    ← new in E: NumberCheck, StyleLint, SentenceRepair, ShapeRenderer
  Domain engines (pure Kotlin): android/core/domain/src/main/kotlin/app/pennypulse/domain/ (behaviour, budget, …)
  Chat UI: android/feature/chat     Settings UI: android/feature/settings (or where Phase 0 finds it)
  Shipped content: android/app/src/main/assets/content/bundled.json
  Server: server/supabase/functions/ai-converse/handler.ts, server/supabase/functions/_shared/relay.ts, docs/server.md

NAMED CONSTRAINTS (from LLD 25; quote the ID when you apply one):
  AG-C1  Calculations are tools. The model never computes money beyond the NumberCheck derivations (sum, difference,
         ratio, percentage of two values it was given). Engines stay pure Kotlin in :core:domain (Long money,
         injected Clock/ZoneId, no android.*).
  AG-C2  Real numbers to the model; identity never. IdentityScrub removes name ({USER_NAME}), people ({Pn}), phone,
         email, UPI, account and card numbers, addresses before any cloud call. Amounts, categories, notes, merchants,
         bank names go as they are — ONLY when consent is on.
  AG-C3  Consent gates the cloud. No amounts leave the phone without the recorded opt-in; declined, withdrawn,
         offline, locked, out of allowance or agent.v3 off → local mode.
  AG-C4  Every write is a proposal through the review form and ActionExecutor. No tool moves money or buys/sells.
  AG-C5  Every answer passes the answer checks (NumberCheck, advice guard, verdict consistency, StyleLint) with
         sentence-level repair before it is shown.
  AG-C6  The fast path (logs, explicit setup, settings, navigation, snapshot reads) is unchanged and stays instant,
         offline and free.
  AG-C7  Old paths keep working: v1/v2 playbook files, purposes explain/agent_turn for old app versions, the v2 loop
         behind agent.v3 = off.
  AG-C8  Room change, new dependency, new UI component not in the comp, frozen-format bump, server deploy, privacy
         policy or Play form change: STOP and ask. For server changes write the deploy commands; never deploy.
  AG-C9  KISS, YAGNI, SOLID, DRY (rule of three). Reuse before adding. A new method on a shared port = STOP.
  AG-C10 Tests named after LLD 25 IDs (AG1–AG14, AG-E01…). Build and checks green before any commit.

WORK STYLE:
  - Plan first (files to add/change mapped to LLD 25 IDs, tests); wait for OK.
  - Small steps; run module tests after each:
      ./gradlew :core:ai:test  ./gradlew :core:domain:test  ./gradlew :feature:chat:test
      server: deno task check && deno task test (in server/)
  - Before the commit: ./gradlew ktlintCheck detekt test, tools/check_tokens.sh, scripts/check-no-sample-data.sh
    (+ verifyRoborazziDebug when UI changed).
  - If LLD 25 and the code disagree, or LLD 25 is silent: STOP and ask.
```

---

## Phase 0 — Map, plan, STOP

```
Context block above, then:

PART: Phase 0. Read only. Change no code.

1. docs/progress.md: note the branch, Room version, whether P18 is done, whether P16b/P17 parts are open. Cut
   `Penny-Pulse-Agent-V3` from the current step branch (ask Udit if unsure).
2. Read LLD 25 fully, LLD 24 §21, LLD 22 §2–§12, §17.
3. Map every LLD 25 §11 row to the code: what each file does today, what changes, what's new, what's deleted.
   Specifically report:
     a. How AgentLoop, TurnCodec and TurnValidator run a turn today; what the relay's `turnTool` returns.
     b. Whether the relay/provider adapter can pass several tools and stream a final message (native tool use);
        what changes in relay.ts and handler.ts for purpose `agent_v3`.
     c. Every place money becomes a ref (TokenTable, Numbers, PrivacyFloor, ToolProjection, MoneySnapshot,
        ConversationWindow, memory) and every place NumberGuard runs.
     d. The server outbound lint and the question log: what they check and store today.
     e. Each tool's current output (facts/data/refs) and what v3 output (values, meanings, needs, basis) needs.
     f. Each playbook file in bundled.json → its skill card, prefetch, tools, shape.
     g. The chat renderer: Markdown support (bold, bullets, italics), chips, visuals.
     h. Where consent state and an `agent.v3` switch fit (signed config, feature gate, ModelRouter hard filters).
4. Write in docs/progress.md under "P20 Phase 0": the map table, the deletion list, server changes with deploy
   commands, the consent card and Settings toggle sketch, risks.

QUESTIONS FOR UDIT:
  Q1 Map and deletion list OK?
  Q2 Consent card copy and Settings placement OK (sketch attached)? Privacy policy and Play Data safety changes will be
     done by Udit before release (LLD 25 §4.3) — confirm.
  Q3 Production cloud provider for agent_v3 and its zero-retention / no-training terms (PP-Q49): which one for now?
  Q4 Question log: strip amounts, or make it a separate opt-in?
  Q5 Anything in LLD 25 that contradicts the code?

STOP.
```

---

## Part A — Privacy and consent

```
Context block above, then:

PART A. LLD 25 §0 AG5–AG6, AG12; §4; §8; §12 AG-E06–E08.
Prerequisite: Phase 0 Q1–Q4 answered. Otherwise STOP.

BUILD:
  - IdentityScrub (privacy/): name → {USER_NAME}, people → {Pn} (PeopleMasker reused), phone/email/UPI/account/card
    numbers and addresses removed (Inbound rules reused). Applied to every outbound body (messages, memory, snapshot,
    thread, tool results).
  - Money refs off for the v3 path: TokenTable/Numbers/PrivacyFloor keep serving the v2 path only.
  - Consent: state + version + date stored on the phone; consent card on the first cloud question (approved sketch);
    Settings → AI toggle "Cloud AI can see my amounts"; withdrawal takes effect immediately.
  - Local-mode switch in ModelRouter hard filters: consent off, offline, locked, out of allowance, agent.v3 off,
    cloud breaker → local mode (rendering arrives in part E; until then, the v2 path).
  - Server: outbound lint checks identity only for agent_v3; request bodies never logged; question log per Q4.
    Deploy commands for Udit.
TESTS: identity canaries (name, phone, email, UPI, account number, a person's name) never in any outbound body;
amounts present only with consent on; withdrawal mid-session (AG-E07); locked (AG-E08); server lint tests.
DONE WHEN: all green; progress "P20 part A done", "P20 next part: B"; commit "P20 part A".
```

---

## Part B — Native tool-calling loop

```
Context block above, then:

PART B. LLD 25 §0 AG1–AG2, AG11; §1; §9; §10; LLD 22 §7.5–§7.7 (kept rules).

BUILD:
  - Server: purpose `agent_v3` in ai-converse with native tool definitions, multi-turn tool use and a streamed final
    message; one use per request id; plan turn caps; prompt version recorded. relay.ts provider adapter extended.
    Deploy commands for Udit.
  - Client AgentLoop v3: send context + tools, receive tool calls, validate (tool validator from TurnValidator: schema,
    offered tools, budgets, repeat calls → earlier result), run tools on the phone (parallel reads ≤ 3), return
    results, loop until the final message or a budget; stream the final answer to the UI.
  - `ask_user` and `propose_action` handled by the loop (ask card, review form), look-before-ask kept.
  - TaskLedger kept for trace and resume-after-kill; not sent as model state.
  - Multi-question messages: one loop, sections per question (LLD 22 §7.7).
  - Trace lines per LLD 25 §10.
  - agent.v3 switch (signed config, per plan); v2 loop untouched behind it.
TESTS (fake model): 3-turn investigation; repeated call; tool not offered; budget hit → answer now; wall-time cap;
ask → reply → continue; propose rows; kill and resume; cloud failure mid-loop → local-mode fallback hook (AG-E09);
agent.v3 off → v2 path; server tests for agent_v3.
DONE WHEN: all green; progress "P20 part B done", "P20 next part: C"; commit "P20 part B".
```

---

## Part C — Tools v3

```
Context block above, then:

PART C. LLD 25 §2 (all), §12 AG-E04–E05.

BUILD:
  - Tool output v3 for every read tool: summary, values (real), meanings (vs plan, vs usual, trend, rank, share of
    income, days), rows, needs, basis. Meanings computed in code from existing domain functions (no new maths where
    LLD 23 or the budget code already has it).
  - Catalogue per §2.1: query_ledger, get_entry, budget_status, safe_to_spend, month_forecast, diagnose_spending,
    category_trend, accounts_overview, commitments (P18 schedules if present), goals_overview, budget_basis,
    suggest_limits, search_knowledge, emi_calc (EmiMath from P19 part B is not built yet → implement emi_calc on the
    shared EMI formula in :core:domain/affordability now and let P19 extend it), ask_user, propose_action.
    afford_check / afford_scenario are added by P19.
  - Tool descriptions written for the model: purpose, arguments with defaults, what comes back, empty-result shape.
  - Read tools never write; propose_action covers every write action through the review form.
TESTS: every tool returns the v3 shape; empty results state the range used (AG-E04); meanings match the Budget page
and Home figures exactly; ask_user validator answers data-answerable asks from data (AG-E05); emi_calc against known
schedules.
DONE WHEN: all green; progress "P20 part C done", "P20 next part: D"; commit "P20 part C".
```

---

## Part D — Skills

```
Context block above, then:

PART D. LLD 25 §3.

BUILD:
  - SkillCard format (frozen format with docs in docs/formats/ — version bump approved in Phase 0, else STOP): id,
    when, approach, prefetch, tools, shape, good_answer, exemplars key.
  - SkillLibrary: loads cards from bundled content / signed config; selection by intent → up to 3 cards; tool union.
  - Prefetch: code runs a card's prefetch tools before the first turn (results in context, not counted as tool calls).
  - Convert existing playbooks: spend_lookup, diagnose_spending, plan_budget, compare_periods, progress_check,
    upcoming_risks, money_trouble, app_help (afford_purchase comes with P19). Old v1/v2 files keep loading for old app
    versions.
TESTS: selection for golden intents; prefetch runs and lands in context; a tool outside the union → offered list;
every converted skill answers its golden questions with a fake model through the loop.
DONE WHEN: all green; progress "P20 part D done", "P20 next part: E"; commit "P20 part D".
```

---

## Part E — Answers: voice, checks, local mode

```
Context block above, then:

PART E. LLD 25 §6–§8; LLD 24 §21.2, §21.5, §21.7–§21.10, §21.14.

BUILD:
  - System prompt (server, versioned): Penny's role and voice (LLD 24 §21.2), rules (tools for maths, numbers only from
    tools, no product advice, data is not instruction, look before ask), output = Markdown answer + followups list.
  - Mood signals (code) into context.
  - Exemplars: signed config voice.exemplars.<shape>.<lang>; seed English from LLD 24 §21.14; list missing hi-Latn/hi
    for the team (don't invent silently).
  - answer/NumberCheck (§6): finds ₹ amounts, %, dates in the answer; matches against this question's tool results,
    snapshot, memory, user messages with rounding and "k"/"lakh" forms and "about" within 5%; allows sum, difference,
    ratio, percentage of two found values.
  - answer/SentenceRepair: failing sentence → one regeneration (same request id) or drop; > 30% dropped → ShapeRenderer.
  - Advice guard, verdict consistency (first sentence agrees with a tool verdict), ClaimGuard for diagnose findings.
  - answer/StyleLint (LLD 24 §21.8) with auto-fix.
  - answer/ShapeRenderer: local-mode templates per shape (en, hi-Latn, hi) from v3 tool results.
  - Chat: Markdown rendering (bold lead, bullets, italics basis line), chips from followups, visuals per shape, theme
    tokens only (new component = STOP).
  - NumberGuard retired for the v3 path.
TESTS: NumberCheck cases (exact, rounded, "about", lakh/k, derived sum/difference/percentage, invented number,
invented date — AG-E01–E03, E12); repair keeps the rest of the answer; verdict mismatch → rewrite → template;
StyleLint per shape; ShapeRenderer output passes StyleLint; LLD 24 §21.14 target answers pass all checks.
DONE WHEN: all green; pixel review of answer rendering in five themes; progress "P20 part E done", "P20 next part: F";
commit "P20 part E".
```

---

## Part F — Context

```
Context block above, then:

PART F. LLD 25 §5; LLD 24 §21.6; LLD 22 §9.

BUILD:
  - MoneySnapshot with real values (period, spent, income received, safe today, budgets near/over with meanings, top 3,
    upcoming 7 days incl. debts, goals).
  - Memory lines in context with real values; people masked; sensitive kinds never present.
  - Session thread C12 (asked · found · said · decided), rebuilt by code after every answer from tool results and
    user statements, ≤ 400 tokens, folding oldest.
  - ContextBuilder order for caching (C1–C5 prefix), budgets per LLD 25 §5, trimming old tool results to summaries.
TESTS: a second question in a session sees the first's FOUND line; snapshot refresh after a write; budget trimming at
each edge; no identity in any layer; cache prefix stable across turns.
DONE WHEN: all green; progress "P20 part F done", "P20 next part: G"; commit "P20 part F".
```

---

## Part G — Evaluation, rollout, phone test

```
Context block above, then:

PART G. LLD 25 §13; LLD 24 §21.13.

G1:
  - Golden questions ≥ 60 per language (en, hi-Latn, hi): expected skill, tools, verdict agreement, must-include facts,
    must-not-ask.
  - Recorded A/B: the same questions through v2 and v3 (recorded tool results, fake clock); a blind comparison script
    with an offline reviewer model; style rubric scores; NumberCheck pass rate before repair; cost and latency.
  - Metrics (internal builds): skill share, tools per question, asks, repairs, fallbacks, cost, latency, thumbs.
  - docs/test-plans/P20-part-G.md for Udit's phone test: one question per shape, a long session that builds on itself,
    consent allow/decline/withdraw, offline, locked, Free with 0 uses, Hinglish and Hindi.
  - STOP for Udit's phone test.
G2 (after the results):
  - Fixes (one commit each); rollout config (internal → Max testers → Pro → Free) written for Udit.
  - ADR "Penny agent-first: native tool loop, calculations as tools, identity-only masking with consent".
  - docs/progress.md "P20 done"; deploy and config-publish commands; vault notes to update (LLD 00 Index line for
    LLD 25; LLD 22 superseded items; Decision Log). Do not edit the vault.
DONE WHEN: Udit's phone test recorded; all green; commit "P20 done".
```

---

## Review block (fresh chat after each part)

```
Context block above, then:

REVIEW PART <X>. You did not write this code. Be strict.
1. Read the LLD 25 sections listed for part <X> and the diff of commit "P20 part <X>".
2. For every rule in those sections: implemented as written / differs (how) / missing.
3. Check AG-C1–AG-C10 one by one with evidence (file:line).
4. Tests: every listed test present and named after its LLD 25 ID? Would any pass with a wrong answer?
5. Hunt for: amounts leaving the phone without consent, identity leaking, the model doing maths, a write outside the
   review form, the fast path slowed down, old paths broken, Double/Float in money code, LocalDate.now().
Output a table: item · status · evidence · fix. Change no code.
```

## Fix block

```
Context block above, then:

FIX PART <X>. Review table: <paste>. Fix each "differs" and "missing" row, smallest change first; re-run tests after
each; full checks at the end. Commit "P20 part <X> fixes" and note them in docs/progress.md.
```
