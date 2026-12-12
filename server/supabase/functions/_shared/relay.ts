// The model relay (S7-C3, S7-C4). The handler streams what the relay yields as `delta` events, then counts the use.
//   route, log          one model call with the route tools; the tool calls go back to the phone as ONE JSON text
//                       {"calls":[{"name","arguments"}]} with each call's arguments as the raw text the model wrote.
//                       The phone parses and validates them (S7-C7); a malformed call is passed on for it to reject.
//   workflow_explain    one streamed model call; the text goes back as it is written, placeholders untouched.
//   compose             one streamed model call that writes the answer inside the shape of the app's answer brief (LLD 24 §21); replaces
//                       workflow_explain for newer apps, which stays for older ones.
//   afford_ask          one streamed call that words the engine's asks in the user's language (LLD 24 §7.4); never counted on its own.
//   agent_turn          one whole forced turn call; legacy open_loop clients receive a final text answer.
//   summarise, reflect  one forced call for a long chat's older messages, or at the end of a chat; its arguments go back as
//                       written. Never counted, never logged.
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

/** Test relay for handler tests that do not need a model. */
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
/** A composed answer is at most about 450 words of output tokens (LLD 24 §21.12). */
const COMPOSE_MAX_TOKENS = 700;
/** Up to three asks of at most five short options each (LLD 24 §7.4). */
const AFFORD_ASK_MAX_TOKENS = 600;

