// One error envelope for every function: { "error": { "code", "message", ...details } }.
// Messages are fixed text. Tokens, request bodies and answers are never put in an error or a log.

export type ErrorCode =
  | "BadRequest"
  | "Unauthorized"
  | "IntegrityFailed"
  | "FeatureLocked"
  | "Forbidden"
  | "NotFound"
  | "AlreadyRefunded"
  | "QuotaExhausted"
  | "RateLimited"
  | "RequestIdReused"
  | "ServiceBusy"
  | "MethodNotAllowed"
  | "Internal";

const STATUS: Record<ErrorCode, number> = {
  BadRequest: 400,
  Unauthorized: 401,
  IntegrityFailed: 403,
  FeatureLocked: 403,
  Forbidden: 403,
  NotFound: 404,
  AlreadyRefunded: 409,
  MethodNotAllowed: 405,
  RequestIdReused: 409,
  QuotaExhausted: 429,
  RateLimited: 429,
  Internal: 500,
  ServiceBusy: 503,
};

export class AppError extends Error {
  constructor(readonly code: ErrorCode, message: string, readonly details: Record<string, unknown> = {}) {
    super(message);
  }
  get status(): number {
    return STATUS[this.code];
  }
}

export const json = (body: unknown, status = 200, headers: Record<string, string> = {}): Response =>
  new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store", ...headers },
  });

export function errorResponse(e: unknown): Response {
  if (e instanceof AppError) {
    const headers: Record<string, string> = {};
    if (e.code === "RateLimited") headers["retry-after"] = "60";
    return json({ error: { code: e.code, message: e.message, ...e.details } }, e.status, headers);
  }
  // Only the error name and where it happened are logged, never its message (it could carry a token
  // or a body). The stack's first line holds the message, so only the "at ..." lines are kept.
  const where = e instanceof Error
    ? (e.stack ?? "").split("\n").filter((l) => l.trim().startsWith("at ")).slice(0, 4).map((l) => l.trim()).join(" | ")
    : "";
  console.error("internal error:", e instanceof Error ? e.name : "unknown", where);
  return json({ error: { code: "Internal", message: "Something went wrong on our side." } }, 500);
}

/** Runs a handler and turns anything it throws into the envelope. */
export async function guarded(run: () => Promise<Response>): Promise<Response> {
  try {
    return await run();
  } catch (e) {
    return errorResponse(e);
  }
}

export function requirePost(req: Request): void {
  if (req.method !== "POST") throw new AppError("MethodNotAllowed", "Use POST.");
}

/** Reads a JSON object body of at most maxBytes. */
export async function readJson(req: Request, maxBytes = 64 * 1024): Promise<Record<string, unknown>> {
  const text = await req.text();
  if (text.length > maxBytes) throw new AppError("BadRequest", "Request is too large.");
  let value: unknown;
  try {
    value = JSON.parse(text);
  } catch {
    throw new AppError("BadRequest", "Body must be JSON.");
  }
  if (typeof value !== "object" || value === null || Array.isArray(value)) {
    throw new AppError("BadRequest", "Body must be a JSON object.");
  }
  return value as Record<string, unknown>;
}

export function str(body: Record<string, unknown>, key: string, max = 4096): string {
  const v = body[key];
  if (typeof v !== "string" || v.length === 0 || v.length > max) throw new AppError("BadRequest", `Missing or invalid ${key}.`);
  return v;
}
