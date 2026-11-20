// Test kit: an in-memory Store with the same rules as the SQL functions, a fake Google (real RSA
// signatures, served as a key set), a fake Play Integrity, and helpers. Nothing here touches the network.

import { createPublicKey, createVerify } from "node:crypto";
import { b64, b64url, fromB64, sha256, utf8 } from "../../functions/_shared/bytes.ts";
import type { Deps } from "../../functions/_shared/deps.ts";
import { type EntitlementInputs, importEntKey } from "../../functions/_shared/entitlement.ts";
import type { Env } from "../../functions/_shared/env.ts";
import { GOOGLE_CERTS_URL, googleVerifier } from "../../functions/_shared/google.ts";
import { integrityVerifier } from "../../functions/_shared/integrity.ts";
import { stubRelay } from "../../functions/_shared/relay.ts";
import { signSession } from "../../functions/_shared/session.ts";
import type { AiState, CountResult, QuestionLogRow, RotateResult, SignInResult, Store } from "../../functions/_shared/store.ts";

export const NOW = new Date("2026-11-20T10:00:00Z");
export const CLIENT_ID = "web-client.apps.googleusercontent.com";
export const PACKAGE = "app.pennypulse";

export function freeInputs(sid: string, over: Partial<EntitlementInputs> = {}): EntitlementInputs {
  const on = (key: string, limit: number | null = null) => ({ key, enabled: true, limit });
  return {
    serverTime: NOW.toISOString(),
    sid,
    plan: "free",
    planValidUntil: null,
    matrixVersion: 1,
    planFeatures: [on("screens_all"), on("reads_basic"), on("cloud_allowance", 10), on("workflows"), on("open_loop"), {
      key: "voice_cloud",
      enabled: false,
      limit: null,
    }],
    packs: [],
    overrides: [],
    campaigns: [],
    ...over,
  };
}

/** Same rules as migration 5, so the handlers can be tested without a database. */
export class MemoryStore implements Store {
  users = new Map<string, { plan: string }>();
  inputs = new Map<string, EntitlementInputs>();
  usage = new Map<string, { sid: string; calls: number; at: number }>();
  refresh = new Map<string, { sid: string; family: string; usedAt: number | null; revoked: boolean; expires: number }>();
  rate = new Map<string, number>();
  questions: QuestionLogRow[] = [];
  circuitOpen = false;
  dailyCap: number | null = 5000;
  deleted: string[] = [];
  signIns: { sid: string; version: number }[] = [];
  clock = () => NOW.getTime();

  signIn(sid: string, version: number): Promise<SignInResult> {
    this.signIns.push({ sid, version });
    if (!this.users.has(sid)) this.users.set(sid, { plan: "free" });
    if (!this.inputs.has(sid)) this.inputs.set(sid, freeInputs(sid));
    return Promise.resolve({ sid, plan: this.users.get(sid)!.plan });
  }
  entitlementInputs(sid: string): Promise<EntitlementInputs | null> {
    return Promise.resolve(this.users.has(sid) ? (this.inputs.get(sid) ?? null) : null);
  }
  issueRefresh(sid: string, hash: string, family: string, expires: Date): Promise<void> {
    this.refresh.set(hash, { sid, family, usedAt: null, revoked: false, expires: expires.getTime() });
    return Promise.resolve();
  }
  rotateRefresh(oldHash: string, newHash: string, expires: Date): Promise<RotateResult> {
    const t = this.refresh.get(oldHash);
    if (!t) return Promise.resolve({ status: "unknown" });
    if (t.revoked) return Promise.resolve({ status: "reused" });
    if (t.usedAt !== null && t.usedAt < this.clock() - 30_000) {
      for (const x of this.refresh.values()) if (x.family === t.family) x.revoked = true;
      return Promise.resolve({ status: "reused" });
    }
    if (t.expires <= this.clock()) return Promise.resolve({ status: "expired" });
    if (t.usedAt === null) t.usedAt = this.clock();
    this.refresh.set(newHash, { sid: t.sid, family: t.family, usedAt: null, revoked: false, expires: expires.getTime() });
    return Promise.resolve({ status: "ok", sid: t.sid });
  }
  rateHit(sid: string, limit: number): Promise<boolean> {
    const n = (this.rate.get(sid) ?? 0) + 1;
    this.rate.set(sid, n);
    return Promise.resolve(n <= limit);
  }
  usedBy(sid: string): number {
    return [...this.usage.values()].filter((u) => u.sid === sid).length;
  }
  aiState(sid: string, requestId: string): Promise<AiState> {
    const ev = this.usage.get(requestId);
    const requestState = !ev ? "new" : ev.sid === sid && ev.at > this.clock() - 600_000 && ev.calls < 12 ? "open" : "closed";
    return Promise.resolve({
      requestState,
      used: this.usedBy(sid),
      resetsOn: "2026-12-01",
      circuitOpen: this.circuitOpen,
      dailyUsed: this.usage.size,
      dailyCap: this.dailyCap,
    });
  }
  countUse(sid: string, requestId: string, _feature: string, _purpose: string, limit: number | null): Promise<CountResult> {
    const ev = this.usage.get(requestId);
    if (ev) {
      if (ev.sid !== sid || ev.at <= this.clock() - 600_000 || ev.calls >= 12) {
        return Promise.resolve({ counted: false, status: "closed", used: null });
      }
      ev.calls++;
      return Promise.resolve({ counted: false, status: "repeat", used: this.usedBy(sid) });
    }
    const used = this.usedBy(sid);
    if (limit !== null && used >= limit) return Promise.resolve({ counted: false, status: "over_limit", used });
    this.usage.set(requestId, { sid, calls: 1, at: this.clock() });
    return Promise.resolve({ counted: true, status: "counted", used: used + 1 });
  }
  logQuestion(row: QuestionLogRow): Promise<void> {
    this.questions.push(row);
    return Promise.resolve();
  }
  deleteAccount(sid: string): Promise<void> {
    this.deleted.push(sid);
    this.users.delete(sid);
    this.inputs.delete(sid);
    for (const [k, v] of this.usage) if (v.sid === sid) this.usage.delete(k);
    for (const [k, v] of this.refresh) if (v.sid === sid) this.refresh.delete(k);
    return Promise.resolve();
  }
}

