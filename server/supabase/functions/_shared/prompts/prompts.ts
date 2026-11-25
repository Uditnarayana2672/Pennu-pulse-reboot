// The prompt in force for each purpose. Prompts live on the server so they change with a deploy, never an app update
// (S7-C3). Each has a version id that is written to the question log with the replies it produced.

import { AGENT_TURN_V1 } from "./agent_turn.v1.ts";
import { LOG_V1 } from "./log.v1.ts";
import { ROUTE_V1 } from "./route.v1.ts";
import { WORKFLOW_EXPLAIN_V3 } from "./workflow_explain.v3.ts";

export interface Prompt {
  id: string;
  text: string;
}

export const PROMPTS = {
  agent_turn: AGENT_TURN_V1,
  route: ROUTE_V1,
  log: LOG_V1,
  workflow_explain: WORKFLOW_EXPLAIN_V3,
} satisfies Record<string, Prompt>;
