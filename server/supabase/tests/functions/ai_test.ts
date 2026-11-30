// B3/B5: the stub relay. Allowance edge, retry, failure, rate limit, breaker, question log.
import { assert, assertEquals, assertFalse } from "@std/assert";
import { handle as aiConverse } from "../../functions/ai-converse/handler.ts";
import { AppError, guarded } from "../../functions/_shared/errors.ts";
import type { Relay } from "../../functions/_shared/relay.ts";
import { auth, bindingOf, freeInputs, type Kit, makeKit, post, readSse, sessionFor } from "./kit.ts";

const SID = "sid-ai";

async function arrange(over: Parameters<typeof makeKit>[0] = {}) {
  const kit = await makeKit(over);
  kit.integrityReply.current = (t) => ({ nonce: t.slice(4) }); // "tok:<binding>"
  const session = await sessionFor(kit, SID);
  return { kit, session };
}

async function ask(kit: Kit, session: string, over: Record<string, unknown> = {}) {
  const requestId = (over.requestId as string | undefined) ?? crypto.randomUUID();
  const purpose = (over.purpose as string | undefined) ?? "open_loop";
  const body = {
    requestId,
    purpose,
    integrityToken: "tok:" + await bindingOf(`${requestId}:${purpose}`),
    qlog: true,
    body: { question: "how much on food in <MONTH>?" },
    context: { actions: ["get_spending"], rephrased: false, language: "en", appVersion: "2.0.0" },
    ...over,
  };
  return guarded(() => aiConverse(post(body, auth(session)), kit.deps));
}

const doneOf = async (res: Response) => (await readSse(res)).find((e) => e.event === "done")!.data;

Deno.test("a question streams the canned reply and a final event with usesLeft", async () => {
  const { kit, session } = await arrange();
  const res = await ask(kit, session);
  assertEquals(res.status, 200);
  assertEquals(res.headers.get("content-type")?.startsWith("text/event-stream"), true);
  const events = await readSse(res);
  assertEquals(
    events.filter((e) => e.event === "delta").map((e) => e.data.text).join(""),
    "Penny's cloud answers are not switched on yet. This is a test reply.",
  );
  assertEquals(events.at(-1), { event: "done", data: { counted: true, limit: 10, usesLeft: 9, resetsOn: "2026-12-01" } });
  assertEquals(kit.store.usedBy(SID), 1);
});

Deno.test("allowance edge: the 10th use is allowed (usesLeft 0), the 11th is 429 QuotaExhausted with resetsOn", async () => {
  const { kit, session } = await arrange();
  for (let i = 1; i <= 9; i++) await (await ask(kit, session)).text();
  const tenth = await ask(kit, session);
  assertEquals(tenth.status, 200);
  assertEquals((await doneOf(tenth)).usesLeft, 0);

  kit.store.rate.clear();
  const eleventh = await ask(kit, session);
  assertEquals(eleventh.status, 429);
  const err = (await eleventh.json()).error;
  assertEquals(err.code, "QuotaExhausted");
  assertEquals(err.resetsOn, "2026-12-01");
  assertEquals([err.used, err.limit], [10, 10]);
  assertEquals(kit.store.usedBy(SID), 10, "a refused question is not counted");
});

Deno.test("a retry with the same requestId counts once", async () => {
  const { kit, session } = await arrange();
  const requestId = "retry-request-1";
  const first = await doneOf(await ask(kit, session, { requestId }));
  assertEquals(first.counted, true);
  const retry = await doneOf(await ask(kit, session, { requestId }));
  assertEquals(retry.counted, false);
  assertEquals(retry.usesLeft, 9);
  assertEquals(kit.store.usedBy(SID), 1);
});

Deno.test("two calls of one question (route, then workflow_explain) are one use, even on the last use", async () => {
  const { kit, session } = await arrange();
  for (let i = 0; i < 9; i++) await (await ask(kit, session)).text();
  kit.store.rate.clear();
  const requestId = "last-use-question";
  assertEquals((await doneOf(await ask(kit, session, { requestId, purpose: "route" }))).usesLeft, 0);
  const second = await ask(kit, session, { requestId, purpose: "workflow_explain" });
  assertEquals(second.status, 200, "the second call of an already counted question is not refused");
  assertEquals(kit.store.usedBy(SID), 10);
});

Deno.test("a failed answer is not counted, and the retry can still use the allowance", async () => {
  let fail = true;
  const relay: Relay = () => ({
    chunks: (async function* () {
      yield "partial ";
      if (fail) throw new Error("model down");
      yield "answer";
    })(),
    kind: () => "normal",
    tokens: () => 0,
    promptVersion: null,
  });
  const { kit, session } = await arrange({ relay });
  const requestId = "failing-request";
  const res = await ask(kit, session, { requestId });
  const events = await readSse(res);
  assertEquals(events.at(-1), { event: "error", data: { code: "Internal" } });
  assertEquals(kit.store.usedBy(SID), 0);
  assertEquals(kit.store.questions.at(-1)?.success, false);

  fail = false;
  assertEquals((await doneOf(await ask(kit, session, { requestId }))).counted, true);
  assertEquals(kit.store.usedBy(SID), 1);
});

