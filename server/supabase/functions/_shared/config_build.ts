// Builds the signed config's plan-dependent sections from the plan tables (S6-C12, PP-D94):
//   features  key -> the plans that include it         (read by the phone's gate)
//   limits    + planLimits: key -> plan -> monthly limit (display only)
//   plans     the matrix for the plans screen, with every version a payer may still hold
//   killSwitches  base file + admin switches + every matrix key not ready in this channel
// Everything else (content, workflows, ...) is carried over from the base file under config/source.
// Pure: no clock, no I/O.

import { AppError } from "./errors.ts";

export type Channel = "test" | "prod";

export interface MatrixFeature {
  key: string;
  enabled: boolean;
  limit: number | null;
}

export interface MatrixPlan {
  id: string;
  kind: "plan" | "pack";
  order: number;
  features: MatrixFeature[];
}

export interface MatrixVersion {
  version: number;
  effectiveFrom: string;
  plans: MatrixPlan[];
}

/** What fn_config_inputs returns (migration 6). */
export interface ConfigInputs {
  currentVersion: number;
  killSwitches: Record<string, boolean>;
  versions: MatrixVersion[];
}

export interface BaseConfig {
  meta: { schemaVersion: number; configVersion: number; channel: string; issuedAt: string };
  killSwitches?: Record<string, boolean>;
  features: Record<string, string[]>;
  limits?: Record<string, unknown>;
  [section: string]: unknown;
}

/** Keys that can never be switched off (docs/formats/config.md). */
const ALWAYS_ON = ["screens_all", "reads_basic"];

export interface BuiltConfig {
  payload: Record<string, unknown>;
  matrixVersion: number;
}

export function buildConfig(
  base: BaseConfig,
  inputs: ConfigInputs,
  meta: { channel: Channel; configVersion: number; issuedAt: Date },
): BuiltConfig {
  // A key is "ready" in a channel when its base file lists it: the code and services for it exist
  // there. The matrix decides WHO gets a ready key; it can never switch on one that is not ready.
  const ready = Object.keys(base.features);
  const readySet = new Set(ready);
  const current = inputs.versions.find((v) => v.version === inputs.currentVersion);
  if (!current) throw new AppError("Internal", "The plan matrix has no version in force.");

  const features: Record<string, string[]> = {};
  for (const key of ready) {
    const plans = current.plans.filter((p) => p.features.some((f) => f.key === key && f.enabled)).map((p) => p.id);
    const known = current.plans.some((p) => p.features.some((f) => f.key === key));
    features[key] = ALWAYS_ON.includes(key)
      ? current.plans.filter((p) => p.kind === "plan").map((p) => p.id)
      : known
      ? plans
      : base.features[key];
  }

  const everyMatrixKey = new Set(inputs.versions.flatMap((v) => v.plans.flatMap((p) => p.features.map((f) => f.key))));
  const killSwitches: Record<string, boolean> = { ...(base.killSwitches ?? {}) };
  for (const [key, on] of Object.entries(inputs.killSwitches)) if (on === true) killSwitches[key] = true;
  for (const key of everyMatrixKey) if (!readySet.has(key)) killSwitches[key] = true;

  const planLimits: Record<string, Record<string, number>> = {};
  for (const plan of current.plans) {
    for (const f of plan.features) {
      if (readySet.has(f.key) && f.enabled && f.limit !== null) (planLimits[f.key] ??= {})[plan.id] = f.limit;
    }
  }

  const versions = inputs.versions.map((v) => ({
    version: v.version,
    effectiveFrom: v.effectiveFrom,
    plans: v.plans.map((p) => ({
      id: p.id,
      kind: p.kind,
      order: p.order,
      features: p.features.filter((f) => readySet.has(f.key)).map((f) => ({ key: f.key, enabled: f.enabled, limit: f.limit })),
    })),
  }));

  const payload: Record<string, unknown> = {
    ...base,
    meta: {
      schemaVersion: base.meta.schemaVersion,
      configVersion: meta.configVersion,
      channel: meta.channel,
      issuedAt: meta.issuedAt.toISOString(),
    },
    killSwitches,
    features,
    limits: { ...(base.limits ?? {}), planLimits },
    plans: { currentVersion: inputs.currentVersion, order: ready, versions },
  };
  validateConfig(payload, meta.channel, meta.configVersion);
  return { payload, matrixVersion: inputs.currentVersion };
}

const MAX_BYTES = 256 * 1024;

/** Checks the built file before it is signed. A bad file is never published. */
export function validateConfig(payload: Record<string, unknown>, channel: Channel, configVersion: number): void {
  const bad = (why: string) => new AppError("BadRequest", `Config rejected: ${why}`);
  const meta = payload.meta as Record<string, unknown> | undefined;
  if (!meta || meta.channel !== channel || meta.configVersion !== configVersion || typeof meta.issuedAt !== "string") throw bad("meta");
  const features = payload.features as Record<string, unknown>;
  for (const [k, v] of Object.entries(features)) {
    if (!Array.isArray(v) || !v.every((x) => typeof x === "string")) throw bad(`features.${k}`);
  }
  for (const k of ALWAYS_ON) if (k in features && (features[k] as string[]).length === 0) throw bad(`${k} must stay on`);
  const kills = payload.killSwitches as Record<string, unknown>;
  if (!Object.values(kills).every((v) => typeof v === "boolean")) throw bad("killSwitches");
  const plans = payload.plans as { currentVersion: number; versions: MatrixVersion[] };
  if (!plans.versions.some((v) => v.version === plans.currentVersion)) throw bad("plans.currentVersion");
  for (const v of plans.versions) {
    if (!v.plans.some((p) => p.id === "free")) throw bad(`plans version ${v.version} has no free plan`);
  }
  if (JSON.stringify(payload).length > MAX_BYTES) throw bad("too large");
}
