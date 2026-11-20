// Google Play Developer API (androidpublisher v3), only the calls the server needs (S6-C5):
// read a purchase, acknowledge it, refund an order. The server never trusts what the phone says.

import { AppError } from "./errors.ts";
import type { AccessTokenProvider } from "./google_auth.ts";

export const PLAY_SCOPE = "https://www.googleapis.com/auth/androidpublisher";
const BASE = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications";

export interface PlaySubscription {
  productId: string;
  state: string; // SUBSCRIPTION_STATE_ACTIVE, _CANCELED, _IN_GRACE_PERIOD, _ON_HOLD, _PAUSED, _EXPIRED, _PENDING ...
  expiryTime: Date | null;
  orderId: string | null;
  acknowledged: boolean;
  obfuscatedAccountId: string | null;
}

export interface PlayProduct {
  productId: string;
  state: "PURCHASED" | "CANCELED" | "PENDING";
  orderId: string | null;
  acknowledged: boolean;
  obfuscatedAccountId: string | null;
}

export interface PlayClient {
  /** null = Google does not know this token (wrong, forged, or for another app). */
  getSubscription(token: string): Promise<PlaySubscription | null>;
  getProduct(productId: string, token: string): Promise<PlayProduct | null>;
  acknowledgeSubscription(productId: string, token: string): Promise<void>;
  acknowledgeProduct(productId: string, token: string): Promise<void>;
  /** orders.refund with revoke = true: the money goes back and the entitlement is taken away. */
  refundOrder(orderId: string): Promise<void>;
}

export function googlePlayClient(opts: { packageName: string; accessToken: AccessTokenProvider; fetchFn?: typeof fetch }): PlayClient {
  const fetchFn = opts.fetchFn ?? fetch;
  const app = `${BASE}/${encodeURIComponent(opts.packageName)}`;

  async function call(method: "GET" | "POST", url: string, body?: unknown): Promise<Response> {
    const res = await fetchFn(url, {
      method,
      headers: { authorization: `Bearer ${await opts.accessToken(PLAY_SCOPE)}`, "content-type": "application/json" },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
    return res;
  }
  const notFound = (s: number) => s === 400 || s === 404 || s === 410;
  const fail = async (res: Response, what: string): Promise<never> => {
    await res.body?.cancel();
    console.error("play api failed:", what, res.status); // status only, never the body or a token
    throw new AppError("Internal", "Could not reach Google Play.");
  };

  return {
    async getSubscription(token) {
      const res = await call("GET", `${app}/purchases/subscriptionsv2/tokens/${encodeURIComponent(token)}`);
      if (notFound(res.status)) {
        await res.body?.cancel();
        return null;
      }
      if (!res.ok) return fail(res, "subscriptionsv2.get");
      const b = await res.json() as {
        subscriptionState?: string;
        latestOrderId?: string;
        acknowledgementState?: string;
        lineItems?: { productId?: string; expiryTime?: string }[];
        externalAccountIdentifiers?: { obfuscatedExternalAccountId?: string };
      };
      const item = b.lineItems?.[0];
      if (!item?.productId || !b.subscriptionState) return null;
      return {
        productId: item.productId,
        state: b.subscriptionState,
        expiryTime: item.expiryTime ? new Date(item.expiryTime) : null,
        orderId: b.latestOrderId ?? null,
        acknowledged: b.acknowledgementState === "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
        obfuscatedAccountId: b.externalAccountIdentifiers?.obfuscatedExternalAccountId ?? null,
      };
    },

    async getProduct(productId, token) {
      const res = await call("GET", `${app}/purchases/products/${encodeURIComponent(productId)}/tokens/${encodeURIComponent(token)}`);
      if (notFound(res.status)) {
        await res.body?.cancel();
        return null;
      }
      if (!res.ok) return fail(res, "products.get");
      const b = await res.json() as {
        purchaseState?: number;
        orderId?: string;
        acknowledgementState?: number;
        obfuscatedExternalAccountId?: string;
      };
      return {
        productId,
        state: b.purchaseState === 0 ? "PURCHASED" : b.purchaseState === 1 ? "CANCELED" : "PENDING",
        orderId: b.orderId ?? null,
        acknowledged: b.acknowledgementState === 1,
        obfuscatedAccountId: b.obfuscatedExternalAccountId ?? null,
      };
    },

    async acknowledgeSubscription(productId, token) {
      const res = await call(
        "POST",
        `${app}/purchases/subscriptions/${encodeURIComponent(productId)}/tokens/${encodeURIComponent(token)}:acknowledge`,
        {},
      );
      if (!res.ok) await fail(res, "subscriptions.acknowledge");
      await res.body?.cancel();
    },

    async acknowledgeProduct(productId, token) {
      const res = await call(
        "POST",
        `${app}/purchases/products/${encodeURIComponent(productId)}/tokens/${encodeURIComponent(token)}:acknowledge`,
        {},
      );
      if (!res.ok) await fail(res, "products.acknowledge");
      await res.body?.cancel();
    },

    async refundOrder(orderId) {
      const res = await call("POST", `${app}/orders/${encodeURIComponent(orderId)}:refund?revoke=true`);
      if (!res.ok) await fail(res, "orders.refund");
      await res.body?.cancel();
    },
  };
}
