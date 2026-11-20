// B2/B4: the entitlement token, grant precedence, account deletion.
import { assert, assertEquals, assertFalse } from "@std/assert";
import { handle as entitlement } from "../../functions/entitlement/handler.ts";
import { handle as accountDelete } from "../../functions/account-delete/handler.ts";
import { buildEntitlement, type EntitlementPayload, pickGrant } from "../../functions/_shared/entitlement.ts";
import { fromB64, fromUtf8 } from "../../functions/_shared/bytes.ts";
import { guarded } from "../../functions/_shared/errors.ts";
import { signSession } from "../../functions/_shared/session.ts";
import { auth, freeInputs, makeKit, NOW, post, sessionFor, verifyEnvelopeLikeAndroid } from "./kit.ts";

const open = (env: { payload: string }): EntitlementPayload => JSON.parse(fromUtf8(fromB64(env.payload)));

Deno.test("entitlement: signed envelope verifies like the app will (DER SHA256withECDSA) and carries serverTime and 7-day grace", async () => {
  const kit = await makeKit();
  const res = await entitlement(post({}, auth(await sessionFor(kit, "sid-1"))), kit.deps);
  assertEquals(res.status, 200);
  const { entitlement: env, serverTime } = await res.json();
  assertEquals(env.keyId, "ent-test");
  assert(verifyEnvelopeLikeAndroid(env, kit.entPublicDer), "signature verifies");

  const p = open(env);
  assertEquals(p.sid, "sid-1");
  assertEquals(p.plan, "free");
  assertEquals(p.serverTime, NOW.toISOString());
  assertEquals(serverTime, p.serverTime);
  assertEquals(p.offlineGraceUntil, "2026-11-27T10:00:00.000Z");
  assertEquals(p.matrixVersion, 1);
  assertEquals(p.validUntil, null);
  assertEquals(pickGrant(p.grants, "cloud_allowance")?.limit, 10);
  assertEquals(pickGrant(p.grants, "voice_cloud"), null, "a feature the plan lacks is not granted");
});

Deno.test("entitlement: a tampered payload or signature no longer verifies", async () => {
  const kit = await makeKit();
  const { entitlement: env } = await (await entitlement(post({}, auth(await sessionFor(kit, "sid-1"))), kit.deps)).json();
  const edited = { ...env, payload: btoa(fromUtf8(fromB64(env.payload)).replace('"free"', '"max"')) };
  assertFalse(verifyEnvelopeLikeAndroid(edited, kit.entPublicDer));
  const flipped = fromB64(env.signature);
  flipped[10] ^= 1;
  assertFalse(verifyEnvelopeLikeAndroid({ ...env, signature: btoa(String.fromCharCode(...flipped)) }, kit.entPublicDer));
});

Deno.test("entitlement: Pro with the lifetime pack, an override and a campaign; the plan period is carried", () => {
  const p = buildEntitlement(freeInputs("s", {
    plan: "pro",
    planValidUntil: "2026-12-20T00:00:00Z",
    matrixVersion: 1,
    planFeatures: [{ key: "cloud_allowance", enabled: true, limit: 250 }, { key: "voice_cloud", enabled: true, limit: null }, {
      key: "ads",
      enabled: false,
      limit: null,
    }],
    packs: [{ plan: "slm_pack", features: [{ key: "slm_logging", enabled: true, limit: null }] }],
    overrides: [{ key: "cloud_allowance", source: "override", limit: 400, validUntil: "2026-12-01T00:00:00Z" }],
    campaigns: [{ key: "sms_reader", limit: null, validUntil: "2026-11-30T00:00:00Z" }],
  }));
  assertEquals(p.plan, "pro");
  assertEquals(p.packs, ["slm_pack"]);
  assertEquals(p.validUntil, "2026-12-20T00:00:00Z");
  assertEquals(pickGrant(p.grants, "slm_logging")?.validUntil, null, "the pack is lifetime");
  assertEquals(pickGrant(p.grants, "voice_cloud")?.validUntil, "2026-12-20T00:00:00Z");
  assertEquals(pickGrant(p.grants, "ads"), null);
  assertEquals(pickGrant(p.grants, "sms_reader")?.source, "campaign");
  // precedence: the override's 400 beats the plan's 250
  assertEquals(pickGrant(p.grants, "cloud_allowance")?.limit, 400);
});

