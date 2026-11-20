import { realDeps } from "../_shared/deps.ts";
import { guarded } from "../_shared/errors.ts";
import { BASE } from "./base.ts";
import { handle } from "./handler.ts";

Deno.serve((req) => guarded(() => handle(req, { ...realDeps(), baseConfig: (channel) => BASE[channel] })));
