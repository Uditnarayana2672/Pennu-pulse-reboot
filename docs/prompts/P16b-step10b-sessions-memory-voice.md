# Prompt 16b — Phase 2, step 10b: sessions, chat history, long-session context, memory and voice chat

Branch: `Penny-Pulse-Phase-2-Step-11` (changed 28 Nov: P17 parts A–F are on it, and P16b and P17 migrations must never be
on parallel branches), after "P16a done".
Order (28 Nov): part G, then part I, because part I needs part G's session end, titles and migration. Phase 0 checks
whether part H can wait until after P17 parts G–I.

**Design source (source of truth):** the vault's `09 Design/LLD/LLD 22.md` (version 2.1). Step 10b = LLD 22 §23 parts
G–K: sessions and chat history (§10), the conversation window and summaries (§9.5–§9.7), memory, the advice log and
session-end reflection (§11), the voice question → chat session flow (§13), and the question log client.
**Not in step 10:** knowledge/RAG, connectors, hands-free voice, talk-back, proactive loops, "Keep AI on this phone".

**Tool-neutral.** Runs in Codex, Antigravity or Claude Code.
- "In parallel" = at once with subagents, otherwise one after another.
- "STOP" = end the session and wait for Udit. Never decide a STOP item alone.
- Vault (read only, never edit): `/Users/lapify/My Drive/Vault/Penny pulse Vault`.

**One prompt, several sessions.** Phase 0, then ONE part per session. At the end of each part:
1. Commit "P16b part X".
2. Write "P16b next part: Y" in `docs/progress.md`.
3. Udit starts a fresh session and pastes this prompt again.

