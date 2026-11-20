// What every handler is given. index.ts wires the real thing; tests wire fakes.

import { importEntKey } from "./entitlement.ts";
import { type Env, loadEnv } from "./env.ts";
import { googleVerifier, type VerifyIdToken } from "./google.ts";
import { serviceAccountTokens } from "./google_auth.ts";
import { integrityVerifier, type VerifyIntegrity } from "./integrity.ts";
import { postgrestStore } from "./postgrest.ts";
import type { Relay } from "./relay.ts";
import { stubRelay } from "./relay.ts";
import type { Store } from "./store.ts";

export interface Deps {
  env: Env;
  store: Store;
  now: () => Date;
  verifyIdToken: VerifyIdToken;
  verifyIntegrity: VerifyIntegrity;
  entKey: () => Promise<CryptoKey>;
  relay: Relay;
}

let real: Deps | null = null;

/** Built once per function instance, from the function secrets. */
export function realDeps(): Deps {
  if (real) return real;
  const env = loadEnv();
  let key: Promise<CryptoKey> | null = null;
  real = {
    env,
    store: postgrestStore(env.supabaseUrl, env.serviceRoleKey),
    now: () => new Date(),
    verifyIdToken: googleVerifier({ clientIds: env.googleClientIds }),
    verifyIntegrity: integrityVerifier({
      packageNames: env.packageNames,
      requireRecognized: env.requireRecognized,
      accessToken: serviceAccountTokens(env.serviceAccountJson),
    }),
    entKey: () => (key ??= importEntKey(env.entPrivateKey)),
    relay: stubRelay,
  };
  return real;
}
