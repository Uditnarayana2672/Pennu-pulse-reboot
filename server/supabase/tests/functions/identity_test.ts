// B1/B2/B5: sid, session token, Google ID token, Play Integrity, auth-exchange, refresh.
import { assert, assertEquals, assertMatch, assertNotEquals, assertRejects } from "@std/assert";
import { handle as authExchange } from "../../functions/auth-exchange/handler.ts";
import { handle as refresh } from "../../functions/refresh/handler.ts";
import { deriveSid } from "../../functions/_shared/sid.ts";
import { signSession, verifySession } from "../../functions/_shared/session.ts";
import { AppError, guarded } from "../../functions/_shared/errors.ts";
import { bindingOf, idClaims, type Kit, makeKit, NOW, post } from "./kit.ts";

const codeOf = async (p: Promise<unknown>): Promise<string> => {
  const e = await assertRejects(() => p, AppError);
  return (e as AppError).code;
};

/** Makes the fake Play Integrity echo whatever binding the token carries ("tok:<binding>"). */
const honestIntegrity = (kit: Kit) => (kit.integrityReply.current = (t) => ({ nonce: t.slice(4) }));

async function signInBody(kit: Kit, claims = idClaims()) {
  const idToken = await kit.google.sign(claims);
  return { idToken, integrityToken: "tok:" + await bindingOf(idToken) };
}

Deno.test("sid is a stable 64-character HMAC of the Google user number and differs per user and secret", async () => {
  const a = await deriveSid("secret", "1234567890");
  assertMatch(a, /^[0-9a-f]{64}$/);
  assertEquals(a, await deriveSid("secret", "1234567890"));
  assertNotEquals(a, await deriveSid("secret", "1234567891"));
  assertNotEquals(a, await deriveSid("other-secret", "1234567890"));
});

Deno.test("session token: good, expired, tampered, wrong secret, alg none", async () => {
  const { token } = await signSession("s", { sid: "x", plan: "free" }, NOW);
  assertEquals(await verifySession("s", token, new Date(NOW.getTime() + 14 * 60_000)), { sid: "x", plan: "free" });
  assertEquals(await codeOf(verifySession("s", token, new Date(NOW.getTime() + 15 * 60_000))), "Unauthorized");
  assertEquals(await codeOf(verifySession("other", token, NOW)), "Unauthorized");
  const [h, b, s] = token.split(".");
  const forged = btoa(JSON.stringify({ iss: "pennypulse-server", sid: "y", plan: "max", iat: 1, exp: 9999999999 })).replace(/=+$/, "");
  assertEquals(await codeOf(verifySession("s", `${h}.${forged}.${s}`, NOW)), "Unauthorized");
  const none = btoa(JSON.stringify({ alg: "none" })).replace(/=+$/, "");
  assertEquals(await codeOf(verifySession("s", `${none}.${b}.`, NOW)), "Unauthorized");
  assertEquals(await codeOf(verifySession("s", "garbage", NOW)), "Unauthorized");
});

Deno.test("auth-exchange: good sign-in returns sid, session and refresh; stores only the sid", async () => {
  const kit = await makeKit();
  honestIntegrity(kit);
  const res = await authExchange(post(await signInBody(kit)), kit.deps);
  assertEquals(res.status, 200);
  const out = await res.json();
  assertEquals(out.sid, await deriveSid(kit.deps.env.sidSecret, "1234567890"));
  assertEquals(out.plan, "free");
  assertEquals((await verifySession(kit.deps.env.sessionSecret, out.session.token, NOW)).sid, out.sid);
  assertEquals(kit.store.signIns, [{ sid: out.sid, version: 1 }]); // nothing but sid and version reach the database
  // the refresh token is stored hashed, never as given
  assert(!kit.store.refresh.has(out.refresh.token));
  assertEquals(kit.store.refresh.size, 1);
  assert(!JSON.stringify(out).includes("1234567890"), "the Google user number is not returned");
});

