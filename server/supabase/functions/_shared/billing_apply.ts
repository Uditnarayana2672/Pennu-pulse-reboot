// Records a purchase state and acknowledges the purchase. Used by billing-verify and billing-rtdn,
// so a purchase ends up in the same state whichever of them sees it first.

import { type Mapped, PRODUCTS } from "./billing.ts";
import { sha256Hex } from "./bytes.ts";
import type { Deps } from "./deps.ts";
import type { BillingResult } from "./store.ts";

export interface PurchaseFacts {
  sid: string;
  productId: string;
  token: string;
  orderId: string | null;
  acknowledged: boolean;
  outcome: Mapped;
}

export async function applyPurchase(d: Deps, f: PurchaseFacts): Promise<BillingResult> {
  const tokenHash = await sha256Hex(f.token);
  const applied = await d.store.billingApply({
    sid: f.sid,
    productId: f.productId,
    tokenHash,
    orderId: f.orderId,
    state: f.outcome.state,
    expiresAt: f.outcome.expiresAt,
    acknowledged: f.acknowledged,
  });
  if (applied.status !== "ok") return applied;

  // Acknowledge a purchase that gives access. A failure here is not the user's problem: the next
  // verify or notification retries it, well inside Play's 3 days.
  if (!f.acknowledged && (applied.state === "active" || applied.state === "grace")) {
    try {
      if (PRODUCTS[f.productId]?.kind === "subscription") await d.play.acknowledgeSubscription(f.productId, f.token);
      else await d.play.acknowledgeProduct(f.productId, f.token);
      await d.store.billingAcked(tokenHash);
    } catch (e) {
      console.error("acknowledge failed:", e instanceof Error ? e.name : "unknown");
    }
  }
  return applied;
}
