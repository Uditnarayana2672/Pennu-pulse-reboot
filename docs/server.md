# Penny Pulse server — deploy, secrets, publishing config

The thin server for step 6: sign-in, plans, Play Billing, the cloud allowance, the model relay (step 7) and signed config publishing. Design: vault LLD 05 and LLD 14. Code: `server/supabase/`. It stores no financial data.

- Project: "Penny Pulse Server", Mumbai (ap-south-1), ref `snrkfyncxakbkgjfbxxy`. Base URL `https://snrkfyncxakbkgjfbxxy.supabase.co`.
- Tools on the Mac (`~/.local/bin`): Supabase CLI, Deno. Docker is needed only for the local database.

## What is on the server

| Function | Who calls it | What it does |
|---|---|---|
| `auth-exchange` | app | Google ID token + Play Integrity token in; scrambled id (`sid`), 15-minute session and refresh token out. Stores only the `sid`. |
| `refresh` | app | Swaps a refresh token for a new session and a new refresh token. A spent token reused after 30 s revokes that sign-in. |
| `entitlement` | app | Returns the signed entitlement token (plan, packs, grants, 7-day offline grace). |
| `billing-verify` | app | Checks a purchase with Google, acknowledges it, saves it, returns a new entitlement. |
| `billing-rtdn` | Google (Pub/Sub push) | Renewals, grace, hold, cancel, refund. Replays are ignored. |
| `refund-pack` | app | One refund per user for the model pack when the model cannot run. |
| `ai-converse` | app | Checks entitlement and integrity, enforces usage limits and serves `route`, `log`, `workflow_explain`, `compose`, `afford_ask`, `agent_turn`, `summarise` and `reflect`. Older `open_loop` clients receive a final text answer. |
| `account-delete` | app | Deletes the user's rows. |
| `config-publish` | admin only | Builds `plans` from the database, signs the config, commits it to the site repo. |

Every table denies the `anon` and `authenticated` roles (Row Level Security). Only the functions, using the service role, read or write. All functions except `config-publish` set `verify_jwt = false` in `server/supabase/config.toml` because they check their own tokens. `config-publish` keeps `verify_jwt = true` and also checks that the caller is an admin with two-factor.

## Deploy

Run from `server/`:

```
supabase db push --project-ref snrkfyncxakbkgjfbxxy          # new migrations only; never edit one that has shipped
supabase functions deploy <name> --yes --project-ref snrkfyncxakbkgjfbxxy
```

Deploy only the function you changed. A change under `_shared/` affects every function that imports it, so redeploy those. After a deploy, read the function's logs in the Supabase dashboard (Logs → Edge Functions). Unexpected errors log the error name and the first stack frames, never the message or any body.

## Secrets

Set with `supabase secrets set --yes --project-ref snrkfyncxakbkgjfbxxy NAME=value`. Names and meaning are in `server/supabase/functions/_shared/env.ts`. Never put a value in the repo, a chat or a log.

| Secret | Needed by |
|---|---|
| `SID_SECRET_V1`, `SESSION_JWT_SECRET` | all sign-in functions |
| `ENT_KEY_ID`, `ENT_PRIVATE_KEY` | entitlement (key pair `ent-1`; its public half is pinned in `:core:entitlements`) |
| `GOOGLE_CLIENT_IDS` | auth-exchange: the web client id plus every Android OAuth client id (debug, and Play app signing) |
| `GOOGLE_SERVICE_ACCOUNT_JSON` | Play Integrity decoding and the Play Developer API |
| `INTEGRITY_REQUIRE_RECOGNIZED` | leave unset (strict). `false` only on a test project, and switch back before launch |
| `PUBSUB_AUDIENCE`, `PUBSUB_SERVICE_ACCOUNT_EMAIL` | billing-rtdn (not set yet; needs the Pub/Sub topic) |
| `ADMIN_EMAILS` | config-publish |
| `CONFIG_TEST_KEY_ID`, `CONFIG_TEST_PRIVATE_KEY`, `CONFIG_PROD_KEY_ID`, `CONFIG_PROD_PRIVATE_KEY` | config-publish |
| `GITHUB_TOKEN`, `SITE_REPO`, `SITE_BRANCH` | config-publish (token: contents write on the site repo only) |
| `ICA_ENDPOINT`, `ICA_API_KEY`, `ICA_MODEL` | ai-converse: the IBM ICA gateway (base URL in front of `/chat-models`), its key, and the Haiku model id. Testing only (PP-D106); swapping the provider is a new adapter in `_shared/model/` and new secrets, no app update |

