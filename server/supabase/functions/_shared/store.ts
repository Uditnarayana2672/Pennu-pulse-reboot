// Everything the functions need from the database, as one small interface. The real one calls the
// SQL functions of migration 5 over PostgREST with the service role; tests use an in-memory copy.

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
}

export interface Store {
  signIn(sid: string, sidVersion: number): Promise<SignInResult>;
  entitlementInputs(sid: string): Promise<EntitlementInputs | null>;
  issueRefresh(sid: string, tokenHash: string, familyId: string, expires: Date): Promise<void>;
  rotateRefresh(oldHash: string, newHash: string, expires: Date): Promise<RotateResult>;
  rateHit(sid: string, limitPerMinute: number): Promise<boolean>;
  aiState(sid: string, requestId: string): Promise<AiState>;
  countUse(sid: string, requestId: string, feature: string, purpose: string, limit: number | null): Promise<CountResult>;
  logQuestion(row: QuestionLogRow): Promise<void>;
  deleteAccount(sid: string): Promise<void>;
}
