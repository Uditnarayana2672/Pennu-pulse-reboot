// Google ID-token verifier (LLD 14 §3): signature with Google's published keys, issuer, audience
// = our client ids, expiry. Only the Google user number (sub) is used; email and name are never read.

import { fromB64, fromUtf8, utf8 } from "./bytes.ts";
import { AppError } from "./errors.ts";

export const GOOGLE_CERTS_URL = "https://www.googleapis.com/oauth2/v3/certs";
const ISSUERS = ["accounts.google.com", "https://accounts.google.com"];
const CLOCK_SKEW_MS = 60_000;

interface Jwk extends JsonWebKey {
  kid?: string;
}

export interface GoogleVerifierOptions {
  clientIds: string[];
  fetchFn?: typeof fetch;
  now?: () => Date;
}

export type VerifyIdToken = (idToken: string) => Promise<{ sub: string }>;

export interface GoogleClaims {
  iss?: string;
  aud?: string;
  exp?: number;
  sub?: string;
  email?: string;
  email_verified?: boolean;
}

/** The sign-in check: our client ids as audience, only the user number is used. */
export function googleVerifier(opts: GoogleVerifierOptions): VerifyIdToken {
  const verify = googleJwtVerifier(opts);
  return async (idToken) => {
    const claims = await verify(idToken);
    if (!claims.sub) throw new AppError("Unauthorized", "Google sign-in could not be verified.");
    return { sub: claims.sub };
  };
}

/** Any Google-signed JWT (RS256, Google's published keys) with one of `clientIds` as audience. */
export function googleJwtVerifier(opts: GoogleVerifierOptions): (token: string) => Promise<GoogleClaims> {
  const fetchFn = opts.fetchFn ?? fetch;
  const now = opts.now ?? (() => new Date());
  let cache: { keys: Jwk[]; until: number } | null = null;

  async function keys(force: boolean): Promise<Jwk[]> {
    if (!force && cache && cache.until > now().getTime()) return cache.keys;
    const res = await fetchFn(GOOGLE_CERTS_URL);
    if (!res.ok) throw new AppError("Internal", "Could not reach Google.");
    const body = await res.json() as { keys?: Jwk[] };
    cache = { keys: body.keys ?? [], until: now().getTime() + 60 * 60_000 };
    return cache.keys;
  }

  return async (idToken: string) => {
    const bad = () => new AppError("Unauthorized", "Google sign-in could not be verified.");
    const parts = idToken.split(".");
    if (parts.length !== 3) throw bad();
    let header: { alg?: string; kid?: string };
    let claims: GoogleClaims;
    try {
      header = JSON.parse(fromUtf8(fromB64(parts[0])));
      claims = JSON.parse(fromUtf8(fromB64(parts[1])));
    } catch {
      throw bad();
    }
    if (header.alg !== "RS256" || !header.kid) throw bad();

    let jwk = (await keys(false)).find((k) => k.kid === header.kid);
    if (!jwk) jwk = (await keys(true)).find((k) => k.kid === header.kid); // Google rotated its keys
    if (!jwk) throw bad();

    const key = await crypto.subtle.importKey(
      "jwk",
      { ...jwk, alg: "RS256", ext: true },
      { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
      false,
      ["verify"],
    );
    const ok = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", key, fromB64(parts[2]), utf8(`${parts[0]}.${parts[1]}`));
    if (!ok) throw bad();

    if (!claims.iss || !ISSUERS.includes(claims.iss)) throw bad();
    if (!claims.aud || !opts.clientIds.includes(claims.aud)) throw bad();
    if (typeof claims.exp !== "number" || claims.exp * 1000 + CLOCK_SKEW_MS <= now().getTime()) throw bad();
    return claims;
  };
}
