// POST { idToken, integrityToken } -> { sid, plan, session, refresh, serverTime }   (LLD 14 §3)
// Google ID token and Play Integrity are both verified; only the scrambled id is stored.

import { b64url, sha256 } from "../_shared/bytes.ts";
import type { Deps } from "../_shared/deps.ts";
import { json, readJson, requirePost, str } from "../_shared/errors.ts";
import { deriveSid } from "../_shared/sid.ts";
import { hashRefreshToken, newRefreshToken, refreshExpiry, signSession } from "../_shared/session.ts";

export async function handle(req: Request, d: Deps): Promise<Response> {
  requirePost(req);
  const body = await readJson(req);
  const idToken = str(body, "idToken", 8192);
  const integrityToken = str(body, "integrityToken", 16384);

  const { sub } = await d.verifyIdToken(idToken);
  await d.verifyIntegrity(integrityToken, b64url(await sha256(idToken)));

  const sid = await deriveSid(d.env.sidSecret, sub);
  const user = await d.store.signIn(sid, d.env.sidVersion);

  const now = d.now();
  const session = await signSession(d.env.sessionSecret, { sid, plan: user.plan }, now);
  const refreshToken = newRefreshToken();
  const refreshExpires = refreshExpiry(now);
  await d.store.issueRefresh(sid, await hashRefreshToken(refreshToken), crypto.randomUUID(), refreshExpires);

  return json({
    sid,
    plan: user.plan,
    session: { token: session.token, expiresAt: session.expiresAt.toISOString() },
    refresh: { token: refreshToken, expiresAt: refreshExpires.toISOString() },
    serverTime: now.toISOString(),
  });
}
