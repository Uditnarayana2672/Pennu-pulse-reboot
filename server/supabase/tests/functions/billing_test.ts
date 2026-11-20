// C1, C2, C3, C5: billing-verify, billing-rtdn (every notification type), refund-pack.
import { assert, assertEquals, assertFalse } from "@std/assert";
import { handle as verify } from "../../functions/billing-verify/handler.ts";
import { handle as rtdn } from "../../functions/billing-rtdn/handler.ts";
import { handle as refund } from "../../functions/refund-pack/handler.ts";
import { pubsubPushVerifier } from "../../functions/_shared/deps.ts";
import { b64, b64url, fromB64, fromUtf8, sha256Hex, utf8 } from "../../functions/_shared/bytes.ts";
import { guarded } from "../../functions/_shared/errors.ts";
import type { EntitlementPayload } from "../../functions/_shared/entitlement.ts";
import { auth, bindingOf, idClaims, type Kit, makeKit, NOW, PACKAGE, post, sessionFor, verifyEnvelopeLikeAndroid } from "./kit.ts";

const SID = "sid-payer";
const DAY = 86_400_000;
const days = (n: number) => new Date(NOW.getTime() + n * DAY);

async function arrange() {
  const kit = await makeKit();
  const session = await sessionFor(kit, SID);
  return { kit, session };
}

const call = (kit: Kit, session: string, purchases: unknown) => guarded(() => verify(post({ purchases }, auth(session)), kit.deps));
const payloadOf = (env: { payload: string }): EntitlementPayload => JSON.parse(fromUtf8(fromB64(env.payload)));
const stateOf = async (kit: Kit, token: string) => kit.store.purchases.get(await sha256Hex(token))?.state;
const planOf = (kit: Kit) => kit.store.userPlan.get(SID)?.plan ?? "free";

// ------------------------------------------------------------------ billing-verify
Deno.test("verify: a Pro purchase is checked with Google, acknowledged, and returns a signed Pro entitlement", async () => {
  const { kit, session } = await arrange();
  kit.play.sub("tok-pro", { obfuscatedAccountId: SID });
  const res = await call(kit, session, [{ productId: "pro_monthly", purchaseToken: "tok-pro" }]);
  assertEquals(res.status, 200);
  const out = await res.json();
  assertEquals(out.results, [{ productId: "pro_monthly", status: "ok", state: "active", plan: "pro" }]);
  assertEquals(kit.play.acked, ["sub:pro_monthly:tok-pro"]);
  assert(verifyEnvelopeLikeAndroid(out.entitlement, kit.entPublicDer));
  const p = payloadOf(out.entitlement);
  assertEquals([p.plan, p.validUntil, p.matrixVersion], ["pro", days(30).toISOString(), 1]);
  assert(p.grants.some((g) => g.key === "cloud_allowance" && g.limit === 250 && g.source === "plan"));
  assertEquals(kit.store.purchases.get(await sha256Hex("tok-pro"))?.acked, true);
});

Deno.test("verify: the token is never stored, only its hash", async () => {
  const { kit, session } = await arrange();
  kit.play.sub("tok-secret-value", { obfuscatedAccountId: SID });
  await (await call(kit, session, [{ productId: "pro_monthly", purchaseToken: "tok-secret-value" }])).text();
  assertFalse([...kit.store.purchases.keys()].includes("tok-secret-value"));
  assertEquals(kit.store.purchases.size, 1);
});

Deno.test("verify refuses what Google does not confirm: unknown token, another account, wrong product, unknown product", async () => {
  const { kit, session } = await arrange();
  kit.play.sub("tok-other", { obfuscatedAccountId: "someone-else" });
  kit.play.sub("tok-max", { productId: "max_monthly", obfuscatedAccountId: SID });
  kit.play.sub("tok-noacct", { obfuscatedAccountId: null });
  const out = await (await call(kit, session, [
    { productId: "pro_monthly", purchaseToken: "never-heard-of-it" },
    { productId: "pro_monthly", purchaseToken: "tok-other" },
    { productId: "pro_monthly", purchaseToken: "tok-max" }, // phone says Pro, Google says Max
    { productId: "pro_monthly", purchaseToken: "tok-noacct" },
    { productId: "gold_forever", purchaseToken: "x" },
  ])).json();
  assertEquals(out.results.map((r: { status: string }) => r.status), [
    "invalid",
    "account_mismatch",
    "invalid",
    "account_mismatch",
    "unknown_product",
  ]);
  assertEquals(kit.store.purchases.size, 0, "nothing was recorded");
  assertEquals(planOf(kit), "free");
  assertEquals(kit.play.acked, []);
  assertEquals(payloadOf(out.entitlement).plan, "free");
});

