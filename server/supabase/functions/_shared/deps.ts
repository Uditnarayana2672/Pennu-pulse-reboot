// What every handler is given. index.ts wires the real thing; tests wire fakes.

import { supabaseAdminVerifier, type VerifyAdmin } from "./admin.ts";
import type { BaseConfig, Channel } from "./config_build.ts";
import { type ConfigSigner, configSigner } from "./config_sign.ts";
import { importEntKey } from "./entitlement.ts";
import { type Env, loadEnv, required } from "./env.ts";
import { googleJwtVerifier, googleVerifier, type VerifyIdToken } from "./google.ts";
import { serviceAccountTokens } from "./google_auth.ts";
import { integrityVerifier, type VerifyIntegrity } from "./integrity.ts";
import { AppError } from "./errors.ts";
import { googlePlayClient, type PlayClient } from "./play.ts";
import { postgrestStore } from "./postgrest.ts";
import { icaHaiku } from "./model/ica_haiku.ts";
import type { ModelProvider } from "./model/provider.ts";
import { modelRelay, type Relay } from "./relay.ts";
import { githubSite, type SitePublisher } from "./site.ts";
import type { Store } from "./store.ts";

export interface Deps {
  env: Env;
  store: Store;
  now: () => Date;
  verifyIdToken: VerifyIdToken;
  verifyIntegrity: VerifyIntegrity;
  entKey: () => Promise<CryptoKey>;
  relay: Relay;
  // part C
  play: PlayClient;
  /** Checks the Pub/Sub push (a Google-signed token from our push service account). */
  verifyPush: (token: string) => Promise<void>;
  verifyAdmin: VerifyAdmin;
  site: SitePublisher;
  configSigner: (channel: Channel) => Promise<ConfigSigner>;
  baseConfig: (channel: Channel) => BaseConfig;
}

let real: Deps | null = null;

/**
 * The model relay over the ICA adapter (S7-C3). [templateWorkflows] come from the base config, which only ai-converse
 * bundles (see ai-converse/index.ts), so the other functions do not carry it. The provider is built on first use: a
 * missing ICA secret fails that call with "Server is not configured", never another function.
 */
export function realRelay(env: Env, templateWorkflows: ReadonlySet<string>): Relay {
  let provider: ModelProvider | null = null;
  return modelRelay({
    provider: () =>
      provider ??= icaHaiku({
        endpoint: required(env.icaEndpoint, "ICA_ENDPOINT"),
        apiKey: required(env.icaApiKey, "ICA_API_KEY"),
        model: required(env.icaModel, "ICA_MODEL"),
      }),
    templateWorkflows,
  });
}

const siteOptions = (env: Env) => ({
  token: required(env.githubToken, "GITHUB_TOKEN"),
  repo: required(env.siteRepo, "SITE_REPO"),
  branch: env.siteBranch,
});

/** Pub/Sub signs each push with an OIDC token: audience = our URL, email = the push service account. */
export function pubsubPushVerifier(audience: string, serviceAccountEmail: string, opts: { fetchFn?: typeof fetch; now?: () => Date } = {}) {
  const verify = googleJwtVerifier({ clientIds: [audience], ...opts });
  return async (token: string): Promise<void> => {
    const claims = await verify(token);
    if (claims.email !== serviceAccountEmail || claims.email_verified !== true) throw new AppError("Unauthorized", "Not from Pub/Sub.");
  };
}

/** Built once per function instance, from the function secrets. */
export function realDeps(): Deps {
  if (real) return real;
  const env = loadEnv();
  let key: Promise<CryptoKey> | null = null;
  const accessToken = serviceAccountTokens(env.serviceAccountJson);
  const signers: Partial<Record<Channel, Promise<ConfigSigner>>> = {};
  let push: ((token: string) => Promise<void>) | null = null;
  real = {
    env,
    store: postgrestStore(env.supabaseUrl, env.serviceRoleKey),
    now: () => new Date(),
    verifyIdToken: googleVerifier({ clientIds: env.googleClientIds }),
    verifyIntegrity: integrityVerifier({
      packageNames: env.packageNames,
      requireRecognized: env.requireRecognized,
      accessToken,
    }),
    entKey: () => (key ??= importEntKey(env.entPrivateKey)),
    relay: realRelay(env, new Set()),
    play: googlePlayClient({ packageName: env.packageNames[0], accessToken }),
    verifyPush: (token) => {
      push ??= pubsubPushVerifier(
        required(env.pubsubAudience, "PUBSUB_AUDIENCE"),
        required(env.pubsubServiceAccount, "PUBSUB_SERVICE_ACCOUNT_EMAIL"),
      );
      return push(token);
    },
    verifyAdmin: (req) =>
      supabaseAdminVerifier({
        url: env.supabaseUrl,
        anonKey: required(env.supabaseAnonKey, "SUPABASE_ANON_KEY"),
        adminEmails: env.adminEmails,
      })(req),
    site: {
      current: (c) => githubSite(siteOptions(env)).current(c),
      put: (c, content, sha, msg) => githubSite(siteOptions(env)).put(c, content, sha, msg),
    },
    configSigner: (channel) => {
      const k = required(env.configKeys[channel], `CONFIG_${channel.toUpperCase()}_KEY_ID / _PRIVATE_KEY`);
      return (signers[channel] ??= configSigner(k.keyId, k.privateKey));
    },
    baseConfig: () => {
      throw new AppError("Internal", "Base config is only available to config-publish."); // see config-publish/index.ts
    },
  };
  return real;
}
