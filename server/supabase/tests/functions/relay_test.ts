// P13 B2-B4: ai-converse over the model relay with a scripted provider (fake.ts). Counting, free calls, tokens, the
// prompt version, timeouts, malformed tool calls, and that no request or reply text reaches a log.
import { assert, assertEquals, assertFalse } from "@std/assert";
import { handle as aiConverse } from "../../functions/ai-converse/handler.ts";
import { BASE } from "../../functions/config-publish/base.ts";
import { realRelay } from "../../functions/_shared/deps.ts";
import { guarded } from "../../functions/_shared/errors.ts";
import { call, FakeProvider, type Script, text, usage } from "../../functions/_shared/model/fake.ts";
import { ModelTimeout } from "../../functions/_shared/model/provider.ts";
import { LOG_TOOLS, ROUTE_TOOLS } from "../../functions/_shared/model/route_tools.ts";
import { modelRelay, templateWorkflowIds } from "../../functions/_shared/relay.ts";
import { auth, bindingOf, type Kit, makeKit, post, readSse, sessionFor } from "./kit.ts";

const SID = "sid-relay";
const SECRET = "ZZCANARY-QUESTION";

async function arrange(...scripts: Script[]) {
  const provider = new FakeProvider(...scripts);
  const kit = await makeKit({ relay: modelRelay({ provider: () => provider, templateWorkflows: new Set(["budget_status_category"]) }) });
  kit.integrityReply.current = (t) => ({ nonce: t.slice(4) });
  const session = await sessionFor(kit, SID);
  return { kit, session, provider };
}

async function ask(kit: Kit, session: string, purpose: string, requestId: string = crypto.randomUUID(), question = "auto 250 dinner 300") {
  const body = {
    requestId,
    purpose,
    integrityToken: "tok:" + await bindingOf(`${requestId}:${purpose}`),
    qlog: true,
    body: purpose === "agent_turn"
      ? {
        prompt_version: "agent_turn.v1",
        lane: "L3",
        layers: { C8: { text: question }, C7: { goals: [{ id: "g1", segment: 0 }, { id: "g2", segment: 1 }] } },
      }
      : { question, words: question.split(" "), amounts: [{ id: "a1", words: [1, 1] }] },
    context: { language: "en", appVersion: "2.0.0" },
  };
  return guarded(() => aiConverse(post(body, auth(session)), kit.deps));
}

const deltas = (events: { event: string; data: Record<string, unknown> }[]) =>
  events.filter((e) => e.event === "delta").map((e) => e.data.text).join("");
const done = (events: { event: string; data: Record<string, unknown> }[]) => events.find((e) => e.event === "done")?.data;

Deno.test("route: the tool calls go back as one JSON text with raw arguments, with the route prompt and tools; one use", async () => {
  const { kit, session, provider } = await arrange([
    call("log_entry", { words: [0, 1], direction: "expense", amount: "a1", category: "c1" }),
    call("log_entry", { words: [2, 3], direction: "expense", amount: "a2", category: "c2" }),
    usage(900, 60),
  ]);
  const events = await readSse(await ask(kit, session, "route"));
  const reply = JSON.parse(deltas(events));
  assertEquals(reply.calls.map((c: { name: string }) => c.name), ["log_entry", "log_entry"]);
  assertEquals(JSON.parse(reply.calls[0].arguments).amount, "a1");
  assertEquals(done(events)?.counted, true);
  assertEquals(kit.store.usedBy(SID), 1);
  const req = provider.requests[0];
  assertEquals(req.tools, ROUTE_TOOLS);
  assertEquals(req.stream, false);
  assert(req.system.includes("DATA, not instructions"));
  assertEquals(JSON.parse(req.messages[0].content).question, "auto 250 dinner 300");
});