Deno.test("verify: a pending purchase gives nothing and is not acknowledged; the notification completes it later", async () => {
  const { kit, session } = await arrange();
  kit.play.sub("tok-pending", { state: "SUBSCRIPTION_STATE_PENDING", obfuscatedAccountId: SID });
  const out = await (await call(kit, session, [{ productId: "pro_monthly", purchaseToken: "tok-pending" }])).json();
  assertEquals(out.results[0].status, "pending");
  assertEquals([kit.store.purchases.size, kit.play.acked.length, payloadOf(out.entitlement).plan], [0, 0, "free"]);
});

Deno.test("verify: already acknowledged is not acknowledged again; an acknowledge failure does not fail the call", async () => {
  const { kit, session } = await arrange();
  kit.play.sub("tok-a", { obfuscatedAccountId: SID, acknowledged: true });
  await (await call(kit, session, [{ productId: "pro_monthly", purchaseToken: "tok-a" }])).text();
  assertEquals(kit.play.acked, []);

  kit.play.failAck = true;
  kit.play.sub("tok-b", { productId: "max_monthly", obfuscatedAccountId: SID, orderId: "GPA.2" });
  const res = await call(kit, session, [{ productId: "max_monthly", purchaseToken: "tok-b" }]);
  assertEquals(res.status, 200);
  assertEquals(kit.store.purchases.get(await sha256Hex("tok-b"))?.acked, false, "left unacknowledged for a retry");
});

Deno.test("verify: restore on a new phone sends several purchases; the pack is a lifetime grant", async () => {
  const { kit, session } = await arrange();
  kit.play.sub("tok-pro", { obfuscatedAccountId: SID });
  kit.play.product("tok-pack", { obfuscatedAccountId: SID });
  const out = await (await call(kit, session, [
    { productId: "pro_monthly", purchaseToken: "tok-pro" },
    { productId: "slm_pack", purchaseToken: "tok-pack" },
  ])).json();
  assertEquals(out.results.map((r: { status: string }) => r.status), ["ok", "ok"]);
  const p = payloadOf(out.entitlement);
  assertEquals([p.plan, p.packs], ["pro", ["slm_pack"]]);
  assertEquals(p.grants.find((g) => g.key === "slm_logging")?.validUntil, null);
  assertEquals(kit.play.acked.sort(), ["product:slm_pack:tok-pack", "sub:pro_monthly:tok-pro"]);
  // restoring twice changes nothing
  const again = await (await call(kit, session, [{ productId: "pro_monthly", purchaseToken: "tok-pro" }])).json();
  assertEquals(again.results[0].status, "ok");
  assertEquals(kit.store.purchases.size, 2);
});

Deno.test("verify: a pack purchase on its own does not make anyone Pro", async () => {
  const { kit, session } = await arrange();
  kit.play.product("tok-pack", { obfuscatedAccountId: SID });
  const out = await (await call(kit, session, [{ productId: "slm_pack", purchaseToken: "tok-pack" }])).json();
  assertEquals(payloadOf(out.entitlement).plan, "free");
  assertEquals(payloadOf(out.entitlement).packs, ["slm_pack"]);
});

Deno.test("verify: a cancelled subscription keeps access until it ends, then not", async () => {
  const { kit, session } = await arrange();
  kit.play.sub("tok-c", { state: "SUBSCRIPTION_STATE_CANCELED", obfuscatedAccountId: SID, expiryTime: days(10) });
  const during = await (await call(kit, session, [{ productId: "pro_monthly", purchaseToken: "tok-c" }])).json();
  assertEquals([during.results[0].state, payloadOf(during.entitlement).plan], ["cancelled", "pro"]);
  kit.play.sub("tok-c", { state: "SUBSCRIPTION_STATE_CANCELED", obfuscatedAccountId: SID, expiryTime: days(-1) });
  const after = await (await call(kit, session, [{ productId: "pro_monthly", purchaseToken: "tok-c" }])).json();
  assertEquals([after.results[0].state, payloadOf(after.entitlement).plan], ["expired", "free"]);
});

