// C4: config-publish: the plans section, features, limits, kill switches, signing, admin check, publishing.
import { assert, assertEquals, assertFalse, assertRejects, assertThrows } from "@std/assert";
import { createPublicKey, createVerify } from "node:crypto";
import { handle as publish } from "../../functions/config-publish/handler.ts";
import { BASE } from "../../functions/config-publish/base.ts";
import { buildConfig, type ConfigInputs } from "../../functions/_shared/config_build.ts";
import { supabaseAdminVerifier } from "../../functions/_shared/admin.ts";
import { githubSite } from "../../functions/_shared/site.ts";
import { b64, b64url, fromB64, fromUtf8, utf8 } from "../../functions/_shared/bytes.ts";
import { AppError, guarded } from "../../functions/_shared/errors.ts";
import { FAKE_ADMIN, type Kit, makeKit, matrix, NOW, post } from "./kit.ts";

const when = new Date("2026-11-20T10:00:00Z");
const build = (channel: "test" | "prod", inputs: ConfigInputs, version = 7) =>
  buildConfig(BASE[channel], inputs, { channel, configVersion: version, issuedAt: when });
type Plans = {
  currentVersion: number;
  order: string[];
  versions: {
    version: number;
    plans: { id: string; kind: string; features: { key: string; enabled: boolean; limit: number | null }[] }[];
  }[];
};

// ------------------------------------------------------------------ what gets built
Deno.test("the test channel gets features, limits and plans straight from the matrix", () => {
  const { payload } = build("test", matrix());
  const features = payload.features as Record<string, string[]>;
  assertEquals(features.cloud_allowance, ["free", "pro"]);
  assertEquals(features.voice_cloud, ["pro"]);
  assertEquals(features.slm_logging, ["slm_pack"]);
  assertEquals(features.quotes, ["free", "pro"]);
  assertEquals(features.sms_reader, ["pro"], "SMS reading is off for Free in the current version");
  assertEquals((payload.limits as { planLimits: unknown }).planLimits, { cloud_allowance: { free: 20, pro: 250 } });
  assertEquals((payload.meta as { configVersion: number; channel: string }).configVersion, 7);
  assertEquals((payload.meta as { issuedAt: string }).issuedAt, "2026-11-20T10:00:00.000Z");
});

Deno.test("an admin change shows in the file: Free questions 10 -> 20 and SMS reading off for Free, no app update", () => {
  const before = build("test", matrix({ freeLimit: 10, smsFree: true, version: 1 }));
  const after = build("test", matrix({ freeLimit: 20, smsFree: false, version: 2 }));
  assertEquals((before.payload.limits as { planLimits: Record<string, Record<string, number>> }).planLimits.cloud_allowance.free, 10);
  assertEquals((after.payload.limits as { planLimits: Record<string, Record<string, number>> }).planLimits.cloud_allowance.free, 20);
  assert((before.payload.features as Record<string, string[]>).sms_reader.includes("free"));
  assertFalse((after.payload.features as Record<string, string[]>).sms_reader.includes("free"));
  const plans = after.payload.plans as Plans;
  const freeNow = plans.versions.find((v) => v.version === plans.currentVersion)!.plans.find((p) => p.id === "free")!;
  assertEquals(freeNow.features.find((f) => f.key === "cloud_allowance")?.limit, 20);
  assertEquals(freeNow.features.find((f) => f.key === "sms_reader")?.enabled, false);
});

Deno.test("plans section: current version, display order from the base file, and the older version a payer still holds", () => {
  const { payload } = build("test", matrix());
  const plans = payload.plans as Plans;
  assertEquals(plans.currentVersion, 2);
  assertEquals(plans.order, Object.keys(BASE.test.features));
  assertEquals(plans.versions.map((v) => v.version), [1, 2]);
  assertEquals(plans.versions[0].plans.find((p) => p.id === "free")!.features.find((f) => f.key === "cloud_allowance")?.limit, 10);
  assertEquals(plans.versions[1].plans.find((p) => p.id === "slm_pack")!.kind, "pack");
  const keys = new Set(plans.versions.flatMap((v) => v.plans.flatMap((p) => p.features.map((f) => f.key))));
  assert([...keys].every((k) => plans.order.includes(k)), "only ready features appear");
});

