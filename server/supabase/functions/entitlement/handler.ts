// POST (session) -> { entitlement: {keyId, payload, signature}, serverTime }
// Built from the user's plan, packs, grants, campaigns and matrix version (S6-C6, S6-C8).

import type { Deps } from "../_shared/deps.ts";
import { issueEntitlement } from "../_shared/entitlement_issue.ts";
import { json, requirePost } from "../_shared/errors.ts";
import { bearer, verifySession } from "../_shared/session.ts";

export async function handle(req: Request, d: Deps): Promise<Response> {
  requirePost(req);
  const { sid } = await verifySession(d.env.sessionSecret, bearer(req), d.now());
  return json(await issueEntitlement(d, sid));
}
