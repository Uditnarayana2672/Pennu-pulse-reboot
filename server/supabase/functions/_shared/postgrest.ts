// The real Store: calls the fn_* SQL functions through PostgREST as the service role (S6-C3).
// No third-party client library: one fetch helper.

import { AppError } from "./errors.ts";
import type { AiState, BillingResult, CountResult, PurchaseLookup, QuestionLogRow, RotateResult, SignInResult, Store } from "./store.ts";
import type { ConfigInputs } from "./config_build.ts";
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
    rateHit: (sid, limit, agent) =>
      agent
        ? rpc<boolean>("fn_reserve_agent_turn", { p_sid: sid, p_request_id: agent.requestId, p_cap: limit, p_version: agent.promptVersion })
        : rpc<boolean>("fn_rate_hit", { p_sid: sid, p_limit: limit }),
    aiState: (sid, requestId, agent) => rpc<AiState>(agent ? "fn_agent_state" : "fn_ai_state", { p_sid: sid, p_request_id: requestId }),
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
          promptVersion: row.promptVersion,
        },
      }),
    addTokens: (tokens) => rpc<void>("fn_add_tokens", { p_tokens: Math.round(tokens) }),
    deleteAccount: (sid) => rpc<void>("fn_account_delete", { p_sid: sid }),

    billingApply: (a) =>
      rpc<BillingResult>("fn_billing_apply", {
        p: {
          sid: a.sid,
          productId: a.productId,
          tokenHash: a.tokenHash,
          orderId: a.orderId,
          state: a.state,
          expiresAt: a.expiresAt?.toISOString() ?? null,
          acknowledged: a.acknowledged,
        },
      }),
    billingAcked: (tokenHash) => rpc<void>("fn_billing_acked", { p_token_hash: tokenHash }),
    purchaseLookup: (tokenHash) => rpc<PurchaseLookup | null>("fn_purchase_lookup", { p_token_hash: tokenHash }),
    userExists: (sid) => rpc<boolean>("fn_user_exists", { p_sid: sid }),
    rtdnSeen: (id) => rpc<boolean>("fn_rtdn_seen", { p_message_id: id }),
    rtdnMark: (id) => rpc<void>("fn_rtdn_mark", { p_message_id: id }),
    packForRefund: (sid) => rpc<{ orderId: string; tokenHash: string } | null>("fn_pack_for_refund", { p_sid: sid }),
    refundClaim: (sid, productId, orderId) => rpc<boolean>("fn_refund_claim", { p_sid: sid, p_product_id: productId, p_order_id: orderId }),
    refundRelease: (sid, productId) => rpc<void>("fn_refund_release", { p_sid: sid, p_product_id: productId }),
    refundDone: (sid, tokenHash) => rpc<void>("fn_refund_done", { p_sid: sid, p_token_hash: tokenHash }),

    configInputs: () => rpc<ConfigInputs>("fn_config_inputs", {}),
    configNextVersion: (channel, floor) => rpc<number>("fn_config_next_version", { p_channel: channel, p_floor: floor }),
    configRecord: (channel, version, matrixVersion, admin, sha256) =>
      rpc<void>("fn_config_record", {
        p_channel: channel,
        p_version: version,
        p_matrix_version: matrixVersion,
        p_admin: admin,
        p_sha: sha256,
      }),
  };
}
