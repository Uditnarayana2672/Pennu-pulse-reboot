// Signs a config payload exactly like the config signer tool (envelope: keyId, base64 payload,
// base64 DER ECDSA P-256 / SHA-256 signature) and checks it before it leaves the server.

import { b64, fromB64, rawToDer, sha256Hex, utf8 } from "./bytes.ts";
import type { Envelope } from "./entitlement.ts";

export interface ConfigSigner {
  keyId: string;
  sign(payload: Uint8Array<ArrayBuffer>): Promise<Envelope>;
  verify(envelope: Envelope): Promise<boolean>;
}

export async function configSigner(keyId: string, pkcs8Base64: string): Promise<ConfigSigner> {
  const params = { name: "ECDSA", namedCurve: "P-256" };
  const priv = await crypto.subtle.importKey("pkcs8", fromB64(pkcs8Base64.trim()), params, true, ["sign"]);
  // The public half, derived from the private key's JWK, is used only to check our own output.
  const { d: _d, key_ops: _ops, ...pub } = await crypto.subtle.exportKey("jwk", priv);
  const pubKey = await crypto.subtle.importKey("jwk", pub, params, false, ["verify"]);
  const signingKey = await crypto.subtle.importKey("pkcs8", fromB64(pkcs8Base64.trim()), params, false, ["sign"]);
  return {
    keyId,
    async sign(payload) {
      const raw = new Uint8Array(await crypto.subtle.sign({ name: "ECDSA", hash: "SHA-256" }, signingKey, payload));
      return { keyId, payload: b64(payload), signature: b64(rawToDer(raw)) };
    },
    verify(env) {
      const der = fromB64(env.signature);
      return crypto.subtle.verify({ name: "ECDSA", hash: "SHA-256" }, pubKey, derToRaw(der), fromB64(env.payload));
    },
  };
}

function derToRaw(der: Uint8Array): Uint8Array<ArrayBuffer> {
  const read = (at: number): [Uint8Array, number] => {
    const len = der[at + 1];
    let v = der.slice(at + 2, at + 2 + len);
    while (v.length > 32 && v[0] === 0) v = v.slice(1);
    const out = new Uint8Array(32);
    out.set(v, 32 - v.length);
    return [out, at + 2 + len];
  };
  const [r, next] = read(2);
  const [s] = read(next);
  return new Uint8Array([...r, ...s]);
}

/** The bytes that get signed, and their hash for the release log. */
export async function payloadBytes(payload: object): Promise<{ bytes: Uint8Array<ArrayBuffer>; sha256: string }> {
  const bytes = utf8(JSON.stringify(payload));
  return { bytes, sha256: await sha256Hex(bytes) };
}
