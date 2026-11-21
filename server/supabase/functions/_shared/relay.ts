// The model relay (S7-C3, S7-C4). The handler streams what the relay yields as `delta` events, then counts the use.
//   route, log          one model call with the route tools; the tool calls go back to the phone as ONE JSON text
//                       {"calls":[{"name","arguments"}]} with each call's arguments as the raw text the model wrote.
//                       The phone parses and validates them (S7-C7); a malformed call is passed on for it to reject.
//   workflow_explain    one streamed model call; the text goes back as it is written, placeholders untouched.
//   open_loop           not in step 7 (plan-then-run is step 10): the canned stub reply, no model call.
// The relay, never the phone, decides what is free (PP-Q45, PP-D103 item 5), so the phone cannot opt out of counting.

import { FREE_TOOLS, LOG_TOOLS, ROUTE_TOOLS } from "./model/route_tools.ts";
import type { ModelEvent, ModelProvider, ModelTool } from "./model/provider.ts";
import { type Prompt, PROMPTS } from "./prompts/prompts.ts";

export interface RelayRequest {
  purpose: string;
  /** The shaped request from the phone: masked by the privacy floor before it left (LLD 09). */
  body: Record<string, unknown>;
}

export interface RelayResult {
  /** Reply text in order, as the placeholder text the model produced (PP-D91). */
  chunks: AsyncIterable<string>;
  /**
   * "simple_read" when this call must not be counted: a plain read, a template workflow, a setting, navigation, help,
   * learned words or a short reply (PP-Q45, PP-D103). Read after [chunks] is consumed.
   */
  kind: () => "normal" | "simple_read";
  /** Provider tokens this call spent (input + output), 0 when unknown. Read after [chunks], success or not. */
  tokens: () => number;
  /** The server prompt's version id, written to the question log (S7-C3); null for the stub. */
  promptVersion: string | null;
}

export type Relay = (req: RelayRequest) => RelayResult;

const CANNED = ["Penny's cloud answers are ", "not switched on yet. ", "This is a test reply."];

/** The step 6 stub, kept for `open_loop` until step 10 and for tests that do not care about the model. */
export const stubRelay: Relay = () => ({
  chunks: (async function* () {
    for (const c of CANNED) yield c;
  })(),
  kind: () => "normal",
  tokens: () => 0,
  promptVersion: null,
});

export interface ModelRelayOptions {
  /** Built lazily so a missing provider secret fails only the call that needs it. */
  provider: () => ModelProvider;
  /** Workflows answered by a template on the phone (H6): picking one is free. From the base config. */
  templateWorkflows: ReadonlySet<string>;
}

const ROUTE_MAX_TOKENS = 800;
const EXPLAIN_MAX_TOKENS = 400;

export function modelRelay(o: ModelRelayOptions): Relay {
  return (req) => {
    switch (req.purpose) {
      case "route":
        return understand(o, PROMPTS.route, ROUTE_TOOLS, req.body);
      case "log":
        return understand(o, PROMPTS.log, LOG_TOOLS, req.body);
      case "workflow_explain":
        return explain(o, PROMPTS.workflow_explain, req.body);
      default:
        return stubRelay(req);
    }
  };
}

const userMessage = (body: Record<string, unknown>) => ({ role: "user" as const, content: JSON.stringify(body) });

function understand(o: ModelRelayOptions, prompt: Prompt, tools: ModelTool[], body: Record<string, unknown>): RelayResult {
  const provider = o.provider();
  let tokens = 0;
  let free = false;
  return {
    chunks: (async function* () {
      const calls: { name: string; arguments: string }[] = [];
      for await (
        const e of provider.call({ system: prompt.text, messages: [userMessage(body)], tools, stream: false, maxTokens: ROUTE_MAX_TOKENS })
      ) {
        tokens += tokensOf(e);
        if (e.type === "tool_call") calls.push({ name: e.name, arguments: e.arguments });
      }
      // No call at all is a model failure the phone shows as "I didn't get that": never charged.
      free = calls.every((c) => isFree(c, o.templateWorkflows));
      yield JSON.stringify({ calls });
    })(),
    kind: () => (free ? "simple_read" : "normal"),
    tokens: () => tokens,
    promptVersion: prompt.id,
  };
}

function explain(o: ModelRelayOptions, prompt: Prompt, body: Record<string, unknown>): RelayResult {
  const provider = o.provider();
  let tokens = 0;
  return {
    chunks: (async function* () {
      for await (
        const e of provider.call({ system: prompt.text, messages: [userMessage(body)], stream: true, maxTokens: EXPLAIN_MAX_TOKENS })
      ) {
        tokens += tokensOf(e);
        if (e.type === "text") yield e.text;
      }
    })(),
    kind: () => "normal",
    tokens: () => tokens,
    promptVersion: prompt.id,
  };
}

const tokensOf = (e: ModelEvent): number => (e.type === "usage" ? e.inputTokens + e.outputTokens : 0);

/** A call is free when it is a setting, navigation, help, learned or short reply, or a question answered on the phone. */
function isFree(c: { name: string; arguments: string }, templates: ReadonlySet<string>): boolean {
  if (FREE_TOOLS.has(c.name)) return true;
  if (c.name !== "answer_question") return false;
  let args: Record<string, unknown>;
  try {
    args = JSON.parse(c.arguments);
  } catch {
    return false;
  }
  return args.simple_read === true || (typeof args.workflow === "string" && templates.has(args.workflow));
}

/**
 * The template workflows (H6) of a base config's `workflows` section: an `explain.template` and no `instruction`.
 * Unknown shapes are ignored, so a config without workflows gives an empty set.
 */
export function templateWorkflowIds(...configs: unknown[]): Set<string> {
  const ids = new Set<string>();
  for (const config of configs) {
    const list = (config as { workflows?: unknown })?.workflows;
    if (!Array.isArray(list)) continue;
    for (const w of list) {
      const explain = (w as { explain?: { template?: unknown; instruction?: unknown } })?.explain;
      const wid = (w as { id?: unknown })?.id;
      if (typeof wid === "string" && typeof explain?.template === "string" && !explain.instruction) ids.add(wid);
    }
  }
  return ids;
}