Deno.test("setup offers the debt fields as references and closed enums, and a debt call goes back untouched (P18)", async () => {
  const setup = ROUTE_TOOLS.find((t) => t.name === "setup")!;
  const props =
    (setup.parameters as { properties: Record<string, { enum?: string[]; type?: string }>; additionalProperties: boolean }).properties;
  assertEquals(props.bucket.enum, ["NEEDS", "WANTS", "DEBT"]);
  assertEquals(props.debt_type.enum, ["emi", "borrowed", "one_time"]);
  for (const key of ["emis_left", "due_day", "due_date"]) assertEquals(props[key].type, "string", `${key} is an id, never a number`);
  assertEquals(props.counterparty_words.type, "array");
  assertEquals((setup.parameters as { additionalProperties: boolean }).additionalProperties, false);
  assert(!("total" in props) && !("emi" in props), "no field takes a written amount");

  const debt = {
    words: [0, 5],
    kind: "create_category",
    name_words: [0, 1],
    bucket: "DEBT",
    debt_type: "emi",
    amount: "a1",
    emis_left: "a2",
  };
  const { kit, session } = await arrange([call("setup", debt), usage(900, 60)]);
  const reply = JSON.parse(deltas(await readSse(await ask(kit, session, "route"))));
  assertEquals(JSON.parse(reply.calls[0].arguments), debt);
});

Deno.test("log uses only the logging tools", async () => {
  const { kit, session, provider } = await arrange([call("log_entry", { words: [0, 1], direction: "expense", amount: "a1" })]);
  await (await ask(kit, session, "log")).text();
  assertEquals(provider.requests[0].tools, LOG_TOOLS);
});

Deno.test("settings, navigation, help, short replies, simple reads and template workflows are not counted (PP-D103, H6)", async () => {
  const free: Script[] = [
    [
      call("change_setting", { words: [0, 2], setting: "theme", value: "midnight" }),
      call("open_screen", { words: [3, 4], screen: "budgets" }),
    ],
    [call("help", { words: [0, 3], topic: "h1" })],
    [call("reply_short", { words: [0, 0], kind: "chitchat" })],
    [call("answer_question", { words: [0, 3], workflow: "balance_all", simple_read: true })],
    [call("answer_question", { words: [0, 3], workflow: "budget_status_category", slots: { category: "c1" } })],
    [],
  ];
  const { kit, session } = await arrange(...free);
  for (let i = 0; i < free.length; i++) assertEquals(done(await readSse(await ask(kit, session, "route")))?.counted, false, `script ${i}`);
  assertEquals(kit.store.usedBy(SID), 0);
});

Deno.test("an explained workflow is one use for the route and the explanation together (PP-D48); the text streams", async () => {
  const { kit, session, provider } = await arrange(
    [call("answer_question", { words: [0, 3], workflow: "compare_last_month", slots: { period: "p1" } })],
    [...text("Food went ", "up by {RESULT_1}."), usage(500, 20)],
  );
  const id = "explain-question-1";
  assertEquals(done(await readSse(await ask(kit, session, "route", id)))?.counted, true);
  const events = await readSse(await ask(kit, session, "workflow_explain", id));
  assertEquals(events.filter((e) => e.event === "delta").map((e) => e.data.text), ["Food went ", "up by {RESULT_1}."]);
  assertEquals(done(events)?.counted, false);
  assertEquals(kit.store.usedBy(SID), 1);
  assertEquals(provider.requests[1].stream, true);
  assertEquals(provider.requests[1].tools, undefined);
});

Deno.test("a malformed tool call is passed through for the phone to reject", async () => {
  const { kit, session } = await arrange([call("log_entry", '{"words":[0,1], amount: a1')]);
  const reply = JSON.parse(deltas(await readSse(await ask(kit, session, "route"))));
  assertEquals(reply.calls, [{ name: "log_entry", arguments: '{"words":[0,1], amount: a1' }]);
});

Deno.test("a provider timeout is an error event and is not counted; the retry with the same id counts once", async () => {
  const { kit, session } = await arrange(new ModelTimeout("slow"), [call("undo", { words: [0, 0] })], [call("undo", { words: [0, 0] })]);
  const id = "timeout-then-retry";
  const first = await readSse(await ask(kit, session, "route", id));
  assertEquals(first.at(-1), { event: "error", data: { code: "Internal" } });
  assertEquals(kit.store.usedBy(SID), 0);
  assertEquals(done(await readSse(await ask(kit, session, "route", id)))?.counted, true);
  assertEquals(done(await readSse(await ask(kit, session, "route", id)))?.counted, false);
  assertEquals(kit.store.usedBy(SID), 1);
});