export function modelRelay(o: ModelRelayOptions): Relay {
  return (req) => {
    switch (req.purpose) {
      case "route":
        return understand(o, PROMPTS.route, ROUTE_TOOLS, req.body);
      case "log":
        return understand(o, PROMPTS.log, LOG_TOOLS, req.body);
      case "open_loop":
        // Older clients can display plain text only. Offer them a final answer without tools.
        return agentTurn(o, { ...req.body, final: true }, true);
      case "agent_turn":
        return agentTurn(o, req.body);
      case "workflow_explain":
        return explain(o, PROMPTS.workflow_explain, req.body);
      case "compose":
        return explain(o, PROMPTS.compose, req.body, COMPOSE_MAX_TOKENS);
      case "afford_ask":
        return explain(o, PROMPTS.afford_ask, req.body, AFFORD_ASK_MAX_TOKENS);
      case "summarise":
        return background(o, PROMPTS.summarise, summariseTool, SUMMARISE_MAX_TOKENS, req.body);
      case "reflect":
        return background(o, PROMPTS.reflect, reflectTool, REFLECT_MAX_TOKENS, req.body);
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

function explain(
  o: ModelRelayOptions,
  prompt: Prompt,
  body: Record<string, unknown>,
  maxTokens: number = EXPLAIN_MAX_TOKENS,
): RelayResult {
  const provider = o.provider();
  let tokens = 0;
  return {
    chunks: (async function* () {
      for await (
        const e of provider.call({ system: prompt.text, messages: [userMessage(body)], stream: true, maxTokens })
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

/**
 * Playbooks whose model use only the phone knows when routing (P17, LLD 23 §8.2): a spending lookup is answered on the phone
 * with no further call, and "why" or a forecast makes one more call under the same request id. So picking them is free here
 * and that later call is the use, counted once (PP-D48). `overspend_why` is here because newer phones answer it with
 * `diagnose_spending`; an older phone's explanation is that later call.
 */
const COUNTED_BY_THE_NEXT_CALL: ReadonlySet<string> = new Set(["diagnose_spending", "overspend_why"]);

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
  if (args.simple_read === true) return true;
  return typeof args.workflow === "string" && (templates.has(args.workflow) || COUNTED_BY_THE_NEXT_CALL.has(args.workflow));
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

const REFLECT_MAX_TOKENS = 900;

const reflectTool: ModelTool = {
  name: "reflect",
  description: "Title and summarise the finished chat, and list what the person said that is worth remembering.",
  parameters: {
    type: "object",
    required: ["title", "summary", "memories"],
    additionalProperties: false,
    properties: {
      title: { type: "string" },
      summary: { type: "string" },
      memories: {
        type: "array",
        maxItems: 12,
        items: {
          type: "object",
          required: ["kind", "key", "text", "evidence"],
          properties: {
            kind: { type: "string", enum: ["person", "category_meaning", "preference", "routine", "goal"] },
            key: { type: "string" },
            relation: { type: "string" },
            text: { type: "string" },
            evidence: { type: "object", required: ["message", "quote"] },
            replaces: { type: "string" },
          },
        },
      },
    },
  },
};

/** About 600 tokens of summary (LLD 22 §9.5), with room for Devanagari. */
const SUMMARISE_MAX_TOKENS = 900;

const summariseTool: ModelTool = {
  name: "summarise",
  description: "Update the running summary of a long chat with its oldest messages.",
  parameters: { type: "object", required: ["summary"], additionalProperties: false, properties: { summary: { type: "string" } } },
};

/** The phone checks the reply itself; the relay only passes the one call's arguments back. Never counted. */
function background(o: ModelRelayOptions, prompt: Prompt, tool: ModelTool, maxTokens: number, body: Record<string, unknown>): RelayResult {
  const provider = o.provider();
  let tokens = 0;
  return {
    chunks: (async function* () {
      const calls: string[] = [];
      for await (
        const e of provider.call({ system: prompt.text, messages: [userMessage(body)], tools: [tool], stream: false, maxTokens })
      ) {
        tokens += tokensOf(e);
        if (e.type === "tool_call" && e.name === tool.name) calls.push(e.arguments);
      }
      yield calls[0] ?? "";
    })(),
    kind: () => "simple_read",
    tokens: () => tokens,
    promptVersion: prompt.id,
  };
}

const turnTool: ModelTool = {
  name: "turn",
  description: "Choose exactly one action. Include its matching payload and a short visible note.",
  parameters: {
    type: "object",
    required: ["action", "note"],
    additionalProperties: false,
    properties: {
      action: { type: "string", enum: ["tools", "ask", "propose", "expand", "answer", "stop"] },
      note: { type: "string" },
      goals: { type: "array", items: { type: "string" } },
      plan_update: { type: "object" },
      tools: {
        type: "array",
        minItems: 1,
        maxItems: 3,
        items: { type: "object", required: ["id", "args"], properties: { id: { type: "string" }, args: { type: "object" } } },
      },
      ask: { type: "object", required: ["kind", "text", "options", "why_user_only", "looked_at"] },
      propose: { type: "object", required: ["action", "why"] },
      expand: { type: "object", required: ["toolset", "why"] },
      answer: { type: "object", required: ["text", "covers"] },
      stop: { type: "object", required: ["reason"] },
    },
  },
};

function agentTurn(o: ModelRelayOptions, body: Record<string, unknown>, legacy = false): RelayResult {
  let tokens = 0, valid = false;
  return {
    chunks: (async function* () {
      const calls: string[] = [];
      for await (
        const e of o.provider().call({
          system: PROMPTS.agent_turn.text + (legacy ? " This client requires action answer now; no tools, asks or proposals." : ""),
          messages: [userMessage(body)],
          tools: [turnTool],
          stream: false,
          maxTokens: 1200,
        })
      ) {
        tokens += tokensOf(e);
        if (e.type === "tool_call") calls.push(e.name === "turn" ? e.arguments : "");
      }
      const raw = calls.length === 1 ? calls[0] : "";
      let legacyText = "";
      try {
        const turn = JSON.parse(raw);
        valid = typeof turn.note === "string" && ["tools", "ask", "propose", "expand", "answer", "stop"].includes(turn.action) &&
          Object.keys(turn).every((k) => ["note", "action", "goals", "plan_update", turn.action].includes(k)) &&
          validPayload(turn.action, turn[turn.action]);
        if (legacy && valid && turn.action === "answer") legacyText = turn.answer.text;
        if (legacy) valid = !!legacyText;
      } catch { /* invalid turn is free */ }
      yield legacy ? legacyText || "I can’t answer that yet." : raw;
    })(),
    kind: () => valid ? "normal" : "simple_read",
    tokens: () => tokens,
    promptVersion: PROMPTS.agent_turn.id,
  };
}

function validPayload(action: string, value: unknown): boolean {
  const obj = (v: unknown): v is Record<string, unknown> => v !== null && typeof v === "object" && !Array.isArray(v);
  const txt = (v: unknown) => typeof v === "string" && v.trim().length > 0;
  const strings = (v: unknown) => Array.isArray(v) && v.every(txt);
  if (action === "tools") {
    return Array.isArray(value) && value.length >= 1 && value.length <= 3 && value.every((c) => obj(c) && txt(c.id) && obj(c.args));
  }
  if (!obj(value)) return false;
  switch (action) {
    case "ask":
      return txt(value.kind) && txt(value.text) && txt(value.why_user_only) && strings(value.looked_at) && Array.isArray(value.options) &&
        value.options.length >= 2 && value.options.length <= 4 && value.options.every((c) => obj(c) && txt(c.label) && txt(c.value));
    case "answer":
      return txt(value.text) && strings(value.covers) && (value.followups === undefined || strings(value.followups)) &&
        (value.visual === undefined || obj(value.visual)) &&
        (value.sections === undefined ||
          (Array.isArray(value.sections) &&
            value.sections.every((s) =>
              obj(s) && txt(s.goal) && txt(s.text) && (s.visual === undefined || obj(s.visual)) &&
              (s.followups === undefined || strings(s.followups))
            )));
    case "propose": {
      // One row in `args`, or several rows of the same action in `rows` (a budget plan), never both.
      const rows = value.rows;
      const several = Array.isArray(rows) && rows.length >= 1 && rows.length <= 20 && rows.every(obj);
      return txt(value.action) && txt(value.why) && (obj(value.args) !== several) && (rows === undefined || several);
    }
    case "expand":
      return txt(value.toolset) && txt(value.why);
    case "stop":
      return ["wrong_playbook", "cannot_answer", "needs_user_data"].includes(String(value.reason));
    default:
      return false;
  }
}