```
Read docs/progress.md first.
  - If it does not show "P16a done", STOP and tell Udit.
  - If it names "P16b next part: X", skip Phase 0 and run part X only.
Then read AGENTS.md (or CLAUDE.md), docs/server.md, docs/architecture.md (including the P16a
hybrid-loop ADR), docs/data-safety.md, docs/privacy-policy.md, docs/formats/backup.md,
docs/prompts/P16a-step10a-agent-loop.md, and from the vault:
  09 Design/LLD/LLD 22.md                (§9.5–§9.7, §10, §11, §13, §19.4, §22–§24)
  09 Design/LLD/LLD 21 AI End to End.md  (§9, §13)
  09 Design/LLD/LLD 09 Privacy Floor and Placeholders.md, LLD 10 Voice Capture.md,
    LLD 11 Chat and Visuals.md
  09 Design/THEME.md
  07 Decisions/Decision Log.md (PP-D42, PP-D60, PP-D66, PP-D69, PP-D91 and the LLD 22 approvals)
Plan first.

GOAL
  Every cold start (or 30 minutes in the background, or "New chat", or a voice question) opens a
  new chat session. Old chats are in Chat history with automatic titles the user can rename; any
  chat can be reopened and continued with fresh numbers. Within a session the full chat text is
  carried until 30 messages or 6k tokens, then folded into a rolling structured summary. When a
  session ends, one background call titles and summarises it and extracts what Penny can learn
  from the user's own words; Penny remembers people, category meanings, preferences and routines,
  asks once about goals, never saves sensitive facts, and uses memory masked in every later call.
  A spoken question opens a chat session where follow-ups can be typed or spoken.

NAMED CONSTRAINTS
  S10b-C1  Room changes only as approved in LLD 22 §24 #5: `chat_conversation` columns (title,
           title_source, summary_masked, summary_upto_message_id, ended_at, reflected_at,
           message_count) and new tables `penny_memory`, `penny_advice`. One migration, schema JSON
           committed, migration test (CLAUDE.md rule 8). Anything else: STOP.
  S10b-C2  Session rules exactly as LLD 22 §10.1. The 6-hour idle rule in ConversationState is
           removed. Empty sessions are not saved. Retention stays 60 days (PP-D69).
  S10b-C3  History is chat text only: user messages and Penny's final answer text (masked). Tool
           results, notes and traces never enter C6.
  S10b-C4  Window: 30 messages or 6k tokens → fold the oldest 20 into the structured summary
           (§9.5), keep the last 10 verbatim; summary ≤ ~600 tokens; code fallback when the
           summarise call fails (AL-63).
  S10b-C5  Background calls (`summarise`, `reflect`) are never counted against the allowance;
           a server-side daily cap per user (config, proposed 20); never run while locked; when
           offline they wait for the next app start.
  S10b-C6  Memory (§11.1): saved only from the user's own words. Every memory line stores the
           source message id and span; the MemoryValidator rejects lines whose span is not in a
           USER message, sensitive kinds, model guesses, and duplicates. Goals become one "keep?"
           card. Max 40 lines. Never sent to Penny's server except masked inside a model call;
           included in Drive backup (update docs/formats/backup.md; old backups still restore).
  S10b-C7  Masking (HL28): people names → {Pn}, goal amounts → refs, account names → ACCOUNT_n,
           income and balances → refs, user name → {USER_NAME}. Stored summaries are masked; the
           session token table is rebuilt on resume.
  S10b-C8  A user-set title is never changed by Penny (AL-64).
  S10b-C9  Question log (PP-D60, PP-D91): anonymous, no account id, opt-out, 90 days; masked
           question, lane, playbook id, turn actions and notes (masked), success, language. Never
           refs, memory, summaries or names.
  S10b-C10 No new screen or component without Udit's approval of a layout: Chat history, rename,
           "New chat" and "Things Penny knows about you" need sign-off in Phase 0.
  S10b-C11 Reuse P16a's ContextBuilder, AgentLoop, ModelRouter, PrivacyFloor and ask resolver;
           adding a method to a shared port = STOP and ask.

PHASE 0 — research, then STOP for Udit
  In parallel, read and report:
    a. chat_conversation / chat_message today, ConversationState, how ChatViewModel loads and
       creates conversations, the 60-day retention job.
    b. App lifecycle hooks available for "cold start" and "30 min in background" (process start,
       ProcessLifecycleOwner), and how the Speak overlay hands off today (step 8).
    c. learned_preference and the Settings "Things Penny has learned" screen; what memory can reuse.
    d. Drive backup contents and format version; what adding two tables needs.
    e. The relay: what `summarise` and `reflect` purposes need; daily cap support.
  Report in docs/progress.md under "P16b Phase 0", ending with questions for Udit:
    Q1 Approve the migration (S10b-C1) with the exact columns and tables listed.
    Q2 Layouts: Chat history, title rename, New chat entry, ask-card state on resume, "Things Penny
       knows about you" (comp or approval of a proposal, screenshots in the report).
    Q3 Daily cap for background calls (proposed 20 per user).
    Q4 Reflection kinds that auto-save (proposed: people, category meanings, preferences, routines)
       and the sensitive list that never saves.
    Q5 Any ambiguity found in a–e.
    Q6 The chat tables are in the separate ChatDatabase. Which database holds penny_memory and
       penny_advice? If they go in the main database, S10b-C1 needs two migrations: ask to approve.
    Q7 Can part H wait? Say what part I loses without it.
  STOP.

PART G — Sessions, chat history, titles, rename, resume
  - Migration per S10b-C1 (+ migration test, schema JSON).
  - SessionManager: §10.1 rules; ends a session when a new one starts or the process dies; marks
    ended_at; never saves an empty session.
  - Titles (§10.3): code title from the first message's intent/playbook at once; RENAME_CHAT
    intent (L1) and rename from the header and history; title_source honoured.
  - Chat history screen (§10.4) and "New chat" per the approved layout; delete with confirm.
  - Resume (§10.5): messages, traces and visuals as stored; snapshot rebuilt with the "Numbers
    updated to today" line; old asks and forms marked expired; old refs never reused.
  - Tests: every §10.1 row; empty session not saved; title rules; rename by chat and by UI; resume
    after data changed (AL-38); retention keeps memory lines (AL-65); screenshot tests per layout.

PART H — Conversation window and summaries
  - ConversationWindow: S10b-C3 and C4; C6 = summary + verbatim tail; masked text from
    chat_message.text_masked.
  - `summarise` purpose on the server (not counted, daily cap); structured summary format
    (TOPICS, DECISIONS, STATED, OPEN, REFS USED) with placeholders; code fallback from state.
  - Runs in the background after an answer when the trigger is hit; never blocks the user.
  - Tests: trigger at 30 messages and at 6k tokens first; second fold updates the summary; failure
    → code summary; resumed chat uses summary + last 10; canaries never in a summary body.

PART I — Memory, advice log, reflection, "Things Penny knows about you"
  - penny_memory (kind, text_masked, values kept on the phone, source message id + span, created,
    last_used) and penny_advice (advice masked, playbook, date, outcome).
  - `reflect` purpose (not counted, daily cap): input masked transcript + current memory; output
    title, final summary, candidates with evidence. MemoryValidator per S10b-C6; goals → one
    "keep?" card; contradictions replace older lines (AL-34); sensitive never (AL-36).
  - C4 in ContextBuilder now includes ≤ 10 relevant memory lines + last 3 advice outcomes;
    people as {Pn}.
  - Advice log: accepted proposals and action chips recorded; outcome added by code at the next
    period end.
  - Settings screen per the approved layout: list, delete one, forget all (confirm); chat intents
    "forget X", "what do you know about me" (L1). One-time "Penny remembered N things · See" line
    at the next session start.
  - Drive backup includes both tables (format version bump if needed; old backups restore).
  - Tests: AL-30 to AL-39, AL-63 to AL-66; validator rejects model guesses and assistant-only
    spans; backup round trip with memory; canaries.

PART J — Voice question → chat session
  - Per LLD 22 §13: logs stay in the Speak overlay; a question (or the question half after
    Save/Discard) opens a NEW chat session with the transcript as the first message; the composer
    is ready with keyboard and mic; follow-ups by voice or typing stay in that session; ask-card
    replies by voice go through the resolver.
  - Locked: voice logs only (local), questions ask to unlock and keep the words.
  - Tests: each §13 row; screenshot of the chat opened from voice.

PART K — Question log client, golden set additions, docs
  - Question log sink per S10b-C9; Settings switch in the existing Privacy section; first-cloud
    notice wording; docs/data-safety.md and docs/privacy-policy.md updated (still "not ready to
    publish" until PP-Q49).
  - Golden set: add ≥ 20 multi-turn session cases per language (follow-ups across 10+ messages,
    resume, memory used masked).
  - K-phone [Udit]: write docs/test-plans/P16b-part-K.md, then STOP. Flows: cold start opens a new
    chat; 30 min background; history, rename, resume with changed data; a 35-message session
    (summary visible in an internal debug view); reflection after a session mentioning a friend and
    a category meaning, then "what do you know about me"; forget one and forget all; goal "keep?"
    card; voice question → chat → spoken follow-up; backup and restore keep memory; question log
    off sends nothing; canary check in the server log.
  - After Udit records results: docs/architecture.md ADRs (sessions, window, memory and
    reflection); docs/progress.md; vault notes for Udit (list only). Write "P16b done. Step 10
    complete."

DEFINITION OF DONE
  - Every in-scope LLD 22 §19.4 row and every §10.1 rule have named passing tests.
  - Migration test passes; old backups restore.
  - ./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal
    assembleRelease, deno task check, deno task test, supabase test db, tools/check_tokens.sh,
    scripts/check-no-sample-data.sh all green.
  - Part K run by Udit, results recorded.
```
