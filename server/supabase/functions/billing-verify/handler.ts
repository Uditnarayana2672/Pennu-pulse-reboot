// POST (session) { purchases: [{ productId, purchaseToken }] } -> { results, entitlement, serverTime }   (LLD 14 §5)
// One purchase after a buy, or all of the phone's purchases to restore on a new phone.
// Google is asked for every token; the phone's word is never taken (S6-C5):
//  * the purchase must carry obfuscatedAccountId == this user's sid, so a token from another
//    account (or a shared phone) cannot be claimed;
//  * the state, expiry and product come from Google;
//  * a purchase that is not yet acknowledged is acknowledged here (Play refunds after 3 days).

import { mapProduct, mapSubscription, type Outcome, PRODUCTS } from "../_shared/billing.ts";
import { applyPurchase } from "../_shared/billing_apply.ts";
import type { Deps } from "../_shared/deps.ts";
import { issueEntitlement } from "../_shared/entitlement_issue.ts";
import { AppError, json, readJson, requirePost } from "../_shared/errors.ts";
import { bearer, verifySession } from "../_shared/session.ts";

type ItemStatus = "ok" | "pending" | "invalid" | "account_mismatch" | "unknown_product" | "conflict";

interface ItemResult {
  productId: string;
  status: ItemStatus;
  state?: string;
  plan?: string;
}

export async function handle(req: Request, d: Deps): Promise<Response> {
  requirePost(req);
  const now = d.now();
  const { sid } = await verifySession(d.env.sessionSecret, bearer(req), now);
  const body = await readJson(req, 32 * 1024);
  const list = body.purchases;
  if (!Array.isArray(list) || list.length === 0 || list.length > 20) throw new AppError("BadRequest", "Send 1 to 20 purchases.");

  const results: ItemResult[] = [];
  for (const raw of list) {
    const item = raw as { productId?: unknown; purchaseToken?: unknown };
    if (
      typeof item.productId !== "string" || typeof item.purchaseToken !== "string" || item.purchaseToken.length === 0 ||
      item.purchaseToken.length > 4096
    ) {
      throw new AppError("BadRequest", "Invalid purchase.");
    }
    results.push(await verifyOne(d, sid, item.productId, item.purchaseToken));
  }
  return json({ results, ...(await issueEntitlement(d, sid)) });
}

async function verifyOne(d: Deps, sid: string, productId: string, token: string): Promise<ItemResult> {
  const product = PRODUCTS[productId];
  if (!product) return { productId, status: "unknown_product" };

  let outcome: Outcome;
  let orderId: string | null;
  let acknowledged: boolean;
  let actualProduct = productId;

  if (product.kind === "subscription") {
    const sub = await d.play.getSubscription(token);
    if (!sub) return { productId, status: "invalid" };
    if (sub.obfuscatedAccountId !== sid) return { productId, status: "account_mismatch" };
    if (sub.productId !== productId || PRODUCTS[sub.productId]?.kind !== "subscription") return { productId, status: "invalid" };
    outcome = mapSubscription(sub, d.now());
    orderId = sub.orderId;
    acknowledged = sub.acknowledged;
    actualProduct = sub.productId;
  } else {
    const p = await d.play.getProduct(productId, token);
    if (!p) return { productId, status: "invalid" };
    if (p.obfuscatedAccountId !== sid) return { productId, status: "account_mismatch" };
    outcome = mapProduct(p);
    orderId = p.orderId;
    acknowledged = p.acknowledged;
  }

  if ("pending" in outcome) return { productId, status: "pending" }; // Play tells us when it completes
  if ("ignore" in outcome) return { productId, status: "invalid" };

  const applied = await applyPurchase(d, { sid, productId: actualProduct, token, orderId, acknowledged, outcome });
  if (applied.status === "owned_by_other") return { productId, status: "conflict" };
  if (applied.status === "no_user") throw new AppError("Unauthorized", "Sign in again.");
  return { productId, status: "ok", state: applied.state, plan: applied.plan };
}
