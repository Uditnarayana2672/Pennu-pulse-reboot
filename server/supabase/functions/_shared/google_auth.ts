// OAuth access token for a Google service account (JWT bearer flow). Used for the Play Integrity
// decode here, and by the Play Developer API in part C. The key lives only in the function secret.

import { b64url, fromB64, utf8 } from "./bytes.ts";
import { AppError } from "./errors.ts";

interface ServiceAccount {
  client_email: string;
  private_key: string;
  token_uri?: string;
}

export type AccessTokenProvider = (scope: string) => Promise<string>;

export function serviceAccountTokens(
  json: string | null,
  fetchFn: typeof fetch = fetch,
  now: () => Date = () => new Date(),
): AccessTokenProvider {
  const cache = new Map<string, { token: string; until: number }>();
  return async (scope: string) => {
    const hit = cache.get(scope);
    if (hit && hit.until > now().getTime()) return hit.token;
    if (!json) throw new AppError("Internal", "Server is not configured.");
    const sa = JSON.parse(json) as ServiceAccount;
    const pem = sa.private_key.replace(/-----[A-Z ]+-----/g, "").replace(/\s+/g, "");
    const key = await crypto.subtle.importKey("pkcs8", fromB64(pem), { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
    const iat = Math.floor(now().getTime() / 1000);
    const tokenUri = sa.token_uri ?? "https://oauth2.googleapis.com/token";
    const head = b64url(utf8(JSON.stringify({ alg: "RS256", typ: "JWT" })));
    const claims = b64url(utf8(JSON.stringify({ iss: sa.client_email, scope, aud: tokenUri, iat, exp: iat + 3600 })));
    const sig = new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, utf8(`${head}.${claims}`)));
    const res = await fetchFn(tokenUri, {
      method: "POST",
      headers: { "content-type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
        assertion: `${head}.${claims}.${b64url(sig)}`,
      }),
    });
    if (!res.ok) throw new AppError("Internal", "Could not reach Google.");
    const body = await res.json() as { access_token: string; expires_in: number };
    cache.set(scope, { token: body.access_token, until: now().getTime() + (body.expires_in - 120) * 1000 });
    return body.access_token;
  };
}
