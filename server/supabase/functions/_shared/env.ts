// Secrets and settings, read from Supabase function secrets (S6-C18). Nothing is ever written to
// the repository, a log or the app. Set with: supabase secrets set NAME=value
//
//   SID_SECRET_V1                   random 32+ bytes; scrambles the Google user number into the sid
//   SESSION_JWT_SECRET              random 32+ bytes; signs the 15-minute session token (HS256)
//   ENT_PRIVATE_KEY                 PKCS#8 base64 of the entitlement ECDSA P-256 key (its OWN pair,
//                                   not the config key); make it with the config signer:
//                                   keygen --keyId ent-1
//   ENT_KEY_ID                      e.g. ent-1 (must start with "ent-")
//   GOOGLE_CLIENT_IDS               comma list: the web (server) client id and Android client id(s)
//   ANDROID_PACKAGE_NAMES           comma list, default app.pennypulse
//   GOOGLE_SERVICE_ACCOUNT_JSON     service account key JSON (Play Integrity and, in part C, Play API)
//   INTEGRITY_REQUIRE_RECOGNIZED    "true" (default): app must be Play-recognised. Set "false" only
//                                   on a test project where sideloaded debug builds must sign in.
// Provided by Supabase itself: SUPABASE_URL, SUPABASE_SERVICE_ROLE_KEY.

import { AppError } from "./errors.ts";

export interface Env {
  sidSecret: string;
  sidVersion: number;
  sessionSecret: string;
  entPrivateKey: string;
  entKeyId: string;
  googleClientIds: string[];
  packageNames: string[];
  serviceAccountJson: string | null;
  requireRecognized: boolean;
  rateLimitPerMinute: number;
  supabaseUrl: string;
  serviceRoleKey: string;
}

const list = (v: string | undefined): string[] => (v ?? "").split(",").map((s) => s.trim()).filter(Boolean);

export function loadEnv(get: (k: string) => string | undefined = (k) => Deno.env.get(k)): Env {
  const need = (k: string): string => {
    const v = get(k);
    if (!v) {
      console.error("missing secret:", k); // the name only
      throw new AppError("Internal", "Server is not configured.");
    }
    return v;
  };
  const keyId = need("ENT_KEY_ID");
  if (!keyId.startsWith("ent-")) throw new AppError("Internal", "Server is not configured.");
  return {
    sidSecret: need("SID_SECRET_V1"),
    sidVersion: 1,
    sessionSecret: need("SESSION_JWT_SECRET"),
    entPrivateKey: need("ENT_PRIVATE_KEY"),
    entKeyId: keyId,
    googleClientIds: list(need("GOOGLE_CLIENT_IDS")),
    packageNames: list(get("ANDROID_PACKAGE_NAMES") ?? "app.pennypulse"),
    serviceAccountJson: get("GOOGLE_SERVICE_ACCOUNT_JSON") ?? null,
    requireRecognized: (get("INTEGRITY_REQUIRE_RECOGNIZED") ?? "true") !== "false",
    rateLimitPerMinute: Number(get("RATE_LIMIT_PER_MINUTE") ?? "10"),
    supabaseUrl: need("SUPABASE_URL"),
    serviceRoleKey: need("SUPABASE_SERVICE_ROLE_KEY"),
  };
}
