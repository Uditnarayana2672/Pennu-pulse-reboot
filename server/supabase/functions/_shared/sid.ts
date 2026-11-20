import { hex, utf8 } from "./bytes.ts";

/**
 * The scrambled id (S6-C2): HMAC-SHA256(server secret sid_v1, Google user number), as 64 hex
 * characters. It is the only identity the server keeps, and also the Play obfuscatedAccountId
 * (Play allows 64 characters). Rotation (FC-103) would add SID_SECRET_V2 and migrate rows at
 * sign-in; app_user.sid_version is already stored for that.
 */
export async function deriveSid(secret: string, googleSub: string): Promise<string> {
  const key = await crypto.subtle.importKey("raw", utf8(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  return hex(new Uint8Array(await crypto.subtle.sign("HMAC", key, utf8(googleSub))));
}
