// Makes android/core/entitlements/src/test/resources/fixtures/entitlement-from-server.json: a token produced by the
// server's own signer with a THROWAWAY key, so the app's verifier is tested against what the server really emits.
// Never uses the real entitlement key. Run: deno run --allow-write server/scripts/make-entitlement-fixture.ts
import { b64 } from "../supabase/functions/_shared/bytes.ts";
import { buildEntitlement, importEntKey, signEnvelope } from "../supabase/functions/_shared/entitlement.ts";

const pair = await crypto.subtle.generateKey({ name: "ECDSA", namedCurve: "P-256" }, true, ["sign", "verify"]) as CryptoKeyPair;
const pkcs8 = b64(new Uint8Array(await crypto.subtle.exportKey("pkcs8", pair.privateKey)));
const publicKey = b64(new Uint8Array(await crypto.subtle.exportKey("spki", pair.publicKey)));

const on = (key: string, limit: number | null = null) => ({ key, enabled: true, limit });
const payload = buildEntitlement({
  serverTime: "2026-11-20T10:00:00.000Z",
  sid: "f".repeat(64),
  plan: "pro",
  planValidUntil: "2026-12-20T10:00:00.000Z",
  matrixVersion: 2,
  planFeatures: [on("screens_all"), on("cloud_allowance", 250), on("voice_cloud"), { key: "ads", enabled: false, limit: null }],
  packs: [{ plan: "slm_pack", features: [on("slm_logging")] }],
  overrides: [{ key: "cloud_allowance", source: "override", limit: 400, validUntil: "2026-12-01T00:00:00.000Z" }],
  campaigns: [{ key: "sms_reader", limit: null, validUntil: "2026-11-30T00:00:00.000Z" }],
});
const envelope = await signEnvelope(payload, "ent-fixture", await importEntKey(pkcs8));

const out = new URL("../../android/core/entitlements/src/test/resources/fixtures/entitlement-from-server.json", import.meta.url);
await Deno.mkdir(new URL("./", out), { recursive: true });
await Deno.writeTextFile(out, JSON.stringify({ keyId: "ent-fixture", publicKey, envelope: JSON.stringify(envelope) }, null, 2) + "\n");
console.log("wrote fixture");
