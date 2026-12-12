// POST (session) { requestId, purpose, integrityToken, qlog, body, context } -> SSE stream.   (LLD 14 §4)
// Step 7 (P13 part B): the relay calls the real model (relay.ts, S7-C3).
//
// `summarise` and `reflect` are background work: see BACKGROUND below.
//
// Order: session -> input -> request id state -> per-user rate limit (new questions only, R21) -> circuit breaker,
// daily use cap and daily token cap -> feature and allowance -> Play Integrity -> relay -> tokens spent
// -> count (success only, once per requestId) -> question log -> final event with usesLeft.
// Request and reply bodies are never logged.

import { b64url, sha256 } from "../_shared/bytes.ts";
import type { Deps } from "../_shared/deps.ts";
import { buildEntitlement, pickGrant } from "../_shared/entitlement.ts";
import { AppError, readJson, requirePost, str } from "../_shared/errors.ts";
import { BASE } from "../config-publish/base.ts";
import { PROMPTS } from "../_shared/prompts/prompts.ts";
import { bearer, verifySession } from "../_shared/session.ts";

export const PURPOSES = [
  "log",
  "route",
  "workflow_explain",
  "compose",
  "afford_ask",
  "open_loop",
  "agent_turn",
  "summarise",
  "reflect",
] as const;
type Purpose = typeof PURPOSES[number];

/** Extra feature a purpose needs on top of the shared allowance. */
const PURPOSE_FEATURE: Partial<Record<Purpose, string>> = {
  workflow_explain: "workflows",
  compose: "workflows",
  afford_ask: "workflows",
  open_loop: "open_loop",
  agent_turn: "open_loop",
};
/** Purposes that are questions, so the question log applies (typed logging is not a question). */
const LOGGED: Purpose[] = ["route", "workflow_explain", "compose", "open_loop", "agent_turn"];
const ALLOWANCE = "cloud_allowance";
/**
 * Penny's own background calls (P16b parts H and I). They are never counted, never logged, and have no per-user cap (P16b Phase 0 Q3), so
 * they stay out of the per-minute bucket the user's questions share. Sign-in, a plan with the cloud, integrity, the circuit
 * breaker and the daily token cap still apply.
 */
const BACKGROUND: ReadonlySet<Purpose> = new Set(["summarise", "reflect"]);

const sse = (event: string, data: unknown): Uint8Array => new TextEncoder().encode(`event: ${event}\ndata: ${JSON.stringify(data)}\n\n`);