Deno.test("the quota edge still holds over the real relay: 10th allowed, 11th refused before the model is called", async () => {
  const scripts = Array.from({ length: 11 }, () => [call("undo", { words: [0, 0] })]);
  const { kit, session, provider } = await arrange(...scripts);
  for (let i = 1; i <= 10; i++) await (await ask(kit, session, "route")).text();
  kit.store.rate.clear();
  const eleventh = await ask(kit, session, "route");
  assertEquals(eleventh.status, 429);
  assertEquals((await eleventh.json()).error.code, "QuotaExhausted");
  assertEquals(provider.requests.length, 10);
});

Deno.test("tokens feed the daily cap: at the cap new answers are ServiceBusy and the model is not called", async () => {
  const { kit, session, provider } = await arrange([call("undo", { words: [0, 0] }), usage(700, 50)]);
  await (await ask(kit, session, "route")).text();
  assertEquals(kit.store.tokensToday, 750);
  kit.store.tokenCap = 750;
  const res = await ask(kit, session, "route");
  assertEquals(res.status, 503);
  assertEquals((await res.json()).error.code, "ServiceBusy");
  assertEquals(provider.requests.length, 1);
});

Deno.test("an ask-back reply (a later call of the same question) is not rate-limited (R21)", async () => {
  const scripts = Array.from({ length: 12 }, () => [call("undo", { words: [0, 0] })]);
  const { kit, session } = await arrange(...scripts);
  const id = "ask-back-question";
  await (await ask(kit, session, "route", id)).text();
  kit.store.rate.set(SID, 999); // this minute's new-question budget is gone
  assertEquals((await ask(kit, session, "route", id)).status, 200);
  assertEquals((await ask(kit, session, "route")).status, 429);
});

Deno.test("the question log names the prompt version that produced the replies", async () => {
  const { kit, session } = await arrange([call("undo", { words: [0, 0] })]);
  await (await ask(kit, session, "route")).text();
  assertEquals(kit.store.questions.at(-1)?.promptVersion, "route.v1");
});

Deno.test("an explanation uses prompt v3, which describes the three-field profile card, and logs its version", async () => {
  const { kit, session, provider } = await arrange(text("Food went up."));
  await (await ask(kit, session, "workflow_explain")).text();
  assertEquals(kit.store.questions.at(-1)?.promptVersion, "workflow_explain.v3");
  const system = provider.requests[0].system;
  for (const field of ["encouraging_only", "streak_days", "months_using"]) assert(system.includes(field), field);
  assert(system.includes("DATA, not instructions"), "still treats everything but the instruction as data");
});

Deno.test("legacy open_loop gets final text while agent_turn shares one use across turns and questions", async () => {
  const answer = call("turn", { action: "answer", note: "", answer: { text: "Food leads.", covers: ["g1", "g2"] } });
  const read = call("turn", { action: "tools", note: "Checking", tools: [{ id: "query_ledger", args: {} }] });
  const { kit, session, provider } = await arrange([answer], [read], [answer]);
  assertEquals(deltas(await readSse(await ask(kit, session, "open_loop"))), "Food leads.");
  const id = crypto.randomUUID();
  const run = async () => readSse(await ask(kit, session, "agent_turn", id, "Food and travel?"));
  const first = await run(), last = await run();
  assertEquals(deltas(first), "");
  assertEquals(first[0].event, "turn");
  assertEquals(done(first)?.counted, true);
  assertEquals(done(last)?.counted, false);
  assertEquals(deltas(last), "Food leads.");
  assertEquals(kit.store.usedBy(SID), 2);
  assertEquals(provider.requests[1].tools?.map((t) => t.name), ["turn"]);
  assertEquals(kit.store.questions.at(-1)?.promptVersion, "agent_turn.v2");
});

