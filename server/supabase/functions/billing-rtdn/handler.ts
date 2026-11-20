// POST from a Pub/Sub push subscription: Play's real-time developer notifications.   (LLD 14 §5)
// The notification only says "something changed for this purchase token". We then ASK GOOGLE for
// the current state and record that, so a late, early, repeated or reordered notification always
// ends in the right state. Only revoke and refund notifications force a final state: Google's
// answer after those looks like a plain expiry.
//
// Answers 200 for everything we understood or can safely ignore (Pub/Sub retries anything else),
// and 5xx when Google or the database failed, so Pub/Sub tries again.

import {
  type Mapped,
  mapProduct,
  mapSubscription,
  ONE_TIME_CANCELED,
  PRODUCT_TYPE_SUBSCRIPTION,
  PRODUCTS,
  type Rtdn,
  SUB_REVOKED,
} from "../_shared/billing.ts";
import { applyPurchase } from "../_shared/billing_apply.ts";
import { fromB64, fromUtf8, sha256Hex } from "../_shared/bytes.ts";
import type { Deps } from "../_shared/deps.ts";
import { json, readJson, requirePost, str } from "../_shared/errors.ts";
import { AppError } from "../_shared/errors.ts";
import { bearer } from "../_shared/session.ts";

type Handled = "duplicate" | "test" | "ignored" | "no_user" | "pending" | "applied";

export async function handle(req: Request, d: Deps): Promise<Response> {
  requirePost(req);
  await d.verifyPush(bearer(req));

  const body = await readJson(req, 64 * 1024);
  const message = body.message as { data?: unknown; messageId?: unknown } | undefined;
  if (!message || typeof message.messageId !== "string" || typeof message.data !== "string") {
    throw new AppError("BadRequest", "Not a Pub/Sub push.");
  }
  const messageId = str(message as Record<string, unknown>, "messageId", 128);

  if (await d.store.rtdnSeen(messageId)) return json({ status: "duplicate" satisfies Handled });

  let n: Rtdn;
  try {
    n = JSON.parse(fromUtf8(fromB64(message.data as string))) as Rtdn;
  } catch {
    return json({ status: "ignored" satisfies Handled }); // not ours; retrying would not help
  }
  if (n.packageName && !d.env.packageNames.includes(n.packageName)) return json({ status: "ignored" satisfies Handled });

  const status = await process(d, n);
  await d.store.rtdnMark(messageId); // only after success, so a failed attempt is retried
  return json({ status });
}

async function process(d: Deps, n: Rtdn): Promise<Handled> {
  if (n.testNotification) return "test";

  if (n.subscriptionNotification) {
    const { notificationType, purchaseToken } = n.subscriptionNotification;
    return await fromSubscription(d, purchaseToken, notificationType === SUB_REVOKED ? "revoked" : null);
  }
  if (n.oneTimeProductNotification) {
    const { notificationType, purchaseToken, sku } = n.oneTimeProductNotification;
    if (!sku) return "ignored";
    return await fromProduct(d, sku, purchaseToken, notificationType === ONE_TIME_CANCELED);
  }
  if (n.voidedPurchaseNotification) {
    const { purchaseToken, productType } = n.voidedPurchaseNotification;
    const existing = await d.store.purchaseLookup(await sha256Hex(purchaseToken));
    if (existing) {
      return existing.productId === "slm_pack"
        ? await fromProduct(d, "slm_pack", purchaseToken, false, "refunded")
        : await fromSubscription(d, purchaseToken, "refunded");
    }
    return productType === PRODUCT_TYPE_SUBSCRIPTION ? await fromSubscription(d, purchaseToken, "refunded") : "ignored";
  }
  return "ignored";
}

type Force = "revoked" | "refunded" | null;

async function fromSubscription(d: Deps, token: string, force: Force): Promise<Handled> {
  const sub = await d.play.getSubscription(token);
  if (!sub || PRODUCTS[sub.productId]?.kind !== "subscription") return "ignored";
  const sid = await owner(d, token, sub.obfuscatedAccountId);
  if (sid === null) return "no_user";
  if (sid === false) return "ignored";

  let outcome = mapSubscription(sub, d.now());
  if (force) outcome = { state: force, expiresAt: d.now() };
  return await record(d, sid, sub.productId, token, sub.orderId, sub.acknowledged, outcome);
}

async function fromProduct(d: Deps, productId: string, token: string, canceled: boolean, force: Force = null): Promise<Handled> {
  if (PRODUCTS[productId]?.kind !== "pack") return "ignored";
  const p = await d.play.getProduct(productId, token);
  if (!p) return "ignored";
  const sid = await owner(d, token, p.obfuscatedAccountId);
  if (sid === null) return "no_user";
  if (sid === false) return "ignored";

  let outcome = mapProduct(p);
  if (force) outcome = { state: force, expiresAt: null };
  else if (canceled && !("pending" in outcome)) outcome = { state: "revoked", expiresAt: null };
  return await record(d, sid, productId, token, p.orderId, p.acknowledged, outcome);
}

/**
 * Whose purchase is it? The user we already recorded it for, else the account id the phone put on
 * the purchase (the sid). null = that user has not signed in on our server yet; the phone's
 * restore will pick the purchase up. false = the purchase belongs to someone else: ignore.
 */
async function owner(d: Deps, token: string, obfuscated: string | null): Promise<string | null | false> {
  const known = await d.store.purchaseLookup(await sha256Hex(token));
  if (known) return obfuscated && obfuscated !== known.sid ? false : known.sid;
  if (!obfuscated || !(await d.store.userExists(obfuscated))) return null;
  return obfuscated;
}

async function record(
  d: Deps,
  sid: string,
  productId: string,
  token: string,
  orderId: string | null,
  acknowledged: boolean,
  outcome: Mapped | { pending: true } | { ignore: true },
): Promise<Handled> {
  if ("pending" in outcome) return "pending";
  if ("ignore" in outcome) return "ignored";
  const r = await applyPurchase(d, { sid, productId, token, orderId, acknowledged, outcome });
  return r.status === "ok" ? "applied" : r.status === "no_user" ? "no_user" : "ignored";
}
