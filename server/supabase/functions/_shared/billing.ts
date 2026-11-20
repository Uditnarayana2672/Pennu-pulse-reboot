// Purchase states and the Play notification types, in one place. Pure: no clock, no I/O.
// State machine of LLD 05 section 4:
//   Free -> active (verified purchase) -> active (renewal) -> grace -> on hold -> Free
//   active -> cancelled (access until the period ends) -> Free ; active -> Free (refund, revoke)

import type { PlayProduct, PlaySubscription } from "./play.ts";

export type PurchaseState = "active" | "grace" | "on_hold" | "cancelled" | "expired" | "refunded" | "revoked";

export type ProductKind = "subscription" | "pack";

export const PRODUCTS: Record<string, { kind: ProductKind }> = {
  pro_monthly: { kind: "subscription" },
  pro_yearly: { kind: "subscription" },
  max_monthly: { kind: "subscription" },
  max_yearly: { kind: "subscription" },
  slm_pack: { kind: "pack" },
};

/**
 * How long a phone keeps Pro or Max while Play retries a failed payment. Play's own grace period
 * length is set in the Play Console and is not in the API answer, so this is a ceiling: the
 * ON_HOLD notification ends it sooner, RECOVERED renews it, and nothing renews it silently.
 */
export const GRACE_ACCESS_DAYS = 7;

export interface Mapped {
  state: PurchaseState;
  expiresAt: Date | null;
}

export type Outcome = Mapped | { pending: true } | { ignore: true };

const DAY = 86_400_000;

/** What a subscription is, from what Google says it is right now. */
export function mapSubscription(s: PlaySubscription, now: Date): Outcome {
  const expiry = s.expiryTime;
  switch (s.state) {
    case "SUBSCRIPTION_STATE_ACTIVE":
      return { state: "active", expiresAt: expiry };
    case "SUBSCRIPTION_STATE_CANCELED":
      // Cancelled by the user: access until the paid period ends.
      return expiry && expiry > now ? { state: "cancelled", expiresAt: expiry } : { state: "expired", expiresAt: expiry };
    case "SUBSCRIPTION_STATE_IN_GRACE_PERIOD": {
      const from = expiry && expiry > now ? expiry : now;
      return { state: "grace", expiresAt: new Date(from.getTime() + GRACE_ACCESS_DAYS * DAY) };
    }
    case "SUBSCRIPTION_STATE_ON_HOLD":
    case "SUBSCRIPTION_STATE_PAUSED":
      return { state: "on_hold", expiresAt: expiry };
    case "SUBSCRIPTION_STATE_EXPIRED":
      return { state: "expired", expiresAt: expiry };
    case "SUBSCRIPTION_STATE_PENDING":
      return { pending: true };
    default:
      // PENDING_PURCHASE_CANCELED, or a state Google adds later: change nothing.
      return { ignore: true };
  }
}

export function mapProduct(p: PlayProduct): Outcome {
  if (p.state === "PURCHASED") return { state: "active", expiresAt: null };
  if (p.state === "PENDING") return { pending: true };
  return { state: "revoked", expiresAt: null }; // cancelled by Google or the user before it counted
}

// ---------------------------------------------------------------- Real-time developer notifications
export interface Rtdn {
  packageName?: string;
  testNotification?: unknown;
  subscriptionNotification?: { notificationType: number; purchaseToken: string; subscriptionId?: string };
  oneTimeProductNotification?: { notificationType: number; purchaseToken: string; sku?: string };
  voidedPurchaseNotification?: { purchaseToken: string; orderId?: string; productType?: number; refundType?: number };
}

/** Subscription notification types that end the entitlement for good, whatever the fetched state says. */
export const SUB_REVOKED = 12;
export const ONE_TIME_CANCELED = 2;
export const PRODUCT_TYPE_SUBSCRIPTION = 1;
