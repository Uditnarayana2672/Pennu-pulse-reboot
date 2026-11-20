// Runs the REAL store against a local database through PostgREST. Skipped unless these are set:
//   SUPABASE_URL, SUPABASE_SERVICE_ROLE_KEY, SUPABASE_ANON_KEY   (from `supabase status -o env`)
// See docs in progress.md; run with: deno task test:integration
import { assert, assertEquals } from "@std/assert";
import { buildEntitlement, pickGrant } from "../../functions/_shared/entitlement.ts";
import { postgrestStore } from "../../functions/_shared/postgrest.ts";

const url = Deno.env.get("SUPABASE_URL");
const service = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
const anon = Deno.env.get("SUPABASE_ANON_KEY");

Deno.test({
  name: "postgrestStore against a real database: sign-in, entitlement, refresh, counting, log, delete",
  ignore: !url || !service,
  async fn() {
    const store = postgrestStore(url!, service!);
    const sid = "it-" + crypto.randomUUID();
    const hash = () => crypto.randomUUID();
    try {
      assertEquals(await store.signIn(sid, 1), { sid, plan: "free" });

      const inputs = await store.entitlementInputs(sid);
      assert(inputs);
      const grants = buildEntitlement(inputs).grants;
      assertEquals(pickGrant(grants, "cloud_allowance")?.limit, 10);
      assertEquals(pickGrant(grants, "voice_cloud"), null);
      assertEquals(await store.entitlementInputs("it-nobody"), null);

      const [h1, h2] = [hash(), hash()];
      await store.issueRefresh(sid, h1, crypto.randomUUID(), new Date(Date.now() + 86_400_000));
      assertEquals(await store.rotateRefresh(h1, h2, new Date(Date.now() + 86_400_000)), { status: "ok", sid });
      assertEquals((await store.rotateRefresh("unknown-" + hash(), hash(), new Date())).status, "unknown");

      assertEquals(await store.rateHit(sid, 2), true);
      assertEquals(await store.rateHit(sid, 2), true);
      assertEquals(await store.rateHit(sid, 2), false);

      const before = await store.aiState(sid, "it-req-" + sid.slice(3, 11));
      assertEquals([before.requestState, before.used, before.circuitOpen], ["new", 0, false]);
      assertEquals(before.dailyCap, 5000);
      assert(/^\d{4}-\d{2}-01$/.test(before.resetsOn));

      const req = "it-req-" + sid.slice(3, 11);
      assertEquals(await store.countUse(sid, req, "cloud_allowance", "route", 1), { counted: true, status: "counted", used: 1 });
      assertEquals((await store.countUse(sid, req, "cloud_allowance", "workflow_explain", 1)).status, "repeat");
      assertEquals((await store.countUse(sid, "it-req-second-" + sid.slice(3, 11), "cloud_allowance", "route", 1)).status, "over_limit");
      assertEquals((await store.aiState(sid, req)).requestState, "open");

      await store.logQuestion({
        maskedQuestion: "integration question",
        actions: ["a"],
        workflowId: null,
        replies: ["r"],
        success: true,
        rephrased: false,
        language: "en",
        appVersion: "0",
      });

      await store.deleteAccount(sid);
      assertEquals(await store.entitlementInputs(sid), null);
      assertEquals((await store.rotateRefresh(h2, hash(), new Date())).status, "unknown");
    } finally {
      await store.deleteAccount(sid);
    }
  },
});

Deno.test({
  name: "the anon key cannot call any server function",
  ignore: !url || !anon,
  async fn() {
    for (
      const [fn, args] of [["fn_sign_in", { p_sid: "x", p_sid_version: 1 }], ["fn_account_delete", { p_sid: "x" }], [
        "fn_entitlement_inputs",
        { p_sid: "x" },
      ]]
    ) {
      const res = await fetch(`${url}/rest/v1/rpc/${fn}`, {
        method: "POST",
        headers: { apikey: anon!, authorization: `Bearer ${anon}`, "content-type": "application/json" },
        body: JSON.stringify(args),
      });
      await res.body?.cancel();
      assert(res.status === 401 || res.status === 403 || res.status === 404, `${fn} should be refused, got ${res.status}`);
    }
    const table = await fetch(`${url}/rest/v1/app_user?select=sid`, { headers: { apikey: anon!, authorization: `Bearer ${anon}` } });
    assertEquals(table.status === 200 ? (await table.json()).length : 0, 0, "anon reads no rows");
  },
});
