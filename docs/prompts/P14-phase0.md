# P14 Phase 0 — voice capture plan (step 8)

Status: read-only survey done 2026-11-23. Nothing built. Waiting for Udit's answers (end of file).
Sources: five read-only surveys (comp, code, config/formats, dependencies, schema). Paths below are relative to the repo root; `A/` = `android/`.

## 1. What exists already (verified by the surveys)

| Need | Already there | Where |
|---|---|---|
| Channel / origin | `Channel.VOICE`, `ProposalOrigin.VOICE`, `proposal_batch.origin` + nullable `transcript` column | `A/core/domain/.../gate/Channel.kt`, `Review.kt`, `ReviewEntities.kt` |
| Purchase, restore, refund | `Product.SLM_PACK`, `BillingService.buy/restore/refundPack`, `billing-verify`, `EntitlementSync` | `A/core/billing`, `A/core/entitlements` |
| Gate | `FeatureGate.canUse` -> Allowed / Locked / Hidden / LimitReached / Unsupported; `ConfigFeatureGate` + `GateResolver` | `A/core/domain/.../gate`, `A/core/config` |
| Debug plan switch | `DebugEntitlements` (debug source set only) | `A/app/src/debug/...` |
| Install pattern | `InstallMachine`, `LocalModelInstaller`, `DeviceCheck`, `ModelHost`, `FileLocalModelStore`, `AndroidModelStorage` (noBackupFilesDir/models) | `A/core/ailocal`, `A/app/.../ailocal/LocalModelAdapters.kt` |
| Review form for voice | `:feature:speak` has only the review overlay (`VoiceResultOverlay`, `ReviewHost`) | `A/feature/speak` |
| Konsist rules | `ArchitectureTest` incl. `coreAiLocalIsPureKotlin`, `onlyTheGateReadsThePlanOrTheEntitlement` | `A/konsist` |

Not there: any recorder, ASR, `RECORD_AUDIO`, foreground service, `<queries>` for a speech service, licences screen, WorkManager download job, a `models` section parser (`Config.models` is carried-but-unused), sherpa/onnx in `libs.versions.toml`.

## 2. Findings that change or challenge the prompt

