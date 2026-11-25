// Test kit: an in-memory Store with the same rules as the SQL functions, a fake Google (real RSA
// signatures, served as a key set), a fake Play Integrity, and helpers. Nothing here touches the network.

import { createPublicKey, createVerify } from "node:crypto";
import { b64, b64url, fromB64, fromUtf8, sha256, utf8 } from "../../functions/_shared/bytes.ts";
import type { Deps } from "../../functions/_shared/deps.ts";
import { type EntitlementInputs, importEntKey } from "../../functions/_shared/entitlement.ts";
import type { Env } from "../../functions/_shared/env.ts";
import { GOOGLE_CERTS_URL, googleVerifier } from "../../functions/_shared/google.ts";
import { integrityVerifier } from "../../functions/_shared/integrity.ts";
import { AppError } from "../../functions/_shared/errors.ts";
import { BASE } from "../../functions/config-publish/base.ts";
import { stubRelay } from "../../functions/_shared/relay.ts";
import { signSession } from "../../functions/_shared/session.ts";
import type {
  AiState,
  BillingApply,
  BillingResult,
  CountResult,
  PurchaseLookup,
  QuestionLogRow,
  RotateResult,
  SignInResult,
  Store,
} from "../../functions/_shared/store.ts";
import type { PlayClient, PlayProduct, PlaySubscription } from "../../functions/_shared/play.ts";
import type { Channel, ConfigInputs } from "../../functions/_shared/config_build.ts";
import { type ConfigSigner, configSigner } from "../../functions/_shared/config_sign.ts";
import type { SiteFile, SitePublisher } from "../../functions/_shared/site.ts";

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
  tokensToday = 0;
  tokenCap: number | null = 2_000_000;
  deleted: string[] = [];
  tombstones = new Map<string, number>();
  signIns: { sid: string; version: number }[] = [];
  purchases = new Map<
    string,
    { sid: string; productId: string; orderId: string | null; state: string; expires: Date | null; acked: boolean; version: number | null }
  >();
  userPlan = new Map<string, { plan: string; until: Date | null; version: number | null }>();
  currentMatrixVersion = 1;
  rtdn = new Set<string>();
  refunds = new Map<string, string>();
  releases: { channel: string; version: number; admin: string; sha: string }[] = [];
  configInputsValue: ConfigInputs | null = null;
  clock = () => NOW.getTime();

  signIn(sid: string, version: number): Promise<SignInResult> {
    this.signIns.push({ sid, version });
    if (!this.users.has(sid)) this.users.set(sid, { plan: "free" });
    if (!this.inputs.has(sid)) this.inputs.set(sid, freeInputs(sid));
    return Promise.resolve({ sid, plan: this.users.get(sid)!.plan });
  }
  entitlementInputs(sid: string): Promise<EntitlementInputs | null> {
    if (!this.users.has(sid)) return Promise.resolve(null);
    const base = this.inputs.get(sid) ?? freeInputs(sid);
    const plan = this.userPlan.get(sid);
    const paid = plan && plan.plan !== "free" && (!plan.until || plan.until.getTime() > this.clock());
    const packs = [...this.purchases.values()].filter((p) => p.sid === sid && p.productId === "slm_pack" && p.state === "active");
    return Promise.resolve({
      ...base,
      plan: paid ? plan!.plan : base.plan,
      planValidUntil: paid ? (plan!.until?.toISOString() ?? null) : null,
      matrixVersion: paid ? (plan!.version ?? this.currentMatrixVersion) : base.matrixVersion,
      planFeatures: paid
        ? [{ key: "cloud_allowance", enabled: true, limit: 250 }, { key: "voice_cloud", enabled: true, limit: null }, {
          key: "workflows",
          enabled: true,
          limit: null,
        }, { key: "open_loop", enabled: true, limit: null }]
        : base.planFeatures,
      packs: packs.length ? [{ plan: "slm_pack", features: [{ key: "slm_logging", enabled: true, limit: null }] }] : [],
    });
  }

  // ---- part C: same rules as migration 6
  billingApply(a: BillingApply): Promise<BillingResult> {
    return Promise.resolve(this.applyNow(a));
  }
  private applyNow(a: BillingApply): BillingResult {
    if (!this.users.has(a.sid)) return { status: "no_user" };
    const old = this.purchases.get(a.tokenHash);
    if (old && old.sid !== a.sid) return { status: "owned_by_other" };
    let state: string = a.state;
    let expires = a.expiresAt;
    if (old && (old.state === "refunded" || old.state === "revoked")) {
      state = old.state;
      expires = old.expires;
    }
    let version: number | null;
    if (!old) version = this.currentMatrixVersion;
    else if (state === "active" && expires && old.expires && expires > old.expires) version = this.currentMatrixVersion;
    else version = old.version;
    this.purchases.set(a.tokenHash, {
      sid: a.sid,
      productId: a.productId,
      orderId: a.orderId ?? old?.orderId ?? null,
      state,
      expires,
      acked: old?.acked || a.acknowledged,
      version,
    });
    this.recompute(a.sid);
    const p = this.userPlan.get(a.sid)!;
    return { status: "ok", state: state as never, plan: p.plan, planValidUntil: p.until?.toISOString() ?? null, matrixVersion: p.version };
  }
  private recompute(sid: string): void {
    const now = this.clock();
    const live = [...this.purchases.values()].filter((p) =>
      p.sid === sid && p.productId !== "slm_pack" && ["active", "grace", "cancelled"].includes(p.state) && p.expires &&
      p.expires.getTime() > now
    );
    live.sort((x, y) =>
      Number(y.productId.startsWith("max")) - Number(x.productId.startsWith("max")) || y.expires!.getTime() - x.expires!.getTime()
    );
    const best = live[0];
    this.userPlan.set(
      sid,
      best
        ? { plan: best.productId.split("_")[0], until: best.expires, version: best.version }
        : { plan: "free", until: null, version: null },
    );
  }
  billingAcked(tokenHash: string): Promise<void> {
    const p = this.purchases.get(tokenHash);
    if (p) p.acked = true;
    return Promise.resolve();
  }
  purchaseLookup(tokenHash: string): Promise<PurchaseLookup | null> {
    const p = this.purchases.get(tokenHash);
    return Promise.resolve(
      p ? { sid: p.sid, productId: p.productId, state: p.state as never, orderId: p.orderId, acknowledged: p.acked } : null,
    );
  }
  userExists(sid: string): Promise<boolean> {
    return Promise.resolve(this.users.has(sid));
  }
  rtdnSeen(id: string): Promise<boolean> {
    return Promise.resolve(this.rtdn.has(id));
  }
  rtdnMark(id: string): Promise<void> {
    this.rtdn.add(id);
    return Promise.resolve();
  }
  packForRefund(sid: string): Promise<{ orderId: string; tokenHash: string } | null> {
    for (const [hash, p] of this.purchases) {
      if (p.sid === sid && p.productId === "slm_pack" && p.state === "active") {
        return Promise.resolve({ orderId: p.orderId ?? "", tokenHash: hash });
      }
    }
    return Promise.resolve(null);
  }
  refundClaim(sid: string, productId: string, orderId: string): Promise<boolean> {
    const k = `${sid}/${productId}`;
    if (this.refunds.has(k)) return Promise.resolve(false);
    this.refunds.set(k, orderId);
    return Promise.resolve(true);
  }
  refundRelease(sid: string, productId: string): Promise<void> {
    this.refunds.delete(`${sid}/${productId}`);
    return Promise.resolve();
  }
  refundDone(sid: string, tokenHash: string): Promise<void> {
    const p = this.purchases.get(tokenHash);
    if (p) p.state = "refunded";
    this.recompute(sid);
    return Promise.resolve();
  }
  configInputs(): Promise<ConfigInputs> {
    return Promise.resolve(this.configInputsValue!);
  }
  configNextVersion(_channel: string, floor: number): Promise<number> {
    return Promise.resolve(Math.max(floor, ...this.releases.map((r) => r.version), 0) + 1);
  }
  configRecord(channel: string, version: number, _matrix: number, admin: string, sha: string): Promise<void> {
    this.releases.push({ channel, version, admin, sha });
    return Promise.resolve();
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
  private attempts = new Map<string, { sid: string; n: number }>();
  private reserveAgentTurn(sid: string, id: string, cap: number): Promise<boolean> {
    const row = this.attempts.get(id) ?? { sid, n: 0 };
    if (row.sid !== sid || row.n >= cap) return Promise.resolve(false);
    this.attempts.set(id, { sid, n: row.n + 1 });
    return Promise.resolve(true);
  }
  rateHit(sid: string, limit: number, agent?: { requestId: string; promptVersion: string }): Promise<boolean> {
    if (agent) return this.reserveAgentTurn(sid, agent.requestId, limit);
    const n = (this.rate.get(sid) ?? 0) + 1;
    this.rate.set(sid, n);
    return Promise.resolve(n <= limit);
  }
  usedBy(sid: string): number {
    return [...this.usage.values()].filter((u) => u.sid === sid).length + (this.tombstones.get(sid) ?? 0);
  }
  aiState(sid: string, requestId: string, agent = false): Promise<AiState> {
    const ev = this.usage.get(requestId);
    const requestState = !ev ? "new" : ev.sid === sid && ev.at > this.clock() - 600_000 && (agent || ev.calls < 12) ? "open" : "closed";
    return Promise.resolve({
      requestState,
      used: this.usedBy(sid),
      resetsOn: "2026-12-01",
      circuitOpen: this.circuitOpen,
      dailyUsed: this.usage.size,
      dailyCap: this.dailyCap,
      tokensToday: this.tokensToday,
      tokenCap: this.tokenCap,
    });
  }
  countUse(sid: string, requestId: string, _feature: string, purpose: string, limit: number | null): Promise<CountResult> {
    const ev = this.usage.get(requestId);
    if (ev) {
      if (ev.sid !== sid || ev.at <= this.clock() - 600_000 || (purpose !== "agent_turn" && ev.calls >= 12)) {
        return Promise.resolve({ counted: false, status: "closed", used: null });
      }
      if (purpose !== "agent_turn") ev.calls++;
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
  addTokens(tokens: number): Promise<void> {
    this.tokensToday += tokens;
    return Promise.resolve();
  }
  deleteAccount(sid: string): Promise<void> {
    this.deleted.push(sid);
    const used = this.usedBy(sid);
    if (used > 0) this.tombstones.set(sid, used);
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

// ---------------------------------------------------------------- fake Google Play
export class FakePlay implements PlayClient {
  subs = new Map<string, PlaySubscription>();
  products = new Map<string, PlayProduct>();
  acked: string[] = [];
  refunded: string[] = [];
  failRefund = false;
  failAck = false;
  failFetch = false;
  fetches = 0;

  sub(token: string, over: Partial<PlaySubscription> & { productId?: string } = {}): void {
    this.subs.set(token, {
      productId: "pro_monthly",
      state: "SUBSCRIPTION_STATE_ACTIVE",
      expiryTime: new Date(NOW.getTime() + 30 * 86_400_000),
      orderId: "GPA.SUB-1",
      acknowledged: false,
      obfuscatedAccountId: null,
      ...over,
    });
  }
  product(token: string, over: Partial<PlayProduct> = {}): void {
    this.products.set(token, {
      productId: "slm_pack",
      state: "PURCHASED",
      orderId: "GPA.PACK-1",
      acknowledged: false,
      obfuscatedAccountId: null,
      ...over,
    });
  }
  getSubscription(token: string): Promise<PlaySubscription | null> {
    this.fetches++;
    if (this.failFetch) return Promise.reject(new Error("google down"));
    return Promise.resolve(this.subs.get(token) ?? null);
  }
  getProduct(_productId: string, token: string): Promise<PlayProduct | null> {
    this.fetches++;
    if (this.failFetch) return Promise.reject(new Error("google down"));
    return Promise.resolve(this.products.get(token) ?? null);
  }
  acknowledgeSubscription(productId: string, token: string): Promise<void> {
    if (this.failAck) return Promise.reject(new Error("ack failed"));
    this.acked.push(`sub:${productId}:${token}`);
    return Promise.resolve();
  }
  acknowledgeProduct(productId: string, token: string): Promise<void> {
    if (this.failAck) return Promise.reject(new Error("ack failed"));
    this.acked.push(`product:${productId}:${token}`);
    return Promise.resolve();
  }
  refundOrder(orderId: string): Promise<void> {
    if (this.failRefund) return Promise.reject(new Error("refund refused"));
    this.refunded.push(orderId);
    return Promise.resolve();
  }
}

// ---------------------------------------------------------------- fake site (GitHub) and admin
export class FakeSite implements SitePublisher {
  files = new Map<Channel, { sha: string; content: string }>();
  puts: { channel: Channel; previousSha: string | null; message: string }[] = [];
  failPut = false;
  private n = 0;
  current(channel: Channel): Promise<SiteFile | null> {
    const f = this.files.get(channel);
    if (!f) return Promise.resolve(null);
    const env = JSON.parse(f.content) as { payload: string };
    return Promise.resolve({
      sha: f.sha,
      configVersion: (JSON.parse(fromUtf8(fromB64(env.payload))) as { meta: { configVersion: number } }).meta.configVersion,
    });
  }
  put(channel: Channel, content: string, previousSha: string | null, message: string): Promise<{ commit: string }> {
    if (this.failPut) return Promise.reject(new Error("github down"));
    this.puts.push({ channel, previousSha, message });
    this.files.set(channel, { sha: `sha-${++this.n}`, content });
    return Promise.resolve({ commit: `commit-${this.n}` });
  }
}

/** A tiny plan matrix shaped like fn_config_inputs: Free 10, Pro 250 and the lifetime pack. */
export function matrix(
  over: { freeLimit?: number; smsFree?: boolean; version?: number; extraVersions?: ConfigInputs["versions"] } = {},
): ConfigInputs {
  const f = (key: string, enabled = true, limit: number | null = null) => ({ key, enabled, limit });
  const version = over.version ?? 2;
  const plans = (freeLimit: number, smsFree: boolean) => [
    {
      id: "free",
      kind: "plan" as const,
      order: 1,
      features: [
        f("screens_all"),
        f("reads_basic"),
        f("quotes"),
        f("sms_reader", smsFree),
        f("cloud_allowance", true, freeLimit),
        f("slm_logging", false),
        f("voice_cloud", false),
      ],
    },
    {
      id: "pro",
      kind: "plan" as const,
      order: 2,
      features: [
        f("screens_all"),
        f("reads_basic"),
        f("quotes"),
        f("sms_reader"),
        f("cloud_allowance", true, 250),
        f("slm_logging", false),
        f("voice_cloud"),
      ],
    },
    { id: "slm_pack", kind: "pack" as const, order: 4, features: [f("slm_logging")] },
  ];
  return {
    currentVersion: version,
    killSwitches: {},
    versions: [
      { version: 1, effectiveFrom: "2026-11-01T00:00:00Z", plans: plans(10, true) },
      { version, effectiveFrom: "2026-11-20T00:00:00Z", plans: plans(over.freeLimit ?? 20, over.smsFree ?? false) },
      ...(over.extraVersions ?? []),
    ].filter((v, i, all) => all.findIndex((x) => x.version === v.version) === i),
  };
}

export const FAKE_ADMIN = "admin@example.com";

// ---------------------------------------------------------------- deps and requests
export interface Kit {
  play: FakePlay;
  site: FakeSite;
  pushOk: { current: boolean };
  adminOk: { email: string | null; aal2: boolean };
  configPublicDer: Record<Channel, Uint8Array>;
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
  const play = new FakePlay();
  const site = new FakeSite();
  const pushOk = { current: true };
  const adminOk: { email: string | null; aal2: boolean } = { email: FAKE_ADMIN, aal2: true };
  const keys: Record<Channel, { pkcs8: string; publicDer: Uint8Array }> = { test: await entKeyPair(), prod: await entKeyPair() };
  const signers: Partial<Record<Channel, Promise<ConfigSigner>>> = {};
  store.configInputsValue = matrix();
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
    supabaseAnonKey: "unused",
    pubsubAudience: "https://fn/billing-rtdn",
    pubsubServiceAccount: "push@project.iam.gserviceaccount.com",
    adminEmails: [FAKE_ADMIN],
    configKeys: { test: null, prod: null },
    githubToken: null,
    siteRepo: null,
    siteBranch: "main",
    icaEndpoint: null,
    icaApiKey: null,
    icaModel: null,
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
    play,
    verifyPush: () => (pushOk.current ? Promise.resolve() : Promise.reject(new AppError("Unauthorized", "Not from Pub/Sub."))),
    verifyAdmin: () => {
      if (!adminOk.email) return Promise.reject(new AppError("Forbidden", "Not an admin."));
      if (!adminOk.aal2) return Promise.reject(new AppError("Forbidden", "Two-factor sign-in is required."));
      return Promise.resolve({ email: adminOk.email });
    },
    site,
    configSigner: (channel) => (signers[channel] ??= configSigner(`${channel === "prod" ? "prod" : "dev"}-test`, keys[channel].pkcs8)),
    baseConfig: (channel) => BASE[channel],
  };
  return {
    play,
    site,
    pushOk,
    adminOk,
    configPublicDer: { test: keys.test.publicDer, prod: keys.prod.publicDer },
    deps,
    store,
    google,
    integrityReply,
    entPublicDer: ent.publicDer,
    setNow: (d) => (now = d),
  };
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
