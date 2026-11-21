# Prompt 13 — Phase 2, step 7: the AI harness (cloud model, workflows, chat that shows its work)

Branch: `Penny-Pulse-Phase-2-Step-7` (cut from `Penny-Pulse-Phase-2` on 22 Nov 2026). Runs after P12 parts A–G1, so step 6 is built except for the real purchase run (G2, waiting on Play products and KYC). Step 7 does **not** wait for G2.

**Design source:** the vault's `09 Design/LLD/LLD 21 AI End to End.md` (decided 21 Nov, PP-D102/PP-D103), plus LLD 04, 07, 08, 09, 11 and 18 where LLD 21 points to them. LLD 21 wins wherever they differ.
**Layout reference for the chat trace:** `design/ai-trace/` (five screens, Lilac).

Start Claude Code with `claude --add-dir "/Users/lapify/My Drive/Vault/Penny pulse Vault"`.
Written for Sonnet 5.5: every part names its files, rules and tests. Do not improvise beyond them.

**One prompt, several sessions.** Phase 0, then ONE part per session. At the end of each part:
1. Commit "P13 part X".
2. Write "P13 next part: Y" in `docs/progress.md`.
3. Udit runs `/clear` and pastes this prompt again.

Parts marked **[Udit]** need something only Udit can do (a console, a secret, a phone). The part lists it and STOPS until it is done.