Deno.test("grant precedence: override, then campaign, then plan, then pack", () => {
  const g = (source: "plan" | "pack" | "override" | "campaign", limit: number) => ({ key: "k", source, limit, validUntil: null });
  assertEquals(pickGrant([g("pack", 4), g("plan", 3), g("campaign", 2), g("override", 1)], "k")?.limit, 1);
  assertEquals(pickGrant([g("pack", 4), g("plan", 3), g("campaign", 2)], "k")?.limit, 2);
  assertEquals(pickGrant([g("pack", 4), g("plan", 3)], "k")?.limit, 3);
  assertEquals(pickGrant([g("pack", 4)], "k")?.limit, 4);
  assertEquals(pickGrant([], "k"), null);
});

Deno.test("entitlement: no session, expired session, forged session, deleted account", async () => {
  const kit = await makeKit();
  assertEquals((await guarded(() => entitlement(post({}), kit.deps))).status, 401);
  assertEquals((await guarded(() => entitlement(post({}, auth("a.b.c")), kit.deps))).status, 401);

  const old = (await signSession(kit.deps.env.sessionSecret, { sid: "s", plan: "free" }, new Date(NOW.getTime() - 3600_000))).token;
  assertEquals((await guarded(() => entitlement(post({}, auth(old)), kit.deps))).status, 401);

  const forged = (await signSession("not-the-secret", { sid: "s", plan: "max" }, NOW)).token;
  assertEquals((await guarded(() => entitlement(post({}, auth(forged)), kit.deps))).status, 401);

  // a valid session for an account that no longer exists
  const t = await signSession(kit.deps.env.sessionSecret, { sid: "gone", plan: "free" }, NOW);
  assertEquals((await guarded(() => entitlement(post({}, auth(t.token)), kit.deps))).status, 401);
});

Deno.test("account-delete removes the user's data and later calls with the old session fail", async () => {
  const kit = await makeKit();
  const token = await sessionFor(kit, "sid-del");
  await kit.store.countUse("sid-del", "req-00000001", "cloud_allowance", "route", 10);
  await sessionFor(kit, "sid-other");
  await kit.store.countUse("sid-other", "req-00000002", "cloud_allowance", "route", 10);

  const res = await accountDelete(post({}, auth(token)), kit.deps);
  assertEquals(await res.json(), { deleted: true });
  assertEquals(kit.store.deleted, ["sid-del"]);
  assertEquals(kit.store.usedBy("sid-del"), 1, "the count survives as a tombstone, so deleting does not reset the Free allowance");
  assertEquals(kit.store.usedBy("sid-other"), 1, "other users are untouched");
  assertEquals((await guarded(() => entitlement(post({}, auth(token)), kit.deps))).status, 401);
  assertEquals((await guarded(() => accountDelete(new Request("http://fn/"), kit.deps))).status, 405);
  assertEquals((await guarded(() => accountDelete(post({}), kit.deps))).status, 401);
});

Deno.test("deleting the account and signing in again does not give a fresh Free allowance", async () => {
  const kit = await makeKit();
  const token = await sessionFor(kit, "sid-again");
  for (let i = 0; i < 10; i++) await kit.store.countUse("sid-again", `req-again-${i}`, "cloud_allowance", "route", 10);
  await accountDelete(post({}, auth(token)), kit.deps);
  const state = await kit.store.aiState("sid-again", "brand-new-request");
  assertEquals(state.used, 10);
  assertEquals((await kit.store.countUse("sid-again", "req-again-11", "cloud_allowance", "route", 10)).status, "over_limit");
});