Deno.test("prod: only features whose code exists are on, everything else the matrix knows is switched off (slm pack stays hidden)", () => {
  const { payload } = build("prod", matrix());
  const features = payload.features as Record<string, string[]>;
  assertEquals(Object.keys(features).sort(), Object.keys(BASE.prod.features).sort());
  assertFalse("cloud_allowance" in features);
  const kills = payload.killSwitches as Record<string, boolean>;
  assertEquals(kills.slm_logging, true);
  assertEquals(kills.cloud_allowance, true);
  assertEquals(kills.voice_cloud, true);
  assertFalse("quotes" in kills);
  const plans = payload.plans as Plans;
  assert(
    plans.versions.every((v) => v.plans.every((p) => p.features.every((f) => f.key in features))),
    "not-ready features never reach the plans screen",
  );
  assertEquals((payload.limits as { planLimits: unknown }).planLimits, {});
});

Deno.test("screens_all and reads_basic can never be switched off, even if the matrix says so", () => {
  const m = matrix();
  for (const v of m.versions) for (const p of v.plans) for (const f of p.features) if (f.key === "screens_all") f.enabled = false;
  const features = build("test", m).payload.features as Record<string, string[]>;
  assertEquals(features.screens_all, ["free", "pro"]);
  assertEquals(features.reads_basic, ["free", "pro"]);
});

Deno.test("admin kill switches are merged in; base sections such as content are carried over", () => {
  const m = matrix();
  m.killSwitches = { quotes: true, tips: false };
  const { payload } = build("test", m);
  assertEquals((payload.killSwitches as Record<string, boolean>).quotes, true);
  assertFalse("tips" in (payload.killSwitches as object), "an off switch is just absent");
  assertEquals(payload.content, (BASE.test as Record<string, unknown>).content);
  assertEquals((payload.limits as Record<string, unknown>).mistakeCheck, (BASE.test.limits as Record<string, unknown>).mistakeCheck);
});

Deno.test("a matrix with no version in force is never published", () => {
  const m = matrix();
  m.currentVersion = 99;
  assertThrows(() => build("test", m), AppError);
});

Deno.test("the bundled base config is exactly config/source (run server/scripts/sync-config-base.ts after editing a source file)", async () => {
  for (const channel of ["test", "prod"] as const) {
    const file = new URL(`../../../../config/source/${channel}.json`, import.meta.url);
    assertEquals(BASE[channel], JSON.parse(await Deno.readTextFile(file)), `${channel}: stale copy`);
  }
});

// ------------------------------------------------------------------ the function
const admin = { authorization: "Bearer admin-token" };
const run = (kit: Kit, body: unknown) => guarded(() => publish(post(body, admin), kit.deps));

function verifyFile(kit: Kit, channel: "test" | "prod", file: string): { meta: { configVersion: number; channel: string }; keyId: string } {
  const env = JSON.parse(file) as { keyId: string; payload: string; signature: string };
  const v = createVerify("SHA256");
  v.update(fromB64(env.payload));
  assert(
    v.verify(
      createPublicKey({ key: Buffer.from(kit.configPublicDer[channel]), format: "der", type: "spki" }),
      Buffer.from(fromB64(env.signature)),
    ),
    "signature verifies like the app will",
  );
  return { ...JSON.parse(fromUtf8(fromB64(env.payload))), keyId: env.keyId };
}

