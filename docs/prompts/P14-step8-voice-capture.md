# Prompt 14 — Phase 2, step 8: voice capture (sherpa-onnx + Whisper tiny, on-device Android fallback)

Branch: `Penny-Pulse-Phase-2-Step-8`, cut from `Penny-Pulse-Phase-2-Step-7-Fixes` (P13 parts A–J done; part K is Udit's phone matrix and does not block this step).
Numbering: this is the vault Build Order's **step 8 (voice capture)**. Entry points (+ long-press, shortcuts, widget, locked quick-add) stay **step 9**.

**Design sources (vault, read only):** `09 Design/LLD/LLD 10 Voice Capture.md` (port, session states, overlay), `LLD 15 Local SLM Delivery.md` (device check, manifest, install lifecycle), `LLD 05` (gate), `LLD 14` (billing), `LLD 21` (harness), `THEME.md`. Feature notes: `Voice Logging`, `Speech to Text`, `Quick Add Entry Points`. Where this prompt and the vault differ, this prompt wins and Phase 0 lists the difference for Udit to record in the vault.

Start Claude Code with `claude --add-dir "/Users/lapify/My Drive/Vault/Penny pulse Vault"`.
Written for Sonnet 5.5: every part names its files, rules and tests. Do not improvise beyond them.

**One prompt, several sessions.** Phase 0, then ONE part per session. At the end of each part:
1. Commit "P14 part X".
2. Write "P14 next part: Y" in `docs/progress.md`.
3. Udit runs `/clear` and pastes this prompt again.

Parts marked **[Udit]** need something only Udit can do. The part lists it and STOPS until it is done.

```
Read docs/progress.md first.
  - If it does not show P13 parts A to J done, STOP and tell Udit what is missing.
  - If it names "P14 next part: X", skip Phase 0 and run part X only.
Then read CLAUDE.md, docs/server.md, docs/formats/README.md, docs/formats/feature-keys.txt,
docs/formats/config.md, and from the vault (read only, never edit):
  09 Design/LLD/LLD 10 Voice Capture.md          (all of it)
  09 Design/LLD/LLD 15 Local SLM Delivery.md      (§1 device check, §2 manifest, §3 install, §5 runtime)
  09 Design/LLD/LLD 05 Gating Entitlements and Config.md (§7 voice states)
  09 Design/LLD/LLD 14 Server and Billing.md      (pack purchase and restore)
  09 Design/LLD/LLD 21 AI End to End.md            (how a transcript enters the harness)
  09 Design/THEME.md                               (Speak overlay, listening strip, rules 14 and 15)
  Features: Voice Logging, Speech to Text, Quick Add Entry Points, Review List
  02 Principles: Local-First Privacy, Least Friction
  07 Decisions/Decision Log.md: PP-D21, PP-D50, PP-D52, PP-D53, PP-D65, PP-D66, PP-D82, PP-D93,
    PP-D96, PP-D97, PP-Q39
Plan mode first.

GOAL
  A person can speak an entry or a question in the logger and in Ask Penny.
  Speech becomes text ON THE PHONE by one of two engines:
    1. Whisper tiny run by sherpa-onnx, when the voice model is downloaded and the gate allows it;
    2. otherwise Android's ON-DEVICE recognizer, when the phone has one for the language.
  If neither exists, voice is not offered (the mic opens the Voice model screen, as the comp does).
  The text goes into the step 7 harness exactly like a typed message, marked Channel.VOICE.
  The voice model is never in the APK. It is a download from Settings.
  Today every plan may download and use it. Moving it behind the one-time pack later is a
  config change only (no app update).
  A pack bought once is recognised after a reinstall without Penny Pulse learning who the person is.

NAMED CONSTRAINTS
  S8-C1  Reuse, do not rebuild.
         - Purchases, restore, entitlements, the gate, offline grace, the pack refund and the debug
           plan switch exist from step 6 (P12): Product.SLM_PACK, BillingService, billing-verify
           (obfuscatedAccountId == sid), EntitlementRepository, EntitlementSync, refund-pack,
           DebugEntitlements. Step 8 adds NO server function and NO server table.
         - The install machine, device check and model host from P13 part I (:core:ailocal:
           InstallMachine, DeviceCheck, ModelHost) are the pattern for the voice model. Generalise
           them only if Phase 0 shows it is cleaner than a sibling; any change to a shared port
           needs Udit's approval (CLAUDE.md).
  S8-C2  Audio never leaves the phone and is never written to disk.
         - Whisper route: AudioRecord 16 kHz mono PCM into memory, handed to sherpa-onnx, buffer
           cleared after recognition or cancel.
         - Android route: ONLY SpeechRecognizer.createOnDeviceSpeechRecognizer (API 31+).
           NEVER SpeechRecognizer.createSpeechRecognizer and NEVER EXTRA_PREFER_OFFLINE as a
           substitute: standard mode may send audio to Google (vault: Speech to Text).
           A test (Konsist or grep in tools/) fails the build if createSpeechRecognizer( appears.
         - The transcript lives only in the open proposal batch / chat message, as typed text does.
  S8-C3  Engine choice is pure logic in :core:domain (no Android imports), driven by:
         gate(voice_local), model install state, on-device recognizer availability for the language,
         mic permission. Order: Whisper READY and Allowed -> Whisper; else on-device Android READY
         -> Android; else NOT_AVAILABLE. The chosen engine shows as a chip in the listening UI
         ("On this phone · Penny voice" / "On this phone · Android"); exact words per Phase 0.
  S8-C4  Gate. New feature key `voice_local` (add-only in docs/formats/feature-keys.txt; frozen
         list rules from step 2 apply). It covers download AND use of the voice model.
         - config/source/test.json matrix: granted to free, pro, max and pack, no limit.
         - Prod matrix and the hosted matrix v2: Phase 0 asks Udit (default: same as test).
         - Code never checks a plan name. It asks FeatureGate.canUse(voice_local) only.
         - Later "pack only" = remove free/pro/max from the key's rows and publish config. J4-style
           proof test required (part F).
         - Gate outcomes on the Voice model screen: Allowed -> Download; Locked -> the existing pack
           offer/purchase flow (BillingService), then Download; Unsupported (device check) -> the
           row says the phone cannot run it and no download is offered; Hidden (kill switch) ->
           row not shown.
         - The Android on-device route is NOT gated by voice_local (it costs us nothing). Whether it
           sits behind any key is Phase 0 question (g).
  S8-C5  Purchase remembered without identity (already built, prove it):
         - The pack is a Play one-time product bought with obfuscatedAccountId = sid (the scrambled
           id from optional Google sign-in). The server keeps sid, plan, packs, usage, never name
           or email.
         - Reinstall: Play still holds the purchase for that Google Play account. After the person
           signs in, EntitlementSync/restore finds it, billing-verify re-issues a signed
           entitlement with the lifetime pack, the gate allows voice_local again, and Download
           works with no second charge.
         - A person who never signs in cannot be recognised after a reinstall. That is the privacy
           trade-off, by design. The Voice model screen offers "Restore purchase" (existing
           restore()), which asks for sign-in first.
         - Lifetime pack survives offline grace (S6 behaviour); the downloaded file survives app
           updates; a new phone downloads again.
  S8-C6  Model delivery and files.
         - Model: Whisper tiny (39M params), multilingual, sherpa-onnx export: encoder, decoder,
           tokens.txt, plus Silero VAD for sherpa. Variant and precision per Phase 0 (a)/(b).
         - Described by a signed manifest section in config (LLD 15 §2): modelId, version, files
           [{name, sizeBytes, sha256}], languages, minAppVersion, deviceBar, selfTest. Swapping to
           a fine-tuned Hindi Whisper later = a new manifest, no app code change.
         - Delivery per Phase 0 (c). Stored in noBackupFilesDir/models/voice/<version>/, never in
           Drive backup, never in cache. SHA-256 checked before use; a failed file never replaces a
           working one; an interrupted install settles on next read (same as P13 I4).
         - Download: Wi-Fi only by default, foreground notification with progress, pause/resume,
           cancel, free-space check (>= 2 x size) BEFORE starting, delete from Settings.
  S8-C7  Runtime and memory.
         - One ONNX Runtime in the app: the one sherpa-onnx ships. Whoever adds Laya's runtime later
           must reuse it (write this in docs/architecture.md).
         - Voice model loads when the mic opens (not at app start), unloads 2 min after last use and
           on onTrimMemory(RUNNING_LOW+). Before the local understanding model (P13 I) loads, the
           voice model is released (never both resident on a phone under 6 GB).
         - Inference on one dedicated thread, cancellable. Device bar from the manifest (default
           64-bit ARM, Android 8+, RAM >= 3 GB, space >= 2 x model) via DeviceCheck.
  S8-C8  Session rules (LLD 10 §3 and §5): stop after 1.5 s silence, 60 s cap (Whisper sees VAD
         segments of at most 30 s), 6 s with no speech -> "Didn't hear anything" + Try again,
         interruptions (call, another app takes the mic, headset change) keep words so far and
         offer Send or Retry. Whisper output that is empty, only punctuation or a known silence
         hallucination ("Thank you.", "[Music]", subtitles credits — list in a test fixture) is
         treated as nothing heard, never sent.
  S8-C9  Where voice is offered in step 8:
         - Logger: mic in the note row; listening strip between note row and keypad (THEME).
           One entry fills the logger; two or more close it and open the review form (PP-D66).
         - Ask Penny composer: mic button; the final text is sent as the person's message with a
           small voice marker; the harness treats it as Channel.VOICE (writes go ToReview).
         - Speak overlay (LLD 10 §4/§5, THEME rule 15): BUILT and screenshot-tested, opened from
           Settings → Internal testing only. The + long-press, shortcuts and widget wire it in
           step 9. Do not build them here.
         - Live words: Android route shows Partial results; Whisper route has no partials, so it
           shows the level meter and "Listening…" until the final text (Phase 0 (e)).
  S8-C10 Permission: RECORD_AUDIO asked the first time the mic is tapped, never at app start.
         Denied -> one line with "Open settings"; permanently denied handled. No other new
         permission except the ones the download needs (foreground service type dataSync,
         POST_NOTIFICATIONS on 13+ already present? Phase 0 checks).
  S8-C11 Languages: English, Hinglish, Hindi (PP-D96). Whisper is given the language hint from
         the app's language setting when it exists, else auto-detect. Text stays in the language
         spoken (no translation, PP-D97). The Part D normalisers already read Devanagari and
         roman Hinglish amounts; the voice path must not "clean" the transcript before them.
  S8-C12 New dependencies: NONE approved by default. Candidates, each needs Udit's yes with a
         pinned version in Phase 0:
         - sherpa-onnx Android AAR (k2-fsa, Apache-2.0), arm64-v8a (+ armeabi-v7a only if the
           device bar allows 32-bit), from Maven or a checked-in AAR with SHA-256;
         - Play AI Delivery / Play Asset Delivery library, only if (c) = Play pack.
         Licences of sherpa-onnx (Apache-2.0), Whisper weights (MIT) and Silero VAD (MIT) go in
         the in-app open-source licences screen.
  S8-C13 Data leaving the phone: nothing new except downloading the model files from the
         approved host. No audio, no transcript upload, no analytics. docs/data-safety.md and
         docs/privacy-policy.md updated: microphone used, audio processed on device, not
         collected, not shared.
  S8-C14 Least friction, tokens only, shared :core:ui components, five themes, sample-data rules,
         ui-fidelity loop with the pixel-reviewer for every new screen and state. No field, toggle
         or line the comp does not show without asking. Comp values ("1.4 GB", "6 GB RAM",
         "8 GB RAM") are sample data: real values come from the manifest and DeviceCheck.
  S8-C15 Built to switch: engine selection, manifest, gate key and thresholds are data. Swapping
         Whisper tiny for a fine-tuned or larger model, or turning the Android route off, needs no
         code change.

PHASE 0 — read-only planning (parallel subagents), then STOP for Udit
  Subagents (read only):
    1. comp-reader: Settings "Voice logging" row, Local model screen (s-slm), logger note row and
       listening strip, Ask Penny composer, Speak overlay (Penny_Pulse_Themes.html, Lilac notes
       THEME rules 14/15). List every string, state and number.
    2. Code survey: :core:ailocal (InstallMachine, DeviceCheck, ModelHost, RuntimeRegistry),
       :core:billing, :core:entitlements, :core:config gate, harness entry for a typed message,
       logger note row, chat composer, Settings structure, Internal testing screen, manifest,
       existing permissions and foreground service types.
    3. Config/format survey: feature-keys.txt, config.md, where a model manifest section would go
       in the signed config, test.json and prod.json matrices, matrix v2 for 1 Dec.
    4. Dependency check: current sherpa-onnx Android release, AAR size per ABI, minSdk, Kotlin
       API for OfflineRecognizer (Whisper) + Vad; the sherpa Whisper tiny export file sizes
       (int8 and fp32) and licences; Play AI Delivery status, API and size limits.
    5. schema-auditor: confirm NO Room change is needed (model state in preferences/files, not
       Room). If one is needed, STOP.
  Output: docs/prompts/P14-phase0.md with the plan per part, files to touch, risks, and these
  questions for Udit (each with the recommended answer first):
    (a) Precision: int8 (~103 MB: encoder ~13 MB + decoder ~90 MB) [recommended] or fp32
        (~145-150 MB). Measured on the team's recordings in part F before release.
    (b) Variant: stock multilingual Whisper tiny [recommended to start; known weak for Hindi]
        or a Hindi fine-tune (e.g. collabora/whisper-tiny-hindi) after a licence check.
    (c) Delivery: Play on-demand AI/asset pack [recommended, agreed 20 Nov; Play hosts, resumes,
        verifies; model version tied to an app release] or our own host + manifest URL
        (download allowed only with a server-checked entitlement later; needs a host).
    (d) Dependencies in S8-C12, with versions.
    (e) Whisper route live text: level meter + "Listening…" then final text [recommended], or a
        second small streaming model for live words (more size, more work).
    (f) Prod/hosted matrix for voice_local now: same as test (everyone) [recommended], or test only.
    (g) Android on-device route: always on [recommended], or behind its own key so it can be
        switched off remotely (e.g. `voice_android`).
    (h) Purchase: voice_local is granted by the existing slm_pack [recommended: one "Local model"
        pack, as the comp shows one screen] or a new Play product (ids can never change).
    (i) Exact UI words for the engine chip, the Voice model screen, the denied-permission line
        and the "nothing heard" line, where the comp has none.
    (j) Vault differences to record: PP-D97 replaced (Whisper in sherpa-onnx; Android on-device
        recognizer as fallback while no model is downloaded); PP-D53 relaxed for testing
        (everyone may use voice until plans are set); step numbering confirmed.
  STOP. Wait for Udit's answers. Record them in docs/progress.md before part A.

PART A — domain contracts (pure Kotlin, :core:domain)
  A1 Port `SpeechInput` per LLD 10 §2: availability(language), listen(ListenConfig): Flow<SpeechEvent>,
     stop(). SpeechEvent = Ready, Level(rms), Partial(text), Final(text, engine), Error(kind),
     Ended. SpeechAvailability = READY, LANGUAGE_PACK_MISSING, NO_ON_DEVICE_RECOGNIZER,
     NO_PERMISSION, MODEL_NOT_INSTALLED.
  A2 `SpeechEngine` enum {WHISPER_LOCAL, ANDROID_ON_DEVICE} and `EngineChooser` (S8-C3), pure,
     table-tested over every combination of gate outcome x install state x Android availability x
     permission.
  A3 `VoiceModelManifest` data + parser + validation (S8-C6), add-only config section; unknown
     fields ignored, missing required fields -> no model offered (never guessed).
  A4 Feature key `voice_local` (S8-C4) in feature-keys.txt, config/source/test.json (and prod per
     (f)), CatalogueTest/feature-key tests updated; plan matrix row for pack per (h).
  A5 `TranscriptFilter`: empty / punctuation-only / known-hallucination -> NothingHeard (S8-C8).
  Tests: EngineChooserTest, VoiceManifestTest, TranscriptFilterTest, feature-key tests.

PART B — speech adapters (:core:voice, new Android module; feature modules never import it
directly, only the port through DI)
  B1 `SherpaWhisperSpeechInput`: AudioRecord 16 kHz mono, Silero VAD, OfflineRecognizer (Whisper),
     segments <= 30 s, 60 s cap, 1.5 s silence stop, Level events from RMS, Final per S8-C11
     language hint; buffers cleared on every exit (S8-C2). Runs on the voice host thread (S8-C7).
  B2 `AndroidOnDeviceSpeechInput`: createOnDeviceSpeechRecognizer only (API 31+), availability via
     SpeechRecognizer.isOnDeviceRecognitionAvailable and, on 33+, language support / download
     trigger; Partial and Final mapped to SpeechEvent; below API 31 -> NO_ON_DEVICE_RECOGNIZER.
  B3 `FakeSpeechInput` replaying scripted events (for UI tests and the golden set).
  B4 `VoiceHost`: load on mic open, 2-minute idle unload, onTrimMemory unload, mutual exclusion
     with the local understanding model's ModelHost (S8-C7). Interruption handling (S8-C8) via
     audio focus and AudioRecord errors.
  B5 Build check: `tools/check_no_cloud_stt.sh` (or Konsist) fails on createSpeechRecognizer( or
     EXTRA_PREFER_OFFLINE; wired into ./gradlew check and CI.
  Tests: JVM tests for the state logic with fakes (AudioSource and Recognizer behind small
  internal interfaces); one instrumented smoke test per adapter, run by Udit on a phone in part G.

PART C — voice model download and install (:core:voice + :feature:settings)
  C1 Installer on the P13 I4 pattern: NotInstalled -> Downloading -> Paused -> Verifying ->
     SelfTest -> Ready | Marginal | Failed; Updating keeps the old version until the new passes;
     delete -> NotInstalled. Delivery adapter per (c) behind a `ModelDelivery` port.
  C2 WorkManager unique job, foreground notification with progress, Wi-Fi only by default, the
     comp's "Updates · Small, Wi-Fi only" behaviour, free-space check before start.
  C3 Self-test: transcribe the manifest's selfTest clips (shipped inside the model download, not
     the APK) and compare to expected text and amounts; speed check (real-time factor). Slow or
     wrong -> Marginal (Android route preferred when available).
  C4 Gate wiring (S8-C4): download only when canUse(voice_local) is Allowed; Locked -> pack offer
     flow; Unsupported -> not offered; Hidden -> no row. Re-check the gate before every load, so a
     later config change takes effect on the next use without deleting the file.
  Tests: install machine over every transition, bad hash keeps the old model, interrupted install
  settles, no space refuses before download, gate outcomes, delete removes files.

PART D — purchase memory proof (no new server code)
  D1 Confirm and test the reinstall story in S8-C5 end to end with the existing fakes:
     pack bought (sid A) -> app data cleared -> sign-in as the same Google account (sid A) ->
     restore -> entitlement with pack -> canUse(voice_local) Allowed when voice_local is pack-only
     in a test matrix -> download allowed, no purchase launched.
     Never signed in after reinstall -> Locked (pack-only matrix) -> "Restore purchase" asks sign-in.
     Different Google account (sid B) -> billing-verify returns account_mismatch -> still Locked.
  D2 "Restore purchase" on the Voice model screen uses BillingService.restore(); no new port method.
  D3 Server: only if (h) = new product, add it to Products/billing.ts/plan matrix through the
     existing migration pattern; otherwise no server change. Prove with deno tests.
  Tests: ReinstallRestoreTest (:core:billing or :core:entitlements), plus a matrix-switch proof:
  same build, voice_local everyone -> pack only -> everyone, gate answers change with no restart.

PART E — UI (:feature:settings, :feature:add, :feature:chat, :feature:speak)
  E1 Settings → "Voice logging" row (comp) → Voice model screen (comp s-slm layout): what it does,
     size, device fit, updates, Download / progress / Pause / Cancel / Delete / Restore purchase,
     engine in use. All values from the manifest, DeviceCheck and install state.
  E2 Logger mic + listening strip (S8-C9). One entry -> fields filled with a short flash; several
     -> review form. Mic hidden when EngineChooser says NOT_AVAILABLE and voice_local is Hidden;
     otherwise tapping it with no engine opens the Voice model screen with the comp's toast.
  E3 Ask Penny composer mic; final text sent as a message marked voice; Channel.VOICE through the
     harness; all step 7 gates (sign-in, allowance, cloud notice) apply unchanged.
  E4 Speak overlay (LLD 10 §4/§5): scrim + blur (12+; scrim only below), live words or meter, Send,
     Cancel/swipe down, bubble top-right, trace below, review form / filled logger. Opened from
     Internal testing in this step.
  E5 Permission flow (S8-C10) and "nothing heard" / interruption states.
  E6 Accessibility: TalkBack announces "Listening" and reads the final text; mic has a label.
  Screenshots: every new screen and state x 5 themes (Roborazzi), pixel-reviewer loop until the
  difference table is empty or each remaining difference is accepted by Udit.

PART F — quality gates and edge cases
  F1 Named tests for: audio never on disk (no file writes in :core:voice outside models/, checked
     by a test with a fake filesystem + a grep check), no network in the speech path (Konsist:
     :core:voice imports no HTTP client), createSpeechRecognizer ban, hallucination filter,
     60 s cap, silence stop, interruption keeps words, model + local understanding never both
     loaded, gate switch takes effect without restart, manifest tamper -> hash fail -> not used.
  F2 Golden transcript set: tests/voice/golden/*.json (text in, expected Understanding out) run
     through FakeSpeechInput -> harness, en/hinglish/hi, reusing the J2 route-check messages.
  F3 Accuracy harness [Udit records]: tools/voice-eval/ (Python, sherpa-onnx pip, Mac only, not
     shipped) reads a folder of WAV files + a CSV of expected text/amounts and reports word error
     rate, amount accuracy and real-time factor per language and engine. Audio stays OUTSIDE the
     repo (path passed as an argument); only the CSV of expected text may be committed.
  Run: ./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleInternal
  assembleRelease verifyNoDebugEntitlements, tools/check_tokens.sh, scripts/check-no-sample-data.sh,
  the new no-cloud-STT check.

PART G — phone test matrix [Udit, internal track]
  Udit, on at least one 4 GB and one 8 GB phone, records results in docs/progress.md:
    1. Mic first tap -> permission -> allow / deny / deny forever.
    2. No model, Android on-device available (en, hi) -> logger and Ask Penny by voice.
    3. No model, no on-device recognizer -> mic opens Voice model screen.
    4. Download on Wi-Fi, pause, resume, kill app mid-download, reopen; then delete.
    5. Whisper route: "auto 250, dinner 300", "chai 20 aur samosa 30", a Hindi sentence, 60 s
       rambling, 10 s silence, a phone call during listening.
    6. Gate: debug plan switch Free/Pack/Pro/Max with voice_local pack-only in a local test config.
    7. Reinstall with the same Google account after a test pack purchase (license tester) ->
       restore -> download with no charge.
    8. Speak overlay from Internal testing in all five themes.
    9. F3 accuracy run on the team's recordings (each person reads the 100 J2 messages);
       paste the table.

PART H — docs and close
  docs/progress.md (verified facts only, session log), docs/architecture.md (voice module, one
  ONNX Runtime rule, engine chooser), docs/data-safety.md, docs/privacy-policy.md, licences screen,
  open items list, and "Vault changes for Udit" (PP-D97 replacement, PP-D53 testing relaxation,
  voice_local key, Speech to Text and LLD 10 status updates).

DEFINITION OF DONE
  - Every S8-C has a named passing test or a recorded screenshot/phone result.
  - Voice works by Whisper (downloaded) and by Android on-device (not downloaded) on a real phone.
  - The model is not in any APK/AAB base (checked: bundle size before vs after).
  - Moving voice_local to pack-only is proven to be a config change; reinstall restore proven.
  - All checks green; docs updated; P14 next part: none.
```
