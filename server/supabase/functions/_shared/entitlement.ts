// The signed entitlement token (S6-C6): same envelope and algorithm as the signed config
// (ECDSA P-256 / SHA-256, DER signature) but its own key pair, keyId "ent-...".

import { b64, fromB64, rawToDer, utf8 } from "./bytes.ts";

export const OFFLINE_GRACE_DAYS = 7;
export const TOKEN_VERSION = 1;

export type GrantSource = "plan" | "pack" | "override" | "campaign";

export interface Grant {
  key: string;
  source: GrantSource;
  limit: number | null; // uses a month; null = no limit
  validUntil: string | null; // ISO instant; null = until the plan or pack ends
}

export interface EntitlementPayload {
  v: number;
  sid: string;
  plan: string;
  packs: string[];
  grants: Grant[];
  matrixVersion: number;
  validUntil: string | null; // when the plan period ends (null for Free)
  offlineGraceUntil: string; // the phone trusts this token offline until here
  serverTime: string;
}

export interface Envelope {
  keyId: string;
  payload: string;
  signature: string;
}

interface FeatureRow {
  key: string;
  enabled: boolean;
  limit: number | null;
}

/** What fn_entitlement_inputs returns (migration 5). */
export interface EntitlementInputs {
  serverTime: string;
  sid: string;
  plan: string;
  planValidUntil: string | null;
  matrixVersion: number;
  planFeatures: FeatureRow[];
  packs: { plan: string; features: FeatureRow[] }[];
  overrides: { key: string; source: GrantSource; limit: number | null; validUntil: string | null }[];
  campaigns: { key: string; limit: number | null; validUntil: string }[];
}

/** Turns the database view of one user into the token contents. Pure: no clock, no I/O. */
export function buildEntitlement(i: EntitlementInputs): EntitlementPayload {
  const server = new Date(i.serverTime);
  const grants: Grant[] = [];
  for (const f of i.planFeatures) {
    if (f.enabled) grants.push({ key: f.key, source: "plan", limit: f.limit, validUntil: i.planValidUntil });
  }
  for (const p of i.packs) {
    for (const f of p.features) {
      if (f.enabled) grants.push({ key: f.key, source: "pack", limit: f.limit, validUntil: null });
    }
  }
  for (const c of i.campaigns) grants.push({ key: c.key, source: "campaign", limit: c.limit, validUntil: c.validUntil });
  for (const o of i.overrides) grants.push({ key: o.key, source: o.source, limit: o.limit, validUntil: o.validUntil });
  return {
    v: TOKEN_VERSION,
    sid: i.sid,
    plan: i.plan,
    packs: i.packs.map((p) => p.plan),
    grants,
    matrixVersion: i.matrixVersion,
    validUntil: i.planValidUntil,
    offlineGraceUntil: new Date(server.getTime() + OFFLINE_GRACE_DAYS * 86_400_000).toISOString(),
    serverTime: server.toISOString(),
  };
}

const PRECEDENCE: GrantSource[] = ["override", "campaign", "plan", "pack"];

/**
 * The grant that decides a feature for a user: user override, then campaign, then the plan, then a
 * bought pack (LLD 05 §2, PP-D31). Null means the feature is not included (locked).
 */
export function pickGrant(grants: Grant[], key: string): Grant | null {
  for (const source of PRECEDENCE) {
    const g = grants.find((x) => x.key === key && x.source === source);
    if (g) return g;
  }
  return null;
}

export function importEntKey(pkcs8Base64: string): Promise<CryptoKey> {
  return crypto.subtle.importKey("pkcs8", fromB64(pkcs8Base64.trim()), { name: "ECDSA", namedCurve: "P-256" }, false, ["sign"]);
}

export async function signEnvelope(payload: object, keyId: string, key: CryptoKey): Promise<Envelope> {
  const bytes = utf8(JSON.stringify(payload));
  const raw = new Uint8Array(await crypto.subtle.sign({ name: "ECDSA", hash: "SHA-256" }, key, bytes));
  return { keyId, payload: b64(bytes), signature: b64(rawToDer(raw)) };
}
