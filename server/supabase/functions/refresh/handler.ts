// POST { refreshToken } -> a new session and a NEW refresh token (the old one is spent).
// A spent token presented again (after a short grace for a lost reply) revokes the sign-in.

import type { Deps } from "../_shared/deps.ts";
import { AppError, json, readJson, requirePost, str } from "../_shared/errors.ts";
import { hashRefreshToken, newRefreshToken, refreshExpiry, signSession } from "../_shared/session.ts";

export async function handle(req: Request, d: Deps): Promise<Response> {
  requirePost(req);
  const body = await readJson(req);
  const old = str(body, "refreshToken", 256);

  const now = d.now();
  const next = newRefreshToken();
  const expires = refreshExpiry(now);
  const r = await d.store.rotateRefresh(await hashRefreshToken(old), await hashRefreshToken(next), expires);
  if (r.status !== "ok") throw new AppError("Unauthorized", "Sign in again.", { reason: r.status });

  const inputs = await d.store.entitlementInputs(r.sid);
  if (!inputs) throw new AppError("Unauthorized", "Sign in again.");
  const session = await signSession(d.env.sessionSecret, { sid: r.sid, plan: inputs.plan }, now);

  return json({
    sid: r.sid,
    plan: inputs.plan,
    session: { token: session.token, expiresAt: session.expiresAt.toISOString() },
    refresh: { token: next, expiresAt: expires.toISOString() },
    serverTime: now.toISOString(),
  });
}