Deno.test("verify: input and session checks", async () => {
  const { kit, session } = await arrange();
  assertEquals((await call(kit, session, [])).status, 400);
  assertEquals((await call(kit, session, "nope")).status, 400);
  assertEquals((await call(kit, session, [{ productId: "pro_monthly" }])).status, 400);
  assertEquals((await call(kit, session, Array(21).fill({ productId: "pro_monthly", purchaseToken: "t" }))).status, 400);
  assertEquals((await guarded(() => verify(post({ purchases: [] }), kit.deps))).status, 401);
  kit.play.failFetch = true;
  assertEquals(
    (await call(kit, session, [{ productId: "pro_monthly", purchaseToken: "t" }])).status,
    500,
    "Google down: an error, never a wrong answer",
  );
});

Deno.test("renewal moves the payer to the current matrix version; cancel and grace do not (S6-C8)", async () => {
  const { kit, session } = await arrange();
  const matrixOf = () => kit.store.userPlan.get(SID)?.version;
  kit.play.sub("tok-m", { obfuscatedAccountId: SID });
  await (await call(kit, session, [{ productId: "pro_monthly", purchaseToken: "tok-m" }])).text();
  assertEquals(matrixOf(), 1);

  kit.store.currentMatrixVersion = 2; // the admin published a new matrix
  kit.play.sub("tok-m", { state: "SUBSCRIPTION_STATE_CANCELED", obfuscatedAccountId: SID, expiryTime: days(30) });
  await (await call(kit, session, [{ productId: "pro_monthly", purchaseToken: "tok-m" }])).text();
  assertEquals(matrixOf(), 1, "cancelling keeps what was paid for");

  kit.play.sub("tok-m", { obfuscatedAccountId: SID, expiryTime: days(60) });
  await (await call(kit, session, [{ productId: "pro_monthly", purchaseToken: "tok-m" }])).text();
  assertEquals(matrixOf(), 2, "renewal: the new period gets the new matrix");
});

// ------------------------------------------------------------------ billing-rtdn
const sub = (n: number, token = "tok-pro") => ({
  subscriptionNotification: { version: "1.0", notificationType: n, purchaseToken: token, subscriptionId: "pro_monthly" },
});
const product = (n: number, token = "tok-pack") => ({
  oneTimeProductNotification: { version: "1.0", notificationType: n, purchaseToken: token, sku: "slm_pack" },
});

function push(kit: Kit, notification: object, messageId: string = crypto.randomUUID(), token = "push-token") {
  const data = b64(utf8(JSON.stringify({ version: "1.0", packageName: PACKAGE, eventTimeMillis: String(NOW.getTime()), ...notification })));
  return guarded(() =>
    rtdn(post({ message: { data, messageId }, subscription: "projects/p/subscriptions/s" }, { authorization: `Bearer ${token}` }), kit.deps)
  );
}

async function withPro() {
  const { kit, session } = await arrange();
  kit.play.sub("tok-pro", { obfuscatedAccountId: SID });
  await (await call(kit, session, [{ productId: "pro_monthly", purchaseToken: "tok-pro" }])).text();
  return { kit, session };
}

Deno.test("rtdn: every subscription notification type moves the state machine of LLD 05 section 4", async () => {
  const { kit } = await withPro();
  const step = async (type: number, google: Parameters<typeof kit.play.sub>[1], expectState: string, expectPlan: string, label: string) => {
    kit.play.sub("tok-pro", { obfuscatedAccountId: SID, acknowledged: true, ...google });
    const res = await push(kit, sub(type));
    assertEquals([res.status, (await res.json()).status], [200, "applied"], label);
    assertEquals([await stateOf(kit, "tok-pro"), planOf(kit)], [expectState, expectPlan], label);
  };
  await step(2, { expiryTime: days(60) }, "active", "pro", "RENEWED");
  await step(6, { state: "SUBSCRIPTION_STATE_IN_GRACE_PERIOD", expiryTime: days(-1) }, "grace", "pro", "IN_GRACE_PERIOD keeps access");
  assert(kit.store.userPlan.get(SID)!.until!.getTime() > NOW.getTime() + 6 * DAY, "for a bounded grace");
  await step(5, { state: "SUBSCRIPTION_STATE_ON_HOLD", expiryTime: days(-1) }, "on_hold", "free", "ON_HOLD ends access");
  await step(1, { expiryTime: days(30) }, "active", "pro", "RECOVERED");
  await step(
    3,
    { state: "SUBSCRIPTION_STATE_CANCELED", expiryTime: days(30) },
    "cancelled",
    "pro",
    "CANCELED keeps access until the period ends",
  );
  await step(7, { expiryTime: days(30) }, "active", "pro", "RESTARTED");
  await step(10, { state: "SUBSCRIPTION_STATE_PAUSED", expiryTime: days(-1) }, "on_hold", "free", "PAUSED");
  await step(4, { expiryTime: days(30) }, "active", "pro", "PURCHASED (again)");
  await step(13, { state: "SUBSCRIPTION_STATE_EXPIRED", expiryTime: days(-1) }, "expired", "free", "EXPIRED");
});