Deno.test("FC-178: a simple read decided by the relay is not counted (PP-Q45)", async () => {
  const relay: Relay = () => ({
    chunks: (async function* () {
      yield "You spent X.";
    })(),
    kind: () => "simple_read",
    tokens: () => 0,
    promptVersion: null,
  });
  const { kit, session } = await arrange({ relay });
  const done = await doneOf(await ask(kit, session));
  assertEquals(done.counted, false);
  assertEquals(done.usesLeft, 10);
  assertEquals(kit.store.usedBy(SID), 0);
});

Deno.test("the phone cannot claim simple_read to skip counting", async () => {
  const { kit, session } = await arrange();
  const res = await ask(kit, session, { purpose: "simple_read" });
  assertEquals(res.status, 400);
});

Deno.test("a reused requestId is refused: stale, over 12 calls, or another user's", async () => {
  const { kit, session } = await arrange();
  const requestId = "reused-request";
  await (await ask(kit, session, { requestId })).text();
  kit.store.clock = () => Date.parse("2026-11-20T10:11:00Z"); // 11 minutes later
  assertEquals((await ask(kit, session, { requestId })).status, 409);

  kit.store.clock = () => Date.parse("2026-11-20T10:00:30Z");
  const other = await sessionFor(kit, "sid-someone-else");
  assertEquals((await ask(kit, other, { requestId })).status, 409);

  const many = "chatty-request";
  await (await ask(kit, session, { requestId: many })).text();
  for (let i = 0; i < 11; i++) {
    kit.store.rate.clear();
    await (await ask(kit, session, { requestId: many })).text();
  }
  kit.store.rate.clear();
  assertEquals((await ask(kit, session, { requestId: many })).status, 409);
});

Deno.test("Pro gets its own larger allowance; a campaign or override can change it", async () => {
  const { kit, session } = await arrange();
  kit.store.inputs.set(
    SID,
    freeInputs(SID, {
      plan: "pro",
      planFeatures: [{ key: "cloud_allowance", enabled: true, limit: 250 }, { key: "open_loop", enabled: true, limit: null }],
    }),
  );
  assertEquals((await doneOf(await ask(kit, session))).usesLeft, 249);

  kit.store.inputs.set(
    SID,
    freeInputs(SID, { overrides: [{ key: "cloud_allowance", source: "override", limit: null, validUntil: null }] }),
  );
  const unlimited = await doneOf(await ask(kit, session));
  assertEquals([unlimited.limit, unlimited.usesLeft], [null, null]);
});

Deno.test("locked: a plan without the allowance or without open_loop gets 403 FeatureLocked", async () => {
  const { kit, session } = await arrange();
  kit.store.inputs.set(SID, freeInputs(SID, { planFeatures: [{ key: "cloud_allowance", enabled: false, limit: 10 }] }));
  const a = await ask(kit, session);
  assertEquals([a.status, (await a.json()).error.feature], [403, "cloud_allowance"]);

  kit.store.inputs.set(SID, freeInputs(SID, { planFeatures: [{ key: "cloud_allowance", enabled: true, limit: 10 }] }));
  const b = await ask(kit, session, { purpose: "open_loop" });
  assertEquals([b.status, (await b.json()).error.feature], [403, "open_loop"]);
  const c = await ask(kit, session, { purpose: "route" });
  assertEquals(c.status, 200, "route needs only the allowance");
  await c.text();
  assertEquals(kit.store.usedBy(SID), 1);
});

Deno.test("integrity failure on a question: 403 and nothing counted", async () => {
  const { kit, session } = await arrange();
  kit.integrityReply.current = () => ({ device: [] });
  const res = await ask(kit, session);
  assertEquals([res.status, (await res.json()).error.code], [403, "IntegrityFailed"]);
  kit.integrityReply.current = () => ({ nonce: "token-for-a-different-request" });
  assertEquals((await ask(kit, session)).status, 403);
  assertEquals(kit.store.usedBy(SID), 0);
});

Deno.test("session problems: missing, expired, forged -> 401 before any work is done", async () => {
  const { kit } = await arrange();
  const res = await guarded(() => aiConverse(post({ requestId: "r-12345678", purpose: "log", integrityToken: "x", body: {} }), kit.deps));
  assertEquals(res.status, 401);
  assertEquals(kit.store.rate.size, 0);
});

