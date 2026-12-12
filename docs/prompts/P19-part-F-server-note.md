# P19 part F: server note for Udit (nothing deployed)

Part F adds purpose `afford_ask` to `ai-converse` (prompt `afford_ask.v1`). It words the affordability agent's questions (N22). It sends only fact names, neutral hints and candidate ids; never an amount. The app falls back to fixed templates when the server is old, offline or refuses, so an old server does not break the app, but the questions are then template-worded.

Changed on the server:
- `supabase/functions/_shared/prompts/afford_ask.v1.ts` (new) and `prompts.ts`
- `supabase/functions/_shared/relay.ts` (`afford_ask` case, 600 output tokens)
- `supabase/functions/ai-converse/handler.ts` (`afford_ask` purpose, needs the `workflows` feature, shares the route's use, not logged on its own)
- `supabase/tests/functions/relay_test.ts` (one new test). `deno task check` passes; 118 Deno tests pass.

`config-publish` is NOT needed for this part (the config is unchanged). It is still needed from part E.

Deploy:

```
cd server
supabase functions deploy ai-converse --yes --project-ref snrkfyncxakbkgjfbxxy
```

Then read the function logs in the Supabase dashboard (Logs, Edge Functions).