**Key format.** Private keys must be stored in the full 138-byte PKCS#8 form (with the public half). The signer tool's key files are the compact 67-byte form; the hosted runtime cannot sign with those. Re-export through a JWK round trip before setting a secret. The public key does not change.

**Rotating the sign-in secret** is prepared (`sid_version` is stored) but not built. Do not change `SID_SECRET_V1`: every user would get a new `sid` and lose their plan.

## Publishing config

The plan matrix is edited in Supabase Studio (`plan`, `plan_feature`, `plan_version`; every change writes `audit_log`). To publish:

1. `node server/scripts/admin-publish.mjs publish test --dry-run` builds and signs, publishes nothing.
2. `node server/scripts/admin-publish.mjs publish test` commits `config/v1/test.json` to the site repo. GitHub Pages serves it within a minute or two.
3. Check it on a debug or internal build (they read the test channel).
4. `node server/scripts/admin-publish.mjs publish prod --confirm-prod`. Release builds read this channel and trust only the prod key.

The script asks for the admin password and the authenticator code in pop-up windows. First time only: `enroll` (or `finish` if a setup was left half done) links Microsoft Authenticator. The config version only goes up; the new file is always above the one in the repo and above every earlier release recorded in `config_release`. Rollback = publish again; the version still goes up.

The prod channel only turns on features whose code exists; the local model pack stays hidden there until step 11. A matrix change reaches phones on their next config refresh (app open, or every 6 hours). Current payers keep their plan-matrix version until their paid period renews.

## The model relay