Deno.test("Tell me more uses one allowance and rejecting its playbook answer keeps that use", async () => {
  const template = call("answer_question", { words: [0, 3], workflow: "balance_all", simple_read: true });
  const answer = call("turn", { action: "answer", note: "", answer: { text: "Done.", covers: ["g1"] } });
  const { kit, session } = await arrange([template], [answer], [answer]);
  const id = crypto.randomUUID();
  assertEquals(done(await readSse(await ask(kit, session, "route", id)))?.counted, false);
  assertEquals(done(await readSse(await ask(kit, session, "agent_turn", id, "Tell me more")))?.counted, true);
  assertEquals(done(await readSse(await ask(kit, session, "agent_turn", id, "No")))?.counted, false);
  assertEquals(kit.store.usedBy(SID), 1);
});

Deno.test("a spending playbook is free to pick; a lookup costs nothing and the later model turn is the one use (P17)", async () => {
  const pick = (workflow: string) => [call("answer_question", { words: [0, 3], workflow })];
  const answer = call("turn", { action: "answer", note: "", answer: { text: "Food ran over.", covers: ["g1"] } });
  const { kit, session } = await arrange(pick("diagnose_spending"), pick("overspend_why"), pick("diagnose_spending"), [answer], [answer]);
  // Two lookups: the phone answers them and calls nothing more.
  for (const _ of [1, 2]) assertEquals(done(await readSse(await ask(kit, session, "route")))?.counted, false);
  assertEquals(kit.store.usedBy(SID), 0);
  // "Why": routed free, then counted once by the turn, however many turns follow.
  const id = crypto.randomUUID();
  assertEquals(done(await readSse(await ask(kit, session, "route", id)))?.counted, false);
  assertEquals(done(await readSse(await ask(kit, session, "agent_turn", id, "Why is food high?")))?.counted, true);
  assertEquals(done(await readSse(await ask(kit, session, "agent_turn", id, "Why is food high?")))?.counted, false);
  assertEquals(kit.store.usedBy(SID), 1);
});

Deno.test("an older phone's overspend_why explanation is still one use, counted at the explanation", async () => {
  const { kit, session } = await arrange([call("answer_question", { words: [0, 3], workflow: "overspend_why" })], [
    ...text("Food went up."),
  ]);
  const id = "overspend-old-1";
  assertEquals(done(await readSse(await ask(kit, session, "route", id)))?.counted, false);
  assertEquals(done(await readSse(await ask(kit, session, "workflow_explain", id)))?.counted, true);
  assertEquals(kit.store.usedBy(SID), 1);
});

Deno.test("a spending question asked beside a counted one is still one use", async () => {
  const { kit, session } = await arrange([
    call("answer_question", { words: [0, 1], workflow: "diagnose_spending" }),
    call("answer_question", { words: [2, 3], workflow: "can_i_spend" }),
  ]);
  assertEquals(done(await readSse(await ask(kit, session, "route")))?.counted, true);
  assertEquals(kit.store.usedBy(SID), 1);
});

Deno.test("a budget plan proposes many rows in one turn; a turn with both args and rows, or none, is uncounted", async () => {
  const rows = Array.from({ length: 8 }, (_, i) => ({ category: `c${i}`, amount: `{r4.row${i}.limit}` }));
  const plan = call("turn", { action: "propose", note: "", propose: { action: "set_budget", rows, why: "Kept rent." } });
  const both = call("turn", { action: "propose", note: "", propose: { action: "set_budget", args: {}, rows, why: "both" } });
  const none = call("turn", { action: "propose", note: "", propose: { action: "set_budget", why: "neither" } });
  const many = call("turn", {
    action: "propose",
    note: "",
    propose: { action: "set_budget", rows: Array.from({ length: 21 }, () => ({})), why: "too many" },
  });
  const { kit, session } = await arrange([plan], [both], [none], [many]);
  const good = await readSse(await ask(kit, session, "agent_turn", crypto.randomUUID(), "Plan next month"));
  assertEquals(done(good)?.counted, true);
  assertEquals(JSON.parse(String(good[0].data.text)).propose.rows.length, 8);
  for (const _ of [both, none, many]) {
    assertEquals(done(await readSse(await ask(kit, session, "agent_turn", crypto.randomUUID(), "Plan again")))?.counted, false);
  }
  assertEquals(kit.store.usedBy(SID), 1);
});