```
Read docs/progress.md first.
  - If it does not show P12 parts A to G1 done, STOP and tell Udit what is missing.
  - If it names "P13 next part: X", skip Phase 0 and run part X only.
Then read CLAUDE.md, docs/server.md, design/ai-trace/README.md and, from the vault (read only,
never edit):
  09 Design/LLD/LLD 21 AI End to End.md                (all of it; §18 is this step's scope)
  09 Design/LLD/LLD 09 Privacy Floor and Placeholders.md
  09 Design/LLD/LLD 08 Agent Harness.md                (router, runner, trace events; NOT the open loop)
  09 Design/LLD/LLD 11 Chat and Visuals.md             (chat, visuals, trace UI)
  09 Design/LLD/LLD 04 Action Registry.md, LLD 07 Proposals and Review.md
  09 Design/LLD/LLD 18 Content Education and Ads.md     (content library only)
  09 Design/LLD/LLD 15 Local SLM Delivery.md            (device check, install states; Part I only)
  09 Design/THEME.md                                    (tokens, trace component, motion)
  02 Principles/App Computes AI Explains.md, Local-First Privacy.md, Least Friction.md,
    Ask When It Matters.md
  07 Decisions/Decision Log.md: PP-D40, PP-D48, PP-D56–PP-D62, PP-D68, PP-D86, PP-D89, PP-D91,
    PP-D96–PP-D106
Plan mode first.

GOAL
  Ask Penny and typed logging work on the real cloud model through the step 6 server.
  A message is understood into one `Understanding` (LLD 21 §5) and validated.
  It is routed to one of these:
    - proposals in the review form (log, setup, edit, setting change);
    - a workflow run on the phone;
    - a template reply;
    - an ask-back;
    - a screen.
  Answers are templates on the phone or cloud explanations with placeholders swapped back.
  Every number in an answer is computed by the app.
  Every answer carries a live trace like design/ai-trace: steps, tool calls, data, sums, what was
  sent, what stayed, and the plan's reasoning lines.
  A local-model path exists end to end (load, run, fall back) so a model can be tested as soon
  as one exists.
  Free / Pro / Max can be tested without payments.
  Moving a feature between plans stays a config change.

NAMED CONSTRAINTS
  S7-C1  Reuse step 6; do not rebuild it.
         - Google sign-in, sessions, entitlements, the five-outcome gate, the plan matrix,
           allowance counting, rate limit, breaker, daily cap and the question log already exist
           (docs/server.md).
         - The vault's PP-D104 (anonymous sign-in) and its server test header were written before
           step 6 was found built. They are NOT built. Phase 0 records this for Udit.
  S7-C2  Testing plans without payments:
         - Phone: DebugEntitlements (debug source set today) drives the UI for Free / Pack / Pro /
           Max.
         - Phase 0 asks Udit whether the internal build gets it too (PP-D105 says yes, PP-D89 and
           S6-C15 say debug only). If yes, move it to a source set shared by debug and internal,
           and keep the CI check that release has none of it.
         - Server: Udit gives test accounts a Max admin grant (override with expiry), so the
           server never blocks a test. A second account without a grant tests real Free limits.
  S7-C3  Model provider: Claude Haiku through the IBM ICA gateway (PP-D106), on the server only.
         - Port `ModelProvider` in server/supabase/functions/_shared/model/ with adapters
           `ica_haiku.ts` and `fake.ts`. It replaces stubRelay; the ai-converse handler keeps its
           contract (purpose, SSE delta/done/error).
         - Endpoint and key are Supabase secrets ICA_ENDPOINT and ICA_API_KEY, never in the app.
         - System prompts live on the server, one file per purpose, each with a version id that
           is logged in the question log. Prompts can change with a deploy, no app update.
         - Request and response bodies are never written to logs.
         - Before any non-team tester: PP-Q49 (IBM terms, retention, reachability). Phase 0
           checks that the privacy text (docs/privacy-policy.md) matches the provider's real
           retention.
  S7-C4  Purposes on ai-converse:
         - `route`: understanding through tool calls, LLD 21 §5.4.
         - `workflow_explain`: explain a workflow result.
         - `log` keeps its meaning.
         - No `open_loop` and no plan-then-run in step 7. Those are step 10. A question no
           workflow covers gets the template reply "I can't answer that yet" plus 3 suggestion
           chips (LLD 21 §10.0), not a plan.
  S7-C5  Privacy floor on every cloud call (LLD 09, PP-D57):
         - Never send: identity; salary or income totals; balances; account names or numbers;
           holdings; net worth.
         - Values that depend on them are placeholders (ACCOUNT_n, RESULT_n), swapped back on the
           phone.
         - Number guard (LLD 21 §11.2): every number in a cloud answer must match an
           app-computed value or the user's text. Otherwise the answer is replaced by the
           template and the trace shows why.
  S7-C6  App computes, AI explains (LLD 21 §1):
         - Models choose ids, word spans and templates. They never write amounts.
         - An amount must be one of the preparer's candidates.
         - Nothing is written without the user saving the review form.
         - Deletes always get a confirm dialog.
         - Account-level actions only open their screen (H9).
  S7-C7  One understanding format (H11):
         - `Understanding`, `Segment`, the 15 intents and the field types live in :core:domain.
         - The `Understander` port has a cloud adapter (this step) and a local adapter (Part I).
         - The validator and everything after it never know which adapter ran.
  S7-C8  Proposals become a sealed type (R5): log, create category, set limit, copy budgets,
         create account, edit entry, setting change.
         - The proposal table already stores action_name + input_json. Run the schema-auditor
           agent.
         - If ANY Room change is needed, STOP and ask (CLAUDE.md).
  S7-C9  Workflows:
         - Format v1 stays (H12).
         - New slot types: Category, Account, Amount, Words, Count, Direction (R7).
         - `explain.template` is a content-library key resolved per language (R6).
         - Workflows and templates ship in config/source/test.json, published to the test channel
           with server/scripts/admin-publish.mjs, never prod in this step.
         - A workflow whose actions or minAppVersion this app lacks is skipped.
  S7-C10 Counting (PP-D86, PP-D103, PP-Q45):
         - One use per question.
         - Ask-back replies reuse the requestId.
         - Simple reads, template workflows, settings, navigation and help understood on the
           phone or by the cloud are not counted.
         - The server decides, as in step 6.
  S7-C11 Trace (THEME §5, PP-D68, design/ai-trace):
         - One step per real event, never faked timing.
         - Each step: name, where it ran (tag "This phone" ok / "Penny cloud" hi), tool call in
           mono, result line, time.
         - Tapping a step opens its data and calculation. Tapping a cloud step opens exactly
           what was sent and what stayed.
         - Rail and dot show status (ok done, signal running, bad failed). This is a proposed
           THEME change (design/ai-trace/README.md); Phase 0 asks Udit, and the default is
           THEME as written if he says no.
         - "Reasoning" lines are only text the model returned as a field; never invent them.
  S7-C12 Languages: English, Hinglish, Hindi (PP-D96).
         - Templates, ask-backs and number words in all three.
         - Answers in the user's language; no translation step.
  S7-C13 Local model path (Part I), only if Udit confirms in Phase 0 (assumptions A1, A2):
         - :core:ailocal with ModelHost: load on intent, unload after 2 min idle or low memory,
           2 s limit.
         - LocalUnderstander adapter, device check, self-test.
         - Debug/internal "Load model from file".
         - On-demand Play AI pack for the model.
         - Fallback: Pro/Max -> cloud; Free -> "Use the + page".
  S7-C14 Built to switch:
         - Every new feature gets a feature key on day one (docs/formats/feature-keys.txt, add
           only).
         - Only canUse(key) decides; no plan checks anywhere (Konsist).
         - No limits in code.
         - Moving a key between plans in the test matrix must change behaviour after a config
           refresh with no code change (Part J proves it).
  S7-C15 New dependencies: NONE approved by default. Candidates:
         - OkHttp, only if :core:aicloud's current client can't stream;
         - Play AI Delivery (Part I);
         - LiteRT or ONNX Runtime (Part I).
         Each is a STOP-and-ask with name, version and reason.
  S7-C16 Data leaving the phone, APPROVED and nothing else:
         - what step 6 already sends;
         - the shaped request of S7-C5 for purposes route, log and workflow_explain;
         - the question-log fields of PP-D91.
  S7-C17 Least friction, tokens only, shared :core:ui components, five themes, sample-data rules,
         Roborazzi per screen per theme (CLAUDE.md, .claude/rules/ui-fidelity.md).
         - design/ai-trace is a layout contract, not a data source.

PHASE 0 — research and plan (parallel read-only subagents, then STOP)
  Subagents:
    (1) Code map: :core:aicloud, ai-converse and _shared/relay.ts, DebugEntitlements, the gate,
        Review.kt/ProposedEntry and the review form, the chat thread and trace UI from P11, the
        action registry and action names, Workflow.kt, config/source/*.json, admin-publish.mjs.
    (2) LLD 21 against the code: every conflict, every action in §7.1 that does not exist yet,
        every workflow in §10.5 and the actions it needs.
    (3) The ICA gateway API: how to call Claude Haiku with tools and streaming from Deno. Use
        only docs Udit gives you; ask him for them.
  Write in the chat:
    1. Files, modules and functions per part (A to L).
    2. The tool list for purpose `route` (one tool per intent, LLD 21 §5.4) as JSON schema,
       every argument an id or a word span.
    3. The list of new actions (name, input, output, read or write) and the starting workflows,
       each with its actions and slot types.
    4. Vault vs code conflicts. Include S7-C1 (PP-D104/PP-D105 vs what step 6 built), LLD 05/14
       corrections already listed in P12 G, and privacy-text item 6 (provider retention).
    5. Questions for Udit:
       (a) DebugEntitlements in internal builds too (S7-C2)?
       (b) Part I in this step, with Play AI packs (A1, A2)?
       (c) The trace dot = status change (S7-C11)?
       (d) ICA docs, a test call from his Mac, and PP-Q49?
       (e) Approval for any dependency in S7-C15 the plan needs.
  >>> STOP and wait for Udit's answers. <<<

PART A — domain contracts (pure Kotlin, :core:domain)
  A1 Understanding types (LLD 21 §5.1–5.2): Understanding, Segment(wordRange, intent, fields),
     the 15 intents, field types, Confidence. `Understander` port returning PennyResult.
  A2 Sealed Proposal (S7-C8):
     - Move ProposedEntry under it as Proposal.Log.
     - Migrate every caller.
     - The review form renders each case through one row contract.
  A3 Slot types (R7) in core/formats Workflow.kt; `explain.template` documented as a content key
     (R6); format version unchanged.
  A4 Feature keys for every step 7 feature (S7-C14); test matrix rows in config/source/test.json.
  A5 Konsist: :core:domain still pure; no plan checks; feature modules never import core.data.
  Tests:
    - every Proposal case round-trips through action_name + input_json;
    - existing review tests still pass;
    - schema-auditor report pasted in progress.md.

PART B — server: real model relay [Udit: ICA_ENDPOINT, ICA_API_KEY secrets; a test call from
         a deployed function proves ICA is reachable, else STOP and tell Udit (PP-Q49)]
  B1 _shared/model/: ModelProvider port, ica_haiku.ts (tools, streaming, timeout 20 s, one
     retry), fake.ts (scripted tool calls and text for tests).
  B2 relay.ts uses the provider. System prompts in functions/_shared/prompts/<purpose>.v1.md;
     the version goes into the question log. Token usage feeds the daily cap.
  B3 Route replies are tool calls passed back to the phone as JSON (the phone validates). Explain
     replies stream text.
  B4 Deno tests with fake.ts:
     - the quota edge still holds;
     - a retry counts once;
     - a provider timeout is not counted;
     - no body text in logs;
     - a malformed tool call is passed through for the phone to reject.
  Deploy to the hosted project only after Udit says so.

PART C — privacy floor (LLD 09) in a pure module (:core:ai or as Phase 0 decides)
  C1 Shaper:
     - identity stripped;
     - financial-core values turned into placeholders;
     - token table per request;
     - swap back on the reply.
  C2 Number guard (S7-C5). Report what it checked, for the trace.
  C3 Golden tests per language:
     - no financial-core value ever in the shaped body (property test over random data);
     - every placeholder swaps back;
     - an invented number is blocked.

PART D — preparer and amount normaliser (pure Kotlin)
  D1 Tokeniser with word positions.
  D2 Amount candidates:
     - digits, 1,23,456, k / lakh / hazaar;
     - number words in English, Hinglish, Hindi; dedh, dhai, sawa, saade;
     - Devanagari digits.
  D3 Date candidates: aaj, kal (yesterday or tomorrow by tense), parso, weekday names.
  D4 Option lists: the user's categories, accounts, recent entries, workflows shortlist
     (§10.2).
  D5 Fixtures file core/formats/src/test/resources/normaliser/*.json (≥ 100 per language). The
     same format is reused by the training repo later.

PART E — the harness core
  E1 CloudUnderstander: builds the route request (shaped), parses tool calls into Understanding.
  E2 Validator (LLD 21 §5.5).
  E3 Router (§6): intent -> proposals / workflow / template reply / ask-back / screen /
     refusal (§12.3).
  E4 Ask-backs (§9):
     - fixed templates, one slot word, money fields only;
     - at most two asks, the second as chips;
     - pending ask in the conversation state;
     - replies reuse the requestId.
  E5 Conversation state (§9.3): last workflow, pending ask, open batch (≤ 15 rows, R9), mixed
     message rule R8.
  E6 Trace events emitted for every step (S7-C11 fields).
  E7 Tests with a fake Understander for AI-U01, U02, U03 and every §19 row marked Fixed.

PART F — actions, workflow runner, starting workflows, templates
  F1 New actions from Phase 0 list 3 (reads mostly), each through ActionExecutor, returning
     PennyResult, with unit tests on a seeded DB.
  F2 Workflow runner v1:
     - slots from Understanding;
     - minAppVersion and missing-action checks;
     - template answers on the phone (H6, not counted);
     - workflow_explain for E-type workflows.
  F3 Starting workflows (§10.5, except affordability) and content-library templates in en,
     hinglish, hi, in config/source/test.json.
  F4 [Udit] publish the test channel (admin-publish.mjs publish test). The app picks it up.
  Tests: each workflow's answer numbers equal its actions' outputs.

PART G — writes by chat
  G1 Setup (AI-U06), edit / delete / undo (AI-U07, R16), settings by chat (§7.4 three classes),
     navigation and help (AI-U09), H9 account-level actions open screens.
  G2 All through the sealed proposals and the chat's inline form; deletes confirm; undo of a
     batch is one transaction.
  Tests: one per §7.4 class and per H9 action proving chat never runs it directly.

PART H — chat UI and the trace
  H1 Live trace per design/ai-trace and S7-C11:
     - status rail;
     - tags;
     - step detail (tool call, data, calculation);
     - cloud detail (Sent to Penny cloud, Kept on this phone, reply, swap, number guard);
     - collapse when done.
  H2 Answers: template or explanation, chart from the workflow result, follow-up chips,
     "Did I get that right?" (the No path is a no-op note until step 10).
  H3 Gate UI in chat:
     - lock at the entry point;
     - "Used 10 of 10 · resets 1 Dec" with free paths still working;
     - sign-in sheet at the cloud moment;
     - first-use cloud notice (gate 6).
  H4 Thinking line and CFO bubble while working (THEME §6); Reduce motion respected.
  H5 Roborazzi: running, step open, cloud step open, done, failed-and-retried, LimitReached, in
     all five themes; pixel-reviewer table empty.

PART I — local model path (only if Udit approved A1/A2 in Phase 0)
  I1 :core:ailocal: ModelHost (load on intent, unload 2 min / low memory, 2 s limit, R10),
     runtime port.
  I2 LocalUnderstander adapter: Laya pass A/B skeleton (§5.3) over the runtime port; until a
     trained model exists it runs whatever model file is loaded (or a fake).
  I3 Device check (LLD 15 §1) -> Supported / Marginal / Unsupported feeding the gate.
  I4 Debug and internal: "Load model from file" + 20-sentence self-test + speed check.
  I5 On-demand AI pack module for the model, download through Play AI Delivery, requested only
     when canUse(slm_logging) is Allowed.
  I6 Fallback per plan (S7-C13). Trace says "On this phone · local model".
  Tests: install state machine; fallback per plan; time limit.

PART J — edge cases and quality gates
  J1 A named test for every FC-127..FC-192 that step 7 covers (list them in progress.md).
  J2 server/scripts/route-check.mjs: 100 handwritten messages (en, hinglish, hi) through the
     hosted route purpose. It records intent, amount and workflow accuracy in progress.md; it
     is not a pass bar yet.
  J3 Privacy suite (C3) runs in CI.
  J4 Plan-switch proof (S7-C14): move `workflows` to Pro-only in the test matrix -> Free sees the
     lock after refresh, no code change.
  J5 ./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal
     assembleRelease; deno task check/test; supabase test db; tools/check_tokens.sh;
     scripts/check-no-sample-data.sh. All green.

PART K — phone test matrix [Udit, internal track]
  Accounts: one with a Max grant, one plain Free. Phone plan switch: Free / Pro / Max / Pack;
  online and airplane mode. Flows and expected results:
    "auto 250, dinner 300"                 -> two rows in the form, nothing saved until Save
    "auto wale ne 250 maange, 220 diye"    -> 220, or an ask-back
    11th cloud question on the Free account -> "Used 10 of 10", templates/+ page still work
    "food budget kitna bacha"              -> template answer, not counted
    "compare food with last month"         -> workflow + chart + explanation, one use
    "set theme to dark" / "turn on app lock" -> applies with undo / opens the screen
    "delete yesterday's petrol"            -> confirm dialog
    Tap a cloud step                       -> exact text sent; salary/balances under "Kept"
    Part I (if built): load model from file -> self-test -> trace says "This phone"
  Udit reports pass/fail per row; failures go back to the right part.

PART L — docs and close
  L1 docs/progress.md: step 7 complete, session log, P13 next part: none.
  L2 docs/architecture.md: ADRs for the model port, the understanding format, the sealed
     proposals.
  L3 docs/privacy-policy.md and docs/data-safety.md: real provider and retention.
  L4 List for Udit the vault notes to update:
     - Build Order: step 7 done;
     - LLD 21: any detail changed;
     - Decision Log: A1–A3 answers;
     - PP-D104 superseded.
     Claude does not edit the vault.
```