export async function handle(req: Request, d: Deps): Promise<Response> {
  requirePost(req);
  const now = d.now();
  const { sid } = await verifySession(d.env.sessionSecret, bearer(req), now);

  const body = await readJson(req, 64 * 1024);
  const requestId = str(body, "requestId", 64);
  if (!/^[A-Za-z0-9_-]{8,64}$/.test(requestId)) throw new AppError("BadRequest", "Invalid requestId.");
  const purpose = str(body, "purpose", 32) as Purpose;
  if (!PURPOSES.includes(purpose)) throw new AppError("BadRequest", "Invalid purpose.");
  const integrityToken = str(body, "integrityToken", 16384);
  const masked = body.body;
  if (typeof masked !== "object" || masked === null || Array.isArray(masked)) throw new AppError("BadRequest", "Missing body.");
  const ctx = (typeof body.context === "object" && body.context !== null ? body.context : {}) as Record<string, unknown>;
  const qlog = body.qlog === true;

  // Cheap checks first; Google is only called for requests that could be served.
  const state = await d.store.aiState(sid, requestId, purpose === "agent_turn");
  if (state.requestState === "closed") throw new AppError("RequestIdReused", "That request id was already used.");
  // A later call of a question already answered (an ask-back reply, the explanation after the route) is not a new
  // request (R21); it is bounded by the request id's own 12 calls in 10 minutes.
  const background = BACKGROUND.has(purpose);
  if (!background && state.requestState === "new" && !(await d.store.rateHit(sid, d.env.rateLimitPerMinute))) {
    throw new AppError("RateLimited", "Too many requests. Try again in a minute.");
  }
  if (
    state.circuitOpen || (state.dailyCap !== null && state.dailyUsed >= state.dailyCap) ||
    (state.tokenCap !== null && state.tokensToday >= state.tokenCap)
  ) {
    throw new AppError("ServiceBusy", "Cloud answers are paused. Please try again later.");
  }

  const inputs = await d.store.entitlementInputs(sid);
  if (!inputs) throw new AppError("Unauthorized", "Sign in again.");
  const grants = buildEntitlement(inputs).grants;
  const allowance = pickGrant(grants, ALLOWANCE);
  const extra = PURPOSE_FEATURE[purpose];
  if (!allowance || (extra && !pickGrant(grants, extra))) {
    throw new AppError("FeatureLocked", "Your plan does not include this.", { feature: !allowance ? ALLOWANCE : extra });
  }
  const limit = allowance.limit;
  if (!background && state.requestState === "new" && limit !== null && state.used >= limit) {
    throw new AppError("QuotaExhausted", "Monthly allowance used.", { resetsOn: state.resetsOn, used: state.used, limit });
  }

  await d.verifyIntegrity(integrityToken, b64url(await sha256(`${requestId}:${purpose}`)));

  const agent = purpose === "agent_turn";
  if (
    (agent || purpose === "open_loop") &&
    !await d.store.rateHit(sid, agentCap(inputs.plan, masked), { requestId, promptVersion: PROMPTS.agent_turn.id })
  ) {
    throw new AppError("RequestIdReused", "Agent turn limit reached.");
  }
  const relay = d.relay({ purpose, body: masked as Record<string, unknown> });
  const replies: string[] = [];
  const stream = new ReadableStream<Uint8Array>({
    async start(controller) {
      let reply = "";
      try {
        for await (const text of relay.chunks) {
          reply += text;
          if (!agent) controller.enqueue(sse("delta", { text }));
        }
      } catch (e) {
        console.error("relay failed:", e instanceof Error ? e.name : "unknown");
        await addTokens(d, relay.tokens());
        if (qlog && LOGGED.includes(purpose)) await logQuestion(d, masked, ctx, reply ? [reply] : [], false, relay.promptVersion);
        controller.enqueue(sse("error", { code: "Internal" })); // not counted
        controller.close();
        return;
      }
      if (!agent) replies.push(reply);
      await addTokens(d, relay.tokens());

      // Counted only now, after success, once per requestId (PP-D48). A plain read is never counted.
      let used = state.used;
      let counted = false;
      if (!background && relay.kind() === "normal") {
        const r = await d.store.countUse(sid, requestId, ALLOWANCE, purpose, limit);
        if (r.used !== null) used = r.used;
        counted = r.counted;
        if (agent && (r.status === "over_limit" || r.status === "closed")) {
          controller.enqueue(sse("error", { code: r.status === "closed" ? "RequestIdReused" : "QuotaExhausted" }));
          controller.close();
          return;
        }
      }
      if (agent) {
        controller.enqueue(sse("turn", { text: reply }));
        let turn;
        try {
          turn = JSON.parse(reply);
        } catch { /* the phone receives the malformed turn for one rewrite */ }
        if (relay.kind() === "normal" && turn?.action === "answer" && typeof turn.answer?.text === "string") {
          controller.enqueue(sse("delta", { text: turn.answer.text }));
          replies.push(turn.answer.text);
        }
      }
      if (qlog && LOGGED.includes(purpose) && (!agent || replies.length > 0)) {
        await logQuestion(d, masked, ctx, replies, true, relay.promptVersion);
      }

      controller.enqueue(sse("done", {
        counted,
        limit,
        usesLeft: limit === null ? null : Math.max(0, limit - used),
        resetsOn: state.resetsOn,
      }));
      controller.close();
    },
  });
  return new Response(stream, {
    headers: { "content-type": "text/event-stream; charset=utf-8", "cache-control": "no-store", "x-accel-buffering": "no" },
  });
}

function agentCap(plan: string, body: object): number {
  const goals = (body as { layers?: { C7?: { goals?: unknown } } }).layers?.C7?.goals;
  const segments = Array.isArray(goals)
    ? new Set(
      goals.filter((g) => g && typeof g === "object" && !g.simple && !g.localResult && Number.isInteger(g.segment)).map((g) => g.segment),
    ).size
    : 1;
  const bound = plan === "max" ? 7 : plan === "pro" ? 5 : 3;
  const configured = (BASE.prod.limits?.agentLoop as Record<string, { turns?: number }> | undefined)?.[plan]?.turns;
  const base = configured && Number.isInteger(configured) && configured > 0 && configured <= bound ? configured : bound;
  return base + Math.min(2, Math.max(0, segments - 1)) + 3;
}

/** Tokens feed the daily spend cap. A failure to record them never fails the answer. */
async function addTokens(d: Deps, tokens: number): Promise<void> {
  if (tokens <= 0) return;
  try {
    await d.store.addTokens(tokens);
  } catch (e) {
    console.error("token count failed:", e instanceof Error ? e.name : "unknown");
  }
}

/** Anonymous question log (S6-C11): no sid, no requestId. A log failure never fails the answer. */
async function logQuestion(
  d: Deps,
  masked: unknown,
  ctx: Record<string, unknown>,
  replies: string[],
  success: boolean,
  promptVersion: string | null,
): Promise<void> {
  const data = masked as { question?: unknown; layers?: { C8?: { text?: unknown } } };
  const question = data.layers?.C8?.text ?? data.question;
  if (typeof question !== "string") return;
  const text = (v: unknown, max: number): string | null => (typeof v === "string" ? v.slice(0, max) : null);
  try {
    await d.store.logQuestion({
      maskedQuestion: question.slice(0, 4000),
      actions: Array.isArray(ctx.actions) ? ctx.actions.slice(0, 50) : [],
      workflowId: text(ctx.workflowId, 100),
      replies,
      success,
      rephrased: ctx.rephrased === true,
      language: text(ctx.language, 16),
      appVersion: text(ctx.appVersion, 32),
      promptVersion,
    });
  } catch (e) {
    console.error("question log failed:", e instanceof Error ? e.name : "unknown");
  }
}