Deno.test("publish to test: signed with the channel key, committed to the site, version above the bundled file, release recorded", async () => {
  const kit = await makeKit();
  const res = await run(kit, { channel: "test" });
  assertEquals(res.status, 200);
  const out = await res.json();
  assertEquals([out.published, out.channel, out.matrixVersion, out.keyId], [true, "test", 2, "dev-test"]);
  assertEquals(out.configVersion, BASE.test.meta.configVersion + 1);

  assertEquals(kit.site.puts.length, 1);
  assertEquals([kit.site.puts[0].channel, kit.site.puts[0].previousSha, kit.site.puts[0].message], [
    "test",
    null,
    `Publish test config v${out.configVersion}`,
  ]);
  const file = verifyFile(kit, "test", kit.site.files.get("test")!.content);
  assertEquals([file.meta.configVersion, file.meta.channel, file.keyId], [out.configVersion, "test", "dev-test"]);
  assertEquals(kit.store.releases.length, 1);
  assertEquals(kit.store.releases[0].admin, FAKE_ADMIN);
  assertEquals(kit.store.releases[0].sha.length, 64);
});

Deno.test("the version only goes up: above what is already in the repo and above earlier releases", async () => {
  const kit = await makeKit();
  const first = await (await run(kit, { channel: "test" })).json();
  const second = await (await run(kit, { channel: "test" })).json();
  assertEquals(second.configVersion, first.configVersion + 1);
  assertEquals(kit.site.puts[1].previousSha, "sha-1", "replaces the file it read");

  // a file published by hand with the signer tool at a much higher version is respected
  const kit2 = await makeKit();
  const manual = { meta: { configVersion: 40 } };
  kit2.site.files.set("test", {
    sha: "manual-sha",
    content: JSON.stringify({ keyId: "dev-1", payload: b64(utf8(JSON.stringify(manual))), signature: "" }),
  });
  assertEquals((await (await run(kit2, { channel: "test" })).json()).configVersion, 41);
});

Deno.test("prod needs the explicit flag; without it nothing is built or published", async () => {
  const kit = await makeKit();
  const refused = await run(kit, { channel: "prod" });
  assertEquals(refused.status, 400);
  assertEquals([kit.site.puts.length, kit.store.releases.length], [0, 0]);

  const ok = await run(kit, { channel: "prod", confirmProd: true });
  assertEquals(ok.status, 200);
  assertEquals(kit.site.puts[0].channel, "prod");
  const file = verifyFile(kit, "prod", kit.site.files.get("prod")!.content);
  assertEquals(file.keyId, "prod-test", "prod is signed with the prod key, never the test key");
  assertEquals(file.meta.channel, "prod");
});

Deno.test("dry run builds and signs but publishes and records nothing, even for prod", async () => {
  const kit = await makeKit();
  const out = await (await run(kit, { channel: "prod", dryRun: true })).json();
  assertEquals([out.published, out.dryRun, out.killSwitches.includes("slm_logging")], [false, true, true]);
  assertEquals([kit.site.puts.length, kit.store.releases.length], [0, 0]);
});

Deno.test("only admins with two-factor can publish", async () => {
  const kit = await makeKit();
  kit.adminOk.email = null;
  assertEquals((await run(kit, { channel: "test" })).status, 403);
  kit.adminOk.email = FAKE_ADMIN;
  kit.adminOk.aal2 = false;
  assertEquals((await run(kit, { channel: "test" })).status, 403);
  assertEquals(
    (await guarded(() =>
      publish(post({ channel: "test" }), { ...kit.deps, verifyAdmin: () => Promise.reject(new AppError("Unauthorized", "x")) })
    )).status,
    401,
  );
  assertEquals([kit.site.puts.length, kit.store.releases.length], [0, 0]);
});

Deno.test("bad input is refused; a failed commit records nothing; the first failure does not burn a version", async () => {
  const kit = await makeKit();
  assertEquals((await run(kit, { channel: "beta" })).status, 400);
  assertEquals((await run(kit, {})).status, 400);

  kit.site.failPut = true;
  assertEquals((await run(kit, { channel: "test" })).status, 500);
  assertEquals(kit.store.releases.length, 0);
  kit.site.failPut = false;
  assertEquals((await (await run(kit, { channel: "test" })).json()).configVersion, BASE.test.meta.configVersion + 1);
});

