// Everything the functions need from the database, as one small interface. The real one calls the
// SQL functions of migration 5 over PostgREST with the service role; tests use an in-memory copy.

import type { PurchaseState } from "./billing.ts";
import type { ConfigInputs } from "./config_build.ts";
import type { EntitlementInputs } from "./entitlement.ts";

export interface SignInResult {
  sid: string;
  plan: string;
}

export type RotateResult = { status: "ok"; sid: string } | { status: "unknown" | "expired" | "reused" };

export interface AiState {
  requestState: "new" | "open" | "closed";
  used: number;
  resetsOn: string; // YYYY-MM-DD, first day of next month (India time)
  circuitOpen: boolean;
  dailyUsed: number;
  dailyCap: number | null;
  /** Provider tokens spent today (India day), across all users. */
  tokensToday: number;
  tokenCap: number | null;
}

export interface CountResult {
  counted: boolean;
  status: "counted" | "repeat" | "over_limit" | "closed";
  used: number | null;
}

export interface QuestionLogRow {
  maskedQuestion: string;
  actions: unknown[];
  workflowId: string | null;
  replies: string[];
  success: boolean;
  rephrased: boolean;
  language: string | null;
  appVersion: string | null;
  promptVersion: string | null;
}

export interface BillingApply {
  sid: string;
  productId: string;
  tokenHash: string;
  orderId: string | null;
  state: PurchaseState;
  expiresAt: Date | null;
  acknowledged: boolean;
}

export type BillingResult =
  | { status: "ok"; state: PurchaseState; plan: string; planValidUntil: string | null; matrixVersion: number | null }
  | { status: "no_user" }
  | { status: "owned_by_other" };

export interface PurchaseLookup {
  sid: string;
  productId: string;
  state: PurchaseState;
  orderId: string | null;
  acknowledged: boolean;
}

export interface Store {
  signIn(sid: string, sidVersion: number): Promise<SignInResult>;
  entitlementInputs(sid: string): Promise<EntitlementInputs | null>;
  issueRefresh(sid: string, tokenHash: string, familyId: string, expires: Date): Promise<void>;
  rotateRefresh(oldHash: string, newHash: string, expires: Date): Promise<RotateResult>;
  rateHit(sid: string, limit: number, agent?: { requestId: string; promptVersion: string }): Promise<boolean>;
  aiState(sid: string, requestId: string, agent?: boolean): Promise<AiState>;
  countUse(sid: string, requestId: string, feature: string, purpose: string, limit: number | null): Promise<CountResult>;
  logQuestion(row: QuestionLogRow): Promise<void>;
  addTokens(tokens: number): Promise<void>;
  deleteAccount(sid: string): Promise<void>;

  // part C: purchases
  billingApply(a: BillingApply): Promise<BillingResult>;
  billingAcked(tokenHash: string): Promise<void>;
  purchaseLookup(tokenHash: string): Promise<PurchaseLookup | null>;
  userExists(sid: string): Promise<boolean>;
  rtdnSeen(messageId: string): Promise<boolean>;
  rtdnMark(messageId: string): Promise<void>;
  packForRefund(sid: string): Promise<{ orderId: string; tokenHash: string } | null>;
  refundClaim(sid: string, productId: string, orderId: string): Promise<boolean>;
  refundRelease(sid: string, productId: string): Promise<void>;
  refundDone(sid: string, tokenHash: string): Promise<void>;

  // part C: config publishing
  configInputs(): Promise<ConfigInputs>;
  configNextVersion(channel: string, floor: number): Promise<number>;
  configRecord(channel: string, version: number, matrixVersion: number, admin: string, sha256: string): Promise<void>;
}
