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
//
// Part C (billing and config publishing), each needed only by the function that uses it:
//   PUBSUB_AUDIENCE                 audience set on the Pub/Sub push subscription (the billing-rtdn URL)
//   PUBSUB_SERVICE_ACCOUNT_EMAIL    the service account the push subscription signs with
//   ADMIN_EMAILS                    comma list of admins who may publish config (Udit only, PP-D95)
//   CONFIG_TEST_KEY_ID / CONFIG_TEST_PRIVATE_KEY   dev key that signs the test channel (PKCS#8 base64)
//   CONFIG_PROD_KEY_ID / CONFIG_PROD_PRIVATE_KEY   prod key that signs the prod channel
//   GITHUB_TOKEN                    fine-grained token, contents:write on the site repo only
//   SITE_REPO                       owner/name of the site repo that serves config/v1/<channel>.json
//   SITE_BRANCH                     default main
// Part P13 B (the model relay), needed only by ai-converse:
//   ICA_ENDPOINT                    base URL in front of /chat-models (IBM ICA gateway; testing only, PP-D106)
//   ICA_API_KEY                     the ICA key (never in the app, the repo or a log)
//   ICA_MODEL                       the Haiku model id from GET /chat-models/models
// Provided by Supabase itself: SUPABASE_URL, SUPABASE_ANON_KEY, SUPABASE_SERVICE_ROLE_KEY.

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
  supabaseAnonKey: string | null;
  pubsubAudience: string | null;
  pubsubServiceAccount: string | null;
  adminEmails: string[];
  configKeys: Record<"test" | "prod", { keyId: string; privateKey: string } | null>;
  githubToken: string | null;
  siteRepo: string | null;
  siteBranch: string;
  icaEndpoint: string | null;
  icaApiKey: string | null;
  icaModel: string | null;
}

/** For the few secrets only one function needs: a clear failure, never the value. */
export function required<T>(value: T | null | undefined, name: string): T {
  if (value === null || value === undefined || value === "") {
    console.error("missing secret:", name);
    throw new AppError("Internal", "Server is not configured.");
  }
  return value;
}

const pair = (keyId?: string, privateKey?: string) => (keyId && privateKey ? { keyId, privateKey } : null);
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
    supabaseAnonKey: get("SUPABASE_ANON_KEY") ?? null,
    pubsubAudience: get("PUBSUB_AUDIENCE") ?? null,
    pubsubServiceAccount: get("PUBSUB_SERVICE_ACCOUNT_EMAIL") ?? null,
    adminEmails: list(get("ADMIN_EMAILS")).map((e) => e.toLowerCase()),
    configKeys: {
      test: pair(get("CONFIG_TEST_KEY_ID"), get("CONFIG_TEST_PRIVATE_KEY")),
      prod: pair(get("CONFIG_PROD_KEY_ID"), get("CONFIG_PROD_PRIVATE_KEY")),
    },
    githubToken: get("GITHUB_TOKEN") ?? null,
    siteRepo: get("SITE_REPO") ?? null,
    siteBranch: get("SITE_BRANCH") ?? "main",
    icaEndpoint: get("ICA_ENDPOINT") ?? null,
    icaApiKey: get("ICA_API_KEY") ?? null,
    icaModel: get("ICA_MODEL") ?? null,
  };
}