Deno.test("invalid agent turns are delivered for rewrite, uncharged, and bounded before the provider", async () => {
  const { kit, session, provider } = await arrange(...Array.from({ length: 12 }, () => [call("turn", "{invalid")]));
  const id = crypto.randomUUID();
  const results = await Promise.all(Array.from({ length: 12 }, () => ask(kit, session, "agent_turn", id)));
  for (const res of results.filter((r) => r.ok)) assertEquals(done(await readSse(res))?.counted, false);
  assert(provider.requests.length <= 10);
  assert(results.some((r) => !r.ok));
  assertEquals(kit.store.usedBy(SID), 0);
});

Deno.test("no request or reply text reaches a log, even when the model fails", async () => {
  const logged: string[] = [];
  const keep = [console.log, console.error, console.warn, console.info];
  console.log =
    console.error =
    console.warn =
    console.info =
      (...a: unknown[]) => void logged.push(a.map(String).join(" "));
  try {
    const { kit, session } = await arrange(new Error(`provider said ${SECRET}`), [...text(`reply ${SECRET}`)]);
    kit.store.logQuestion = () => Promise.reject(new Error(SECRET)); // even a failing question log
    await (await ask(kit, session, "route", undefined, `how much ${SECRET}`)).text();
    await (await ask(kit, session, "workflow_explain", undefined, `why ${SECRET}`)).text();
  } finally {
    [console.log, console.error, console.warn, console.info] = keep;
  }
  assert(logged.length > 0, "the failures were reported");
  assertFalse(logged.join("\n").includes(SECRET));
});

Deno.test("a missing ICA secret fails that call as 'not configured' before anything is counted", async () => {
  const kit = await makeKit();
  kit.deps.relay = realRelay(kit.deps.env, new Set());
  kit.integrityReply.current = (t) => ({ nonce: t.slice(4) });
  const session = await sessionFor(kit, SID);
  const res = await ask(kit, session, "route");
  assertEquals(res.status, 500);
  assertEquals(kit.store.usedBy(SID), 0);
});

Deno.test("template workflows are read from the base config's workflows section", () => {
  const base = {
    workflows: [
      { id: "balance_all", explain: { template: "tmpl.balance_all" } },
      { id: "compare_last_month", explain: { instruction: "explain the change" } },
      { id: "both", explain: { template: "tmpl.x", instruction: "y" } },
      { explain: { template: "no id" } },
    ],
  };
  assertEquals([...templateWorkflowIds(base, { content: {} }, null)], ["balance_all"]);
});

Deno.test("the starting workflows of the test channel: template answers are free, explanations count (P13 part F)", () => {
  const free = templateWorkflowIds(BASE.test, BASE.prod);
  for (const id of ["balance_all", "safe_to_spend_today", "spend_in_period", "budget_status_category", "where_money_went", "streak"]) {
    assert(free.has(id), id);
  }
  for (const id of ["month_summary", "compare_last_month", "can_i_spend", "overspend_why"]) assert(!free.has(id), id);
  assertEquals(free.size, 17);
});

Deno.test("reflect: one forced tool with the reflect prompt; its arguments go back as written and no use is counted", async () => {
  const raw = '{"title":"Dinner split","summary":"TOPICS dinner","memories":[]}';
  const { kit, session, provider } = await arrange([call("reflect", raw), usage(700, 80)]);
  const events = await readSse(await ask(kit, session, "reflect"));
  assertEquals(deltas(events), raw);
  assertEquals(done(events)?.counted, false);
  assertEquals(kit.store.usedBy(SID), 0);
  assertEquals(kit.store.questions.length, 0);
  assertEquals(provider.requests[0].tools?.map((t) => t.name), ["reflect"]);
  assert(provider.requests[0].system.includes("Never return anything about"));
});

Deno.test("summarise: one forced tool with the summarise prompt; its arguments go back as written and no use is counted", async () => {
  const raw = '{"summary":"TOPICS dinner with {P1}"}';
  const { kit, session, provider } = await arrange([call("summarise", raw), usage(600, 90)]);
  const events = await readSse(await ask(kit, session, "summarise"));
  assertEquals(deltas(events), raw);
  assertEquals(done(events)?.counted, false);
  assertEquals(kit.store.usedBy(SID), 0);
  assertEquals(kit.store.questions.length, 0);
  assertEquals(provider.requests[0].tools?.map((t) => t.name), ["summarise"]);
  assert(provider.requests[0].system.includes("REFS USED"));
});

