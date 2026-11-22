// Play Integrity verifier (S6-C10, FC-100). Google decodes the token for us
// (playintegrity.googleapis.com ... :decodeIntegrityToken); we then check the verdict.
//
// The app binds every token to the request it protects, so a token cannot be replayed on another:
//   auth-exchange : binding = base64url(SHA-256(Google ID token))
//   ai-converse   : binding = base64url(SHA-256(requestId + ":" + purpose))
// The app puts the binding in the nonce (classic request) or requestHash (standard request).

import { AppError } from "./errors.ts";
import type { AccessTokenProvider } from "./google_auth.ts";

const SCOPE = "https://www.googleapis.com/auth/playintegrity";
const MAX_AGE_MS = 5 * 60_000;

/** Google may hand a nonce back padded or in the standard alphabet; the same bytes must compare equal. */
const canonical = (s: string): string => s.replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");

export type VerifyIntegrity = (integrityToken: string, expectedBinding: string) => Promise<void>;

interface Verdict {
  requestDetails?: { requestPackageName?: string; nonce?: string; requestHash?: string; timestampMillis?: string };
  appIntegrity?: { appRecognitionVerdict?: string; packageName?: string };
  deviceIntegrity?: { deviceRecognitionVerdict?: string[] };
}

export interface IntegrityOptions {
  packageNames: string[];
  requireRecognized: boolean;
  accessToken: AccessTokenProvider;
  fetchFn?: typeof fetch;
  now?: () => Date;
}

export function integrityVerifier(opts: IntegrityOptions): VerifyIntegrity {
  const fetchFn = opts.fetchFn ?? fetch;
  const now = opts.now ?? (() => new Date());
  return async (integrityToken, expectedBinding) => {
    // Only the name of the failed check is logged, never the token or its contents.
    const fail = (why: string) => {
      console.error("integrity refused:", why);
      return new AppError("IntegrityFailed", "This device or app could not be verified.");
    };
    const pkg = opts.packageNames[0];
    const res = await fetchFn(`https://playintegrity.googleapis.com/v1/${pkg}:decodeIntegrityToken`, {
      method: "POST",
      headers: { authorization: `Bearer ${await opts.accessToken(SCOPE)}`, "content-type": "application/json" },
      body: JSON.stringify({ integrity_token: integrityToken }),
    });
    if (res.status >= 500) throw new AppError("Internal", "Could not reach Google.");
    if (!res.ok) throw fail(`decode http ${res.status}`); // Google could not decode it: not a token for this app
    const body = await res.json() as { tokenPayloadExternal?: Verdict };
    const v = body.tokenPayloadExternal;
    if (!v) throw fail("no verdict");

    const d = v.requestDetails;
    if (!d?.requestPackageName || !opts.packageNames.includes(d.requestPackageName)) throw fail("package");
    const got = d.nonce ?? d.requestHash ?? "";
    if (canonical(got) !== canonical(expectedBinding)) {
      // The binding is a hash, not a secret; its length and first characters show how the two differ.
      console.error(
        `integrity binding differs: got len=${got.length} head=${got.slice(0, 6)}, want len=${expectedBinding.length} head=${
          expectedBinding.slice(0, 6)
        }`,
      );
      throw fail("binding");
    }
    const stamp = Number(d.timestampMillis);
    if (!Number.isFinite(stamp) || Math.abs(now().getTime() - stamp) > MAX_AGE_MS) throw fail("too old");

    if (!v.deviceIntegrity?.deviceRecognitionVerdict?.includes("MEETS_DEVICE_INTEGRITY")) throw fail("device");
    if (opts.requireRecognized && v.appIntegrity?.appRecognitionVerdict !== "PLAY_RECOGNIZED") throw fail("app not recognised");
  };
}
