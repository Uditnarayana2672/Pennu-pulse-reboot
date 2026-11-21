// Admin helper (macOS): sign in as the admin, set up or use the two-step code, then run config-publish.
// Passwords and codes are typed into pop-up windows, never on the command line or in a log.
//
//   node server/scripts/admin-publish.mjs enroll                 first time: link the authenticator app
//   node server/scripts/admin-publish.mjs publish test --dry-run build and sign, publish nothing
//   node server/scripts/admin-publish.mjs publish test           publish to the test channel
//   node server/scripts/admin-publish.mjs publish prod --confirm-prod
//
// The project URL and the public key are not secrets (the key only identifies the project).

import { execFileSync } from "node:child_process";
import { writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";

const BASE = "https://snrkfyncxakbkgjfbxxy.supabase.co";
const PUBLIC_KEY = "sb_publishable_4xKph8GJeFqpdAPNjxLmUg_ySLPYyZ5";
const ADMIN_EMAIL = "uditnarayana2672@gmail.com";

function ask(prompt, hidden) {
  const script = `text returned of (display dialog ${JSON.stringify(prompt)} default answer "" ${hidden ? "with hidden answer " : ""}buttons {"Cancel", "OK"} default button "OK" with title "Penny Pulse admin")`;
  try {
    return execFileSync("osascript", ["-e", script], { encoding: "utf8" }).trim();
  } catch {
    throw new Error("Cancelled.");
  }
}

async function call(path, token, body, method = "POST") {
  const res = await fetch(`${BASE}${path}`, {
    method,
    headers: { apikey: PUBLIC_KEY, "content-type": "application/json", ...(token ? { authorization: `Bearer ${token}` } : {}) },
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  let data;
  try { data = JSON.parse(text); } catch { data = { raw: text }; }
  if (!res.ok) throw new Error(`${path} -> ${res.status} ${data.msg ?? data.message ?? data.error_description ?? (typeof data.error === "object" ? JSON.stringify(data.error) : data.error) ?? text.slice(0, 200)}`);
  return data;
}

async function signIn() {
  const password = ask(`Admin password for ${ADMIN_EMAIL}`, true);
  const s = await call("/auth/v1/token?grant_type=password", null, { email: ADMIN_EMAIL, password });
  return s.access_token;
}

async function askCode() {
  for (;;) {
    const code = ask("Type the 6-digit code now showing in Microsoft Authenticator, then click OK", false).replace(/\s/g, "");
    if (/^\d{6}$/.test(code)) return code;
  }
}

async function enroll(token) {
  const old = (await call("/auth/v1/user", token, null, "GET")).factors ?? [];
  for (const x of old) if (x.status !== "verified") await call(`/auth/v1/factors/${x.id}`, token, null, "DELETE");
  const f = await call("/auth/v1/factors", token, { factor_type: "totp", friendly_name: `mac-${Date.now()}`, issuer: "Penny Pulse admin" });
  const html = join(tmpdir(), "pennypulse-admin-qr.html");
  writeFileSync(html, `<body style="font-family:sans-serif;text-align:center;padding:40px"><h2>Scan with Microsoft Authenticator</h2><img src="${f.totp.qr_code}" width="280"><p>Or type this key by hand:<br><code>${f.totp.secret}</code></p></body>`);
  execFileSync("open", [html]);
  console.log("A page with the QR code opened in your browser. Scan it, then type the 6-digit code in the pop-up.");
  const code = await askCode();
  const ch = await call(`/auth/v1/factors/${f.id}/challenge`, token, {});
  const v = await call(`/auth/v1/factors/${f.id}/verify`, token, { challenge_id: ch.id, code });
  writeFileSync(html, "");
  return v.access_token;
}

async function secondStep(token) {
  const user = await call("/auth/v1/user", token, null, "GET");
  const factor = (user.factors ?? []).find((x) => x.factor_type === "totp" && x.status === "verified");
  if (!factor) throw new Error("No authenticator linked yet. Run: enroll");
  const code = await askCode();
  const ch = await call(`/auth/v1/factors/${factor.id}/challenge`, token, {});
  return (await call(`/auth/v1/factors/${factor.id}/verify`, token, { challenge_id: ch.id, code })).access_token;
}

async function finish(token) {
  const f = ((await call("/auth/v1/user", token, null, "GET")).factors ?? []).find((x) => x.factor_type === "totp" && x.status !== "verified");
  if (!f) throw new Error("No unfinished setup found. Run: enroll");
  const code = await askCode();
  const ch = await call(`/auth/v1/factors/${f.id}/challenge`, token, {});
  await call(`/auth/v1/factors/${f.id}/verify`, token, { challenge_id: ch.id, code });
}

const [mode, channel, ...flags] = process.argv.slice(2);
if (mode === "enroll") {
  await enroll(await signIn());
  console.log("Authenticator linked.");
} else if (mode === "finish") {
  await finish(await signIn());
  console.log("Authenticator linked.");
} else if (mode === "publish" && (channel === "test" || channel === "prod")) {
  const token = await secondStep(await signIn());
  const body = { channel, ...(flags.includes("--dry-run") ? { dryRun: true } : {}), ...(flags.includes("--confirm-prod") ? { confirmProd: true } : {}) };
  console.log(JSON.stringify(await call("/functions/v1/config-publish", token, body), null, 2));
} else {
  console.log("Usage: admin-publish.mjs enroll | publish <test|prod> [--dry-run] [--confirm-prod]");
  process.exit(1);
}