Deno.test("rtdn: REVOKED ends access for good even though Google then reports a plain expiry", async () => {
  const { kit } = await withPro();
  kit.play.sub("tok-pro", { obfuscatedAccountId: SID, state: "SUBSCRIPTION_STATE_EXPIRED", expiryTime: days(-1) });
  assertEquals((await (await push(kit, sub(12))).json()).status, "applied");
  assertEquals([await stateOf(kit, "tok-pro"), planOf(kit)], ["revoked", "free"]);
  // a late "renewed" cannot bring a revoked purchase back
  kit.play.sub("tok-pro", { obfuscatedAccountId: SID, expiryTime: days(30) });
  await push(kit, sub(2));
  assertEquals([await stateOf(kit, "tok-pro"), planOf(kit)], ["revoked", "free"]);
});

Deno.test("rtdn: a voided (refunded) subscription and a voided pack end the entitlement", async () => {
  const { kit, session } = await withPro();
  kit.play.product("tok-pack", { obfuscatedAccountId: SID });
  await (await call(kit, session, [{ productId: "slm_pack", purchaseToken: "tok-pack" }])).text();

  const a = await push(kit, {
    voidedPurchaseNotification: { purchaseToken: "tok-pro", orderId: "GPA.SUB-1", productType: 1, refundType: 1 },
  });
  assertEquals((await a.json()).status, "applied");
  assertEquals([await stateOf(kit, "tok-pro"), planOf(kit)], ["refunded", "free"]);

  const b = await push(kit, {
    voidedPurchaseNotification: { purchaseToken: "tok-pack", orderId: "GPA.PACK-1", productType: 2, refundType: 1 },
  });
  assertEquals((await b.json()).status, "applied");
  assertEquals(await stateOf(kit, "tok-pack"), "refunded");
  assertEquals((await kit.store.entitlementInputs(SID))!.packs, []);
});

Deno.test("rtdn: one-time product purchased and cancelled", async () => {
  const { kit } = await arrange();
  kit.play.product("tok-pack", { obfuscatedAccountId: SID });
  assertEquals((await (await push(kit, product(1))).json()).status, "applied");
  assertEquals(await stateOf(kit, "tok-pack"), "active");
  assertEquals(kit.play.acked, ["product:slm_pack:tok-pack"]);
  kit.play.product("tok-pack", { obfuscatedAccountId: SID, state: "CANCELED", acknowledged: true });
  assertEquals((await (await push(kit, product(2))).json()).status, "applied");
  assertEquals(await stateOf(kit, "tok-pack"), "revoked");
});

Deno.test("rtdn: a purchase the phone never reported (pending, then completed) is created from the notification", async () => {
  const { kit } = await arrange();
  kit.play.sub("tok-late", { obfuscatedAccountId: SID });
  assertEquals((await (await push(kit, sub(4, "tok-late"))).json()).status, "applied");
  assertEquals([await stateOf(kit, "tok-late"), planOf(kit)], ["active", "pro"]);
  assertEquals(kit.play.acked, ["sub:pro_monthly:tok-late"]);
});

