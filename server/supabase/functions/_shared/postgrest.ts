// The real Store: calls the fn_* SQL functions through PostgREST as the service role (S6-C3).
// No third-party client library: one fetch helper.

import { AppError } from "./errors.ts";
import type { AiState, CountResult, QuestionLogRow, RotateResult, SignInResult, Store } from "./store.ts";
import type { EntitlementInputs } from "./entitlement.ts";

export function postgrestStore(baseUrl: string, serviceKey: string, fetchFn: typeof fetch = fetch): Store {
  const headers: Record<string, string> = { apikey: serviceKey, "content-type": "application/json" };
  // Legacy service-role keys are JWTs and also go in Authorization; new sb_secret_ keys do not.
  if (serviceKey.startsWith("eyJ")) headers.authorization = `Bearer ${serviceKey}`;

  async function rpc<T>(name: string, args: Record<string, unknown>): Promise<T> {
    const res = await fetchFn(`${baseUrl}/rest/v1/rpc/${name}`, { method: "POST", headers, body: JSON.stringify(args) });
    if (!res.ok) {
      console.error("database call failed:", name, res.status); // never the body: it can echo arguments
      await res.body?.cancel();
      throw new AppError("Internal", "Something went wrong on our side.");
    }
    const text = await res.text();
    return (text ? JSON.parse(text) : null) as T;
  }

  return {
    signIn: (sid, sidVersion) => rpc<SignInResult>("fn_sign_in", { p_sid: sid, p_sid_version: sidVersion }),
    entitlementInputs: (sid) => rpc<EntitlementInputs | null>("fn_entitlement_inputs", { p_sid: sid }),
    issueRefresh: (sid, tokenHash, familyId, expires) =>
      rpc<void>("fn_refresh_issue", { p_sid: sid, p_token_hash: tokenHash, p_family: familyId, p_expires: expires.toISOString() }),
    rotateRefresh: (oldHash, newHash, expires) =>
      rpc<RotateResult>("fn_refresh_rotate", { p_old_hash: oldHash, p_new_hash: newHash, p_expires: expires.toISOString() }),
    rateHit: (sid, limit) => rpc<boolean>("fn_rate_hit", { p_sid: sid, p_limit: limit }),
    aiState: (sid, requestId) => rpc<AiState>("fn_ai_state", { p_sid: sid, p_request_id: requestId }),
    countUse: (sid, requestId, feature, purpose, limit) =>
      rpc<CountResult>("fn_count_use", { p_sid: sid, p_request_id: requestId, p_feature: feature, p_purpose: purpose, p_limit: limit }),
    logQuestion: (row: QuestionLogRow) =>
      rpc<void>("fn_log_question", {
        p: {
          maskedQuestion: row.maskedQuestion,
          actions: row.actions,
          workflowId: row.workflowId,
          replies: row.replies,
          success: row.success,
          rephrased: row.rephrased,
          language: row.language,
          appVersion: row.appVersion,
        },
      }),
    deleteAccount: (sid) => rpc<void>("fn_account_delete", { p_sid: sid }),
  };
}
