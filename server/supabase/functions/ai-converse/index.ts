import { realDeps, realRelay } from "../_shared/deps.ts";
import { guarded } from "../_shared/errors.ts";
import { templateWorkflowIds } from "../_shared/relay.ts";
import { BASE } from "../config-publish/base.ts";
import { handle } from "./handler.ts";

let relay: ReturnType<typeof realRelay> | null = null;

Deno.serve((req) =>
  guarded(() => {
    const deps = realDeps();
    relay ??= realRelay(deps.env, templateWorkflowIds(BASE.test, BASE.prod));
    return handle(req, { ...deps, relay });
  })
);