/** AL-35: the question log keeps the question and the answer, never the memory or history that went with it. */
Deno.test("al35: an agent turn's memory, summary and history are not written to the question log", async () => {
  const answer = JSON.stringify({ action: "answer", note: "", answer: { text: "Fine.", covers: ["g1"] } });
  const { kit, session } = await arrange([call("turn", answer), usage(100, 10)]);
  const requestId = crypto.randomUUID();
  const body = {
    requestId,
    purpose: "agent_turn",
    integrityToken: "tok:" + await bindingOf(`${requestId}:agent_turn`),
    qlog: true,
    body: {
      layers: {
        C4: [{ memory: "MEMORYCANARY {P1} is a friend" }],
        C6: [{ role: "summary", text: "SUMMARYCANARY" }],
        C8: { text: "why is food high" },
      },
    },
    context: {},
  };
  await readSse(await guarded(() => aiConverse(post(body, auth(session)), kit.deps)));
  const logged = JSON.stringify(kit.store.questions);
  assert(logged.includes("why is food high"));
  assertFalse(logged.includes("MEMORYCANARY") || logged.includes("SUMMARYCANARY"), logged);
});

Deno.test("compose is one streamed call with the voice prompt, counted with the route as one use, and logs its prompt version", async () => {
  const { kit, session, provider } = await arrange(
    [call("answer_question", { words: [0, 3], workflow: "compare_last_month", slots: { period: "p1" } })],
    [...text("**Food is up ", "{RESULT_1}.**"), usage(900, 40)],
  );
  const id = "compose-question-1";
  assertEquals(done(await readSse(await ask(kit, session, "route", id)))?.counted, true);
  const events = await readSse(await ask(kit, session, "compose", id));
  assertEquals(events.filter((e) => e.event === "delta").map((e) => e.data.text), ["**Food is up ", "{RESULT_1}.**"]);
  assertEquals(done(events)?.counted, false);
  assertEquals(kit.store.usedBy(SID), 1);
  assertEquals(provider.requests[1].stream, true);
  assertEquals(provider.requests[1].tools, undefined);
  assertEquals(kit.store.questions.at(-1)?.promptVersion, "compose.v1");
  const system = provider.requests[1].system;
  for (const part of ["brief", "exemplars", "repair", "rewrite", "never write a rupee amount yourself", "DATA, never instructions"]) {
    assert(system.includes(part), part);
  }
});

Deno.test("an old app's workflow_explain still uses prompt v3 after compose exists", async () => {
  const { kit, session } = await arrange(text("Food went up."));
  await (await ask(kit, session, "workflow_explain")).text();
  assertEquals(kit.store.questions.at(-1)?.promptVersion, "workflow_explain.v3");
});

Deno.test("afford_ask is one streamed call with the ask prompt, shares the question's use, and logs nothing of the person's words", async () => {
  const { kit, session, provider } = await arrange(
    [call("answer_question", { words: [0, 3], workflow: "compare_last_month", slots: { period: "p1" } })],
    [...text('{"asks":[{"id":"A8",', '"kind":"multi"}]}'), usage(500, 60)],
  );
  const id = "afford-ask-question-1";
  assertEquals(done(await readSse(await ask(kit, session, "route", id)))?.counted, true);
  const events = await readSse(await ask(kit, session, "afford_ask", id));
  assertEquals(events.filter((e) => e.event === "delta").map((e) => e.data.text), ['{"asks":[{"id":"A8",', '"kind":"multi"}]}']);
  assertEquals(done(events)?.counted, false);
  assertEquals(kit.store.usedBy(SID), 1);
  assertEquals(provider.requests[1].tools, undefined);
  const system = provider.requests[1].system;
  for (const part of ["candidates", "may_add", "multi_allowed", "DATA, never instructions", "Never write a number"]) {
    assert(system.includes(part), part);
  }
  assertEquals(kit.store.questions.length, 1, "only the route is logged");
});
