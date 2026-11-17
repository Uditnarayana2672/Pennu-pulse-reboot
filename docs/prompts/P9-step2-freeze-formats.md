# Prompt 9 — Phase 2, step 2: freeze the formats (feature keys, action names, workflow file, backup v2)

**Status: DRAFT for Udit.** Written by Claude Code on 17 Nov 2026 after P8 (step 1 complete), from the refresh pass
below (`PP-D73`). Nothing here is built. Answer the decisions in §B (or edit the prompt), then paste the fenced block.

Branch: `Penny-Pulse-Phase-2`. Design source: the vault's `09 Design/LLD/` notes 02, 03, 04, 05, 08 and 16. Start Claude Code
with `claude --add-dir "/Users/lapify/My Drive/Vault/Penny pulse Vault/09 Design"`.

---

## A. Refresh pass: the LLD notes against the code after P8

| Area | LLD says | Code today (after P8) | Gap for step 2 |
| --- | --- | --- | --- |
| Feature keys (LLD 05 §3) | `FeatureKey` value class, known keys as constants **in `:core:domain`**; unknown keys from config ignored | `FeatureKey` lives in `:core:actions` (`ActionSpec.kt`) with two keys, `screens_all` and `reads_basic`; `FeatureGate.canUse(key: String)` in `domain.gate`, bound to `{ true }` in `:app` | Move to domain, add every §3 key, type the gate (`canUse(FeatureKey)`), freeze the list |
| Action names (LLD 04 §1, §6) | `ActionSpec` has `schemaVersion`, `description`, `inputSchema`, `aliases`; `Action.decode(json)` and `project(output)`; `ActionContext.requestId` | 33 actions with `name`, `kind`, `featureKey`, `lockSafe`, `outputFields`, `aliases` (always empty). No `schemaVersion`, `description`, schema, decode or project (P8 S1-C8 deferred JSON). `CatalogueTest` checks the LLD 04 §7 rules | Add `schemaVersion` + `description`; freeze names (and input field names, if §B Q5 says so) with a committed golden that fails CI on a rename or removal without an alias |
| Workflow file (LLD 08 §4) | Fields `id`, `version`, `minAppVersion`, `featureKey`, `examples`, `slots`, `steps`, `explain`, `visual`; lives in the signed config payload (LLD 05 §5) | Nothing | A domain model + a strict parser for one workflow file and a validator (unknown action → skipped, FC-23). No runner (step 7), no config download (step 3) |
| Backup (LLD 16 §1–§2) | Format **v2**: magic `PPBK`, `formatVersion` 2, `schemaVersion`, `appVersion`, `createdAt`, **Argon2id** params, salt, recovery-wrapped data key in a plain header; body AES-256-GCM zip of database + **settings subset** + manifest with per-part SHA-256; a generated 24-character **recovery code** (no user password); device-wrapped key on the phone; keep the last **7**; `.ppbak`; exclusions (chat, models, prices, config cache, mistake stats, open proposals) | Format 1: magic `PPB1` (`0x50504231`), **user passphrase ≥ 12 characters** stored encrypted with a Keystore key, **PBKDF2-SHA256 600,000 rounds**, header (magic, rounds, salt, IV) as GCM AAD, body = zip of `manifest.json` + `database.db` (+ `-wal`/`-shm`); manifest has app/schema version, row counts, device id, created time, database SHA-256; keeps the last **5**; files `PennyPulse-<time>-<uuid>.ppb`. No settings in the backup (theme and lock are lost on restore). No excluded tables yet (none of them exist) | Everything in the v2 column; v1 files must stay restorable with the old passphrase (FC-109) |
| Schema | Room version is part of the backup header | `PennyDatabase.VERSION = 2`; `balance_anchor` (LLD 02 step 1) already exists | None. Step 2 adds no tables |
| LLD status | Every LLD note is `proposed`; CLAUDE.md: "Build only what is decided" | — | Udit marks LLD 04 §1/§6, 05 §3, 08 §4 and 16 §1–§2 `decided` (or edits them) before this prompt runs |