1. **Server change is needed after all (S8-C1 says none).** The plan x feature matrix is in the server table `plan_feature`, not in `config/source/*.json` (those are stubs). Granting `voice_local` to free/pro/max/pack needs a data-only migration (new rows in `plan_feature`, matrix v2 effective 1 Dec; today only `slm_logging` has a `slm_pack` row). No new table or function. Also needed: regenerate `server/supabase/functions/config-publish/base.ts`, pgTAP test, `grant-tester.sql` list (16 -> 17 keys). -> **Question (k).**
2. **`prod.json` cannot list `voice_local`.** `ConfigSourceFilesTest` forbids extra keys there; an absent key is a kill switch (key Hidden in prod). So (f) is decided by the server matrix, not by `prod.json`. Only `test.json` gets `"voice_local": ["free"]`.
3. **Unsupported is hard-wired to `SLM_LOGGING` in `GateResolver`.** For `voice_local` to return Unsupported on a phone that fails the device bar, the resolver (shared code) must change, or the Voice model screen computes "unsupported" from `DeviceCheck` itself and the gate stays Allowed/Locked/Hidden. Recommended: the second (no shared change). Needs Udit's yes if the first.
4. **`UserMessage(text, locked)` carries no channel.** To mark a harness message `Channel.VOICE` (S8-C9/E3) a field must be added to `Harness`'s `UserMessage` in `Ports.kt` = a shared port change -> needs approval. Recommended: `UserMessage(text, locked = false, channel = Channel.CHAT)` (default keeps every caller unchanged).
5. **Install machine has no Downloading / Paused / Verifying states** (`InstallState` = NOT_INSTALLED, COPYING, LOADING, SELF_TEST, READY, MARGINAL, FAILED; comment says they join "with the Play AI pack (I5)"). `LoadedModel.answer(state, questions)` is text-shaped, and `ModelHost`'s 2 s limit is tuned for text. Recommended: a **sibling** `VoiceModelInstaller` + `VoiceHost` in `:core:voice`, same pattern, and leave `:core:ailocal` untouched (no shared-port change). The "voice released before understanding model loads" rule (S8-C7) then needs one small hook: `LocalModelInstaller`/`ModelHost.use` calls a `VoiceRelease` port. That hook is a change to `:core:ailocal` -> needs approval, or the app-level wiring calls `voiceHost.release()` before `modelHost.use` (no ailocal change; recommended).
6. **Device bar differs.** Existing understanding-model bar: minSdk 31, RAM 5.5 GB, arm64. Voice bar in the prompt: Android 8+, RAM >= 3 GB, arm64, space >= 2 x size. App minSdk is 26, so Whisper route works on 26+; Android on-device route needs API 31+.
7. **Hindi.** Stock multilingual Whisper tiny is essentially unusable for Hindi (Collabora reports ~173% WER on FLEURS Hindi; Whisper paper ~102%). `collabora/whisper-tiny-hindi` reports ~14% (Whisper normaliser) / ~22% (Indic normaliser), licence CC-BY-4.0 (commercial use allowed, attribution needed; self-reported; PyTorch only, must be converted to sherpa ONNX — conversion unverified). Hinglish (roman) on tiny is also expected to be weak (my inference, not measured). PP-D96 makes Hindi a launch language, so (b) matters.
8. **Play AI Delivery tension.** The library is still alpha (`com.google.android.play:ai-delivery:0.1.1-alpha01` on the docs page; newer not checked), needs AGP 8.8+, works only from an AAB (not sideloaded APK; local testing via bundletool 1.18+), >200 MB waits for Wi-Fi/consent. A pack is tied to an app release, so **"swap model = new manifest, no app update" (S8-C15) does not hold** for Play delivery — a new model = a new app release. Play also cannot enforce `voice_local` (anyone with the app can fetch the pack), so "later pack-only" would gate only use, not download. Own host + manifest keeps S8-C15 and gate-before-download but needs a host and a download service (foreground service dataSync).
9. **Comp gaps and conflicts (S8-C14).**
   - The comp has **no Ask Penny composer mic.** Only the logger `micchip` (44x44, last in the note row, aria "Speak instead") exists. Composer mic is a new design -> ask (question (m)).
   - The comp's route chip reads "On this phone · local model" and the s-slm text says "Penny's own small model turns what you say into entries... Doesn't answer questions". With Whisper the model only transcribes; the "understanding" model is separate. Copy needs adjusting (question (i)).
   - The comp's logger listening strip has **no engine chip**; S8-C3 wants one -> a new element, ask.
   - Comp states with Pro/cloud voice ("Through Pro · Penny cloud", "Voice needs the local model or Pro") describe the older design (`voice_cloud`). Step 8 ships only on-device engines; those copies must be reconciled.
   - Comp has no words for permission denied, nothing heard, interruption, download failure/low space, remove confirmation, language pack missing, reduce-motion waveform.
   - Comp numbers are sample data: 1.4 GB, 6/8/4 GB RAM, "version 1.2", Android 12+, "20/143/600 left", the sample phrases and quotes in the Speak overlay.
   - THEME.md has no numbered "rules 14/15"; those are items 14 (long-press +) and 15 (Speak overlay over last page) in the comp header comment (`design/Penny_Pulse_Themes.html:39-48`); item 16 covers the logger mic/strip, 18 the voice-hidden rule.
10. **No licences screen exists** (grep found none). S8-C12 expects the three licences in "the in-app open-source licences screen" -> a new Settings row + screen, not in the comp. Ask (question (n)).
11. **Room: no change needed.** Install state goes in a properties file (as `FileLocalModelStore`). A voice batch uses `proposal_batch.origin = "voice"` + `transcript`. Only a *per-chat-message* voice flag would need a ChatDatabase v1->v2 migration (`ChatMessageEntity` has no channel column). Recommended: no persisted flag; the marker is UI-only for the live message, and the proposal batch (`origin = voice`) is the persisted trace. -> Question (l). Per-prompt rule, if you choose a persisted flag: STOP and plan the migration separately.
12. **Manifest/permissions.** Present: INTERNET, POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED. To add: `RECORD_AUDIO`; (own-host delivery only) `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_DATA_SYNC` + the service with `foregroundServiceType="dataSync"`; `<queries>` for `android.speech.RecognitionService` (target 36). WorkManager already initialised manually in `PennyPulseApp`.
13. **`:core:voice` placement.** `:core:ailocal`/`:core:ai`/`:core:actions` are Konsist-pure Kotlin. New Android module `:core:voice` is allowed (S8 Part B). The port `SpeechInput`, `EngineChooser`, manifest model and `TranscriptFilter` go in `:core:domain` (pure). Hilt bindings in `:app/di`. `:feature:*` get only the port.

## 3. Dependencies (S8-C12) — each needs Udit's yes