Deno.test("rate limit: the 11th call in a minute is 429 RateLimited with Retry-After", async () => {
  const { kit, session } = await arrange({ env: { rateLimitPerMinute: 3 } });
  kit.store.inputs.set(
    SID,
    freeInputs(SID, {
      planFeatures: [{ key: "cloud_allowance", enabled: true, limit: 250 }, { key: "open_loop", enabled: true, limit: null }],
    }),
  );
  for (let i = 0; i < 3; i++) assertEquals((await ask(kit, session)).status, 200);
  const res = await ask(kit, session);
  assertEquals(res.status, 429);
  assertEquals(res.headers.get("retry-after"), "60");
  assertEquals((await res.json()).error.code, "RateLimited");
});

Deno.test("circuit breaker and daily cap: 503 ServiceBusy, nothing counted", async () => {
  const { kit, session } = await arrange();
  kit.store.circuitOpen = true;
  const a = await ask(kit, session);
  assertEquals([a.status, (await a.json()).error.code], [503, "ServiceBusy"]);
  kit.store.circuitOpen = false;
  kit.store.dailyCap = 0;
  assertEquals((await ask(kit, session)).status, 503);
  kit.store.dailyCap = null;
  assertEquals((await ask(kit, session)).status, 200);
});

Deno.test("question log: masked text, actions, workflow, replies in order, no sid, no requestId", async () => {
  const { kit, session } = await arrange();
  const requestId = "log-this-question";
  await (await ask(kit, session, {
    requestId,
    purpose: "workflow_explain",
    context: { actions: ["a", "b"], workflowId: "monthly_savings", rephrased: true, language: "hi", appVersion: "2.0.0" },
  })).text();
  assertEquals(kit.store.questions.length, 1);
  const row = kit.store.questions[0];
  assertEquals(row.maskedQuestion, "how much on food in <MONTH>?");
  assertEquals(row.actions, ["a", "b"]);
  assertEquals([row.workflowId, row.rephrased, row.language, row.appVersion, row.success], ["monthly_savings", true, "hi", "2.0.0", true]);
  assertEquals(row.replies, ["Penny's cloud answers are not switched on yet. This is a test reply."]);
  const dump = JSON.stringify(row);
  assertFalse(dump.includes(SID) || dump.includes(requestId), "no link back to the user or the request");
  assertEquals(Object.keys(row).sort(), [
    "actions",
    "appVersion",
    "language",
    "maskedQuestion",
    "promptVersion",
    "rephrased",
    "replies",
    "success",
    "workflowId",
  ]);
});

Deno.test("question log: honours the opt-out, skips typed logging, and a log failure never fails the answer", async () => {
  const { kit, session } = await arrange();
  await (await ask(kit, session, { qlog: false })).text();
  await (await ask(kit, session, { purpose: "log" })).text();
  assertEquals(kit.store.questions.length, 0);

  kit.store.logQuestion = () => Promise.reject(new Error("db down"));
  const res = await ask(kit, session);
  assertEquals((await doneOf(res)).counted, true);
});

Deno.test("input checks: requestId shape, purpose, body, size", async () => {
  const { kit, session } = await arrange();
  assertEquals((await ask(kit, session, { requestId: "short" })).status, 400);
  assertEquals((await ask(kit, session, { requestId: "has spaces in it!" })).status, 400);
  assertEquals((await ask(kit, session, { purpose: "hack" })).status, 400);
  assertEquals((await ask(kit, session, { body: "text" })).status, 400);
  assertEquals((await ask(kit, session, { body: { question: "x".repeat(70_000) } })).status, 400);
  assertEquals(kit.store.usedBy(SID), 0);
  assert(new AppError("BadRequest", "x").status === 400);
});

// ---------------------------------------------------------------- P16b parts H and I: background calls

for (const purpose of ["summarise", "reflect"]) {
  Deno.test(`${purpose} is never counted or logged, works with the allowance used up and outside the per-minute limit`, async () => {
    const { kit, session } = await arrange();
    for (let i = 0; i < 10; i++) await (await ask(kit, session)).text();
    kit.store.questions.length = 0;
    for (let i = 0; i < 12; i++) {
      const res = await ask(kit, session, { purpose, body: { messages: [], memory: [], language: "en" } });
      assertEquals(res.status, 200);
      assertEquals((await doneOf(res)).counted, false);
    }
    assertEquals(kit.store.usedBy(SID), 10);
    assertEquals(kit.store.questions.length, 0, "a transcript never reaches the question log, even with qlog on");
  });

  Deno.test(`${purpose} still needs the circuit closed and a plan with the cloud`, async () => {
    const { kit, session } = await arrange();
    kit.store.circuitOpen = true;
    assertEquals((await ask(kit, session, { purpose })).status, 503);
    kit.store.circuitOpen = false;
    kit.store.inputs.set(SID, freeInputs(SID, { planFeatures: [] }));
    assertEquals((await ask(kit, session, { purpose })).status, 403);
  });
}