Also found:
- Build Order step 1 includes the AI tokens (`soft`, `hi`, `signal`, `scrim`, `quote`, `mono`); P8 skipped them (S1-C8). They are still unbuilt.
- `kotlinx-serialization-json` and its Gradle plugin are in the version catalog (`apply false`) but no module uses them yet.
- No Argon2 implementation is available in the JDK or on the classpath; Argon2id means a new third-party dependency.

## B. Decisions for Udit before this runs

| # | Question | Recommendation |
| --- | --- | --- |
| Q1 | Argon2id needs a new library (e.g. Bouncy Castle or lazysodium). The recovery code is generated, ~120 bits of randomness, so a slow KDF adds almost nothing against guessing. | **PBKDF2-SHA256 (built in) for the recovery code**, KDF id and parameters stored in the header so Argon2id can be added later without a new format. Amend LLD 16 §1. |
| Q2 | LLD 16 says the format freezes in step 2 but the recovery-code flow ships "when backup is next touched". A v2 header carries the recovery-wrapped key, so the format and the flow are one change. | **Ship the recovery code with v2 in this step.** |
| Q3 | Existing installs back up with a passphrase (v1). | v1 files stay restorable with their passphrase forever. On update, the next backup asks once to create a recovery code (shown once, type back the last group); until then v1 backups continue. |
| Q4 | Keep the last 5 (code) or 7 (LLD)? | 7, per LLD. |
| Q5 | Freeze only action **names** (+ `schemaVersion`) now, or also each action's **input field names** (needed by workflow slots)? The latter means `@Serializable` inputs and first use of kotlinx.serialization. | **Both.** Workflows (step 7) bind slots to input fields; freezing names alone leaves the part that breaks. Decoding stays out until step 7. |
| Q6 | Settings subset in the backup: which? | Theme, reminder time, quiet hours, intention (profile fields are already in the database). The app lock and its PIN are **never** in a backup. |
| Q7 | AI tokens (step-1 gap): here, or with the first AI screen (step 5)? | Step 5, with the screens that use them (YAGNI). Record the deferral in Build Order. |
| Q8 | `.ppb`/`PPB1` or `.ppbak`/`PPBK` for v2? | `.ppbak` and `PPBK`, as LLD 16; the reader recognises both magics. |

---

