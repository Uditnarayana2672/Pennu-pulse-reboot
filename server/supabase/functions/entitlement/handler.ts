// POST (session) -> { entitlement: {keyId, payload, signature}, serverTime }
// Built from the user's plan, packs, grants, campaigns and matrix version (S6-C6, S6-C8).

import type { Deps } from "../_shared/deps.ts";
import { buildEntitlement, signEnvelope } from "../_shared/entitlement.ts";
import { AppError, json, requirePost } from "../_shared/errors.ts";
import { bearer, verifySession } from "../_shared/session.ts";

export async function handle(req: Request, d: Deps): Promise<Response> {
  requirePost(req);
  const now = d.now();
  const { sid } = await verifySession(d.env.sessionSecret, bearer(req), now);
  const inputs = await d.store.entitlementInputs(sid);
  if (!inputs) throw new AppError("Unauthorized", "Sign in again."); // account deleted
  const payload = buildEntitlement(inputs);
  const entitlement = await signEnvelope(payload, d.env.entKeyId, await d.entKey());
  return json({ entitlement, serverTime: payload.serverTime });
}
