# Prompt 10 — Phase 2, step 4: rule engines around a save

Branch: `Penny-Pulse-Phase-2`. Runs after P9 (steps 2 and 3 complete).
Tool: **GitHub Copilot, agent mode** (VS Code). The workspace folder holds this repo, the
`penny-pulse-site` repo and the Penny Pulse Vault.

**How to run it with Copilot.** Copilot has no plan mode and no sub-agents, so the prompt is split
into parts. Paste this whole file into a new agent chat. It does Part 0 and STOPS. You answer.
Then for each later part: start a NEW chat (keeps its context small), paste this file again, and
say "Run part X". Every part ends by committing and writing "P10 next part: Y" in
`docs/progress.md`.

```
You are working in this repository on branch Penny-Pulse-Phase-2. Follow CLAUDE.md in the repo
root as the project rules (they apply to you even though the file is named for Claude).
Read docs/progress.md first. If it does not say "Steps 2 and 3 complete", STOP and say which P9
part is missing. If I named a part ("Run part X"), run only that part.

Design sources (in the vault folder "Penny pulse Vault" in this workspace; read, never edit):
  09 Design/LLD/LLD 06 Post-Log Slot and Rule Engines.md   (the main spec for this step)
  09 Design/LLD/LLD 03 Core Contracts.md §4                (domain events)
  09 Design/LLD/LLD 02 Data Model.md §4                    (new tables)
  09 Design/LLD/LLD 18 Content Education and Ads.md §1-§2  (content items, rotation)
  09 Design/THEME.md §5 (Check before saving dialog), §6 (motion: pulse, toast)
  03 Features/Mistake Check.md, Budget Threshold Warning.md, Quote Engine.md,
  Post-Log Insights.md, Post-Log Reward.md
Visual source: design/Penny_Pulse_Themes.html (open it in a browser; the "Check before saving"
dialog is under Jump to → "Check before saving"; Settings rows under Jump to → "Settings").

GOAL
  After a manual save the app shows at most ONE useful line: a budget warning, else a fitting
  quote, else an insight, else nothing extra; every save gets the pulse. Before a manual save,
  an amount that looks clearly wrong opens the "Check before saving" dialog with a one-tap fix.
  No AI model anywhere in this step (PP-D61).

NAMED CONSTRAINTS
  S4-C1  Mistake check runs BEFORE the row is written, as the dialog in THEME.md §5 (PP-D67
         replaces "after saving" in PP-D38). It never blocks: "Save as it is" always works.
         Normal entries never see it.
  S4-C2  Post-log order, first match wins: budget threshold warning -> specific quote -> insight
         -> nothing. At most one per save. Quotes at most once per app session (session ends
         after 30 min in the background).
  S4-C3  Domain events are emitted only AFTER the database transaction commits, through a small
         in-memory DomainEventBus in :core:domain (LLD 03 §4). Consumers are idempotent.
  S4-C4  All rules are pure Kotlin in a new module :core:rules (depends on :core:domain only).
         Each rule is its own class registered with Hilt @IntoSet and ordered by priority, so a
         new rule never edits existing code. No `when` over rule types.
  S4-C5  Thresholds, quote and insight wording live in the signed config ("limits" and a new
         "content" section). A copy of the content ships inside the app as the fallback
         (P9-C5: never empty, never crash on a bad section).
  S4-C6  Gated by feature keys mistake_check, quotes, insights (FeatureGate). Today's prod
         config enables only screens_all and reads_basic, so this step must add these three
         keys to config/source/test.json and prod.json, bump configVersion, sign and publish
         (docs/formats/config.md has the steps; Udit runs the signing).
  S4-C7  Room schema change v2 -> v3 is APPROVED by this prompt for exactly these new tables:
         keyword_category_stat, keyword_amount_stat, category_amount_stat, mistake_suppression,
         content_shown, threshold_crossing (category_id, period_id, threshold, crossed_at).
         Migration + migration test + exported schema JSON. Stats tables are rebuildable from
         txn and are excluded from backup restore checks (rebuilt after restore).
  S4-C8  Least friction (CLAUDE.md): no new screen. Settings gains ONE group "After you log" with
         three rows only: Check unusual amounts (switch), Quotes (On / Encouraging only / Off),
         Insights (switch). Nothing else.
  S4-C9  Edits, deletes, transfers and backfilled dates (occurred before today) never get a
         quote, insight or pulse; edits re-run the mistake check only if the amount or category
         changed.
  S4-C10 No new third-party dependency. Tokens only in UI. Sample data rules apply.

PART 0 — read and plan, then STOP
  Read the files above plus: the Add page (AddViewModel, AddScreen, toastText), SaveTransaction
  path through LogTransactionAction, the current save toast (title + second line with limit left
  and streak, from P5), Settings screen, PennyDatabase and its migrations, :core:config gate.
  Write in the chat:
    1. The exact classes, files and modules you will create or change, per part.
    2. How the post-log line appears. PROPOSAL to confirm with Udit: keep the existing save toast
       and its title; when a rule fires, its text REPLACES the toast's second line (tap shows
       "Why this?"); when nothing fires, the current second line (limit left, streak) stays.
       Say if the specs (S-ids) or the comp say otherwise.
    3. The table schemas for S4-C7 with indexes.
    4. Any conflict between LLD 06, the feature notes and the code.
  >>> STOP and wait for Udit's answers. <<<

PART A — events, stats and the mistake check
  A1 DomainEventBus (SharedFlow, extraBufferCapacity, no replay) in :core:domain; events
     TransactionSaved(id, direction, amountMinor, categoryId, accountId, channel, isEdit,
     isBackfill, occurredOn) and TransactionDeleted(id, categoryId, amountMinor). Emitted by the
     save, edit and delete use cases after commit. Unit tests: no event on rollback.
  A2 Room v3 migration and DAOs for the S4-C7 tables, with migration test.
  A3 StatsUpdater (consumer): updates the three stats tables on save, edit and delete. Median
     and a robust spread (median absolute deviation); recent entries weigh more (half-life
     90 days). Rebuild-from-scratch function for after restore. Tests with fixed data.
  A4 Note tokenizer (pure): lower-case, split on whitespace and punctuation, keep any script
     (Devanagari etc.), extract quantities ("5 eggs", "2 kg"). No word lists. Tests in English,
     Hinglish and Hindi script.
  A5 MistakeCheck implements PreSaveCheck (LLD 06 §3): checks A category mismatch, B extra zero,
     C keyword outlier, D category outlier (no note, extreme only); scorer (one strong A or B, or
     two agreeing); suppression lookup; one combined suggestion. Thresholds from config limits
     with these defaults: A >= 70% of >= 3 entries; B amount/10 or /100 within 20% of keyword
     median with >= 3 entries; D needs >= 5 entries. Runs in < 50 ms. Table-driven tests
     including the eggs example from Mistake Check.md.
  A6 Logger integration: on Save, if the gate allows mistake_check and the setting is on, run
     the check; if it suggests, show the dialog (THEME.md §5, :core:ui dialog component):
     category icon, "Check before saving", "Mistake check · rules on this phone", one sentence,
     two pick rows (suggested fix / "It's right · save as it is"), Save. "It's right" stores a
     suppression. Then save through the executor as today.
  A7 Tests: ViewModel tests for dialog shown / not shown / fix applied / save as is.

PART B — post-log slot, budget warning, pulse
  B1 PostLogRule interface, PostLogContext, PostLogCard (Warning, Quote, Insight) and the slot
     consumer in :core:rules (S4-C2, S4-C4). Session tracker (30 min background ends a session).
  B2 BudgetThresholdRule: fires only when 80% or 100% is CROSSED by this save (before < t <=
     after); remembered in threshold_crossing per category, period and threshold so it never
     fires twice; "Food now 82% used". Tests: crossing, not crossing, limit changed mid-period,
     no limit.
  B3 Pulse: a thin heartbeat line across the save toast (500 ms) and one light haptic; a new
     save cancels a running pulse; Reduce motion = static check mark (THEME.md §6).
  B4 Toast integration per the answer to Part 0 question 2.

PART C — quotes, insights, content, settings
  C1 Content section v1 in :core:formats: items {id, type quote|insight_text|tip, lang, tags
     (situation, tone), body, source}. Bundled fallback library in app assets. Seed with ONLY:
     Franklin, "Beware of little expenses; a small leak will sink a great ship." (The Way to
     Wealth, 1758; tags small_leaks, cautionary) plus original Penny Pulse lines written as
     "Penny Pulse" (no famous attributions). Udit will add verified quotes later.
  C2 SpecificQuoteRule (Quote Engine.md): situations top to bottom (essential/sensitive never
     cautionary; budget crossed; big purchase > 3x usual; 3+ small discretionary entries in one
     category in 7 days; investing transfer is excluded this step because transfers get nothing,
     S4-C9; income; milestones). Default situation never fills the slot. Least recently shown,
     no repeat within 30 days (content_shown), ties by id + date. Never two cautionary in a row.
     "Essential" = category bucket NEEDS or flexibility 1; unknown = essential.
  C3 InsightRule set (Post-Log Insights.md): pace, repetition, vs same point last month,
     streak, firsts, no-spend days. Each a class with a usefulness score; pace wins ties. Wording
     from content (insight_text) with placeholders filled on the phone.
  C4 "Why this?": tapping the line shows the rule that chose it in one sentence.
  C5 Settings "After you log" group (S4-C8), stored in DataStore, read by the rules.
  C6 Config: add mistake_check, quotes, insights to test.json and prod.json, bump configVersion,
     add default thresholds under limits and the content section; Udit signs and publishes both;
     update the bundled config.

PART D — verify and document
  - Write tests from LLD 06 and this prompt (not from the code) for: the slot order, once per
    session, crossing memory, mistake-check thresholds and suppression, quote guardrails.
  - Screenshot tests: the dialog in all five themes; the toast with each card type.
  - ./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug; tools/check_tokens.sh;
    scripts/check-no-sample-data.sh. All green.
  - docs/progress.md: "Step 4 complete", the rules table, the config versions published, and a
    list of design corrections for Udit (do not edit the vault).

DONE WHEN
  - A clearly wrong amount (e.g. 2,400 for a usual 240 lunch) opens the dialog; a normal one doesn't.
  - Crossing 80% shows the warning once; a quote shows at most once a session; otherwise an
    insight or nothing; every save pulses.
  - The three Settings rows work and the gate keys switch the features off.
  - Room v3 migration tested. All checks green. Nothing else on screen changed.
```
