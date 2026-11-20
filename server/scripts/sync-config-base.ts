// Copies config/source/{test,prod}.json into the config-publish function as a TypeScript module,
// because an Edge Function can only bundle files that live inside supabase/functions.
// Run from the repo root after editing a source file:
//   deno run --allow-read --allow-write server/scripts/sync-config-base.ts
// A test fails if the copy is stale.

const root = new URL("../../config/source/", import.meta.url);
const out = new URL("../supabase/functions/config-publish/base.ts", import.meta.url);

const load = async (name: string) => JSON.parse(await Deno.readTextFile(new URL(`${name}.json`, root)));
const body = `// GENERATED from config/source/{test,prod}.json by server/scripts/sync-config-base.ts. Do not edit.
import type { BaseConfig, Channel } from "../_shared/config_build.ts";

export const BASE: Record<Channel, BaseConfig> = ${JSON.stringify({ test: await load("test"), prod: await load("prod") }, null, 2)};
`;
await Deno.writeTextFile(out, body);
console.log("wrote", out.pathname);