Deno.test("auth-exchange refuses: bad token, wrong audience, expired, other issuer, unknown key", async () => {
  const kit = await makeKit();
  honestIntegrity(kit);
  const call = async (b: unknown) => (await guarded(() => authExchange(post(b), kit.deps))).json();

  assertEquals((await call({ idToken: "not.a.jwt", integrityToken: "tok:x" })).error.code, "Unauthorized");
  assertEquals((await call(await signInBody(kit, idClaims({ aud: "someone-elses-app" })))).error.code, "Unauthorized");
  assertEquals((await call(await signInBody(kit, idClaims({ exp: Math.floor(NOW.getTime() / 1000) - 3600 })))).error.code, "Unauthorized");
  assertEquals((await call(await signInBody(kit, idClaims({ iss: "https://evil.example" })))).error.code, "Unauthorized");
  assertEquals((await call(await signInBody(kit, idClaims({ sub: "" })))).error.code, "Unauthorized");

  // signed by a key Google does not publish
  const attacker = (await crypto.subtle.generateKey(
    { name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" },
    true,
    ["sign"],
  )) as CryptoKeyPair;
  const forged = await kit.google.sign(idClaims(), { key: attacker.privateKey });
  assertEquals((await call({ idToken: forged, integrityToken: "tok:" + await bindingOf(forged) })).error.code, "Unauthorized");
  const unknownKid = await kit.google.sign(idClaims(), { kid: "nope" });
  assertEquals((await call({ idToken: unknownKid, integrityToken: "tok:" + await bindingOf(unknownKid) })).error.code, "Unauthorized");
  const hs = await kit.google.sign(idClaims(), { alg: "HS256" });
  assertEquals((await call({ idToken: hs, integrityToken: "tok:x" })).error.code, "Unauthorized");

  assertEquals(kit.store.signIns.length, 0, "no account is created by a refused token");
});

Deno.test("auth-exchange: Google's keys are cached, and refetched once when Google rotates them", async () => {
  const kit = await makeKit();
  honestIntegrity(kit);
  await authExchange(post(await signInBody(kit)), kit.deps);
  await authExchange(post(await signInBody(kit)), kit.deps);
  assertEquals(kit.google.fetched(), 1);
  await kit.google.rotate();
  const res = await authExchange(post(await signInBody(kit)), kit.deps);
  assertEquals(res.status, 200);
  assertEquals(kit.google.fetched(), 2);
});

Deno.test("auth-exchange: Play Integrity failures are refused and create nothing", async () => {
  const kit = await makeKit();
  const body = await signInBody(kit);
  const binding = await bindingOf(body.idToken);
  const call = async () => (await guarded(() => authExchange(post(body), kit.deps))).json();
  const cases: Record<string, () => void> = {
    "device fails": () => (kit.integrityReply.current = () => ({ nonce: binding, device: [] })),
    "token for another request": () => (kit.integrityReply.current = () => ({ nonce: "other-binding" })),
    "another app": () => (kit.integrityReply.current = () => ({ nonce: binding, packageName: "evil.app" })),
    "stale token": () => (kit.integrityReply.current = () => ({ nonce: binding, timestampMillis: NOW.getTime() - 10 * 60_000 })),
    "app not from Play": () => (kit.integrityReply.current = () => ({ nonce: binding, app: "UNRECOGNIZED_VERSION" })),
    "Google cannot decode it": () => (kit.integrityReply.current = () => ({ status: 400 })),
  };
  for (const [name, arrange] of Object.entries(cases)) {
    arrange();
    const out = await call();
    assertEquals(out.error?.code, "IntegrityFailed", name);
  }
  assertEquals(kit.store.signIns.length, 0);

  // a token bound with requestHash (standard request) is accepted too
  kit.integrityReply.current = () => ({ requestHash: binding });
  assertEquals((await guarded(() => authExchange(post(body), kit.deps))).status, 200);
});

/** Google may return the nonce padded or in the standard alphabet; the same bytes must be accepted, a different hash never. */
Deno.test("Play Integrity: the binding compares as bytes, not as spelling", async () => {
  const kit = await makeKit();
  const body = await signInBody(kit);
  const binding = await bindingOf(body.idToken);
  const spellings = [binding + "=", binding.replace(/-/g, "+").replace(/_/g, "/") + "="];
  for (const s of spellings) {
    kit.integrityReply.current = () => ({ nonce: s });
    assertEquals((await guarded(() => authExchange(post(body), kit.deps))).status, 200, s);
  }
  kit.integrityReply.current = () => ({ nonce: (binding[0] === "A" ? "B" : "A") + binding.slice(1) + "=" });
  assertEquals((await (await guarded(() => authExchange(post(body), kit.deps))).json()).error?.code, "IntegrityFailed");
});

Deno.test("Play Integrity: an unrecognised app is allowed only when the test project says so", async () => {
  const kit = await makeKit({ env: { requireRecognized: false } });
  const body = await signInBody(kit);
  const binding = await bindingOf(body.idToken);
  kit.integrityReply.current = () => ({ nonce: binding, app: "UNEVALUATED" });
  assertEquals((await authExchange(post(body), kit.deps)).status, 200);
});

Deno.test("auth-exchange: wrong method and bad body", async () => {
  const kit = await makeKit();
  const get = await guarded(() => authExchange(new Request("http://fn/"), kit.deps));
  assertEquals(get.status, 405);
  const bad = await guarded(() => authExchange(post({ idToken: 5 }), kit.deps));
  assertEquals(bad.status, 400);
  const notJson = await guarded(() => authExchange(new Request("http://fn/", { method: "POST", body: "{" }), kit.deps));
  assertEquals(notJson.status, 400);
});

Deno.test("refresh: rotates, the old token works once more only within the grace, then the sign-in is revoked", async () => {
  const kit = await makeKit();
  honestIntegrity(kit);
  const first = await (await authExchange(post(await signInBody(kit)), kit.deps)).json();

  const r1 = await (await refresh(post({ refreshToken: first.refresh.token }), kit.deps)).json();
  assertNotEquals(r1.refresh.token, first.refresh.token);
  assertEquals(r1.sid, first.sid);
  assertEquals((await verifySession(kit.deps.env.sessionSecret, r1.session.token, NOW)).sid, first.sid);

  // reply lost: the old token is accepted again within 30 seconds
  const again = await refresh(post({ refreshToken: first.refresh.token }), kit.deps);
  assertEquals(again.status, 200);

  // theft: the old token after the grace revokes everything from that sign-in
  kit.store.clock = () => NOW.getTime() + 60_000;
  const stolen = await guarded(() => refresh(post({ refreshToken: first.refresh.token }), kit.deps));
  assertEquals(stolen.status, 401);
  const afterTheft = await guarded(() => refresh(post({ refreshToken: r1.refresh.token }), kit.deps));
  assertEquals(afterTheft.status, 401, "the newest token of the family is dead too");
});

Deno.test("refresh: unknown, expired, and an account that was deleted", async () => {
  const kit = await makeKit();
  honestIntegrity(kit);
  assertEquals((await guarded(() => refresh(post({ refreshToken: "nope" }), kit.deps))).status, 401);

  const out = await (await authExchange(post(await signInBody(kit)), kit.deps)).json();
  kit.store.clock = () => NOW.getTime() + 61 * 86_400_000;
  assertEquals((await (await guarded(() => refresh(post({ refreshToken: out.refresh.token }), kit.deps))).json()).error.reason, "expired");

  kit.store.clock = () => NOW.getTime();
  await kit.store.deleteAccount(out.sid);
  assertEquals((await guarded(() => refresh(post({ refreshToken: out.refresh.token }), kit.deps))).status, 401);
});
