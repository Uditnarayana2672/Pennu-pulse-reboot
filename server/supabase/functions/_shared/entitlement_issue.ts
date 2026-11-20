// Builds and signs one user's entitlement token. Shared by entitlement, billing-verify and refund-pack.

import type { Deps } from "./deps.ts";
import { buildEntitlement, type Envelope, signEnvelope } from "./entitlement.ts";
import { AppError } from "./errors.ts";

export async function issueEntitlement(d: Deps, sid: string): Promise<{ entitlement: Envelope; serverTime: string }> {
  const inputs = await d.store.entitlementInputs(sid);
  if (!inputs) throw new AppError("Unauthorized", "Sign in again."); // account deleted
  const payload = buildEntitlement(inputs);
  return { entitlement: await signEnvelope(payload, d.env.entKeyId, await d.entKey()), serverTime: payload.serverTime };
}