| Candidate | Version / source | Size | Licence | Notes |
|---|---|---|---|---|
| sherpa-onnx Android AAR | latest release v2.0.3 (2026-11-22, GitHub). `com.k2fsa.sherpa.onnx:sherpa-onnx-android` exists on Maven Central but **its latest version was not confirmed** — check before pinning; fallback = checked-in AAR + SHA-256 | multi-ABI 52.4 MB; static-link-onnxruntime variant 40.0 MB; per ABI not published (~10-15 MB est.) -> filter to arm64-v8a | Apache-2.0 (from memory, not re-verified) | bundles its own onnxruntime; minSdk 21. Recommend the static-link AAR, arm64-v8a only. A pin for the whole line "v2.0.3 is 1 day old" = pin an older stable if Udit prefers (e.g. what Maven shows) |
| Play AI Delivery | `com.google.android.play:ai-delivery:0.1.1-alpha01` | n/a | Play terms | **Alpha**; only if (c) = Play pack |
| Model files (not a library) | `csukuangfj/sherpa-onnx-whisper-tiny` (HF): int8 encoder 12.9 MB + decoder 89.9 MB = ~103 MB; fp32 37.6 + 114.5 = ~152 MB; tokens 0.8 MB. Silero VAD `silero_vad_v5.onnx` 2.3 MB (MIT, not re-verified) | | Whisper MIT (upstream); HF repo has no licence field | licences screen entries |

Whisper API facts (verified): `OfflineRecognizer(assetManager = null, config)` loads from file paths; `OfflineWhisperModelConfig(encoder, decoder, language, task, ...)`; `Vad(...)` with `SileroVadModelConfig(model, threshold, minSilenceDuration, minSpeechDuration, windowSize, maxSpeechDuration)`. Constructors throw on invalid config.

Android on-device recognizer (verified): `isOnDeviceRecognitionAvailable` + `createOnDeviceSpeechRecognizer` API 31, main thread, throws if unavailable; `checkRecognitionSupport` / `triggerModelDownload` API 33; progress listener API 34. Hindi support must be checked at runtime (device dependent; inference).

## 4. Plan per part (files to touch)

**Part A — domain (`A/core/domain`, pure).** New package `domain/voice`: `SpeechInput` (port), `SpeechEvent`, `SpeechAvailability`, `ListenConfig`, `SpeechEngine`, `EngineChooser`, `VoiceModelManifest` + parser/validator (reads the carried `models` JSON; add-only), `TranscriptFilter` (+ fixture of silence hallucinations). `FeatureKeys.VOICE_LOCAL` + `ALL`; `FeatureKeysTest` 18 -> 19; `docs/formats/feature-keys.txt` line 19; `docs/formats/README.md` "(18 keys)" -> 19; `config/source/test.json` add `voice_local`; `config-publish/base.ts` regenerate. Server migration per (k). Tests: `EngineChooserTest` (full table), `VoiceManifestTest`, `TranscriptFilterTest`, feature-key tests, `ConfigSourceFilesTest` passes unchanged.

**Part B — `:core:voice` (new Android module).** `SherpaWhisperSpeechInput`, `AndroidOnDeviceSpeechInput`, `FakeSpeechInput`, `VoiceHost` (idle unload 2 min, onTrimMemory, mutual exclusion wired in `:app`), small internal `AudioSource`/`Recognizer` interfaces, `tools/check_no_cloud_stt.sh` (+ Konsist) wired into `check`. Manifest: `RECORD_AUDIO`, `<queries>`. Version catalog: sherpa AAR (after approval).

**Part C — install/download.** `VoiceModelInstaller` (states NotInstalled, Downloading, Paused, Verifying, SelfTest, Ready, Marginal, Failed, Updating), `ModelDelivery` port + adapter per (c), WorkManager unique job (own host) with foreground notification, Wi-Fi-only default, free-space check >= 2 x size, SHA-256 per file, files in `noBackupFilesDir/models/voice/<version>/`, self-test clips shipped inside the download (not in APK). Gate re-checked before every load.

**Part D — purchase-memory proof.** Tests only (`ReinstallRestoreTest`, matrix-switch proof) using existing fakes; server change only per (h)/(k).

**Part E — UI.** `:feature:settings` (Voice logging row, Voice model screen from s-slm layout, Internal testing entry for Speak overlay, licences row if (n)), `:feature:add` (mic + listening strip), `:feature:chat` (composer mic if (m), voice marker), `:feature:speak` (overlay: scrim + blur 12+, bubble, trace, form). Roborazzi x 5 themes, pixel-reviewer loop.

**Parts F, G, H** as written in the prompt. Part F also adds the golden set and `tools/voice-eval`; Part H adds the vault-change list.

## 5. Risks

- Hindi quality of stock tiny (finding 7) — likely fails the F3 bar; Android route covers Hindi only where the phone has a pack.
- Play AI pack alpha + AAB-only + no entitlement enforcement + app-release-bound (finding 8).
- 100+ MB download on 3-4 GB phones; two ONNX models never resident together (hook in finding 5).
- AAR adds 40-52 MB to the app unless ABI-filtered; bundle size before/after must be recorded (DoD).
- Whisper hallucinations on silence: VAD + `TranscriptFilter`; list needs Udit's recordings.
- Android on-device availability is device and Google-service dependent; some phones will have neither engine, then the mic opens the Voice model screen.
- Free-form copy not in the comp (finding 9) — each new string needs approval to respect "least friction".