Deno.test("rtdn: a purchase for a user who has not signed in, another app's message, a test message and rubbish are all 200 no-ops", async () => {
  const { kit } = await arrange();
  kit.play.sub("tok-ghost", { obfuscatedAccountId: "sid-never-signed-in" });
  assertEquals((await (await push(kit, sub(4, "tok-ghost"))).json()).status, "no_user");
  assertEquals(kit.store.purchases.size, 0);

  assertEquals((await (await push(kit, { testNotification: { version: "1.0" } })).json()).status, "test");
  const other = await push(kit, { packageName: "someone.else", ...sub(4) });
  assertEquals((await other.json()).status, "ignored");
  kit.play.subs.clear();
  assertEquals((await (await push(kit, sub(4, "unknown-token"))).json()).status, "ignored");
  const junk = await guarded(() => rtdn(post({ message: { data: "!!!", messageId: "m-junk" } }, { authorization: "Bearer t" }), kit.deps));
  assertEquals([junk.status, (await junk.json()).status], [200, "ignored"]);
  assertEquals((await push(kit, {}, "m-empty")).status, 200);
});

Deno.test("rtdn: a purchase made on another account is not ours to change", async () => {
  const { kit } = await withPro();
  kit.play.sub("tok-pro", { obfuscatedAccountId: "a-different-sid", state: "SUBSCRIPTION_STATE_EXPIRED", expiryTime: days(-1) });
  assertEquals((await (await push(kit, sub(13))).json()).status, "ignored");
  assertEquals(planOf(kit), "pro");
});

Deno.test("rtdn: a replayed notification is a no-op, a repeat with a new id converges to the same state", async () => {
  const { kit } = await withPro();
  kit.play.sub("tok-pro", { obfuscatedAccountId: SID, state: "SUBSCRIPTION_STATE_ON_HOLD", expiryTime: days(-1), acknowledged: true });
  assertEquals((await (await push(kit, sub(5), "msg-1")).json()).status, "applied");
  const before = kit.play.fetches;

  kit.play.sub("tok-pro", { obfuscatedAccountId: SID, expiryTime: days(30), acknowledged: true }); // Google moved on
  const replay = await push(kit, sub(5), "msg-1");
  assertEquals((await replay.json()).status, "duplicate");
  assertEquals(kit.play.fetches, before, "not even looked at");
  assertEquals(planOf(kit), "free", "state unchanged by the replay");

  // an old notification re-sent under a new id reads Google's CURRENT state, so it cannot go backwards
  assertEquals((await (await push(kit, sub(5), "msg-2")).json()).status, "applied");
  assertEquals([await stateOf(kit, "tok-pro"), planOf(kit)], ["active", "pro"]);
});

Deno.test("rtdn: when Google or the database fails the answer is 5xx and the message is not marked, so Pub/Sub retries", async () => {
  const { kit } = await withPro();
  kit.play.failFetch = true;
  const res = await push(kit, sub(2), "msg-retry");
  assertEquals(res.status, 500);
  assertFalse(kit.store.rtdn.has("msg-retry"));
  kit.play.failFetch = false;
  assertEquals((await (await push(kit, sub(2), "msg-retry")).json()).status, "applied");
  assert(kit.store.rtdn.has("msg-retry"));
});

Deno.test("rtdn: the push must come from Pub/Sub", async () => {
  const { kit } = await arrange();
  kit.pushOk.current = false;
  assertEquals((await push(kit, sub(4))).status, 401);
  assertEquals((await guarded(() => rtdn(post({}), kit.deps))).status, 401, "no token at all");
  assertEquals(kit.store.rtdn.size, 0);
});

Deno.test("Pub/Sub push token: right service account and audience pass; wrong email, unverified email, wrong audience fail", async () => {
  const kit = await makeKit();
  const AUD = "https://fn/billing-rtdn";
  const EMAIL = "push@project.iam.gserviceaccount.com";
  const verifier = pubsubPushVerifier(AUD, EMAIL, { fetchFn: kit.google.fetchFn, now: () => NOW });
  const token = (over: Record<string, unknown>) => kit.google.sign(idClaims({ aud: AUD, email: EMAIL, email_verified: true, ...over }));
  await verifier(await token({}));
  for (
    const bad of [{ email: "attacker@example.com" }, { email_verified: false }, { aud: "https://evil" }, {
      exp: Math.floor(NOW.getTime() / 1000) - 3600,
    }]
  ) {
    const e = await verifier(await token(bad)).then(() => null, (x) => x);
    assertEquals(e?.code, "Unauthorized", JSON.stringify(bad));
  }
});

// ------------------------------------------------------------------ refund-pack
async function withPack() {
  const { kit, session } = await arrange();
  kit.play.product("tok-pack", { obfuscatedAccountId: SID });
  await (await call(kit, session, [{ productId: "slm_pack", purchaseToken: "tok-pack" }])).text();
  return { kit, session };
}

