// Makes android/core/formats/src/test/resources/fixtures/config-plans-from-server.json: a config PAYLOAD (unsigned) built by the
// server's own builder from a small plan matrix with two versions, so the app's parser is tested against what the server publishes.
// Run: deno run --allow-read --allow-write server/scripts/make-config-fixture.ts
import { BASE } from "../supabase/functions/config-publish/base.ts";
import { buildConfig, type ConfigInputs } from "../supabase/functions/_shared/config_build.ts";

const f = (key: string, enabled = true, limit: number | null = null) => ({ key, enabled, limit });
const plans = (freeLimit: number, smsFree: boolean) => [
  { id: "free", kind: "plan" as const, order: 1, features: [f("screens_all"), f("reads_basic"), f("quotes"), f("sms_reader", smsFree), f("cloud_allowance", true, freeLimit), f("slm_logging", false), f("voice_cloud", false), f("ads", true)] },
  { id: "pro", kind: "plan" as const, order: 2, features: [f("screens_all"), f("reads_basic"), f("quotes"), f("sms_reader"), f("cloud_allowance", true, 250), f("slm_logging", false), f("voice_cloud"), f("ads", false)] },
  { id: "max", kind: "plan" as const, order: 3, features: [f("screens_all"), f("reads_basic"), f("quotes"), f("sms_reader"), f("cloud_allowance", true, 300), f("slm_logging", false), f("voice_cloud"), f("ads", false)] },
  { id: "slm_pack", kind: "pack" as const, order: 4, features: [f("slm_logging")] },
];
const inputs: ConfigInputs = {
  currentVersion: 2,
  killSwitches: {},
  versions: [
    { version: 1, effectiveFrom: "2026-11-01T00:00:00Z", plans: plans(10, true) },
    { version: 2, effectiveFrom: "2026-11-20T00:00:00Z", plans: plans(20, false) },
  ],
};
const { payload } = buildConfig(BASE.test, inputs, { channel: "test", configVersion: 42, issuedAt: new Date("2026-11-20T10:00:00Z") });
const out = new URL("../../android/core/formats/src/test/resources/fixtures/config-plans-from-server.json", import.meta.url);
await Deno.mkdir(new URL("./", out), { recursive: true });
await Deno.writeTextFile(out, JSON.stringify(payload, null, 1) + "\n");
console.log("wrote fixture");