## 6. Questions for Udit (recommended answer first)

(a) **Precision.** int8 (~103 MB) [recommended]; fp32 (~152 MB). Decide on measured WER in part F.

(b) **Variant.** Findings changed my recommendation. Stock tiny is unusable for Hindi, and Hindi is a launch language (PP-D96). Recommended: build with stock multilingual tiny to prove the pipeline (manifest-swappable), but **do not claim Hindi on the Whisper route** until the F3 run; evaluate the Collabora Hindi fine-tune (CC-BY-4.0, needs ONNX conversion) in part F; in the meantime Hindi uses the Android on-device recognizer where available. Alternatives: start with the fine-tune now, or use a larger stock model (base/small, bigger download).

(c) **Delivery.** The 20 Nov agreement was Play pack, but: alpha library, AAB-only, tied to an app release, no entitlement enforcement. Recommended: **keep the Play pack only if you accept "new model = app release" and "gate covers use, not download"**; otherwise own host + manifest URL (keeps S8-C15, needs a host and a dataSync foreground service). Which?

(d) **Dependencies.** Approve sherpa-onnx static-link AAR, arm64-v8a only [recommended], pinned to a version I confirm on Maven Central (v2.0.3 is the GitHub latest, a day old; I would pin the newest version actually on Maven that is >= 2 weeks old). Approve Play AI Delivery only if (c) = Play. Also approve adding the Silero VAD and Whisper model licences.

(e) **Whisper route live text.** Level meter + "Listening…" then final text [recommended].

(f) **Prod/hosted matrix.** Same as test (everyone) [recommended]. Note it is decided in the server matrix, not `prod.json` (finding 2).

(g) **Android on-device route.** Always on [recommended]; or behind `voice_android` kill switch (would be a 20th key and another matrix row).

(h) **Purchase.** `voice_local` granted by existing `slm_pack` [recommended]. Caution: today `slm_pack` is the pack for `slm_logging` (the understanding model); the comp's one screen "Local model" suggests one pack, which means one purchase unlocks both.

(i) **UI words** (proposals; nothing here is in the comp):
- Engine chip: "On this phone · Penny voice" / "On this phone · Android" (as the prompt suggests).
- Permission denied: "Penny Pulse needs the microphone to hear you." + "Open settings".
- Nothing heard: "Didn't hear anything" + "Try again".
- Interruption: "Stopped. Send what I heard, or try again?" with Send / Try again.
- Voice model screen copy: reword the hero body to "Penny's voice model turns what you say into text, offline. Nothing you say leaves the phone."; the "What it does" third line ("Doesn't answer questions...") stays only if still true; "Download · {size} · Wi-Fi only" and "Needs {RAM} · Android {n}+" take real values from manifest/DeviceCheck.

(j) **Vault differences to record.** PP-D97 replaced (Whisper in sherpa-onnx, Android on-device recognizer as fallback); PP-D53 relaxed for testing (everyone may use voice until plans are set); step numbering = step 8; comp copy for Pro/cloud voice is out of date.

New questions from the survey:

(k) **Server data migration.** Allow one data-only migration adding `voice_local` rows to `plan_feature` (free/pro/max/slm_pack, matrix v2) + pgTAP test + regenerated `base.ts`? [recommended yes — otherwise the key cannot be granted in prod]. This is not a new table or function, but it departs from S8-C1's wording.

(l) **Voice marker.** UI-only plus the proposal batch `origin = voice` [recommended, no schema change]; or a persisted per-message flag (ChatDatabase v1->v2, separate migration plan).

(m) **Ask Penny composer mic.** The comp has none. Recommended: a 44 px `micchip` style button beside Send, same states as the logger (new element, needs your design approval); or skip in step 8 and keep voice to the logger + Speak overlay.

(n) **Licences screen.** None exists. Recommended: add a minimal "Open-source licences" row under Settings and a plain list screen (new, not in comp); or defer and keep the licences in docs only until step 11.

(o) **Shared-port changes.** Approve (1) `UserMessage` gaining `channel: Channel = Channel.CHAT` [recommended], and (2) gate stays unchanged: Unsupported computed on the Voice model screen from `DeviceCheck` [recommended], instead of editing `GateResolver`.

(p) **Memory hook.** Release the voice model from `:app` wiring before the understanding model loads [recommended, no `:core:ailocal` change].

STOP: no part starts until these are answered and recorded in `docs/progress.md`.
