// The prompt in force for each purpose. Prompts live on the server so they change with a deploy, never an app update
// (S7-C3). Each has a version id that is written to the question log with the replies it produced.

import { AFFORD_ASK_V1 } from "./afford_ask.v1.ts";
import { AGENT_TURN_V2 } from "./agent_turn.v2.ts";
import { COMPOSE_V1 } from "./compose.v1.ts";
import { LOG_V1 } from "./log.v1.ts";
import { REFLECT_V1 } from "./reflect.v1.ts";
import { ROUTE_V1 } from "./route.v1.ts";
import { SUMMARISE_V1 } from "./summarise.v1.ts";
import { WORKFLOW_EXPLAIN_V3 } from "./workflow_explain.v3.ts";

export interface Prompt {
  id: string;
  text: string;
}

export const PROMPTS = {
  agent_turn: AGENT_TURN_V2,
  reflect: REFLECT_V1,
  summarise: SUMMARISE_V1,
  route: ROUTE_V1,
  log: LOG_V1,
  workflow_explain: WORKFLOW_EXPLAIN_V3,
  compose: COMPOSE_V1,
  afford_ask: AFFORD_ASK_V1,
} satisfies Record<string, Prompt>;