```
Read docs/progress.md first. If it names a "next part" for P9, skip Phase 0 and run that part
only. Otherwise start at Phase 0.
Also read CLAUDE.md and docs/prompts/P9-step2-freeze-formats.md §A-§B (the refresh pass and
Udit's answers), and from the vault: LLD 04 §1 and §6, LLD 05 §3 and §5, LLD 08 §4, LLD 16
(all), LLD 03 §3. Plan mode first.

GOAL OF STEP 2: the four formats that are expensive to change later are fixed, versioned and
guarded by tests: feature keys, action names (and input field names), the workflow file, and
the backup file (v2). The app behaves as today except backup setup, which now issues a
recovery code instead of asking for a passphrase.

NAMED CONSTRAINTS
  S2-C1  A frozen format is protected by a committed golden file and a test that fails on any
         rename or removal. Additions are allowed; a rename needs an alias; a removal needs a
         deprecation entry. The golden files live in docs/formats/.
  S2-C2  Old data stays readable: v1 backups restore with their passphrase for as long as the
         app ships (FC-109). Unknown feature keys and unknown workflow fields are ignored, never
         crash (LLD 05 §3).
  S2-C3  No behaviour change outside backup setup. Every existing test and screenshot passes;
         new goldens only for the recovery-code screens.
  S2-C4  Crypto from the JDK/Android only (Q1). No new third-party dependency without Udit.
  S2-C5  Never in a backup: the app lock PIN and its hash, chat, model files, price tables,
         config cache, rebuildable stats, open proposals and transcripts (LLD 16 §2). The
         exclusion list is code, tested, and covers tables that do not exist yet by name.
  S2-C6  YAGNI: no workflow runner, no config download or signature check (step 3), no plans
         or billing (step 6), no AI tokens (Q7).
  S2-C7  One part per session; Udit commits ("P9 part X"). docs/progress.md gets "next part: X".

PHASE 0 — check, then STOP
  - Confirm §B answers are in this file and the LLD notes it needs are `decided`. If not,
    list what is missing and stop.
  - comp-reader: the backup setup and restore screens in design/reference/Penny_Pulse.html
    (recovery code shown once, type back the last group, restore with a code). If the comp
    has no such screens, say so and propose the smallest flow that reuses existing sheets.
  - Present: the golden file formats, the v2 header byte layout, the key-wrapping sequence,
    the migration path for passphrase users, and the part order. >>> WAIT FOR UDIT <<<

PART A — Feature keys
  - FeatureKey moves to :core:domain (domain.gate) with every LLD 05 §3 key as a constant;
    FeatureGate.canUse(FeatureKey); `{ true }` stays the binding. ActionSpec uses it.
  - docs/formats/feature-keys.txt (one key per line) + a test: every constant is listed, no
    listed key is missing, parse of an unknown key is ignored.

PART B — Action names and input fields
  - ActionSpec gains schemaVersion (1 for all 33) and a one-line description.
  - Inputs become @Serializable (first use of kotlinx.serialization in :core:domain and
    :core:actions); no decode path yet.
  - docs/formats/actions.txt: name, schemaVersion, kind, featureKey, lockSafe, input fields,
    output fields with sensitivity. Test: the catalogue matches the file; a rename without an
    alias or a removal fails with a message saying what to do. CatalogueTest keeps its rules.

PART C — Workflow file
  - Domain model WorkflowDefinition (LLD 08 §4 fields) + a strict JSON parser and validator in
    a new pure-Kotlin package (no runner): unknown top-level fields ignored, a step naming an
    unknown action or a slot naming an unknown input field marks the workflow skipped (FC-23),
    minAppVersion honoured.
  - docs/formats/workflow.schema.md + one sample workflow (monthly_savings: get_income →
    get_spending → savings_this_month) parsed and validated against the real catalogue.

PART D — Backup v2 (recovery code)
  - New header (PPBK, formatVersion 2, schemaVersion, appVersion, createdAt, KDF id and params,
    salt, recovery-wrapped data key, IV) as GCM AAD; body zip adds settings.json (Q6) and
    per-part SHA-256 in the manifest; exclusions applied to the database copy (S2-C5).
  - Random AES-256 data key, wrapped by the recovery key (KDF of the recovery code) inside the
    file and by an Android Keystore key on the phone; daily backups need no prompt.
  - Recovery code: generated, 24 characters in groups, shown once, confirm by typing the last
    group; Settings can issue a new code (re-wraps the key for future backups).
  - Reader accepts v1 (passphrase) and v2 (code); keep the last 7; `.ppbak`; v1 users are asked
    once for a code at their next backup (Q3).
  - Tests: v1 file still restores; v2 round trip; wrong code fails on the GCM tag with no
    write; a schema newer than the app is refused; excluded tables never reach the file;
    the lock PIN is never in it; header tampering fails.

FINAL — verification and docs
  ./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug, tools/check_tokens.sh,
  scripts/check-no-sample-data.sh: all green. docs/progress.md "Step 2 complete";
  architecture.md: an ADR for the frozen formats pointing at docs/formats/. List design
  corrections for Udit (Claude Code does not edit the vault).

DONE WHEN:
  - docs/formats/ holds feature-keys.txt, actions.txt and workflow.schema.md, each guarded.
  - A v2 backup made on the emulator restores on a fresh install with the recovery code, and
    a v1 backup still restores with its passphrase.
  - All checks green; the app otherwise behaves as before.
```

## Parts at a glance

| Part | What | Touches |
| --- | --- | --- |
| A | Feature keys frozen | :core:domain, :core:actions, :app |
| B | Action names + input fields frozen | :core:actions, :core:domain |
| C | Workflow file model, parser, validator | :core:domain (new package) |
| D | Backup v2 with recovery code | :core:backup, :feature:settings |
| Final | Verification, docs | — |
