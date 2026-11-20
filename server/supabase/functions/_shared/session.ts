// Session token (15 minutes, HS256) and refresh token (random, hashed at rest, rotating).
// The session carries the sid and the plan only (LLD 14 §3).

import { b64url, constantTimeEqual, fromB64, fromUtf8, randomToken, sha256Hex, utf8 } from "./bytes.ts";
import { AppError } from "./errors.ts";

export const SESSION_SECONDS = 15 * 60;
export const REFRESH_DAYS = 60;
const ISSUER = "pennypulse-server";

export interface SessionClaims {
  sid: string;
  plan: string;
}

const hmacKey = (secret: string) => crypto.subtle.importKey("raw", utf8(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);

async function mac(secret: string, data: string): Promise<string> {
  return b64url(new Uint8Array(await crypto.subtle.sign("HMAC", await hmacKey(secret), utf8(data))));
}

export async function signSession(secret: string, claims: SessionClaims, now: Date): Promise<{ token: string; expiresAt: Date }> {
  const iat = Math.floor(now.getTime() / 1000);
  const exp = iat + SESSION_SECONDS;
  const head = b64url(utf8(JSON.stringify({ alg: "HS256", typ: "JWT" })));
  const body = b64url(utf8(JSON.stringify({ iss: ISSUER, sid: claims.sid, plan: claims.plan, iat, exp })));
  const token = `${head}.${body}.${await mac(secret, `${head}.${body}`)}`;
  return { token, expiresAt: new Date(exp * 1000) };
}

/** Throws Unauthorized for anything that is not a good, unexpired session token we signed. */
export async function verifySession(secret: string, token: string, now: Date): Promise<SessionClaims> {
  const bad = () => new AppError("Unauthorized", "Sign in again.");
  const parts = token.split(".");
  if (parts.length !== 3) throw bad();
  const [head, body, sig] = parts;
  if (!constantTimeEqual(sig, await mac(secret, `${head}.${body}`))) throw bad();
  let h: { alg?: string };
  let c: { iss?: string; sid?: unknown; plan?: unknown; exp?: unknown };
  try {
    h = JSON.parse(fromUtf8(fromB64(head)));
    c = JSON.parse(fromUtf8(fromB64(body)));
  } catch {
    throw bad();
  }
  if (h.alg !== "HS256" || c.iss !== ISSUER) throw bad();
  if (typeof c.exp !== "number" || c.exp * 1000 <= now.getTime()) {
    throw new AppError("Unauthorized", "Session expired.", { reason: "expired" });
  }
  if (typeof c.sid !== "string" || typeof c.plan !== "string") throw bad();
  return { sid: c.sid, plan: c.plan };
}

export function bearer(req: Request): string {
  const h = req.headers.get("authorization") ?? "";
  const m = /^Bearer (.+)$/i.exec(h);
  if (!m) throw new AppError("Unauthorized", "Sign in again.");
  return m[1];
}

export const newRefreshToken = (): string => randomToken(32);
export const hashRefreshToken = (t: string): Promise<string> => sha256Hex(t);
export const refreshExpiry = (now: Date): Date => new Date(now.getTime() + REFRESH_DAYS * 86_400_000);
