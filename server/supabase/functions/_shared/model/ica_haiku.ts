// Claude Haiku through the IBM ICA gateway (PP-D106): testing only, swapped before launch. ICA speaks the OpenAI chat
// completions shape: POST {ICA_ENDPOINT}/chat-models/chat/completions with {model, messages, tools, stream}. A streamed
// reply is server-sent events ("data: {...}" lines, then "data: [DONE]"); a whole reply is one JSON object. Both are read,
// whatever was asked, because a gateway may ignore `stream`.
//
// Limits (S7-C3): 20 s for the whole call, one retry on a network error, 429 or 5xx before any event was produced.
// Nothing from the request or the reply is logged; a failure carries the HTTP status only.

import { type ModelEvent, ModelFailed, type ModelProvider, type ModelRequest, ModelTimeout } from "./provider.ts";

export interface IcaOptions {
  /** Base URL in front of /chat-models, from the secret ICA_ENDPOINT. */
  endpoint: string;
  apiKey: string;
  /** The Haiku model id from GET /chat-models/models, from the secret ICA_MODEL. */
  model: string;
  fetchFn?: typeof fetch;
  timeoutMs?: number;
}

const PATH = "/chat-models/chat/completions";

export function icaHaiku(o: IcaOptions): ModelProvider {
  const fetchFn = o.fetchFn ?? fetch;
  const timeoutMs = o.timeoutMs ?? 20_000;
  const url = o.endpoint.replace(/\/+$/, "") + PATH;
  return {
    id: `ica:${o.model}`,
    async *call(req: ModelRequest, signal?: AbortSignal): AsyncIterable<ModelEvent> {
      const deadline = AbortSignal.timeout(timeoutMs);
      const both = signal ? AbortSignal.any([signal, deadline]) : deadline;
      const init: RequestInit = {
        method: "POST",
        headers: { "content-type": "application/json", authorization: `Bearer ${o.apiKey}` },
        body: JSON.stringify(requestBody(o.model, req)),
        signal: both,
      };
      try {
        const res = await send(fetchFn, url, init);
        const type = res.headers.get("content-type") ?? "";
        if (type.includes("text/event-stream") && res.body) yield* readStream(res.body);
        else yield* readWhole(await res.json());
      } catch (e) {
        if (deadline.aborted) throw new ModelTimeout("model timed out");
        throw e;
      }
    },
  };
}

function requestBody(model: string, req: ModelRequest): Record<string, unknown> {
  const body: Record<string, unknown> = {
    model,
    messages: [{ role: "system", content: req.system }, ...req.messages],
    max_tokens: req.maxTokens,
    stream: req.stream,
  };
  if (req.stream) body.stream_options = { include_usage: true };
  // Checked against the gateway on 22 Nov 2026: with extended thinking on, Haiku spent the whole token budget thinking
  // and returned no tool call. The relay needs choices and short text, not long reasoning: thinking is off.
  body.thinking = { type: "disabled" };
  if (req.tools?.length) {
    body.tools = req.tools.map((t) => ({
      type: "function",
      function: { name: t.name, description: t.description, parameters: t.parameters },
    }));
    body.tool_choice = "required"; // every message becomes at least one call; reply_short covers "nothing to do"
  }
  return body;
}

/** One retry for a failure that is likely to pass (network, 429, 5xx); anything else fails at once. */
async function send(fetchFn: typeof fetch, url: string, init: RequestInit): Promise<Response> {
  for (let attempt = 0;; attempt++) {
    let res: Response;
    try {
      res = await fetchFn(url, init);
    } catch (e) {
      if (init.signal?.aborted || attempt >= 1) throw e;
      continue;
    }
    if (res.ok) return res;
    await res.body?.cancel(); // never read: the body may echo the request
    const retryable = res.status === 429 || res.status >= 500;
    if (!retryable || attempt >= 1) throw new ModelFailed(res.status);
  }
}

type Json = Record<string, unknown>;
const obj = (v: unknown): Json => (typeof v === "object" && v !== null ? v as Json : {});
const arr = (v: unknown): unknown[] => (Array.isArray(v) ? v : []);
const num = (v: unknown): number => (typeof v === "number" && Number.isFinite(v) ? v : 0);

function usageOf(u: unknown): ModelEvent | null {
  const x = obj(u);
  return "prompt_tokens" in x || "completion_tokens" in x
    ? { type: "usage", inputTokens: num(x.prompt_tokens), outputTokens: num(x.completion_tokens) }
    : null;
}

function* readWhole(json: unknown): Iterable<ModelEvent> {
  const message = obj(obj(arr(obj(json).choices)[0]).message);
  if (typeof message.content === "string" && message.content) yield { type: "text", text: message.content };
  for (const c of arr(message.tool_calls)) {
    const f = obj(obj(c).function);
    yield {
      type: "tool_call",
      name: String(f.name ?? ""),
      arguments: typeof f.arguments === "string" ? f.arguments : JSON.stringify(f.arguments ?? {}),
    };
  }
  const u = usageOf(obj(json).usage);
  if (u) yield u;
}

/** OpenAI-style streaming: text deltas as they come; tool calls gathered by index and given out at the end. */
async function* readStream(body: ReadableStream<Uint8Array>): AsyncIterable<ModelEvent> {
  const calls = new Map<number, { name: string; arguments: string }>();
  let usage: ModelEvent | null = null;
  let buffer = "";
  const decoder = new TextDecoder();
  const reader = body.getReader();
  const handle = function* (line: string): Iterable<ModelEvent> {
    if (!line.startsWith("data:")) return;
    const data = line.slice(5).trim();
    if (!data || data === "[DONE]") return;
    let chunk: Json;
    try {
      chunk = obj(JSON.parse(data));
    } catch {
      return; // a broken frame is skipped, never logged
    }
    const delta = obj(obj(arr(chunk.choices)[0]).delta);
    if (typeof delta.content === "string" && delta.content) yield { type: "text", text: delta.content };
    for (const c of arr(delta.tool_calls)) {
      const i = num(obj(c).index);
      const f = obj(obj(c).function);
      const entry = calls.get(i) ?? { name: "", arguments: "" };
      if (typeof f.name === "string") entry.name += f.name;
      if (typeof f.arguments === "string") entry.arguments += f.arguments;
      calls.set(i, entry);
    }
    usage = usageOf(chunk.usage) ?? usage;
  };
  while (true) {
    const { value, done } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });
    let cut: number;
    while ((cut = buffer.indexOf("\n")) >= 0) {
      const line = buffer.slice(0, cut).replace(/\r$/, "");
      buffer = buffer.slice(cut + 1);
      yield* handle(line);
    }
  }
  yield* handle(buffer.trim());
  for (const [, c] of [...calls].sort((a, b) => a[0] - b[0])) yield { type: "tool_call", name: c.name, arguments: c.arguments };
  if (usage) yield usage;
}
