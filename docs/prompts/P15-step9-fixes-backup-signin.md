# Prompt 15 — Fixes before step 10: Google sign-in, Drive backup and restore, step 9 flaws

Branch: `Penny-Pulse-Phase-2-Step-9-Fixes`, cut from `Penny-Pulse-Phase-2-Step-8` at "step 9 done" (`deb5dcea`).
Step 10 (P16a, then P16b) starts only after this prompt's part F is committed.

**Tool-neutral.** Written to run in Codex, Antigravity or Claude Code.
- Where it says "in parallel", tools with subagents may run them at once; others run them one after another.
- Where it says "STOP", end the session and wait for Udit. Never decide a STOP item alone.
- Vault (read only, never edit): `/Users/lapify/My Drive/Vault/Penny pulse Vault`.

**One prompt, several sessions.** Phase 0, then ONE part per session. At the end of each part:
1. Commit "P15 part X".
2. Write "P15 next part: Y" in `docs/progress.md`.
3. Udit starts a fresh session and pastes this prompt again.

Parts marked **[Udit]** need something only Udit can do (a console, a secret, a phone). The part lists it and STOPS.

```
Read docs/progress.md first.
  - If it does not show "step 9 done", STOP and tell Udit what is missing.
  - If it names "P15 next part: X", skip Phase 0 and run part X only.
Then read CLAUDE.md (or AGENTS.md once it exists), docs/drive-setup.md, docs/server.md,
docs/architecture.md (backup ADRs and Part G), docs/formats/backup.md, and from the vault:
  09 Design/LLD/LLD 00 Index.md, the backup and sign-in LLDs it lists
  07 Decisions/Decision Log.md: PP-D30 and every decision about backup, sign-in and the key
Plan first; write nothing in Phase 0 except AGENTS.md and the Phase 0 report.

GOAL
  1. "Sign in with Google" works on debug, internal and release builds.
  2. Turning on automatic backup works, and keeps working after the Google account is removed
     and added again any number of times.
  3. Restore works every time it is tried: fresh install, same phone, other phone, after the
     account was removed and re-added, after several backups, after a wrong passphrase.
  4. The step 9 flaws Udit lists in Phase 0 are fixed.

NAMED CONSTRAINTS
  F-C1  Reproduce before fixing. Every bug gets a written reproduction (steps, build type,
        expected, actual, logcat lines) in the Phase 0 report before any code changes.
  F-C2  No change to the backup file format or the encryption (BackupCrypto v-current) unless
        Phase 0 shows it is the cause; then STOP and ask. Old backups must still restore.
  F-C3  No change to a shipped Room schema (CLAUDE.md stop-and-ask).
  F-C4  No new third-party dependency without asking.
  F-C5  A failure the user can fix (consent revoked, account removed, wrong passphrase, no
        network) shows one plain message and the one action that fixes it. Never a silent
        failure, never a stack trace, never "Something went wrong" alone.
  F-C6  Least friction (CLAUDE.md): no new screen or toggle the comp does not show; messages
        reuse the existing Settings → Backup panel and the existing snackbar/notification.
  F-C7  Everything that runs in the background (BackupWorker) must handle "needs the user"
        without UI: it records the state, posts one notification, and stops retrying until the
        user acts.

PHASE 0 — research and report (read only), then STOP for Udit
  0.1 Create AGENTS.md at the repo root: the same rules as CLAUDE.md, written for any coding
      tool (no tool-specific commands). CLAUDE.md stays; both point to each other. Commit it.
  0.2 Ask Udit, in the report, to list the step 9 flaws he has seen (screen, steps, expected,
      actual). Do not guess them. Part D is built from that list only.
  0.3 In parallel, read and map:
      a. Sign-in: core/auth (CredentialManagerGoogleId, SignInMessage), app/build.gradle.kts
         (GOOGLE_WEB_CLIENT_ID comes from the Gradle property `pennypulse.googleWebClientId`
         and silently becomes "" when the property is missing), every build type and signing
         config, the server's auth-exchange function.
      b. Backup: core/backup (BackupCoordinator, BackupWorker, BackupPreferences,
         GoogleDriveAuthorization, DriveTransport, BackupCrypto, SnapshotArchive) and
         feature/settings BackupPanel.
      c. Restore path end to end: which Drive file is chosen, how the passphrase is asked,
         how the database is replaced, what happens on failure halfway.
  0.4 Write the likely causes, each with the evidence for it. Check at least these:
      - Web client id empty in internal/release builds (property not set where they are built).
      - OAuth Android clients: one per signing key? debug, upload, and Play app signing SHA-1
        all registered for the package? (List the SHA-1s the build uses; Udit checks the console.)
      - authorizeSilently() is used by the worker; after the account is removed and re-added,
        silent authorization fails (consent belongs to the old account) and nothing asks the
        user again, so automatic backup can't be turned on or stops.
      - The chosen account is not stored, or a stale account/token is reused.
      - Restore lists files from a different Drive account than the one that wrote them, or
        picks the wrong file when several backups exist.
      - A failed restore leaves the database half replaced or a stale lock/state flag set, so
        every later restore fails.
      - Wrong passphrase counted or cached so the right one is refused later.
  0.5 The report (docs/progress.md, under "P15 Phase 0"): reproductions, causes ranked by
      evidence, the planned fix per part, the test list, and the [Udit] checks below.
  [Udit] before part A:
      - Send the step 9 flaw list.
      - In Google Cloud console: list the OAuth clients (Web + Android) with their SHA-1s;
        in Play Console: the app signing SHA-1 and upload SHA-1.
      - Confirm where internal/release builds get `pennypulse.googleWebClientId`.
  STOP.

PART A — Google sign-in
  - Fail the build (not the app) when GOOGLE_WEB_CLIENT_ID is empty for internal and release.
  - Every Credential Manager error maps to a SignInMessage with one action (retry, add an
    account, update Play services, no network). Cancel by the user is not an error.
  - The doc docs/drive-setup.md lists every SHA-1 that must be registered and where each comes
    from; add a script `scripts/print-signing-sha1.sh` that prints the SHA-1 of each local
    signing config.
  - Tests: message mapping for every error type; build check.
  - [Udit] register any missing SHA-1 / client, then test sign-in on an internal build.

PART B — Drive authorization and automatic backup
  - Store the account the user chose (email hash or account id, never shown to the server).
  - Turning on automatic backup always runs interactive authorization first (activity
    present). Only after the scope is granted is the toggle on.
  - BackupWorker uses silent authorization; on NeedsDriveConsent or a missing/changed
    account it: sets state NEEDS_RECONNECT, posts one notification "Backup paused · Reconnect
    Google Drive", stops retrying (F-C7). Opening it runs interactive authorization and
    resumes.
  - Account removed from the phone: detected on next run → NEEDS_RECONNECT; re-adding any
    account and reconnecting works every time (test: remove/add 5 times in a row).
  - Manual "Back up now" uses the same authorization path.
  - Tests: state machine (OFF, ON, RUNNING, NEEDS_RECONNECT, FAILED_NETWORK) with fakes for
    the authorization client and transport; worker never loops on a consent error.

PART C — Restore every time
  - Restore lists the backups of the account the user picks now, newest first, with date,
    phone name and app version; the newest valid one is preselected.
  - Restore is all-or-nothing: decrypt and verify into a temporary database file, run the
    integrity check and migrations on it, then swap in one step. Any failure leaves the current
    data untouched and clears every restore-in-progress flag.
  - Wrong passphrase: "That passphrase doesn't open this backup" with retry; nothing is cached
    or counted against later tries.
  - A backup from a newer app version: the existing newer-schema message (C-31).
  - After a restore, automatic backup keeps its setting but asks to reconnect if the account
    differs.
  - Tests: restore after 1, 2 and 5 earlier restores; after remove/add account; with 3 backups
    present; wrong then right passphrase; failure halfway (current data unchanged); old-format
    backup still restores.

PART D — Step 9 flaws (from Udit's Phase 0 list only)
  - One commit per flaw, each with a reproduction test that fails before and passes after.
  - Anything that needs a design change: STOP and ask.

PART E — [Udit] phone test matrix
  Write docs/test-plans/P15-part-E.md with these flows on an internal build, then STOP:
  sign-in fresh; sign-in after sign-out; auto backup on; remove account → notification →
  reconnect; repeat remove/add 3 times; manual backup; restore on the same phone; restore after
  uninstall/reinstall; restore with wrong then right passphrase; restore choosing an older
  backup; each step 9 flaw. Columns: steps, expected, result, notes.

PART F — Docs and close
  - docs/progress.md: what was fixed, the causes found, tests, open items.
  - docs/drive-setup.md, docs/data-safety.md if anything changed.
  - Vault notes for Udit to update (list only, never edit the vault).
  - Write "P15 done. Next: P16a Phase 0" in docs/progress.md.

DEFINITION OF DONE
  - Every bug in the Phase 0 report has a named passing test or a recorded phone result.
  - ./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal
    assembleRelease green; deno task check and deno task test green if the server changed.
  - Part E results recorded by Udit.
```