Deno.test("a missing signing key is a clear server error, never an unsigned file", async () => {
  const kit = await makeKit();
  const res = await guarded(() =>
    publish(post({ channel: "test" }, admin), {
      ...kit.deps,
      configSigner: () => Promise.reject(new AppError("Internal", "Server is not configured.")),
    })
  );
  assertEquals(res.status, 500);
  assertEquals(kit.site.puts.length, 0);
});

// ------------------------------------------------------------------ admin check and GitHub adapter
const jwtWith = (claims: object) => `${b64url(utf8("{}"))}.${b64url(utf8(JSON.stringify(claims)))}.sig`;

Deno.test("admin verifier: Supabase validates the token, the email must be listed, and the session must be two-factor", async () => {
  const mk = (user: object | null, status = 200) =>
    supabaseAdminVerifier({
      url: "http://auth",
      anonKey: "anon",
      adminEmails: ["admin@example.com"],
      fetchFn: (_u, init) => {
        assertEquals((init!.headers as Record<string, string>).apikey, "anon");
        return Promise.resolve(new Response(JSON.stringify(user), { status }));
      },
    });
  const req = (claims: object) => new Request("http://fn/", { headers: { authorization: `Bearer ${jwtWith(claims)}` } });

  assertEquals(await mk({ email: "Admin@Example.com" })(req({ aal: "aal2" })), { email: "admin@example.com" });
  assertEquals((await mk({ email: "admin@example.com" })(req({ aal: "aal1" })).catch((e) => e)).code, "Forbidden");
  assertEquals((await mk({ email: "admin@example.com" })(req({})).catch((e) => e)).code, "Forbidden");
  assertEquals((await mk({ email: "stranger@example.com" })(req({ aal: "aal2" })).catch((e) => e)).code, "Forbidden");
  assertEquals((await mk({ email: "admin@example.com", is_anonymous: true })(req({ aal: "aal2" })).catch((e) => e)).code, "Forbidden");
  assertEquals((await mk(null, 401)(req({ aal: "aal2" })).catch((e) => e)).code, "Unauthorized");
  await assertRejects(() => mk({ email: "admin@example.com" })(new Request("http://fn/")), AppError);
});

Deno.test("GitHub adapter: reads the current version and sha, and commits with the sha and branch", async () => {
  const calls: { url: string; method: string; body?: Record<string, unknown>; auth: string | null }[] = [];
  const existing = { keyId: "dev-1", payload: b64(utf8(JSON.stringify({ meta: { configVersion: 9 } }))), signature: "" };
  const site = githubSite({
    token: "gh-token",
    repo: "owner/site",
    branch: "main",
    fetchFn: (url, init) => {
      const method = init?.method ?? "GET";
      calls.push({
        url: String(url),
        method,
        body: init?.body ? JSON.parse(String(init.body)) : undefined,
        auth: new Headers(init?.headers).get("authorization"),
      });
      if (String(url).includes("prod.json")) return Promise.resolve(new Response("{}", { status: 404 }));
      if (method === "GET") {
        return Promise.resolve(new Response(JSON.stringify({ sha: "abc", content: b64(utf8(JSON.stringify(existing))) })));
      }
      return Promise.resolve(new Response(JSON.stringify({ commit: { sha: "c0ffee" } })));
    },
  });
  assertEquals(await site.current("test"), { sha: "abc", configVersion: 9 });
  assertEquals(await site.current("prod"), null);
  assertEquals(await site.put("test", "FILE\n", "abc", "Publish test config v10"), { commit: "c0ffee" });

  const put = calls.at(-1)!;
  assertEquals(put.url, "https://api.github.com/repos/owner/site/contents/config/v1/test.json");
  assertEquals([put.method, put.auth], ["PUT", "Bearer gh-token"]);
  assertEquals(put.body, { message: "Publish test config v10", content: b64(utf8("FILE\n")), branch: "main", sha: "abc" });
  assert(calls[0].url.endsWith("?ref=main"));
});

Deno.test("sanity: NOW is the kit clock", () => assertEquals(NOW.toISOString(), "2026-11-20T10:00:00.000Z"));
