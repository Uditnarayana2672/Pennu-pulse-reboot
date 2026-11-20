// POST (session) { reason: "model_failed", integrityToken } -> { refunded: true, entitlement, serverTime }   (PP-D88, S6-C14)
// The phone reports that the local model could not run. The server refunds and revokes the one-time
// pack through Google (orders.refund, revoke = true), once per sid for ever.
// Integrity binding = base64url(SHA-256("refund-pack:" + sid)).

import { b64url, sha256 } from "../_shared/bytes.ts";
import type { Deps } from "../_shared/deps.ts";
import { issueEntitlement } from "../_shared/entitlement_issue.ts";
import { AppError, json, readJson, requirePost, str } from "../_shared/errors.ts";
import { bearer, verifySession } from "../_shared/session.ts";

const PACK = "slm_pack";

export async function handle(req: Request, d: Deps): Promise<Response> {
  requirePost(req);
  const { sid } = await verifySession(d.env.sessionSecret, bearer(req), d.now());
  const body = await readJson(req, 16 * 1024);
  if (body.reason !== "model_failed") throw new AppError("BadRequest", "A refund needs reason model_failed.");
  const integrityToken = str(body, "integrityToken", 16384);
  await d.verifyIntegrity(integrityToken, b64url(await sha256(`refund-pack:${sid}`)));

  const pack = await d.store.packForRefund(sid);
  if (!pack) throw new AppError("NotFound", "There is no local model pack to refund.");

  // Take the one refund first, so two taps or two phones cannot both reach Google.
  if (!(await d.store.refundClaim(sid, PACK, pack.orderId))) throw new AppError("AlreadyRefunded", "The pack was already refunded.");
  try {
    await d.play.refundOrder(pack.orderId);
  } catch (e) {
    await d.store.refundRelease(sid, PACK); // Google did not refund: the user may try again
    throw e;
  }
  await d.store.refundDone(sid, pack.tokenHash);
  return json({ refunded: true, ...(await issueEntitlement(d, sid)) });
}