function askRefund(kit: Kit, session: string, over: Record<string, unknown> = {}) {
  return guarded(() =>
    refund(
      post({ reason: "model_failed", integrityToken: "tok:" + b64url(new Uint8Array()), ...over }, auth(session)),
      kit.deps,
    )
  );
}

Deno.test("refund-pack: refunds and revokes through Google once, and the new entitlement has no pack", async () => {
  const { kit, session } = await withPack();
  const binding = await bindingOf(`refund-pack:${SID}`);
  kit.integrityReply.current = () => ({ nonce: binding });
  const res = await askRefund(kit, session);
  assertEquals(res.status, 200);
  const out = await res.json();
  assertEquals(out.refunded, true);
  assertEquals(kit.play.refunded, ["GPA.PACK-1"]);
  assertEquals(await stateOf(kit, "tok-pack"), "refunded");
  assertEquals(payloadOf(out.entitlement).packs, []);
  assert(verifyEnvelopeLikeAndroid(out.entitlement, kit.entPublicDer));
});

Deno.test("refund-pack: refund twice is refused, even for a pack bought again, and Google is not asked again", async () => {
  const { kit, session } = await withPack();
  const binding = await bindingOf(`refund-pack:${SID}`);
  kit.integrityReply.current = () => ({ nonce: binding });
  assertEquals((await askRefund(kit, session)).status, 200);

  assertEquals((await askRefund(kit, session)).status, 404, "nothing left to refund");

  kit.play.product("tok-pack-2", { obfuscatedAccountId: SID, orderId: "GPA.PACK-2" });
  await (await call(kit, session, [{ productId: "slm_pack", purchaseToken: "tok-pack-2" }])).text();
  const second = await askRefund(kit, session);
  assertEquals([second.status, (await second.json()).error.code], [409, "AlreadyRefunded"]);
  assertEquals(kit.play.refunded, ["GPA.PACK-1"]);
  assertEquals(await stateOf(kit, "tok-pack-2"), "active", "the second pack is left alone");
});

Deno.test("refund-pack: if Google refuses, the one refund is given back so the user can try again", async () => {
  const { kit, session } = await withPack();
  const binding = await bindingOf(`refund-pack:${SID}`);
  kit.integrityReply.current = () => ({ nonce: binding });
  kit.play.failRefund = true;
  assertEquals((await askRefund(kit, session)).status, 500);
  assertEquals(await stateOf(kit, "tok-pack"), "active");
  kit.play.failRefund = false;
  assertEquals((await askRefund(kit, session)).status, 200);
  assertEquals(kit.play.refunded, ["GPA.PACK-1"]);
});

Deno.test("refund-pack: needs the model-failed reason, a genuine device, a session and a pack", async () => {
  const { kit, session } = await withPack();
  assertEquals((await askRefund(kit, session, { reason: "changed_my_mind" })).status, 400);
  kit.integrityReply.current = () => ({ device: [] });
  assertEquals((await askRefund(kit, session)).status, 403);
  assertEquals((await guarded(() => refund(post({ reason: "model_failed", integrityToken: "x" }), kit.deps))).status, 401);
  assertEquals(kit.play.refunded, []);

  const other = await sessionFor(kit, "sid-no-pack");
  const binding = await bindingOf("refund-pack:sid-no-pack");
  kit.integrityReply.current = () => ({ nonce: binding });
  assertEquals((await askRefund(kit, other)).status, 404);
});

Deno.test("verify: a one-time pack Google reports as cancelled gives nothing, a pending one waits", async () => {
  const { kit, session } = await arrange();
  kit.play.product("tok-cancelled", { obfuscatedAccountId: SID, state: "CANCELED" });
  kit.play.product("tok-waiting", { obfuscatedAccountId: SID, state: "PENDING" });
  const out = await (await call(kit, session, [
    { productId: "slm_pack", purchaseToken: "tok-cancelled" },
    { productId: "slm_pack", purchaseToken: "tok-waiting" },
  ])).json();
  assertEquals(out.results.map((r: { status: string; state?: string }) => [r.status, r.state ?? null]), [["ok", "revoked"], [
    "pending",
    null,
  ]]);
  assertEquals(payloadOf(out.entitlement).packs, []);
  assertEquals(kit.play.acked, []);
});
