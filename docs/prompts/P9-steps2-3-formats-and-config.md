# Prompt 9 — Phase 2, steps 2 and 3: frozen formats, signed config, feature gate

Branch: `Penny-Pulse-Phase-2`. Runs after P8 (step 1) is complete.
Design source: the vault's `09 Design/` folder (LLD 05, LLD 11 §3, LLD 08 §4, LLD 16).
Start Claude Code with
`claude --add-dir "/Users/lapify/My Drive/Vault/Penny pulse Vault/09 Design"`.
Written for Sonnet 5.5: every part names its files, rules and tests. Do not improvise beyond them.

**One prompt, several sessions.** Phase 0, then ONE part per session. At the end of each part:
commit "P9 part X", write "P9 next part: Y" in `docs/progress.md`, then Udit runs `/clear` and pastes
this prompt again.

```
Read docs/progress.md first.
  - If it does not say "Step 1 complete" for P8, STOP and tell Udit which P8 part is left.
  - If it names "P9 next part: X", skip Phase 0 and run part X only.
Then read CLAUDE.md and, from the vault, LLD 05 (all), LLD 03 §3, LLD 08 §4 (workflow file),
LLD 11 §3 (visual spec), LLD 16 §2. Plan mode first.

GOAL
  Step 2: the formats that are expensive to change later are written down as code and locked by
  tests: backup format versioning, feature keys, action names, the workflow file and the visual
  (chart) spec. Nothing uses the workflow or visual formats yet.
  Step 3: the app downloads a signed config file, checks the signature, caches the last good copy,
  ships a bundled copy, and the feature gate reads kill switches and the plan matrix from it.
  Everything stays free. Nothing on screen changes.

NAMED CONSTRAINTS
  P9-C1  No behaviour change. All existing tests and screenshots pass. No new screen.
  P9-C2  No new third-party dependency. Use what is already in libs.versions.toml
         (kotlinx-serialization-json, WorkManager, DataStore) plus java.security and
         HttpURLConnection. If something seems to need a new library, STOP and ask.
  P9-C3  Signature algorithm is ECDSA P-256 with SHA-256 ("SHA256withECDSA"), not Ed25519:
         minSdk is 26 and Ed25519 is only built into Android from API 33. (Deviation from
         LLD 05 §5, approved by Udit with this prompt.)
  P9-C4  Private keys never enter the repository, logs, or the app. Only public keys are
         committed. .gitignore must block *.key and *.pem.
  P9-C5  Never fail closed for on-phone features (Never Lock Users Out of Their Data). A bad,
         missing or unsigned config keeps the last good copy; first install uses the bundled
         copy. The keys screens_all and reads_basic can never be turned off by config.
  P9-C6  Unknown sections, unknown feature keys and unknown fields in config are ignored, never
         crash (ignoreUnknownKeys). A section that fails validation is skipped; the rest applies.
  P9-C7  configVersion must be strictly greater than the cached one, otherwise reject (no replay).
  P9-C8  YAGNI: no entitlements, no plans other than "free", no workflow runner, no chart
         renderer, no SMS templates, no content engine. Formats only, plus the gate.
  P9-C9  Pure Kotlin where possible: format types and the verifier live in pure Kotlin/JVM
         modules; only download, cache and WorkManager live in an Android module.

PHASE 0 — research (parallel read-only subagents, then STOP)
  - Agent A (backup): read core/backup (BackupCrypto, SnapshotArchive, BackupCoordinator). Report
    the exact v1 byte layout (magic "PPB1" = 0x50504231, PBKDF2 rounds, salt, iv, AAD), the
    manifest fields, and every place that would need to change to add a v2 later.
  - Agent B (keys and names): list every FeatureKey and every ActionName that exists after P8,
    with file paths.
  - Agent C (config): read LLD 05 §5 and propose the Kotlin types for the envelope and the
    payload sections; check java.security supports SHA256withECDSA on API 26 (Conscrypt) and in
    JVM unit tests.
  - Agent D (hosting): check the penny-pulse-site repo layout if it is checked out next to this
    one; otherwise just report that Udit must publish the file there by hand.
  Present the plan, file list and any conflict. >>> WAIT FOR UDIT <<<

PART A — step 2: frozen formats
  A1 Backup format versioning (no new format, no user-visible change; v2 with a recovery code is
     NOT in scope, it waits for PP-Q44)
     - Make decryption dispatch on the magic number through a small registry:
       "PPB1" -> the existing v1 codec, unchanged. Unknown magic -> PennyError-style message key
       "backup_format_unknown" (the app needs updating).
     - Commit a golden v1 backup fixture (made by today's code from a tiny seeded DB with a test
       passphrase) under core/backup/src/test/resources/fixtures/backup-v1.ppb, and a test that
       it always restores. This test must never be deleted or changed.
     - Document the v1 layout in docs/formats/backup.md.
  A2 Feature keys
     - One file FeatureKeys.kt in :core:domain (shared by actions and config, PP-D76) listing every key from LLD 05 §3 as constants
       (screens_all, reads_basic, mistake_check, insights, quotes, tips, sms_reader,
       cloud_allowance, slm_logging, voice_cloud, workflows, open_loop, learn, ads).
     - docs/formats/feature-keys.txt: the same list. Test: every key in the file exists in code
       and no key in the file was removed (adding is fine, removing or renaming fails).
  A3 Action names
     - docs/formats/action-names.txt: every action name from P8. Test: every name in the file is
       still resolvable through the catalogue (directly or as an alias). Removing a name fails;
       renaming needs an alias.
  A4 Workflow file format v1 (types and tests only, no runner)
     - New pure Kotlin module :core:formats (depends on kotlinx-serialization-json and :core:domain,
       for PennyResult; :core:domain never depends on it, PP-D76).
     - @Serializable WorkflowFile(id, version, minAppVersion, featureKey, examples: List<String>,
       slots: List<Slot>, steps: List<Step(action, args: Map<String,String>)>,
       explain: Explain(instruction? , template?), visual: VisualTemplate?).
     - Validation function: ids non-empty, at least one step, every step.action is a known action
       name (passed in), version >= 1. Returns a list of problems, never throws.
     - Two sample files in test resources (monthly_savings, budget_tight) that parse and
       validate; one broken sample that reports the expected problems.
  A5 Visual spec format v1 (types and tests only, no renderer)
     - In :core:formats: @Serializable VisualSpec(v, kind, title, unit, series, xAxis, link, alt)
       with VisualKind = STAT, HBAR, VBAR, LINE, BAR_LINE, DONUT, PROGRESS, CALENDAR, TABLE and
       the limits from LLD 11 §3 as a validate() function. "Other" counts inside the total:
       HBAR at most 8 bars (7 + Other), DONUT at most 7 slices (6 + Other). Every Series carries
       its own unit; BAR_LINE fails validation if the units differ. Unknown kind decodes to TABLE.
     - Sample specs in test resources for every kind; tests for each limit.
  A6 docs/formats/README.md: one paragraph per format with its version and where its test lives.

PART B — step 3a: signed config format and verification (pure Kotlin)
  - In :core:formats: @Serializable ConfigEnvelope(keyId, payload: base64, signature: base64) and
    ConfigPayload(meta: Meta(schemaVersion, configVersion, channel "test"|"prod", issuedAt),
    killSwitches: Map<String, Boolean>, features: Map<String, List<String>> (feature key ->
    plans), limits: Map<String, JsonElement> (display only), and placeholders for later sections
    as JsonElement? (content, workflows, smsTemplates, ads, cfoPacks, models) so they are carried
    but unused).
  - ConfigVerifier(pinnedKeys: Map<keyId, publicKeyBase64>): verify signature over the exact
    payload bytes; then decode; then per-section validation (P9-C6). Returns
    PennyResult<VerifiedConfig>.
  - Tests: valid file accepted; one flipped byte in payload rejected; unknown keyId rejected;
    signature from a different key rejected; malformed JSON rejected; unknown section ignored;
    unknown feature key ignored.
  - New JVM module :tools:configsigner (not part of the app): commands
      keygen  --out <dir>          writes <dir>/<keyId>.key (private, PKCS#8) and prints the
                                   public key (X.509 SPKI, base64) for pinning
      sign    --in <source.json> --key <file.key> --keyId <id> --out <signed.json>
      verify  --in <signed.json> --pub <base64>
    Run with ./gradlew :tools:configsigner:run --args="...". It refuses to write a key inside
    the repository folder.
  - config/source/test.json, config/source/prod.json and config/source/example.json (PP-D76):
    configVersion 1, channel set, killSwitches {}. prod.json enables ONLY keys whose code and
    services exist today (screens_all, reads_basic); every other key is absent, so the gate says
    no. test.json may enable more for testing. example.json holds placeholder campaigns and
    content for documentation and tests and is never published.
  - docs/formats/config.md: format, signing steps, key handling, publishing steps.
  - STOP at the end of this part and ask Udit to run keygen twice (dev and prod), store the
    private keys outside the repo (e.g. ~/.pennypulse/keys/) and in a password manager, and paste
    the two PUBLIC keys and keyIds back.

PART C — step 3b: download, cache, bundled copy, gate (Android)
  - New Android module :core:config (depends on :core:domain, :core:formats).
  - PinnedKeys per build (PP-D76): debug pins the dev key; a new `internal` build type (for
    testers, signed like release) pins dev AND prod and fetches the test channel; release pins
    the PROD key only and fetches prod. Trust is fixed at build time; config can never change it.
  - Bundled copy: a signed test or prod config in app/src/main/assets/config/bundled.json, verified
    exactly like a download.
  - ConfigCache: last good verified payload in filesDir/config/current.json + previous.json, and
    the cached configVersion in DataStore. Atomic replace (write temp, rename).
  - ConfigRepository: exposes Flow<VerifiedConfig> (cache, else bundled).
  - ConfigRefreshWorker (WorkManager, periodic 6 h, network required, plus one run on app start if
    the cache is older than 6 h): GET with If-None-Match/ETag over HttpsURLConnection; URL per
    channel from BuildConfig (debug -> test channel, release -> prod), e.g.
    https://pennypulse.co.in/config/v1/test.json. On 304, nothing. On a new file: verify, check
    configVersion > cached (P9-C7), swap, keep previous. Any failure: keep last good, log a
    redacted code (no payload), retry with backoff.
  - ConfigFeatureGate implements the FeatureGate port: allowed when the key is NOT kill-switched
    AND the matrix lists "free" for it; screens_all and reads_basic always true (P9-C5); unknown
    key -> false. Replace AllowAllGate in :app's ActionsModule.
  - Tests: Robolectric/instrumented tests for cache swap and rollback; worker tests with a fake
    HTTP source (200 new, 200 older version, 304, 500, bad signature, timeout); gate tests for
    every rule above; a test that a kill switch on screens_all is ignored.
  - Prove it end to end in a debug build: publish a test config with a kill switch on an unused
    key, see it picked up (log line with configVersion only), then publish configVersion 2 without
    it.

PART D — publishing and docs (last session)
  - docs/formats/config.md gets the exact publishing steps: edit config/source/<channel>.json,
    bump configVersion, sign, copy the signed file to the penny-pulse-site repo at
    config/v1/<channel>.json, push; GitHub Pages serves it.
  - test-author: tests for the verifier, cache and gate written from LLD 05 and this prompt, not
    from the code.
  - ./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleRelease;
    tools/check_tokens.sh; scripts/check-no-sample-data.sh. All green.
  - docs/progress.md: "Steps 2 and 3 complete", formats table, keyIds (public only), and what is
    next (step 4). architecture.md: ADR for "signed config" and "frozen formats". List any design
    correction for Udit (Claude Code does not edit the vault).

DONE WHEN:
  - A v1 backup fixture made today restores in a test, and unknown backup formats fail with a
    clear message key.
  - Feature keys and action names are listed in docs/formats and locked by tests.
  - Workflow and visual formats parse, validate and fail correctly on bad samples.
  - The app verifies, caches and uses a signed config; a tampered or older file is rejected; with
    no network it uses the last good or bundled copy.
  - The feature gate reads kill switches; screens_all and reads_basic can't be switched off.
  - No private key anywhere in the repo. Nothing on screen changed. All checks green.
```

## Parts at a glance

| Part | Build step | What |
| --- | --- | --- |
| A | 2 | Backup versioning, feature keys, action names, workflow format, visual format |
| B | 3 | Config envelope and verifier, signer tool, source files; Udit makes keys |
| C | 3 | Download, cache, bundled copy, worker, feature gate |
| D | 3 | Publishing steps, tests from spec, docs |

## What Udit does by hand

1. After part B: run the signer's `keygen` twice (dev, prod). Keep the private keys outside the repo and in a password manager. Paste the public keys back.
2. During part C: copy the signed test config into the `penny-pulse-site` repo at `config/v1/test.json` and push.