// ---------------------------------------------------------------- fake Google
export interface FakeGoogle {
  sign(claims: Record<string, unknown>, opts?: { kid?: string; alg?: string; key?: CryptoKey }): Promise<string>;
  fetchFn: typeof fetch;
  fetched: () => number;
  rotate(): Promise<void>;
}

export async function fakeGoogle(): Promise<FakeGoogle> {
  const gen = () =>
    crypto.subtle.generateKey(
      { name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" },
      true,
      ["sign", "verify"],
    ) as Promise<CryptoKeyPair>;
  let pair = await gen();
  let kid = "kid-1";
  let jwk = await crypto.subtle.exportKey("jwk", pair.publicKey);
  let calls = 0;
  const part = (o: unknown) => b64url(utf8(JSON.stringify(o)));
  return {
    async sign(claims, opts = {}) {
      const head = part({ alg: opts.alg ?? "RS256", kid: opts.kid ?? kid, typ: "JWT" });
      const body = part(claims);
      const sig = new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", opts.key ?? pair.privateKey, utf8(`${head}.${body}`)));
      return `${head}.${body}.${b64url(sig)}`;
    },
    fetchFn: (input) => {
      if (String(input) !== GOOGLE_CERTS_URL) return Promise.resolve(new Response("no", { status: 404 }));
      calls++;
      return Promise.resolve(new Response(JSON.stringify({ keys: [{ ...jwk, kid, alg: "RS256", use: "sig" }] })));
    },
    fetched: () => calls,
    async rotate() {
      pair = await gen();
      kid = "kid-2";
      jwk = await crypto.subtle.exportKey("jwk", pair.publicKey);
    },
  };
}

export const idClaims = (over: Record<string, unknown> = {}) => ({
  iss: "https://accounts.google.com",
  aud: CLIENT_ID,
  sub: "1234567890",
  exp: Math.floor(NOW.getTime() / 1000) + 3600,
  ...over,
});

// ---------------------------------------------------------------- fake Play Integrity
export interface IntegrityReply {
  status?: number;
  nonce?: string;
  requestHash?: string;
  packageName?: string;
  timestampMillis?: number;
  device?: string[];
  app?: string;
}

/** A Play Integrity decode endpoint that answers with the verdict a test asks for. */
export function fakeIntegrityFetch(reply: (token: string) => IntegrityReply): typeof fetch {
  return (_url, init) => {
    const token = JSON.parse(String((init as RequestInit).body)).integrity_token as string;
    const r = reply(token);
    if (r.status && r.status !== 200) return Promise.resolve(new Response("{}", { status: r.status }));
    return Promise.resolve(
      new Response(JSON.stringify({
        tokenPayloadExternal: {
          requestDetails: {
            requestPackageName: r.packageName ?? PACKAGE,
            nonce: r.nonce,
            requestHash: r.requestHash,
            timestampMillis: String(r.timestampMillis ?? NOW.getTime()),
          },
          appIntegrity: { appRecognitionVerdict: r.app ?? "PLAY_RECOGNIZED", packageName: PACKAGE },
          deviceIntegrity: { deviceRecognitionVerdict: r.device ?? ["MEETS_DEVICE_INTEGRITY"] },
        },
      })),
    );
  };
}

export const bindingOf = async (s: string) => b64url(await sha256(s));

// ---------------------------------------------------------------- entitlement key and checker
export async function entKeyPair(): Promise<{ pkcs8: string; publicDer: Uint8Array; cryptoKey: CryptoKey }> {
  const pair = await crypto.subtle.generateKey({ name: "ECDSA", namedCurve: "P-256" }, true, ["sign", "verify"]) as CryptoKeyPair;
  const pkcs8 = b64(new Uint8Array(await crypto.subtle.exportKey("pkcs8", pair.privateKey)));
  const publicDer = new Uint8Array(await crypto.subtle.exportKey("spki", pair.publicKey));
  return { pkcs8, publicDer, cryptoKey: await importEntKey(pkcs8) };
}

/** Verifies an envelope the way the app will: Java-style SHA256withECDSA over DER, using node:crypto. */
export function verifyEnvelopeLikeAndroid(env: { payload: string; signature: string }, publicDer: Uint8Array): boolean {
  const v = createVerify("SHA256");
  v.update(fromB64(env.payload));
  return v.verify(createPublicKey({ key: Buffer.from(publicDer), format: "der", type: "spki" }), Buffer.from(fromB64(env.signature)));
}

// ---------------------------------------------------------------- deps and requests
export interface Kit {
  deps: Deps;
  store: MemoryStore;
  google: FakeGoogle;
  integrityReply: { current: (token: string) => IntegrityReply };
  entPublicDer: Uint8Array;
  setNow(d: Date): void;
}

export async function makeKit(over: { env?: Partial<Env>; relay?: Deps["relay"] } = {}): Promise<Kit> {
  const store = new MemoryStore();
  const google = await fakeGoogle();
  const ent = await entKeyPair();
  let now = NOW;
  const integrityReply = { current: (_t: string): IntegrityReply => ({}) };
  const env: Env = {
    sidSecret: "test-sid-secret-v1",
    sidVersion: 1,
    sessionSecret: "test-session-secret",
    entPrivateKey: ent.pkcs8,
    entKeyId: "ent-test",
    googleClientIds: [CLIENT_ID],
    packageNames: [PACKAGE],
    serviceAccountJson: null,
    requireRecognized: true,
    rateLimitPerMinute: 10,
    supabaseUrl: "http://unused",
    serviceRoleKey: "unused",
    ...over.env,
  };
  const deps: Deps = {
    env,
    store,
    now: () => now,
    verifyIdToken: googleVerifier({ clientIds: env.googleClientIds, fetchFn: google.fetchFn, now: () => now }),
    verifyIntegrity: integrityVerifier({
      packageNames: env.packageNames,
      requireRecognized: env.requireRecognized,
      accessToken: () => Promise.resolve("fake-access-token"),
      fetchFn: (u, i) => fakeIntegrityFetch((t) => integrityReply.current(t))(u, i),
      now: () => now,
    }),
    entKey: () => Promise.resolve(ent.cryptoKey),
    relay: over.relay ?? stubRelay,
  };
  return { deps, store, google, integrityReply, entPublicDer: ent.publicDer, setNow: (d) => (now = d) };
}

export const post = (body: unknown, headers: Record<string, string> = {}) =>
  new Request("http://fn/", { method: "POST", headers: { "content-type": "application/json", ...headers }, body: JSON.stringify(body) });

export async function sessionFor(kit: Kit, sid: string, plan = "free"): Promise<string> {
  kit.store.users.set(sid, { plan });
  if (!kit.store.inputs.has(sid)) kit.store.inputs.set(sid, freeInputs(sid));
  return (await signSession(kit.deps.env.sessionSecret, { sid, plan }, kit.deps.now())).token;
}

export const auth = (token: string) => ({ authorization: `Bearer ${token}` });

export interface SseEvent {
  event: string;
  data: Record<string, unknown>;
}

export async function readSse(res: Response): Promise<SseEvent[]> {
  const text = await res.text();
  return text.split("\n\n").filter(Boolean).map((block) => {
    const event = /^event: (.*)$/m.exec(block)![1];
    const data = JSON.parse(/^data: (.*)$/m.exec(block)![1]);
    return { event, data };
  });
}