- Port `ModelProvider` in `functions/_shared/model/provider.ts`; adapters `ica_haiku.ts` (OpenAI-compatible chat completions, 20 s for the whole call, one retry on a network error, 429 or 5xx) and `fake.ts` (tests).
- `route` and `log`: one call with the route tools (`model/route_tools.ts`, ids and word spans only). The tool calls go back to the phone as one JSON text `{"calls":[{"name","arguments"}]}` with the arguments exactly as the model wrote them; the phone validates. `workflow_explain`: one streamed call, text as written, placeholders untouched.
- `workflow_explain` is at version 3 (it explains the three-field profile card: `encouraging_only`, `streak_days`, `months_using`).
- System prompts live in `functions/_shared/prompts/<purpose>.v<n>.ts` (TypeScript so the Edge bundler always includes them); `prompts.ts` picks the one in force. The prompt id is written to `question_log.prompt_version`. A new prompt is a new file and a deploy. `agent_turn.v1` also tells the model that `propose` takes `args` (one row) or `rows` (several rows of one action, at most 20, a budget plan) and that every money argument is a reference (P16a part D; the relay refuses a turn with both or neither, uncounted). In force: `route.v1`, `log.v1`, `workflow_explain.v3`, `compose.v1` (P19 part E: the voice, shape rules and the answer brief; one streamed call, up to 700 output tokens, needs the `workflows` feature like `workflow_explain`, counted with the route as one use; `workflow_explain` stays for older apps), `afford_ask.v1` (P19 part F: words the affordability agent's questions from fact names and candidate ids only, no amounts; one streamed call, up to 600 output tokens, needs the `workflows` feature, shares the route's use, not logged on its own), `agent_turn.v2`, `summarise.v1`, `reflect.v1` (P13 part F: names the body the phone sends, `{instruction, question, workflow, results, profile, language}`, and follows the workflow's `instruction`, which comes from signed config).
- Template workflows (H6) are read from `config-publish/base.ts`, the copy of `config/source/*.json` made by `server/scripts/sync-config-base.ts`: after editing a source file, run it (then `deno fmt` the file) and deploy, or the relay counts template answers.
- Not counted (decided by the relay from the model's own answer, never by the phone): settings, navigation, help, learned words, short replies, simple reads and template workflows (the base config's workflows with `explain.template` and no instruction). Picking `diagnose_spending` or `overspend_why` is also free at routing (P17): a lookup is answered on the phone with no further call, and a "why" or forecast question is counted once by its model turn under the same request ID.
- Spend limits: `ai_circuit_open`, `ai_daily_cap` (counted uses a day) and `ai_daily_token_cap` (provider tokens a day across all users, default 2,000,000; table `ai_token_day`). Any of them answers `ServiceBusy`. Edit in Studio (`server_setting`, audited).
- The per-user rate limit (10 a minute) counts new questions only; later calls of the same question (an ask-back reply, the explanation) are bounded by the request id's 12 calls in 10 minutes.
- No request or reply text is ever logged: failures log the error name or the HTTP status only.
- Check the gateway from the Mac: `server/scripts/ica-check.sh` (reads the key from the environment).
- Test accounts: `server/scripts/grant-tester.sql` gives Max-level override grants until a date, by Support ID.
- Plan matrix v2 (migration 7): from 1 Dec 2026 (India time) the cloud allowance has no limit on any plan and the step 7 keys are on for Free, Pro and Max (step 7 is free for everyone). Moving a feature to paid later = a new matrix version in Studio, then publish config.

### Agent turns

The phone sends one masked context in the existing authenticated envelope for each turn. All segments, tool rounds, retries and ask replies share the original request ID. The integrity binding includes the purpose. The relay uses Haiku with thinking disabled and the single required function `turn`. It returns a whole SSE `turn` event containing the function arguments. Only final answer text produces a `delta`. The phone validates the turn and fills monetary refs locally before display.

The relay reserves each attempt atomically before invoking the provider. It uses the authenticated plan and the plan limits shipped in the config source. Free, Pro and Max start at 3, 5 and 7 turns. A second and third cloud question each add one turn. The server allows three additional attempts for retries and ask handling. Reservations expire after ten minutes and record the prompt version. The first structurally valid turn shares the existing successful-use counter with routing under the same request ID. Failed model calls and malformed turn JSON consume an attempt. Subsequent agent turns consume no additional monthly uses.

Apply the `agent_turn_limits` migration before deploying `ai-converse`. It provides the service-role reservation RPC and a daily retention bound for attempt metadata.

### Background calls (`summarise`, P16b part H; `reflect`, P16b part I)

`summarise` is sent when a chat reaches 30 unsummarised messages or about 6,000 tokens: its oldest messages, masked, with the summary so far. The relay uses the required function `summarise` and returns its arguments as `delta` text. The phone drops a reply without the expected headings or with a placeholder it never sent, and writes the summary itself; it does the same when the call fails. So until `ai-converse` is deployed with `summarise`, long chats are summarised on the phone. Everything said below about `reflect` and counting, logging and limits is true of `summarise` too.

#### `reflect`

The phone sends one masked finished chat; the relay uses the required function `reflect` and returns its arguments as `delta` text. The phone validates every memory line before saving it. A background call is **never counted** and **never written to the question log**, whatever `qlog` says. There is **no per-user cap** (P16b Phase 0 Q3) and it is outside the 10-a-minute bucket; sign-in, a plan with the cloud allowance (used up or not), Play Integrity, the circuit breaker and `ai_daily_token_cap` still apply. Its tokens count toward that cap, which is shared by all users. No database migration. Deploy `ai-converse`; until then the phone's calls fail and it tries again later, giving up on a chat after 7 days.

## Money rules

- A purchase token is never stored, only its SHA-256 hash.
- Refunded and revoked purchases are final: a later notification cannot bring them back.
- The model pack can be refunded once per user for ever (`refund_log`, kept after account deletion on purpose).
- The Free allowance counts per usage period (Asia/Kolkata months). Deleting the account keeps a count-only row (`usage_tombstone`) so it does not reset the allowance.

## Scheduled jobs (pg_cron)

| Job | Does |
|---|---|
| `usage-period-rollover` | creates the new month's period |
| `question-log-purge` | deletes question-log rows older than 90 days |
| `rtdn-message-purge` | forgets Pub/Sub message ids after 7 days |
| `refresh-token-purge` | deletes refresh tokens a week after they expire |
| `rate-bucket-purge` | deletes rate-limit counters older than an hour |
| `usage-tombstone-purge` | drops count-only rows of finished months |
| `ai-token-day-purge` | drops daily token totals older than 90 days |

## Tests

From `server/supabase/`:

```
deno task check                  # type check, lint, format
deno task test                   # 98 function tests, no network
supabase test db                 # from server/: SQL tests against the local database (147 checks)
deno task test:integration       # real store through PostgREST; needs the local database and its keys
```

The local database: `cd server && supabase start`, then export `SUPABASE_URL`, `SUPABASE_ANON_KEY` and `SUPABASE_SERVICE_ROLE_KEY` from `supabase status -o env`. `supabase test db --remote` would run against the hosted project; do not.
