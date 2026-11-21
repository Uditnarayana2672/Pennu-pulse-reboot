// P13 B1: the ICA adapter (OpenAI-compatible chat completions) against a fake fetch. No network.
import { assert, assertEquals, assertRejects } from "@std/assert";
import { icaHaiku } from "../../functions/_shared/model/ica_haiku.ts";
import { type ModelEvent, ModelFailed, type ModelRequest, ModelTimeout } from "../../functions/_shared/model/provider.ts";

const REQ: ModelRequest = {
  system: "SYSTEM",
  messages: [{ role: "user", content: '{"words":[]}' }],
  tools: [{ name: "undo", description: "Undo", parameters: { type: "object" } }],
  stream: false,
  maxTokens: 100,
};

async function collect(it: AsyncIterable<ModelEvent>): Promise<ModelEvent[]> {
  const out: ModelEvent[] = [];
  for await (const e of it) out.push(e);
  return out;
}

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });

function sse(...frames: string[]): Response {
  const enc = new TextEncoder();
  return new Response(
    new ReadableStream({
      start(c) {
        for (const f of frames) c.enqueue(enc.encode(f));
        c.close();
      },
    }),
    { headers: { "content-type": "text/event-stream" } },
  );
}

function recorder(...replies: (Response | Error)[]) {
  const calls: { url: string; init: RequestInit }[] = [];
  const fetchFn = ((url: string, init: RequestInit) => {
    calls.push({ url, init });
    const r = replies.shift() ?? json({});
    return r instanceof Error ? Promise.reject(r) : Promise.resolve(r);
  }) as typeof fetch;
  return { calls, fetchFn };
}

const ica = (fetchFn: typeof fetch, timeoutMs?: number) =>
  icaHaiku({ endpoint: "https://ica.test/api/", apiKey: "k-1", model: "haiku-x", fetchFn, timeoutMs });

Deno.test("a whole reply: tool calls with their raw arguments, then usage; the request is OpenAI-shaped", async () => {
  const { calls, fetchFn } = recorder(json({
    choices: [{
      message: {
        role: "assistant",
        content: null,
        tool_calls: [{ type: "function", function: { name: "undo", arguments: '{"words":[0,0]}' } }],
      },
    }],
    usage: { prompt_tokens: 120, completion_tokens: 30, total_tokens: 150 },
  }));
  const events = await collect(ica(fetchFn).call(REQ));
  assertEquals(events, [
    { type: "tool_call", name: "undo", arguments: '{"words":[0,0]}' },
    { type: "usage", inputTokens: 120, outputTokens: 30 },
  ]);
  assertEquals(calls[0].url, "https://ica.test/api/chat-models/chat/completions");
  assertEquals((calls[0].init.headers as Record<string, string>).authorization, "Bearer k-1");
  const body = JSON.parse(calls[0].init.body as string);
  assertEquals(body.model, "haiku-x");
  assertEquals(body.messages[0], { role: "system", content: "SYSTEM" });
  assertEquals(body.messages[1].role, "user");
  assertEquals(body.tools[0], { type: "function", function: { name: "undo", description: "Undo", parameters: { type: "object" } } });
  assertEquals([body.stream, body.max_tokens], [false, 100]);
  assertEquals(body.thinking, { type: "disabled" });
  assertEquals(body.tool_choice, "required");
});

Deno.test("a streamed reply: text as it comes, tool calls joined by index across frames, usage at the end", async () => {
  const { fetchFn } = recorder(sse(
    'data: {"choices":[{"delta":{"content":"Food is "}}]}\n\n',
    'data: {"choices":[{"delta":{"content":"up"}}]}\n\ndata: {"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"name":"he',
    'lp","arguments":"{\\"top"}}]}}]}\n\n',
    'data: {"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"arguments":"ic\\":\\"h1\\"}"}}]}}]}\n\n',
    'data: {"choices":[],"usage":{"prompt_tokens":10,"completion_tokens":5}}\n\ndata: [DONE]\n\n',
  ));
  const events = await collect(ica(fetchFn).call({ ...REQ, stream: true }));
  assertEquals(events, [
    { type: "text", text: "Food is " },
    { type: "text", text: "up" },
    { type: "tool_call", name: "help", arguments: '{"topic":"h1"}' },
    { type: "usage", inputTokens: 10, outputTokens: 5 },
  ]);
});

Deno.test("a gateway that ignores stream:true and answers whole is still read", async () => {
  const { fetchFn } = recorder(json({ choices: [{ message: { content: "Hello" } }] }));
  assertEquals(await collect(ica(fetchFn).call({ ...REQ, stream: true })), [{ type: "text", text: "Hello" }]);
});

Deno.test("one retry for a 503 or a network error; a 400 fails at once; two failures give up", async () => {
  const ok = () => json({ choices: [{ message: { content: "fine" } }] });
  const a = recorder(json({}, 503), ok());
  assertEquals(await collect(ica(a.fetchFn).call(REQ)), [{ type: "text", text: "fine" }]);
  assertEquals(a.calls.length, 2);

  const b = recorder(new TypeError("network"), ok());
  assertEquals((await collect(ica(b.fetchFn).call(REQ))).length, 1);

  const c = recorder(json({ detail: "bad" }, 400), ok());
  const e400 = await assertRejects(() => collect(ica(c.fetchFn).call(REQ)), ModelFailed);
  assertEquals([e400.status, c.calls.length], [400, 1]);

  const d = recorder(json({}, 502), json({}, 503), ok());
  const e503 = await assertRejects(() => collect(ica(d.fetchFn).call(REQ)), ModelFailed);
  assertEquals([e503.status, d.calls.length], [503, 2]);
});

Deno.test("no answer within the time limit is a ModelTimeout", async () => {
  const hang =
    ((_u: string, init: RequestInit) =>
      new Promise<Response>((_, reject) =>
        init.signal?.addEventListener("abort", () => reject(new DOMException("aborted", "AbortError")))
      )) as typeof fetch;
  await assertRejects(() => collect(ica(hang, 30).call(REQ)), ModelTimeout);
});

Deno.test("a failed reply's body is never read or logged: the error carries the status only", async () => {
  const logged: string[] = [];
  const keep = [console.log, console.error, console.warn];
  console.log = console.error = console.warn = (...a: unknown[]) => void logged.push(a.map(String).join(" "));
  try {
    const { fetchFn } = recorder(json({ detail: "echo: SECRET-QUESTION" }, 401));
    const e = await assertRejects(() => collect(ica(fetchFn).call(REQ)), ModelFailed);
    assert(!e.message.includes("SECRET"));
  } finally {
    [console.log, console.error, console.warn] = keep;
  }
  assert(!logged.join("\n").includes("SECRET"));
});
