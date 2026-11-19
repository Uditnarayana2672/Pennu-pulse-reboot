# Prompt 12 — Phase 2, step 6: sign-in, thin server, Play Billing, plans and allowance

Branch: `Penny-Pulse-Phase-2`. Runs after P11 (step 5 complete).
Design source: the vault's `09 Design/` folder (LLD 05, LLD 14) and decisions PP-D79 to PP-D95.
Start Claude Code with
`claude --add-dir "/Users/lapify/My Drive/Vault/Penny pulse Vault"`.
Written for Sonnet 5.5: every part names its files, rules and tests. Do not improvise beyond them.

**One prompt, several sessions.** Phase 0, then ONE part per session. At the end of each part:
commit "P12 part X", write "P12 next part: Y" in `docs/progress.md`, then Udit runs `/clear` and
pastes this prompt again. Parts marked **[Udit]** need something only Udit can do (a console, a
secret, a phone); the part lists it and STOPS until it is done.

```
Read docs/progress.md first.
  - If it does not say step 5 is complete (P11), STOP and tell Udit what is missing.
  - If it names "P12 next part: X", skip Phase 0 and run part X only.
Then read CLAUDE.md and, from the vault (read only, never edit):
  09 Design/LLD/LLD 05 Gating Entitlements and Config.md   (all: gate, states, token, config)
  09 Design/LLD/LLD 14 Server and Billing.md               (all: functions, tables, flows)
  09 Design/LLD/LLD 01 Modules and Dependencies.md         (where :core:auth/billing/entitlements sit)
  04 Architecture/Authentication.md, Feature Gating.md, Admin Console.md, Question Log.md
  05 Business/Subscription Tiers.md
  02 Principles/Never Lock Users Out of Their Data.md, Local-First Privacy.md, Least Friction.md
  07 Decisions/Decision Log.md: PP-D30, PP-D31, PP-D48, PP-D53, PP-D57, PP-D60, PP-D79 to PP-D95
  09 Design/THEME.md (tokens and components for every new screen)
Plan mode first.

GOAL
  A user can sign in with Google (only when needed), buy Pro or Max (and the local model pack),
  restore purchases on a new phone, and the app knows their plan, packs and allowance, online and
  offline. The feature gate answers with five outcomes instead of yes/no. A data-driven plans
  screen shows what each plan includes, its limits and Play's prices, and changes when the admin
  changes the plan matrix. A thin Supabase server verifies everything; cloud AI goes through a
  STUB relay that checks and counts the allowance (real model calls are step 7).

NAMED CONSTRAINTS
  S6-C1  Server = Supabase Edge Functions (TypeScript/Deno), Mumbai region (PP-D79). Server code
         lives in this repo under server/supabase/ (functions/, migrations/, tests/) unless
         Phase 0 finds a reason not to. The old FastAPI backend is not used.
  S6-C2  The server stores NO financial data and no identity: only the scrambled id
         sid = HMAC-SHA256(server secret sid_v1, Google sub), plan, purchases, grants, usage
         counts, and the question log (PP-D60, PP-D91). No email, name, photo or device id.
         Supabase's built-in user login is NOT used for app users (only for admins, PP-D80).
  S6-C3  Row Level Security denies every table to the anon and authenticated roles. Only the
         functions (service role) read or write.
  S6-C4  Sign-in is asked for only at three moments (PP-D30): turning on Drive backup, using
         cloud AI (including Free's allowance), buying a plan. Everything else works signed out.
         Sign-out removes the paid tier from the phone and never touches local data.
  S6-C5  The phone never decides it is paid. The server verifies every purchase with Google
         (Play Developer API), acknowledges it within 3 days, and issues a signed entitlement
         token. Cloud features are enforced on the server on every request.
  S6-C6  Entitlement token: ECDSA P-256 / SHA-256 like the config (P9-C3) but a SEPARATE key
         pair (keyId "ent-…"). Carries sid, plan, packs, grants (key, limit, validUntil),
         plan-matrix version, validUntil, offlineGraceUntil (7 days), serverTime. The phone
         compares times with the last serverTime it saw, never its own clock alone (FC-32).
  S6-C7  Gate (LLD 05 §1-§2): canUse(key) returns GateDecision = Allowed | Locked | Hidden |
         LimitReached(used, limit, resetsOn) | Unsupported. Order: kill switch -> device
         capability -> user override -> campaign -> plan (or pack) -> usage limit. screens_all
         and reads_basic are always Allowed. Konsist rule: nothing outside :core:entitlements
         and the gate reads the plan or entitlement directly (no `isPro` anywhere).
  S6-C8  Plan contents are versioned with an effective date (PP-D84). A payer keeps the matrix
         version they paid for until their period ends (monthly: renewal; yearly: year end).
         Free gets changes at the next monthly reset. The local model pack is lifetime.
  S6-C9  Free allowance: 10 uses a month, one shared pool for typed cloud logging and chat
         questions (PP-D86), admin-editable. One use = one user question = one requestId,
         counted only on success, never twice on retry (PP-D48). Rate limit per sid and a
         global spend circuit breaker.
  S6-C10 Stub relay (PP-D87): ai-converse does auth, Play Integrity, quota, counting and the
         question-log write exactly as LLD 14 §4, but returns a canned streamed reply. No model
         provider key exists yet.
  S6-C11 Question log (PP-D60 + PP-D91): no sid, no link to a user; masked question, actions,
         workflow id, every cloud reply in order as placeholder text, success, rephrased,
         language, app version; store the DATE only (no time of day); 90-day purge; the
         Settings opt-out is honoured.
  S6-C12 Plans screen is data-driven (PP-D94): rows, ticks/crosses, limits and the order come
         from a new `plans` config section generated from the server's plan matrix; prices come
         from Play ProductDetails at runtime. No plan content or price is hard-coded. Opening
         the plans screen triggers a config refresh (If-None-Match) so admin changes appear
         quickly. Feature row labels are string resources keyed by feature key.
  S6-C13 Products: pro_monthly, pro_yearly, max_monthly, max_yearly (subscriptions) and
         slm_pack (one-time, ₹109 in Play, PP-D92). After a FIRST Pro/Max purchase, offer
         slm_pack as a second, separate purchase (PP-D82). Never offer or sell slm_pack on a
         phone that can't run the local model (PP-D93). Until step 11 ships the model, slm_pack
         stays behind a kill switch in prod (Phase 0 confirms with Udit).
  S6-C14 Refund (PP-D88): a server function refunds and revokes slm_pack with orders.refund
         (revoke = true), once per sid, only when the phone reports the model failed.
  S6-C15 Debug stand-in (PP-D89): DebugEntitlements (Free / pack / Pro / Max switch, allowance
         counter, "phone can't run model" toggle) lives ONLY in the debug source set. Internal
         and release builds use the real source. A Gradle/CI check fails if a release or
         internal APK contains DebugEntitlements. Testers get Max through admin grants.
  S6-C16 New dependencies APPROVED by this prompt, exactly these (latest stable, record the
         versions in libs.versions.toml and progress.md): androidx.credentials,
         androidx.credentials:credentials-play-services-auth,
         com.google.android.libraries.identity.googleid, com.android.billingclient:billing-ktx,
         com.google.android.play:integrity. Anything else: STOP and ask.
  S6-C17 Data that leaves the phone, APPROVED by this prompt and nothing else: Google ID token,
         Play Integrity token, purchase tokens and product ids, the session/refresh tokens,
         requestId and purpose, the masked AI request (stub), the question-log fields of S6-C11.
  S6-C18 Secrets (sid_v1, entitlement private key, config private key, Google service account)
         live only in Supabase function secrets. Never in the repo, logs, app or vault.
         .gitignore blocks *.key, *.pem, service-account*.json, .env*.
  S6-C19 No Room schema change. Entitlement and session live in DataStore; the refresh token is
         encrypted with an Android Keystore key. If a Room change seems needed, STOP and ask.
  S6-C20 Least friction (CLAUDE.md): no new toggles or confirmations beyond what this prompt
         names. Tokens only in UI, shared :core:ui components, five themes, sample-data rules.
         A lock appears only at a feature's natural entry point, never a screen of locks.

PHASE 0 — research and plan (parallel read-only subagents, then STOP)
  Subagents: (1) code map: Drive sign-in (core/backup GoogleDriveAuthorization), :core:config
  gate and refresher, Settings screen, Ask Penny composer, build variants and signing;
  (2) LLD 05 + LLD 14 + the decisions above, listing every conflict with the code;
  (3) Play Billing Library, Credential Manager and Play Integrity: current APIs for minSdk 26.
  Write in the chat:
    1. Files, modules and functions per part (A to G), and the server folder layout.
    2. How Drive's existing Google authorization and the new sign-in share one Google account
       (one prompt for the user, not two).
    3. The `plans` config section format (JSON example) and how config-publish builds it from
       plan / plan_feature / plan_version; how the phone shows "your plan" when its matrix
       version is older than the current one (S6-C8).
    4. A proposed plans-screen layout from THEME tokens (there is no comp for it): a sketch in
       words, per theme nothing changes but colours. Udit approves it before Part F.
    5. Questions for Udit: (a) PP-Q45 — free-text questions that turn out to be simple reads:
       not counted? (b) keep slm_pack behind a prod kill switch until step 11? (c) anything in
       LLD 05/14 that conflicts with PP-D79..PP-D95.
  >>> STOP and wait for Udit's answers. <<<

PART A — server schema [Udit: Supabase project in Mumbai, Supabase CLI and Docker on the Mac]
  A1 server/supabase/migrations: app_user, purchase, grant, usage_event (request_id PK),
     plan, plan_version (id, effective_from, notes), plan_feature (plan, version, feature_key,
     enabled, monthly_limit), campaign, question_log (date only), audit_log, refund_log.
  A2 RLS deny-all for anon/authenticated on every table; audit trigger on plan_feature, grant,
     campaign, plan_version (who, when, old, new).
  A3 Seed: plans free/pro/max; version 1 = today's matrix from config/source/prod.json plus
     cloud_allowance free 10/month; sms_reader, voice_cloud, workflows, open_loop per
     Subscription Tiers.md. pg_cron: monthly usage roll-over (by usage period, not deletion),
     question_log purge after 90 days.
  A4 pgTAP tests (supabase test db): RLS denies the app roles; usage request_id unique; audit
     rows written; plan_version selection by effective date.

PART B — server functions: identity, entitlement, AI stub, deletion
  B1 shared/: HMAC sid (versioned sid_v1), session JWT (15 min) + refresh token (rotating,
     hashed at rest), ECDSA entitlement signer, Google ID-token verifier (Google certs, audience
     = our Android/web client ids), Play Integrity verifier, error envelope.
  B2 auth-exchange (LLD 14 §3), refresh, entitlement (builds the token from purchases, grants,
     campaigns and the user's plan_version per S6-C8).
  B3 ai-converse STUB (S6-C9, S6-C10, S6-C11): 429 QuotaExhausted with resetsOn; SSE canned
     reply; final event with usesLeft; per-sid rate limit; circuit breaker flag.
  B4 account-delete: removes app_user, purchases, grants, usage for the sid.
  B5 Deno tests with Google and Play mocked: bad token, wrong audience, integrity fail, quota
     edge (10th allowed, 11th 429), retry with same requestId counts once, failure not counted.

PART C — server functions: billing, notifications, refund, config publish
         [Udit: Play Console products, service account with Play Developer API access, Pub/Sub
         topic + push subscription to billing-rtdn, license testers]
  C1 billing-verify: subscriptionsv2.get / products.get, obfuscatedAccountId must equal sid,
     upsert purchase + plan, acknowledge, return a fresh entitlement token.
  C2 billing-rtdn: verify the Pub/Sub push, fetch current state from Google, update purchase
     state (active, grace, on_hold, cancelled, expired, refunded, revoked) and plan; idempotent.
  C3 refund-pack (S6-C14).
  C4 config-publish (admins only, Supabase admin login with 2FA): builds `features`, `limits`
     and the new `plans` section from the plan tables, bumps configVersion, signs, uploads to
     the test channel; prod only with an explicit flag.
  C5 Tests: every RTDN type moves the state machine of LLD 05 §4; replayed notification is a
     no-op; refund twice is refused.

PART D — app: auth and entitlements
  D1 :core:auth: Credential Manager Google sign-in, AuthSession (session + Keystore-encrypted
     refresh token), one Google account shared with Drive (Phase 0 answer 2), sign-out.
  D2 :core:entitlements: EntitlementSource (server token, pinned ent public keys per build like
     P9's config keys), cache with offline grace and server time, UsageSource (usesLeft from
     server replies), DeviceCapability (a stub interface today; step 11 fills it).
  D3 Gate upgrade (S6-C7) in :core:domain + :core:config: GateDecision, precedence, campaigns
     and overrides from the token; every existing caller migrated; Konsist rule added and proved
     by breaking it once.
  D4 DebugEntitlements in src/debug only + the CI check (S6-C15).
  D5 Tests: precedence table, each entitlement state, clock moved forward/back, tampered
     token, expired offline grace -> Free for paid on-phone features only.

PART E — app: billing
  E1 :core:billing: BillingPort over BillingClient: product details (prices), launch purchase
     with obfuscatedAccountId = sid, pending purchases, restore on sign-in, send tokens to
     billing-verify, apply the returned entitlement.
  E2 After a first Pro/Max purchase, the slm_pack offer (S6-C13), skipped when the phone can't
     run the model or the pack is kill-switched.
  E3 Model-failed refund call (S6-C14) behind the stub DeviceCapability.
  E4 Tests with a fake BillingClient: buy, pending then completed, cancelled by user, restore,
     already owned, offer shown once.

PART F — app: plans screen, gate UI, Settings, AI allowance
  F1 Plans screen per the approved Phase 0 layout, data-driven (S6-C12): Free / Pro / Max
     columns (and the pack), ticks and crosses, limits ("10 questions a month"), Play prices,
     buy buttons, "Manage subscription" deep link to Play, the plan's renewal date.
  F2 Gate UI: lock at the entry point -> opens the plans screen at the right plan; LimitReached
     line "Used 10 of 10 this month · resets 1 Dec"; Hidden removes the entry point.
  F3 Settings → Account: sign in / signed in, Support ID (sid prefix), plan and renewal,
     Manage subscription, Delete account (calls account-delete; local data untouched unless
     the user also deletes all data), sign out.
  F4 Ask Penny: sending a cloud question asks for sign-in if needed, goes through the stub
     relay, shows usesLeft; at 0 shows the allowance line and the plans entry, logs on the
     phone are never blocked.
  F5 Goldens: plans screen, Account section, lock, limit line — all five themes; a11y and 2.0×
     font tests like the other screens; pixel review against the Phase 0 sketch.

PART G — verify and document [Udit: a real phone with a license-tester account]
  - Tests written from LLD 05/14 and this prompt (test-author agent), not from the code.
  - Abuse cases: old token replay, clock change, edited storage, many accounts (rate limit).
  - Real purchase run on the internal track: buy Pro, renew, cancel, refund; Max via admin
    grant; restore on a second phone; delete account.
  - ./gradlew ktlintCheck detekt test verifyRoborazziDebug assembleDebug assembleRelease
    assembleInternal; tools/check_tokens.sh; scripts/check-no-sample-data.sh; supabase test db;
    deno test. All green.
  - docs: privacy-policy.md and data-safety.md (user identifier, purchase status, question
    log), an account-deletion page in the penny-pulse-site repo, docs/server.md (deploy,
    secrets, publishing config), ADR for entitlements, progress.md "Step 6 complete" with a
    list of design corrections for Udit (do not edit the vault).

DONE WHEN
  - Signed out, everything free works. Signing in happens only at the three moments.
  - A license tester buys Pro; the plan shows on the phone, survives offline for 7 days and
    restores on a second phone; cancel/refund move it back to Free at the right time.
  - An admin change to the plan matrix (Free questions 10 -> 20, SMS reading off for Free)
    shows on the plans screen after a config refresh, without an app update; current payers
    keep their version until renewal.
  - The 11th Free question gets the allowance line; a retried question counts once.
  - Release and internal builds contain no DebugEntitlements. All checks green.
```
