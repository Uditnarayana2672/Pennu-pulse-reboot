// POST (admin: Supabase login + two-factor, email on ADMIN_EMAILS)
//   { channel: "test" | "prod", confirmProd?: true, dryRun?: true }
// Builds the plan-dependent sections from the plan tables, signs the file with the channel's key and
// commits it to the site repo (LLD 14 §7). Test is the default target; prod needs
// confirmProd. dryRun builds and signs but publishes nothing, so a change can be looked at first.

import { buildConfig, type Channel } from "../_shared/config_build.ts";
import { payloadBytes } from "../_shared/config_sign.ts";
import type { Deps } from "../_shared/deps.ts";
import { AppError, json, readJson, requirePost } from "../_shared/errors.ts";

export async function handle(req: Request, d: Deps): Promise<Response> {
  requirePost(req);
  const admin = await d.verifyAdmin(req);
  const body = await readJson(req, 4 * 1024);

  const channel = body.channel;
  if (channel !== "test" && channel !== "prod") throw new AppError("BadRequest", "channel must be test or prod.");
  if (channel === "prod" && body.confirmProd !== true && body.dryRun !== true) {
    throw new AppError("BadRequest", "Publishing to prod needs confirmProd: true.");
  }
  const dryRun = body.dryRun === true;

  const base = d.baseConfig(channel as Channel);
  const current = await d.site.current(channel as Channel);
  const inputs = await d.store.configInputs();
  const next = await d.store.configNextVersion(channel, Math.max(base.meta.configVersion, current?.configVersion ?? 0));

  const built = buildConfig(base, inputs, { channel: channel as Channel, configVersion: next, issuedAt: d.now() });
  const { bytes, sha256 } = await payloadBytes(built.payload);

  const signer = await d.configSigner(channel as Channel);
  const envelope = await signer.sign(bytes);
  if (!(await signer.verify(envelope))) throw new AppError("Internal", "The signed config did not verify; nothing was published.");

  const summary = {
    channel,
    configVersion: next,
    matrixVersion: built.matrixVersion,
    keyId: signer.keyId,
    features: Object.keys(built.payload.features as object).length,
    killSwitches: Object.keys(built.payload.killSwitches as object),
  };
  if (dryRun) return json({ published: false, dryRun: true, ...summary });

  const file = JSON.stringify(envelope) + "\n";
  const put = await d.site.put(channel as Channel, file, current?.sha ?? null, `Publish ${channel} config v${next}`);
  await d.store.configRecord(channel, next, built.matrixVersion, admin.email, sha256);
  return json({ published: true, commit: put.commit, ...summary });
}
